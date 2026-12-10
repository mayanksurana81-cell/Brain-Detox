package com.example.braindetox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedAppDao {
    @Query("SELECT * FROM blocked_apps ORDER BY displayName")
    fun observeBlockedApps(): Flow<List<BlockedAppEntity>>

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1")
    suspend fun getActiveBlockedApps(): List<BlockedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<BlockedAppEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: BlockedAppEntity)

    @Update
    suspend fun update(app: BlockedAppEntity): Int

    @Query("DELETE FROM blocked_apps WHERE packageName = :pkg")
    suspend fun deleteByPackage(pkg: String)

    @Query("SELECT * FROM blocked_apps WHERE packageName = :pkg LIMIT 1")
    suspend fun getByPackage(pkg: String): BlockedAppEntity?

    @Query("SELECT * FROM blocked_apps")
    suspend fun getAll(): List<BlockedAppEntity>
}

@Dao
interface UsageLogDao {
    @Insert
    suspend fun insert(log: UsageLogEntity)

    @Query(
        "SELECT * FROM usage_logs WHERE dateEpochDay BETWEEN :startDay AND :endDay ORDER BY dateEpochDay"
    )
    suspend fun getUsageForRange(startDay: Long, endDay: Long): List<UsageLogEntity>

    @Query(
        "SELECT COALESCE(SUM(durationMillis), 0) FROM usage_logs WHERE packageName = :pkg AND dateEpochDay = :day"
    )
    suspend fun getTotalMillisForAppOnDay(pkg: String, day: Long): Long

    @Query(
        "SELECT COALESCE(SUM(durationMillis), 0) FROM usage_logs WHERE dateEpochDay = :day"
    )
    suspend fun getTotalMillisForDay(day: Long): Long

    @Query("DELETE FROM usage_logs WHERE dateEpochDay < :cutoffDay")
    suspend fun deleteOlderThan(cutoffDay: Long)
}

@Dao
interface ChallengeSettingsDao {
    @Query("SELECT * FROM challenge_settings WHERE id = 0")
    fun observe(): Flow<ChallengeSettingsEntity?>

    @Query("SELECT * FROM challenge_settings WHERE id = 0")
    suspend fun get(): ChallengeSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: ChallengeSettingsEntity)
}

@Dao
interface ChallengeSessionDao {
    @Insert
    suspend fun insert(session: ChallengeSessionEntity): Long

    @Query("SELECT COUNT(*) FROM challenge_sessions WHERE completedAtMillis IS NOT NULL")
    suspend fun countCompleted(): Int

    @Query(
        "SELECT COUNT(*) FROM challenge_sessions WHERE completedAtMillis IS NOT NULL AND startedAtMillis >= :since"
    )
    suspend fun countCompletedSince(since: Long): Int

    @Query(
        "SELECT COALESCE(SUM(rewardMinutesGranted), 0) FROM challenge_sessions " +
        "WHERE appPackageName = :packageName AND startedAtMillis >= :since"
    )
    suspend fun getTotalRewardMinutesSince(packageName: String, since: Long): Int
}

@Dao
interface UserPreferencesDao {
    @Query("SELECT * FROM user_preferences WHERE id = 0")
    fun observe(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 0")
    suspend fun get(): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(prefs: UserPreferencesEntity)
}

@Dao
interface ReelCountDao {
    @Insert
    suspend fun insert(reelCount: ReelCountEntity)

    @Query("SELECT COUNT(*) FROM reel_counts WHERE packageName = :pkg AND dateEpochDay = :day")
    suspend fun getCountForAppOnDay(pkg: String, day: Long): Int

    @Query("SELECT COUNT(*) FROM reel_counts WHERE packageName = :pkg AND dateEpochDay = :day")
    fun observeCountForAppOnDay(pkg: String, day: Long): Flow<Int>

    @Query("DELETE FROM reel_counts WHERE dateEpochDay < :cutoffDay")
    suspend fun deleteOlderThan(cutoffDay: Long)
}
