package com.fb.adfree.update

import com.fb.adfree.BuildConfig
import java.io.File
import java.net.URI
import java.net.URISyntaxException

data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val releaseNotes: String,
    val mandatory: Boolean = false,
    val minSupportedSdk: Int = 26
)

data class UpdateConfig(
    val manifestUrl: String = DEFAULT_MANIFEST_URL,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val allowHttpForLoopback: Boolean = BuildConfig.DEBUG
) {
    companion object {
        const val DEFAULT_MANIFEST_URL: String = "https://updates.fb-adfree.app/manifest.json"
    }
}

sealed class UpdateCheckResult {
    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class DownloadResult {
    data class Success(val file: File, val sha256: String) : DownloadResult()
    data class ChecksumMismatch(val expected: String, val actual: String) : DownloadResult()
    data class InvalidPackage(val message: String) : DownloadResult()
    data class Error(val message: String) : DownloadResult()
}

sealed class InstallDispatchResult {
    data object Launched : InstallDispatchResult()
    data object PermissionRequired : InstallDispatchResult()
    data class Error(val message: String) : InstallDispatchResult()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data object UpToDate : UpdateUiState()
    data class Available(val manifest: UpdateManifest) : UpdateUiState()
    data class Downloading(val progressPercent: Int) : UpdateUiState()
    data class PermissionRequired(val apkFile: File, val manifest: UpdateManifest) : UpdateUiState()
    data class InstallLaunched(val apkFile: File) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

internal object UpdateSecurityPolicy {
    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost")

    fun isValidSha256(value: String): Boolean = SHA256_REGEX.matches(value)

    fun validateUrl(rawUrl: String, allowHttpForLoopback: Boolean): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return "Update URL must not be empty"
        }

        val uri = try {
            URI(trimmed)
        } catch (e: URISyntaxException) {
            return "Malformed update URL: ${e.reason}"
        }

        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return "Update URL must include a valid host"
        }

        return when (scheme) {
            "https" -> null
            "http" -> {
                if (allowHttpForLoopback && host in LOOPBACK_HOSTS) {
                    null
                } else {
                    "Cleartext HTTP is not permitted for remote update URLs"
                }
            }
            else -> "Unsupported update URL scheme: ${scheme ?: "none"}"
        }
    }
}
