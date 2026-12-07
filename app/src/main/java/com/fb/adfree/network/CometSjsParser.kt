package com.fb.adfree.network

import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.NotificationKind
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.StorySlide
import com.fb.adfree.domain.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Extracts structured native domain models from Facebook Comet / MTouch `<script type="application/json" data-sjs>`
 * payloads on `www.facebook.com` and `m.facebook.com` without any WebView dependency.
 */
internal object CometSjsParser {

    data class CometPageBundle(
        val viewer: UserProfile?,
        val posts: List<FeedPost>,
        val stories: List<StoryBucket>,
        val reels: List<ReelItem>,
        val groups: List<GroupInfo>,
        val notifications: List<NotificationItem>,
        val people: List<UserProfile>
    )

    private val SJS_SCRIPT_REGEX = Regex(
        """<script\b[^>]*type\s*=\s*["']application/json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val CURRENT_USER_BLOCK_REGEX = Regex(
        """"CurrentUserInitialData"\s*,\s*\[\]\s*,\s*\{(.{1,1200})""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    private val USER_ID_FIELD_REGEX = Regex(""""USER_ID"\s*:\s*"([^"]*)"""")
    private val ACCOUNT_ID_FIELD_REGEX = Regex(""""ACCOUNT_ID"\s*:\s*"([^"]*)"""")
    private val NAME_FIELD_REGEX = Regex(""""NAME"\s*:\s*"((?:\\.|[^"\\])*)"""")
    private val SHORT_NAME_FIELD_REGEX = Regex(""""SHORT_NAME"\s*:\s*"((?:\\.|[^"\\])*)"""")
    private val TITLE_REGEX = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    private val FRIENDS_TEXT_COUNT_REGEX = Regex("""(\d[\d.,]*)\s*(?:người bạn|bạn bè|friends)\b""", RegexOption.IGNORE_CASE)

    fun extractCurrentUserId(html: String): String? {
        val block = CURRENT_USER_BLOCK_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
        val uid = USER_ID_FIELD_REGEX.find(block)?.groupValues?.getOrNull(1)
            ?.ifBlank { ACCOUNT_ID_FIELD_REGEX.find(block)?.groupValues?.getOrNull(1).orEmpty() }
        return uid?.takeIf { it.isNotEmpty() }
    }

    fun extractProfileAndBundleFromHtml(
        html: String,
        targetUserId: String,
        isViewer: Boolean
    ): Pair<UserProfile?, CometPageBundle> {
        val block = if (isViewer) CURRENT_USER_BLOCK_REGEX.find(html)?.groupValues?.getOrNull(1) else null
        val uidFromBlock = block?.let { b ->
            USER_ID_FIELD_REGEX.find(b)?.groupValues?.getOrNull(1)
                ?.takeIf { it.isNotBlank() && it != "0" }
                ?: ACCOUNT_ID_FIELD_REGEX.find(b)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() && it != "0" }
        }
        val rawNameFromBlock = block?.let { b ->
            NAME_FIELD_REGEX.find(b)?.groupValues?.getOrNull(1)?.let(::decodeJsonStringLiteral)
                ?.takeIf { it.isNotBlank() }
                ?: SHORT_NAME_FIELD_REGEX.find(b)?.groupValues?.getOrNull(1)?.let(::decodeJsonStringLiteral)
                    ?.takeIf { it.isNotBlank() }
        }

        val effectiveTargetId = uidFromBlock ?: targetUserId
        val bundle = parseHtmlBundle(html, fallbackViewerId = effectiveTargetId, maxScripts = 600)
        val sjsViewer = bundle.viewer

        val resolvedId = if (isViewer) {
            uidFromBlock ?: sjsViewer?.id ?: return (null to bundle)
        } else {
            sjsViewer?.id ?: targetUserId.takeIf { it.isNotBlank() } ?: return (null to bundle)
        }
        if (resolvedId == "0") return (null to bundle)

        val titleCandidate = TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.let(::cleanHtmlTitle)
        val friendsFromHtmlText = FRIENDS_TEXT_COUNT_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.replace(".", "")
            ?.replace(",", "")
            ?.toIntOrNull() ?: 0

        val resolvedName = rawNameFromBlock
            ?: sjsViewer?.name?.takeIf { it != "Facebook User" }
            ?: titleCandidate
            ?: "Facebook User"

        val profile = UserProfile(
            id = resolvedId,
            name = resolvedName,
            avatarColorHex = avatarColorFor(resolvedId),
            avatarInitials = initialsFor(resolvedName),
            avatarUrl = sjsViewer?.avatarUrl,
            coverColorHex = sjsViewer?.coverColorHex ?: 0xFF1877F2,
            coverUrl = sjsViewer?.coverUrl,
            bio = sjsViewer?.bio.orEmpty(),
            workplace = sjsViewer?.workplace.orEmpty(),
            city = sjsViewer?.city.orEmpty(),
            friendsCount = maxOf(sjsViewer?.friendsCount ?: 0, friendsFromHtmlText),
            isFriend = true
        )
        return profile to bundle
    }

    fun parseHtmlBundle(
        html: String,
        fallbackViewerId: String,
        maxScripts: Int = 600
    ): CometPageBundle {
        val posts = ArrayList<FeedPost>()
        val seenPostKeys = HashSet<String>()
        val stories = ArrayList<StoryBucket>()
        val seenStoryAuthors = HashSet<String>()
        val reels = ArrayList<ReelItem>()
        val seenReelIds = HashSet<String>()
        val groups = ArrayList<GroupInfo>()
        val seenGroupIds = HashSet<String>()
        val notifications = ArrayList<NotificationItem>()
        val seenNotifIds = HashSet<String>()
        val people = ArrayList<UserProfile>()
        val seenPeopleIds = HashSet<String>()

        var bestViewer: UserProfile? = null
        var scriptCount = 0

        for (match in SJS_SCRIPT_REGEX.findAll(html)) {
            if (scriptCount++ >= maxScripts) break
            val raw = match.groupValues[1].trim()
            if (raw.length < 20 || !raw.startsWith("{")) continue

            val root = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            val walker = SjsTreeWalker(
                targetViewerId = fallbackViewerId,
                posts = posts,
                seenPostKeys = seenPostKeys,
                stories = stories,
                seenStoryAuthors = seenStoryAuthors,
                reels = reels,
                seenReelIds = seenReelIds,
                groups = groups,
                seenGroupIds = seenGroupIds,
                notifications = notifications,
                seenNotifIds = seenNotifIds,
                people = people,
                seenPeopleIds = seenPeopleIds
            )
            walker.walk(root, depth = 0)
            bestViewer = mergeViewerProfiles(bestViewer, walker.discoveredViewer)
        }

        // Also populate Reels from any video posts discovered on the page if dedicated reel nodes were few
        if (reels.isEmpty()) {
            for (p in posts) {
                if (p.mediaImageUrl != null && reels.size < 15) {
                    val rid = "vid_${p.id}"
                    if (seenReelIds.add(rid)) {
                        reels += ReelItem(
                            id = rid,
                            creatorId = p.authorId,
                            creatorName = p.authorName,
                            creatorInitials = p.authorInitials,
                            creatorAvatarColorHex = p.authorAvatarColorHex,
                            caption = p.text,
                            audioTitle = "Original audio · ${p.authorName}",
                            videoUrl = null,
                            previewColorHex = p.authorAvatarColorHex,
                            durationSeconds = 30,
                            likeCount = p.reactionCounts.values.sum(),
                            commentCount = p.comments.size,
                            shareCount = p.shareCount,
                            metadata = p.metadata,
                            uiSignals = p.uiSignals
                        )
                    }
                }
            }
        }

        return CometPageBundle(
            viewer = bestViewer,
            posts = posts,
            stories = stories,
            reels = reels,
            groups = groups,
            notifications = notifications,
            people = people
        )
    }

    fun toSearchResults(bundle: CometPageBundle, query: String): SearchResults {
        return SearchResults(
            query = query,
            people = bundle.people,
            posts = bundle.posts,
            groups = bundle.groups
        )
    }

    private class SjsTreeWalker(
        private val targetViewerId: String,
        private val posts: MutableList<FeedPost>,
        private val seenPostKeys: MutableSet<String>,
        private val stories: MutableList<StoryBucket>,
        private val seenStoryAuthors: MutableSet<String>,
        private val reels: MutableList<ReelItem>,
        private val seenReelIds: MutableSet<String>,
        private val groups: MutableList<GroupInfo>,
        private val seenGroupIds: MutableSet<String>,
        private val notifications: MutableList<NotificationItem>,
        private val seenNotifIds: MutableSet<String>,
        private val people: MutableList<UserProfile>,
        private val seenPeopleIds: MutableSet<String>
    ) {
        var discoveredViewer: UserProfile? = null

        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 64) return
            when (node) {
                is JSONObject -> {
                    val storyExtractedHere = inspectObject(node)
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        // Avoid descending inside comet_sections of an already-parsed outer Story so we don't duplicate inner sub-stories
                        if (storyExtractedHere && k == "comet_sections") {
                            continue
                        }
                        walk(node.opt(k), depth + 1)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i), depth + 1)
                    }
                }
            }
        }

        private fun inspectObject(obj: JSONObject): Boolean {
            var extractedStory = false
            val typename = obj.optString("__typename")

            // 1. Check User / Profile node
            if (typename == "User" || obj.has("profile_picture") || obj.has("cover_photo")) {
                tryExtractUser(obj)
            }

            // 2. Check Comet Story / FeedUnit node
            if (typename == "Story" || (obj.has("comet_sections") && obj.optJSONObject("comet_sections") != null)) {
                if (posts.size < 40) {
                    extractCometStory(obj)?.let { post ->
                        extractedStory = true
                        val dedup = "${post.authorName}|${post.text.take(90)}|${post.mediaImageUrl.orEmpty()}"
                        if (seenPostKeys.add(dedup) && seenPostKeys.add("id:${post.id}")) {
                            posts += post
                        }
                        val gid = post.groupId
                        val gname = post.groupName
                        if (!gid.isNullOrBlank() && !gname.isNullOrBlank() && groups.size < 30 && seenGroupIds.add(gid)) {
                            groups += GroupInfo(
                                id = gid,
                                name = gname,
                                category = "Nhóm Facebook",
                                memberCountLabel = "Nhóm đã tham gia",
                                coverColorHex = avatarColorFor(gid),
                                description = gname,
                                isJoined = true
                            )
                        }
                    }
                }
            }

            // 3. Check Story Tray Bucket
            if ((typename.contains("StoryBucket", ignoreCase = true) ||
                    typename.contains("UnifiedStory", ignoreCase = true) ||
                    obj.has("unified_stories") ||
                    obj.has("story_card_seen_state")) && stories.size < 20
            ) {
                extractStoryBucket(obj)?.let { bucket ->
                    if (seenStoryAuthors.add(bucket.authorId)) {
                        stories += bucket
                    }
                }
            }

            // 4. Check Reel / Short-form Video node
            if ((typename == "Video" || typename.contains("ShortFormVideo", ignoreCase = true) || obj.has("playable_url")) &&
                reels.size < 25
            ) {
                extractReel(obj)?.let { reel ->
                    if (seenReelIds.add(reel.id)) {
                        reels += reel
                    }
                }
            }

            // 5. Check Group node
            if ((typename == "Group" || obj.has("group_member_profiles") || obj.has("GroupHeader")) &&
                groups.size < 30
            ) {
                extractGroup(obj)?.let { group ->
                    if (seenGroupIds.add(group.id)) {
                        groups += group
                    }
                }
            }

            // 6. Check Notification node
            if ((typename == "Notification" || typename.contains("Notification", ignoreCase = true) || obj.has("notif_id") || obj.has("notif_image")) &&
                notifications.size < 35
            ) {
                extractNotification(obj)?.let { notif ->
                    if (seenNotifIds.add(notif.id)) {
                        notifications += notif
                    }
                }
            }
            return extractedStory
        }

        private fun tryExtractUser(obj: JSONObject) {
            val id = obj.optString("id").takeIf {
                it.isNotBlank() && (it.all(Char::isDigit) || it == targetViewerId)
            } ?: return
            val name = obj.optString("name").trim()
            if (name.isBlank() || name.equals("Facebook", ignoreCase = true)) return

            val avatarUri = findFirstImageUri(obj.optJSONObject("profile_picture"))
                ?: obj.optString("profile_picture_uri").takeIf { it.startsWith("http") }
            val coverUri = findFirstImageUri(obj.optJSONObject("cover_photo"))
            val bioText = obj.optJSONObject("profile_status_text")?.optString("text")
                ?: obj.optJSONObject("bio_text")?.optString("text")
                ?: obj.optString("bio_text").takeIf { !it.startsWith("{") }
            val socialContextText = obj.optJSONObject("profile_social_context")?.optString("text").orEmpty()
            val friendsFromText = FRIENDS_TEXT_COUNT_REGEX.find(socialContextText)?.groupValues?.getOrNull(1)
                ?.replace(".", "")
                ?.replace(",", "")
                ?.toIntOrNull() ?: 0
            val friendsCount = maxOf(obj.optJSONObject("friends")?.optInt("count", 0) ?: 0, friendsFromText)

            val profile = UserProfile(
                id = id,
                name = name,
                avatarColorHex = avatarColorFor(id),
                avatarInitials = initialsFor(name),
                avatarUrl = avatarUri,
                coverUrl = coverUri,
                bio = bioText.orEmpty(),
                friendsCount = friendsCount,
                isFriend = true
            )

            if (id == targetViewerId) {
                discoveredViewer = mergeViewerProfiles(discoveredViewer, profile)
            } else if (people.size < 30 && seenPeopleIds.add(id)) {
                people += profile
            }
        }

        private fun extractCometStory(storyNode: JSONObject): FeedPost? {
            val cometSections = storyNode.optJSONObject("comet_sections")

            // Actor extraction (outer story OR comet_sections.context_layout / content / title)
            val actorObj = findFirstActor(storyNode)
                ?: findFirstActor(cometSections)
            val authorName = actorObj?.optString("name")?.trim()?.takeIf { it.isNotBlank() }
                ?: return null
            val authorId = actorObj.optString("id").ifBlank { "u_${abs(authorName.hashCode())}" }
            val authorAvatarUrl = findFirstImageUri(actorObj.optJSONObject("profile_picture"))
                ?: actorObj.optString("avatar_url").takeIf { it.startsWith("http") }
            val isVerified = actorObj.optBoolean("is_verified", false)

            // Message text extraction
            val text = findStoryMessageText(storyNode, cometSections).trim()

            // Attachment / media extraction
            val attachmentInfo = findAttachmentInfo(storyNode, cometSections)
            if (text.isBlank() && attachmentInfo.imageUrl == null && attachmentInfo.linkTitle == null) {
                return null
            }

            // Group context ("to" -> Group)
            val groupTarget = findGroupTarget(storyNode, cometSections)
            val groupId = groupTarget?.first
            val groupName = groupTarget?.second

            // Creation timestamp
            val creationEpochSec = findLongByKey(cometSections ?: storyNode, "creation_time", maxDepth = 9)
                ?: storyNode.optLong("creation_time", 0L).takeIf { it > 0L }
            val timestampLabel = storyNode.optString("timestamp_label").takeIf { it.isNotBlank() }
                ?: creationEpochSec?.let(::formatRelativeTime)
                ?: "Recently"

            // Feedback counts & comments
            val reactionCount = findReactionCount(storyNode, cometSections)
            val shareCount = findShareCount(storyNode, cometSections)
            val comments = findCommentsList(storyNode, cometSections)

            // Sponsored / Ad detection signals (deep scan inside comet_sections.context_layout.metadata + sponsored_data)
            val sponsoredSignals = detectSponsoredSignals(storyNode, cometSections, attachmentInfo.ctaLabel)

            val rawId = storyNode.optString("post_id")
                .ifBlank { storyNode.optString("id") }
                .ifBlank { "comet_${abs((authorName + text).hashCode())}" }

            return FeedPost(
                id = rawId,
                authorId = authorId,
                authorName = authorName,
                authorInitials = initialsFor(authorName),
                authorAvatarColorHex = avatarColorFor(authorId),
                authorAvatarUrl = authorAvatarUrl,
                isVerifiedAuthor = isVerified,
                groupId = groupId,
                groupName = groupName,
                timestampLabel = if (sponsoredSignals.first.isSponsored || sponsoredSignals.first.hasSponsoredData) {
                    "Sponsored"
                } else {
                    timestampLabel
                },
                privacyLabel = if (groupName != null) "Group" else "Public",
                text = text,
                mediaImageUrl = attachmentInfo.imageUrl,
                linkTitle = attachmentInfo.linkTitle,
                linkUrl = attachmentInfo.linkUrl,
                ctaLabel = attachmentInfo.ctaLabel,
                reactionCounts = if (reactionCount > 0) mapOf(ReactionType.LIKE to reactionCount) else emptyMap(),
                comments = comments,
                shareCount = shareCount,
                metadata = sponsoredSignals.first,
                uiSignals = sponsoredSignals.second
            )
        }

        private fun extractStoryBucket(obj: JSONObject): StoryBucket? {
            val owner = obj.optJSONObject("story_bucket_owner")
                ?: obj.optJSONObject("owner")
                ?: findFirstActor(obj)
                ?: return null
            val authorName = owner.optString("name").trim().takeIf { it.isNotBlank() } ?: return null
            val authorId = owner.optString("id").ifBlank { "st_${abs(authorName.hashCode())}" }
            val previewImg = findFirstImageUri(obj)
            val id = obj.optString("id").ifBlank { "bucket_$authorId" }
            val isSponsored = hasKeyNonNullDeep(obj, "sponsored_data", maxDepth = 6) ||
                obj.optBoolean("is_sponsored", false)

            return StoryBucket(
                id = id,
                authorId = authorId,
                authorName = authorName,
                authorInitials = initialsFor(authorName),
                authorAvatarColorHex = avatarColorFor(authorId),
                isViewerStory = authorId == targetViewerId,
                isSeen = false,
                slides = listOf(
                    StorySlide(
                        id = "${id}_s0",
                        textOverlay = authorName,
                        backgroundColorHex = avatarColorFor(authorId),
                        imageUrl = previewImg,
                        timestampLabel = "Recent"
                    )
                ),
                metadata = PostMetadata(isSponsored = isSponsored, isSponsoredStory = isSponsored, hasSponsoredData = isSponsored),
                uiSignals = PostUiSignals(hasSponsoredBadge = isSponsored)
            )
        }

        private fun extractReel(obj: JSONObject): ReelItem? {
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val owner = obj.optJSONObject("owner")
                ?: findFirstActor(obj.optJSONObject("creation_story"))
                ?: return null
            val creatorName = owner.optString("name").trim().takeIf { it.isNotBlank() } ?: return null
            val creatorId = owner.optString("id").ifBlank { "reel_u_${abs(creatorName.hashCode())}" }
            val caption = findStoryMessageText(obj.optJSONObject("creation_story") ?: obj, null)
                .ifBlank { obj.optString("title").orEmpty() }
            val videoUrl = obj.optString("playable_url_quality_hd")
                .ifBlank { obj.optString("playable_url") }
                .ifBlank { obj.optString("browser_native_hd_url") }
                .ifBlank { obj.optString("browser_native_sd_url") }
                .takeIf { it.startsWith("http") }
            if (videoUrl == null && caption.isBlank()) return null

            val durationSec = ((obj.optLong("length_in_second", 0L).takeIf { it > 0 }
                ?: (obj.optLong("playable_duration_in_ms", 25000L) / 1000L))).toInt().coerceIn(5, 600)
            val isSponsored = hasKeyNonNullDeep(obj, "sponsored_data", maxDepth = 5)

            return ReelItem(
                id = id,
                creatorId = creatorId,
                creatorName = creatorName,
                creatorInitials = initialsFor(creatorName),
                creatorAvatarColorHex = avatarColorFor(creatorId),
                caption = caption.ifBlank { "Video từ $creatorName" },
                audioTitle = "Âm thanh gốc · $creatorName",
                videoUrl = videoUrl,
                previewColorHex = avatarColorFor(creatorId),
                durationSeconds = durationSec,
                likeCount = findReactionCount(obj, null),
                commentCount = 0,
                shareCount = 0,
                metadata = PostMetadata(isSponsored = isSponsored, hasSponsoredData = isSponsored),
                uiSignals = PostUiSignals(hasSponsoredBadge = isSponsored)
            )
        }

        private fun extractGroup(obj: JSONObject): GroupInfo? {
            if (obj.optString("__typename").let { it.isNotEmpty() && it != "Group" }) return null
            val id = obj.optString("id").takeIf { it.isNotBlank() && it.length >= 5 } ?: return null
            val name = obj.optString("name").trim().takeIf { it.length >= 2 } ?: return null
            val memberText = obj.optJSONObject("group_member_profiles")?.optInt("count", 0)
                ?.takeIf { it > 0 }?.let { "$it thành viên" }
                ?: obj.optJSONObject("social_context")?.optString("text")?.takeIf { it.isNotBlank() }
                ?: "Nhóm cộng đồng"
            val desc = obj.optJSONObject("description")?.optString("text")
                ?: obj.optString("visibility_sentence")
                ?: name

            return GroupInfo(
                id = id,
                name = name,
                category = "Nhóm Facebook",
                memberCountLabel = memberText,
                coverColorHex = avatarColorFor(id),
                description = desc,
                isJoined = true
            )
        }

        private fun extractNotification(obj: JSONObject): NotificationItem? {
            val id = obj.optString("notif_id")
                .ifBlank { obj.optString("id") }
                .takeIf { it.isNotBlank() } ?: return null
            val bodyText = obj.optJSONObject("body")?.optString("text")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("title")?.optString("text")?.takeIf { it.isNotBlank() }
                ?: return null
            if (bodyText.length < 4) return null

            val seenState = obj.optString("seen_state")
            val isRead = seenState.contains("SEEN_AND_READ", ignoreCase = true) || obj.optBoolean("is_read", false)
            val creationSec = obj.optLong("creation_time", 0L).takeIf { it > 0L }
                ?: findLongByKey(obj, "timestamp", maxDepth = 4)
            val actorName = bodyText.split(" ").take(3).joinToString(" ").ifBlank { "Facebook" }

            return NotificationItem(
                id = id,
                kind = NotificationKind.REACTION,
                actorName = actorName,
                actorInitials = initialsFor(actorName),
                actorAvatarColorHex = avatarColorFor(id),
                message = bodyText,
                timestampLabel = creationSec?.let(::formatRelativeTime) ?: "Mới đây",
                isRead = isRead
            )
        }
    }

