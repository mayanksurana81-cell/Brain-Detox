package com.example.braindetox.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val displayName: String,
    val iconUri: String?,
    val dailyLimitMinutes: Int,
    val remainingMinutesToday: Int,
    val isBlocked: Boolean,
    val lastResetDateEpochDay: Long,
    val displayMode: String = "TIMER",
    val dailyReelLimit: Int? = null
)

@Entity(tableName = "usage_logs")
data class UsageLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val dateEpochDay: Long,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationMillis: Long
)

@Entity(tableName = "reel_counts")
data class ReelCountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val dateEpochDay: Long,
    val count: Int
)

@Entity(tableName = "challenge_settings")
data class ChallengeSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val difficulty: String,
    val questionsPerChallenge: Int,
    val minutesRewardPerChallenge: Int,
    val cooldownMinutes: Int
)

@Entity(tableName = "challenge_sessions")
data class ChallengeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMillis: Long,
    val completedAtMillis: Long?,
    val questionsCount: Int,
    val correctAnswers: Int,
    val rewardMinutesGranted: Int,
    val appPackageName: String?
)

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: Int = 0,
    val dailyResetTimeMinutes: Int,
    val onboardingCompleted: Boolean,
    val accessibilityAcknowledged: Boolean,
    val batteryOptGranted: Boolean,
    val lastChallengeCompletedAtMillis: Long = 0L
)
