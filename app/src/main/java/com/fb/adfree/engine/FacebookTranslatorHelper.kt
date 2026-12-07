package com.fb.adfree.engine

import android.util.LruCache
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight, zero-SDK universal auto-translator (any language -> Vietnamese)
 * with in-memory LruCache so scrolled posts/comments are translated at most once.
 */
object FacebookTranslatorHelper {

    private val cache = LruCache<String, String>(240)
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply {
                maxRequests = 6
                maxRequestsPerHost = 3
            })
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun translateToVietnamese(rawText: String): String? = translateToLanguage(rawText, "vi")

    fun translateToLanguage(rawText: String, targetLang: String = "vi"): String? {
        val clean = rawText.trim().take(700)
        if (clean.length < 4) return null
        val tl = when (targetLang.trim().lowercase()) {
            "vi", "en", "ja", "ko" -> targetLang.trim().lowercase()
            "zh" -> "zh-CN"
            else -> "vi"
        }
        val cacheKey = "$tl:$clean"

        synchronized(cache) {
            cache.get(cacheKey)?.let { return it }
        }

        val encoded = runCatching { URLEncoder.encode(clean, "UTF-8") }.getOrNull() ?: return null
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$encoded"
        val body = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
        }.getOrDefault("")

        if (body.isBlank()) return null
        val translated = parseTranslateResponse(body, tl) ?: return null
        if (translated.equals(clean, ignoreCase = true)) return null

        synchronized(cache) {
            cache.put(cacheKey, translated)
        }
        return translated
    }

    internal fun parseTranslateResponse(jsonBody: String, targetLang: String = "vi"): String? {
        return runCatching {
            val root = JSONArray(jsonBody)
            val detectedLang = root.optString(2).lowercase()
            val normalizedTarget = targetLang.lowercase().substringBefore("-")
            if (detectedLang.substringBefore("-") == normalizedTarget) return null
            val segments = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0)
                if (piece.isNotEmpty()) sb.append(piece)
            }
            sb.toString().trim().takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
