package com.fb.adfree.engine

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class RealFacebookNotification(
    val id: String,
    val title: String,
    val body: String,
    val targetUrl: String
)

/**
 * Fetches real Facebook notification content (who liked/commented/tagged & direct link)
 * using the user's authenticated session cookies, and tracks seen IDs persistently
 * so old notifications NEVER pop up randomly when launching the app.
 */
object FacebookNotificationFetcher {

    private const val PREFS_NAME = "fb_adfree_seen_notifs_v1"
    private const val MAX_SEEN_IDS = 80

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun fetchLatestNotifications(
        cookieHeader: String,
        userAgent: String = MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT
    ): List<RealFacebookNotification> {
        if (cookieHeader.isBlank() || !cookieHeader.contains("c_user=")) return emptyList()

        val candidates = listOf(
            "https://mbasic.facebook.com/notifications.php",
            "https://m.facebook.com/notifications.php"
        )
        for (url in candidates) {
            val html = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Cookie", cookieHeader)
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Accept-Language", "vi-VN,vi;q=0.9,en;q=0.8")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
            }.getOrDefault("")

            if (html.isBlank()) continue
            val parsed = parseNotificationsFromHtml(html)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    internal fun parseNotificationsFromHtml(html: String): List<RealFacebookNotification> {
        val results = ArrayList<RealFacebookNotification>()
        val seenKeys = HashSet<String>()

        // 1. Parse JSON/SSR notification payloads (m.facebook.com Bloks / Comet SSR)
        val jsonBodyRegex = Regex(
            """"notif_id"\s*:\s*"?(\d{5,24})"?[\s\S]{0,600}?"body"\s*:\s*\{\s*"text"\s*:\s*"((?:\\.|[^"\\]){6,320})"(?:[\s\S]{0,400}?"url"\s*:\s*"((?:\\.|[^"\\])+)")?"""
        )
        for (match in jsonBodyRegex.findAll(html)) {
            val nid = match.groupValues[1].trim()
            val rawBody = unescapeJsonString(match.groupValues[2]).trim()
            val rawUrl = unescapeJsonString(match.groupValues[3]).trim()
            if (rawBody.length < 6 || !seenKeys.add(nid)) continue
            val targetUrl = normalizeNotificationUrl(rawUrl)
            results += RealFacebookNotification(
                id = "fb_notif_$nid",
                title = "Thông báo Facebook",
                body = rawBody.take(240),
                targetUrl = targetUrl
            )
            if (results.size >= 15) return results
        }

        // 1b. Parse Comet/Bloks GraphQL notification nodes ("title":{"text":"..."} + "notif_id")
        val titleTextRegex = Regex(
            """"title"\s*:\s*\{\s*"text"\s*:\s*"((?:\\.|[^"\\]){8,320})"[\s\S]{0,400}?"url"\s*:\s*"((?:\\.|[^"\\])+facebook\.com[^"\\]*)""""
        )
        for (match in titleTextRegex.findAll(html)) {
            val rawBody = unescapeJsonString(match.groupValues[1]).trim()
            val rawUrl = unescapeJsonString(match.groupValues[2]).trim()
            val key = "fb_notif_t_${abs(rawBody.take(72).hashCode())}"
            if (rawBody.length < 8 || !seenKeys.add(key)) continue
            results += RealFacebookNotification(
                id = key,
                title = "Thông báo Facebook",
                body = rawBody.take(240),
                targetUrl = normalizeNotificationUrl(rawUrl)
            )
            if (results.size >= 15) return results
        }

        // 2. Parse HTML notification anchors (mbasic.facebook.com/notifications.php)
        val anchorRegex = Regex(
            """<a\s+[^>]*href="([^"]*(?:notif_id=|/a/notifications\.php|/notifications/client/redirect)[^"]*)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val notifIdRegex = Regex("""notif_id=(\d{5,24})""")
        val htmlTagRegex = Regex("""<[^>]+>""")
        val wsRegex = Regex("""\s+""")

        for (match in anchorRegex.findAll(html)) {
            val rawHref = decodeHtmlEntities(match.groupValues[1]).trim()
            val innerHtml = match.groupValues[2]
            val plainText = decodeHtmlEntities(htmlTagRegex.replace(innerHtml, " "))
                .replace(wsRegex, " ")
                .trim()

            if (plainText.length < 10) continue
            val lower = plainText.lowercase()
            if (lower.startsWith("đánh dấu") || lower.startsWith("mark all") ||
                lower == "thông báo" || lower == "notifications" || lower.startsWith("xem thêm")
            ) {
                continue
            }

            val idMatch = notifIdRegex.find(rawHref)
            val stableId = if (idMatch != null) {
                "fb_notif_${idMatch.groupValues[1]}"
            } else {
                "fb_notif_${abs(plainText.take(72).hashCode())}"
            }
            if (!seenKeys.add(stableId)) continue

            results += RealFacebookNotification(
                id = stableId,
                title = "Thông báo Facebook",
                body = plainText.take(240),
                targetUrl = normalizeNotificationUrl(rawHref)
            )
            if (results.size >= 15) break
        }

        return results
    }

    fun fetchLatestMessages(
        cookieHeader: String,
        userAgent: String = MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT
    ): List<RealFacebookNotification> {
        if (cookieHeader.isBlank() || !cookieHeader.contains("c_user=")) return emptyList()
        val candidates = listOf(
            "https://mbasic.facebook.com/messages/",
            "https://m.facebook.com/messages/"
        )
        for (url in candidates) {
            val html = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Cookie", cookieHeader)
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Accept-Language", "vi-VN,vi;q=0.9,en;q=0.8")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
            }.getOrDefault("")
            if (html.isBlank()) continue
            val parsed = parseMessagesFromHtml(html)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    internal fun parseMessagesFromHtml(html: String): List<RealFacebookNotification> {
        val results = ArrayList<RealFacebookNotification>()
        val seenKeys = HashSet<String>()

        // 1. Parse Comet/Web Messenger JSON snippet payloads
        val jsonMsgRegex = Regex(
            """"thread_fbid"\s*:\s*"?(\d{5,24})"?[\s\S]{0,500}?"name"\s*:\s*"((?:\\.|[^"\\]){1,80})"[\s\S]{0,500}?"snippet"\s*:\s*"((?:\\.|[^"\\]){1,240})""""
        )
        for (match in jsonMsgRegex.findAll(html)) {
            val tid = match.groupValues[1].trim()
            val sender = unescapeJsonString(match.groupValues[2]).trim().ifBlank { "Messenger" }
            val snippet = unescapeJsonString(match.groupValues[3]).trim()
            if (snippet.isBlank()) continue
            val stableId = "fb_msg_${tid}_${abs(snippet.take(64).hashCode())}"
            if (!seenKeys.add(stableId)) continue
            results += RealFacebookNotification(
                id = stableId,
                title = "Tin nhắn từ $sender",
                body = snippet.take(220),
                targetUrl = "https://www.facebook.com/messages/t/$tid"
            )
            if (results.size >= 10) return results
        }

        // 2. Parse mbasic.facebook.com/messages/ thread rows (sender + snippet text)
        val threadAnchorRegex = Regex(
            """<a\s+[^>]*href="([^"]*/messages/read/\?[^"]*)"[^>]*>(.*?)</a>[\s\S]{0,420}?<span[^>]*>(.*?)</span>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val htmlTagRegex = Regex("""<[^>]+>""")
        val wsRegex = Regex("""\s+""")
        for (match in threadAnchorRegex.findAll(html)) {
            val rawHref = decodeHtmlEntities(match.groupValues[1]).trim()
            val sender = decodeHtmlEntities(htmlTagRegex.replace(match.groupValues[2], " "))
                .replace(wsRegex, " ").trim()
            val snippet = decodeHtmlEntities(htmlTagRegex.replace(match.groupValues[3], " "))
                .replace(wsRegex, " ").trim()
            if (sender.length < 2 || snippet.length < 2) continue
            val stableId = "fb_msg_${abs((sender + "|" + snippet.take(64)).hashCode())}"
            if (!seenKeys.add(stableId)) continue
            results += RealFacebookNotification(
                id = stableId,
                title = "Tin nhắn từ $sender",
                body = snippet.take(220),
                targetUrl = normalizeNotificationUrl(rawHref).replace("m.facebook.com/messages", "www.facebook.com/messages")
            )
            if (results.size >= 10) break
        }
        return results
    }

    /**
     * Persists seen notification IDs per account.
     * - On first sync OR when `allowNotify == false` (app startup grace period), records all current IDs
     *   silently and returns emptyList() so stale notifications NEVER pop up on launch.
     * - Afterwards, returns ONLY genuinely new notifications never seen before.
     */
    @Synchronized
    fun filterNewAndMarkSeen(
        context: Context,
        accountKey: String,
        fetched: List<RealFacebookNotification>,
        allowNotify: Boolean
    ): List<RealFacebookNotification> {
        if (fetched.isEmpty()) return emptyList()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val safeAccount = accountKey.ifBlank { "default" }
        val initKey = "init_$safeAccount"
        val idsKey = "ids_$safeAccount"

        val wasInitialized = prefs.getBoolean(initKey, false)
        val existingRaw = prefs.getString(idsKey, "").orEmpty()
        val seenList = LinkedHashSet<String>()
        if (existingRaw.isNotBlank()) {
            existingRaw.split('\n').forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) seenList.add(trimmed)
            }
        }

        val genuinelyNew = fetched.filter { it.id !in seenList }

        // Always record all fetched IDs as seen (newest first, capped at MAX_SEEN_IDS)
        val merged = ArrayList<String>(fetched.size + seenList.size)
        fetched.forEach { merged.add(it.id) }
        seenList.forEach { id -> if (id !in merged) merged.add(id) }
        val trimmedMerged = merged.take(MAX_SEEN_IDS)

        prefs.edit()
            .putBoolean(initKey, true)
            .putString(idsKey, trimmedMerged.joinToString("\n"))
            .apply()

        if (!wasInitialized || !allowNotify) {
            return emptyList()
        }
        return genuinelyNew.take(3)
    }

