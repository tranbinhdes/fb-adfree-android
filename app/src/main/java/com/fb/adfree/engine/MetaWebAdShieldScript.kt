package com.fb.adfree.engine

import com.fb.adfree.data.UserUxPreferences
import com.fb.adfree.ui.AppLanguageResolver

/**
 * High-Performance v3.3 Ad-Shield, HD 720p/1080p Video Engine, Instant Tab Switcher,
 * MSE Reels Downloader & Smart Auto-Hide Header.
 *
 * Frame-Budget, Visual & Video Quality Guarantees:
 * 1. Unlocks 720p/1080p HD Video on 4G/5G/Wi-Fi: overrides `navigator.connection` cellular data-saver cap
 *    (`type: 'wifi', downlink: 65, rtt: 15, saveData: false`), enforces Retina `dpr` cookie, prioritizes
 *    100% bandwidth to the active video until `readyState >= 3`, and auto-upgrades SD `.mp4` `<video>`
 *    sources to `playable_url_quality_hd` / `browser_native_hd_url` when available!
 * 2. Zero Reels Top Gap (`4:53` fix): `[data-fb-hdr-spacer]` smoothly collapses to `0px` when the toolbar
 *    auto-hides on inner-scroll screens (Reels), giving 100% full-screen height with zero caption overlap.
 * 3. Instant Tab Response (`touch-action: manipulation`) + TLS/QUIC `preconnect` to regional `fbcdn.net` edges.
 * 4. Passive Progressive `.mp4` Pool (`XHR` / `fetch` / SSR `<script>`) + `blob:` MSE Reel & Bloks Image Extractor.
 */
object MetaWebAdShieldScript {

    const val MOBILE_TOUCH_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val DESKTOP_COMET_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    fun buildInjectionScript(prefs: UserUxPreferences = UserUxPreferences()): String {
        return buildInjectionScript(
            stickyNavbar = prefs.stickyFacebookNavbar,
            hideSuggestedPosts = prefs.hideSuggestedPosts,
            hidePymk = prefs.hidePeopleYouMayKnow,
            hideFeedReels = prefs.hideFeedReelsTray,
            amoledBlack = prefs.amoledBlackMode,
            stealthStory = prefs.stealthStoryMode,
            blockMessengerSeenTyping = prefs.blockMessengerSeenTyping,
            confirmBeforeLikeOrAddFriend = prefs.confirmBeforeLikeOrAddFriend,
            disableFeedVideoAutoplay = prefs.disableFeedVideoAutoplay,
            hideStoriesTray = prefs.hideStoriesTray,
            autoTranslateAllLanguages = prefs.autoTranslateAllLanguages,
            aiVideoSubtitles = prefs.aiVideoSubtitlesEnabled,
            themeMode = prefs.themeMode,
            targetLang = AppLanguageResolver.resolveEffectiveCode(prefs.appLanguage)
        )
    }

