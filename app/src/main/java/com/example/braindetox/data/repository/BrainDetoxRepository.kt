package com.example.braindetox.data.repository

import com.example.braindetox.data.local.AppDatabase
import com.example.braindetox.data.local.toDomain
import com.example.braindetox.data.local.toEntity
import com.example.braindetox.domain.model.AppUsageSummary
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.ChallengeSession
import com.example.braindetox.domain.model.ChallengeSettings
import com.example.braindetox.domain.model.DailyUsageSummary
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class BrainDetoxRepository(private val db: AppDatabase) {

    private val blockedAppDao = db.blockedAppDao()
    private val usageLogDao = db.usageLogDao()
    private val challengeSettingsDao = db.challengeSettingsDao()
    private val challengeSessionDao = db.challengeSessionDao()
    private val userPreferencesDao = db.userPreferencesDao()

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

    suspend fun getBlockedApp(packageName: String): BlockedApp? =
        blockedAppDao.getByPackage(packageName)?.toDomain()

    suspend fun shouldBlock(packageName: String): Boolean {
        resetDailyLimitsIfNeeded()
        val app = getBlockedApp(packageName) ?: return false
        if (!app.isBlocked) return false

        // Use real-time millisecond-precision check instead of cached remainingMinutesToday
        val today = LocalDate.now().toEpochDay()
        val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
        val limitMillis = app.dailyLimitMinutes.toLong() * 60_000L

        val shouldBlock = totalTodayMillis >= limitMillis
        android.util.Log.d("BrainDetoxRepo",
            "shouldBlock($packageName): used=${totalTodayMillis}ms, limit=${limitMillis}ms, block=$shouldBlock")
        return shouldBlock
    }

    suspend fun isChallengeOnCooldown(): Boolean {
        val prefs = getPreferences()
        val settings = getChallengeSettings()
        if (prefs.lastChallengeCompletedAtMillis == 0L) return false
        val elapsed = System.currentTimeMillis() - prefs.lastChallengeCompletedAtMillis
        return elapsed < settings.cooldownMinutes * 60_000L
    }

    suspend fun grantExtraTime(packageName: String, minutes: Int, correctAnswers: Int, totalQuestions: Int) {
        val app = getBlockedApp(packageName) ?: return
        val updated = app.copy(remainingMinutesToday = app.remainingMinutesToday + minutes)
        blockedAppDao.update(updated.toEntity())

        val now = System.currentTimeMillis()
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

        val prefs = getPreferences()
        userPreferencesDao.upsert(
            prefs.copy(lastChallengeCompletedAtMillis = now).toEntity()
        )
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
        
        // Accurate real-time calculation: sum all milliseconds for today
        val today = LocalDate.now().toEpochDay()
        val totalTodayMillis = usageLogDao.getTotalMillisForAppOnDay(packageName, today)
        val minutesUsed = (totalTodayMillis / 60_000).toInt()
        
        val newRemaining = (app.dailyLimitMinutes - minutesUsed).coerceAtLeast(0)
        blockedAppDao.update(app.copy(remainingMinutesToday = newRemaining).toEntity())

        android.util.Log.d("BrainDetoxRepo",
            "recordUsage($packageName): +${durationMillis}ms, totalToday=${totalTodayMillis}ms, " +
            "limit=${app.dailyLimitMinutes}min, remaining=${newRemaining}min")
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
    }

    suspend fun getAppUsageSummaries(): List<AppUsageSummary> {
        resetDailyLimitsIfNeeded()
        val today = LocalDate.now().toEpochDay()
        val weekStart = LocalDate.now().minusDays(6).toEpochDay()
        return blockedAppDao.getAll().map { entity ->
            val app = entity.toDomain()
            val todayMillis = usageLogDao.getTotalMillisForAppOnDay(app.packageName, today)
            val weekLogs = usageLogDao.getUsageForRange(weekStart, today)
                .filter { it.packageName == app.packageName }
            AppUsageSummary(
                app = app,
                todayMinutesUsed = (todayMillis / 60_000).toInt(),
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
}
