@file:OptIn(ExperimentalMaterial3Api::class)

package dev.autumn852.kit.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.core.ClaudeResult
import dev.autumn852.kit.core.MealEstimate
import dev.autumn852.kit.core.Food
import dev.autumn852.kit.data.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Log a meal: photo (camera or gallery) with a Claude estimate, or just "I ate" with no photo.
 * Everything is kept in saveable state, because low-memory phones often kill the app while the
 * camera is open.
 */
@Composable
fun MealScreen(vm: KitViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hasKey by vm.hasKey.collectAsStateWithLifecycle()
    val showNumbers = settings?.goals?.showNumbers ?: true
    val foxName = settings?.foxName ?: "Your fox"

    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var estimating by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var isSnack by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var estimated by rememberSaveable { mutableStateOf(false) }
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var chosenFood by remember { mutableStateOf<Food?>(null) }
    val recents by vm.recentFoods.collectAsStateWithLifecycle()

    fun fill(e: MealEstimate, fromEstimate: Boolean) {
        name = e.name
        calories = e.calories.takeIf { it > 0 }?.toString().orEmpty()
        protein = e.proteinG.takeIf { it > 0 || e.calories > 0 }?.toString().orEmpty()
        carbs = e.carbsG.takeIf { it > 0 || e.calories > 0 }?.toString().orEmpty()
        fat = e.fatG.takeIf { it > 0 || e.calories > 0 }?.toString().orEmpty()
        estimated = fromEstimate
    }

    fun estimateFromWords(words: String) {
        detailsOpen = true
        chosenFood = null
        name = words
        estimating = true
        error = null
        scope.launch {
            when (val r = vm.estimateText(words)) {
                is ClaudeResult.Ok -> if (r.value.isFood) fill(r.value, true) else error = "That doesn't sound like food to me. You can still save it."
                is ClaudeResult.Failed -> error = r.message
            }
            estimating = false
        }
    }

    // Leaving without saving throws the photo away. (Not done in onDispose: that also runs when the
    // activity is recreated, which would delete a photo that's still on screen.)
    fun leave() {
        photoPath?.let { vm.discardPhoto(File(it)) }
        onDone()
    }

    fun runEstimate() {
        val path = photoPath ?: return
        estimating = true
        error = null
        scope.launch {
            when (val r = vm.estimate(File(path), note)) {
                is ClaudeResult.Ok -> {
                    val e = r.value
                    if (!e.isFood) {
                        error = "That doesn't look like food to me. You can still save it, or try another photo."
                    }
                    name = e.name
                    calories = e.calories.takeIf { e.isFood }?.toString().orEmpty()
                    protein = e.proteinG.takeIf { e.isFood }?.toString().orEmpty()
                    carbs = e.carbsG.takeIf { e.isFood }?.toString().orEmpty()
                    fat = e.fatG.takeIf { e.isFood }?.toString().orEmpty()
                    estimated = true
                }
                is ClaudeResult.Failed -> error = r.message
            }
            estimating = false
        }
    }

    fun usePhoto(uri: Uri) {
        importing = true
        scope.launch {
            val file = vm.importPhoto(uri)
            importing = false
            if (file == null) {
                error = "Couldn't open that photo. Try another one?"
                return@launch
            }
            photoPath?.let { vm.discardPhoto(File(it)) }
            photoPath = file.absolutePath
            estimated = false
            if (hasKey) runEstimate()
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = capturePath
        if (ok && path != null) usePhoto(Uri.fromFile(File(path)))
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usePhoto(uri)
    }

    fun save(kind: CareKind) {
        val estimate = if (photoPath != null || name.isNotBlank()) MealEstimate(
            isFood = true,
            name = name.trim(),
            calories = calories.toIntOrNull() ?: 0,
            proteinG = protein.toIntOrNull() ?: 0,
            carbsG = carbs.toIntOrNull() ?: 0,
            fatG = fat.toIntOrNull() ?: 0,
            confidence = "medium",
        ).takeIf { calories.isNotBlank() || name.isNotBlank() } else null
        vm.saveMeal(kind, photoPath?.let { File(it) }, estimate, note)
        onDone()
    }

    BackHandler(onBack = ::leave)

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("What are you eating?", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))

        val path = photoPath
        if (path == null && !detailsOpen) {
            Button(
                onClick = {
                    val (file, uri) = Photos.newCaptureTarget(context)
                    capturePath = file.absolutePath
                    takePicture.launch(uri)
                },
                modifier = Modifier.fillMaxWidth().height(72.dp),
                shape = RoundedCornerShape(22.dp),
                enabled = !importing,
            ) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Take a photo", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(22.dp),
                enabled = !importing,
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Choose a photo", style = MaterialTheme.typography.titleMedium)
            }
            if (importing) {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Getting the photo ready...")
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp)) }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Text(
                "No photo? That's fine. $foxName is just happy you ate.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            FoodPicker(
                vm = vm,
                query = query,
                onQuery = { query = it },
                recents = recents,
                hasKey = hasKey,
                showNumbers = showNumbers,
                onFood = { f -> chosenFood = f; fill(f.forGrams(f.defaultPortion.grams), false); detailsOpen = true },
                onRecent = { r -> chosenFood = null; fill(r, false); detailsOpen = true },
                onAskClaude = { estimateFromWords(it) },
                onManual = { words -> chosenFood = null; fill(MealEstimate(true, words, 0, 0, 0, 0, "low"), false); detailsOpen = true },
                onJustLog = { snack -> save(if (snack) CareKind.SNACK else CareKind.MEAL) },
            )
        } else {
            if (path != null) {
                PhotoPreview(path)
                Spacer(Modifier.height(12.dp))
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !isSnack, onClick = { isSnack = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Meal") }
                SegmentedButton(selected = isSnack, onClick = { isSnack = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Snack") }
            }
            Spacer(Modifier.height(12.dp))

            if (estimating) {
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("$foxName is sniffing it out...", style = MaterialTheme.typography.bodyLarge)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
            if (!hasKey && path != null) {
                Text(
                    "Add a Claude key in Settings to get estimates from photos. You can still save this.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }

            chosenFood?.let { food ->
                PortionPicker(food, showNumbers) { e -> fill(e, false) }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(name, { name = it }, label = { Text("What is it?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (showNumbers) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Calories", calories, Modifier.weight(1f)) { calories = it }
                    NumberField("Protein g", protein, Modifier.weight(1f)) { protein = it }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Carbs g", carbs, Modifier.weight(1f)) { carbs = it }
                    NumberField("Fat g", fat, Modifier.weight(1f)) { fat = it }
                }
                if (estimated) {
                    Text(
                        "These are estimates. Change anything that looks off.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                note, { note = it },
                label = { Text("Anything to add? (optional)") },
                placeholder = { Text("For example: I ate about half") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (hasKey && note.isNotBlank() && !estimating && path != null) {
                TextButton(onClick = { runEstimate() }) { Text("Estimate again with my note") }
            }
            if (hasKey && path == null && chosenFood == null && name.isNotBlank() && !estimating) {
                TextButton(onClick = { estimateFromWords(listOf(name, note).filter { it.isNotBlank() }.joinToString(". ")) }) {
                    Text("Estimate with Claude")
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { save(if (isSnack) CareKind.SNACK else CareKind.MEAL) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(22.dp),
                enabled = !estimating,
            ) { Text("Save", style = MaterialTheme.typography.titleMedium) }
            TextButton(
                onClick = {
                    path?.let { vm.discardPhoto(File(it)) }
                    photoPath = null
                    detailsOpen = false
                    chosenFood = null
                    name = ""; calories = ""; protein = ""; carbs = ""; fat = ""; error = null; estimated = false
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (path != null) "Use a different photo" else "Start over") }
        }
    }
}

@Composable
private fun PhotoPreview(path: String) {
    val bitmap by produceState(initialValue = null as android.graphics.Bitmap?, path) {
        value = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(path) }
    }
    val b = bitmap
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = "Meal photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(20.dp)),
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(5)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}
