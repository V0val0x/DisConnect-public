# DisConnect — Family Wellness & Parental Control

An Android prototype for healthy screen-time management. The child's device monitors its own foreground apps, classifies content in real time (brainrot / educational / toxic), and syncs to a backend. Parents get a live dashboard, push notifications when harmful content is detected, and a one-tap DNS block that cuts off social media at the network level.

---

## Screenshots

| Parent Dashboard | Content Log | Child Shield | Mindless-Scrolling Detection |
|:-:|:-:|:-:|:-:|
| ![Parent](screenshots/parent_dashboard.png) | ![Log](screenshots/content_log.png) | ![Child](screenshots/child_screen.png) | ![Scrolling](screenshots/mindless_scrolling.png) |

---

## Key Features

| Feature | How it works |
|---------|-------------|
| **Real-time content classification** | `AccessibilityService` reads the live UI node tree of any foreground app (TikTok captions, YouTube titles, Instagram labels) and passes the text to an on-device classifier. No camera permission, no OCR. |
| **On-device ML + keyword fallback** | A TFLite text-classification model (Embedding → Dense → softmax, 4 classes) runs on-device. If the model is unavailable the pipeline falls back to curated keyword sets. |
| **DNS-level social-media block** | `VpnService` creates a TUN interface and intercepts all DNS queries (UDP port 53). Blocked domains get an NXDOMAIN reply; others are forwarded to the configured upstream DNS. IPv6 routes are captured to prevent bypass. |
| **Overlay guard** | When a guarded app is opened while the block is active, `AccessibilityService` draws a fullscreen overlay and sends the user back to the home screen. |
| **WebSocket instant block** | Parent's block toggle reaches the child device in under 1 second via a persistent WebSocket connection — no polling delay. |
| **Parent notifications** | `WorkManager` polls the backend every minute. Heads-up notifications fire when the content log has a recent brainrot or toxic entry, with the exact context line that triggered the alert (e.g., `[self-harm] how to kill yourself tutorial`). |
| **Wellness points** | +5 for educational content, −2 for brainrot/toxic (floor 0). Displayed on the child's shield screen. |
| **GDPR erasure** | One tap on the parent dashboard sends `DELETE /parent/data/{child_id}` to wipe all stored data for a child. |
| **Boot persistence** | `BootReceiver` restarts the monitoring service after device reboot. |

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Backend  (REST + WebSocket)               │
│              FastAPI  ·  in-memory store  ·  :8000           │
└──────────────────┬─────────────────────┬───────────────────┘
                   │                     │
        ┌──────────┴──────────┐ ┌────────┴──────────┐
        │   PARENT DEVICE     │ │   CHILD DEVICE    │
        │                     │ │                   │
        │  ParentDashboard    │ │  WellnessMonitor  │
        │  ReportCheckWorker  │ │  Service (30 s)   │
        │  (WorkManager, 1min)│ │       │           │
        │                     │ │  AccessibilityService
        │  Block toggle ──────┼─┼─► WebSocket push │
        │                     │ │       │           │
        │  Notifications ◄────┼─┼─ /sync (label,   │
        │  (heads-up banner)  │ │   snippet, zone) │
        └─────────────────────┘ │       │           │
                                │  VPN DNS sinkhole │
                                │  (TUN / RFC 1035) │
                                └───────────────────┘
```

### Layer map

| Layer | File | Responsibility |
|-------|------|----------------|
| **Data / API** | `data/api/DisConnectApi.kt` + `ApiModels.kt` | Retrofit interface + Gson-aligned DTOs |
| **Repository** | `data/WellnessRepository.kt` | `Result<T>` wrappers; single source of truth for network calls |
| **Preferences** | `data/PreferencesManager.kt` | DataStore: serverIp, childId, appMode |
| **Monitor service** | `service/WellnessMonitorService.kt` | Foreground service; 30 s poll loop; WebSocket client; zone & guarded-apps refresh |
| **VPN service** | `service/DisConnectVpnService.kt` | TUN DNS sinkhole, NXDOMAIN for blocked domains, protected upstream forward |
| **Accessibility** | `service/DisConnectAccessibilityService.kt` | Live window-text extraction via node tree; overlay guard + soft-block countdown |
| **Report worker** | `service/ReportCheckWorker.kt` | WorkManager; fires parent notifications; self-scheduling chain |
| **OCR / Classifier** | `util/OcrContentAnalyzer.kt` | TFLite-first → keyword fallback; `analyzeText()` + `analyze(bitmap)` |
| **TFLite wrapper** | `util/TfliteContentClassifier.kt` | Loads `content_classifier.tflite` from assets; int32 token input → float32[4] scores |
| **Usage tracker** | `util/AppUsageTracker.kt` | `UsageStatsManager` wrapper; package → brainrot / educational / neutral |
| **Parent UI** | `ui/screens/ParentDashboardScreen.kt` | Wellness card, screen-time bars, content log, block toggle, GDPR erase |
| **Child UI** | `ui/screens/ChildScreen.kt` | Pulsing shield, connection status, today's usage breakdown, points |
| **Onboarding** | `ui/screens/OnboardingScreen.kt` | Server IP, child ID, parent/child role select with consent dialog |
| **Navigation** | `navigation/AppNavigation.kt` | NavHost; start destination driven by DataStore mode |

---

## Content Classification Pipeline

```
UsageStats.currentForegroundApp()
          │
          ▼
