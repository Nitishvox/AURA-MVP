package com.aura.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun AuraBackground(content: @Composable BoxScope.() -> Unit) {
    val extras = AuraTheme.extras
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(extras.backgroundTop, extras.backgroundBottom)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(extras.glowA, Color.Transparent),
                    center = Offset(size.width * 0.05f, size.height * 0.10f),
                    radius = size.width * 0.85f,
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.05f, size.height * 0.10f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(extras.glowB, Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height * 0.72f),
                    radius = size.width * 0.95f,
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.95f, size.height * 0.72f),
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    corner: Dp = 24.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(corner)
    val base = modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(extras.glassTop, extras.glassBottom)))
        .border(1.dp, extras.glassBorder, shape)
    val clickable = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(modifier = clickable.padding(padding), content = content)
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(extras.glassTop, extras.glassBottom)))
            .border(1.dp, extras.glassBorder, shape),
        content = content,
    )
}

@Composable
fun AuraWordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 28.sp, color: Color = AuraTheme.extras.mint) {
    Text(
        text = "AURA",
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.Black,
        letterSpacing = (fontSize.value * 0.26f).sp,
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
fun AuraTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val extras = AuraTheme.extras
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(extras.glassTop)
                    .border(1.dp, extras.glassBorder, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = extras.muted)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(52.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(extras.mint, extras.blue)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color(0xFF06131D), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color(0xFF06131D), fontSize = 15.sp)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, accent: Color? = null) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(50)
    val color = accent ?: extras.mint
    Box(
        modifier = modifier
            .height(46.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.45f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
fun AuraChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Color = AuraTheme.extras.mint) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.20f) else extras.glassBottom)
            .border(1.dp, if (selected) accent.copy(alpha = 0.8f) else extras.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null) {
    val extras = AuraTheme.extras
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) {
            Text(
                actionText,
                style = MaterialTheme.typography.labelLarge,
                color = extras.mint,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Four-segment ring for the overview, or a single gradient ring when [segmented] is false.
 * The centre shows the numeric score and its label.
 */
@Composable
fun ScoreRing(
    score: Double,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    strokeWidth: Dp = 20.dp,
    segmented: Boolean = true,
    scoreTextSize: TextUnit = 48.sp,
    caption: String? = null,
) {
    val extras = AuraTheme.extras
    val animated by animateFloatAsState(
        targetValue = (score / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 900),
        label = "scoreRing",
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            if (segmented) {
                val colors = listOf(extras.mint, extras.blue, extras.violet, extras.pink)
                for (index in 0 until 4) {
                    val start = -90f + index * 90f
                    val active = when (index) {
                        0 -> animated >= 0.25f
                        1 -> animated >= 0.5f
                        2 -> animated >= 0.75f
                        else -> animated > 0f
                    }
                    val color = if (active) colors[index] else extras.track
                    drawArc(
                        color = color,
                        startAngle = start,
                        sweepAngle = 80f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            } else {
                drawArc(
                    color = extras.track,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(extras.mint, extras.blue, extras.violet, extras.pink, extras.mint)),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 26.dp)) {
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.labelSmall, color = extras.muted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = String.format(java.util.Locale.US, "%.1f", score),
                style = MaterialTheme.typography.displayLarge,
                fontSize = scoreTextSize,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(label, style = MaterialTheme.typography.titleSmall, color = extras.muted)
        }
    }
}

@Composable
fun GradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    colors: List<Color> = listOf(AuraTheme.extras.mint, AuraTheme.extras.blue),
) {
    val extras = AuraTheme.extras
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(extras.track)
    ) {
        if (clamped > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(colors))
            )
        }
    }
}

@Composable
fun ScoreBarRow(label: String, score: Double, color: Color, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(
                String.format(java.util.Locale.US, "%.1f", score),
                style = MaterialTheme.typography.labelLarge,
                color = color,
            )
        }
        Spacer(Modifier.height(6.dp))
        GradientProgressBar(progress = (score / 100.0).toFloat(), colors = listOf(color, color.copy(alpha = 0.55f)))
    }
}

@Composable
fun ScoreTile(title: String, score: Double, caption: String, accent: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, corner = 20.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Text(String.format(java.util.Locale.US, "%.1f", score), style = MaterialTheme.typography.headlineMedium, color = accent)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AuraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val extras = AuraTheme.extras
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = extras.muted.copy(alpha = 0.75f)) },
        label = label?.let { { Text(it, style = MaterialTheme.typography.labelMedium) } },
        singleLine = singleLine,
        enabled = enabled,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(18.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onSend = { onImeAction?.invoke() }, onGo = { onImeAction?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = extras.mint.copy(alpha = 0.8f),
            unfocusedBorderColor = extras.glassBorder,
            disabledBorderColor = extras.glassBorder,
            focusedContainerColor = extras.glassBottom,
            unfocusedContainerColor = extras.glassBottom,
            disabledContainerColor = extras.glassBottom,
            cursorColor = extras.mint,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLabelColor = extras.mint,
            unfocusedLabelColor = extras.muted,
        ),
    )
}

@Composable
fun AuraSpinner(modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = AuraTheme.extras.mint, strokeWidth: Dp = 2.dp) {
    CircularProgressIndicator(modifier = modifier.size(size), color = color, strokeWidth = strokeWidth, trackColor = Color.Transparent)
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = extras.muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun SegmentedTabs(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(extras.glassBottom)
            .border(1.dp, extras.glassBorder, RoundedCornerShape(50))
            .padding(4.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) extras.mint.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) extras.mint else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun WeeklyBarChart(
    values: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(AuraTheme.extras.mint, AuraTheme.extras.blue),
    height: Dp = 110.dp,
) {
    val extras = AuraTheme.extras
    val maxValue = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { index, value ->
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.height(height).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val fraction = (value / maxValue).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height((height.value * fraction).coerceAtLeast(if (value > 0f) 6f else 3f).dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (value > 0f) Brush.verticalGradient(colors)
                                else Brush.verticalGradient(listOf(extras.track, extras.track))
                            )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(labels.getOrElse(index) { "" }, style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
        }
    }
}

private val navItems = listOf(
    Triple("home", "Home", Icons.Default.Home),
    Triple("assistant", "Assistant", Icons.Default.Send),
    Triple("progress", "Progress", Icons.Default.Star),
    Triple("wellness", "Wellness", Icons.Default.Favorite),
    Triple("settings", "Settings", Icons.Default.Settings),
)

@Composable
fun AuraBottomBar(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(extras.glassTop, extras.glassBottom)))
            .border(1.dp, extras.glassBorder, shape)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navItems.forEach { (id, label, icon) ->
            val isSelected = id == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        if (isSelected) Brush.verticalGradient(listOf(extras.mint.copy(alpha = 0.22f), extras.blue.copy(alpha = 0.12f)))
                        else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    )
                    .clickable { onSelect(id) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (isSelected) extras.mint else extras.muted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) extras.mint else extras.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Standard screen column padding with status bar inset. */
@Composable
fun AuraScreenPadding(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        content = content,
    )
}

fun formatMl(ml: Double): String = if (ml % 1.0 == 0.0) ml.roundToInt().toString() else String.format(java.util.Locale.US, "%.0f", ml)
