package com.fb.adfree.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.BuildConfig
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [SelfUpdateIntegrationTest.ShadowFileProvider::class])
class SelfUpdateIntegrationTest {

    private lateinit var app: Application
    private lateinit var server: MockWebServer
    private lateinit var updatesDir: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        updatesDir = File(app.cacheDir, SelfUpdateManager.UPDATES_DIR_NAME)
        updatesDir.deleteRecursively()
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        updatesDir.deleteRecursively()
    }

    @Test
    fun detectsDownloadsVerifiesAndLaunchesFileProviderInstallIntent() = runBlocking {
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)

        val apkBytes = buildMinimalApkBytes()
        val expectedSha256 = sha256Hex(apkBytes)
        val nextVersion = BuildConfig.VERSION_CODE + 1
        val apkUrl = server.url("/releases/fb-adfree-$nextVersion.apk").toString()
        val manifestUrl = server.url("/manifest.json").toString()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(manifestJson(nextVersion, apkUrl, expectedSha256))
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(apkBytes))
        )

        val manager = SelfUpdateManager(
            context = app,
            config = UpdateConfig(
                manifestUrl = manifestUrl,
                currentVersionCode = BuildConfig.VERSION_CODE,
                allowHttpForLoopback = true
            )
        )

        val checkResult = manager.checkForUpdate()
        assertTrue(checkResult is UpdateCheckResult.UpdateAvailable)
        val availableState = manager.uiState.value
        assertTrue(availableState is UpdateUiState.Available)
        val manifest = (availableState as UpdateUiState.Available).manifest
        assertEquals(nextVersion, manifest.versionCode)

        val finalState = manager.downloadAndInstall(manifest)
        assertTrue("Expected InstallLaunched, got $finalState", finalState is UpdateUiState.InstallLaunched)

        val downloadedFile = (finalState as UpdateUiState.InstallLaunched).apkFile
        assertEquals(File(updatesDir, SelfUpdateManager.UPDATE_APK_FILE_NAME), downloadedFile)
        assertTrue(downloadedFile.exists())
        assertArrayEquals(apkBytes, downloadedFile.readBytes())
        assertFalse(
            "Temporary download file must be cleaned up after move",
            File(updatesDir, "${SelfUpdateManager.UPDATE_APK_FILE_NAME}.tmp").exists()
        )

        val launchedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull("Expected ACTION_VIEW install Intent to be launched", launchedIntent)
        assertEquals(Intent.ACTION_VIEW, launchedIntent.action)
        assertEquals(AndroidInstallLauncher.APK_MIME_TYPE, launchedIntent.type)
        val dataUri = launchedIntent.data
        assertNotNull(dataUri)
        assertEquals("content", dataUri!!.scheme)
        assertEquals("${app.packageName}.fileprovider", dataUri.authority)
        assertEquals("/apk_updates/${SelfUpdateManager.UPDATE_APK_FILE_NAME}", dataUri.path)
        assertTrue(
            "Expected FLAG_GRANT_READ_URI_PERMISSION",
            (launchedIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
        )
        assertTrue(
            "Expected FLAG_ACTIVITY_NEW_TASK",
            (launchedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0
        )
    }

    @Test
    fun permissionRequiredRetainsVerifiedApkAndRetrySucceedsOnceGranted() = runBlocking {
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(false)

        val apkBytes = buildMinimalApkBytes()
        val expectedSha256 = sha256Hex(apkBytes)
        val nextVersion = BuildConfig.VERSION_CODE + 1
        val apkUrl = server.url("/releases/fb-adfree-$nextVersion.apk").toString()
        val manifestUrl = server.url("/manifest.json").toString()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(manifestJson(nextVersion, apkUrl, expectedSha256))
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(apkBytes))
        )

        val manager = SelfUpdateManager(
            context = app,
            config = UpdateConfig(
                manifestUrl = manifestUrl,
                currentVersionCode = BuildConfig.VERSION_CODE,
                allowHttpForLoopback = true
            )
        )

        val checkResult = manager.checkForUpdate() as UpdateCheckResult.UpdateAvailable
        val stateAfterDownload = manager.downloadAndInstall(checkResult.manifest)
        assertTrue(stateAfterDownload is UpdateUiState.PermissionRequired)

        val permissionState = stateAfterDownload as UpdateUiState.PermissionRequired
        assertTrue(permissionState.apkFile.exists())
        assertArrayEquals(apkBytes, permissionState.apkFile.readBytes())
        assertNull(
            "Install intent must not fire when unknown-apps permission is missing",
            Shadows.shadowOf(app).nextStartedActivity
        )

        manager.openInstallPermissionSettings()
        val settingsIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(settingsIntent)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settingsIntent.action)
        assertEquals("package:${app.packageName}", settingsIntent.dataString)

        val requestsBeforeRetry = server.requestCount
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)

        val retryResult = manager.retryInstallAfterPermission()
        assertEquals(InstallDispatchResult.Launched, retryResult)
        assertTrue(manager.uiState.value is UpdateUiState.InstallLaunched)
        assertEquals(
            "Retry must reuse retained verified APK without re-downloading",
            requestsBeforeRetry,
            server.requestCount
        )

        val installIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(installIntent)
        assertEquals(Intent.ACTION_VIEW, installIntent.action)
        assertEquals(AndroidInstallLauncher.APK_MIME_TYPE, installIntent.type)
        assertEquals("${app.packageName}.fileprovider", installIntent.data?.authority)
    }

    @Test
    fun deletesFilesAndReturnsErrorOnChecksumMismatchOrInvalidApkMagic() = runBlocking {
        Shadows.shadowOf(app.packageManager).setCanRequestPackageInstalls(true)

        val apkBytes = buildMinimalApkBytes()
        val wrongSha256 = "0".repeat(64)
        val apkUrl = server.url("/releases/corrupted.apk").toString()
        val manifest = UpdateManifest(
            versionCode = BuildConfig.VERSION_CODE + 1,
            versionName = "1.1.0",
            apkUrl = apkUrl,
            sha256 = wrongSha256,
            releaseNotes = "Update"
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(apkBytes))
        )

        val manager = SelfUpdateManager(
            context = app,
            config = UpdateConfig(
                manifestUrl = server.url("/manifest.json").toString(),
                currentVersionCode = BuildConfig.VERSION_CODE,
                allowHttpForLoopback = true
            )
        )

        val mismatchState = manager.downloadAndInstall(manifest)
        assertTrue("Expected Error on SHA-256 mismatch, got $mismatchState", mismatchState is UpdateUiState.Error)
        val targetApk = File(updatesDir, SelfUpdateManager.UPDATE_APK_FILE_NAME)
        val tempApk = File(updatesDir, "${SelfUpdateManager.UPDATE_APK_FILE_NAME}.tmp")
        assertFalse("Corrupted APK must not remain on disk", targetApk.exists())
        assertFalse("Temp APK file must be deleted on mismatch", tempApk.exists())
        assertNull(Shadows.shadowOf(app).nextStartedActivity)

        val nonZipBytes = "not-an-apk-archive".toByteArray()
        val nonZipSha = sha256Hex(nonZipBytes)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(nonZipBytes))
        )

        val invalidMagicState = manager.downloadAndInstall(
            manifest.copy(sha256 = nonZipSha)
        )
        assertTrue("Expected Error on invalid APK magic bytes", invalidMagicState is UpdateUiState.Error)
        assertFalse(targetApk.exists())
        assertFalse(tempApk.exists())
        assertNull(Shadows.shadowOf(app).nextStartedActivity)
    }

    @Test
    fun rejectsMalformedSha256NonHttpsRemoteUrlsAndSameOrOlderVersionCodes() = runBlocking {
        val manager = SelfUpdateManager(
            context = app,
            config = UpdateConfig(
                manifestUrl = "http://remote.example.com/manifest.json",
                currentVersionCode = BuildConfig.VERSION_CODE,
                allowHttpForLoopback = true
            )
        )

        val nonHttpsResult = manager.checkForUpdate()
        assertTrue(nonHttpsResult is UpdateCheckResult.Error)
        assertTrue(manager.uiState.value is UpdateUiState.Error)

        val manifestUrl = server.url("/manifest.json").toString()
        val apkUrl = server.url("/app.apk").toString()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                manifestJson(BuildConfig.VERSION_CODE + 1, apkUrl, "bad-sha")
            )
        )
        val malformedShaResult = manager.checkForUpdate(manifestUrl, BuildConfig.VERSION_CODE)
        assertTrue(malformedShaResult is UpdateCheckResult.Error)
        assertTrue(manager.uiState.value is UpdateUiState.Error)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                manifestJson(BuildConfig.VERSION_CODE, apkUrl, "a".repeat(64))
            )
        )
        val upToDateResult = manager.checkForUpdate(manifestUrl, BuildConfig.VERSION_CODE)
        assertEquals(UpdateCheckResult.UpToDate, upToDateResult)
        assertEquals(UpdateUiState.UpToDate, manager.uiState.value)

        manager.resetToIdle()
        assertEquals(UpdateUiState.Idle, manager.uiState.value)
    }

    private fun manifestJson(versionCode: Int, apkUrl: String, sha256: String): String {
        return JSONObject()
            .put("versionCode", versionCode)
            .put("versionName", "1.$versionCode.0")
            .put("apkUrl", apkUrl)
            .put("sha256", sha256)
            .put("releaseNotes", "Native feed and self-update improvements")
            .put("mandatory", false)
            .put("minSupportedSdk", 26)
            .toString()
    }

    private fun buildMinimalApkBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(byteArrayOf(0x03, 0x00, 0x08, 0x00))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write("dex\n035\u0000".toByteArray())
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * Workaround for two JVM/Windows test issues in androidx.core.content.FileProvider 1.15.0:
     * 1. SimplePathStrategy.belongsToRoot hardcodes '/' instead of File.separatorChar, which always
     *    returns false for Windows canonical paths (D:\Temp\...).
     * 2. FileProvider.sCache caches PathStrategy statically by authority across Robolectric tests
     *    even though each @Test allocates a fresh cacheDir under a new TempDirectory.
     *
     * Still validates real AndroidManifest <provider> + res/xml/file_paths.xml configuration.
     */
    @Implements(FileProvider::class)
    class ShadowFileProvider {
        companion object {
            @JvmStatic
            @Implementation
            fun getUriForFile(context: Context, authority: String, file: File): Uri {
                val providerInfo = context.packageManager.resolveContentProvider(
                    authority,
                    PackageManager.GET_META_DATA
                ) ?: throw IllegalArgumentException("Couldn't find meta-data for provider with authority $authority")

                if (providerInfo.exported) {
                    throw SecurityException("Provider must not be exported")
                }
                if (!providerInfo.grantUriPermissions) {
                    throw SecurityException("Provider must grant uri permissions")
                }

                val parser = providerInfo.loadXmlMetaData(
                    context.packageManager,
                    "android.support.FILE_PROVIDER_PATHS"
                ) ?: throw IllegalArgumentException("Missing android.support.FILE_PROVIDER_PATHS meta-data")

                val roots = mutableMapOf<String, File>()
                try {
                    var eventType = parser.next()
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        if (eventType == XmlPullParser.START_TAG) {
                            val tag = parser.name
                            val name = parser.getAttributeValue(null, "name")
                            val path = parser.getAttributeValue(null, "path")
                            val baseDir = when (tag) {
                                "cache-path" -> context.cacheDir
                                "files-path" -> context.filesDir
                                else -> null
                            }
                            if (baseDir != null && !name.isNullOrBlank()) {
                                val target = if (path != null) File(baseDir, path) else baseDir
                                roots[name] = target.canonicalFile
                            }
                        }
                        eventType = parser.next()
                    }
                } finally {
                    parser.close()
                }

                val canonicalFilePath = file.canonicalPath.replace('\\', '/')
                var bestMatch: Map.Entry<String, File>? = null
                var bestRootNorm = ""
                for (entry in roots.entries) {
                    val rootNorm = entry.value.path.replace('\\', '/').trimEnd('/')
                    val matches = canonicalFilePath == rootNorm ||
                        canonicalFilePath.startsWith("$rootNorm/")
                    if (matches && (bestMatch == null || rootNorm.length > bestRootNorm.length)) {
                        bestMatch = entry
                        bestRootNorm = rootNorm
                    }
                }

                val matchedRoot = bestMatch
                    ?: throw IllegalArgumentException("Failed to find configured root that contains $canonicalFilePath")

                val relative = if (canonicalFilePath == bestRootNorm) {
                    ""
                } else {
                    canonicalFilePath.substring(bestRootNorm.length + 1)
                }

                val builder = Uri.Builder()
                    .scheme("content")
                    .authority(authority)
                    .appendPath(matchedRoot.key)
                relative.split('/').filter { it.isNotEmpty() }.forEach { segment ->
                    builder.appendPath(segment)
                }
                return builder.build()
            }
        }
    }
}
