package com.fb.adfree.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fb.adfree.BuildConfig
import com.fb.adfree.R
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.data.UserUxPreferences
import com.fb.adfree.data.ViewedHistoryItem
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.FilterDecision
import com.fb.adfree.network.MetaLinkPolicy
import com.fb.adfree.network.MetaRequestPolicy
import com.fb.adfree.network.NavigationDecision
import com.fb.adfree.ui.AccountSwitcherDialog
import com.fb.adfree.ui.AppLanguageResolver
import com.fb.adfree.ui.AppStrings
import com.fb.adfree.ui.FacebookAppViewModel
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

private class WebSessionCoordinator {
    val isSwappingCookies = AtomicBoolean(false)
    val lastCookieVaultSyncMs = AtomicLong(0L)
    var activeFileCallback: ValueCallback<Array<Uri>>? = null
    var lastAppliedSwitchKey: String? = null
}

/**
 * Custom WebView whose background playback is OFF by default (normal Power button pauses everything),
 * and turns ON strictly when the user taps the dedicated "Tắt màn hình (nghe tiếng)" button.
 */
private class BackgroundPlayWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundPlayback: Boolean = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (allowBackgroundPlayback && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FacebookHybridWebScreen(
    viewModel: FacebookAppViewModel,
    authenticatedSession: AuthSession.Authenticated?,
    isDirectLoginMode: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewer by viewModel.viewerProfile.collectAsState()
    val savedAccounts by viewModel.savedAccounts.collectAsState()
    val showAccountSwitcher by viewModel.showAccountSwitcher.collectAsState()
    val adShieldStats by viewModel.adShieldStats.collectAsState()
    val uxPrefs by viewModel.uxPrefs.collectAsState()
    val viewedHistory by viewModel.viewedHistory.collectAsState()
    val pendingWebUrl by viewModel.pendingWebUrl.collectAsState()
    val lastKnownNotifCount = remember { mutableIntStateOf(0) }
    val lastKnownMsgCount = remember { mutableIntStateOf(0) }
    val notifGraceUntilMs = remember { mutableLongStateOf(System.currentTimeMillis() + 5500L) }
    val lastNotifFetchMs = remember { mutableLongStateOf(0L) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(context, "Đã bật quyền thông báo trên điện thoại", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(uxPrefs.phoneNotificationsEnabled) {
        if (uxPrefs.phoneNotificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!FacebookNotificationHelper.hasNotificationPermission(context)) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val switchGeneration by viewModel.accountSwitchGeneration.collectAsState()
    val session by viewModel.sessionState.collectAsState()

    val isDesktopMode = uxPrefs.isDesktopMode

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isMessengerOverride by remember { mutableStateOf(false) }
    var isToolsMenuExpanded by remember { mutableStateOf(false) }
    var showAiShieldDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showViewedHistoryDialog by remember { mutableStateOf(false) }
    var isScreenOffAudioMode by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<GitHubReleaseUpdate?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadUpdateProgress by remember { mutableIntStateOf(0) }
    var liveAiSubtitleText by remember { mutableStateOf<String?>(null) }
    var liveAiSubtitleUpdatedMs by remember { mutableLongStateOf(0L) }
    val videoSubtitleEngine = remember { VideoFrameAiSubtitleEngine() }
    DisposableEffect(Unit) {
        onDispose { videoSubtitleEngine.close() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var menuVerticalOffsetPx by remember(uxPrefs.menuVerticalOffsetPx) {
        mutableFloatStateOf(uxPrefs.menuVerticalOffsetPx)
    }
    var pageThemeHex by remember { mutableStateOf("#ffffff") }
    val isDarkUi = remember(pageThemeHex) {
        val hex = pageThemeHex.lowercase()
        hex == "#000000" || hex == "#18191a" || hex == "#242526"
    }
    val uiPalette = remember(isDarkUi) {
        hybridUiPalette(isDark = isDarkUi)
    }
    val strings = remember(uxPrefs.appLanguage) {
        AppLanguageResolver.stringsFor(uxPrefs.appLanguage)
    }
    var isFirstPaintReady by remember { mutableStateOf(false) }
    var lastBackToExitTimestampMs by remember { mutableLongStateOf(0L) }

    // Fullscreen HTML5 video state
    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val coordinator = remember { WebSessionCoordinator() }
    val mediaResolver = remember { FacebookMediaResolver() }
    val coroutineScope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val transparentVideoPoster = remember { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

    // Silent auto-check for newer GitHub Release once every 6 hours (zero UI blocking)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(4_000L)
        val found = GitHubAppUpdater.checkForUpdate(
            context = context,
            currentVersion = BuildConfig.VERSION_NAME,
            forceCheck = false
        )
        if (found != null) {
            availableUpdate = found
        }
    }

    // Auto-expire live AI subtitle pill after 5s of silence
    LaunchedEffect(liveAiSubtitleUpdatedMs, uxPrefs.aiVideoSubtitlesEnabled) {
        if (!uxPrefs.aiVideoSubtitlesEnabled) {
            liveAiSubtitleText = null
            return@LaunchedEffect
        }
        if (liveAiSubtitleUpdatedMs > 0L) {
            kotlinx.coroutines.delay(5_200L)
            if (System.currentTimeMillis() - liveAiSubtitleUpdatedMs >= 5_000L) {
                liveAiSubtitleText = null
            }
        }
    }

    // Real-time On-Device ML Kit OCR Subtitle Loop for playing foreign Videos & Reels (works even on hardcoded/burned-in subtitles!)
    LaunchedEffect(
        uxPrefs.aiVideoSubtitlesEnabled,
        uxPrefs.appLanguage,
        webViewRef,
        isToolsMenuExpanded,
        showAiShieldDialog,
        showAboutDialog,
        showViewedHistoryDialog,
        isScreenOffAudioMode
    ) {
        if (!uxPrefs.aiVideoSubtitlesEnabled) {
            videoSubtitleEngine.resetSession()
            liveAiSubtitleText = null
            return@LaunchedEffect
        }
        if (isToolsMenuExpanded || showAiShieldDialog || showAboutDialog || showViewedHistoryDialog || isScreenOffAudioMode) {
            return@LaunchedEffect
        }
        val activity = context as? Activity ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        val targetLang = AppLanguageResolver.resolveEffectiveCode(uxPrefs.appLanguage)

        while (true) {
            kotlinx.coroutines.delay(1_350L)
            if (!viewModel.uxPrefs.value.aiVideoSubtitlesEnabled) break
            val isVideoPlaying = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { cont ->
                wv.evaluateJavascript("window.__fbHasPlayingVideo ? window.__fbHasPlayingVideo() : false;") { raw ->
                    if (cont.isActive) cont.resume(raw?.trim() == "true") {}
                }
            }
            if (!isVideoPlaying) {
                videoSubtitleEngine.resetSession()
                continue
            }
            val result = videoSubtitleEngine.captureAndTranslateVideoFrame(
                activity = activity,
                webView = wv,
                targetLang = targetLang
            )
            if (result != null && result.second.isNotBlank()) {
                liveAiSubtitleText = result.second
                liveAiSubtitleUpdatedMs = System.currentTimeMillis()
            }
        }
    }

    // Sync edge-to-edge system bar background & icon contrast via MainActivity root Surface
    LaunchedEffect(pageThemeHex, fullscreenCustomView, isScreenOffAudioMode) {
        val effectiveHex = if (fullscreenCustomView != null || isScreenOffAudioMode) "#000000" else pageThemeHex
        viewModel.onWebThemeColorChanged(effectiveHex)
    }

    LaunchedEffect(webViewRef, isScreenOffAudioMode) {
        val wv = webViewRef ?: return@LaunchedEffect
        (wv as? BackgroundPlayWebView)?.allowBackgroundPlayback = isScreenOffAudioMode
        wv.evaluateJavascript("window.__fbScreenOffAudioActive = $isScreenOffAudioMode;", null)
    }

    // Physical Power Button behavior:
    // - Normal mode (isScreenOffAudioMode == false): IMMEDIATELY pause all video/audio & WebView.
    // - Dedicated Screen-Off Audio Mode (isScreenOffAudioMode == true): keep audio playing even when the screen hardware turns off;
    //   when unlocked via Power button (ON_RESUME), dismiss the black overlay cleanly while playing media keeps playing.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isScreenOffAudioMode) {
                        webViewRef?.let { wv ->
                            wv.evaluateJavascript(
                                "document.querySelectorAll('video, audio').forEach(function(m){try{m.pause();}catch(_){}});",
                                null
                            )
                            wv.onPause()
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    ScreenOffMediaService.stop(context)
                    if (isScreenOffAudioMode) {
                        isScreenOffAudioMode = false
                    }
                    webViewRef?.let { wv ->
                        (wv as? BackgroundPlayWebView)?.allowBackgroundPlayback = false
                        wv.onResume()
                        wv.resumeTimers()
                        wv.evaluateJavascript(
                            "window.__fbScreenOffAudioActive=false;if(window.__fbAdFreeSyncHeader){window.__fbAdFreeSyncHeader();}if(window.__fbAdFreeRunScan){window.__fbAdFreeRunScan();}",
                            null
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        val cb = coordinator.activeFileCallback
        coordinator.activeFileCallback = null
        cb?.onReceiveValue(uris.toTypedArray())
    }

    val jsBridge = remember(viewModel) {
        FbAiJavascriptBridge(
            aiAdFilter = viewModel.repository.aiAdFilterInstance,
            onStatsUpdated = { stats ->
                mainHandler.post { viewModel.onLiveWebAdStatsUpdated(stats) }
            },
            onViewerSynced = { uid, name, avatarUrl ->
                mainHandler.post { viewModel.onWebViewerDetected(uid, name, avatarUrl) }
            },
            onThemeColorUpdated = { hex ->
                mainHandler.post { pageThemeHex = hex }
            },
            onContentViewedCallback = { id, type, author, title, url, thumbnailUrl ->
                mainHandler.post { viewModel.recordViewedContent(id, type, author, title, url, thumbnailUrl) }
            },
            onUnreadCountsCallback = { notifCount, msgCount ->
                mainHandler.post {
                    val now = System.currentTimeMillis()
                    if (now < notifGraceUntilMs.longValue) {
                        // Startup / account-switch hydration grace period: record baseline silently, NEVER pop up
                        lastKnownNotifCount.intValue = maxOf(lastKnownNotifCount.intValue, notifCount)
                        lastKnownMsgCount.intValue = maxOf(lastKnownMsgCount.intValue, msgCount)
                        val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                        if (msgCount > 0 && accountId.isNotBlank()) {
                            FacebookNotificationFetcher.checkMessengerCountIncrease(
                                context = context,
                                accountKey = accountId,
                                currentCount = msgCount,
                                allowNotify = false
                            )
                        }
                        return@post
                    }
                    val prevNotif = lastKnownNotifCount.intValue
                    val prevMsg = lastKnownMsgCount.intValue
                    lastKnownNotifCount.intValue = notifCount
                    lastKnownMsgCount.intValue = msgCount

                    if (!viewModel.uxPrefs.value.phoneNotificationsEnabled) return@post

                    if (notifCount > prevNotif && (now - lastNotifFetchMs.longValue) >= 12_000L) {
                        lastNotifFetchMs.longValue = now
                        // Primary: fetch real notifications directly inside Chromium WebView session
                        webViewRef?.evaluateJavascript(
                            "if(window.__fbFetchNotificationsInWebView){window.__fbFetchNotificationsInWebView(true);}",
                            null
                        )
                        val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                        coroutineScope.launch(Dispatchers.IO) {
                            val cookie = runCatching {
                                CookieManager.getInstance().getCookie("https://m.facebook.com")
                            }.getOrNull().orEmpty()
                            val fetched = FacebookNotificationFetcher.fetchLatestNotifications(cookie)
                            val newItems = FacebookNotificationFetcher.filterNewAndMarkSeen(
                                context = context,
                                accountKey = accountId,
                                fetched = fetched,
                                allowNotify = true
                            )
                            newItems.forEach { item ->
                                FacebookNotificationHelper.showRealNotification(context, item)
                            }
                        }
                    }

                    val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                    val msgDelta = FacebookNotificationFetcher.checkMessengerCountIncrease(
                        context = context,
                        accountKey = accountId,
                        currentCount = msgCount,
                        allowNotify = true
                    )
                    if (msgDelta > 0) {
                        // Fetch real sender & message snippet instead of showing a bare count-only notification!
                        webViewRef?.evaluateJavascript(
                            "if(window.__fbFetchMessagesInWebView){window.__fbFetchMessagesInWebView(true);}",
                            null
                        )
                        coroutineScope.launch(Dispatchers.IO) {
                            val cookie = runCatching {
                                CookieManager.getInstance().getCookie("https://m.facebook.com")
                            }.getOrNull().orEmpty()
                            val msgs = FacebookNotificationFetcher.fetchLatestMessages(cookie)
                            val freshMsgs = FacebookNotificationFetcher.filterNewAndMarkSeen(
                                context = context,
                                accountKey = "msg_$accountId",
                                fetched = msgs,
                                allowNotify = true
                            )
                            freshMsgs.forEach { item ->
                                FacebookNotificationHelper.showRealNotification(context, item)
                            }
                        }
                    }
                }
            },
            onWebNotificationCallback = { title, body, url ->
                mainHandler.post {
                    val now = System.currentTimeMillis()
                    if (now < notifGraceUntilMs.longValue || !viewModel.uxPrefs.value.phoneNotificationsEnabled) return@post
                    val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                    val synthetic = RealFacebookNotification(
                        id = "web_notif_${kotlin.math.abs((title + "|" + body).hashCode())}",
                        title = title,
                        body = body,
                        targetUrl = url
                    )
                    coroutineScope.launch(Dispatchers.IO) {
                        val fresh = FacebookNotificationFetcher.filterNewAndMarkSeen(
                            context = context,
                            accountKey = accountId,
                            fetched = listOf(synthetic),
                            allowNotify = true
                        )
                        fresh.forEach { FacebookNotificationHelper.showRealNotification(context, it) }
                    }
                }
            },
            onNotificationsPayloadCallback = { rawHtml, allowNotify ->
                val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                if (accountId.isBlank()) return@FbAiJavascriptBridge
                val effectiveAllow = allowNotify &&
                    System.currentTimeMillis() >= notifGraceUntilMs.longValue &&
                    viewModel.uxPrefs.value.phoneNotificationsEnabled
                coroutineScope.launch(Dispatchers.IO) {
                    val parsed = FacebookNotificationFetcher.parseNotificationsFromHtml(rawHtml)
                    val fresh = FacebookNotificationFetcher.filterNewAndMarkSeen(
                        context = context,
                        accountKey = accountId,
                        fetched = parsed,
                        allowNotify = effectiveAllow
                    )
                    if (effectiveAllow) {
                        fresh.forEach { FacebookNotificationHelper.showRealNotification(context, it) }
                    }
                }
            },
            onMessagesPayloadCallback = { rawHtml, allowNotify ->
                val accountId = (viewModel.sessionState.value as? AuthSession.Authenticated)?.userId.orEmpty()
                if (accountId.isBlank()) return@FbAiJavascriptBridge
                val effectiveAllow = allowNotify &&
                    System.currentTimeMillis() >= notifGraceUntilMs.longValue &&
                    viewModel.uxPrefs.value.phoneNotificationsEnabled
                coroutineScope.launch(Dispatchers.IO) {
                    val parsed = FacebookNotificationFetcher.parseMessagesFromHtml(rawHtml)
                    val fresh = FacebookNotificationFetcher.filterNewAndMarkSeen(
                        context = context,
                        accountKey = "msg_$accountId",
                        fetched = parsed,
                        allowNotify = effectiveAllow
                    )
                    if (effectiveAllow) {
                        fresh.forEach { FacebookNotificationHelper.showRealNotification(context, it) }
                    }
                }
            },
            onTranslateRequestCallback = { nodeId, rawText ->
                if (!viewModel.uxPrefs.value.autoTranslateAllLanguages) return@FbAiJavascriptBridge
                val targetLang = AppLanguageResolver.resolveEffectiveCode(viewModel.uxPrefs.value.appLanguage)
                coroutineScope.launch(Dispatchers.IO) {
                    val translated = FacebookTranslatorHelper.translateToLanguage(rawText, targetLang) ?: return@launch
                    val safeId = JSONObject.quote(nodeId)
                    val safeTr = JSONObject.quote(translated)
                    mainHandler.post {
                        webViewRef?.evaluateJavascript(
                            "if(window.__fbApplyTranslation){window.__fbApplyTranslation($safeId,$safeTr);}",
                            null
                        )
                    }
                }
            },
            onVideoSubtitleTranslateCallback = { seqId, rawText ->
                if (!viewModel.uxPrefs.value.aiVideoSubtitlesEnabled) return@FbAiJavascriptBridge
                val targetLang = AppLanguageResolver.resolveEffectiveCode(viewModel.uxPrefs.value.appLanguage)
                coroutineScope.launch(Dispatchers.IO) {
                    val translated = FacebookTranslatorHelper.translateToLanguage(rawText, targetLang) ?: return@launch
                    val safeId = JSONObject.quote(seqId)
                    val safeTr = JSONObject.quote(translated)
                    mainHandler.post {
                        liveAiSubtitleText = translated
                        liveAiSubtitleUpdatedMs = System.currentTimeMillis()
                        webViewRef?.evaluateJavascript(
                            "if(window.__fbApplyVideoSubtitle){window.__fbApplyVideoSubtitle($safeId,$safeTr);}",
                            null
                        )
                    }
                }
            }
        )
    }

    LaunchedEffect(pendingWebUrl, webViewRef) {
        val target = pendingWebUrl ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        viewModel.consumePendingWebUrl()
        val openingMessenger = target.contains("/messages")
        isMessengerOverride = openingMessenger
        val desiredUa = if (openingMessenger || isDesktopMode) {
            MetaWebAdShieldScript.DESKTOP_COMET_USER_AGENT
        } else {
            MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT
        }
        if (wv.settings.userAgentString != desiredUa) {
            wv.settings.userAgentString = desiredUa
        }
        wv.loadUrl(target)
    }

    val targetHomeUrl = if (isDesktopMode || isMessengerOverride) {
        if (isMessengerOverride) "https://www.facebook.com/messages/" else "https://www.facebook.com/"
    } else {
        "https://m.facebook.com/"
    }

    val switchKey = if (isDirectLoginMode) {
        "direct_login_$switchGeneration"
    } else {
        "auth_${authenticatedSession?.userId.orEmpty()}_$switchGeneration"
    }

    // Silent baseline sync on startup + periodic 45s real-content notification check (0ms Main Thread)
    LaunchedEffect(switchKey, uxPrefs.phoneNotificationsEnabled, isDirectLoginMode) {
        if (isDirectLoginMode || !uxPrefs.phoneNotificationsEnabled) return@LaunchedEffect
        val accountId = authenticatedSession?.userId.orEmpty()
        if (accountId.isBlank()) return@LaunchedEffect

        // Wait 2.5s for WebView cookies to settle, then record existing notifications & messages silently (allowNotify = false)
        kotlinx.coroutines.delay(2_500L)
        webViewRef?.evaluateJavascript(
            "if(window.__fbFetchNotificationsInWebView){window.__fbFetchNotificationsInWebView(false);}if(window.__fbFetchMessagesInWebView){window.__fbFetchMessagesInWebView(false);}",
            null
        )
        withContext(Dispatchers.IO) {
            val cookie = runCatching {
                CookieManager.getInstance().getCookie("https://m.facebook.com")
            }.getOrNull().orEmpty()
            val baseline = FacebookNotificationFetcher.fetchLatestNotifications(cookie)
            FacebookNotificationFetcher.filterNewAndMarkSeen(
                context = context,
                accountKey = accountId,
                fetched = baseline,
                allowNotify = false
            )
            val msgBaseline = FacebookNotificationFetcher.fetchLatestMessages(cookie)
            FacebookNotificationFetcher.filterNewAndMarkSeen(
                context = context,
                accountKey = "msg_$accountId",
                fetched = msgBaseline,
                allowNotify = false
            )
        }

        // Poll every 45s for genuinely new notifications with real text & direct deep-link
        while (true) {
            kotlinx.coroutines.delay(45_000L)
            if (!viewModel.uxPrefs.value.phoneNotificationsEnabled) break
            lastNotifFetchMs.longValue = System.currentTimeMillis()
            webViewRef?.evaluateJavascript(
                "if(window.__fbFetchNotificationsInWebView){window.__fbFetchNotificationsInWebView(true);}",
                null
            )
            withContext(Dispatchers.IO) {
                val cookie = runCatching {
                    CookieManager.getInstance().getCookie("https://m.facebook.com")
                }.getOrNull().orEmpty()
                val fetched = FacebookNotificationFetcher.fetchLatestNotifications(cookie)
                val newItems = FacebookNotificationFetcher.filterNewAndMarkSeen(
                    context = context,
                    accountKey = accountId,
                    fetched = fetched,
                    allowNotify = true
                )
                newItems.forEach { item ->
                    FacebookNotificationHelper.showRealNotification(context, item)
                }
            }
        }
    }

    // Apply User-Agent & zoom policy when toggling Mobile Touch <-> Desktop / Messenger
    LaunchedEffect(webViewRef, isDesktopMode, isMessengerOverride) {
        val wv = webViewRef ?: return@LaunchedEffect
        val useDesktop = isDesktopMode || isMessengerOverride
        val desiredUa = if (useDesktop) {
            MetaWebAdShieldScript.DESKTOP_COMET_USER_AGENT
        } else {
            MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT
        }
        wv.settings.builtInZoomControls = useDesktop
        wv.settings.setSupportZoom(useDesktop)
        wv.settings.loadWithOverviewMode = useDesktop
        wv.settings.textZoom = uxPrefs.textZoomPercent.coerceIn(90, 120)
        if (wv.settings.userAgentString != desiredUa) {
            wv.settings.userAgentString = desiredUa
            if (coordinator.lastAppliedSwitchKey == switchKey && !coordinator.isSwappingCookies.get()) {
                wv.loadUrl(targetHomeUrl)
            }
        }
    }

    // Re-inject updated UX, Ad-Shield & Facebook Plus preferences immediately whenever user toggles a switch
    LaunchedEffect(
        webViewRef,
        uxPrefs.stickyFacebookNavbar,
        uxPrefs.hideSuggestedPosts,
        uxPrefs.hidePeopleYouMayKnow,
        uxPrefs.hideFeedReelsTray,
        uxPrefs.stealthStoryMode,
        uxPrefs.blockMessengerSeenTyping,
        uxPrefs.confirmBeforeLikeOrAddFriend,
        uxPrefs.disableFeedVideoAutoplay,
        uxPrefs.hideStoriesTray,
        uxPrefs.autoTranslateAllLanguages,
        uxPrefs.aiVideoSubtitlesEnabled,
        uxPrefs.appLanguage,
        uxPrefs.textZoomPercent
    ) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.settings.textZoom = uxPrefs.textZoomPercent.coerceIn(90, 120)
        if (!coordinator.isSwappingCookies.get() && wv.url != null) {
            wv.evaluateJavascript(MetaWebAdShieldScript.buildInjectionScript(uxPrefs), null)
        }
    }

    // Swap or preserve CookieManager vault state cleanly (fast-path keeps wd/dpr cookies intact on cold start!)
    LaunchedEffect(webViewRef, switchKey) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (coordinator.lastAppliedSwitchKey == switchKey) return@LaunchedEffect
        coordinator.lastAppliedSwitchKey = switchKey
        coordinator.isSwappingCookies.set(true)
        isFirstPaintReady = false
        notifGraceUntilMs.longValue = System.currentTimeMillis() + 5500L
        lastKnownNotifCount.intValue = 0
        lastKnownMsgCount.intValue = 0
        wv.stopLoading()

        if (isDirectLoginMode || authenticatedSession == null) {
            WebCookieVaultManager.clearWebViewCookies {
                coordinator.isSwappingCookies.set(false)
                wv.loadUrl("https://m.facebook.com/")
            }
        } else {
            WebCookieVaultManager.ensureAccountCookiesInWebView(authenticatedSession) {
                coordinator.isSwappingCookies.set(false)
                wv.loadUrl(targetHomeUrl)
            }
        }
    }

    // Native-like Smart Back Handler:
    // 1. Close Tools Menu / Fullscreen Video
    // 2. Dismiss Facebook in-page dialogs/menus OR scroll Feed back to top
    // 3. Navigate WebView history back, or double-press Back to exit cleanly
    BackHandler(enabled = true) {
        when {
            isScreenOffAudioMode -> {
                isScreenOffAudioMode = false
            }
            isToolsMenuExpanded -> {
                isToolsMenuExpanded = false
            }
            fullscreenCustomView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenCustomView = null
                fullscreenCallback = null
            }
            isDirectLoginMode -> {
                if (webViewRef?.canGoBack() == true) {
                    webViewRef?.goBack()
                } else {
                    viewModel.closeDirectFacebookWebLogin()
                }
            }
            else -> {
                val wv = webViewRef
                if (wv == null) {
                    (context as? Activity)?.finish()
                } else {
                    wv.evaluateJavascript("window.__fbSmartBackHandler ? window.__fbSmartBackHandler() : 'Unhandled';") { rawResult ->
                        val res = rawResult?.trim()?.removeSurrounding("\"").orEmpty()
                        when (res) {
                            "dialog", "scrolled_top" -> Unit
                            else -> {
                                when {
                                    wv.canGoBack() -> wv.goBack()
                                    isMessengerOverride -> {
                                        isMessengerOverride = false
                                        wv.loadUrl(if (isDesktopMode) "https://www.facebook.com/" else "https://m.facebook.com/")
                                    }
                                    else -> {
                                        val now = System.currentTimeMillis()
                                        if (now - lastBackToExitTimestampMs < 1800L) {
                                            (context as? Activity)?.finish()
                                        } else {
                                            lastBackToExitTimestampMs = now
                                            Toast.makeText(context, "Nhấn Back lần nữa để thoát", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ScreenOffMediaService.stop(context)
            mainHandler.removeCallbacksAndMessages(null)
            coordinator.activeFileCallback?.onReceiveValue(null)
            coordinator.activeFileCallback = null
            if (!transparentVideoPoster.isRecycled) {
                transparentVideoPoster.recycle()
            }
        }
    }

    val containerBg = remember(pageThemeHex) {
        runCatching { Color(android.graphics.Color.parseColor(pageThemeHex)) }.getOrDefault(FbColors.Surface)
    }

    Box(modifier = modifier.fillMaxSize().background(containerBg)) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("facebook_hybrid_webview"),
            factory = { ctx ->
                BackgroundPlayWebView(ctx).apply {
                    allowBackgroundPlayback = isScreenOffAudioMode
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        @Suppress("DEPRECATION")
                        databaseEnabled = true
                        loadsImagesAutomatically = true
                        mediaPlaybackRequiresUserGesture = false
                        useWideViewPort = true
                        loadWithOverviewMode = isDesktopMode
                        textZoom = uxPrefs.textZoomPercent.coerceIn(90, 120)
                        builtInZoomControls = isDesktopMode
                        displayZoomControls = false
                        setSupportZoom(isDesktopMode)
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        allowFileAccess = false
                        allowContentAccess = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = WebSettings.LOAD_DEFAULT
                        offscreenPreRaster = true
                        userAgentString = if (isDesktopMode) {
                            MetaWebAdShieldScript.DESKTOP_COMET_USER_AGENT
                        } else {
                            MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT
                        }
                    }

                    addJavascriptInterface(jsBridge, FbAiJavascriptBridge.JS_BRIDGE_NAME)

                    setDownloadListener(DownloadListener { url, userAgent, _, mimeType, _ ->
                        if (!url.isNullOrBlank()) {
                            enqueueSystemMediaDownload(
                                context = ctx,
                                url = url,
                                userAgent = userAgent,
                                isVideo = mimeType?.contains("video", ignoreCase = true) == true || url.contains(".mp4", ignoreCase = true)
                            )
                        }
                    })

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            val uri = request.url ?: return false
                            val urlStr = uri.toString()
                            val lowerUrl = urlStr.lowercase()

                            if (lowerUrl.startsWith("fb-messenger://") ||
                                lowerUrl.contains("com.facebook.orca") ||
                                (uri.host?.contains("m.facebook.com") == true && uri.path?.startsWith("/messages") == true)
                            ) {
                                isMessengerOverride = true
                                return true
                            }

                            return when (val decision = MetaLinkPolicy.classifyNavigation(uri)) {
                                is NavigationDecision.LoadInApp -> {
                                    if (decision.uri != uri) {
                                        view.loadUrl(decision.uri.toString())
                                        true
                                    } else {
                                        false
                                    }
                                }
                                is NavigationDecision.OpenExternal -> {
                                    viewModel.handleExternalLink(decision.uri.toString())
                                    true
                                }
                                NavigationDecision.BlockHijack -> true
                            }
                        }

                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            val reqUrl = request.url?.toString() ?: return null
                            if (viewModel.uxPrefs.value.blockMessengerSeenTyping &&
                                (reqUrl.contains("/ajax/mercury/change_read_status", ignoreCase = true) ||
                                    reqUrl.contains("/ajax/messaging/typ.php", ignoreCase = true))
                            ) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    204,
                                    "No Content",
                                    BLOCKED_CORS_HEADERS,
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            if (reqUrl.startsWith("https://video", ignoreCase = true) ||
                                (reqUrl.contains(".fbcdn.net/", ignoreCase = true) && reqUrl.contains(".mp4", ignoreCase = true))
                            ) {
                                mediaResolver.recordObservedNetworkUrl(reqUrl)
                                return null
                            }
                            if (reqUrl.startsWith("https://scontent", ignoreCase = true) ||
                                reqUrl.startsWith("https://static.xx.fbcdn.net/rsrc.php", ignoreCase = true) ||
                                reqUrl.contains("/api/graphql", ignoreCase = true) ||
                                reqUrl.contains("/ajax/navigation", ignoreCase = true) ||
                                reqUrl.contains("/ajax/bootloader", ignoreCase = true)
                            ) {
                                return null
                            }
                            val eval = MetaRequestPolicy.evaluate(reqUrl)
                            if (eval is FilterDecision.Block) {
                                jsBridge.recordInterceptedAdUrl(eval.reason)
                                return WebResourceResponse(
                                    "text/plain",
                                    "UTF-8",
                                    204,
                                    "No Content",
                                    BLOCKED_CORS_HEADERS,
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            if (!coordinator.isSwappingCookies.get()) {
                                view.evaluateJavascript(
                                    MetaWebAdShieldScript.buildInjectionScript(viewModel.uxPrefs.value),
                                    null
                                )
                            }
                        }

                        override fun onPageCommitVisible(view: WebView, url: String?) {
                            super.onPageCommitVisible(view, url)
                            mainHandler.postDelayed({ isFirstPaintReady = true }, 420L)
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            if (!coordinator.isSwappingCookies.get()) {
                                syncCookiesDebounced(forceNow = isDirectLoginMode)
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            super.onPageFinished(view, url)
                            isFirstPaintReady = true
                            if (!coordinator.isSwappingCookies.get()) {
                                view.evaluateJavascript(
                                    MetaWebAdShieldScript.buildInjectionScript(viewModel.uxPrefs.value),
                                    null
                                )
                                syncCookiesDebounced(forceNow = isDirectLoginMode)
                            }
                        }

                        private fun syncCookiesDebounced(forceNow: Boolean) {
                            if (coordinator.isSwappingCookies.get()) return
                            val now = System.currentTimeMillis()
                            val prev = coordinator.lastCookieVaultSyncMs.get()
                            if (!forceNow && now - prev < 25_000L) return
                            if (!coordinator.lastCookieVaultSyncMs.compareAndSet(prev, now)) return

                            coroutineScope.launch(Dispatchers.IO) {
                                val snap = WebCookieVaultManager.snapshotAuthenticatedCookiesFromWebView()
                                if (WebCookieVaultManager.hasAuthenticatedMetaCookies(snap)) {
                                    runCatching { CookieManager.getInstance().flush() }
                                    mainHandler.post {
                                        viewModel.onWebCookiesCaptured(snap)
                                    }
                                }
                            }
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun getDefaultVideoPoster(): Bitmap = transparentVideoPoster

                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress
                            if (newProgress >= 65) {
                                isFirstPaintReady = true
                            }
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            coordinator.activeFileCallback?.onReceiveValue(null)
                            coordinator.activeFileCallback = filePathCallback
                            return try {
                                filePickerLauncher.launch(arrayOf("image/*", "video/*"))
                                true
                            } catch (_: Exception) {
                                coordinator.activeFileCallback = null
                                filePathCallback?.onReceiveValue(null)
                                false
                            }
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            fullscreenCustomView = view
                            fullscreenCallback = callback
                        }

                        override fun onHideCustomView() {
                            fullscreenCallback?.onCustomViewHidden()
                            fullscreenCustomView = null
                            fullscreenCallback = null
                        }

                        override fun onJsConfirm(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: android.webkit.JsResult?
                        ): Boolean {
                            val hostActivity = ctx as? Activity ?: return super.onJsConfirm(view, url, message, result)
                            if (hostActivity.isFinishing) {
                                result?.cancel()
                                return true
                            }
                            androidx.appcompat.app.AlertDialog.Builder(hostActivity)
                                .setTitle("Xác nhận thao tác")
                                .setMessage(message.orEmpty())
                                .setPositiveButton("Xác nhận") { _, _ -> result?.confirm() }
                                .setNegativeButton("Hủy") { _, _ -> result?.cancel() }
                                .setOnCancelListener { result?.cancel() }
                                .show()
                            return true
                        }
                    }

                    webViewRef = this
                }
            },
            update = { wv ->
                webViewRef = wv
            }
        )

        // Cold-Start Clean Veil: hides raw unstyled initial frame until first styled paint commits!
        if (!isFirstPaintReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(uiPalette.surface),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_brand_logo),
                        contentDescription = "FB AdFree Logo",
                        modifier = Modifier.size(72.dp)
                    )
                    Text(
                        text = "facebook",
                        color = FbColors.Blue,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp
                    )
                }
            }
        }

        // Subtle 2dp top loading progress line
        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = FbColors.Blue,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.TopCenter)
            )
        }

        // Minimal Back pill only when adding a new account via Direct Login
        if (isDirectLoginMode) {
            Surface(
                color = Color(0xD918191A),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 12.dp)
                    .clickable(onClick = viewModel::closeDirectFacebookWebLogin)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Quay lại", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Live AI Subtitle Pill (placed outside OCR 22%..78% crop zone so it never self-reads!)
        val activeAiSub = liveAiSubtitleText
        if (uxPrefs.aiVideoSubtitlesEnabled && !activeAiSub.isNullOrBlank() &&
            fullscreenCustomView == null && !isScreenOffAudioMode && !isToolsMenuExpanded
        ) {
            Surface(
                color = Color(0xDE0B0E14),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.18f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                    .testTag("live_ai_subtitle_pill")
            ) {
                Text(
                    text = activeAiSub,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Ultra-slim translucent Edge Handle (draggable & persisted, zero overlap with Reels buttons!)
        if (fullscreenCustomView == null && !isToolsMenuExpanded) {
            FloatingToolsMenuButton(
                blockedCount = adShieldStats.blockedCount,
                verticalOffsetPx = menuVerticalOffsetPx,
                onVerticalDrag = { delta ->
                    menuVerticalOffsetPx = (menuVerticalOffsetPx + delta).coerceIn(-500f, 700f)
                },
                onDragStopped = {
                    viewModel.setMenuVerticalOffsetPx(menuVerticalOffsetPx)
                },
                onClick = { isToolsMenuExpanded = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(y = (-24).dp)
            )
        }

        // Expanded Quick Tools & UX Menu Overlay
        if (fullscreenCustomView == null && isToolsMenuExpanded) {
            QuickToolsExpandedOverlay(
                viewer = viewer,
                adShieldStats = adShieldStats,
                viewedHistoryCount = viewedHistory.size,
                isMessengerOverride = isMessengerOverride,
                palette = uiPalette,
                strings = strings,
                onDismiss = { isToolsMenuExpanded = false },
                onScrollToTop = {
                    isToolsMenuExpanded = false
                    webViewRef?.evaluateJavascript(
                        "(function(){if(window.__fbRevealHeaderNow)window.__fbRevealHeaderNow();window.scrollTo({top:0,behavior:'smooth'});var s=document.querySelector('div[data-type=\"vscroller\"]');if(s)s.scrollTo({top:0,behavior:'smooth'});})();",
                        null
                    )
                },
                onGoHome = {
                    isToolsMenuExpanded = false
                    isMessengerOverride = false
                    webViewRef?.loadUrl(if (isDesktopMode) "https://www.facebook.com/" else "https://m.facebook.com/")
                },
                onRefresh = {
                    isToolsMenuExpanded = false
                    webViewRef?.reload()
                },
                onDownloadVisibleMedia = {
                    isToolsMenuExpanded = false
                    val wv = webViewRef
                    if (wv != null) {
                        val activeUa = wv.settings.userAgentString
                        val currentWebUrl = wv.url.orEmpty()
                        wv.evaluateJavascript("window.__fbExtractActiveMediaUrl ? window.__fbExtractActiveMediaUrl() : '';") { rawJson ->
                            val unquoted = rawJson?.trim()?.removeSurrounding("\"")
                                ?.replace("\\\"", "\"")
                                ?.replace("\\\\", "\\")
                                .orEmpty()
                            if (!unquoted.startsWith("{")) {
                                // Last-resort check: if user is on a /reel/ URL or a video stream was just buffered, resolve it!
                                val fallbackStream = mediaResolver.bestObservedStreamUrl()
                                if (currentWebUrl.contains("/reel/") || currentWebUrl.contains("/watch") || fallbackStream != null) {
                                    Toast.makeText(context, "Đang lấy link tải video...", Toast.LENGTH_SHORT).show()
                                    val cookieStr = runCatching { CookieManager.getInstance().getCookie("https://www.facebook.com") }.getOrNull()
                                    coroutineScope.launch {
                                        val resolved = mediaResolver.resolvePlayableVideoUrl(
                                            videoId = "",
                                            permalink = currentWebUrl,
                                            cookieHeader = cookieStr,
                                            fallbackMp4 = fallbackStream
                                        )
                                        if (!resolved.isNullOrBlank()) {
                                            enqueueSystemMediaDownload(
                                                context = context,
                                                url = resolved,
                                                userAgent = activeUa,
                                                isVideo = true
                                            )
                                        } else {
                                            Toast.makeText(context, "Chưa tìm thấy video hoặc ảnh đang mở trên màn hình", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    Toast.makeText(context, "Hãy mở rõ ảnh hoặc phát video/Reels trước khi bấm tải", Toast.LENGTH_SHORT).show()
                                }
                                return@evaluateJavascript
                            }

                            val obj = runCatching { JSONObject(unquoted) }.getOrNull()
                            val mediaType = obj?.optString("type").orEmpty()
                            val directUrl = obj?.optString("url").orEmpty()

                            when {
                                (mediaType == "video" || mediaType == "image") && directUrl.startsWith("http") -> {
                                    enqueueSystemMediaDownload(
                                        context = context,
                                        url = directUrl,
                                        userAgent = activeUa,
                                        isVideo = mediaType == "video" || directUrl.contains(".mp4", ignoreCase = true)
                                    )
                                }
                                mediaType == "video_resolve" -> {
                                    val vid = obj?.optString("videoId").orEmpty()
                                    val permalink = obj?.optString("permalink").orEmpty().ifBlank { currentWebUrl }
                                    val fallbackMp4 = obj?.optString("fallbackMp4").orEmpty()
                                    Toast.makeText(context, "Đang lấy link video chất lượng cao...", Toast.LENGTH_SHORT).show()
                                    val cookieStr = runCatching {
                                        CookieManager.getInstance().getCookie("https://www.facebook.com")
                                            ?: CookieManager.getInstance().getCookie("https://m.facebook.com")
                                    }.getOrNull()
                                    coroutineScope.launch {
                                        val resolvedUrl = mediaResolver.resolvePlayableVideoUrl(
                                            videoId = vid,
                                            permalink = permalink,
                                            cookieHeader = cookieStr,
                                            fallbackMp4 = fallbackMp4
                                        )
                                        if (!resolvedUrl.isNullOrBlank()) {
                                            enqueueSystemMediaDownload(
                                                context = context,
                                                url = resolvedUrl,
                                                userAgent = activeUa,
                                                isVideo = true
                                            )
                                        } else {
                                            Toast.makeText(context, "Không lấy được luồng MP4 trực tiếp của video này", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                else -> {
                                    Toast.makeText(context, "Chưa tìm thấy ảnh hoặc video đang mở trên màn hình", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                },
                onToggleMessenger = {
                    isToolsMenuExpanded = false
                    isMessengerOverride = !isMessengerOverride
                },
                onOpenAccountSwitcher = {
                    isToolsMenuExpanded = false
                    viewModel.openAccountSwitcher()
                },
                onOpenAiShield = {
                    isToolsMenuExpanded = false
                    showAiShieldDialog = true
                },
                onOpenAbout = {
                    isToolsMenuExpanded = false
                    showAboutDialog = true
                },
                onOpenViewedHistory = {
                    isToolsMenuExpanded = false
                    showViewedHistoryDialog = true
                },
                onCheckForUpdate = {
                    isToolsMenuExpanded = false
                    if (isCheckingUpdate) return@QuickToolsExpandedOverlay
                    isCheckingUpdate = true
                    Toast.makeText(context, strings.checkingUpdateToast, Toast.LENGTH_SHORT).show()
                    coroutineScope.launch {
                        val found = GitHubAppUpdater.checkForUpdate(
                            context = context,
                            currentVersion = BuildConfig.VERSION_NAME,
                            forceCheck = true
                        )
                        isCheckingUpdate = false
                        if (found != null) {
                            availableUpdate = found
                        } else {
                            Toast.makeText(
                                context,
                                strings.latestVersionToast(BuildConfig.VERSION_NAME),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onActivateScreenOffAudio = {
                    isToolsMenuExpanded = false
                    isScreenOffAudioMode = true
                    ScreenOffMediaService.start(context)
                    (webViewRef as? BackgroundPlayWebView)?.allowBackgroundPlayback = true
                    webViewRef?.evaluateJavascript("window.__fbScreenOffAudioActive = true;", null)
                }
            )
        }

        // Fullscreen Video Overlay
        val customVideoView = fullscreenCustomView
        if (customVideoView != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    if (customVideoView.parent !== container) {
                        (customVideoView.parent as? ViewGroup)?.removeView(customVideoView)
                        container.removeAllViews()
                        container.addView(
                            customVideoView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }

        if (showAccountSwitcher) {
            AccountSwitcherDialog(
                savedAccounts = savedAccounts,
                activeAccountKey = SavedAccount.keyForSession(session),
                onSelectAccount = viewModel::switchToAccount,
                onRemoveAccount = viewModel::removeSavedAccount,
                onAddAccount = {
                    viewModel.closeAccountSwitcher()
                    viewModel.openDirectFacebookWebLogin()
                },
                onAddAccountByCookie = viewModel::startAddAccount,
                onLogoutCurrent = viewModel::logout,
                onDismiss = viewModel::closeAccountSwitcher,
                isDark = isDarkUi,
                amoled = false
            )
        }

        if (showAiShieldDialog) {
            AiShieldAndSettingsDialog(
                stats = adShieldStats,
                uxPrefs = uxPrefs,
                palette = uiPalette,
                strings = strings,
                onSelectLanguage = viewModel::setAppLanguage,
                onToggleStickyNavbar = viewModel::setStickyFacebookNavbar,
                onToggleHideSuggested = viewModel::setHideSuggestedPosts,
                onToggleHidePymk = viewModel::setHidePeopleYouMayKnow,
                onToggleHideFeedReels = viewModel::setHideFeedReelsTray,
                onToggleDesktopMode = { enabled ->
                    isMessengerOverride = false
                    viewModel.setDesktopWebMode(enabled)
                },
                onToggleStealthStory = viewModel::setStealthStoryMode,
                onToggleBlockMsgSeen = viewModel::setBlockMessengerSeenTyping,
                onToggleConfirmTap = viewModel::setConfirmBeforeLikeOrAddFriend,
                onToggleDisableAutoplay = viewModel::setDisableFeedVideoAutoplay,
                onToggleHideStories = viewModel::setHideStoriesTray,
                onToggleAutoTranslate = viewModel::setAutoTranslateAllLanguages,
                onToggleAiVideoSubtitles = viewModel::setAiVideoSubtitlesEnabled,
                onSelectTextZoom = viewModel::setTextZoomPercent,
                onTogglePhoneNotifications = { enabled ->
                    viewModel.setPhoneNotificationsEnabled(enabled)
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !FacebookNotificationHelper.hasNotificationPermission(context)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onSendTestNotification = {
                    val sent = FacebookNotificationHelper.showTestNotification(context)
                    if (sent) {
                        Toast.makeText(context, "Đã gửi thông báo thử lên thanh trạng thái!", Toast.LENGTH_SHORT).show()
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        Toast.makeText(context, "Vui lòng chọn Cho phép quyền Thông báo", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Đang mở Cài đặt thông báo để bạn bật lại cho FB AdFree", Toast.LENGTH_SHORT).show()
                        FacebookNotificationHelper.openAppNotificationSettings(context)
                    }
                },
                onDismiss = { showAiShieldDialog = false }
            )
        }

        if (showAboutDialog) {
            AboutAndDisclaimerDialog(
                palette = uiPalette,
                strings = strings,
                onDismiss = { showAboutDialog = false }
            )
        }

        if (showViewedHistoryDialog) {
            ViewedHistoryDialog(
                items = viewedHistory,
                palette = uiPalette,
                onOpenUrl = { url ->
                    showViewedHistoryDialog = false
                    isMessengerOverride = false
                    webViewRef?.loadUrl(url)
                },
                onRemoveItem = viewModel::removeViewedHistoryItem,
                onClearAll = viewModel::clearViewedHistory,
                onDismiss = { showViewedHistoryDialog = false }
            )
        }

        val pendingUpdate = availableUpdate
        if (pendingUpdate != null) {
            AppUpdateDialog(
                update = pendingUpdate,
                currentVersion = BuildConfig.VERSION_NAME,
                isDownloading = isDownloadingUpdate,
                downloadProgress = downloadUpdateProgress,
                palette = uiPalette,
                strings = strings,
                onStartUpdate = {
                    if (isDownloadingUpdate) return@AppUpdateDialog
                    isDownloadingUpdate = true
                    downloadUpdateProgress = 0
                    coroutineScope.launch {
                        val apkFile = GitHubAppUpdater.downloadApkToCache(
                            context = context,
                            update = pendingUpdate,
                            onProgress = { pct ->
                                mainHandler.post { downloadUpdateProgress = pct }
                            }
                        )
                        isDownloadingUpdate = false
                        if (apkFile != null) {
                            val launched = GitHubAppUpdater.installApk(context, apkFile)
                            if (launched) {
                                availableUpdate = null
                            }
                        } else {
                            Toast.makeText(
                                context,
                                strings.updateFailedToast,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onDismiss = {
                    if (!isDownloadingUpdate) {
                        availableUpdate = null
                    }
                }
            )
        }

        if (isScreenOffAudioMode) {
            ScreenOffAudioOverlay(
                hintText = strings.screenOffHint,
                onExit = {
                    isScreenOffAudioMode = false
                    ScreenOffMediaService.stop(context)
                }
            )
        }
    }
}

private val BLOCKED_CORS_HEADERS = mapOf(
    "Access-Control-Allow-Origin" to "https://m.facebook.com",
    "Access-Control-Allow-Credentials" to "true",
    "Cache-Control" to "max-age=3600"
)

private fun enqueueSystemMediaDownload(
    context: Context,
    url: String,
    userAgent: String?,
    isVideo: Boolean
) {
    try {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            Toast.makeText(context, "Không thể truy cập trình tải xuống hệ thống", Toast.LENGTH_SHORT).show()
            return
        }
        val ext = if (isVideo) "mp4" else "jpg"
        val mime = if (isVideo) "video/mp4" else "image/jpeg"
        val fileName = "Facebook_${System.currentTimeMillis()}.$ext"

        fun buildRequest(usePublicDownloads: Boolean): DownloadManager.Request {
            return DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Đang tải từ Facebook Ad-Free")
                setMimeType(mime)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                addRequestHeader("Referer", "https://m.facebook.com/")
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = runCatching {
                    CookieManager.getInstance().getCookie(url)
                        ?: CookieManager.getInstance().getCookie("https://m.facebook.com")
                }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (usePublicDownloads) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                } else {
                    setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                }
            }
        }

        try {
            dm.enqueue(buildRequest(usePublicDownloads = true))
        } catch (_: Exception) {
            dm.enqueue(buildRequest(usePublicDownloads = false))
        }
        Toast.makeText(context, "Đang tải $fileName vào thư mục Tải xuống!", Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, "Không thể tải tệp này trực tiếp", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun FloatingToolsMenuButton(
    blockedCount: Int,
    verticalOffsetPx: Float,
    onVerticalDrag: (Float) -> Unit,
    onDragStopped: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabShape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
    Box(
        modifier = modifier
            .offset { IntOffset(0, verticalOffsetPx.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = onDragStopped,
                    onDragCancel = onDragStopped
                ) { change, dragAmount ->
                    change.consume()
                    onVerticalDrag(dragAmount)
                }
            }
            .alpha(0.68f)
            .testTag("hybrid_floating_menu_btn")
    ) {
        Surface(
            color = Color(0xCC18191A),
            shape = tabShape,
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .width(26.dp)
                .height(46.dp)
                .shadow(3.dp, tabShape)
                .clip(tabShape)
                .clickable(onClick = onClick)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Mở menu công cụ",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                if (blockedCount > 0) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(FbColors.OnlineGreen)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickToolsExpandedOverlay(
    viewer: UserProfile,
    adShieldStats: AdShieldStats,
    viewedHistoryCount: Int,
    isMessengerOverride: Boolean,
    palette: HybridUiPalette,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onScrollToTop: () -> Unit,
    onGoHome: () -> Unit,
    onRefresh: () -> Unit,
    onDownloadVisibleMedia: () -> Unit,
    onToggleMessenger: () -> Unit,
    onOpenAccountSwitcher: () -> Unit,
    onOpenAiShield: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenViewedHistory: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onActivateScreenOffAudio: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.40f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Surface(
            color = palette.surface,
            contentColor = palette.textPrimary,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            border = BorderStroke(0.5.dp, palette.divider),
            shadowElevation = 16.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("hybrid_tools_expanded_panel")
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = FbSpacing.Md, vertical = 10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                // Native Facebook-app style bottom sheet drag handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(FbColors.TextMuted.copy(alpha = 0.45f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenAccountSwitcher)
                    ) {
                        Surface(
                            color = Color(viewer.avatarColorHex),
                            shape = CircleShape,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = viewer.avatarInitials,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Column {
                            Text(
                                text = viewer.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = strings.blockedCountFormat(adShieldStats.blockedCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = FbColors.OnlineGreen
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Thu gọn menu",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = palette.divider)

                QuickToolMenuItem(
                    icon = Icons.Filled.SwapHoriz,
                    iconTint = FbColors.Blue,
                    title = strings.switchAccountTitle,
                    subtitle = strings.switchAccountSubtitle,
                    onClick = onOpenAccountSwitcher
                )

                QuickToolMenuItem(
                    icon = Icons.Filled.Download,
                    iconTint = FbColors.OnlineGreen,
                    title = strings.downloadMediaTitle,
                    subtitle = strings.downloadMediaSubtitle,
                    onClick = onDownloadVisibleMedia
                )

                QuickToolMenuItem(
                    icon = Icons.Filled.Bedtime,
                    iconTint = Color(0xFF9B59B6),
                    title = strings.screenOffTitle,
                    subtitle = strings.screenOffSubtitle,
                    onClick = onActivateScreenOffAudio
                )

                QuickToolMenuItem(
                    icon = Icons.Filled.History,
                    iconTint = FbColors.Blue,
                    title = strings.viewedHistoryTitle,
                    subtitle = if (viewedHistoryCount > 0) {
                        strings.viewedHistorySubtitleCount(viewedHistoryCount)
                    } else {
                        strings.viewedHistorySubtitleEmpty
                    },
                    onClick = onOpenViewedHistory
                )

                QuickToolMenuItem(
                    icon = Icons.Filled.ChatBubbleOutline,
                    iconTint = FbColors.Blue,
                    title = if (isMessengerOverride) strings.messengerBackTitle else strings.messengerOpenTitle,
                    subtitle = if (isMessengerOverride) strings.messengerBackSubtitle else strings.messengerOpenSubtitle,
                    onClick = onToggleMessenger
                )

                QuickToolMenuItem(
                    icon = Icons.Outlined.Shield,
                    iconTint = FbColors.OnlineGreen,
                    title = strings.settingsTitle,
                    subtitle = strings.settingsSubtitle,
                    onClick = onOpenAiShield
                )

                QuickToolMenuItem(
                    icon = Icons.Filled.SystemUpdate,
                    iconTint = FbColors.Blue,
                    title = strings.checkUpdateTitle,
                    subtitle = strings.checkUpdateSubtitle(BuildConfig.VERSION_NAME),
                    onClick = onCheckForUpdate
                )

                QuickToolMenuItem(
                    icon = Icons.Outlined.Info,
                    iconTint = palette.textSecondary,
                    title = strings.aboutTitle,
                    subtitle = strings.aboutSubtitle,
                    onClick = onOpenAbout
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onGoHome,
                        border = BorderStroke(1.dp, palette.divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.homeBtn, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onScrollToTop,
                        border = BorderStroke(1.dp, palette.divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(strings.scrollTopBtn, fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = onRefresh,
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.refreshBtn, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun QuickToolMenuItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = iconTint.copy(alpha = 0.12f),
            shape = CircleShape,
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.alpha(0.72f)
            )
        }
    }
}

@Composable
private fun AiShieldAndSettingsDialog(
    stats: AdShieldStats,
    uxPrefs: UserUxPreferences,
    palette: HybridUiPalette,
    strings: AppStrings,
    onSelectLanguage: (String) -> Unit,
    onToggleStickyNavbar: (Boolean) -> Unit,
    onToggleHideSuggested: (Boolean) -> Unit,
    onToggleHidePymk: (Boolean) -> Unit,
    onToggleHideFeedReels: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleStealthStory: (Boolean) -> Unit,
    onToggleBlockMsgSeen: (Boolean) -> Unit,
    onToggleConfirmTap: (Boolean) -> Unit,
    onToggleDisableAutoplay: (Boolean) -> Unit,
    onToggleHideStories: (Boolean) -> Unit,
    onToggleAutoTranslate: (Boolean) -> Unit,
    onToggleAiVideoSubtitles: (Boolean) -> Unit,
    onSelectTextZoom: (Int) -> Unit,
    onTogglePhoneNotifications: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.surface,
            contentColor = palette.textPrimary,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = FbColors.OnlineGreen
                        )
                        Text(
                            text = strings.aiShieldDialogTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = palette.textSecondary)
                    }
                }

                Surface(
                    color = palette.canvas,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(FbSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Đã chặn ${stats.blockedCount} quảng cáo & trình theo dõi",
                            fontWeight = FontWeight.SemiBold,
                            color = FbColors.OnlineGreen
                        )
                        Text(
                            text = "Tự động xóa bài tài trợ trên Bảng tin & tự lướt qua quảng cáo Reels",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                UxSettingToggleRow(
                    title = "Ghim cố định thanh công cụ Facebook",
                    subtitle = "Giữ yên thanh công cụ gốc của Facebook ở đỉnh màn hình khi cuộn",
                    checked = uxPrefs.stickyFacebookNavbar,
                    onCheckedChange = onToggleStickyNavbar
                )

                UxSettingToggleRow(
                    title = "Ẩn bài \"Gợi ý cho bạn\"",
                    subtitle = "Giữ Bảng tin sạch chỉ hiện bạn bè & nhóm đã tham gia",
                    checked = uxPrefs.hideSuggestedPosts,
                    onCheckedChange = onToggleHideSuggested
                )

                UxSettingToggleRow(
                    title = "Ẩn \"Những người bạn có thể biết\"",
                    subtitle = "Ẩn khay gợi ý kết bạn chèn ngang giữa Bảng tin",
                    checked = uxPrefs.hidePeopleYouMayKnow,
                    onCheckedChange = onToggleHidePymk
                )

                UxSettingToggleRow(
                    title = "Ẩn khay Reels ngắn trên Bảng tin",
                    subtitle = "Chỉ xem Reels khi bấm vào tab Reels chuyên biệt",
                    checked = uxPrefs.hideFeedReelsTray,
                    onCheckedChange = onToggleHideFeedReels
                )

                UxSettingToggleRow(
                    title = "Dịch tự động toàn bộ ngôn ngữ",
                    subtitle = "Tự động dịch bài viết & bình luận ngoại ngữ sang ngôn ngữ đang chọn",
                    checked = uxPrefs.autoTranslateAllLanguages,
                    onCheckedChange = onToggleAutoTranslate
                )

                UxSettingToggleRow(
                    title = "AI Phụ đề cho Video & Reels ngoại ngữ",
                    subtitle = "Tự động nhận diện phụ đề video tiếng nước ngoài và dịch trực tiếp lên màn hình",
                    checked = uxPrefs.aiVideoSubtitlesEnabled,
                    onCheckedChange = onToggleAiVideoSubtitles
                )

                UxSettingToggleRow(
                    title = "Ẩn khay Tin (Stories) trên Bảng tin",
                    subtitle = "Ẩn hàng Tin ở đầu Bảng tin để vào thẳng bài viết",
                    checked = uxPrefs.hideStoriesTray,
                    onCheckedChange = onToggleHideStories
                )

                UxSettingToggleRow(
                    title = "Tắt tự động phát Video trên Bảng tin",
                    subtitle = "Chỉ phát video khi bạn chạm vào để tiết kiệm 4G và pin",
                    checked = uxPrefs.disableFeedVideoAutoplay,
                    onCheckedChange = onToggleDisableAutoplay
                )

                UxSettingToggleRow(
                    title = "Xem Story ẩn danh (Stealth Story)",
                    subtitle = "Không gửi trạng thái đã xem khi lướt Story của người khác",
                    checked = uxPrefs.stealthStoryMode,
                    onCheckedChange = onToggleStealthStory
                )

                UxSettingToggleRow(
                    title = "Chặn \"Đã xem\" & \"Đang nhập...\" Messenger",
                    subtitle = "Đọc và soạn tin nhắn trong app mà không lộ trạng thái đã xem",
                    checked = uxPrefs.blockMessengerSeenTyping,
                    onCheckedChange = onToggleBlockMsgSeen
                )

                UxSettingToggleRow(
                    title = "Chống bấm nhầm Thích / Kết bạn",
                    subtitle = "Hiện hộp xác nhận nhanh trước khi Thích hoặc gửi lời mời Kết bạn",
                    checked = uxPrefs.confirmBeforeLikeOrAddFriend,
                    onCheckedChange = onToggleConfirmTap
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.languageSectionTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    val langRows = listOf(
                        listOf("auto" to strings.languageAutoLabel, "vi" to "Tiếng Việt", "en" to "English"),
                        listOf("ja" to "日本語", "ko" to "한국어", "zh" to "中文")
                    )
                    langRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { (code, label) ->
                                val selected = uxPrefs.appLanguage == code
                                Surface(
                                    color = if (selected) palette.accent else palette.canvas,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { onSelectLanguage(code) }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) Color.White else palette.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.fontSizeTitle(uxPrefs.textZoomPercent),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(90, 100, 110, 120).forEach { pct ->
                            val selected = uxPrefs.textZoomPercent == pct
                            Surface(
                                color = if (selected) palette.accent else palette.canvas,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onSelectTextZoom(pct) }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$pct%",
                                        color = if (selected) Color.White else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                UxSettingToggleRow(
                    title = "Giao diện Máy tính (www.facebook.com)",
                    subtitle = "Chuyển sang bố cục đầy đủ giống trình duyệt máy tính",
                    checked = uxPrefs.isDesktopMode,
                    onCheckedChange = onToggleDesktopMode
                )

                UxSettingToggleRow(
                    title = "Hiển thị thông báo trên điện thoại",
                    subtitle = "Đẩy thông báo hệ thống khi có thông báo Facebook hoặc tin nhắn mới",
                    checked = uxPrefs.phoneNotificationsEnabled,
                    onCheckedChange = onTogglePhoneNotifications
                )

                if (uxPrefs.phoneNotificationsEnabled) {
                    OutlinedButton(
                        onClick = onSendTestNotification,
                        border = BorderStroke(1.dp, palette.divider),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Gửi thử thông báo lên điện thoại", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                HorizontalDivider(color = palette.divider)
                Text(
                    text = "FB AdFree v4.2.1 · ${strings.freeForeverNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AboutAndDisclaimerDialog(
    palette: HybridUiPalette,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.surface,
            contentColor = palette.textPrimary,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("about_disclaimer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_brand_logo),
                            contentDescription = "FB AdFree Logo",
                            modifier = Modifier.size(40.dp)
                        )
                        Column {
                            Text(
                                text = "FB AdFree",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = strings.versionPrefix("4.2.1"),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = palette.textSecondary)
                    }
                }

                HorizontalDivider(color = palette.divider)

                Surface(
                    color = palette.accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(FbSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Bản quyền & Tác giả",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent
                        )
                        Text(
                            text = "Bản quyền thuộc về Trần Bình (FB: Hira Takahashi).",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Mọi quyền được bảo lưu.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Giới thiệu (About)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "FB AdFree là trình duyệt Facebook tối ưu hiệu năng cao, hỗ trợ chặn quảng cáo cục bộ trên thiết bị, quản lý đa tài khoản mã hóa AES-256-GCM, phát Video/Reels HD sắc nét và tải xuống media trực tiếp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                Surface(
                    color = palette.canvas,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(FbSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Tuyên bố từ chối trách nhiệm (Disclaimer)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "• Ứng dụng này là dự án độc lập, không liên kết, không được tài trợ hay chứng thực bởi Meta Platforms, Inc. hoặc Facebook.\n" +
                                "• Mọi nhãn hiệu, biểu trưng và nội dung hiển thị thuộc quyền sở hữu của chủ sở hữu hợp pháp tương ứng.\n" +
                                "• Toàn bộ dữ liệu đăng nhập và cookie chỉ lưu cục bộ được mã hóa trên thiết bị của bạn, tuyệt đối không gửi về máy chủ bên thứ ba.\n" +
                                "• Người dùng tự chịu trách nhiệm tuân thủ Điều khoản dịch vụ của nền tảng và quy định pháp luật hiện hành khi sử dụng ứng dụng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Đóng", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ViewedHistoryDialog(
    items: List<ViewedHistoryItem>,
    palette: HybridUiPalette,
    onOpenUrl: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("all") }
    val filtered = remember(items, selectedFilter) {
        when (selectedFilter) {
            "reel" -> items.filter { it.type == "reel" }
            "post" -> items.filter { it.type == "post" }
            else -> items
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.surface,
            contentColor = palette.textPrimary,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("viewed_history_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = FbColors.Blue
                        )
                        Text(
                            text = "Bài viết & Reels đã xem",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = palette.textSecondary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("all" to "Tất cả", "reel" to "Reels", "post" to "Bài viết").forEach { (key, label) ->
                        val active = selectedFilter == key
                        Surface(
                            color = if (active) palette.accent else palette.canvas,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { selectedFilter = key }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Surface(
                        color = palette.canvas,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Chưa có mục nào trong lịch sử. Khi bạn xem Reels hoặc mở bài viết, ứng dụng sẽ tự động lưu lại tại đây để mở lại nhanh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(FbSpacing.Md)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = filtered, key = { it.id }) { entry ->
                            Surface(
                                color = palette.canvas,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenUrl(entry.url) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HistoryThumbnailBox(
                                        thumbnailUrl = entry.thumbnailUrl,
                                        type = entry.type,
                                        palette = palette
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.author,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                            maxLines = 1
                                        )
                                        if (entry.title.isNotBlank()) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textSecondary,
                                                maxLines = 2
                                            )
                                        }
                                        Text(
                                            text = formatRelativeViewedTime(entry.viewedAtMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveItem(entry.id) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Xóa mục này",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onClearAll,
                        border = BorderStroke(1.dp, palette.divider),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Xóa toàn bộ lịch sử", color = FbColors.ErrorRed, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private object HistoryThumbnailCache {
    private val cache = LruCache<String, ImageBitmap>(48)
    private val httpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 8
            maxRequestsPerHost = 4
        })
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun get(url: String): ImageBitmap? = synchronized(cache) { cache.get(url) }

    suspend fun load(url: String): ImageBitmap? {
        if (!url.startsWith("http")) return null
        get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT)
                if (!cookie.isNullOrBlank()) {
                    reqBuilder.header("Cookie", cookie)
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body?.bytes() ?: return@withContext null
                    if (bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                    var sample = 1
                    while (maxDim / sample > 220) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                        ?: return@withContext null
                    val imageBitmap = bmp.asImageBitmap()
                    synchronized(cache) { cache.put(url, imageBitmap) }
                    imageBitmap
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

@Composable
private fun HistoryThumbnailBox(
    thumbnailUrl: String,
    type: String,
    palette: HybridUiPalette
) {
    var bitmap by remember(thumbnailUrl) {
        mutableStateOf(if (thumbnailUrl.isNotBlank()) HistoryThumbnailCache.get(thumbnailUrl) else null)
    }

    LaunchedEffect(thumbnailUrl) {
        if (thumbnailUrl.isNotBlank() && bitmap == null) {
            bitmap = HistoryThumbnailCache.load(thumbnailUrl)
        }
    }

    Surface(
        color = if (type == "reel") palette.accent.copy(alpha = 0.16f) else palette.surface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.size(56.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = if (type == "reel") "Ảnh thu nhỏ Reel" else "Ảnh thu nhỏ bài viết",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(topStart = 6.dp),
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = if (type == "reel") "🎬" else "📝",
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (type == "reel") "🎬" else "📝",
                        fontSize = 20.sp
                    )
                }
            }
        }
    }
}

private fun formatRelativeViewedTime(viewedAtMs: Long): String {
    if (viewedAtMs <= 0L) return "Gần đây"
    val diffSec = ((System.currentTimeMillis() - viewedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Vừa xem xong"
        diffSec < 3600 -> "${diffSec / 60} phút trước"
        diffSec < 86400 -> "${diffSec / 3600} giờ trước"
        else -> "${diffSec / 86400} ngày trước"
    }
}

@Composable
private fun UxSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.alpha(0.72f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private data class HybridUiPalette(
    val surface: Color,
    val canvas: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val accent: Color
)

private fun hybridUiPalette(isDark: Boolean): HybridUiPalette {
    return if (isDark) {
        HybridUiPalette(
            surface = Color(0xFF242526),
            canvas = Color(0xFF3A3B3C),
            textPrimary = Color(0xFFE4E6EB),
            textSecondary = Color(0xFFB0B3B8),
            textMuted = Color(0xFF8A8D91),
            divider = Color(0xFF3E4042),
            accent = Color(0xFF4599FF)
        )
    } else {
        HybridUiPalette(
            surface = FbColors.Surface,
            canvas = FbColors.Canvas,
            textPrimary = FbColors.TextPrimary,
            textSecondary = FbColors.TextSecondary,
            textMuted = FbColors.TextMuted,
            divider = FbColors.Divider,
            accent = FbColors.Blue
        )
    }
}

@Composable
private fun AppUpdateDialog(
    update: GitHubReleaseUpdate,
    currentVersion: String,
    isDownloading: Boolean,
    downloadProgress: Int,
    palette: HybridUiPalette,
    strings: AppStrings,
    onStartUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeMb = if (update.apkSizeBytes > 0L) {
        String.format(java.util.Locale.US, "%.2f MB", update.apkSizeBytes / (1024.0 * 1024.0))
    } else {
        "APK"
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.surface,
            contentColor = palette.textPrimary,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("github_app_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = palette.accent
                        )
                        Column {
                            Text(
                                text = strings.newUpdateTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "v$currentVersion → v${update.versionName} · $sizeMb",
                                style = MaterialTheme.typography.labelSmall,
                                color = FbColors.OnlineGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (!isDownloading) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = palette.textSecondary)
                        }
                    }
                }

                Surface(
                    color = palette.canvas,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(FbSpacing.Sm)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                            color = palette.accent,
                            trackColor = palette.canvas,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = strings.downloadingUpdateFormat(downloadProgress),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            border = BorderStroke(1.dp, palette.divider),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.laterBtn, fontSize = 13.sp)
                        }
                        Button(
                            onClick = onStartUpdate,
                            colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.updateNowBtn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenOffAudioOverlay(
    hintText: String,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showHint by remember { mutableStateOf(true) }

    LaunchedEffect(showHint) {
        if (showHint) {
            kotlinx.coroutines.delay(3_000L)
            showHint = false
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = 0.001f
            window.attributes = lp
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = prevBrightness
                window.attributes = lp
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showHint = true },
                    onDoubleTap = { onExit() }
                )
            }
            .testTag("screen_off_audio_overlay"),
        contentAlignment = Alignment.Center
    ) {
        if (showHint) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bedtime,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = hintText,
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
