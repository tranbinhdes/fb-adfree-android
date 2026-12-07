package com.fb.adfree.data

import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.NotificationKind
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import com.fb.adfree.domain.UserProfile

/**
 * Rich, realistic Vietnamese & English seed corpus covering all 9 Facebook features.
 * Intentionally includes sponsored posts, stories, and reels so LocalAiAdFilter
 * demonstrates live on-device detection and removal before any item reaches the UI.
 */
class LocalSeedDataSource {

    fun defaultViewerProfile(): UserProfile = UserProfile(
        id = "guest_sandbox_user",
        name = "Tài khoản Khách (Guest Test)",
        avatarColorHex = 0xFF1877F2,
        avatarInitials = "GK",
        coverColorHex = 0xFF0A78BE,
        bio = "Tài khoản khách thử nghiệm offline — Lọc quảng cáo bằng AI local, không gửi request tới Meta.",
        workplace = "Offline Sandbox Mode",
        city = "TP. Hồ Chí Minh",
        friendsCount = 342,
        mutualFriendsCount = 0,
        isFriend = true
    )

    fun seedProfiles(): Map<String, UserProfile> {
        val viewer = defaultViewerProfile()
        val list = listOf(
            viewer,
            UserProfile(
                id = "u_linh",
                name = "Linh Trần",
                avatarColorHex = 0xFF31A24C,
                avatarInitials = "LT",
                coverColorHex = 0xFF1E3A5F,
                bio = "Product designer · thích chạy bộ sáng sớm ở công viên Thống Nhất.",
                workplace = "Studio Nắng",
                city = "Hà Nội",
                friendsCount = 518,
                mutualFriendsCount = 24,
                isFriend = true
            ),
            UserProfile(
                id = "u_huy",
                name = "Quốc Huy",
                avatarColorHex = 0xFF0A78BE,
                avatarInitials = "QH",
                coverColorHex = 0xFF283943,
                bio = "Nhiếp ảnh đường phố & máy phim 35mm.",
                workplace = "Freelance Photographer",
                city = "TP. Hồ Chí Minh",
                friendsCount = 610,
                mutualFriendsCount = 19,
                isFriend = true
            ),
            UserProfile(
                id = "u_anh",
                name = "Hà Anh",
                avatarColorHex = 0xFF6B5CE7,
                avatarInitials = "HA",
                coverColorHex = 0xFF344854,
                bio = "Coffee nerd, weekend baker, Kotlin learner.",
                workplace = "FinTech Labs",
                city = "Đà Nẵng",
                friendsCount = 289,
                mutualFriendsCount = 12,
                isFriend = true
            ),
            UserProfile(
                id = "u_nam",
                name = "Hoàng Nam",
                avatarColorHex = 0xFFD97706,
                avatarInitials = "HN",
                coverColorHex = 0xFF1C2B33,
                bio = "Backend & Linux · Open source contributor.",
                workplace = "CloudCore VN",
                city = "TP. Hồ Chí Minh",
                friendsCount = 412,
                mutualFriendsCount = 31,
                isFriend = true
            ),
            UserProfile(
                id = "u_vy",
                name = "Lê Vy",
                avatarColorHex = 0xFF0F766E,
                avatarInitials = "LV",
                coverColorHex = 0xFF1F4E5F,
                bio = "UI/UX & Minimalist setups.",
                workplace = "Design Guild",
                city = "TP. Hồ Chí Minh",
                friendsCount = 275,
                mutualFriendsCount = 9,
                isFriend = true
            ),
            UserProfile(
                id = "u_tuan",
                name = "Tuấn Phạm",
                avatarColorHex = 0xFF4785FF,
                avatarInitials = "TP",
                coverColorHex = 0xFF2B4162,
                bio = "Book club & acoustic guitar.",
                workplace = "Đại học Bách Khoa",
                city = "Hà Nội",
                friendsCount = 198,
                mutualFriendsCount = 7,
                isFriend = false
            )
        )
        return list.associateBy { it.id }
    }

