package com.fb.adfree.engine

import android.webkit.CookieManager
import com.fb.adfree.domain.AuthSession

/**
 * Synchronizes encrypted per-account cookie jars (`AuthSession.Authenticated.cookies`)
 * with Android's Chromium `CookieManager`.
 *
 * Performance & Visual Stability Guarantee (v3.1):
 * - On normal app cold-start where `CookieManager` already holds the active account's `c_user` + `xs`,
 *   `ensureAccountCookiesInWebView` does NOT call `removeAllCookies` — preserving Facebook's `wd`
 *   (viewport dimensions), `dpr`, and session cache cookies so cold-start never flashes wrong-DPI images!
 * - `removeAllCookies` is ONLY invoked when actually switching to a different `userId` or logging out.
 */
object WebCookieVaultManager {

    private val META_COOKIE_URLS = listOf(
        "https://m.facebook.com",
        "https://www.facebook.com",
        "https://facebook.com"
    )

    private val PERSISTED_COOKIE_NAMES = setOf(
        "c_user",
        "xs",
        "datr",
        "fr",
        "sb",
        "wd",
        "dpr",
        "locale",
        "m_pixel_ratio",
        "m_page_voice",
        "i_user"
    )

    fun parseCookieHeaderString(rawCookieHeader: String?): Map<String, String> {
        if (rawCookieHeader.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (segment in rawCookieHeader.split(';')) {
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) continue
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) continue
            val name = trimmed.substring(0, eqIdx).trim()
            val value = trimmed.substring(eqIdx + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) {
                result[name] = value
            }
        }
        return result
    }

    fun snapshotAuthenticatedCookiesFromWebView(cookieManager: CookieManager = CookieManager.getInstance()): Map<String, String> {
        val merged = LinkedHashMap<String, String>()
        for (url in META_COOKIE_URLS) {
            val raw = runCatching { cookieManager.getCookie(url) }.getOrNull()
            for ((k, v) in parseCookieHeaderString(raw)) {
                if (k in PERSISTED_COOKIE_NAMES || k.startsWith("c_") || k.startsWith("xs")) {
                    merged[k] = v
                }
            }
        }
        return merged
    }

    fun hasAuthenticatedMetaCookies(cookies: Map<String, String>): Boolean {
        val cUser = cookies["c_user"]?.trim().orEmpty()
        val xs = cookies["xs"]?.trim().orEmpty()
        return cUser.isNotBlank() && cUser != "0" && xs.isNotBlank()
    }

    /**
     * Fast-path cookie initializer: if `CookieManager` already belongs to `session.userId`,
     * keeps `wd` / `dpr` / cache cookies intact and completes immediately in 0ms!
     * Otherwise performs a full clean swap via `applyAccountCookiesToWebView`.
     */
    fun ensureAccountCookiesInWebView(
        session: AuthSession.Authenticated,
        cookieManager: CookieManager = CookieManager.getInstance(),
        onComplete: () -> Unit
    ) {
        val existing = snapshotAuthenticatedCookiesFromWebView(cookieManager)
        if (existing["c_user"] == session.userId && !existing["xs"].isNullOrBlank()) {
            runCatching {
                cookieManager.setAcceptCookie(true)
                writeSessionCookies(session, cookieManager)
                cookieManager.flush()
            }
            onComplete()
            return
        }
        applyAccountCookiesToWebView(session, cookieManager, onComplete)
    }

    fun applyAccountCookiesToWebView(
        session: AuthSession.Authenticated,
        cookieManager: CookieManager = CookieManager.getInstance(),
        onComplete: () -> Unit
    ) {
        runCatching {
            cookieManager.setAcceptCookie(true)
            cookieManager.removeAllCookies {
                writeSessionCookies(session, cookieManager)
                cookieManager.flush()
                onComplete()
            }
        }.onFailure {
            onComplete()
        }
    }

    private fun writeSessionCookies(
        session: AuthSession.Authenticated,
        cookieManager: CookieManager
    ) {
        for ((name, rawValue) in session.cookies) {
            if (name.isBlank() || rawValue.isBlank()) continue
            val encodedVal = if (name == "xs" && rawValue.contains(':') && !rawValue.contains("%3A", ignoreCase = true)) {
                rawValue.replace(":", "%3A")
            } else {
                rawValue
            }
            val cookieLine = "$name=$encodedVal; Domain=.facebook.com; Path=/; Secure"
            for (url in META_COOKIE_URLS) {
                cookieManager.setCookie(url, cookieLine)
            }
        }
    }

    fun clearWebViewCookies(
        cookieManager: CookieManager = CookieManager.getInstance(),
        onComplete: () -> Unit
    ) {
        runCatching {
            cookieManager.removeAllCookies {
                cookieManager.flush()
                onComplete()
            }
        }.onFailure {
            onComplete()
        }
    }
}
