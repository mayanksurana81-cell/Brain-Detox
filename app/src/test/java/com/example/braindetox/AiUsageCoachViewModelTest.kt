package com.example.braindetox

import com.example.braindetox.ai.AiUsageCoachClient
import com.example.braindetox.ai.CoachReportParseException
import com.example.braindetox.data.repository.ApplyLimitResult
import com.example.braindetox.data.repository.UsageCoachDataSource
import com.example.braindetox.domain.model.AppLimitRecommendation
import com.example.braindetox.domain.model.AppWeeklyUsage
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.DailyUsageSummary
import com.example.braindetox.domain.model.TimeOfDayUsagePattern
import com.example.braindetox.domain.model.UsageCoachReport
import com.example.braindetox.domain.model.WeeklyCoachSummary
import com.example.braindetox.ui.viewmodel.AiCoachUiState
import com.example.braindetox.ui.viewmodel.AiUsageCoachViewModel
import com.example.braindetox.ui.viewmodel.RecommendationApprovalStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class AiUsageCoachViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 10)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleSummary(currentLimit: Int = 45) = WeeklyCoachSummary(
        appUsages = listOf(
            AppWeeklyUsage(
                packageName = "com.instagram.android",
                displayName = "Instagram",
                totalMinutes = 250,
                currentDailyLimitMinutes = currentLimit,
                limitBreachCount = null
            )
        ),
        dailyTotals = listOf(DailyUsageSummary(today, 45)),
        totalLimitBreaches = null,
        timeOfDayPatterns = TimeOfDayUsagePattern(20, 60, 120, 50),
        daysWithData = 5,
        totalDaysInWindow = 7
    )

    private fun sampleBlockedApp(limit: Int = 45, isBlocked: Boolean = true) = BlockedApp(
        packageName = "com.instagram.android",
        displayName = "Instagram",
        dailyLimitMinutes = limit,
        remainingMinutesToday = limit,
        isBlocked = isBlocked,
        lastResetDate = today
    )

    private class FakeUsageCoachDataSource(
        var summary: WeeklyCoachSummary,
        initialApps: List<BlockedApp>
    ) : UsageCoachDataSource {
        val apps = initialApps.associateBy { it.packageName }.toMutableMap()
        var applyCalls = 0

        override suspend fun getWeeklyCoachSummary(today: LocalDate, zoneId: ZoneId): WeeklyCoachSummary =
            summary

        override suspend fun getBlockedApp(packageName: String): BlockedApp? = apps[packageName]

        override suspend fun applySuggestedDailyLimit(
            packageName: String,
            expectedCurrentLimitMinutes: Int,
            newLimitMinutes: Int
        ): ApplyLimitResult {
            applyCalls++
            if (newLimitMinutes !in 5..120) return ApplyLimitResult.InvalidLimit
            val app = apps[packageName] ?: return ApplyLimitResult.AppNotMonitored
            if (!app.isBlocked) return ApplyLimitResult.AppNotMonitored
            if (app.dailyLimitMinutes != expectedCurrentLimitMinutes) {
                return ApplyLimitResult.LimitChanged(app.dailyLimitMinutes)
            }
            apps[packageName] = app.copy(dailyLimitMinutes = newLimitMinutes)
            return ApplyLimitResult.Success
        }
    }

    @Test
    fun initialState_isIdle() {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(), listOf(sampleBlockedApp()))
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                error("Should not be called on init")
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }
        assertTrue(vm.uiState.value is AiCoachUiState.Idle)
    }

    @Test
    fun generateReport_transitionsLoadingToSuccessWithoutModifyingLimits() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(45), listOf(sampleBlockedApp(45)))
        val gate = CompletableDeferred<UsageCoachReport>()
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport = gate.await()
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        assertTrue(vm.uiState.value is AiCoachUiState.Loading)

        val report = UsageCoachReport(
            overallInsight = "Evening usage is highest.",
            recommendations = listOf(
                AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reduce evening scrolling.")
            )
        )
        gate.complete(report)
        advanceUntilIdle()

        val state = vm.uiState.value as AiCoachUiState.Success
        assertEquals(today, state.generatedDate)
        assertEquals("Evening usage is highest.", state.report.overallInsight)
        assertEquals(1, state.recommendations.size)
        assertEquals(45, state.recommendations[0].currentDailyLimitMinutes)
        assertEquals(RecommendationApprovalStatus.PENDING, state.recommendations[0].status)
        assertEquals(0, dataSource.applyCalls)
        assertEquals(45, dataSource.apps["com.instagram.android"]!!.dailyLimitMinutes)
    }

    @Test
    fun generateReport_errorStateAndRetrySuccess() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(), listOf(sampleBlockedApp()))
        var shouldFail = true
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                if (shouldFail) throw CoachReportParseException("raw internal detail should not leak")
                return UsageCoachReport("Recovered insight", emptyList())
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        val errorState = vm.uiState.value as AiCoachUiState.Error
        assertFalse(errorState.message.contains("raw internal detail"))

        shouldFail = false
        vm.retry()
        advanceUntilIdle()

        val successState = vm.uiState.value as AiCoachUiState.Success
        assertEquals("Recovered insight", successState.report.overallInsight)
        assertTrue(successState.recommendations.isEmpty())
    }

    @Test
    fun generateReport_preventsDuplicateConcurrentRequests() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(), listOf(sampleBlockedApp()))
        var callCount = 0
        val gate = CompletableDeferred<UsageCoachReport>()
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                callCount++
                return gate.await()
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        vm.generateReport()
        gate.complete(UsageCoachReport("Insight", emptyList()))
        advanceUntilIdle()

        assertEquals(1, callCount)
    }

    @Test
    fun approveRecommendation_validApp_updatesLimit() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(45), listOf(sampleBlockedApp(45)))
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()
        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val state = vm.uiState.value as AiCoachUiState.Success
        val item = state.recommendations[0]
        assertEquals(RecommendationApprovalStatus.APPLIED, item.status)
        assertEquals(30, item.currentDailyLimitMinutes)
        assertEquals(30, dataSource.apps["com.instagram.android"]!!.dailyLimitMinutes)
    }

    @Test
    fun approveRecommendation_unmonitoredApp_rejectsSafely() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(45), listOf(sampleBlockedApp(45)))
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        // App removed before user taps Approve
        dataSource.apps.remove("com.instagram.android")

        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val state = vm.uiState.value as AiCoachUiState.Success
        assertEquals(RecommendationApprovalStatus.REJECTED, state.recommendations[0].status)
        assertTrue(state.recommendations[0].statusMessage!!.contains("no longer monitored"))
    }

    @Test
    fun approveRecommendation_limitChangedSinceGeneration_rejectsSafely() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(45), listOf(sampleBlockedApp(45)))
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        // Limit changed externally in Settings after report generation
        dataSource.apps["com.instagram.android"] = sampleBlockedApp(limit = 20)

        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val state = vm.uiState.value as AiCoachUiState.Success
        val item = state.recommendations[0]
        assertEquals(RecommendationApprovalStatus.REJECTED, item.status)
        assertEquals(20, item.currentDailyLimitMinutes)
        assertEquals(20, dataSource.apps["com.instagram.android"]!!.dailyLimitMinutes)
    }

    @Test
    fun approveRecommendation_whenIsBlockedFalse_rejectsAsNotMonitored() = runTest {
        val dataSource = FakeUsageCoachDataSource(sampleSummary(45), listOf(sampleBlockedApp(45)))
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        // App monitoring disabled (isBlocked = false) before user taps Approve
        dataSource.apps["com.instagram.android"] = sampleBlockedApp(limit = 45, isBlocked = false)

        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val state = vm.uiState.value as AiCoachUiState.Success
        assertEquals(RecommendationApprovalStatus.REJECTED, state.recommendations[0].status)
        assertTrue(state.recommendations[0].statusMessage!!.contains("no longer monitored"))
    }

    @Test
    fun approveRecommendation_repeatedTaps_doesNotCauseDuplicateUpdates() = runTest {
        val gate = CompletableDeferred<ApplyLimitResult>()
        val dataSource = object : UsageCoachDataSource {
            var applyCalls = 0
            override suspend fun getWeeklyCoachSummary(today: LocalDate, zoneId: ZoneId) = sampleSummary(45)
            override suspend fun getBlockedApp(packageName: String) = sampleBlockedApp(45)
            override suspend fun applySuggestedDailyLimit(
                packageName: String,
                expectedCurrentLimitMinutes: Int,
                newLimitMinutes: Int
            ): ApplyLimitResult {
                applyCalls++
                return gate.await()
            }
        }
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        vm.approveRecommendation("com.instagram.android")
        vm.approveRecommendation("com.instagram.android")
        gate.complete(ApplyLimitResult.Success)
        advanceUntilIdle()

        assertEquals(1, dataSource.applyCalls)
        val state = vm.uiState.value as AiCoachUiState.Success
        assertEquals(RecommendationApprovalStatus.APPLIED, state.recommendations[0].status)
    }

    @Test
    fun approveRecommendation_transientFailure_returnsToPendingAndAllowsRetry() = runTest {
        var shouldThrow = true
        val dataSource = object : UsageCoachDataSource {
            var limit = 45
            override suspend fun getWeeklyCoachSummary(today: LocalDate, zoneId: ZoneId) = sampleSummary(limit)
            override suspend fun getBlockedApp(packageName: String) = sampleBlockedApp(limit)
            override suspend fun applySuggestedDailyLimit(
                packageName: String,
                expectedCurrentLimitMinutes: Int,
                newLimitMinutes: Int
            ): ApplyLimitResult {
                if (shouldThrow) throw IllegalStateException("Transient DB error")
                limit = newLimitMinutes
                return ApplyLimitResult.Success
            }
        }
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport =
                UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val failedState = vm.uiState.value as AiCoachUiState.Success
        assertEquals(RecommendationApprovalStatus.PENDING, failedState.recommendations[0].status)
        assertTrue(failedState.recommendations[0].statusMessage!!.contains("Please try again"))

        shouldThrow = false
        vm.approveRecommendation("com.instagram.android")
        advanceUntilIdle()

        val retriedState = vm.uiState.value as AiCoachUiState.Success
        assertEquals(RecommendationApprovalStatus.APPLIED, retriedState.recommendations[0].status)
        assertEquals(30, retriedState.recommendations[0].currentDailyLimitMinutes)
    }

    @Test
    fun generateReport_whileApprovalInProgress_isIgnored() = runTest {
        val gate = CompletableDeferred<ApplyLimitResult>()
        val dataSource = object : UsageCoachDataSource {
            override suspend fun getWeeklyCoachSummary(today: LocalDate, zoneId: ZoneId) = sampleSummary(45)
            override suspend fun getBlockedApp(packageName: String) = sampleBlockedApp(45)
            override suspend fun applySuggestedDailyLimit(
                packageName: String,
                expectedCurrentLimitMinutes: Int,
                newLimitMinutes: Int
            ): ApplyLimitResult = gate.await()
        }
        var reportCalls = 0
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                reportCalls++
                return UsageCoachReport(
                    "Insight",
                    listOf(AppLimitRecommendation("com.instagram.android", "Instagram", 30, "Reason"))
                )
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()
        assertEquals(1, reportCalls)

        vm.approveRecommendation("com.instagram.android")
        // Attempt to regenerate while approval is APPLYING
        vm.generateReport()
        assertTrue(vm.uiState.value is AiCoachUiState.Success)
        assertEquals(1, reportCalls)

        gate.complete(ApplyLimitResult.Success)
        advanceUntilIdle()
    }

    @Test
    fun generateReport_emptyUsageData_showsNoUsageDataWithoutCallingClient() = runTest {
        val emptySummary = sampleSummary(45).copy(daysWithData = 0)
        val dataSource = FakeUsageCoachDataSource(emptySummary, listOf(sampleBlockedApp(45)))
        var clientCalls = 0
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                clientCalls++
                error("Should not be called when daysWithData == 0")
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        assertEquals(0, clientCalls)
        val state = vm.uiState.value as AiCoachUiState.NoUsageData
        assertTrue(state.message.contains("No usage data available yet"))
    }

    @Test
    fun generateReport_partialUsageData_callsClientAndShowsSuccess() = runTest {
        val partialSummary = sampleSummary(45).copy(daysWithData = 3, totalDaysInWindow = 7)
        val dataSource = FakeUsageCoachDataSource(partialSummary, listOf(sampleBlockedApp(45)))
        var clientCalls = 0
        val client = object : AiUsageCoachClient {
            override suspend fun generateCoachReport(summary: WeeklyCoachSummary): UsageCoachReport {
                clientCalls++
                return UsageCoachReport("Partial week insight.", emptyList())
            }
        }
        val vm = AiUsageCoachViewModel(dataSource, client) { today }

        vm.generateReport()
        advanceUntilIdle()

        assertEquals(1, clientCalls)
        val state = vm.uiState.value as AiCoachUiState.Success
        assertEquals("Partial week insight.", state.report.overallInsight)
    }
}
