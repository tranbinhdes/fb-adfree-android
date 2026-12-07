package com.fb.adfree.update

import android.os.Build
import com.fb.adfree.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class UpdateChecker(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val allowHttpForLoopback: Boolean = BuildConfig.DEBUG,
    private val deviceSdkInt: Int = Build.VERSION.SDK_INT
) {
    suspend fun checkForUpdate(manifestUrl: String, currentVersionCode: Int): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val manifestUrlError = UpdateSecurityPolicy.validateUrl(manifestUrl, allowHttpForLoopback)
            if (manifestUrlError != null) {
                return@withContext UpdateCheckResult.Error(manifestUrlError)
            }

            val request = Request.Builder()
                .url(manifestUrl.trim())
                .get()
                .header("Accept", "application/json")
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Error(
                            "Manifest request failed with HTTP ${response.code}"
                        )
                    }
                    val rawBody = response.body?.string()
                    if (rawBody.isNullOrBlank()) {
                        return@withContext UpdateCheckResult.Error("Update manifest response was empty")
                    }
                    parseAndValidateManifest(rawBody, currentVersionCode)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                UpdateCheckResult.Error(e.message ?: "Network error while checking for updates")
            } catch (e: IllegalArgumentException) {
                UpdateCheckResult.Error(e.message ?: "Invalid manifest request")
            }
        }

    private fun parseAndValidateManifest(rawBody: String, currentVersionCode: Int): UpdateCheckResult {
        val json = try {
            JSONObject(rawBody)
        } catch (e: JSONException) {
            return UpdateCheckResult.Error("Invalid update manifest JSON: ${e.message}")
        }

        if (!json.has("versionCode") || json.isNull("versionCode")) {
            return UpdateCheckResult.Error("Manifest missing versionCode")
        }
        val versionCode = try {
            json.getInt("versionCode")
        } catch (e: JSONException) {
            return UpdateCheckResult.Error("Manifest versionCode must be an integer")
        }
        if (versionCode <= 0) {
            return UpdateCheckResult.Error("Manifest versionCode must be positive")
        }

        val versionName = json.optString("versionName", "").trim()
        if (versionName.isEmpty()) {
            return UpdateCheckResult.Error("Manifest missing versionName")
        }

        val apkUrl = json.optString("apkUrl", "").trim()
        val apkUrlError = UpdateSecurityPolicy.validateUrl(apkUrl, allowHttpForLoopback)
        if (apkUrlError != null) {
            return UpdateCheckResult.Error("Invalid manifest apkUrl: $apkUrlError")
        }

        val sha256 = json.optString("sha256", "").trim()
        if (!UpdateSecurityPolicy.isValidSha256(sha256)) {
            return UpdateCheckResult.Error("Malformed SHA-256 checksum in update manifest")
        }

        val releaseNotes = json.optString("releaseNotes", "")
        val mandatory = json.optBoolean("mandatory", false)
        val minSupportedSdk = json.optInt("minSupportedSdk", 26)
        if (minSupportedSdk <= 0) {
            return UpdateCheckResult.Error("Invalid minSupportedSdk in update manifest")
        }
        if (minSupportedSdk > deviceSdkInt) {
            return UpdateCheckResult.Error(
                "Update requires Android SDK $minSupportedSdk (current device SDK $deviceSdkInt)"
            )
        }

        if (versionCode <= currentVersionCode) {
            return UpdateCheckResult.UpToDate
        }

        val manifest = UpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            sha256 = sha256.lowercase(),
            releaseNotes = releaseNotes,
            mandatory = mandatory,
            minSupportedSdk = minSupportedSdk
        )
        return UpdateCheckResult.UpdateAvailable(manifest)
    }

    companion object {
        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
