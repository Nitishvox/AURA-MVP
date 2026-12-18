package com.aura.feature.food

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aura.core.common.CatalogFood
import com.aura.core.common.FoodCatalog
import com.aura.core.common.FoodLogItem
import com.aura.core.common.FoodRegions
import com.aura.core.common.TimeUtils
import com.aura.core.designsystem.AuraChip
import com.aura.core.designsystem.AuraTextField
import com.aura.core.designsystem.AuraTheme
import com.aura.core.designsystem.AuraTopBar
import com.aura.core.designsystem.EmptyState
import com.aura.core.designsystem.GlassCard
import com.aura.core.designsystem.PrimaryButton
import com.aura.core.designsystem.SegmentedTabs
import java.time.LocalTime
import java.util.Locale

private val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snack")
private val QUICK_QUANTITIES = listOf(0.5, 1.0, 1.5, 2.0)

private fun defaultMeal(): String {
    val hour = LocalTime.now().hour
    return when (hour) {
        in 5..10 -> "Breakfast"
        in 11..14 -> "Lunch"
        in 15..17 -> "Snack"
        else -> "Dinner"
    }
}

@Composable
fun FoodScreen(
    foodLogs: List<FoodLogItem>,
    notice: String?,
    onBack: () -> Unit,
    onAddFood: (CatalogFood, Double, String) -> Unit,
) {
    val extras = AuraTheme.extras
    var query by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf("All") }
    var meal by rememberSaveable { mutableStateOf(defaultMeal()) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedQuantity by rememberSaveable { mutableStateOf(1.0) }
    var logMeal by rememberSaveable { mutableStateOf(defaultMeal()) }

    val results = remember(query, region, meal) {
        val found = FoodCatalog.search(query, region.takeIf { it != "All" })
        // A typed search covers every meal so a dish is never hidden by the selected tab.
        if (query.isNotBlank()) found else found.filter { meal.lowercase() in it.mealTypes }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AuraTopBar(title = "Food", subtitle = "South Indian catalogue · ${FoodCatalog.foods.size} dishes · estimates", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            AuraTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search idli, dosa, biryani, payasam…",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = extras.muted) },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf("All") + FoodRegions.all).forEach { item ->
                    AuraChip(text = item, selected = region == item, onClick = { region = item }, accent = extras.pink)
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedTabs(options = MEALS, selected = meal, onSelect = {
                meal = it
                expandedId = null
            })
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (notice != null) {
                item(key = "notice") {
                    GlassCard(corner = 18.dp, padding = 12.dp) {
                        Text(notice, style = MaterialTheme.typography.bodyMedium, color = extras.amber)
                    }
                }
            }
            item(key = "today") {
                TodayIntakeCard(foodLogs = foodLogs, meal = meal)
            }
            item(key = "catalogue-header") {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (query.isBlank()) "Catalogue for ${meal.lowercase()}" else "Search results",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    if (query.isNotBlank() || region != "All") {
                        Text(
                            "Clear filters",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.mint,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    query = ""
                                    region = "All"
                                    expandedId = null
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("${results.size} dishes", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                }
            }
            if (results.isEmpty()) {
                item(key = "empty") {
                    EmptyState("No dishes match", "Try another name, clear the filters, or pick a different meal tab.")
                }
            }
            items(results, key = { it.id }) { food ->
                val expanded = expandedId == food.id
                FoodCard(
                    food = food,
                    expanded = expanded,
                    quantity = if (expanded) selectedQuantity else 1.0,
                    selectedMeal = if (expanded) logMeal else meal,
                    onToggle = {
                        if (expanded) {
                            expandedId = null
                        } else {
                            expandedId = food.id
                            selectedQuantity = 1.0
                            logMeal = meal
                        }
                    },
                    onQuantity = { selectedQuantity = it },
                    onMeal = { logMeal = it },
                    onAdd = {
                        onAddFood(food, selectedQuantity.coerceIn(0.5, 10.0), logMeal.lowercase())
                        expandedId = null
                    },
                )
            }
            item(key = "disclaimer") {
                Text(
                    FoodCatalog.DISCLAIMER + " Reference ranges: ICMR-NIN IFCT 2017 and USDA FoodData Central. " +
                        "Restaurant and homemade portions vary.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.muted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TodayIntakeCard(foodLogs: List<FoodLogItem>, meal: String) {
    val extras = AuraTheme.extras
    val calories = foodLogs.sumOf { it.calories }
    GlassCard(corner = 24.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Today's intake", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (foodLogs.isEmpty()) "No meals logged yet" else "${foodLogs.size} ${if (foodLogs.size == 1) "entry" else "entries"} · estimates",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${calories.toInt()}",
                        style = MaterialTheme.typography.headlineLarge,
                        color = extras.pink,
                    )
                    Text(" kcal", style = MaterialTheme.typography.labelMedium, color = extras.muted, modifier = Modifier.padding(bottom = 3.dp))
                }
                Text("logged today", style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
        }
        if (foodLogs.isEmpty()) {
            EmptyState("Nothing logged yet", "Pick a dish below for ${meal.lowercase()}. Nutrition values are rounded estimates.")
        } else {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MacroPill("Protein", "${fmt(foodLogs.sumOf { it.proteinG })} g", extras.mint, Modifier.weight(1f))
                MacroPill("Carbs", "${fmt(foodLogs.sumOf { it.carbsG })} g", extras.blue, Modifier.weight(1f))
                MacroPill("Fat", "${fmt(foodLogs.sumOf { it.fatG })} g", extras.amber, Modifier.weight(1f))
                MacroPill("Fibre", "${fmt(foodLogs.sumOf { it.fibreG })} g", extras.violet, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            foodLogs.forEachIndexed { index, log ->
                if (index > 0) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(extras.glassBorder))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${formatQuantity(log.quantity)} × ${log.foodName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${log.mealType.replaceFirstChar { it.uppercase() }} · ${TimeUtils.clockTime(log.loggedAt)} · estimate",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.muted,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${log.calories.toInt()} kcal", style = MaterialTheme.typography.labelMedium, color = extras.pink)
                }
            }
        }
    }
}

@Composable
private fun MacroPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val extras = AuraTheme.extras
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(extras.glassBottom)
            .border(1.dp, extras.glassBorder, shape)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = extras.muted, maxLines = 1)
    }
}