    private data class AttachmentExtract(
        val imageUrl: String?,
        val linkTitle: String?,
        val linkUrl: String?,
        val ctaLabel: String?
    )

    private fun findFirstActor(node: Any?, depth: Int = 0): JSONObject? {
        if (node == null || depth > 18) return null
        when (node) {
            is JSONObject -> {
                val actors = node.optJSONArray("actors")
                if (actors != null && actors.length() > 0) {
                    val first = actors.optJSONObject(0)
                    if (first != null && first.optString("name").isNotBlank()) return first
                }
                for (priorityKey in listOf("context_layout", "title", "actor_photo", "content", "story", "comet_sections")) {
                    if (node.has(priorityKey)) {
                        findFirstActor(node.opt(priorityKey), depth + 1)?.let { return it }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    findFirstActor(node.opt(k), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findFirstActor(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findStoryMessageText(storyNode: JSONObject, cometSections: JSONObject?): String {
        storyNode.optJSONObject("message")?.optString("text")?.takeIf { it.isNotBlank() }?.let { return it }
        val contentSection = cometSections?.optJSONObject("content")
        if (contentSection != null) {
            findMessageTextDeep(contentSection, 0)?.let { return it }
        }
        return findMessageTextDeep(storyNode, 0).orEmpty()
    }

    private fun findMessageTextDeep(node: Any?, depth: Int): String? {
        if (node == null || depth > 18) return null
        when (node) {
            is JSONObject -> {
                val msgObj = node.optJSONObject("message")
                val txt = msgObj?.optString("text")?.trim()
                if (!txt.isNullOrBlank()) return txt
                for (prio in listOf("message_container", "story", "comet_sections", "content")) {
                    if (node.has(prio)) {
                        findMessageTextDeep(node.opt(prio), depth + 1)?.let { return it }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k == "feedback" || k == "comments") continue
                    findMessageTextDeep(node.opt(k), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findMessageTextDeep(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findAttachmentInfo(storyNode: JSONObject, cometSections: JSONObject?): AttachmentExtract {
        val searchRoot: Any = cometSections?.optJSONObject("content") ?: storyNode
        val img = findAttachmentMediaUri(searchRoot, 0)
        val linkTitle = findStringUnderObjectKey(searchRoot, "title_with_entities", "text", 0)
        val linkUrl = findExternalUrl(searchRoot, 0)
        val cta = findCtaTitle(searchRoot, 0)
        return AttachmentExtract(img, linkTitle, linkUrl, cta)
    }

    private fun findAttachmentMediaUri(node: Any?, depth: Int): String? {
        if (node == null || depth > 18) return null
        when (node) {
            is JSONObject -> {
                for (imgKey in listOf("photo_image", "image", "large_share_image", "card_image")) {
                    val uri = node.optJSONObject(imgKey)?.optString("uri")
                    if (!uri.isNullOrBlank() && uri.startsWith("http")) return uri
                }
                val prefThumb = node.optJSONObject("preferred_thumbnail")?.optJSONObject("image")?.optString("uri")
                if (!prefThumb.isNullOrBlank() && prefThumb.startsWith("http")) return prefThumb

                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k == "actor_photo" || k == "profile_picture" || k == "actors" || k == "feedback") continue
                    findAttachmentMediaUri(node.opt(k), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findAttachmentMediaUri(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findFirstImageUri(node: Any?, depth: Int = 0): String? {
        if (node == null || depth > 7) return null
        when (node) {
            is JSONObject -> {
                val direct = node.optString("uri")
                if (direct.startsWith("http")) return direct
                val keys = node.keys()
                while (keys.hasNext()) {
                    findFirstImageUri(node.opt(keys.next()), depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findFirstImageUri(node.opt(i), depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findGroupTarget(storyNode: JSONObject, cometSections: JSONObject?): Pair<String, String>? {
        val root: Any = cometSections?.optJSONObject("context_layout") ?: storyNode
        return findGroupTargetDeep(root, 0)
    }

    private fun findGroupTargetDeep(node: Any?, depth: Int): Pair<String, String>? {
        if (node == null || depth > 8) return null
        if (node is JSONObject) {
            val toObj = node.optJSONObject("to")
            if (toObj != null && (toObj.optString("__typename") == "Group" || toObj.optString("name").isNotBlank())) {
                val gid = toObj.optString("id")
                val gname = toObj.optString("name")
                if (gid.isNotBlank() && gname.isNotBlank()) return gid to gname
            }
            val keys = node.keys()
            while (keys.hasNext()) {
                findGroupTargetDeep(node.opt(keys.next()), depth + 1)?.let { return it }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                findGroupTargetDeep(node.opt(i), depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun findReactionCount(storyNode: JSONObject, cometSections: JSONObject?): Int {
        val fbRoot: Any = cometSections?.optJSONObject("feedback") ?: storyNode
        return findCountUnderKey(fbRoot, listOf("reaction_count", "reactors", "likers"), 0)
    }

    private fun findShareCount(storyNode: JSONObject, cometSections: JSONObject?): Int {
        val fbRoot: Any = cometSections?.optJSONObject("feedback") ?: storyNode
        return findCountUnderKey(fbRoot, listOf("share_count", "reshares"), 0)
    }

    private fun findCountUnderKey(node: Any?, targetKeys: List<String>, depth: Int): Int {
        if (node == null || depth > 18) return 0
        if (node is JSONObject) {
            for (tk in targetKeys) {
                val sub = node.optJSONObject(tk)
                if (sub != null && sub.has("count")) {
                    return sub.optInt("count", 0)
                }
            }
            val keys = node.keys()
            while (keys.hasNext()) {
                val c = findCountUnderKey(node.opt(keys.next()), targetKeys, depth + 1)
                if (c > 0) return c
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                val c = findCountUnderKey(node.opt(i), targetKeys, depth + 1)
                if (c > 0) return c
            }
        }
        return 0
    }

    private fun findCommentsList(storyNode: JSONObject, cometSections: JSONObject?): List<CommentItem> {
        val out = ArrayList<CommentItem>()
        collectCommentsDeep(cometSections?.optJSONObject("feedback") ?: storyNode, out, 0)
        return out
    }

    private fun collectCommentsDeep(node: Any?, out: MutableList<CommentItem>, depth: Int) {
        if (node == null || depth > 11 || out.size >= 10) return
        if (node is JSONObject) {
            if (node.optString("__typename") == "Comment") {
                val author = node.optJSONObject("author")
                val body = node.optJSONObject("body")?.optString("text").orEmpty()
                val name = author?.optString("name").orEmpty()
                if (name.isNotBlank() && body.isNotBlank()) {
                    val aid = author?.optString("id").orEmpty().ifBlank { "c_u_${out.size}" }
                    out += CommentItem(
                        id = node.optString("id").ifBlank { "cmt_${out.size}" },
                        authorId = aid,
                        authorName = name,
                        authorInitials = initialsFor(name),
                        authorAvatarColorHex = avatarColorFor(aid),
                        text = body,
                        timestampLabel = "Recent"
                    )
                    return
                }
            }
            val keys = node.keys()
            while (keys.hasNext()) {
                collectCommentsDeep(node.opt(keys.next()), out, depth + 1)
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                collectCommentsDeep(node.opt(i), out, depth + 1)
            }
        }
    }

    private fun detectSponsoredSignals(
        storyNode: JSONObject,
        cometSections: JSONObject?,
        ctaLabel: String?
    ): Pair<PostMetadata, PostUiSignals> {
        var hasSponsoredData = false
        var hasSponsoredStrategy = false
        var adId: String? = null
        var clientToken: String? = null
        var isPaidPartnership = false

        fun scan(n: Any?, d: Int) {
            if (n == null || d > 10) return
            if (n is JSONObject) {
                val tn = n.optString("__typename")
                if (tn.contains("Sponsored", ignoreCase = true) || tn.contains("AdFeedUnit", ignoreCase = true)) {
                    hasSponsoredStrategy = true
                }
                if (tn.contains("BrandedContent", ignoreCase = true) || n.optBoolean("is_paid_partnership", false)) {
                    isPaidPartnership = true
                }
                val sd = n.optJSONObject("sponsored_data")
                if (sd != null) {
                    hasSponsoredData = true
                    adId = adId ?: sd.optString("ad_id").takeIf { it.isNotBlank() }
                    clientToken = clientToken ?: sd.optString("client_token").takeIf { it.isNotBlank() }
                }
                if (n.optBoolean("is_sponsored", false)) {
                    hasSponsoredStrategy = true
                }
                val directAdId = n.optString("ad_id").takeIf { it.isNotBlank() && it != "null" }
                if (directAdId != null) {
                    adId = adId ?: directAdId
                    hasSponsoredData = true
                }
                val keys = n.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k == "comments") continue
                    scan(n.opt(k), d + 1)
                }
            } else if (n is JSONArray) {
                for (i in 0 until n.length()) scan(n.opt(i), d + 1)
            }
        }

        scan(storyNode, 0)
        if (cometSections != null) scan(cometSections, 0)

        val isAd = hasSponsoredData || hasSponsoredStrategy || adId != null
        val meta = PostMetadata(
            isSponsored = isAd,
            hasSponsoredData = hasSponsoredData,
            adId = adId,
            adClientToken = clientToken,
            isPaidPartnership = isPaidPartnership,
            ctaType = ctaLabel
        )
        val ui = PostUiSignals(
            hasSponsoredBadge = isAd,
            hasPaidPartnershipLabel = isPaidPartnership,
            hasCtaFooterButton = !ctaLabel.isNullOrBlank(),
            hasAdChoicesMenu = hasSponsoredData
        )
        return meta to ui
    }

    private fun findStringUnderObjectKey(node: Any?, objKey: String, fieldKey: String, depth: Int): String? {
        if (node == null || depth > 10) return null
        if (node is JSONObject) {
            val sub = node.optJSONObject(objKey)?.optString(fieldKey)?.takeIf { it.isNotBlank() }
            if (sub != null) return sub
            val keys = node.keys()
            while (keys.hasNext()) {
                findStringUnderObjectKey(node.opt(keys.next()), objKey, fieldKey, depth + 1)?.let { return it }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                findStringUnderObjectKey(node.opt(i), objKey, fieldKey, depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun findExternalUrl(node: Any?, depth: Int): String? {
        if (node == null || depth > 9) return null
        if (node is JSONObject) {
            val u = node.optString("external_url").ifBlank { node.optString("web_link") }
            if (u.startsWith("http")) return u
            val keys = node.keys()
            while (keys.hasNext()) {
                findExternalUrl(node.opt(keys.next()), depth + 1)?.let { return it }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                findExternalUrl(node.opt(i), depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun findCtaTitle(node: Any?, depth: Int): String? {
        if (node == null || depth > 10) return null
        if (node is JSONObject) {
            val actionLinks = node.optJSONArray("action_links")
            if (actionLinks != null && actionLinks.length() > 0) {
                val t = actionLinks.optJSONObject(0)?.optString("title")?.takeIf { it.isNotBlank() }
                if (t != null) return t
            }
            val keys = node.keys()
            while (keys.hasNext()) {
                findCtaTitle(node.opt(keys.next()), depth + 1)?.let { return it }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                findCtaTitle(node.opt(i), depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun findLongByKey(node: Any?, targetKey: String, maxDepth: Int, depth: Int = 0): Long? {
        if (node == null || depth > maxDepth) return null
        if (node is JSONObject) {
            if (node.has(targetKey)) {
                val v = node.optLong(targetKey, 0L)
                if (v > 0L) return v
            }
            val keys = node.keys()
            while (keys.hasNext()) {
                findLongByKey(node.opt(keys.next()), targetKey, maxDepth, depth + 1)?.let { return it }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                findLongByKey(node.opt(i), targetKey, maxDepth, depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun hasKeyNonNullDeep(node: Any?, targetKey: String, maxDepth: Int, depth: Int = 0): Boolean {
        if (node == null || depth > maxDepth) return false
        if (node is JSONObject) {
            if (node.has(targetKey) && !node.isNull(targetKey)) return true
            val keys = node.keys()
            while (keys.hasNext()) {
                if (hasKeyNonNullDeep(node.opt(keys.next()), targetKey, maxDepth, depth + 1)) return true
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                if (hasKeyNonNullDeep(node.opt(i), targetKey, maxDepth, depth + 1)) return true
            }
        }
        return false
    }

    private fun mergeViewerProfiles(current: UserProfile?, candidate: UserProfile?): UserProfile? {
        if (candidate == null) return current
        if (current == null) return candidate
        return current.copy(
            name = if (current.name == "Facebook User" && candidate.name != "Facebook User") candidate.name else current.name,
            avatarUrl = current.avatarUrl ?: candidate.avatarUrl,
            coverUrl = current.coverUrl ?: candidate.coverUrl,
            bio = current.bio.ifBlank { candidate.bio },
            workplace = current.workplace.ifBlank { candidate.workplace },
            city = current.city.ifBlank { candidate.city },
            friendsCount = maxOf(current.friendsCount, candidate.friendsCount)
        )
    }

    private fun decodeJsonStringLiteral(rawInner: String): String {
        return runCatching {
            JSONArray("[\"$rawInner\"]").getString(0)
        }.getOrDefault(rawInner)
    }

    private fun cleanHtmlTitle(raw: String): String? {
        val cleaned = raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&quot;", "\"")
            .replace(Regex("^\\(\\d+\\)\\s*"), "")
            .replace(Regex("\\s*\\|\\s*Facebook$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*Facebook$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank() ||
            cleaned.equals("Facebook", ignoreCase = true) ||
            cleaned.contains("Đăng nhập", ignoreCase = true) ||
            cleaned.contains("Log in", ignoreCase = true)
        ) {
            return null
        }
        return cleaned
    }

    private fun formatRelativeTime(epochSec: Long): String {
        val nowSec = System.currentTimeMillis() / 1000L
        val diff = (nowSec - epochSec).coerceAtLeast(0L)
        return when {
            diff < 60L -> "Vừa xong"
            diff < 3600L -> "${diff / 60L} phút"
            diff < 86400L -> "${diff / 3600L} giờ"
            diff < 86400L * 7 -> "${diff / 86400L} ngày"
            else -> "${diff / (86400L * 7)} tuần"
        }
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
}
