package com.aura.feature.wellness

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.core.common.DailyMetrics
import com.aura.core.common.ExerciseLogItem
import com.aura.core.common.FoodLogItem
import com.aura.core.common.HydrationSettings
import com.aura.core.common.Scoring
import com.aura.core.common.SleepLogItem
import com.aura.core.common.TimeUtils
import com.aura.core.common.WaterLogItem
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.GradientProgressBar
import com.aura.core.designsystem.ScoreRing
import com.aura.core.designsystem.SecondaryButton
import com.aura.core.designsystem.SectionHeader
import java.util.Locale

@Composable
fun WellnessScreen(
    name: String,
    metrics: DailyMetrics,
    hydration: HydrationSettings,
    foodLogs: List<FoodLogItem>,
    waterLogs: List<WaterLogItem>,
    exerciseLogs: List<ExerciseLogItem>,
    sleepLogs: List<SleepLogItem>,
    notice: String?,
    onAddWater: (Double) -> Unit,
    onOpenFood: () -> Unit,
    onOpenHydration: () -> Unit,
    onOpenExercise: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenLearning: () -> Unit,
    onOpenResearch: () -> Unit,
) {
    val extras = AuraTheme.extras
    val firstName = name.trim().ifBlank { "there" }.split(" ").first()
    val wellnessScore = rememberWellness(metrics)
    val waterProgress = if (metrics.effectiveWaterGoalMl > 0) (metrics.waterMl / metrics.effectiveWaterGoalMl).toFloat().coerceIn(0f, 1f) else 0f
    val activityProgress = (metrics.exerciseMinutes / (150.0 / 7.0)).toFloat().coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 112.dp)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text("Wellness", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text("Welcome back, $firstName. Small steps count.", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                }
            }

            if (notice != null) {
                item {
                    GlassCard(corner = 18.dp, padding = 12.dp) {
                        Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber)
                    }
                }
            }

            item {
                GlassCard(corner = 28.dp, padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreRing(
                            score = wellnessScore,
                            label = Scoring.label(wellnessScore),
                            segmented = false,
                            size = 138.dp,
                            strokeWidth = 13.dp,
                            scoreTextSize = 32.sp,
                            caption = null,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily wellness score", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text("Hydration, food, movement and sleep, based only on today's logs.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                            Spacer(Modifier.height(10.dp))
                            MiniProgress("Hydration", waterProgress, extras.blue)
                            Spacer(Modifier.height(6.dp))
                            MiniProgress("Activity", activityProgress, extras.mint)
                        }
                    }
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hydration", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${formatAmount(metrics.waterMl)} / ${formatAmount(metrics.effectiveWaterGoalMl)} ml today",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.blue,
                            )
                        }
                        AuraChip("Details", selected = false, onClick = onOpenHydration, accent = extras.blue)
                    }
                    Spacer(Modifier.height(10.dp))
                    GradientProgressBar(progress = waterProgress, height = 10.dp, colors = listOf(extras.blue, extras.mint))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "+ ${formatAmount(hydration.glassMl)} ml glass",
                            onClick = { onAddWater(hydration.glassMl) },
                            modifier = Modifier.weight(1f),
                            accent = extras.blue,
                        )
                        SecondaryButton(
                            text = "+ 500 ml",
                            onClick = { onAddWater(500.0) },
                            modifier = Modifier.weight(1f),
                            accent = extras.mint,
                        )
                    }
                    metrics.fluidRestrictionMl?.let { limit ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Clinician-set daily limit: ${formatAmount(limit)} ml. It overrides your goal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.amber,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("No universal water target. You choose the goal, and AURA never pushes excessive intake.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Nutrition", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (metrics.foodEntries == 0) {
                                Text("No meals logged yet", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                            } else {
                                Text(
                                    "${metrics.calories.toInt()} kcal · ${String.format(Locale.US, "%.0f", metrics.proteinG)} g protein",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extras.pink,
                                )
                            }
                        }
                        AuraChip("Add meal", selected = false, onClick = onOpenFood, accent = extras.pink)
                    }
                    if (metrics.foodEntries > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MacroPill("Carbs ${String.format(Locale.US, "%.0f", metrics.carbsG)} g", Modifier.weight(1f))
                            MacroPill("Fat ${String.format(Locale.US, "%.0f", metrics.fatG)} g", Modifier.weight(1f))
                            MacroPill("Fibre ${String.format(Locale.US, "%.0f", metrics.fibreG)} g", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        foodLogs.take(2).forEach { log ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${log.quantity.clean()} × ${log.foodName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${log.calories.toInt()} kcal", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Nutrition values are estimates, not exact measurements.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GlassCard(modifier = Modifier.weight(1f), corner = 22.dp, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Movement", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            AuraChip("Log", selected = false, onClick = onOpenExercise, accent = extras.mint)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("${metrics.exerciseMinutes} min", style = MaterialTheme.typography.headlineMedium, color = extras.mint)
                        Text(if (metrics.exerciseEntries == 0) "Nothing logged yet today" else "logged today", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                    }
                    GlassCard(modifier = Modifier.weight(1f), corner = 22.dp, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Sleep", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            AuraChip("Log", selected = false, onClick = onOpenSleep, accent = extras.violet)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (metrics.sleepEntries > 0) String.format(Locale.US, "%.1f h", metrics.sleepMinutes / 60.0) else "—",
                            style = MaterialTheme.typography.headlineMedium,
                            color = extras.violet,
                        )
                        Text(
                            if (metrics.sleepEntries > 0) "logged today · self-report" else "No sleep logged yet",
                            style = MaterialTheme.typography.bodySmall, color = extras.muted,
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Explore")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ExploreTile("Food catalogue", "63 regional dishes", extras.pink, Modifier.weight(1f), onOpenFood)
                    ExploreTile("Hydration", "Goal, glass size, limits", extras.blue, Modifier.weight(1f), onOpenHydration)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ExploreTile("Exercise", "Move in a way that fits", extras.mint, Modifier.weight(1f), onOpenExercise)
                    ExploreTile("Sleep", "Duration and quality", extras.violet, Modifier.weight(1f), onOpenSleep)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ExploreTile("Schedule", "Tasks and reminders", extras.amber, Modifier.weight(1f), onOpenSchedule)
                    ExploreTile("Learning", "Study sessions and goals", extras.coral, Modifier.weight(1f), onOpenLearning)
                }
            }
            item {
                ExploreTile("Research", "Web answers with source links", extras.blue, Modifier.fillMaxWidth(), onOpenResearch)
            }

            if (waterLogs.isEmpty() && exerciseLogs.isEmpty() && sleepLogs.isEmpty()) {
                item {
                    EmptyState("A quiet start", "Log water, a meal, movement or sleep and your wellness view will fill in. Missing data never counts against you.")
                }
            }
        }
    }
}

@Composable
private fun rememberWellness(metrics: DailyMetrics): Double {
    val s = metrics.scores
    return ((0.20 * s.hydration + 0.25 * s.nutrition + 0.20 * s.activity + 0.25 * s.sleep) / 0.90 * 10.0).let { Math.round(it) / 10.0 }
}

@Composable
private fun MiniProgress(label: String, progress: Float, color: Color) {
    val extras = AuraTheme.extras
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = extras.muted, modifier = Modifier.weight(1f))
            Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(Modifier.height(4.dp))
        GradientProgressBar(progress = progress, height = 6.dp, colors = listOf(color, color.copy(alpha = 0.55f)))
    }
}

@Composable
private fun MacroPill(text: String, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(extras.glassTop)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun ExploreTile(title: String, caption: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val extras = AuraTheme.extras
    GlassCard(modifier = modifier, onClick = onClick, corner = 20.dp, padding = 14.dp) {
        Box(modifier = Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(accent))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = extras.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatAmount(ml: Double): String = if (ml % 1.0 == 0.0) ml.toInt().toString() else String.format(Locale.US, "%.0f", ml)
private fun Double.clean(): String = if (this % 1.0 == 0.0) this.toInt().toString() else String.format(Locale.US, "%.1f", this)
