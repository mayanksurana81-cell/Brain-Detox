# Brain Detox — Technical Architecture & System Context Document

> **Purpose:** Complete, implementation-accurate technical reference for the **Brain Detox** Android application (`com.example.braindetox`), designed for deep-dive code walkthroughs, system design reviews, and Android/SDE interview preparation.

---

## 1. Project Overview & Tech Stack

### Summary & Core Problem Solved
**Brain Detox** is a native, local-first Android digital wellbeing application that curbs compulsive social media usage by enforcing per-app daily screen-time limits (and optional Instagram Reel limits), intercepting over-limit apps in real time, gating temporary extensions behind a math challenge with cooldowns, and offering an on-demand **AI Usage Coach** powered by Firebase AI Logic (`gemini-3.5-flash-lite`).

### End-to-End User Flow
1. **Onboarding (5 Steps):** Welcome → 4 Mandatory System Permissions (Usage Access, Accessibility Service, Battery Optimization, Display over other apps) → Select Monitored Apps (2-column grid of 8 presets) → Set Daily Limits → Configure Math Challenges (`Difficulty`, question count, reward minutes).
2. **Background Enforcement:** `AppMonitorService` (3-second foreground service loop) + `BlockAccessibilityService` (event-driven `TYPE_WINDOW_STATE_CHANGED` + Instagram `ReelDetector`) track foreground usage, update Room, show an optional `OverlayManager` floating pill, and launch `BlockActivity` when limits are reached.
3. **Math Challenge Unlock:** From `BlockActivity`, if not on cooldown, the user launches `MathChallengeActivity`, solves a generated batch of arithmetic problems (`>= 60%` correct), and earns `rewardMinutes` via `BrainDetoxRepository.grantExtraTime()`.
4. **Main App (`MainActivity`):**
   - **Dashboard:** Protection status banner (tappable to open Settings when inactive), streak/challenges/remaining summary, **AI Usage Coach** entry card, and per-app progress cards (auto-refreshes every 10s).
   - **Statistics:** 7-day vertical bar chart (`WeeklyChart`), per-app weekly totals, streak/time-saved stats, and achievements.
   - **Settings:** Lifecycle-aware permission status cards, blocked app toggles/limits/modes/removal, math challenge configuration, and a `debug`-only Gemini connectivity diagnostic.
   - **AI Usage Coach:** User-triggered 7-day analysis via `FirebaseAiUsageCoachClient` with strict JSON parsing, Kotlin-side validation, and explicit transactional limit approval.

### Tech Stack & Build Configuration
- **Module:** Single-module Android app (`:app`, namespace `com.example.braindetox`)
- **Language & Build:** Kotlin `2.0.21` (JVM target `11`), AGP `8.11.2`, KSP `2.0.21-1.0.27`, Gradle `8.13`
- **SDK Versions:** `compileSdk = 36`, `minSdk = 28` (Android 9), `targetSdk = 34` (Android 14)
- **UI:** Jetpack Compose (BOM `2024.09.00`), Material 3, Navigation Compose `2.8.5`, Material Icons Extended `1.7.6`
- **Lifecycle & State:** `lifecycle-viewmodel-compose` & `lifecycle-runtime-compose` `2.8.7`, `StateFlow`, Coroutines
- **Persistence & Scheduling:** Room `2.6.1` (`room-runtime`, `room-ktx`, KSP `room-compiler`), WorkManager `2.9.1` (`work-runtime-ktx`)
- **AI & Security:** Google Services plugin `4.6.0`, Firebase BOM `35.2.0`, `com.google.firebase:firebase-ai` (`18.2.0`), `firebase-appcheck-debug` (`debugImplementation` only), `kotlinx-serialization-json` `1.8.1`
- **Testing:** JUnit 4 (`4.13.2`), `kotlinx-coroutines-test` (`1.9.0`), Espresso/Compose UI test deps

### Required Android Permissions (`AndroidManifest.xml`)
| Permission | Architectural Necessity |
| :--- | :--- |
| `INTERNET` | Required for Firebase AI Logic (`gemini-3.5-flash-lite`) and App Check token exchange. |
| `PACKAGE_USAGE_STATS` | Checked via `AppOpsManager` as a core monitoring permission (paired with Accessibility tracking). |
| `BIND_ACCESSIBILITY_SERVICE` | Binds `BlockAccessibilityService` for instant `TYPE_WINDOW_STATE_CHANGED` foreground detection, background activity launch privilege, and Instagram `ReelDetector` window content inspection. |
| `SYSTEM_ALERT_WINDOW` | Required for `OverlayManager` (`TYPE_APPLICATION_OVERLAY`) and for `AppMonitorService` to launch `BlockActivity` mid-session from the background on Android 10+. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Allows `AppMonitorService` (`foregroundServiceType="specialUse"`, subtype `usage_monitoring`) to run continuously on Android 14+. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevents OEMs (e.g., OxygenOS) from killing the polling service/accessibility binding. |
| `RECEIVE_BOOT_COMPLETED` | Enables `BootReceiver` to restart `AppMonitorService` after device reboot. |
| `POST_NOTIFICATIONS` | Required on Android 13+ (`TIRAMISU`) for the persistent foreground service notification. |

