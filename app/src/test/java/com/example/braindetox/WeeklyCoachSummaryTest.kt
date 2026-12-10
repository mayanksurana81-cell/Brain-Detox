package com.example.braindetox

import com.example.braindetox.data.local.UsageLogEntity
import com.example.braindetox.data.repository.BrainDetoxRepository
import com.example.braindetox.domain.model.BlockedApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class WeeklyCoachSummaryTest {

    private val zoneId = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 9)

    private fun app(pkg: String, name: String, limit: Int = 30) = BlockedApp(
        packageName = pkg,
        displayName = name,
        dailyLimitMinutes = limit,
        remainingMinutesToday = limit,
        isBlocked = true,
        lastResetDate = today
    )

    private fun logAt(
        pkg: String,
        date: LocalDate,
        hour: Int,
        minute: Int = 0,
        durationMinutes: Int
    ): UsageLogEntity {
        val start = ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, 0, 0, zoneId)
        val startMillis = start.toInstant().toEpochMilli()
        val durationMillis = durationMinutes * 60_000L
        return UsageLogEntity(
            packageName = pkg,
            dateEpochDay = date.toEpochDay(),
            startTimeMillis = startMillis,
            endTimeMillis = startMillis + durationMillis,
            durationMillis = durationMillis
        )
    }

    @Test
    fun emptyUsageData_returnsZeroesAndUnavailableBreaches() {
        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(app("com.instagram.android", "Instagram")),
            logs = emptyList()
        )

        assertEquals(7, summary.totalDaysInWindow)
        assertEquals(0, summary.daysWithData)
        assertEquals(7, summary.dailyTotals.size)
        assertEquals(0, summary.dailyTotals.sumOf { it.totalMinutesUsed })
        assertEquals(1, summary.appUsages.size)
        assertEquals(0, summary.appUsages[0].totalMinutes)
        assertNull(summary.totalLimitBreaches)
        assertNull(summary.appUsages[0].limitBreachCount)
    }

    @Test
    fun complete7DayPeriod_aggregatesAllDays() {
        val ig = app("com.instagram.android", "Instagram")
        val logs = (0..6).map { daysAgo ->
            logAt("com.instagram.android", today.minusDays(daysAgo.toLong()), hour = 10, durationMinutes = 15)
        }

        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(ig),
            logs = logs
        )

        assertEquals(7, summary.daysWithData)
        assertEquals(7, summary.totalDaysInWindow)
        assertEquals(105, summary.appUsages[0].totalMinutes)
        assertEquals(listOf(15, 15, 15, 15, 15, 15, 15), summary.dailyTotals.map { it.totalMinutesUsed })
    }

    @Test
    fun partialDataCoverage_countsOnlyDaysWithUsage() {
        val ig = app("com.instagram.android", "Instagram")
        val logs = listOf(
            logAt("com.instagram.android", today.minusDays(5), hour = 9, durationMinutes = 20),
            logAt("com.instagram.android", today, hour = 14, durationMinutes = 10)
        )

        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(ig),
            logs = logs
        )

        assertEquals(2, summary.daysWithData)
        assertEquals(7, summary.dailyTotals.size)
        assertEquals(30, summary.dailyTotals.sumOf { it.totalMinutesUsed })
    }

    @Test
    fun multipleAppsAndMultipleRecords_aggregatesPerAppCorrectly() {
        val ig = app("com.instagram.android", "Instagram", limit = 30)
        val yt = app("com.google.android.youtube", "YouTube", limit = 45)
        val logs = listOf(
            logAt("com.instagram.android", today, hour = 9, durationMinutes = 12),
            logAt("com.instagram.android", today, hour = 15, durationMinutes = 18),
            logAt("com.google.android.youtube", today.minusDays(1), hour = 20, durationMinutes = 40)
        )

        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(ig, yt),
            logs = logs
        )

        val igSummary = summary.appUsages.first { it.packageName == "com.instagram.android" }
        val ytSummary = summary.appUsages.first { it.packageName == "com.google.android.youtube" }
        assertEquals(30, igSummary.totalMinutes)
        assertEquals(40, ytSummary.totalMinutes)
        assertEquals(2, summary.daysWithData)
    }

    @Test
    fun dateBoundaryHandling_excludesLogsOutside7DayWindow() {
        val ig = app("com.instagram.android", "Instagram")
        val logs = listOf(
            logAt("com.instagram.android", today.minusDays(7), hour = 12, durationMinutes = 50), // outside
            logAt("com.instagram.android", today.minusDays(6), hour = 12, durationMinutes = 10), // inclusive start
            logAt("com.instagram.android", today, hour = 12, durationMinutes = 20),              // inclusive end
            logAt("com.instagram.android", today.plusDays(1), hour = 12, durationMinutes = 50)   // outside
        )

        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(ig),
            logs = logs
        )

        assertEquals(30, summary.appUsages[0].totalMinutes)
        assertEquals(2, summary.daysWithData)
    }

    @Test
    fun timeOfDayAggregation_assignsBucketsUsingMidpoint() {
        val ig = app("com.instagram.android", "Instagram")
        val logs = listOf(
            logAt("com.instagram.android", today, hour = 8, durationMinutes = 10),   // Morning
            logAt("com.instagram.android", today, hour = 14, durationMinutes = 20),  // Afternoon
            logAt("com.instagram.android", today, hour = 19, durationMinutes = 30),  // Evening
            logAt("com.instagram.android", today, hour = 23, durationMinutes = 40),  // Night
            // Crosses 11:55 -> 12:15 (midpoint 12:05 -> Afternoon)
            logAt("com.instagram.android", today, hour = 11, minute = 55, durationMinutes = 20)
        )

        val summary = BrainDetoxRepository.buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = listOf(ig),
            logs = logs
        )

        assertEquals(10, summary.timeOfDayPatterns.morningMinutes)
        assertEquals(40, summary.timeOfDayPatterns.afternoonMinutes)
        assertEquals(30, summary.timeOfDayPatterns.eveningMinutes)
        assertEquals(40, summary.timeOfDayPatterns.nightMinutes)
    }
}
