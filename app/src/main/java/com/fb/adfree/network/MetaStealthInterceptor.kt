package com.fb.adfree.network

import com.fb.adfree.data.DeviceIdentityStore
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException

/**
 * Outbound stealth sanitizer for all Meta and CDN requests.
 * Strips client/framework footprints (X-Requested-With, okhttp, Dalvik/, Java/, adfree)
 * and enforces consistent browser (Chrome Mobile) vs Katana API header profiles.
 */
class MetaStealthInterceptor(
    private val deviceIdentityStore: DeviceIdentityStore = DeviceIdentityStore(),
    private val defaultMode: RequestMode = RequestMode.WEB_OR_CDN
) : Interceptor {

    enum class RequestMode {
        API_GRAPH,
        WEB_OR_CDN
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        validateNoFootprintInUrlOrBody(original)

        val mode = original.tag(RequestMode::class.java)
            ?: inferRequestMode(original)
            ?: defaultMode

        val builder = original.newBuilder()
            .removeHeader("X-Requested-With")

        // Strip any existing header whose name or value leaks a client/runtime footprint
        val headers = original.headers
        for (i in 0 until headers.size) {
            val name = headers.name(i)
            val value = headers.value(i)
            if (containsForbiddenFootprint(name) || containsForbiddenFootprint(value)) {
                builder.removeHeader(name)
            }
        }

        when (mode) {
            RequestMode.API_GRAPH -> {
                val deviceId = deviceIdentityStore.getDeviceId()
                check(DeviceIdentityStore.isValidRfc4122Uuid(deviceId)) {
                    "Device identity must be a valid RFC-4122 UUID"
                }
                builder.header("User-Agent", RealFacebookGateway.KATANA_USER_AGENT)
                if (original.header("X-FB-HTTP-Engine").isNullOrBlank()) {
                    builder.header("X-FB-HTTP-Engine", "Liger")
                }
                if (original.header("X-FB-Device-ID").isNullOrBlank()) {
                    builder.header("X-FB-Device-ID", deviceId)
                }
            }

            RequestMode.WEB_OR_CDN -> {
                builder.removeHeader("X-FB-HTTP-Engine")
                builder.removeHeader("X-FB-Device-ID")
                builder.removeHeader("X-FB-Friendly-Name")
                val requestedUa = original.header("User-Agent")
                val safeUa = if (requestedUa == RealFacebookGateway.CHROME_DESKTOP_WEB_USER_AGENT) {
                    RealFacebookGateway.CHROME_DESKTOP_WEB_USER_AGENT
                } else {
                    RealFacebookGateway.CHROME_MOBILE_USER_AGENT
                }
                builder.header("User-Agent", safeUa)
                if (original.header("Accept-Language").isNullOrBlank()) {
                    builder.header("Accept-Language", DEFAULT_ACCEPT_LANGUAGE)
                }
                if (original.header("Accept").isNullOrBlank()) {
                    builder.header("Accept", DEFAULT_WEB_ACCEPT)
                }
                if (original.header("Sec-Fetch-Site").isNullOrBlank()) {
                    builder.header("Sec-Fetch-Site", "same-origin")
                }
                if (original.header("Sec-Fetch-Mode").isNullOrBlank()) {
                    builder.header("Sec-Fetch-Mode", "navigate")
                }
                if (original.header("Sec-Fetch-Dest").isNullOrBlank()) {
                    builder.header("Sec-Fetch-Dest", "document")
                }
                if (original.header("Sec-Fetch-User").isNullOrBlank()) {
                    builder.header("Sec-Fetch-User", "?1")
                }
                if (original.header("Upgrade-Insecure-Requests").isNullOrBlank()) {
                    builder.header("Upgrade-Insecure-Requests", "1")
                }
            }
        }

        return chain.proceed(builder.build())
    }

    private fun inferRequestMode(request: Request): RequestMode? {
        val host = request.url.host.lowercase()
        val path = request.url.encodedPath.lowercase()
        if (host == "b-api.facebook.com" ||
            host == "b-graph.facebook.com" ||
            path.startsWith("/method/auth.") ||
            (path.contains("/graphql") && !request.header("Authorization").isNullOrBlank())
        ) {
            return RequestMode.API_GRAPH
        }
        return null
    }

    private fun validateNoFootprintInUrlOrBody(request: Request) {
        val urlStr = request.url.toString()
        if (containsForbiddenFootprint(urlStr)) {
            throw IOException("Blocked outbound URL containing forbidden client footprint")
        }

        val body = request.body ?: return
        if (body is FormBody) {
            for (i in 0 until body.size) {
                if (containsForbiddenFootprint(body.name(i)) ||
                    containsForbiddenFootprint(body.value(i))
                ) {
                    throw IOException("Blocked outbound form payload containing forbidden client footprint")
                }
            }
            return
        }

        val contentLen = runCatching { body.contentLength() }.getOrDefault(-1L)
        if (contentLen in 1L..MAX_INSPECTABLE_BODY_BYTES && !body.isDuplex() && !body.isOneShot()) {
            val contentType = body.contentType()?.toString()?.lowercase().orEmpty()
            if (contentType.contains("json") || contentType.contains("text") || contentType.contains("form")) {
                val buffer = Buffer()
                body.writeTo(buffer)
                val bodyText = buffer.readUtf8()
                if (containsForbiddenFootprint(bodyText)) {
                    throw IOException("Blocked outbound body containing forbidden client footprint")
                }
            }
        }
    }

    /**
     * Network-level guard running after OkHttp's BridgeInterceptor to ensure
     * zero forbidden headers (X-Requested-With, okhttp, Dalvik/, Java/, adfree) leave the socket.
     */
    class NetworkWireGuard : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val builder = req.newBuilder().removeHeader("X-Requested-With")
            var modified = req.header("X-Requested-With") != null

            val headers = req.headers
            for (i in 0 until headers.size) {
                val name = headers.name(i)
                val value = headers.value(i)
                if (containsForbiddenFootprint(name) || containsForbiddenFootprint(value)) {
                    if (name.equals("User-Agent", ignoreCase = true)) {
                        val requestedUa = req.header("User-Agent")
                        val safeUa = if (requestedUa == RealFacebookGateway.CHROME_DESKTOP_WEB_USER_AGENT) {
                            RealFacebookGateway.CHROME_DESKTOP_WEB_USER_AGENT
                        } else {
                            RealFacebookGateway.CHROME_MOBILE_USER_AGENT
                        }
                        builder.header("User-Agent", safeUa)
                    } else {
                        builder.removeHeader(name)
                    }
                    modified = true
                }
            }

            val finalReq = if (modified) builder.build() else req
            return chain.proceed(finalReq)
        }
    }

    companion object {
        internal const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9,vi;q=0.8"
        internal const val DEFAULT_WEB_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
        private const val MAX_INSPECTABLE_BODY_BYTES = 64L * 1024L

        private val FORBIDDEN_FOOTPRINT_TOKENS = listOf(
            "com.fb.adfree",
            "fb-adfree",
            "adfree",
            "okhttp",
            "dalvik/",
            "java/"
        )

        internal fun containsForbiddenFootprint(value: String?): Boolean {
            if (value.isNullOrBlank()) return false
            val lower = value.lowercase()
            return FORBIDDEN_FOOTPRINT_TOKENS.any { token -> lower.contains(token) }
        }
    }
}
