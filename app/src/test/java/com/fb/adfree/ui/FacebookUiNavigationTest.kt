package com.fb.adfree.ui

import android.app.Application
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.BuildConfig
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.data.DeviceIdentityStore
import com.fb.adfree.data.DiskCacheStore
import com.fb.adfree.data.FacebookRepository
import com.fb.adfree.data.FileSessionStore
import com.fb.adfree.data.LocalSeedDataSource
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.FacebookGateway
import com.fb.adfree.network.LoginResult
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.update.ApkDownloader
import com.fb.adfree.update.InstallDispatchResult
import com.fb.adfree.update.InstallLauncher
import com.fb.adfree.update.SelfUpdateManager
import com.fb.adfree.update.UpdateChecker
import com.fb.adfree.update.UpdateConfig
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class FacebookUiNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var app: Application
    private lateinit var server: MockWebServer
    private lateinit var fakeInstallLauncher: FakeInstallLauncher
    private lateinit var openedExternalUris: MutableList<Uri>
    private lateinit var blockedUris: MutableList<Uri>
    private lateinit var viewModel: FacebookAppViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        server = MockWebServer()
        server.start()

        fakeInstallLauncher = FakeInstallLauncher(canInstall = false)
        openedExternalUris = mutableListOf()
        blockedUris = mutableListOf()

        val filesDir = tempFolder.newFolder("app_files")
        val updatesDir = tempFolder.newFolder("updates")
        val seed = LocalSeedDataSource()
        val fakeGateway = object : FacebookGateway {
            val viewer = UserProfile(
                id = "1000777888",
                name = "Minh Nguyễn",
                avatarColorHex = 0xFF1877F2,
                avatarInitials = "MN",
                bio = "Android dev",
                workplace = "Mobile Lab",
                city = "TP.HCM",
                friendsCount = 420
            )
            override suspend fun loginWithCredentials(email: String, password: String): LoginResult =
                LoginResult.Success(
                    AuthSession.Authenticated(
                        userId = viewer.id,
                        accessToken = "EAAAA_TEST",
                        cookies = mapOf("c_user" to viewer.id, "xs" to "xs_test"),
                        viewer = viewer
                    )
                )
            override suspend fun loginWithTwoFactorCode(email: String, password: String, code: String, firstFactor: String) =
                loginWithCredentials(email, password)
            override suspend fun loginWithSessionCookie(rawCookieOrToken: String) =
                loginWithCredentials("cookie", "token")
            override suspend fun fetchFeed(session: AuthSession.Authenticated): List<FeedPost> = seed.rawFeedPosts()
            override suspend fun fetchStories(session: AuthSession.Authenticated): List<StoryBucket> = seed.rawStories()
            override suspend fun fetchReels(session: AuthSession.Authenticated): List<ReelItem> = seed.rawReels()
            override suspend fun search(session: AuthSession.Authenticated, query: String, filter: SearchFilter) =
                throw UnsupportedOperationException()
            override suspend fun fetchNotifications(session: AuthSession.Authenticated): List<NotificationItem> =
                seed.seedNotifications()
            override suspend fun fetchProfile(session: AuthSession.Authenticated, userId: String?): UserProfile = viewer
            override suspend fun fetchGroups(session: AuthSession.Authenticated): List<GroupInfo> = seed.seedGroups()
            override suspend fun reactToPost(session: AuthSession.Authenticated, postId: String, reaction: ReactionType?) = Unit
            override suspend fun postComment(session: AuthSession.Authenticated, postId: String, text: String, parentCommentId: String?) =
                CommentItem(
                    id = "cmt_${text.hashCode()}",
                    authorId = session.userId,
                    authorName = session.viewer.name,
                    authorInitials = session.viewer.avatarInitials,
                    authorAvatarColorHex = session.viewer.avatarColorHex,
                    text = text,
                    timestampLabel = "Just now",
                    isViewerAuthor = true,
                    parentCommentId = parentCommentId
                )
            override suspend fun createPost(session: AuthSession.Authenticated, text: String, groupId: String?, privacyLabel: String) =
                FeedPost(
                    id = "post_${text.hashCode()}",
                    authorId = session.userId,
                    authorName = session.viewer.name,
                    authorInitials = session.viewer.avatarInitials,
                    authorAvatarColorHex = session.viewer.avatarColorHex,
                    groupId = groupId,
                    timestampLabel = "Just now",
                    privacyLabel = privacyLabel,
                    text = text
                )
        }
        val repository = FacebookRepository(
            gateway = fakeGateway,
            sessionStore = FileSessionStore(filesDir),
            diskCacheStore = DiskCacheStore(filesDir),
            aiAdFilter = LocalAiAdFilter(OnDeviceAdClassifier.fromAsset(app)),
            seedDataSource = seed
        )
        val updateConfig = UpdateConfig(
            manifestUrl = server.url("/manifest.json").toString(),
            currentVersionCode = BuildConfig.VERSION_CODE,
            allowHttpForLoopback = true
        )
        val updateManager = SelfUpdateManager(
            config = updateConfig,
            checker = UpdateChecker(allowHttpForLoopback = true),
            downloader = ApkDownloader(allowHttpForLoopback = true),
            installLauncher = fakeInstallLauncher,
            updatesDir = updatesDir
        )
        viewModel = FacebookAppViewModel(
            repository = repository,
            updateManager = updateManager,
            mediaImageLoader = MediaImageLoader(),
            isOnlineProvider = { false },
            externalUriHandler = { openedExternalUris += it },
            blockedNavigationHandler = { blockedUris += it }
        )

        composeRule.setContent {
            FacebookAppRoot(viewModel = viewModel)
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fullNavigationAndAllNineCoreFeaturesWorkWithZeroWebViews() {
        // 1. Login screen: Verify Guest Test Account is removed; Direct Meta Login + Cookie + Password login work
        composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("login_offline_preview").assertDoesNotExist()
        composeRule.onNodeWithTag("login_direct_meta_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_cookie_tab").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_cookie_c_user").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_cookie_xs").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_cookie_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_cookie_submit").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("login_password_section_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("login_password_risk_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_email").performScrollTo().performTextInput("minh@example.com")
        composeRule.onNodeWithTag("login_password").performScrollTo().performTextInput("Secret123!")
        composeRule.onNodeWithTag("login_submit").performScrollTo().assertIsDisplayed()
        assertZeroWebViewsInHierarchy()

        composeRule.onNodeWithTag("login_submit").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("feed_screen").fetchSemanticsNodes().isNotEmpty()
        }
        kotlinx.coroutines.runBlocking { viewModel.repository.refreshAll() }
        composeRule.waitForIdle()
        assertZeroWebViewsInHierarchy()

        // 2. Feed Screen -> Create Post Composer
        composeRule.onNodeWithTag("feed_composer_bar").performClick()
        composeRule.onNodeWithTag("create_post_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("create_post_input").performTextReplacement("Native Compose feed post from UI test")
        composeRule.onNodeWithTag("create_post_submit").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("create_post_sheet").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithText("Native Compose feed post from UI test").fetchSemanticsNodes().isNotEmpty()
        }

        // 3. Reaction Picker + External link policy check on post_org_2
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_reaction_picker_trigger_post_org_1"))
        composeRule.onNodeWithTag("post_reaction_picker_trigger_post_org_1").performClick()
        if (composeRule.onAllNodesWithTag("reaction_picker_popup").fetchSemanticsNodes().isEmpty()) {
            composeRule.onNodeWithTag("post_reaction_picker_trigger_post_org_1").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("reaction_picker_popup").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("reaction_option_love").performClick()
        composeRule.onNodeWithTag("post_like_post_org_1").assertIsDisplayed()

        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_link_post_org_2"))
        composeRule.onNodeWithTag("post_link_post_org_2").performClick()
        assertEquals(1, openedExternalUris.size)
        assertEquals("https://developer.android.com/topic/performance", openedExternalUris.first().toString())

        // Verify MetaLinkPolicy blocks fb:// hijack
        viewModel.handleExternalLink("fb://profile/99")
        assertEquals(1, blockedUris.size)

        // 4. Comments Bottom Sheet: add, like, delete own comment
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_comment_post_org_1"))
        composeRule.onNodeWithTag("post_comment_post_org_1").performClick()
        composeRule.onNodeWithTag("comments_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_input").performTextInput("Test UI comment")
        composeRule.onNodeWithTag("comment_send").performClick()
        if (viewModel.feedPosts.value.firstOrNull { it.id == "post_org_1" }?.comments?.any { it.text == "Test UI comment" } != true) {
            composeRule.onNodeWithTag("comment_input").performImeAction()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.feedPosts.value
                .firstOrNull { it.id == "post_org_1" }
                ?.comments
                ?.any { it.text == "Test UI comment" } == true &&
                composeRule.onAllNodesWithText("Test UI comment").fetchSemanticsNodes().isNotEmpty()
        }
        val postOrg1 = viewModel.feedPosts.value.first { it.id == "post_org_1" }
        val addedCommentId = postOrg1.comments.last { it.text == "Test UI comment" }.id
        composeRule.onNodeWithTag("comments_list").performScrollToNode(hasTestTag("comment_like_$addedCommentId"))
        composeRule.onNodeWithTag("comment_like_$addedCommentId").performClick()
        if (viewModel.feedPosts.value.first { it.id == "post_org_1" }.comments.first { it.id == addedCommentId }.likeCount == 0) {
            composeRule.onNodeWithTag("comment_like_$addedCommentId").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.onNodeWithText("Like (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_delete_$addedCommentId").performClick()
        if (viewModel.feedPosts.value.first { it.id == "post_org_1" }.comments.any { it.id == addedCommentId }) {
            composeRule.onNodeWithTag("comment_delete_$addedCommentId").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Test UI comment").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("comments_close").performClick()

        // 5. Share Bottom Sheet
        composeRule.onNodeWithTag("post_share_post_org_1").performClick()
        composeRule.onNodeWithTag("share_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("share_to_feed_btn").performClick()
        if (composeRule.onAllNodesWithTag("share_sheet").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("share_to_feed_btn").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("share_sheet").fetchSemanticsNodes().isEmpty()
        }

        // 6. Stories Tray & Full-screen StoryViewer
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("stories_tray"))
        composeRule.onNodeWithTag("story_bucket_story_linh").performClick()
        composeRule.onNodeWithTag("story_viewer_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("story_slide_text").assertIsDisplayed()
        composeRule.onNodeWithTag("story_tap_next").performClick()
        composeRule.onNodeWithText("Bầu trời xanh ngắt hôm nay").assertIsDisplayed()
        composeRule.onNodeWithTag("story_reply_input").performTextInput("Nice run!")
        composeRule.onNodeWithTag("story_reply_send").performClick()
        composeRule.onNodeWithTag("story_close_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("story_viewer_screen").fetchSemanticsNodes().isEmpty()
        }

        // 7. Author tap -> ProfileScreen(selectedProfileId) + Back
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_author_post_org_1"))
        composeRule.onNodeWithTag("post_author_post_org_1").performClick()
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_header_name").assertIsDisplayed().assertTextEquals("Linh Trần")
        composeRule.onNodeWithTag("profile_back_btn").performClick()
        assertZeroWebViewsInHierarchy()

        // 7b. Continual AI learning from Feed ("Hide / Report as Ad")
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_more_post_org_6"))
        composeRule.onNodeWithTag("post_more_post_org_6").performClick()
        if (composeRule.onAllNodesWithTag("post_report_ad_post_org_6").fetchSemanticsNodes().isEmpty()) {
            composeRule.onNodeWithTag("post_more_post_org_6").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.onNodeWithTag("post_report_ad_post_org_6").performClick()
        if (viewModel.feedPosts.value.any { it.id == "post_org_6" }) {
            composeRule.onNodeWithTag("post_report_ad_post_org_6").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("post_card_post_org_6").fetchSemanticsNodes().isEmpty() &&
                viewModel.adShieldStats.value.learnedSamplesCount >= 1
        }

        // 8. Reels Pager: Like + Comment
        composeRule.onNodeWithTag("nav_reels").performClick()
        composeRule.onNodeWithTag("reels_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_card_reel_org_1").assertIsDisplayed()
        composeRule.onNodeWithTag("reel_like_reel_org_1").performClick()
        composeRule.onNodeWithTag("reel_comment_reel_org_1").performClick()
        composeRule.onNodeWithTag("comments_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_input").performTextReplacement("Great sunset reel")
        composeRule.onNodeWithTag("comment_send").performClick()
        if (viewModel.reels.value.firstOrNull { it.id == "reel_org_1" }?.comments?.any { it.text == "Great sunset reel" } != true) {
            composeRule.onNodeWithTag("comment_send").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.reels.value.firstOrNull { it.id == "reel_org_1" }?.comments?.any { it.text == "Great sunset reel" } == true &&
                composeRule.onAllNodesWithText("Great sunset reel").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("comments_close").performClick()
        if (composeRule.onAllNodesWithTag("comments_sheet").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("comments_close").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        assertZeroWebViewsInHierarchy()

        // 9. Search: query, filter chips, recent searches + clear
        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.onNodeWithTag("topbar_search").performClick()
        composeRule.onNodeWithTag("search_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("search_input").performTextInput("Android")
        composeRule.onNodeWithTag("search_submit_btn").performClick()
        composeRule.onNodeWithTag("search_filter_groups").performClick()
        composeRule.onNodeWithTag("search_group_g_android").assertIsDisplayed()
        composeRule.onNodeWithTag("search_clear_query").performClick()
        composeRule.onNodeWithTag("recent_search_0").assertIsDisplayed()
        composeRule.onNodeWithTag("search_clear_recent").performClick()
        composeRule.onNodeWithTag("search_back").performClick()

        // 10. Notifications: Mark all read clears unread badge
        composeRule.onNodeWithTag("nav_notifications").performClick()
        composeRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
        assertTrue(viewModel.notifications.value.any { !it.isRead })
        composeRule.onNodeWithTag("nav_notifications_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("notifications_mark_all_read").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("nav_notifications_badge", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        assertTrue(viewModel.notifications.value.none { !it.isRead })

        // 11. Groups: Join toggle + Group detail + Group post composer
        composeRule.onNodeWithTag("nav_groups").performClick()
        composeRule.onNodeWithTag("groups_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("groups_screen").performScrollToNode(hasTestTag("group_join_btn_g_kmp"))
        composeRule.onNodeWithTag("group_join_btn_g_kmp").performClick()
        composeRule.onNodeWithTag("groups_screen").performScrollToNode(hasTestTag("group_card_g_kmp"))
        composeRule.onNodeWithTag("group_card_g_kmp").performClick()
        composeRule.onNodeWithTag("group_detail_g_kmp").assertIsDisplayed()
        composeRule.onNodeWithTag("group_composer_bar").performClick()
        composeRule.onNodeWithTag("create_post_input").performTextReplacement("Hello KMP group!")
        composeRule.onNodeWithTag("create_post_submit").performClick()
        if (composeRule.onAllNodesWithTag("create_post_sheet").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("create_post_submit").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("create_post_sheet").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithText("Hello KMP group!").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("group_detail_back").performClick()

        // 12. Profile: Verify Guest badge is absent, Tabs, Edit Bio, Self-Update Card (MockWebServer), Logout
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.onNodeWithTag("profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("guest_sandbox_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_edit_bio_btn").performClick()
        composeRule.onNodeWithTag("edit_bio_input").performTextReplacement("Updated native bio")
        composeRule.onNodeWithTag("edit_bio_save").performClick()
        if (composeRule.onAllNodesWithTag("edit_bio_dialog").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("edit_bio_save").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Updated native bio").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("profile_tab_about").performClick()
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_about_content"))
        composeRule.onNodeWithTag("profile_about_content").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_tab_photos").performClick()
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_photos_content"))
        composeRule.onNodeWithTag("profile_photos_content").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_tab_posts").performClick()

        // Ad Shield continual learning stats + Reset AI learning
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("ad_shield_learned_count"))
        assertTrue(viewModel.adShieldStats.value.learnedSamplesCount >= 1)
        composeRule.onNodeWithTag("ad_shield_learned_count").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("ad_shield_reset_learning_btn"))
        composeRule.onNodeWithTag("ad_shield_reset_learning_btn").performClick()
        if (viewModel.adShieldStats.value.learnedSamplesCount != 0) {
            composeRule.onNodeWithTag("ad_shield_reset_learning_btn").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.adShieldStats.value.learnedSamplesCount == 0
        }
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("ad_shield_learned_count"))
        composeRule.onNodeWithTag("ad_shield_learned_count").assertTextEquals("Learned on-device patterns: 0")

        // Self-Update Card integration check
        val apkBytes = buildMinimalApkBytes()
        val sha256 = sha256Hex(apkBytes)
        val nextVersion = BuildConfig.VERSION_CODE + 1
        val apkUrl = server.url("/releases/fb-adfree-$nextVersion.apk").toString()
        val manifestBody = JSONObject().apply {
            put("versionCode", nextVersion)
            put("versionName", "1.1.0")
            put("apkUrl", apkUrl)
            put("sha256", sha256)
            put("releaseNotes", "Faster local AI ad detector")
            put("mandatory", false)
            put("minSupportedSdk", 26)
        }.toString()
        server.enqueue(MockResponse().setResponseCode(200).setBody(manifestBody))
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(apkBytes)))

        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("update_check_btn"))
        composeRule.onNodeWithTag("update_check_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("update_download_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_logout_btn"))
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("update_download_btn"))
        composeRule.onNodeWithTag("update_download_btn").performClick()
        if (viewModel.updateUiState.value is com.fb.adfree.update.UpdateUiState.Available) {
            composeRule.onNodeWithTag("update_download_btn").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        try {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("update_grant_permission_btn").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (t: Throwable) {
            throw AssertionError("Expected PermissionRequired, actual updateUiState=${viewModel.updateUiState.value}", t)
        }
        fakeInstallLauncher.canInstall = true
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("update_retry_install_btn"))
        composeRule.onNodeWithTag("update_retry_install_btn").performClick()
        if (viewModel.updateUiState.value is com.fb.adfree.update.UpdateUiState.PermissionRequired) {
            composeRule.onNodeWithTag("update_retry_install_btn").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("update_launched_text").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, fakeInstallLauncher.launchedFiles.size)

        // Logout returns cleanly to LoginScreen
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_logout_btn"))
        composeRule.onNodeWithText("Đăng xuất").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_logout_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
        }
        assertZeroWebViewsInHierarchy()
    }

    @Test
    fun factoryPersistsDeviceIdentityAcrossColdStarts() {
        val identityFile = File(app.filesDir, DeviceIdentityStore.FILE_NAME)
        if (identityFile.exists()) {
            identityFile.delete()
        }
        try {
            val vm1 = FacebookAppViewModel.factory(app).create(FacebookAppViewModel::class.java)
            assertTrue(
                "Expected factory(context) to persist ${DeviceIdentityStore.FILE_NAME}",
                identityFile.exists() && identityFile.isFile
            )
            val firstJson = JSONObject(identityFile.readText(Charsets.UTF_8))
            val firstDeviceId = firstJson.getString("deviceId")
            val firstMachineId = firstJson.getString("machineId")
            assertTrue(
                "deviceId must be a valid RFC-4122 UUID, got $firstDeviceId",
                DeviceIdentityStore.isValidRfc4122Uuid(firstDeviceId)
            )
            assertTrue(
                "machineId must be a valid RFC-4122 UUID, got $firstMachineId",
                DeviceIdentityStore.isValidRfc4122Uuid(firstMachineId)
            )

            val vm2 = FacebookAppViewModel.factory(app).create(FacebookAppViewModel::class.java)
            assertTrue("Expected two separate ViewModel instances", vm1 !== vm2)

            val secondJson = JSONObject(identityFile.readText(Charsets.UTF_8))
            assertEquals(firstDeviceId, secondJson.getString("deviceId"))
            assertEquals(firstMachineId, secondJson.getString("machineId"))

            val reloaded = DeviceIdentityStore(app.filesDir).getIdentity()
            assertEquals(firstDeviceId, reloaded.deviceId)
            assertEquals(firstMachineId, reloaded.machineId)
        } finally {
            if (identityFile.exists()) {
                identityFile.delete()
            }
        }
    }

    private fun assertZeroWebViewsInHierarchy() {
        val root = composeRule.activity.window.decorView
        val webViews = ArrayList<String>()
        collectWebViews(root, webViews)
        assertTrue(
            "Expected ZERO WebView instances in native Compose UI hierarchy, found ${webViews.size}: $webViews",
            webViews.isEmpty()
        )
    }

    private fun collectWebViews(view: View, out: MutableList<String>) {
        if (view.javaClass.name.contains("WebView", ignoreCase = true)) {
            out += view.javaClass.name
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectWebViews(view.getChildAt(i), out)
            }
        }
    }

    private class FakeInstallLauncher(var canInstall: Boolean) : InstallLauncher {
        val launchedFiles = mutableListOf<File>()
        var settingsOpenedCount = 0

        override fun canInstallPackages(): Boolean = canInstall

        override fun launchApkInstall(apkFile: File): InstallDispatchResult {
            if (!canInstall) return InstallDispatchResult.PermissionRequired
            launchedFiles += apkFile
            return InstallDispatchResult.Launched
        }

        override fun launchInstallPermissionSettings() {
            settingsOpenedCount += 1
        }
    }

    private fun buildMinimalApkBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write("manifest".toByteArray())
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
