package com.fb.adfree.data

import com.fb.adfree.ai.AdModelAdaptationStore
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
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
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.CheckpointRequiredException
import com.fb.adfree.network.FacebookGateway
import com.fb.adfree.network.LoginResult
import com.fb.adfree.network.RealFacebookGateway
import com.fb.adfree.network.SessionExpiredException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class FacebookRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeFacebookGateway : FacebookGateway {
        var throwCheckpointOnFetch = false
        var throwExpiryOnFetch = false
        var throwNetworkOnFetch = false
        var fetchFeedCallCount = 0
        var liveFeed: List<FeedPost> = emptyList()
        var liveStories: List<StoryBucket> = emptyList()
        var liveReels: List<ReelItem> = emptyList()
        var liveNotifications: List<NotificationItem> = emptyList()
        var liveGroups: List<GroupInfo> = emptyList()

        override suspend fun loginWithCredentials(email: String, password: String): LoginResult {
            val viewer = UserProfile("u_live", "Minh Live", 0xFF1877F2, "ML", bio = "Live bio")
            return LoginResult.Success(
                AuthSession.Authenticated(
                    userId = "u_live",
                    accessToken = "EAAAA_LIVE_TOK",
                    cookies = mapOf("c_user" to "u_live", "xs" to "xs_live"),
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
            loginWithCredentials("cookie", "token")

        override suspend fun fetchFeed(session: AuthSession.Authenticated): List<FeedPost> {
            fetchFeedCallCount++
            if (throwCheckpointOnFetch) {
                throw CheckpointRequiredException("Account checkpoint triggered for xs=${session.cookies["xs"]}")
            }
            if (throwExpiryOnFetch) throw SessionExpiredException("Session expired (code 190)")
            if (throwNetworkOnFetch) throw IOException("Offline")
            return liveFeed
        }

        override suspend fun fetchStories(session: AuthSession.Authenticated): List<StoryBucket> = liveStories
        override suspend fun fetchReels(session: AuthSession.Authenticated): List<ReelItem> = liveReels
        override suspend fun search(
            session: AuthSession.Authenticated,
            query: String,
            filter: SearchFilter
        ) = throw UnsupportedOperationException()

        override suspend fun fetchNotifications(session: AuthSession.Authenticated) = liveNotifications
        override suspend fun fetchProfile(session: AuthSession.Authenticated, userId: String?) = session.viewer
        override suspend fun fetchGroups(session: AuthSession.Authenticated) = liveGroups
        override suspend fun reactToPost(session: AuthSession.Authenticated, postId: String, reaction: ReactionType?) = Unit

        override suspend fun postComment(
            session: AuthSession.Authenticated,
            postId: String,
            text: String,
            parentCommentId: String?
        ): CommentItem = CommentItem(
            id = "cmt_srv_${text.hashCode()}",
            authorId = session.userId,
            authorName = session.viewer.name,
            authorInitials = session.viewer.avatarInitials,
            authorAvatarColorHex = session.viewer.avatarColorHex,
            text = text,
            timestampLabel = "Just now",
            isViewerAuthor = true,
            parentCommentId = parentCommentId
        )

        override suspend fun createPost(
            session: AuthSession.Authenticated,
            text: String,
            groupId: String?,
            privacyLabel: String
        ): FeedPost = FeedPost(
            id = "post_srv_${text.hashCode()}",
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

    @Test
    fun authenticatedGatewayFiltersAdsAcrossFeedStoriesReelsAndPreservesHardNegatives() = runTest {
        val dir = tempFolder.newFolder("repo_filtered_auth")
        val seed = LocalSeedDataSource()
        val gateway = FakeFacebookGateway().apply {
            liveFeed = seed.rawFeedPosts()
            liveStories = seed.rawStories()
            liveReels = seed.rawReels()
            liveNotifications = seed.seedNotifications()
            liveGroups = seed.seedGroups()
        }
        val repo = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir)
        )

        val loginRes = repo.loginWithCredentials("user@example.com", "Pass123!")
        assertTrue(loginRes is LoginResult.Success)
        repo.refreshAll()

        assertTrue(repo.sessionState.value is AuthSession.Authenticated)
        assertFalse(repo.isOfflineBannerVisible.value)

        val feedIds = repo.feedPosts.value.map { it.id }
        assertTrue(feedIds.contains("post_org_1"))
        assertTrue(feedIds.contains("post_org_3")) // hard negative pass-item preserved
        assertTrue(feedIds.contains("post_org_5")) // hard negative honest review preserved
        assertTrue(feedIds.contains("post_org_6")) // hard negative question preserved
        assertFalse(feedIds.any { it.startsWith("post_ad_") })

        assertFalse(repo.stories.value.any { it.id == "story_ad_1" })
        assertTrue(repo.stories.value.any { it.id == "story_linh" })

        assertFalse(repo.reels.value.any { it.id == "reel_ad_1" })
        assertTrue(repo.reels.value.any { it.id == "reel_org_1" })

        val stats = repo.adShieldStats.value
        assertEquals(4, stats.feedBlockedCount)
        assertEquals(1, stats.storiesBlockedCount)
        assertEquals(1, stats.reelsBlockedCount)
        assertEquals(6, stats.blockedCount)
    }

    @Test
    fun liveAuthPersistsAcrossRestartHandles401ExpiryAndFallsBackOfflineToDiskCache() = runTest {
        val dir = tempFolder.newFolder("repo_live")
        val gateway = FakeFacebookGateway().apply {
            liveFeed = listOf(
                FeedPost(
                    id = "live_org_1",
                    authorId = "u_friend",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    timestampLabel = "5m",
                    text = "Cuối tuần đi cà phê đọc sách cùng hội bạn."
                ),
                FeedPost(
                    id = "live_ad_1",
                    authorId = "ad_brand",
                    authorName = "DealStore Official",
                    authorInitials = "DS",
                    authorAvatarColorHex = 0xFFE41E3F,
                    timestampLabel = "Sponsored",
                    text = "Được tài trợ · Flash sale 50% mua ngay hôm nay!",
                    ctaLabel = "Mua ngay",
                    metadata = PostMetadata(isSponsored = true, adId = "live_ad_id"),
                    uiSignals = PostUiSignals(hasSponsoredBadge = true, hasCtaFooterButton = true)
                )
            )
            liveStories = listOf(
                StoryBucket(
                    id = "st_live_org",
                    authorId = "u_friend",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    slides = listOf(StorySlide("sl_1", "Morning coffee", 0xFF1C2B33, timestampLabel = "1h"))
                )
            )
            liveReels = listOf(
                ReelItem(
                    id = "rl_live_org",
                    creatorId = "u_friend",
                    creatorName = "Linh Trần",
                    creatorInitials = "LT",
                    creatorAvatarColorHex = 0xFF31A24C,
                    caption = "Acoustic cover",
                    audioTitle = "Original audio",
                    previewColorHex = 0xFF1C2B33,
                    durationSeconds = 20,
                    likeCount = 10,
                    commentCount = 0,
                    shareCount = 1
                )
            )
            liveNotifications = listOf(
                NotificationItem("n1", NotificationKind.REACTION, "Linh Trần", "LT", 0xFF31A24C, "Liked your post", "2m")
            )
            liveGroups = listOf(
                GroupInfo("g1", "Android VN", "Tech", "10K members", 0xFF1877F2, "Kotlin & Compose", true)
            )
        }

        val repo1 = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir)
        )
        val loginRes = repo1.loginWithCredentials("minh@example.com", "pass")
        assertTrue(loginRes is LoginResult.Success)
        assertEquals(listOf("live_org_1"), repo1.feedPosts.value.map { it.id })
        assertEquals(1, repo1.adShieldStats.value.feedBlockedCount)

        // Simulate app restart while offline -> restores DiskCacheStore and triggers offline banner on refresh
        gateway.throwNetworkOnFetch = true
        val repoRestarted = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir)
        )
        assertTrue(repoRestarted.sessionState.value is AuthSession.Authenticated)
        assertEquals(listOf("live_org_1"), repoRestarted.feedPosts.value.map { it.id })

        repoRestarted.refreshAll()
        assertTrue(repoRestarted.isOfflineBannerVisible.value)
        assertEquals(listOf("live_org_1"), repoRestarted.feedPosts.value.map { it.id })

        // Simulate HTTP 401 / GraphQL 190 expiry -> clears session and logs out
        gateway.throwNetworkOnFetch = false
        gateway.throwExpiryOnFetch = true
        repoRestarted.refreshAll()
        assertEquals(AuthSession.LoggedOut, repoRestarted.sessionState.value)
        assertEquals(AuthSession.LoggedOut, FileSessionStore(dir).loadSession())
    }

    @Test
    fun repositorySupportsAllPostReelSearchNotificationGroupAndProfileInteractions() = runTest {
        val dir = tempFolder.newFolder("repo_interactions")
        val seed = LocalSeedDataSource()
        val gateway = FakeFacebookGateway().apply {
            liveFeed = seed.rawFeedPosts()
            liveStories = seed.rawStories()
            liveReels = seed.rawReels()
            liveNotifications = seed.seedNotifications()
            liveGroups = seed.seedGroups()
        }
        val repo = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir)
        )
        repo.loginWithCredentials("user@example.com", "Pass123!")
        repo.refreshAll()

        // 1. Reaction toggle
        val targetId = "post_org_1"
        val initialLikes = repo.feedPosts.value.first { it.id == targetId }.reactionCounts[ReactionType.LIKE] ?: 0
        repo.reactToPost(targetId, ReactionType.LOVE)
        var updatedPost = repo.feedPosts.value.first { it.id == targetId }
        assertEquals(ReactionType.LOVE, updatedPost.viewerReaction)
        assertEquals(16, updatedPost.reactionCounts[ReactionType.LOVE])
        repo.reactToPost(targetId, null)
        updatedPost = repo.feedPosts.value.first { it.id == targetId }
        assertEquals(null, updatedPost.viewerReaction)
        assertEquals(initialLikes, updatedPost.reactionCounts[ReactionType.LIKE])

        // 2. Add, like, delete comment + share
        repo.addComment(targetId, "Bình luận mới từ test")
        updatedPost = repo.feedPosts.value.first { it.id == targetId }
        val addedCmt = updatedPost.comments.last()
        assertEquals("Bình luận mới từ test", addedCmt.text)
        assertTrue(addedCmt.isViewerAuthor)

        repo.likeComment(targetId, addedCmt.id)
        updatedPost = repo.feedPosts.value.first { it.id == targetId }
        assertTrue(updatedPost.comments.last().isLikedByViewer)
        assertEquals(1, updatedPost.comments.last().likeCount)

        repo.deleteComment(targetId, addedCmt.id)
        updatedPost = repo.feedPosts.value.first { it.id == targetId }
        assertFalse(updatedPost.comments.any { it.id == addedCmt.id })

        val prevShares = updatedPost.shareCount
        repo.sharePost(targetId)
        assertEquals(prevShares + 1, repo.feedPosts.value.first { it.id == targetId }.shareCount)

        // 3. Create post in group
        repo.createPost("Bài viết mới trong nhóm Android", groupId = "g_android")
        val newest = repo.feedPosts.value.first()
        assertEquals("Bài viết mới trong nhóm Android", newest.text)
        assertEquals("g_android", newest.groupId)
        assertEquals("Cộng đồng Android Việt Nam", newest.groupName)

        // 4. Reels like & comment
        val reelId = "reel_org_1"
        val origReelLikes = repo.reels.value.first { it.id == reelId }.likeCount
        repo.toggleReelLike(reelId)
        assertEquals(origReelLikes + 1, repo.reels.value.first { it.id == reelId }.likeCount)
        repo.addReelComment(reelId, "Quá đẹp!")
        assertEquals(2, repo.reels.value.first { it.id == reelId }.commentCount)

        // 5. Search filters
        val allRes = repo.search("Android", SearchFilter.ALL)
        assertTrue(allRes.posts.isNotEmpty())
        assertTrue(allRes.groups.isNotEmpty())
        val peopleRes = repo.search("Linh", SearchFilter.PEOPLE)
        assertTrue(peopleRes.people.any { it.id == "u_linh" })
        assertTrue(peopleRes.posts.isEmpty())

        // 6. Notifications & Groups & Bio & Profile lookup
        repo.markNotificationRead("notif_1")
        assertTrue(repo.notifications.value.first { it.id == "notif_1" }.isRead)
        repo.markAllNotificationsRead()
        assertTrue(repo.notifications.value.all { it.isRead })

        val wasJoined = repo.groups.value.first { it.id == "g_kmp" }.isJoined
        repo.toggleGroupMembership("g_kmp")
        assertEquals(!wasJoined, repo.groups.value.first { it.id == "g_kmp" }.isJoined)

        repo.updateBio("Updated bio text")
        assertEquals("Updated bio text", repo.viewerProfile.value.bio)
        assertEquals("Updated bio text", repo.getProfileById(null).bio)
        assertEquals("Linh Trần", repo.getProfileById("u_linh").name)

        // 7. Logout clears state
        repo.logout()
        assertEquals(AuthSession.LoggedOut, repo.sessionState.value)
        assertTrue(repo.feedPosts.value.isEmpty())
    }

    @Test
    fun reportPostAsAdTeachesLocalAiPersistsAcrossRestartAndResetsCleanly() = runTest {
        val dir = tempFolder.newFolder("repo_adaptation")
        val stealthPromoPost = FeedPost(
            id = "stealth_ad_1",
            authorId = "u_sneaky",
            authorName = "Góc Chia Sẻ Nhẹ",
            authorInitials = "GC",
            authorAvatarColorHex = 0xFF0A78BE,
            timestampLabel = "5m",
            text = "Hôm nay mình mới biết bí quyết tặng voucher bí mật cho bạn thân, ai cần nhắn mình nhé!"
        )
        val gateway = FakeFacebookGateway().apply {
            liveFeed = listOf(
                stealthPromoPost,
                FeedPost(
                    id = "org_keep_1",
                    authorId = "u_friend",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    timestampLabel = "10m",
                    text = "Chiều nay đi dạo công viên cùng bạn bè."
                )
            )
        }

        val classifier1 = OnDeviceAdClassifier.defaultEmbedded()
        val store1 = AdModelAdaptationStore(dir)
        val repo1 = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir),
            aiAdFilter = LocalAiAdFilter(classifier1),
            adaptationStore = store1
        )
        repo1.loginWithCredentials("user@example.com", "pass")

        // Stealth post initially passes filter
        assertTrue(repo1.feedPosts.value.any { it.id == "stealth_ad_1" })
        val learnedBeforeReport = repo1.adShieldStats.value.learnedSamplesCount
        val blockedBeforeReport = repo1.adShieldStats.value.blockedCount

        // Report as ad offline -> teaches model, removes post, persists adaptation & updates stats
        repo1.reportPostAsAd("stealth_ad_1")

        assertFalse(repo1.feedPosts.value.any { it.id == "stealth_ad_1" })
        assertTrue(repo1.feedPosts.value.any { it.id == "org_keep_1" })
        assertEquals(learnedBeforeReport + 1, repo1.adShieldStats.value.learnedSamplesCount)
        assertEquals(blockedBeforeReport + 1, repo1.adShieldStats.value.blockedCount)
        assertEquals(1, repo1.adShieldStats.value.feedBlockedCount)
        assertTrue(File(dir, AdModelAdaptationStore.FILE_NAME).exists())

        // Restart fresh FacebookRepository with a brand-new classifier -> loads persisted adaptation
        val classifier2 = OnDeviceAdClassifier.defaultEmbedded()
        val repo2 = FacebookRepository(
            gateway = gateway,
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir),
            aiAdFilter = LocalAiAdFilter(classifier2),
            adaptationStore = AdModelAdaptationStore(dir)
        )
        assertEquals(learnedBeforeReport + 1, classifier2.learnedCount())
        assertEquals(learnedBeforeReport + 1, repo2.adShieldStats.value.learnedSamplesCount)
        assertFalse(repo2.feedPosts.value.any { it.id == "stealth_ad_1" })

        // Reset AI adaptation -> clears classifier delta state & adaptation file
        repo2.resetAiAdaptation()
        assertEquals(0, classifier2.learnedCount())
        assertEquals(0, repo2.adShieldStats.value.learnedSamplesCount)
        assertFalse(File(dir, AdModelAdaptationStore.FILE_NAME).exists())
    }

    @Test
    fun checkpointCircuitBreakerHaltsAllFetchesUntilResetCheckpointAndLogout() = runTest {
        val dir = tempFolder.newFolder("repo_checkpoint")
        val gateway = FakeFacebookGateway().apply {
            liveFeed = listOf(
                FeedPost(
                    id = "org_1",
                    authorId = "u_friend",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    timestampLabel = "5m",
                    text = "Cà phê sáng cuối tuần."
                )
            )
        }
        val sessionStore = FileSessionStore(dir)
        val repo = FacebookRepository(
            gateway = gateway,
            sessionStore = sessionStore,
            diskCacheStore = DiskCacheStore(dir)
        )

        val loginRes = repo.loginWithSessionCookie("c_user=u_live; xs=xs_live")
        assertTrue(loginRes is LoginResult.Success)
        assertFalse(repo.isCheckpointTripped.value)
        assertNull(repo.checkpointMessage.value)
        assertEquals(1, gateway.fetchFeedCallCount)

        // Trip checkpoint during refresh
        gateway.throwCheckpointOnFetch = true
        repo.refreshAll()

        assertTrue(repo.isCheckpointTripped.value)
        assertNotNull(repo.checkpointMessage.value)
        assertFalse(repo.checkpointMessage.value!!.contains("xs_live"))
        assertEquals(AuthSession.LoggedOut, repo.sessionState.value)
        assertEquals(AuthSession.LoggedOut, sessionStore.loadSession())
        assertEquals(2, gateway.fetchFeedCallCount)

        // Subsequent refreshAll() must NOT hit gateway while checkpoint is tripped
        gateway.throwCheckpointOnFetch = false
        repo.refreshAll()
        repo.refreshAll()
        assertEquals(2, gateway.fetchFeedCallCount)

        // Reset checkpoint cleanly restores idle state
        repo.resetCheckpointAndLogout()
        assertFalse(repo.isCheckpointTripped.value)
        assertNull(repo.checkpointMessage.value)
        assertEquals(AuthSession.LoggedOut, repo.sessionState.value)
    }

    @Test
    fun reportPostAsAdMakesZeroMetaNetworkCalls() = runTest {
        val dir = tempFolder.newFolder("repo_silent_report")
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("").toString().trimEnd('/')
            val realGateway = RealFacebookGateway(
                apiBaseUrl = baseUrl,
                graphBaseUrl = baseUrl,
                webBaseUrl = baseUrl,
                okHttpClient = OkHttpClient(),
                deviceIdentityStore = DeviceIdentityStore(dir),
                requestPaceDelayMs = 0L
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"uid":"10001","name":"Minh","access_token":"EAAAA_TOK_1"}"""
                )
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "data": {
                        "viewer": {
                          "news_feed": {
                            "edges": [
                              {
                                "node": {
                                  "id": "stealth_post_99",
                                  "actors": [{"id": "u1", "name": "Góc Chia Sẻ"}],
                                  "message": {"text": "Bí quyết nhận voucher riêng cho bạn"}
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
            )
            // Stories, reels, notifications, groups, profile
            repeat(5) {
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"viewer":{}}}"""))
            }

            val repo = FacebookRepository(
                gateway = realGateway,
                sessionStore = FileSessionStore(dir),
                diskCacheStore = DiskCacheStore(dir)
            )
            val res = repo.loginWithCredentials("user@example.com", "Pass123!")
            assertTrue(res is LoginResult.Success)
            val requestsAfterLogin = server.requestCount
            assertTrue(repo.feedPosts.value.any { it.id == "stealth_post_99" })

            repo.reportPostAsAd("stealth_post_99")
            repo.resetAiAdaptation()

            assertEquals(
                "reportPostAsAd and resetAiAdaptation must make zero Meta network calls",
                requestsAfterLogin,
                server.requestCount
            )
            assertFalse(repo.feedPosts.value.any { it.id == "stealth_post_99" })
        } finally {
            server.shutdown()
        }
    }
}
