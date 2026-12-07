package com.fb.adfree.ai

import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiAdFilterTest {

    private val filter = LocalAiAdFilter(OnDeviceAdClassifier.defaultEmbedded())

    @Test
    fun filterFeedPostsRemovesSponsoredAndObfuscatedAdsWhilePreservingOrganicAndHardNegatives() {
        val organicFriend = FeedPost(
            id = "feed_org_1",
            authorId = "u1",
            authorName = "Trần Minh",
            authorInitials = "TM",
            authorAvatarColorHex = 0xFF1877F2,
            timestampLabel = "10m",
            text = "Cà phê sáng thứ Bảy cùng mấy đứa bạn đại học."
        )
        val hardNegativePass = FeedPost(
            id = "feed_org_2",
            authorId = "u2",
            authorName = "Lê Vy",
            authorInitials = "LV",
            authorAvatarColorHex = 0xFF31A24C,
            timestampLabel = "25m",
            text = "Mình cần pass lại tai nghe mới mua giá 1200k vì dư dùng, không nhận PR."
        )
        val sponsoredAd = FeedPost(
            id = "feed_ad_1",
            authorId = "ad1",
            authorName = "TechMall Official",
            authorInitials = "TM",
            authorAvatarColorHex = 0xFF0A78BE,
            timestampLabel = "Sponsored",
            text = "S p o n s o r e d · Flash sale 50% chuột không dây. Mua ngay!",
            linkUrl = "https://techmall.vn/deal?utm_source=fb",
            ctaLabel = "Mua ngay",
            metadata = PostMetadata(isSponsored = true, adId = "ad_101"),
            uiSignals = PostUiSignals(hasObfuscatedBadge = true, hasCtaFooterButton = true)
        )

        val result = filter.filterFeedPosts(listOf(organicFriend, sponsoredAd, hardNegativePass))

        assertEquals(listOf("feed_org_1", "feed_org_2"), result.cleanItems.map { it.id })
        assertEquals(1, result.blockedItems.size)
        assertEquals("feed_ad_1", result.blockedItems.first().first.id)
        assertTrue(result.blockedItems.first().second.isAd)
        assertEquals(3, result.stats.totalScanned)
        assertEquals(1, result.stats.blockedCount)
        assertEquals(1, result.stats.feedBlockedCount)
        assertEquals(0, result.stats.storiesBlockedCount)
        assertEquals(0, result.stats.reelsBlockedCount)
    }

    @Test
    fun filterStoriesRemovesSponsoredStoriesAndPreservesFriendStories() {
        val friendStory = StoryBucket(
            id = "story_org_1",
            authorId = "u1",
            authorName = "Hà Anh",
            authorInitials = "HA",
            authorAvatarColorHex = 0xFF1877F2,
            slides = listOf(
                StorySlide(
                    id = "s1",
                    textOverlay = "Hoàng hôn đẹp quá mọi người ơi",
                    backgroundColorHex = 0xFF1C2B33,
                    timestampLabel = "1h"
                )
            )
        )
        val sponsoredStory = StoryBucket(
            id = "story_ad_1",
            authorId = "brand1",
            authorName = "StridePro Store",
            authorInitials = "SP",
            authorAvatarColorHex = 0xFFE41E3F,
            slides = listOf(
                StorySlide(
                    id = "s2",
                    textOverlay = "Được tài trợ · Giảm 50% hôm nay, mua ngay link ở bio!",
                    backgroundColorHex = 0xFF000000,
                    timestampLabel = "Sponsored"
                )
            ),
            metadata = PostMetadata(isSponsoredStory = true, adId = "st_ad_9"),
            uiSignals = PostUiSignals(hasSponsoredBadge = true, hasAdChoicesMenu = true)
        )

        val result = filter.filterStories(listOf(friendStory, sponsoredStory))

        assertEquals(listOf("story_org_1"), result.cleanItems.map { it.id })
        assertEquals(1, result.blockedItems.size)
        assertEquals("story_ad_1", result.blockedItems.first().first.id)
        assertEquals(1, result.stats.storiesBlockedCount)
    }

    @Test
    fun filterReelsRemovesSponsoredReelsAndPreservesOrganicReels() {
        val organicReel = ReelItem(
            id = "reel_org_1",
            creatorId = "u3",
            creatorName = "Bếp Nhà Mình",
            creatorInitials = "BN",
            creatorAvatarColorHex = 0xFF31A24C,
            caption = "Cách pha trà đào cam sả mát lạnh tại nhà",
            audioTitle = "Original audio - Chill Guitar",
            previewColorHex = 0xFF1C2B33,
            durationSeconds = 25,
            likeCount = 340,
            commentCount = 12,
            shareCount = 5
        )
        val sponsoredReel = ReelItem(
            id = "reel_ad_1",
            creatorId = "ad_reel",
            creatorName = "SnapEdit Studio",
            creatorInitials = "SE",
            creatorAvatarColorHex = 0xFF1877F2,
            caption = "Tải ngay app chỉnh ảnh AI miễn phí! Install now!",
            audioTitle = "Sponsored Audio",
            previewColorHex = 0xFF000000,
            durationSeconds = 15,
            likeCount = 50,
            commentCount = 2,
            shareCount = 1,
            metadata = PostMetadata(
                isSponsored = true,
                commercialUnitType = "FB_SHORTS_ADS",
                adId = "rl_ad_2"
            ),
            uiSignals = PostUiSignals(hasSponsoredBadge = true, hasCtaFooterButton = true)
        )

        val result = filter.filterReels(listOf(organicReel, sponsoredReel))

        assertEquals(listOf("reel_org_1"), result.cleanItems.map { it.id })
        assertEquals(1, result.blockedItems.size)
        assertEquals("reel_ad_1", result.blockedItems.first().first.id)
        assertEquals(1, result.stats.reelsBlockedCount)
        assertFalse(result.cleanItems.any { it.id == "reel_ad_1" })
    }
}
