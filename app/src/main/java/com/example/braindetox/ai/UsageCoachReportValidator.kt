package com.example.braindetox.ai

import com.example.braindetox.domain.model.AppLimitRecommendation
import com.example.braindetox.domain.model.UsageCoachReport
import com.example.braindetox.domain.model.WeeklyCoachSummary

class CoachReportValidationException(message: String) : IllegalArgumentException(message)

/**
 * Enforces strict Kotlin-side business rules on parsed [UsageCoachReport] instances
 * before they can reach callers or UI.
 */
internal object UsageCoachReportValidator {

    const val MIN_SUGGESTED_LIMIT_MINUTES = 5
    const val MAX_SUGGESTED_LIMIT_MINUTES = 120
    const val MAX_INSIGHT_LENGTH = 500
    const val MAX_REASON_LENGTH = 300

    fun validate(report: UsageCoachReport, summary: WeeklyCoachSummary): UsageCoachReport {
        val normalizedInsight = report.overallInsight.trim()
        if (normalizedInsight.isEmpty()) {
            throw CoachReportValidationException("Overall insight must not be blank.")
        }
        if (normalizedInsight.length > MAX_INSIGHT_LENGTH) {
            throw CoachReportValidationException(
                "Overall insight exceeds maximum length of $MAX_INSIGHT_LENGTH characters."
            )
        }

        val suppliedAppsByPackage = mutableMapOf<String, com.example.braindetox.domain.model.AppWeeklyUsage>()
        for (app in summary.appUsages) {
            if (suppliedAppsByPackage.put(app.packageName, app) != null) {
                throw CoachReportValidationException(
                    "Duplicate package in supplied summary: ${app.packageName}"
                )
            }
        }
        if (report.recommendations.size > suppliedAppsByPackage.size) {
            throw CoachReportValidationException(
                "Recommendation count (${report.recommendations.size}) exceeds supplied apps (${suppliedAppsByPackage.size})."
            )
        }
        val seenPackages = mutableSetOf<String>()

        val validatedRecommendations = report.recommendations.map { rec ->
            val suppliedApp = suppliedAppsByPackage[rec.packageName]
                ?: throw CoachReportValidationException(
                    "Recommendation references unknown package: ${rec.packageName}"
                )

            if (!seenPackages.add(rec.packageName)) {
                throw CoachReportValidationException(
                    "Duplicate recommendation for package: ${rec.packageName}"
                )
            }

            if (rec.appName != suppliedApp.displayName) {
                throw CoachReportValidationException(
                    "Mismatched appName for ${rec.packageName}"
                )
            }

            if (rec.suggestedDailyLimitMinutes !in MIN_SUGGESTED_LIMIT_MINUTES..MAX_SUGGESTED_LIMIT_MINUTES) {
                throw CoachReportValidationException(
                    "Suggested daily limit ${rec.suggestedDailyLimitMinutes} out of bounds ($MIN_SUGGESTED_LIMIT_MINUTES..$MAX_SUGGESTED_LIMIT_MINUTES)."
                )
            }

            val normalizedReason = rec.reason.trim()
            if (normalizedReason.isEmpty()) {
                throw CoachReportValidationException(
                    "Recommendation reason must not be blank for ${rec.packageName}"
                )
            }
            if (normalizedReason.length > MAX_REASON_LENGTH) {
                throw CoachReportValidationException(
                    "Recommendation reason exceeds maximum length of $MAX_REASON_LENGTH characters."
                )
            }

            AppLimitRecommendation(
                packageName = rec.packageName,
                appName = rec.appName,
                suggestedDailyLimitMinutes = rec.suggestedDailyLimitMinutes,
                reason = normalizedReason
            )
        }

        return UsageCoachReport(
            overallInsight = normalizedInsight,
            recommendations = validatedRecommendations
        )
    }
}
