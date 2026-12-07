package com.fb.adfree.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.TimeUnit

/**
 * Resolves playable muxed HD/SD `.mp4` URLs for Facebook Reels, Watch & Feed videos
 * (including MSE `blob:https://m.facebook.com/...` players) and tracks live CDN video streams.
 */
class FacebookMediaResolver(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    private data class ObservedStream(
        val cleanUrl: String,
        val isProgressiveMuxed: Boolean,
        val timestampMs: Long
    )

    private val recentStreams = ConcurrentLinkedDeque<ObservedStream>()

    /**
     * Records `video*.fbcdn.net` `.mp4` URLs seen in WebView network traffic in O(1) non-blocking time.
     * Filters out audio-only DASH segments (`heaac` / `audio`) and strips `bytestart`/`byteend` ranges.
     */
    fun recordObservedNetworkUrl(rawUrl: String) {
        if (!rawUrl.startsWith("https://video", ignoreCase = true) && !rawUrl.contains(".fbcdn.net/", ignoreCase = true)) {
            return
        }
        if (!rawUrl.contains(".mp4", ignoreCase = true)) return

        val lower = rawUrl.lowercase()
        if (lower.contains("mime=audio") || isAudioOnlyEfg(rawUrl)) return

        val hadByteRange = lower.contains("bytestart=") || lower.contains("byteend=")
        val isProgressive = !hadByteRange || isProgressiveEfg(rawUrl)
        val clean = stripByteRangeParams(rawUrl)
        if (!clean.startsWith("http")) return

        val head = recentStreams.peekFirst()
        if (head != null && head.cleanUrl == clean) return

        recentStreams.addFirst(
            ObservedStream(
                cleanUrl = clean,
                isProgressiveMuxed = isProgressive,
                timestampMs = System.currentTimeMillis()
            )
        )
        while (recentStreams.size > MAX_RECENT_STREAMS) {
            recentStreams.pollLast()
        }
    }

    fun bestObservedStreamUrl(): String? {
        val progressive = recentStreams.firstOrNull { it.isProgressiveMuxed }
        if (progressive != null) return progressive.cleanUrl
        return recentStreams.peekFirst()?.cleanUrl
    }

    suspend fun resolvePlayableVideoUrl(
        videoId: String,
        permalink: String,
        cookieHeader: String?,
        userAgent: String = MetaWebAdShieldScript.DESKTOP_COMET_USER_AGENT,
        fallbackMp4: String? = null,
        customCandidateUrls: List<String>? = null
    ): String? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim().filter { it.isDigit() }
        val candidates = customCandidateUrls ?: buildList {
            if (cleanId.length >= 6) {
                add("https://www.facebook.com/reel/$cleanId")
                add("https://m.facebook.com/watch/?v=$cleanId")
            }
            val cleanLink = permalink.trim()
            if (cleanLink.startsWith("https://") || cleanLink.startsWith("http://")) {
                if (none { it.equals(cleanLink, ignoreCase = true) }) {
                    add(cleanLink)
                }
            }
        }

        for (pageUrl in candidates) {
            val resolved = runCatching {
                fetchAndExtractMp4(
                    pageUrl = pageUrl,
                    targetVideoId = cleanId,
                    cookieHeader = cookieHeader,
                    userAgent = userAgent
                )
            }.getOrNull()
            if (!resolved.isNullOrBlank()) {
                return@withContext stripByteRangeParams(resolved)
            }
        }

        val cleanFallback = fallbackMp4?.trim().orEmpty()
        if (cleanFallback.startsWith("http")) {
            return@withContext stripByteRangeParams(cleanFallback)
        }

        bestObservedStreamUrl()
    }

    private fun fetchAndExtractMp4(
        pageUrl: String,
        targetVideoId: String,
        cookieHeader: String?,
        userAgent: String
    ): String? {
        val reqBuilder = Request.Builder()
            .url(pageUrl)
            .get()
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "same-origin")
        if (!cookieHeader.isNullOrBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val html = resp.body?.string().orEmpty()
            if (html.isBlank()) return null
            return extractBestMp4FromPayload(html, targetVideoId)
        }
    }

    companion object {
        private const val MAX_RECENT_STREAMS = 24

        private val HD_FIELD_PATTERNS = listOf(
            Regex(""""browser_native_hd_url"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""playable_url_quality_hd"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""hd_src_no_ratelimit"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""hd_src"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""progressive_url"\s*:\s*"(https?:[^"]+)"\s*,\s*"failure_reason"[^}]{0,120}"quality"\s*:\s*"HD""""),
            Regex(""""quality"\s*:\s*"HD"[^{}]{0,140}"progressive_url"\s*:\s*"(https?:[^"]+)"""")
        )

        private val SD_FIELD_PATTERNS = listOf(
            Regex(""""progressive_url"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""browser_native_sd_url"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""playable_url"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""sd_src_no_ratelimit"\s*:\s*"(https?:[^"]+)""""),
            Regex(""""sd_src"\s*:\s*"(https?:[^"]+)""""),
            Regex("""<meta\s+property="og:video(?::url|:secure_url)?"\s+content="(https?:[^"]+)"""")
        )

        fun extractBestMp4FromPayload(payload: String, targetVideoId: String = ""): String? {
            if (payload.isBlank()) return null

            // If we know the exact videoId, inspect the slice around that videoId first so multi-video feeds return the exact active Reel!
            if (targetVideoId.isNotBlank()) {
                val idIdx = payload.indexOf(targetVideoId)
                if (idIdx >= 0) {
                    val start = (idIdx - 1500).coerceAtLeast(0)
                    val end = (idIdx + 18000).coerceAtMost(payload.length)
                    val windowSlice = payload.substring(start, end)
                    findFirstMatchingUrl(windowSlice, HD_FIELD_PATTERNS)?.let { return it }
                    findFirstMatchingUrl(windowSlice, SD_FIELD_PATTERNS)?.let { return it }
                }
            }

            findFirstMatchingUrl(payload, HD_FIELD_PATTERNS)?.let { return it }
            findFirstMatchingUrl(payload, SD_FIELD_PATTERNS)?.let { return it }
            return null
        }

        private fun findFirstMatchingUrl(text: String, patterns: List<Regex>): String? {
            for (regex in patterns) {
                val match = regex.find(text) ?: continue
                val raw = match.groupValues.getOrNull(1).orEmpty()
                val decoded = unescapeJsonUrl(raw)
                if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                    return stripByteRangeParams(decoded)
                }
            }
            return null
        }

        fun unescapeJsonUrl(raw: String): String {
            if (raw.isEmpty()) return ""
            var s = raw
                .replace("\\/", "/")
                .replace("\\u0025", "%")
                .replace("\\u0026", "&")
                .replace("\\u003C", "<")
                .replace("\\u003E", ">")
                .replace("\\u003D", "=")
                .replace("&amp;", "&")
            // Unescape any remaining \uXXXX hex sequences
            if (s.contains("\\u")) {
                s = UNICODE_ESCAPE_REGEX.replace(s) { mr ->
                    val code = mr.groupValues[1].toIntOrNull(16)
                    if (code != null) code.toChar().toString() else mr.value
                }
            }
            return s.trim()
        }

        fun stripByteRangeParams(url: String): String {
            val qIdx = url.indexOf('?')
            if (qIdx == -1) return url
            val base = url.substring(0, qIdx)
            val hashIdx = url.indexOf('#', qIdx)
            val query = if (hashIdx == -1) url.substring(qIdx + 1) else url.substring(qIdx + 1, hashIdx)
            val kept = query.split('&').filterNot { part ->
                val lower = part.lowercase()
                lower.startsWith("bytestart=") || lower.startsWith("byteend=")
            }
            return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
        }

        private fun decodeEfgJson(url: String): String {
            val marker = "efg="
            val idx = url.indexOf(marker, ignoreCase = true)
            if (idx == -1) return ""
            val start = idx + marker.length
            val end = url.indexOf('&', start).let { if (it == -1) url.length else it }
            val rawParam = url.substring(start, end)
            return runCatching {
                val urlDecoded = URLDecoder.decode(rawParam, "UTF-8")
                String(Base64.getUrlDecoder().decode(urlDecoded), Charsets.UTF_8).lowercase()
            }.getOrDefault("")
        }

        private fun isAudioOnlyEfg(url: String): Boolean {
            val efg = decodeEfgJson(url)
            if (efg.isEmpty()) return false
            return efg.contains("heaac") || efg.contains("_audio") || efg.contains("dash_ln_heaac") || efg.contains("opus")
        }

        private fun isProgressiveEfg(url: String): Boolean {
            val efg = decodeEfgJson(url)
            return efg.contains("progressive")
        }

        private val UNICODE_ESCAPE_REGEX = Regex("""\\u([0-9a-fA-F]{4})""")

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }
    }
}
