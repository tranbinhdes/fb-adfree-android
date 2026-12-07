package com.fb.adfree

import android.app.Application
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.data.FileSessionStore
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class MainActivityNativeTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var app: Application
    private lateinit var sessionStore: FileSessionStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        sessionStore = FileSessionStore(app.filesDir)
        sessionStore.clearSession()
    }

    @After
    fun tearDown() {
        sessionStore.clearSession()
    }

    @Test
    fun launchMainActivity_rendersNativeLogin_zeroWebViews_andCleanLifecycle() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("login_offline_preview").assertDoesNotExist()

            scenario.onActivity { activity ->
                assertZeroWebViewsInDecorView(activity.window.decorView)
            }

            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("login_offline_preview").assertDoesNotExist()
        }
    }

    @Test
    fun launchMainActivity_ignoresLegacyOfflinePreviewFile_andShowsLoginCleanly() {
        java.io.File(app.filesDir, "fb_session.json").writeText(
            """{"type":"offline_preview"}""",
            Charsets.UTF_8
        )

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("login_offline_preview").assertDoesNotExist()

            scenario.onActivity { activity ->
                assertZeroWebViewsInDecorView(activity.window.decorView)
            }

            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.CREATED)
        }
    }

    private fun assertZeroWebViewsInDecorView(decorView: View) {
        val found = mutableListOf<String>()
        collectWebViews(decorView, found)
        assertTrue(
            "Expected zero WebView instances in MainActivity decorView, found: $found",
            found.isEmpty()
        )
    }

    private fun collectWebViews(view: View, out: MutableList<String>) {
        if (view.javaClass.name.contains("WebView", ignoreCase = true)) {
            out += view.javaClass.name
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectWebViews(view.getChildAt(i), out)
            }
        }
    }
}
