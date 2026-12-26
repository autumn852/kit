package dev.autumn852.kit.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.Food
import dev.autumn852.kit.core.MealEstimate
import kotlinx.coroutines.delay

/**
 * The no-photo way in: search foods (bundled USDA list, plus packaged foods online), describe the meal for
 * Claude to estimate, repeat a recent meal, or type the numbers yourself.
 */
@Composable
fun FoodPicker(
    vm: KitViewModel,
    query: String,
    onQuery: (String) -> Unit,
    recents: List<MealEstimate>,
    hasKey: Boolean,
    showNumbers: Boolean,
    onFood: (Food) -> Unit,
    onRecent: (MealEstimate) -> Unit,
    onAskClaude: (String) -> Unit,
    onManual: (String) -> Unit,
    onJustLog: (snack: Boolean) -> Unit,
) {
    var local by remember { mutableStateOf<List<Food>>(emptyList()) }
    var online by remember { mutableStateOf<List<Food>>(emptyList()) }
    var searchingOnline by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            local = emptyList(); online = emptyList(); searchingOnline = false
            return@LaunchedEffect
        }
        delay(150)
        local = vm.searchFoods(q)
        delay(500)
        searchingOnline = true
        online = vm.searchOnline(q)
        searchingOnline = false
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        label = { Text("What did you have?") },
        placeholder = { Text("Search, or describe it: two eggs and toast") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier.fillMaxWidth(),
    )

    val q = query.trim()
    if (q.length < 2) {
        if (recents.isNotEmpty()) {
            SectionLabel("Have it again")
            recents.forEach { r ->
                PickRow(Icons.Rounded.History, r.name, if (showNumbers && r.calories > 0) "${r.calories} cal" else null) { onRecent(r) }
            }
        }
        Spacer(Modifier.height(8.dp))
        PickRow(Icons.Rounded.Edit, "Enter it myself", null) { onManual("") }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { onJustLog(false) }) { Text("Just log a meal") }
            TextButton(onClick = { onJustLog(true) }) { Text("Just log a snack") }
        }
        return
    }

    if (hasKey) {
        PickRow(Icons.Rounded.AutoAwesome, "Estimate \"$q\"", "Claude works out the calories") { onAskClaude(q) }
    }
    if (local.isNotEmpty()) {
        SectionLabel("Common foods")
        local.forEach { f -> FoodRow(f, showNumbers) { onFood(f) } }
    }
    if (online.isNotEmpty() || searchingOnline) {
        SectionLabel("Packaged foods")
        if (searchingOnline && online.isEmpty()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Looking online...", style = MaterialTheme.typography.bodyMedium)
            }
        }
        online.forEach { f -> FoodRow(f, showNumbers) { onFood(f) } }
    }
    if (local.isEmpty() && online.isEmpty() && !searchingOnline) {
        Text(
            if (hasKey) "No matches in the food list. Claude can estimate it from your words."
            else "No matches in the food list. You can type the numbers yourself.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    PickRow(Icons.Rounded.Edit, "Enter \"$q\" myself", null) { onManual(q) }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun FoodRow(food: Food, showNumbers: Boolean, onClick: () -> Unit) {
    val p = food.defaultPortion
    val detail = if (showNumbers) "${p.label}: ${food.forGrams(p.grams).calories} cal" else p.label
    PickRow(null, food.shortName(), detail, onClick)
}

@Composable
private fun PickRow(icon: ImageVector?, title: String, detail: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HorizontalDivider()
    }
}

/** Portion and amount for a food picked from search. Calls back with the numbers to fill in. */
@Composable
fun PortionPicker(food: Food, showNumbers: Boolean, onChange: (MealEstimate) -> Unit) {
    val options = remember(food) { (food.portions + listOf(dev.autumn852.kit.core.Portion("100 g", 100.0))).distinctBy { it.label } }
    var index by remember(food) { mutableStateOf(0) }
    var halves by remember(food) { mutableStateOf(2) }
    val portion = options[index.coerceIn(0, options.lastIndex)]
    LaunchedEffect(food, index, halves) { onChange(food.forGrams(portion.grams * halves / 2.0)) }

    Text("How much?", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, p ->
            FilterChip(selected = i == index, onClick = { index = i }, label = { Text(p.label) })
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Amount", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        androidx.compose.material3.FilledTonalIconButton(onClick = { if (halves > 1) halves-- }, enabled = halves > 1) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Remove, contentDescription = "Less")
        }
        Text(formatHalves(halves), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(96.dp))
        androidx.compose.material3.FilledTonalIconButton(onClick = { if (halves < 20) halves++ }, enabled = halves < 20) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Add, contentDescription = "More")
        }
    }
    if (showNumbers) {
        Text(
            "From ${food.source}. Change anything that looks off.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatHalves(halves: Int): String {
    val whole = halves / 2
    return when {
        halves % 2 == 0 -> "$whole"
        whole == 0 -> "half"
        else -> "$whole and a half"
    }
}
