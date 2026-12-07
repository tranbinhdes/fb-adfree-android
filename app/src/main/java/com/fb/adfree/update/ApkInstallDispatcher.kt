package com.fb.adfree.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

interface InstallLauncher {
    fun canInstallPackages(): Boolean
    fun launchApkInstall(apkFile: File): InstallDispatchResult
    fun launchInstallPermissionSettings()
}

class AndroidInstallLauncher(private val context: Context) : InstallLauncher {

    override fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    override fun launchApkInstall(apkFile: File): InstallDispatchResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return InstallDispatchResult.Error("Update APK file not found")
        }
        if (!canInstallPackages()) {
            return InstallDispatchResult.PermissionRequired
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallDispatchResult.Launched
        } catch (e: ActivityNotFoundException) {
            InstallDispatchResult.Error(e.message ?: "No package installer found on device")
        } catch (e: IllegalArgumentException) {
            InstallDispatchResult.Error(e.message ?: "Unable to expose APK via FileProvider")
        } catch (e: SecurityException) {
            InstallDispatchResult.Error(e.message ?: "Permission denied launching package installer")
        }
    }

    override fun launchInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    companion object {
        const val APK_MIME_TYPE: String = "application/vnd.android.package-archive"
    }
}
