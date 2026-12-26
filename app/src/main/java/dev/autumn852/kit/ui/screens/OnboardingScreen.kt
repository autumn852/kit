package dev.autumn852.kit.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.Activity
import dev.autumn852.kit.core.CalorieMath
import dev.autumn852.kit.core.Goals
import dev.autumn852.kit.core.Mood
import dev.autumn852.kit.core.Onboarding
import dev.autumn852.kit.core.Pace
import dev.autumn852.kit.core.Profile
import dev.autumn852.kit.core.Sex
import dev.autumn852.kit.core.Units
import dev.autumn852.kit.notify.Nudges
import dev.autumn852.kit.ui.fox.FoxView
import kotlinx.serialization.json.Json
import java.text.NumberFormat
import kotlin.math.roundToInt

private const val HELLO = "hello"
private const val WHATS_NEW = "whats_new"
private const val ABOUT = "about"
private const val GOAL = "goal"
private const val ACTIVITY = "activity"
private const val HEALTH = "health"
private const val PLAN = "plan"

private val profileJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * A short, friendly conversation with the fox: name it, a few basics for the calorie number, a goal,
 * a few skippable health questions that keep the plan safe, then quick daily-care questions answered
 * with a tap or in her own words, and finally a plan she can adjust. No pitch, no paywall.
 */
@Composable
fun OnboardingScreen(vm: KitViewModel, catchUp: Boolean = false) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var foxName by rememberSaveable {
        mutableStateOf(if (catchUp) settings?.foxName.orEmpty() else settings?.foxName?.takeIf { it != "Maple" }.orEmpty())
    }
    // Answers survive the app being closed mid-way: saved as "id\u0000answer" strings.
    var answerList by rememberSaveable { mutableStateOf(listOf<String>()) }
    val answers: Map<String, String> = answerList.associate { it.substringBefore('\u0000') to it.substringAfter('\u0000') }
    var profileText by rememberSaveable {
        mutableStateOf(profileJson.encodeToString(Profile.serializer(), settings?.profile ?: Profile()))
    }
    val profile = runCatching { profileJson.decodeFromString(Profile.serializer(), profileText) }.getOrDefault(Profile())
    fun setProfile(p: Profile) { profileText = profileJson.encodeToString(Profile.serializer(), p) }

    var step by rememberSaveable { mutableStateOf(if (catchUp) WHATS_NEW else HELLO) }
    var showKeyDialog by remember { mutableStateOf(false) }
    // Whatever she picks in Android's prompt, her answer stands; Settings can turn nudges on later.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val name = foxName.trim().ifBlank { "your fox" }
    val questions = Onboarding.questions(name)
    val order = if (catchUp) {
        listOf(WHATS_NEW, ABOUT, GOAL, ACTIVITY, HEALTH, Onboarding.NUDGES, PLAN)
    } else {
        listOf(HELLO, ABOUT, GOAL, ACTIVITY, HEALTH) + questions.map { it.id } + PLAN
    }

    fun next() { step = order.getOrElse(order.indexOf(step) + 1) { PLAN } }
    fun back() { order.indexOf(step).takeIf { it > 0 }?.let { step = order[it - 1] } }

    fun answer(id: String, value: String) {
        if (id == Onboarding.NUDGES && value == Onboarding.CHIP_NUDGES_YES && Nudges.needsPermission(context)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        answerList = answerList.filterNot { it.substringBefore('\u0000') == id } + "$id\u0000$value"
        next()
    }

    BackHandler(enabled = step != order.first(), onBack = ::back)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step != order.first()) {
                IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            }
        }
        FoxView(
            mood = if (step == PLAN) Mood.JOYFUL else Mood.CONTENT,
            accessories = emptySet(),
            hopKey = step,
            modifier = Modifier.size(150.dp),
        )
        Spacer(Modifier.height(12.dp))

        AnimatedContent(targetState = step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "step") { current ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (current) {
                    HELLO -> HelloStep(foxName, { foxName = it.take(20) }, ::next) { showKeyDialog = true }
                    WHATS_NEW -> {
                        Bubble("Hi again! I've learned a few new tricks, like helping with a daily calorie number and your weight trend. I just need a few quick answers.")
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Everything you've logged is still here, and I'm still $name.",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        BigButton("Let's go", onClick = ::next)
                    }
                    ABOUT -> AboutStep(profile, ::setProfile, ::next)
                    GOAL -> GoalStep(profile, ::setProfile, ::next)
                    ACTIVITY -> {
                        Bubble("How active is a normal day for you?")
                        Spacer(Modifier.height(16.dp))
                        Activity.entries.forEach { a ->
                            ChoiceButton(a.label, selected = profile.activity == a) { setProfile(profile.copy(activity = a)); next() }
                        }
                    }
                    HEALTH -> HealthStep(profile, ::setProfile, ::next)
                    PLAN -> PlanStep(vm, answers, profile, foxName.trim().ifBlank { "Maple" }, if (catchUp) settings?.goals else null)
                    else -> questions.firstOrNull { it.id == current }?.let { q ->
                        QuestionStep(q.prompt, q.chips, q.textHint, answers[q.id]) { answer(q.id, it) }
                    }
                }
            }
        }
    }

    if (showKeyDialog) KeyDialog(onSave = { vm.saveKey(it); showKeyDialog = false }, onDismiss = { showKeyDialog = false })
}

