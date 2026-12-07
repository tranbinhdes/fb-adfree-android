package com.fb.adfree.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class GitHubReleaseUpdate(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

object GitHubAppUpdater {

    const val GITHUB_OWNER = "tranbinhdes"
    const val GITHUB_REPO = "fb-adfree-android"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val REPO_HTML_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"

    private const val PREFS_NAME = "fb_adfree_github_updater"
    private const val KEY_LAST_CHECK_MS = "last_auto_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun isRemoteVersionNewer(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseSemverParts(remoteTag)
        val currentParts = parseSemverParts(currentVersion)
        if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseSemverParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split(".").mapNotNull { it.trim().toIntOrNull() }
    }

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): GitHubReleaseUpdate? {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) return null
            val tagName = obj.optString("tag_name").trim()
            if (tagName.isBlank() || !isRemoteVersionNewer(tagName, currentVersion)) return null

            val assets = obj.optJSONArray("assets") ?: return null
            var chosenUrl = ""
            var chosenName = ""
            var chosenSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val dlUrl = asset.optString("browser_download_url").trim()
                if (!name.endsWith(".apk", ignoreCase = true) || !dlUrl.startsWith("https://")) continue
                if (chosenUrl.isBlank() || name.contains("Facebook-AdFree", ignoreCase = true)) {
                    chosenUrl = dlUrl
                    chosenName = name
                    chosenSize = asset.optLong("size", 0L)
                }
            }
            if (chosenUrl.isBlank()) return null

            val cleanVersion = tagName.removePrefix("v").removePrefix("V")
            val notes = obj.optString("body").trim().ifBlank {
                "Bản cập nhật mới v$cleanVersion đã sẵn sàng từ GitHub."
            }
            val htmlUrl = obj.optString("html_url").trim().ifBlank { "$REPO_HTML_URL/releases/latest" }
            GitHubReleaseUpdate(
                versionName = cleanVersion,
                tagName = tagName,
                releaseNotes = notes,
                apkDownloadUrl = chosenUrl,
                apkFileName = chosenName,
                apkSizeBytes = chosenSize,
                htmlUrl = htmlUrl
            )
        }.getOrNull()
    }

    suspend fun checkForUpdate(
        context: Context,
        currentVersion: String,
        forceCheck: Boolean = false
    ): GitHubReleaseUpdate? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!forceCheck) {
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) return@withContext null
        }

        val req = Request.Builder()
            .url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "FB-AdFree-Android/$currentVersion")
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                parseLatestReleaseJson(body, currentVersion)
            }
        }.getOrNull()
    }

    suspend fun downloadApkToCache(
        context: Context,
        update: GitHubReleaseUpdate,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached APKs to save storage
            updatesDir.listFiles()?.forEach { old ->
                if (old.name.endsWith(".apk", ignoreCase = true)) old.delete()
            }
            val safeName = update.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "Facebook-AdFree-${update.versionName}.apk" }
            val outFile = File(updatesDir, safeName)

            val req = Request.Builder()
                .url(update.apkDownloadUrl)
                .header("User-Agent", "FB-AdFree-Android")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body ?: return@withContext null
                val totalBytes = if (body.contentLength() > 0L) body.contentLength() else update.apkSizeBytes
                var downloaded = 0L
                var lastPct = -1
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (outFile.exists() && outFile.length() > 100_000L) outFile else null
        }.getOrNull()
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                "Vui lòng bật \"Cho phép từ nguồn này\" để cài bản cập nhật FB AdFree",
                Toast.LENGTH_LONG
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settingsIntent) }
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }
}