---

## 2. Complete Project Directory & File-by-File Map

```text
BrainDetox/
├── build.gradle.kts, settings.gradle.kts, gradle/libs.versions.toml, README.md
└── app/
    ├── build.gradle.kts, google-services.json (untracked local config)
    └── src/
        ├── debug/java/com/example/braindetox/
        │   ├── AppCheckInitializer.kt
        │   └── ui/settings/DebugGeminiConnectivitySection.kt
        ├── release/java/com/example/braindetox/
        │   ├── AppCheckInitializer.kt
        │   └── ui/settings/DebugGeminiConnectivitySection.kt
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/xml/ (accessibility_service_config.xml, backup_rules.xml, data_extraction_rules.xml)
        │   └── java/com/example/braindetox/
        │       ├── BrainDetoxApplication.kt
        │       ├── MainActivity.kt
        │       ├── ai/ (AiUsageCoachClient.kt, FakeAiUsageCoachClient.kt, FirebaseAiUsageCoachClient.kt, UsageCoachPromptBuilder.kt, UsageCoachReportParser.kt, UsageCoachReportValidator.kt)
        │       ├── block/BlockActivity.kt
        │       ├── challenge/MathChallengeActivity.kt
        │       ├── core/ (PermissionHelper.kt, UsageTracker.kt)
        │       ├── data/local/ (AppDatabase.kt, Converters.kt, Daos.kt, Entities.kt, EntityMappers.kt)
        │       ├── data/repository/BrainDetoxRepository.kt
        │       ├── domain/ (MathProblemGenerator.kt, SocialMediaApps.kt, model/Models.kt, model/AiCoachModels.kt)
        │       ├── receiver/BootReceiver.kt
        │       ├── service/ (AppMonitorService.kt, BlockAccessibilityService.kt, OverlayManager.kt, ReelDetector.kt)
        │       ├── ui/ (coach/AiUsageCoachScreen.kt, components/BrainDetoxComponents.kt, components/UsageProgressBar.kt, dashboard/DashboardScreen.kt, navigation/Routes.kt, onboarding/OnboardingScreen.kt, settings/SettingsScreen.kt, statistics/StatisticsScreen.kt, theme/*, viewmodel/ViewModels.kt, viewmodel/AiUsageCoachViewModel.kt)
        │       └── worker/DailyResetWorker.kt
        └── test/java/com/example/braindetox/
            ├── WeeklyCoachSummaryTest.kt
            ├── UsageCoachParsingAndValidationTest.kt
            └── AiUsageCoachViewModelTest.kt
```

