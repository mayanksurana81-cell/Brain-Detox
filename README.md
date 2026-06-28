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

# Screenshots

Add screenshots of:

* Dashboard
* Statistics
* Settings
* Block Screen
* Math Challenge

inside `/screenshots`.

---

# License

This project is intended for learning and portfolio purposes.
