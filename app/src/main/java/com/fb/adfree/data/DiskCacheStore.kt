package com.fb.adfree.data

import com.fb.adfree.ai.AdShieldStats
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class DiskCacheStore(private val filesDir: File) {

    data class CachedSnapshot(
        val viewerProfile: UserProfile?,
        val profiles: Map<String, UserProfile>,
        val feedPosts: List<FeedPost>,
        val stories: List<StoryBucket>,
        val reels: List<ReelItem>,
        val notifications: List<NotificationItem>,
        val groups: List<GroupInfo>,
        val adShieldStats: AdShieldStats
    )

    internal val storageDir: File
        get() = filesDir

    private fun resolveCacheFile(accountKey: String?): File {
        if (accountKey.isNullOrBlank()) return File(filesDir, CACHE_FILE_NAME)
        val safeKey = accountKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        return File(filesDir, "fb_cache_$safeKey.json")
    }

    fun loadSnapshot(accountKey: String? = null): CachedSnapshot? {
        val primary = resolveCacheFile(accountKey)
        val file = if (primary.exists() && primary.isFile) {
            primary
        } else if (accountKey != null) {
            return null
        } else {
            primary
        }
        if (!file.exists() || !file.isFile) return null
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val root = JSONObject(raw)

            val viewerProfile = root.optJSONObject("viewerProfile")?.let { FileSessionStore.decodeProfile(it) }

            val profiles = LinkedHashMap<String, UserProfile>()
            val profilesArr = root.optJSONArray("profiles") ?: JSONArray()
            for (i in 0 until profilesArr.length()) {
                val p = FileSessionStore.decodeProfile(profilesArr.getJSONObject(i))
                profiles[p.id] = p
            }

            val feedPosts = decodeFeedPosts(root.optJSONArray("feedPosts") ?: JSONArray())
            val stories = decodeStories(root.optJSONArray("stories") ?: JSONArray())
            val reels = decodeReels(root.optJSONArray("reels") ?: JSONArray())
            val notifications = decodeNotifications(root.optJSONArray("notifications") ?: JSONArray())
            val groups = decodeGroups(root.optJSONArray("groups") ?: JSONArray())
            val stats = decodeStats(root.optJSONObject("adShieldStats"))

            CachedSnapshot(
                viewerProfile = viewerProfile,
                profiles = profiles,
                feedPosts = feedPosts,
                stories = stories,
                reels = reels,
                notifications = notifications,
                groups = groups,
                adShieldStats = stats
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveSnapshot(snapshot: CachedSnapshot, accountKey: String? = null) {
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        val targetFile = resolveCacheFile(accountKey)
        val root = JSONObject().apply {
            if (snapshot.viewerProfile != null) {
                put("viewerProfile", FileSessionStore.encodeProfile(snapshot.viewerProfile))
            }
            put("profiles", JSONArray().apply {
                snapshot.profiles.values.forEach { put(FileSessionStore.encodeProfile(it)) }
            })
            put("feedPosts", encodeFeedPosts(snapshot.feedPosts))
            put("stories", encodeStories(snapshot.stories))
            put("reels", encodeReels(snapshot.reels))
            put("notifications", encodeNotifications(snapshot.notifications))
            put("groups", encodeGroups(snapshot.groups))
            put("adShieldStats", encodeStats(snapshot.adShieldStats))
        }

        val tmpFile = File(filesDir, "${targetFile.name}.tmp")
        tmpFile.writeText(root.toString(), Charsets.UTF_8)
        if (targetFile.exists()) {
            targetFile.delete()
        }
        if (!tmpFile.renameTo(targetFile)) {
            targetFile.writeText(root.toString(), Charsets.UTF_8)
            tmpFile.delete()
        }
    }

    fun clear(accountKey: String? = null) {
        val targetFile = resolveCacheFile(accountKey)
        if (targetFile.exists()) targetFile.delete()
        val tmp = File(filesDir, "${targetFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
    }

    private fun encodeFeedPosts(list: List<FeedPost>): JSONArray = JSONArray().apply {
        for (p in list) {
            put(JSONObject().apply {
                put("id", p.id)
                put("authorId", p.authorId)
                put("authorName", p.authorName)
                put("authorInitials", p.authorInitials)
                put("authorAvatarColorHex", p.authorAvatarColorHex)
                put("authorAvatarUrl", p.authorAvatarUrl ?: JSONObject.NULL)
                put("isVerifiedAuthor", p.isVerifiedAuthor)
                put("groupId", p.groupId ?: JSONObject.NULL)
                put("groupName", p.groupName ?: JSONObject.NULL)
                put("timestampLabel", p.timestampLabel)
                put("privacyLabel", p.privacyLabel)
                put("text", p.text)
                put("mediaImageUrl", p.mediaImageUrl ?: JSONObject.NULL)
                put("mediaAspectRatio", p.mediaAspectRatio.toDouble())
                put("mediaAccentColorHex", p.mediaAccentColorHex ?: JSONObject.NULL)
                put("mediaCaption", p.mediaCaption ?: JSONObject.NULL)
                put("linkTitle", p.linkTitle ?: JSONObject.NULL)
                put("linkUrl", p.linkUrl ?: JSONObject.NULL)
                put("ctaLabel", p.ctaLabel ?: JSONObject.NULL)
                put("reactionCounts", JSONObject().apply {
                    p.reactionCounts.forEach { (k, v) -> put(k.name, v) }
                })
                put("viewerReaction", p.viewerReaction?.name ?: JSONObject.NULL)
                put("comments", encodeComments(p.comments))
                put("shareCount", p.shareCount)
                put("metadata", encodeMetadata(p.metadata))
                put("uiSignals", encodeUiSignals(p.uiSignals))
            })
        }
    }

    private fun decodeFeedPosts(arr: JSONArray): List<FeedPost> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        val rxObj = obj.optJSONObject("reactionCounts") ?: JSONObject()
        val rxMap = LinkedHashMap<ReactionType, Int>()
        val keys = rxObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            runCatching { ReactionType.valueOf(k) }.getOrNull()?.let { type ->
                rxMap[type] = rxObj.optInt(k, 0)
            }
        }
        val viewerRx = optNonNullString(obj, "viewerReaction")?.let {
            runCatching { ReactionType.valueOf(it) }.getOrNull()
        }
        FeedPost(
            id = obj.optString("id"),
            authorId = obj.optString("authorId"),
            authorName = obj.optString("authorName"),
            authorInitials = obj.optString("authorInitials"),
            authorAvatarColorHex = obj.optLong("authorAvatarColorHex", 0xFF1877F2),
            authorAvatarUrl = optNonNullString(obj, "authorAvatarUrl"),
            isVerifiedAuthor = obj.optBoolean("isVerifiedAuthor", false),
            groupId = optNonNullString(obj, "groupId"),
            groupName = optNonNullString(obj, "groupName"),
            timestampLabel = obj.optString("timestampLabel"),
            privacyLabel = obj.optString("privacyLabel", "Public"),
            text = obj.optString("text"),
            mediaImageUrl = optNonNullString(obj, "mediaImageUrl"),
            mediaAspectRatio = obj.optDouble("mediaAspectRatio", 1.33).toFloat(),
            mediaAccentColorHex = if (obj.has("mediaAccentColorHex") && !obj.isNull("mediaAccentColorHex")) {
                obj.optLong("mediaAccentColorHex")
            } else {
                null
            },
            mediaCaption = optNonNullString(obj, "mediaCaption"),
            linkTitle = optNonNullString(obj, "linkTitle"),
            linkUrl = optNonNullString(obj, "linkUrl"),
            ctaLabel = optNonNullString(obj, "ctaLabel"),
            reactionCounts = rxMap,
            viewerReaction = viewerRx,
            comments = decodeComments(obj.optJSONArray("comments") ?: JSONArray()),
            shareCount = obj.optInt("shareCount", 0),
            metadata = decodeMetadata(obj.optJSONObject("metadata")),
            uiSignals = decodeUiSignals(obj.optJSONObject("uiSignals"))
        )
    }

    private fun encodeComments(list: List<CommentItem>): JSONArray = JSONArray().apply {
        for (c in list) {
            put(JSONObject().apply {
                put("id", c.id)
                put("authorId", c.authorId)
                put("authorName", c.authorName)
                put("authorInitials", c.authorInitials)
                put("authorAvatarColorHex", c.authorAvatarColorHex)
                put("text", c.text)
                put("timestampLabel", c.timestampLabel)
                put("likeCount", c.likeCount)
                put("isLikedByViewer", c.isLikedByViewer)
                put("isViewerAuthor", c.isViewerAuthor)
                put("parentCommentId", c.parentCommentId ?: JSONObject.NULL)
            })
        }
    }

    private fun decodeComments(arr: JSONArray): List<CommentItem> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        CommentItem(
            id = obj.optString("id"),
            authorId = obj.optString("authorId"),
            authorName = obj.optString("authorName"),
            authorInitials = obj.optString("authorInitials"),
            authorAvatarColorHex = obj.optLong("authorAvatarColorHex", 0xFF1877F2),
            text = obj.optString("text"),
            timestampLabel = obj.optString("timestampLabel"),
            likeCount = obj.optInt("likeCount", 0),
            isLikedByViewer = obj.optBoolean("isLikedByViewer", false),
            isViewerAuthor = obj.optBoolean("isViewerAuthor", false),
            parentCommentId = optNonNullString(obj, "parentCommentId")
        )
    }

    private fun encodeStories(list: List<StoryBucket>): JSONArray = JSONArray().apply {
        for (s in list) {
            put(JSONObject().apply {
                put("id", s.id)
                put("authorId", s.authorId)
                put("authorName", s.authorName)
                put("authorInitials", s.authorInitials)
                put("authorAvatarColorHex", s.authorAvatarColorHex)
                put("isViewerStory", s.isViewerStory)
                put("isSeen", s.isSeen)
                put("slides", JSONArray().apply {
                    for (slide in s.slides) {
                        put(JSONObject().apply {
                            put("id", slide.id)
                            put("textOverlay", slide.textOverlay)
                            put("backgroundColorHex", slide.backgroundColorHex)
                            put("imageUrl", slide.imageUrl ?: JSONObject.NULL)
                            put("timestampLabel", slide.timestampLabel)
                        })
                    }
                })
                put("metadata", encodeMetadata(s.metadata))
                put("uiSignals", encodeUiSignals(s.uiSignals))
            })
        }
    }

    private fun decodeStories(arr: JSONArray): List<StoryBucket> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        val slidesArr = obj.optJSONArray("slides") ?: JSONArray()
        val slides = List(slidesArr.length()) { idx ->
            val sl = slidesArr.getJSONObject(idx)
            StorySlide(
                id = sl.optString("id"),
                textOverlay = sl.optString("textOverlay"),
                backgroundColorHex = sl.optLong("backgroundColorHex", 0xFF1C2B33),
                imageUrl = optNonNullString(sl, "imageUrl"),
                timestampLabel = sl.optString("timestampLabel")
            )
        }
        StoryBucket(
            id = obj.optString("id"),
            authorId = obj.optString("authorId"),
            authorName = obj.optString("authorName"),
            authorInitials = obj.optString("authorInitials"),
            authorAvatarColorHex = obj.optLong("authorAvatarColorHex", 0xFF1877F2),
            isViewerStory = obj.optBoolean("isViewerStory", false),
            isSeen = obj.optBoolean("isSeen", false),
            slides = slides,
            metadata = decodeMetadata(obj.optJSONObject("metadata")),
            uiSignals = decodeUiSignals(obj.optJSONObject("uiSignals"))
        )
    }

    private fun encodeReels(list: List<ReelItem>): JSONArray = JSONArray().apply {
        for (r in list) {
            put(JSONObject().apply {
                put("id", r.id)
                put("creatorId", r.creatorId)
                put("creatorName", r.creatorName)
                put("creatorInitials", r.creatorInitials)
                put("creatorAvatarColorHex", r.creatorAvatarColorHex)
                put("caption", r.caption)
                put("audioTitle", r.audioTitle)
                put("videoUrl", r.videoUrl ?: JSONObject.NULL)
                put("previewColorHex", r.previewColorHex)
                put("durationSeconds", r.durationSeconds)
                put("likeCount", r.likeCount)
                put("commentCount", r.commentCount)
                put("shareCount", r.shareCount)
                put("isLikedByViewer", r.isLikedByViewer)
                put("comments", encodeComments(r.comments))
                put("metadata", encodeMetadata(r.metadata))
                put("uiSignals", encodeUiSignals(r.uiSignals))
            })
        }
    }

    private fun decodeReels(arr: JSONArray): List<ReelItem> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        ReelItem(
            id = obj.optString("id"),
            creatorId = obj.optString("creatorId"),
            creatorName = obj.optString("creatorName"),
            creatorInitials = obj.optString("creatorInitials"),
            creatorAvatarColorHex = obj.optLong("creatorAvatarColorHex", 0xFF1877F2),
            caption = obj.optString("caption"),
            audioTitle = obj.optString("audioTitle"),
            videoUrl = optNonNullString(obj, "videoUrl"),
            previewColorHex = obj.optLong("previewColorHex", 0xFF1C2B33),
            durationSeconds = obj.optInt("durationSeconds", 15),
            likeCount = obj.optInt("likeCount", 0),
            commentCount = obj.optInt("commentCount", 0),
            shareCount = obj.optInt("shareCount", 0),
            isLikedByViewer = obj.optBoolean("isLikedByViewer", false),
            comments = decodeComments(obj.optJSONArray("comments") ?: JSONArray()),
            metadata = decodeMetadata(obj.optJSONObject("metadata")),
            uiSignals = decodeUiSignals(obj.optJSONObject("uiSignals"))
        )
    }

    private fun encodeNotifications(list: List<NotificationItem>): JSONArray = JSONArray().apply {
        for (n in list) {
            put(JSONObject().apply {
                put("id", n.id)
                put("kind", n.kind.name)
                put("actorName", n.actorName)
                put("actorInitials", n.actorInitials)
                put("actorAvatarColorHex", n.actorAvatarColorHex)
                put("message", n.message)
                put("timestampLabel", n.timestampLabel)
                put("isRead", n.isRead)
                put("targetPostId", n.targetPostId ?: JSONObject.NULL)
                put("targetGroupId", n.targetGroupId ?: JSONObject.NULL)
                put("targetUserId", n.targetUserId ?: JSONObject.NULL)
            })
        }
    }

    private fun decodeNotifications(arr: JSONArray): List<NotificationItem> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        NotificationItem(
            id = obj.optString("id"),
            kind = runCatching { NotificationKind.valueOf(obj.optString("kind")) }
                .getOrDefault(NotificationKind.REACTION),
            actorName = obj.optString("actorName"),
            actorInitials = obj.optString("actorInitials"),
            actorAvatarColorHex = obj.optLong("actorAvatarColorHex", 0xFF1877F2),
            message = obj.optString("message"),
            timestampLabel = obj.optString("timestampLabel"),
            isRead = obj.optBoolean("isRead", false),
            targetPostId = optNonNullString(obj, "targetPostId"),
            targetGroupId = optNonNullString(obj, "targetGroupId"),
            targetUserId = optNonNullString(obj, "targetUserId")
        )
    }

    private fun encodeGroups(list: List<GroupInfo>): JSONArray = JSONArray().apply {
        for (g in list) {
            put(JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("category", g.category)
                put("memberCountLabel", g.memberCountLabel)
                put("coverColorHex", g.coverColorHex)
                put("description", g.description)
                put("isJoined", g.isJoined)
            })
        }
    }

    private fun decodeGroups(arr: JSONArray): List<GroupInfo> = List(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        GroupInfo(
            id = obj.optString("id"),
            name = obj.optString("name"),
            category = obj.optString("category"),
            memberCountLabel = obj.optString("memberCountLabel"),
            coverColorHex = obj.optLong("coverColorHex", 0xFF1877F2),
            description = obj.optString("description"),
            isJoined = obj.optBoolean("isJoined", false)
        )
    }

    private fun encodeStats(stats: AdShieldStats): JSONObject = JSONObject().apply {
        put("totalScanned", stats.totalScanned)
        put("blockedCount", stats.blockedCount)
        put("feedBlockedCount", stats.feedBlockedCount)
        put("storiesBlockedCount", stats.storiesBlockedCount)
        put("reelsBlockedCount", stats.reelsBlockedCount)
        put("lastBlockedReasons", JSONArray(stats.lastBlockedReasons))
        put("learnedSamplesCount", stats.learnedSamplesCount)
    }

    private fun decodeStats(obj: JSONObject?): AdShieldStats {
        if (obj == null) return AdShieldStats()
        val reasonsArr = obj.optJSONArray("lastBlockedReasons") ?: JSONArray()
        return AdShieldStats(
            totalScanned = obj.optInt("totalScanned", 0),
            blockedCount = obj.optInt("blockedCount", 0),
            feedBlockedCount = obj.optInt("feedBlockedCount", 0),
            storiesBlockedCount = obj.optInt("storiesBlockedCount", 0),
            reelsBlockedCount = obj.optInt("reelsBlockedCount", 0),
            lastBlockedReasons = List(reasonsArr.length()) { idx -> reasonsArr.optString(idx) },
            learnedSamplesCount = obj.optInt("learnedSamplesCount", 0)
        )
    }

    private fun encodeMetadata(m: PostMetadata): JSONObject = JSONObject().apply {
        put("isSponsored", m.isSponsored)
        put("isSponsoredStory", m.isSponsoredStory)
        put("hasSponsoredData", m.hasSponsoredData)
        put("adId", m.adId ?: JSONObject.NULL)
        put("adGroupId", m.adGroupId ?: JSONObject.NULL)
        put("campaignId", m.campaignId ?: JSONObject.NULL)
        put("adClientToken", m.adClientToken ?: JSONObject.NULL)
        put("isBoostedPost", m.isBoostedPost)
        put("isPaidPartnership", m.isPaidPartnership)
        put("commercialUnitType", m.commercialUnitType ?: JSONObject.NULL)
        put("ctaType", m.ctaType ?: JSONObject.NULL)
        put("trackingNodesCount", m.trackingNodesCount)
        put("externalDomain", m.externalDomain ?: JSONObject.NULL)
    }

    private fun decodeMetadata(obj: JSONObject?): PostMetadata {
        if (obj == null) return PostMetadata()
        return PostMetadata(
            isSponsored = obj.optBoolean("isSponsored", false),
            isSponsoredStory = obj.optBoolean("isSponsoredStory", false),
            hasSponsoredData = obj.optBoolean("hasSponsoredData", false),
            adId = optNonNullString(obj, "adId"),
            adGroupId = optNonNullString(obj, "adGroupId"),
            campaignId = optNonNullString(obj, "campaignId"),
            adClientToken = optNonNullString(obj, "adClientToken"),
            isBoostedPost = obj.optBoolean("isBoostedPost", false),
            isPaidPartnership = obj.optBoolean("isPaidPartnership", false),
            commercialUnitType = optNonNullString(obj, "commercialUnitType"),
            ctaType = optNonNullString(obj, "ctaType"),
            trackingNodesCount = obj.optInt("trackingNodesCount", 0),
            externalDomain = optNonNullString(obj, "externalDomain")
        )
    }

    private fun encodeUiSignals(u: PostUiSignals): JSONObject = JSONObject().apply {
        put("hasSponsoredBadge", u.hasSponsoredBadge)
        put("hasObfuscatedBadge", u.hasObfuscatedBadge)
        put("hasPaidPartnershipLabel", u.hasPaidPartnershipLabel)
        put("hasCtaFooterButton", u.hasCtaFooterButton)
        put("hasAdChoicesMenu", u.hasAdChoicesMenu)
        put("hasExternalShopCard", u.hasExternalShopCard)
        put("hasLeadGenFormCard", u.hasLeadGenFormCard)
        put("isMidCardAdSlot", u.isMidCardAdSlot)
    }

    private fun decodeUiSignals(obj: JSONObject?): PostUiSignals {
        if (obj == null) return PostUiSignals()
        return PostUiSignals(
            hasSponsoredBadge = obj.optBoolean("hasSponsoredBadge", false),
            hasObfuscatedBadge = obj.optBoolean("hasObfuscatedBadge", false),
            hasPaidPartnershipLabel = obj.optBoolean("hasPaidPartnershipLabel", false),
            hasCtaFooterButton = obj.optBoolean("hasCtaFooterButton", false),
            hasAdChoicesMenu = obj.optBoolean("hasAdChoicesMenu", false),
            hasExternalShopCard = obj.optBoolean("hasExternalShopCard", false),
            hasLeadGenFormCard = obj.optBoolean("hasLeadGenFormCard", false),
            isMidCardAdSlot = obj.optBoolean("isMidCardAdSlot", false)
        )
    }

    private fun optNonNullString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    companion object {
        private const val CACHE_FILE_NAME = "fb_cache.json"
    }
}
