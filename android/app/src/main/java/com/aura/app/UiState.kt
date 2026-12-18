package com.aura.app

import com.aura.core.common.ChatMessage
import com.aura.core.common.CredentialInfo
import com.aura.core.common.DailyMetrics
import com.aura.core.common.ExerciseLogItem
import com.aura.core.common.FoodLogItem
import com.aura.core.common.HydrationSettings
import com.aura.core.common.ResearchSource
import com.aura.core.common.SleepLogItem
import com.aura.core.common.StudyLogItem
import com.aura.core.common.TaskItem
import com.aura.core.common.TimeUtils
import com.aura.core.common.WaterLogItem

data class AuraUiState(
    val loaded: Boolean = false,
    val onboarded: Boolean = false,
    val name: String = "Alex",
    val themeMode: String = "dark",
    val serverUrl: String = "http://10.0.2.2:8000",
    val serverKeySet: Boolean = false,
    val lastSyncAt: Long? = null,
    // Local logs for the current day/week
    val waterLogs: List<WaterLogItem> = emptyList(),
    val foodLogs: List<FoodLogItem> = emptyList(),
    val studyWeek: List<StudyLogItem> = emptyList(),
    val exerciseWeek: List<ExerciseLogItem> = emptyList(),
    val sleepLogs: List<SleepLogItem> = emptyList(),
    val recentSleep: List<SleepLogItem> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val hydration: HydrationSettings = HydrationSettings(),
    val chat: List<ChatMessage> = emptyList(),
    val metrics: DailyMetrics = DailyMetrics(),
    val weekStudyMinutes: List<Int> = List(7) { 0 },
    val weekExerciseMinutes: List<Int> = List(7) { 0 },
    // Assistant
    val assistantBusy: Boolean = false,
    val assistantSessionId: String? = null,
    val aiConfigured: Boolean = false,
    val voiceRepliesEnabled: Boolean = true,
    // Transient notice shown on Dashboard / Wellness
    val notice: String? = null,
    // Auth
    val signedIn: Boolean = false,
    val userEmail: String? = null,
    val authBusy: Boolean = false,
    val authError: String? = null,
    // Sync
    val syncBusy: Boolean = false,
    val syncMessage: String? = null,
    // Credential vault
    val credentials: List<CredentialInfo> = emptyList(),
    val credentialsLoaded: Boolean = false,
    val credentialsBusy: Boolean = false,
    val credentialsMessage: String? = null,
    // Research
    val researchBusy: Boolean = false,
    val researchAnswer: String? = null,
    val researchSources: List<ResearchSource> = emptyList(),
    val researchError: String? = null,
)

fun AuraUiState.syncLabel(): String = when {
    !signedIn -> "Local only"
    syncBusy -> "Syncing…"
    assistantBusy -> "Working…"
    lastSyncAt != null -> "Synced ${TimeUtils.clockTime(lastSyncAt)}"
    else -> "Ready to sync"
}
