@file:OptIn(ExperimentalMaterial3Api::class)

package dev.autumn852.kit.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.core.Goals
import dev.autumn852.kit.core.TrendPoint
import dev.autumn852.kit.core.Units
import dev.autumn852.kit.core.WeightTrend
import dev.autumn852.kit.data.CareEntity
import dev.autumn852.kit.data.careKind
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

@Composable
fun TodayScreen(vm: KitViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val balance by vm.balance.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<CareEntity?>(null) }
    var editing by remember { mutableStateOf<CareEntity?>(null) }
    var addingMissed by remember { mutableStateOf(false) }
    var loggingWeight by remember { mutableStateOf(false) }
    val s = settings ?: return
    val goals = s.goals
    val fmt = remember { NumberFormat.getIntegerInstance() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Today", style = MaterialTheme.typography.headlineSmall) }

        if (goals.showNumbers) {
            item { CalorieCard(today.calories, today.proteinG, today.carbsG, today.fatG, goals.copy(calorieTarget = goals.calorieTarget?.plus(today.exerciseCounted)), fmt) }
            if (balance.isNotEmpty()) item { BalanceCard(balance, s.exerciseShare, fmt) }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val c = today.counts
                    ProgressLine(CareKind.MEAL, "Meals", c[CareKind.MEAL] ?: 0, goals.mealsPerDay)
                    if (goals.snacks || (c[CareKind.SNACK] ?: 0) > 0) ProgressLine(CareKind.SNACK, "Snacks", c[CareKind.SNACK] ?: 0, null)
                    DrinkLine(today.drinks, goals.waterGlasses)
                    ProgressLine(CareKind.REST, "Rest", (c[CareKind.REST] ?: 0) + (c[CareKind.SLEEP] ?: 0), goals.restBreaks)
                    ProgressLine(CareKind.MOVE, "Movement", c[CareKind.MOVE] ?: 0, goals.moveTimes)
                }
            }
        }

        item { WeightCard(weights, onLog = { loggingWeight = true }) }

        item {
            OutlinedButton(onClick = { addingMissed = true }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add something I forgot")
            }
        }

        if (today.entries.isEmpty()) {
            item {
                Text(
                    "Nothing logged yet today, and that's okay. ${s.foxName} is ready whenever you are.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            item {
                Text(
                    "Tap anything to fix it.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(today.entries, key = { it.id }) { e ->
            EntryRow(e, goals.showNumbers, onClick = { editing = e }, onDelete = { confirmDelete = e })
        }
    }

    confirmDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove this?") },
            text = { Text("${e.foodName ?: e.careKind.label()} at ${formatTime(e.timeMillis)} will be removed.") },
            confirmButton = { TextButton(onClick = { vm.delete(e.id); confirmDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep it") } },
        )
    }
    editing?.let { e -> EditDialog(e, goals.showNumbers, onSave = { vm.update(it); editing = null }, onDismiss = { editing = null }) }
    if (addingMissed) {
        AddMissedDialog(goals.showNumbers, onSave = { kind, time, cal, name -> vm.logAt(kind, time, cal, name); addingMissed = false }, onDismiss = { addingMissed = false })
    }
    if (loggingWeight) {
        WeightDialog(weights.lastOrNull()?.weightKg, onSave = { vm.logWeight(it); loggingWeight = false }, onDismiss = { loggingWeight = false })
    }
}

@Composable
private fun CalorieCard(calories: Int, protein: Int, carbs: Int, fat: Int, goals: Goals, fmt: NumberFormat) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            val target = goals.calorieTarget
            if (target == null) {
                Text("About ${fmt.format(calories)} calories so far", style = MaterialTheme.typography.titleLarge)
            } else {
                val left = target - calories
                Text(
                    if (left >= 0) "${fmt.format(left)} calories left" else "${fmt.format(calories)} of ${fmt.format(target)} calories",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    if (left >= 0) "${fmt.format(calories)} eaten of about ${fmt.format(target)}"
                    else "A bit over today, and that's okay. Tomorrow's a fresh page.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                LinearProgressIndicator(
                    progress = { (calories.toFloat() / target).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
            val protLine = buildString {
                append(protein).append(" g protein")
                goals.proteinTargetG?.let { append(" of ").append(it) }
                append(" · ").append(carbs).append(" g carbs · ").append(fat).append(" g fat")
            }
            Text(protLine, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun WeightCard(points: List<TrendPoint>, onLog: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MonitorWeight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Weight", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onLog) { Text("Log weight") }
            }
            val last = points.lastOrNull()
            if (last == null) {
                Text(
                    "Weigh in whenever you like. Daily numbers bounce around, so Kit shows a smoothed trend.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                Text("Trend: ${Units.formatLb(last.trendKg)} lb", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                val change = WeightTrend.weeklyChangeKg(points)?.let { Units.kgToLb(it) }
                val changeText = when {
                    change == null -> "Keep weighing in now and then to see your trend."
                    abs(change) < 0.1 -> "Steady this week."
                    change < 0 -> "Down %.1f lb this week.".format(-change)
                    else -> "Up %.1f lb this week. Weight bounces around; the trend over weeks is what counts.".format(change)
                }
                Text(changeText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (points.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    WeightChart(points.takeLast(60), Modifier.fillMaxWidth().height(110.dp))
                }
            }
        }
    }
}

@Composable
private fun WeightChart(points: List<TrendPoint>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val dot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Canvas(modifier) {
        val minT = points.first().timeMillis
        val maxT = points.last().timeMillis.coerceAtLeast(minT + 1)
        val values = points.flatMap { listOf(it.weightKg, it.trendKg) }
        val minW = values.min() - 0.5
        val maxW = values.max() + 0.5
        fun x(t: Long) = ((t - minT).toFloat() / (maxT - minT)) * size.width
        fun y(w: Double) = (size.height * (1 - (w - minW) / (maxW - minW))).toFloat()
        points.forEach { drawCircle(dot, radius = 3.dp.toPx(), center = Offset(x(it.timeMillis), y(it.weightKg))) }
        for (i in 1 until points.size) {
            drawLine(
                line,
                Offset(x(points[i - 1].timeMillis), y(points[i - 1].trendKg)),
                Offset(x(points[i].timeMillis), y(points[i].trendKg)),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun DrinkLine(drinks: Double, goal: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(CareKind.WATER.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text("Drinks", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        val shown = if (drinks % 1.0 == 0.0) drinks.toInt().toString() else "%.1f".format(drinks)
        Text(
            "$shown of $goal",
            style = MaterialTheme.typography.bodyLarge,
            color = if (drinks >= goal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ProgressLine(kind: CareKind, label: String, done: Int, goal: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(kind.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (goal == null) "$done" else "$done of $goal",
            style = MaterialTheme.typography.bodyLarge,
            color = if (goal != null && done >= goal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EntryRow(e: CareEntity, showNumbers: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val photo = e.photoPath
        if (photo != null) {
            Thumbnail(photo, 56.dp)
        } else {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(e.careKind.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(e.foodName ?: e.careKind.label(), style = MaterialTheme.typography.bodyLarge)
            val sub = buildString {
                append(formatTime(e.timeMillis))
                if (e.foodName != null) append(" · ").append(e.careKind.label())
                if (showNumbers && (e.calories ?: 0) > 0) append(" · about ").append(e.calories).append(" cal")
            }
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditDialog(e: CareEntity, showNumbers: Boolean, onSave: (CareEntity) -> Unit, onDismiss: () -> Unit) {
    val isFood = e.careKind == CareKind.MEAL || e.careKind == CareKind.SNACK
    var kind by remember { mutableStateOf(e.careKind) }
    var name by remember { mutableStateOf(e.foodName.orEmpty()) }
    var calories by remember { mutableStateOf(e.calories?.toString().orEmpty()) }
    var protein by remember { mutableStateOf(e.proteinG?.toString().orEmpty()) }
    var carbs by remember { mutableStateOf(e.carbsG?.toString().orEmpty()) }
    var fat by remember { mutableStateOf(e.fatG?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fix this one") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isFood) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = kind == CareKind.MEAL, onClick = { kind = CareKind.MEAL }, label = { Text("Meal") })
                        FilterChip(selected = kind == CareKind.SNACK, onClick = { kind = CareKind.SNACK }, label = { Text("Snack") })
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("What was it?") }, singleLine = true)
                    if (showNumbers) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallNumber("Calories", calories, Modifier.weight(1f)) { calories = it }
                            SmallNumber("Protein g", protein, Modifier.weight(1f)) { protein = it }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallNumber("Carbs g", carbs, Modifier.weight(1f)) { carbs = it }
                            SmallNumber("Fat g", fat, Modifier.weight(1f)) { fat = it }
                        }
                    }
                } else {
                    Text("Logged at ${formatTime(e.timeMillis)}. If it was a mistake, you can remove it from the list.")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    e.copy(
                        kind = kind.name,
                        foodName = name.trim().ifBlank { null },
                        calories = calories.toIntOrNull(),
                        proteinG = protein.toIntOrNull(),
                        carbsG = carbs.toIntOrNull(),
                        fatG = fat.toIntOrNull(),
                    ),
                )
            }, enabled = isFood) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AddMissedDialog(showNumbers: Boolean, onSave: (CareKind, Long, Int?, String?) -> Unit, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf(CareKind.MEAL) }
    var yesterday by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var calories by remember { mutableStateOf("") }
    val now = LocalTime.now()
    val time = rememberTimePickerState(initialHour = now.hour, initialMinute = 0, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add something you forgot") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Late logs count just the same. No catching up needed.", style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(CareKind.MEAL, CareKind.SNACK, CareKind.WATER, CareKind.REST, CareKind.MOVE).forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !yesterday, onClick = { yesterday = false }, label = { Text("Today") })
                    FilterChip(selected = yesterday, onClick = { yesterday = true }, label = { Text("Yesterday") })
                }
                TimeInput(state = time)
                if (kind == CareKind.MEAL || kind == CareKind.SNACK) {
                    OutlinedTextField(name, { name = it }, label = { Text("What was it? (optional)") }, singleLine = true)
                    if (showNumbers) SmallNumber("Calories (optional)", calories, Modifier.fillMaxWidth()) { calories = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val zone = ZoneId.systemDefault()
                val date = LocalDate.now().minusDays(if (yesterday) 1 else 0)
                var millis = date.atTime(time.hour, time.minute).atZone(zone).toInstant().toEpochMilli()
                millis = millis.coerceAtMost(System.currentTimeMillis())
                onSave(kind, millis, calories.toIntOrNull(), name)
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun WeightDialog(lastKg: Double?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    var lb by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Today's weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    lb, { v -> lb = v.filter { it.isDigit() || it == '.' }.take(5) },
                    label = { Text("Pounds") },
                    placeholder = { lastKg?.let { Text(Units.formatLb(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(
                    "Any number is just information. The trend is what matters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { lb.toDoubleOrNull()?.let(onSave) }, enabled = (lb.toDoubleOrNull() ?: 0.0) in 50.0..800.0) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SmallNumber(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(5)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}


/** Today's burn and deficit, then the last week. Kind words whichever way a day went. */
@Composable
private fun BalanceCard(days: List<dev.autumn852.kit.core.DayBalance>, share: Double, fmt: NumberFormat) {
    val today = days.last()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (today.deficit >= 0) "About ${fmt.format(today.deficit)} calories under so far" else "About ${fmt.format(-today.deficit)} over today, and that's okay",
                style = MaterialTheme.typography.titleMedium,
            )
            val moved = if (today.exerciseBurn > 0) " + ${fmt.format(today.exerciseCounted)} from moving" else ""
            Text(
                "Burned about ${fmt.format(today.burned)} (${fmt.format(today.baseBurn)} everyday$moved), ate ${fmt.format(today.eaten)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (today.exerciseBurn > 0 && share < 1.0) {
                Text(
                    "Movement counts at ${(share * 100).toInt()}% of the estimate, since burn estimates run high. You can change that in Settings.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val past = days.dropLast(1).filter { it.meals > 0 }
            if (past.isNotEmpty()) {
                Text("This week", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                past.reversed().forEach { d ->
                    val day = d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                    val line = if (d.deficit >= 0) "${fmt.format(d.deficit)} under" else "${fmt.format(-d.deficit)} over"
                    Row(Modifier.fillMaxWidth()) {
                        Text(day, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
                        Text("ate ${fmt.format(d.eaten)}, burned ${fmt.format(d.burned)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "Days with only a few meals logged will look like a big deficit. That's just missing logs.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
