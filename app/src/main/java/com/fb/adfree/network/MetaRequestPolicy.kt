package com.fb.adfree.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

sealed class FilterDecision {
    data object Allow : FilterDecision()
    data class Block(val reason: String) : FilterDecision()
}

/**
 * Pure URL evaluator for Meta API, CDN, and ad/telemetry hosts.
 * Zero android.webkit dependencies.
 */
object MetaRequestPolicy {

    private data class UrlParts(
        val scheme: String,
        val host: String,
        val path: String,
        val query: String
    )

    fun evaluate(
        url: String?,
        isForMainFrame: Boolean = false,
        acceptHeader: String? = null
    ): FilterDecision {
        if (url.isNullOrBlank()) {
            return FilterDecision.Block("empty_url")
        }

        val parts = parseUrlParts(url) ?: return FilterDecision.Allow
        if (parts.scheme != "http" && parts.scheme != "https") {
            return FilterDecision.Allow
        }

        val host = parts.host
        val path = parts.path

        if (isForMainFrame) {
            if (isBlockedHost(host)) {
                return FilterDecision.Block("main_frame_blocked_host:$host")
            }
            return FilterDecision.Allow
        }

        if (isBlockedHost(host)) {
            return FilterDecision.Block("blocked_host:$host")
        }

        if (isAllowlistedSubresource(host, path)) {
            return FilterDecision.Allow
        }

        if (isBlockedPath(host, path)) {
            return FilterDecision.Block("blocked_path:$host$path")
        }

        if (isBlockedBeaconQuery(host, path, parts.query)) {
            return FilterDecision.Block("blocked_beacon_query:$host$path")
        }

        return FilterDecision.Allow
    }

    fun blockedHttpResponse(request: Request): Response {
        val path = extractPathOnly(request.url.toString()).lowercase()
        val accept = request.header("Accept")?.lowercase().orEmpty()

        val responseBuilder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .header("Access-Control-Allow-Origin", "*")
            .header("Cache-Control", "no-store")

        return when {
            path.endsWith(".js") || accept.contains("javascript") -> responseBuilder
                .code(200)
                .message("OK")
                .body("/* blocked */".toResponseBody("application/javascript; charset=utf-8".toMediaType()))
                .build()

            path.endsWith(".css") || accept.contains("text/css") -> responseBuilder
                .code(200)
                .message("OK")
                .body("/* blocked */".toResponseBody("text/css; charset=utf-8".toMediaType()))
                .build()

            accept.contains("application/json") -> responseBuilder
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()

            else -> responseBuilder
                .code(204)
                .message("No Content")
                .body(ByteArray(0).toResponseBody("text/plain; charset=utf-8".toMediaType()))
                .build()
        }
    }

    private fun isBlockedHost(host: String): Boolean {
        return BLOCKED_HOSTS.any { domain -> hostMatchesDomain(host, domain) }
    }

    private fun isAllowlistedSubresource(host: String, path: String): Boolean {
        if (hostMatchesDomain(host, "lookaside.fbsbx.com")) {
            return true
        }
        if (host.endsWith(".fbcdn.net")) {
            if (host.startsWith("scontent") || host.startsWith("video")) {
                return true
            }
            if (host == "static.xx.fbcdn.net" && path.startsWith("/rsrc.php")) {
                return true
            }
        }
        if (hostMatchesDomain(host, "facebook.com")) {
            return ALLOWLISTED_FACEBOOK_PATH_PREFIXES.any { prefix ->
                path == prefix || path.startsWith(prefix)
            }
        }
        return false
    }

    private fun isBlockedPath(host: String, path: String): Boolean {
        if (hostMatchesDomain(host, "connect.facebook.net")) {
            if (path == "/fbevents.js" ||
                path == "/signals" ||
                path.startsWith("/signals/") ||
                LOCALE_FBEVENTS_REGEX.matches(path)
            ) {
                return true
            }
        }

        if (hostMatchesDomain(host, "facebook.com")) {
            if (path == "/tr" || path.startsWith("/tr/")) {
                return true
            }
            if (path == "/ads" || path.startsWith("/ads/")) {
                return true
            }
            return BLOCKED_FACEBOOK_PATH_PREFIXES.any { prefix ->
                if (prefix.endsWith("/")) {
                    path.startsWith(prefix) || path == prefix.removeSuffix("/")
                } else {
                    path == prefix || path.startsWith("$prefix/") || path.startsWith(prefix)
                }
            }
        }

        if (hostMatchesDomain(host, "fbcdn.net")) {
            if (path == "/fbevents.js" ||
                path == "/signals" ||
                path.startsWith("/signals/") ||
                LOCALE_FBEVENTS_REGEX.matches(path)
            ) {
                return true
            }
        }

        return false
    }