@Composable
private fun HelloStep(foxName: String, onNameChange: (String) -> Unit, onNext: () -> Unit, onAddKey: () -> Unit) {
    Bubble("Hi! I'm a little fox, and I'd love to keep you company. What should I call myself?")
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = foxName,
        onValueChange = onNameChange,
        placeholder = { Text("A name for me") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (foxName.isNotBlank()) onNext() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Onboarding.nameSuggestions.forEach { n ->
            TextButton(onClick = { onNameChange(n) }, modifier = Modifier.weight(1f)) { Text(n, maxLines = 1) }
        }
    }
    Spacer(Modifier.height(12.dp))
    BigButton(if (foxName.isBlank()) "Pick a name first" else "That's my name!", enabled = foxName.isNotBlank(), onClick = onNext)
    Spacer(Modifier.height(24.dp))
    TextButton(onClick = onAddKey) {
        Text("Setting this up for someone? Add the Claude key", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun AboutStep(profile: Profile, onChange: (Profile) -> Unit, onNext: () -> Unit) {
    val (ft0, in0) = profile.heightCm?.let { Units.cmToFeetInches(it) } ?: (null to null)
    var age by rememberSaveable { mutableStateOf(profile.ageYears?.toString().orEmpty()) }
    var feet by rememberSaveable { mutableStateOf(ft0?.toString().orEmpty()) }
    var inches by rememberSaveable { mutableStateOf(in0?.toString().orEmpty()) }
    var pounds by rememberSaveable { mutableStateOf(profile.weightKg?.let { Units.kgToLb(it).roundToInt().toString() }.orEmpty()) }

    Bubble("To work out a daily calorie number that fits you, I need a few basics. They stay on this phone.")
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberInput("Age", age, Modifier.weight(1f)) { age = it.take(3) }
        NumberInput("Weight (lb)", pounds, Modifier.weight(1.4f), decimal = true) { pounds = it.take(5) }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberInput("Height (ft)", feet, Modifier.weight(1f)) { feet = it.take(1) }
        NumberInput("and (in)", inches, Modifier.weight(1f)) { inches = it.take(2) }
    }
    Spacer(Modifier.height(14.dp))
    Text("For the calorie formula, which fits best?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sex.entries.forEach { s ->
            FilterChip(selected = profile.sex == s, onClick = { onChange(profile.copy(sex = s)) }, label = { Text(s.label) })
        }
    }
    Spacer(Modifier.height(16.dp))
    val ready = age.toIntOrNull() != null && feet.toIntOrNull() != null && pounds.toDoubleOrNull() != null
    BigButton("Next", enabled = ready) {
        onChange(
            profile.copy(
                ageYears = age.toIntOrNull(),
                heightCm = Units.feetInchesToCm(feet.toIntOrNull() ?: 0, (inches.toIntOrNull() ?: 0).coerceIn(0, 11)),
                weightKg = pounds.toDoubleOrNull()?.let { Units.lbToKg(it) },
            ),
        )
        onNext()
    }
    TextButton(onClick = onNext) { Text("Skip for now") }
}

@Composable
private fun GoalStep(profile: Profile, onChange: (Profile) -> Unit, onNext: () -> Unit) {
    var goal by rememberSaveable { mutableStateOf(profile.goalWeightKg?.let { Units.kgToLb(it).roundToInt().toString() }.orEmpty()) }
    Bubble("What weight would you like to work toward? Any pace is a good pace.")
    Spacer(Modifier.height(16.dp))
    NumberInput("Goal weight (lb)", goal, Modifier.fillMaxWidth(), decimal = true) { goal = it.take(5) }
    Spacer(Modifier.height(12.dp))
    Text("How fast feels right?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    Pace.entries.forEach { p ->
        ChoiceButton(p.label, selected = profile.pace == p) { onChange(profile.copy(pace = p)) }
    }
    Spacer(Modifier.height(12.dp))
    BigButton("Next", enabled = goal.toDoubleOrNull() != null) {
        onChange(profile.copy(goalWeightKg = goal.toDoubleOrNull()?.let { Units.lbToKg(it) }))
        onNext()
    }
    TextButton(onClick = { onChange(profile.copy(goalWeightKg = null)); onNext() }) { Text("Skip, I just want to keep steady") }
}

@Composable
private fun HealthStep(profile: Profile, onChange: (Profile) -> Unit, onNext: () -> Unit) {
    var doctor by rememberSaveable { mutableStateOf(profile.doctorNote.orEmpty()) }
    Bubble("A few health questions, so the plan is safe for you. Skip anything you like. Your answers stay on this phone.")
    Spacer(Modifier.height(12.dp))
    ToggleRow("I'm pregnant or breastfeeding", profile.pregnantOrBreastfeeding) { onChange(profile.copy(pregnantOrBreastfeeding = it)) }
    ToggleRow("I have diabetes, or take a medicine that changes my appetite or blood sugar", profile.diabetesOrMeds) { onChange(profile.copy(diabetesOrMeds = it)) }
    ToggleRow("I've had an eating disorder, or struggled with eating in a way that worried me or a doctor", profile.eatingDisorderHistory) { onChange(profile.copy(eatingDisorderHistory = it)) }
    Text(
        "I ask so I don't push a diet that could be unsafe. Any yes here means a gentler plan, never a lecture.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = doctor,
        onValueChange = { doctor = it.take(300) },
        label = { Text("Anything a doctor has told you about food or weight? (optional)") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(14.dp))
    BigButton("Next") {
        onChange(profile.copy(doctorNote = doctor.trim().ifBlank { null }))
        onNext()
    }
}

@Composable
private fun QuestionStep(
    prompt: String,
    chips: List<String>,
    textHint: String,
    previous: String?,
    onAnswer: (String) -> Unit,
) {
    var text by rememberSaveable(prompt) { mutableStateOf(previous?.takeIf { it !in chips }.orEmpty()) }
    Bubble(prompt)
    Spacer(Modifier.height(16.dp))
    chips.forEach { chip -> ChoiceButton(chip, selected = previous == chip) { onAnswer(chip) } }
    if (textHint.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(300) },
            placeholder = { Text(textHint) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onAnswer(text.trim()) }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (text.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            BigButton("Next", onClick = { onAnswer(text.trim()) })
        }
    }
}

@Composable
private fun PlanStep(vm: KitViewModel, answers: Map<String, String>, profile: Profile, foxName: String, existingGoals: Goals?) {
    val plan = remember(profile) { vm.planFor(profile) }
    var goals by remember { mutableStateOf<Goals?>(null) }
    LaunchedEffect(answers) {
        val g = existingGoals ?: vm.goalsFrom(answers, foxName)
        goals = g.copy(calorieTarget = plan.target, showNumbers = !plan.suggestHideNumbers)
    }
    val g = goals
    if (g == null) {
        Bubble("Let me think about a plan for us...")
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        return
    }
    val fmt = remember { NumberFormat.getIntegerInstance() }
    Bubble("Here's a little plan for us. We can change it any time.")
    Spacer(Modifier.height(16.dp))

    val target = g.calorieTarget
    if (target != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("About ${fmt.format(target)} calories a day", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                val goalLb = profile.goalWeightKg?.let { Units.kgToLb(it).roundToInt() }
                val maintenance = plan.maintenance
                val sub = if (plan.losing && target == plan.target && goalLb != null) {
                    "That's about ${formatPace(plan.lbPerWeek)} a week toward $goalLb lb."
                } else if (maintenance != null && target < maintenance) {
                    "That's ${fmt.format(maintenance - target)} under your maintenance of ${fmt.format(maintenance)}."
                } else "That's about what your body uses in a day."
                Text(sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { goals = g.copy(calorieTarget = CalorieMath.clampTarget(target - 50, profile.sex, plan.maintenance)) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Fewer calories")
                    }
                    Spacer(Modifier.width(16.dp))
                    FilledTonalIconButton(onClick = { goals = g.copy(calorieTarget = CalorieMath.clampTarget(target + 50, profile.sex, plan.maintenance)) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "More calories")
                    }
                }
            }
        }
    }
    plan.notes.forEach { note ->
        Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    }
    Spacer(Modifier.height(12.dp))
    Stepper("Meals", g.mealsPerDay, 1..6, { goals = g.copy(mealsPerDay = it) })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Count snacks too", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = g.snacks, onCheckedChange = { goals = g.copy(snacks = it) })
    }
    Stepper("Glasses of water", g.waterGlasses, 1..16, { goals = g.copy(waterGlasses = it) })
    Stepper("Short breaks", g.restBreaks, 1..8, { goals = g.copy(restBreaks = it) })
    Stepper("Bits of movement", g.moveTimes, 1..6, { goals = g.copy(moveTimes = it) })
    Text(
        buildString {
            append(if (g.showNumbers) "I'll show calories and nutrients when you log food." else "I'll keep the numbers out of sight to start. You can turn them on in Settings.")
            if (Onboarding.wantsNudges(answers)) append(" And I'll give you a gentle nudge now and then.")
            append(" Missed a log or had a big day? That's okay. We just keep going.")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    Spacer(Modifier.height(8.dp))
    BigButton("Sounds good", onClick = { vm.finishOnboarding(foxName, g, Onboarding.wantsNudges(answers), profile, fresh = existingGoals == null) })
}

fun formatPace(lbPerWeek: Double): String = when {
    lbPerWeek < 0.75 -> "half a pound"
    lbPerWeek < 1.25 -> "a pound"
    else -> "a pound and a half"
}

@Composable
private fun Bubble(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(56.dp), shape = RoundedCornerShape(18.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(56.dp), shape = RoundedCornerShape(18.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NumberInput(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && it == '.') }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

@Composable
private fun BigButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(20.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun KeyDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Claude key") },
        text = {
            Column {
                Text("Used to estimate food from photos and to read answers written in your own words. Stored encrypted on this phone.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(key, { key = it.trim() }, singleLine = true, visualTransformation = PasswordVisualTransformation(), placeholder = { Text("Paste the key") })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }, enabled = key.length > 20) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
