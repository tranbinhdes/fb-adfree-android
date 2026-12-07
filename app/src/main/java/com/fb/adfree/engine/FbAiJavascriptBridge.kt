package com.fb.adfree.engine

import android.webkit.JavascriptInterface
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import com.fb.adfree.network.SecretRedactor
import kotlin.math.abs

/**
 * Native Kotlin `@JavascriptInterface` bridge connecting live Facebook DOM & GraphQL stream units
 * directly to our on-device AI classifier (`LocalAiAdFilter` / `OnDeviceAdClassifier`).
 *
 * Runs 100% locally on the device (< 0.3ms per unit) with zero external AI network calls.
 */
class FbAiJavascriptBridge(
    private val aiAdFilter: LocalAiAdFilter,
    private val onStatsUpdated: (AdShieldStats) -> Unit,
    private val onViewerSynced: (userId: String, displayName: String, avatarUrl: String?) -> Unit,
    private val onThemeColorUpdated: (String) -> Unit = {},
    private val onContentViewedCallback: (
        id: String,
        type: String,
        author: String,
        title: String,
        url: String,
        thumbnailUrl: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    private val onUnreadCountsCallback: (notifCount: Int, messageCount: Int) -> Unit = { _, _ -> },
    private val onWebNotificationCallback: (title: String, body: String, url: String) -> Unit = { _, _, _ -> },
    private val onNotificationsPayloadCallback: (rawHtml: String, allowNotify: Boolean) -> Unit = { _, _ -> },
    private val onMessagesPayloadCallback: (rawHtml: String, allowNotify: Boolean) -> Unit = { _, _ -> },
    private val onTranslateRequestCallback: (nodeId: String, rawText: String) -> Unit = { _, _ -> },
    private val onVideoSubtitleTranslateCallback: (seqId: String, rawText: String) -> Unit = { _, _ -> }
) {

    private val lock = Any()
    private val evaluatedUnits = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
            return size > MAX_REMEMBERED_UNITS
        }
    }

    private var totalScanned = 0
    private var totalBlocked = 0
    private var feedBlocked = 0
    private val recentReasons = ArrayDeque<String>()

    @JavascriptInterface
    fun evaluateFeedUnit(
        unitId: String?,
        author: String?,
        subtitle: String?,
        bodyText: String?,
        ctaText: String?,
        explicitAdMarker: Boolean
    ): Boolean {
        val safeAuthor = author?.trim().orEmpty().take(80)
        val safeBody = bodyText?.trim().orEmpty().take(500)
        val safeSubtitle = subtitle?.trim().orEmpty().take(60)
        val safeCta = ctaText?.trim().orEmpty().take(50).takeIf { it.isNotBlank() }
        if (safeBody.isBlank() && safeAuthor.isBlank() && !explicitAdMarker) {
            return false
        }

        val normalizedKey = (unitId?.takeIf { it.isNotBlank() }
            ?: "hash_${abs((safeAuthor + "|" + safeBody.take(120)).hashCode())}")

        synchronized(lock) {
            evaluatedUnits[normalizedKey]?.let { return it }
        }

        val syntheticPost = FeedPost(
            id = normalizedKey,
            authorId = "web_${abs(safeAuthor.hashCode())}",
            authorName = safeAuthor.ifBlank { "Facebook" },
            authorInitials = "FB",
            authorAvatarColorHex = 0xFF1877F2,
            timestampLabel = if (explicitAdMarker) "Sponsored" else safeSubtitle.ifBlank { "Recent" },
            text = safeBody,
            ctaLabel = safeCta,
            metadata = PostMetadata(
                isSponsored = explicitAdMarker,
                hasSponsoredData = explicitAdMarker
            ),
            uiSignals = PostUiSignals(
                hasSponsoredBadge = explicitAdMarker
            )
        )

        val result = aiAdFilter.filterFeedPosts(listOf(syntheticPost))
        // Strict zero-false-positive policy on live Facebook DOM: only block when explicitAdMarker is verified
        // so organic group/friend posts discussing deals, AI, or links never lose inner content!
        val blockedByAi = explicitAdMarker && result.cleanItems.isEmpty()

        val snapshot = synchronized(lock) {
            evaluatedUnits[normalizedKey] = blockedByAi
            totalScanned++
            if (blockedByAi) {
                totalBlocked++
                feedBlocked++
                val reason = result.stats.lastBlockedReasons.lastOrNull() ?: "ai_classifier:$normalizedKey"
                pushReasonLocked(reason)
            }
            buildSnapshotLocked(result.stats.learnedSamplesCount)
        }
        onStatsUpdated(snapshot)
        return blockedByAi
    }

    @JavascriptInterface
    fun onDomAdHidden(reason: String?) {
        val cleanReason = SecretRedactor.redact(reason?.take(80) ?: "dom_sponsored")
        val snapshot = synchronized(lock) {
            totalScanned++
            totalBlocked++
            feedBlocked++
            pushReasonLocked(cleanReason)
            buildSnapshotLocked(0)
        }
        onStatsUpdated(snapshot)
    }

    @JavascriptInterface
    fun recordNetworkAdSignal(reason: String?) {
        val cleanReason = SecretRedactor.redact(reason?.take(80) ?: "network_ad_blocked")
        val snapshot = synchronized(lock) {
            totalScanned++
            totalBlocked++
            pushReasonLocked(cleanReason)
            buildSnapshotLocked(0)
        }
        onStatsUpdated(snapshot)
    }

    @JavascriptInterface
    fun onViewerDetected(userId: String?, displayName: String?, avatarUrl: String?) {
        val cleanUid = userId?.trim().orEmpty().filter { it.isDigit() }
        val cleanName = displayName?.trim().orEmpty()
            .takeIf { it.length in 2..60 && !it.equals("Facebook", ignoreCase = true) }
            .orEmpty()
        val cleanAvatar = avatarUrl?.trim()?.takeIf { it.startsWith("http") }
        if (cleanUid.isNotEmpty() || cleanName.isNotEmpty()) {
            onViewerSynced(cleanUid, cleanName, cleanAvatar)
        }
    }

    @JavascriptInterface
    fun onThemeColorChanged(hexColor: String?) {
        val cleaned = hexColor?.trim().orEmpty()
        if (cleaned.startsWith("#") && (cleaned.length == 7 || cleaned.length == 4)) {
            onThemeColorUpdated(cleaned)
        }
    }

    @JavascriptInterface
    fun onContentViewed(
        contentId: String?,
        type: String?,
        author: String?,
        title: String?,
        url: String?,
        thumbnailUrl: String? = null
    ) {
        val cleanUrl = url?.trim().orEmpty()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) return
        val cleanType = if (type?.trim().equals("reel", ignoreCase = true) || cleanUrl.contains("/reel/")) {
            "reel"
        } else {
            "post"
        }
        val cleanId = contentId?.trim().orEmpty().ifBlank { "${cleanType}_${abs(cleanUrl.hashCode())}" }
        val cleanAuthor = author?.trim().orEmpty().take(64).ifBlank { if (cleanType == "reel") "Facebook Reels" else "Bài viết Facebook" }
        val cleanTitle = title?.trim().orEmpty().replace(Regex("\\s+"), " ").take(110)
        val cleanThumb = thumbnailUrl?.trim().orEmpty()
            .takeIf { (it.startsWith("https://") || it.startsWith("http://")) && it.length <= 1200 }
            .orEmpty()
        onContentViewedCallback(cleanId, cleanType, cleanAuthor, cleanTitle, cleanUrl, cleanThumb)
    }

    @JavascriptInterface
    fun onUnreadCountsDetected(notifCount: Int, messageCount: Int) {
        val safeNotif = notifCount.coerceIn(0, 999)
        val safeMsg = messageCount.coerceIn(0, 999)
        onUnreadCountsCallback(safeNotif, safeMsg)
    }

    @JavascriptInterface
    fun onWebNotification(title: String?, body: String?, url: String?) {
        val cleanTitle = title?.trim().orEmpty().take(90).ifBlank { "Thông báo Facebook" }
        val cleanBody = body?.trim().orEmpty().take(240)
        if (cleanBody.isBlank()) return
        val cleanUrl = url?.trim().orEmpty()
            .takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: "https://m.facebook.com/notifications.php"
        onWebNotificationCallback(cleanTitle, cleanBody, cleanUrl)
    }

    @JavascriptInterface
    fun onNotificationsPayload(rawHtml: String?, allowNotify: Boolean) {
        val payload = rawHtml?.take(350_000).orEmpty()
        if (payload.isNotBlank()) {
            onNotificationsPayloadCallback(payload, allowNotify)
        }
    }

    @JavascriptInterface
    fun onMessagesPayload(rawHtml: String?, allowNotify: Boolean) {
        val payload = rawHtml?.take(350_000).orEmpty()
        if (payload.isNotBlank()) {
            onMessagesPayloadCallback(payload, allowNotify)
        }
    }

    @JavascriptInterface
    fun requestAutoTranslate(nodeId: String?, rawText: String?) {
        val id = nodeId?.trim().orEmpty().take(40)
        val txt = rawText?.trim().orEmpty().take(700)
        if (id.isNotBlank() && txt.length >= 4) {
            onTranslateRequestCallback(id, txt)
        }
    }

    @JavascriptInterface
    fun requestVideoSubtitleTranslate(seqId: String?, rawText: String?) {
        val id = seqId?.trim().orEmpty().take(40)
        val txt = rawText?.trim().orEmpty().take(360)
        if (id.isNotBlank() && txt.length >= 2) {
            onVideoSubtitleTranslateCallback(id, txt)
        }
    }

    fun recordInterceptedAdUrl(hostOrReason: String) {
        recordNetworkAdSignal("net_block:$hostOrReason")
    }

    private fun pushReasonLocked(reason: String) {
        if (recentReasons.size >= 10) {
            recentReasons.removeFirst()
        }
        recentReasons.addLast(SecretRedactor.redact(reason))
    }

    private fun buildSnapshotLocked(learnedCount: Int): AdShieldStats {
        return AdShieldStats(
            totalScanned = totalScanned,
            blockedCount = totalBlocked,
            feedBlockedCount = feedBlocked,
            storiesBlockedCount = 0,
            reelsBlockedCount = 0,
            lastBlockedReasons = recentReasons.toList(),
            learnedSamplesCount = learnedCount
        )
    }

    companion object {
        const val JS_BRIDGE_NAME = "FbAiBridge"
        private const val MAX_REMEMBERED_UNITS = 2000
    }
}
