package com.example.braindetox.ai

import com.example.braindetox.domain.model.AppLimitRecommendation
import com.example.braindetox.domain.model.UsageCoachReport
import com.example.braindetox.domain.model.WeeklyCoachSummary

/**
 * Deterministic, offline fake implementation of [AiUsageCoachClient] for unit tests and previews.
 * Must never be wired as the production implementation.
 */
class FakeAiUsageCoachClient : AiUsageCoachClient {

    override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
        val recommendations = summary.appUsages.map { app ->
            val breaches = app.limitBreachCount ?: 0
            val suggestedLimit = if (breaches > 0) {
                (app.currentDailyLimitMinutes - 5).coerceAtLeast(10)
            } else {
                app.currentDailyLimitMinutes
            }
            val reason = if (breaches > 0) {
                "${app.displayName} exceeded its daily limit $breaches time(s) this week."
            } else {
                "${app.displayName} stayed within its daily limit."
            }
            AppLimitRecommendation(
                packageName = app.packageName,
                appName = app.displayName,
                suggestedDailyLimitMinutes = suggestedLimit,
                reason = reason
            )
        }

        val breachesText = summary.totalLimitBreaches?.toString() ?: "unavailable"
        val insight = "Tracked ${summary.daysWithData}/${summary.totalDaysInWindow} days " +
            "with $breachesText limit breach(es)."

        return UsageCoachReport(
            overallInsight = insight,
            recommendations = recommendations
        )
    }
}
