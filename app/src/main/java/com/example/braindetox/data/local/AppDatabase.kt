package com.example.braindetox.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BlockedAppEntity::class,
        UsageLogEntity::class,
        ChallengeSettingsEntity::class,
        ChallengeSessionEntity::class,
        UserPreferencesEntity::class,
        ReelCountEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun usageLogDao(): UsageLogDao
    abstract fun challengeSettingsDao(): ChallengeSettingsDao
    abstract fun challengeSessionDao(): ChallengeSessionDao
    abstract fun userPreferencesDao(): UserPreferencesDao
    abstract fun reelCountDao(): ReelCountDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Add new columns to blocked_apps
                database.execSQL("ALTER TABLE blocked_apps ADD COLUMN displayMode TEXT NOT NULL DEFAULT 'TIMER'")
                database.execSQL("ALTER TABLE blocked_apps ADD COLUMN dailyReelLimit INTEGER")
                
                // Create reel_counts table
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reel_counts` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`packageName` TEXT NOT NULL, " +
                    "`dateEpochDay` INTEGER NOT NULL, " +
                    "`count` INTEGER NOT NULL)"
                )
            }
        }
    }
}