    /**
     * Persists the last known Messenger unread count per account in SharedPreferences so reopening the app
     * with old unread messages (e.g. 3 old unread chats) NEVER triggers a false "3 new messages" popup!
     * Returns the positive delta ONLY when count genuinely increases after baseline initialization.
     */
    @Synchronized
    fun checkMessengerCountIncrease(
        context: Context,
        accountKey: String,
        currentCount: Int,
        allowNotify: Boolean
    ): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val safeAccount = accountKey.ifBlank { "default" }
        val initKey = "msg_init_$safeAccount"
        val countKey = "msg_cnt_$safeAccount"

        val wasInitialized = prefs.getBoolean(initKey, false)
        val previousCount = prefs.getInt(countKey, 0)

        prefs.edit()
            .putBoolean(initKey, true)
            .putInt(countKey, currentCount.coerceAtLeast(0))
            .apply()

        if (!wasInitialized || !allowNotify) return 0
        val delta = currentCount - previousCount
        return if (delta > 0) delta else 0
    }

    private fun normalizeNotificationUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return "https://m.facebook.com/notifications.php"
        val cleaned = rawUrl.replace("\\/", "/")
        return when {
            cleaned.startsWith("https://mbasic.facebook.com") ->
                cleaned.replaceFirst("https://mbasic.facebook.com", "https://m.facebook.com")
            cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
            cleaned.startsWith("/") -> "https://m.facebook.com$cleaned"
            else -> "https://m.facebook.com/$cleaned"
        }
    }

    private fun unescapeJsonString(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> { sb.append(' '); i += 2 }
                    'r', 't' -> { sb.append(' '); i += 2 }
                    '"', '\\', '/' -> { sb.append(next); i += 2 }
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val hex = raw.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        sb.append(c); i++
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }
}
