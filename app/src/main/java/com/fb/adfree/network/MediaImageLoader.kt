package com.fb.adfree.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Bounded async image loader backed by OkHttp, BitmapFactory downsampling,
 * and a 16 MB LruCache. Filters ad/tracking URLs before any network request.
 */
class MediaImageLoader(
    okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val policy: MetaRequestPolicy = MetaRequestPolicy,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    maxMemoryBytes: Int = DEFAULT_CACHE_SIZE_BYTES
) {

    private val client: OkHttpClient = okHttpClient.newBuilder()
        .apply {
            if (interceptors().none { it is MetaStealthInterceptor }) {
                addInterceptor(
                    MetaStealthInterceptor(defaultMode = MetaStealthInterceptor.RequestMode.WEB_OR_CDN)
                )
            }
            if (networkInterceptors().none { it is MetaStealthInterceptor.NetworkWireGuard }) {
                addNetworkInterceptor(MetaStealthInterceptor.NetworkWireGuard())
            }
        }
        .build()

    private val memoryCache = object : LruCache<String, Bitmap>(maxMemoryBytes.coerceAtLeast(1024)) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount.coerceAtLeast(1)
        }
    }

    suspend fun loadBitmap(url: String?, maxWidthPx: Int = 1080): Bitmap? {
        if (url.isNullOrBlank()) return null
        if (policy.evaluate(url) is FilterDecision.Block) return null

        val targetMaxWidth = maxWidthPx.coerceAtLeast(1)
        val cacheKey = cacheKey(url, targetMaxWidth)
        memoryCache.get(cacheKey)?.let { return it }

        return withContext(ioDispatcher) {
            memoryCache.get(cacheKey)?.let { return@withContext it }

            val request = try {
                Request.Builder()
                    .url(url)
                    .tag(MetaStealthInterceptor.RequestMode::class.java, MetaStealthInterceptor.RequestMode.WEB_OR_CDN)
                    .header("Accept", IMAGE_ACCEPT_HEADER)
                    .header("Sec-Fetch-Dest", "image")
                    .header("Sec-Fetch-Mode", "no-cors")
                    .header("Sec-Fetch-Site", "cross-site")
                    .get()
                    .build()
            } catch (_: IllegalArgumentException) {
                return@withContext null
            }

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val bytes = response.body?.bytes() ?: return@withContext null
                    if (bytes.isEmpty()) return@withContext null

                    val boundsOpts = BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                    val sampleSize = calculateInSampleSize(
                        rawWidth = boundsOpts.outWidth,
                        maxWidthPx = targetMaxWidth
                    )

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                        ?: return@withContext null

                    memoryCache.put(cacheKey, bitmap)
                    bitmap
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } catch (_: OutOfMemoryError) {
                memoryCache.evictAll()
                null
            }
        }
    }

    fun getCached(url: String, maxWidthPx: Int = 1080): Bitmap? {
        return memoryCache.get(cacheKey(url, maxWidthPx.coerceAtLeast(1)))
    }

    fun cacheSizeBytes(): Int = memoryCache.size()

    private fun cacheKey(url: String, maxWidthPx: Int): String = "$url#$maxWidthPx"

    companion object {
        const val DEFAULT_CACHE_SIZE_BYTES: Int = 16 * 1024 * 1024
        private const val IMAGE_ACCEPT_HEADER =
            "image/avif,image/webp,image/png,image/jpeg,*/*;q=0.8"

        internal fun calculateInSampleSize(rawWidth: Int, maxWidthPx: Int): Int {
            if (rawWidth <= 0 || maxWidthPx <= 0 || rawWidth <= maxWidthPx) return 1
            var inSampleSize = 1
            val halfWidth = rawWidth / 2
            while (halfWidth / inSampleSize >= maxWidthPx) {
                inSampleSize *= 2
            }
            while (rawWidth / inSampleSize > maxWidthPx) {
                inSampleSize *= 2
            }
            return inSampleSize
        }

        private fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor(AdNetworkInterceptor())
                .addInterceptor(
                    MetaStealthInterceptor(defaultMode = MetaStealthInterceptor.RequestMode.WEB_OR_CDN)
                )
                .addNetworkInterceptor(MetaStealthInterceptor.NetworkWireGuard())
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
