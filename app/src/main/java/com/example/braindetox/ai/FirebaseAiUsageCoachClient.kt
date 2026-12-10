package com.example.braindetox.ai

import com.example.braindetox.domain.model.UsageCoachReport
import com.example.braindetox.domain.model.WeeklyCoachSummary
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Production [AiUsageCoachClient] backed by Firebase AI Logic (Gemini).
 *
 * Uses structured JSON output (`responseMimeType = "application/json"` + `responseSchema`),
 * strict kotlinx.serialization parsing, and Kotlin-side business validation.
 */
class FirebaseAiUsageCoachClient : AiUsageCoachClient {

    private val ai by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private val connectivityModel by lazy {
        ai.generativeModel(MODEL_NAME)
    }

    private val coachModel by lazy {
        ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = COACH_REPORT_SCHEMA
            },
            systemInstruction = content {
                text(UsageCoachPromptBuilder.SYSTEM_INSTRUCTION)
            }
        )
    }

    override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
        withContext(Dispatchers.IO) {
            val prompt = UsageCoachPromptBuilder.buildUserPrompt(summary)
            val response = coachModel.generateContent(prompt)
            val parsed = UsageCoachReportParser.parse(response.text)
            UsageCoachReportValidator.validate(parsed, summary)
        }

    /**
     * Minimal connectivity smoke-test that does not send any user usage data.
     */
    suspend fun checkConnectivity(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val response = connectivityModel.generateContent("Reply with OK.")
            response.text?.trim().orEmpty()
        }
    }

    companion object {
        private const val MODEL_NAME = "gemini-3.5-flash-lite"

        private val RECOMMENDATION_SCHEMA = Schema.obj(
            properties = mapOf(
                "packageName" to Schema.string(description = "Exact package name from supplied appUsages"),
                "appName" to Schema.string(description = "Exact displayName matching the supplied app"),
                "suggestedDailyLimitMinutes" to Schema.integer(
                    description = "Suggested daily limit in minutes (5..120)",
                    minimum = UsageCoachReportValidator.MIN_SUGGESTED_LIMIT_MINUTES.toDouble(),
                    maximum = UsageCoachReportValidator.MAX_SUGGESTED_LIMIT_MINUTES.toDouble()
                ),
                "reason" to Schema.string(description = "Concise explanation grounded in supplied statistics")
            ),
            description = "Single app daily-limit adjustment recommendation"
        )

        private val COACH_REPORT_SCHEMA = Schema.obj(
            properties = mapOf(
                "overallInsight" to Schema.string(description = "Concise summary of 7-day usage patterns"),
                "recommendations" to Schema.array(
                    items = RECOMMENDATION_SCHEMA,
                    description = "Zero or more justified app limit recommendations"
                )
            ),
            description = "Structured digital wellbeing coaching report"
        )
    }
}
