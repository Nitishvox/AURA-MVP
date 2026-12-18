package com.aura.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aura.core.common.DailyMetrics
import com.aura.core.common.Scoring
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.ScoreBarRow
import com.aura.core.designsystem.ScoreRing
import com.aura.core.designsystem.SectionHeader
import com.aura.core.designsystem.WeeklyBarChart

@Composable
fun ProgressScreen(
    metrics: DailyMetrics,
    weekStudyMinutes: List<Int>,
    weekExerciseMinutes: List<Int>,
    onOpenLearning: () -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val extras = AuraTheme.extras
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 112.dp)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Progress", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text("Your week, not just a score.", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                    }
                    AuraChip("Learning", selected = false, onClick = onOpenLearning, accent = extras.violet)
                }
            }

            item {
                GlassCard(corner = 30.dp, padding = 20.dp) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        ScoreRing(
                            score = metrics.scores.life,
                            label = Scoring.label(metrics.scores.life),
                            segmented = false,
                            size = 210.dp,
                            strokeWidth = 18.dp,
                            caption = "Overall Life Score",
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "A transparent balance score, not a medical measurement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.muted,
                        )
                    }
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Today's breakdown", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(14.dp))
                    ScoreBarRow("Hydration", metrics.scores.hydration, extras.blue)
                    Spacer(Modifier.height(12.dp))
                    ScoreBarRow("Nutrition", metrics.scores.nutrition, extras.pink)
                    Spacer(Modifier.height(12.dp))
                    ScoreBarRow("Activity", metrics.scores.activity, extras.mint)
                    Spacer(Modifier.height(12.dp))
                    ScoreBarRow("Sleep", metrics.scores.sleep, extras.violet)
                    Spacer(Modifier.height(12.dp))
                    ScoreBarRow("Learning", metrics.scores.learning, extras.amber)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Scores use only what you logged today. Missing logs are not proof of inactivity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.muted,
                    )
                }
            }

            item {
                SectionHeader(title = "This week")
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MiniStat("Study", "${weekStudyMinutes.sum()} min", extras.violet, Modifier.weight(1f))
                    MiniStat("Done today", "${metrics.doneTasksToday}", extras.mint, Modifier.weight(1f))
                    MiniStat("Sleep", if (metrics.sleepEntries > 0) String.format(java.util.Locale.US, "%.1f h", metrics.sleepMinutes / 60.0) else "—", extras.amber, Modifier.weight(1f))
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Study minutes", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Weekly focus time", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                        }
                        Text("${weekStudyMinutes.sum()} min", style = MaterialTheme.typography.titleMedium, color = extras.violet)
                    }
                    Spacer(Modifier.height(12.dp))
                    WeeklyBarChart(values = weekStudyMinutes.map { it.toFloat() }, labels = TimeUtils.weekdayLabels(), colors = listOf(extras.violet, extras.blue))
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Movement", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Weekly minutes", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                        }
                        Text("${weekExerciseMinutes.sum()} min", style = MaterialTheme.typography.titleMedium, color = extras.mint)
                    }
                    Spacer(Modifier.height(12.dp))
                    WeeklyBarChart(values = weekExerciseMinutes.map { it.toFloat() }, labels = TimeUtils.weekdayLabels(), colors = listOf(extras.mint, extras.lime))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "WHO general guidance for adults is 150–300 minutes of moderate activity each week, plus strength work on 2 or more days where appropriate. This is not a personal prescription, and rest matters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.muted,
                    )
                }
            }

            item {
                GlassCard(corner = 22.dp, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Task follow-through", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("${metrics.doneTasksToday} done today · ${metrics.pendingTasks} still pending", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                        }
                        AuraChip("Schedule", selected = false, onClick = onOpenSchedule, accent = extras.mint)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    GlassCard(modifier = modifier, corner = 20.dp, padding = 14.dp) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = extras.muted, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent, maxLines = 1)
    }
}
