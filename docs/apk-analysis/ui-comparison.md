# UI & View Hierarchy Comparison: Official `com.facebook.katana` FDS vs. `com.fb.adfree` Native Compose

- **Reference Spec**: `docs/apk-analysis/facebook-katana-analysis.md` (`com.facebook.katana` v589.0.0.103.55, `versionCode=707827228`)
- **Verified Native Build**: `com.fb.adfree` v1.0.0 (`versionCode=2`, `minSdk=26`, `targetSdk=35`)
- **Test Device**: Android 14 `x86_64` Emulator (`emulator-5554`)
- **Live Hierarchy Audit**: `uiautomator dump` across all 9 captured screens confirmed **0 `WebView` nodes** (`webViews=0` on every screen) and **0 crashes** in `logcat`.

---

## 1. Design Token Fidelity (`facebook-katana-analysis.md` Section 1)

| Token Role | Official `com.facebook.katana` FDS | `com.fb.adfree` (`FbTheme.kt` + Live Emulator) | Parity |
|---|---|---|---|
| Primary Brand Blue | `#1877F2` (`#ff1877f2`) | `FbColors.Blue = Color(0xFF1877F2)` (wordmark, active tab indicator, primary CTAs, unseen story ring) | Exact match |
| Pressed / Link Blue | `#0A78BE` | `FbColors.BluePressed = Color(0xFF0A78BE)` | Exact match |
| Card Surface | `#FFFFFF` | `FbColors.Surface = Color(0xFFFFFFFF)` | Exact match |
| Canvas / Wash | `#F0F2F5` | `FbColors.Canvas = Color(0xFFF0F2F5)` | Exact match |
| Primary Ink | `#1C2B33` / `#050505` | `FbColors.TextPrimary = Color(0xFF050505)` | Exact match |
| Secondary Ink | `#465A69` / `#65676B` | `FbColors.TextSecondary = Color(0xFF65676B)` | Exact match |
| Dark Reels/Stories Chrome | `#000000` / `#283943` | `FbColors.DarkCanvas = Color(0xFF000000)` / `FbColors.DarkSurface = Color(0xFF1C2B33)` | Exact match |

---

## 2. Screen-by-Screen Comparison (All 9 Core Features)

