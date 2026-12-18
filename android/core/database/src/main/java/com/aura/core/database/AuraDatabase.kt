package com.aura.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalProfileEntity::class, HydrationPrefsEntity::class, WaterLogEntity::class, FoodLogEntity::class,
        StudySessionEntity::class, ExerciseLogEntity::class, SleepLogEntity::class, TaskEntity::class,
        ChatMessageEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AuraDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun hydrationDao(): HydrationDao
    abstract fun waterDao(): WaterDao
    abstract fun foodDao(): FoodDao
    abstract fun studyDao(): StudyDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun sleepDao(): SleepDao
    abstract fun taskDao(): TaskDao
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var instance: AuraDatabase? = null

        fun get(context: Context): AuraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuraDatabase::class.java,
                    "aura.db",
                ).build().also { instance = it }
            }
    }
}
