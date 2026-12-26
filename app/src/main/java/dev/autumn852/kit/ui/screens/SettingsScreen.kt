package dev.autumn852.kit.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.BuildConfig
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.CalorieMath
import dev.autumn852.kit.core.Drink
import dev.autumn852.kit.core.Pace
import dev.autumn852.kit.core.Units
import kotlin.math.roundToInt
import dev.autumn852.kit.notify.Nudges
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: KitViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hasKey by vm.hasKey.collectAsStateWithLifecycle()
    val s = settings ?: return
    val goals = s.goals
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable(s.foxName) { mutableStateOf(s.foxName) }
    var newKey by remember { mutableStateOf("") }
    var replacingKey by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.setNudges(true)
        else Toast.makeText(context, "Notifications are off for Kit. You can allow them in Android settings.", Toast.LENGTH_LONG).show()
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = vm.export(uri)
            Toast.makeText(context, if (ok) "Saved your data" else "Couldn't save the file", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        Section("Your fox") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.setFoxName(name); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (name.isNotBlank() && name.trim() != s.foxName) {
                TextButton(onClick = { vm.setFoxName(name); focus.clearFocus() }) { Text("Save name") }
            }
        }

        Section("Daily goals") {
            Stepper("Meals", goals.mealsPerDay, 1..6, { vm.setGoals(goals.copy(mealsPerDay = it)) })
            SwitchRow("Count snacks too", goals.snacks) { vm.setGoals(goals.copy(snacks = it)) }
            Stepper("Glasses of water", goals.waterGlasses, 1..16, { vm.setGoals(goals.copy(waterGlasses = it)) })
            Stepper("Short breaks", goals.restBreaks, 1..8, { vm.setGoals(goals.copy(restBreaks = it)) })
            Stepper("Bits of movement", goals.moveTimes, 1..6, { vm.setGoals(goals.copy(moveTimes = it)) })
        }

        Section("Nudges") {
            SwitchRow("Gentle nudges from ${s.foxName}", s.nudges) { on ->
                if (on && Nudges.needsPermission(context)) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else vm.setNudges(on)
            }
            Text(
                "Only when ${s.foxName} needs something you haven't done lately. Never at night (9 PM to 9 AM), never more than three a day, and they pause if you're away for a few days.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.nudges && !Nudges.canPost(context)) {
                Text(
                    "Notifications are turned off for Kit in Android settings, so nudges can't show.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Section("Trail day") {
            Text(
                "Once a week, ${s.foxName} invites you on a walk to the lookout. Weighing in first is up to you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                java.time.DayOfWeek.entries.forEach { d ->
                    FilterChip(
                        selected = s.trailDay == d,
                        onClick = { vm.setTrailDay(d) },
                        label = { Text(d.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())) },
                    )
                }
            }
            SwitchRow("Show only the trail, not the number", s.trailHideNumber) { vm.setTrailHideNumber(it) }
        }

        Section("Drinks") {
            Text(
                "Every drink counts. Choose how much of a glass of water each one counts as.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(Drink.DIET_SODA, Drink.COFFEE_TEA, Drink.SPARKLING, Drink.OTHER).forEach { d ->
                var value by remember(s.credit(d)) { mutableStateOf(s.credit(d).toFloat()) }
                Text("${d.label}: ${(value * 100).roundToInt()}% of a glass", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                Slider(
                    value = value,
                    onValueChange = { value = (it * 20).roundToInt() / 20f },
                    onValueChangeFinished = { vm.setDrinkCredit(d, value.toDouble()) },
                    valueRange = 0.25f..1f,
                    steps = 14,
                )
            }
        }

        Section("Calorie plan") {
            val profile = s.profile
            val plan = remember(profile) { vm.planFor(profile) }
            SwitchRow("Show calories and nutrients", goals.showNumbers) { vm.setGoals(goals.copy(showNumbers = it)) }
            val target = goals.calorieTarget
            if (target != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Daily calories", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(onClick = { vm.setGoals(goals.copy(calorieTarget = CalorieMath.clampTarget(target - 50, profile.sex, plan.maintenance))) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Fewer calories")
                    }
                    Text("$target", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
                    FilledTonalIconButton(onClick = { vm.setGoals(goals.copy(calorieTarget = CalorieMath.clampTarget(target + 50, profile.sex, plan.maintenance))) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "More calories")
                    }
                }
                plan.maintenance?.let {
                    Text(
                        "Your body uses about $it a day. Kit won't go below ${minOf(CalorieMath.floor(profile.sex), it)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text("Goal pace", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pace.entries.forEach { p ->
                    FilterChip(selected = profile.pace == p, onClick = { vm.setProfile(profile.copy(pace = p)) }, label = { Text(p.label.substringBefore(",")) })
                }
            }
            var goalText by rememberSaveable(profile.goalWeightKg) {
                mutableStateOf(profile.goalWeightKg?.let { Units.kgToLb(it).roundToInt().toString() }.orEmpty())
            }
            OutlinedTextField(
                goalText, { goalText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                label = { Text("Goal weight (lb)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            val newGoal = goalText.toDoubleOrNull()?.let { Units.lbToKg(it) }
            if (newGoal != profile.goalWeightKg && (goalText.isEmpty() || newGoal != null)) {
                TextButton(onClick = { vm.setProfile(profile.copy(goalWeightKg = newGoal)); focus.clearFocus() }) { Text("Save goal weight") }
            }
            Button(onClick = { vm.recalculateTarget() }) { Text("Recalculate from my latest weight") }
            Text(
                "Uses your weight trend, goal, pace, activity and health answers. To change those answers, go through the welcome questions again below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section("Movement and burn") {
            Text(
                "Your everyday burn, without workouts. Logged movement is added on top, so pick how active your days are without it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val base = s.baseActivity ?: s.profile.activity
            dev.autumn852.kit.core.Activity.entries.forEach { a ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(selected = a == base, onClick = { vm.setBaseActivity(a) })
                    Text(a.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
            var share by remember(s.exerciseShare) { mutableStateOf(s.exerciseShare.toFloat()) }
            Text("Count logged movement at ${(share * 100).roundToInt()}% of the estimate", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            Slider(
                value = share,
                onValueChange = { share = (it * 4).roundToInt() / 4f },
                onValueChangeFinished = { vm.setExerciseShare(share.toDouble()) },
                valueRange = 0f..1f,
                steps = 3,
            )
            Text(
                "Burn estimates usually run high, so half is a safe start.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section("Photo estimates") {
            Text(
                "Kit uses Claude to estimate food from photos, about 1 cent per photo. The key is stored encrypted on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasKey && !replacingKey) {
                Text("A key is saved.", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { replacingKey = true }) { Text("Replace") }
                    TextButton(onClick = { vm.clearKey() }) { Text("Remove") }
                }
            } else {
                val clipboard = LocalClipboardManager.current
                OutlinedTextField(
                    newKey, { newKey = it.trim() },
                    label = { Text("Claude API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { clipboard.getText()?.text?.trim()?.let { newKey = it } }) { Text("Paste") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Copy the key on your computer or from the Claude Console page, then tap Paste.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = {
                    vm.saveKey(newKey)
                    newKey = ""
                    replacingKey = false
                    focus.clearFocus()
                }, enabled = newKey.length > 20) { Text("Save key") }
            }
        }

        Section("Your data") {
            OutlinedButton(onClick = { exporter.launch("kit-export-${LocalDate.now()}.json") }) { Text("Export everything to a file") }
            TextButton(onClick = { vm.restartOnboarding() }) { Text("Go through the welcome questions again") }
        }

        val update by vm.update.collectAsStateWithLifecycle()
        Section("Updates") {
            val status = when (val u = update) {
                is dev.autumn852.kit.UpdateState.Checking -> "Checking..."
                is dev.autumn852.kit.UpdateState.UpToDate -> "You have the newest version."
                is dev.autumn852.kit.UpdateState.Available -> "Version ${u.info.versionName} is ready. Tap Update on the Fox tab, or here."
                is dev.autumn852.kit.UpdateState.Downloading -> "Downloading... ${(u.progress * 100).toInt()}%"
                is dev.autumn852.kit.UpdateState.NeedsPermission -> "Allow Kit to install updates, then tap Update again."
                is dev.autumn852.kit.UpdateState.Failed -> "The download didn't finish. Try again."
                else -> "Kit checks for new versions on its own a few times a day."
            }
            Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.checkForUpdate(force = true) }) { Text("Check now") }
                val u = update
                val info = when (u) {
                    is dev.autumn852.kit.UpdateState.Available -> u.info
                    is dev.autumn852.kit.UpdateState.NeedsPermission -> u.info
                    is dev.autumn852.kit.UpdateState.Failed -> u.info
                    else -> null
                }
                if (info != null) Button(onClick = { vm.installUpdate(info) }) { Text("Update") }
            }
        }

        // Tapping the version seven times shows the debug tools, so they can't be hit by accident.
        var versionTaps by rememberSaveable { mutableStateOf(0) }
        if (versionTaps >= 7) DebugSection(vm, onExport = { exporter.launch("kit-export-${LocalDate.now()}.json") })
        Text(
            "Kit ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable {
                versionTaps++
                if (versionTaps == 7) Toast.makeText(context, "Debug tools are open, above.", Toast.LENGTH_SHORT).show()
            }.padding(8.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
