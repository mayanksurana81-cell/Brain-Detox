# 🧠 Brain Detox

A native Android productivity application that helps users reduce excessive social media usage by enforcing daily screen-time limits through real-time monitoring and math-based challenges.

> Built using Kotlin, Jetpack Compose (Material 3 Dark Theme), Room, WorkManager, Accessibility Services, Foreground Services, and Firebase AI Logic (`gemini-3.5-flash-lite`).

---

# Features

## Core Functionality

* Real-time app usage monitoring (Accessibility-driven foreground detection + 3-second `AppMonitorService` loop)
* Instagram Reel counting & daily Reel limits (`ReelDetector` two-phase debounced Accessibility node-tree inspection)
* Daily usage limits for selected applications
* Automatic app blocking after daily limit is exceeded (instant on app switch + mid-session enforcement)
* Math challenge to temporarily unlock blocked applications with cooldowns
* **AI Usage Coach (Version 1)** powered by Firebase AI Logic (`gemini-3.5-flash-lite`) with explicit limit approval
* Daily streak tracking & 7-day vertical bar chart statistics
* Unified Material 3 Dark Theme across all 8 screens (5 Onboarding + 3 Main)
* Lifecycle-aware permission management (`Usage Access`, `Accessibility Service`, `Battery Optimization`, `Display over other apps`)

---

# Current Screens

### 1. Home Dashboard (Daily Usage Limits & Protection Status)
Shows active protection status, daily streak, challenges completed, remaining time, AI Usage Coach entry, and real-time per-app daily usage progress bars.

<img src="docs/screenshots/dashboard.jpg" width="280" alt="Dashboard Screen" />

### 2. Weekly Statistics (7-Day Vertical Bar Chart & Per-App Breakdown)
Displays the 7-day vertical usage bar chart, per-app weekly totals, streak, and achievements.

<img src="docs/screenshots/statistics.jpg" width="280" alt="Statistics Screen" />

### 3. Settings — Permissions & Monitored Apps
Lifecycle-aware permission cards (`Usage Access`, `Accessibility Service`, `Display Over Other Apps`, `Battery Optimization`) and per-app daily limit pill chips + Instagram `Timer Only` / `Timer + Reels` enforcement mode.

<p float="left">
  <img src="docs/screenshots/settings_permissions.jpg" width="280" alt="Settings Permissions" />
  <img src="docs/screenshots/settings_apps.jpg" width="280" alt="Settings Blocked Apps" />
</p>

### 4. AI Usage Coach (On-Demand 7-Day Insights)
User-triggered 7-day analysis powered by Firebase AI Logic (`gemini-3.5-flash-lite`) with explicit limit approval.

<img src="docs/screenshots/ai_usage_coach.jpg" width="280" alt="AI Usage Coach Screen" />

* Block Screen & Math Challenge (interception and unlock flow)
* Onboarding Flow (5 steps: Welcome, Permissions, App Selection Grid, Daily Limits, Math Challenges)

---

# Tech Stack

* Kotlin `2.0.21` & Coroutines / `StateFlow`
* Jetpack Compose & Material 3 (Unified Dark Theme)
* MVVM Architecture with Manual Dependency Injection
* Room Database (`v2` with `MIGRATION_1_2` & transactional updates)
* WorkManager (`DailyResetWorker`)
* AccessibilityService (`BlockAccessibilityService` + `ReelDetector`)
* Foreground Service (`AppMonitorService` + `OverlayManager`)
* Firebase AI Logic (`firebase-ai`, `gemini-3.5-flash-lite`) & App Check
* `kotlinx.serialization` for strict structured JSON parsing

---

# Architecture

```
Presentation
│
├── Compose UI
├── ViewModels
│
Domain
│
├── Models
├── Challenge Generator
│
Data
│
├── Repository
├── Room Database
│
Core Services
│
├── Usage Tracker
├── App Monitor Service
├── Accessibility Service
├── Daily Reset Worker
└── Boot Receiver
```

---