    fun seedGroups(): List<GroupInfo> = listOf(
        GroupInfo(
            id = "g_android",
            name = "Cộng đồng Android Việt Nam",
            category = "Technology",
            memberCountLabel = "42.5K members",
            coverColorHex = 0xFF1877F2,
            description = "Chia sẻ kiến thức Kotlin, Jetpack Compose, hiệu năng và tối ưu ứng dụng Android.",
            isJoined = true
        ),
        GroupInfo(
            id = "g_photo",
            name = "Nhiếp ảnh Đường phố Sài Gòn",
            category = "Photography",
            memberCountLabel = "18.9K members",
            coverColorHex = 0xFF283943,
            description = "Góc ảnh đời thường, ánh sáng tự nhiên và câu chuyện qua ống kính.",
            isJoined = true
        ),
        GroupInfo(
            id = "g_kmp",
            name = "Kotlin Multiplatform & Systems",
            category = "Engineering",
            memberCountLabel = "11.3K members",
            coverColorHex = 0xFF6B5CE7,
            description = "Thảo luận kiến trúc, coroutines, KMP và native tooling.",
            isJoined = false
        ),
        GroupInfo(
            id = "g_coffee",
            name = "Cà phê & Sách cuối tuần",
            category = "Lifestyle",
            memberCountLabel = "9.4K members",
            coverColorHex = 0xFF0F766E,
            description = "Gợi ý quán cà phê yên tĩnh đọc sách và trao đổi sách hay.",
            isJoined = false
        )
    )

