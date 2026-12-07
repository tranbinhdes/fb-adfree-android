package com.fb.adfree.update

import com.fb.adfree.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class ApkDownloader(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val allowHttpForLoopback: Boolean = BuildConfig.DEBUG
) {
    suspend fun downloadAndVerify(
        apkUrl: String,
        expectedSha256: String,
        targetFile: File,
        onProgress: (Int) -> Unit = {}
    ): DownloadResult = withContext(Dispatchers.IO) {
        val urlError = UpdateSecurityPolicy.validateUrl(apkUrl, allowHttpForLoopback)
        if (urlError != null) {
            return@withContext DownloadResult.Error(urlError)
        }

        val normalizedExpected = expectedSha256.trim().lowercase()
        if (!UpdateSecurityPolicy.isValidSha256(normalizedExpected)) {
            return@withContext DownloadResult.Error("Malformed expected SHA-256 checksum")
        }

        val parentDir = targetFile.parentFile
            ?: return@withContext DownloadResult.Error("Target APK path must have a parent directory")
        if (!parentDir.exists() && !parentDir.mkdirs()) {
            return@withContext DownloadResult.Error("Failed to create update cache directory")
        }

        val tempFile = File(parentDir, "${targetFile.name}.tmp")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        val request = Request.Builder()
            .url(apkUrl.trim())
            .get()
            .build()

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val header = ByteArray(ZIP_MAGIC.size)
            var headerLen = 0
            var lastReportedProgress = -1

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext DownloadResult.Error(
                        "APK download failed with HTTP ${response.code}"
                    )
                }

                val body = response.body
                    ?: return@withContext DownloadResult.Error("APK response body was empty")
                val totalBytes = body.contentLength()

                onProgress(0)
                lastReportedProgress = 0

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var bytesDownloaded = 0L

                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue

                            if (headerLen < ZIP_MAGIC.size) {
                                val toCopy = minOf(read, ZIP_MAGIC.size - headerLen)
                                System.arraycopy(buffer, 0, header, headerLen, toCopy)
                                headerLen += toCopy
                            }

                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            bytesDownloaded += read

                            if (totalBytes > 0L) {
                                val percent = ((bytesDownloaded * 100L) / totalBytes)
                                    .toInt()
                                    .coerceIn(0, 100)
                                if (percent != lastReportedProgress) {
                                    lastReportedProgress = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                        try {
                            output.fd.sync()
                        } catch (_: java.io.SyncFailedException) {
                            // Ignore fsync unsupported on virtual/FUSE filesystems
                        }
                    }
                }
            }

            if (lastReportedProgress < 100) {
                onProgress(100)
            }

            if (headerLen < ZIP_MAGIC.size || !header.contentEquals(ZIP_MAGIC)) {
                deleteQuietly(targetFile)
                return@withContext DownloadResult.InvalidPackage(
                    "Downloaded file is not a valid APK/ZIP package"
                )
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (actualSha256 != normalizedExpected) {
                deleteQuietly(targetFile)
                return@withContext DownloadResult.ChecksumMismatch(
                    expected = normalizedExpected,
                    actual = actualSha256
                )
            }

            moveAtomically(tempFile, targetFile)
            DownloadResult.Success(file = targetFile, sha256 = actualSha256)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            DownloadResult.Error(e.message ?: "I/O error while downloading APK")
        } catch (e: IllegalArgumentException) {
            DownloadResult.Error(e.message ?: "Invalid APK download request")
        } finally {
            deleteQuietly(tempFile)
        }
    }

    private fun moveAtomically(source: File, destination: File) {
        try {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    private fun deleteQuietly(file: File) {
        if (file.exists()) {
            file.delete()
        }
    }

    companion object {
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
