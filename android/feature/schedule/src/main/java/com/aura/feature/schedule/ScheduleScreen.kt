package com.aura.feature.schedule

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aura.core.common.TaskItem
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import java.time.LocalDate

private val DUE_OPTIONS = listOf("No reminder", "In 1 hour", "Today 7 PM", "Tomorrow 9 AM")

@Composable
fun ScheduleScreen(
    tasks: List<TaskItem>,
    notice: String?,
    onBack: () -> Unit,
    onAddTask: (title: String, dueAt: Long?) -> Unit,
    onCompleteTask: (String) -> Unit,
) {
    val extras = AuraTheme.extras
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var dueChoice by rememberSaveable { mutableStateOf("No reminder") }
    var error by remember { mutableStateOf<String?>(null) }
    val pending = remember(tasks) { tasks.filter { it.status == "pending" } }
    val done = remember(tasks) { tasks.filter { it.status == "done" } }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun dueFor(choice: String): Long? {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        return when (choice) {
            "In 1 hour" -> now + 60 * 60 * 1000L
            "Today 7 PM" -> {
                val candidate = TimeUtils.atLocalTime(today, 19, 0)
                if (candidate > now + 60_000L) candidate else TimeUtils.atLocalTime(today.plusDays(1), 19, 0)
            }
            "Tomorrow 9 AM" -> TimeUtils.atLocalTime(today.plusDays(1), 9, 0)
            else -> null
        }
    }

    fun submit() {
        val clean = title.trim()
        if (clean.isEmpty()) {
            error = "Enter a task title."
            return
        }
        error = null
        val due = dueFor(dueChoice)
        onAddTask(clean, due)
        title = ""
        if (due != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Schedule", subtitle = "Tasks, due times and local reminders", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (notice != null) {
                item(key = "notice") {
                    GlassCard(corner = 18.dp, padding = 12.dp) { Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber) }
                }
            }
            item(key = "form") {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Add a task", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(10.dp))
                    AuraTextField(value = title, onValueChange = { title = it.take(160); error = null }, placeholder = "e.g. Revise inheritance notes", modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Text("Due time", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DUE_OPTIONS.forEach { option ->
                            AuraChip(option, selected = dueChoice == option, onClick = { dueChoice = option }, accent = extras.mint)
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = extras.danger)
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Add task", onClick = { submit() }, modifier = Modifier.fillMaxWidth())
                    if (dueChoice != "No reminder") {
                        Spacer(Modifier.height(8.dp))
                        Text("A reminder rings once at the due time, with Snooze 10 min and Dismiss actions when notifications are allowed.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                    }
                }
            }
            item(key = "pending-header") {
                Text("Pending (${pending.size})", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 6.dp))
            }
            if (pending.isEmpty()) {
                item(key = "pending-empty") {
                    GlassCard(corner = 22.dp, padding = 16.dp) {
                        EmptyState("Nothing pending", "Add a task above, or ask AURA: \"Remind me to call mom at 7 pm tomorrow\".")
                    }
                }
            } else {
                items(pending, key = { it.id }) { task ->
                    TaskCard(task = task, onComplete = { onCompleteTask(task.id) })
                }
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    Text("Completed (${done.size})", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 10.dp))
                }
                items(done.take(12), key = { it.id }) { task ->
                    TaskCard(task = task, onComplete = {})
                }
            }
            item(key = "note") {
                Text(
                    "AURA schedules local reminders with WorkManager. Exact timing can depend on battery optimisations. AURA never places calls or changes Android settings silently.",
                    style = MaterialTheme.typography.bodySmall, color = extras.muted, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TaskCard(task: TaskItem, onComplete: () -> Unit) {
    val extras = AuraTheme.extras
    val isDone = task.status == "done"
    GlassCard(corner = 20.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isDone) extras.mint.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color.Transparent)
                    .border(1.5.dp, if (isDone) extras.mint else extras.mint.copy(alpha = 0.6f), CircleShape)
                    .clickable(enabled = !isDone, onClick = onComplete),
                contentAlignment = Alignment.Center,
            ) {
                if (isDone) Icon(Icons.Default.Check, contentDescription = "Completed", tint = extras.mint, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isDone) extras.muted else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dueAt = task.dueAt
                    Text(
                        if (dueAt != null) TimeUtils.dueLabel(dueAt) else "No due time",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!isDone && dueAt != null && dueAt < System.currentTimeMillis()) extras.coral else extras.muted,
                    )
                    if (task.priority == "high" && !isDone) {
                        Spacer(Modifier.width(8.dp))
                        Text("High priority", style = MaterialTheme.typography.labelSmall, color = extras.coral)
                    }
                }
            }
        }
    }
}
