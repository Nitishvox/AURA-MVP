package com.aura.feature.research

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.aura.core.common.ResearchSource
import com.aura.core.designsystem.AuraSpinner
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.SecondaryButton

@Composable
fun ResearchScreen(
    signedIn: Boolean,
    busy: Boolean,
    answer: String?,
    sources: List<ResearchSource>,
    error: String?,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val extras = AuraTheme.extras
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    fun submit() {
        val clean = query.trim()
        if (clean.length >= 2 && !busy) onSearch(clean)
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Research", subtitle = "Source-backed web answers", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassCard(corner = 24.dp, padding = 18.dp) {
                Text("Ask a research question", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    "AURA uses Tavily when the server has a key, and the DuckDuckGo Instant Answer API otherwise. Results are cached for one day.",
                    style = MaterialTheme.typography.bodySmall, color = extras.muted,
                )
                Spacer(Modifier.height(12.dp))
                AuraTextField(
                    value = query,
                    onValueChange = { query = it.take(300) },
                    placeholder = "e.g. WHO physical activity guidelines adults",
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = extras.muted) },
                    imeAction = ImeAction.Search,
                    onImeAction = { submit() },
                )
                Spacer(Modifier.height(10.dp))
                if (signedIn) {
                    PrimaryButton(
                        text = if (busy) "Searching…" else "Search the web",
                        onClick = { submit() },
                        enabled = query.trim().length >= 2 && !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text("Sign in from Settings to use research. Provider keys stay on your server.", style = MaterialTheme.typography.bodySmall, color = extras.amber)
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Open Settings", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
                }
            }

            if (busy) {
                GlassCard(corner = 22.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AuraSpinner()
                        Spacer(Modifier.width(10.dp))
                        Text("Looking for sources…", style = MaterialTheme.typography.bodyMedium, color = extras.muted)
                    }
                }
            }

            if (error != null) {
                GlassCard(corner = 22.dp, padding = 16.dp) {
                    Text(error, style = MaterialTheme.typography.bodyMedium, color = extras.amber)
                }
            }

            if (answer != null) {
                GlassCard(corner = 24.dp, padding = 18.dp) {
                    Text("Answer", style = MaterialTheme.typography.labelMedium, color = extras.blue)
                    Spacer(Modifier.height(6.dp))
                    Text(answer, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            if (sources.isNotEmpty()) {
                Text("Sources (${sources.size})", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                sources.forEachIndexed { index, source ->
                    GlassCard(
                        corner = 20.dp, padding = 14.dp,
                        onClick = {
                            if (source.url.startsWith("http://") || source.url.startsWith("https://")) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                                } catch (_: Exception) {
                                    // No browser available; the URL stays visible below.
                                }
                            }
                        },
                    ) {
                        Text("${index + 1}. ${source.title}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(3.dp))
                        Text(source.url, style = MaterialTheme.typography.labelSmall, color = extras.blue, maxLines = 2)
                        if (source.snippet.isNotBlank()) {
                            Spacer(Modifier.height(5.dp))
                            Text(source.snippet, style = MaterialTheme.typography.bodySmall, color = extras.muted, maxLines = 4)
                        }
                    }
                }
            } else if (answer != null && !busy) {
                EmptyState("No source links returned", "Treat this answer as unverified and check a trusted source before relying on it.")
            }

            Text(
                "Always check the original sources. Search results can be incomplete, outdated or wrong. AURA does not continuously track your location.",
                style = MaterialTheme.typography.bodySmall, color = extras.muted, modifier = Modifier.padding(bottom = 20.dp),
            )
        }
    }
}
