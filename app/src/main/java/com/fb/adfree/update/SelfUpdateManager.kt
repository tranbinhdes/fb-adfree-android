package com.fb.adfree.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class SelfUpdateManager(
    val config: UpdateConfig,
    private val checker: UpdateChecker,
    private val downloader: ApkDownloader,
    private val installLauncher: InstallLauncher,
    private val updatesDir: File
) {
    constructor(
        context: Context,
        config: UpdateConfig = UpdateConfig(),
        checker: UpdateChecker = UpdateChecker(allowHttpForLoopback = config.allowHttpForLoopback),
        downloader: ApkDownloader = ApkDownloader(allowHttpForLoopback = config.allowHttpForLoopback),
        installLauncher: InstallLauncher = AndroidInstallLauncher(context.applicationContext)
    ) : this(
        config = config,
        checker = checker,
        downloader = downloader,
        installLauncher = installLauncher,
        updatesDir = File(context.applicationContext.cacheDir, UPDATES_DIR_NAME)
    )

    private val operationMutex = Mutex()
    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    suspend fun checkForUpdate(
        manifestUrl: String = config.manifestUrl,
        currentVersionCode: Int = config.currentVersionCode
    ): UpdateCheckResult = operationMutex.withLock {
        _uiState.value = UpdateUiState.Checking
        val result = checker.checkForUpdate(manifestUrl, currentVersionCode)
        _uiState.value = when (result) {
            is UpdateCheckResult.UpdateAvailable -> UpdateUiState.Available(result.manifest)
            is UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
            is UpdateCheckResult.Error -> UpdateUiState.Error(result.message)
        }
        result
    }

    suspend fun downloadAndInstall(manifest: UpdateManifest): UpdateUiState = operationMutex.withLock {
        _uiState.value = UpdateUiState.Downloading(0)
        val targetFile = File(updatesDir, UPDATE_APK_FILE_NAME)
        val downloadResult = downloader.downloadAndVerify(
            apkUrl = manifest.apkUrl,
            expectedSha256 = manifest.sha256,
            targetFile = targetFile
        ) { progress ->
            _uiState.value = UpdateUiState.Downloading(progress)
        }

        when (downloadResult) {
            is DownloadResult.Success -> {
                dispatchInstall(downloadResult.file, manifest)
            }
            is DownloadResult.ChecksumMismatch -> {
                _uiState.value = UpdateUiState.Error(
                    "APK checksum mismatch (expected ${downloadResult.expected.take(12)}..., got ${downloadResult.actual.take(12)}...)"
                )
            }
            is DownloadResult.InvalidPackage -> {
                _uiState.value = UpdateUiState.Error(downloadResult.message)
            }
            is DownloadResult.Error -> {
                _uiState.value = UpdateUiState.Error(downloadResult.message)
            }
        }
        _uiState.value
    }

    suspend fun downloadAndInstall(): UpdateUiState {
        return when (val current = _uiState.value) {
            is UpdateUiState.Available -> downloadAndInstall(current.manifest)
            is UpdateUiState.PermissionRequired -> {
                retryInstallAfterPermission()
                _uiState.value
            }
            else -> current
        }
    }

    fun retryInstallAfterPermission(): InstallDispatchResult {
        val current = _uiState.value
        if (current !is UpdateUiState.PermissionRequired) {
            return InstallDispatchResult.Error("No pending update awaiting install permission")
        }
        if (!current.apkFile.exists() || !current.apkFile.isFile) {
            val message = "Verified APK file is missing; please download again"
            _uiState.value = UpdateUiState.Error(message)
            return InstallDispatchResult.Error(message)
        }
        return dispatchInstall(current.apkFile, current.manifest)
    }

    fun openInstallPermissionSettings() {
        installLauncher.launchInstallPermissionSettings()
    }

    fun resetToIdle() {
        _uiState.value = UpdateUiState.Idle
    }

    private fun dispatchInstall(apkFile: File, manifest: UpdateManifest): InstallDispatchResult {
        if (!installLauncher.canInstallPackages()) {
            _uiState.value = UpdateUiState.PermissionRequired(apkFile = apkFile, manifest = manifest)
            return InstallDispatchResult.PermissionRequired
        }

        return when (val result = installLauncher.launchApkInstall(apkFile)) {
            is InstallDispatchResult.Launched -> {
                _uiState.value = UpdateUiState.InstallLaunched(apkFile)
                result
            }
            is InstallDispatchResult.PermissionRequired -> {
                _uiState.value = UpdateUiState.PermissionRequired(apkFile = apkFile, manifest = manifest)
                result
            }
            is InstallDispatchResult.Error -> {
                _uiState.value = UpdateUiState.Error(result.message)
                result
            }
        }
    }

    companion object {
        const val UPDATES_DIR_NAME: String = "updates"
        const val UPDATE_APK_FILE_NAME: String = "fb-adfree-update.apk"
    }
}