### Key File Summaries
- **`BrainDetoxApplication.kt`**: Application singleton initializing `AppCheckInitializer.install()`, `AppDatabase` (`brain_detox.db` v2 with `MIGRATION_1_2`), `BrainDetoxRepository`, lazy `aiUsageCoachClient` (`FirebaseAiUsageCoachClient`), and `DailyResetWorker.schedule()`. Communicates with Room, Repository, AI layer, and WorkManager.
- **`MainActivity.kt`**: Single launcher activity requesting `POST_NOTIFICATIONS`, starting `AppMonitorService`, ensuring repository defaults, and hosting `BrainDetoxApp()` (`OnboardingScreen` vs `Scaffold` + `NavHost` for `DASHBOARD`, `STATISTICS`, `SETTINGS`, `AI_COACH`).
- **`core/PermissionHelper.kt`**: Centralizes status checks (`AppOpsManager`, `AccessibilityManager`, `PowerManager`, `Settings.canDrawOverlays`) and safe fallback Settings intents (`startActivityWithFallback`) for all 4 mandatory permissions.
- **`core/UsageTracker.kt`**: Reads `BlockAccessibilityService.currentForegroundPackage` and computes incremental session deltas in `tick()`, returning `0L` on package changes so time is never misattributed.
- **`service/BlockAccessibilityService.kt`**: Receives `TYPE_WINDOW_STATE_CHANGED`, updates `@Volatile currentForegroundPackage` (filtering own-package events against `OWN_ACTIVITY_CLASSES` so `OverlayManager` windows don't overwrite the monitored foreground app, while tracking `BlockActivity`/`MathChallengeActivity`/`MainActivity`), resets/delegates Instagram events to `ReelDetector`, and launches `BlockActivity` on app-switch breaches.
- **`service/AppMonitorService.kt`**: `specialUse` foreground service polling `UsageTracker.tick()` every `3_000L` ms, recording usage via `BrainDetoxRepository.recordUsage()`, enforcing mid-session limits via `BlockActivity` (when `canDrawOverlays`), and updating `OverlayManager`.
- **`service/ReelDetector.kt`**: Two-phase debounced Accessibility node-tree inspector (`350ms` debounce, `3000ms` pending timeout, `ArrayDeque(3)` bounce-back suppression) that increments Instagram reel counts in `ReelCountDao`.
- **`service/OverlayManager.kt`**: Manages a non-focusable, non-touchable `TYPE_APPLICATION_OVERLAY` status pill (`"🧸 Xm left"` or `"🧸 X Reels"`) via `WindowManager` on `MainLooper`.
- **`block/BlockActivity.kt`**: `singleTask` blocking screen (`isBlockScreenActive` flag) offering "Solve math to unlock more time" (when not on cooldown) or "I'm done for now" (`ACTION_MAIN`/`CATEGORY_HOME`).
- **`challenge/MathChallengeActivity.kt`**: Renders `MathProblemGenerator` batches, requires `>= 60%` correct answers, and calls `repo.grantExtraTime()` before finishing.
- **`data/local/AppDatabase.kt`, `Entities.kt`, `Daos.kt`, `Converters.kt`, `EntityMappers.kt`**: Room v2 schema (6 entities), `TypeConverter`s for `LocalDate`/`LocalTime`, DAO queries, and entity-domain mappers.
- **`data/repository/BrainDetoxRepository.kt`**: Single source of truth implementing `UsageCoachDataSource`; handles limit checks (`shouldBlock`), usage recording (`recordUsage`), `DailyReset` + 90-day purge, 7-day `getWeeklyCoachSummary()`, and transactional `applySuggestedDailyLimit()`.
- **`ai/*`**: `AiUsageCoachClient`, `FakeAiUsageCoachClient`, `FirebaseAiUsageCoachClient` (`gemini-3.5-flash-lite` + `Schema` structured output), `UsageCoachPromptBuilder` (escaped `<usage_summary_data>`), `UsageCoachReportParser` (`kotlinx.serialization`), and `UsageCoachReportValidator` (business-rule enforcement).
- **`ui/viewmodel/ViewModels.kt` & `AiUsageCoachViewModel.kt`**: `DashboardViewModel`, `SettingsViewModel`, `StatisticsViewModel`, `OnboardingViewModel`, `AiUsageCoachViewModel`, and manual `ViewModelFactory`.
- **`ui/components/BrainDetoxComponents.kt` & `UsageProgressBar.kt`**: Shared Material 3 dark design system (`DetoxCard`, `DetoxPillChip`, `PermissionStatusCard`, `AppIconBadge`, `AppVisuals`, rounded `UsageProgressBar`).
- **`worker/DailyResetWorker.kt` & `receiver/BootReceiver.kt`**: 24-hour WorkManager periodic reset and `BOOT_COMPLETED` service restart.

---

## 3. End-to-End Architecture & Data Flow

Brain Detox follows **MVVM with manual dependency injection** (`BrainDetoxApplication.instance` + `ViewModelFactory`) and unidirectional `StateFlow` UI state.

```text
Android System Events
  ├── AccessibilityEvent (TYPE_WINDOW_STATE_CHANGED / CONTENT_CHANGED)
  │     └──► BlockAccessibilityService
  │            ├── Updates @Volatile currentForegroundPackage
  │            ├── Delegates Instagram ──► ReelDetector ──► repo.incrementReelCount()
  │            └── On app switch ──► repo.shouldBlock() ──► BlockActivity
  │
  └── 3s Coroutine Loop (AppMonitorService + UsageTracker.tick())
        ├── repo.recordUsage(pkg, deltaMs) ──► UsageLogDao.insert() + BlockedAppDao.update()
        ├── repo.shouldBlock(pkg) ──► (if canDrawOverlays) ──► BlockActivity ──► MathChallengeActivity
        └── OverlayManager.showOrUpdate()

Room Database (brain_detox.db)
  └──► BrainDetoxRepository (implements UsageCoachDataSource)
        ├── Flow<List<BlockedApp>> / summaries ──► Dashboard/Statistics/Settings ViewModels ──► Compose UI
        └── getWeeklyCoachSummary() ──► AiUsageCoachViewModel ──► FirebaseAiUsageCoachClient (Gemini)
                                                                       │
        User taps "Approve Limit" ◄── AiCoachUiState.Success ◄─────────┘ (Parser + Validator)
              └──► repo.applySuggestedDailyLimit() [db.withTransaction] ──► BlockedAppDao.update()
```

---

## 4. Core Engineering Mechanics & System Design Tradeoffs

- **App Usage & Screen-Time Tracking:**
  `UsageTracker.getForegroundPackage()` reads `BlockAccessibilityService.currentForegroundPackage` (`@Volatile`) rather than polling `UsageStatsManager` (which is throttled/delayed on OEM devices). `AppMonitorService` polls every `3_000L` ms. On the first tick after an app switch (`current != lastForegroundPackage`), `UsageTracker.tick()` returns `0L` so transition intervals aren't misattributed. Subsequent ticks insert ~3s `UsageLogEntity` rows and recompute `remainingMinutesToday`.
- **Real-Time Interception & Math Challenge Protection:**
  `BlockAccessibilityService` blocks instantly on `TYPE_WINDOW_STATE_CHANGED` (3s debounce, `!BlockActivity.isBlockScreenActive`), while `AppMonitorService` enforces mid-session limits if `Settings.canDrawOverlays()` is true. Crucially, `BlockAccessibilityService` updates `currentForegroundPackage` to `com.example.braindetox` **only** when `event.className` matches `OWN_ACTIVITY_CLASSES` (`MainActivity`, `BlockActivity`, `MathChallengeActivity`) and skips `shouldBlock()` for its own package—ignoring non-Activity own-package windows like `OverlayManager`'s `LinearLayout` (`TYPE_APPLICATION_OVERLAY`) so the overlay doesn't overwrite the monitored foreground app, while preventing `AppMonitorService` from interrupting `MathChallengeActivity` every 3 seconds.
- **Reel Detection (`ReelDetector`):**
  For `com.instagram.android`, `TYPE_WINDOW_CONTENT_CHANGED` / `TYPE_VIEW_SCROLLED` events are debounced (`350ms` + `500ms` forced confirm), modals/overlays are filtered out, and a `ReelIdentity(creator, caption)` is confirmed across two snapshots with an `ArrayDeque(3)` to suppress scroll bounce-backs.
- **Math Challenge & Cooldown Engine:**
  `MathProblemGenerator` creates `EASY`/`MEDIUM`/`HARD` batches. Passing `>= 60%` calls `repo.grantExtraTime()`, inserting a `ChallengeSessionEntity` and updating `UserPreferencesEntity.lastChallengeCompletedAtMillis`. `getEffectiveLimitMinutes()` sums `rewardMinutesGranted` since `LocalDate.now().atStartOfDay()`, and `isChallengeOnCooldown()` enforces `cooldownMinutes` (default `60`).
- **Background Survival:**
  `AppMonitorService` uses `START_STICKY` + `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, `BootReceiver` restarts it on `BOOT_COMPLETED`, `DailyResetWorker` runs every 24h via `WorkManager`, and `resetDailyLimitsIfNeeded()` also lazily resets limits on any repo read/write and purges logs older than 90 days.

---

## 5. Database Schema & AI Integration

### Room Database (`AppDatabase`, v2, `MIGRATION_1_2`)
- **`blocked_apps`** (`BlockedAppEntity`): `id` (PK), `packageName`, `displayName`, `iconUri`, `dailyLimitMinutes`, `remainingMinutesToday`, `isBlocked` (means **monitored/enabled**), `lastResetDateEpochDay`, `displayMode` (`TIMER`/`REEL_COUNTER`), `dailyReelLimit`.
- **`usage_logs`** (`UsageLogEntity`): `id` (PK), `packageName`, `dateEpochDay`, `startTimeMillis`, `endTimeMillis`, `durationMillis`.
- **`reel_counts`** (`ReelCountEntity`): `id` (PK), `packageName`, `dateEpochDay`, `count`.
- **`challenge_settings`** (`ChallengeSettingsEntity`): `id=0` (PK), `difficulty`, `questionsPerChallenge`, `minutesRewardPerChallenge`, `cooldownMinutes`.
- **`challenge_sessions`** (`ChallengeSessionEntity`): `id` (PK), `startedAtMillis`, `completedAtMillis`, `questionsCount`, `correctAnswers`, `rewardMinutesGranted`, `appPackageName`.
- **`user_preferences`** (`UserPreferencesEntity`): `id=0` (PK), `dailyResetTimeMinutes`, `onboardingCompleted`, `accessibilityAcknowledged`, `batteryOptGranted`, `lastChallengeCompletedAtMillis`.
- **`Converters`**: `LocalDate <-> epochDay (Long)`, `LocalTime <-> minutesOfDay (Int)`.

### AI Usage Coach & Firebase Integration
1. **Analytics (`BrainDetoxRepository.getWeeklyCoachSummary`):** Pure Kotlin aggregation over `[today - 6, today]` computing per-app minutes, daily totals, `daysWithData`, and time-of-day buckets (using interval midpoints). Excludes Instagram Reels; sets `totalLimitBreaches` / `limitBreachCount` to `null` (unavailable).
2. **Empty/Partial Guard (`AiUsageCoachViewModel`):** If `daysWithData <= 0`, transitions to `NoUsageData` without calling Gemini; `1..6` days proceeds normally.
3. **Firebase AI Logic (`FirebaseAiUsageCoachClient`):** Uses `gemini-3.5-flash-lite` with `responseMimeType = "application/json"`, `responseSchema = COACH_REPORT_SCHEMA`, and `systemInstruction`. `UsageCoachPromptBuilder` serializes `WeeklyCoachSummary` inside `<usage_summary_data>` with `<`/`>` escaped as `\u003C`/`\u003E`.
4. **Parsing & Validation:** `UsageCoachReportParser` strictly decodes via `kotlinx.serialization` (no defaults, `isLenient = false`). `UsageCoachReportValidator` enforces non-blank bounded insight (`<= 500` chars) and reasons (`<= 300` chars), exact `packageName` + `displayName` match, no duplicates, and `5..120` min limits.
5. **Approval & Transaction:** `AiUsageCoachViewModel.approveRecommendation()` re-reads the app and calls `applySuggestedDailyLimit()` inside `db.withTransaction { ... }`, verifying `isBlocked`, `dailyLimitMinutes == expectedCurrentLimitMinutes`, and recomputing `remainingMinutesToday`.
6. **App Check:** `src/debug/AppCheckInitializer` installs `DebugAppCheckProviderFactory`; `src/release/AppCheckInitializer` is a no-op (Play Integrity pending pre-production).

---

## 6. Security, Privacy & Edge-Case Handling

- **Privacy:** Only aggregated 7-day totals are sent to Gemini—no raw `UsageLogEntity` rows, exact timestamps, device IDs, or personal info. Zero logging in `ai/`, `ui/coach/`, or `AiUsageCoachViewModel`.
- **Untrusted AI Output:** Prompt instructions are advisory; Kotlin-side parser + validator + `db.withTransaction` are the actual security boundary.
- **Lifecycle & Concurrency:** Permission cards refresh on `Lifecycle.Event.ON_RESUME`. `AiUsageCoachViewModel` guards against concurrent `generateReport()` calls (including while `APPLYING`), prevents double-tap approvals via `PENDING -> APPLYING`, makes transient approval failures retryable (`PENDING`), and rethrows `CancellationException`.

---

## 7. High-Yield Interview Talking Points & Tradeoffs

1. **Event-Driven `AccessibilityService` vs. `UsageStatsManager` Polling:** `UsageStatsManager` suffers OEM throttling/latency; pairing `AccessibilityService` (`@Volatile currentForegroundPackage`) with a 3s `AppMonitorService` loop gives both instant app-switch blocking and reliable mid-session enforcement.
2. **Single Usage Recorder (Fixing Double-Counting):** Recording usage in *both* `BlockAccessibilityService` and `AppMonitorService` caused ~2x inflated totals. Designating `AppMonitorService` as the sole recorder (with `0L` first-tick attribution in `UsageTracker`) eliminated overlap while preserving instant blocking.
3. **Self-Package Tracking vs. Ignoring Own Package:** Ignoring `com.example.braindetox` in `BlockAccessibilityService` caused `currentForegroundPackage` to stay stuck on YouTube during `MathChallengeActivity`, triggering 3s re-blocking loops. Updating `currentForegroundPackage` to own-package and skipping `shouldBlock()` solved it cleanly.
4. **Source-Set Isolation for Debug Tooling:** Putting `DebugAppCheckProviderFactory` and `DebugGeminiConnectivitySection` in `src/debug/` (with no-op stubs in `src/release/`) avoids reflection and guarantees zero debug code in release APKs.
5. **Transactional Optimistic Concurrency on AI Limit Approval:** `applySuggestedDailyLimit()` wraps re-read, `expectedCurrentLimitMinutes` check, `remainingMinutesToday` recomputation, and `blockedAppDao.update()` in `db.withTransaction` so background 3s ticks or external Settings edits cannot be silently overwritten.
