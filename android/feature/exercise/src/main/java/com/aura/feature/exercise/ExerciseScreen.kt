package com.aura.feature.exercise

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aura.core.common.ExerciseLogItem
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.GradientProgressBar
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.WeeklyBarChart
import java.util.Locale

private val ACTIVITIES = listOf(
    "walking" to "Walking", "running" to "Running", "cycling" to "Cycling",
    "strength_training" to "Strength", "yoga" to "Yoga", "stretching" to "Stretching", "mobility" to "Mobility",
)

@Composable
fun ExerciseScreen(
    todayLogs: List<ExerciseLogItem>,
    weekExerciseMinutes: List<Int>,
    notice: String?,
    onBack: () -> Unit,
    onLog: (type: String, minutes: Int, intensity: String) -> Unit,
) {
    val extras = AuraTheme.extras
    var activity by remember { mutableStateOf("walking") }
    var intensity by remember { mutableStateOf("moderate") }
    var minutesText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val weekTotal = weekExerciseMinutes.sum()
    val progress = (weekTotal / 150.0).toFloat().coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Movement", subtitle = "Move in a way that fits your body", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (notice != null) {
                GlassCard(corner = 18.dp, padding = 12.dp) { Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber) }
            }
            GlassCard(corner = 26.dp, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("This week", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                        Text("$weekTotal min", style = MaterialTheme.typography.headlineMedium, color = extras.mint)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("WHO reference", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                        Text("150–300 min / week", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                GradientProgressBar(progress = progress, height = 10.dp, colors = listOf(extras.mint, extras.lime))
                Spacer(Modifier.height(14.dp))
                WeeklyBarChart(
                    values = weekExerciseMinutes.map { it.toFloat() },
                    labels = TimeUtils.weekdayLabels(),
                    colors = listOf(extras.mint, extras.lime),
                    height = 90.dp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "General guidance for adults, not a personal prescription. Rest, recovery, injury, illness and disability all matter.",
                    style = MaterialTheme.typography.bodySmall, color = extras.muted,
                )
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Log activity", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                Text("Activity", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ACTIVITIES.forEach { (id, label) ->
                        AuraChip(label, selected = activity == id, onClick = { activity = id }, accent = extras.mint)
                    }
                }
                Spacer(Modifier.height(12.dp))
                AuraTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { ch -> ch.isDigit() }.take(3); error = null },
                    placeholder = "Duration in minutes",
                    label = "Duration (minutes)",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text("Intensity", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("light" to "Light", "moderate" to "Moderate", "vigorous" to "Vigorous").forEach { (id, label) ->
                        AuraChip(label, selected = intensity == id, onClick = { intensity = id }, accent = extras.violet)
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = extras.danger)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Log activity",
                    onClick = {
                        val minutes = minutesText.toIntOrNull()
                        if (minutes == null || minutes !in 1..600) {
                            error = "Enter a duration between 1 and 600 minutes."
                        } else {
                            error = null
                            onLog(activity, minutes, intensity)
                            minutesText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Today's activity", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                if (todayLogs.isEmpty()) {
                    EmptyState("Nothing logged yet", "That is only missing data, not a failure. Log a walk, stretch or workout when it suits you.")
                } else {
                    todayLogs.forEach { log ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.activityType.replace('_', ' ').replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("${TimeUtils.clockTime(log.loggedAt)} · ${log.intensity}", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                            }
                            Text("${log.durationMin} min", style = MaterialTheme.typography.labelLarge, color = extras.mint)
                        }
                    }
                }
            }
            Text(
                "AURA never shames you for missed exercise. If you are unwell, injured or recovering, rest and follow your clinician's advice.",
                style = MaterialTheme.typography.bodySmall, color = extras.muted, modifier = Modifier.padding(bottom = 20.dp),
            )
        }
    }
}
