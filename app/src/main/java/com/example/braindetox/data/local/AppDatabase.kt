package com.example.braindetox.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        BlockedAppEntity::class,
        UsageLogEntity::class,
        ChallengeSettingsEntity::class,
        ChallengeSessionEntity::class,
        UserPreferencesEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun usageLogDao(): UsageLogDao
    abstract fun challengeSettingsDao(): ChallengeSettingsDao
    abstract fun challengeSessionDao(): ChallengeSessionDao
    abstract fun userPreferencesDao(): UserPreferencesDao
}
