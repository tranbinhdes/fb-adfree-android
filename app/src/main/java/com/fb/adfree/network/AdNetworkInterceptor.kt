package com.fb.adfree.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp interceptor that short-circuits Meta ad, pixel, and telemetry requests
 * before any socket I/O occurs.
 */
class AdNetworkInterceptor(
    private val policy: MetaRequestPolicy = MetaRequestPolicy,
    private val onBlocked: ((safeUrl: String, reason: String) -> Unit)? = null
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val rawUrl = request.url.toString()
        val accept = request.header("Accept")
        val decision = policy.evaluate(rawUrl, isForMainFrame = false, acceptHeader = accept)

        if (decision is FilterDecision.Block) {
            onBlocked?.invoke(SecretRedactor.redact(rawUrl), decision.reason)
            return policy.blockedHttpResponse(request)
        }

        return chain.proceed(request)
    }
}
