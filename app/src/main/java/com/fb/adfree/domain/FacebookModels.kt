package com.fb.adfree.domain

enum class ReactionType(val label: String, val apiKey: String) {
    LIKE("Like", "LIKE"),
    LOVE("Love", "LOVE"),
    CARE("Care", "SUPPORT"),
    HAHA("Haha", "HAHA"),
    WOW("Wow", "WOW"),
    SAD("Sad", "SORRY"),
    ANGRY("Angry", "ANGER")
}

data class UserProfile(
    val id: String,
    val name: String,
    val avatarColorHex: Long,
    val avatarInitials: String,
    val avatarUrl: String? = null,
    val coverColorHex: Long = 0xFF1877F2,
    val coverUrl: String? = null,
    val bio: String = "",
    val workplace: String = "",
    val city: String = "",
    val friendsCount: Int = 0,
    val mutualFriendsCount: Int = 0,
    val isFriend: Boolean = false
)

data class PostMetadata(
    val isSponsored: Boolean = false,
    val isSponsoredStory: Boolean = false,
    val hasSponsoredData: Boolean = false,
    val adId: String? = null,
    val adGroupId: String? = null,
    val campaignId: String? = null,
    val adClientToken: String? = null,
    val isBoostedPost: Boolean = false,
    val isPaidPartnership: Boolean = false,
    val commercialUnitType: String? = null,
    val ctaType: String? = null,
    val trackingNodesCount: Int = 0,
    val externalDomain: String? = null
)

data class PostUiSignals(
    val hasSponsoredBadge: Boolean = false,
    val hasObfuscatedBadge: Boolean = false,
    val hasPaidPartnershipLabel: Boolean = false,
    val hasCtaFooterButton: Boolean = false,
    val hasAdChoicesMenu: Boolean = false,
    val hasExternalShopCard: Boolean = false,
    val hasLeadGenFormCard: Boolean = false,
    val isMidCardAdSlot: Boolean = false
)

data class CommentItem(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorInitials: String,
    val authorAvatarColorHex: Long,
    val text: String,
    val timestampLabel: String,
    val likeCount: Int = 0,
    val isLikedByViewer: Boolean = false,
    val isViewerAuthor: Boolean = false,
    val parentCommentId: String? = null
)

data class FeedPost(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorInitials: String,
    val authorAvatarColorHex: Long,
    val authorAvatarUrl: String? = null,
    val isVerifiedAuthor: Boolean = false,
    val groupId: String? = null,
    val groupName: String? = null,
    val timestampLabel: String,
    val privacyLabel: String = "Public",
    val text: String,
    val mediaImageUrl: String? = null,
    val mediaAspectRatio: Float = 1.33f,
    val mediaAccentColorHex: Long? = null,
    val mediaCaption: String? = null,
    val linkTitle: String? = null,
    val linkUrl: String? = null,
    val ctaLabel: String? = null,
    val reactionCounts: Map<ReactionType, Int> = emptyMap(),
    val viewerReaction: ReactionType? = null,
    val comments: List<CommentItem> = emptyList(),
    val shareCount: Int = 0,
    val metadata: PostMetadata = PostMetadata(),
    val uiSignals: PostUiSignals = PostUiSignals()
)

data class StorySlide(
    val id: String,
    val textOverlay: String,
    val backgroundColorHex: Long,
    val imageUrl: String? = null,
    val timestampLabel: String
)

data class StoryBucket(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorInitials: String,
    val authorAvatarColorHex: Long,
    val isViewerStory: Boolean = false,
    val isSeen: Boolean = false,
    val slides: List<StorySlide>,
    val metadata: PostMetadata = PostMetadata(),
    val uiSignals: PostUiSignals = PostUiSignals()
)

data class ReelItem(
    val id: String,
    val creatorId: String,
    val creatorName: String,
    val creatorInitials: String,
    val creatorAvatarColorHex: Long,
    val caption: String,
    val audioTitle: String,
    val videoUrl: String? = null,
    val previewColorHex: Long,
    val durationSeconds: Int,
    val likeCount: Int,
    val commentCount: Int,
    val shareCount: Int,
    val isLikedByViewer: Boolean = false,
    val comments: List<CommentItem> = emptyList(),
    val metadata: PostMetadata = PostMetadata(),
    val uiSignals: PostUiSignals = PostUiSignals()
)

enum class NotificationKind { REACTION, COMMENT, GROUP_POST, FRIEND_REQUEST, MENTION, SYSTEM }

data class NotificationItem(
    val id: String,
    val kind: NotificationKind,
    val actorName: String,
    val actorInitials: String,
    val actorAvatarColorHex: Long,
    val message: String,
    val timestampLabel: String,
    val isRead: Boolean = false,
    val targetPostId: String? = null,
    val targetGroupId: String? = null,
    val targetUserId: String? = null
)

data class GroupInfo(
    val id: String,
    val name: String,
    val category: String,
    val memberCountLabel: String,
    val coverColorHex: Long,
    val description: String,
    val isJoined: Boolean
)

enum class SearchFilter { ALL, PEOPLE, POSTS, GROUPS }

data class SearchResults(
    val query: String,
    val people: List<UserProfile>,
    val posts: List<FeedPost>,
    val groups: List<GroupInfo>
)

sealed class AuthSession {
    data object LoggedOut : AuthSession()
    data class Authenticated(
        val userId: String,
        val accessToken: String,
        val cookies: Map<String, String>,
        val viewer: UserProfile
    ) : AuthSession()
}

data class SavedAccount(
    val accountKey: String,
    val userId: String,
    val displayName: String,
    val avatarInitials: String,
    val avatarColorHex: Long,
    val avatarUrl: String? = null,
    val lastActiveEpochMs: Long = 0L
) {
    companion object {
        fun keyForSession(session: AuthSession): String? = when (session) {
            AuthSession.LoggedOut -> null
            is AuthSession.Authenticated -> "auth_${session.userId.ifBlank { "me" }}"
        }
    }
}