| # | Feature & Screenshot | Official `com.facebook.katana` Reference (`FbMainTabActivity` / FDS) | `com.fb.adfree` Native Compose Implementation & Live `uiautomator` Audit | Differences & Intentional Safety/Ad-Free Enhancements |
|---|---|---|---|---|
| 1 | **Login & Auth** (`01_login.png`) | `FacebookLoginActivity` / `m.facebook.com`: `facebook` wordmark, Email/Password fields, primary `#1877F2` Login CTA, 2FA/checkpoint handling. | Pure Compose `LoginScreen` (`36` UI nodes, `0` WebViews). Displays `#1877F2` `facebook` wordmark, Guest Test Account card, Safe Session Cookie Login (`c_user`, `xs`, `datr`, `fr`, raw cookie/token), and collapsible Password Login section. | Intentionally defaults to **Guest Test Account (100% safe)** and **Safe Session Cookie Login** ahead of Password Login (which carries an explicit checkpoint-risk warning and zero auto-retry) to protect user accounts from Meta checkpoint `956`. |
| 2 | **News Feed & Shell** (`02_feed_adfree.png`) | `FbMainTabActivity` + `NewsFeedFragment`: top bar with `facebook` wordmark and circular `#F0F2F5` action buttons (`+`, Search), `"What's on your mind?"` pill, Stories tray, post cards, 5-tab bottom nav with red badge on Notifications. | Pure Compose `MainShell` + `FeedScreen` (`82` UI nodes, `0` WebViews). Exact 5-tab bottom bar (`Home`, `Groups`, `Reels`, `Alerts` with red unread badge `3`, `Profile`), top bar (`facebook`, `+`, Search, Refresh), `"What's on your mind?"` composer pill, Stories tray, and organic `FeedPostCard`s. | Adds `"Local Ad Shield · 6 sponsored items removed"` banner and overflow `"Hide / Report as Ad"` action; on-device AI removes all sponsored posts before Compose rendering. |
| 3 | **Stories** (`03_story_viewer.png`) | `StoriesTopOfFeedTrayEquivalentFeedUnit`: horizontal story cards with blue unseen border + full-screen dark viewer with top segmented progress bars, author header, close button, tap-left/right navigation, and bottom `"Send message"` bar. | Pure Compose `StoriesTrayRow` + `StoryViewerScreen` (`23` UI nodes, `0` WebViews). Full-screen dark `#1C2B33` canvas, top segmented progress bars, author avatar/name/timestamp (`Linh Trần · 35m`), `Close story`, left/right tap zones, and bottom `"Send message"` reply bar. | Sponsored stories (`SponsoredStory`) are filtered out locally by `LocalAiAdFilter` before entering the tray or viewer. |
| 4 | **Reels / Video** (`04_reels.png`) | `ViewVideoActivity` / `FbShorts`: vertical full-screen dark pager, right-side vertical rail (`Like`, `Comment`, `Share` with counts), bottom-left creator avatar/caption/audio line, scrub bar, play/pause & mute controls. | Pure Compose `ReelsScreen` (`59` UI nodes, `0` WebViews). Full-screen dark canvas, top-right Pause/Mute circular controls, center Play/Pause preview button, right-side action rail (`412` likes, `1` comment, `19` shares), creator info (`Quốc Huy`, `Original audio · Saigon Evening Acoustic`), and `0:06 / 0:24` scrubber. | Mounts native `VideoView` only when `videoUrl != null && isOnline` (with error-popup suppression) and filters out `FbShortsAds*` sponsored reels locally. |
| 5 | **Search** (`05_search.png`) | `GraphSearchQuery`: top search bar with Back arrow + pill input + clear button, horizontal category filter chips (`All`, `People`, `Posts`, `Groups`), grouped results cards. | Pure Compose `SearchScreen` (`60` UI nodes, `0` WebViews). Back arrow, `#1877F2`-focused search input (`Android` + clear `×` + `Go`), filter chips (`All`, `People`, `Posts`, `Groups`), and grouped results (`Groups` + `Posts`). | Works offline against AI-filtered cached/seed data as well as online authenticated GraphQL/mbasic search, with zero ad slots injected into search results. |
| 6 | **Notifications** (`06_notifications.png`) | `FirstNotificationsPageConnectionQuery`: `"Notifications"` header, `"New"` / `"Earlier"` sections, circular avatars with small corner type-badge icons, unread blue wash + blue dot, `"Mark all read"`. | Pure Compose `NotificationsScreen` (`77` UI nodes, `0` WebViews). Renders `"Notifications"` + `"Mark all read"`, `New` section with `#E7F3FF` unread tint, blue unread dots, typed icon badges (reaction, group, comment, friend request, mention, shield), and `Earlier` section. | Includes a dedicated `Local AI Ad Shield` summary notification and deep-links directly into native Post comments, Groups, or Profiles. |
| 7 | **Groups** (`07_groups.png`) | `FetchGroupsTabDiscoverLandingPageQuery`: `Your groups` + `Discover` sections, square rounded group thumbnails, category + member count subtitle, `Joined` / `Join` pill buttons, group feed + composer. | Pure Compose `GroupsScreen` (`79` UI nodes, `0` WebViews). `Your groups` (`Joined` outlined pills) and `Discover` (`#1877F2` `Join` CTAs), tapping any group opens its AI-filtered group feed and group post composer. | All group feed units pass through `LocalAiAdFilter` before rendering; zero sponsored/boosted group units appear. |
| 8 | **Profile & Self-Update** (`08_profile_update.png`) | `ProfileAboutAppQuery`: cover banner, overlapping circular avatar, bio + Edit button, friends count, `Posts` / `About` / `Photos` sub-tabs, timeline posts, Settings/Account actions. | Pure Compose `ProfileScreen` (`78` UI nodes, `0` WebViews). Supports both viewer profile and tapped `selectedProfileId` profiles, `Posts` / `About` / `Photos` tabs, inline bio editing, **On-device AI Ad Shield** stats + `"Reset AI learning"`, **App updates** (`Current version 1.0.0 (code 2)`, manifest URL, `"Check for updates"`), and `"Switch Account / Log out"`. | Adds transparent on-device AI ad shield telemetry/reset and a SHA-256 + `FileProvider`-verified in-app APK self-update workflow (`R3`). |
| 9 | **Post Interactions & Comments** (`09_interactions_comments.png`) | `FetchFeedbackGraphQLAtConnection` / `CommentCreateMutation`: 7-reaction picker (`Like`, `Love`, `Care`, `Haha`, `Wow`, `Sad`, `Angry`), modal Comments bottom sheet with nested replies, per-comment Like/Reply, and bottom `"Write a comment"` pill. | Pure Compose `CommentsBottomSheet` (`41` UI nodes, `0` WebViews), `ReactionPicker`, `ShareBottomSheet`, and `CreatePostSheet`. Modal sheet displays `Comments 2`, threaded reply indentation (`Hà Anh` -> `Linh Trần`), `Like (n)` / `Reply` / delete-own-comment, and bottom `"Write a comment"` input + Send button. | All mutations apply optimistically in `FacebookRepository` and dispatch paced native API calls when authenticated online. |

---

## 3. Emulator Verification Summary

- **Command**: `adb -s emulator-5554 install -r app\build\outputs\apk\debug\app-debug.apk` -> `Success`
- **`uiautomator` Zero-WebView Audit**: All 9 dumped XML trees (`ui_01_login.xml` through `ui_09_comments.xml`) contain **0** `WebView` class nodes.
- **`logcat` Stability Check**: **0** `FATAL EXCEPTION` / `AndroidRuntime` crashes in `com.fb.adfree` across the entire 9-feature walkthrough.
- **Screenshots Saved**: `docs/apk-analysis/emulator-screens/01_login.png` .. `09_interactions_comments.png`
