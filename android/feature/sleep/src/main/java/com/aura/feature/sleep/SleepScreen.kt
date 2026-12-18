package com.aura.feature.sleep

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
import com.aura.core.common.SleepLogItem
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.WeeklyBarChart
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SleepScreen(
    recentLogs: List<SleepLogItem>,
    notice: String?,
    onBack: () -> Unit,
    onLog: (minutes: Int, quality: Int?) -> Unit,
) {
    val extras = AuraTheme.extras
    var hoursText by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val last = recentLogs.firstOrNull()
    val chartLogs = remember(recentLogs) { recentLogs.take(7).sortedBy { it.loggedAt } }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Sleep", subtitle = "Record, reflect, repeat", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (notice != null) {
                GlassCard(corner = 18.dp, padding = 12.dp) { Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber) }
            }
            GlassCard(corner = 26.dp, padding = 18.dp) {
                Text("Latest sleep log", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                if (last == null) {
                    EmptyState("No sleep logged yet", "Log last night's sleep to start seeing your pattern.")
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(String.format(Locale.US, "%.1f", last.durationMin / 60.0), style = MaterialTheme.typography.displayLarge, color = extras.violet)
                        Text(" hours", style = MaterialTheme.typography.titleMedium, color = extras.muted, modifier = Modifier.padding(start = 6.dp, bottom = 7.dp))
                    }
                    Text(
                        buildString {
                            append("Logged ${TimeUtils.dayLabel(last.loggedAt).lowercase()} at ${TimeUtils.clockTime(last.loggedAt)}")
                            last.quality?.let { append(" · self-reported quality $it/5") }
                        },
                        style = MaterialTheme.typography.bodySmall, color = extras.muted,
                    )
                }
                if (chartLogs.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("Recent nights (hours)", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                    Spacer(Modifier.height(8.dp))
                    WeeklyBarChart(
                        values = chartLogs.map { (it.durationMin / 60f) },
                        labels = chartLogs.map { TimeUtils.shortDate(it.loggedAt).substringBefore(" ") },
                        colors = listOf(extras.violet, extras.blue),
                        height = 84.dp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("AURA does not diagnose sleep disorders or invent sleep stages. Trends are shown only from your logs.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Log sleep", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                AuraTextField(
                    value = hoursText,
                    onValueChange = { text ->
                        hoursText = text.filter { it.isDigit() || it == '.' }.take(4)
                        error = null
                    },
                    placeholder = "e.g. 7.5",
                    label = "Hours slept",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text("How did it feel? Optional", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1 to "Poor", 2 to "Meh", 3 to "Okay", 4 to "Good", 5 to "Great").forEach { (value, label) ->
                        AuraChip(
                            text = label, selected = quality == value,
                            onClick = { quality = if (quality == value) null else value },
                            modifier = Modifier.weight(1f), accent = extras.violet,
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = extras.danger)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = "Log sleep",
                    onClick = {
                        val hours = hoursText.toDoubleOrNull()
                        val minutes = hours?.let { (it * 60).roundToInt() }
                        if (minutes == null || minutes !in 30..960) {
                            error = "Enter sleep between 0.5 and 16 hours."
                        } else {
                            error = null
                            onLog(minutes, quality)
                            hoursText = ""
                            quality = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text("Health Connect sleep import is not enabled in this build. Logs here are self-reported.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
            }

            if (recentLogs.size > 1) {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Recent logs", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    recentLogs.take(6).forEach { log ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(TimeUtils.dayLabel(log.loggedAt), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(TimeUtils.dateTime(log.loggedAt), style = MaterialTheme.typography.labelSmall, color = extras.muted)
                            }
                            Text(
                                String.format(Locale.US, "%.1f h", log.durationMin / 60.0) + (log.quality?.let { " · $it/5" } ?: ""),
                                style = MaterialTheme.typography.labelLarge, color = extras.violet,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
