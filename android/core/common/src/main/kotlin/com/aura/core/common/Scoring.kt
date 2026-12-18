package com.aura.core.common

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Transparent balance scores that match the backend daily summary.
 * Missing logs produce 0 and are never treated as proof of inactivity.
 */
object Scoring {
    fun clamp(value: Double): Double = if (value.isNaN()) 0.0 else value.coerceIn(0.0, 100.0)

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    private fun durationScore(minutes: Int, target: Double): Double =
        if (minutes <= 0) 0.0 else round1(clamp(minutes / target * 100.0))

    fun compute(
        waterMl: Double,
        effectiveWaterGoalMl: Double,
        foodEntries: Int,
        calories: Double,
        proteinG: Double,
        fibreG: Double,
        exerciseMinutes: Int,
        sleepEntries: Int,
        sleepMinutes: Int,
        sleepQuality: Double?,
        studyMinutes: Int,
    ): ScoreBreakdown {
        val hydration = if (effectiveWaterGoalMl > 0) round1(clamp(waterMl / effectiveWaterGoalMl * 100.0)) else 0.0
        val nutrition = if (foodEntries == 0) 0.0 else {
            val proteinPart = clamp(proteinG / 60.0 * 100.0)
            val fibrePart = clamp(fibreG / 25.0 * 100.0)
            val caloriePart = when {
                calories < 1200.0 -> clamp(calories / 1200.0 * 100.0)
                calories <= 2500.0 -> 100.0
                else -> clamp(100.0 - (calories - 2500.0) / 10.0)
            }
            round1(0.45 * proteinPart + 0.25 * fibrePart + 0.30 * caloriePart)
        }
        val activity = durationScore(exerciseMinutes, 150.0 / 7.0)
        val sleep = if (sleepEntries == 0) 0.0 else {
            val factor = if (sleepMinutes in 420..540) 100.0 else clamp(100.0 - abs(sleepMinutes - 480.0) / 4.8)
            val quality = sleepQuality ?: 3.0
            round1(0.8 * factor + 0.2 * (quality / 5.0 * 100.0))
        }
        val learning = durationScore(studyMinutes, 60.0)
        val life = round1(
            0.20 * hydration + 0.25 * nutrition + 0.20 * activity + 0.25 * sleep + 0.10 * learning
        )
        return ScoreBreakdown(hydration, nutrition, activity, sleep, learning, life)
    }

    fun label(score: Double): String = when {
        score >= 85.0 -> "Great"
        score >= 65.0 -> "Good"
        score >= 40.0 -> "Building"
        score > 0.0 -> "Starting"
        else -> "No data yet"
    }
}
