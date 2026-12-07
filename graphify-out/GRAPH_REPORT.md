# Graph Report - java  (2026-12-05)

## Corpus Check
- Corpus is ~36,385 words - fits in a single context window. You may not need a graph.

## Summary
- 795 nodes · 2365 edges · 29 communities (19 shown, 10 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 30 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- Stealth Meta Network Gateway
- Local AI Ad Shield
- Local AI Ad Shield
- Stealth Meta Network Gateway
- Repository & Encrypted Persistence
- Compose UI & ViewModel
- Stealth Meta Network Gateway
- Compose UI & ViewModel
- Compose UI & ViewModel
- Compose UI & ViewModel
- Stealth Meta Network Gateway
- Self-Update Pipeline
- Self-Update Pipeline
- Self-Update Pipeline
- Repository & Encrypted Persistence
- Compose UI & ViewModel
- Facebook Domain Models
- Self-Update Pipeline
- Stealth Meta Network Gateway
- Local AI Ad Shield
- Stealth Meta Network Gateway
- Facebook Domain Models
- Self-Update Pipeline
- Self-Update Pipeline
- Repository & Encrypted Persistence
- Compose UI & ViewModel
- Module Cluster 28 (ProfileSubTab)

## God Nodes (most connected - your core abstractions)
1. `FacebookAppViewModel` - 83 edges
2. `RealFacebookGateway` - 67 edges
3. `FacebookRepository` - 61 edges
4. `FeedPost` - 42 edges
5. `AuthSession` - 42 edges
6. `MediaImageLoader` - 41 edges
7. `UserProfile` - 38 edges
8. `MainShell()` - 35 edges
9. `DiskCacheStore` - 28 edges
10. `StoryBucket` - 27 edges

## Surprising Connections (you probably didn't know these)
- `MediaImageLoader` --calls--> `MetaStealthInterceptor`  [INFERRED]
  com/fb/adfree/network/MediaImageLoader.kt → com/fb/adfree/network/MetaStealthInterceptor.kt
- `RealFacebookGateway` --calls--> `MetaStealthInterceptor`  [INFERRED]
  com/fb/adfree/network/RealFacebookGateway.kt → com/fb/adfree/network/MetaStealthInterceptor.kt
- `CommentRowItem()` --calls--> `FbAvatar()`  [INFERRED]
  com/fb/adfree/ui/components/InteractionSheets.kt → com/fb/adfree/ui/components/CommonComponents.kt
- `CreatePostSheet()` --calls--> `FbAvatar()`  [INFERRED]
  com/fb/adfree/ui/components/InteractionSheets.kt → com/fb/adfree/ui/components/CommonComponents.kt
- `SelfUpdateManager` --references--> `UpdateConfig`  [EXTRACTED]
  com/fb/adfree/update/SelfUpdateManager.kt → com/fb/adfree/update/UpdateModels.kt

## Import Cycles
- None detected.

## Communities (29 total, 10 thin omitted)

### Community 0 - "Stealth Meta Network Gateway"
Cohesion: 0.07
Nodes (18): AuthSession, LoggedOut, SearchFilter, ALL, GROUPS, PEOPLE, POSTS, SearchResults (+10 more)

### Community 1 - "Local AI Ad Shield"
Cohesion: 0.07
Nodes (8): AdPrediction, AdShieldStats, FilterBatchResult, AdModelAdaptationStore, LocalAiAdFilter, OnDeviceAdClassifier, FacebookRepository, SessionStore

### Community 2 - "Local AI Ad Shield"
Cohesion: 0.09
Nodes (27): AdDetectionInput, DiskCacheStore, CachedSnapshot, LocalSeedDataSource, CommentItem, FeedPost, NotificationItem, NotificationKind (+19 more)

### Community 3 - "Stealth Meta Network Gateway"
Cohesion: 0.06
Nodes (7): DeviceIdentity, DeviceIdentityStore, MetaStealthInterceptor, NetworkWireGuard, RequestMode, API_GRAPH, WEB_OR_CDN

### Community 4 - "Repository & Encrypted Persistence"
Cohesion: 0.08
Nodes (12): MediaImageLoader, extractReadableDomain(), FbAvatar(), FeedPostCard(), MediaAsyncImage(), ReactionBadgeIcon(), reactionColor(), ReactionPickerPopup() (+4 more)

### Community 5 - "Compose UI & ViewModel"
Cohesion: 0.06
Nodes (4): MainActivity, FacebookAppRoot(), FbAdFreeTheme(), FbColors

### Community 6 - "Stealth Meta Network Gateway"
Cohesion: 0.09
Nodes (6): AdNetworkInterceptor, FilterDecision, Allow, Block, MetaRequestPolicy, UrlParts

### Community 7 - "Compose UI & ViewModel"
Cohesion: 0.09
Nodes (4): CommentRowItem(), CommentsBottomSheet(), ShareBottomSheet(), StoryViewerScreen()

### Community 9 - "Compose UI & ViewModel"
Cohesion: 0.11
Nodes (4): formatCompactCount(), formatSeconds(), ReelPageCard(), ReelsScreen()

### Community 13 - "Self-Update Pipeline"
Cohesion: 0.12
Nodes (3): AboutInfoRow(), ProfileScreen(), SelfUpdateCard()

### Community 16 - "Repository & Encrypted Persistence"
Cohesion: 0.22
Nodes (8): Authenticated, OfflinePreview, GroupInfo, UserProfile, CreatePostSheet(), GroupCardItem(), GroupDetailView(), GroupsScreen()

### Community 19 - "Self-Update Pipeline"
Cohesion: 0.18
Nodes (11): SelfUpdateManager, UpdateManifest, UpdateUiState, Available, Checking, Downloading, Error, Idle (+3 more)

### Community 20 - "Stealth Meta Network Gateway"
Cohesion: 0.23
Nodes (5): MetaLinkPolicy, NavigationDecision, BlockHijack, LoadInApp, OpenExternal

### Community 21 - "Local AI Ad Shield"
Cohesion: 0.21
Nodes (3): AdFeatureExtractor, NormalizedTextResult, ExtractedFeatures

### Community 22 - "Stealth Meta Network Gateway"
Cohesion: 0.20
Nodes (6): UpdateChecker, UpdateCheckResult, Error, UpdateAvailable, UpToDate, UpdateSecurityPolicy

### Community 23 - "Facebook Domain Models"
Cohesion: 0.18
Nodes (9): FacebookBottomNavBar(), FacebookTopAppBar(), TopBarCircleAction(), MainTab, GROUPS, HOME, NOTIFICATIONS, PROFILE (+1 more)

### Community 24 - "Self-Update Pipeline"
Cohesion: 0.24
Nodes (6): ApkDownloader, DownloadResult, ChecksumMismatch, Error, InvalidPackage, Success

### Community 25 - "Self-Update Pipeline"
Cohesion: 0.20
Nodes (5): InstallDispatchResult, Error, Launched, PermissionRequired, UpdateConfig

### Community 28 - "Module Cluster 28 (ProfileSubTab)"
Cohesion: 0.50
Nodes (4): ProfileSubTab, ABOUT, PHOTOS, POSTS

## Knowledge Gaps
- **46 isolated node(s):** `LIKE`, `LOVE`, `CARE`, `HAHA`, `WOW` (+41 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 221 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **10 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `FacebookAppViewModel` connect `Self-Update Pipeline` to `Stealth Meta Network Gateway`, `Local AI Ad Shield`, `Local AI Ad Shield`, `Repository & Encrypted Persistence`, `Compose UI & ViewModel`, `Self-Update Pipeline`, `Self-Update Pipeline`, `Repository & Encrypted Persistence`, `Facebook Domain Models`, `Self-Update Pipeline`, `Stealth Meta Network Gateway`, `Stealth Meta Network Gateway`, `Facebook Domain Models`, `Repository & Encrypted Persistence`, `Compose UI & ViewModel`?**
  _High betweenness centrality (0.174) - this node is a cross-community bridge._
- **What connects `LIKE`, `LOVE`, `CARE` to the rest of the system?**
  _46 weakly-connected nodes found - possible missing edges._
- **Should `Stealth Meta Network Gateway` be split into smaller, more focused modules?**
  _Cohesion score 0.06596578025149454 - nodes in this community are weakly interconnected._
- **Why does `MediaImageLoader` connect `Repository & Encrypted Persistence` to `Local AI Ad Shield`, `Stealth Meta Network Gateway`, `Stealth Meta Network Gateway`, `Compose UI & ViewModel`, `Compose UI & ViewModel`, `Compose UI & ViewModel`, `Self-Update Pipeline`, `Self-Update Pipeline`, `Self-Update Pipeline`, `Repository & Encrypted Persistence`, `Compose UI & ViewModel`?**
  _High betweenness centrality (0.143) - this node is a cross-community bridge._
- **Should `Local AI Ad Shield` be split into smaller, more focused modules?**
  _Cohesion score 0.06882882882882883 - nodes in this community are weakly interconnected._
- **Why does `FacebookRepository` connect `Local AI Ad Shield` to `Stealth Meta Network Gateway`, `Local AI Ad Shield`, `Self-Update Pipeline`, `Self-Update Pipeline`, `Repository & Encrypted Persistence`?**
  _High betweenness centrality (0.089) - this node is a cross-community bridge._
- **Should `Local AI Ad Shield` be split into smaller, more focused modules?**
  _Cohesion score 0.09182692307692308 - nodes in this community are weakly interconnected._