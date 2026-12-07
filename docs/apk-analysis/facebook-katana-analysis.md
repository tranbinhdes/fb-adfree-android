# Official Facebook APK (`com.facebook.katana`) Structural & Protocol Analysis

- **Analyzed Artifact**: `D:\Temp\fb-official\Facebook_official.xapk` (exact size: `135,270,177` bytes), unpacked to `D:\Temp\fb-official\extracted\`
- **Base APK**: `com.facebook.katana.apk` (`131,339,265` bytes) + `config.mdpi.apk` (`3,924,022` bytes)
- **Package / Version**: `com.facebook.katana` | `versionCode = 707827228` | `versionName = 589.0.0.103.55` | `minSdk = 30` | `targetSdk = 37`
- **DEX / Assets Inventory**: `34` DEX files (`classes.dex` .. `classes34.dex`), `2,236` assets (`271` JSON config/payload assets + `Fb4aBundle.js.hbc.spo` 7.28 MB Hermes bundle)
- **Emulator Compatibility Check (`emulator-5554`)**:
  - `adb -s emulator-5554 shell getprop ro.product.cpu.abilist` -> `x86_64` only.
  - `com.facebook.katana.apk` contains only `lib/arm64-v8a` native libraries.
  - Running `adb -s emulator-5554 install-multiple com.facebook.katana.apk config.mdpi.apk` returned:
    `Failure [INSTALL_FAILED_NO_MATCHING_ABIS: INSTALL_FAILED_NO_MATCHING_ABIS: Failed to extract native libraries, res=-113]`.
  - Consequently, visual tokens, activity flows, deep links, GraphQL/REST endpoints, and ad markers were mined directly from the APK manifest (`aapt2 dump xmltree`), compiled resources (`aapt2 dump resources`), JSON query configs, and all 34 DEX files, complemented by public `https://m.facebook.com/` inspection via `agent-reach`.

---

## 1. Visual Design Tokens & FDS (Facebook Design System) Extracted from Resources

From `aapt2 dump resources` (`823` color entries across light/dark FDS tokens) and public `m.facebook.com`:

| Token Role | Extracted Hex / Value | Evidence & Usage |
|---|---|---|
| Primary Brand Blue | `#1877F2` (`#ff1877f2`, 17 refs) | Primary actions, active tab indicator, `Log in` CTA, Facebook wordmark accent |
| Pressed / Secondary Blue | `#0A78BE` (`#ff0a78be`, 24 refs) & `#4785FF` (`#ff4785ff`, 23 refs) | Interactive highlights, links, focus states |
| Surface / Card Background | `#FFFFFF` (`#ffffffff`, 93 refs) | Feed post cards, top app bar, bottom navigation bar, sheets |
| Feed Canvas / Wash | `#F0F2F5` | Separators between post cards, input pills (`What's on your mind?`) |
| Primary Ink | `#1C2B33` (20 refs) / `#050505` | Post body, author names, primary titles |
| Secondary / Muted Ink | `#465A69` (14 refs) / `#65676B` | Timestamps, reaction/comment counts, inactive tab icons |
| Online / Active Indicator | `#63BE09` (12 refs) / `#31A24C` | Story rings, active presence dots |
| Dark Surface / Reels Chrome | `#000000` / `#283943` (22 refs) / `#344854` (10 refs) | Full-screen Reels & Story viewer backdrops |

### Navigation & Layout Hierarchy (Mapped from `FbMainTabActivity` & `manifest.json`)
- **Top App Bar**: Facebook bold wordmark (`facebook` in `#1877F2`) on left; circular `#F0F2F5` icon buttons on right for **Create (`+`)**, **Search**, and **Profile/Settings/Update**.
- **5-Tab Primary Navigation (`FbMainTabActivity`)**:
  1. **Home (News Feed + Stories Tray + Post Composer Bar)**
  2. **Groups**
  3. **Reels / Video**
  4. **Notifications** (with unread badge count)
  5. **Profile / Menu** (includes user profile, offline/real session status, AI Ad Shield stats, and In-App Self-Update checker)
- **Public `m.facebook.com` Login Reference (via `agent-reach`)**:
  - Title: `"Log into Facebook"`, fields `"Email or mobile number"`, `"Password"`, primary button `"Log in"`, secondary links `"Forgot password?"` and `"Create new account"`.

---

## 2. Manifest Components & Deep-Link (`fb://` & `https://`) Routing

