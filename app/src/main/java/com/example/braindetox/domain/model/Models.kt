package com.example.braindetox.domain.model

import java.time.LocalDate
import java.time.LocalTime

enum class Difficulty {
    EASY, MEDIUM, HARD
}

enum class DisplayMode {
    TIMER, REEL_COUNTER
}

enum class BlockReason {
    TIME_LIMIT, REEL_LIMIT
}

data class BlockStatus(
    val shouldBlock: Boolean,
    val reason: BlockReason? = null
)

data class BlockedApp(
    val id: Long = 0,
    val packageName: String,
    val displayName: String,
    val iconUri: String? = null,
    val dailyLimitMinutes: Int,
    val remainingMinutesToday: Int,
    val isBlocked: Boolean,
    val lastResetDate: LocalDate,
    val displayMode: DisplayMode = DisplayMode.TIMER,
    val dailyReelLimit: Int? = null
) {
    val usedMinutesToday: Int get() = (dailyLimitMinutes - remainingMinutesToday).coerceAtLeast(0)
    val isOverLimit: Boolean get() = remainingMinutesToday <= 0
}

data class UsageLog(
    val id: Long = 0,
    val packageName: String,
    val date: LocalDate,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationMillis: Long
)

data class ChallengeSettings(
    val id: Int = 0,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val questionsPerChallenge: Int = 5,
    val minutesRewardPerChallenge: Int = 15,
    val cooldownMinutes: Int = 60
)

data class ChallengeSession(
    val id: Long = 0,
    val startedAtMillis: Long,
    val completedAtMillis: Long? = null,
    val questionsCount: Int,
    val correctAnswers: Int,
    val rewardMinutesGranted: Int,
    val appPackageName: String?
)

data class UserPreferences(
    val id: Int = 0,
    val dailyResetTime: LocalTime = LocalTime.MIDNIGHT,
    val onboardingCompleted: Boolean = false,
    val accessibilityAcknowledged: Boolean = false,
    val batteryOptGranted: Boolean = false,
    val lastChallengeCompletedAtMillis: Long = 0L
)

data class PresetSocialApp(
    val packageName: String,
    val displayName: String
)

data class DailyUsageSummary(
    val date: LocalDate,
    val totalMinutesUsed: Int
)

data class AppUsageSummary(
    val app: BlockedApp,
    val todayMinutesUsed: Int,
    val weekMinutesUsed: Int
)