# How It Works

1. User selects apps to monitor.
2. Daily usage limits are assigned.
3. A foreground monitoring service records application usage.
4. The Accessibility Service detects application switches in real time.
5. When the configured limit is exceeded:

   * the target application is blocked,
   * a blocking screen is displayed,
   * the user must solve a math challenge to regain temporary access.
6. Usage statistics and streaks are updated continuously.

---

# Major Milestone (v0.1)

This version implements the complete monitoring pipeline.

### Highlights

* Rebuilt foreground usage tracking for improved reliability.
* Rebuilt foreground usage tracking using `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED`) paired with a 3-second `AppMonitorService` polling loop for improved reliability.
* Real-time event-driven blocking through AccessibilityService.
* Accurate millisecond-based usage calculations.
* Automatic service restart after device reboot.
* Confirmation dialog before changing app limits.
* Improved foreground service implementation.
* Extensive runtime logging for debugging.

---

# Permissions Required

* Usage Access (`PACKAGE_USAGE_STATS`)
* Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`)
* Battery Optimization Exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)
* Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)
* Foreground Service (`FOREGROUND_SERVICE_SPECIAL_USE`)
* Boot Completed (`RECEIVE_BOOT_COMPLETED`)
* Notifications (`POST_NOTIFICATIONS`, Android 13+)
* Internet (`INTERNET`, for Firebase AI Logic)

---

# Project Structure

```text
app/src/
 ├── debug/   (Debug App Check + Debug Gemini connectivity diagnostic)
 ├── release/ (Release App Check stub)
 ├── test/    (Unit tests for weekly analytics, AI parsing/validation, ViewModel)
 └── main/java/com/example/braindetox/
      ├── ai/         (AiUsageCoachClient, FirebaseAiUsageCoachClient, PromptBuilder, Parser, Validator)
      ├── block/      (BlockActivity)
      ├── challenge/  (MathChallengeActivity)
      ├── core/       (PermissionHelper, UsageTracker)
      ├── data/       (AppDatabase, Entities, Daos, Converters, BrainDetoxRepository)
      ├── domain/     (MathProblemGenerator, SocialMediaApps, domain models)
      ├── receiver/   (BootReceiver)
      ├── service/    (AppMonitorService, BlockAccessibilityService, OverlayManager, ReelDetector)
      ├── ui/         (coach, components, dashboard, navigation, onboarding, settings, statistics, theme, viewmodel)
      ├── worker/     (DailyResetWorker)
      ├── BrainDetoxApplication.kt
      └── MainActivity.kt