    fun rawFeedPosts(): List<FeedPost> = listOf(
        FeedPost(
            id = "post_org_1",
            authorId = "u_linh",
            authorName = "Linh Trần",
            authorInitials = "LT",
            authorAvatarColorHex = 0xFF31A24C,
            timestampLabel = "18 mins",
            privacyLabel = "Friends",
            text = "Sáng cuối tuần trời mát mẻ, làm ly cà phê sữa đá rồi đọc nốt chương cuối cuốn sách về thiết kế hệ thống. Chúc mọi người một ngày nhẹ nhàng!",
            mediaAccentColorHex = 0xFF2B4C7E,
            mediaCaption = "Morning coffee & notebook",
            reactionCounts = mapOf(ReactionType.LIKE to 42, ReactionType.LOVE to 15),
            comments = listOf(
                CommentItem(
                    id = "c_101",
                    authorId = "u_anh",
                    authorName = "Hà Anh",
                    authorInitials = "HA",
                    authorAvatarColorHex = 0xFF6B5CE7,
                    text = "Quán này nhìn ánh sáng đẹp quá chị ơi!",
                    timestampLabel = "12m",
                    likeCount = 4
                ),
                CommentItem(
                    id = "c_102",
                    authorId = "u_linh",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    text = "Góc quen ngay đầu ngõ đó em, cuối tuần rảnh ra ngồi nhé.",
                    timestampLabel = "8m",
                    likeCount = 2,
                    parentCommentId = "c_101"
                )
            ),
            shareCount = 3
        ),
        // Intentional Ad #1: Explicit Meta sponsored payload + obfuscated text
        FeedPost(
            id = "post_ad_1",
            authorId = "ad_techmall",
            authorName = "TechMall Official",
            authorInitials = "TM",
            authorAvatarColorHex = 0xFF0A78BE,
            timestampLabel = "Sponsored",
            text = "S p o n s o r e d · Flash sale 50% chuột không dây công thái học! Giảm 50% hôm nay, freeship toàn quốc. Mua ngay!",
            linkTitle = "TechMall Flash Sale 50%",
            linkUrl = "https://techmall.vn/deal?utm_source=fb&ad_id=9901",
            ctaLabel = "Mua ngay",
            reactionCounts = mapOf(ReactionType.LIKE to 120),
            metadata = PostMetadata(
                isSponsored = true,
                hasSponsoredData = true,
                adId = "ad_9901",
                campaignId = "cmp_881",
                adClientToken = "tok_ad_9901"
            ),
            uiSignals = PostUiSignals(
                hasSponsoredBadge = true,
                hasObfuscatedBadge = true,
                hasCtaFooterButton = true,
                hasAdChoicesMenu = true
            )
        ),
        FeedPost(
            id = "post_org_2",
            authorId = "u_nam",
            authorName = "Hoàng Nam",
            authorInitials = "HN",
            authorAvatarColorHex = 0xFFD97706,
            groupId = "g_android",
            groupName = "Cộng đồng Android Việt Nam",
            timestampLabel = "45 mins",
            privacyLabel = "Public",
            text = "Chia sẻ kinh nghiệm chuyển màn hình danh sách dài sang Jetpack Compose LazyColumn với key ổn định và bitmap downsampling: frame time giảm rõ rệt trên máy tầm trung.",
            linkTitle = "Android Performance Best Practices",
            linkUrl = "https://l.facebook.com/l.php?u=https%3A%2F%2Fdeveloper.android.com%2Ftopic%2Fperformance",
            reactionCounts = mapOf(ReactionType.LIKE to 86, ReactionType.CARE to 9, ReactionType.LOVE to 11),
            comments = listOf(
                CommentItem(
                    id = "c_201",
                    authorId = "guest_sandbox_user",
                    authorName = "Tài khoản Khách (Guest Test)",
                    authorInitials = "GK",
                    authorAvatarColorHex = 0xFF1877F2,
                    text = "Chuẩn luôn, kết hợp inSampleSize với LruCache là mượt hẳn.",
                    timestampLabel = "20m",
                    likeCount = 7,
                    isViewerAuthor = true
                )
            ),
            shareCount = 14
        ),
        // Hard negative #1: personal secondhand pass item (must stay!)
        FeedPost(
            id = "post_org_3",
            authorId = "u_vy",
            authorName = "Lê Vy",
            authorInitials = "LV",
            authorAvatarColorHex = 0xFF0F766E,
            timestampLabel = "1 hr",
            privacyLabel = "Friends",
            text = "Mình cần pass lại tai nghe chống ồn mới mua giá 1200k vì dư dùng, không nhận PR. Ai quen ở Quận 1 ghé test trực tiếp nhé.",
            reactionCounts = mapOf(ReactionType.LIKE to 19, ReactionType.HAHA to 2),
            comments = listOf(
                CommentItem(
                    id = "c_301",
                    authorId = "u_tuan",
                    authorName = "Tuấn Phạm",
                    authorInitials = "TP",
                    authorAvatarColorHex = 0xFF4785FF,
                    text = "Còn hộp đầy đủ không bạn?",
                    timestampLabel = "40m",
                    likeCount = 1
                )
            ),
            shareCount = 1
        ),
        // Intentional Ad #2: Zero-width + spaced Vietnamese obfuscation
        FeedPost(
            id = "post_ad_2",
            authorId = "ad_aura",
            authorName = "Aura Skin Clinic",
            authorInitials = "AS",
            authorAvatarColorHex = 0xFFE41E3F,
            timestampLabel = "Sponsored",
            text = "Đ\u200Bư\u200Bợ\u200Bc t à i t r ợ · Liệu trình chăm sóc da ưu đãi độc quyền giảm 40%, đặt lịch ngay hôm nay tại link ở bio!",
            ctaLabel = "Đặt ngay",
            linkUrl = "https://auraclinic.example.com/offer?fbclid=IwAR_ad2",
            metadata = PostMetadata(
                isSponsored = true,
                isBoostedPost = true,
                adGroupId = "ag_4412"
            ),
            uiSignals = PostUiSignals(
                hasObfuscatedBadge = true,
                hasLeadGenFormCard = true,
                hasCtaFooterButton = true
            )
        ),
        FeedPost(
            id = "post_org_4",
            authorId = "u_huy",
            authorName = "Quốc Huy",
            authorInitials = "QH",
            authorAvatarColorHex = 0xFF0A78BE,
            groupId = "g_photo",
            groupName = "Nhiếp ảnh Đường phố Sài Gòn",
            timestampLabel = "2 hrs",
            privacyLabel = "Public",
            text = "Chiều mưa tạnh ở bến Bạch Đằng, mặt đường phản chiếu ánh đèn vàng nhìn rất điện ảnh. Chụp bằng ống 35mm f/2, không chỉnh màu nhiều.",
            mediaAccentColorHex = 0xFF1C2B33,
            mediaCaption = "Bến Bạch Đằng sau cơn mưa · 35mm",
            reactionCounts = mapOf(ReactionType.LOVE to 64, ReactionType.WOW to 18, ReactionType.LIKE to 95),
            shareCount = 9
        ),
        // Hard negative #2: honest personal review
        FeedPost(
            id = "post_org_5",
            authorId = "u_anh",
            authorName = "Hà Anh",
            authorInitials = "HA",
            authorAvatarColorHex = 0xFF6B5CE7,
            timestampLabel = "3 hrs",
            privacyLabel = "Friends",
            text = "Review thật sau 3 tháng dùng bàn phím cơ low-profile tự mua: gõ êm, pin trâu tầm 3 tuần, điểm trừ nhẹ là keycap hơi bám vân tay. Không booking nhé!",
            reactionCounts = mapOf(ReactionType.LIKE to 37, ReactionType.CARE to 5),
            shareCount = 4
        ),
        // Intentional Ad #3: Paid partnership + external shop card
        FeedPost(
            id = "post_ad_3",
            authorId = "ad_stride",
            authorName = "StridePro Store",
            authorInitials = "SP",
            authorAvatarColorHex = 0xFF1877F2,
            timestampLabel = "Sponsored",
            text = "Paid partnership · Running shoes flash sale 35% off! Shop now with free shipping and promo code RUN35.",
            linkUrl = "https://s.shopee.vn/stridepro?utm_campaign=run35",
            ctaLabel = "Shop Now",
            metadata = PostMetadata(
                isPaidPartnership = true,
                hasSponsoredData = true,
                adId = "ad_stride_77",
                ctaType = "SHOP_NOW"
            ),
            uiSignals = PostUiSignals(
                hasPaidPartnershipLabel = true,
                hasExternalShopCard = true,
                hasCtaFooterButton = true
            )
        ),
        // Hard negative #3: question / advice post
        FeedPost(
            id = "post_org_6",
            authorId = "u_tuan",
            authorName = "Tuấn Phạm",
            authorInitials = "TP",
            authorAvatarColorHex = 0xFF4785FF,
            timestampLabel = "5 hrs",
            privacyLabel = "Public",
            text = "Cho mình hỏi mọi người ở Hà Nội có quán cà phê nào yên tĩnh mở tới khuya để đọc sách và làm việc cuối tuần không? Nhờ tư vấn giúp mình.",
            reactionCounts = mapOf(ReactionType.LIKE to 14),
            shareCount = 0
        ),
        FeedPost(
            id = "post_org_7",
            authorId = "guest_sandbox_user",
            authorName = "Tài khoản Khách (Guest Test)",
            authorInitials = "GK",
            authorAvatarColorHex = 0xFF1877F2,
            timestampLabel = "Yesterday",
            privacyLabel = "Friends",
            text = "Cuối tuần tự pha một ấm cold brew ở nhà, thử hạt cầu đất rang vừa thấy hậu vị ngọt thanh hơn hẳn.",
            mediaAccentColorHex = 0xFF4A3728,
            mediaCaption = "Home cold brew setup",
            reactionCounts = mapOf(ReactionType.LIKE to 28, ReactionType.LOVE to 7),
            shareCount = 2
        ),
        // Intentional Ad #4: Mid-card ad slot
        FeedPost(
            id = "post_ad_4",
            authorId = "ad_fin",
            authorName = "FastLoan Deals",
            authorInitials = "FL",
            authorAvatarColorHex = 0xFFD97706,
            timestampLabel = "Sponsored",
            text = "Quảng cáo · Đăng ký ngay nhận ưu đãi hạn mức chỉ trong 5 phút. Apply now!",
            ctaLabel = "Apply Now",
            metadata = PostMetadata(
                isSponsored = true,
                commercialUnitType = "MID_CARD_AD",
                adClientToken = "tok_mid_4"
            ),
            uiSignals = PostUiSignals(
                hasSponsoredBadge = true,
                isMidCardAdSlot = true,
                hasCtaFooterButton = true
            )
        )
    )

