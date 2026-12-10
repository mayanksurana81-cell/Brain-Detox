# 🧠 Brain Detox

A native Android productivity application that helps users reduce excessive social media usage by enforcing daily screen-time limits through real-time monitoring and math-based challenges.

> Built using Kotlin, Jetpack Compose, Room, WorkManager, Accessibility Services and UsageStats APIs.

---

# Features

## Core Functionality

* Real-time app usage monitoring
* Daily usage limits for selected applications
* Automatic app blocking after daily limit is exceeded
* Math challenge to temporarily unlock blocked applications
* Daily streak tracking
* Weekly usage statistics
* Usage dashboard
* Settings screen for monitored apps
* Material 3 UI built with Jetpack Compose

---

# Current Screens

* Dashboard
* Statistics
* Settings
* Block Screen
* Math Challenge
* Onboarding Flow

---

# Tech Stack

* Kotlin
* Jetpack Compose
* Material 3
* MVVM Architecture
* Room Database
* WorkManager
* UsageStatsManager
* AccessibilityService
* Foreground Service
* Coroutines
* StateFlow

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
* Optimized usage detection using recent UsageStats queries.
* Real-time event-driven blocking through AccessibilityService.
* Accurate millisecond-based usage calculations.
* Automatic service restart after device reboot.
* Confirmation dialog before changing app limits.
* Improved foreground service implementation.
* Extensive runtime logging for debugging.

---

# Permissions Required

* Usage Access
* Accessibility Service
* Foreground Service
* Boot Completed
* Overlay (optional)

---

# Project Structure

```
app/
 ├── block/
 ├── challenge/
 ├── core/
 ├── data/
 ├── domain/
 ├── receiver/
 ├── service/
 ├── ui/
 ├── worker/
 ├── BrainDetoxApplication.kt
 └── MainActivity.kt
```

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

Current Version: **v0.1.0**

Development Status:

* ✅ Core architecture complete
* ✅ Real-time monitoring implemented
* ✅ Usage tracking functional
* ✅ Automatic blocking functional
* ✅ Math challenge workflow implemented
* ✅ Statistics dashboard
* 🚧 UI polish
* 🚧 Additional challenge types
* 🚧 Cloud sync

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
