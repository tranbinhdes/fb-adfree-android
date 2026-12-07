package com.fb.adfree.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.data.DiskCacheStore
import com.fb.adfree.data.FacebookRepository
import com.fb.adfree.data.FileSessionStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.FacebookGateway
import com.fb.adfree.network.LoginResult
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.update.SelfUpdateManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class FeedAdRemovalE2ETest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var app: Application
    private lateinit var viewModel: FacebookAppViewModel

    private val organicPost1Text = "Cà phê sáng thứ Bảy cùng bạn bè ở công viên"
    private val organicHardNegativeText = "Mình cần pass lại chiếc máy ảnh film cũ giá 1500k vì nâng cấp máy, không nhận PR."
    private val adTextExplicit = "S p o n s o r e d · Flash sale 60% đồng hồ thông minh! Mua ngay!"
    private val adTextObfuscated = "Đ\u200Bư\u200Bợ\u200Bc t à i t r ợ · Ưu đãi độc quyền giảm 50% hôm nay, đặt lịch ngay tại link ở bio!"
    private val adTextPaidPartnership = "Paid partnership · Order our skincare bundle now with free shipping!"
    private val adTextMidCard = "Quảng cáo · Vay tiêu dùng nhanh giải ngân 5 phút, đăng ký ngay!"

    private val organicStoryAuthor = "Lan Anh"
    private val sponsoredStoryAuthor = "MegaPromo Brand"
    private val organicReelCaption = "Một chiều đạp xe ven sông"
    private val sponsoredReelCaption = "Sponsored · Tải ngay app chỉnh ảnh AI miễn phí! Install now!"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val gateway = MixedFeedFakeGateway()
        val filesDir = tempFolder.newFolder("e2e_files")
        val repository = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(filesDir),
            diskCacheStore = DiskCacheStore(filesDir),
            aiAdFilter = LocalAiAdFilter(OnDeviceAdClassifier.fromAsset(app))
        )
        runBlocking {
            repository.loginWithCredentials("viewer@example.com", "password123")
        }

        viewModel = FacebookAppViewModel(
            repository = repository,
            updateManager = SelfUpdateManager(app),
            mediaImageLoader = MediaImageLoader(),
            isOnlineProvider = { false }
        )

        composeRule.setContent {
            FacebookAppRoot(viewModel = viewModel)
        }
    }

    @Test
    fun mixedFeedStoriesAndReelsDisplayOrganicItemsAndExcludeEveryInjectedAdFromComposeTree() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("feed_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify organic posts ARE displayed in Compose UI tree
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_card_org_e2e_1"))
        composeRule.onNodeWithText(organicPost1Text, substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("post_card_org_e2e_2"))
        composeRule.onNodeWithText(organicHardNegativeText, substring = true).assertIsDisplayed()

        // Verify EVERY injected ad post is ABSENT from the Compose UI tree
        composeRule.onNodeWithTag("post_card_ad_e2e_1").assertDoesNotExist()
        composeRule.onNodeWithTag("post_card_ad_e2e_2").assertDoesNotExist()
        composeRule.onNodeWithTag("post_card_ad_e2e_3").assertDoesNotExist()
        composeRule.onNodeWithTag("post_card_ad_e2e_4").assertDoesNotExist()
        composeRule.onNodeWithText("MegaShop Official").assertDoesNotExist()
        composeRule.onNodeWithText("Aura Beauty Clinic").assertDoesNotExist()
        composeRule.onNodeWithText("GlowSkin Store").assertDoesNotExist()
        composeRule.onNodeWithText("FastCash Deals").assertDoesNotExist()

        // Verify organic story is shown and sponsored story does NOT exist
        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("stories_tray"))
        composeRule.onNodeWithTag("story_bucket_story_org_e2e").assertIsDisplayed()
        composeRule.onNodeWithTag("story_bucket_story_ad_e2e").assertDoesNotExist()
        composeRule.onNodeWithText(sponsoredStoryAuthor).assertDoesNotExist()

        // Verify AdShieldStats incremented accurately: 4 feed ads + 1 story ad + 1 reel ad = 6 blocked
        val stats = viewModel.adShieldStats.value
        assertEquals(4, stats.feedBlockedCount)
        assertEquals(1, stats.storiesBlockedCount)
        assertEquals(1, stats.reelsBlockedCount)
        assertEquals(6, stats.blockedCount)
        assertTrue(stats.totalScanned >= 10)

        composeRule.onNodeWithTag("feed_list").performScrollToNode(hasTestTag("ad_shield_pill"))
        composeRule.onNodeWithText("6 sponsored items removed", substring = true).assertIsDisplayed()

        // Switch to Reels tab and verify organic reel is displayed while sponsored reel is absent
        composeRule.onNodeWithTag("nav_reels").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("reels_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("reel_card_reel_org_e2e").assertIsDisplayed()
        composeRule.onNodeWithText(organicReelCaption, substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("reel_card_reel_ad_e2e").assertDoesNotExist()
        composeRule.onNodeWithText(sponsoredReelCaption, substring = true).assertDoesNotExist()
    }

    private inner class MixedFeedFakeGateway : FacebookGateway {
        private val viewer = UserProfile(
            id = "u_e2e_viewer",
            name = "Minh Viewer",
            avatarColorHex = 0xFF1877F2,
            avatarInitials = "MV"
        )

        override suspend fun loginWithCredentials(email: String, password: String): LoginResult {
            return LoginResult.Success(
                AuthSession.Authenticated(
                    userId = viewer.id,
                    accessToken = "tok_e2e",
                    cookies = mapOf("c_user" to viewer.id, "xs" to "xs_e2e"),
                    viewer = viewer
                )
            )
        }

        override suspend fun loginWithTwoFactorCode(
            email: String,
            password: String,
            code: String,
            firstFactor: String
        ): LoginResult = loginWithCredentials(email, password)

        override suspend fun loginWithSessionCookie(rawCookieOrToken: String): LoginResult =
            loginWithCredentials("cookie", "tok")

        override suspend fun fetchFeed(session: AuthSession.Authenticated): List<FeedPost> = listOf(
            FeedPost(
                id = "org_e2e_1",
                authorId = "u_friend_1",
                authorName = "Tuấn Anh",
                authorInitials = "TA",
                authorAvatarColorHex = 0xFF31A24C,
                timestampLabel = "15m",
                text = organicPost1Text,
                reactionCounts = mapOf(ReactionType.LIKE to 18)
            ),
            FeedPost(
                id = "ad_e2e_1",
                authorId = "ad_megashop",
                authorName = "MegaShop Official",
                authorInitials = "MS",
                authorAvatarColorHex = 0xFF0A78BE,
                timestampLabel = "Sponsored",
                text = adTextExplicit,
                linkUrl = "https://megashop.example.com/deal?utm_source=fb&ad_id=1",
                ctaLabel = "Mua ngay",
                metadata = PostMetadata(isSponsored = true, hasSponsoredData = true, adId = "ad_1"),
                uiSignals = PostUiSignals(hasSponsoredBadge = true, hasObfuscatedBadge = true, hasCtaFooterButton = true)
            ),
            FeedPost(
                id = "ad_e2e_2",
                authorId = "ad_clinic",
                authorName = "Aura Beauty Clinic",
                authorInitials = "AB",
                authorAvatarColorHex = 0xFFE41E3F,
                timestampLabel = "Sponsored",
                text = adTextObfuscated,
                ctaLabel = "Đặt ngay",
                metadata = PostMetadata(isSponsored = true, isBoostedPost = true, adGroupId = "ag_2"),
                uiSignals = PostUiSignals(hasObfuscatedBadge = true, hasLeadGenFormCard = true)
            ),
            FeedPost(
                id = "org_e2e_2",
                authorId = "u_friend_2",
                authorName = "Minh Thư",
                authorInitials = "MT",
                authorAvatarColorHex = 0xFF6B5CE7,
                timestampLabel = "1h",
                text = organicHardNegativeText,
                reactionCounts = mapOf(ReactionType.LIKE to 9)
            ),
            FeedPost(
                id = "ad_e2e_3",
                authorId = "ad_glow",
                authorName = "GlowSkin Store",
                authorInitials = "GS",
                authorAvatarColorHex = 0xFF1877F2,
                timestampLabel = "Sponsored",
                text = adTextPaidPartnership,
                linkUrl = "https://glowskin.example.com?utm_campaign=skincare",
                ctaLabel = "Shop Now",
                metadata = PostMetadata(isPaidPartnership = true, hasSponsoredData = true, ctaType = "SHOP_NOW"),
                uiSignals = PostUiSignals(hasPaidPartnershipLabel = true, hasExternalShopCard = true)
            ),
            FeedPost(
                id = "ad_e2e_4",
                authorId = "ad_fastcash",
                authorName = "FastCash Deals",
                authorInitials = "FC",
                authorAvatarColorHex = 0xFFD97706,
                timestampLabel = "Sponsored",
                text = adTextMidCard,
                ctaLabel = "Đăng ký ngay",
                metadata = PostMetadata(isSponsored = true, commercialUnitType = "MID_CARD_AD"),
                uiSignals = PostUiSignals(isMidCardAdSlot = true, hasSponsoredBadge = true)
            )
        )

        override suspend fun fetchStories(session: AuthSession.Authenticated): List<StoryBucket> = listOf(
            StoryBucket(
                id = "story_org_e2e",
                authorId = "u_lan",
                authorName = organicStoryAuthor,
                authorInitials = "LA",
                authorAvatarColorHex = 0xFF31A24C,
                slides = listOf(
                    StorySlide(
                        id = "s_org_1",
                        textOverlay = "Hoàng hôn trên cầu Thủ Thiêm",
                        backgroundColorHex = 0xFF1C2B33,
                        timestampLabel = "30m"
                    )
                )
            ),
            StoryBucket(
                id = "story_ad_e2e",
                authorId = "ad_story_brand",
                authorName = sponsoredStoryAuthor,
                authorInitials = "MP",
                authorAvatarColorHex = 0xFFE41E3F,
                slides = listOf(
                    StorySlide(
                        id = "s_ad_1",
                        textOverlay = "Được tài trợ · Giảm 70% flash sale hôm nay, mua ngay!",
                        backgroundColorHex = 0xFF000000,
                        timestampLabel = "Sponsored"
                    )
                ),
                metadata = PostMetadata(isSponsoredStory = true, adId = "st_ad_1"),
                uiSignals = PostUiSignals(hasSponsoredBadge = true, hasAdChoicesMenu = true)
            )
        )

        override suspend fun fetchReels(session: AuthSession.Authenticated): List<ReelItem> = listOf(
            ReelItem(
                id = "reel_org_e2e",
                creatorId = "u_friend_1",
                creatorName = "Tuấn Anh",
                creatorInitials = "TA",
                creatorAvatarColorHex = 0xFF31A24C,
                caption = organicReelCaption,
                audioTitle = "Original audio · River Breeze",
                previewColorHex = 0xFF1C2B33,
                durationSeconds = 20,
                likeCount = 120,
                commentCount = 4,
                shareCount = 8
            ),
            ReelItem(
                id = "reel_ad_e2e",
                creatorId = "ad_reel_app",
                creatorName = "PhotoAI App",
                creatorInitials = "PA",
                creatorAvatarColorHex = 0xFF1877F2,
                caption = sponsoredReelCaption,
                audioTitle = "Sponsored Audio",
                previewColorHex = 0xFF000000,
                durationSeconds = 15,
                likeCount = 40,
                commentCount = 1,
                shareCount = 0,
                metadata = PostMetadata(isSponsored = true, commercialUnitType = "FB_SHORTS_ADS", adId = "r_ad_1"),
                uiSignals = PostUiSignals(hasSponsoredBadge = true, hasCtaFooterButton = true)
            )
        )

        override suspend fun search(
            session: AuthSession.Authenticated,
            query: String,
            filter: SearchFilter
        ): SearchResults = SearchResults(query, emptyList(), emptyList(), emptyList())

        override suspend fun fetchNotifications(session: AuthSession.Authenticated): List<NotificationItem> = emptyList()
        override suspend fun fetchProfile(session: AuthSession.Authenticated, userId: String?): UserProfile = viewer
        override suspend fun fetchGroups(session: AuthSession.Authenticated): List<GroupInfo> = emptyList()
        override suspend fun reactToPost(session: AuthSession.Authenticated, postId: String, reaction: ReactionType?) = Unit
        override suspend fun postComment(
            session: AuthSession.Authenticated,
            postId: String,
            text: String,
            parentCommentId: String?
        ): CommentItem = throw UnsupportedOperationException()

        override suspend fun createPost(
            session: AuthSession.Authenticated,
            text: String,
            groupId: String?,
            privacyLabel: String
        ): FeedPost = throw UnsupportedOperationException()
    }
}
