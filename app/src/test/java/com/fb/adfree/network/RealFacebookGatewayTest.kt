package com.fb.adfree.network

import com.fb.adfree.data.DeviceIdentityStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.UserProfile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class RealFacebookGatewayTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var identityStore: DeviceIdentityStore
    private lateinit var gateway: RealFacebookGateway

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')
        identityStore = DeviceIdentityStore(tempFolder.newFolder("device_identity"))
        gateway = RealFacebookGateway(
            apiBaseUrl = baseUrl,
            graphBaseUrl = baseUrl,
            webBaseUrl = baseUrl,
            okHttpClient = OkHttpClient(),
            deviceIdentityStore = identityStore,
            requestPaceDelayMs = 0L
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loginWithCredentialsSendsKatanaHeadersPersistedUuidAndEncPassWithZeroAutoRetry() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uid": "1000123456",
                  "name": "Minh Nguyễn",
                  "access_token": "EAAAA_REAL_TOKEN_999",
                  "session_cookies": [
                    {"name": "c_user", "value": "1000123456"},
                    {"name": "xs", "value": "xs_cookie_secret_abc"}
                  ]
                }
                """.trimIndent()
            )
        )

        val result = gateway.loginWithCredentials("minh@example.com", "SuperSecretPass!42")
        assertTrue(result is LoginResult.Success)
        val session = (result as LoginResult.Success).session
        assertEquals("1000123456", session.userId)
        assertEquals("EAAAA_REAL_TOKEN_999", session.accessToken)
        assertEquals("xs_cookie_secret_abc", session.cookies["xs"])
        assertEquals("Minh Nguyễn", session.viewer.name)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/method/auth.login", recorded.path)
        assertEquals("authenticate", recorded.getHeader("X-FB-Friendly-Name"))
        assertEquals("Liger", recorded.getHeader("X-FB-HTTP-Engine"))
        val sentDeviceId = recorded.getHeader("X-FB-Device-ID")
        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(sentDeviceId))
        assertNotEquals("fb-adfree-android-device", sentDeviceId)
        assertEquals(identityStore.getDeviceId(), sentDeviceId)

        val ua = recorded.getHeader("User-Agent").orEmpty()
        assertFalse("Must never leak okhttp UA: $ua", ua.contains("okhttp", ignoreCase = true))
        assertTrue(ua.contains("FBAN/FB4A"))

        val formBody = URLDecoder.decode(recorded.body.readUtf8(), StandardCharsets.UTF_8.name())
        assertTrue(formBody.contains("sig="))
        assertTrue(formBody.contains("credentials_type=password"))
        assertTrue(formBody.contains("machine_id=${identityStore.getMachineId()}"))
        assertTrue(formBody.contains("#PWD_BROWSER:0:"))

        // Rejected login must NOT auto-retry (requestCount increases by exactly 1)
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"error_code": 401, "error_msg": "Invalid password SuperSecretPass!42"}"""
            )
        )
        val failed = gateway.loginWithCredentials("minh@example.com", "SuperSecretPass!42")
        assertTrue(failed is LoginResult.Error)
        val errMsg = (failed as LoginResult.Error).message
        assertFalse(errMsg.contains("SuperSecretPass!42"))
        assertFalse(errMsg.contains("#PWD_BROWSER"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun loginHandlesTwoFactor406Checkpoint405AndCompletesTwoFactorFlow() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """
                {
                  "error_code": 406,
                  "error_msg": "Two-factor authentication required",
                  "error_data": {"login_first_factor": "ff_token_xyz"}
                }
                """.trimIndent()
            )
        )

        val twoFa = gateway.loginWithCredentials("user@example.com", "MySecretPass123")
        assertTrue(twoFa is LoginResult.TwoFactorRequired)
        assertEquals("ff_token_xyz", (twoFa as LoginResult.TwoFactorRequired).firstFactor)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uid": "1000777",
                  "name": "User Verified",
                  "access_token": "EAAAA_2FA_SUCCESS"
                }
                """.trimIndent()
            )
        )
        val verified = gateway.loginWithTwoFactorCode(
            email = "user@example.com",
            password = "MySecretPass123",
            code = "654321",
            firstFactor = "ff_token_xyz"
        )
        assertTrue(verified is LoginResult.Success)
        assertEquals("EAAAA_2FA_SUCCESS", (verified as LoginResult.Success).session.accessToken)

        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error_code": 405, "error_msg": "Checkpoint required"}"""
            )
        )
        val checkpoint = gateway.loginWithCredentials("user@example.com", "MySecretPass123")
        assertTrue(checkpoint is LoginResult.CheckpointRequired)
    }

    @Test
    fun webCookieRequestsSendChromeBrowserHeadersAndNeverLeakKatanaOrOkHttpHeaders() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                "<html><head><title>Linh Trần</title></head><body><a href='/logout.php'>Logout</a></body></html>"
            )
        )
        val cookieRes = gateway.loginWithSessionCookie(
            "Cookie: c_user=1000888; xs=super_secret_xs_value; datr=datr_val_1; fr=fr_val_2"
        )
        assertTrue(cookieRes is LoginResult.Success)
        val cookieSession = (cookieRes as LoginResult.Success).session
        assertEquals("1000888", cookieSession.userId)
        assertEquals("Linh Trần", cookieSession.viewer.name)
        assertEquals("super_secret_xs_value", cookieSession.cookies["xs"])
        assertEquals("datr_val_1", cookieSession.cookies["datr"])
        assertEquals("fr_val_2", cookieSession.cookies["fr"])

        val webReq = server.takeRequest()
        val webUa = webReq.getHeader("User-Agent").orEmpty()
        assertFalse("Must never leak okhttp UA: $webUa", webUa.contains("okhttp", ignoreCase = true))
        assertFalse("Web cookie requests must not send Katana UA", webUa.contains("FBAN/FB4A"))
        assertTrue(webUa.contains("Chrome/"))
        assertTrue(webUa.contains("Mobile Safari"))
        assertFalse(webReq.getHeader("Accept-Language").isNullOrBlank())
        assertEquals("navigate", webReq.getHeader("Sec-Fetch-Mode"))
        assertEquals("document", webReq.getHeader("Sec-Fetch-Dest"))
        assertNotNull(webReq.getHeader("Sec-Fetch-Site"))
        assertNull(webReq.getHeader("X-FB-HTTP-Engine"))
        assertNull(webReq.getHeader("X-FB-Device-ID"))
        assertNull(webReq.getHeader("X-FB-Friendly-Name"))

        // Error message mentioning secrets must be redacted
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """
                {
                  "error": {
                    "code": 190,
                    "message": "Invalid OAuth access token EAAAA_SECRET_987 for xs=super_secret_xs_value"
                  }
                }
                """.trimIndent()
            )
        )
        val failed = gateway.loginWithSessionCookie("EAAAA_SECRET_987")
        assertTrue(failed is LoginResult.Error)
        val msg = (failed as LoginResult.Error).message
        assertFalse(msg.contains("EAAAA_SECRET_987"))
        assertFalse(msg.contains("super_secret_xs_value"))
        assertTrue(msg.contains("***"))
    }

    @Test
    fun fetchFeedParsesGraphQlWithSponsoredMetadataAndMbasicHtml() = runTest {
        val session = AuthSession.Authenticated(
            userId = "viewer_1",
            accessToken = "EAAAA_TOKEN_123",
            cookies = mapOf("c_user" to "viewer_1", "xs" to "xs_val_123"),
            viewer = UserProfile("viewer_1", "Minh Nguyễn", 0xFF1877F2, "MN")
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "viewer": {
                      "news_feed": {
                        "edges": [
                          {
                            "node": {
                              "id": "gql_org_1",
                              "actors": [{"id": "u1", "name": "Hà Anh"}],
                              "message": {"text": "Cà phê sáng cuối tuần"},
                              "feedback": {"reactors": {"count": 12}, "share_count": {"count": 2}}
                            }
                          },
                          {
                            "node": {
                              "id": "gql_ad_1",
                              "actors": [{"id": "ad1", "name": "ShopMall"}],
                              "message": {"text": "Giảm 50% hôm nay"},
                              "is_sponsored": true,
                              "ad_id": "ad_555",
                              "ad_client_token": "tok_555",
                              "sponsored_data": {"adgroup_id": "ag_1"},
                              "tracking_nodes": [1, 2, 3]
                            }
                          }
                        ]
                      }
                    }
                  }
                }
                """.trimIndent()
            )
        )

        val posts = gateway.fetchFeed(session)
        assertEquals(2, posts.size)
        assertEquals("gql_org_1", posts[0].id)
        assertFalse(posts[0].metadata.isSponsored)
        assertEquals(12, posts[0].reactionCounts.values.sum())

        assertEquals("gql_ad_1", posts[1].id)
        assertTrue(posts[1].metadata.isSponsored)
        assertTrue(posts[1].metadata.hasSponsoredData)
        assertEquals("ad_555", posts[1].metadata.adId)
        assertEquals("tok_555", posts[1].metadata.adClientToken)
        assertEquals(3, posts[1].metadata.trackingNodesCount)

        val req = server.takeRequest()
        assertEquals("OAuth EAAAA_TOKEN_123", req.getHeader("Authorization"))
        assertEquals("FetchNewsFeedMethod", req.getHeader("X-FB-Friendly-Name"))
        assertEquals("Liger", req.getHeader("X-FB-HTTP-Engine"))
        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(req.getHeader("X-FB-Device-ID")))
        assertFalse(req.getHeader("User-Agent").orEmpty().contains("okhttp", ignoreCase = true))

        // Cookie-only session -> mbasic HTML parsing with Chrome headers
        val cookieSession = session.copy(accessToken = "")
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                <html><body>
                  <article id="art_org" data-ft='{"mf_story_key":"123"}'>
                    <h3><a href="/linh">Linh Trần</a></h3>
                    <p>Hôm nay trời đẹp quá.</p>
                    <abbr>10 mins</abbr>
                  </article>
                  <article id="art_ad" data-ft='{"ad_id":"mb_ad_9","ei":"ei_tok"}'>
                    <h3><a href="/brand">Brand Shop</a></h3>
                    <p>Mua ngay giảm 40%.</p>
                    <span>Sponsored</span>
                  </article>
                </body></html>
                """.trimIndent()
            )
        )
        val htmlPosts = gateway.fetchFeed(cookieSession)
        assertEquals(2, htmlPosts.size)
        assertEquals("Linh Trần", htmlPosts[0].authorName)
        assertFalse(htmlPosts[0].metadata.isSponsored)
        assertTrue(htmlPosts[1].metadata.isSponsored)
        assertEquals("mb_ad_9", htmlPosts[1].metadata.adId)

        val mbasicReq = server.takeRequest()
        assertNull(mbasicReq.getHeader("X-FB-HTTP-Engine"))
        assertNull(mbasicReq.getHeader("X-FB-Device-ID"))
        assertNull(mbasicReq.getHeader("X-FB-Friendly-Name"))
        assertTrue(mbasicReq.getHeader("User-Agent").orEmpty().contains("Chrome/"))
    }

    @Test
    fun checkpointRedirectAnd405ThrowCheckpointRequiredExceptionWithoutFollowUpRequests() = runTest {
        val cookieSession = AuthSession.Authenticated(
            userId = "10001",
            accessToken = "",
            cookies = mapOf("c_user" to "10001", "xs" to "SENSITIVE_XS_VALUE"),
            viewer = UserProfile("10001", "Test", 0xFF1877F2, "TE")
        )

        // 302 redirect to /checkpoint/ must trip immediately without following redirect
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/checkpoint/?next=home")
        )
        var checkpointRedirect: CheckpointRequiredException? = null
        try {
            gateway.fetchFeed(cookieSession)
        } catch (e: CheckpointRequiredException) {
            checkpointRedirect = e
        }
        assertNotNull(checkpointRedirect)
        assertEquals(1, server.requestCount)

        // HTTP 405 on GraphQL must throw CheckpointRequiredException
        val tokenSession = cookieSession.copy(accessToken = "EAAAA_TOKEN")
        server.enqueue(MockResponse().setResponseCode(405))
        var checkpoint405: CheckpointRequiredException? = null
        try {
            gateway.fetchFeed(tokenSession)
        } catch (e: CheckpointRequiredException) {
            checkpoint405 = e
        }
        assertNotNull(checkpoint405)

        // login_approvals HTML body must throw CheckpointRequiredException
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                "<html><body><form action=\"/checkpoint/\"><input name=\"login_approvals\"/></form></body></html>"
            )
        )
        var checkpointHtml: CheckpointRequiredException? = null
        try {
            gateway.fetchFeed(cookieSession)
        } catch (e: CheckpointRequiredException) {
            checkpointHtml = e
        }
        assertNotNull(checkpointHtml)
    }

    @Test
    fun http401AndGraphQl190ThrowSessionExpiredExceptionWithoutLeakingSecrets() = runTest {
        val session = AuthSession.Authenticated(
            userId = "10001",
            accessToken = "EAAAA_SENSITIVE_TOKEN",
            cookies = mapOf("c_user" to "10001", "xs" to "SENSITIVE_XS_VALUE"),
            viewer = UserProfile("10001", "Test", 0xFF1877F2, "TE")
        )

        server.enqueue(MockResponse().setResponseCode(401))
        var expired401: SessionExpiredException? = null
        try {
            gateway.fetchFeed(session)
        } catch (e: SessionExpiredException) {
            expired401 = e
        }
        assertNotNull(expired401)
        assertFalse(expired401!!.message.orEmpty().contains("EAAAA_SENSITIVE_TOKEN"))

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"error":{"code":190,"message":"Error validating token EAAAA_SENSITIVE_TOKEN"}}"""
            )
        )
        var expired190: SessionExpiredException? = null
        try {
            gateway.fetchFeed(session)
        } catch (e: SessionExpiredException) {
            expired190 = e
        }
        assertNotNull(expired190)
        assertFalse(expired190!!.message.orEmpty().contains("EAAAA_SENSITIVE_TOKEN"))
    }

    @Test
    fun requestPacingEnforcesDelayBetweenConsecutiveGatewayCalls() = runBlocking {
        val baseUrl = server.url("").toString().trimEnd('/')
        val pacedGateway = RealFacebookGateway(
            apiBaseUrl = baseUrl,
            graphBaseUrl = baseUrl,
            webBaseUrl = baseUrl,
            okHttpClient = OkHttpClient(),
            deviceIdentityStore = identityStore,
            requestPaceDelayMs = 80L
        )
        val session = AuthSession.Authenticated(
            userId = "10001",
            accessToken = "EAAAA_TOK",
            cookies = emptyMap(),
            viewer = UserProfile("10001", "Test", 0xFF1877F2, "TE")
        )
        repeat(3) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"viewer":{"news_feed":{"edges":[]}}}}"""))
        }

        val startMs = System.currentTimeMillis()
        pacedGateway.fetchFeed(session)
        pacedGateway.fetchFeed(session)
        pacedGateway.fetchFeed(session)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("Expected >= 140ms pacing delay across 3 calls, got ${elapsedMs}ms", elapsedMs >= 140L)
    }

    @Test
    fun stealthInterceptorStripsXRequestedWithAndFootprintsAcrossLoginFeedStoriesReels() = runTest {
        val baseUrl = server.url("").toString().trimEnd('/')
        val noisyClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val noisyReq = chain.request().newBuilder()
                    .header("X-Requested-With", "com.fb.adfree")
                    .header("X-Client-App", "fb-adfree")
                    .header("X-Runtime", "Dalvik/2.1.0 Java/17")
                    .build()
                chain.proceed(noisyReq)
            }
            .build()

        val stealthGateway = RealFacebookGateway(
            apiBaseUrl = baseUrl,
            graphBaseUrl = baseUrl,
            webBaseUrl = baseUrl,
            okHttpClient = noisyClient,
            deviceIdentityStore = identityStore,
            requestPaceDelayMs = 0L
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"uid":"10001","name":"Minh","access_token":"EAAAA_STEALTH_1"}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"viewer":{"news_feed":{"edges":[]}}}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"viewer":{"stories":{"edges":[]}}}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"viewer":{"reels":{"edges":[]}}}}"""))

        val loginRes = stealthGateway.loginWithCredentials("user@example.com", "SecretPass!1")
        assertTrue(loginRes is LoginResult.Success)
        val session = (loginRes as LoginResult.Success).session
        stealthGateway.fetchFeed(session)
        stealthGateway.fetchStories(session)
        stealthGateway.fetchReels(session)

        assertEquals(4, server.requestCount)
        repeat(4) {
            val recorded = server.takeRequest()
            assertZeroStealthFootprint(recorded)
        }
    }

    @Test
    fun cookieLoginAcceptsCometHtmlWithInlineLoginJsonEncodesColonXsAndRepairs000Uid() = runTest {
        // Real Comet logged-in HTML contains inline "/login/" references and NO English "logout" link,
        // while carrying non-zero CurrentUserInitialData USER_ID!
        val cometLoggedInHtml = """
            <!DOCTYPE html>
            <html><head><title>Facebook</title></head><body>
            <script type="application/json" data-sjs>
            {"require":[["CurrentUserInitialData",[],{"ACCOUNT_ID":"100088431777721","USER_ID":"100088431777721","NAME":"Minh Hoàng","SHORT_NAME":"Minh"},270],["XLoginController",[],{"loginUrl":"/login/device-based/"},1]]}
            </script>
            </body></html>
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(cometLoggedInHtml))

        // Pass truncated 14-digit '00088431777721' and unencoded DevTools 'xs' with raw colons ':'
        val res = gateway.loginWithSessionCookie(
            "c_user=00088431777721; xs=42:rawColonXsSecret:2:1733000; datr=TAelMNu2J48ZGP; fr=w0MsvcceHl6Bdg"
        )
        assertTrue("Expected Success but got $res", res is LoginResult.Success)
        val session = (res as LoginResult.Success).session
        assertEquals("100088431777721", session.userId)
        assertEquals("Minh Hoàng", session.viewer.name)
        assertEquals("100088431777721", session.cookies["c_user"])
        assertEquals("42%3ArawColonXsSecret%3A2%3A1733000", session.cookies["xs"])

        val req = server.takeRequest()
        val sentCookie = req.getHeader("Cookie").orEmpty()
        assertTrue(sentCookie.contains("c_user=100088431777721"))
        assertTrue(sentCookie.contains("xs=42%3ArawColonXsSecret%3A2%3A1733000"))
        assertEquals("?1", req.getHeader("Sec-Fetch-User"))
        assertEquals("1", req.getHeader("Upgrade-Insecure-Requests"))
    }

    private fun assertZeroStealthFootprint(recorded: RecordedRequest) {
        assertNull("X-Requested-With must be stripped", recorded.getHeader("X-Requested-With"))
        val forbidden = listOf("adfree", "fb-adfree", "com.fb.adfree", "okhttp", "dalvik/", "java/")
        val urlLower = recorded.requestUrl.toString().lowercase()
        val bodyLower = recorded.body.readUtf8().lowercase()

        for (token in forbidden) {
            assertFalse("URL leaked '$token': $urlLower", urlLower.contains(token))
            assertFalse("Body leaked '$token': $bodyLower", bodyLower.contains(token))
        }
        for (i in 0 until recorded.headers.size) {
            val name = recorded.headers.name(i)
            val value = recorded.headers.value(i)
            val nameLower = name.lowercase()
            val valueLower = value.lowercase()
            for (token in forbidden) {
                assertFalse("Header name '$name' leaked '$token'", nameLower.contains(token))
                assertFalse("Header '$name=$value' leaked '$token'", valueLower.contains(token))
            }
        }
    }
}
