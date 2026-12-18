package com.aura.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.aura.core.common.AuthUser
import com.aura.core.common.CatalogFood
import com.aura.core.common.HydrationSettings
import com.aura.core.database.HydrationPrefsEntity
import com.aura.core.database.SyncReceipt
import com.aura.core.network.ApiException
import com.aura.core.network.AssistantAction
import com.aura.core.network.AuraApiClient
import com.aura.core.network.AuthSession
import com.aura.core.notifications.ReminderScheduler
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class AuraViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val api = container.apiClient
    private val tokenStore = container.tokenStore
    private val uiPrefs = container.appContext.getSharedPreferences("aura_ui", Context.MODE_PRIVATE)

    private val todayStart = com.aura.core.common.TimeUtils.startOfToday()
    private val todayEnd = com.aura.core.common.TimeUtils.startOfTomorrow()
    private val weekStart = com.aura.core.common.TimeUtils.startOfWeek()
    private val weekEnd = com.aura.core.common.TimeUtils.endOfWeek()
    private val recentSleepStart = com.aura.core.common.TimeUtils.startOfDaysAgo(13)

    private val _state = MutableStateFlow(
        AuraUiState(
            signedIn = tokenStore.isSignedIn(),
            userEmail = tokenStore.getEmail(),
            serverKeySet = tokenStore.hasServerKey(),
            voiceRepliesEnabled = uiPrefs.getBoolean("voice_replies", true),
        )
    )
    val state: StateFlow<AuraUiState> = _state.asStateFlow()
    private var noticeJob: Job? = null

    init {
        viewModelScope.launch { repo.ensureDefaults() }
        viewModelScope.launch {
            repo.profile.collect { profile ->
                if (profile != null) {
                    api.setBaseUrl(profile.serverUrl)
                    _state.update {
                        it.copy(
                            loaded = true, onboarded = profile.onboarded, name = profile.name,
                            themeMode = profile.themeMode, serverUrl = profile.serverUrl, lastSyncAt = profile.lastSyncAt,
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            repo.observeHydrationSettings().collect { prefs ->
                _state.update { it.copy(hydration = prefs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.tasks.collect { tasks ->
                _state.update { it.copy(tasks = tasks) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeWater(todayStart, todayEnd).collect { logs ->
                _state.update { it.copy(waterLogs = logs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeFood(todayStart, todayEnd).collect { logs ->
                _state.update { it.copy(foodLogs = logs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeStudy(weekStart, weekEnd).collect { logs ->
                _state.update { it.copy(studyWeek = logs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeExercise(weekStart, weekEnd).collect { logs ->
                _state.update { it.copy(exerciseWeek = logs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeSleep(todayStart, todayEnd).collect { logs ->
                _state.update { it.copy(sleepLogs = logs) }
                recompute()
            }
        }
        viewModelScope.launch {
            repo.observeRecentSleep(todayEnd, 14).collect { logs ->
                _state.update { it.copy(recentSleep = logs) }
            }
        }
        viewModelScope.launch {
            repo.chat.collect { messages -> _state.update { it.copy(chat = messages) } }
        }
        if (_state.value.signedIn) refreshCredentialsSilently()
    }

    private fun recompute() {
        val s = _state.value
        val metrics = repo.metricsFrom(
            water = s.waterLogs, food = s.foodLogs, weekStudy = s.studyWeek, weekExercise = s.exerciseWeek,
            sleep = s.sleepLogs, tasks = s.tasks, hydration = s.hydration, todayStart = todayStart, todayEnd = todayEnd,
        )
        _state.update {
            it.copy(
                metrics = metrics,
                weekStudyMinutes = buildWeek(s.studyWeek.map { log -> log.studiedAt to log.durationMin }),
                weekExerciseMinutes = buildWeek(s.exerciseWeek.map { log -> log.loggedAt to log.durationMin }),
            )
        }
    }

    private fun buildWeek(entries: List<Pair<Long, Int>>): List<Int> {
        val buckets = IntArray(7)
        entries.forEach { (timestamp, minutes) ->
            com.aura.core.common.TimeUtils.dayIndexInWeek(timestamp, weekStart)?.let { buckets[it] += minutes }
        }
        return buckets.toList()
    }

    private fun showNotice(text: String?) {
        noticeJob?.cancel()
        _state.update { it.copy(notice = text) }
        if (text != null) {
            noticeJob = viewModelScope.launch {
                delay(4000)
                _state.update { it.copy(notice = null) }
            }
        }
    }

    fun clearNotice() = showNotice(null)

    // ---- Profile and appearance ----

    fun setOnboarded() {
        _state.update { it.copy(onboarded = true) }
        viewModelScope.launch { repo.updateProfile { it.copy(onboarded = true) } }
        pushProfile(onboarded = true)
    }

    fun saveName(name: String) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repo.updateProfile { it.copy(name = clean) }
            showNotice("Name saved.")
        }
        pushProfile(name = clean)
    }

    fun setTheme(mode: String) {
        _state.update { it.copy(themeMode = mode) }
        viewModelScope.launch { repo.updateProfile { it.copy(themeMode = mode) } }
        pushProfile(theme = mode)
    }

    private fun pushProfile(name: String? = null, theme: String? = null, onboarded: Boolean? = null) {
        if (!_state.value.signedIn || tokenStore.getToken() == null) return
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                api.updateProfile(name = name, theme = theme, onboarded = onboarded)
            } catch (_: Exception) {
                // The local profile stays saved. The next sign-in or change updates the server.
            }
        }
    }

    fun setServerUrl(url: String) {
        val clean = AuraApiClient.normalizeUrl(url)
        if (clean == null) {
            _state.update { it.copy(syncMessage = "Enter a valid server URL, for example https://your-app.vercel.app") }
            return
        }
        viewModelScope.launch {
            repo.updateProfile { it.copy(serverUrl = clean) }
            api.setBaseUrl(clean)
            _state.update { it.copy(serverUrl = clean, syncMessage = "Server URL saved. Tap Test connection to check it.") }
            if (_state.value.signedIn) scheduleQuickSync()
        }
    }

    fun setServerKey(key: String) {
        val clean = key.trim()
        if (clean.length < 24) {
            _state.update { it.copy(syncMessage = "The server access key is too short. Paste the full key from your server setup.") }
            return
        }
        tokenStore.saveServerKey(clean)
        _state.update { it.copy(serverKeySet = true, syncMessage = "Server access key saved on this device. Tap Test connection.") }
    }

    fun clearServerKey() {
        tokenStore.clearServerKey()
        _state.update { it.copy(serverKeySet = false, syncMessage = "Server access key removed.") }
    }

    fun testConnection() {
        if (_state.value.syncBusy) return
        _state.update { it.copy(syncBusy = true, syncMessage = "Checking the server…") }
        viewModelScope.launch {
            api.setBaseUrl(_state.value.serverUrl)
            val reachable = api.health()
            _state.update {
                it.copy(
                    syncBusy = false,
                    syncMessage = if (reachable) {
                        "Server is reachable. " + if (it.serverKeySet) "Access key is saved on this device." else "No access key is saved yet."
                    } else {
                        "Could not reach the server. Check the URL and your internet connection."
                    },
                )
            }
            if (reachable && _state.value.signedIn) scheduleQuickSync()
        }
    }

    // ---- Local logging ----

    fun addWater(amountMl: Double, source: String = "manual") {
        if (amountMl <= 0) return
        viewModelScope.launch {
            val s = _state.value
            val limit = s.hydration.fluidRestrictionMl
            val total = s.waterLogs.sumOf { it.amountMl }
            if (limit != null && total + amountMl > limit + 0.001) {
                showNotice("That would pass your clinician-set fluid limit of ${fmt(limit)} ml today (logged so far: ${fmt(total)} ml). Nothing was added.")
                return@launch
            }
            repo.addWater(amountMl, source)
            showNotice("Logged ${fmt(amountMl)} ml of water.")
            scheduleQuickSync()
        }
    }

    fun addFood(food: CatalogFood, quantity: Double, mealType: String, source: String = "manual") {
        viewModelScope.launch {
            repo.addFood(food, quantity, mealType, source)
            showNotice("Added ${fmtQty(quantity)} × ${food.name} (${(food.calories * quantity).toInt()} kcal, estimate).")
            scheduleQuickSync()
        }
    }

    fun addStudy(subject: String, topic: String?, minutes: Int) {
        if (subject.isBlank() || minutes !in 1..720) return
        viewModelScope.launch {
            repo.addStudy(subject.trim(), topic?.trim()?.ifBlank { null }, minutes)
            showNotice("Logged $minutes min of ${subject.trim()}.")
            scheduleQuickSync()
        }
    }

    fun addExercise(type: String, minutes: Int, intensity: String) {
        if (minutes !in 1..600) return
        viewModelScope.launch {
            repo.addExercise(type, minutes, intensity)
            showNotice("Logged $minutes min of ${type.replace('_', ' ')}.")
            scheduleQuickSync()
        }
    }

    fun addSleep(minutes: Int, quality: Int?) {
        if (minutes !in 30..960) return
        viewModelScope.launch {
            repo.addSleep(minutes, quality)
            showNotice("Logged ${String.format(java.util.Locale.US, "%.1f", minutes / 60.0)} hours of sleep.")
            scheduleQuickSync()
        }
    }

    fun addTask(title: String, dueAt: Long?, priority: String = "normal") {
        val clean = title.trim().take(160)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = repo.addTask(clean, dueAt, priority)
            if (dueAt != null) ReminderScheduler.schedule(container.appContext, id, clean, dueAt)
            showNotice(if (dueAt != null) "Task added. A local reminder is scheduled." else "Task added.")
            scheduleQuickSync()
        }
    }

    fun completeTask(id: String) {
        viewModelScope.launch {
            repo.completeTask(id)
            scheduleQuickSync()
        }
    }

    fun updateHydration(settings: HydrationSettings) {
        viewModelScope.launch {
            repo.updateHydration {
                HydrationPrefsEntity(
                    id = 1, dailyGoalMl = settings.dailyGoalMl, glassMl = settings.glassMl,
                    fluidRestrictionMl = settings.fluidRestrictionMl, remindersEnabled = settings.remindersEnabled,
                    quietStart = settings.quietStart, quietEnd = settings.quietEnd,
                )
            }
            showNotice("Hydration preferences saved.")
            pushPrefs(settings)
        }
    }

    private suspend fun pushPrefs(settings: HydrationSettings) {
        if (!_state.value.signedIn) return
        try {
            api.setBaseUrl(_state.value.serverUrl)
            api.putWellnessPreferences(settings)
        } catch (_: ApiException) {
            // The local preference stays saved. A later save or sync will update the server.
        }
    }

    // ---- Sync ----

    private fun scheduleQuickSync() {
        if (!_state.value.signedIn || tokenStore.getToken() == null) return
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(container.appContext).enqueueUniqueWork("aura-sync-now", ExistingWorkPolicy.REPLACE, request)
    }

    fun syncNow() {
        if (_state.value.syncBusy) return
        _state.update { it.copy(syncBusy = true, syncMessage = null) }
        viewModelScope.launch {
            val outcome = container.syncManager.syncNow()
            if (outcome.unauthorized) {
                tokenStore.clear()
                _state.update {
                    it.copy(
                        syncBusy = false, signedIn = false, userEmail = null, credentials = emptyList(),
                        credentialsLoaded = false, aiConfigured = false, syncMessage = outcome.message,
                    )
                }
            } else {
                _state.update { it.copy(syncBusy = false, syncMessage = outcome.message) }
                if (outcome.success) refreshCredentialsSilently()
            }
        }
    }

    // ---- Auth ----

    fun register(email: String, password: String, name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            _state.update { it.copy(authError = "Enter your name.") }
            return
        }
        runAuth { api.register(email, password, cleanName) }
    }

    fun login(email: String, password: String) {
        runAuth { api.login(email, password) }
    }

    private fun runAuth(block: suspend () -> AuthSession) {
        if (_state.value.authBusy) return
        _state.update { it.copy(authBusy = true, authError = null) }
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                val session = block()
                tokenStore.saveSession(session.token, session.user.email, session.user.name, session.expiresAt)
                api.setBaseUrl(_state.value.serverUrl)
                restoreProfileFromServer()
                _state.update {
                    it.copy(
                        authBusy = false, authError = null, signedIn = true, userEmail = session.user.email,
                        syncMessage = "Signed in. Syncing your local records…",
                    )
                }
                pushPrefs(_state.value.hydration)
                syncNow()
                refreshCredentialsSilently()
            } catch (error: ApiException) {
                _state.update { it.copy(authBusy = false, authError = error.message) }
            } catch (_: Exception) {
                _state.update { it.copy(authBusy = false, authError = "Sign-in failed. Try again.") }
            }
        }
    }

    private suspend fun restoreProfileFromServer() {
        try {
            val remote = api.getProfile()
            val current = repo.currentProfile()
            val nextName = remote.name.trim().ifBlank { current.name }
            // Keep a theme or onboarding state chosen on this device when the server still has defaults.
            val keepLocalTheme = remote.theme == "dark" && current.themeMode != "dark"
            val nextTheme = if (keepLocalTheme) {
                current.themeMode
            } else {
                remote.theme.takeIf { it in setOf("dark", "light", "system") } ?: current.themeMode
            }
            val nextOnboarded = current.onboarded || remote.onboarded
            repo.updateProfile { it.copy(name = nextName, themeMode = nextTheme, onboarded = nextOnboarded) }
            _state.update { it.copy(name = nextName, themeMode = nextTheme, onboarded = nextOnboarded) }
            if (keepLocalTheme || (current.onboarded && !remote.onboarded)) {
                try {
                    api.updateProfile(
                        theme = if (keepLocalTheme) nextTheme else null,
                        onboarded = if (current.onboarded && !remote.onboarded) true else null,
                    )
                } catch (_: Exception) {
                    // The next profile change will push these values.
                }
            }
        } catch (_: Exception) {
            // Offline or older server: keep the local profile.
        }
    }

    fun signOut() {
        tokenStore.clear()
        _state.update {
            it.copy(
                signedIn = false, userEmail = null, credentials = emptyList(), credentialsLoaded = false,
                credentialsMessage = null, credentialsBusy = false, aiConfigured = false, syncBusy = false,
                syncMessage = "Signed out. Local logs stay on this device.",
            )
        }
    }

    // ---- Credential vault ----

    fun loadCredentials() {
        if (!_state.value.signedIn || _state.value.credentialsBusy) return
        _state.update { it.copy(credentialsBusy = true, credentialsMessage = null) }
        viewModelScope.launch { fetchCredentials(showErrors = true) }
    }

    private suspend fun fetchCredentials(showErrors: Boolean) {
        try {
            api.setBaseUrl(_state.value.serverUrl)
            val list = api.listCredentials()
            _state.update {
                it.copy(
                    credentials = list, credentialsLoaded = true, credentialsBusy = false,
                    aiConfigured = list.any { c -> c.provider == "groq" && c.isActive && c.enabled && c.status != "invalid" },
                )
            }
        } catch (error: ApiException) {
            _state.update {
                it.copy(
                    credentialsBusy = false,
                    credentialsMessage = if (showErrors) error.message else it.credentialsMessage,
                    credentialsLoaded = if (error.statusCode == 401) false else it.credentialsLoaded,
                )
            }
            if (error.statusCode == 401) expireSession()
        }
    }

    private fun refreshCredentialsSilently() {
        if (!_state.value.signedIn) return
        viewModelScope.launch { fetchCredentials(showErrors = false) }
    }

    private fun expireSession() {
        tokenStore.clear()
        _state.update {
            it.copy(
                signedIn = false, userEmail = null, credentials = emptyList(), credentialsLoaded = false,
                aiConfigured = false, syncBusy = false, credentialsBusy = false,
            )
        }
    }

    private fun credentialError(error: ApiException) {
        _state.update { it.copy(credentialsBusy = false, credentialsMessage = error.message) }
        if (error.statusCode == 401) expireSession()
    }

    fun saveCredential(slot: Int, provider: String, apiKey: String?, label: String?, makeActive: Boolean) {
        if (_state.value.credentialsBusy) return
        _state.update { it.copy(credentialsBusy = true, credentialsMessage = null) }
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                api.putCredential(slot, provider, apiKey = apiKey, label = label, isActive = if (makeActive) true else null)
                val list = api.listCredentials()
                _state.update {
                    it.copy(
                        credentials = list, credentialsLoaded = true, credentialsBusy = false,
                        aiConfigured = list.any { c -> c.provider == "groq" && c.isActive && c.enabled && c.status != "invalid" },
                        credentialsMessage = if (apiKey != null) "Key saved in slot $slot. Only a masked hint is shown from now on." else "Slot $slot is now active.",
                    )
                }
            } catch (error: ApiException) {
                credentialError(error)
            }
        }
    }

    fun testCredential(slot: Int) {
        if (_state.value.credentialsBusy) return
        _state.update { it.copy(credentialsBusy = true, credentialsMessage = null) }
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                val tested = api.testCredential(slot)
                val list = api.listCredentials()
                val message = when (tested.status) {
                    "healthy" -> "Slot $slot is healthy."
                    "invalid" -> tested.lastError ?: "The provider rejected this key."
                    "rate_limited" -> tested.lastError ?: "The provider rate limit was reached."
                    else -> tested.lastError ?: "Test finished: ${tested.status.replace('_', ' ')}."
                }
                _state.update {
                    it.copy(
                        credentials = list, credentialsLoaded = true, credentialsBusy = false, credentialsMessage = message,
                        aiConfigured = list.any { c -> c.provider == "groq" && c.isActive && c.enabled && c.status != "invalid" },
                    )
                }
            } catch (error: ApiException) {
                credentialError(error)
            }
        }
    }

    fun deleteCredential(slot: Int) {
        if (_state.value.credentialsBusy) return
        _state.update { it.copy(credentialsBusy = true, credentialsMessage = null) }
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                api.deleteCredential(slot)
                val list = api.listCredentials()
                _state.update {
                    it.copy(
                        credentials = list, credentialsBusy = false,
                        aiConfigured = list.any { c -> c.provider == "groq" && c.isActive && c.enabled && c.status != "invalid" },
                        credentialsMessage = "Deleted slot $slot. The stored key is gone.",
                    )
                }
            } catch (error: ApiException) {
                credentialError(error)
            }
        }
    }

    // ---- Assistant ----

    fun toggleVoiceReplies() {
        val next = !_state.value.voiceRepliesEnabled
        uiPrefs.edit().putBoolean("voice_replies", next).apply()
        _state.update { it.copy(voiceRepliesEnabled = next) }
    }

    fun clearChat() {
        viewModelScope.launch {
            repo.clearChat()
            _state.update { it.copy(assistantSessionId = null) }
            if (_state.value.signedIn && tokenStore.getToken() != null) {
                try {
                    api.setBaseUrl(_state.value.serverUrl)
                    api.clearAssistantHistory()
                } catch (_: Exception) {
                    // Local chat is cleared. The server copy clears on the next attempt.
                }
            }
        }
    }

    suspend fun requestServerAudio(text: String): ByteArray? {
        if (!_state.value.signedIn || tokenStore.getToken() == null) return null
        return try {
            api.setBaseUrl(_state.value.serverUrl)
            api.synthesizeSpeech(text)?.bytes
        } catch (_: Exception) {
            null
        }
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.assistantBusy) return
        viewModelScope.launch {
            repo.addChat(UUID.randomUUID().toString(), "user", clean, System.currentTimeMillis())
            _state.update { it.copy(assistantBusy = true) }
            val online = _state.value.signedIn && tokenStore.getToken() != null
            if (online) {
                try {
                    api.setBaseUrl(_state.value.serverUrl)
                    val response = api.assistantMessage(clean, _state.value.assistantSessionId, UUID.randomUUID().toString())
                    mirrorActions(response.actions)
                    repo.addChat(
                        UUID.randomUUID().toString(), "assistant", response.reply, System.currentTimeMillis(),
                        response.mode, response.notice,
                    )
                    _state.update {
                        it.copy(
                            assistantBusy = false, assistantSessionId = response.sessionId,
                            aiConfigured = response.aiConfigured, signedIn = tokenStore.getToken() != null,
                        )
                    }
                    return@launch
                } catch (error: ApiException) {
                    val expired = error.statusCode == 401
                    if (expired) expireSession()
                    val reply = runLocalAssistant(clean)
                    val notice = if (expired) {
                        "Session expired. You were signed out. The built-in assistant handled this request."
                    } else {
                        "Could not reach the AURA server. The built-in assistant handled this request."
                    }
                    repo.addChat(UUID.randomUUID().toString(), "assistant", reply, System.currentTimeMillis(), "local", notice)
                    _state.update { it.copy(assistantBusy = false) }
                    return@launch
                } catch (_: Exception) {
                    val reply = runLocalAssistant(clean)
                    repo.addChat(
                        UUID.randomUUID().toString(), "assistant", reply, System.currentTimeMillis(), "local",
                        "The AI service had a problem. The built-in assistant handled this request.",
                    )
                    _state.update { it.copy(assistantBusy = false) }
                    return@launch
                }
            }
            val reply = runLocalAssistant(clean)
            repo.addChat(UUID.randomUUID().toString(), "assistant", reply, System.currentTimeMillis(), "local", null)
            _state.update { it.copy(assistantBusy = false) }
        }
    }

    private suspend fun runLocalAssistant(text: String): String {
        val snapshot = _state.value
        val outcome = LocalAssistant.parse(text, System.currentTimeMillis(), snapshot.metrics, snapshot.hydration.glassMl)
        if (outcome.ops.isEmpty()) {
            return outcome.reply ?: "I could not understand that. Try: \"I drank 500 ml water\" or \"show my daily summary\"."
        }
        val replies = mutableListOf<String>()
        var waterTotal = snapshot.waterLogs.sumOf { it.amountMl }
        for (op in outcome.ops) {
            when (op) {
                is LocalOp.Water -> {
                    val limit = snapshot.hydration.fluidRestrictionMl
                    if (limit != null && waterTotal + op.amountMl > limit + 0.001) {
                        replies += "That entry would pass your clinician-set fluid limit of ${fmt(limit)} ml today (logged so far: ${fmt(waterTotal)} ml). Nothing was saved."
                    } else {
                        repo.addWater(op.amountMl, "assistant")
                        waterTotal += op.amountMl
                        replies += LocalAssistant.describeOp(op, snapshot.metrics)
                    }
                }
                is LocalOp.Food -> {
                    repo.addFood(op.food, op.quantity, op.mealType, "assistant")
                    replies += LocalAssistant.describeOp(op, snapshot.metrics)
                }
                is LocalOp.Study -> {
                    repo.addStudy(op.subject, op.topic, op.minutes, synced = false)
                    replies += LocalAssistant.describeOp(op, snapshot.metrics)
                }
                is LocalOp.Exercise -> {
                    repo.addExercise(op.type, op.minutes, op.intensity, synced = false)
                    replies += LocalAssistant.describeOp(op, snapshot.metrics)
                }
                is LocalOp.Sleep -> {
                    repo.addSleep(op.minutes, op.quality, source = "assistant", synced = false)
                    replies += LocalAssistant.describeOp(op, snapshot.metrics)
                }
                is LocalOp.AddTask -> {
                    val id = repo.addTask(op.title, op.dueAt, op.priority, source = "assistant")
                    if (op.dueAt != null) ReminderScheduler.schedule(container.appContext, id, op.title, op.dueAt)
                    replies += "Added task: \"${op.title}\"." + if (op.dueAt != null) " Due ${com.aura.core.common.TimeUtils.dueLabel(op.dueAt)}." else ""
                }
                is LocalOp.CompleteTask -> {
                    val match = snapshot.tasks.firstOrNull { it.status == "pending" && it.title.contains(op.query, ignoreCase = true) }
                    if (match != null) {
                        repo.completeTask(match.id)
                        replies += "Marked \"${match.title}\" as done."
                    } else {
                        replies += "I could not find a pending task that matches \"${op.query}\". Nothing changed."
                    }
                }
            }
        }
        scheduleQuickSync()
        return replies.joinToString(" ")
    }

    private suspend fun mirrorActions(actions: List<AssistantAction>) {
        for (action in actions) {
            if (!action.ok) continue
            val data = action.data ?: continue
            when (action.tool) {
                "log_water" -> {
                    val amount = data.optDouble("amount_ml", 0.0)
                    if (amount > 0) repo.addWater(amount, "assistant", parseTimestamp(data.optString("logged_at")), synced = true)
                }
                "log_food" -> {
                    val meal = data.optString("meal_type", "snack").takeIf { it in setOf("breakfast", "lunch", "dinner", "snack") } ?: "snack"
                    repo.addFoodRaw(
                        foodItemId = data.optString("food_id").takeIf { it.isNotBlank() },
                        foodName = data.optString("food_name").ifBlank { "Meal" },
                        mealType = meal,
                        quantity = data.optDouble("quantity", 1.0),
                        servingGrams = data.optDouble("serving_grams", 0.0).takeIf { !data.isNull("serving_grams") },
                        calories = data.optDouble("calories", 0.0),
                        proteinG = data.optDouble("protein_g", 0.0),
                        carbsG = data.optDouble("carbs_g", 0.0),
                        fatG = data.optDouble("fat_g", 0.0),
                        fibreG = data.optDouble("fibre_g", 0.0),
                        loggedAt = parseTimestamp(data.optString("logged_at")),
                        source = "assistant", confidence = "estimate", synced = true,
                    )
                }
                "log_study_session" -> {
                    val minutes = data.optInt("duration_min", 0)
                    if (minutes > 0) repo.addStudy(
                        subject = data.optString("subject").ifBlank { "Study" },
                        topic = data.optString("topic").takeIf { it.isNotBlank() && !data.isNull("topic") },
                        durationMin = minutes,
                        studiedAt = parseTimestamp(data.optString("studied_at")),
                        synced = true,
                    )
                }
                "log_exercise" -> {
                    val minutes = data.optInt("duration_min", 0)
                    if (minutes > 0) repo.addExercise(
                        activityType = data.optString("activity_type").ifBlank { "other" },
                        durationMin = minutes,
                        intensity = data.optString("intensity", "moderate"),
                        loggedAt = parseTimestamp(data.optString("logged_at")),
                        synced = true,
                    )
                }
                "log_sleep" -> {
                    val minutes = data.optInt("duration_min", 0)
                    if (minutes > 0) repo.addSleep(
                        durationMin = minutes,
                        quality = if (data.isNull("quality")) null else data.optInt("quality", 0).takeIf { it in 1..5 },
                        loggedAt = parseTimestamp(data.optString("logged_at")),
                        source = "assistant", synced = true,
                    )
                }
                "create_task" -> {
                    val title = data.optString("title").trim()
                    if (title.isNotEmpty()) {
                        val due = data.optString("due_at").takeIf { it.isNotBlank() && !data.isNull("due_at") }?.let(::parseTimestamp)
                        repo.addTask(
                            title = title, dueAt = due, priority = data.optString("priority", "normal"),
                            source = "assistant", synced = true,
                        )
                    }
                }
                "complete_task" -> {
                    val title = data.optString("title").trim()
                    if (title.isNotEmpty()) repo.completeTaskByTitleSynced(title, parseTimestamp(data.optString("completed_at")))
                }
            }
        }
    }

    private fun parseTimestamp(value: String?): Long = try {
        if (value.isNullOrBlank()) System.currentTimeMillis() else OffsetDateTime.parse(value).toInstant().toEpochMilli()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }

    // ---- Research ----

    fun research(query: String) {
        val clean = query.trim().take(300)
        if (clean.length < 2 || _state.value.researchBusy) return
        if (!_state.value.signedIn || tokenStore.getToken() == null) {
            _state.update { it.copy(researchError = "Sign in from Settings to use research.", researchAnswer = null, researchSources = emptyList()) }
            return
        }
        _state.update { it.copy(researchBusy = true, researchError = null, researchAnswer = null, researchSources = emptyList()) }
        viewModelScope.launch {
            try {
                api.setBaseUrl(_state.value.serverUrl)
                val response = api.assistantMessage("search $clean", null, UUID.randomUUID().toString())
                val action = response.actions.firstOrNull { it.tool == "web_search" }
                if (action != null) {
                    if (!action.ok) {
                        _state.update { it.copy(researchBusy = false, researchError = action.message.ifBlank { response.reply }) }
                    } else {
                        val data = action.data
                        val sources = parseSources(data?.optJSONArray("sources"))
                        _state.update {
                            it.copy(
                                researchBusy = false, researchAnswer = action.message.ifBlank { response.reply },
                                researchSources = sources, researchError = null,
                            )
                        }
                    }
                } else {
                    _state.update {
                        it.copy(
                            researchBusy = false, researchAnswer = response.reply,
                            researchSources = emptyList(), researchError = null,
                        )
                    }
                }
            } catch (error: ApiException) {
                if (error.statusCode == 401) expireSession()
                _state.update { it.copy(researchBusy = false, researchError = error.message) }
            } catch (_: Exception) {
                _state.update { it.copy(researchBusy = false, researchError = "Research failed. Try again shortly.") }
            }
        }
    }

    private fun parseSources(array: JSONArray?): List<com.aura.core.common.ResearchSource> {
        if (array == null) return emptyList()
        val list = mutableListOf<com.aura.core.common.ResearchSource>()
        for (i in 0 until array.length()) {
            val item: JSONObject = array.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            list += com.aura.core.common.ResearchSource(
                title = item.optString("title").ifBlank { url },
                url = url,
                snippet = item.optString("snippet"),
            )
        }
        return list
    }

    private fun fmt(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.0f", value)

    private fun fmtQty(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { AuraViewModel(container) }
        }
    }
}
