package com.aura.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM local_profile WHERE id = 1")
    fun observe(): Flow<LocalProfileEntity?>

    @Query("SELECT * FROM local_profile WHERE id = 1")
    suspend fun get(): LocalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: LocalProfileEntity)
}

@Dao
interface HydrationDao {
    @Query("SELECT * FROM hydration_prefs WHERE id = 1")
    fun observe(): Flow<HydrationPrefsEntity?>

    @Query("SELECT * FROM hydration_prefs WHERE id = 1")
    suspend fun get(): HydrationPrefsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(prefs: HydrationPrefsEntity)
}

@Dao
interface WaterDao {
    @Query("SELECT * FROM water_logs WHERE loggedAt >= :start AND loggedAt < :end ORDER BY loggedAt DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<WaterLogEntity>>

    @Query("SELECT * FROM water_logs WHERE synced = 0 ORDER BY loggedAt ASC")
    suspend fun pending(): List<WaterLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: WaterLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: WaterLogEntity): Long

    @Query("UPDATE water_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM food_logs WHERE loggedAt >= :start AND loggedAt < :end ORDER BY loggedAt DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<FoodLogEntity>>

    @Query("SELECT * FROM food_logs WHERE synced = 0 ORDER BY loggedAt ASC")
    suspend fun pending(): List<FoodLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FoodLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: FoodLogEntity): Long

    @Query("UPDATE food_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM learning_sessions WHERE studiedAt >= :start AND studiedAt < :end ORDER BY studiedAt DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM learning_sessions WHERE synced = 0 ORDER BY studiedAt ASC")
    suspend fun pending(): List<StudySessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: StudySessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: StudySessionEntity): Long

    @Query("UPDATE learning_sessions SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercise_logs WHERE loggedAt >= :start AND loggedAt < :end ORDER BY loggedAt DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<ExerciseLogEntity>>

    @Query("SELECT * FROM exercise_logs WHERE synced = 0 ORDER BY loggedAt ASC")
    suspend fun pending(): List<ExerciseLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ExerciseLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: ExerciseLogEntity): Long

    @Query("UPDATE exercise_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface SleepDao {
    @Query("SELECT * FROM sleep_logs WHERE loggedAt >= :start AND loggedAt < :end ORDER BY loggedAt DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<SleepLogEntity>>

    @Query("SELECT * FROM sleep_logs WHERE loggedAt < :end ORDER BY loggedAt DESC LIMIT :limit")
    fun observeRecent(end: Long, limit: Int): Flow<List<SleepLogEntity>>

    @Query("SELECT * FROM sleep_logs WHERE synced = 0 ORDER BY loggedAt ASC")
    suspend fun pending(): List<SleepLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SleepLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: SleepLogEntity): Long

    @Query("UPDATE sleep_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY CASE WHEN status = 'pending' THEN 0 ELSE 1 END, CASE WHEN dueAt IS NULL THEN 1 ELSE 0 END, dueAt ASC, createdAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE synced = 0")
    suspend fun pending(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(task: TaskEntity): Long

    @Query("UPDATE tasks SET status = 'done', completedAt = :completedAt, synced = 0 WHERE id = :id AND status = 'pending'")
    suspend fun markDone(id: String, completedAt: Long)

    @Query("UPDATE tasks SET status = 'done', completedAt = :completedAt, synced = 1 WHERE LOWER(title) = LOWER(:title) AND status = 'pending'")
    suspend fun completeByTitleSynced(title: String, completedAt: Long)

    @Query("UPDATE tasks SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC LIMIT 200")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}
