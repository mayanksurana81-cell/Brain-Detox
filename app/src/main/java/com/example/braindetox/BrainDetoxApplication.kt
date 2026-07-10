package com.example.braindetox

import android.app.Application
import androidx.room.Room
import com.example.braindetox.data.local.AppDatabase
import com.example.braindetox.data.repository.BrainDetoxRepository
import com.example.braindetox.worker.DailyResetWorker

class BrainDetoxApplication : Application() {

    lateinit var repository: BrainDetoxRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        val db = Room.databaseBuilder(this, AppDatabase::class.java, "brain_detox.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigration()
            .build()

        repository = BrainDetoxRepository(db)
        DailyResetWorker.schedule(this)
    }

    companion object {
        lateinit var instance: BrainDetoxApplication
            private set
    }
}
