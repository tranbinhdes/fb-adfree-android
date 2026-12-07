package com.fb.adfree.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaRequestPolicyTest {

    private fun assertBlocked(url: String, isForMainFrame: Boolean = false, acceptHeader: String? = null) {
        val decision = MetaRequestPolicy.evaluate(url, isForMainFrame = isForMainFrame, acceptHeader = acceptHeader)
        assertTrue(
            "Expected BLOCK for '$url' (mainFrame=$isForMainFrame), got $decision",
            decision is FilterDecision.Block
        )
    }

    private fun assertAllowed(url: String, isForMainFrame: Boolean = false, acceptHeader: String? = null) {
        val decision = MetaRequestPolicy.evaluate(url, isForMainFrame = isForMainFrame, acceptHeader = acceptHeader)
        assertEquals(
            "Expected ALLOW for '$url' (mainFrame=$isForMainFrame), got $decision",
            FilterDecision.Allow,
            decision
        )
    }

    @Test
    fun blocksMetaAdPixelAndTelemetryHosts() {
        val blockedUrls = listOf(
            "https://an.facebook.com/tr?id=123",
            "https://sub.an.facebook.com/v1/ad",
            "https://ads.facebook.com/delivery",
            "https://pixel.facebook.com/log",
            "https://graph.fbpigeon.com/v18.0/activities",
            "https://analytics.facebook.com/collect"
        )
        blockedUrls.forEach { assertBlocked(it) }
    }

    @Test
    fun blocksThirdPartyAdNetworks() {
        val blockedUrls = listOf(
            "https://doubleclick.net/pixel.gif",
            "https://ad.doubleclick.net/ddm/ad",
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            "https://www.googleadservices.com/pagead/conversion.js",
            "https://adservice.google.com/adsid/integrator.js",
            "https://ib.adnxs.com/ut/v3",
            "https://static.criteo.net/js/ld/publishertag.js",
            "https://gum.criteo.com/sync",
            "https://cdn.taboola.com/libtrc/impl.js",
            "https://widgets.outbrain.com/outbrain.js",
            "https://ads.pubmatic.com/AdServer/js/pwt.js",
            "https://fastlane.rubiconproject.com/a/api/fastlane.json",
            "https://u.openx.net/w/1.0/cm",
            "https://match.adsrvr.org/track/cmf",
            "https://z.moatads.com/moatad.js",
            "https://sb.scorecardresearch.com/beacon.js",
            "https://app.appsflyer.com/id123",
            "https://app.adjust.com/event",
            "https://api2.branch.io/v1/pageview"
        )
        blockedUrls.forEach { assertBlocked(it) }
    }

    @Test
    fun blocksConnectFacebookNetFbeventsAndSignals() {
        assertBlocked("https://connect.facebook.net/en_US/fbevents.js")
        assertBlocked("https://connect.facebook.net/vi_VN/fbevents.js?v=2.9.100")
        assertBlocked("https://connect.facebook.net/fbevents.js")
        assertBlocked("https://connect.facebook.net/signals/config/123456789?v=2.9")
        assertBlocked("https://connect.facebook.net/signals/plugins/inferredEvents.js")
    }

    @Test
    fun blocksFacebookAdPathsLoggingEventsAndTrackingQueryParams() {
        val blockedUrls = listOf(
            "https://graph.facebook.com/logging_client_events",
            "https://www.facebook.com/tr",
            "https://m.facebook.com/tr/",
            "https://www.facebook.com/tr/?id=12345&ev=PageView",
            "https://m.facebook.com/ajax/bz",
            "https://m.facebook.com/a/bz?__a=1",
            "https://m.facebook.com/adnw_request",
            "https://m.facebook.com/adnw_sync",
            "https://m.facebook.com/ads/pixel/?id=99",
            "https://m.facebook.com/ads/audience_network/placements",
            "https://m.facebook.com/ads/impression/?ad_id=555",
            "https://m.facebook.com/ads/tracking",
            "https://m.facebook.com/ads/delivery",
            "https://m.facebook.com/ajax/ads/load",
            "https://m.facebook.com/impression.php?id=1",
            "https://m.facebook.com/pixel.php?id=1",
            "https://m.facebook.com/xti.php?id=1",
            "https://m.facebook.com/pixel?ad_id=123",
            "https://m.facebook.com/log?adgroup_id=456",
            "https://m.facebook.com/beacon?campaign_id=789"
        )
        blockedUrls.forEach { assertBlocked(it) }
    }

    @Test
    fun mainFrameSafetyAllowsMetaDocumentsAndBlocksExplicitAdHosts() {
        assertAllowed("https://m.facebook.com/", isForMainFrame = true)
        assertAllowed("https://m.facebook.com/home.php", isForMainFrame = true)
        assertAllowed("https://www.facebook.com/", isForMainFrame = true)
        assertAllowed("https://mbasic.facebook.com/", isForMainFrame = true)
        assertAllowed("https://touch.facebook.com/", isForMainFrame = true)
        assertAllowed("https://accountscenter.facebook.com/", isForMainFrame = true)
        assertAllowed("https://www.messenger.com/", isForMainFrame = true)

        assertBlocked("https://an.facebook.com/", isForMainFrame = true)
        assertBlocked("https://ads.facebook.com/", isForMainFrame = true)
        assertBlocked("https://pixel.facebook.com/", isForMainFrame = true)
        assertBlocked("https://doubleclick.net/", isForMainFrame = true)
        assertBlocked("https://googlesyndication.com/", isForMainFrame = true)
    }

    @Test
    fun allowlistPreservesServiceWorkerTranslateTrendingApiGraphqlAuthAndCdnMedia() {
        val allowedUrls = listOf(
            "https://b-api.facebook.com/method/auth.login",
            "https://b-graph.facebook.com/graphql",
            "https://graph.facebook.com/graphql",
            "https://m.facebook.com/sw.js",
            "https://m.facebook.com/translate/?text=hello",
            "https://m.facebook.com/trending/topics",
            "https://m.facebook.com/api/graphql/",
            "https://m.facebook.com/graphql",
            "https://m.facebook.com/ajax/navigation/?dpr=2",
            "https://m.facebook.com/ajax/bootloader/?modules=Main",
            "https://m.facebook.com/login/?next=https%3A%2F%2Fm.facebook.com%2F",
            "https://m.facebook.com/checkpoint/?next",
            "https://m.facebook.com/two_step_verification/two_factor",
            "https://scontent.xx.fbcdn.net/v/t39.30808-6/12345_n.jpg",
            "https://scontent-sin6-2.xx.fbcdn.net/v/t1.6435-9/photo.webp",
            "https://video.xx.fbcdn.net/v/t42.1790-2/video.mp4",
            "https://video-sin6-1.xx.fbcdn.net/o1/v/t2/f2/reel.mp4",
            "https://static.xx.fbcdn.net/rsrc.php/v3/yA/r/core_bundle.js",
            "https://lookaside.fbsbx.com/file/attachment.pdf",
            "https://www.messenger.com/t/987654321"
        )
        allowedUrls.forEach { assertAllowed(it) }
    }

    @Test
    fun adNetworkInterceptorShortCircuitsBlockedRequestsAndPassesAllowedRequests() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true}"))
            val client = OkHttpClient.Builder()
                .addInterceptor(AdNetworkInterceptor())
                .build()

            // Blocked request targeting MockWebServer via /ads/delivery or /logging_client_events
            // Note: MetaRequestPolicy evaluates facebook.com paths on facebook.com hosts, and third-party
            // ad query/path or blocked hosts directly. Here test blocked host short-circuit:
            val blockedReq = Request.Builder()
                .url("https://ads.facebook.com/delivery")
                .header("Accept", "application/json")
                .build()
            client.newCall(blockedReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("*", resp.header("Access-Control-Allow-Origin"))
                assertEquals("no-store", resp.header("Cache-Control"))
                assertEquals("{}", resp.body?.string()?.trim())
            }
            assertEquals(0, server.requestCount)

            val allowedReq = Request.Builder()
                .url(server.url("/graphql"))
                .build()
            client.newCall(allowedReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("{\"ok\":true}", resp.body?.string())
            }
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
