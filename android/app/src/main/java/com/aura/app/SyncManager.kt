package com.aura.app

import com.aura.core.database.AuraRepository
import com.aura.core.database.PendingSyncItem
import com.aura.core.network.ApiException
import com.aura.core.network.AuraApiClient
import com.aura.core.network.PulledSyncItem
import com.aura.core.security.TokenStore
import java.time.OffsetDateTime
import org.json.JSONObject

data class SyncOutcome(
    val message: String,
    val success: Boolean,
    val unauthorized: Boolean = false,
    val synced: Int = 0,
)

/**
 * Two-way sync for the authenticated user: pushes local pending records in batches,
 * then pulls records saved on the server and adds any missing ones locally.
 */
class SyncManager(
    private val repository: AuraRepository,
    private val apiClient: AuraApiClient,
    private val tokenStore: TokenStore,
) {
    suspend fun syncNow(): SyncOutcome {
        tokenStore.getToken() ?: return SyncOutcome("Sign in to sync your records.", success = false, unauthorized = true)
        val profile = repository.currentProfile()
        apiClient.setBaseUrl(profile.serverUrl)
        return try {
            val pending = repository.pendingSyncItems()
            var synced = 0
            var rejected = 0
            pending.chunked(MAX_BATCH).forEach { batch ->
                val result = apiClient.pushSync(batch)
                repository.markSynced(result.receipts)
                synced += result.synced
                rejected += result.rejected
            }

            var restoreNote: String? = null
            val restored = try {
                pullAndMerge()
            } catch (error: ApiException) {
                if (error.statusCode == 401) throw error
                restoreNote = "Could not check server records this time."
                0
            }

            repository.updateProfile { it.copy(lastSyncAt = System.currentTimeMillis()) }
            val parts = mutableListOf<String>()
            if (synced > 0 || rejected > 0) {
                parts += if (rejected > 0) {
                    "Synced $synced item(s). $rejected item(s) were rejected by the server."
                } else {
                    "Synced $synced item(s)."
                }
            }
            if (restored > 0) parts += "Restored $restored record(s) from the server."
            if (restoreNote != null) parts += restoreNote
            if (parts.isEmpty()) parts += "Everything is synced."
            SyncOutcome(parts.joinToString(" "), success = true, synced = synced)
        } catch (error: ApiException) {
            if (error.statusCode == 401) {
                SyncOutcome("Session expired. Sign in again in Settings.", success = false, unauthorized = true)
            } else {
                SyncOutcome(error.message, success = false)
            }
        }
    }

    private suspend fun pullAndMerge(): Int {
        val items = apiClient.pullSync()
        var restored = 0
        for (item in items) {
            if (mergeItem(item)) restored += 1
        }
        return restored
    }

    private suspend fun mergeItem(item: PulledSyncItem): Boolean {
        val data = item.data
        return when (item.table) {
            "water_logs" -> {
                val loggedAt = parseTime(data.optString("logged_at")) ?: return false
                val amount = data.optDouble("amount_ml", 0.0)
                if (amount <= 0.0) return false
                repository.mergeWater(item.clientId, amount, loggedAt, data.optString("source", "manual").ifBlank { "manual" })
            }
            "food_logs" -> {
                val loggedAt = parseTime(data.optString("logged_at")) ?: return false
                val name = data.optString("food_name").trim()
                if (name.isEmpty()) return false
                repository.mergeFood(
                    id = item.clientId,
                    foodItemId = data.nullableString("food_item_id"),
                    foodName = name.take(120),
                    mealType = data.optString("meal_type", "snack").takeIf { it in MEALS } ?: "snack",
                    quantity = data.optDouble("quantity", 1.0).coerceIn(0.01, 100.0),
                    servingGrams = data.optDouble("serving_grams", 0.0).takeIf { !data.isNull("serving_grams") },
                    calories = data.optDouble("calories", 0.0).coerceAtLeast(0.0),
                    proteinG = data.optDouble("protein_g", 0.0).coerceAtLeast(0.0),
                    carbsG = data.optDouble("carbs_g", 0.0).coerceAtLeast(0.0),
                    fatG = data.optDouble("fat_g", 0.0).coerceAtLeast(0.0),
                    fibreG = data.optDouble("fibre_g", 0.0).coerceAtLeast(0.0),
                    loggedAt = loggedAt,
                    source = data.optString("source", "manual").ifBlank { "manual" },
                    confidence = data.optString("confidence", "estimate").ifBlank { "estimate" },
                    notes = data.nullableString("notes"),
                )
            }
            "learning_sessions" -> {
                val studiedAt = parseTime(data.optString("studied_at")) ?: return false
                val subject = data.optString("subject").trim()
                val minutes = data.optInt("duration_min", 0)
                if (subject.isEmpty() || minutes !in 1..720) return false
                repository.mergeStudy(
                    item.clientId, subject.take(80), data.nullableString("topic"), minutes,
                    data.nullableString("notes"), studiedAt,
                )
            }
            "exercise_logs" -> {
                val loggedAt = parseTime(data.optString("logged_at")) ?: return false
                val type = data.optString("activity_type").trim()
                val minutes = data.optInt("duration_min", 0)
                if (type.isEmpty() || minutes !in 1..600) return false
                repository.mergeExercise(
                    item.clientId, type.take(40), minutes,
                    data.optString("intensity", "moderate").takeIf { it in INTENSITIES } ?: "moderate",
                    data.nullableString("notes"), loggedAt,
                )
            }
            "sleep_logs" -> {
                val loggedAt = parseTime(data.optString("logged_at")) ?: return false
                val minutes = data.optInt("duration_min", 0)
                if (minutes !in 30..960) return false
                val quality = if (data.isNull("quality") || !data.has("quality")) null else data.optInt("quality").takeIf { it in 1..5 }
                repository.mergeSleep(
                    item.clientId,
                    parseTime(data.optString("sleep_start")),
                    parseTime(data.optString("wake_time")),
                    minutes, quality,
                    data.optString("source", "manual").ifBlank { "manual" },
                    data.nullableString("notes"), loggedAt,
                )
            }
            "tasks" -> {
                val title = data.optString("title").trim()
                if (title.isEmpty()) return false
                repository.mergeTask(
                    id = item.clientId,
                    title = title.take(160),
                    notes = data.nullableString("notes"),
                    priority = data.optString("priority", "normal").takeIf { it in setOf("low", "normal", "high") } ?: "normal",
                    status = data.optString("status", "pending").takeIf { it in setOf("pending", "done") } ?: "pending",
                    dueAt = parseTime(data.optString("due_at")),
                    completedAt = parseTime(data.optString("completed_at")),
                    source = data.optString("source", "manual").ifBlank { "manual" },
                )
            }
            else -> false
        }
    }

    private fun JSONObject.nullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() }
    }

    private fun parseTime(value: String?): Long? {
        if (value.isNullOrBlank() || value == "null") return null
        return try {
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_BATCH = 100
        val MEALS = setOf("breakfast", "lunch", "dinner", "snack")
        val INTENSITIES = setOf("light", "moderate", "vigorous")
    }
}
