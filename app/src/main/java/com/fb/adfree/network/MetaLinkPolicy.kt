package com.fb.adfree.network

import android.net.Uri
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed class NavigationDecision {
    data class LoadInApp(val uri: Uri) : NavigationDecision()
    data class OpenExternal(val uri: Uri) : NavigationDecision()
    data object BlockHijack : NavigationDecision()
}

/**
 * Pure URI navigation classifier and link-shim unwrapper.
 * Zero android.webkit dependencies.
 */
object MetaLinkPolicy {
    const val INITIAL_URL: String = "https://m.facebook.com/"
    const val MAX_UNWRAP_DEPTH: Int = 2

    private val IN_APP_META_DOMAINS: Set<String> = setOf(
        "facebook.com",
        "m.facebook.com",
        "mbasic.facebook.com",
        "touch.facebook.com",
        "web.facebook.com",
        "www.facebook.com",
        "l.facebook.com",
        "lm.facebook.com",
        "accountscenter.facebook.com",
        "auth.facebook.com",
        "m.me",
        "messenger.com",
        "meta.com",
        "auth.meta.com",
        "fb.com",
        "fb.watch",
        "fbsbx.com",
        "fbcdn.net"
    )

    private val HIJACK_SCHEMES: Set<String> = setOf(
        "market",
        "fb",
        "fb-messenger",
        "fb-messenger-public",
        "fb-workplace"
    )

    private val PLAY_STORE_HOSTS: Set<String> = setOf(
        "play.google.com",
        "market.android.com"
    )

    fun isMetaHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = host.trim().lowercase().trimEnd('.')
        return IN_APP_META_DOMAINS.any { domain ->
            normalized == domain || normalized.endsWith(".$domain")
        }
    }

    fun isMetaUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return try {
            val parsed = Uri.parse(url.trim())
            val scheme = parsed.scheme?.lowercase()
            scheme == "https" && isMetaHost(parsed.host)
        } catch (_: Exception) {
            false
        }
    }

    fun classifyNavigation(uri: Uri, depth: Int = 0): NavigationDecision {
        val scheme = uri.scheme?.lowercase() ?: return NavigationDecision.BlockHijack

        if (scheme in HIJACK_SCHEMES) {
            return NavigationDecision.BlockHijack
        }

        if (scheme == "intent") {
            return classifyIntentUri(uri, depth)
        }

        if (scheme == "https") {
            val host = uri.host?.lowercase()?.trimEnd('.') ?: return NavigationDecision.BlockHijack
            if (isMetaHost(host)) {
                if (isLinkShim(host, uri.path)) {
                    val target = uri.getQueryParameter("u")
                    if (target.isNullOrBlank() || depth >= MAX_UNWRAP_DEPTH) {
                        return NavigationDecision.BlockHijack
                    }
                    val unwrappedUri = try {
                        Uri.parse(target)
                    } catch (_: Exception) {
                        return NavigationDecision.BlockHijack
                    }
                    return classifyNavigation(unwrappedUri, depth + 1)
                }
                return NavigationDecision.LoadInApp(uri)
            }
            return NavigationDecision.OpenExternal(uri)
        }

        if (scheme == "http" || scheme == "mailto" || scheme == "tel") {
            return NavigationDecision.OpenExternal(uri)
        }

        return NavigationDecision.BlockHijack
    }

    private fun isLinkShim(host: String, path: String?): Boolean {
        if (host != "l.facebook.com" && host != "lm.facebook.com") return false
        val normalizedPath = path?.lowercase().orEmpty()
        return normalizedPath == "/l.php" || normalizedPath.startsWith("/l.php/")
    }

    private fun classifyIntentUri(uri: Uri, depth: Int): NavigationDecision {
        if (depth >= MAX_UNWRAP_DEPTH) {
            return NavigationDecision.BlockHijack
        }
        val raw = uri.toString()
        val fallbackUrl = extractIntentFallbackUrl(raw) ?: return NavigationDecision.BlockHijack
        val fallbackUri = try {
            Uri.parse(fallbackUrl)
        } catch (_: Exception) {
            return NavigationDecision.BlockHijack
        }
        val fallbackScheme = fallbackUri.scheme?.lowercase()
        if (fallbackScheme != "https" && fallbackScheme != "http") {
            return NavigationDecision.BlockHijack
        }
        val fallbackHost = fallbackUri.host?.lowercase()?.trimEnd('.')
        if (fallbackHost != null && PLAY_STORE_HOSTS.any { fallbackHost == it || fallbackHost.endsWith(".$it") }) {
            return NavigationDecision.BlockHijack
        }
        val resolved = classifyNavigation(fallbackUri, depth + 1)
        if (resolved is NavigationDecision.OpenExternal) {
            val resolvedHost = resolved.uri.host?.lowercase()?.trimEnd('.')
            if (resolvedHost != null && PLAY_STORE_HOSTS.any { resolvedHost == it || resolvedHost.endsWith(".$it") }) {
                return NavigationDecision.BlockHijack
            }
        }
        return resolved
    }

    internal fun extractIntentFallbackUrl(rawIntentUri: String): String? {
        val marker = "#Intent;"
        val idx = rawIntentUri.indexOf(marker)
        if (idx < 0) return null
        val paramsSection = rawIntentUri.substring(idx + marker.length)
        for (part in paramsSection.split(';')) {
            if (part.startsWith("S.browser_fallback_url=")) {
                val encoded = part.removePrefix("S.browser_fallback_url=")
                return try {
                    URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }
}
