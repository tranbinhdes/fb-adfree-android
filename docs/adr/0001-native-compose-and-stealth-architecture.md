# 0001: Native Jetpack Compose, On-Device Continual Ad Shield, and Stealth Session Architecture

We replaced the legacy WebView shell with a native Jetpack Compose Android client powered by an offline continual-learning ad classifier, a Safe Session Cookie + **GuestSandbox** login flow, and a strict outbound **MetaStealthInterceptor** + **CheckpointCircuitBreaker** safety layer. Together, these choices eliminate third-party WebView DOM fragility, keep all ad detection 100% private on-device, and protect user accounts from automated-client checkpoint locks (956/282).

## Considered Options

### 1. Native Jetpack Compose UI vs. WebView DOM/CSS Injection
- **WebView + JS/CSS injection (rejected)**: Relies on Facebook's mutable mobile web DOM (`m.facebook.com`/`mbasic`), exposes `WebView` runtime footprints (`; wv` / `X-Requested-With`), and breaks whenever obfuscated split-span badges or Comet layouts shift.
- **Native Jetpack Compose + Material 3 (chosen)**: Renders all 9 Facebook feature surfaces directly in Kotlin using FDS design tokens (`#1877F2`, `#F0F2F5`, `#FFFFFF`), eliminates `android.webkit.WebView` from the view hierarchy, and guarantees deterministic `Modifier.testTag` assertions.

### 2. On-Device Logistic Regression + Continual Learning vs. Cloud AI Inference
- **External AI API / Cloud Scoring (rejected)**: Violates offline availability, adds per-feed latency, and transmits private social feed text to third-party servers.
- **On-Device Logistic Regression + L2-Regularized Online SGD (`OnDeviceAdClassifier` + `AdModelAdaptationStore`) (chosen)**: Runs in sub-millisecond time completely offline using NFC normalization, spaced-letter de-obfuscation, and multi-modal features (**PostMetadata** + **PostUiSignals** + EN/VI text), while letting users teach the model via `"Hide / Report as Ad"` and persist deltas locally.

### 3. Safe Session Cookie + GuestSandbox + Stealth Sanitizer vs. Direct Password / Raw OkHttp Calls
- **Direct Password Login as Default & Unsanitized `OkHttp` (rejected)**: High risk of triggering Meta checkpoint/956 account locks when password login is automated or when `User-Agent: okhttp/...` leaks alongside `X-FB-HTTP-Engine: Liger` on web routes.
- **Safe Session Cookie Primary + GuestSandbox + `MetaStealthInterceptor` + `CheckpointCircuitBreaker` (chosen)**: Promotes `c_user`/`xs` session cookie import and a zero-network **GuestSandbox** (`OfflinePreview`) first, gates password login behind an explicit risk warning with zero auto-retries, isolates Chrome Mobile web headers from Katana B-API headers with a persisted per-install RFC-4122 UUID, encrypts stored tokens/cookies via AES-GCM, and halts all background network traffic immediately if a checkpoint (`405`/`190`/`/checkpoint/`) is detected.

## Consequences

- **No WebView Runtime Debt**: Removing `androidx.webkit` and JS/CSS adblock assets permanently eliminates WebView crash recovery and DOM race conditions, at the cost of maintaining native Kotlin GraphQL/mbasic parsers alongside local seed/cache resilience.
- **Deterministic Offline Evaluation & Continual Adaptation**: Base weights in `assets/ai/ad_detector_model.json` remain strictly isolated from the 72-sample evaluation dataset (`precision >= 0.85`, `recall >= 0.85`, `FPR <= 0.05`), while `AdModelAdaptationStore` safely bounds online weight updates so user feedback cannot cause runaway false positives.
- **Account Safety Precedes Background Sync**: Tripping **CheckpointCircuitBreaker** intentionally stops background refreshes and falls back to **GuestSandbox**/cached state rather than retrying against Meta endpoints.