classifyPackage(pkg)   ← package-level heuristic
          │
     == "brainrot" ?
          │
    YES   │   NO → use package label as-is
          ▼
DisConnectAccessibilityService.windowText  (live node tree)
          │
     not blank?
          │
    YES   ▼
OcrContentAnalyzer.analyzeText(text)
          │
          ├─ toxicOverrideKeywords match?  → "toxic" + context line (e.g. "[self-harm] …")
          │
          ├─ TfliteContentClassifier available?
          │      YES → classifyWithScores() → label + confidence
          │      NO  → keyword fallback
          │
          └─ keywordAnalyze()
                 toxic kws → "[cyberbullying/toxic] <line containing keyword>"
                 brainrot kws → "brainrot"  (no snippet — label is enough)
                 educational kws → "educational"
                 else → "neutral"
          │
          ▼
POST /sync  { content_label, content_snippet (for toxic only) }
```

### Keyword sets

**Brainrot:** reels, shorts, fyp, for you, viral, explore, swipe up, skibidi, sigma, rizz, gyatt, npc, delulu, …

**Toxic overrides** (always flagged regardless of model output):
- *Political extremism* — specific public figures and movements
- *Exploitation* — specific convicted/charged individuals
- *Self-harm / drug content* — instructional phrases
- *Violent extremism* — specific organizations and phrases

**Educational:** lesson, course, lecture, quiz, chapter, tutorial, learn, study, programming, calculus, algorithm, …

---

## VPN DNS Sinkhole

```
Device DNS query
       │
       ▼
TUN fd (raw IPv4 packet)
       │
       ├─ UDP dst_port=53? ──NO──► drop
       │
       ▼
parse DNS query name
       │
       ├─ in BLOCKED_DOMAINS? ──YES──► RFC 1035 NXDOMAIN → write to TUN
       │
       └─ NO ──► forward to upstream DNS via protect()ed DatagramSocket
                  → wrap response in IPv4/UDP → write to TUN
```

**Blocked domains:** TikTok (core + CDN), Instagram, Snapchat, Twitter/X, Facebook, Reddit, Pinterest — including www. variants.

IPv6 is captured via `.addAddress("fd00::1", 7).addRoute("::", 0)` and all IPv6 packets are dropped, closing the IPv6-DNS bypass path.

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3, Navigation Compose |
| Async | Kotlin Coroutines + `StateFlow` |
| Networking | Retrofit 2.11, OkHttp 4.12 (incl. WebSocket), Gson |
| Background work | WorkManager (self-scheduling `CoroutineWorker`) |
| Persistence | DataStore Preferences |
| On-device ML | TFLite 2.14 (model not distributed — see below) |
| OCR | Google ML Kit Text Recognition 16 (bundled Latin) |
| Android services | `Service` (foreground/dataSync), `VpnService`, `AccessibilityService` |
| Build | Gradle 8.11.1, AGP 8.9.1, compileSdk/targetSdk 36, minSdk 24 |

---

## Project Structure

```
DisConnect-public/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/
│       │   └── vocab.txt              # 5 000-word tokenizer vocabulary
│       ├── java/com/example/disconnect/
│       │   ├── MainActivity.kt
│       │   ├── data/
│       │   │   ├── api/               # Retrofit interface, models, RetrofitClient
│       │   │   ├── PreferencesManager.kt
│       │   │   └── WellnessRepository.kt
│       │   ├── navigation/
│       │   │   └── AppNavigation.kt
│       │   ├── service/
│       │   │   ├── WellnessMonitorService.kt
│       │   │   ├── DisConnectVpnService.kt
│       │   │   ├── DisConnectAccessibilityService.kt
│       │   │   ├── ReportCheckWorker.kt
│       │   │   └── BootReceiver.kt
│       │   ├── ui/
│       │   │   ├── theme/             # Sage Green / Slate Gray palette
│       │   │   ├── components/        # SharedComponents (progress bars, chips, skeleton)
│       │   │   └── screens/           # Onboarding, ParentDashboard, Child
│       │   ├── util/
│       │   │   ├── OcrContentAnalyzer.kt
│       │   │   ├── TfliteContentClassifier.kt
│       │   │   ├── AppUsageTracker.kt
│       │   │   └── ScreenCaptureManager.kt
│       │   └── viewmodel/
│       │       ├── ParentViewModel.kt
│       │       └── ChildViewModel.kt
│       └── res/
│           └── xml/
│               └── accessibility_service_config.xml
├── gradle/
├── screenshots/
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── gradlew
└── settings.gradle.kts
```

---

## Build

Requirements: Android Studio Ladybug 2024.2+ · Android SDK 36 · Java (bundled JBR).

```bash
git clone https://github.com/<you>/DisConnect.git
cd DisConnect

