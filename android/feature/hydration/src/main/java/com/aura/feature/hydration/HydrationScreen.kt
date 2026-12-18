package com.aura.feature.hydration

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
import com.aura.core.common.DailyMetrics
import com.aura.core.common.HydrationSettings
import com.aura.core.common.TimeUtils
import com.aura.core.common.WaterLogItem
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.GradientProgressBar
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.SecondaryButton
import java.util.Locale

@Composable
fun HydrationScreen(
    metrics: DailyMetrics,
    hydration: HydrationSettings,
    waterLogs: List<WaterLogItem>,
    notice: String?,
    onBack: () -> Unit,
    onAddWater: (Double) -> Unit,
    onUpdateSettings: (HydrationSettings) -> Unit,
) {
    val extras = AuraTheme.extras
    val progress = if (metrics.effectiveWaterGoalMl > 0) (metrics.waterMl / metrics.effectiveWaterGoalMl).toFloat().coerceIn(0f, 1f) else 0f

    var goalText by remember(hydration.dailyGoalMl) { mutableStateOf(amount(hydration.dailyGoalMl)) }
    var glassText by remember(hydration.glassMl) { mutableStateOf(amount(hydration.glassMl)) }
    var restrictionText by remember(hydration.fluidRestrictionMl) { mutableStateOf(hydration.fluidRestrictionMl?.let(::amount) ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    fun save() {
        val goal = goalText.trim().toDoubleOrNull()
        val glass = glassText.trim().toDoubleOrNull()
        val restriction = restrictionText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        error = when {
            goal == null || goal < 250 || goal > 6000 -> "Daily goal must be between 250 and 6000 ml."
            glass == null || glass < 50 || glass > 1000 -> "Glass size must be between 50 and 1000 ml."
            restrictionText.isNotBlank() && (restriction == null || restriction < 0 || restriction > 10000) ->
                "Fluid limit must be blank, or between 0 and 10000 ml."
            else -> null
        }
        if (error == null) {
            savedMessage = "Hydration preferences saved."
            onUpdateSettings(hydration.copy(dailyGoalMl = goal!!, glassMl = glass!!, fluidRestrictionMl = restriction))
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Hydration", subtitle = "Your goal, your glass, your limits", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (notice != null) {
                GlassCard(corner = 18.dp, padding = 12.dp) {
                    Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber)
                }
            }
            GlassCard(corner = 28.dp, padding = 20.dp) {
                Text("Today", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatAmount(metrics.waterMl), style = MaterialTheme.typography.displayLarge, color = extras.blue)
                    Spacer(Modifier.padding(start = 6.dp))
                    Text(
                        "/ ${formatAmount(metrics.effectiveWaterGoalMl)} ml",
                        style = MaterialTheme.typography.titleMedium,
                        color = extras.muted,
                        modifier = Modifier.padding(bottom = 7.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                GradientProgressBar(progress = progress, height = 11.dp, colors = listOf(extras.blue, extras.mint))
                Spacer(Modifier.height(10.dp))
                Text("${metrics.waterEntries} entries logged. Total fluid and plain water are tracked as plain water here.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                val fluidLimit = hydration.fluidRestrictionMl
                if (fluidLimit != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Clinician-set daily limit: ${formatAmount(fluidLimit)} ml. AURA blocks entries above this limit.",
                        style = MaterialTheme.typography.bodySmall, color = extras.amber,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryButton(
                        text = "+ ${formatAmount(hydration.glassMl)} ml glass",
                        onClick = { onAddWater(hydration.glassMl) },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "+ 500 ml",
                        onClick = { onAddWater(500.0) },
                        modifier = Modifier.weight(1f),
                        accent = extras.blue,
                    )
                }
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Hydration preferences", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("AURA does not set a universal water target and never pushes excessive intake.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                Spacer(Modifier.height(12.dp))
                AuraTextField(goalText, { goalText = it; savedMessage = null }, "Daily goal in ml", label = "Daily goal (ml)", keyboardType = KeyboardType.Number, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                AuraTextField(glassText, { glassText = it; savedMessage = null }, "Glass size in ml", label = "Glass size (ml)", keyboardType = KeyboardType.Number, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                AuraTextField(
                    restrictionText, { restrictionText = it; savedMessage = null },
                    "Optional, prescribed by a clinician",
                    label = "Fluid restriction (ml)", keyboardType = KeyboardType.Number, modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = extras.danger)
                }
                if (savedMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(savedMessage ?: "", style = MaterialTheme.typography.bodySmall, color = extras.mint)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Save preferences", onClick = { save() }, modifier = Modifier.fillMaxWidth())
            }

            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Today's water log", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                if (waterLogs.isEmpty()) {
                    EmptyState("No water logged yet", "Use the buttons above or tell AURA: \"I drank 500 ml water\".")
                } else {
                    waterLogs.forEach { log ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${formatAmount(log.amountMl)} ml", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            Text("${TimeUtils.clockTime(log.loggedAt)} · ${log.source.replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                        }
                    }
                }
            }

            Text(
                "Thirst, weather, activity, illness and clinician advice matter more than a single number. If you have a kidney, heart or fluid-restriction condition, follow your clinician's plan.",
                style = MaterialTheme.typography.bodySmall,
                color = extras.muted,
                modifier = Modifier.padding(bottom = 20.dp),
            )
        }
    }
}

private fun amount(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.0f", value)
private fun formatAmount(value: Double): String = amount(value)