- **Total Manifest `android:name` entries**: `2,286` (`1,296` feature components)
- **Launcher & Core Activities**:
  - `com.facebook.katana.app.FacebookSplashScreenActivity`
  - `com.facebook.katana.LoginActivity` / `com.facebook.katana.dbl.activity.FacebookLoginActivity` / `DeviceBasedLoginActivity`
  - `com.facebook.account.twofac.push.LoginApprovalsPushActivity` (2FA / Checkpoint)
  - `com.facebook.katana.activity.FbMainTabActivity` (5-tab primary shell)
  - `com.facebook.katana.activity.media.ViewVideoActivity` (Reels/Video player)
  - `com.facebook.katana.activity.photos.PhotosTabActivity` / `PandoraTabPagerActivity`
  - `com.facebook.katana.settings.activity.SettingsActivity` / `TabCustomizationSettingsActivity`
- **Supported URI Schemes**: `fb://`, `https://`, `http://`, `fbapp://`, `fblogin://`, `dialtone://`, `mailto:`, `tel:`
- **548 `fb://` deep links mined**, covering all 9 feature groups (`fb://feed`, `fb://profile`, `fb://group`, `fb://notifications`, `fb://search`, `fb://story`, `fb://reels`, `fb://account_settings`).

---

## 3. Real Facebook Protocol: REST Auth & GraphQL Endpoints (Mined from 34 DEX Files + `assets/*QueryConfigs.json`)

### Transport Hosts & Required Meta Headers
- **Auth REST Host**: `https://b-api.facebook.com/method/auth.login` (also `api.facebook.com/method/auth.login`, `method/auth.getSessionForApp`, `method/auth.extendSSOAccessToken`, `/auth/login`, `/checkpoint`)
- **GraphQL Host**: `https://b-graph.facebook.com/graphql` and `https://graph.facebook.com/graphql`
- **Media/CDN Hosts**: `scontent.xx.fbcdn.net`, `video.xx.fbcdn.net`, `lookaside.facebook.com/ras/v2/?id=`, `rupload.facebook.com`
- **Mined `X-FB-*` Request Headers** (`37` unique headers found):
  - `X-FB-Friendly-Name`
  - `X-FB-HTTP-Engine` (`Liger` / `OkHttp`)
  - `X-FB-Connection-Quality`
  - `X-FB-Navigation-Chain`
  - `X-FB-Dark-Mode`
  - `X-FB-Device-ID`
  - `X-FB-Client-Id`
  - `X-FB-Request-Analytics-Tags`
  - `Authorization: OAuth <access_token>`

### 9 Core Feature Groups -> Official APK Classes, GraphQL Queries & Fallback Strategy

| # | Feature Group | Official APK Classes / GraphQL Queries (`classes*.dex` & `assets/*QueryConfigs.json`) | Direct Native App Implementation & Fallback Strategy |
|---|---|---|---|
| 1 | **Đăng nhập (Login & Auth)** | `FacebookLoginActivity`, `LoginApprovalsPushActivity`, `method/auth.login`, `OnPlatformAuthSurfaceQuery` (`9548401505214293`), `GetLoggedInUserQuery`, `AndroidSSOAppLoginPreflightQuery`, `/checkpoint` | Direct HTTPS `POST b-api.facebook.com/method/auth.login` + Cookie/Token session import (`c_user`/`xs`/OAuth token) + 2FA/checkpoint error handling + **Offline/Local Session Mode** for zero-friction daily demo & automated tests. Zero `WebView`. |
| 2 | **Bảng tin (News Feed)** | `NewsFeedFragment`, `NewsFeedSectionAdapter.prepareFeedEdge`, `FetchNewsFeedMethod.addResponsiveInput`, `FetchGraphQLStoryAndMediaFromTokenQuery`, `AggregatedStorySubstoryQuery` | Direct GraphQL (`b-graph.facebook.com/graphql`) + `mbasic.facebook.com` HTML/JSON parser -> `List<FeedPost>` -> **Local AI Ad Filter** -> local disk cache (`fb_cache.json`) + rich seed posts fallback when offline. |
| 3 | **Stories** | `StoriesTopOfFeedTrayEquivalentFeedUnit`, `StoriesBaseFeedUnitToBucketsConnection`, `UnifiedStoryBucketToUnifiedStoriesEdge`, `FbStoryBucketUtil.isFbStoryBucketValid`, `OptimisticStoriesHelper` | Horizontal Stories tray above Feed (`Your story` + friend/page buckets) + full-screen interactive Story viewer with timed segment progress bars, tap left/right, pause on hold, reply bar, and AI-filtered sponsored story removal. |
| 4 | **Reels / Video** | `VideoHomeQuery`, `FbShortsInFeedUnitQuery`, `FetchSearchReelsChainingVideosQuery`, `FetchFbShortsProfileQuery`, `FbShortsCSRCacheFilter.filterNonSponsoredStory`, `FbShortsMutationUtil.mutateViewerLikeReaction` | Vertical swipeable Reels pager (`VerticalPager` / `Pager`) with play/pause, mute toggle, native `VideoView`/player controller, creator info, Like/Comment/Share rails, and AI filtering of `FbShortsAds*` / sponsored reels. |
| 5 | **Tìm kiếm (Search)** | `GraphSearchQuery`, `6search_typeahead_FetchNTSearchNullStateConnectionQuery`, `-SearchTypeaheadClearAllRecentSearchesMutation`, `CheckinSearchQuery` | Top Search screen with live debounced query, recent searches history + clear, category filter chips (`All`, `People`, `Posts`, `Groups`), querying live GraphQL/mbasic search when authenticated or local indexed cache offline. |
| 6 | **Thông báo (Notifications)** | `FirstNotificationsPageConnectionQueryNewApiQuery`, `FirstNotificationsPageQueryNewApiQuery`, `FetchNotificationStoryAtConnectionGraphQL`, `BookmarkMarkAsSeenBadgeNotifsMutation` | Unread vs. Earlier sections, unread blue tint + dot, type icons (reaction, comment, group post, friend activity), mark-all-read, mark-single-read, and deep-link navigation to target post/profile/group. |
| 7 | **Trang cá nhân (Profile)** | `ProfileAboutAppQuery` (`28147951204896224`), `BasicProfileDetailsQuery`, `AboutProfileTabQuery`, `ContextualProfileFeedQuery`, `AlbumFeedContentConnectionQuery` | Cover photo, circular avatar, bio, friends count, `Posts` / `About` / `Photos` sub-tabs, user's own posts (including newly composed posts), and edit bio / friend status toggle. |
| 8 | **Nhóm (Groups)** | `FetchGroupsTabDiscoverLandingPageQuery`, `-GroupsTabForYouSubtabUnitsFeedPaginationQuery`, `BuySellGroupDiscussionsFeedQuery`, `AssociatedGroupQuery`, `GroupsTabOpenPendingInvitesActionQuery` | Joined groups horizontal/list selector + Discover groups, group detail feed (AI ad-filtered), Join/Leave state mutation, and Group Post composer. |
| 9 | **Tương tác bài viết (Post Interactions)** | `FetchFeedbackGraphQLAtConnection`, `CommentCreateMutation`, `CommentDeleteMutation`, `CommentEditBodyMutation`, `CommentsDownvoteVoteMutation`, `CommentReshareQuery`, `ComposerStoryCreateMutation` | Long-press / tap 7-reaction picker (`Like`, `Love`, `Care`, `Haha`, `Wow`, `Sad`, `Angry`), optimistic reaction counts, full Comments bottom sheet (view replies, add comment, delete own comment), Share sheet (Share to Feed / Copy Link), and Create Post modal. |

