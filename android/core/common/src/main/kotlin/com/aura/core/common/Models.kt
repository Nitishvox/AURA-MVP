package com.aura.core.common

/** UI-facing models shared by features. Database entities stay in core:database. */

data class ScoreBreakdown(
    val hydration: Double = 0.0,
    val nutrition: Double = 0.0,
    val activity: Double = 0.0,
    val sleep: Double = 0.0,
    val learning: Double = 0.0,
    val life: Double = 0.0,
)

data class DailyMetrics(
    val waterMl: Double = 0.0,
    val waterGoalMl: Double = 2000.0,
    val effectiveWaterGoalMl: Double = 2000.0,
    val fluidRestrictionMl: Double? = null,
    val waterEntries: Int = 0,
    val calories: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fibreG: Double = 0.0,
    val foodEntries: Int = 0,
    val studyMinutes: Int = 0,
    val studyEntries: Int = 0,
    val exerciseMinutes: Int = 0,
    val exerciseEntries: Int = 0,
    val sleepMinutes: Int = 0,
    val sleepEntries: Int = 0,
    val sleepQualityAvg: Double? = null,
    val pendingTasks: Int = 0,
    val doneTasksToday: Int = 0,
    val scores: ScoreBreakdown = ScoreBreakdown(),
)

data class TaskItem(
    val id: String,
    val title: String,
    val status: String,
    val priority: String,
    val dueAt: Long?,
    val completedAt: Long?,
    val createdAt: Long,
)

data class WaterLogItem(val id: String, val amountMl: Double, val loggedAt: Long, val source: String)

data class FoodLogItem(
    val id: String,
    val foodItemId: String?,
    val foodName: String,
    val mealType: String,
    val quantity: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fibreG: Double,
    val loggedAt: Long,
    val source: String,
    val confidence: String,
)

data class StudyLogItem(val id: String, val subject: String, val topic: String?, val durationMin: Int, val studiedAt: Long)

data class ExerciseLogItem(val id: String, val activityType: String, val durationMin: Int, val intensity: String, val loggedAt: Long)

data class SleepLogItem(val id: String, val durationMin: Int, val quality: Int?, val loggedAt: Long)

data class HydrationSettings(
    val dailyGoalMl: Double = 2000.0,
    val glassMl: Double = 250.0,
    val fluidRestrictionMl: Double? = null,
    val remindersEnabled: Boolean = false,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
)

data class ChatMessage(
    val id: String,
    val role: String,
    val content: String,
    val timestamp: Long,
    val mode: String? = null,
    val notice: String? = null,
)

data class AuthUser(val id: String, val email: String, val name: String)

data class CredentialInfo(
    val slot: Int,
    val kind: String,
    val provider: String,
    val model: String?,
    val label: String?,
    val hint: String,
    val isActive: Boolean,
    val enabled: Boolean,
    val status: String,
    val lastError: String?,
    val lastTestedAt: String?,
) {
    val displayName: String get() = label?.takeIf { it.isNotBlank() } ?: "$provider · slot $slot"
}

data class ResearchSource(val title: String, val url: String, val snippet: String)

data class CatalogFood(
    val id: String,
    val name: String,
    val category: String,
    val regions: List<String>,
    val aliases: List<String>,
    val regionalNames: Map<String, String>,
    val mealTypes: List<String>,
    val servingUnit: String,
    val servingGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fibreG: Double,
    val source: String,
    val confidence: String,
    val recipe: String? = null,
)

object FoodRegions {
    val all = listOf("Tamil Nadu", "Kerala", "Karnataka", "Andhra Pradesh", "Telangana")
}
