package com.aura.core.database

import com.aura.core.common.AuthUser
import com.aura.core.common.CatalogFood
import com.aura.core.common.ChatMessage
import com.aura.core.common.DailyMetrics
import com.aura.core.common.ExerciseLogItem
import com.aura.core.common.FoodLogItem
import com.aura.core.common.HydrationSettings
import com.aura.core.common.ScoreBreakdown
import com.aura.core.common.Scoring
import com.aura.core.common.SleepLogItem
import com.aura.core.common.StudyLogItem
import com.aura.core.common.TaskItem
import com.aura.core.common.WaterLogItem
import java.time.Instant
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AuraRepository(private val db: AuraDatabase) {
    private val profileDao = db.profileDao()
    private val hydrationDao = db.hydrationDao()
    private val waterDao = db.waterDao()
    private val foodDao = db.foodDao()
    private val studyDao = db.studyDao()
    private val exerciseDao = db.exerciseDao()
    private val sleepDao = db.sleepDao()
    private val taskDao = db.taskDao()
    private val chatDao = db.chatDao()

    val profile: Flow<LocalProfileEntity?> = profileDao.observe()
    val hydrationPrefs: Flow<HydrationPrefsEntity?> = hydrationDao.observe()
    val tasks: Flow<List<TaskItem>> = taskDao.observeAll().map { list -> list.map { it.toItem() } }
    val chat: Flow<List<ChatMessage>> = chatDao.observeAll().map { list ->
        list.map { ChatMessage(it.id, it.role, it.content, it.timestamp, it.mode, it.notice) }
    }

    suspend fun ensureDefaults() {
        if (profileDao.get() == null) profileDao.upsert(LocalProfileEntity())
        if (hydrationDao.get() == null) hydrationDao.upsert(HydrationPrefsEntity())
    }

    suspend fun currentProfile(): LocalProfileEntity = profileDao.get() ?: LocalProfileEntity()
    suspend fun currentHydration(): HydrationPrefsEntity = hydrationDao.get() ?: HydrationPrefsEntity()
    suspend fun updateProfile(transform: (LocalProfileEntity) -> LocalProfileEntity) {
        profileDao.upsert(transform(currentProfile()))
    }
    suspend fun updateHydration(transform: (HydrationPrefsEntity) -> HydrationPrefsEntity) {
        hydrationDao.upsert(transform(currentHydration()))
    }

    fun observeHydrationSettings(): Flow<HydrationSettings> = hydrationDao.observe().map { entity ->
        val p = entity ?: HydrationPrefsEntity()
        HydrationSettings(p.dailyGoalMl, p.glassMl, p.fluidRestrictionMl, p.remindersEnabled, p.quietStart, p.quietEnd)
    }

    fun observeWater(start: Long, end: Long): Flow<List<WaterLogItem>> =
        waterDao.observeBetween(start, end).map { list ->
            list.map { WaterLogItem(it.id, it.amountMl, it.loggedAt, it.source) }
        }

    fun observeFood(start: Long, end: Long): Flow<List<FoodLogItem>> =
        foodDao.observeBetween(start, end).map { list ->
            list.map {
                FoodLogItem(
                    it.id, it.foodItemId, it.foodName, it.mealType, it.quantity, it.calories,
                    it.proteinG, it.carbsG, it.fatG, it.fibreG, it.loggedAt, it.source, it.confidence,
                )
            }
        }

    fun observeStudy(start: Long, end: Long): Flow<List<StudyLogItem>> =
        studyDao.observeBetween(start, end).map { list ->
            list.map { StudyLogItem(it.id, it.subject, it.topic, it.durationMin, it.studiedAt) }
        }

    fun observeExercise(start: Long, end: Long): Flow<List<ExerciseLogItem>> =
        exerciseDao.observeBetween(start, end).map { list ->
            list.map { ExerciseLogItem(it.id, it.activityType, it.durationMin, it.intensity, it.loggedAt) }
        }

    fun observeSleep(start: Long, end: Long): Flow<List<SleepLogItem>> =
        sleepDao.observeBetween(start, end).map { list ->
            list.map { SleepLogItem(it.id, it.durationMin, it.quality, it.loggedAt) }
        }

    fun observeRecentSleep(end: Long, limit: Int = 14): Flow<List<SleepLogItem>> =
        sleepDao.observeRecent(end, limit).map { list ->
            list.map { SleepLogItem(it.id, it.durationMin, it.quality, it.loggedAt) }
        }

    fun metricsFrom(
        water: List<WaterLogItem>,
        food: List<FoodLogItem>,
        weekStudy: List<StudyLogItem>,
        weekExercise: List<ExerciseLogItem>,
        sleep: List<SleepLogItem>,
        tasks: List<TaskItem>,
        hydration: HydrationSettings,
        todayStart: Long,
        todayEnd: Long,
    ): DailyMetrics {
        val todayStudy = weekStudy.filter { it.studiedAt in todayStart until todayEnd }
        val todayExercise = weekExercise.filter { it.loggedAt in todayStart until todayEnd }
        val waterMl = water.sumOf { it.amountMl }
        val effectiveGoal = hydration.fluidRestrictionMl?.let { minOf(hydration.dailyGoalMl, it) } ?: hydration.dailyGoalMl
        val calories = food.sumOf { it.calories }
        val protein = food.sumOf { it.proteinG }
        val carbs = food.sumOf { it.carbsG }
        val fat = food.sumOf { it.fatG }
        val fibre = food.sumOf { it.fibreG }
        val studyMinutes = todayStudy.sumOf { it.durationMin }
        val exerciseMinutes = todayExercise.sumOf { it.durationMin }
        val sleepMinutes = sleep.sumOf { it.durationMin }
        val qualityValues = sleep.mapNotNull { it.quality }
        val qualityAvg = if (qualityValues.isEmpty()) null else qualityValues.average()
        val scores: ScoreBreakdown = Scoring.compute(
            waterMl = waterMl, effectiveWaterGoalMl = effectiveGoal, foodEntries = food.size,
            calories = calories, proteinG = protein, fibreG = fibre, exerciseMinutes = exerciseMinutes,
            sleepEntries = sleep.size, sleepMinutes = sleepMinutes, sleepQuality = qualityAvg,
            studyMinutes = studyMinutes,
        )
        return DailyMetrics(
            waterMl = round1(waterMl), waterGoalMl = hydration.dailyGoalMl, effectiveWaterGoalMl = effectiveGoal,
            fluidRestrictionMl = hydration.fluidRestrictionMl, waterEntries = water.size,
            calories = round1(calories), proteinG = round1(protein), carbsG = round1(carbs), fatG = round1(fat),
            fibreG = round1(fibre), foodEntries = food.size, studyMinutes = studyMinutes, studyEntries = todayStudy.size,
            exerciseMinutes = exerciseMinutes, exerciseEntries = todayExercise.size, sleepMinutes = sleepMinutes,
            sleepEntries = sleep.size, sleepQualityAvg = qualityAvg,
            pendingTasks = tasks.count { it.status == "pending" },
            doneTasksToday = tasks.count { it.status == "done" && (it.completedAt ?: 0L) in todayStart until todayEnd },
            scores = scores,
        )
    }

    // ---- Local writes (offline-first, synced = false) ----

    suspend fun addWater(amountMl: Double, source: String = "manual", loggedAt: Long = System.currentTimeMillis(), synced: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        waterDao.insert(WaterLogEntity(id, amountMl, loggedAt, source, synced))
        return id
    }

    suspend fun addFood(
        food: CatalogFood,
        quantity: Double,
        mealType: String,
        source: String = "manual",
        loggedAt: Long = System.currentTimeMillis(),
        synced: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        val r = { value: Double -> (value * quantity * 10.0).roundToInt() / 10.0 }
        foodDao.insert(
            FoodLogEntity(
                id = id, foodItemId = food.id, foodName = food.name, mealType = mealType, quantity = quantity,
                servingGrams = round1(food.servingGrams * quantity), calories = r(food.calories),
                proteinG = r(food.proteinG), carbsG = r(food.carbsG), fatG = r(food.fatG), fibreG = r(food.fibreG),
                loggedAt = loggedAt, source = source, confidence = "estimate", notes = null, synced = synced,
            )
        )
        return id
    }

    suspend fun addFoodRaw(
        foodItemId: String?, foodName: String, mealType: String, quantity: Double, servingGrams: Double?,
        calories: Double, proteinG: Double, carbsG: Double, fatG: Double, fibreG: Double,
        loggedAt: Long, source: String, confidence: String = "estimate", synced: Boolean = true,
    ): String {
        val id = UUID.randomUUID().toString()
        foodDao.insert(
            FoodLogEntity(id, foodItemId, foodName, mealType, quantity, servingGrams, calories, proteinG, carbsG,
                fatG, fibreG, loggedAt, source, confidence, null, synced)
        )
        return id
    }

    suspend fun addStudy(subject: String, topic: String?, durationMin: Int, studiedAt: Long = System.currentTimeMillis(), synced: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        studyDao.insert(StudySessionEntity(id, subject, topic, durationMin, null, studiedAt, synced))
        return id
    }

    suspend fun addExercise(activityType: String, durationMin: Int, intensity: String = "moderate", loggedAt: Long = System.currentTimeMillis(), synced: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        exerciseDao.insert(ExerciseLogEntity(id, activityType, durationMin, intensity, null, loggedAt, synced))
        return id
    }

    suspend fun addSleep(durationMin: Int, quality: Int? = null, loggedAt: Long = System.currentTimeMillis(), source: String = "manual", synced: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        sleepDao.insert(SleepLogEntity(id, null, null, durationMin, quality, source, null, loggedAt, synced))
        return id
    }

    suspend fun addTask(
        title: String, dueAt: Long? = null, priority: String = "normal",
        source: String = "manual", createdAt: Long = System.currentTimeMillis(), synced: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        taskDao.upsert(TaskEntity(id, title.trim(), null, priority, "pending", dueAt, null, source, createdAt, synced))
        return id
    }

    suspend fun completeTask(id: String, completedAt: Long = System.currentTimeMillis()) {
        taskDao.markDone(id, completedAt)
    }

    suspend fun completeTaskByTitleSynced(title: String, completedAt: Long = System.currentTimeMillis()) {
        taskDao.completeByTitleSynced(title, completedAt)
    }

    suspend fun addChat(id: String, role: String, content: String, timestamp: Long, mode: String? = null, notice: String? = null) {
        chatDao.insert(ChatMessageEntity(id, role, content, timestamp, mode, notice))
    }

    suspend fun clearChat() = chatDao.clear()

    // ---- Restore records saved on the server (existing local rows are kept) ----

    suspend fun mergeWater(id: String, amountMl: Double, loggedAt: Long, source: String): Boolean =
        waterDao.insertIgnore(WaterLogEntity(id, amountMl, loggedAt, source, synced = true)) != -1L

    suspend fun mergeFood(
        id: String, foodItemId: String?, foodName: String, mealType: String, quantity: Double,
        servingGrams: Double?, calories: Double, proteinG: Double, carbsG: Double, fatG: Double, fibreG: Double,
        loggedAt: Long, source: String, confidence: String, notes: String?,
    ): Boolean = foodDao.insertIgnore(
        FoodLogEntity(id, foodItemId, foodName, mealType, quantity, servingGrams, calories, proteinG, carbsG,
            fatG, fibreG, loggedAt, source, confidence, notes, synced = true)
    ) != -1L

    suspend fun mergeStudy(
        id: String, subject: String, topic: String?, durationMin: Int, notes: String?, studiedAt: Long,
    ): Boolean = studyDao.insertIgnore(StudySessionEntity(id, subject, topic, durationMin, notes, studiedAt, synced = true)) != -1L

    suspend fun mergeExercise(
        id: String, activityType: String, durationMin: Int, intensity: String, notes: String?, loggedAt: Long,
    ): Boolean = exerciseDao.insertIgnore(
        ExerciseLogEntity(id, activityType, durationMin, intensity, notes, loggedAt, synced = true)
    ) != -1L

    suspend fun mergeSleep(
        id: String, sleepStart: Long?, wakeTime: Long?, durationMin: Int, quality: Int?, source: String,
        notes: String?, loggedAt: Long,
    ): Boolean = sleepDao.insertIgnore(
        SleepLogEntity(id, sleepStart, wakeTime, durationMin, quality, source, notes, loggedAt, synced = true)
    ) != -1L

    suspend fun mergeTask(
        id: String, title: String, notes: String?, priority: String, status: String, dueAt: Long?,
        completedAt: Long?, source: String,
    ): Boolean = taskDao.insertIgnore(
        TaskEntity(id, title, notes, priority, status, dueAt, completedAt, source, System.currentTimeMillis(), synced = true)
    ) != -1L

    // ---- Sync queue ----

    suspend fun pendingSyncItems(): List<PendingSyncItem> {
        val items = mutableListOf<PendingSyncItem>()
        waterDao.pending().forEach { w ->
            items += PendingSyncItem("water_logs", w.id, mapOf(
                "amount_ml" to w.amountMl, "logged_at" to iso(w.loggedAt), "source" to w.source,
            ))
        }
        foodDao.pending().forEach { f ->
            items += PendingSyncItem("food_logs", f.id, mapOf(
                "food_item_id" to f.foodItemId, "food_name" to f.foodName, "meal_type" to f.mealType,
                "quantity" to f.quantity, "serving_grams" to f.servingGrams, "calories" to f.calories,
                "protein_g" to f.proteinG, "carbs_g" to f.carbsG, "fat_g" to f.fatG, "fibre_g" to f.fibreG,
                "logged_at" to iso(f.loggedAt), "source" to f.source, "confidence" to f.confidence, "notes" to f.notes,
            ))
        }
        studyDao.pending().forEach { s ->
            items += PendingSyncItem("learning_sessions", s.id, mapOf(
                "subject" to s.subject, "topic" to s.topic, "duration_min" to s.durationMin,
                "notes" to s.notes, "studied_at" to iso(s.studiedAt),
            ))
        }
        exerciseDao.pending().forEach { e ->
            items += PendingSyncItem("exercise_logs", e.id, mapOf(
                "activity_type" to e.activityType, "duration_min" to e.durationMin, "intensity" to e.intensity,
                "notes" to e.notes, "logged_at" to iso(e.loggedAt),
            ))
        }
        sleepDao.pending().forEach { s ->
            items += PendingSyncItem("sleep_logs", s.id, mapOf(
                "sleep_start" to s.sleepStart?.let(::iso), "wake_time" to s.wakeTime?.let(::iso),
                "duration_min" to s.durationMin, "quality" to s.quality, "source" to s.source,
                "notes" to s.notes, "logged_at" to iso(s.loggedAt),
            ))
        }
        taskDao.pending().forEach { t ->
            items += PendingSyncItem("tasks", t.id, mapOf(
                "title" to t.title, "notes" to t.notes, "priority" to t.priority, "status" to t.status,
                "due_at" to t.dueAt?.let(::iso), "completed_at" to t.completedAt?.let(::iso), "source" to t.source,
            ))
        }
        return items
    }

    suspend fun markSynced(receipts: List<SyncReceipt>) {
        receipts.filter { it.synced }.forEach { receipt ->
            when (receipt.table) {
                "water_logs" -> waterDao.markSynced(listOf(receipt.clientId))
                "food_logs" -> foodDao.markSynced(listOf(receipt.clientId))
                "learning_sessions" -> studyDao.markSynced(listOf(receipt.clientId))
                "exercise_logs" -> exerciseDao.markSynced(listOf(receipt.clientId))
                "sleep_logs" -> sleepDao.markSynced(listOf(receipt.clientId))
                "tasks" -> taskDao.markSynced(listOf(receipt.clientId))
            }
        }
    }

    private fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    private fun TaskEntity.toItem() = TaskItem(id, title, status, priority, dueAt, completedAt, createdAt)
}
