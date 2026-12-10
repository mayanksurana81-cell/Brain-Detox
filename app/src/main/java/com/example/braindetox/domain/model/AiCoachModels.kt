package com.example.braindetox.domain.model

/**
 * Aggregated weekly usage summary passed to [com.example.braindetox.ai.AiUsageCoachClient].
 * Contains only aggregated statistics—no raw logs, exact timestamps, or personal identifiers.
 */
data class WeeklyCoachSummary(
    val appUsages: List<AppWeeklyUsage>,
    val dailyTotals: List<DailyUsageSummary>,
    val totalLimitBreaches: Int? = null,
    val timeOfDayPatterns: TimeOfDayUsagePattern,
    val daysWithData: Int,
    val totalDaysInWindow: Int = 7
)

data class AppWeeklyUsage(
    val packageName: String,
    val displayName: String,
    val totalMinutes: Int,
    val currentDailyLimitMinutes: Int,
    val limitBreachCount: Int? = null
)

data class TimeOfDayUsagePattern(
    val morningMinutes: Int,   // 06:00 - 11:59
    val afternoonMinutes: Int, // 12:00 - 17:59
    val eveningMinutes: Int,   // 18:00 - 21:59
    val nightMinutes: Int      // 22:00 - 05:59
)

/**
 * Structured coaching report returned by [com.example.braindetox.ai.AiUsageCoachClient].
 * Current limits and user approval state are managed separately by Kotlin/UI layers.
 */
data class UsageCoachReport(
    val overallInsight: String,
    val recommendations: List<AppLimitRecommendation>
)

data class AppLimitRecommendation(
    val packageName: String,
    val appName: String,
    val suggestedDailyLimitMinutes: Int,
    val reason: String
)