    fun rawStories(): List<StoryBucket> = listOf(
        StoryBucket(
            id = "story_viewer",
            authorId = "guest_sandbox_user",
            authorName = "Your story",
            authorInitials = "GK",
            authorAvatarColorHex = 0xFF1877F2,
            isViewerStory = true,
            isSeen = false,
            slides = listOf(
                StorySlide(
                    id = "sv_1",
                    textOverlay = "Cà phê sáng thứ Bảy",
                    backgroundColorHex = 0xFF1C2B33,
                    timestampLabel = "2h"
                )
            )
        ),
        StoryBucket(
            id = "story_linh",
            authorId = "u_linh",
            authorName = "Linh Trần",
            authorInitials = "LT",
            authorAvatarColorHex = 0xFF31A24C,
            isSeen = false,
            slides = listOf(
                StorySlide(
                    id = "sl_1",
                    textOverlay = "5km sáng sớm quanh hồ",
                    backgroundColorHex = 0xFF0F4C5C,
                    timestampLabel = "35m"
                ),
                StorySlide(
                    id = "sl_2",
                    textOverlay = "Bầu trời xanh ngắt hôm nay",
                    backgroundColorHex = 0xFF1B4965,
                    timestampLabel = "20m"
                )
            )
        ),
        // Intentional Sponsored Story (must be removed by LocalAiAdFilter)
        StoryBucket(
            id = "story_ad_1",
            authorId = "brand_ad_story",
            authorName = "MegaDeals Official",
            authorInitials = "MD",
            authorAvatarColorHex = 0xFFE41E3F,
            isSeen = false,
            slides = listOf(
                StorySlide(
                    id = "sad_1",
                    textOverlay = "Được tài trợ · Giảm 60% flash sale hôm nay, mua ngay link ở bio!",
                    backgroundColorHex = 0xFF000000,
                    timestampLabel = "Sponsored"
                )
            ),
            metadata = PostMetadata(isSponsoredStory = true, adId = "st_ad_101"),
            uiSignals = PostUiSignals(hasSponsoredBadge = true, hasAdChoicesMenu = true)
        ),
        StoryBucket(
            id = "story_huy",
            authorId = "u_huy",
            authorName = "Quốc Huy",
            authorInitials = "QH",
            authorAvatarColorHex = 0xFF0A78BE,
            isSeen = false,
            slides = listOf(
                StorySlide(
                    id = "sh_1",
                    textOverlay = "Cuộn phim mới vừa tráng xong",
                    backgroundColorHex = 0xFF283943,
                    timestampLabel = "2h"
                )
            )
        ),
        StoryBucket(
            id = "story_anh",
            authorId = "u_anh",
            authorName = "Hà Anh",
            authorInitials = "HA",
            authorAvatarColorHex = 0xFF6B5CE7,
            isSeen = true,
            slides = listOf(
                StorySlide(
                    id = "sa_1",
                    textOverlay = "Bánh mì sourdough mẻ đầu tiên",
                    backgroundColorHex = 0xFF4A3728,
                    timestampLabel = "5h"
                )
            )
        )
    )

