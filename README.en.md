<p align="center">
  <img src="docs/screenshots/banner.svg" alt="FB AdFree Android Banner" width="100%" />
</p>

<p align="center">
  <strong>🌐 Language / Ngôn ngữ:</strong>
  &nbsp;<a href="README.md">🇻🇳 Tiếng Việt</a>
  &nbsp;|&nbsp;
  🇺🇸 <strong>English</strong>
</p>

<p align="center">
  <a href="https://github.com/tranbinhdes/fb-adfree-android/releases/latest">
    <img src="https://img.shields.io/badge/Version-v4.3.1-1877F2?style=for-the-badge&logo=android&logoColor=white" alt="Version v4.3.1" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Size-~2.16%20MB-0A58CA?style=for-the-badge" alt="APK Size 2.16 MB" />
  <img src="https://img.shields.io/badge/Multi--Language-6%20Languages-8E44AD?style=for-the-badge" alt="Multi-Language" />
  <img src="https://img.shields.io/badge/License-100%25%20Free%20Forever-2ECC71?style=for-the-badge" alt="100% Free Forever" />
  <img src="https://img.shields.io/badge/Updates-GitHub%20Auto--Update-24292F?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Auto Update" />
</p>

<p align="center">
  <a href="https://github.com/tranbinhdes/fb-adfree-android/releases/latest">
    <strong>⬇️ DOWNLOAD LATEST APK (100% FREE FOREVER)</strong>
  </a>
</p>

---

## 🆕 What's New (Changelog)

### `v4.3.1` — Latest (~2.17 MB)
- **Fixed Facebook header & Reels tab bar overlapping the Android status bar (clock, Wi-Fi, battery)**: Switched `MainActivity` back to `ComponentActivity` so `AppCompatActivity` SubDecor no longer consumes top `statusBars` insets, applied `WindowInsets.systemBars.union(WindowInsets.displayCutout)`, and refreshed insets on resume.

### `v4.3.0`
- **Fixed initial Reels playback stutter**: Removed mid-startup `video.src` swapping and synchronous `getBoundingClientRect()` on organic Reels, paused Feed scanning while watching Reels, and increased route fast-lane delay so the first video frame plays smoothly.
- **Fixed duplicate Reels & jump-to-first-video bug**: Preserved full slide height for Bloks virtualizer and prevented stale URL video overwrites during fast scrolling.
- **Leaner & faster**: Removed non-working AI translation/subtitle modules, bringing the signed Release APK back to **~2.17 MB**.

### `v4.1.0`
- **6 Interface Languages**: Auto (System), Vietnamese, English, Japanese (日本語), Korean (한국어), and Chinese (中文).

### `v4.0.0`
- **Built-in GitHub Releases Auto-Updater**: Automatic background checks + manual 1-tap check, download progress bar, and direct Android installer launch.
- **100% Unified Facebook Theme**: All native sheets, dialogs, and system bars match Facebook's live Light/Dark UI automatically.

---

## 📖 About

**FB AdFree** is an ultra-lightweight (~2.16 MB), privacy-first Facebook browser for **Android 8.0+**, developed by **Trần Bình (FB: Hira Takahashi)**. It removes Sponsored posts and Reels ads locally on your device, supports **6 interface languages**, matches Facebook's native Light/Dark UI automatically, and includes built-in **GitHub Releases Auto-Update**.

- **100% Local & Private**: All filtering, multi-account vaults (**AES-256-GCM** encrypted), and viewed history stay strictly on your phone — zero external servers, zero telemetry.
- **100% Free Forever**: No account registration, no license keys, no VIP/Pro paywalls, no third-party ads.

---

## 🖼️ UI Previews

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-feed.svg" alt="Clean Ad-Free Feed & Auto-Translate" width="240" />
      <br />
      <sub><strong>Ad-Free Feed &amp; Auto-Translate</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-menu.svg" alt="Unified Quick Tools Menu" width="240" />
      <br />
      <sub><strong>Unified Quick Tools Menu</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-updater.svg" alt="Multi-Language & GitHub Auto-Update" width="240" />
      <br />
      <sub><strong>6 Languages &amp; GitHub Auto-Update</strong></sub>
    </td>
  </tr>
</table>

---

## ✨ Full Feature List

1. **Multi-Language UI (6 Modes)**: Instant switching across **Auto (System), Vietnamese, English, Japanese (日本語), Korean (한국어), and Chinese (中文)** with zero restart required.
2. **On-Device Ad-Shield & Feed Cleaner**: Blocks multi-language Sponsored posts, auto-skips Reels ads, and optionally hides *Suggested for you*, *People you may know*, *Feed Reels tray*, and *Stories tray*.
3. **100% Unified Facebook UI**: Automatically syncs all native menus, dialogs, and system bars with Facebook's live Light/Dark theme, with pinned Facebook toolbar, font scaling (`90%–120%`), and Desktop mode (`www.facebook.com`).
4. **Screen-Off Audio Mode & HD Media**: Dedicated button blacks out the screen to play Reels/Videos audio-only with `mediaPlayback` foreground service keeping network alive (double-tap to wake; physical Power button still pauses normally), plus HD 720p/1080p unlock and auto-no-loop for videos `> 15 min`.
5. **1-Tap HD Video/Photo Downloader & Viewed History**: Save Reels, HD Videos, or Photos directly via Android `DownloadManager`, and browse the last 120 viewed posts & Reels with thumbnails.
6. **Multi-Account & Privacy Suite**: 1-tap AES-256-GCM encrypted account switching, built-in Messenger, Stealth Story viewing, block Messenger *Seen* & *Typing*, accidental Like/Add Friend confirmation, and system notifications.
7. **Built-In GitHub Auto-Updater**: Checks `tranbinhdes/fb-adfree-android` releases automatically (and manually on tap), downloads the APK with a live progress bar, and launches the Android installer in 1 tap.

---

## ⚠️ Disclaimer

- **Independent Project**: FB AdFree is an independent personal project and is **not affiliated with, endorsed by, or sponsored by Meta Platforms, Inc. or Facebook**.
- **Trademarks**: All Facebook trademarks, logos, and content belong to their respective legal owners.
- **Local Privacy**: All cookies and session data are encrypted locally on-device and never transmitted to any third-party server.
- **User Responsibility**: Provided *"AS IS"* free of charge. Users are solely responsible for complying with Facebook's Terms of Service and applicable local laws.

---

*© Copyright Trần Bình (FB: Hira Takahashi). 100% Free Forever.*
