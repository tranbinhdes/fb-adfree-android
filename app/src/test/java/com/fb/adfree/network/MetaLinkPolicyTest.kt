package com.fb.adfree.network

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MetaLinkPolicyTest {

    private fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    @Test
    fun initialUrlAndUnwrapDepthConstantsMatchSpec() {
        assertEquals("https://m.facebook.com/", MetaLinkPolicy.INITIAL_URL)
        assertEquals(2, MetaLinkPolicy.MAX_UNWRAP_DEPTH)
    }

    @Test
    fun metaHostsMatchExactOrSubdomainAndRejectLookalikes() {
        val validHosts = listOf(
            "m.facebook.com",
            "www.facebook.com",
            "mbasic.facebook.com",
            "touch.facebook.com",
            "web.facebook.com",
            "facebook.com",
            "l.facebook.com",
            "lm.facebook.com",
            "accountscenter.facebook.com",
            "auth.facebook.com",
            "m.me",
            "messenger.com",
            "www.messenger.com",
            "meta.com",
            "auth.meta.com",
            "fb.com",
            "fb.watch",
            "fbsbx.com",
            "scontent.xx.fbcdn.net",
            "M.FACEBOOK.COM."
        )
        validHosts.forEach { host ->
            assertTrue("Expected Meta host: $host", MetaLinkPolicy.isMetaHost(host))
        }

        val spoofedHosts = listOf(
            null,
            "",
            "   ",
            "evil-facebook.com",
            "facebook.com.attacker.tld",
            "notmessenger.com",
            "meta.com.evil.org",
            "myfb.com",
            "fakefbcdn.net"
        )
        spoofedHosts.forEach { host ->
            assertFalse("Expected non-Meta host: $host", MetaLinkPolicy.isMetaHost(host))
        }

        assertTrue(MetaLinkPolicy.isMetaUrl("https://m.facebook.com/home.php"))
        assertFalse(MetaLinkPolicy.isMetaUrl("http://m.facebook.com/home.php"))
        assertFalse(MetaLinkPolicy.isMetaUrl("https://evil-facebook.com/login"))
        assertFalse(MetaLinkPolicy.isMetaUrl("https://facebook.com.attacker.tld/"))

        val spoofDecision = MetaLinkPolicy.classifyNavigation(
            Uri.parse("https://facebook.com.attacker.tld/login")
        )
        assertTrue(spoofDecision is NavigationDecision.OpenExternal)

        val evilHyphenDecision = MetaLinkPolicy.classifyNavigation(
            Uri.parse("https://evil-facebook.com/feed")
        )
        assertTrue(evilHyphenDecision is NavigationDecision.OpenExternal)
    }

    @Test
    fun linkShimUnwrapsSafelyUpToMaxDepth() {
        val extHttps = MetaLinkPolicy.classifyNavigation(
            Uri.parse("https://l.facebook.com/l.php?u=${enc("https://example.com/article?id=42")}")
        )
        assertTrue(extHttps is NavigationDecision.OpenExternal)
        assertEquals("https://example.com/article?id=42", (extHttps as NavigationDecision.OpenExternal).uri.toString())

        val extHttp = MetaLinkPolicy.classifyNavigation(
            Uri.parse("https://lm.facebook.com/l.php?u=${enc("http://legacy.example.org/news")}")
        )
        assertTrue(extHttp is NavigationDecision.OpenExternal)
        assertEquals("http://legacy.example.org/news", (extHttp as NavigationDecision.OpenExternal).uri.toString())

        val metaTarget = MetaLinkPolicy.classifyNavigation(
            Uri.parse("https://l.facebook.com/l.php?u=${enc("https://www.facebook.com/groups/android")}")
        )
        assertTrue(metaTarget is NavigationDecision.LoadInApp)
        assertEquals("https://www.facebook.com/groups/android", (metaTarget as NavigationDecision.LoadInApp).uri.toString())

        val dangerousPayloads = listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "data:text/html,<script>alert(1)</script>",
            "intent://scan/#Intent;scheme=zxing;end"
        )
        dangerousPayloads.forEach { payload ->
            val decision = MetaLinkPolicy.classifyNavigation(
                Uri.parse("https://l.facebook.com/l.php?u=${enc(payload)}")
            )
            assertEquals("Expected BlockHijack for $payload", NavigationDecision.BlockHijack, decision)
        }

        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("https://l.facebook.com/l.php?h=abc"))
        )

        val twoDeepInner = "https://lm.facebook.com/l.php?u=${enc("https://example.com/ok")}"
        val twoDeepOuter = "https://l.facebook.com/l.php?u=${enc(twoDeepInner)}"
        val twoDeepDecision = MetaLinkPolicy.classifyNavigation(Uri.parse(twoDeepOuter))
        assertTrue(twoDeepDecision is NavigationDecision.OpenExternal)
        assertEquals("https://example.com/ok", (twoDeepDecision as NavigationDecision.OpenExternal).uri.toString())

        val threeDeepMid = "https://lm.facebook.com/l.php?u=${enc(twoDeepInner)}"
        val threeDeepOuter = "https://l.facebook.com/l.php?u=${enc(threeDeepMid)}"
        val threeDeepDecision = MetaLinkPolicy.classifyNavigation(Uri.parse(threeDeepOuter))
        assertEquals(NavigationDecision.BlockHijack, threeDeepDecision)
    }

    @Test
    fun blocksHijackSchemesAndHandlesIntentFallbacksSafely() {
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("fb://profile/123"))
        )
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("fb-messenger://user/123"))
        )
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("market://details?id=com.facebook.katana"))
        )
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(
                Uri.parse("intent://feed#Intent;scheme=fb;package=com.facebook.katana;end")
            )
        )

        val playStoreFallback = "intent://open#Intent;scheme=fb;S.browser_fallback_url=${
            enc("https://play.google.com/store/apps/details?id=com.facebook.katana")
        };end"
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse(playStoreFallback))
        )

        val metaFallback = "intent://open#Intent;scheme=fb;S.browser_fallback_url=${
            enc("https://m.facebook.com/story.php?story_fbid=123")
        };end"
        val metaFallbackDecision = MetaLinkPolicy.classifyNavigation(Uri.parse(metaFallback))
        assertTrue(metaFallbackDecision is NavigationDecision.LoadInApp)
        assertEquals(
            "https://m.facebook.com/story.php?story_fbid=123",
            (metaFallbackDecision as NavigationDecision.LoadInApp).uri.toString()
        )

        val extFallback = "intent://open#Intent;scheme=https;S.browser_fallback_url=${
            enc("https://example.org/welcome")
        };end"
        val extFallbackDecision = MetaLinkPolicy.classifyNavigation(Uri.parse(extFallback))
        assertTrue(extFallbackDecision is NavigationDecision.OpenExternal)

        val jsFallback = "intent://open#Intent;scheme=fb;S.browser_fallback_url=${
            enc("javascript:alert(1)")
        };end"
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse(jsFallback))
        )
    }

    @Test
    fun externalSchemesAndDangerousTopLevelSchemes() {
        val mailto = MetaLinkPolicy.classifyNavigation(Uri.parse("mailto:support@example.com"))
        assertTrue(mailto is NavigationDecision.OpenExternal)

        val tel = MetaLinkPolicy.classifyNavigation(Uri.parse("tel:+15550100"))
        assertTrue(tel is NavigationDecision.OpenExternal)

        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("javascript:void(0)"))
        )
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("file:///sdcard/index.html"))
        )
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse("data:text/html,hi"))
        )
    }

    @Test
    fun isMetaUrlHandlesUnescapedQueryCharactersAndFragments() {
        assertTrue(
            MetaLinkPolicy.isMetaUrl(
                "https://m.facebook.com/story.php?story_fbid=123&ext={\"ref\":\"feed\"}&q=hello world"
            )
        )
        assertTrue(
            MetaLinkPolicy.isMetaUrl(
                "https://www.facebook.com/search/top/?q=a|b#frag={1}"
            )
        )
        assertFalse(
            MetaLinkPolicy.isMetaUrl(
                "https://evil-facebook.com/story.php?ext={\"ref\":\"feed\"}&q=hello world"
            )
        )
    }

    @Test
    fun intentFallbackThroughLinkShimBlocksPlayStoreHijack() {
        val shimWrappedPlayStoreIntent =
            "intent://open#Intent;package=com.facebook.katana;" +
                "S.browser_fallback_url=https%3A%2F%2Fl.facebook.com%2Fl.php%3Fu%3D" +
                "https%253A%252F%252Fplay.google.com%252Fstore%252Fapps%252Fdetails%253Fid%253Dcom.facebook.katana;end"
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse(shimWrappedPlayStoreIntent))
        )

        val marketFallbackIntent =
            "intent://open#Intent;package=com.facebook.katana;" +
                "S.browser_fallback_url=https%3A%2F%2Flm.facebook.com%2Fl.php%3Fu%3D" +
                "https%253A%252F%252Fmarket.android.com%252Fdetails%253Fid%253Dcom.facebook.lite;end"
        assertEquals(
            NavigationDecision.BlockHijack,
            MetaLinkPolicy.classifyNavigation(Uri.parse(marketFallbackIntent))
        )
    }
}
