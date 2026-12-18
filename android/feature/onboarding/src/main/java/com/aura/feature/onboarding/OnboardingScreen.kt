package com.aura.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.core.designsystem.AuraBackground
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraWordmark
import com.aura.core.designsystem.GlassCard

@Composable
fun OnboardingScreen(onStart: () -> Unit) {
    val extras = AuraTheme.extras
    AuraBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(18.dp)
        ) {
            GlassCard(modifier = Modifier.fillMaxSize(), onClick = onStart, corner = 34.dp, padding = 26.dp) {
                AuraWordmark(fontSize = 40.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "PRIVACY-FIRST  ·  VOICE-FIRST  ·  ANDROID",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.muted,
                    letterSpacing = 1.4.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Keep track\nof your Life",
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 46.sp,
                    lineHeight = 50.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    "Your private companion for learning, food, hydration, movement, sleep and daily plans. " +
                        "AURA understands your intent and acts only on what you authorise.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = extras.muted,
                )
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Let's Start", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                        Spacer(Modifier.height(2.dp))
                        Text("No account needed to begin", style = MaterialTheme.typography.bodySmall, color = extras.muted)
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onStart),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "Start AURA", tint = Color(0xFF0B0A1D))
                    }
                }
            }
        }
    }
}
