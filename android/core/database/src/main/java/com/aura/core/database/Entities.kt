package com.aura.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "local_profile")
data class LocalProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Alex",
    val onboarded: Boolean = false,
    val themeMode: String = "dark",
    val serverUrl: String = "http://10.0.2.2:8000",
    val lastSyncAt: Long? = null,
)

@Entity(tableName = "hydration_prefs")
data class HydrationPrefsEntity(
    @PrimaryKey val id: Int = 1,
    val dailyGoalMl: Double = 2000.0,
    val glassMl: Double = 250.0,
    val fluidRestrictionMl: Double? = null,
    val remindersEnabled: Boolean = false,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
)

@Entity(tableName = "water_logs", indices = [Index("loggedAt")])
data class WaterLogEntity(
    @PrimaryKey val id: String,
    val amountMl: Double,
    val loggedAt: Long,
    val source: String = "manual",
    val synced: Boolean = false,
)

@Entity(tableName = "food_logs", indices = [Index("loggedAt")])
data class FoodLogEntity(
    @PrimaryKey val id: String,
    val foodItemId: String?,
    val foodName: String,
    val mealType: String,
    val quantity: Double,
    val servingGrams: Double?,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fibreG: Double,
    val loggedAt: Long,
    val source: String = "manual",
    val confidence: String = "estimate",
    val notes: String? = null,
    val synced: Boolean = false,
)

@Entity(tableName = "learning_sessions", indices = [Index("studiedAt")])
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val subject: String,
    val topic: String?,
    val durationMin: Int,
    val notes: String? = null,
    val studiedAt: Long,
    val synced: Boolean = false,
)

@Entity(tableName = "exercise_logs", indices = [Index("loggedAt")])
data class ExerciseLogEntity(
    @PrimaryKey val id: String,
    val activityType: String,
    val durationMin: Int,
    val intensity: String = "moderate",
    val notes: String? = null,
    val loggedAt: Long,
    val synced: Boolean = false,
)

@Entity(tableName = "sleep_logs", indices = [Index("loggedAt")])
data class SleepLogEntity(
    @PrimaryKey val id: String,
    val sleepStart: Long? = null,
    val wakeTime: Long? = null,
    val durationMin: Int,
    val quality: Int? = null,
    val source: String = "manual",
    val notes: String? = null,
    val loggedAt: Long,
    val synced: Boolean = false,
)

@Entity(tableName = "tasks", indices = [Index("status"), Index("dueAt")])
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String? = null,
    val priority: String = "normal",
    val status: String = "pending",
    val dueAt: Long? = null,
    val completedAt: Long? = null,
    val source: String = "manual",
    val createdAt: Long,
    val synced: Boolean = false,
)

@Entity(tableName = "chat_messages", indices = [Index("timestamp")])
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val role: String,
    val content: String,
    val timestamp: Long,
    val mode: String? = null,
    val notice: String? = null,
)
