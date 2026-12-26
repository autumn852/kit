@file:OptIn(ExperimentalMaterial3Api::class)

package dev.autumn852.kit.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SportsBar
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.Drink
import dev.autumn852.kit.core.Exercise
import dev.autumn852.kit.core.Exercises
import kotlinx.coroutines.launch

/** Drink choices in one sheet. The drink she had last sits on top for one tap. */
@Composable
fun DrinkSheet(lastDrink: Drink?, creditOf: (Drink) -> Double, onPick: (Drink) -> Unit, onOther: () -> Unit, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("What are you drinking?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            if (lastDrink != null && lastDrink != Drink.WATER && lastDrink != Drink.OTHER) {
                SheetRow(Icons.Rounded.Replay, "Another ${lastDrink.label.lowercase()}", null) { onPick(lastDrink) }
            }
            SheetRow(Icons.Rounded.WaterDrop, "Water", "A full glass") { onPick(Drink.WATER) }
            listOf(Drink.DIET_SODA to Icons.Rounded.SportsBar, Drink.COFFEE_TEA to Icons.Rounded.Coffee, Drink.SPARKLING to Icons.Rounded.LocalDrink).forEach { (d, icon) ->
                SheetRow(icon, d.label, "Counts as ${(creditOf(d) * 100).toInt()}% of a glass") { onPick(d) }
            }
            SheetRow(Icons.Rounded.LocalDrink, "Something else", "Name it, and add calories if it has some") { onOther() }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, detail: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
    }
}

/**
 * Movement: she says what she did and for how long, the app works out the activity, minutes and calories
 * burned, and she can change any of it before saving.
 */
@Composable
fun MoveSheet(vm: KitViewModel, showNumbers: Boolean, onSaved: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf(false) }
    var exercise by remember { mutableStateOf<Exercise?>(null) }
    var minutes by remember { mutableStateOf("30") }
    var calories by remember { mutableStateOf("") }
    var caloriesEdited by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    fun recompute() {
        val e = exercise ?: return
        if (!caloriesEdited) calories = vm.exerciseCalories(e, minutes.toIntOrNull() ?: 0).toString()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("What did you do, and for how long?", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                words, { words = it.take(200) },
                placeholder = { Text("Walked the dog for half an hour") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            if (exercise == null) {
                Button(
                    onClick = {
                        reading = true
                        scope.launch {
                            val g = vm.readExercise(words)
                            exercise = g.exercise
                            minutes = g.minutes.toString()
                            caloriesEdited = false
                            recompute()
                            reading = false
                        }
                    },
                    enabled = words.isNotBlank() && !reading,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    if (reading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Next")
                }
                TextButton(onClick = { exercise = Exercises.byId("walk"); recompute() }, modifier = Modifier.fillMaxWidth()) { Text("Pick from a list instead") }
                TextButton(
                    onClick = { scope.launch { onSaved(vm.logExercise(Exercises.byId("other"), 0, null, null)) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Just log that I moved") }
            } else {
                val e = exercise!!
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Text(e.label) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        minutes, { v -> minutes = v.filter(Char::isDigit).take(3); recompute() },
                        label = { Text("Minutes") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    if (showNumbers) {
                        OutlinedTextField(
                            calories, { v -> calories = v.filter(Char::isDigit).take(4); caloriesEdited = true },
                            label = { Text("Calories burned") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (showNumbers) {
                    Text(
                        "An estimate from the activity, the time and your weight. Change it if your watch or the machine says something else.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = {
                        val m = minutes.toIntOrNull()?.coerceIn(1, 600) ?: 30
                        scope.launch { onSaved(vm.logExercise(e, m, calories.toIntOrNull(), words)) }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) { Text("Save") }
            }
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("What kind of movement?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(Exercises.all) { option ->
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                exercise = option
                                caloriesEdited = false
                                recompute()
                                picking = false
                            }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Close") } },
        )
    }
}
