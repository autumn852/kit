@file:OptIn(ExperimentalMaterial3Api::class)

package dev.autumn852.kit.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.UpdateState
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.core.Drink
import dev.autumn852.kit.core.Need
import dev.autumn852.kit.ui.fox.FoxView
import kotlinx.coroutines.launch

@Composable
fun FoxScreen(vm: KitViewModel, snackbar: SnackbarHostState, onMeal: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val fox by vm.fox.collectAsStateWithLifecycle()
    val warmth by vm.warmth.collectAsStateWithLifecycle()
    val reaction by vm.reaction.collectAsStateWithLifecycle()
    val forgiveness by vm.forgiveness.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var restSheet by remember { mutableStateOf(false) }
    var otherDrink by remember { mutableStateOf(false) }
    var drinkSheet by remember { mutableStateOf(false) }
    var moveSheet by remember { mutableStateOf(false) }
    val lastDrink by vm.lastDrink.collectAsStateWithLifecycle()
    val trail by vm.trail.collectAsStateWithLifecycle()
    val lookout by vm.lookout.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    var weighing by remember { mutableStateOf(false) }
    var recap by remember { mutableStateOf<List<dev.autumn852.kit.core.RecapCard>?>(null) }

    val s = settings ?: return
    val f = fox ?: return
    val visible = warmth.unlocked.filterNot { it in s.hiddenAccessories }.toSet()

    fun drinkLog(drink: Drink, name: String? = null, calories: Int? = null) {
        scope.launch {
            val id = vm.logDrink(drink, name, calories)
            snackbar.currentSnackbarData?.dismiss()
            val label = if (drink == Drink.WATER) "Glass of water" else (name?.takeIf { it.isNotBlank() } ?: drink.label)
            val result = snackbar.showSnackbar("$label logged", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) vm.delete(id)
        }
    }

    fun goodnight() {
        scope.launch {
            val id = vm.sayGoodnight()
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar("${s.foxName} is tucked in. Tomorrow starts fresh.", actionLabel = "Not yet", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) vm.undoGoodnight(id)
        }
    }

    fun quickLog(kind: CareKind, message: String) {
        scope.launch {
            val id = vm.log(kind)
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) vm.delete(id)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s.foxName, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("${warmth.warmth} warmth", style = MaterialTheme.typography.labelLarge)
        }

        UpdateCard(update, onUpdate = { vm.installUpdate(it) })

        if (trail?.due == true) {
            val invite = remember(s.foxName) { dev.autumn852.kit.core.Trail.inviteLine(s.foxName, System.currentTimeMillis().toInt()) }
            TrailInviteCard(
                line = invite,
                onWalk = { weighing = true },
                onSkip = {
                    val line = vm.skipTrail()
                    if (line != null) scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(line, duration = SnackbarDuration.Short)
                    }
                },
            )
        }

        FoxView(
            mood = f.mood,
            accessories = visible,
            hopKey = reaction?.id,
            modifier = Modifier.fillMaxWidth().height(230.dp),
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = reaction?.line ?: f.line,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "line",
            ) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp),
                )
            }
        }

        forgiveness?.let { line ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                Text(line, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp))
            }
        }

        val target = s.goals.calorieTarget
        if (s.goals.showNumbers && target != null) {
            val left = target + today.exerciseCounted - today.calories
            Text(
                if (left >= 0) "About $left calories left today" else "A little over today, and that's okay",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Need.FED to "Food", Need.WATER to "Water", Need.REST to "Rest", Need.PLAY to "Play").forEach { (need, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    LinearProgressIndicator(
                        progress = { ((f.needs[need] ?: 0.0) / 100.0).toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        drawStopIndicator = {},
                    )
                    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CareButton("Meal", CareKind.MEAL.icon(), Modifier.weight(1f), onMeal)
            CareButton("Drink", CareKind.WATER.icon(), Modifier.weight(1f)) { drinkSheet = true }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CareButton("Rest", CareKind.REST.icon(), Modifier.weight(1f)) { restSheet = true }
            CareButton("Move", CareKind.MOVE.icon(), Modifier.weight(1f)) { moveSheet = true }
        }

        // Good night: puts the fox to bed and closes the day. Shown in the evening and at night.
        val hour = java.time.LocalTime.now().hour
        val asleep = f.mood == dev.autumn852.kit.core.Mood.COZY && s.bedtimeMillis != null &&
            System.currentTimeMillis() - s.bedtimeMillis < 10L * 60 * 60 * 1000
        if (!asleep && (hour >= 18 || hour < 4)) {
            Spacer(Modifier.height(12.dp))
            CareButton("Good night, ${s.foxName}", CareKind.SLEEP.icon(), Modifier.fillMaxWidth()) { goodnight() }
        }

        if (warmth.unlocked.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("Dress up ${s.foxName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().horizontalScrollRow(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                warmth.unlocked.forEach { a ->
                    val on = a !in s.hiddenAccessories
                    FilterChip(selected = on, onClick = { vm.setAccessoryHidden(a, on) }, label = { Text(a.label) })
                }
            }
        }
        warmth.next?.let { next ->
            Text(
                "${next.warmthNeeded - warmth.warmth} more warmth until the ${next.label.lowercase()}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { vm.viewTrail() }, modifier = Modifier.weight(1f)) { Text("Our trail") }
            TextButton(onClick = { scope.launch { recap = vm.weeklyRecap() } }, modifier = Modifier.weight(1f)) { Text("Our week") }
        }
    }

    if (weighing) {
        TrailWeighDialog(
            lastKg = weights.lastOrNull()?.weightKg,
            hideNumber = trail?.hideNumber == true,
            onWalk = { lb -> weighing = false; vm.walkTrail(lb) },
            onDismiss = { weighing = false },
        )
    }

    lookout?.let { info ->
        LookoutScreen(
            info = info,
            onRecap = {
                vm.closeLookout()
                scope.launch { recap = vm.weeklyRecap() }
            },
            onClose = { vm.closeLookout() },
        )
    }

    recap?.let { cards ->
        RecapStory(cards, visible, onClose = { recap = null })
    }

    if (drinkSheet) {
        DrinkSheet(
            lastDrink = lastDrink,
            creditOf = { s.credit(it) },
            onPick = { d -> drinkSheet = false; drinkLog(d) },
            onOther = { drinkSheet = false; otherDrink = true },
            onDismiss = { drinkSheet = false },
        )
    }

    if (moveSheet) {
        MoveSheet(
            vm = vm,
            showNumbers = s.goals.showNumbers,
            onSaved = { id ->
                moveSheet = false
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar("Movement logged", actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) vm.delete(id)
                }
            },
            onDismiss = { moveSheet = false },
        )
    }

    if (otherDrink) {
        var name by remember { mutableStateOf("") }
        var calories by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { otherDrink = false },
            title = { Text("What are you drinking?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text("Drink") }, singleLine = true)
                    if (s.goals.showNumbers) {
                        OutlinedTextField(
                            calories, { calories = it.filter(Char::isDigit).take(4) },
                            label = { Text("Calories (optional)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    Text("It counts as ${(s.credit(Drink.OTHER) * 100).toInt()}% of a glass toward your drinks.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { otherDrink = false; drinkLog(Drink.OTHER, name, calories.toIntOrNull()) }) { Text("Log it") }
            },
            dismissButton = { TextButton(onClick = { otherDrink = false }) { Text("Cancel") } },
        )
    }

    if (restSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { restSheet = false }, sheetState = sheetState) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                Text("What kind of rest?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 16.dp))
                CareButton("A short break", CareKind.REST.icon(), Modifier.fillMaxWidth()) {
                    restSheet = false
                    quickLog(CareKind.REST, "Break logged")
                }
                Spacer(Modifier.height(12.dp))
                CareButton("Good night, ${s.foxName}", CareKind.SLEEP.icon(), Modifier.fillMaxWidth()) {
                    restSheet = false
                    goodnight()
                }
                Text(
                    "Puts ${s.foxName} to bed and wraps up today, so tomorrow starts fresh.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                )
                CareButton("I slept well", CareKind.SLEEP.icon(), Modifier.fillMaxWidth()) {
                    restSheet = false
                    quickLog(CareKind.SLEEP, "Sleep logged")
                }
            }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollRow(): Modifier = this.padding(top = 6.dp).horizontalScroll(rememberScrollState())

@Composable
private fun UpdateCard(state: UpdateState, onUpdate: (dev.autumn852.kit.update.UpdateInfo) -> Unit) {
    val (text, info, busy) = when (state) {
        is UpdateState.Available -> Triple("A new version of Kit is ready.", state.info, false)
        is UpdateState.NeedsPermission -> Triple("Allow Kit to install updates in the screen that opened, then tap Update again.", state.info, false)
        is UpdateState.Downloading -> Triple("Downloading the update... ${(state.progress * 100).toInt()}%", state.info, true)
        is UpdateState.Failed -> Triple("The update didn't download. Check your connection and try again.", state.info, false)
        else -> return
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (!busy) TextButton(onClick = { onUpdate(info) }) { Text("Update") }
        }
    }
}

@Composable
fun CareButton(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(76.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}
