package com.example.braindetox.data.repository

import androidx.room.withTransaction
import com.example.braindetox.data.local.AppDatabase
import com.example.braindetox.data.local.UsageLogEntity
import com.example.braindetox.data.local.toDomain
import com.example.braindetox.data.local.toEntity
import com.example.braindetox.domain.model.AppUsageSummary
import com.example.braindetox.domain.model.AppWeeklyUsage
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.ChallengeSession
import com.example.braindetox.domain.model.ChallengeSettings
import com.example.braindetox.domain.model.DailyUsageSummary
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.domain.model.TimeOfDayUsagePattern
import com.example.braindetox.domain.model.UserPreferences
import com.example.braindetox.domain.model.WeeklyCoachSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface ApplyLimitResult {
    data object Success : ApplyLimitResult
    data object AppNotMonitored : ApplyLimitResult
    data class LimitChanged(val actualCurrentLimitMinutes: Int) : ApplyLimitResult
    data object InvalidLimit : ApplyLimitResult
}

interface UsageCoachDataSource {
    suspend fun getWeeklyCoachSummary(
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyCoachSummary

    suspend fun getBlockedApp(packageName: String): BlockedApp?

    suspend fun applySuggestedDailyLimit(
        packageName: String,
        expectedCurrentLimitMinutes: Int,
        newLimitMinutes: Int
    ): ApplyLimitResult
}

class BrainDetoxRepository(private val db: AppDatabase) : UsageCoachDataSource {

    private val blockedAppDao = db.blockedAppDao()
    private val usageLogDao = db.usageLogDao()
    private val challengeSettingsDao = db.challengeSettingsDao()
    private val challengeSessionDao = db.challengeSessionDao()
    private val userPreferencesDao = db.userPreferencesDao()
    private val reelCountDao = db.reelCountDao()

    fun observeBlockedApps(): Flow<List<BlockedApp>> =
        blockedAppDao.observeBlockedApps().map { list -> list.map { it.toDomain() } }

    fun observePreferences(): Flow<UserPreferences> =
        userPreferencesDao.observe().map { it?.toDomain() ?: UserPreferences() }

    fun observeChallengeSettings(): Flow<ChallengeSettings> =
        challengeSettingsDao.observe().map { it?.toDomain() ?: ChallengeSettings() }

    suspend fun getPreferences(): UserPreferences =
        userPreferencesDao.get()?.toDomain() ?: UserPreferences()

    suspend fun getChallengeSettings(): ChallengeSettings =
        challengeSettingsDao.get()?.toDomain() ?: ChallengeSettings()

