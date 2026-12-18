package com.aura.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aura.core.common.CredentialInfo
import com.aura.core.designsystem.AuraSpinner
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.SecondaryButton
import com.aura.core.designsystem.SegmentedTabs

@Composable
fun SettingsScreen(
    name: String,
    themeMode: String,
    serverUrl: String,
    serverKeySet: Boolean,
    signedIn: Boolean,
    userEmail: String?,
    syncLabel: String,
    syncMessage: String?,
    syncBusy: Boolean,
    authBusy: Boolean,
    authError: String?,
    credentials: List<CredentialInfo>,
    credentialsLoaded: Boolean,
    credentialsBusy: Boolean,
    credentialsMessage: String?,
    onRename: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onServerUrlChange: (String) -> Unit,
    onServerKeyChange: (String) -> Unit,
    onClearServerKey: () -> Unit,
    onTestConnection: () -> Unit,
    onRegister: (email: String, password: String, name: String) -> Unit,
    onLogin: (email: String, password: String) -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onLoadCredentials: () -> Unit,
    onSaveCredential: (slot: Int, provider: String, apiKey: String?, label: String?, makeActive: Boolean) -> Unit,
    onTestCredential: (slot: Int) -> Unit,
    onDeleteCredential: (slot: Int) -> Unit,
) {
    val extras = AuraTheme.extras
    var nameText by remember(name) { mutableStateOf(name) }
    var urlText by remember(serverUrl) { mutableStateOf(serverUrl) }
    var serverKeyText by rememberSaveable { mutableStateOf("") }
    var authMode by rememberSaveable { mutableStateOf("Sign in") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var accountName by rememberSaveable { mutableStateOf("") }
    var provider by rememberSaveable { mutableStateOf("groq") }
    var slotText by rememberSaveable { mutableStateOf("1") }
    var keyLabel by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    val themeDisplay = themeMode.replaceFirstChar { it.uppercase() }

    LaunchedEffect(signedIn) {
        if (signedIn) onLoadCredentials()
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(bottom = 112.dp)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text("Profile, server, account and AI providers.", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Profile", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(10.dp))
                    AuraTextField(nameText, { nameText = it.take(60) }, "Your name", label = "Display name", modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Save name",
                        onClick = { onRename(nameText.trim()) },
                        enabled = nameText.trim().isNotEmpty() && nameText.trim() != name,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Appearance", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                    Spacer(Modifier.height(6.dp))
                    SegmentedTabs(
                        options = listOf("Dark", "Light", "System"),
                        selected = themeDisplay,
                        onSelect = { onThemeChange(it.lowercase()) },
                    )
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Server and sync", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    AuraTextField(
                        value = urlText,
                        onValueChange = { urlText = it.take(200) },
                        placeholder = "https://your-app.vercel.app",
                        label = "AURA server URL",
                        keyboardType = KeyboardType.Uri,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "Save URL",
                            onClick = { onServerUrlChange(urlText.trim()) },
                            enabled = urlText.trim() != serverUrl && urlText.trim().isNotEmpty(),
                            accent = extras.blue,
                        )
                        SecondaryButton(
                            text = if (syncBusy) "Checking…" else "Test connection",
                            onClick = onTestConnection,
                            enabled = !syncBusy && urlText.isNotBlank(),
                            accent = extras.mint,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Paste your Vercel URL (HTTPS is added if you omit it). Emulator only: http://10.0.2.2:8000. Cleartext HTTP is allowed only for 10.0.2.2 / localhost during development.",
                        style = MaterialTheme.typography.bodySmall, color = extras.muted,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("Server access key", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (serverKeySet) "Access key saved on this device. Requests are signed and encrypted."
                        else "No access key saved. Add the key from your server setup if the server asks for one.",
                        style = MaterialTheme.typography.bodySmall, color = if (serverKeySet) extras.mint else extras.muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    AuraTextField(
                        value = serverKeyText,
                        onValueChange = { serverKeyText = it.trim().take(256) },
                        placeholder = "Paste the AURA_CLIENT_SECRET value",
                        label = "Access key (write-only)",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        imeAction = ImeAction.Done,
                        onImeAction = {
                            if (serverKeyText.trim().length >= 24) {
                                onServerKeyChange(serverKeyText)
                                serverKeyText = ""
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "Save key",
                            onClick = {
                                onServerKeyChange(serverKeyText)
                                serverKeyText = ""
                            },
                            enabled = serverKeyText.trim().length >= 24,
                            accent = extras.mint,
                        )
                        if (serverKeySet) SecondaryButton(text = "Remove key", onClick = onClearServerKey, accent = extras.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "The key is stored encrypted with Android Keystore and is never shown again. Each request is signed with HMAC-SHA256 and its body is sealed with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall, color = extras.muted,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (signedIn) "Signed in as ${userEmail ?: "your account"}" else "Not signed in. Local logging works on this device without an account.",
                        style = MaterialTheme.typography.bodyMedium, color = if (signedIn) extras.mint else extras.muted,
                    )
                    Text(syncLabel, style = MaterialTheme.typography.bodySmall, color = extras.muted)
                    if (signedIn) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PrimaryButton(
                                text = if (syncBusy) "Syncing…" else "Sync now",
                                onClick = onSyncNow,
                                enabled = !syncBusy,
                            )
                            SecondaryButton(text = "Sign out", onClick = onSignOut, accent = extras.muted)
                        }
                    }
                    if (!syncMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(syncMessage, style = MaterialTheme.typography.bodySmall, color = extras.amber)
                    }
                }
            }

            if (!signedIn) {
                item {
                    GlassCard(corner = 24.dp, padding = 18.dp) {
                        Text("Account", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Create an account to back up logs to your AURA server and manage AI keys. Tokens are encrypted with the Android Keystore.",
                            style = MaterialTheme.typography.bodySmall, color = extras.muted,
                        )
                        Spacer(Modifier.height(12.dp))
                        SegmentedTabs(options = listOf("Sign in", "Create account"), selected = authMode, onSelect = { authMode = it })
                        Spacer(Modifier.height(10.dp))
                        if (authMode == "Create account") {
                            AuraTextField(accountName, { accountName = it.take(60) }, "Your name", label = "Name", modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                        }
                        AuraTextField(
                            email, { email = it.trim() }, "you@example.com", label = "Email", keyboardType = KeyboardType.Email,
                            modifier = Modifier.fillMaxWidth(), imeAction = ImeAction.Next,
                        )
                        Spacer(Modifier.height(8.dp))
                        AuraTextField(
                            password, { password = it.take(128) }, "At least 8 characters", label = "Password",
                            keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(), imeAction = ImeAction.Done,
                            onImeAction = {
                                if (!authBusy) {
                                    if (authMode == "Create account") onRegister(email, password, accountName) else onLogin(email, password)
                                }
                            },
                        )
                        if (!authError.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(authError, style = MaterialTheme.typography.bodySmall, color = extras.danger)
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton(
                            text = when {
                                authBusy -> "Please wait…"
                                authMode == "Create account" -> "Create account"
                                else -> "Sign in"
                            },
                            onClick = {
                                if (authMode == "Create account") onRegister(email, password, accountName) else onLogin(email, password)
                            },
                            enabled = !authBusy && email.isNotBlank() && password.length >= 8 && (authMode != "Create account" || accountName.isNotBlank()),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("After sign-in, pending local records sync automatically. Signing out keeps your local data on this device.", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                    }
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("AI key vault", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "25 slots: 15 primary, 5 emergency, 5 reserved. Keys are encrypted on the server and never shown again after saving. " +
                            "Only one key per provider is active. AURA does not rotate keys to bypass provider limits.",
                        style = MaterialTheme.typography.bodySmall, color = extras.muted,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!signedIn) {
                        Text("Sign in above to add, test, activate or delete provider keys.", style = MaterialTheme.typography.bodyMedium, color = extras.amber)
                    } else {
                        if (credentialsBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AuraSpinner(size = 16.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Updating the vault…", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (!credentialsMessage.isNullOrBlank()) {
                            Text(credentialsMessage, style = MaterialTheme.typography.bodySmall, color = extras.amber, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        if (credentials.isEmpty() && !credentialsBusy) {
                            Text(
                                if (credentialsLoaded) "No keys saved yet. Add a Groq key for GPT-OSS-120B chat or an Inworld key for premium voice."
                                else "Loading saved keys…",
                                style = MaterialTheme.typography.bodyMedium, color = extras.muted,
                            )
                            Spacer(Modifier.height(8.dp))
                            if (!credentialsLoaded) SecondaryButton("Load credentials", onClick = onLoadCredentials, accent = extras.blue)
                        }
                        credentials.forEach { credential ->
                            CredentialRow(
                                credential = credential,
                                busy = credentialsBusy,
                                onActivate = { onSaveCredential(credential.slot, credential.provider, null, null, true) },
                                onTest = { onTestCredential(credential.slot) },
                                onDelete = { onDeleteCredential(credential.slot) },
                            )
                            Spacer(Modifier.height(8.dp))
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Add or replace a key", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(8.dp))
                        SegmentedTabs(
                            options = listOf("Groq", "Inworld", "Tavily"),
                            selected = provider.replaceFirstChar { it.uppercase() },
                            onSelect = { provider = it.lowercase() },
                        )
                        Spacer(Modifier.height(8.dp))
                        val slotKind = slotKindLabel(slotText.toIntOrNull())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AuraTextField(
                                value = slotText,
                                onValueChange = { slotText = it.filter { ch -> ch.isDigit() }.take(2) },
                                placeholder = "1–25", label = "Slot", keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1f),
                            )
                            AuraTextField(
                                value = keyLabel,
                                onValueChange = { keyLabel = it.take(60) },
                                placeholder = "e.g. Personal Groq", label = "Label (optional)",
                                modifier = Modifier.weight(2f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "$slotKind · model: ${providerModel(provider)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (slotText.toIntOrNull() == 16 || slotText.toIntOrNull() in 17..20) extras.amber else extras.muted,
                        )
                        Spacer(Modifier.height(8.dp))
                        AuraTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it.trim().take(512) },
                            placeholder = "Paste the API key",
                            label = "API key (write-only)",
                            keyboardType = KeyboardType.Password,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            imeAction = ImeAction.Done,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when (provider) {
                                "groq" -> "Groq key for openai/gpt-oss-120b. Model is not silently substituted."
                                "inworld" -> "Inworld credentials for inworld-tts-2-flash. Voice audio is synthesised on the server."
                                else -> "Tavily key for source-backed research. Falls back to DuckDuckGo when absent."
                            },
                            style = MaterialTheme.typography.bodySmall, color = extras.muted,
                        )
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton(
                            text = "Save key in slot",
                            onClick = {
                                val slot = slotText.toIntOrNull()
                                if (slot != null && slot in 1..25) {
                                    onSaveCredential(slot, provider, apiKey.trim(), keyLabel.trim().ifBlank { null }, false)
                                    apiKey = ""
                                    keyLabel = ""
                                }
                            },
                            enabled = !credentialsBusy && apiKey.trim().length >= 8 && (slotText.toIntOrNull() ?: 0) in 1..25,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "After saving, only a masked hint such as ••••1234 is shown. Emergency keys never activate automatically. Reserved slots are stored but cannot be active.",
                            style = MaterialTheme.typography.bodySmall, color = extras.muted,
                        )
                    }
                }
            }

            item {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Privacy and safety", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• Logs are stored locally first and pushed to your server after sign-in.\n" +
                            "• Raw voice audio is not stored by AURA. Spoken text is sent to the server only for assistant requests and is not written to server logs.\n" +
                            "• Health logs stay out of ordinary HTTP logs and are never used for ads.\n" +
                            "• AI agents can call only registered tools. AURA cannot grant itself permissions, delete records, share health data, place calls or change Android settings.\n" +
                            "• Nutrition values are estimates. Wellness scores are not medical measurements.",
                        style = MaterialTheme.typography.bodySmall, color = extras.muted,
                    )
                }
            }

            item {
                Text("AURA 0.1.0 · Kotlin + Jetpack Compose · FastAPI · Rust helpers", style = MaterialTheme.typography.labelSmall, color = extras.muted, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

@Composable
private fun CredentialRow(
    credential: CredentialInfo,
    busy: Boolean,
    onActivate: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val extras = AuraTheme.extras
    var confirmDelete by remember { mutableStateOf(false) }
    val statusColor = when (credential.status) {
        "healthy" -> extras.mint
        "rate_limited" -> extras.amber
        "invalid", "error" -> extras.danger
        else -> extras.muted
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(extras.glassBottom)
            .border(1.dp, extras.glassBorder, shape)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
            Spacer(Modifier.width(6.dp))
            Text(credential.displayName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (credential.isActive) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(extras.mint.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("Active", style = MaterialTheme.typography.labelSmall, color = extras.mint)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Slot ${credential.slot} · ${credential.kind} · ${credential.provider} · ${credential.model?.ifBlank { "no model" } ?: "no model"}",
            style = MaterialTheme.typography.labelSmall, color = extras.muted,
        )
        Text("Key ${credential.hint} · ${credential.status.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall, color = statusColor)
        val lastError = credential.lastError
        if (!lastError.isNullOrBlank()) {
            Text(lastError, style = MaterialTheme.typography.labelSmall, color = extras.amber)
        }
        val testedAt = credential.lastTestedAt
        if (testedAt != null) {
            Text("Last checked: ${testedAt.take(16).replace('T', ' ')} UTC", style = MaterialTheme.typography.labelSmall, color = extras.muted)
        }
        Spacer(Modifier.height(8.dp))
        if (confirmDelete) {
            Text("Delete slot ${credential.slot}? The stored key cannot be recovered.", style = MaterialTheme.typography.bodySmall, color = extras.danger)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Confirm delete", onClick = { confirmDelete = false; onDelete() }, enabled = !busy, accent = extras.danger)
                SecondaryButton("Cancel", onClick = { confirmDelete = false }, accent = extras.muted)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!credential.isActive && credential.kind != "reserved" && credential.enabled) {
                    SecondaryButton("Activate", onClick = onActivate, enabled = !busy, accent = extras.mint)
                }
                SecondaryButton("Test", onClick = onTest, enabled = !busy, accent = extras.blue)
                SecondaryButton("Delete", onClick = { confirmDelete = true }, enabled = !busy, accent = extras.danger)
            }
        }
    }
}

private fun slotKindLabel(slot: Int?): String = when (slot) {
    null -> "Enter a slot from 1 to 25"
    in 1..15 -> "Primary workload slot"
    in 16..20 -> "Emergency slot"
    in 21..25 -> "Reserved slot (stored only, cannot be active)"
    else -> "Slot must be 1–25"
}

private fun providerModel(provider: String): String = when (provider) {
    "groq" -> "openai/gpt-oss-120b"
    "inworld" -> "inworld-tts-2-flash"
    else -> "Tavily search"
}
