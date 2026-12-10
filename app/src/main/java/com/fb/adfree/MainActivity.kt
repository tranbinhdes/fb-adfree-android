package com.fb.adfree

import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.engine.FacebookNotificationHelper
import com.fb.adfree.ui.FacebookAppRoot
import com.fb.adfree.ui.FacebookAppViewModel
import com.fb.adfree.ui.theme.FbAdFreeTheme

class MainActivity : ComponentActivity() {

    internal val viewModel: FacebookAppViewModel by viewModels {
        FacebookAppViewModel.factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val isSystemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialBarStyle = if (isSystemDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle
        )
        super.onCreate(savedInstanceState)
        FacebookNotificationHelper.ensureChannels(applicationContext)
        handleNotificationIntent(intent)
        syncSystemNightMode()

        setContent {
            FbAdFreeTheme {
                val session by viewModel.sessionState.collectAsState()
                val isAddingAccount by viewModel.isAddingAccount.collectAsState()
                val isDirectWebLoginOpen by viewModel.isDirectWebLoginOpen.collectAsState()
                val rawBarHex by viewModel.systemBarColorHex.collectAsState()

                val isHybridWebActive = isDirectWebLoginOpen ||
                    (viewModel.useHybridWebEngine && session is AuthSession.Authenticated && !isAddingAccount)
                val effectiveHex = if (isHybridWebActive) rawBarHex else "#FFFFFF"

                val barArgb = remember(effectiveHex) {
                    runCatching { AndroidColor.parseColor(effectiveHex) }.getOrDefault(AndroidColor.WHITE)
                }
                val barComposeColor = remember(barArgb) { Color(barArgb) }

                SideEffect {
                    val isLightBar = ColorUtils.calculateLuminance(barArgb) > 0.5
                    val controller = WindowInsetsControllerCompat(window, window.decorView)
                    controller.isAppearanceLightStatusBars = isLightBar
                    controller.isAppearanceLightNavigationBars = isLightBar
                }

                Surface(
                    color = barComposeColor,
                    modifier = Modifier.fillMaxSize()
                ) {
                    FacebookAppRoot(
                        viewModel = viewModel,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                            .imePadding()
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        // Never replay an old notification URL when the user reopens the app from Recents
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            intent.removeExtra(FacebookNotificationHelper.EXTRA_OPEN_URL)
            return
        }
        val targetUrl = intent.getStringExtra(FacebookNotificationHelper.EXTRA_OPEN_URL)
        if (!targetUrl.isNullOrBlank() && targetUrl.startsWith("http")) {
            intent.removeExtra(FacebookNotificationHelper.EXTRA_OPEN_URL)
            viewModel.requestPendingWebUrl(targetUrl)
        }
    }

    private fun syncSystemNightMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val uiModeManager = getSystemService(UiModeManager::class.java)
            runCatching { uiModeManager?.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO) }
        }
    }
}
