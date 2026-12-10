package com.example.braindetox.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.core.PermissionHelper
import com.example.braindetox.data.repository.BrainDetoxRepository
import com.example.braindetox.domain.model.AppUsageSummary
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.ChallengeSettings
import com.example.braindetox.domain.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

class DashboardViewModel(
    private val repository: BrainDetoxRepository
) : ViewModel() {

    data class UiState(
        val apps: List<AppUsageSummary> = emptyList(),
        val streakDays: Int = 0,
        val challengesToday: Int = 0,
        val totalRemainingMinutes: Int = 0,
        val protectionActive: Boolean = false,
        val isLoading: Boolean = true
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh(context: android.content.Context? = null) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            repository.resetDailyLimitsIfNeeded()
            val apps = repository.getAppUsageSummaries()
            val streak = repository.getStreakDays()
            val challenges = repository.getCompletedChallengesToday()
            val remaining = repository.getTotalRemainingMinutes()
            val protection = context?.let { PermissionHelper.allCriticalPermissionsGranted(it) } ?: false
            _state.update {
                it.copy(
                    apps = apps,
                    streakDays = streak,
                    challengesToday = challenges,
                    totalRemainingMinutes = remaining,
                    protectionActive = protection,
                    isLoading = false
                )
            }
        }
    }
}

class SettingsViewModel(
    private val repository: BrainDetoxRepository
) : ViewModel() {

    data class UiState(
        val blockedApps: List<BlockedApp> = emptyList(),
        val challengeSettings: ChallengeSettings = ChallengeSettings(),
        val preferences: UserPreferences = UserPreferences(),
        val isSaving: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaults()
            repository.observeBlockedApps().collect { apps ->
                _state.update { it.copy(blockedApps = apps) }
            }
        }
        viewModelScope.launch {
            repository.observeChallengeSettings().collect { settings ->
                _state.update { it.copy(challengeSettings = settings) }
            }
        }
        viewModelScope.launch {
            repository.observePreferences().collect { prefs ->
                _state.update { it.copy(preferences = prefs) }
            }
        }
    }

    fun updateAppLimit(app: BlockedApp, limitMinutes: Int) {
        viewModelScope.launch {
            repository.updateBlockedApp(
                app.copy(
                    dailyLimitMinutes = limitMinutes,
                    remainingMinutesToday = limitMinutes
                )
            )
        }
    }

    fun toggleAppBlocked(app: BlockedApp, blocked: Boolean) {
        viewModelScope.launch {
            repository.updateBlockedApp(app.copy(isBlocked = blocked))
        }
    }

    fun updateAppDisplayMode(app: BlockedApp, mode: com.example.braindetox.domain.model.DisplayMode) {
        viewModelScope.launch {
            repository.updateBlockedApp(app.copy(displayMode = mode))
        }
    }

    fun updateAppReelLimit(app: BlockedApp, reelLimit: Int?) {
        viewModelScope.launch {
            repository.updateBlockedApp(app.copy(dailyReelLimit = reelLimit))
        }
    }

    fun removeApp(app: BlockedApp) {
        viewModelScope.launch {
            repository.removeBlockedApp(app.packageName)
        }
    }

    fun addApp(app: BlockedApp) {
        viewModelScope.launch {
            repository.addBlockedApp(app)
        }
    }

    fun updateChallengeSettings(settings: ChallengeSettings) {
        viewModelScope.launch {
            repository.updateChallengeSettings(settings)
        }
    }

    fun updateResetHour(hour: Int, minute: Int) {
        viewModelScope.launch {
            val prefs = repository.getPreferences()
            repository.updatePreferences(
                prefs.copy(dailyResetTime = java.time.LocalTime.of(hour, minute))
            )
        }
    }
}

class StatisticsViewModel(
    private val repository: BrainDetoxRepository
) : ViewModel() {

    data class UiState(
        val weeklyTrend: List<com.example.braindetox.domain.model.DailyUsageSummary> = emptyList(),
        val appSummaries: List<AppUsageSummary> = emptyList(),
        val streakDays: Int = 0,
        val challengesCompleted: Int = 0,
        val timeSavedMinutes: Int = 0
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val trend = repository.getWeeklyUsageTrend()
            val apps = repository.getAppUsageSummaries()
            val streak = repository.getStreakDays()
            val challenges = repository.getCompletedChallengesToday()
            val totalUsed = trend.sumOf { it.totalMinutesUsed }
            val totalLimit = apps.sumOf { it.app.dailyLimitMinutes * 7 }
            val saved = (totalLimit - totalUsed).coerceAtLeast(0)
            _state.update {
                it.copy(
                    weeklyTrend = trend,
                    appSummaries = apps,
                    streakDays = streak,
                    challengesCompleted = challenges,
                    timeSavedMinutes = saved
                )
            }
        }
    }
}

class OnboardingViewModel(
    private val repository: BrainDetoxRepository
) : ViewModel() {

    data class UiState(
        val step: Int = 0,
        val selectedApps: Map<String, String> = emptyMap(),
        val appLimits: Map<String, Int> = emptyMap(),
        val difficulty: com.example.braindetox.domain.model.Difficulty =
            com.example.braindetox.domain.model.Difficulty.MEDIUM,
        val questionsCount: Int = 5,
        val rewardMinutes: Int = 15,
        val isCompleting: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun nextStep() = _state.update { it.copy(step = it.step + 1) }
    fun prevStep() = _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }

    fun toggleApp(packageName: String, displayName: String) {
        _state.update { state ->
            val updated = state.selectedApps.toMutableMap()
            if (updated.containsKey(packageName)) updated.remove(packageName)
            else updated[packageName] = displayName
            state.copy(selectedApps = updated)
        }
    }

    fun setAppLimit(packageName: String, minutes: Int) {
        _state.update { it.copy(appLimits = it.appLimits + (packageName to minutes)) }
    }

    fun setDifficulty(d: com.example.braindetox.domain.model.Difficulty) =
        _state.update { it.copy(difficulty = d) }

    fun setQuestions(count: Int) = _state.update { it.copy(questionsCount = count) }
    fun setReward(minutes: Int) = _state.update { it.copy(rewardMinutes = minutes) }

    fun completeOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isCompleting = true) }
            repository.ensureDefaults()
            val state = _state.value
            val today = LocalDate.now()
            state.selectedApps.forEach { (pkg, name) ->
                val limit = state.appLimits[pkg] ?: 30
                repository.addBlockedApp(
                    BlockedApp(
                        packageName = pkg,
                        displayName = name,
                        dailyLimitMinutes = limit,
                        remainingMinutesToday = limit,
                        isBlocked = true,
                        lastResetDate = today
                    )
                )
            }
            repository.updateChallengeSettings(
                ChallengeSettings(
                    difficulty = state.difficulty,
                    questionsPerChallenge = state.questionsCount,
                    minutesRewardPerChallenge = state.rewardMinutes
                )
            )
            repository.setOnboardingCompleted(true)
            _state.update { it.copy(isCompleting = false) }
            onDone()
        }
    }
}

class ViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val repo = BrainDetoxApplication.instance.repository
        return when {
            modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
                DashboardViewModel(repo) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(repo) as T
            modelClass.isAssignableFrom(StatisticsViewModel::class.java) ->
                StatisticsViewModel(repo) as T
            modelClass.isAssignableFrom(OnboardingViewModel::class.java) ->
                OnboardingViewModel(repo) as T
            modelClass.isAssignableFrom(AiUsageCoachViewModel::class.java) ->
                AiUsageCoachViewModel(
                    dataSource = repo,
                    coachClient = BrainDetoxApplication.instance.aiUsageCoachClient
                ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
