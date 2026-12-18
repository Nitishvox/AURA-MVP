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
import com.aura.core.designsystem.SegmentedTabs
import java.time.LocalTime
import java.util.Locale

private val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snack")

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
    var meal by rememberSaveable {
        mutableStateOf(
            when (LocalTime.now().hour) {
                in 5..10 -> "Breakfast"
                in 11..14 -> "Lunch"
                in 15..17 -> "Snack"
                else -> "Dinner"
            }
        )
    }
    val results = remember(query, region, meal) {
        FoodCatalog.search(query, region.takeIf { it != "All" })
            .filter { meal.lowercase() in it.mealTypes }
    }
    val totalCalories = foodLogs.sumOf { it.calories }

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
            SegmentedTabs(options = MEALS, selected = meal, onSelect = { meal = it })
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
                GlassCard(corner = 22.dp, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Today's intake", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (foodLogs.isEmpty()) "No meals logged yet" else "${totalCalories.toInt()} kcal logged · estimates",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.muted,
                            )
                        }
                        Text("${foodLogs.size} entries", style = MaterialTheme.typography.labelMedium, color = extras.pink)
                    }
                    if (foodLogs.isEmpty()) {
                        EmptyState("Nothing logged yet", "Pick a dish below for ${meal.lowercase()}. Nutrition values are rounded estimates.")
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Protein ${String.format(Locale.US, "%.0f", foodLogs.sumOf { it.proteinG })} g · " +
                                "Carbs ${String.format(Locale.US, "%.0f", foodLogs.sumOf { it.carbsG })} g · " +
                                "Fat ${String.format(Locale.US, "%.0f", foodLogs.sumOf { it.fatG })} g · " +
                                "Fibre ${String.format(Locale.US, "%.0f", foodLogs.sumOf { it.fibreG })} g",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.muted,
                        )
                        Spacer(Modifier.height(8.dp))
                        foodLogs.take(4).forEach { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${formatQuantity(log.quantity)} × ${log.foodName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${log.mealType.replaceFirstChar { it.uppercase() }} · ${TimeUtils.clockTime(log.loggedAt)} · estimate",
                                        style = MaterialTheme.typography.labelSmall, color = extras.muted,
                                    )
                                }
                                Text("${log.calories.toInt()} kcal", style = MaterialTheme.typography.labelMedium, color = extras.pink)
                            }
                        }
                    }
                }
            }
            item(key = "catalogue-header") {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Catalogue for ${meal.lowercase()}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${results.size} dishes", style = MaterialTheme.typography.labelMedium, color = extras.muted)
                }
            }
            if (results.isEmpty()) {
                item(key = "empty") {
                    EmptyState("No dishes match", "Try another name, clear the region filter, or use a different meal.")
                }
            }
            items(results, key = { it.id }) { food ->
                FoodCard(food = food, meal = meal, onAdd = { onAddFood(food, 1.0, meal.lowercase()) })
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
private fun FoodCard(food: CatalogFood, meal: String, onAdd: () -> Unit) {
    val extras = AuraTheme.extras
    GlassCard(corner = 22.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        food.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .background(extras.pink.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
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
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "≈ ${food.calories.toInt()} kcal · P ${formatQuantity(food.proteinG)} g · C ${formatQuantity(food.carbsG)} g · F ${formatQuantity(food.fatG)} g",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Fibre ${formatQuantity(food.fibreG)} g · estimate", style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(extras.pink.copy(alpha = 0.18f))
                        .border(1.dp, extras.pink.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add ${food.name} to $meal", tint = extras.pink)
                }
                Spacer(Modifier.height(3.dp))
                Text("Add", style = MaterialTheme.typography.labelSmall, color = extras.muted)
            }
        }
    }
}

private fun formatQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
