package com.aura.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraBackground
import com.aura.core.designsystem.AuraBottomBar
import com.aura.core.designsystem.AuraSpinner
import com.aura.core.designsystem.AuraTheme
import com.aura.feature.assistant.AssistantScreen
import com.aura.feature.dashboard.DashboardScreen
import com.aura.feature.exercise.ExerciseScreen
import com.aura.feature.food.FoodScreen
import com.aura.feature.hydration.HydrationScreen
import com.aura.feature.learning.LearningScreen
import com.aura.feature.onboarding.OnboardingScreen
import com.aura.feature.progress.ProgressScreen
import com.aura.feature.research.ResearchScreen
import com.aura.feature.schedule.ScheduleScreen
import com.aura.feature.settings.SettingsScreen
import com.aura.feature.sleep.SleepScreen
import com.aura.feature.wellness.WellnessScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AuraApp).container
        setContent {
            val vm: AuraViewModel = viewModel(factory = AuraViewModel.factory(container))
            val state by vm.state.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            LaunchedEffect(state.loaded, state.onboarded) {
                if (state.loaded && state.onboarded && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            AuraTheme(themeMode = state.themeMode) {
                when {
                    !state.loaded -> AuraBackground {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AuraSpinner(size = 30.dp) }
                    }
                    !state.onboarded -> OnboardingScreen(onStart = vm::setOnboarded)
                    else -> AuraRoot(state = state, vm = vm)
                }
            }
        }
    }
}

