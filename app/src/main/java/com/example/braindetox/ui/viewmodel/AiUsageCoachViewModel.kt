package com.example.braindetox.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.braindetox.ai.AiUsageCoachClient
import com.example.braindetox.ai.CoachReportParseException
import com.example.braindetox.ai.CoachReportValidationException
import com.example.braindetox.data.repository.ApplyLimitResult
import com.example.braindetox.data.repository.UsageCoachDataSource
import com.example.braindetox.domain.model.AppLimitRecommendation
import com.example.braindetox.domain.model.UsageCoachReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class RecommendationApprovalStatus {
    PENDING,
    APPLYING,
    APPLIED,
    REJECTED
}

data class RecommendationItemUiState(
    val recommendation: AppLimitRecommendation,
    val currentDailyLimitMinutes: Int,
    val status: RecommendationApprovalStatus = RecommendationApprovalStatus.PENDING,
    val statusMessage: String? = null
)

sealed interface AiCoachUiState {
    data object Idle : AiCoachUiState
    data object Loading : AiCoachUiState
    data class NoUsageData(val message: String) : AiCoachUiState
    data class Success(
        val report: UsageCoachReport,
        val generatedDate: LocalDate,
        val recommendations: List<RecommendationItemUiState>
    ) : AiCoachUiState
    data class Error(val message: String) : AiCoachUiState
}

class AiUsageCoachViewModel(
    private val dataSource: UsageCoachDataSource,
    private val coachClient: AiUsageCoachClient,
    private val todayProvider: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {

    private val _uiState = MutableStateFlow<AiCoachUiState>(AiCoachUiState.Idle)
    val uiState: StateFlow<AiCoachUiState> = _uiState.asStateFlow()

    fun generateReport() {
        val currentState = _uiState.value
        if (currentState is AiCoachUiState.Loading) return
        if (currentState is AiCoachUiState.Success &&
            currentState.recommendations.any { it.status == RecommendationApprovalStatus.APPLYING }
        ) {
            return
        }
        _uiState.value = AiCoachUiState.Loading

        viewModelScope.launch {
            try {
                val summary = dataSource.getWeeklyCoachSummary()
                if (summary.daysWithData <= 0) {
                    _uiState.value = AiCoachUiState.NoUsageData(
                        "No usage data available yet. Use monitored apps to start building your weekly report."
                    )
                    return@launch
                }
                val report = coachClient.generateCoachReport(summary)
                val limitsByPackage = summary.appUsages.associate {
                    it.packageName to it.currentDailyLimitMinutes
                }
                val items = report.recommendations.map { rec ->
                    val currentLimit = limitsByPackage[rec.packageName]
                        ?: throw CoachReportValidationException("Unknown app in recommendation.")
                    RecommendationItemUiState(
                        recommendation = rec,
                        currentDailyLimitMinutes = currentLimit
                    )
                }
                _uiState.value = AiCoachUiState.Success(
                    report = report,
                    generatedDate = todayProvider(),
                    recommendations = items
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: CoachReportParseException) {
                _uiState.value = AiCoachUiState.Error(
                    "Unable to interpret the AI coaching report. Please try again."
                )
            } catch (e: CoachReportValidationException) {
                _uiState.value = AiCoachUiState.Error(
                    "The generated coaching report did not pass safety checks. Please try again."
                )
            } catch (_: Exception) {
                _uiState.value = AiCoachUiState.Error(
                    "Unable to generate your weekly coaching report right now. Please check your connection and try again."
                )
            }
        }
    }

    fun retry() {
        generateReport()
    }

    fun approveRecommendation(packageName: String) {
        val currentState = _uiState.value as? AiCoachUiState.Success ?: return
        val targetItem = currentState.recommendations.firstOrNull {
            it.recommendation.packageName == packageName
        } ?: return

        if (targetItem.status != RecommendationApprovalStatus.PENDING) return

        updateItem(packageName) {
            it.copy(status = RecommendationApprovalStatus.APPLYING, statusMessage = null)
        }

        viewModelScope.launch {
            try {
                val latestApp = dataSource.getBlockedApp(packageName)
                if (latestApp == null || !latestApp.isBlocked) {
                    updateItem(packageName) {
                        it.copy(
                            status = RecommendationApprovalStatus.REJECTED,
                            statusMessage = "${it.recommendation.appName} is no longer monitored."
                        )
                    }
                    return@launch
                }

                when (val result = dataSource.applySuggestedDailyLimit(
                    packageName = packageName,
                    expectedCurrentLimitMinutes = targetItem.currentDailyLimitMinutes,
                    newLimitMinutes = targetItem.recommendation.suggestedDailyLimitMinutes
                )) {
                    is ApplyLimitResult.Success -> {
                        updateItem(packageName) {
                            it.copy(
                                currentDailyLimitMinutes = it.recommendation.suggestedDailyLimitMinutes,
                                status = RecommendationApprovalStatus.APPLIED,
                                statusMessage = "Daily limit updated to ${it.recommendation.suggestedDailyLimitMinutes} min."
                            )
                        }
                    }
                    is ApplyLimitResult.AppNotMonitored -> {
                        updateItem(packageName) {
                            it.copy(
                                status = RecommendationApprovalStatus.REJECTED,
                                statusMessage = "${it.recommendation.appName} is no longer monitored."
                            )
                        }
                    }
                    is ApplyLimitResult.LimitChanged -> {
                        updateItem(packageName) {
                            it.copy(
                                currentDailyLimitMinutes = result.actualCurrentLimitMinutes,
                                status = RecommendationApprovalStatus.REJECTED,
                                statusMessage = "Daily limit changed since report generation (now ${result.actualCurrentLimitMinutes} min). Regenerate report to review."
                            )
                        }
                    }
                    is ApplyLimitResult.InvalidLimit -> {
                        updateItem(packageName) {
                            it.copy(
                                status = RecommendationApprovalStatus.REJECTED,
                                statusMessage = "Suggested limit is outside the allowed range (5–120 min)."
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                updateItem(packageName) {
                    it.copy(
                        status = RecommendationApprovalStatus.PENDING,
                        statusMessage = "Could not update daily limit. Please try again."
                    )
                }
            }
        }
    }

    private fun updateItem(
        packageName: String,
        transform: (RecommendationItemUiState) -> RecommendationItemUiState
    ) {
        _uiState.update { state ->
            if (state !is AiCoachUiState.Success) return@update state
            state.copy(
                recommendations = state.recommendations.map { item ->
                    if (item.recommendation.packageName == packageName) transform(item) else item
                }
            )
        }
    }
}