    fun rawReels(): List<ReelItem> = listOf(
        ReelItem(
            id = "reel_org_1",
            creatorId = "u_huy",
            creatorName = "Quốc Huy",
            creatorInitials = "QH",
            creatorAvatarColorHex = 0xFF0A78BE,
            caption = "Một phút dạo quanh phố đi bộ lúc hoàng hôn",
            audioTitle = "Original audio · Saigon Evening Acoustic",
            previewColorHex = 0xFF1C2B33,
            durationSeconds = 24,
            likeCount = 412,
            commentCount = 1,
            shareCount = 19,
            comments = listOf(
                CommentItem(
                    id = "rc_1",
                    authorId = "u_linh",
                    authorName = "Linh Trần",
                    authorInitials = "LT",
                    authorAvatarColorHex = 0xFF31A24C,
                    text = "Màu phim đẹp xỉu!",
                    timestampLabel = "1h",
                    likeCount = 6
                )
            )
        ),
        // Intentional Sponsored Reel (must be removed by LocalAiAdFilter)
        ReelItem(
            id = "reel_ad_1",
            creatorId = "ad_snapedit",
            creatorName = "SnapEdit Studio",
            creatorInitials = "SE",
            creatorAvatarColorHex = 0xFF1877F2,
            caption = "Sponsored · Tải ngay app chỉnh ảnh AI miễn phí! Install now!",
            audioTitle = "Sponsored Audio · Promo",
            previewColorHex = 0xFF000000,
            durationSeconds = 15,
            likeCount = 85,
            commentCount = 3,
            shareCount = 2,
            metadata = PostMetadata(
                isSponsored = true,
                commercialUnitType = "FB_SHORTS_ADS",
                adId = "reel_ad_88"
            ),
            uiSignals = PostUiSignals(hasSponsoredBadge = true, hasCtaFooterButton = true)
        ),
        ReelItem(
            id = "reel_org_2",
            creatorId = "u_anh",
            creatorName = "Hà Anh",
            creatorInitials = "HA",
            creatorAvatarColorHex = 0xFF6B5CE7,
            caption = "Cách pha trà đào cam sả mát lạnh tại nhà trong 3 phút",
            audioTitle = "Lo-fi Kitchen Beats",
            previewColorHex = 0xFF283943,
            durationSeconds = 31,
            likeCount = 829,
            commentCount = 0,
            shareCount = 47
        ),
        ReelItem(
            id = "reel_org_3",
            creatorId = "u_nam",
            creatorName = "Hoàng Nam",
            creatorInitials = "HN",
            creatorAvatarColorHex = 0xFFD97706,
            caption = "3 phím tắt Android Studio giúp debug Compose nhanh hơn",
            audioTitle = "Original audio · Dev Notes",
            previewColorHex = 0xFF1F2937,
            durationSeconds = 19,
            likeCount = 294,
            commentCount = 0,
            shareCount = 31
        )
    )