@Composable
private fun AuraRoot(state: AuraUiState, vm: AuraViewModel) {
    var tab by rememberSaveable { mutableStateOf("home") }
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    var lastTab by rememberSaveable { mutableStateOf("home") }

    fun selectTab(id: String) {
        overlay = null
        tab = id
        vm.clearNotice()
    }

    fun openOverlay(id: String) {
        lastTab = tab
        overlay = id
        vm.clearNotice()
    }

    fun closeOverlay() {
        overlay = null
        tab = lastTab
        vm.clearNotice()
    }

    BackHandler(enabled = overlay != null) { closeOverlay() }
    BackHandler(enabled = overlay == null && tab != "home") { selectTab("home") }

    val todayStart = TimeUtils.startOfToday()
    val todayEnd = TimeUtils.startOfTomorrow()
    val todayExercise = state.exerciseWeek.filter { it.loggedAt in todayStart until todayEnd }

    AuraBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(targetState = overlay ?: tab, label = "aura-screen") { destination ->
                when (destination) {
                    "food" -> FoodScreen(
                        foodLogs = state.foodLogs,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onAddFood = { food, quantity, meal -> vm.addFood(food, quantity, meal.lowercase()) },
                    )
                    "hydration" -> HydrationScreen(
                        metrics = state.metrics,
                        hydration = state.hydration,
                        waterLogs = state.waterLogs,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onAddWater = { vm.addWater(it) },
                        onUpdateSettings = vm::updateHydration,
                    )
                    "exercise" -> ExerciseScreen(
                        todayLogs = todayExercise,
                        weekExerciseMinutes = state.weekExerciseMinutes,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onLog = { type, minutes, intensity -> vm.addExercise(type, minutes, intensity) },
                    )
                    "sleep" -> SleepScreen(
                        recentLogs = state.recentSleep,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onLog = { minutes, quality -> vm.addSleep(minutes, quality) },
                    )
                    "learning" -> LearningScreen(
                        weekStudyMinutes = state.weekStudyMinutes,
                        studyLogs = state.studyWeek,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onLog = { subject, topic, minutes -> vm.addStudy(subject, topic, minutes) },
                    )
                    "schedule" -> ScheduleScreen(
                        tasks = state.tasks,
                        notice = state.notice,
                        onBack = ::closeOverlay,
                        onAddTask = { title, dueAt -> vm.addTask(title, dueAt) },
                        onCompleteTask = { vm.completeTask(it) },
                    )
                    "research" -> ResearchScreen(
                        signedIn = state.signedIn,
                        busy = state.researchBusy,
                        answer = state.researchAnswer,
                        sources = state.researchSources,
                        error = state.researchError,
                        onBack = ::closeOverlay,
                        onSearch = vm::research,
                        onOpenSettings = { selectTab("settings") },
                    )
                    "home" -> DashboardScreen(
                        name = state.name,
                        metrics = state.metrics,
                        tasks = state.tasks,
                        weekStudyMinutes = state.weekStudyMinutes,
                        glassMl = state.hydration.glassMl,
                        syncLabel = state.syncLabel(),
                        notice = state.notice,
                        onOpenAssistant = { selectTab("assistant") },
                        onOpenSchedule = { openOverlay("schedule") },
                        onOpenProgress = { selectTab("progress") },
                        onOpenWellness = { selectTab("wellness") },
                        onOpenFood = { openOverlay("food") },
                        onAddWater = { vm.addWater(it) },
                        onAddTask = { vm.addTask(it, null) },
                        onCompleteTask = { vm.completeTask(it) },
                    )
                    "assistant" -> AssistantScreen(
                        messages = state.chat,
                        busy = state.assistantBusy,
                        aiConfigured = state.aiConfigured,
                        signedIn = state.signedIn,
                        voiceRepliesEnabled = state.voiceRepliesEnabled,
                        onToggleVoice = vm::toggleVoiceReplies,
                        onSend = vm::sendMessage,
                        onClearChat = vm::clearChat,
                        requestServerAudio = vm::requestServerAudio,
                        onOpenSettings = { selectTab("settings") },
                    )
                    "progress" -> ProgressScreen(
                        metrics = state.metrics,
                        weekStudyMinutes = state.weekStudyMinutes,
                        weekExerciseMinutes = state.weekExerciseMinutes,
                        onOpenLearning = { openOverlay("learning") },
                        onOpenSchedule = { openOverlay("schedule") },
                    )
                    "wellness" -> WellnessScreen(
                        name = state.name,
                        metrics = state.metrics,
                        hydration = state.hydration,
                        foodLogs = state.foodLogs,
                        waterLogs = state.waterLogs,
                        exerciseLogs = todayExercise,
                        sleepLogs = state.sleepLogs,
                        notice = state.notice,
                        onAddWater = { vm.addWater(it) },
                        onOpenFood = { openOverlay("food") },
                        onOpenHydration = { openOverlay("hydration") },
                        onOpenExercise = { openOverlay("exercise") },
                        onOpenSleep = { openOverlay("sleep") },
                        onOpenSchedule = { openOverlay("schedule") },
                        onOpenLearning = { openOverlay("learning") },
                        onOpenResearch = { openOverlay("research") },
                    )
                    "settings" -> SettingsScreen(
                        name = state.name,
                        themeMode = state.themeMode,
                        serverUrl = state.serverUrl,
                        serverKeySet = state.serverKeySet,
                        signedIn = state.signedIn,
                        userEmail = state.userEmail,
                        syncLabel = state.syncLabel(),
                        syncMessage = state.syncMessage,
                        syncBusy = state.syncBusy,
                        authBusy = state.authBusy,
                        authError = state.authError,
                        credentials = state.credentials,
                        credentialsLoaded = state.credentialsLoaded,
                        credentialsBusy = state.credentialsBusy,
                        credentialsMessage = state.credentialsMessage,
                        onRename = vm::saveName,
                        onThemeChange = vm::setTheme,
                        onServerUrlChange = vm::setServerUrl,
                        onServerKeyChange = vm::setServerKey,
                        onClearServerKey = vm::clearServerKey,
                        onTestConnection = vm::testConnection,
                        onRegister = vm::register,
                        onLogin = vm::login,
                        onSignOut = vm::signOut,
                        onSyncNow = vm::syncNow,
                        onLoadCredentials = vm::loadCredentials,
                        onSaveCredential = vm::saveCredential,
                        onTestCredential = vm::testCredential,
                        onDeleteCredential = vm::deleteCredential,
                    )
                    else -> DashboardScreen(
                        name = state.name,
                        metrics = state.metrics,
                        tasks = state.tasks,
                        weekStudyMinutes = state.weekStudyMinutes,
                        glassMl = state.hydration.glassMl,
                        syncLabel = state.syncLabel(),
                        notice = state.notice,
                        onOpenAssistant = { selectTab("assistant") },
                        onOpenSchedule = { openOverlay("schedule") },
                        onOpenProgress = { selectTab("progress") },
                        onOpenWellness = { selectTab("wellness") },
                        onOpenFood = { openOverlay("food") },
                        onAddWater = { vm.addWater(it) },
                        onAddTask = { vm.addTask(it, null) },
                        onCompleteTask = { vm.completeTask(it) },
                    )
                }
            }
            if (overlay == null) {
                AuraBottomBar(
                    selected = tab,
                    onSelect = ::selectTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