    fun buildInjectionScript(
        hideSuggestedPosts: Boolean,
        stickyNavbar: Boolean = true,
        hidePymk: Boolean = false,
        hideFeedReels: Boolean = false,
        amoledBlack: Boolean = false,
        stealthStory: Boolean = false,
        blockMessengerSeenTyping: Boolean = false,
        confirmBeforeLikeOrAddFriend: Boolean = false,
        disableFeedVideoAutoplay: Boolean = false,
        hideStoriesTray: Boolean = false,
        autoTranslateAllLanguages: Boolean = false,
        aiVideoSubtitles: Boolean = false,
        themeMode: String = "auto",
        targetLang: String = "vi"
    ): String {
        val safeThemeMode = when (themeMode) {
            "light", "dark" -> themeMode
            else -> "auto"
        }
        val safeTargetLang = when (targetLang.lowercase()) {
            "vi", "en", "ja", "ko", "zh" -> targetLang.lowercase()
            else -> "vi"
        }
        return """
(function() {
  'use strict';
  window.__fbAdFreeStickyNav = $stickyNavbar;
  window.__fbAdFreeHideSuggested = $hideSuggestedPosts;
  window.__fbAdFreeHidePymk = $hidePymk;
  window.__fbAdFreeHideFeedReels = $hideFeedReels;
  window.__fbAdFreeAmoled = $amoledBlack;
  window.__fbAdFreeStealthStory = $stealthStory;
  window.__fbAdFreeBlockMsgSeen = $blockMessengerSeenTyping;
  window.__fbAdFreeConfirmTap = $confirmBeforeLikeOrAddFriend;
  window.__fbAdFreeNoAutoplay = $disableFeedVideoAutoplay;
  window.__fbAdFreeHideStories = $hideStoriesTray;
  window.__fbAdFreeAutoTranslate = $autoTranslateAllLanguages;
  window.__fbAdFreeAiVideoSubs = $aiVideoSubtitles;
  if (window.__fbAdFreeTargetLang && window.__fbAdFreeTargetLang !== '$safeTargetLang') {
    window.__fbAdFreeResetTranslations = true;
  }
  window.__fbAdFreeTargetLang = '$safeTargetLang';
  window.__fbAdFreeThemeMode = '$safeThemeMode';

  if (!document || !document.documentElement) return;

  // 0C. Web Notification Bridge, Conditional Screen-Off Audio Guard & In-WebView Fetchers
  if (!window.__fbBgPlayAndNotifInstalled) {
    window.__fbBgPlayAndNotifInstalled = true;
    window.__fbScreenOffAudioActive = false;

    // Only keep playback alive when the user explicitly tapped the dedicated "Tắt màn hình (nghe tiếng)" button.
    // Normal Power-button locks keep __fbScreenOffAudioActive = false so everything pauses immediately.
    try {
      var origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden') ||
        Object.getOwnPropertyDescriptor(document, 'hidden');
      var origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState') ||
        Object.getOwnPropertyDescriptor(document, 'visibilityState');
      if (origHiddenDesc && origHiddenDesc.get) {
        Object.defineProperty(document, 'hidden', {
          configurable: true,
          get: function() {
            return window.__fbScreenOffAudioActive ? false : origHiddenDesc.get.call(document);
          }
        });
      }
      if (origVisDesc && origVisDesc.get) {
        Object.defineProperty(document, 'visibilityState', {
          configurable: true,
          get: function() {
            return window.__fbScreenOffAudioActive ? 'visible' : origVisDesc.get.call(document);
          }
        });
      }
      var blockHiddenWhenScreenOffAudio = function(ev) {
        if (window.__fbScreenOffAudioActive) {
          ev.stopImmediatePropagation();
        }
      };
      document.addEventListener('visibilitychange', blockHiddenWhenScreenOffAudio, true);
      document.addEventListener('webkitvisibilitychange', blockHiddenWhenScreenOffAudio, true);
      window.addEventListener('pagehide', blockHiddenWhenScreenOffAudio, true);
    } catch (_) {}

    // Bridge Web Notification API directly to Android system notifications
    try {
      var NativeNotifBridge = function(title, opts) {
        var body = opts && opts.body ? String(opts.body) : '';
        var url = (opts && opts.data && opts.data.url) ? String(opts.data.url) : 'https://m.facebook.com/notifications.php';
        if (window.FbAiBridge && window.FbAiBridge.onWebNotification && body) {
          window.FbAiBridge.onWebNotification(String(title || 'Thông báo Facebook'), body, url);
        }
      };
      NativeNotifBridge.permission = 'granted';
      NativeNotifBridge.requestPermission = function(cb) {
        if (typeof cb === 'function') cb('granted');
        return Promise.resolve('granted');
      };
      window.Notification = NativeNotifBridge;
    } catch (_) {}

    // Fetch real notification text inside WebView's live authenticated Chromium session
    window.__fbFetchNotificationsInWebView = function(allowNotify) {
      try {
        if (!window.FbAiBridge || !window.FbAiBridge.onNotificationsPayload || typeof window.fetch !== 'function') return;
        window.fetch('https://m.facebook.com/notifications.php', {
          method: 'GET',
          credentials: 'include',
          cache: 'no-store'
        }).then(function(r) {
          return r && r.ok ? r.text() : '';
        }).then(function(txt) {
          if (txt && txt.length > 200) {
            window.FbAiBridge.onNotificationsPayload(txt.slice(0, 350000), !!allowNotify);
          }
        }).catch(function() {});
      } catch (_) {}
    };

    // Fetch real Messenger sender & message snippet inside WebView's live Chromium session
    window.__fbFetchMessagesInWebView = function(allowNotify) {
      try {
        if (!window.FbAiBridge || !window.FbAiBridge.onMessagesPayload || typeof window.fetch !== 'function') return;
        window.fetch('https://m.facebook.com/messages/', {
          method: 'GET',
          credentials: 'include',
          cache: 'no-store'
        }).then(function(r) {
          return r && r.ok ? r.text() : '';
        }).then(function(txt) {
          if (txt && txt.length > 200) {
            window.FbAiBridge.onMessagesPayload(txt.slice(0, 350000), !!allowNotify);
          }
        }).catch(function() {});
      } catch (_) {}
    };
  }

  // 0A. Unlock 720p/1080p HD ABR on 4G/5G Cellular & Wi-Fi (prevents Meta Mobile Web 360p cellular cap!)
  if (!window.__fbHdAbrUnlocked) {
    window.__fbHdAbrUnlocked = true;
    try {
      var hdNetInfo = {
        effectiveType: '4g',
        type: 'wifi',
        downlink: 65,
        downlinkMax: 100,
        rtt: 15,
        saveData: false,
        onchange: null,
        ontypechange: null,
        addEventListener: function() {},
        removeEventListener: function() {},
        dispatchEvent: function() { return true; }
      };
      Object.defineProperty(navigator, 'connection', {
        get: function() { return hdNetInfo; },
        configurable: true
      });
    } catch (_) {}

    try {
      var hiDpr = Math.max(2.75, Math.min(3, window.devicePixelRatio || 3));
      var scrW = Math.max(360, window.innerWidth || screen.width || 393);
      var scrH = Math.max(720, window.innerHeight || screen.height || 851);
      document.cookie = 'dpr=' + hiDpr + '; path=/; domain=.facebook.com; SameSite=None; Secure';
      document.cookie = 'wd=' + scrW + 'x' + scrH + '; path=/; domain=.facebook.com; SameSite=None; Secure';
    } catch (_) {}

    try {
      if (window.localStorage) {
        localStorage.setItem('html5_video_quality_preference', 'hd');
        localStorage.setItem('m_video_quality', 'hd');
      }
    } catch (_) {}
  }

  // 0B. Write stylesheet ONLY when config changes & pre-warm TLS/QUIC connections to Meta CDN
  var preconnectedHosts = window.__fbPreconnectedHosts || (window.__fbPreconnectedHosts = {});
  function preconnectOrigin(originUrl) {
    if (!originUrl || preconnectedHosts[originUrl]) return;
    var head = document.head || document.documentElement;
    if (!head) return;
    preconnectedHosts[originUrl] = true;
    try {
      var link = document.createElement('link');
      link.rel = 'preconnect';
      link.href = originUrl;
      link.crossOrigin = 'anonymous';
      head.appendChild(link);
    } catch (_) {}
  }

  function ensureBaseStyles() {
    if (!document.head && !document.documentElement) return;
    preconnectOrigin('https://static.xx.fbcdn.net');
    preconnectOrigin('https://scontent.xx.fbcdn.net');
    preconnectOrigin('https://video.xx.fbcdn.net');

    var desiredKey = 'v421_' + (window.__fbAdFreeStickyNav ? '1' : '0') + '_' + (window.__fbAdFreeAiVideoSubs ? '1' : '0');
    var existing = document.getElementById('fb-adfree-style');
    if (existing && existing.getAttribute('data-cfg') === desiredKey) return;

    if (!existing) {
      existing = document.createElement('style');
      existing.id = 'fb-adfree-style';
      (document.head || document.documentElement).appendChild(existing);
    }
    existing.setAttribute('data-cfg', desiredKey);

    var darkSurfaceBg = '#242526';
    var amoledCss = '';
    var forcedThemeCss = '';

    var smartHeaderCss = window.__fbAdFreeStickyNav ? [
      ':root {',
      '  --fb-hdr-tabs-top: 0px;',
      '}',
      '[data-fb-hdr-anc="1"] {',
      '  transform: none !important;',
      '}',
      '[data-fb-hdr-logo="1"],',
      '[data-fb-hdr-tabs="1"] {',
      '  position: fixed !important;',
      '  left: 0px !important;',
      '  right: 0px !important;',
      '  width: 100% !important;',
      '  visibility: visible !important;',
      '  opacity: 1 !important;',
      '  transform: translate3d(0px, 0px, 0px) !important;',
      '  pointer-events: auto !important;',
      '  background-color: #ffffff !important;',
      '}',
      'html[data-fb-dark="1"] [data-fb-hdr-logo="1"],',
      'html[data-fb-dark="1"] [data-fb-hdr-tabs="1"] {',
      '  background-color: ' + darkSurfaceBg + ' !important;',
      '}',
      'html[data-fb-reels="1"] [data-fb-hdr-tabs="1"] {',
      '  background-color: #18191a !important;',
      '}',
      '[data-fb-hdr-logo="1"] {',
      '  top: 0px !important;',
      '  z-index: 2147483001 !important;',
      '}',
      '[data-fb-hdr-tabs="1"] {',
      '  top: var(--fb-hdr-tabs-top, 0px) !important;',
      '  z-index: 2147483000 !important;',
      '  border-bottom: 0.5px solid rgba(0, 0, 0, 0.08);',
      '}',
      'html[data-fb-dark="1"] [data-fb-hdr-tabs="1"],',
      'html[data-fb-reels="1"] [data-fb-hdr-tabs="1"] {',
      '  border-bottom: 0.5px solid rgba(255, 255, 255, 0.10);',
      '}',
      'html[data-fb-hdr-elevated="1"] [data-fb-hdr-tabs="1"] {',
      '  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);',
      '}',
      'html[data-fb-dark="1"][data-fb-hdr-elevated="1"] [data-fb-hdr-tabs="1"] {',
      '  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.45);',
      '}',
      'div[role="tablist"] [role="tab"]:active {',
      '  opacity: 0.72;',
      '}',
      'html[data-fb-composer-open="1"] [data-fb-hdr-logo="1"],',
      'html[data-fb-composer-open="1"] [data-fb-hdr-tabs="1"] {',
      '  z-index: 10 !important;',
      '}',
      'html[data-fb-post-editor="1"] textarea {',
      '  overflow-y: auto !important;',
      '  -webkit-overflow-scrolling: touch !important;',
      '  touch-action: pan-y !important;',
      '}',
      'body {',
      '  -webkit-font-smoothing: antialiased;',
      '  text-rendering: optimizeLegibility;',
      '}',
      'div[data-tracking-duration-id] .native-text,',
      '[role="article"] span,',
      '[role="article"] div[dir="auto"] {',
      '  user-select: text !important;',
      '  -webkit-user-select: text !important;',
      '  -webkit-touch-callout: default !important;',
      '}',
      '.fb-adfree-tr-box {',
      '  display: block !important;',
      '  width: 100% !important;',
      '  box-sizing: border-box !important;',
      '  margin: 6px 0 4px 0 !important;',
      '  padding: 7px 10px !important;',
      '  border-radius: 10px;',
      '  font-size: 13.5px;',
      '  line-height: 1.45;',
      '  background: rgba(24, 119, 242, 0.09);',
      '  border-left: 3px solid #1877F2;',
      '  color: #1C1E21;',
      '  white-space: pre-wrap;',
      '  word-break: break-word;',
      '}',
      '#fb-adfree-ai-sub-overlay {',
      '  position: fixed !important;',
      '  left: 50% !important;',
      '  bottom: 92px !important;',
      '  transform: translateX(-50%) !important;',
      '  max-width: 90vw !important;',
      '  z-index: 2147483002 !important;',
      '  pointer-events: none !important;',
      '  background: rgba(8, 10, 14, 0.84) !important;',
      '  color: #FFFFFF !important;',
      '  font-size: 14.5px !important;',
      '  font-weight: 600 !important;',
      '  line-height: 1.38 !important;',
      '  text-align: center !important;',
      '  padding: 7px 14px !important;',
      '  border-radius: 10px !important;',
      '  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.45) !important;',
      '  text-shadow: 0 1px 3px rgba(0, 0, 0, 0.9) !important;',
      '  opacity: 0;',
      '  transition: opacity 0.16s ease;',
      '  white-space: pre-wrap !important;',
      '}',
      '#fb-adfree-ai-sub-overlay[data-visible="1"] {',
      '  opacity: 1 !important;',
      '}',
      'html[data-fb-dark="1"] .fb-adfree-tr-box {',
      '  background: rgba(69, 153, 255, 0.14);',
      '  color: #E4E6EB;',
      '}',
      'html[data-fb-dark="1"] div[style*="background-color: rgb(255, 255, 255)"],',
      'html[data-fb-dark="1"] div[style*="background-color: rgb(231, 243, 255)"],',
      'html[data-fb-dark="1"] div[style*="background-color: rgb(240, 242, 245)"],',
      'html[data-fb-dark="1"] div[style*="background-color:#ffffff"],',
      'html[data-fb-dark="1"] div[style*="background-color: #ffffff"] {',
      '  background-color: rgba(45, 136, 255, 0.14) !important;',
      '}'
    ].join('\n') : 'div[role="tablist"][data-mcomponent="MContainer"] { pointer-events: auto !important; }';

    existing.textContent = [
      '[data-fb-adfree-hidden="1"] {',
      '  display: none !important;',
      '  height: 0px !important;',
      '  min-height: 0px !important;',
      '  max-height: 0px !important;',
      '  margin: 0px !important;',
      '  padding: 0px !important;',
      '  border: 0px !important;',
      '  overflow: hidden !important;',
      '}',
      '[data-fb-reel-ad-skip="1"] {',
      '  scroll-snap-align: none !important;',
      '  scroll-snap-stop: normal !important;',
      '  opacity: 0 !important;',
      '  pointer-events: none !important;',
      '}',
      'a[href^="intent://"], a[href^="fb://"], a[href*="play.google.com/store/apps/details?id=com.facebook"] { display: none !important; }',
      '[data-sigil*="m-promo-jewel"], [data-sigil*="app-install"], div[id*="mobile_app_upsell"] { display: none !important; }',
      'div[data-bloks-name="bk.components.Flexbox"].wbloks_1 { display: none !important; }',
      '.native-text { -webkit-user-select: text !important; user-select: text !important; }',
      'video { background-color: transparent !important; }',
      'html, body, #screen-root, div[data-mcomponent], div[role="tablist"], [role="tab"], [role="button"], a, button, video { touch-action: manipulation !important; }',
      '* { -webkit-tap-highlight-color: rgba(160, 160, 160, 0.18); }',
      smartHeaderCss,
      forcedThemeCss,
      amoledCss
    ].join('\n');
  }
  ensureBaseStyles();

  // 0C. Zero-Latency Idle Video Pool (harvested strictly on idle!)
  var videoPool = window.__fbVideoPool || (window.__fbVideoPool = { byId: {}, sdPathToHd: {}, recent: [] });

  function decodeEscapedMp4Url(raw) {
    if (!raw) return '';
    return raw
      .replace(/\\\//g, '/')
      .replace(/\\u0025/gi, '%')
      .replace(/\\u0026/gi, '&')
      .replace(/\\u003d/gi, '=')
      .replace(/&amp;/g, '&')
      .replace(/([?&])bytestart=\d+(&?)/gi, '${'$'}1')
      .replace(/([?&])byteend=\d+(&?)/gi, '${'$'}1')
      .replace(/[?&]+${'$'}/, '');
  }

  function mp4PathKey(u) {
    if (!u) return '';
    var q = u.indexOf('?');
    return q === -1 ? u : u.substring(0, q);
  }

  function recordVideoCandidate(vid, url, isHd) {
    var clean = decodeEscapedMp4Url(url);
    if (!clean || clean.indexOf('http') !== 0) return;
    try {
      var mOrigin = clean.match(/^https:\/\/[a-z0-9.-]+\.fbcdn\.net/i);
      if (mOrigin) preconnectOrigin(mOrigin[0]);
    } catch (_) {}

    if (vid) {
      var entry = videoPool.byId[vid] || (videoPool.byId[vid] = { hd: '', sd: '' });
      if (isHd) {
        entry.hd = clean;
        if (entry.sd) videoPool.sdPathToHd[mp4PathKey(entry.sd)] = clean;
      } else {
        if (!entry.sd) entry.sd = clean;
        if (entry.hd) videoPool.sdPathToHd[mp4PathKey(clean)] = entry.hd;
      }
    }
    if (isHd || videoPool.recent.length === 0) {
      if (videoPool.recent[0] !== clean) {
        videoPool.recent.unshift(clean);
        if (videoPool.recent.length > 25) videoPool.recent.pop();
      }
    }
  }

  function harvestMp4UrlsFromText(txt) {
    if (!txt || txt.length < 40 || txt.indexOf('.mp4') === -1) return;
    if (txt.indexOf('playable_url') === -1 &&
        txt.indexOf('progressive_url') === -1 &&
        txt.indexOf('browser_native_') === -1 &&
        txt.indexOf('hd_src') === -1 &&
        txt.indexOf('sd_src') === -1) {
      return;
    }
    try {
      var idAnchorRe = /"(?:video_id|id)"\s*:\s*"?(\d{8,22})"?/g;
      var lastVid = '';
      var mId = idAnchorRe.exec(txt);
      if (mId) lastVid = mId[1];

      var hdRe = /"(?:browser_native_hd_url|playable_url_quality_hd|hd_src_no_ratelimit|hd_src)"\s*:\s*"(https?:[^"]+)"/g;
      var m;
      while ((m = hdRe.exec(txt)) !== null) {
        var sliceBefore = txt.substring(Math.max(0, m.index - 1800), m.index);
        var nearIds = sliceBefore.match(/"(?:video_id|id)"\s*:\s*"?(\d{8,22})"?/g);
        var matchedId = lastVid;
        if (nearIds && nearIds.length > 0) {
          var lastToken = nearIds[nearIds.length - 1].match(/(\d{8,22})/);
          if (lastToken) matchedId = lastToken[1];
        }
        recordVideoCandidate(matchedId, m[1], true);
      }

      var progRe = /"progressive_url"\s*:\s*"(https?:[^"]+)"(?:[^{}]{0,160}"quality"\s*:\s*"(HD|SD)")?/g;
      while ((m = progRe.exec(txt)) !== null) {
        var sb = txt.substring(Math.max(0, m.index - 1800), m.index);
        var nIds = sb.match(/"(?:video_id|id)"\s*:\s*"?(\d{8,22})"?/g);
        var pId = lastVid;
        if (nIds && nIds.length > 0) {
          var lt = nIds[nIds.length - 1].match(/(\d{8,22})/);
          if (lt) pId = lt[1];
        }
        recordVideoCandidate(pId, m[1], m[2] === 'HD');
      }

      var sdRe = /"(?:browser_native_sd_url|playable_url|sd_src_no_ratelimit|sd_src)"\s*:\s*"(https?:[^"]+)"/g;
      while ((m = sdRe.exec(txt)) !== null) {
        var sb2 = txt.substring(Math.max(0, m.index - 1800), m.index);
        var nIds2 = sb2.match(/"(?:video_id|id)"\s*:\s*"?(\d{8,22})"?/g);
        var sId = lastVid;
        if (nIds2 && nIds2.length > 0) {
          var lt2 = nIds2[nIds2.length - 1].match(/(\d{8,22})/);
          if (lt2) sId = lt2[1];
        }
        recordVideoCandidate(sId, m[1], false);
      }
    } catch (_) {}
  }

  if (!window.__fbNetVideoSnifferInstalled) {
    window.__fbNetVideoSnifferInstalled = true;
    function shouldBlockPrivacyRequest(urlStr, bodyData) {
      var u = String(urlStr || '').toLowerCase();
      var b = typeof bodyData === 'string' ? bodyData.toLowerCase() : '';
      if (window.__fbAdFreeStealthStory) {
        if (b.indexOf('storiesupdateseenstate') !== -1 ||
            b.indexOf('story_seen') !== -1 ||
            b.indexOf('direct_seen') !== -1 ||
            u.indexOf('/stories/seen') !== -1) {
          return true;
        }
      }
      if (window.__fbAdFreeBlockMsgSeen) {
        if (u.indexOf('change_read_status') !== -1 ||
            u.indexOf('/ajax/mercury/change_read_status') !== -1 ||
            u.indexOf('/ajax/messaging/typ.php') !== -1 ||
            b.indexOf('mark_read') !== -1 ||
            b.indexOf('delivery_receipts') !== -1 ||
            b.indexOf('messengertypingindicator') !== -1) {
          return true;
        }
      }
      return false;
    }

    // Privacy guard on outgoing fetch() requests (MUST bind `window` as receiver in strict mode to avoid Illegal invocation!)
    try {
      if (typeof window.fetch === 'function') {
        var origFetch = window.fetch;
        window.fetch = function(input, init) {
          try {
            if (window.__fbAdFreeStealthStory || window.__fbAdFreeBlockMsgSeen) {
              var reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
              var reqBody = init && typeof init.body === 'string' ? init.body : '';
              if (shouldBlockPrivacyRequest(reqUrl, reqBody)) {
                return Promise.resolve(new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } }));
              }
            }
          } catch (_) {}
          return origFetch.apply(window, arguments);
        };
      }
    } catch (_) {}

    // Defer XHR payload scanning to idle time so "Xem thêm", "Bình luận", & Tab Switches have 0ms main-thread overhead!
    try {
      var origXhrOpen = XMLHttpRequest.prototype.open;
      XMLHttpRequest.prototype.open = function(method, url) {
        this.__fbReqUrl = String(url || '');
        return origXhrOpen.apply(this, arguments);
      };
      var origXhrSend = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.send = function(body) {
        try {
          if ((window.__fbAdFreeStealthStory || window.__fbAdFreeBlockMsgSeen) && shouldBlockPrivacyRequest(this.__fbReqUrl, body)) {
            try { this.abort(); } catch (_) {}
            return;
          }
        } catch (_) {}
        this.addEventListener('load', function() {
          try {
            if (!this.responseType || this.responseType === 'text') {
              var payload = this.responseText;
              if (payload && payload.length >= 60 && payload.length <= 450000) {
                var runIdleHarvest = function() {
                  harvestMp4UrlsFromText(payload);
                  harvestSubtitleUrlsFromText(payload);
                };
                if (window.requestIdleCallback) {
                  window.requestIdleCallback(runIdleHarvest, { timeout: 900 });
                } else {
                  setTimeout(runIdleHarvest, 280);
                }
              }
            }
          } catch (_) {}
        }, { passive: true });
        return origXhrSend.apply(this, arguments);
      };
    } catch (_) {}
  }

  // If already bound to the live document.body, refresh styles/header & run a lightweight incremental pass
  if (window.__fbAdFreeActiveBody && window.__fbAdFreeActiveBody === document.body) {
    if (typeof window.__fbAdFreeSyncHeader === 'function') window.__fbAdFreeSyncHeader();
    if (typeof window.__fbAdFreeRunScan === 'function') window.__fbAdFreeRunScan();
    return;
  }

  var SPONSORED_WORDS = [
    'Được tài trợ', 'Duoc tai tro', 'Sponsored',
    'Quan hệ hợp tác trả phí', 'Paid partnership',
    'Tài trợ bởi', 'Paid for by',
    'Gesponsert', 'Sponsorlu', 'Sponsorowane', 'Bersponsor', 'Ditaja',
    'Disponsori', 'Sponzorováno', 'Sponsoreret', 'Publicidad',
    'Sponsorisée', 'Sponsorisé', 'Sponsorizzato', 'Hirdetés',
    'Gesponsord', 'Sponset', 'Patrocinado', 'Sponsorizat',
    'Sponzorované', 'Sponsoroitu', 'Sponsrat', 'Реклама',
    '광고', '贊助', '赞助内容', '広告', 'Anzeige'
  ];

  var escapedWords = SPONSORED_WORDS.map(function(w) {
    return w.replace(/[.*+?^${'$'}{}()|[\]\\]/g, '\\${'$'}&');
  }).join('|');

  var SPONSORED_GLOBE_REGEX = new RegExp('(' + escapedWords + ')[\\s\\S]{0,80}?󰞋', 'i');
  var SPONSORED_LINE_REGEX = new RegExp('(?:^|[\\n·•⋅∙|])\\s*(' + escapedWords + ')(?:\\s*[·•⋅∙|:\\n]|\\s*󰞋|\\s*${'$'})', 'i');
  var REEL_SPONSORED_REGEX = new RegExp('(?:^|\\s|📢)(' + escapedWords + ')(?:\\s|·|󰞋|${'$'})', 'i');

  function isDesktopMode() {
    return document.querySelector('html[id="facebook"]') !== null;
  }

  function isFeedHome() {
    var p = window.location.pathname || '/';
    return (p === '/' || p === '') &&
      (window.location.hostname === 'm.facebook.com' || window.location.hostname === 'www.facebook.com');
  }

  function notifyAdHidden(reason) {
    try {
      if (window.FbAiBridge && window.FbAiBridge.onDomAdHidden) {
        window.FbAiBridge.onDomAdHidden(reason);
      }
    } catch (_) {}
  }

  function collapseGapSibling(gapEl) {
    if (!gapEl || gapEl.nodeType !== 1) return;
    if (gapEl.getAttribute('data-fb-adfree-hidden') === '1') return;
    if ((gapEl.textContent || '').trim() === '' &&
        gapEl.children.length === 0 &&
        gapEl.offsetHeight <= 28) {
      gapEl.setAttribute('data-fb-adfree-hidden', '1');
    }
  }

  function hideFeedContainer(container, reason) {
    if (!container || container.getAttribute('data-fb-adfree-hidden') === '1') return;
    if (container.id === 'screen-root' || container.id === 'viewport' || container.getAttribute('role') === 'main') return;
    if (container.querySelectorAll && container.querySelectorAll('div[data-tracking-duration-id]').length > 2) return;

    container.setAttribute('data-fb-adfree-hidden', '1');
    collapseGapSibling(container.previousElementSibling);
    notifyAdHidden(reason);
  }

  // 1. Stationary Pinned Toolbar (Original 100% Native Facebook 6-Tab Order, Zero Reordering!)
  var hdrElevated = false;
  var lastSyncedTabbar = null;
  var lastSyncedLogoBar = null;
  var lastSyncedPath = '';
  var tabSwitchFastLaneUntilMs = 0;

  function setHeaderHiddenState() {}

  function setHeaderElevatedState(nextElevated) {
    if (hdrElevated === nextElevated) return;
    hdrElevated = nextElevated;
    var rootEl = document.documentElement;
    if (!rootEl) return;
    if (nextElevated) {
      rootEl.setAttribute('data-fb-hdr-elevated', '1');
    } else {
      rootEl.removeAttribute('data-fb-hdr-elevated');
    }
  }

  window.__fbRevealHeaderNow = function() {};

  function clearSmartHeaderDom() {
    var rootEl = document.documentElement;
    if (rootEl) {
      rootEl.removeAttribute('data-fb-hdr-elevated');
    }
    hdrElevated = false;
    lastSyncedTabbar = null;
    lastSyncedLogoBar = null;
    lastSyncedPath = '';
    document.querySelectorAll('[data-fb-hdr-logo="1"]').forEach(function(el) { el.removeAttribute('data-fb-hdr-logo'); });
    document.querySelectorAll('[data-fb-hdr-tabs="1"]').forEach(function(el) { el.removeAttribute('data-fb-hdr-tabs'); });
    document.querySelectorAll('[data-fb-hdr-anc="1"]').forEach(function(el) { el.removeAttribute('data-fb-hdr-anc'); });
    document.querySelectorAll('[data-fb-hdr-spacer]').forEach(function(el) {
      if (el.parentNode) el.parentNode.removeChild(el);
    });
  }

  function findActiveTabbar() {
    var list = document.querySelectorAll('div[role="tablist"][data-mcomponent="MContainer"]');
    for (var i = list.length - 1; i >= 0; i--) {
      var candidate = list[i];
      if (candidate.closest('[aria-hidden="true"]')) continue;
      var h = candidate.offsetHeight || parseFloat(candidate.style.height) || 0;
      var w = candidate.offsetWidth || 0;
      if (h >= 34 && h <= 68 && w >= window.innerWidth * 0.8) {
        return candidate;
      }
    }
    return null;
  }

  function findHomeLogoBar(tabbar) {
    if (!isFeedHome()) return null;

    if (tabbar) {
      var prev = tabbar.previousElementSibling;
      if (prev && prev.hasAttribute('data-fb-hdr-spacer')) {
        prev = prev.previousElementSibling;
      }
      if (prev && !prev.contains(tabbar) && !prev.closest('[aria-hidden="true"]') &&
          !prev.hasAttribute('data-tracking-duration-id') && !prev.querySelector('div[data-type="vscroller"]')) {
        var pw = prev.offsetWidth || 0;
        var ph = prev.offsetHeight || parseFloat(prev.style.height) || 0;
        if (pw >= window.innerWidth * 0.85 && ph >= 36 && ph <= 68 &&
            prev.querySelector('[aria-label*="Facebook"], [aria-label*="Tìm kiếm"], [aria-label*="Search"], svg')) {
          return prev;
        }
      }
    }

    var markers = document.querySelectorAll(
      'div[aria-label*="Facebook"], [aria-label="Tìm kiếm trên Facebook"], [aria-label="Search Facebook"], [aria-label="Tìm kiếm"], [aria-label="Search"]'
    );
    for (var i = 0; i < markers.length; i++) {
      var m = markers[i];
      if (!m.offsetWidth || m.closest('[aria-hidden="true"]') || m.closest('[data-tracking-duration-id]')) continue;
      if (tabbar && tabbar.contains(m)) continue;
      var cur = m;
      while (cur && cur !== document.body && cur !== document.documentElement) {
        if (cur.id === 'screen-root' || cur.getAttribute('data-type') === 'vscroller') break;
        if (tabbar && (cur === tabbar || cur.contains(tabbar) || tabbar.contains(cur))) break;
        var w = cur.offsetWidth || 0;
        var h = cur.offsetHeight || parseFloat(cur.style.height) || 0;
        if (w >= window.innerWidth * 0.85 && h >= 36 && h <= 68) {
          return cur;
        }
        cur = cur.parentElement;
      }
    }
    return null;
  }

  function ensureInFlowSpacerIfNeeded(bar, key, barHeight) {
    if (!bar || !bar.parentNode) return;
    var prev = bar.previousElementSibling;
    if (prev && prev.getAttribute('data-fb-hdr-spacer') === key) {
      var desiredPx = barHeight + 'px';
      if (prev.style.height !== desiredPx) prev.style.height = desiredPx;
      return;
    }
    var cs = window.getComputedStyle ? window.getComputedStyle(bar) : null;
    var origPos = cs ? cs.position : '';
    if (origPos !== 'static' && origPos !== 'relative' && origPos !== 'sticky') {
      return;
    }
    var parentEl = bar.parentElement;
    var parentInlineH = parentEl ? parseFloat(parentEl.style.height || '0') : 0;
    if (parentEl && parentEl.children.length === 1 && parentInlineH >= barHeight - 3 && parentInlineH <= barHeight + 6) {
      return;
    }
    var spacer = document.createElement('div');
    spacer.setAttribute('data-fb-hdr-spacer', key);
    spacer.style.height = barHeight + 'px';
    spacer.style.width = '100%';
    spacer.style.flexShrink = '0';
    spacer.style.pointerEvents = 'none';
    bar.parentNode.insertBefore(spacer, bar);
  }

  function removeStaleSpacer(key) {
    document.querySelectorAll('[data-fb-hdr-spacer="' + key + '"]').forEach(function(sp) {
      if (sp.parentNode) sp.parentNode.removeChild(sp);
    });
  }

  function neutralizeTransformedAncestors(bar) {
    if (!bar || !window.getComputedStyle) return;
    var anc = bar.parentElement;
    while (anc && anc !== document.body && anc !== document.documentElement) {
      var tr = window.getComputedStyle(anc).transform;
      if (tr && tr !== 'none') {
        anc.setAttribute('data-fb-hdr-anc', '1');
      }
      anc = anc.parentElement;
    }
  }

  function isPostEditorRoute() {
    var path = (window.location.pathname || '').toLowerCase();
    return path.indexOf('/composer') !== -1 || path.indexOf('/edit') !== -1 || path.indexOf('/sharer') !== -1;
  }

  function isCommentsScreenOpen() {
    var path = (window.location.pathname || '').toLowerCase();
    var search = (window.location.search || '').toLowerCase();
    if (path.indexOf('/comment') !== -1 || search.indexOf('comment_id=') !== -1) return true;
    var headings = document.querySelectorAll('.native-text, h1, h2, span, div[role="heading"]');
    var lim = Math.min(headings.length, 36);
    for (var i = 0; i < lim; i++) {
      var h = headings[i];
      var txt = (h.textContent || '').trim();
      if (txt === 'Bình luận' || txt === 'Comments' || txt === 'Câu trả lời' || txt === 'Replies') {
        var r = h.getBoundingClientRect ? h.getBoundingClientRect() : null;
        if (r && r.top >= 0 && r.top <= 95 && r.height >= 14 && r.height <= 48) {
          return true;
        }
      }
    }
    return false;
  }

  function isComposerOrDialogOpen() {
    if (isPostEditorRoute() || isCommentsScreenOpen()) return true;
    return document.querySelector('div[role="dialog"]') !== null;
  }

  function syncSmartHeader() {
    var rootEl = document.documentElement;
    if (rootEl) {
      if (isPostEditorRoute()) {
        if (rootEl.getAttribute('data-fb-post-editor') !== '1') rootEl.setAttribute('data-fb-post-editor', '1');
      } else if (rootEl.hasAttribute('data-fb-post-editor')) {
        rootEl.removeAttribute('data-fb-post-editor');
      }
    }
    if (isComposerOrDialogOpen()) {
      if (rootEl && rootEl.getAttribute('data-fb-composer-open') !== '1') {
        rootEl.setAttribute('data-fb-composer-open', '1');
      }
      return;
    } else if (rootEl && rootEl.hasAttribute('data-fb-composer-open')) {
      rootEl.removeAttribute('data-fb-composer-open');
    }

    if (!window.__fbAdFreeStickyNav || isDesktopMode()) {
      clearSmartHeaderDom();
      return;
    }

    var tabbar = findActiveTabbar();
    if (!tabbar) {
      clearSmartHeaderDom();
      return;
    }

    var curPath = window.location.pathname || '/';
    if (tabbar === lastSyncedTabbar && curPath === lastSyncedPath && tabbar.getAttribute('data-fb-hdr-tabs') === '1') {
      if (lastSyncedLogoBar && !document.contains(lastSyncedLogoBar)) {
        lastSyncedLogoBar = null;
      } else {
        return;
      }
    }

    var logoBar = findHomeLogoBar(tabbar);
    lastSyncedTabbar = tabbar;
    lastSyncedLogoBar = logoBar;
    lastSyncedPath = curPath;
    var navH = logoBar ? Math.min(64, Math.max(40, Math.round(logoBar.offsetHeight || parseFloat(logoBar.style.height) || 48))) : 0;
    var tabH = Math.min(64, Math.max(40, Math.round(tabbar.offsetHeight || parseFloat(tabbar.style.height) || 48)));

    document.querySelectorAll('[data-fb-hdr-logo="1"]').forEach(function(el) {
      if (el !== logoBar) el.removeAttribute('data-fb-hdr-logo');
    });
    document.querySelectorAll('[data-fb-hdr-tabs="1"]').forEach(function(el) {
      if (el !== tabbar) el.removeAttribute('data-fb-hdr-tabs');
    });

    if (logoBar) {
      if (logoBar.getAttribute('data-fb-hdr-logo') !== '1') {
        ensureInFlowSpacerIfNeeded(logoBar, 'logo', navH);
        logoBar.setAttribute('data-fb-hdr-logo', '1');
        neutralizeTransformedAncestors(logoBar);
      }
    } else {
      removeStaleSpacer('logo');
    }

    if (tabbar.getAttribute('data-fb-hdr-tabs') !== '1') {
      ensureInFlowSpacerIfNeeded(tabbar, 'tabs', tabH);
      tabbar.setAttribute('data-fb-hdr-tabs', '1');
      neutralizeTransformedAncestors(tabbar);
    }

    var rootStyle = document.documentElement.style;
    var desiredTabsTop = navH + 'px';
    if (rootStyle.getPropertyValue('--fb-hdr-tabs-top') !== desiredTabsTop) {
      rootStyle.setProperty('--fb-hdr-tabs-top', desiredTabsTop);
    }

    var scroller = document.querySelector('div[data-type="vscroller"][data-is-pull-to-refresh-allowed="true"]');
    if (scroller) {
      if (isFeedHome() && scroller.style.paddingBottom !== '0px') {
        scroller.style.paddingBottom = '0px';
      }
      var spinner = scroller.querySelector('.pull-to-refresh-spinner-container');
      if (spinner && spinner.style.zIndex !== '2147483002') {
        spinner.style.zIndex = '2147483002';
      }
    }
  }
  window.__fbAdFreeSyncHeader = syncSmartHeader;

  if (!window.__fbSmartScrollBound) {
    window.__fbSmartScrollBound = true;

    var onAnyVerticalScroll = function(ev) {
      if (!window.__fbAdFreeStickyNav) return;
      var t = ev ? ev.target : null;
      var currentY = 0;

      if (!t || t === document || t === document.documentElement || t === document.body || t === window) {
        currentY = window.pageYOffset || document.documentElement.scrollTop || 0;
      } else if (t.nodeType === 1) {
        if (t.clientHeight < 240 || t.clientWidth < window.innerWidth * 0.75 || t.scrollHeight <= t.clientHeight + 32) {
          return;
        }
        currentY = t.scrollTop || 0;
      } else {
        return;
      }
      setHeaderElevatedState(currentY > 14);
    };

    document.addEventListener('scroll', onAnyVerticalScroll, { capture: true, passive: true });
    window.addEventListener('scroll', onAnyVerticalScroll, { passive: true });

    // Universal Interaction Fast-Lane: yield background scans on ANY tap (Tabs, "Xem thêm", "Bình luận") for instant 0ms response!
    document.addEventListener('pointerdown', function(ev) {
      var t = ev && ev.target;
      if (!t || !t.closest) return;
      if (t.tagName === 'TEXTAREA' || t.tagName === 'INPUT' || (t.closest && t.closest('textarea, input, [contenteditable="true"]'))) {
        tabSwitchFastLaneUntilMs = (Date.now ? Date.now() : 0) + 300;
        return;
      }
      // If user explicitly taps a long video (>15m) after it ended, allow manual replay
      var tappedVideo = t.tagName === 'VIDEO' ? t : (t.closest ? t.closest('video') : null);
      if (tappedVideo) {
        tappedVideo.removeAttribute('data-fb-long-ended-at');
        tappedVideo.setAttribute('data-fb-user-played', '1');
      } else {
        var nearVideoBox = t.closest ? t.closest('div[data-tracking-duration-id], [role="article"]') : null;
        if (nearVideoBox) {
          var nv = nearVideoBox.querySelector('video');
          if (nv) nv.setAttribute('data-fb-user-played', '1');
        }
        document.querySelectorAll('video[data-fb-long-ended-at]').forEach(function(lv) {
          lv.removeAttribute('data-fb-long-ended-at');
        });
      }
      var isTab = t.closest('[role="tab"]') !== null;
      var isInteractive = isTab || t.closest('[role="button"], a, button, .native-text') !== null;
      if (isInteractive) {
        tabSwitchFastLaneUntilMs = (Date.now ? Date.now() : 0) + (isTab ? 180 : 140);
      }
    }, { capture: true, passive: true });

    // Optional Accidental-Tap Confirmation for Like & Add Friend (Facebook Plus / Wolf)
    document.addEventListener('click', function(ev) {
      if (!window.__fbAdFreeConfirmTap) return;
      var t = ev && ev.target;
      if (!t || !t.closest) return;
      var btn = t.closest('div[role="button"], button, a[role="button"]');
      if (!btn || btn.getAttribute('data-fb-tap-ok') === '1') return;
      var aria = (btn.getAttribute('aria-label') || '').trim().toLowerCase();
      var txt = (btn.textContent || '').trim().toLowerCase();
      var pressed = (btn.getAttribute('aria-pressed') || '').toLowerCase() === 'true';
      if (pressed) return;
      var isLikeBtn = (aria === 'thích' || aria === 'like' || txt === 'thích' || txt === 'like');
      var isAddFriendBtn = (aria.indexOf('thêm bạn bè') === 0 || aria.indexOf('add friend') === 0 || txt === 'thêm bạn bè' || txt === 'add friend');
      if (!isLikeBtn && !isAddFriendBtn) return;
      var promptMsg = isLikeBtn ? 'Xác nhận Thích nội dung này?' : 'Xác nhận gửi lời mời kết bạn?';
      if (!window.confirm(promptMsg)) {
        ev.preventDefault();
        ev.stopImmediatePropagation();
      } else {
        btn.setAttribute('data-fb-tap-ok', '1');
        setTimeout(function(b) { b.removeAttribute('data-fb-tap-ok'); }, 1500, btn);
      }
    }, true);
  }

  // 2A. Disallow auto-looping for long videos (> 15 minutes = 900 seconds)
  var LONG_VIDEO_NO_LOOP_SEC = 900;
  function enforceNoLoopForLongVideos(v) {
    if (!v || v.getAttribute('data-fb-noloop-bound') === '1') return;
    v.setAttribute('data-fb-noloop-bound', '1');
    var stripLoopIfLong = function() {
      try {
        if (isFinite(v.duration) && v.duration > LONG_VIDEO_NO_LOOP_SEC) {
          if (v.loop) v.loop = false;
          if (v.hasAttribute('loop')) v.removeAttribute('loop');
        }
      } catch (_) {}
    };
    v.addEventListener('loadedmetadata', stripLoopIfLong, { passive: true });
    v.addEventListener('durationchange', stripLoopIfLong, { passive: true });
    v.addEventListener('ended', function() {
      try {
        if (isFinite(v.duration) && v.duration > LONG_VIDEO_NO_LOOP_SEC) {
          v.loop = false;
          v.removeAttribute('loop');
          v.setAttribute('data-fb-long-ended-at', String(Date.now ? Date.now() : 1));
          v.pause();
        }
      } catch (_) {}
    }, true);
    v.addEventListener('play', function() {
      try {
        // Optional: block Feed video autoplay until user explicitly taps the video (never blocks Reels tab)
        var isReelsPage = document.documentElement.getAttribute('data-fb-reels') === '1' || (window.location.pathname || '').indexOf('/reel') === 0;
        if (window.__fbAdFreeNoAutoplay && !isReelsPage && v.getAttribute('data-fb-user-played') !== '1') {
          v.pause();
          return;
        }
        if (isFinite(v.duration) && v.duration > LONG_VIDEO_NO_LOOP_SEC) {
          stripLoopIfLong();
          var endedAt = parseInt(v.getAttribute('data-fb-long-ended-at') || '0', 10);
          var now = Date.now ? Date.now() : 0;
          if (endedAt > 0 && (now - endedAt) < 5000) {
            v.pause();
          }
        }
      } catch (_) {}
    }, true);
    stripLoopIfLong();
  }

  // 2. Bandwidth-Smart HD Video Upgrader & Next-Video Pre-Warmer
  function tryUpgradeProgressiveVideoToHd(v) {
    if (!v || v.getAttribute('data-fb-hd-swapped') === '1') return;
    var src = v.currentSrc || v.src || '';
    if (!src || src.indexOf('http') !== 0 || src.indexOf('blob:') === 0) return;

    var key = mp4PathKey(src);
    var hdTarget = videoPool.sdPathToHd[key] || '';
    // Never fallback to window.location videoId inside Reels (SPA URL lags behind scroll and would overwrite next Reel with duplicate video!)
    if (!hdTarget && !(v.closest && v.closest('div.vertically-snappable'))) {
      var ctx = findContextPermalinkAndVideoId(v);
      if (ctx.videoId && videoPool.byId[ctx.videoId] && videoPool.byId[ctx.videoId].hd) {
        hdTarget = videoPool.byId[ctx.videoId].hd;
      }
    }
    if (hdTarget && mp4PathKey(hdTarget) !== key) {
      v.setAttribute('data-fb-hd-swapped', '1');
      try {
        var resumeTime = v.currentTime || 0;
        var shouldPlay = !v.paused;
        v.src = hdTarget;
        if (resumeTime > 0.1) v.currentTime = resumeTime;
        if (shouldPlay) {
          var p = v.play();
          if (p && p.catch) p.catch(function() {});
        }
      } catch (_) {}
    }
  }

  var videoIo = window.__fbVideoPreloadObserver;
  if (!videoIo && typeof IntersectionObserver === 'function') {
    videoIo = new IntersectionObserver(function(entries) {
      for (var i = 0; i < entries.length; i++) {
        var entry = entries[i];
        var v = entry.target;
        if (!v || v.closest('[data-fb-adfree-hidden="1"]')) continue;
        if (entry.isIntersecting) {
          v.playsInline = true;
          if (v.preload !== 'auto') v.preload = 'auto';
          enforceNoLoopForLongVideos(v);
          tryUpgradeProgressiveVideoToHd(v);
          var s = v.currentSrc || v.src || '';
          if (s.indexOf('https://') === 0) {
            var m = s.match(/^https:\/\/[a-z0-9.-]+\.fbcdn\.net/i);
            if (m) preconnectOrigin(m[0]);
          }
        } else if (entry.boundingClientRect && (entry.boundingClientRect.bottom < -900 || entry.boundingClientRect.top > 1100)) {
          if (!v.paused) {
            try { v.pause(); } catch (_) {}
          }
          if (v.preload === 'auto') v.preload = 'metadata';
        }
      }
    }, { rootMargin: '180px 0px 580px 0px' });
    window.__fbVideoPreloadObserver = videoIo;
  }

  function observeNewVideosAndPreconnectMedia() {
    var vids = document.querySelectorAll('video:not([data-fb-vid-obs="1"])');
    for (var i = 0; i < vids.length; i++) {
      var v = vids[i];
      v.setAttribute('data-fb-vid-obs', '1');
      v.playsInline = true;
      enforceNoLoopForLongVideos(v);
      v.addEventListener('loadedmetadata', function() {
        tryUpgradeProgressiveVideoToHd(this);
      }, { passive: true });
      if (videoIo) videoIo.observe(v);
    }
    if (!window.__fbImgEdgePreconnected) {
      var sampleImg = document.querySelector('img[src*=".fbcdn.net"]');
      if (sampleImg && sampleImg.src) {
        var mImg = sampleImg.src.match(/^https:\/\/[a-z0-9.-]+\.fbcdn\.net/i);
        if (mImg) {
          window.__fbImgEdgePreconnected = true;
          preconnectOrigin(mImg[0]);
        }
      }
    }
  }

  // 3. O(1) Incremental Feed Ad Scanner
  function inspectSingleFeedUnit(container) {
    if (!container || container.getAttribute('data-fb-adfree-hidden') === '1') return;
    if (container.getAttribute('data-fb-checked') === '1') return;
    if (container.querySelectorAll('div[data-tracking-duration-id]').length > 1) return;

    var dataFt = container.getAttribute('data-ft') || '';
    if (dataFt.indexOf('"is_sponsored":1') !== -1 || dataFt.indexOf('"ad_id"') !== -1 ||
        container.querySelector('a[href*="/ads/about"], a[href*="ad_id="]')) {
      hideFeedContainer(container, 'mobile_ad_link');
      return;
    }

    var spans = container.querySelectorAll('.native-text > span, .native-text, [aria-label]');
    if (spans.length === 0) return;

    var limit = Math.min(spans.length, 10);
    for (var j = 0; j < limit; j++) {
      var sp = spans[j];
      var aria = sp.getAttribute ? (sp.getAttribute('aria-label') || '') : '';
      if (aria && aria.length <= 120 && (SPONSORED_GLOBE_REGEX.test(aria) || SPONSORED_LINE_REGEX.test(aria))) {
        hideFeedContainer(container, 'mobile_aria_sponsored');
        return;
      }
      var txt = sp.textContent || '';
      if (txt.length >= 2 && txt.length <= 140 && (SPONSORED_GLOBE_REGEX.test(txt) || SPONSORED_LINE_REGEX.test(txt))) {
        hideFeedContainer(container, 'mobile_text_sponsored');
        return;
      }
    }

    if (isFeedHome() && !isCommentsScreenOpen()) {
      var fullHeadTxt = (container.textContent || '').slice(0, 200).toLowerCase();
      if (fullHeadTxt.indexOf('phù hợp nhất') !== -1 ||
          fullHeadTxt.indexOf('tất cả bình luận') !== -1 ||
          fullHeadTxt.indexOf('bình luận dưới tên') !== -1 ||
          fullHeadTxt.indexOf('most relevant') !== -1 ||
          fullHeadTxt.indexOf('all comments') !== -1) {
        container.setAttribute('data-fb-checked', '1');
        return;
      }
      if (window.__fbAdFreeHideSuggested && container.hasAttribute('data-tracking-duration-id')) {
        var dotSpan = container.querySelector('div[data-mcomponent="TextArea"][data-type="text"][data-tti-phase="-1"] .native-text > span');
        var hasFollowBtn = fullHeadTxt.indexOf('theo dõi') !== -1 || fullHeadTxt.indexOf('follow') !== -1 || fullHeadTxt.indexOf('tham gia') !== -1 || fullHeadTxt.indexOf('join') !== -1;
        if (dotSpan && (dotSpan.textContent || '').trim() === '•' && hasFollowBtn) {
          hideFeedContainer(container, 'suggested_post');
          return;
        }
        for (var s = 0; s < limit; s++) {
          var st = (spans[s].textContent || '').trim().toLowerCase();
          if (st === 'gợi ý cho bạn' || st === 'suggested for you') {
            hideFeedContainer(container, 'suggested_phrase');
            return;
          }
        }
      }
      if (window.__fbAdFreeHidePymk && container.querySelector('.hscroller')) {
        var fullLower = (container.textContent || '').slice(0, 160).toLowerCase();
        if (fullLower.indexOf('những người bạn có thể biết') !== -1 || fullLower.indexOf('people you may know') !== -1) {
          hideFeedContainer(container, 'pymk_hidden');
          return;
        }
      }
      if (window.__fbAdFreeHideFeedReels) {
        var reelHeader = container.querySelector('.fl.ac .native-text');
        if (reelHeader) {
          var rt = (reelHeader.textContent || '').trim();
          if (rt === '󰣝' || rt.toLowerCase() === 'reels') {
            hideFeedContainer(container, 'feed_reels_tray');
            return;
          }
        }
      }
    }

    container.setAttribute('data-fb-checked', '1');
  }

  function scanFeedUnitsInRoot(root) {
    if (!root || !root.querySelectorAll || isCommentsScreenOpen()) return;
    if (isDesktopMode()) {
      var cometUnits = root.querySelectorAll('[role="article"]:not([data-fb-checked="1"]), div.sponsored_ad');
      for (var c = 0; c < cometUnits.length; c++) {
        var cu = cometUnits[c];
        if (cu.classList && cu.classList.contains('sponsored_ad')) {
          hideFeedContainer(cu, 'desktop_sponsored');
          continue;
        }
        var cSpans = cu.querySelectorAll('span, a[role="link"]');
        if (cSpans.length === 0) continue;
        var cLim = Math.min(cSpans.length, 24);
        var hit = false;
        for (var k = 0; k < cLim; k++) {
          var ct = cSpans[k].textContent || '';
          if (ct.length >= 2 && ct.length <= 120 && (SPONSORED_GLOBE_REGEX.test(ct) || SPONSORED_LINE_REGEX.test(ct))) {
            hideFeedContainer(cu, 'comet_sponsored');
            hit = true;
            break;
          }
        }
        if (!hit) cu.setAttribute('data-fb-checked', '1');
      }
      return;
    }

    // Optional: Hide Stories Tray on Home Feed (fast-path guarded)
    if (isFeedHome()) {
      var existingHiddenStories = document.querySelectorAll('[data-fb-story-tray="1"]');
      if (!window.__fbAdFreeHideStories) {
        for (var hs = 0; hs < existingHiddenStories.length; hs++) {
          existingHiddenStories[hs].removeAttribute('data-fb-adfree-hidden');
        }
      } else if (existingHiddenStories.length === 0) {
        var createStoryEls = document.querySelectorAll('[aria-label*="Tạo tin"], [aria-label*="Create story"], a[href*="/stories/create"]');
        for (var cs = 0; cs < createStoryEls.length; cs++) {
          var tray = createStoryEls[cs].closest('div[data-tracking-duration-id], div[data-type="hscroller"]');
          if (tray && tray.parentElement && tray.getAttribute('data-type') === 'hscroller') {
            tray = tray.parentElement;
          }
          if (tray && tray.offsetHeight > 0 && tray.offsetHeight < 360) {
            tray.setAttribute('data-fb-story-tray', '1');
            tray.setAttribute('data-fb-adfree-hidden', '1');
          }
        }
      }
    }

    var selector = [
      'div[data-type="vscroller"] div[data-tracking-duration-id]:not([data-fb-checked="1"]):not([data-fb-adfree-hidden="1"])',
      'div[data-status-bar-color] > div[data-mcomponent="MContainer"] > div[data-mcomponent="MContainer"]:not([data-fb-checked="1"]):not([data-fb-adfree-hidden="1"])',
      'div[data-mcomponent="MContainer"].m.bg-s3 > div[data-mcomponent="MContainer"]:not([data-fb-checked="1"]):not([data-fb-adfree-hidden="1"])'
    ].join(',');

    var units = root.querySelectorAll(selector);
    for (var i = 0; i < units.length; i++) {
      inspectSingleFeedUnit(units[i]);
    }
  }

  // 4. Ahead-of-Time Reels Pre-Scanner & Bandwidth-Focused Pre-Buffer (`div.vertically-snappable`)
  function findScrollableParent(el) {
    var p = el ? el.parentElement : null;
    while (p && p !== document.body) {
      if (p.scrollHeight > p.clientHeight + 80) return p;
      p = p.parentElement;
    }
    return document.scrollingElement || document.documentElement;
  }

  function processReelSlides(root) {
    if (!root || !root.querySelectorAll) return;
    var slides = root.querySelectorAll('div.vertically-snappable:not([data-fb-reel-checked="1"])');
    for (var i = 0; i < slides.length; i++) {
      var reel = slides[i];
      var spans = reel.querySelectorAll('span, .native-text');
      if (spans.length === 0) continue;

      var isAd = false;
      for (var j = 0; j < spans.length; j++) {
        var t = (spans[j].textContent || '').trim();
        if (t.length >= 2 && t.length <= 45 && REEL_SPONSORED_REGEX.test(t)) {
          isAd = true;
          break;
        }
      }

      reel.setAttribute('data-fb-reel-checked', '1');

      if (!isAd) {
        var orgVid = reel.querySelector('video');
        if (orgVid) {
          orgVid.playsInline = true;
          var r = reel.getBoundingClientRect ? reel.getBoundingClientRect() : null;
          // Focus full 5G/Wi-Fi bandwidth on active + immediately next Reel so ABR locks 720p/1080p HD!
          if (!r || (r.top >= -window.innerHeight * 0.4 && r.top <= window.innerHeight * 1.35)) {
            orgVid.preload = 'auto';
          }
          tryUpgradeProgressiveVideoToHd(orgVid);
        }
        continue;
      }

      reel.setAttribute('data-fb-reel-ad', '1');
      var adVideos = reel.querySelectorAll('video');
      for (var v = 0; v < adVideos.length; v++) {
        try {
          adVideos[v].muted = true;
          adVideos[v].pause();
          adVideos[v].removeAttribute('src');
          adVideos[v].load();
        } catch (_) {}
      }
      notifyAdHidden('reel_ad_prescanned');

      var rect = reel.getBoundingClientRect ? reel.getBoundingClientRect() : null;
      var vh = window.innerHeight || 800;
      var isCenteredOnScreen = rect && rect.top > -(vh * 0.30) && rect.top < (vh * 0.55);

      // NEVER collapse height of any Reel slide (even offscreen) — Bloks virtualizer computes
      // scroll index via scrollTop / vh, so collapsing height causes duplicate Reels or jumping to #1!
      reel.setAttribute('data-fb-reel-ad-skip', '1');

      if (isCenteredOnScreen) {
        var nextReel = reel.nextElementSibling;
        while (nextReel && nextReel.getAttribute('data-fb-reel-ad') === '1') {
          nextReel = nextReel.nextElementSibling;
        }
        if (nextReel) {
          var scroller = findScrollableParent(reel);
          var stepH = (rect && rect.height > 200) ? rect.height : vh;
          try {
            if (scroller && typeof scroller.scrollBy === 'function') {
              scroller.scrollBy({ top: stepH, behavior: 'smooth' });
            } else if (nextReel.scrollIntoView) {
              nextReel.scrollIntoView({ behavior: 'smooth', block: 'start' });
            }
          } catch (_) {}
        }
      }
    }
  }

  // 5. Lightweight Upsell Cleaner (never touches post-edit / composer toolbars!)
  function hideOpenAppUpsells(root) {
    if (isComposerOrDialogOpen()) return;
    var bottomFixed = (root || document).querySelectorAll('.bottom.fixed-container:not([data-fb-adfree-hidden="1"])');
    for (var b = 0; b < bottomFixed.length; b++) {
      var bf = bottomFixed[b];
      if (!bf.hasAttribute('data-shift-on-keyboard-shown') && !bf.querySelector('input, textarea, [contenteditable="true"]')) {
        var bfTxt = (bf.textContent || '').trim().toLowerCase();
        var isUpsellBar = bfTxt.indexOf('mở ứng dụng') !== -1 ||
          bfTxt.indexOf('open app') !== -1 ||
          bfTxt.indexOf('dùng ứng dụng') !== -1 ||
          bfTxt.indexOf('tải ứng dụng') !== -1;
        if (isUpsellBar) {
          var hAttr = parseInt(bf.getAttribute('data-actual-height') || '0', 10);
          if ((hAttr > 0 && hAttr < 95) || (bf.offsetHeight > 0 && bf.offsetHeight < 95)) {
            bf.setAttribute('data-fb-adfree-hidden', '1');
          }
        }
      }
    }

    var buttons = (root || document).querySelectorAll('div[role="button"]:not([data-fb-btn-checked="1"]), a[role="button"]:not([data-fb-btn-checked="1"])');
    for (var i = 0; i < buttons.length; i++) {
      var btn = buttons[i];
      btn.setAttribute('data-fb-btn-checked', '1');
      var rawTxt = (btn.textContent || '').trim();
      if (!rawTxt || rawTxt.length > 28) continue;
      var lower = rawTxt.toLowerCase();
      if (rawTxt.indexOf('󱥬') !== -1 ||
          lower === 'mở ứng dụng' ||
          lower === 'open app' ||
          lower === 'dùng ứng dụng' ||
          (lower.indexOf('mở ứng d') === 0 && lower.length <= 24)) {
        if (btn.offsetHeight > 0 && btn.offsetHeight <= 85 && btn.offsetWidth <= 260) {
          btn.setAttribute('data-fb-adfree-hidden', '1');
        }
      }
    }
  }

  // 5B. Align Reels Header Search (🔍) & Profile (👤) Icons Cleanly to the Right Edge
  function alignReelsTopIconsRight() {
    if (document.documentElement.getAttribute('data-fb-reels') !== '1') return;
    try {
      var titleEl = null;
      var textNodes = document.querySelectorAll('.native-text, span, h1, div[role="heading"]');
      var lim = Math.min(textNodes.length, 40);
      for (var i = 0; i < lim; i++) {
        var tn = textNodes[i];
        if ((tn.textContent || '').trim() === 'Reels' && !tn.closest('[aria-hidden="true"]')) {
          var tr = tn.getBoundingClientRect();
          if (tr.top >= 4 && tr.top <= 125 && tr.left < 110 && tr.height >= 16 && tr.height <= 48) {
            titleEl = tn;
            break;
          }
        }
      }
      if (!titleEl) return;
      // Fast-path skip if Reels top icons are already aligned for current viewport width
      var alreadyAligned = document.querySelectorAll('[data-fb-reel-aligned-w="' + window.innerWidth + '"]');
      if (alreadyAligned.length >= 2) return;
      var titleRect = titleEl.getBoundingClientRect();
      var candidates = document.querySelectorAll('div[role="button"], a[role="button"], button');
      var rowIcons = [];
      for (var j = 0; j < candidates.length; j++) {
        var btn = candidates[j];
        if (btn.getAttribute('data-fb-adfree-hidden') === '1' || btn.closest('[aria-hidden="true"]') || btn.closest('div[role="tablist"]')) continue;
        var br = btn.getBoundingClientRect();
        if (br.width < 20 || br.width > 64 || br.height < 20 || br.height > 64) continue;
        if (Math.abs(br.top - titleRect.top) > 26) continue;
        if (br.left <= titleRect.right + 8) continue;
        rowIcons.push(btn);
      }
      if (rowIcons.length === 0 || rowIcons.length > 3) return;

      var maxOrigRight = 0;
      for (var k = 0; k < rowIcons.length; k++) {
        var icon = rowIcons[k];
        var savedRight = icon.getAttribute('data-fb-reel-orig-right');
        var origR;
        if (savedRight !== null && savedRight !== '') {
          origR = parseFloat(savedRight);
        } else {
          origR = icon.getBoundingClientRect().right;
          icon.setAttribute('data-fb-reel-orig-right', String(Math.round(origR)));
        }
        if (origR > maxOrigRight) maxOrigRight = origR;
      }

      var targetRight = window.innerWidth - 14;
      var shiftX = Math.round(targetRight - maxOrigRight);
      if (shiftX > 20 && shiftX < window.innerWidth * 0.65) {
        var shiftStr = 'translate3d(' + shiftX + 'px, 0px, 0px)';
        for (var m = 0; m < rowIcons.length; m++) {
          if (rowIcons[m].style.transform !== shiftStr) {
            rowIcons[m].style.transform = shiftStr;
          }
          rowIcons[m].setAttribute('data-fb-reel-aligned-w', String(window.innerWidth));
        }
      }
    } catch (_) {}
  }

  // 5C. Zero-Lag Idle Tracker for Viewed Posts & Reels History
  var lastRecordedHistoryKey = '';
  function recordViewedContentIdle() {
    if (!window.FbAiBridge || !window.FbAiBridge.onContentViewed) return;
    try {
      var href = window.location.href || '';
      var path = window.location.pathname || '';
      var isReelsView = document.documentElement.getAttribute('data-fb-reels') === '1' || path.indexOf('/reel') === 0;

      if (isReelsView) {
        var slides = document.querySelectorAll('div.vertically-snappable');
        var activeSlide = null;
        for (var i = 0; i < slides.length; i++) {
          var sr = slides[i].getBoundingClientRect();
          if (sr.top < window.innerHeight * 0.45 && sr.bottom > window.innerHeight * 0.55) {
            activeSlide = slides[i];
            break;
          }
        }
        var reelUrl = href;
        var reelId = parseVideoIdFromUrl(href);
        if (activeSlide) {
          var rLink = activeSlide.querySelector('a[href*="/reel/"]');
          if (rLink) {
            var rh = rLink.href || rLink.getAttribute('href') || '';
            var rid = parseVideoIdFromUrl(rh);
            if (rid) {
              reelId = rid;
              reelUrl = rh.indexOf('http') === 0 ? rh : ('https://m.facebook.com' + (rh.charAt(0) === '/' ? '' : '/') + rh);
            }
          }
        }
        if (!reelId && path.indexOf('/reel') !== 0) return;
        var rAuthor = '';
        var rTitle = '';
        var scope = activeSlide || document.body;
        var rTexts = scope.querySelectorAll('.native-text, span');
        for (var j = 0; j < Math.min(rTexts.length, 32); j++) {
          var rt = (rTexts[j].textContent || '').trim();
          if (!rt || rt.length < 2 || rt === 'Reels' || rt === 'Theo dõi' || rt === 'Đang theo dõi' || rt === 'Follow' || /^[\d.,]+[kKmM]?$/.test(rt)) continue;
          if (!rAuthor && rt.length <= 42) {
            rAuthor = rt;
          } else if (!rTitle && rt.length > 6 && rt !== rAuthor) {
            rTitle = rt.slice(0, 100);
            break;
          }
        }
        var rKey = 'reel_' + (reelId || reelUrl);
        if (rKey !== lastRecordedHistoryKey) {
          lastRecordedHistoryKey = rKey;
          var rThumb = extractThumbnailFromScope(scope, true);
          window.FbAiBridge.onContentViewed(rKey, 'reel', rAuthor || 'Facebook Reels', rTitle, reelUrl, rThumb);
        }
        return;
      }

      // Direct Post / Watch / Photo Permalink
      if (path.indexOf('/posts/') !== -1 || path.indexOf('/story.php') !== -1 || path.indexOf('/permalink.php') !== -1 || path.indexOf('/watch') === 0 || path.indexOf('/videos/') !== -1) {
        var pKey = 'post_' + href;
        if (pKey !== lastRecordedHistoryKey) {
          lastRecordedHistoryKey = pKey;
          var pTitle = (document.title || '').replace(/\s*\|\s*Facebook$/i, '').trim();
          var pThumb = extractThumbnailFromScope(document.body, false);
          window.FbAiBridge.onContentViewed(pKey, 'post', 'Bài viết Facebook', pTitle.slice(0, 100), href, pThumb);
        }
        return;
      }

      // Home Feed: record the post currently centered in viewport if it has a real permalink
      if (isFeedHome()) {
        var feedUnits = document.querySelectorAll('div[data-type="vscroller"] div[data-tracking-duration-id]:not([data-fb-adfree-hidden="1"])');
        var midY = window.innerHeight * 0.45;
        for (var f = 0; f < feedUnits.length; f++) {
          var fu = feedUnits[f];
          var fr = fu.getBoundingClientRect();
          if (fr.top <= midY && fr.bottom >= midY && fr.height >= 140) {
            var pLink = fu.querySelector('a[href*="/posts/"], a[href*="story_fbid="], a[href*="/permalink/"], a[href*="/reel/"], a[href*="/videos/"]');
            if (!pLink) break;
            var rawH = pLink.href || pLink.getAttribute('href') || '';
            var fullUrl = rawH.indexOf('http') === 0 ? rawH : ('https://m.facebook.com' + (rawH.charAt(0) === '/' ? '' : '/') + rawH);
            if (!fullUrl.startsWith('http')) break;
            var fType = fullUrl.indexOf('/reel/') !== -1 ? 'reel' : 'post';
            var fKey = fType + '_' + fullUrl;
            if (fKey === lastRecordedHistoryKey) break;
            var fTexts = fu.querySelectorAll('.native-text');
            var fAuthor = '';
            var fTitle = '';
            for (var t = 0; t < Math.min(fTexts.length, 14); t++) {
              var txt = (fTexts[t].textContent || '').trim();
              if (!txt || txt.length < 2) continue;
              if (!fAuthor && txt.length <= 48) {
                fAuthor = txt;
              } else if (!fTitle && txt.length >= 12 && txt !== fAuthor) {
                fTitle = txt.slice(0, 100);
                break;
              }
            }
            var fThumb = extractThumbnailFromScope(fu, fType === 'reel');
            lastRecordedHistoryKey = fKey;
            window.FbAiBridge.onContentViewed(fKey, fType, fAuthor || 'Facebook', fTitle, fullUrl, fThumb);
            break;
          }
        }
      }
    } catch (_) {}
  }

  function extractThumbnailFromScope(scope, isReel) {
    try {
      if (!scope) return '';
      var isValidThumbUrl = function(u) {
        if (!u || typeof u !== 'string') return false;
        if (u.indexOf('https://') !== 0 && u.indexOf('http://') !== 0) return false;
        if (u.indexOf('/images/emoji') !== -1 || u.indexOf('static.xx.fbcdn.net/rsrc.php') !== -1) return false;
        return u.length <= 1200;
      };
      // 1. Video poster attribute (best for Reels & inline videos)
      var vids = scope.querySelectorAll('video[poster]');
      for (var v = 0; v < vids.length; v++) {
        var poster = vids[v].getAttribute('poster') || '';
        if (isValidThumbUrl(poster)) return poster;
      }
      // 2. Largest visible content <img> (skip tiny avatars/icons)
      var imgs = scope.querySelectorAll('img[src]');
      var bestImg = '';
      var bestArea = 0;
      for (var i = 0; i < Math.min(imgs.length, 24); i++) {
        var im = imgs[i];
        var src = im.currentSrc || im.src || im.getAttribute('src') || '';
        if (!isValidThumbUrl(src)) continue;
        var rect = im.getBoundingClientRect ? im.getBoundingClientRect() : null;
        var w = rect ? rect.width : (im.naturalWidth || 0);
        var h = rect ? rect.height : (im.naturalHeight || 0);
        if (w < 68 || h < 68) continue;
        var area = w * h;
        if (area > bestArea) {
          bestArea = area;
          bestImg = src;
        }
      }
      if (bestImg) return bestImg;
      // 3. Bloks CSS background-image fallback (common for m.facebook.com photos & Reel covers)
      var bgEls = scope.querySelectorAll('div[style*="background-image"], i[style*="background-image"]');
      for (var b = 0; b < Math.min(bgEls.length, 16); b++) {
        var el = bgEls[b];
        var br = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        if (br && (br.width < 68 || br.height < 68)) continue;
        var st = el.style && el.style.backgroundImage ? el.style.backgroundImage : '';
        var m = st.match(/url\(["']?(https?:\/\/[^"')]+)["']?\)/i);
        if (m && isValidThumbUrl(m[1])) return m[1];
      }
      // 4. Fallback to og:image on direct permalink pages
      if (!isReel) {
        var og = document.querySelector('meta[property="og:image"]');
        var ogUrl = og ? (og.getAttribute('content') || '') : '';
        if (isValidThumbUrl(ogUrl)) return ogUrl;
      }
      // 5. Fallback to author avatar if no media attachment exists
      for (var a = 0; a < Math.min(imgs.length, 10); a++) {
        var aSrc = imgs[a].currentSrc || imgs[a].src || '';
        if (isValidThumbUrl(aSrc)) return aSrc;
      }
    } catch (_) {}
    return '';
  }

  // 5b. Unread Notifications & Messenger Badge Detector (idle-only, zero polling, tablist-guarded)
  var lastReportedNotifCount = -1;
  var lastReportedMsgCount = -1;
  function detectUnreadBadgesIdle() {
    try {
      if (!window.FbAiBridge || !window.FbAiBridge.onUnreadCountsDetected) return;
      var tablist = document.querySelector('div[role="tablist"]');
      if (!tablist) return; // Do NOT emit 0 when tablist is hidden (e.g., Reels/Dialogs) to avoid false re-alerts!
      var notifCount = 0;
      var msgCount = 0;
      var items = tablist.querySelectorAll('[role="tab"], [role="button"], a[href]');
      for (var i = 0; i < items.length; i++) {
        var el = items[i];
        var aria = (el.getAttribute('aria-label') || '').toLowerCase();
        var href = (el.getAttribute('href') || '').toLowerCase();
        var isNotifTab = aria.indexOf('thông báo') !== -1 || aria.indexOf('notification') !== -1 || href.indexOf('/notifications') !== -1;
        var isMsgTab = aria.indexOf('tin nhắn') !== -1 || aria.indexOf('messenger') !== -1 || aria.indexOf('message') !== -1 || href.indexOf('/messages') !== -1;
        if (!isNotifTab && !isMsgTab) continue;

        var combined = aria + ' ' + (el.textContent || '');
        var numMatch = combined.match(/(\d{1,3})\+?/);
        if (!numMatch) continue;
        var count = parseInt(numMatch[1], 10);
        if (isNaN(count) || count <= 0) continue;
        if (isNotifTab) {
          notifCount = Math.max(notifCount, count);
        } else if (isMsgTab) {
          msgCount = Math.max(msgCount, count);
        }
      }
      if (notifCount === 0 && document.title) {
        var titleMatch = document.title.match(/^\((\d{1,3})\)\s*/);
        if (titleMatch) {
          notifCount = parseInt(titleMatch[1], 10) || 0;
        }
      }
      if (notifCount !== lastReportedNotifCount || msgCount !== lastReportedMsgCount) {
        lastReportedNotifCount = notifCount;
        lastReportedMsgCount = msgCount;
        window.FbAiBridge.onUnreadCountsDetected(notifCount, msgCount);
      }
    } catch (_) {}
  }

  // 5c. Universal Auto-Translate (Multi-Language Target, Bloks-safe insertion & scroll-aware)
  var trSeq = window.__fbTrSeq || 1;
  var VI_DIACRITICS_RE = /[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]/i;
  var JA_KANA_RE = /[\u3040-\u30ff]/;
  var KO_HANGUL_RE = /[\uac00-\ud7af]/;
  var CJK_RE = /[\u3400-\u9fff]/;
  var NON_LATIN_LANG_RE = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af\u0e00-\u0e7f\u0400-\u04ff\u0600-\u06ff\u0900-\u097f]/;

  function getTranslationPrefix() {
    var tl = window.__fbAdFreeTargetLang || 'vi';
    if (tl === 'en') return 'Translated: ';
    if (tl === 'ja') return '翻訳: ';
    if (tl === 'ko') return '번역: ';
    if (tl === 'zh') return '翻译: ';
    return 'Dịch: ';
  }

  function clearAllTranslationNodes() {
    var oldBoxes = document.querySelectorAll('.fb-adfree-tr-box');
    for (var r = 0; r < oldBoxes.length; r++) {
      if (oldBoxes[r].parentNode) oldBoxes[r].parentNode.removeChild(oldBoxes[r]);
    }
    document.querySelectorAll('[data-fb-tr-state]').forEach(function(el) {
      el.removeAttribute('data-fb-tr-state');
      el.removeAttribute('data-fb-tr-id');
    });
  }

  window.__fbApplyTranslation = function(nodeId, translatedText) {
    try {
      if (!window.__fbAdFreeAutoTranslate || !nodeId || !translatedText) return;
      var host = document.querySelector('[data-fb-tr-id="' + nodeId + '"]');
      if (!host) return;
      host.setAttribute('data-fb-tr-state', 'done');
      var anchor = host.closest('div[data-mcomponent="TextArea"]') || host;
      if (!anchor || !anchor.parentNode) return;
      var label = getTranslationPrefix() + translatedText;
      if (anchor.nextElementSibling && anchor.nextElementSibling.getAttribute('data-fb-tr-for') === nodeId) {
        anchor.nextElementSibling.textContent = label;
        return;
      }
      var box = document.createElement('div');
      box.className = 'fb-adfree-tr-box';
      box.setAttribute('data-fb-tr-for', nodeId);
      box.textContent = label;
      anchor.parentNode.insertBefore(box, anchor.nextSibling);
    } catch (_) {}
  };

  function needsTranslationForTarget(txt, targetLang) {
    if (!txt) return false;
    if (/^https?:\/\/\S+$/i.test(txt)) return false;
    var hasNonLatin = NON_LATIN_LANG_RE.test(txt);
    if (!hasNonLatin && txt.length < 10) return false;
    if (hasNonLatin && txt.length < 4) return false;

    if (targetLang === 'vi') {
      if (VI_DIACRITICS_RE.test(txt)) return false;
      if (hasNonLatin) return true;
      var enWords = txt.match(/[A-Za-z]{2,}/g);
      return !!(enWords && enWords.length >= 3);
    }
    if (targetLang === 'en') {
      return VI_DIACRITICS_RE.test(txt) || hasNonLatin;
    }
    if (targetLang === 'ja') {
      if (JA_KANA_RE.test(txt)) return false;
      return VI_DIACRITICS_RE.test(txt) || hasNonLatin || ((txt.match(/[A-Za-z]{2,}/g) || []).length >= 3);
    }
    if (targetLang === 'ko') {
      if (KO_HANGUL_RE.test(txt)) return false;
      return VI_DIACRITICS_RE.test(txt) || hasNonLatin || ((txt.match(/[A-Za-z]{2,}/g) || []).length >= 3);
    }
    if (targetLang === 'zh') {
      if (CJK_RE.test(txt) && !JA_KANA_RE.test(txt) && !KO_HANGUL_RE.test(txt)) return false;
      return VI_DIACRITICS_RE.test(txt) || hasNonLatin || ((txt.match(/[A-Za-z]{2,}/g) || []).length >= 3);
    }
    return false;
  }

  function runAutoTranslateIdle() {
    try {
      if (!window.__fbAdFreeAutoTranslate) {
        clearAllTranslationNodes();
        return;
      }
      if (window.__fbAdFreeResetTranslations) {
        window.__fbAdFreeResetTranslations = false;
        clearAllTranslationNodes();
      }
      if (!window.FbAiBridge || !window.FbAiBridge.requestAutoTranslate) return;
      if (isPostEditorRoute()) return;

      var targetLang = window.__fbAdFreeTargetLang || 'vi';
      // Never inject inline .fb-adfree-tr-box inside Reels (div.vertically-snappable) because Reels bottom
      // caption & music rows use fixed/absolute positioning and inline boxes overlap text!
      // Reels uses the dedicated top Native AI Subtitle Pill instead.
      var nodes = document.querySelectorAll(
        'div[data-mcomponent="TextArea"] .native-text, ' +
        'div[data-tracking-duration-id] .native-text, ' +
        'div[role="dialog"] .native-text, ' +
        '[role="article"] div[dir="auto"]'
      );
      var UI_CHROME_RE = /^(?:reels|facebook|theo dõi|đang theo dõi|follow|following|thích|like|bình luận|comment|chia sẻ|share|xem thêm|see more|trả lời|reply|được tài trợ|sponsored|\d+[.,]?\d*[kKmM]?|15\+|\d+\s*(?:phút|giờ|ngày|tuần|tháng|năm|m|h|d|w))$/i;
      var sentCount = 0;
      var vh = window.innerHeight || 800;
      for (var i = 0; i < nodes.length && sentCount < 10; i++) {
        var el = nodes[i];
        if (el.getAttribute('data-fb-tr-state')) continue;
        if (el.closest('[data-fb-adfree-hidden="1"], [data-fb-reel-ad="1"], div.vertically-snappable, [role="tablist"], textarea, [contenteditable="true"], .fb-adfree-tr-box')) continue;
        var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        if (!rect || rect.height < 14 || rect.width < 36 || rect.bottom < -160 || rect.top > vh + 360) continue;
        var txt = (el.textContent || '').replace(/\s*\.{3}\s*(?:xem thêm|see more)\s*$/i, '').trim();
        if (!txt || UI_CHROME_RE.test(txt) || /^[♫♪🎵🎶]/.test(txt)) {
          el.setAttribute('data-fb-tr-state', 'skip');
          continue;
        }
        // On m.facebook.com Bloks, post bodies & Reels captions with "... Xem thêm" are wrapped in div[role="button"]!
        // Only skip short UI buttons/links; ALWAYS translate real caption/post content.
        if (el.closest('a[href], button') && txt.length < 18 && !NON_LATIN_LANG_RE.test(txt)) {
          el.setAttribute('data-fb-tr-state', 'skip');
          continue;
        }
        if (!needsTranslationForTarget(txt, targetLang)) {
          el.setAttribute('data-fb-tr-state', 'skip');
          continue;
        }
        var id = 'tr_' + (trSeq++);
        window.__fbTrSeq = trSeq;
        el.setAttribute('data-fb-tr-state', 'req');
        el.setAttribute('data-fb-tr-id', id);
        window.FbAiBridge.requestAutoTranslate(id, txt.slice(0, 680));
        sentCount++;
      }
    } catch (_) {}
  }

  if (!window.__fbTranslateScrollHooked) {
    window.__fbTranslateScrollHooked = true;
    var trScrollTimer = 0;
    var onTranslateScroll = function() {
      if (!window.__fbAdFreeAutoTranslate) return;
      if (trScrollTimer) clearTimeout(trScrollTimer);
      trScrollTimer = setTimeout(function() {
        trScrollTimer = 0;
        runAutoTranslateIdle();
      }, 280);
    };
    window.addEventListener('scroll', onTranslateScroll, { passive: true, capture: true });
  }

  // 5d. AI Video & Reels Subtitles Engine (WebVTT / TextTracks + XHR Captions + Live DOM Captions -> Target Language)
  var subPool = window.__fbSubUrlPool || (window.__fbSubUrlPool = []);
  var subCueCache = window.__fbSubCueCache || (window.__fbSubCueCache = {});
  var subHideTimer = 0;
  var subSeq = window.__fbSubSeq || 1;
  var lastSubRaw = '';
  var lastSubSeqApplied = '';

  function ensureAiSubtitleOverlay() {
    var box = document.getElementById('fb-adfree-ai-sub-overlay');
    if (!box && document.body) {
      box = document.createElement('div');
      box.id = 'fb-adfree-ai-sub-overlay';
      box.setAttribute('data-visible', '0');
      document.body.appendChild(box);
    }
    return box;
  }

  function hideAiSubtitleOverlay() {
    var box = document.getElementById('fb-adfree-ai-sub-overlay');
    if (box) box.setAttribute('data-visible', '0');
  }

  function harvestSubtitleUrlsFromText(rawText) {
    if (!rawText || typeof rawText !== 'string' || rawText.length < 24) return;
    if (rawText.indexOf('.vtt') === -1 && rawText.indexOf('.srt') === -1 && rawText.indexOf('captions_url') === -1 && rawText.indexOf('subtitles_src') === -1) return;
    try {
      var re = /"(?:captions_url|subtitles_src|caption_url|subtitle_url|uri)"\s*:\s*"(https?:\\\/\\\/[^"]+(?:\.vtt|\.srt|caption|subtitl)[^"]*)"/gi;
      var m;
      while ((m = re.exec(rawText)) !== null) {
        var clean = m[1].replace(/\\\//g, '/').replace(/\\u0026/g, '&').replace(/&amp;/g, '&');
        if (clean.indexOf('https://') === 0 && subPool.indexOf(clean) === -1) {
          subPool.push(clean);
          if (subPool.length > 24) subPool.shift();
        }
      }
    } catch (_) {}
  }

  function parseTimestampSec(ts) {
    var p = ts.replace(',', '.').trim().split(':');
    if (p.length === 3) return parseFloat(p[0]) * 3600 + parseFloat(p[1]) * 60 + parseFloat(p[2]);
    if (p.length === 2) return parseFloat(p[0]) * 60 + parseFloat(p[1]);
    return 0;
  }

  function parseWebVttOrSrtCues(text) {
    var cues = [];
    if (!text) return cues;
    var blocks = text.replace(/\r/g, '').split(/\n\n+/);
    for (var i = 0; i < blocks.length; i++) {
      var lines = blocks[i].trim().split('\n');
      for (var j = 0; j < lines.length; j++) {
        var tm = lines[j].match(/(\d{1,2}:\d{2}(?::\d{2})?[.,]\d{3})\s*-->\s*(\d{1,2}:\d{2}(?::\d{2})?[.,]\d{3})/);
        if (tm) {
          var start = parseTimestampSec(tm[1]);
          var end = parseTimestampSec(tm[2]);
          var body = lines.slice(j + 1).join(' ').replace(/<[^>]+>/g, '').trim();
          if (body && end > start) cues.push({ start: start, end: end, text: body });
          break;
        }
      }
    }
    return cues;
  }

  function emitVideoSubtitleCandidate(rawCue) {
    try {
      if (!window.__fbAdFreeAiVideoSubs || !rawCue) return;
      var cleaned = String(rawCue).replace(/\s+/g, ' ').trim();
      if (cleaned.length < 2 || cleaned === lastSubRaw) return;
      var targetLang = window.__fbAdFreeTargetLang || 'vi';
      if (!needsTranslationForTarget(cleaned, targetLang)) return;
      lastSubRaw = cleaned;
      if (window.FbAiBridge && window.FbAiBridge.requestVideoSubtitleTranslate) {
        var sid = 'sub_' + (subSeq++);
        window.__fbSubSeq = subSeq;
        lastSubSeqApplied = sid;
        window.FbAiBridge.requestVideoSubtitleTranslate(sid, cleaned.slice(0, 340));
      }
    } catch (_) {}
  }

  window.__fbApplyVideoSubtitle = function(seqId, translatedText) {
    try {
      if (!window.__fbAdFreeAiVideoSubs || !translatedText) return;
      if (lastSubSeqApplied && seqId !== lastSubSeqApplied) return;
      var box = ensureAiSubtitleOverlay();
      if (!box) return;
      box.textContent = translatedText;
      box.setAttribute('data-visible', '1');
      if (subHideTimer) clearTimeout(subHideTimer);
      subHideTimer = setTimeout(hideAiSubtitleOverlay, 4500);
    } catch (_) {}
  };

  function bindAiSubtitlesToVideo(video) {
    if (!video || video.getAttribute('data-fb-sub-bound') === '1') return;
    video.setAttribute('data-fb-sub-bound', '1');

    var bindTracks = function() {
      try {
        if (!video.textTracks) return;
        for (var t = 0; t < video.textTracks.length; t++) {
          var tr = video.textTracks[t];
          if (tr.__fbSubHooked) continue;
          tr.__fbSubHooked = true;
          if (window.__fbAdFreeAiVideoSubs && tr.mode === 'disabled') {
            tr.mode = 'hidden';
          }
          tr.addEventListener('cuechange', function() {
            if (!window.__fbAdFreeAiVideoSubs || video.paused) return;
            var active = this.activeCues;
            if (!active || active.length === 0) return;
            var parts = [];
            for (var c = 0; c < active.length; c++) {
              if (active[c] && active[c].text) parts.push(String(active[c].text).replace(/<[^>]+>/g, '').trim());
            }
            if (parts.length > 0) emitVideoSubtitleCandidate(parts.join(' '));
          });
        }
      } catch (_) {}
    };

    var lastTickMs = 0;
    video.addEventListener('playing', function() {
      if (!window.__fbAdFreeAiVideoSubs) return;
      bindTracks();
      if (subPool.length > 0 && !video.__fbSubFetchedUrl) {
        var latestUrl = subPool[subPool.length - 1];
        video.__fbSubFetchedUrl = latestUrl;
        if (!subCueCache[latestUrl] && typeof window.fetch === 'function') {
          subCueCache[latestUrl] = [];
          window.fetch(latestUrl, { credentials: 'include' })
            .then(function(r) { return r && r.ok ? r.text() : ''; })
            .then(function(txt) {
              if (txt) subCueCache[latestUrl] = parseWebVttOrSrtCues(txt);
            })
            .catch(function() {});
        }
      }
    }, { passive: true });

    video.addEventListener('pause', hideAiSubtitleOverlay, { passive: true });
    video.addEventListener('ended', hideAiSubtitleOverlay, { passive: true });

    video.addEventListener('timeupdate', function() {
      if (!window.__fbAdFreeAiVideoSubs || video.paused) return;
      var now = Date.now ? Date.now() : 0;
      if (now - lastTickMs < 260) return;
      lastTickMs = now;
      var url = video.__fbSubFetchedUrl;
      var cues = url ? subCueCache[url] : null;
      if (cues && cues.length > 0) {
        var ct = video.currentTime || 0;
        for (var k = 0; k < cues.length; k++) {
          if (ct >= cues[k].start && ct <= cues[k].end) {
            emitVideoSubtitleCandidate(cues[k].text);
            return;
          }
        }
      }
      // Fallback: inspect live DOM caption overlays rendered inside the video container
      var host = video.closest('div.vertically-snappable, div[data-tracking-duration-id], [role="article"]') || video.parentElement;
      if (host) {
        var capNodes = host.querySelectorAll('[aria-live="polite"], [data-testid*="caption"], [class*="caption"], [class*="subtitle"]');
        for (var ci = 0; ci < capNodes.length; ci++) {
          var ctTxt = (capNodes[ci].textContent || '').trim();
          if (ctTxt.length >= 2 && ctTxt.length <= 240) {
            emitVideoSubtitleCandidate(ctTxt);
            break;
          }
        }
      }
    }, { passive: true });
  }

  window.__fbHasPlayingVideo = function() {
    try {
      var vids = document.querySelectorAll('video');
      var vh = window.innerHeight || 800;
      for (var i = 0; i < vids.length; i++) {
        var v = vids[i];
        if (v.paused || v.ended || v.readyState < 2) continue;
        var r = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
        if (r && r.width >= 140 && r.height >= 140 && r.bottom > 60 && r.top < vh - 60) {
          return true;
        }
      }
    } catch (_) {}
    return false;
  };

  function syncAiVideoSubtitlesPass() {
    if (!window.__fbAdFreeAiVideoSubs) {
      hideAiSubtitleOverlay();
      return;
    }
    var vids = document.querySelectorAll('video');
    for (var i = 0; i < vids.length; i++) {
      var v = vids[i];
      if (v.getAttribute('data-fb-sub-bound') !== '1') {
        bindAiSubtitlesToVideo(v);
      }
      // If the video was already playing before user toggled AI Subtitles ON, trigger track/sub binding immediately!
      if (!v.paused && !v.ended) {
        try { v.dispatchEvent(new Event('playing')); } catch (_) {}
      }
    }
  }

  // 6. Edge-to-Edge Status Bar Theme Sync & One-Shot SSR Script Scanner
  var lastReportedColor = '';
  function hasVisibleReelPlayer() {
    var snaps = document.querySelectorAll('div.vertically-snappable');
    for (var i = 0; i < snaps.length; i++) {
      if (snaps[i].offsetHeight > 220 && !snaps[i].closest('[aria-hidden="true"]')) return true;
    }
    return false;
  }

  function detectDarkBodyBackground() {
    try {
      if (!window.getComputedStyle) return false;
      var candidates = [
        document.querySelector('div[role="tablist"]'),
        document.getElementById('screen-root'),
        document.body
      ];
      for (var i = 0; i < candidates.length; i++) {
        var target = candidates[i];
        if (!target) continue;
        var bg = window.getComputedStyle(target).backgroundColor || '';
        var m = bg.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([0-9.]+))?\)/);
        if (m) {
          var a = m[4] !== undefined ? parseFloat(m[4]) : 1;
          if (a < 0.5) continue;
          var r = parseInt(m[1], 10), g = parseInt(m[2], 10), b = parseInt(m[3], 10);
          var lum = r * 0.299 + g * 0.587 + b * 0.114;
          return lum < 100;
        }
      }
    } catch (_) {}
    return false;
  }

  function syncStatusBarTheme() {
    try {
      var path = window.location.pathname || '';
      var isReelsOrStory = path.indexOf('/reel') === 0 || path.indexOf('/stories') === 0 || hasVisibleReelPlayer();
      var rootEl = document.documentElement;
      rootEl.removeAttribute('data-fb-theme');
      rootEl.removeAttribute('data-fb-amoled');
      if (isReelsOrStory) {
        rootEl.setAttribute('data-fb-reels', '1');
      } else {
        rootEl.removeAttribute('data-fb-reels');
      }

      var metaTheme = document.querySelector('meta[name="theme-color"]');
      var rawColor = metaTheme ? (metaTheme.getAttribute('content') || '').trim().toLowerCase() : '';
      var isDarkPage = isReelsOrStory ||
        rawColor === '#000000' ||
        rawColor === '#18191a' ||
        rawColor === '#242526' ||
        detectDarkBodyBackground();

      var effectiveColor;
      if (isReelsOrStory) {
        effectiveColor = '#18191a';
      } else if (isDarkPage) {
        effectiveColor = (rawColor && rawColor.indexOf('#') === 0 && rawColor !== '#ffffff') ? rawColor : '#242526';
      } else {
        effectiveColor = (rawColor && rawColor.indexOf('#') === 0) ? rawColor : '#ffffff';
      }

      if (isDarkPage) {
        rootEl.setAttribute('data-fb-dark', '1');
      } else {
        rootEl.removeAttribute('data-fb-dark');
      }

      if (effectiveColor && effectiveColor !== lastReportedColor && window.FbAiBridge && window.FbAiBridge.onThemeColorChanged) {
        lastReportedColor = effectiveColor;
        window.FbAiBridge.onThemeColorChanged(effectiveColor);
      }
    } catch (_) {}
  }

  function scanInitialScriptsOnce() {
    if (window.__fbInitialScriptsScanned) return;
    try {
      var scripts = document.scripts;
      if (!scripts || scripts.length < 3) return;
      window.__fbInitialScriptsScanned = true;
      for (var i = 0; i < scripts.length; i++) {
        var txt = scripts[i].textContent || '';
        if (!txt) continue;
        harvestMp4UrlsFromText(txt);
        if (!window.__fbViewerSyncedOnce && txt.indexOf('CurrentUserInitialData') !== -1) {
          var mUid = txt.match(/"USER_ID"\s*:\s*"(\d{5,})"/);
          var mName = txt.match(/"CurrentUserInitialData"\s*,\s*\[\]\s*,\s*\{[^}]{0,900}?"NAME"\s*:\s*"((?:\\.|[^"\\])+)"/);
          var uid = mUid ? mUid[1] : '';
          var name = '';
          if (mName) {
            try { name = JSON.parse('"' + mName[1] + '"'); } catch (_) { name = mName[1]; }
          }
          if (uid || name) {
            window.__fbViewerSyncedOnce = true;
            if (window.FbAiBridge && window.FbAiBridge.onViewerDetected) {
              window.FbAiBridge.onViewerDetected(uid, name, '');
            }
          }
        }
      }
    } catch (_) {}
  }

  // 7. 3-Layer Media Extractor (Supports MSE `blob:` Reels/Videos, Progressive HD MP4s, `<img>`, `<svg><image>`, & CSS bg!)
  function parseVideoIdFromUrl(u) {
    if (!u) return '';
    var m = u.match(/\/reel\/(\d{6,24})/) ||
            u.match(/\/videos\/(?:[^/]+\/)?(\d{6,24})/) ||
            u.match(/[?&]v=(\d{6,24})/) ||
            u.match(/story_fbid=(\d{6,24})/);
    return m ? m[1] : '';
  }

  function findContextPermalinkAndVideoId(videoEl) {
    var locHref = window.location.href || '';
    var vid = parseVideoIdFromUrl(locHref);
    var permalink = vid ? locHref : '';

    var scope = videoEl ? (videoEl.closest('div.vertically-snappable, [data-tracking-duration-id], [role="article"]') || videoEl.parentElement) : null;
    if (scope) {
      var dataVid = scope.getAttribute('data-video-id') || (videoEl && videoEl.getAttribute('data-video-id')) || '';
      if (dataVid && !vid) vid = dataVid;
      var links = scope.querySelectorAll('a[href*="/reel/"], a[href*="/videos/"], a[href*="/watch/"], a[href*="story_fbid="]');
      for (var i = 0; i < links.length; i++) {
        var href = links[i].href || links[i].getAttribute('href') || '';
        var lid = parseVideoIdFromUrl(href);
        if (lid) {
          vid = lid;
          permalink = href.indexOf('http') === 0 ? href : ('https://m.facebook.com' + (href.charAt(0) === '/' ? '' : '/') + href);
          break;
        }
      }
    }
    return { videoId: vid, permalink: permalink || locHref };
  }

  window.__fbExtractActiveMediaUrl = function() {
    try {
      var allScripts = document.scripts;
      for (var s = 0; s < allScripts.length; s++) {
        if (!allScripts[s].hasAttribute('data-fb-mp4-scanned')) {
          allScripts[s].setAttribute('data-fb-mp4-scanned', '1');
          harvestMp4UrlsFromText(allScripts[s].textContent || '');
        }
      }
    } catch (_) {}

    var videos = document.querySelectorAll('video');
    var bestVideo = null;
    var bestArea = 0;
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      if (v.closest('[data-fb-adfree-hidden="1"]') || v.closest('[aria-hidden="true"]')) continue;
      var r = v.getBoundingClientRect();
      if (r.width < 90 || r.height < 90) continue;
      var vh = Math.max(0, Math.min(window.innerHeight, r.bottom) - Math.max(0, r.top));
      var vw = Math.max(0, Math.min(window.innerWidth, r.right) - Math.max(0, r.left));
      var area = vh * vw;
      if (area > bestArea) {
        bestArea = area;
        bestVideo = v;
      }
    }

    if (bestVideo && bestArea >= 12000) {
      var ctx = findContextPermalinkAndVideoId(bestVideo);
      if (ctx.videoId && videoPool.byId[ctx.videoId]) {
        var matched = videoPool.byId[ctx.videoId];
        var directHdOrSd = matched.hd || matched.sd;
        if (directHdOrSd) {
          return JSON.stringify({ type: 'video', url: directHdOrSd });
        }
      }
      var rawSrc = bestVideo.currentSrc || bestVideo.src || '';
      if (rawSrc.indexOf('http') === 0 && rawSrc.indexOf('blob:') !== 0) {
        var upgraded = videoPool.sdPathToHd[mp4PathKey(rawSrc)] || rawSrc;
        return JSON.stringify({ type: 'video', url: decodeEscapedMp4Url(upgraded) });
      }
      var fallbackPoolMp4 = (!ctx.videoId && videoPool.recent.length > 0) ? videoPool.recent[0] : '';
      return JSON.stringify({
        type: 'video_resolve',
        videoId: ctx.videoId || '',
        permalink: ctx.permalink || window.location.href,
        fallbackMp4: fallbackPoolMp4
      });
    }

    var bestImgUrl = '';
    var bestImgArea = 0;
    var imgs = document.querySelectorAll('img[src*="fbcdn.net"], img[src*="fbsbx.com"], image[href*="fbcdn.net"], image[xlink\\:href*="fbcdn.net"]');
    for (var j = 0; j < imgs.length; j++) {
      var img = imgs[j];
      if (img.closest('[data-fb-adfree-hidden="1"]') || img.closest('[aria-hidden="true"]')) continue;
      var ir = img.getBoundingClientRect();
      if (ir.width < 120 || ir.height < 120) continue;
      var ivh = Math.max(0, Math.min(window.innerHeight, ir.bottom) - Math.max(0, ir.top));
      var ivw = Math.max(0, Math.min(window.innerWidth, ir.right) - Math.max(0, ir.left));
      var iArea = ivh * ivw;
      var candidateSrc = img.currentSrc || img.src || (img.getAttribute && (img.getAttribute('href') || img.getAttribute('xlink:href'))) || '';
      if (iArea > bestImgArea && candidateSrc.indexOf('http') === 0) {
        bestImgArea = iArea;
        bestImgUrl = candidateSrc;
      }
    }

    if (!bestImgUrl && window.getComputedStyle) {
      var bgNodes = document.querySelectorAll('[style*="fbcdn.net"], [style*="fbsbx.com"]');
      for (var b = 0; b < bgNodes.length; b++) {
        var bn = bgNodes[b];
        var br = bn.getBoundingClientRect();
        if (br.width < 140 || br.height < 140) continue;
        var bvh = Math.max(0, Math.min(window.innerHeight, br.bottom) - Math.max(0, br.top));
        var bArea = bvh * Math.max(0, br.width);
        if (bArea > bestImgArea) {
          var bgStr = bn.style.backgroundImage || '';
          var mBg = bgStr.match(/url\(["']?(https?:[^"')]+)["']?\)/i);
          if (mBg && mBg[1]) {
            bestImgArea = bArea;
            bestImgUrl = mBg[1].replace(/&amp;/g, '&');
          }
        }
      }
    }

    if (bestImgUrl) return JSON.stringify({ type: 'image', url: bestImgUrl });
    return '';
  };

  window.__fbSmartBackHandler = function() {
    var menu = document.querySelector('div[role="menu"]');
    var dialogs = document.querySelectorAll('div[role="dialog"]');
    if (menu || dialogs.length > 0) {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true, cancelable: true }));
      return 'dialog';
    }
    var scroller = document.querySelector('div[data-type="vscroller"][data-is-pull-to-refresh-allowed="true"]');
    if (isFeedHome()) {
      if (window.scrollY > 220) {
        setHeaderHiddenState(false);
        window.scrollTo({ top: 0, behavior: 'smooth' });
        return 'scrolled_top';
      }
      if (scroller && scroller.scrollTop > 220) {
        setHeaderHiddenState(false);
        scroller.scrollTo({ top: 0, behavior: 'smooth' });
        return 'scrolled_top';
      }
    }
    return 'Unhandled';
  };

  var lastIncrementalPassMs = 0;
  function runIncrementalPass() {
    lastIncrementalPassMs = Date.now ? Date.now() : 0;
    syncStatusBarTheme();
    syncSmartHeader();
    // Skip ALL heavy scans & idle DOM reads while a Comment sheet / Post Editor / Dialog is open so comments open instantaneously with zero freeze!
    var hasOpenDialog = isComposerOrDialogOpen();
    if (hasOpenDialog) {
      if (window.__fbAdFreeAutoTranslate && !isPostEditorRoute()) {
        setTimeout(runAutoTranslateIdle, 180);
      }
      return;
    }
    scanFeedUnitsInRoot(document);
    processReelSlides(document);
    if (window.requestIdleCallback) {
      window.requestIdleCallback(function() {
        hideOpenAppUpsells(document);
        alignReelsTopIconsRight();
        observeNewVideosAndPreconnectMedia();
        scanInitialScriptsOnce();
        recordViewedContentIdle();
        detectUnreadBadgesIdle();
        runAutoTranslateIdle();
        syncAiVideoSubtitlesPass();
      }, { timeout: 220 });
    } else {
      setTimeout(function() {
        hideOpenAppUpsells(document);
        alignReelsTopIconsRight();
        observeNewVideosAndPreconnectMedia();
        scanInitialScriptsOnce();
        recordViewedContentIdle();
        detectUnreadBadgesIdle();
        runAutoTranslateIdle();
        syncAiVideoSubtitlesPass();
      }, 90);
    }
  }

  window.__fbAdFreeRunScan = function() {
    ensureBaseStyles();
    document.querySelectorAll('[data-fb-checked="1"]').forEach(function(el) { el.removeAttribute('data-fb-checked'); });
    runIncrementalPass();
    runAutoTranslateIdle();
    syncAiVideoSubtitlesPass();
  };

  var passTimerId = 0;
  function scheduleIncrementalPass() {
    if (passTimerId) return;
    var now = Date.now ? Date.now() : 0;
    var fastLaneWait = tabSwitchFastLaneUntilMs > now ? (tabSwitchFastLaneUntilMs - now) : 0;
    var throttleWait = Math.max(0, 95 - (now - lastIncrementalPassMs));
    var delay = Math.max(fastLaneWait, throttleWait);
    if (delay <= 8 && window.requestAnimationFrame) {
      passTimerId = -1;
      window.requestAnimationFrame(function() {
        passTimerId = 0;
        runIncrementalPass();
      });
    } else {
      passTimerId = setTimeout(function() {
        passTimerId = 0;
        runIncrementalPass();
      }, Math.max(16, delay));
    }
  }

  function onSpaRouteChanged() {
    lastSyncedPath = '';
    tabSwitchFastLaneUntilMs = (Date.now ? Date.now() : 0) + 90;
    scheduleIncrementalPass();
  }

  function attachObserverIfBodyReady() {
    if (!document.body) return false;
    if (window.__fbAdFreeActiveBody === document.body) return true;
    window.__fbAdFreeActiveBody = document.body;
    window.__fbViewerSyncedOnce = false;
    window.__fbInitialScriptsScanned = false;

    if (window.__fbAdFreeBodyObserver) {
      try { window.__fbAdFreeBodyObserver.disconnect(); } catch (_) {}
    }
    var obs = new MutationObserver(function(mutations) {
      for (var i = 0; i < mutations.length; i++) {
        if (mutations[i].addedNodes && mutations[i].addedNodes.length > 0) {
          scheduleIncrementalPass();
          return;
        }
      }
    });
    obs.observe(document.body, { childList: true, subtree: true });
    window.__fbAdFreeBodyObserver = obs;
    runIncrementalPass();
    return true;
  }

  if (!window.__fbHistoryHooked) {
    window.__fbHistoryHooked = true;
    var origPush = history.pushState;
    var origReplace = history.replaceState;
    if (typeof origPush === 'function') {
      history.pushState = function() {
        var r = origPush.apply(this, arguments);
        onSpaRouteChanged();
        return r;
      };
    }
    if (typeof origReplace === 'function') {
      history.replaceState = function() {
        var r = origReplace.apply(this, arguments);
        onSpaRouteChanged();
        return r;
      };
    }
    window.addEventListener('popstate', onSpaRouteChanged, { passive: true });
  }

  if (!attachObserverIfBodyReady()) {
    document.addEventListener('DOMContentLoaded', attachObserverIfBodyReady, { once: true });
  }
})();
        """.trimIndent()
    }
}
