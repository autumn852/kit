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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.Goals
import dev.autumn852.kit.core.Mood
import dev.autumn852.kit.core.Onboarding
import dev.autumn852.kit.notify.Nudges
import dev.autumn852.kit.ui.fox.FoxView

/**
 * A short, friendly conversation with the fox: name it, a few plain questions answered with a tap or in
 * her own words, then a small plan she can adjust. No pitch, no paywall, nothing to sign up for.
 */
@Composable
fun OnboardingScreen(vm: KitViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var foxName by rememberSaveable { mutableStateOf(settings?.foxName?.takeIf { settings?.onboarded == false && it != "Maple" }.orEmpty()) }
    // Answers survive the app being closed mid-way: saved as "id\u0000answer" strings.
    var answerList by rememberSaveable { mutableStateOf(listOf<String>()) }
    val answers: Map<String, String> = answerList.associate { it.substringBefore('\u0000') to it.substringAfter('\u0000') }
    var step by rememberSaveable { mutableStateOf("hello") }
    var showKeyDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Whatever she picks in the system prompt, her answer stands; Settings can turn nudges on later.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val name = foxName.trim().ifBlank { "your fox" }
    val questions = Onboarding.questions(name).filter { Onboarding.shouldAsk(it.id, answers) }

    fun answer(id: String, value: String) {
        if (id == Onboarding.NUDGES && value == Onboarding.CHIP_NUDGES_YES && Nudges.needsPermission(context)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        answerList = answerList.filterNot { it.substringBefore('\u0000') == id } + "$id\u0000$value"
        val next = Onboarding.questions(name)
            .filter { Onboarding.shouldAsk(it.id, answers + (id to value)) }
            .map { it.id }
            .let { ids -> ids.getOrNull(ids.indexOf(id) + 1) }
        step = next ?: "plan"
    }

    fun back() {
        val ids = listOf("hello") + questions.map { it.id } + "plan"
        val i = ids.indexOf(step)
        if (i > 0) step = ids[i - 1]
    }

    BackHandler(enabled = step != "hello", onBack = ::back)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step != "hello") {
                IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            }
        }
        FoxView(
            mood = if (step == "plan") Mood.JOYFUL else Mood.CONTENT,
            accessories = emptySet(),
            hopKey = step,
            modifier = Modifier.size(170.dp),
        )
        Spacer(Modifier.height(12.dp))

        AnimatedContent(targetState = step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "step") { current ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (current) {
                    "hello" -> HelloStep(
                        foxName = foxName,
                        onNameChange = { foxName = it.take(20) },
                        onNext = { step = questions.first().id },
                        onAddKey = { showKeyDialog = true },
                    )
                    "plan" -> PlanStep(vm, answers, foxName.trim().ifBlank { "Maple" })
                    else -> questions.firstOrNull { it.id == current }?.let { q ->
                        QuestionStep(q.prompt, q.chips, q.textHint, q.skippable, answers[q.id]) { answer(q.id, it) }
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
private fun QuestionStep(
    prompt: String,
    chips: List<String>,
    textHint: String,
    skippable: Boolean,
    previous: String?,
    onAnswer: (String) -> Unit,
) {
    var text by rememberSaveable(prompt) { mutableStateOf(previous?.takeIf { it !in chips }.orEmpty()) }
    Bubble(prompt)
    Spacer(Modifier.height(16.dp))
    chips.forEach { chip ->
        OutlinedButton(
            onClick = { onAnswer(chip) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(56.dp),
            shape = RoundedCornerShape(18.dp),
        ) { Text(chip, style = MaterialTheme.typography.titleMedium) }
    }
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
    if (skippable) {
        TextButton(onClick = { onAnswer(Onboarding.CHIP_NO_TARGET) }) { Text("Skip") }
    }
}

@Composable
private fun PlanStep(vm: KitViewModel, answers: Map<String, String>, foxName: String) {
    var goals by remember { mutableStateOf<Goals?>(null) }
    LaunchedEffect(answers) { goals = vm.goalsFrom(answers, foxName) }
    val g = goals
    if (g == null) {
        Bubble("Let me think about a plan for us...")
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator()
        return
    }
    Bubble("Here's a little plan for us. We can change it any time.")
    Spacer(Modifier.height(16.dp))
    Stepper("Meals", g.mealsPerDay, 1..6, { goals = g.copy(mealsPerDay = it) })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Count snacks too", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = g.snacks, onCheckedChange = { goals = g.copy(snacks = it) })
    }
    Stepper("Glasses of water", g.waterGlasses, 1..16, { goals = g.copy(waterGlasses = it) })
    Stepper("Short breaks", g.restBreaks, 1..8, { goals = g.copy(restBreaks = it) })
    Stepper("Bits of movement", g.moveTimes, 1..6, { goals = g.copy(moveTimes = it) })
    if (g.showNumbers && (g.calorieTarget != null || g.proteinTargetG != null)) {
        val parts = listOfNotNull(g.calorieTarget?.let { "about $it calories" }, g.proteinTargetG?.let { "$it g protein" })
        Text(
            "Aiming for ${parts.joinToString(" and ")} a day.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Text(
        buildString {
            append(if (g.showNumbers) "I'll show calories and nutrients when you log food." else "I'll keep it simple: no numbers, just me.")
            if (Onboarding.wantsNudges(answers)) append(" And I'll give you a gentle nudge now and then.")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    Spacer(Modifier.height(8.dp))
    BigButton("Sounds good", onClick = { vm.finishOnboarding(foxName, g, Onboarding.wantsNudges(answers)) })
}

@Composable
private fun Bubble(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun BigButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(60.dp),
        shape = RoundedCornerShape(20.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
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
                OutlinedTextField(
                    key, { key = it.trim() },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text("Paste the key") },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }, enabled = key.length > 20) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