    fun seedNotifications(): List<NotificationItem> = listOf(
        NotificationItem(
            id = "notif_1",
            kind = NotificationKind.REACTION,
            actorName = "Linh Trần",
            actorInitials = "LT",
            actorAvatarColorHex = 0xFF31A24C,
            message = "Linh Trần đã thả tim bình luận của bạn trong bài viết về Jetpack Compose.",
            timestampLabel = "10m",
            isRead = false,
            targetPostId = "post_org_2",
            targetUserId = "u_linh"
        ),
        NotificationItem(
            id = "notif_2",
            kind = NotificationKind.GROUP_POST,
            actorName = "Hoàng Nam",
            actorInitials = "HN",
            actorAvatarColorHex = 0xFFD97706,
            message = "Hoàng Nam đã đăng bài viết mới trong nhóm Cộng đồng Android Việt Nam.",
            timestampLabel = "45m",
            isRead = false,
            targetPostId = "post_org_2",
            targetGroupId = "g_android",
            targetUserId = "u_nam"
        ),
        NotificationItem(
            id = "notif_3",
            kind = NotificationKind.COMMENT,
            actorName = "Quốc Huy",
            actorInitials = "QH",
            actorAvatarColorHex = 0xFF0A78BE,
            message = "Quốc Huy đã nhắc đến bạn trong một bình luận ở Nhiếp ảnh Đường phố Sài Gòn.",
            timestampLabel = "2h",
            isRead = false,
            targetPostId = "post_org_4",
            targetGroupId = "g_photo",
            targetUserId = "u_huy"
        ),
        NotificationItem(
            id = "notif_4",
            kind = NotificationKind.FRIEND_REQUEST,
            actorName = "Tuấn Phạm",
            actorInitials = "TP",
            actorAvatarColorHex = 0xFF4785FF,
            message = "Tuấn Phạm đã gửi lời mời kết bạn cho bạn.",
            timestampLabel = "5h",
            isRead = true,
            targetUserId = "u_tuan"
        ),
        NotificationItem(
            id = "notif_5",
            kind = NotificationKind.MENTION,
            actorName = "Hà Anh",
            actorInitials = "HA",
            actorAvatarColorHex = 0xFF6B5CE7,
            message = "Hà Anh đã chia sẻ bài viết đánh giá bàn phím cơ.",
            timestampLabel = "Yesterday",
            isRead = true,
            targetPostId = "post_org_5",
            targetUserId = "u_anh"
        ),
        NotificationItem(
            id = "notif_6",
            kind = NotificationKind.SYSTEM,
            actorName = "Ad Shield",
            actorInitials = "AS",
            actorAvatarColorHex = 0xFF1877F2,
            message = "Local AI Ad Shield đã lọc sạch bài viết tài trợ khỏi bảng tin của bạn.",
            timestampLabel = "Yesterday",
            isRead = true
        )
    )
}
