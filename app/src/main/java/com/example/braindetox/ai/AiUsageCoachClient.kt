package com.example.braindetox.ai

import com.example.braindetox.domain.model.UsageCoachReport
import com.example.braindetox.domain.model.WeeklyCoachSummary

/**
 * Abstraction for generating an AI usage coaching report from aggregated weekly statistics.
 * Implementations must not depend on Room, Compose UI, or mutate application settings.
 */
interface AiUsageCoachClient {
    suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport
}
