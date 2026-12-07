package com.fb.adfree.network

import android.graphics.Bitmap
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaImageLoaderTest {

    private lateinit var server: MockWebServer
    private lateinit var loader: MediaImageLoader

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        loader = MediaImageLoader(okHttpClient = OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun calculateInSampleSizeProducesPowerOfTwoDownsampling() {
        assertEquals(1, MediaImageLoader.calculateInSampleSize(rawWidth = 800, maxWidthPx = 1080))
        assertEquals(1, MediaImageLoader.calculateInSampleSize(rawWidth = 1080, maxWidthPx = 1080))
        assertEquals(2, MediaImageLoader.calculateInSampleSize(rawWidth = 2000, maxWidthPx = 1080))
        assertEquals(4, MediaImageLoader.calculateInSampleSize(rawWidth = 2400, maxWidthPx = 1080))
        assertEquals(4, MediaImageLoader.calculateInSampleSize(rawWidth = 4000, maxWidthPx = 1080))
    }

    @Test
    fun loadBitmapCachesResultInLruCacheAndAvoidsDuplicateHttpCalls() = runTest {
        val pngBytes = createPngBytes(width = 64, height = 64)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "image/png")
                .setBody(Buffer().write(pngBytes))
        )

        val url = server.url("/photo.png").toString()
        val first = loader.loadBitmap(url, maxWidthPx = 1080)
        val second = loader.loadBitmap(url, maxWidthPx = 1080)

        assertNotNull(first)
        assertNotNull(second)
        assertEquals(1, server.requestCount)
        assertTrue(loader.cacheSizeBytes() > 0)
        assertNotNull(loader.getCached(url, maxWidthPx = 1080))

        val recorded = server.takeRequest()
        assertNull(recorded.getHeader("X-Requested-With"))
        val ua = recorded.getHeader("User-Agent").orEmpty()
        assertTrue(ua.contains("Chrome/"))
        val forbidden = listOf("adfree", "fb-adfree", "com.fb.adfree", "okhttp", "dalvik/", "java/")
        for (i in 0 until recorded.headers.size) {
            val hName = recorded.headers.name(i).lowercase()
            val hVal = recorded.headers.value(i).lowercase()
            for (token in forbidden) {
                assertFalse("Media header '$hName=$hVal' leaked '$token'", hName.contains(token) || hVal.contains(token))
            }
        }
    }

    @Test
    fun loadBitmapBlocksAdAndTrackingUrlsWithoutNetworkCall() = runTest {
        val result = loader.loadBitmap("https://ads.facebook.com/pixel.png")
        assertNull(result)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun loadBitmapReturnsNullCleanlyOnHttpErrorOrOffline() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        val missing = loader.loadBitmap(server.url("/missing.jpg").toString())
        assertNull(missing)

        server.shutdown()
        val offline = loader.loadBitmap("http://127.0.0.1:1/unreachable.jpg")
        assertNull(offline)
        assertNull(loader.loadBitmap(null))
        assertNull(loader.loadBitmap("   "))
    }

    private fun createPngBytes(width: Int, height: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