---

## 4. Real Ad & Sponsored Payload Markers Mined from Official APK

1. **GraphQL / JSON Payload Keys (mined from `classes*.dex`)**:
   - `sponsored_data`, `SponsoredData`, `is_sponsored`, `is_sponsored_story`, `is_sponsored_content`
   - `ad_id`, `ad_id_str`, `ad_ids`, `ad_ids_in_unit`, `adgroup_id`, `campaign_id`
   - `ad_client_token`, `client_token`, `ad_impression_client_token`, `ad_impression_token`, `ad_impression_id`
   - `boosted_post`, `paid_partnership`, `commercial_unit`, `sponsored_label`, `tracking_nodes`, `hide_ad`
   - `ad_break`, `instream_ad`, `SponsoredFeedUnit`, `SponsoredStory`, `AdInterfacesBoostedComponentDataModel`
2. **Reels / Stories / Marketplace Ad Markers**:
   - `FbShortsAdsDLPFragmentWrapperComponent`, `FbShortsAdsDotsCarouselPlayerComponent`, `FbShortsAdsLeadGenPIIMidsceneComponent`, `FbShortsAdsPostScrollNudgeLinkPreviewComponent`, `FbShortsCSRCacheFilter.filterNonSponsoredStory`
   - `MarketplaceHomeFeedQueryRendererQuery` (`shouldSkipAdRequest`, `shouldSkipBoostedListingAdRequest`)
3. **Ad & Telemetry Network Hosts/Paths to Block at `OkHttp` Layer**:
   - Blocked hosts: `an.facebook.com`, `ads.facebook.com`, `pixel.facebook.com`, `graph.fbpigeon.com`, `analytics.facebook.com`, third-party ad networks (`doubleclick.net`, `googlesyndication.com`, `appsflyer.com`, `adjust.com`, `branch.io`, etc.)
   - Blocked paths: `https://graph.facebook.com/logging_client_events`, `/adnw_request`, `/adnw_sync`, `/ads/*`, `/ajax/ads/*`, `/impression.php`, `/pixel.php`, `/xti.php`, `/ajax/bz`, `/a/bz`, `/tr`

These exact markers directly drive our **Local On-Device AI Ad Detection Engine (`com.fb.adfree.ai`)** and **Network Ad/Tracker Interceptor (`com.fb.adfree.network.MetaRequestPolicy`)**.
