package dev.autumn852.kit.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.data.CareEntity
import dev.autumn852.kit.data.careKind
import java.text.NumberFormat

@Composable
fun TodayScreen(vm: KitViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<CareEntity?>(null) }
    val s = settings ?: return
    val goals = s.goals
    val fmt = remember { NumberFormat.getIntegerInstance() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Today", style = MaterialTheme.typography.headlineSmall) }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val c = today.counts
                    ProgressLine(CareKind.MEAL, "Meals", c[CareKind.MEAL] ?: 0, goals.mealsPerDay)
                    if (goals.snacks || (c[CareKind.SNACK] ?: 0) > 0) {
                        ProgressLine(CareKind.SNACK, "Snacks", c[CareKind.SNACK] ?: 0, null)
                    }
                    ProgressLine(CareKind.WATER, "Water", c[CareKind.WATER] ?: 0, goals.waterGlasses)
                    ProgressLine(CareKind.REST, "Rest", (c[CareKind.REST] ?: 0) + (c[CareKind.SLEEP] ?: 0), goals.restBreaks)
                    ProgressLine(CareKind.MOVE, "Movement", c[CareKind.MOVE] ?: 0, goals.moveTimes)
                }
            }
        }

        if (goals.showNumbers && today.calories > 0) {
            item {
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        val calLine = buildString {
                            append("About ").append(fmt.format(today.calories)).append(" calories")
                            goals.calorieTarget?.let { append(" of about ").append(fmt.format(it)) }
                        }
                        Text(calLine, style = MaterialTheme.typography.titleMedium)
                        val protein = buildString {
                            append(today.proteinG).append(" g protein")
                            goals.proteinTargetG?.let { append(" of ").append(it).append(" g") }
                            append(", ").append(today.carbsG).append(" g carbs, ").append(today.fatG).append(" g fat")
                        }
                        Text(protein, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (today.entries.isEmpty()) {
            item {
                Text(
                    "Nothing logged yet today. ${s.foxName} is ready whenever you are.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }

        items(today.entries, key = { it.id }) { e ->
            EntryRow(e, goals.showNumbers, onDelete = { confirmDelete = e })
        }
    }

    confirmDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove this?") },
            text = { Text("${e.foodName ?: e.careKind.label()} at ${formatTime(e.timeMillis)} will be removed from today.") },
            confirmButton = { TextButton(onClick = { vm.delete(e.id); confirmDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep it") } },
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
private fun EntryRow(e: CareEntity, showNumbers: Boolean, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
