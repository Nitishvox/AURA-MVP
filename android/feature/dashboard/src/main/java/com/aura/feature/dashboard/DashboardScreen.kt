package com.aura.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.core.common.DailyMetrics
import com.aura.core.common.Scoring
import com.aura.core.common.TaskItem
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.ScoreRing
import com.aura.core.designsystem.ScoreTile
import com.aura.core.designsystem.SectionHeader
import com.aura.core.designsystem.WeeklyBarChart
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    name: String,
    metrics: DailyMetrics,
    tasks: List<TaskItem>,
    weekStudyMinutes: List<Int>,
    glassMl: Double,
    syncLabel: String,
    notice: String?,
    onOpenAssistant: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenWellness: () -> Unit,
    onOpenFood: () -> Unit,
    onAddWater: (Double) -> Unit,
    onAddTask: (String) -> Unit,
    onCompleteTask: (String) -> Unit,
) {
    val extras = AuraTheme.extras
    val hour = remember { LocalTime.now().hour }
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Hello"
    }
    val firstName = name.trim().ifBlank { "there" }.split(" ").first()
    var newTask by rememberSaveable { mutableStateOf("") }
    val pendingTasks = remember(tasks) { tasks.filter { it.status == "pending" } }
    val energyScore = remember(metrics) { (metrics.scores.activity + metrics.scores.sleep) / 2.0 }

    fun submitTask() {
        val title = newTask.trim()
        if (title.isNotEmpty()) {
            onAddTask(title)
            newTask = ""
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 112.dp)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AURA", style = MaterialTheme.typography.labelSmall, color = extras.mint, letterSpacing = 3.sp)
                        Text("$greeting, $firstName!", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text("Here is your day at a glance.", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(extras.mint.copy(alpha = 0.16f))
                                .border(1.dp, extras.mint.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(firstName.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = extras.mint)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(syncLabel, style = MaterialTheme.typography.labelSmall, color = extras.muted)
                    }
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
                GlassCard(onClick = onOpenProgress, corner = 30.dp, padding = 20.dp) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        ScoreRing(
                            score = metrics.scores.life,
                            label = Scoring.label(metrics.scores.life),
                            segmented = true,
                            size = 226.dp,
                            caption = "Overall Life Score",
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Based only on what you logged today. Missing logs are not proof of inactivity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.muted,
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScoreTile("Learning", metrics.scores.learning, Scoring.label(metrics.scores.learning), extras.violet, Modifier.weight(1f))
                        ScoreTile("Nutrition", metrics.scores.nutrition, Scoring.label(metrics.scores.nutrition), extras.pink, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScoreTile("Hydration", metrics.scores.hydration, Scoring.label(metrics.scores.hydration), extras.blue, Modifier.weight(1f))
                        ScoreTile("Energy", energyScore, Scoring.label(energyScore), extras.amber, Modifier.weight(1f))
                    }
                }
            }

            item {
                SectionHeader(title = "Quick log")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickAction("+ Water", Modifier.weight(1f), extras.blue) { onAddWater(glassMl) }
                    QuickAction("+ Meal", Modifier.weight(1f), extras.pink, onOpenFood)
                    QuickAction("Ask AURA", Modifier.weight(1f), extras.violet, onOpenAssistant)
                }
            }

            item {
                GlassCard(corner = 22.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Today's focus", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${pendingTasks.size} pending · ${metrics.doneTasksToday} done today",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.muted,
                            )
                        }
                        AuraChip("View all", selected = false, onClick = onOpenSchedule, accent = extras.violet)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (pendingTasks.isEmpty()) {
                        EmptyState("All clear", "No pending tasks. Add one below or ask AURA to plan your day.")
                    } else {
                        pendingTasks.take(4).forEach { task ->
                            TaskRow(task = task, onComplete = { onCompleteTask(task.id) }, onOpenSchedule = onOpenSchedule)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AuraTextField(
                            value = newTask,
                            onValueChange = { newTask = it },
                            placeholder = "Add a task for today",
                            modifier = Modifier.weight(1f),
                            imeAction = ImeAction.Send,
                            onImeAction = { submitTask() },
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(extras.mint)
                                .clickable { submitTask() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add task", tint = Color(0xFF06131D))
                        }
                    }
                }
            }

            item {
                GlassCard(corner = 22.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Study rhythm", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${weekStudyMinutes.sum()} min this week",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.muted,
                            )
                        }
                        AuraChip("Open", selected = false, onClick = onOpenAssistant, accent = extras.violet)
                    }
                    Spacer(Modifier.height(12.dp))
                    WeeklyBarChart(values = weekStudyMinutes.map { it.toFloat() }, labels = TimeUtils.weekdayLabels(), height = 84.dp)
                }
            }

            item {
                GlassCard(onClick = onOpenWellness, corner = 22.dp, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = extras.mint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Talk to AURA", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Try \"I studied Python for two hours\" or \"I drank 500 ml water\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, modifier: Modifier = Modifier, accent: Color, onClick: () -> Unit) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(accent.copy(alpha = 0.13f))
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1)
    }
}

@Composable
private fun TaskRow(task: TaskItem, onComplete: () -> Unit, onOpenSchedule: () -> Unit) {
    val extras = AuraTheme.extras
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(1.5.dp, extras.mint.copy(alpha = 0.75f), CircleShape)
                .clickable(onClick = onComplete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Check, contentDescription = "Mark done", tint = extras.mint.copy(alpha = 0.55f), modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenSchedule)) {
            Text(task.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    TimeUtils.dueLabel(task.dueAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.priority == "high") extras.coral else extras.muted,
                )
                if (task.priority == "high") {
                    Spacer(Modifier.width(6.dp))
                    Text("High priority", style = MaterialTheme.typography.labelSmall, color = extras.coral)
                }
            }
        }
    }
}
