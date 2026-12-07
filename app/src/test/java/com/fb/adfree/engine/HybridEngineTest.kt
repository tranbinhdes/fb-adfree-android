package com.fb.adfree.engine

import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.data.DiskCacheStore
import com.fb.adfree.data.FacebookRepository
import com.fb.adfree.data.FileSessionStore
import com.fb.adfree.data.UiPreferencesStore
import com.fb.adfree.data.UserUxPreferences
import com.fb.adfree.data.ViewedHistoryItem
import com.fb.adfree.data.ViewedHistoryStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.ui.FacebookAppViewModel
import com.fb.adfree.update.ApkDownloader
import com.fb.adfree.update.InstallDispatchResult
import com.fb.adfree.update.InstallLauncher
import com.fb.adfree.update.SelfUpdateManager
import com.fb.adfree.update.UpdateChecker
import com.fb.adfree.update.UpdateConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HybridEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun adShieldScriptV3TargetsVscrollerReelsAutoSkipAndReattachesOnNewBody() {
        assertFalse(
            "Mobile UA must never contain WebView '; wv' marker",
            MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT.contains("; wv", ignoreCase = true)
        )
        assertTrue(
            "Mobile UA must use genuine Blink/Chrome token",
            MetaWebAdShieldScript.MOBILE_TOUCH_USER_AGENT.contains("Chrome/", ignoreCase = true)
        )

        val script = MetaWebAdShieldScript.buildInjectionScript(
            UserUxPreferences(
                stickyFacebookNavbar = true,
                hideSuggestedPosts = true,
                hidePeopleYouMayKnow = true,
                hideFeedReelsTray = true,
                amoledBlackMode = true
            )
        )
        assertTrue(script.contains("window.__fbAdFreeStickyNav = true;"))
        assertTrue(script.contains("window.__fbAdFreeHideSuggested = true;"))
        assertTrue(script.contains("window.__fbAdFreeHidePymk = true;"))
        assertTrue(script.contains("window.__fbAdFreeHideFeedReels = true;"))
        assertTrue(script.contains("window.__fbAdFreeAmoled = true;"))
        assertFalse(
            "Must never serialize full documentElement.innerHTML (causes 40-90ms scroll jank)",
            script.contains("innerHTML")
        )
        assertFalse(
            "Must never use polling setInterval that causes periodic main-thread stutter",
            script.contains("setInterval")
        )
        assertFalse(
            "Must never force global transform on arbitrary focusable Bloks containers",
            script.contains("data-focusable=\"true\"].m")
        )
        assertTrue(script.contains("syncSmartHeader"))
        assertTrue(script.contains("tabSwitchFastLaneUntilMs"))
        assertFalse(
            "Must keep original Facebook tabbar order untouched",
            script.contains("data-fb-tab-flex") || script.contains("reorderToolbarTabs")
        )
        assertFalse(
            "Must not inject redundant like/view chips below Facebook's native counter",
            script.contains("fb-adfree-metrics-bar")
        )
        assertFalse(
            "Must never duplicate fetch() GraphQL responses with resp.clone().text() which adds latency to See More, Comments, and Tabs",
            script.contains("resp.clone().text()")
        )
        assertTrue(script.contains("preload = 'auto'"))
        assertTrue(script.contains("touch-action: manipulation"))
        assertTrue(script.contains("preconnectOrigin"))
        assertTrue(script.contains("IntersectionObserver"))
        assertTrue(script.contains("video_resolve"))
        assertTrue(script.contains("tryUpgradeProgressiveVideoToHd"))
        assertTrue(script.contains("downlink: 65"))

        // Verify body-lifecycle safe MutationObserver (prevents dead observer when onPageStarted runs before body exists)
        assertTrue(script.contains("window.__fbAdFreeActiveBody === document.body"))
        assertTrue(script.contains("attachObserverIfBodyReady"))

        // Verify exact m.facebook.com Bloks feed & Reels selectors
        assertTrue(script.contains("div[data-type=\"vscroller\"] div[data-tracking-duration-id]"))
        assertTrue(script.contains("div.vertically-snappable"))
        assertTrue(script.contains("Tài trợ bởi"))
        assertTrue(script.contains("Được tài trợ"))
        assertTrue(script.contains("__fbExtractActiveMediaUrl"))
        assertTrue(script.contains("__fbSmartBackHandler"))
        assertTrue(script.contains("alignReelsTopIconsRight"))
        assertTrue(script.contains("recordViewedContentIdle"))
        assertTrue(script.contains("extractThumbnailFromScope"))
        assertTrue(script.contains("detectUnreadBadgesIdle"))
        assertTrue(script.contains("enforceNoLoopForLongVideos"))
        assertTrue(script.contains("LONG_VIDEO_NO_LOOP_SEC = 900"))
        assertTrue(script.contains("isComposerOrDialogOpen"))
        assertTrue(script.contains("__fbFetchNotificationsInWebView"))
        assertTrue(script.contains("shouldBlockPrivacyRequest"))
        assertTrue(script.contains("__fbAdFreeConfirmTap"))
        assertTrue(script.contains("__fbAdFreeNoAutoplay"))
        assertTrue(script.contains("__fbAdFreeHideStories"))
        assertFalse(
            "Must never force min-height: 200px on comment dialog textarea (triggers Bloks ResizeObserver freeze)",
            script.contains("min-height: 200px")
        )
        assertFalse(
            "Must bind window (never `this`) on origFetch.apply in strict mode to avoid Illegal invocation breaking Comments",
            script.contains("origFetch.apply(this")
        )
        assertTrue(script.contains("origFetch.apply(window, arguments)"))
        assertTrue(script.contains("isCommentsScreenOpen"))
        assertTrue(script.contains("runAutoTranslateIdle"))
        assertTrue(script.contains("__fbApplyTranslation"))
        assertTrue(script.contains("detectDarkBodyBackground"))
        assertTrue(script.contains("onThemeColorChanged"))
    }

    @Test
    fun uiPreferencesStorePersistsAndReloadsAllUxToggles() {
        val dir = tempFolder.newFolder("ux_prefs")
        val store = UiPreferencesStore(dir)
        val saved = UserUxPreferences(
            hideSuggestedPosts = false,
            hidePeopleYouMayKnow = true,
            hideFeedReelsTray = true,
            amoledBlackMode = true,
            isDesktopMode = true,
            phoneNotificationsEnabled = false,
            stealthStoryMode = true,
            blockMessengerSeenTyping = true,
            confirmBeforeLikeOrAddFriend = true,
            disableFeedVideoAutoplay = true,
            hideStoriesTray = true,
            autoTranslateAllLanguages = true,
            textZoomPercent = 110,
            menuVerticalOffsetPx = -142.5f
        )
        store.save(saved)
        val loaded = store.load()
        assertEquals(saved.hideSuggestedPosts, loaded.hideSuggestedPosts)
        assertEquals(saved.hidePeopleYouMayKnow, loaded.hidePeopleYouMayKnow)
        assertEquals(saved.hideFeedReelsTray, loaded.hideFeedReelsTray)
        assertEquals(saved.amoledBlackMode, loaded.amoledBlackMode)
        assertEquals(saved.isDesktopMode, loaded.isDesktopMode)
        assertEquals(saved.phoneNotificationsEnabled, loaded.phoneNotificationsEnabled)
        assertEquals(saved.stealthStoryMode, loaded.stealthStoryMode)
        assertEquals(saved.blockMessengerSeenTyping, loaded.blockMessengerSeenTyping)
        assertEquals(saved.confirmBeforeLikeOrAddFriend, loaded.confirmBeforeLikeOrAddFriend)
        assertEquals(saved.disableFeedVideoAutoplay, loaded.disableFeedVideoAutoplay)
        assertEquals(saved.hideStoriesTray, loaded.hideStoriesTray)
        assertEquals(saved.autoTranslateAllLanguages, loaded.autoTranslateAllLanguages)
        assertEquals(110, loaded.textZoomPercent)
        assertEquals(-142.5f, loaded.menuVerticalOffsetPx, 0.01f)
    }

    @Test
    fun jsBridgeEvaluatesUnitsOfflineDeduplicatesAndSyncsThemeAndViewer() {
        var latestStats: AdShieldStats? = null
        var syncedUser: Triple<String, String, String?>? = null
        var latestTheme: String? = null
        var viewedRecord: List<String>? = null
        var unreadPair: Pair<Int, Int>? = null
        val bridge = FbAiJavascriptBridge(
            aiAdFilter = LocalAiAdFilter(OnDeviceAdClassifier.defaultEmbedded()),
            onStatsUpdated = { latestStats = it },
            onViewerSynced = { uid, name, avatar -> syncedUser = Triple(uid, name, avatar) },
            onThemeColorUpdated = { hex -> latestTheme = hex },
            onContentViewedCallback = { id, type, author, title, url, thumb ->
                viewedRecord = listOf(id, type, author, title, url, thumb)
            },
            onUnreadCountsCallback = { n, m -> unreadPair = n to m }
        )

        val groupOrganicBlocked = bridge.evaluateFeedUnit(
            unitId = "u_group_vibe_code",
            author = "Vibe Code kiếm cơm",
            subtitle = "1 giờ",
            bodyText = "5 Skill cài vào AI Agent nhận miễn phí hôm nay, bấm Xem thêm!",
            ctaText = "Xem thêm",
            explicitAdMarker = false
        )
        assertFalse(groupOrganicBlocked)

        val adBlocked = bridge.evaluateFeedUnit(
            unitId = "u_ad_99",
            author = "American Tourister",
            subtitle = "Được tài trợ",
            bodyText = "Combo 2 Vali giảm sốc hôm nay, mua ngay!",
            ctaText = "Mua ngay",
            explicitAdMarker = true
        )
        assertTrue(adBlocked)
        assertEquals(2, latestStats?.totalScanned)
        assertEquals(1, latestStats?.blockedCount)

        bridge.onViewerDetected("100088431777721", "Nguyễn Văn Minh", "https://scontent.xx.fbcdn.net/a.jpg")
        assertNotNull(syncedUser)
        assertEquals("Nguyễn Văn Minh", syncedUser?.second)

        bridge.onThemeColorChanged("#000000")
        assertEquals("#000000", latestTheme)

        bridge.onContentViewed(
            contentId = "reel_123456",
            type = "reel",
            author = "Trần Bình",
            title = "Thử nghiệm Reels",
            url = "https://m.facebook.com/reel/123456",
            thumbnailUrl = "https://scontent.xx.fbcdn.net/v/thumb_reel_123.jpg"
        )
        assertEquals(
            listOf(
                "reel_123456",
                "reel",
                "Trần Bình",
                "Thử nghiệm Reels",
                "https://m.facebook.com/reel/123456",
                "https://scontent.xx.fbcdn.net/v/thumb_reel_123.jpg"
            ),
            viewedRecord
        )

        bridge.onUnreadCountsDetected(4, 2)
        assertEquals(4 to 2, unreadPair)
    }

    @Test
    fun notificationFetcherParsesRealVietnameseContentAndUrls() {
        val mbasicHtml = """
            <html><body>
            <a href="/a/notifications.php?notif_id=179655001122&amp;ref=notif">
              <span><b>Nguyễn Minh</b> đã bình luận về ảnh của bạn: &quot;Đẹp quá!&quot;</span>
              <abbr>2 phút trước</abbr>
            </a>
            <a href="/a/notifications.php?mark_all=1">Đánh dấu tất cả là đã đọc</a>
            </body></html>
        """.trimIndent()
        val parsedHtml = FacebookNotificationFetcher.parseNotificationsFromHtml(mbasicHtml)
        assertEquals(1, parsedHtml.size)
        assertEquals("fb_notif_179655001122", parsedHtml[0].id)
        assertTrue(parsedHtml[0].body.contains("Nguyễn Minh đã bình luận về ảnh của bạn"))
        assertTrue(parsedHtml[0].targetUrl.startsWith("https://m.facebook.com/a/notifications.php"))

        val ssrJson = """{"notif_id":"998877665544","body":{"text":"Tr\u1ea7n B\u00ecnh \u0111\u00e3 nh\u1eafc \u0111\u1ebfn b\u1ea1n trong m\u1ed9t b\u00ecnh lu\u1eadn"},"url":"https:\/\/m.facebook.com\/story.php?story_fbid=123"}"""
        val parsedJson = FacebookNotificationFetcher.parseNotificationsFromHtml(ssrJson)
        assertEquals(1, parsedJson.size)
        assertEquals("fb_notif_998877665544", parsedJson[0].id)
        assertTrue(parsedJson[0].body.contains("Trần Bình đã nhắc đến bạn"))
        assertEquals("https://m.facebook.com/story.php?story_fbid=123", parsedJson[0].targetUrl)

        val msgJson = """{"thread_fbid":"1000555666","name":"H\u1ed3 Linh","snippet":"T\u1ed1i nay \u0111i c\u00e0 ph\u00ea kh\u00f4ng?"}"""
        val parsedMsgs = FacebookNotificationFetcher.parseMessagesFromHtml(msgJson)
        assertEquals(1, parsedMsgs.size)
        assertEquals("Tin nhắn từ Hồ Linh", parsedMsgs[0].title)
        assertEquals("Tối nay đi cà phê không?", parsedMsgs[0].body)
        assertEquals("https://www.facebook.com/messages/t/1000555666", parsedMsgs[0].targetUrl)

        val gtxJson = """[[["Xin chào thế giới","Hello world",null,null,1]],null,"en"]"""
        assertEquals("Xin chào thế giới", FacebookTranslatorHelper.parseTranslateResponse(gtxJson))
        val viJson = """[[["Xin chào","Xin chào",null,null,1]],null,"vi"]"""
        assertEquals(null, FacebookTranslatorHelper.parseTranslateResponse(viJson))
    }

    @Test
    fun viewedHistoryStoreRecordsDeduplicatesPersistsAndRemoves() {
        val dir = tempFolder.newFolder("viewed_history")
        val store = ViewedHistoryStore(dir)
        assertTrue(store.load().isEmpty())

        store.record(
            ViewedHistoryItem(
                id = "post_1",
                type = "post",
                author = "Nguyễn A",
                title = "Bài viết công nghệ",
                url = "https://m.facebook.com/story.php?story_fbid=1&id=2",
                thumbnailUrl = "https://scontent.xx.fbcdn.net/v/post_1_thumb.jpg",
                viewedAtMs = 1000L
            )
        )
        store.record(
            ViewedHistoryItem(
                id = "reel_2",
                type = "reel",
                author = "Trần B",
                title = "Video ngắn hay",
                url = "https://m.facebook.com/reel/987654321",
                thumbnailUrl = "https://scontent.xx.fbcdn.net/v/reel_2_thumb.jpg",
                viewedAtMs = 2000L
            )
        )
        // Re-viewing post_1 without thumbnail should deduplicate, move to top, and preserve previous thumbnail
        val afterDedupe = store.record(
            ViewedHistoryItem(
                id = "post_1",
                type = "post",
                author = "Nguyễn A",
                title = "Bài viết công nghệ (cập nhật)",
                url = "https://m.facebook.com/story.php?story_fbid=1&id=2",
                thumbnailUrl = "",
                viewedAtMs = 3000L
            )
        )
        assertEquals(2, afterDedupe.size)
        assertEquals("post_1", afterDedupe[0].id)
        assertEquals("https://scontent.xx.fbcdn.net/v/post_1_thumb.jpg", afterDedupe[0].thumbnailUrl)
        assertEquals("reel_2", afterDedupe[1].id)

        // Reload from disk to verify persistence
        val reloaded = ViewedHistoryStore(dir).load()
        assertEquals(2, reloaded.size)
        assertEquals("post_1", reloaded[0].id)
        assertEquals("Bài viết công nghệ (cập nhật)", reloaded[0].title)
        assertEquals("https://scontent.xx.fbcdn.net/v/post_1_thumb.jpg", reloaded[0].thumbnailUrl)

        // Remove single item
        val afterRemove = store.remove("post_1")
        assertEquals(1, afterRemove.size)
        assertEquals("reel_2", afterRemove[0].id)

        // Clear all
        store.clear()
        assertTrue(ViewedHistoryStore(dir).load().isEmpty())
    }

    @Test
    fun webCookieVaultSyncSavesMultipleAccountsAndPreventsCrossAccountRace() {
        val dir = tempFolder.newFolder("hybrid_vault")
        val repo = FacebookRepository(
            sessionStore = FileSessionStore(dir),
            diskCacheStore = DiskCacheStore(dir)
        )

        val parsed = WebCookieVaultManager.parseCookieHeaderString(
            "datr=datr_1; c_user=1000111222; xs=42%3Asecret_xs_1; fr=fr_1"
        )
        assertTrue(WebCookieVaultManager.hasAuthenticatedMetaCookies(parsed))

        val saved1 = repo.upsertWebSessionFromCookies(parsed, allowAccountSwitch = true)
        assertTrue(saved1)
        assertTrue(repo.sessionState.value is AuthSession.Authenticated)
        assertEquals("1000111222", (repo.sessionState.value as AuthSession.Authenticated).userId)

        repo.syncWebViewerIdentity("1000111222", "Hoàng Nam", null)
        assertEquals("Hoàng Nam", repo.viewerProfile.value.name)
        assertEquals(1, repo.savedAccounts.value.size)

        val staleOtherCookies = mapOf("c_user" to "1000999888", "xs" to "xs_2")
        assertFalse(repo.upsertWebSessionFromCookies(staleOtherCookies, allowAccountSwitch = false))

        assertTrue(repo.upsertWebSessionFromCookies(staleOtherCookies, allowAccountSwitch = true))
        repo.syncWebViewerIdentity("1000999888", "Thu Trang", null)
        assertEquals(2, repo.savedAccounts.value.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun systemBarColorHexTracksReelsDarkThemeAndResetsOnAuthScreens() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val dir = tempFolder.newFolder("bar_theme")
            val repo = FacebookRepository(
                sessionStore = FileSessionStore(dir),
                diskCacheStore = DiskCacheStore(dir)
            )
            val noopInstaller = object : InstallLauncher {
                override fun canInstallPackages(): Boolean = true
                override fun launchApkInstall(apkFile: File): InstallDispatchResult = InstallDispatchResult.Launched
                override fun launchInstallPermissionSettings() = Unit
            }
            val vm = FacebookAppViewModel(
                repository = repo,
                updateManager = SelfUpdateManager(
                    config = UpdateConfig(currentVersionCode = 10),
                    checker = UpdateChecker(),
                    downloader = ApkDownloader(),
                    installLauncher = noopInstaller,
                    updatesDir = dir
                ),
                useHybridWebEngine = true
            )

            assertEquals("#FFFFFF", vm.systemBarColorHex.value)
            vm.onWebThemeColorChanged("#18191a")
            assertEquals("#18191a", vm.systemBarColorHex.value)
            vm.onWebThemeColorChanged("#000000")
            assertEquals("#000000", vm.systemBarColorHex.value)

            // Ignore malformed color strings
            vm.onWebThemeColorChanged("not-a-color")
            assertEquals("#000000", vm.systemBarColorHex.value)

            // Reset to crisp white when opening Add Account / Direct Login
            vm.startAddAccount()
            assertEquals("#FFFFFF", vm.systemBarColorHex.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun mediaResolverExtractsHdReelMp4StripsByteRangesAndIgnoresAudioOnlySegments() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val expectedHd = "https://video-sin6-2.xx.fbcdn.net/v/t42.1790-2/reel_hd_998877.mp4?_nc_cat=102&oh=abc123&oe=67F001"
            val escapedHd = expectedHd.replace("/", "\\/").replace("&", "\\u0026")
            val escapedSd = "https:\\/\\/video-sin6-2.xx.fbcdn.net\\/v\\/t42.1790-2\\/reel_sd_998877.mp4?oh=sd1"
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    <html><head></head><body><script>
                    {"video_id":"9988776655","playable_url":"$escapedSd","playable_url_quality_hd":"$escapedHd"}
                    </script></body></html>
                    """.trimIndent()
                )
            )

            val resolver = FacebookMediaResolver()
            val resolved = resolver.resolvePlayableVideoUrl(
                videoId = "9988776655",
                permalink = server.url("/reel/9988776655").toString(),
                cookieHeader = "c_user=10001; xs=secret",
                customCandidateUrls = listOf(server.url("/reel/9988776655").toString())
            )
            assertEquals(expectedHd, resolved)

            // Verify byte-range stripping & audio-only DASH rejection on observed CDN streams
            val audioEfg = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"vencode_tag":"dash_ln_heaac_vbr3_audio"}""".toByteArray())
            resolver.recordObservedNetworkUrl(
                "https://video.xx.fbcdn.net/v/audio_only.mp4?efg=$audioEfg&bytestart=0&byteend=9999"
            )
            assertEquals(null, resolver.bestObservedStreamUrl())

            resolver.recordObservedNetworkUrl(
                "https://video.xx.fbcdn.net/v/reel_stream.mp4?nc=1&bytestart=0&byteend=524287&oe=99"
            )
            assertEquals(
                "https://video.xx.fbcdn.net/v/reel_stream.mp4?nc=1&oe=99",
                resolver.bestObservedStreamUrl()
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun themeSyncFollowsNativeFacebookWithoutAmoledOrForcedCssOverrides() {
        val script = MetaWebAdShieldScript.buildInjectionScript(UserUxPreferences())
        assertFalse(script.contains("html[data-fb-theme=\"light\"]"))
        assertFalse(script.contains("html[data-fb-theme=\"dark\"]"))
        assertFalse(script.contains("applyAmoledBlackPass"))
        assertFalse(script.contains("data-fb-amoled-bg"))
        assertTrue(script.contains("detectDarkBodyBackground"))
        assertTrue(script.contains("onThemeColorChanged"))
    }

    @Test
    fun githubAppUpdaterComparesSemverAndParsesLatestReleaseApk() {
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("v4.1.0", "4.0.0"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("4.0.1", "4.0.0"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("v4.0.0", "4.0.0"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("v3.9.3", "4.0.0"))

        val sampleJson = """
            {
              "tag_name": "v4.1.0",
              "draft": false,
              "prerelease": false,
              "body": "Cải thiện tốc độ tải Reels và sửa lỗi nhỏ.",
              "html_url": "https://github.com/tranbinhdes/fb-adfree-android/releases/tag/v4.1.0",
              "assets": [
                {
                  "name": "Facebook-AdFree-v4.1.0.apk",
                  "size": 2345678,
                  "browser_download_url": "https://github.com/tranbinhdes/fb-adfree-android/releases/download/v4.1.0/Facebook-AdFree-v4.1.0.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = GitHubAppUpdater.parseLatestReleaseJson(sampleJson, "4.0.0")
        assertTrue(parsed != null)
        assertEquals("4.1.0", parsed?.versionName)
        assertEquals("Facebook-AdFree-v4.1.0.apk", parsed?.apkFileName)
        assertEquals(2345678L, parsed?.apkSizeBytes)
        assertEquals(null, GitHubAppUpdater.parseLatestReleaseJson(sampleJson, "4.1.0"))
    }

    @Test
    fun appLanguageResolverSupportsAllSixLanguagesAndMultiTargetTranslation() {
        assertEquals("vi", com.fb.adfree.ui.AppLanguageResolver.resolveEffectiveCode("vi"))
        assertEquals("en", com.fb.adfree.ui.AppLanguageResolver.resolveEffectiveCode("en"))
        assertEquals("ja", com.fb.adfree.ui.AppLanguageResolver.resolveEffectiveCode("ja"))
        assertEquals("ko", com.fb.adfree.ui.AppLanguageResolver.resolveEffectiveCode("ko"))
        assertEquals("zh", com.fb.adfree.ui.AppLanguageResolver.resolveEffectiveCode("zh"))
        assertEquals("Home", com.fb.adfree.ui.AppLanguageResolver.stringsFor("en").homeBtn)
        assertEquals("Trang chủ", com.fb.adfree.ui.AppLanguageResolver.stringsFor("vi").homeBtn)
        assertEquals("ホーム", com.fb.adfree.ui.AppLanguageResolver.stringsFor("ja").homeBtn)

        val enTargetJson = """[[["Hello world","Xin chào thế giới",null,null,1]],null,"vi"]"""
        assertEquals("Hello world", FacebookTranslatorHelper.parseTranslateResponse(enTargetJson, "en"))
        assertEquals(null, FacebookTranslatorHelper.parseTranslateResponse(enTargetJson, "vi"))
    }

    @Test
    fun reelsAdSkipNeverResetsScrollOrDestroysBloksDom() {
        val script = MetaWebAdShieldScript.buildInjectionScript(
            UserUxPreferences(
                autoTranslateAllLanguages = true,
                aiVideoSubtitlesEnabled = true,
                appLanguage = "en"
            )
        )
        assertFalse(script.contains("reel.textContent = ''"))
        assertFalse(script.contains("scroller.dispatchEvent(new Event('scroll'))"))
        assertFalse(script.contains("data-fb-reel-ad-collapsed"))
        assertTrue(script.contains("data-fb-reel-ad-skip"))
        assertTrue(script.contains("scroll-snap-align: none !important;"))
        assertTrue(script.contains("window.__fbAdFreeTargetLang = 'en'"))
        assertTrue(script.contains("window.__fbAdFreeAiVideoSubs = true"))
        assertFalse(script.contains("div.vertically-snappable .native-text"))
        assertTrue(script.contains("div.vertically-snappable, [role=\"tablist\"]"))
        assertTrue(script.contains("window.__fbHasPlayingVideo"))
        assertTrue(script.contains("fb-adfree-ai-sub-overlay"))
        assertTrue(script.contains("parseWebVttOrSrtCues"))
        assertTrue(script.contains("onTranslateScroll"))
        assertEquals("Xin chào", FacebookTranslatorHelper.parseClients5Response("""[["Xin chào","en"]]""", "vi"))
        assertEquals(null, FacebookTranslatorHelper.parseClients5Response("""[["Xin chào","vi"]]""", "vi"))

        // Verify real-world Reels burned-in OCR subtitle filtering (e.g. "About / について" + Facebook chrome noise)
        val ocrFiltered = VideoFrameAiSubtitleEngine.filterOcrSubtitleText(
            "Reels\nAbout\nについて\n9,8K\nTheo dõi\n80\n384"
        )
        assertEquals("About · について", ocrFiltered)
        assertTrue(VideoFrameAiSubtitleEngine.needsTranslationForTarget(ocrFiltered, "vi"))
        assertFalse(VideoFrameAiSubtitleEngine.needsTranslationForTarget("Xin chào Việt Nam", "vi"))
    }
}
