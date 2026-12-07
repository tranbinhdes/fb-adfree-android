package com.fb.adfree.data

import com.fb.adfree.ai.AdModelAdaptationStore
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.CheckpointRequiredException
import com.fb.adfree.network.FacebookGateway
import com.fb.adfree.network.LoginResult
import com.fb.adfree.network.RealFacebookGateway
import com.fb.adfree.network.SecretRedactor
import com.fb.adfree.network.SessionExpiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class FacebookRepository(
    private val gateway: FacebookGateway = RealFacebookGateway(),
    private val sessionStore: SessionStore,
    private val diskCacheStore: DiskCacheStore,
    private val aiAdFilter: LocalAiAdFilter = LocalAiAdFilter(OnDeviceAdClassifier.defaultEmbedded()),
    private val seedDataSource: LocalSeedDataSource = LocalSeedDataSource(),
    private val adaptationStore: AdModelAdaptationStore? = null
) {

    private val _sessionState = MutableStateFlow<AuthSession>(AuthSession.LoggedOut)
    val sessionState: StateFlow<AuthSession> = _sessionState.asStateFlow()

    private val _savedAccounts = MutableStateFlow<List<SavedAccount>>(emptyList())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    private val _isOfflineBannerVisible = MutableStateFlow(false)
    val isOfflineBannerVisible: StateFlow<Boolean> = _isOfflineBannerVisible.asStateFlow()

    private val _isCheckpointTripped = MutableStateFlow(false)
    val isCheckpointTripped: StateFlow<Boolean> = _isCheckpointTripped.asStateFlow()

    private val _checkpointMessage = MutableStateFlow<String?>(null)
    val checkpointMessage: StateFlow<String?> = _checkpointMessage.asStateFlow()

    private val _adShieldStats = MutableStateFlow(AdShieldStats())
    val adShieldStats: StateFlow<AdShieldStats> = _adShieldStats.asStateFlow()

    private val _feedPosts = MutableStateFlow<List<FeedPost>>(emptyList())
    val feedPosts: StateFlow<List<FeedPost>> = _feedPosts.asStateFlow()

    private val _stories = MutableStateFlow<List<StoryBucket>>(emptyList())
    val stories: StateFlow<List<StoryBucket>> = _stories.asStateFlow()

    private val _reels = MutableStateFlow<List<ReelItem>>(emptyList())
    val reels: StateFlow<List<ReelItem>> = _reels.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _groups = MutableStateFlow<List<GroupInfo>>(emptyList())
    val groups: StateFlow<List<GroupInfo>> = _groups.asStateFlow()

    private val _viewerProfile = MutableStateFlow(seedDataSource.defaultViewerProfile())
    val viewerProfile: StateFlow<UserProfile> = _viewerProfile.asStateFlow()

    private val knownProfiles = ConcurrentHashMap<String, UserProfile>().apply {
        putAll(seedDataSource.seedProfiles())
    }

    private val resolvedClassifier: OnDeviceAdClassifier? = extractClassifier(aiAdFilter)
    private val effectiveAdaptationStore: AdModelAdaptationStore =
        adaptationStore ?: AdModelAdaptationStore(diskCacheStore.storageDir)

    val aiAdFilterInstance: LocalAiAdFilter
        get() = aiAdFilter

    init {
        resolvedClassifier?.let { classifier ->
            effectiveAdaptationStore.loadInto(classifier)
            _adShieldStats.value = _adShieldStats.value.copy(
                learnedSamplesCount = classifier.learnedCount()
            )
        }
        val persisted = sessionStore.loadSession()
        _sessionState.value = persisted
        _savedAccounts.value = sessionStore.loadSavedAccounts()
        val initKey = SavedAccount.keyForSession(persisted)
        when (persisted) {
            is AuthSession.Authenticated -> {
                _viewerProfile.value = persisted.viewer
                knownProfiles[persisted.viewer.id] = persisted.viewer
                (diskCacheStore.loadSnapshot(initKey) ?: diskCacheStore.loadSnapshot())?.let { applySnapshot(it) }
            }

            AuthSession.LoggedOut -> Unit
        }
    }

    suspend fun loginWithCredentials(email: String, password: String): LoginResult {
        val result = gateway.loginWithCredentials(email, password)
        when (result) {
            is LoginResult.Success -> onAuthenticated(result.session)
            is LoginResult.CheckpointRequired -> tripCheckpointAndClearSession(result.message)
            else -> Unit
        }
        return result
    }

    suspend fun loginWithTwoFactor(
        email: String,
        password: String,
        code: String,
        firstFactor: String
    ): LoginResult {
        val result = gateway.loginWithTwoFactorCode(email, password, code, firstFactor)
        when (result) {
            is LoginResult.Success -> onAuthenticated(result.session)
            is LoginResult.CheckpointRequired -> tripCheckpointAndClearSession(result.message)
            else -> Unit
        }
        return result
    }

    suspend fun loginWithSessionCookie(cookieOrToken: String): LoginResult {
        val result = gateway.loginWithSessionCookie(cookieOrToken)
        when (result) {
            is LoginResult.Success -> onAuthenticated(result.session)
            is LoginResult.CheckpointRequired -> tripCheckpointAndClearSession(result.message)
            else -> Unit
        }
        return result
    }

    suspend fun switchToAccount(accountKey: String, refreshViaGateway: Boolean = true): Boolean {
        val target = sessionStore.loadAccountSession(accountKey) ?: return false
        return when (target) {
            AuthSession.LoggedOut -> false
            is AuthSession.Authenticated -> {
                _isCheckpointTripped.value = false
                _checkpointMessage.value = null
                _isOfflineBannerVisible.value = false
                _feedPosts.value = emptyList()
                _stories.value = emptyList()
                _reels.value = emptyList()
                _notifications.value = emptyList()
                _groups.value = emptyList()

                sessionStore.saveSession(target)
                _savedAccounts.value = sessionStore.loadSavedAccounts()
                _sessionState.value = target
                _viewerProfile.value = target.viewer
                knownProfiles[target.viewer.id] = target.viewer

                diskCacheStore.loadSnapshot(accountKey)?.let { applySnapshot(it) }
                if (refreshViaGateway) {
                    refreshAll()
                }
                true
            }
        }
    }

    fun updateLiveWebAdShieldStats(stats: AdShieldStats) {
        val learned = resolvedClassifier?.learnedCount() ?: stats.learnedSamplesCount
        _adShieldStats.value = stats.copy(learnedSamplesCount = learned)
    }

    fun upsertWebSessionFromCookies(
        cookies: Map<String, String>,
        allowAccountSwitch: Boolean
    ): Boolean {
        val uid = cookies["c_user"]?.trim().orEmpty()
        val xs = cookies["xs"]?.trim().orEmpty()
        if (uid.isBlank() || uid == "0" || xs.isBlank()) return false

        val current = _sessionState.value
        if (!allowAccountSwitch && current is AuthSession.Authenticated && current.userId != uid) {
            return false
        }

        val existingAccountSession = sessionStore.loadAccountSession("fb_$uid") as? AuthSession.Authenticated
        val currentMatch = (current as? AuthSession.Authenticated)?.takeIf { it.userId == uid }
        val baseViewer = currentMatch?.viewer
            ?: existingAccountSession?.viewer
            ?: buildDefaultWebViewer(uid)
        val mergedCookies = LinkedHashMap<String, String>().apply {
            currentMatch?.cookies?.let { putAll(it) }
            existingAccountSession?.cookies?.let { putAll(it) }
            putAll(cookies)
        }
        val mergedToken = currentMatch?.accessToken?.takeIf { it.isNotBlank() }
            ?: existingAccountSession?.accessToken.orEmpty()

        val updated = AuthSession.Authenticated(
            userId = uid,
            accessToken = mergedToken,
            cookies = mergedCookies,
            viewer = baseViewer
        )

        if (currentMatch != null &&
            currentMatch.cookies == mergedCookies &&
            currentMatch.viewer == baseViewer
        ) {
            return false
        }

        _isCheckpointTripped.value = false
        _checkpointMessage.value = null
        _isOfflineBannerVisible.value = false
        sessionStore.saveSession(updated)
        _savedAccounts.value = sessionStore.loadSavedAccounts()
        _sessionState.value = updated
        _viewerProfile.value = baseViewer
        knownProfiles[baseViewer.id] = baseViewer
        return true
    }

    fun syncWebViewerIdentity(userId: String, displayName: String, avatarUrl: String?) {
        val current = _sessionState.value as? AuthSession.Authenticated ?: return
        if (userId.isNotBlank() && userId != current.userId) return
        val cleanName = displayName.trim()
        val nextName = if (cleanName.length >= 2 &&
            !cleanName.equals("Facebook", ignoreCase = true) &&
            !cleanName.equals("Facebook User", ignoreCase = true)
        ) {
            cleanName
        } else {
            current.viewer.name
        }
        val nextInitials = initialsFromDisplayName(nextName)
        val nextAvatar = avatarUrl?.takeIf { it.startsWith("http") } ?: current.viewer.avatarUrl
        if (nextName == current.viewer.name &&
            nextInitials == current.viewer.avatarInitials &&
            nextAvatar == current.viewer.avatarUrl
        ) {
            return
        }
        val updatedViewer = current.viewer.copy(
            name = nextName,
            avatarInitials = nextInitials,
            avatarUrl = nextAvatar
        )
        val updatedSession = current.copy(viewer = updatedViewer)
        _viewerProfile.value = updatedViewer
        knownProfiles[updatedViewer.id] = updatedViewer
        _sessionState.value = updatedSession
        sessionStore.saveSession(updatedSession)
        _savedAccounts.value = sessionStore.loadSavedAccounts()
    }

    private fun buildDefaultWebViewer(uid: String): UserProfile {
        val shortTail = uid.takeLast(4)
        val label = "Facebook · $shortTail"
        return UserProfile(
            id = uid,
            name = label,
            avatarColorHex = 0xFF1877F2,
            avatarInitials = "FB",
            isFriend = true
        )
    }

    private fun initialsFromDisplayName(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "FB"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    suspend fun removeSavedAccount(accountKey: String) {
        val activeKeyBefore = SavedAccount.keyForSession(_sessionState.value)
        val remaining = sessionStore.removeSavedAccount(accountKey)
        diskCacheStore.clear(accountKey)
        _savedAccounts.value = remaining
        if (activeKeyBefore == accountKey) {
            val next = remaining.firstOrNull()
            if (next != null) {
                switchToAccount(next.accountKey)
            } else {
                logout()
            }
        }
    }

    suspend fun logout() {
        val activeKey = SavedAccount.keyForSession(_sessionState.value)
        sessionStore.clearSession()
        if (activeKey != null) {
            diskCacheStore.clear(activeKey)
        }
        diskCacheStore.clear()
        _savedAccounts.value = sessionStore.loadSavedAccounts()
        _sessionState.value = AuthSession.LoggedOut
        _isOfflineBannerVisible.value = false
        _feedPosts.value = emptyList()
        _stories.value = emptyList()
        _reels.value = emptyList()
        _notifications.value = emptyList()
        _groups.value = emptyList()
        _adShieldStats.value = AdShieldStats(
            learnedSamplesCount = resolvedClassifier?.learnedCount() ?: 0
        )
        _viewerProfile.value = seedDataSource.defaultViewerProfile()
    }

    suspend fun resetCheckpointAndLogout() {
        _isCheckpointTripped.value = false
        _checkpointMessage.value = null
        logout()
    }

    suspend fun refreshAll() {
        if (_isCheckpointTripped.value) return
        when (val current = _sessionState.value) {
            AuthSession.LoggedOut -> return
            is AuthSession.Authenticated -> {
                val activeKey = SavedAccount.keyForSession(current)
                if (_feedPosts.value.isEmpty()) {
                    (diskCacheStore.loadSnapshot(activeKey) ?: diskCacheStore.loadSnapshot())?.let { applySnapshot(it) }
                }
                try {
                    val rawFeed = gateway.fetchFeed(current)
                    val rawStories = fetchOrEmpty(current) { gateway.fetchStories(it) }
                    val rawReels = fetchOrEmpty(current) { gateway.fetchReels(it) }
                    val rawNotifications = fetchOrEmpty(current) { gateway.fetchNotifications(it) }
                    val rawGroups = fetchOrEmpty(current) { gateway.fetchGroups(it) }
                    val fetchedProfile = runCatchingSessionAware {
                        gateway.fetchProfile(current, current.userId)
                    }.getOrNull() ?: current.viewer
                    val viewerTimelinePosts = fetchOrEmpty(current) { gateway.fetchViewerTimelinePosts(it) }
                    val combinedRawFeed = mergeDistinctFeedPosts(rawFeed, viewerTimelinePosts)

                    val prevLearned = resolvedClassifier?.learnedCount() ?: _adShieldStats.value.learnedSamplesCount
                    val feedResult = aiAdFilter.filterFeedPosts(combinedRawFeed)
                    val storiesResult = aiAdFilter.filterStories(rawStories)
                    val reelsResult = aiAdFilter.filterReels(rawReels)
                    persistAdaptationIfIncreased(prevLearned)

                    registerProfilesFromContent(
                        viewer = fetchedProfile,
                        posts = feedResult.cleanItems,
                        stories = storiesResult.cleanItems,
                        reels = reelsResult.cleanItems
                    )

                    _viewerProfile.value = fetchedProfile
                    _feedPosts.value = feedResult.cleanItems
                    _stories.value = storiesResult.cleanItems
                    _reels.value = reelsResult.cleanItems
                    _notifications.value = rawNotifications
                    _groups.value = rawGroups
                    _adShieldStats.value = combineStats(
                        feedResult.stats,
                        storiesResult.stats,
                        reelsResult.stats
                    )
                    _isOfflineBannerVisible.value = false

                    val updatedSession = current.copy(viewer = fetchedProfile)
                    _sessionState.value = updatedSession
                    sessionStore.saveSession(updatedSession)
                    _savedAccounts.value = sessionStore.loadSavedAccounts()
                    persistSnapshot()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CheckpointRequiredException) {
                    tripCheckpointAndClearSession(e.message)
                } catch (e: SessionExpiredException) {
                    tripCheckpointAndClearSession(e.message)
                } catch (_: IOException) {
                    fallbackToOfflineCache(current.viewer)
                }
            }
        }
    }

    suspend fun reactToPost(postId: String, reaction: ReactionType?) {
        val updatedPosts = _feedPosts.value.map { post ->
            if (post.id != postId) {
                post
            } else {
                val counts = post.reactionCounts.toMutableMap()
                val prev = post.viewerReaction
                if (prev != null) {
                    val prevCount = (counts[prev] ?: 0) - 1
                    if (prevCount <= 0) counts.remove(prev) else counts[prev] = prevCount
                }
                if (reaction != null) {
                    counts[reaction] = (counts[reaction] ?: 0) + 1
                }
                post.copy(reactionCounts = counts, viewerReaction = reaction)
            }
        }
        _feedPosts.value = updatedPosts
        persistSnapshot()

        val current = _sessionState.value
        if (current is AuthSession.Authenticated && !_isCheckpointTripped.value) {
            try {
                gateway.reactToPost(current, postId, reaction)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CheckpointRequiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (e: SessionExpiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (_: IOException) {
                _isOfflineBannerVisible.value = true
            }
        }
    }

    suspend fun addComment(postId: String, text: String, parentCommentId: String? = null) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val viewer = _viewerProfile.value
        val localComment = CommentItem(
            id = "cmt_${System.currentTimeMillis()}_${abs(cleanText.hashCode())}",
            authorId = viewer.id,
            authorName = viewer.name,
            authorInitials = viewer.avatarInitials,
            authorAvatarColorHex = viewer.avatarColorHex,
            text = cleanText,
            timestampLabel = "Just now",
            isViewerAuthor = true,
            parentCommentId = parentCommentId
        )

        _feedPosts.value = _feedPosts.value.map { post ->
            if (post.id == postId) {
                post.copy(comments = post.comments + localComment)
            } else {
                post
            }
        }
        persistSnapshot()

        val current = _sessionState.value
        if (current is AuthSession.Authenticated && !_isCheckpointTripped.value) {
            try {
                val remoteComment = gateway.postComment(current, postId, cleanText, parentCommentId)
                if (remoteComment.id != localComment.id) {
                    _feedPosts.value = _feedPosts.value.map { post ->
                        if (post.id == postId) {
                            post.copy(
                                comments = post.comments.map {
                                    if (it.id == localComment.id) remoteComment else it
                                }
                            )
                        } else {
                            post
                        }
                    }
                    persistSnapshot()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CheckpointRequiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (e: SessionExpiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (_: IOException) {
                _isOfflineBannerVisible.value = true
            }
        }
    }

    suspend fun deleteComment(postId: String, commentId: String) {
        _feedPosts.value = _feedPosts.value.map { post ->
            if (post.id != postId) {
                post
            } else {
                val target = post.comments.firstOrNull { it.id == commentId }
                if (target != null && target.isViewerAuthor) {
                    post.copy(
                        comments = post.comments.filterNot {
                            it.id == commentId || it.parentCommentId == commentId
                        }
                    )
                } else {
                    post
                }
            }
        }
        persistSnapshot()
    }

    suspend fun likeComment(postId: String, commentId: String) {
        _feedPosts.value = _feedPosts.value.map { post ->
            if (post.id != postId) {
                post
            } else {
                post.copy(
                    comments = post.comments.map { cmt ->
                        if (cmt.id != commentId) {
                            cmt
                        } else {
                            val nextLiked = !cmt.isLikedByViewer
                            val nextCount = (cmt.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
                            cmt.copy(isLikedByViewer = nextLiked, likeCount = nextCount)
                        }
                    }
                )
            }
        }
        persistSnapshot()
    }

    suspend fun sharePost(postId: String) {
        _feedPosts.value = _feedPosts.value.map { post ->
            if (post.id == postId) post.copy(shareCount = post.shareCount + 1) else post
        }
        persistSnapshot()
    }

    suspend fun createPost(
        text: String,
        groupId: String? = null,
        privacyLabel: String = "Friends"
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val viewer = _viewerProfile.value
        val resolvedGroupName = groupId?.let { gid ->
            _groups.value.firstOrNull { it.id == gid }?.name
        }

        val newPost = FeedPost(
            id = "post_local_${System.currentTimeMillis()}_${abs(cleanText.hashCode())}",
            authorId = viewer.id,
            authorName = viewer.name,
            authorInitials = viewer.avatarInitials,
            authorAvatarColorHex = viewer.avatarColorHex,
            authorAvatarUrl = viewer.avatarUrl,
            groupId = groupId,
            groupName = resolvedGroupName,
            timestampLabel = "Just now",
            privacyLabel = privacyLabel,
            text = cleanText
        )

        val filterResult = aiAdFilter.filterFeedPosts(listOf(newPost))
        if (filterResult.cleanItems.isNotEmpty()) {
            _feedPosts.value = filterResult.cleanItems + _feedPosts.value
        } else {
            _adShieldStats.value = mergeStats(_adShieldStats.value, filterResult.stats)
        }
        persistSnapshot()

        val current = _sessionState.value
        if (current is AuthSession.Authenticated &&
            !_isCheckpointTripped.value &&
            filterResult.cleanItems.isNotEmpty()
        ) {
            try {
                val created = gateway.createPost(current, cleanText, groupId, privacyLabel)
                if (created.id != newPost.id) {
                    _feedPosts.value = _feedPosts.value.map {
                        if (it.id == newPost.id) created.copy(groupName = resolvedGroupName ?: created.groupName) else it
                    }
                    persistSnapshot()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CheckpointRequiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (e: SessionExpiredException) {
                tripCheckpointAndClearSession(e.message)
            } catch (_: IOException) {
                _isOfflineBannerVisible.value = true
            }
        }
    }

    suspend fun toggleReelLike(reelId: String) {
        _reels.value = _reels.value.map { reel ->
            if (reel.id != reelId) {
                reel
            } else {
                val nextLiked = !reel.isLikedByViewer
                val nextCount = (reel.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
                reel.copy(isLikedByViewer = nextLiked, likeCount = nextCount)
            }
        }
        persistSnapshot()
    }

    suspend fun addReelComment(reelId: String, text: String) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val viewer = _viewerProfile.value
        val comment = CommentItem(
            id = "rcmt_${System.currentTimeMillis()}_${abs(cleanText.hashCode())}",
            authorId = viewer.id,
            authorName = viewer.name,
            authorInitials = viewer.avatarInitials,
            authorAvatarColorHex = viewer.avatarColorHex,
            text = cleanText,
            timestampLabel = "Just now",
            isViewerAuthor = true
        )
        _reels.value = _reels.value.map { reel ->
            if (reel.id != reelId) {
                reel
            } else {
                reel.copy(
                    comments = reel.comments + comment,
                    commentCount = reel.commentCount + 1
                )
            }
        }
        persistSnapshot()
    }

    fun search(query: String, filter: SearchFilter): SearchResults {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            return SearchResults(query = query, people = emptyList(), posts = emptyList(), groups = emptyList())
        }

        val matchingPeople = if (filter == SearchFilter.ALL || filter == SearchFilter.PEOPLE) {
            knownProfiles.values.filter {
                it.name.lowercase().contains(q) ||
                    it.bio.lowercase().contains(q) ||
                    it.city.lowercase().contains(q)
            }
        } else {
            emptyList()
        }

        val matchingPosts = if (filter == SearchFilter.ALL || filter == SearchFilter.POSTS) {
            _feedPosts.value.filter {
                it.text.lowercase().contains(q) ||
                    it.authorName.lowercase().contains(q) ||
                    (it.groupName?.lowercase()?.contains(q) == true)
            }
        } else {
            emptyList()
        }

        val matchingGroups = if (filter == SearchFilter.ALL || filter == SearchFilter.GROUPS) {
            _groups.value.filter {
                it.name.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.description.lowercase().contains(q)
            }
        } else {
            emptyList()
        }

        return SearchResults(
            query = query,
            people = matchingPeople,
            posts = matchingPosts,
            groups = matchingGroups
        )
    }

    suspend fun markNotificationRead(notificationId: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(isRead = true) else it
        }
        persistSnapshot()
    }

    suspend fun markAllNotificationsRead() {
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
        persistSnapshot()
    }

    suspend fun toggleGroupMembership(groupId: String) {
        _groups.value = _groups.value.map { group ->
            if (group.id == groupId) group.copy(isJoined = !group.isJoined) else group
        }
        persistSnapshot()
    }

    suspend fun updateBio(newBio: String) {
        val updatedViewer = _viewerProfile.value.copy(bio = newBio.trim())
        _viewerProfile.value = updatedViewer
        knownProfiles[updatedViewer.id] = updatedViewer

        when (val current = _sessionState.value) {
            is AuthSession.Authenticated -> {
                val updated = current.copy(viewer = updatedViewer)
                _sessionState.value = updated
                sessionStore.saveSession(updated)
            }

            AuthSession.LoggedOut -> Unit
        }
        persistSnapshot()
    }

    fun getProfileById(profileId: String?): UserProfile {
        val viewer = _viewerProfile.value
        if (profileId.isNullOrBlank() || profileId == viewer.id) {
            return viewer
        }
        knownProfiles[profileId]?.let { return it }

        _feedPosts.value.firstOrNull { it.authorId == profileId }?.let { post ->
            return UserProfile(
                id = post.authorId,
                name = post.authorName,
                avatarColorHex = post.authorAvatarColorHex,
                avatarInitials = post.authorInitials,
                avatarUrl = post.authorAvatarUrl,
                isFriend = true
            )
        }
        _stories.value.firstOrNull { it.authorId == profileId }?.let { story ->
            return UserProfile(
                id = story.authorId,
                name = story.authorName,
                avatarColorHex = story.authorAvatarColorHex,
                avatarInitials = story.authorInitials,
                isFriend = true
            )
        }
        _reels.value.firstOrNull { it.creatorId == profileId }?.let { reel ->
            return UserProfile(
                id = reel.creatorId,
                name = reel.creatorName,
                avatarColorHex = reel.creatorAvatarColorHex,
                avatarInitials = reel.creatorInitials,
                isFriend = false
            )
        }
        return viewer
    }

    suspend fun reportPostAsAd(postId: String) {
        val targetPost = _feedPosts.value.firstOrNull { it.id == postId } ?: return
        val prevLearned = resolvedClassifier?.learnedCount() ?: _adShieldStats.value.learnedSamplesCount
        val prediction = aiAdFilter.learnFeedback(targetPost, isAd = true)
        resolvedClassifier?.let { effectiveAdaptationStore.save(it) }

        _feedPosts.value = _feedPosts.value.filterNot { it.id == postId }

        val currentStats = _adShieldStats.value
        val reason = SecretRedactor.redact(
            "reported:$postId (p=${"%.2f".format(prediction.probability)})"
        )
        val updatedCount = resolvedClassifier?.learnedCount() ?: (prevLearned + 1)
        _adShieldStats.value = currentStats.copy(
            blockedCount = currentStats.blockedCount + 1,
            feedBlockedCount = currentStats.feedBlockedCount + 1,
            lastBlockedReasons = (currentStats.lastBlockedReasons + reason).takeLast(10),
            learnedSamplesCount = updatedCount
        )
        persistSnapshot()
    }

    suspend fun resetAiAdaptation() {
        aiAdFilter.resetAdaptation()
        effectiveAdaptationStore.clear()
        _adShieldStats.value = _adShieldStats.value.copy(learnedSamplesCount = 0)
        persistSnapshot()
    }

    private suspend fun onAuthenticated(session: AuthSession.Authenticated) {
        _isCheckpointTripped.value = false
        _checkpointMessage.value = null
        _feedPosts.value = emptyList()
        _stories.value = emptyList()
        _reels.value = emptyList()
        _notifications.value = emptyList()
        _groups.value = emptyList()
        sessionStore.saveSession(session)
        _savedAccounts.value = sessionStore.loadSavedAccounts()
        _sessionState.value = session
        _viewerProfile.value = session.viewer
        knownProfiles[session.viewer.id] = session.viewer
        _isOfflineBannerVisible.value = false
        refreshAll()
    }

    private suspend fun tripCheckpointAndClearSession(message: String?) {
        val safeMsg = SecretRedactor.redact(
            message ?: "Security checkpoint or session expiration detected. Automated requests halted."
        )
        _isCheckpointTripped.value = true
        _checkpointMessage.value = safeMsg
        logout()
    }

    private fun loadAndFilterSeedData(viewer: UserProfile) {
        val prevLearned = resolvedClassifier?.learnedCount() ?: _adShieldStats.value.learnedSamplesCount
        val feedResult = aiAdFilter.filterFeedPosts(seedDataSource.rawFeedPosts())
        val storiesResult = aiAdFilter.filterStories(seedDataSource.rawStories())
        val reelsResult = aiAdFilter.filterReels(seedDataSource.rawReels())
        persistAdaptationIfIncreased(prevLearned)

        knownProfiles.putAll(seedDataSource.seedProfiles())
        knownProfiles[viewer.id] = viewer

        _viewerProfile.value = viewer
        _feedPosts.value = feedResult.cleanItems
        _stories.value = storiesResult.cleanItems
        _reels.value = reelsResult.cleanItems
        _notifications.value = seedDataSource.seedNotifications()
        _groups.value = seedDataSource.seedGroups()
        _adShieldStats.value = combineStats(
            feedResult.stats,
            storiesResult.stats,
            reelsResult.stats
        )
        persistSnapshot()
    }

    private fun fallbackToOfflineCache(viewer: UserProfile) {
        val activeKey = SavedAccount.keyForSession(_sessionState.value)
        val cached = diskCacheStore.loadSnapshot(activeKey) ?: diskCacheStore.loadSnapshot()
        if (cached != null && cached.feedPosts.isNotEmpty()) {
            applySnapshot(cached)
        } else {
            loadAndFilterSeedData(viewer)
        }
        _isOfflineBannerVisible.value = true
    }

    private fun applySnapshot(snapshot: DiskCacheStore.CachedSnapshot) {
        knownProfiles.putAll(snapshot.profiles)
        snapshot.viewerProfile?.let {
            _viewerProfile.value = it
            knownProfiles[it.id] = it
        }
        val feedResult = aiAdFilter.filterFeedPosts(snapshot.feedPosts)
        val storiesResult = aiAdFilter.filterStories(snapshot.stories)
        val reelsResult = aiAdFilter.filterReels(snapshot.reels)

        _feedPosts.value = feedResult.cleanItems
        _stories.value = storiesResult.cleanItems
        _reels.value = reelsResult.cleanItems
        _notifications.value = snapshot.notifications
        _groups.value = snapshot.groups
        val learnedCount = resolvedClassifier?.learnedCount() ?: snapshot.adShieldStats.learnedSamplesCount
        _adShieldStats.value = snapshot.adShieldStats.copy(learnedSamplesCount = learnedCount)
    }

    private fun persistAdaptationIfIncreased(previousLearnedCount: Int) {
        val classifier = resolvedClassifier ?: return
        if (classifier.learnedCount() > previousLearnedCount) {
            effectiveAdaptationStore.save(classifier)
        }
    }

    private fun extractClassifier(filter: LocalAiAdFilter): OnDeviceAdClassifier? {
        return try {
            val field = LocalAiAdFilter::class.java.getDeclaredField("classifier")
            field.isAccessible = true
            field.get(filter) as? OnDeviceAdClassifier
        } catch (_: Throwable) {
            null
        }
    }

    private fun persistSnapshot() {
        val activeKey = SavedAccount.keyForSession(_sessionState.value)
        val snap = DiskCacheStore.CachedSnapshot(
            viewerProfile = _viewerProfile.value,
            profiles = knownProfiles.toMap(),
            feedPosts = _feedPosts.value,
            stories = _stories.value,
            reels = _reels.value,
            notifications = _notifications.value,
            groups = _groups.value,
            adShieldStats = _adShieldStats.value
        )
        diskCacheStore.saveSnapshot(snap, activeKey)
        diskCacheStore.saveSnapshot(snap, null)
    }

    private suspend inline fun <T> fetchOrEmpty(
        session: AuthSession.Authenticated,
        block: suspend (AuthSession.Authenticated) -> List<T>
    ): List<T> {
        return try {
            block(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: CheckpointRequiredException) {
            throw e
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: IOException) {
            emptyList()
        }
    }

    private suspend inline fun <T> runCatchingSessionAware(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: CheckpointRequiredException) {
            throw e
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun registerProfilesFromContent(
        viewer: UserProfile,
        posts: List<FeedPost>,
        stories: List<StoryBucket>,
        reels: List<ReelItem>
    ) {
        knownProfiles[viewer.id] = viewer
        for (p in posts) {
            knownProfiles.putIfAbsent(
                p.authorId,
                UserProfile(
                    id = p.authorId,
                    name = p.authorName,
                    avatarColorHex = p.authorAvatarColorHex,
                    avatarInitials = p.authorInitials,
                    avatarUrl = p.authorAvatarUrl,
                    isFriend = true
                )
            )
        }
        for (s in stories) {
            knownProfiles.putIfAbsent(
                s.authorId,
                UserProfile(
                    id = s.authorId,
                    name = s.authorName,
                    avatarColorHex = s.authorAvatarColorHex,
                    avatarInitials = s.authorInitials,
                    isFriend = true
                )
            )
        }
        for (r in reels) {
            knownProfiles.putIfAbsent(
                r.creatorId,
                UserProfile(
                    id = r.creatorId,
                    name = r.creatorName,
                    avatarColorHex = r.creatorAvatarColorHex,
                    avatarInitials = r.creatorInitials,
                    isFriend = false
                )
            )
        }
    }

    private fun mergeDistinctFeedPosts(
        primary: List<FeedPost>,
        secondary: List<FeedPost>
    ): List<FeedPost> {
        if (secondary.isEmpty()) return primary
        if (primary.isEmpty()) return secondary
        val seenKeys = HashSet<String>(primary.size + secondary.size)
        val merged = ArrayList<FeedPost>(primary.size + secondary.size)
        for (post in primary + secondary) {
            val contentKey = "${post.authorId}|${post.text.take(90)}|${post.mediaImageUrl.orEmpty()}"
            if (seenKeys.add("id:${post.id}") && seenKeys.add(contentKey)) {
                merged += post
            }
        }
        return merged
    }

    private fun combineStats(
        feedStats: AdShieldStats,
        storyStats: AdShieldStats,
        reelStats: AdShieldStats
    ): AdShieldStats {
        val reasons = (feedStats.lastBlockedReasons +
            storyStats.lastBlockedReasons +
            reelStats.lastBlockedReasons)
            .map { SecretRedactor.redact(it) }
            .takeLast(10)
        return AdShieldStats(
            totalScanned = feedStats.totalScanned + storyStats.totalScanned + reelStats.totalScanned,
            blockedCount = feedStats.blockedCount + storyStats.blockedCount + reelStats.blockedCount,
            feedBlockedCount = feedStats.feedBlockedCount,
            storiesBlockedCount = storyStats.storiesBlockedCount,
            reelsBlockedCount = reelStats.reelsBlockedCount,
            lastBlockedReasons = reasons,
            learnedSamplesCount = resolvedClassifier?.learnedCount()
                ?: maxOf(feedStats.learnedSamplesCount, storyStats.learnedSamplesCount, reelStats.learnedSamplesCount)
        )
    }

    private fun mergeStats(base: AdShieldStats, delta: AdShieldStats): AdShieldStats {
        val reasons = (base.lastBlockedReasons + delta.lastBlockedReasons)
            .map { SecretRedactor.redact(it) }
            .takeLast(10)
        return AdShieldStats(
            totalScanned = base.totalScanned + delta.totalScanned,
            blockedCount = base.blockedCount + delta.blockedCount,
            feedBlockedCount = base.feedBlockedCount + delta.feedBlockedCount,
            storiesBlockedCount = base.storiesBlockedCount + delta.storiesBlockedCount,
            reelsBlockedCount = base.reelsBlockedCount + delta.reelsBlockedCount,
            lastBlockedReasons = reasons,
            learnedSamplesCount = resolvedClassifier?.learnedCount()
                ?: maxOf(base.learnedSamplesCount, delta.learnedSamplesCount)
        )
    }
}
