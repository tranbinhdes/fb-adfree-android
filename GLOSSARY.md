# FB AdFree Domain Glossary

Domain vocabulary for the native Android ad-free Facebook client, covering content rendering, on-device advertisement filtering, account protection, and self-updating.

## Feed & Content

**FeedPost**:
An individual timeline entry authored by a person, page, or group that carries body copy, optional media or link previews, reaction tallies, comments, **PostMetadata**, and **PostUiSignals**.
_Avoid_: StoryCard, TimelineItem, StatusUpdate

**PostMetadata**:
Structured payload attributes attached to a **FeedPost**, story, or reel—such as sponsored flags, campaign identifiers, tracking node counts, and call-to-action types—used to distinguish commercial promotions from organic content.
_Avoid_: ExtraInfo, RawJsonFields, AdTags

**PostUiSignals**:
Visual layout indicators observed on a **FeedPost**, story, or reel—such as sponsored badges, zero-width obfuscated disclosure labels, external shop cards, lead-generation forms, or "Why am I seeing this ad?" menus—evaluated before presentation.
_Avoid_: DomFlags, LayoutHints, CssMarkers

## Ad Shield & Continual Learning

**OnDeviceAdClassifier**:
The local statistical model that scores a **FeedPost**, story, or reel strictly on-device without network calls, producing an ad probability and supporting continual weight adaptation from user feedback.
_Avoid_: CloudDetector, RegexFilter, RemoteScorer

**AdModelAdaptationStore**:
The durable local store that preserves **OnDeviceAdClassifier** weight deltas learned on-device across application restarts and clears them upon explicit user reset.
_Avoid_: ModelCache, RemoteWeights, FeedbackLog

**AdShieldStats**:
An aggregate summary of items scanned, sponsored items removed across feed, stories, and reels, recent blocking reasons, and the count of samples learned on-device via **OnDeviceAdClassifier**.
_Avoid_: BlockCounter, TelemetryMetrics, FilterLogs

## Session, Stealth & Safety

**GuestSandbox**:
An isolated, zero-network preview session (`OfflinePreview`) populated exclusively with local seed data so a user or reviewer can explore every feature with zero risk of triggering an account lock or **CheckpointCircuitBreaker**.
_Avoid_: DemoMock, FakeLogin, AnonymousToken

**MetaStealthInterceptor**:
The outbound request sanitizer that enforces consistent Chrome Mobile or Katana client headers, pairs API calls with a persistent per-install device identifier, and blocks any request carrying runtime or framework leaks.
_Avoid_: HeaderSpoofer, ProxyMiddleware, UserAgentPatcher

**CheckpointCircuitBreaker**:
The protective safety latch that trips upon detecting Meta checkpoint challenges, login approval locks, or expired session errors, halting all outbound background fetches until the user explicitly resets the session.
_Avoid_: RetryLoop, AutoRelogin, ErrorSilencer

## Self-Update

**SelfUpdateManager**:
The coordinator that verifies a signed release manifest against the running build, downloads and validates the APK's SHA-256 integrity checksum, and hands the package off to Android's installer only when install permission is granted.
_Avoid_: AutoPatcher, BackgroundDownloader, HotSwapper