    suspend fun ensureDefaults() {
        if (challengeSettingsDao.get() == null) {
            challengeSettingsDao.upsert(ChallengeSettings().toEntity())
        }
        if (userPreferencesDao.get() == null) {
            userPreferencesDao.upsert(UserPreferences().toEntity())
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        val prefs = getPreferences()
        userPreferencesDao.upsert(prefs.copy(onboardingCompleted = completed).toEntity())
    }

    suspend fun updatePreferences(prefs: UserPreferences) {
        userPreferencesDao.upsert(prefs.toEntity())
    }

    suspend fun updateChallengeSettings(settings: ChallengeSettings) {
        challengeSettingsDao.upsert(settings.toEntity())
    }

    suspend fun addBlockedApp(app: BlockedApp) {
        blockedAppDao.upsert(app.toEntity())
    }

    suspend fun updateBlockedApp(app: BlockedApp) {
        blockedAppDao.update(app.toEntity())
    }

    suspend fun removeBlockedApp(packageName: String) {
        blockedAppDao.deleteByPackage(packageName)
    }

    override suspend fun getBlockedApp(packageName: String): BlockedApp? =
        blockedAppDao.getByPackage(packageName)?.toDomain()

    override suspend fun applySuggestedDailyLimit(
        packageName: String,
        expectedCurrentLimitMinutes: Int,
        newLimitMinutes: Int
    ): ApplyLimitResult {
        if (newLimitMinutes !in 5..120) {
            return ApplyLimitResult.InvalidLimit
        }
        return db.withTransaction {
            val app = getBlockedApp(packageName) ?: return@withTransaction ApplyLimitResult.AppNotMonitored
            if (!app.isBlocked) {
                return@withTransaction ApplyLimitResult.AppNotMonitored
            }
            if (app.dailyLimitMinutes != expectedCurrentLimitMinutes) {
                return@withTransaction ApplyLimitResult.LimitChanged(app.dailyLimitMinutes)
            }

            val effectiveLimit = getEffectiveLimitMinutes(packageName, newLimitMinutes)
            val today = LocalDate.now().toEpochDay()
            val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
            val minutesUsed = (totalTodayMillis / 60_000).toInt()
            val newRemaining = (effectiveLimit - minutesUsed).coerceAtLeast(0)

            val updatedRows = blockedAppDao.update(
                app.copy(
                    dailyLimitMinutes = newLimitMinutes,
                    remainingMinutesToday = newRemaining
                ).toEntity()
            )
            if (updatedRows <= 0) {
                ApplyLimitResult.AppNotMonitored
            } else {
                ApplyLimitResult.Success
            }
        }
    }

    /**
     * Returns the effective daily limit for an app, including any extra time
     * granted today via math challenges.
     */
    private suspend fun getEffectiveLimitMinutes(packageName: String, baseLimitMinutes: Int): Int {
        val startOfDay = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val extraMinutes = challengeSessionDao.getTotalRewardMinutesSince(packageName, startOfDay)
        return baseLimitMinutes + extraMinutes
    }

    suspend fun shouldBlock(packageName: String): com.example.braindetox.domain.model.BlockStatus {
        resetDailyLimitsIfNeeded()
        val app = getBlockedApp(packageName) ?: return com.example.braindetox.domain.model.BlockStatus(false)
        if (!app.isBlocked) return com.example.braindetox.domain.model.BlockStatus(false)

        val effectiveLimit = getEffectiveLimitMinutes(packageName, app.dailyLimitMinutes)
        val today = LocalDate.now().toEpochDay()
        val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
        val effectiveLimitMillis = effectiveLimit.toLong() * 60_000L

        if (totalTodayMillis >= effectiveLimitMillis) {
            android.util.Log.d("BrainDetoxRepo",
                "shouldBlock($packageName): used=${totalTodayMillis}ms >= effectiveLimit=${effectiveLimitMillis}ms. Block: TIME_LIMIT")
            return com.example.braindetox.domain.model.BlockStatus(true, com.example.braindetox.domain.model.BlockReason.TIME_LIMIT)
        }

        if (app.displayMode == com.example.braindetox.domain.model.DisplayMode.REEL_COUNTER && app.dailyReelLimit != null) {
            val currentReels = getReelCountForToday(packageName)
            val bonusReels = challengeSessionDao.getTotalRewardMinutesSince(packageName, LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) * 5
            val effectiveReelLimit = app.dailyReelLimit + bonusReels

            if (currentReels >= effectiveReelLimit) {
                android.util.Log.d("BrainDetoxRepo",
                    "shouldBlock($packageName): reels=$currentReels >= effectiveReelLimit=$effectiveReelLimit. Block: REEL_LIMIT")
                return com.example.braindetox.domain.model.BlockStatus(true, com.example.braindetox.domain.model.BlockReason.REEL_LIMIT)
            }
        }

        return com.example.braindetox.domain.model.BlockStatus(false)
    }

    suspend fun getReelCountForToday(packageName: String): Int {
        val today = LocalDate.now().toEpochDay()
        return reelCountDao.getCountForAppOnDay(packageName, today)
    }

    fun observeReelCountForToday(packageName: String): Flow<Int> {
        val today = LocalDate.now().toEpochDay()
        return reelCountDao.observeCountForAppOnDay(packageName, today)
    }

    suspend fun incrementReelCount(packageName: String) {
        val today = LocalDate.now().toEpochDay()
        reelCountDao.insert(com.example.braindetox.data.local.ReelCountEntity(packageName = packageName, dateEpochDay = today, count = 1))
    }

    suspend fun isChallengeOnCooldown(): Boolean {
        val prefs = getPreferences()
        val settings = getChallengeSettings()
        if (prefs.lastChallengeCompletedAtMillis == 0L) return false
        val elapsed = System.currentTimeMillis() - prefs.lastChallengeCompletedAtMillis
        return elapsed < settings.cooldownMinutes * 60_000L
    }

    suspend fun grantExtraTime(packageName: String, minutes: Int, correctAnswers: Int, totalQuestions: Int) {
        val now = System.currentTimeMillis()

        // Record the challenge session (this is what getEffectiveLimitMinutes reads)
        challengeSessionDao.insert(
            ChallengeSession(
                startedAtMillis = now,
                completedAtMillis = now,
                questionsCount = totalQuestions,
                correctAnswers = correctAnswers,
                rewardMinutesGranted = minutes,
                appPackageName = packageName
            ).toEntity()
        )

        // Update remainingMinutesToday for the dashboard display
        val app = getBlockedApp(packageName) ?: return
        val effectiveLimit = getEffectiveLimitMinutes(packageName, app.dailyLimitMinutes)
        val today = LocalDate.now().toEpochDay()
        val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
        val minutesUsed = (totalTodayMillis / 60_000).toInt()
        val newRemaining = (effectiveLimit - minutesUsed).coerceAtLeast(0)
        blockedAppDao.update(app.copy(remainingMinutesToday = newRemaining).toEntity())

        val prefs = getPreferences()
        userPreferencesDao.upsert(
            prefs.copy(lastChallengeCompletedAtMillis = now).toEntity()
        )

        android.util.Log.d("BrainDetoxRepo",
            "grantExtraTime($packageName): +${minutes}min, effectiveLimit=${effectiveLimit}min, " +
            "used=${minutesUsed}min, remaining=${newRemaining}min")
    }

    suspend fun recordUsage(packageName: String, durationMillis: Long) {
        if (durationMillis <= 0) return

        val app = getBlockedApp(packageName)
        if (app == null) {
            // Not a monitored app — skip silently
            return
        }
        if (!app.isBlocked) return

        resetDailyLimitsIfNeeded()

        val now = System.currentTimeMillis()
        usageLogDao.insert(
            com.example.braindetox.domain.model.UsageLog(
                packageName = packageName,
                date = LocalDate.now(),
                startTimeMillis = now - durationMillis,
                endTimeMillis = now,
                durationMillis = durationMillis
            ).toEntity()
        )
        
        // Accurate real-time calculation using effective limit (base + challenge rewards)
        val effectiveLimit = getEffectiveLimitMinutes(packageName, app.dailyLimitMinutes)
        val today = LocalDate.now().toEpochDay()
        val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
        val minutesUsed = (totalTodayMillis / 60_000).toInt()
        
        val newRemaining = (effectiveLimit - minutesUsed).coerceAtLeast(0)
        blockedAppDao.update(app.copy(remainingMinutesToday = newRemaining).toEntity())

        android.util.Log.d("BrainDetoxRepo",
            "recordUsage($packageName): +${durationMillis}ms, totalToday=${totalTodayMillis}ms, " +
            "effectiveLimit=${effectiveLimit}min, remaining=${newRemaining}min")
    }

    suspend fun resetDailyLimitsIfNeeded() {
        val today = LocalDate.now()
        val apps = blockedAppDao.getAll()
        apps.forEach { entity ->
            val app = entity.toDomain()
            if (app.lastResetDate.isBefore(today)) {
                blockedAppDao.update(
                    app.copy(
                        remainingMinutesToday = app.dailyLimitMinutes,
                        lastResetDate = today
                    ).toEntity()
                )
            }
        }
        purgeOldData()
    }

    suspend fun forceDailyReset() {
        val today = LocalDate.now()
        blockedAppDao.getAll().forEach { entity ->
            val app = entity.toDomain()
            blockedAppDao.update(
                app.copy(
                    remainingMinutesToday = app.dailyLimitMinutes,
                    lastResetDate = today
                ).toEntity()
            )
        }
    }

    private suspend fun purgeOldData() {
        val cutoff = LocalDate.now().minusDays(90).toEpochDay()
        usageLogDao.deleteOlderThan(cutoff)
        reelCountDao.deleteOlderThan(cutoff)
    }

    suspend fun getAppUsageSummaries(): List<AppUsageSummary> {
        resetDailyLimitsIfNeeded()
        val today = LocalDate.now().toEpochDay()
        val weekStart = LocalDate.now().minusDays(6).toEpochDay()
        return blockedAppDao.getAll().map { entity ->
            val app = entity.toDomain()
            val effectiveLimit = getEffectiveLimitMinutes(app.packageName, app.dailyLimitMinutes)
            val todayMillis = usageLogDao.getTotalMillisForAppOnDay(app.packageName, today)
            val weekLogs = usageLogDao.getUsageForRange(weekStart, today)
                .filter { it.packageName == app.packageName }
            val minutesUsed = (todayMillis / 60_000).toInt()
            val remaining = (effectiveLimit - minutesUsed).coerceAtLeast(0)
            AppUsageSummary(
                app = app.copy(
                    dailyLimitMinutes = effectiveLimit,
                    remainingMinutesToday = remaining
                ),
                todayMinutesUsed = minutesUsed,
                weekMinutesUsed = (weekLogs.sumOf { it.durationMillis } / 60_000).toInt()
            )
        }
    }

    suspend fun getWeeklyUsageTrend(): List<DailyUsageSummary> {
        val today = LocalDate.now()
        return (6 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            val millis = usageLogDao.getTotalMillisForDay(date.toEpochDay())
            DailyUsageSummary(date = date, totalMinutesUsed = (millis / 60_000).toInt())
        }
    }

    suspend fun getTotalRemainingMinutes(): Int =
        blockedAppDao.getAll()
            .filter { it.isBlocked }
            .sumOf { it.remainingMinutesToday }

    suspend fun getCompletedChallengesToday(): Int {
        val startOfDay = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return challengeSessionDao.countCompletedSince(startOfDay)
    }

    suspend fun getStreakDays(): Int {
        val today = LocalDate.now()
        var streak = 0
        for (i in 0..29) {
            val date = today.minusDays(i.toLong())
            val totalMillis = usageLogDao.getTotalMillisForDay(date.toEpochDay())
            val apps = blockedAppDao.getAll().filter { it.isBlocked }
            if (apps.isEmpty()) break
            val totalLimitMillis = apps.sumOf { it.dailyLimitMinutes.toLong() * 60_000 }
            if (totalMillis <= totalLimitMillis) {
                streak++
            } else if (i > 0) {
                break
            }
        }
        return streak
    }

    override suspend fun getWeeklyCoachSummary(
        today: LocalDate,
        zoneId: ZoneId
    ): WeeklyCoachSummary {
        val startDate = today.minusDays(6)
        val startDay = startDate.toEpochDay()
        val endDay = today.toEpochDay()

        val logs = usageLogDao.getUsageForRange(startDay, endDay)
        val apps = blockedAppDao.getAll().map { it.toDomain() }

        return buildWeeklyCoachSummary(
            today = today,
            zoneId = zoneId,
            apps = apps,
            logs = logs
        )
    }

    companion object {
        private const val REPORTING_WINDOW_DAYS = 7

        /**
         * Pure Kotlin aggregation for [WeeklyCoachSummary] over the 7-day window [today - 6, today].
         * Historical limit-breach counts are left null because historical daily limits are not persisted.
         */
        internal fun buildWeeklyCoachSummary(
            today: LocalDate,
            zoneId: ZoneId,
            apps: List<BlockedApp>,
            logs: List<UsageLogEntity>
        ): WeeklyCoachSummary {
            val startDay = today.minusDays(6).toEpochDay()
            val endDay = today.toEpochDay()
            val windowLogs = logs.filter { it.dateEpochDay in startDay..endDay && it.durationMillis > 0 }

            val logsByPackage = windowLogs.groupBy { it.packageName }
            val appUsages = apps.map { app ->
                val totalMillis = logsByPackage[app.packageName]?.sumOf { it.durationMillis } ?: 0L
                AppWeeklyUsage(
                    packageName = app.packageName,
                    displayName = app.displayName,
                    totalMinutes = (totalMillis / 60_000L).toInt(),
                    currentDailyLimitMinutes = app.dailyLimitMinutes,
                    limitBreachCount = null
                )
            }

            val millisByDay = windowLogs.groupBy { it.dateEpochDay }
                .mapValues { (_, dayLogs) -> dayLogs.sumOf { it.durationMillis } }

            val dailyTotals = (6 downTo 0).map { daysAgo ->
                val date = today.minusDays(daysAgo.toLong())
                val millis = millisByDay[date.toEpochDay()] ?: 0L
                DailyUsageSummary(
                    date = date,
                    totalMinutesUsed = (millis / 60_000L).toInt()
                )
            }

            var morningMillis = 0L
            var afternoonMillis = 0L
            var eveningMillis = 0L
            var nightMillis = 0L

            for (log in windowLogs) {
                val midpointMillis = log.startTimeMillis + (log.endTimeMillis - log.startTimeMillis) / 2L
                val hour = ZonedDateTime.ofInstant(Instant.ofEpochMilli(midpointMillis), zoneId).hour
                when (hour) {
                    in 6..11 -> morningMillis += log.durationMillis
                    in 12..17 -> afternoonMillis += log.durationMillis
                    in 18..21 -> eveningMillis += log.durationMillis
                    else -> nightMillis += log.durationMillis
                }
            }

            val timeOfDayPatterns = TimeOfDayUsagePattern(
                morningMinutes = (morningMillis / 60_000L).toInt(),
                afternoonMinutes = (afternoonMillis / 60_000L).toInt(),
                eveningMinutes = (eveningMillis / 60_000L).toInt(),
                nightMinutes = (nightMillis / 60_000L).toInt()
            )

            val daysWithData = millisByDay.keys.size

            return WeeklyCoachSummary(
                appUsages = appUsages,
                dailyTotals = dailyTotals,
                totalLimitBreaches = null,
                timeOfDayPatterns = timeOfDayPatterns,
                daysWithData = daysWithData,
                totalDaysInWindow = REPORTING_WINDOW_DAYS
            )
        }
    }
}
