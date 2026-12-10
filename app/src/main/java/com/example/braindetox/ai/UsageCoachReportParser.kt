package com.example.braindetox.ai

import com.example.braindetox.domain.model.AppLimitRecommendation
import com.example.braindetox.domain.model.UsageCoachReport
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class CoachReportParseException(
    message: String,
    cause: Throwable? = null
) : IllegalArgumentException(message, cause)

/**
 * Strictly parses Gemini's JSON response into [UsageCoachReport] using kotlinx.serialization.
 * Rejects empty responses, malformed JSON, missing required fields, and unexpected types.
 */
internal object UsageCoachReportParser {

    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }

    fun parse(rawResponse: String?): UsageCoachReport {
        val text = rawResponse?.trim().orEmpty()
        if (text.isEmpty()) {
            throw CoachReportParseException("AI response was empty.")
        }

        val dto = try {
            json.decodeFromString<RawCoachReportDto>(text)
        } catch (e: SerializationException) {
            throw CoachReportParseException("AI response did not match expected JSON structure.", e)
        } catch (e: IllegalArgumentException) {
            throw CoachReportParseException("AI response contained invalid JSON.", e)
        }

        return UsageCoachReport(
            overallInsight = dto.overallInsight,
            recommendations = dto.recommendations.map { rec ->
                AppLimitRecommendation(
                    packageName = rec.packageName,
                    appName = rec.appName,
                    suggestedDailyLimitMinutes = rec.suggestedDailyLimitMinutes,
                    reason = rec.reason
                )
            }
        )
    }

    @Serializable
    private data class RawCoachReportDto(
        val overallInsight: String,
        val recommendations: List<RawRecommendationDto>
    )

    @Serializable
    private data class RawRecommendationDto(
        val packageName: String,
        val appName: String,
        val suggestedDailyLimitMinutes: Int,
        val reason: String
    )
}
