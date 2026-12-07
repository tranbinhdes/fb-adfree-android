package com.fb.adfree.network

import com.fb.adfree.data.DeviceIdentityStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.NotificationKind
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import com.fb.adfree.domain.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.TreeMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed class LoginResult {
    data class Success(val session: AuthSession.Authenticated) : LoginResult()
    data class TwoFactorRequired(val firstFactor: String, val message: String) : LoginResult()
    data class CheckpointRequired(val message: String) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

class SessionExpiredException(message: String) : IOException(message)

class CheckpointRequiredException(message: String) : IllegalStateException(message)

interface FacebookGateway {
    suspend fun loginWithCredentials(email: String, password: String): LoginResult
    suspend fun loginWithTwoFactorCode(
        email: String,
        password: String,
        code: String,
        firstFactor: String
    ): LoginResult

    suspend fun loginWithSessionCookie(rawCookieOrToken: String): LoginResult
    suspend fun fetchFeed(session: AuthSession.Authenticated): List<FeedPost>
    suspend fun fetchStories(session: AuthSession.Authenticated): List<StoryBucket>
    suspend fun fetchReels(session: AuthSession.Authenticated): List<ReelItem>
    suspend fun search(
        session: AuthSession.Authenticated,
        query: String,
        filter: SearchFilter
    ): SearchResults

    suspend fun fetchNotifications(session: AuthSession.Authenticated): List<NotificationItem>
    suspend fun fetchProfile(session: AuthSession.Authenticated, userId: String?): UserProfile
    suspend fun fetchGroups(session: AuthSession.Authenticated): List<GroupInfo>
    suspend fun fetchViewerTimelinePosts(session: AuthSession.Authenticated): List<FeedPost> = emptyList()
    suspend fun reactToPost(
        session: AuthSession.Authenticated,
        postId: String,
        reaction: ReactionType?
    )

    suspend fun postComment(
        session: AuthSession.Authenticated,
        postId: String,
        text: String,
        parentCommentId: String? = null
    ): CommentItem

    suspend fun createPost(
        session: AuthSession.Authenticated,
        text: String,
        groupId: String? = null,
        privacyLabel: String = "Friends"
    ): FeedPost
}

class RealFacebookGateway(
    apiBaseUrl: String = DEFAULT_API_BASE_URL,
    graphBaseUrl: String = DEFAULT_GRAPH_BASE_URL,
    webBaseUrl: String = DEFAULT_WEB_BASE_URL,
    okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val deviceIdentityStore: DeviceIdentityStore = DeviceIdentityStore(),
    private val requestPaceDelayMs: Long = DEFAULT_REQUEST_PACE_DELAY_MS
) : FacebookGateway {

    private val normalizedApiBase = apiBaseUrl.trimEnd('/')
    private val normalizedGraphBase = graphBaseUrl.trimEnd('/')
    private val normalizedWebBase = webBaseUrl.trimEnd('/')

    private val requestMutex = Mutex()
    private var hasExecutedRequest = false
    private var lastRequestCompletedAtMs = 0L

    private data class CachedCometEntry<T>(
        val userId: String,
        val timestampMs: Long,
        val value: T
    )

    @Volatile
    private var cachedHomeBundle: CachedCometEntry<CometSjsParser.CometPageBundle>? = null

    @Volatile
    private var cachedReelsList: CachedCometEntry<List<ReelItem>>? = null

    @Volatile
    private var cachedNotificationsList: CachedCometEntry<List<NotificationItem>>? = null

    @Volatile
    private var cachedGroupsList: CachedCometEntry<List<GroupInfo>>? = null

    @Volatile
    private var cachedDiscoveredViewer: Pair<String, UserProfile>? = null

    @Volatile
    private var cachedViewerTimelinePosts: Pair<String, List<FeedPost>>? = null

    private val httpClient: OkHttpClient = okHttpClient.newBuilder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .apply {
            if (interceptors().none { it is MetaStealthInterceptor }) {
                addInterceptor(
                    MetaStealthInterceptor(
                        deviceIdentityStore = deviceIdentityStore,
                        defaultMode = MetaStealthInterceptor.RequestMode.WEB_OR_CDN
                    )
                )
            }
            if (networkInterceptors().none { it is MetaStealthInterceptor.NetworkWireGuard }) {
                addNetworkInterceptor(MetaStealthInterceptor.NetworkWireGuard())
            }
        }
        .build()

    private fun validatedDeviceId(): String {
        val id = deviceIdentityStore.getDeviceId()
        check(DeviceIdentityStore.isValidRfc4122Uuid(id)) {
            "Device identity must be a valid RFC-4122 UUID"
        }
        return id
    }

    private suspend fun <T> runPaced(block: () -> T): T {
        return requestMutex.withLock {
            if (requestPaceDelayMs > 0L && hasExecutedRequest) {
                val elapsed = System.currentTimeMillis() - lastRequestCompletedAtMs
                val remaining = requestPaceDelayMs - elapsed
                if (remaining > 0L) {
                    delay(remaining)
                }
            }
            try {
                withContext(ioDispatcher) {
                    block()
                }
            } finally {
                hasExecutedRequest = true
                lastRequestCompletedAtMs = System.currentTimeMillis()
            }
        }
    }

    override suspend fun loginWithCredentials(email: String, password: String): LoginResult {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            return LoginResult.Error("Email and password are required.")
        }
        val formattedPassword = formatEncPassword(password)
        val identity = deviceIdentityStore.getIdentity()
        return executeAuthRequest(
            params = linkedMapOf(
                "api_key" to KATANA_API_KEY,
                "credentials_type" to "password",
                "email" to cleanEmail,
                "format" to "json",
                "generate_session_cookies" to "1",
                "locale" to "en_US",
                "method" to "auth.login",
                "password" to formattedPassword,
                "device_id" to identity.deviceId,
                "machine_id" to identity.machineId
            ),
            secretsToRedact = arrayOf(cleanEmail, password, formattedPassword)
        )
    }

    override suspend fun loginWithTwoFactorCode(
        email: String,
        password: String,
        code: String,
        firstFactor: String
    ): LoginResult {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        if (cleanEmail.isEmpty() || cleanCode.isEmpty()) {
            return LoginResult.Error("Account identifier and 2FA code are required.")
        }
        val formattedPassword = if (password.isNotEmpty()) formatEncPassword(password) else ""
        val identity = deviceIdentityStore.getIdentity()
        return executeAuthRequest(
            params = linkedMapOf(
                "api_key" to KATANA_API_KEY,
                "credentials_type" to "two_factor",
                "email" to cleanEmail,
                "userid" to cleanEmail,
                "first_factor" to firstFactor,
                "twofactor_code" to cleanCode,
                "format" to "json",
                "generate_session_cookies" to "1",
                "locale" to "en_US",
                "method" to "auth.login",
                "password" to formattedPassword,
                "device_id" to identity.deviceId,
                "machine_id" to identity.machineId
            ),
            secretsToRedact = arrayOf(cleanEmail, password, formattedPassword, cleanCode, firstFactor)
        )
    }

    override suspend fun loginWithSessionCookie(rawCookieOrToken: String): LoginResult {
        val trimmed = rawCookieOrToken.trim()
            .removePrefix("Cookie:")
            .removePrefix("cookie:")
            .trim()
        if (trimmed.isEmpty()) {
            return LoginResult.Error("Session cookie or OAuth access token is empty.")
        }

        val parsedCookies = LinkedHashMap<String, String>()
        var parsedToken = ""

        if (!trimmed.contains("=") && !trimmed.contains(";")) {
            parsedToken = trimmed
        } else {
            val normalizedInput = trimmed.replace('\n', ';').replace('\r', ';')
            for (segment in normalizedInput.split(';')) {
                val eqIdx = segment.indexOf('=')
                if (eqIdx <= 0) continue
                val key = segment.substring(0, eqIdx).trim()
                val rawVal = segment.substring(eqIdx + 1).trim()
                    .trim('"', '\'')
                    .replace("\u200B", "")
                    .replace("\uFEFF", "")
                    .trim()
                if (rawVal.isEmpty()) continue
                if (key.equals("access_token", ignoreCase = true) ||
                    key.equals("token", ignoreCase = true)
                ) {
                    parsedToken = rawVal
                } else {
                    parsedCookies[key] = normalizeCookieFieldValue(key, rawVal)
                }
            }
        }

        val cUser = parsedCookies["c_user"].orEmpty()
        val xs = parsedCookies["xs"].orEmpty()
        val datr = parsedCookies["datr"]
        val fr = parsedCookies["fr"]
        if (parsedToken.isBlank() && (cUser.isBlank() || xs.isBlank())) {
            return LoginResult.Error(
                "Provide a valid OAuth access token or c_user + xs session cookies."
            )
        }

        val inferredUserId = cUser.ifBlank { "me" }

        return try {
            val verifiedViewer = runPaced {
                if (parsedToken.isNotBlank()) {
                    verifyTokenWithGraph(parsedToken, parsedCookies)
                } else {
                    verifyCookiesWithWeb(parsedCookies, inferredUserId)
                }
            }

            val finalId = verifiedViewer.id.ifBlank { inferredUserId }
            val finalCookies = if (finalId != "me") {
                parsedCookies + ("c_user" to finalId)
            } else {
                parsedCookies.toMap()
            }
            LoginResult.Success(
                AuthSession.Authenticated(
                    userId = finalId,
                    accessToken = parsedToken,
                    cookies = finalCookies,
                    viewer = verifiedViewer
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: CheckpointRequiredException) {
            LoginResult.CheckpointRequired(
                SecretRedactor.redact(
                    e.message ?: "Account security checkpoint required.",
                    parsedToken,
                    xs,
                    cUser,
                    datr,
                    fr
                )
            )
        } catch (e: SessionExpiredException) {
            LoginResult.Error(
                SecretRedactor.redact(
                    e.message ?: "Session expired or invalid (code 190).",
                    parsedToken,
                    xs,
                    cUser,
                    datr,
                    fr
                )
            )
        } catch (e: IOException) {
            val safeMsg = SecretRedactor.redact(
                e.message ?: "Network error verifying session.",
                parsedToken,
                xs,
                cUser,
                datr,
                fr
            )
            LoginResult.Error(safeMsg)
        }
    }

    override suspend fun fetchFeed(session: AuthSession.Authenticated): List<FeedPost> = runPaced {
        if (session.accessToken.isBlank()) {
            val targetFeedUrl = if (isRealMetaWebHost(normalizedWebBase)) {
                "https://www.facebook.com/"
            } else {
                "$normalizedWebBase/home.php"
            }
            val html = executeWebGet(targetFeedUrl, session)
            val mbasicPosts = parseMbasicFeedHtml(html)
            if (mbasicPosts.isNotEmpty()) {
                return@runPaced mbasicPosts
            }
            val (viewerFromHome, bundle) = CometSjsParser.extractProfileAndBundleFromHtml(
                html = html,
                targetUserId = session.userId,
                isViewer = true
            )
            cachedHomeBundle = CachedCometEntry(session.userId, System.currentTimeMillis(), bundle)
            if (viewerFromHome != null && viewerFromHome.name != "Facebook User") {
                cachedDiscoveredViewer = session.userId to viewerFromHome
            }
            return@runPaced bundle.posts
        }

        val bodyText = executeGraphPost(
            friendlyName = "FetchNewsFeedMethod",
            docId = "FetchNewsFeedMethod",
            variables = JSONObject().put("count", 20),
            session = session
        )

        val trimmed = bodyText.trimStart()
        if (trimmed.startsWith("<")) {
            inspectWebHtmlForGuards(bodyText, "$normalizedGraphBase/graphql", session)
            return@runPaced parseMbasicFeedHtml(bodyText).ifEmpty {
                CometSjsParser.parseHtmlBundle(bodyText, session.userId).posts
            }
        }

        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseGraphFeedResponse(root)
    }

    override suspend fun fetchStories(session: AuthSession.Authenticated): List<StoryBucket> = runPaced {
        if (session.accessToken.isBlank()) {
            getFreshHomeBundle(session.userId)?.let { return@runPaced it.stories }
            if (!isRealMetaWebHost(normalizedWebBase)) return@runPaced emptyList()
            val html = executeSecondaryWebGetOrNull("https://www.facebook.com/", session) ?: return@runPaced emptyList()
            val bundle = CometSjsParser.parseHtmlBundle(html, session.userId)
            cachedHomeBundle = CachedCometEntry(session.userId, System.currentTimeMillis(), bundle)
            return@runPaced bundle.stories
        }
        val bodyText = executeGraphPost(
            friendlyName = "StoriesTopOfFeedTrayQuery",
            docId = "StoriesTopOfFeedTrayEquivalentFeedUnit",
            variables = JSONObject().put("count", 15),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseStoriesResponse(root)
    }

    override suspend fun fetchReels(session: AuthSession.Authenticated): List<ReelItem> = runPaced {
        if (session.accessToken.isBlank()) {
            getFreshCached(cachedReelsList, session.userId, SECONDARY_TAB_CACHE_TTL_MS)?.let { return@runPaced it }
            val homeReels = getFreshHomeBundle(session.userId)?.reels.orEmpty()
            if (!isRealMetaWebHost(normalizedWebBase)) return@runPaced homeReels
            val html = executeSecondaryWebGetOrNull("https://www.facebook.com/watch/", session)
            val watchReels = html?.let { CometSjsParser.parseHtmlBundle(it, session.userId).reels }.orEmpty()
            val merged = (watchReels + homeReels).distinctBy { it.id }
            if (merged.isNotEmpty()) {
                cachedReelsList = CachedCometEntry(session.userId, System.currentTimeMillis(), merged)
            }
            return@runPaced merged
        }
        val bodyText = executeGraphPost(
            friendlyName = "VideoHomeQuery",
            docId = "VideoHomeQuery",
            variables = JSONObject().put("count", 15),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseReelsResponse(root)
    }

    override suspend fun search(
        session: AuthSession.Authenticated,
        query: String,
        filter: SearchFilter
    ): SearchResults = runPaced {
        if (session.accessToken.isBlank()) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty() || !isRealMetaWebHost(normalizedWebBase)) {
                return@runPaced SearchResults(query, emptyList(), emptyList(), emptyList())
            }
            val encoded = java.net.URLEncoder.encode(cleanQuery, "UTF-8")
            val html = executeSecondaryWebGetOrNull("https://www.facebook.com/search/top/?q=$encoded", session)
                ?: return@runPaced SearchResults(query, emptyList(), emptyList(), emptyList())
            val bundle = CometSjsParser.parseHtmlBundle(html, session.userId)
            return@runPaced CometSjsParser.toSearchResults(bundle, query)
        }
        val bodyText = executeGraphPost(
            friendlyName = "GraphSearchQuery",
            docId = "GraphSearchQuery",
            variables = JSONObject()
                .put("query", query)
                .put("filter", filter.name),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseSearchResponse(root, query)
    }

    override suspend fun fetchNotifications(session: AuthSession.Authenticated): List<NotificationItem> = runPaced {
        if (session.accessToken.isBlank()) {
            getFreshCached(cachedNotificationsList, session.userId, SECONDARY_TAB_CACHE_TTL_MS)?.let { return@runPaced it }
            val homeNotifs = getFreshHomeBundle(session.userId)?.notifications.orEmpty()
            if (!isRealMetaWebHost(normalizedWebBase)) return@runPaced homeNotifs
            val html = executeSecondaryWebGetOrNull("https://www.facebook.com/notifications/", session)
            val parsed = html?.let { CometSjsParser.parseHtmlBundle(it, session.userId).notifications }.orEmpty()
            val merged = (parsed + homeNotifs).distinctBy { it.id }
            if (merged.isNotEmpty()) {
                cachedNotificationsList = CachedCometEntry(session.userId, System.currentTimeMillis(), merged)
            }
            return@runPaced merged
        }
        val bodyText = executeGraphPost(
            friendlyName = "FirstNotificationsPageConnectionQueryNewApiQuery",
            docId = "FirstNotificationsPageConnectionQueryNewApiQuery",
            variables = JSONObject().put("count", 25),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseNotificationsResponse(root)
    }

    override suspend fun fetchProfile(
        session: AuthSession.Authenticated,
        userId: String?
    ): UserProfile = runPaced {
        val targetId = userId ?: session.userId
        val isViewer = targetId == session.userId || targetId == "me"
        if (session.accessToken.isBlank()) {
            val fromHome = if (isViewer) {
                cachedDiscoveredViewer?.takeIf { it.first == session.userId }?.second
            } else {
                null
            }
            if (!isRealMetaWebHost(normalizedWebBase)) {
                return@runPaced mergeCookieProfile(
                    base = if (isViewer) session.viewer else null,
                    primary = fromHome,
                    secondary = null,
                    fallbackId = targetId
                )
            }
            val profileUrl = if (isViewer) {
                "https://www.facebook.com/me"
            } else {
                "https://www.facebook.com/profile.php?id=$targetId"
            }
            val html = executeSecondaryWebGetOrNull(profileUrl, session)
            val (fromProfilePage, profileBundle) = if (html != null) {
                CometSjsParser.extractProfileAndBundleFromHtml(html, targetId, isViewer = isViewer)
            } else {
                null to null
            }
            val resolved = mergeCookieProfile(
                base = if (isViewer) session.viewer else null,
                primary = fromProfilePage,
                secondary = fromHome,
                fallbackId = targetId
            )
            if (isViewer && profileBundle != null) {
                cachedViewerTimelinePosts = resolved.id to normalizeTimelineAuthor(profileBundle.posts, resolved)
            }
            return@runPaced resolved
        }
        val bodyText = executeGraphPost(
            friendlyName = "ProfileAboutAppQuery",
            docId = "28147951204896224",
            variables = JSONObject().put("userID", targetId),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        val data = root.optJSONObject("data") ?: root
        val userObj = data.optJSONObject("user")
            ?: data.optJSONObject("node")
            ?: data.optJSONObject("profile")
            ?: data
        parseUserProfile(userObj, fallbackId = targetId)
    }

    override suspend fun fetchGroups(session: AuthSession.Authenticated): List<GroupInfo> = runPaced {
        if (session.accessToken.isBlank()) {
            getFreshCached(cachedGroupsList, session.userId, SECONDARY_TAB_CACHE_TTL_MS)?.let { return@runPaced it }
            val homeGroups = getFreshHomeBundle(session.userId)?.groups.orEmpty()
            if (!isRealMetaWebHost(normalizedWebBase)) return@runPaced homeGroups
            val html = executeSecondaryWebGetOrNull("https://www.facebook.com/groups/joins/", session)
            val joinedGroups = html?.let { CometSjsParser.parseHtmlBundle(it, session.userId).groups }.orEmpty()
            val merged = (joinedGroups + homeGroups).distinctBy { it.id }
            if (merged.isNotEmpty()) {
                cachedGroupsList = CachedCometEntry(session.userId, System.currentTimeMillis(), merged)
            }
            return@runPaced merged
        }
        val bodyText = executeGraphPost(
            friendlyName = "FetchGroupsTabDiscoverLandingPageQuery",
            docId = "FetchGroupsTabDiscoverLandingPageQuery",
            variables = JSONObject().put("count", 20),
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        parseGroupsResponse(root)
    }

    override suspend fun fetchViewerTimelinePosts(session: AuthSession.Authenticated): List<FeedPost> {
        return cachedViewerTimelinePosts?.takeIf { it.first == session.userId }?.second.orEmpty()
    }

    override suspend fun reactToPost(
        session: AuthSession.Authenticated,
        postId: String,
        reaction: ReactionType?
    ) {
        runPaced {
            if (session.accessToken.isBlank()) return@runPaced
            val bodyText = executeGraphPost(
                friendlyName = "FeedbackReactMutation",
                docId = "FeedbackReactMutation",
                variables = JSONObject()
                    .put("feedback_id", postId)
                    .put("feedback_reaction", reaction?.apiKey ?: "NONE"),
                session = session
            )
            val root = JSONObject(bodyText)
            checkGraphErrors(root, session)
        }
    }

    override suspend fun postComment(
        session: AuthSession.Authenticated,
        postId: String,
        text: String,
        parentCommentId: String?
    ): CommentItem = runPaced {
        val fallback = CommentItem(
            id = "cmt_${System.currentTimeMillis()}",
            authorId = session.viewer.id,
            authorName = session.viewer.name,
            authorInitials = session.viewer.avatarInitials,
            authorAvatarColorHex = session.viewer.avatarColorHex,
            text = text,
            timestampLabel = "Just now",
            isViewerAuthor = true,
            parentCommentId = parentCommentId
        )
        if (session.accessToken.isBlank()) return@runPaced fallback

        val vars = JSONObject()
            .put("feedback_id", postId)
            .put("message", text)
        if (parentCommentId != null) {
            vars.put("reply_comment_parent_id", parentCommentId)
        }
        val bodyText = executeGraphPost(
            friendlyName = "CommentCreateMutation",
            docId = "CommentCreateMutation",
            variables = vars,
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        val cmtObj = root.optJSONObject("data")
            ?.optJSONObject("comment_create")
            ?.optJSONObject("comment")
            ?: return@runPaced fallback
        CommentItem(
            id = cmtObj.optString("id").ifBlank { fallback.id },
            authorId = session.viewer.id,
            authorName = session.viewer.name,
            authorInitials = session.viewer.avatarInitials,
            authorAvatarColorHex = session.viewer.avatarColorHex,
            text = cmtObj.optString("body").ifBlank { text },
            timestampLabel = cmtObj.optString("timestamp_label", "Just now"),
            isViewerAuthor = true,
            parentCommentId = parentCommentId
        )
    }

    override suspend fun createPost(
        session: AuthSession.Authenticated,
        text: String,
        groupId: String?,
        privacyLabel: String
    ): FeedPost = runPaced {
        val fallback = FeedPost(
            id = "post_${System.currentTimeMillis()}",
            authorId = session.viewer.id,
            authorName = session.viewer.name,
            authorInitials = session.viewer.avatarInitials,
            authorAvatarColorHex = session.viewer.avatarColorHex,
            authorAvatarUrl = session.viewer.avatarUrl,
            groupId = groupId,
            timestampLabel = "Just now",
            privacyLabel = privacyLabel,
            text = text
        )
        if (session.accessToken.isBlank()) return@runPaced fallback

        val vars = JSONObject()
            .put("message", text)
            .put("privacy", privacyLabel)
        if (groupId != null) {
            vars.put("target_id", groupId)
        }
        val bodyText = executeGraphPost(
            friendlyName = "ComposerStoryCreateMutation",
            docId = "ComposerStoryCreateMutation",
            variables = vars,
            session = session
        )
        val root = JSONObject(bodyText)
        checkGraphErrors(root, session)
        val storyObj = root.optJSONObject("data")
            ?.optJSONObject("story_create")
            ?.optJSONObject("story")
        val id = storyObj?.optString("id")?.takeIf { it.isNotBlank() } ?: fallback.id
        fallback.copy(id = id)
    }

    private suspend fun executeAuthRequest(
        params: Map<String, String>,
        secretsToRedact: Array<String?>
    ): LoginResult = runPaced {
        val signedParams = TreeMap<String, String>(params)
        signedParams["sig"] = computeKatanaSignature(signedParams)

        val formBuilder = FormBody.Builder()
        for ((k, v) in signedParams) {
            formBuilder.add(k, v)
        }

        val deviceId = validatedDeviceId()
        val request = Request.Builder()
            .url("$normalizedApiBase/method/auth.login")
            .tag(MetaStealthInterceptor.RequestMode::class.java, MetaStealthInterceptor.RequestMode.API_GRAPH)
            .header("User-Agent", KATANA_USER_AGENT)
            .header("X-FB-Friendly-Name", "authenticate")
            .header("X-FB-HTTP-Engine", "Liger")
            .header("X-FB-Device-ID", deviceId)
            .post(formBuilder.build())
            .build()

        // Single attempt only: zero automatic retries on failed or rejected login responses.
        try {
            httpClient.newCall(request).execute().use { response ->
                val redirectLocation = response.header("Location")
                if (isCheckpointUrl(response.request.url.toString()) || isCheckpointUrl(redirectLocation)) {
                    return@runPaced LoginResult.CheckpointRequired(
                        "Account security checkpoint required. Complete verification in browser before continuing."
                    )
                }

                val rawBody = response.body?.string().orEmpty()
                if (isCheckpointBody(rawBody)) {
                    return@runPaced LoginResult.CheckpointRequired(
                        "Account security checkpoint detected in response."
                    )
                }

                val json = try {
                    if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }

                val accessToken = json.optString("access_token")
                if (response.isSuccessful && accessToken.isNotBlank()) {
                    val uid = json.optString("uid")
                        .ifBlank { json.optString("user_id") }
                        .ifBlank { "me" }
                    val cookies = extractCookiesFromAuthJson(json, uid)
                    val viewerName = json.optString("name")
                        .ifBlank { json.optJSONObject("user")?.optString("name").orEmpty() }
                        .ifBlank {
                            params["email"]?.substringBefore('@')?.takeIf { it.isNotBlank() }
                                ?: "Facebook User"
                        }
                    val viewer = buildViewerProfile(
                        id = uid,
                        name = viewerName,
                        avatarUrl = json.optString("profile_picture").takeIf { it.isNotBlank() }
                    )
                    return@runPaced LoginResult.Success(
                        AuthSession.Authenticated(
                            userId = uid,
                            accessToken = accessToken,
                            cookies = cookies,
                            viewer = viewer
                        )
                    )
                }

                val errorCode = extractErrorCode(json, response.code)
                val errorSubcode = extractErrorSubcode(json)
                val errorMessage = extractErrorMessage(json, response.code)
                val safeMessage = SecretRedactor.redact(
                    errorMessage,
                    *secretsToRedact,
                    accessToken,
                    signedParams["sig"]
                )

                when {
                    errorCode == 405 || errorSubcode == 459 || isCheckpointText(safeMessage) -> {
                        LoginResult.CheckpointRequired(
                            message = safeMessage.ifBlank { "Account security checkpoint required." }
                        )
                    }
                    errorCode == 406 -> {
                        val errorData = parseErrorData(json)
                        val firstFactor = errorData.optString("login_first_factor")
                            .ifBlank { json.optString("login_first_factor") }
                        LoginResult.TwoFactorRequired(
                            firstFactor = firstFactor,
                            message = safeMessage.ifBlank { "Two-factor authentication code required." }
                        )
                    }
                    else -> LoginResult.Error(
                        message = safeMessage.ifBlank { "Login failed (HTTP ${response.code})." }
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            val safeError = SecretRedactor.redact(
                e.message ?: "Network error during authentication.",
                *secretsToRedact,
                signedParams["sig"]
            )
            LoginResult.Error(safeError)
        }
    }

    private fun verifyTokenWithGraph(
        accessToken: String,
        cookies: Map<String, String>
    ): UserProfile {
        val deviceId = validatedDeviceId()
        val reqBuilder = Request.Builder()
            .url("$normalizedGraphBase/me?fields=id,name,picture")
            .tag(MetaStealthInterceptor.RequestMode::class.java, MetaStealthInterceptor.RequestMode.API_GRAPH)
            .header("User-Agent", KATANA_USER_AGENT)
            .header("Authorization", "OAuth $accessToken")
            .header("X-FB-Friendly-Name", "GetLoggedInUserQuery")
            .header("X-FB-HTTP-Engine", "Liger")
            .header("X-FB-Device-ID", deviceId)
            .get()
        if (cookies.isNotEmpty()) {
            reqBuilder.header("Cookie", formatCookieHeader(cookies))
        }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            inspectResponseStatusAndRedirects(
                response = response,
                accessToken = accessToken,
                cookies = cookies
            )
            val body = response.body?.string().orEmpty()
            if (isCheckpointBody(body)) {
                throw CheckpointRequiredException("Account security checkpoint required.")
            }
            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                throw IOException("Invalid Graph response (HTTP ${response.code})")
            }
            val errorCode = extractErrorCode(json, response.code)
            val errorSubcode = extractErrorSubcode(json)
            if (errorCode == 405 || errorSubcode == 459 || isCheckpointText(extractErrorMessage(json, response.code))) {
                val safeMsg = SecretRedactor.redact(
                    extractErrorMessage(json, response.code),
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"],
                    cookies["datr"],
                    cookies["fr"]
                )
                throw CheckpointRequiredException(safeMsg.ifBlank { "Account security checkpoint required." })
            }
            if (errorCode == 190) {
                val safeMsg = SecretRedactor.redact(
                    extractErrorMessage(json, response.code),
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"],
                    cookies["datr"],
                    cookies["fr"]
                )
                throw SessionExpiredException(safeMsg.ifBlank { "Session expired (code 190)" })
            }
            if (!response.isSuccessful) {
                val safeMsg = SecretRedactor.redact(
                    extractErrorMessage(json, response.code),
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"],
                    cookies["datr"],
                    cookies["fr"]
                )
                throw IOException(safeMsg)
            }
            return parseUserProfile(json, fallbackId = cookies["c_user"] ?: "me")
        }
    }

    private fun verifyCookiesWithWeb(
        cookies: Map<String, String>,
        fallbackUserId: String
    ): UserProfile {
        val candidateCookieSets = buildCandidateCookieSets(cookies)
        var lastExpiredError: SessionExpiredException? = null

        for (candidateCookies in candidateCookieSets) {
            try {
                val verifyUrl = if (isRealMetaWebHost(normalizedWebBase)) {
                    "https://www.facebook.com/me"
                } else {
                    "$normalizedWebBase/me"
                }
                val html = executeWebGetInternal(verifyUrl, candidateCookies, accessToken = "")
                val (cometViewer, meBundle) = CometSjsParser.extractProfileAndBundleFromHtml(
                    html = html,
                    targetUserId = candidateCookies["c_user"] ?: fallbackUserId,
                    isViewer = true
                )
                if (cometViewer != null) {
                    cachedDiscoveredViewer = cometViewer.id to cometViewer
                    cachedViewerTimelinePosts = cometViewer.id to normalizeTimelineAuthor(meBundle.posts, cometViewer)
                    return cometViewer
                }
                val titleMatch = TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()
                val name = titleMatch?.takeIf {
                    it.isNotBlank() &&
                        !it.equals("Facebook", ignoreCase = true) &&
                        !it.contains("Đăng nhập", ignoreCase = true) &&
                        !it.contains("Log in", ignoreCase = true)
                } ?: "Facebook User"
                val resolvedId = candidateCookies["c_user"]?.takeIf { it.isNotBlank() } ?: fallbackUserId
                return buildViewerProfile(id = resolvedId, name = stripHtml(name), avatarUrl = null)
            } catch (e: SessionExpiredException) {
                lastExpiredError = e
            }
        }
        throw lastExpiredError ?: SessionExpiredException("Cookie session expired (login redirect)")
    }

    private fun executeGraphPost(
        friendlyName: String,
        docId: String,
        variables: JSONObject,
        session: AuthSession.Authenticated
    ): String {
        val form = FormBody.Builder()
            .add("fb_api_req_friendly_name", friendlyName)
            .add("doc_id", docId)
            .add("variables", variables.toString())
            .add("format", "json")
            .build()

        val deviceId = validatedDeviceId()
        val reqBuilder = Request.Builder()
            .url("$normalizedGraphBase/graphql")
            .tag(MetaStealthInterceptor.RequestMode::class.java, MetaStealthInterceptor.RequestMode.API_GRAPH)
            .header("User-Agent", KATANA_USER_AGENT)
            .header("X-FB-Friendly-Name", friendlyName)
            .header("X-FB-HTTP-Engine", "Liger")
            .header("X-FB-Device-ID", deviceId)
            .post(form)

        if (session.accessToken.isNotBlank()) {
            reqBuilder.header("Authorization", "OAuth ${session.accessToken}")
        }
        if (session.cookies.isNotEmpty()) {
            reqBuilder.header("Cookie", formatCookieHeader(session.cookies))
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                inspectResponseStatusAndRedirects(
                    response = response,
                    accessToken = session.accessToken,
                    cookies = session.cookies
                )
                val body = response.body?.string().orEmpty()
                if (isCheckpointBody(body)) {
                    throw CheckpointRequiredException("Account security checkpoint required.")
                }
                if (!response.isSuccessful && body.isBlank()) {
                    throw IOException("GraphQL request failed (HTTP ${response.code})")
                }
                return body
            }
        } catch (e: CheckpointRequiredException) {
            throw e
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: IOException) {
            throw IOException(
                SecretRedactor.redact(
                    e.message ?: "Network error",
                    session.accessToken,
                    session.cookies["xs"],
                    session.cookies["c_user"],
                    session.cookies["datr"],
                    session.cookies["fr"]
                ),
                e
            )
        }
    }

    private fun executeWebGet(url: String, session: AuthSession.Authenticated): String {
        return executeWebGetInternal(url, session.cookies, session.accessToken)
    }

    private fun executeWebGetInternal(
        url: String,
        cookies: Map<String, String>,
        accessToken: String
    ): String {
        var currentUrl = url
        var redirectsFollowed = 0
        try {
            while (true) {
                val isWwwDesktopHost = currentUrl.startsWith("https://www.facebook.com", ignoreCase = true)
                val effectiveUa = if (isWwwDesktopHost) CHROME_DESKTOP_WEB_USER_AGENT else CHROME_MOBILE_USER_AGENT
                val reqBuilder = Request.Builder()
                    .url(currentUrl)
                    .tag(MetaStealthInterceptor.RequestMode::class.java, MetaStealthInterceptor.RequestMode.WEB_OR_CDN)
                    .header("User-Agent", effectiveUa)
                    .header("Accept-Language", MetaStealthInterceptor.DEFAULT_ACCEPT_LANGUAGE)
                    .header("Accept", DEFAULT_WEB_ACCEPT)
                    .header("Sec-Fetch-Site", if (redirectsFollowed == 0) "none" else "same-origin")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-User", "?1")
                    .header("Upgrade-Insecure-Requests", "1")
                    .get()
                if (cookies.isNotEmpty()) {
                    reqBuilder.header("Cookie", formatCookieHeader(cookies))
                }

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    inspectResponseStatusAndRedirects(response, accessToken, cookies)
                    if (response.code in 300..399) {
                        val location = response.header("Location")
                        if (location.isNullOrBlank() || redirectsFollowed >= MAX_SAFE_WEB_REDIRECTS) {
                            throw IOException("Unexpected redirect from $currentUrl (HTTP ${response.code})")
                        }
                        val resolved = response.request.url.resolve(location)
                            ?: throw IOException("Invalid redirect target")
                        val resolvedStr = resolved.toString()
                        if (isCheckpointUrl(resolvedStr)) {
                            throw CheckpointRequiredException("Account redirected to security checkpoint.")
                        }
                        if (isLoginRedirectUrl(resolvedStr)) {
                            throw SessionExpiredException("Cookie session expired (login redirect)")
                        }
                        currentUrl = resolvedStr
                        redirectsFollowed++
                        return@use
                    }

                    if (!response.isSuccessful) {
                        throw IOException("Web request failed (HTTP ${response.code})")
                    }
                    val html = response.body?.string().orEmpty()
                    inspectWebHtmlForGuards(html, currentUrl, accessToken, cookies)
                    return html
                }
            }
        } catch (e: CheckpointRequiredException) {
            throw e
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: IOException) {
            throw IOException(
                SecretRedactor.redact(
                    e.message ?: "Network error",
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"],
                    cookies["datr"],
                    cookies["fr"]
                ),
                e
            )
        }
    }

    private fun inspectResponseStatusAndRedirects(
        response: Response,
        accessToken: String,
        cookies: Map<String, String>
    ) {
        val requestUrl = response.request.url.toString()
        val location = response.header("Location")
        if (isCheckpointUrl(requestUrl) || isCheckpointUrl(location)) {
            throw CheckpointRequiredException("Account redirected to security checkpoint.")
        }
        if (response.code == 405) {
            throw CheckpointRequiredException("Account security checkpoint required (HTTP 405).")
        }
        if (response.code == 401) {
            throw SessionExpiredException("Session expired (HTTP 401)")
        }
        if (isLoginRedirectUrl(location)) {
            throw SessionExpiredException(
                SecretRedactor.redact(
                    "Session expired (login redirect)",
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"]
                )
            )
        }
    }

    private fun inspectWebHtmlForGuards(
        html: String,
        url: String,
        session: AuthSession.Authenticated
    ) {
        inspectWebHtmlForGuards(html, url, session.accessToken, session.cookies)
    }

    private fun inspectWebHtmlForGuards(
        html: String,
        url: String,
        accessToken: String,
        cookies: Map<String, String>
    ) {
        if (isCheckpointUrl(url) || isCheckpointBody(html)) {
            throw CheckpointRequiredException(
                SecretRedactor.redact(
                    "Account security checkpoint detected. Halting automated requests.",
                    accessToken,
                    cookies["xs"],
                    cookies["c_user"]
                )
            )
        }
        val cometUid = CometSjsParser.extractCurrentUserId(html)
        if (cometUid != null) {
            if (cometUid == "0") {
                throw SessionExpiredException(
                    "Cookie hết hạn hoặc mã c_user / xs bị copy thiếu ký tự (hãy dán nguyên chuỗi Cookie Header hoặc kiểm tra đủ số đầu của c_user)."
                )
            }
            // Non-zero USER_ID in CurrentUserInitialData proves valid authenticated Comet session!
            return
        }

        val hasExplicitLoginForm = html.contains("name=\"login\"", ignoreCase = true) ||
            html.contains("name=\"pass\"", ignoreCase = true) ||
            html.contains("id=\"login_form\"", ignoreCase = true) ||
            html.contains("action=\"/login", ignoreCase = true) ||
            html.contains("/login.php", ignoreCase = true)
        val hasLoggedInMarker = html.contains("logout", ignoreCase = true) ||
            html.contains("mbasic_logout_button", ignoreCase = true) ||
            html.contains("Đăng xuất", ignoreCase = true) ||
            html.contains("<article", ignoreCase = true)
        if (hasExplicitLoginForm && !hasLoggedInMarker) {
            throw SessionExpiredException("Cookie session expired (login redirect)")
        }
    }

    private fun checkGraphErrors(root: JSONObject, session: AuthSession.Authenticated) {
        val code = extractErrorCode(root, 200)
        val subcode = extractErrorSubcode(root)
        val rawMsg = extractErrorMessage(root, code)
        val safeMsg = SecretRedactor.redact(
            rawMsg,
            session.accessToken,
            session.cookies["xs"],
            session.cookies["c_user"],
            session.cookies["datr"],
            session.cookies["fr"]
        )

        if (code == 405 || subcode == 459 || isCheckpointText(safeMsg)) {
            throw CheckpointRequiredException(
                safeMsg.ifBlank { "Account security checkpoint required (code $code)." }
            )
        }
        if (code == 190 || code == 401) {
            throw SessionExpiredException(safeMsg.ifBlank { "Session expired (code $code)" })
        }
        if (root.has("error") || (root.optJSONArray("errors")?.length() ?: 0) > 0) {
            if (safeMsg.contains("190") || safeMsg.contains("Session has expired", ignoreCase = true)) {
                throw SessionExpiredException(safeMsg)
            }
            if (!root.has("data")) {
                throw IOException(safeMsg)
            }
        }
    }

    private fun isCheckpointUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("/checkpoint/") ||
            lower.contains("/checkpoint?") ||
            lower.endsWith("/checkpoint") ||
            lower.contains("login_approvals")
    }

    private fun isLoginRedirectUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return (lower.contains("/login.php") ||
            lower.contains("/login/") ||
            lower.contains("/unified/login_via/app")) &&
            !lower.contains("logout")
    }

    private fun isCheckpointBody(body: String): Boolean {
        if (body.isBlank()) return false
        val lower = body.lowercase()
        return lower.contains("/checkpoint/") ||
            lower.contains("action=\"/checkpoint") ||
            lower.contains("action='/checkpoint") ||
            lower.contains("checkpoint_title") ||
            lower.contains("login_approvals")
    }

    private fun isCheckpointText(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        return lower.contains("checkpoint") || lower.contains("login_approvals")
    }

    private fun formatEncPassword(rawPassword: String): String {
        if (rawPassword.startsWith("#PWD_")) return rawPassword
        val epochSec = System.currentTimeMillis() / 1000L
        return "#PWD_BROWSER:0:$epochSec:$rawPassword"
    }

    internal fun parseGraphFeedResponse(root: JSONObject): List<FeedPost> {
        val data = root.optJSONObject("data") ?: root
        val viewer = data.optJSONObject("viewer")
        val edges = viewer?.optJSONObject("news_feed")?.optJSONArray("edges")
            ?: data.optJSONObject("news_feed")?.optJSONArray("edges")
            ?: data.optJSONObject("feed_units")?.optJSONArray("edges")
            ?: data.optJSONArray("edges")
            ?: data.optJSONArray("posts")
            ?: return emptyList()

        val result = ArrayList<FeedPost>(edges.length())
        for (i in 0 until edges.length()) {
            val edge = edges.optJSONObject(i) ?: continue
            val node = edge.optJSONObject("node") ?: edge
            result += parseFeedPostNode(node, index = i)
        }
        return result
    }

    private fun parseFeedPostNode(node: JSONObject, index: Int): FeedPost {
        val id = node.optString("id")
            .ifBlank { node.optString("post_id") }
            .ifBlank { "gql_post_$index" }

        val actors = node.optJSONArray("actors")
        val actorObj = actors?.optJSONObject(0) ?: node.optJSONObject("author") ?: node.optJSONObject("from")
        val authorId = actorObj?.optString("id")?.ifBlank { "author_$index" } ?: "author_$index"
        val authorName = actorObj?.optString("name")?.ifBlank { "Facebook User" } ?: "Facebook User"
        val authorAvatarUrl = actorObj?.optJSONObject("profile_picture")?.optString("uri")
            ?.takeIf { it.isNotBlank() }
            ?: actorObj?.optString("avatar_url")?.takeIf { it.isNotBlank() }

        val text = node.optJSONObject("message")?.optString("text")
            ?: node.optString("message")
                .takeIf { !it.startsWith("{") }
            ?: node.optString("text")

        val attachments = node.optJSONArray("attachments")
        val firstAttachment = attachments?.optJSONObject(0)
        val mediaObj = firstAttachment?.optJSONObject("media")
        val mediaImageUrl = mediaObj?.optJSONObject("image")?.optString("uri")?.takeIf { it.isNotBlank() }
            ?: mediaObj?.optString("image_url")?.takeIf { it.isNotBlank() }
            ?: node.optString("media_image_url").takeIf { it.isNotBlank() }
        val linkTitle = firstAttachment?.optString("title")?.takeIf { it.isNotBlank() }
            ?: firstAttachment?.optJSONObject("target")?.optString("name")?.takeIf { it.isNotBlank() }
        val linkUrl = firstAttachment?.optString("url")?.takeIf { it.isNotBlank() }
            ?: node.optString("link_url").takeIf { it.isNotBlank() }
        val ctaLabel = node.optString("cta_label").takeIf { it.isNotBlank() }
            ?: firstAttachment?.optJSONObject("action_links")?.optString("title")?.takeIf { it.isNotBlank() }

        val feedback = node.optJSONObject("feedback")
        val likeCount = feedback?.optJSONObject("reactors")?.optInt("count", 0)
            ?: node.optInt("like_count", 0)
        val shareCount = feedback?.optJSONObject("share_count")?.optInt("count", 0)
            ?: feedback?.optInt("reshares_count", 0)
            ?: node.optInt("share_count", 0)
        val commentsList = parseComments(feedback?.optJSONObject("comments")?.optJSONArray("nodes"))

        val metadata = extractPostMetadata(node)
        val uiSignals = extractPostUiSignals(node, metadata, ctaLabel)

        val timestampLabel = node.optString("timestamp_label")
            .ifBlank { if (metadata.isSponsored || metadata.hasSponsoredData) "Sponsored" else "Just now" }

        val groupObj = node.optJSONObject("to") ?: node.optJSONObject("target_group")
        val groupId = groupObj?.optString("id")?.takeIf { it.isNotBlank() }
        val groupName = groupObj?.optString("name")?.takeIf { it.isNotBlank() }

        return FeedPost(
            id = id,
            authorId = authorId,
            authorName = authorName,
            authorInitials = initialsFor(authorName),
            authorAvatarColorHex = avatarColorFor(authorId),
            authorAvatarUrl = authorAvatarUrl,
            isVerifiedAuthor = actorObj?.optBoolean("is_verified", false) ?: false,
            groupId = groupId,
            groupName = groupName,
            timestampLabel = timestampLabel,
            privacyLabel = node.optString("privacy_label", "Public"),
            text = text,
            mediaImageUrl = mediaImageUrl,
            linkTitle = linkTitle,
            linkUrl = linkUrl,
            ctaLabel = ctaLabel,
            reactionCounts = if (likeCount > 0) mapOf(ReactionType.LIKE to likeCount) else emptyMap(),
            comments = commentsList,
            shareCount = shareCount,
            metadata = metadata,
            uiSignals = uiSignals
        )
    }

    internal fun parseMbasicFeedHtml(html: String): List<FeedPost> {
        val articles = ARTICLE_REGEX.findAll(html).toList()
        val posts = ArrayList<FeedPost>(articles.size)

        for ((index, match) in articles.withIndex()) {
            val attrs = match.groupValues[1]
            val innerHtml = match.groupValues[2]

            val idAttr = extractAttrValue(ATTR_ID_REGEX, attrs)
                ?.takeIf { it.isNotBlank() }
                ?: "mbasic_post_$index"

            val dataFtRaw = extractAttrValue(ATTR_DATA_FT_REGEX, attrs)
            val dataFtJson = parseDataFtJson(dataFtRaw)

            val authorName = AUTHOR_LINK_REGEX.find(innerHtml)?.groupValues?.getOrNull(1)
                ?.let { stripHtml(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Facebook Member"

            val paragraphs = PARAGRAPH_REGEX.findAll(innerHtml)
                .map { stripHtml(it.groupValues[1]) }
                .filter { it.isNotBlank() }
                .toList()
            val bodyText = if (paragraphs.isNotEmpty()) {
                paragraphs.joinToString("\n")
            } else {
                stripHtml(innerHtml).take(400)
            }

            val imgUrl = extractAttrValue(IMG_SRC_REGEX, innerHtml)
                ?.let { unescapeHtml(it) }
                ?.takeIf { it.startsWith("http") }

            val timeLabel = ABBR_REGEX.find(innerHtml)?.groupValues?.getOrNull(1)
                ?.let { stripHtml(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Recently"

            val hasSponsoredText = innerHtml.contains(">Sponsored<", ignoreCase = true) ||
                innerHtml.contains(">Được tài trợ<", ignoreCase = true) ||
                dataFtJson?.optBoolean("is_sponsored", false) == true ||
                dataFtJson?.has("sponsored_data") == true ||
                !dataFtJson?.optString("ad_id").isNullOrBlank() ||
                !dataFtJson?.optString("ei").isNullOrBlank()

            val adId = dataFtJson?.optString("ad_id")?.takeIf { it.isNotBlank() }
            val eiToken = dataFtJson?.optString("ei")?.takeIf { it.isNotBlank() }

            val metadata = PostMetadata(
                isSponsored = hasSponsoredText,
                hasSponsoredData = dataFtJson?.has("sponsored_data") == true,
                adId = adId,
                adClientToken = eiToken
            )
            val uiSignals = PostUiSignals(
                hasSponsoredBadge = hasSponsoredText
            )

            posts += FeedPost(
                id = idAttr,
                authorId = "mbasic_${abs(authorName.hashCode())}",
                authorName = authorName,
                authorInitials = initialsFor(authorName),
                authorAvatarColorHex = avatarColorFor(authorName),
                timestampLabel = if (hasSponsoredText) "Sponsored" else timeLabel,
                text = bodyText,
                mediaImageUrl = imgUrl,
                metadata = metadata,
                uiSignals = uiSignals
            )
        }
        return posts
    }

    private fun parseStoriesResponse(root: JSONObject): List<StoryBucket> {
        val data = root.optJSONObject("data") ?: root
        val viewer = data.optJSONObject("viewer")
        val edges = viewer?.optJSONObject("stories")?.optJSONArray("edges")
            ?: data.optJSONArray("buckets")
            ?: data.optJSONArray("edges")
            ?: return emptyList()

        val result = ArrayList<StoryBucket>(edges.length())
        for (i in 0 until edges.length()) {
            val edge = edges.optJSONObject(i) ?: continue
            val node = edge.optJSONObject("node") ?: edge
            val owner = node.optJSONObject("owner") ?: node.optJSONObject("author")
            val authorName = owner?.optString("name")?.ifBlank { "Friend" } ?: "Friend"
            val authorId = owner?.optString("id")?.ifBlank { "story_author_$i" } ?: "story_author_$i"

            val slidesArray = node.optJSONArray("slides")
                ?: node.optJSONObject("unified_stories")?.optJSONArray("edges")
                ?: JSONArray()
            val slides = ArrayList<StorySlide>()
            for (s in 0 until slidesArray.length()) {
                val slideObj = slidesArray.optJSONObject(s)?.let { it.optJSONObject("node") ?: it } ?: continue
                slides += StorySlide(
                    id = slideObj.optString("id").ifBlank { "slide_${i}_$s" },
                    textOverlay = slideObj.optString("text_overlay")
                        .ifBlank { slideObj.optJSONObject("message")?.optString("text").orEmpty() },
                    backgroundColorHex = 0xFF1C2B33,
                    imageUrl = slideObj.optString("image_url").takeIf { it.isNotBlank() },
                    timestampLabel = slideObj.optString("timestamp_label", "1h")
                )
            }
            if (slides.isEmpty()) {
                slides += StorySlide(
                    id = "slide_${i}_0",
                    textOverlay = node.optString("text_overlay"),
                    backgroundColorHex = 0xFF1C2B33,
                    timestampLabel = "1h"
                )
            }
            val metadata = extractPostMetadata(node)
            val uiSignals = extractPostUiSignals(node, metadata, node.optString("cta_label").takeIf { it.isNotBlank() })
            result += StoryBucket(
                id = node.optString("id").ifBlank { "story_$i" },
                authorId = authorId,
                authorName = authorName,
                authorInitials = initialsFor(authorName),
                authorAvatarColorHex = avatarColorFor(authorId),
                isViewerStory = node.optBoolean("is_viewer_story", false),
                isSeen = node.optBoolean("is_seen", false),
                slides = slides,
                metadata = metadata,
                uiSignals = uiSignals
            )
        }
        return result
    }

    private fun parseReelsResponse(root: JSONObject): List<ReelItem> {
        val data = root.optJSONObject("data") ?: root
        val viewer = data.optJSONObject("viewer")
        val edges = viewer?.optJSONObject("reels")?.optJSONArray("edges")
            ?: data.optJSONArray("reels")
            ?: data.optJSONArray("items")
            ?: data.optJSONArray("edges")
            ?: return emptyList()

        val result = ArrayList<ReelItem>(edges.length())
        for (i in 0 until edges.length()) {
            val edge = edges.optJSONObject(i) ?: continue
            val node = edge.optJSONObject("node") ?: edge
            val creator = node.optJSONObject("creator") ?: node.optJSONObject("author")
            val creatorName = creator?.optString("name")?.ifBlank { "Creator" } ?: "Creator"
            val creatorId = creator?.optString("id")?.ifBlank { "creator_$i" } ?: "creator_$i"
            val metadata = extractPostMetadata(node)
            val uiSignals = extractPostUiSignals(node, metadata, node.optString("cta_label").takeIf { it.isNotBlank() })

            result += ReelItem(
                id = node.optString("id").ifBlank { "reel_$i" },
                creatorId = creatorId,
                creatorName = creatorName,
                creatorInitials = initialsFor(creatorName),
                creatorAvatarColorHex = avatarColorFor(creatorId),
                caption = node.optString("caption").ifBlank { node.optJSONObject("message")?.optString("text").orEmpty() },
                audioTitle = node.optString("audio_title", "Original audio"),
                videoUrl = node.optString("video_url").takeIf { it.isNotBlank() },
                previewColorHex = 0xFF1C2B33,
                durationSeconds = node.optInt("duration_seconds", 20),
                likeCount = node.optInt("like_count", 0),
                commentCount = node.optInt("comment_count", 0),
                shareCount = node.optInt("share_count", 0),
                isLikedByViewer = node.optBoolean("is_liked_by_viewer", false),
                metadata = metadata,
                uiSignals = uiSignals
            )
        }
        return result
    }

    private fun parseSearchResponse(root: JSONObject, query: String): SearchResults {
        val data = root.optJSONObject("data") ?: root
        val peopleArr = data.optJSONArray("people") ?: JSONArray()
        val people = ArrayList<UserProfile>(peopleArr.length())
        for (i in 0 until peopleArr.length()) {
            val obj = peopleArr.optJSONObject(i) ?: continue
            people += parseUserProfile(obj, fallbackId = "person_$i")
        }

        val postsArr = data.optJSONArray("posts") ?: JSONArray()
        val posts = ArrayList<FeedPost>(postsArr.length())
        for (i in 0 until postsArr.length()) {
            val obj = postsArr.optJSONObject(i) ?: continue
            posts += parseFeedPostNode(obj, index = i)
        }

        val groupsArr = data.optJSONArray("groups") ?: JSONArray()
        val groups = ArrayList<GroupInfo>(groupsArr.length())
        for (i in 0 until groupsArr.length()) {
            val obj = groupsArr.optJSONObject(i) ?: continue
            groups += parseGroupObj(obj, index = i)
        }

        return SearchResults(query = query, people = people, posts = posts, groups = groups)
    }

    private fun parseNotificationsResponse(root: JSONObject): List<NotificationItem> {
        val data = root.optJSONObject("data") ?: root
        val edges = data.optJSONObject("viewer")
            ?.optJSONObject("notifications")
            ?.optJSONArray("edges")
            ?: data.optJSONArray("notifications")
            ?: data.optJSONArray("edges")
            ?: return emptyList()

        val result = ArrayList<NotificationItem>(edges.length())
        for (i in 0 until edges.length()) {
            val edge = edges.optJSONObject(i) ?: continue
            val node = edge.optJSONObject("node") ?: edge
            val actorName = node.optString("actor_name").ifBlank { "Friend" }
            val kindStr = node.optString("kind", "REACTION").uppercase()
            val kind = runCatching { NotificationKind.valueOf(kindStr) }.getOrDefault(NotificationKind.REACTION)
            result += NotificationItem(
                id = node.optString("id").ifBlank { "notif_$i" },
                kind = kind,
                actorName = actorName,
                actorInitials = initialsFor(actorName),
                actorAvatarColorHex = avatarColorFor(actorName),
                message = node.optString("message"),
                timestampLabel = node.optString("timestamp_label", "1h"),
                isRead = node.optBoolean("is_read", false),
                targetPostId = node.optString("target_post_id").takeIf { it.isNotBlank() },
                targetGroupId = node.optString("target_group_id").takeIf { it.isNotBlank() },
                targetUserId = node.optString("target_user_id").takeIf { it.isNotBlank() }
            )
        }
        return result
    }

    private fun parseGroupsResponse(root: JSONObject): List<GroupInfo> {
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONObject("viewer")?.optJSONObject("groups")?.optJSONArray("edges")
            ?: data.optJSONArray("groups")
            ?: data.optJSONArray("edges")
            ?: return emptyList()

        val result = ArrayList<GroupInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val node = item.optJSONObject("node") ?: item
            result += parseGroupObj(node, index = i)
        }
        return result
    }

    private fun parseGroupObj(obj: JSONObject, index: Int): GroupInfo {
        val id = obj.optString("id").ifBlank { "group_$index" }
        return GroupInfo(
            id = id,
            name = obj.optString("name").ifBlank { "Community Group" },
            category = obj.optString("category", "Community"),
            memberCountLabel = obj.optString("member_count_label", "1.2K members"),
            coverColorHex = avatarColorFor(id),
            description = obj.optString("description"),
            isJoined = obj.optBoolean("is_joined", false)
        )
    }

    private fun parseUserProfile(obj: JSONObject, fallbackId: String): UserProfile {
        val id = obj.optString("id").ifBlank { fallbackId }
        val name = obj.optString("name").ifBlank { "Facebook User" }
        val avatarUrl = obj.optJSONObject("picture")
            ?.optJSONObject("data")
            ?.optString("url")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optJSONObject("profile_picture")?.optString("uri")?.takeIf { it.isNotBlank() }
            ?: obj.optString("avatar_url").takeIf { it.isNotBlank() }

        return UserProfile(
            id = id,
            name = name,
            avatarColorHex = avatarColorFor(id),
            avatarInitials = initialsFor(name),
            avatarUrl = avatarUrl,
            coverUrl = obj.optString("cover_url").takeIf { it.isNotBlank() },
            bio = obj.optString("bio"),
            workplace = obj.optString("workplace"),
            city = obj.optString("city"),
            friendsCount = obj.optInt("friends_count", 0),
            mutualFriendsCount = obj.optInt("mutual_friends_count", 0),
            isFriend = obj.optBoolean("is_friend", false)
        )
    }

    private fun parseComments(nodes: JSONArray?): List<CommentItem> {
        if (nodes == null) return emptyList()
        val list = ArrayList<CommentItem>(nodes.length())
        for (i in 0 until nodes.length()) {
            val node = nodes.optJSONObject(i) ?: continue
            val author = node.optJSONObject("author")
            val authorName = author?.optString("name")?.ifBlank { "User" } ?: "User"
            val authorId = author?.optString("id")?.ifBlank { "cmt_u_$i" } ?: "cmt_u_$i"
            list += CommentItem(
                id = node.optString("id").ifBlank { "cmt_$i" },
                authorId = authorId,
                authorName = authorName,
                authorInitials = initialsFor(authorName),
                authorAvatarColorHex = avatarColorFor(authorId),
                text = node.optJSONObject("body")?.optString("text") ?: node.optString("text"),
                timestampLabel = node.optString("timestamp_label", "1h"),
                likeCount = node.optInt("like_count", 0),
                isLikedByViewer = node.optBoolean("is_liked_by_viewer", false),
                isViewerAuthor = node.optBoolean("is_viewer_author", false),
                parentCommentId = node.optString("parent_comment_id").takeIf { it.isNotBlank() }
            )
        }
        return list
    }

    private fun extractPostMetadata(node: JSONObject): PostMetadata {
        val sponsoredObj = node.optJSONObject("sponsored_data") ?: node.optJSONObject("SponsoredData")
        val hasSponsoredData = sponsoredObj != null ||
            (node.has("sponsored_data") && !node.isNull("sponsored_data")) ||
            (node.has("SponsoredData") && !node.isNull("SponsoredData"))

        val adId = nonBlank(node, "ad_id")
            ?: nonBlank(node, "ad_id_str")
            ?: nonBlank(sponsoredObj, "ad_id")
            ?: nonBlank(sponsoredObj, "ad_id_str")
        val adGroupId = nonBlank(node, "adgroup_id") ?: nonBlank(sponsoredObj, "adgroup_id")
        val campaignId = nonBlank(node, "campaign_id") ?: nonBlank(sponsoredObj, "campaign_id")
        val adClientToken = nonBlank(node, "ad_client_token")
            ?: nonBlank(node, "client_token")
            ?: nonBlank(node, "ad_impression_client_token")
            ?: nonBlank(sponsoredObj, "client_token")
            ?: nonBlank(sponsoredObj, "ad_client_token")

        val isSponsored = node.optBoolean("is_sponsored", false) ||
            node.optBoolean("is_sponsored_content", false) ||
            hasSponsoredData
        val isSponsoredStory = node.optBoolean("is_sponsored_story", false)
        val isBoostedPost = node.optBoolean("boosted_post", false) || node.optBoolean("is_boosted_post", false)
        val isPaidPartnership = node.optBoolean("paid_partnership", false) || node.optBoolean("is_paid_partnership", false)
        val commercialUnit = nonBlank(node, "commercial_unit") ?: nonBlank(node, "commercial_unit_type")
        val ctaType = nonBlank(node, "cta_type")
        val trackingCount = node.optJSONArray("tracking_nodes")?.length() ?: 0
        val externalDomain = nonBlank(node, "external_domain")

        return PostMetadata(
            isSponsored = isSponsored,
            isSponsoredStory = isSponsoredStory,
            hasSponsoredData = hasSponsoredData,
            adId = adId,
            adGroupId = adGroupId,
            campaignId = campaignId,
            adClientToken = adClientToken,
            isBoostedPost = isBoostedPost,
            isPaidPartnership = isPaidPartnership,
            commercialUnitType = commercialUnit,
            ctaType = ctaType,
            trackingNodesCount = trackingCount,
            externalDomain = externalDomain
        )
    }

    private fun extractPostUiSignals(
        node: JSONObject,
        metadata: PostMetadata,
        ctaLabel: String?
    ): PostUiSignals {
        val sponsoredLabel = nonBlank(node, "sponsored_label")
        return PostUiSignals(
            hasSponsoredBadge = node.optBoolean("has_sponsored_badge", false) ||
                !sponsoredLabel.isNullOrBlank() ||
                metadata.isSponsored,
            hasObfuscatedBadge = node.optBoolean("has_obfuscated_badge", false),
            hasPaidPartnershipLabel = node.optBoolean("has_paid_partnership_label", false) ||
                metadata.isPaidPartnership,
            hasCtaFooterButton = node.optBoolean("has_cta_footer_button", false) ||
                !ctaLabel.isNullOrBlank() ||
                !metadata.ctaType.isNullOrBlank(),
            hasAdChoicesMenu = node.optBoolean("has_ad_choices_menu", false) ||
                node.optBoolean("hide_ad", false) ||
                metadata.hasSponsoredData,
            hasExternalShopCard = node.optBoolean("has_external_shop_card", false),
            hasLeadGenFormCard = node.optBoolean("has_lead_gen_form_card", false),
            isMidCardAdSlot = node.optBoolean("is_mid_card_ad_slot", false)
        )
    }

    private fun extractCookiesFromAuthJson(json: JSONObject, uid: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val cookiesArr = json.optJSONArray("session_cookies")
        if (cookiesArr != null) {
            for (i in 0 until cookiesArr.length()) {
                val item = cookiesArr.optJSONObject(i) ?: continue
                val name = item.optString("name")
                val value = item.optString("value")
                if (name.isNotBlank() && value.isNotBlank()) {
                    map[name] = value
                }
            }
        }
        if (uid.isNotBlank() && uid != "me" && !map.containsKey("c_user")) {
            map["c_user"] = uid
        }
        return map
    }

    private fun extractErrorCode(json: JSONObject, httpStatus: Int): Int {
        if (json.has("error_code")) return json.optInt("error_code", httpStatus)
        val errObj = json.optJSONObject("error")
        if (errObj != null && errObj.has("code")) return errObj.optInt("code", httpStatus)
        val errorsArr = json.optJSONArray("errors")
        if (errorsArr != null && errorsArr.length() > 0) {
            val first = errorsArr.optJSONObject(0)
            if (first != null && first.has("code")) return first.optInt("code", httpStatus)
        }
        return httpStatus
    }

    private fun extractErrorSubcode(json: JSONObject): Int {
        if (json.has("error_subcode")) return json.optInt("error_subcode", 0)
        val errObj = json.optJSONObject("error")
        if (errObj != null && errObj.has("error_subcode")) return errObj.optInt("error_subcode", 0)
        return 0
    }

    private fun extractErrorMessage(json: JSONObject, httpStatus: Int): String {
        val errObj = json.optJSONObject("error")
        if (errObj != null) {
            val msg = errObj.optString("message")
            if (msg.isNotBlank()) return msg
        }
        val msg = json.optString("error_msg").ifBlank { json.optString("message") }
        if (msg.isNotBlank()) return msg
        val errorsArr = json.optJSONArray("errors")
        if (errorsArr != null && errorsArr.length() > 0) {
            val firstMsg = errorsArr.optJSONObject(0)?.optString("message").orEmpty()
            if (firstMsg.isNotBlank()) return firstMsg
        }
        return "Request failed (HTTP $httpStatus)"
    }

    private fun parseErrorData(json: JSONObject): JSONObject {
        val raw = json.opt("error_data")
        return when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
            else -> json.optJSONObject("error")?.optJSONObject("error_data") ?: JSONObject()
        }
    }

    private fun extractAttrValue(regex: Regex, input: String): String? {
        val match = regex.find(input) ?: return null
        return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
    }

    private fun parseDataFtJson(raw: String?): JSONObject? {
        if (raw.isNullOrBlank()) return null
        return runCatching { JSONObject(unescapeHtml(raw)) }.getOrNull()
    }

    private fun nonBlank(obj: JSONObject?, key: String): String? {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun formatCookieHeader(cookies: Map<String, String>): String {
        return cookies.entries.joinToString("; ") { (k, v) -> "$k=$v" }
    }

    private fun computeKatanaSignature(sortedParams: TreeMap<String, String>): String {
        val payload = buildString {
            for ((k, v) in sortedParams) {
                append(k).append('=').append(v)
            }
            append(KATANA_CLIENT_SECRET)
        }
        val digest = MessageDigest.getInstance("MD5").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun buildViewerProfile(id: String, name: String, avatarUrl: String?): UserProfile {
        return UserProfile(
            id = id,
            name = name,
            avatarColorHex = avatarColorFor(id),
            avatarInitials = initialsFor(name),
            avatarUrl = avatarUrl,
            isFriend = true
        )
    }

    private fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "FB"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    private fun avatarColorFor(seed: String): Long {
        val palette = longArrayOf(
            0xFF1877F2,
            0xFF0A78BE,
            0xFF31A24C,
            0xFF6B5CE7,
            0xFFD97706,
            0xFF0F766E
        )
        return palette[abs(seed.hashCode()) % palette.size]
    }

    private fun stripHtml(raw: String): String {
        return unescapeHtml(HTML_TAG_REGEX.replace(raw, " "))
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun isRealMetaWebHost(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("facebook.com") &&
            !lower.contains("127.0.0.1") &&
            !lower.contains("localhost")
    }

    internal fun normalizeCookieFieldValue(rawKey: String, rawValue: String): String {
        val key = rawKey.trim().lowercase()
        var cleaned = rawValue.trim()
            .trim('"', '\'')
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .trim()
        val prefix = "$key="
        if (cleaned.lowercase().startsWith(prefix)) {
            cleaned = cleaned.substring(prefix.length).trim().trim('"', '\'')
        }
        return when (key) {
            "c_user" -> cleaned.filter { it.isDigit() }.ifBlank { cleaned }
            "xs" -> {
                val noSpaces = cleaned.replace(" ", "")
                if (noSpaces.contains(':') && !noSpaces.contains("%3A", ignoreCase = true)) {
                    noSpaces.replace(":", "%3A")
                } else {
                    noSpaces
                }
            }
            "datr", "fr", "sb" -> cleaned.replace(" ", "")
            else -> cleaned
        }
    }

    private fun buildCandidateCookieSets(cookies: Map<String, String>): List<Map<String, String>> {
        val candidates = ArrayList<Map<String, String>>(2)
        val cUser = cookies["c_user"].orEmpty()
        // If user accidentally copied 14 digits starting with '000' (missing leading '1' from 15-digit '1000...' UID),
        // try the repaired '1000...' UID first so we don't burn a failed request, then fall back to raw input.
        if (cUser.length == 14 && cUser.startsWith("000") && cUser.all { it.isDigit() }) {
            val repaired = LinkedHashMap(cookies)
            repaired["c_user"] = "1$cUser"
            candidates += repaired
        }
        candidates += cookies
        return candidates
    }

    private fun executeSecondaryWebGetOrNull(url: String, session: AuthSession.Authenticated): String? {
        return try {
            executeWebGet(url, session)
        } catch (e: CheckpointRequiredException) {
            throw e
        } catch (_: SessionExpiredException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun <T> getFreshCached(
        entry: CachedCometEntry<T>?,
        userId: String,
        ttlMs: Long
    ): T? {
        val current = entry ?: return null
        if (current.userId != userId) return null
        if (System.currentTimeMillis() - current.timestampMs > ttlMs) return null
        return current.value
    }

    private fun getFreshHomeBundle(userId: String): CometSjsParser.CometPageBundle? {
        return getFreshCached(cachedHomeBundle, userId, HOME_BUNDLE_CACHE_TTL_MS)
    }

    private fun mergeCookieProfile(
        base: UserProfile?,
        primary: UserProfile?,
        secondary: UserProfile?,
        fallbackId: String
    ): UserProfile {
        val candidates = listOfNotNull(primary, secondary, base)
        val bestName = candidates.map { it.name }
            .firstOrNull { it.isNotBlank() && it != "Facebook User" }
            ?: base?.name
            ?: "Facebook User"
        val resolvedId = primary?.id?.takeIf { it.isNotBlank() }
            ?: secondary?.id?.takeIf { it.isNotBlank() }
            ?: base?.id?.takeIf { it.isNotBlank() }
            ?: fallbackId

        return UserProfile(
            id = resolvedId,
            name = bestName,
            avatarColorHex = avatarColorFor(resolvedId),
            avatarInitials = initialsFor(bestName),
            avatarUrl = primary?.avatarUrl ?: secondary?.avatarUrl ?: base?.avatarUrl,
            coverColorHex = primary?.coverColorHex ?: base?.coverColorHex ?: 0xFF1877F2,
            coverUrl = primary?.coverUrl ?: secondary?.coverUrl ?: base?.coverUrl,
            bio = primary?.bio?.takeIf { it.isNotBlank() }
                ?: secondary?.bio?.takeIf { it.isNotBlank() }
                ?: base?.bio.orEmpty(),
            workplace = primary?.workplace?.takeIf { it.isNotBlank() }
                ?: secondary?.workplace?.takeIf { it.isNotBlank() }
                ?: base?.workplace.orEmpty(),
            city = primary?.city?.takeIf { it.isNotBlank() }
                ?: secondary?.city?.takeIf { it.isNotBlank() }
                ?: base?.city.orEmpty(),
            friendsCount = maxOf(
                primary?.friendsCount ?: 0,
                secondary?.friendsCount ?: 0,
                base?.friendsCount ?: 0
            ),
            isFriend = true
        )
    }

    private fun normalizeTimelineAuthor(posts: List<FeedPost>, viewer: UserProfile): List<FeedPost> {
        return posts.map { p ->
            if (p.authorId == viewer.id || p.authorName.equals(viewer.name, ignoreCase = true)) {
                p.copy(
                    authorId = viewer.id,
                    authorName = viewer.name,
                    authorInitials = viewer.avatarInitials,
                    authorAvatarColorHex = viewer.avatarColorHex,
                    authorAvatarUrl = p.authorAvatarUrl ?: viewer.avatarUrl
                )
            } else {
                p
            }
        }
    }

    private fun unescapeHtml(raw: String): String {
        return raw
            .replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }

    companion object {
        const val DEFAULT_API_BASE_URL = "https://b-api.facebook.com"
        const val DEFAULT_GRAPH_BASE_URL = "https://b-graph.facebook.com"
        const val DEFAULT_WEB_BASE_URL = "https://m.facebook.com"
        const val DEFAULT_REQUEST_PACE_DELAY_MS = 350L

        const val CHROME_MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val CHROME_DESKTOP_WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val KATANA_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A.240805.005) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 " +
                "[FBAN/FB4A;FBAV/589.0.0.103.55;FBPN/com.facebook.katana;FBLC/en_US;FBBV/707827228;" +
                "FBCR/;FBMF/Google;FBBD/google;FBDV/Pixel 8;FBSV/14;FBCA/arm64-v8a:null;" +
                "FBDM/{density=2.625,width=1080,height=2400};FB_FW/1;]"

        private const val DEFAULT_WEB_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
        private const val MAX_SAFE_WEB_REDIRECTS = 6
        private const val HOME_BUNDLE_CACHE_TTL_MS = 20_000L
        private const val SECONDARY_TAB_CACHE_TTL_MS = 90_000L

        private const val KATANA_API_KEY = "882a8490361da98702bf97a021ddc14d"
        private const val KATANA_CLIENT_SECRET = "62f8ce9f74b12f84c123cc23437a4a32"

        private val ARTICLE_REGEX = Regex(
            "<article\\b([^>]*)>(.*?)</article>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val ATTR_ID_REGEX = Regex(
            """\bid\s*=\s*(?:'([^']*)'|"([^"]*)")""",
            RegexOption.IGNORE_CASE
        )
        private val ATTR_DATA_FT_REGEX = Regex(
            """\bdata-ft\s*=\s*(?:'([^']*)'|"([^"]*)")""",
            RegexOption.IGNORE_CASE
        )
        private val AUTHOR_LINK_REGEX = Regex("<(?:h3|strong)[^>]*>\\s*<a[^>]*>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val PARAGRAPH_REGEX = Regex("<p[^>]*>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val IMG_SRC_REGEX = Regex(
            """<img\b[^>]*\bsrc\s*=\s*(?:'([^']*)'|"([^"]*)")""",
            RegexOption.IGNORE_CASE
        )
        private val ABBR_REGEX = Regex("<abbr[^>]*>(.*?)</abbr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val TITLE_REGEX = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .followSslRedirects(false)
                .addInterceptor(AdNetworkInterceptor())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
