package com.aura.feature.learning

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
import com.aura.core.common.StudyLogItem
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.WeeklyBarChart

@Composable
fun LearningScreen(
    weekStudyMinutes: List<Int>,
    studyLogs: List<StudyLogItem>,
    notice: String?,
    onBack: () -> Unit,
    onLog: (subject: String, topic: String?, minutes: Int) -> Unit,
) {
    val extras = AuraTheme.extras
    var subject by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val todayIndex = remember { TimeUtils.dayIndexInWeek(System.currentTimeMillis(), TimeUtils.startOfWeek()) }
    val todayMinutes = todayIndex?.let { weekStudyMinutes.getOrNull(it) } ?: 0
    val weekTotal = weekStudyMinutes.sum()

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Learning", subtitle = "Study sessions, topics and weekly rhythm", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (notice != null) {
                GlassCard(corner = 18.dp, padding = 12.dp) { Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber) }
            }
            GlassCard(corner = 26.dp, padding = 18.dp) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Today", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                        Text("$todayMinutes min", style = MaterialTheme.typography.headlineMedium, color = extras.violet)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("This week", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                        Text("$weekTotal min", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.height(14.dp))
                WeeklyBarChart(values = weekStudyMinutes.map { it.toFloat() }, labels = TimeUtils.weekdayLabels(), colors = listOf(extras.violet, extras.blue), height = 92.dp)
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Log a study session", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("Example in Assistant: \"I studied Python for two hours and completed inheritance.\"", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                Spacer(Modifier.height(12.dp))
                AuraTextField(subject, { subject = it; error = null }, "e.g. Python, Physics, Design", label = "Subject", modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                AuraTextField(topic, { topic = it }, "e.g. inheritance (optional)", label = "Topic completed", modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                AuraTextField(
                    minutesText, { minutesText = it.filter { ch -> ch.isDigit() }.take(3); error = null },
                    "e.g. 45", label = "Minutes", keyboardType = KeyboardType.Number, modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = extras.danger)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = "Log session",
                    onClick = {
                        val minutes = minutesText.toIntOrNull()
                        if (subject.isBlank()) {
                            error = "Enter the subject you studied."
                        } else if (minutes == null || minutes !in 1..720) {
                            error = "Enter a duration between 1 and 720 minutes."
                        } else {
                            error = null
                            onLog(subject.trim().take(80), topic.trim().take(160).ifBlank { null }, minutes)
                            subject = ""
                            topic = ""
                            minutesText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("This week's sessions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                if (studyLogs.isEmpty()) {
                    EmptyState("No study logged yet", "Log a session above or ask AURA. Missed days are not failures.")
                } else {
                    studyLogs.forEach { log ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.subject, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    buildString {
                                        if (!log.topic.isNullOrBlank()) append("${log.topic} · ")
                                        append("${TimeUtils.dayLabel(log.studiedAt)} ${TimeUtils.clockTime(log.studiedAt)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall, color = extras.muted,
                                )
                            }
                            Text("${log.durationMin} min", style = MaterialTheme.typography.labelLarge, color = extras.violet)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
