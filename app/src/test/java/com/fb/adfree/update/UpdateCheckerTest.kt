package com.fb.adfree.update

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun returnsUpdateAvailableWhenRemoteVersionIsNewerAndManifestIsValid() = runBlocking {
        val manifestJson = JSONObject()
            .put("versionCode", 5)
            .put("versionName", "1.2.0")
            .put("apkUrl", "https://updates.example.com/fb-adfree-1.2.0.apk")
            .put("sha256", VALID_SHA256_UPPER)
            .put("releaseNotes", "Bug fixes and local AI updates")
            .put("mandatory", true)
            .put("minSupportedSdk", 26)
            .toString()

        server.enqueue(MockResponse().setResponseCode(200).setBody(manifestJson))

        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)
        val result = checker.checkForUpdate(server.url("/manifest.json").toString(), currentVersionCode = 2)

        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val manifest = (result as UpdateCheckResult.UpdateAvailable).manifest
        assertEquals(5, manifest.versionCode)
        assertEquals("1.2.0", manifest.versionName)
        assertEquals("https://updates.example.com/fb-adfree-1.2.0.apk", manifest.apkUrl)
        assertEquals(VALID_SHA256_UPPER.lowercase(), manifest.sha256)
        assertEquals("Bug fixes and local AI updates", manifest.releaseNotes)
        assertTrue(manifest.mandatory)
        assertEquals(26, manifest.minSupportedSdk)
    }

    @Test
    fun returnsUpToDateWhenRemoteVersionIsEqualOrOlder() = runBlocking {
        val equalJson = validManifestJson(versionCode = 2)
        val olderJson = validManifestJson(versionCode = 1)
        server.enqueue(MockResponse().setResponseCode(200).setBody(equalJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(olderJson))

        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)
        val url = server.url("/manifest.json").toString()

        assertEquals(UpdateCheckResult.UpToDate, checker.checkForUpdate(url, currentVersionCode = 2))
        assertEquals(UpdateCheckResult.UpToDate, checker.checkForUpdate(url, currentVersionCode = 2))
    }

    @Test
    fun rejectsMalformedSha256() = runBlocking {
        val malformed = listOf("", "abc123", "z".repeat(64), "a".repeat(63), "a".repeat(65))
        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)
        val url = server.url("/manifest.json").toString()

        for (badHash in malformed) {
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(validManifestJson(versionCode = 3, sha256 = badHash))
            )
            val result = checker.checkForUpdate(url, currentVersionCode = 2)
            assertTrue("Expected error for sha256='$badHash'", result is UpdateCheckResult.Error)
        }
    }

    @Test
    fun rejectsNonHttpsRemoteManifestAndApkUrls() = runBlocking {
        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)

        val remoteHttpManifestResult = checker.checkForUpdate(
            "http://updates.example.com/manifest.json",
            currentVersionCode = 2
        )
        assertTrue(remoteHttpManifestResult is UpdateCheckResult.Error)

        val strictChecker = UpdateChecker(allowHttpForLoopback = false, deviceSdkInt = 34)
        val loopbackDisallowedResult = strictChecker.checkForUpdate(
            server.url("/manifest.json").toString(),
            currentVersionCode = 2
        )
        assertTrue(loopbackDisallowedResult is UpdateCheckResult.Error)
        assertEquals(0, server.requestCount)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                validManifestJson(
                    versionCode = 3,
                    apkUrl = "http://cdn.example.com/fb-adfree.apk"
                )
            )
        )
        val remoteHttpApkResult = checker.checkForUpdate(
            server.url("/manifest.json").toString(),
            currentVersionCode = 2
        )
        assertTrue(remoteHttpApkResult is UpdateCheckResult.Error)
    }

    @Test
    fun rejectsManifestWhenMinSupportedSdkExceedsDeviceSdk() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                validManifestJson(versionCode = 3, minSupportedSdk = 35)
            )
        )

        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)
        val result = checker.checkForUpdate(server.url("/manifest.json").toString(), currentVersionCode = 2)
        assertTrue(result is UpdateCheckResult.Error)
    }

    @Test
    fun returnsErrorOnHttpFailureOrInvalidJson() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{not-json"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        val checker = UpdateChecker(allowHttpForLoopback = true, deviceSdkInt = 34)
        val url = server.url("/manifest.json").toString()

        assertTrue(checker.checkForUpdate(url, 2) is UpdateCheckResult.Error)
        assertTrue(checker.checkForUpdate(url, 2) is UpdateCheckResult.Error)
        assertTrue(checker.checkForUpdate(url, 2) is UpdateCheckResult.Error)
    }

    private fun validManifestJson(
        versionCode: Int = 3,
        apkUrl: String = "https://updates.example.com/fb-adfree.apk",
        sha256: String = VALID_SHA256_LOWER,
        minSupportedSdk: Int = 26
    ): String {
        return JSONObject()
            .put("versionCode", versionCode)
            .put("versionName", "1.1.0")
            .put("apkUrl", apkUrl)
            .put("sha256", sha256)
            .put("releaseNotes", "Release notes")
            .put("mandatory", false)
            .put("minSupportedSdk", minSupportedSdk)
            .toString()
    }

    companion object {
        private const val VALID_SHA256_LOWER =
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        private const val VALID_SHA256_UPPER =
            "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855"
    }
}
