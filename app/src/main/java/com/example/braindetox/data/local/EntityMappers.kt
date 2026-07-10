package com.example.braindetox.data.local

import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.ChallengeSession
import com.example.braindetox.domain.model.ChallengeSettings
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.domain.model.UsageLog
import com.example.braindetox.domain.model.UserPreferences
import java.time.LocalDate
import java.time.LocalTime

fun BlockedAppEntity.toDomain() = BlockedApp(
    id = id,
    packageName = packageName,
    displayName = displayName,
    iconUri = iconUri,
    dailyLimitMinutes = dailyLimitMinutes,
    remainingMinutesToday = remainingMinutesToday,
    isBlocked = isBlocked,
    lastResetDate = LocalDate.ofEpochDay(lastResetDateEpochDay),
    displayMode = com.example.braindetox.domain.model.DisplayMode.valueOf(displayMode),
    dailyReelLimit = dailyReelLimit
)

fun BlockedApp.toEntity() = BlockedAppEntity(
    id = id,
    packageName = packageName,
    displayName = displayName,
    iconUri = iconUri,
    dailyLimitMinutes = dailyLimitMinutes,
    remainingMinutesToday = remainingMinutesToday,
    isBlocked = isBlocked,
    lastResetDateEpochDay = lastResetDate.toEpochDay(),
    displayMode = displayMode.name,
    dailyReelLimit = dailyReelLimit
)

fun UsageLogEntity.toDomain() = UsageLog(
    id = id,
    packageName = packageName,
    date = LocalDate.ofEpochDay(dateEpochDay),
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    durationMillis = durationMillis
)

fun UsageLog.toEntity() = UsageLogEntity(
    id = id,
    packageName = packageName,
    dateEpochDay = date.toEpochDay(),
    startTimeMillis = startTimeMillis,
    endTimeMillis = endTimeMillis,
    durationMillis = durationMillis
)

fun ChallengeSettingsEntity.toDomain() = ChallengeSettings(
    id = id,
    difficulty = Difficulty.valueOf(difficulty),
    questionsPerChallenge = questionsPerChallenge,
    minutesRewardPerChallenge = minutesRewardPerChallenge,
    cooldownMinutes = cooldownMinutes
)

fun ChallengeSettings.toEntity() = ChallengeSettingsEntity(
    id = id,
    difficulty = difficulty.name,
    questionsPerChallenge = questionsPerChallenge,
    minutesRewardPerChallenge = minutesRewardPerChallenge,
    cooldownMinutes = cooldownMinutes
)

fun ChallengeSessionEntity.toDomain() = ChallengeSession(
    id = id,
    startedAtMillis = startedAtMillis,
    completedAtMillis = completedAtMillis,
    questionsCount = questionsCount,
    correctAnswers = correctAnswers,
    rewardMinutesGranted = rewardMinutesGranted,
    appPackageName = appPackageName
)

fun ChallengeSession.toEntity() = ChallengeSessionEntity(
    id = id,
    startedAtMillis = startedAtMillis,
    completedAtMillis = completedAtMillis,
    questionsCount = questionsCount,
    correctAnswers = correctAnswers,
    rewardMinutesGranted = rewardMinutesGranted,
    appPackageName = appPackageName
)

fun UserPreferencesEntity.toDomain() = UserPreferences(
    id = id,
    dailyResetTime = LocalTime.ofSecondOfDay(dailyResetTimeMinutes.toLong() * 60),
    onboardingCompleted = onboardingCompleted,
    accessibilityAcknowledged = accessibilityAcknowledged,
    batteryOptGranted = batteryOptGranted,
    lastChallengeCompletedAtMillis = lastChallengeCompletedAtMillis
)

fun UserPreferences.toEntity() = UserPreferencesEntity(
    id = id,
    dailyResetTimeMinutes = dailyResetTime.hour * 60 + dailyResetTime.minute,
    onboardingCompleted = onboardingCompleted,
    accessibilityAcknowledged = accessibilityAcknowledged,
    batteryOptGranted = batteryOptGranted,
    lastChallengeCompletedAtMillis = lastChallengeCompletedAtMillis
)