export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"  # macOS
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

> **Note — ML classifier model:**
> The TFLite binary (`content_classifier.tflite`) is not included in this repository.
> Without it `TfliteContentClassifier` throws on init and `OcrContentAnalyzer` automatically falls back to keyword matching — the app is fully functional in that mode.
> If you want to train your own model, the architecture is:
> `Embedding(vocab=5000, dim=32) → GlobalAveragePooling → Dense(64, relu) → Dense(4, softmax)`
> Classes: `[brainrot, educational, neutral, toxic]`

> **Note — Backend:**
> The FastAPI backend is not included in this repository. The Android app points to a configurable server IP (entered during onboarding). The full REST + WebSocket API contract is described below.

---

## Backend API Contract

The app communicates with a FastAPI server. You can implement your own backend against this contract.

| Method | Path | Request body | Response |
|--------|------|-------------|----------|
| `POST` | `/sync` | `{device_id, app_name, duration_sec, content_label, zone, content_snippet?}` | `{status, block_active, message, points, zone}` |
| `GET`  | `/parent/report/{child_id}` | — | `{total_brainrot_sec, total_educational_sec, total_neutral_sec, apps[], wellness_tip, block_active, alerts[], zone}` |
| `GET`  | `/parent/content/{child_id}` | — | `{entries: [{ts, app_name, content_label, snippet}]}` |
| `POST` | `/settings/toggle_block` | `{child_id, block?: bool}` | `{child_id, block_active, message}` |
| `GET`  | `/settings/{child_id}` | — | `{block_active, guarded_packages[]}` |
| `GET`  | `/settings/guarded_apps/{child_id}` | — | `{packages[]}` |
| `POST` | `/settings/guarded_apps/{child_id}` | `{packages[]}` | `{packages[]}` |
| `GET`  | `/wellness/points/{child_id}` | — | `{points, log[]}` |
| `POST` | `/alerts/permission` | `{device_id, permission}` | `{status}` |
| `DELETE` | `/parent/data/{child_id}` | — | `{status, child_id}` |
| `WS`   | `/ws/{child_id}` | — | push `{block_active: bool}` on toggle |
| `GET`  | `/health` | — | `{status: "ok"}` |

`content_label` values: `"brainrot"` · `"educational"` · `"neutral"` · `"toxic"`

---

## Permissions Required

| Permission | Who needs it | Why |
|-----------|-------------|-----|
| `PACKAGE_USAGE_STATS` | Child | Detect foreground app via `UsageStatsManager` — granted manually in Settings → Apps → Special access |
| `BIND_VPN_SERVICE` | Child | TUN interface for DNS sinkhole |
| `BIND_ACCESSIBILITY_SERVICE` | Child | Live UI node-tree access + overlay guard |
| `FOREGROUND_SERVICE_DATA_SYNC` | Child | Background monitoring service (API 34+) |
| `POST_NOTIFICATIONS` | Parent | Push notifications for harmful content and wellness alerts (API 33+) |
| `RECEIVE_BOOT_COMPLETED` | Child | Auto-restart monitoring after device reboot |

---

## Known Limitations (prototype scope)

| Area | Status |
|------|--------|
| Authentication | None — API is open; designed for local-network / demo use |
| Screen capture | `ScreenCaptureManager` returns a synthetic bitmap; real `MediaProjection` is stubbed. The main classification path uses Accessibility node text instead. |
| Non-DNS traffic | TCP/QUIC traffic is dropped by the VPN when block is active; cached CDN IPs may still be reachable for ~30 s |
| Server persistence | In-memory only; all stats reset on server restart |
| iOS | Android only |
| Instant block lag | Up to 30 s via REST polling; WebSocket reduces this to <1 s when the child device is connected |
