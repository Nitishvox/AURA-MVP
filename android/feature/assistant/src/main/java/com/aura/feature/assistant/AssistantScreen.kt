package com.aura.feature.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aura.core.common.ChatMessage
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraSpinner
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.GlassSurface
import com.aura.core.voice.VoiceController
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

private enum class VoiceState { IDLE, LISTENING, THINKING, SPEAKING }

private val SUGGESTIONS = listOf(
    "I studied Python for 2 hours and completed inheritance",
    "I drank 500 ml water",
    "I ate 2 idlis for breakfast",
    "Plan my day",
)

@Composable
fun AssistantScreen(
    messages: List<ChatMessage>,
    busy: Boolean,
    aiConfigured: Boolean,
    signedIn: Boolean,
    voiceRepliesEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onSend: (String) -> Unit,
    onClearChat: () -> Unit,
    requestServerAudio: suspend (String) -> ByteArray?,
    onOpenSettings: () -> Unit,
) {
    val extras = AuraTheme.extras
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val voice = remember { VoiceController(context) }
    val inputFocus = remember { FocusRequester() }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }

    var input by rememberSaveable { mutableStateOf("") }
    var voiceState by remember { mutableStateOf(VoiceState.IDLE) }
    var voiceHint by remember { mutableStateOf<String?>(null) }
    var awaitingReply by remember { mutableStateOf(false) }
    var speakingId by remember { mutableStateOf<String?>(null) }
    var speechToken by remember { mutableIntStateOf(0) }
    val latestAssistant = messages.lastOrNull { it.role == "assistant" }
    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "micPulseAlpha",
    )

    fun submit(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || busy) return
        // A new message interrupts any reply that is still being spoken.
        if (voiceState == VoiceState.SPEAKING || speakingId != null) {
            speechToken += 1
            speakingId = null
            voice.stop()
        }
        input = ""
        awaitingReply = true
        voiceState = VoiceState.THINKING
        voiceHint = null
        onSend(clean)
    }

    var launchRecognizer: () -> Unit = {}
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull { !it.isNullOrBlank() }
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            voiceHint = null
            submit(spoken)
        } else {
            voiceState = VoiceState.IDLE
            voiceHint = "Voice input was cancelled or not recognised. Tap Type instead or write below."
        }
    }
    launchRecognizer = {
        // Speech is converted to text by the phone's recognition service, then sent as a normal message.
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to AURA")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            speechLauncher.launch(intent)
            voiceState = VoiceState.LISTENING
            voiceHint = null
        } catch (_: Exception) {
            voiceState = VoiceState.IDLE
            voiceHint = "No speech recognition service is available. Tap Type instead or write your message below."
            try {
                inputFocus.requestFocus()
            } catch (_: Exception) {
                // The input field may not be attached yet; the user can still tap it.
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchRecognizer()
        } else {
            voiceState = VoiceState.IDLE
            voiceHint = "Microphone permission is needed for voice input. You can type instead."
        }
    }

    fun onMicTap() {
        if (voiceState == VoiceState.LISTENING) {
            voiceState = VoiceState.IDLE
            return
        }
        if (voiceState == VoiceState.SPEAKING || speakingId != null) {
            // Barge-in: stop playback immediately, cancel any pending audio fetch, then listen.
            speechToken += 1
            awaitingReply = false
            speakingId = null
            voiceState = VoiceState.IDLE
            voice.stop()
        }
        if (busy) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            launchRecognizer()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Speak only fresh replies from this screen session. Messages loaded from the database stay silent.
    LaunchedEffect(busy, latestAssistant?.id, voiceRepliesEnabled, speechToken) {
        if (busy) return@LaunchedEffect
        if (!awaitingReply) {
            if (voiceState == VoiceState.THINKING) voiceState = VoiceState.IDLE
            return@LaunchedEffect
        }
        val message = latestAssistant ?: return@LaunchedEffect
        awaitingReply = false
        voiceHint = message.notice
        if (!voiceRepliesEnabled) {
            voiceState = VoiceState.IDLE
            return@LaunchedEffect
        }
        val token = speechToken
        voiceState = VoiceState.SPEAKING
        speakingId = message.id
        val onDone: () -> Unit = {
            if (speakingId == message.id && speechToken == token) {
                speakingId = null
                voiceState = VoiceState.IDLE
            }
        }
        try {
            val chunks = splitForSpeech(message.content)
            if (chunks.isEmpty()) {
                onDone()
                return@LaunchedEffect
            }
            var spokenByServer = true
            for ((index, chunk) in chunks.withIndex()) {
                if (speechToken != token) return@LaunchedEffect
                val audio = requestServerAudio(chunk)
                if (speechToken != token) return@LaunchedEffect
                if (audio != null) {
                    awaitPlayback(voice, audio)
                    if (speechToken != token) return@LaunchedEffect
                } else {
                    // Server voice is unavailable. The device voice speaks this part and the rest.
                    val remaining = chunks.drop(index).joinToString(" ")
                    voice.speak(remaining, onDone)
                    spokenByServer = false
                    break
                }
            }
            if (spokenByServer && speechToken == token) onDone()
        } catch (_: CancellationException) {
            throw CancellationException()
        } catch (_: Exception) {
            if (speechToken == token) voice.speak(message.content, onDone)
        }
    }

    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty() || busy) {
            val target = listState.layoutInfo.totalItemsCount - 1
            if (target >= 0) {
                try {
                    listState.animateScrollToItem(target)
                } catch (_: Exception) {
                    // Layout is still settling; the next recomposition will scroll.
                }
            }
        }
    }

    val statusText = when {
        busy || voiceState == VoiceState.THINKING -> "Thinking…"
        voiceState == VoiceState.LISTENING -> "Listening…"
        voiceState == VoiceState.SPEAKING -> "Speaking — tap the mic to interrupt"
        else -> if (signedIn) {
            if (aiConfigured) "Groq GPT-OSS-120B ready" else "Built-in assistant · add a key in Settings for AI chat"
        } else "Built-in assistant · works offline"
    }
    val statusColor = when {
        busy || voiceState == VoiceState.THINKING -> extras.amber
        voiceState == VoiceState.LISTENING -> extras.pink
        voiceState == VoiceState.SPEAKING -> extras.violet
        aiConfigured && signedIn -> extras.mint
        else -> extras.muted
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(bottom = 112.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Assistant", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(6.dp))
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = extras.muted, maxLines = 1)
                }
            }
            AuraChip(
                text = if (voiceRepliesEnabled) "Voice on" else "Voice off",
                selected = voiceRepliesEnabled,
                onClick = {
                    if (voiceRepliesEnabled) {
                        speechToken += 1
                        awaitingReply = false
                        speakingId = null
                        voiceState = VoiceState.IDLE
                        voice.stop()
                    }
                    onToggleVoice()
                },
                accent = extras.violet,
            )
            if (messages.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                AuraChip(text = "Clear", selected = false, onClick = {
                    speechToken += 1
                    awaitingReply = false
                    speakingId = null
                    voiceState = VoiceState.IDLE
                    voice.stop()
                    onClearChat()
                })
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item(key = "intro") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        GlassSurface(modifier = Modifier.widthIn(max = 330.dp)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "Hi, I'm AURA. Tap the mic to speak or write below. Tell me what you did today, ask for a summary, or ask me to plan your day. " +
                                        "I only save actions you clearly ask for.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("Built-in + Groq when connected", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                            }
                        }
                    }
                }
                if (!signedIn) {
                    item(key = "offline-note") {
                        GlassSurface(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSettings)) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Using the built-in assistant offline. Sign in and add a Groq key in Settings to chat with GPT-OSS-120B.",
                                    style = MaterialTheme.typography.bodySmall, color = extras.muted, modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { message ->
                MessageBubble(message)
            }
            if (busy) {
                item(key = "typing") {
                    GlassSurface(modifier = Modifier.widthIn(max = 240.dp)) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AuraSpinner(size = 16.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("AURA is thinking…", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                        }
                    }
                }
            }
            item(key = "disclaimer") {
                Text(
                    "AURA can make mistakes. Check important health, nutrition and research information.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.muted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SUGGESTIONS.forEach { suggestion ->
                AuraChip(text = suggestion, selected = false, onClick = { submit(suggestion) }, accent = extras.violet)
            }
        }

        val currentHint = voiceHint
        if (currentHint != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    currentHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.amber,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Type instead",
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.mint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            voiceHint = null
                            try {
                                inputFocus.requestFocus()
                            } catch (_: Exception) {
                                // The text field below is always available to tap.
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            GlassSurface(modifier = Modifier.weight(1f), corner = 28.dp) {
                Row(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AuraTextField(
                        value = input,
                        onValueChange = { input = it.take(1500) },
                        placeholder = "Type a message or tap the mic…",
                        modifier = Modifier.weight(1f).focusRequester(inputFocus),
                        singleLine = false,
                        imeAction = ImeAction.Send,
                        onImeAction = { submit(input) },
                    )
                    Spacer(Modifier.width(4.dp))
                    val canSend = input.isNotBlank() && !busy
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .alpha(if (canSend) 1f else 0.35f)
                            .clip(CircleShape)
                            .background(if (canSend) extras.mint else extras.track)
                            .clickable(enabled = canSend) { submit(input) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Send, contentDescription = "Send message", tint = Color(0xFF06131D), modifier = Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            val micColors = when (voiceState) {
                VoiceState.LISTENING -> listOf(extras.pink, extras.violet)
                VoiceState.SPEAKING -> listOf(extras.coral, extras.amber)
                else -> listOf(extras.mint, extras.blue)
            }
            val micActive = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING
            Box(contentAlignment = Alignment.Center) {
                if (micActive) {
                    val ringColor = if (voiceState == VoiceState.LISTENING) extras.pink else extras.coral
                    Canvas(modifier = Modifier.size(70.dp)) {
                        drawCircle(
                            color = ringColor.copy(alpha = pulse * 0.55f),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(micColors))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable { onMicTap() },
                    contentAlignment = Alignment.Center,
                ) {
                    MicGlyph(modifier = Modifier.size(26.dp), tint = Color(0xFF06131D))
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val extras = AuraTheme.extras
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = if (message.role == "user") Alignment.End else Alignment.Start) {
        if (message.role == "user") {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                    .background(Brush.horizontalGradient(listOf(extras.mint.copy(alpha = 0.22f), extras.blue.copy(alpha = 0.18f))))
                    .border(1.dp, extras.mint.copy(alpha = 0.28f), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Text(message.content, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        } else {
            GlassSurface(modifier = Modifier.widthIn(max = 330.dp)) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Text(message.content, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = if (message.mode == "llm") "Groq · GPT-OSS-120B" else "Built-in assistant"
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (message.mode == "llm") extras.violet else extras.muted))
                        Spacer(Modifier.width(5.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = if (message.mode == "llm") extras.violet else extras.muted)
                        Text("  ·  ${TimeUtils.clockTime(message.timestamp)}", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                    }
                }
            }
            val noticeText = message.notice
            if (!noticeText.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(noticeText, style = MaterialTheme.typography.bodySmall, color = extras.amber, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

/** Split a reply into short parts so server speech is not cut at the provider limit. */
private fun splitForSpeech(text: String, maxChars: Int = 500): List<String> {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return emptyList()
    val chunks = mutableListOf<String>()
    var rest = clean
    while (rest.length > maxChars) {
        val window = rest.substring(0, maxChars)
        val cut = window.lastIndexOf(' ').takeIf { it >= maxChars / 2 } ?: window.length
        chunks += rest.substring(0, cut).trim()
        rest = rest.substring(cut).trim()
    }
    if (rest.isNotEmpty()) chunks += rest
    return chunks
}

private suspend fun awaitPlayback(voice: VoiceController, bytes: ByteArray) {
    suspendCancellableCoroutine { continuation ->
        voice.playAudio(bytes) {
            if (continuation.isActive) continuation.resume(Unit)
        }
    }
}

@Composable
private fun MicGlyph(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.36f, h * 0.06f),
            size = Size(w * 0.28f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
        )
        drawArc(
            color = tint,
            startAngle = 10f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.26f),
            size = Size(w * 0.60f, h * 0.52f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(tint, Offset(w * 0.5f, h * 0.76f), Offset(w * 0.5f, h * 0.92f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.33f, h * 0.92f), Offset(w * 0.67f, h * 0.92f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