```

> For a deep-dive technical reference, see [BRAIN_DETOX_CONTEXT.md](BRAIN_DETOX_CONTEXT.md).

---

# Upcoming Features

* App categories
* Multiple challenge types
* Focus sessions
* Daily goals
* Dark mode improvements
* Better analytics
* Backup & restore
* Notifications and reminders
* Cloud synchronization

---

# Status

Current Version: **v0.2.0**

Development Status:

* ✅ Core MVVM architecture & Room v2 persistence
* ✅ Real-time monitoring (`AppMonitorService` + `BlockAccessibilityService`)
* ✅ Automatic blocking & Math Challenge unlock engine
* ✅ Unified Material 3 Dark Theme across all 8 screens
* ✅ 4-permission onboarding flow with lifecycle-aware `ON_RESUME` refresh
* ✅ AI Usage Coach (Version 1) with structured JSON output, validation, and transactional approval
* ✅ JVM unit tests (`WeeklyCoachSummaryTest`, `UsageCoachParsingAndValidationTest`, `AiUsageCoachViewModelTest`)
* 🚧 Physical-device end-to-end verification & Play Integrity App Check for production release

---

# AI Usage Coach (Version 1)

An on-demand digital wellbeing coach powered by Firebase AI Logic (`gemini-3.5-flash-lite`) that analyzes your latest 7-day aggregated usage summary and suggests optional daily app-limit adjustments.

## Purpose & User Workflow

1. Open **AI Usage Coach** from the Dashboard (`AiCoachEntryCard`).
2. Tap **Generate Weekly Report** (no automatic background or launch-time Gemini requests are made).
3. Review the overall insight and any suggested daily limit adjustments alongside your current local limits.
4. Explicitly tap **Approve Limit** on any recommendation you want to apply.

## Architecture & Component Responsibilities

* `ai/AiUsageCoachClient.kt`: Interface decoupling the ViewModel from Firebase/Gemini.
* `ai/FakeAiUsageCoachClient.kt`: Deterministic offline fake for unit tests and previews.
* `ai/FirebaseAiUsageCoachClient.kt`: Production client using Firebase AI Logic (`generateContent()` with `responseMimeType = "application/json"` and `responseSchema`).
* `ai/UsageCoachPromptBuilder.kt`: Builds constrained `systemInstruction` and `<usage_summary_data>`-delimited JSON payloads with `<` / `>` escaped as `\u003C` / `\u003E`.
* `ai/UsageCoachReportParser.kt`: Strict `kotlinx.serialization` JSON parser (`CoachReportParseException` on malformed/missing/typed-mismatched output).
* `ai/UsageCoachReportValidator.kt`: Enforces Kotlin-side business rules (non-blank bounded insight/reasons, exact `packageName` and `displayName` match against supplied apps, no duplicate packages, limits within `5..120` minutes).
* `data/repository/BrainDetoxRepository.kt`: Implements `UsageCoachDataSource` (`getWeeklyCoachSummary()` and transactional `applySuggestedDailyLimit()`).
* `ui/viewmodel/AiUsageCoachViewModel.kt`: Manages `AiCoachUiState` (`Idle`, `Loading`, `NoUsageData`, `Success`, `Error`), prevents concurrent generation/approval races, and handles retryable transient errors.
* `ui/coach/AiUsageCoachScreen.kt`: Material 3 screen for report generation and explicit recommendation approval.

## Weekly Usage Analytics

* Calculated in Kotlin by `BrainDetoxRepository.getWeeklyCoachSummary()` over the inclusive 7-day window `[today - 6, today]`.
* Aggregates per-app total minutes, daily total minutes, time-of-day buckets (Morning `06:00–11:59`, Afternoon `12:00–17:59`, Evening `18:00–21:59`, Night `22:00–05:59` using interval midpoints), and `daysWithData`.
* Historical limit breaches (`totalLimitBreaches`, `limitBreachCount`) are represented as `null` (unavailable) because historical daily limits are not persisted.
* Instagram Reels statistics are excluded from AI Usage Coach Version 1.
* If `daysWithData == 0`, `AiUsageCoachViewModel` transitions to `NoUsageData` without calling Gemini.

## Privacy Safeguards

* Only aggregated 7-day statistics are sent to Gemini—no raw `UsageLogEntity` rows, exact timestamps, device IDs, or personal identifiers.
* No prompts, usage data, tokens, or raw Gemini responses are logged.

## Recommendation Approval & Transaction Safeguards

* Gemini cannot access Room, DAOs, or settings.
* `currentDailyLimitMinutes` is always sourced from local repository data.
* `BrainDetoxRepository.applySuggestedDailyLimit()` runs inside `db.withTransaction { ... }`, re-verifying that the app is still monitored (`isBlocked == true`), that `dailyLimitMinutes` has not changed since report generation, and recomputing `remainingMinutesToday` before updating Room.

## Running Unit Tests

```bash
./gradlew.bat testDebugUnitTest --no-daemon
```

## Current Limitations & Pending Verification

* **Pending physical-device verification:** End-to-end live Gemini report generation, App Check debug token exchange, and Room persistence on a physical device have not yet been executed.
* **Pre-production cleanup:** Remove the temporary `DebugGeminiConnectivitySection` diagnostic and configure Play Integrity App Check in `app/src/release/` before shipping a production release.

---

# License

This project is intended for learning and portfolio purposes.