    private fun isBlockedBeaconQuery(host: String, path: String, query: String): Boolean {
        if (query.isEmpty()) return false
        val isMetaHost = META_SUBRESOURCE_HOSTS.any { domain -> hostMatchesDomain(host, domain) }
        if (!isMetaHost) return false

        val isBeaconPath = BEACON_QUERY_PATHS.any { endpoint ->
            path == endpoint || path.startsWith("$endpoint/")
        }
        if (!isBeaconPath) return false

        val params = query.split('&')
        return params.any { param ->
            param.startsWith("ad_id=") ||
                param.startsWith("adgroup_id=") ||
                param.startsWith("campaign_id=")
        }
    }

    private fun hostMatchesDomain(host: String, domain: String): Boolean {
        return host == domain || host.endsWith(".$domain")
    }

    private fun parseUrlParts(rawUrl: String): UrlParts? {
        val trimmed = rawUrl.trim()
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) return null

        val scheme = trimmed.substring(0, schemeIdx).lowercase()
        val rest = trimmed.substring(schemeIdx + 3)

        val authorityEnd = findFirstDelimiter(rest, charArrayOf('/', '?', '#'))
        val authority = if (authorityEnd == -1) rest else rest.substring(0, authorityEnd)
        val afterAuthority = if (authorityEnd == -1) "" else rest.substring(authorityEnd)

        val hostWithoutAuth = authority.substringAfterLast('@')
        val host = stripPort(hostWithoutAuth).trimEnd('.').lowercase()
        if (host.isEmpty()) return null

        val fragmentIdx = afterAuthority.indexOf('#')
        val withoutFragment = if (fragmentIdx == -1) afterAuthority else afterAuthority.substring(0, fragmentIdx)

        val queryIdx = withoutFragment.indexOf('?')
        val rawPath = if (queryIdx == -1) withoutFragment else withoutFragment.substring(0, queryIdx)
        val query = if (queryIdx == -1) "" else withoutFragment.substring(queryIdx + 1).lowercase()

        val normalizedPath = (if (rawPath.isEmpty()) "/" else rawPath).lowercase()
        return UrlParts(scheme = scheme, host = host, path = normalizedPath, query = query)
    }

    private fun extractPathOnly(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val schemeIdx = trimmed.indexOf("://")
        val afterScheme = if (schemeIdx != -1) trimmed.substring(schemeIdx + 3) else trimmed
        val slashIdx = afterScheme.indexOf('/')
        val queryIdx = afterScheme.indexOf('?')
        val hashIdx = afterScheme.indexOf('#')

        val endIdx = listOf(queryIdx, hashIdx).filter { it >= 0 }.minOrNull() ?: afterScheme.length
        if (slashIdx == -1 || slashIdx >= endIdx) {
            return "/"
        }
        return afterScheme.substring(slashIdx, endIdx)
    }

    private fun stripPort(hostPort: String): String {
        if (hostPort.startsWith("[")) {
            val closeBracket = hostPort.indexOf(']')
            return if (closeBracket != -1) hostPort.substring(0, closeBracket + 1) else hostPort
        }
        val colonIdx = hostPort.indexOf(':')
        return if (colonIdx != -1) hostPort.substring(0, colonIdx) else hostPort
    }

    private fun findFirstDelimiter(text: String, delimiters: CharArray): Int {
        var earliest = -1
        for (ch in delimiters) {
            val idx = text.indexOf(ch)
            if (idx != -1 && (earliest == -1 || idx < earliest)) {
                earliest = idx
            }
        }
        return earliest
    }

    private val LOCALE_FBEVENTS_REGEX = Regex("^/[^/]+/fbevents\\.js$")

    private val BLOCKED_HOSTS = setOf(
        // Meta ad/pixel/analytics hosts
        "an.facebook.com",
        "ads.facebook.com",
        "pixel.facebook.com",
        "graph.fbpigeon.com",
        "analytics.facebook.com",
        // Third-party ad & tracking networks
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adnxs.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "adsrvr.org",
        "moatads.com",
        "scorecardresearch.com",
        "appsflyer.com",
        "adjust.com",
        "branch.io"
    )

    private val ALLOWLISTED_FACEBOOK_PATH_PREFIXES = listOf(
        "/sw.js",
        "/api/graphql",
        "/graphql",
        "/ajax/navigation",
        "/ajax/bootloader",
        "/login",
        "/checkpoint",
        "/two_step_verification",
        "/method/auth."
    )

    private val BLOCKED_FACEBOOK_PATH_PREFIXES = listOf(
        "/logging_client_events",
        "/adnw_request",
        "/adnw_sync",
        "/ads/pixel",
        "/ads/audience_network",
        "/ads/impression",
        "/ads/tracking",
        "/ads/delivery",
        "/ajax/ads/",
        "/impression.php",
        "/pixel.php",
        "/xti.php",
        "/ajax/bz",
        "/a/bz"
    )

    private val META_SUBRESOURCE_HOSTS = setOf(
        "facebook.com",
        "fbcdn.net",
        "connect.facebook.net",
        "fbsbx.com"
    )

    private val BEACON_QUERY_PATHS = listOf(
        "/pixel",
        "/log",
        "/beacon",
        "/events",
        "/tr"
    )
}