@Composable
private fun FoodCard(
    food: CatalogFood,
    expanded: Boolean,
    quantity: Double,
    selectedMeal: String,
    onToggle: () -> Unit,
    onQuantity: (Double) -> Unit,
    onMeal: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val extras = AuraTheme.extras
    GlassCard(corner = 22.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        food.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(extras.pink.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(food.category, style = MaterialTheme.typography.labelSmall, color = extras.pink)
                    }
                }
                val native = food.regionalNames.values.firstOrNull { it != food.name }
                Text(
                    buildString {
                        if (native != null) append("$native · ")
                        append("per ${food.servingUnit} (${formatQuantity(food.servingGrams)} g) · ${food.regions.first()}")
                        if (food.regions.size > 1) append(" +${food.regions.size - 1}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "≈ ${food.calories.toInt()} kcal · P ${formatQuantity(food.proteinG)} g · C ${formatQuantity(food.carbsG)} g · F ${formatQuantity(food.fatG)} g",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Fibre ${formatQuantity(food.fibreG)} g · rounded estimate", style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (expanded) extras.pink else extras.pink.copy(alpha = 0.18f))
                        .border(1.dp, extras.pink.copy(alpha = 0.55f), CircleShape)
                        .clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) {
                    if (expanded) {
                        Text("−", style = MaterialTheme.typography.titleLarge, color = Color(0xFF2A0F22))
                    } else {
                        Icon(Icons.Default.Add, contentDescription = "Choose quantity for ${food.name}", tint = extras.pink)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(if (expanded) "Close" else "Add", style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
        }

        if (expanded) {
            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(extras.glassBorder))
            Spacer(Modifier.height(12.dp))
            Text("How many servings?", style = MaterialTheme.typography.labelMedium, color = extras.muted)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepButton("−", enabled = quantity > 0.5, onClick = { onQuantity((quantity - 0.5).coerceAtLeast(0.5)) })
                val shape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(extras.glassBottom)
                        .border(1.dp, extras.glassBorder, shape)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${formatQuantity(quantity)} × ${food.servingUnit}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("${formatQuantity(food.servingGrams * quantity)} g total", style = MaterialTheme.typography.labelSmall, color = extras.muted)
                }
                StepButton("+", enabled = quantity < 10.0, onClick = { onQuantity((quantity + 0.5).coerceAtMost(10.0)) })
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_QUANTITIES.forEach { value ->
                    AuraChip(
                        text = "${formatQuantity(value)}×",
                        selected = quantity == value,
                        onClick = { onQuantity(value) },
                        accent = extras.pink,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Meal", style = MaterialTheme.typography.labelMedium, color = extras.muted)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MEALS.forEach { option ->
                    AuraChip(text = option, selected = selectedMeal == option, onClick = { onMeal(option) }, accent = extras.pink)
                }
            }
            Spacer(Modifier.height(10.dp))
            val estimateShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(estimateShape)
                    .background(extras.pink.copy(alpha = 0.10f))
                    .border(1.dp, extras.pink.copy(alpha = 0.22f), estimateShape)
                    .padding(12.dp),
            ) {
                Text(
                    "≈ ${(food.calories * quantity).toInt()} kcal · " +
                        "P ${formatQuantity(food.proteinG * quantity)} g · " +
                        "C ${formatQuantity(food.carbsG * quantity)} g · " +
                        "F ${formatQuantity(food.fatG * quantity)} g · " +
                        "Fibre ${formatQuantity(food.fibreG * quantity)} g",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Rounded estimate for ${formatQuantity(quantity)} × ${food.servingUnit}. Not an exact value.",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.muted,
                )
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = "Add to ${selectedMeal.lowercase()} · ${(food.calories * quantity).toInt()} kcal",
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val extras = AuraTheme.extras
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (enabled) extras.pink.copy(alpha = 0.16f) else extras.glassBottom)
            .border(1.dp, if (enabled) extras.pink.copy(alpha = 0.45f) else extras.glassBorder, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleLarge, color = if (enabled) extras.pink else extras.muted)
    }
}

private fun formatQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

private fun fmt(value: Double): String = String.format(Locale.US, "%.0f", value)
