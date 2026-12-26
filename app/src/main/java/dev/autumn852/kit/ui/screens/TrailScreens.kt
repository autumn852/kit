package dev.autumn852.kit.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.autumn852.kit.LookoutInfo
import dev.autumn852.kit.TrailInfo
import dev.autumn852.kit.WelcomeInfo
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.Mood
import dev.autumn852.kit.core.RecapCard
import dev.autumn852.kit.core.Units
import dev.autumn852.kit.ui.fox.FoxView
import dev.autumn852.kit.ui.theme.Cream
import dev.autumn852.kit.ui.theme.FoxOrange
import kotlinx.coroutines.delay
import java.text.NumberFormat

private val Moss = Color(0xFF4F7A68)
private val MossDeep = Color(0xFF2F5D50)
private val Plum = Color(0xFF5B4270)
private val PlumLight = Color(0xFF7A5C8F)
private val Dusk = Color(0xFF3B2A24)
private val DuskLight = Color(0xFF6B4A3A)
private val Ember = Color(0xFFB8561E)

/** Backgrounds for the full-screen moments. All dark enough for cream text, in light and dark mode. */
private val storyBackgrounds = listOf(
    Brush.verticalGradient(listOf(Ember, Color(0xFF8A3D14))),
    Brush.verticalGradient(listOf(MossDeep, Moss)),
    Brush.verticalGradient(listOf(Plum, PlumLight)),
    Brush.verticalGradient(listOf(Dusk, DuskLight)),
)

// ---- Trail day invite on the Fox tab ----

@Composable
fun TrailInviteCard(line: String, onWalk: () -> Unit, onSkip: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(line, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSkip) { Text("Not this week") }
                Spacer(Modifier.size(8.dp))
                FilledTonalButton(onClick = onWalk) { Text("Let's go") }
            }
        }
    }
}

/** The weigh-in before the walk. Stepping on the scale is optional; the walk happens either way. */
@Composable
fun TrailWeighDialog(lastKg: Double?, hideNumber: Boolean, onWalk: (Double?) -> Unit, onDismiss: () -> Unit) {
    var lb by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Step on the scale?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    lb, { v -> lb = v.filter { it.isDigit() || it == '.' }.take(5) },
                    label = { Text("Pounds") },
                    placeholder = { if (!hideNumber) lastKg?.let { Text(Units.formatLb(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(
                    if (hideNumber) "I'll only show you the trail, not the number."
                    else "Any number is just information. The trail follows the trend, not one day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            val value = lb.toDoubleOrNull()?.takeIf { it in 60.0..800.0 }
            TextButton(onClick = { onWalk(value) }, enabled = value != null) { Text("Walk to the lookout") }
        },
        dismissButton = { TextButton(onClick = { onWalk(null) }) { Text("Just walk today") } },
    )
}

// ---- The trail map ----

/**
 * A winding path from home (bottom left) to the lookout (top right). Earlier trail days are little
 * footprints, the fox sits where the trend says we are. Drawn once per frame with no allocation-heavy work.
 */
@Composable
fun TrailMap(trail: TrailInfo, modifier: Modifier = Modifier, animate: Boolean = true) {
    val walk = remember { Animatable(if (animate) (trail.marks.lastOrNull() ?: 0.0).toFloat() else trail.progress.toFloat()) }
    LaunchedEffect(trail.progress) {
        walk.animateTo(trail.progress.toFloat(), tween(1600, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.90f)
            cubicTo(w * 0.70f, h * 0.95f, w * 0.85f, h * 0.70f, w * 0.50f, h * 0.58f)
            cubicTo(w * 0.15f, h * 0.46f, w * 0.20f, h * 0.22f, w * 0.82f, h * 0.16f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val length = measure.length

        // Hills in the background.
        drawCircle(Color.White.copy(alpha = 0.06f), radius = w * 0.55f, center = Offset(w * 0.15f, h * 1.1f))
        drawCircle(Color.White.copy(alpha = 0.05f), radius = w * 0.5f, center = Offset(w * 0.95f, h * 0.95f))

        // The whole trail, dotted, then the walked part solid.
        drawPath(path, Cream.copy(alpha = 0.35f), style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 18f))))
        val walked = Path()
        measure.getSegment(0f, length * walk.value, walked, true)
        drawPath(walked, Cream, style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round))

        // Home at the start.
        val home = measure.getPosition(0f)
        drawCircle(Cream, radius = 9.dp.toPx(), center = home)
        drawCircle(Ember, radius = 4.dp.toPx(), center = home)

        // The lookout at the end: a little tower with a flag.
        val end = measure.getPosition(length)
        val t = 10.dp.toPx()
        drawRect(Cream, topLeft = Offset(end.x - t * 0.6f, end.y - t * 2.2f), size = androidx.compose.ui.geometry.Size(t * 1.2f, t * 2.2f))
        drawLine(Cream, Offset(end.x, end.y - t * 2.2f), Offset(end.x, end.y - t * 3.6f), strokeWidth = 2.dp.toPx())
        val flag = Path().apply {
            moveTo(end.x, end.y - t * 3.6f)
            lineTo(end.x + t * 1.2f, end.y - t * 3.2f)
            lineTo(end.x, end.y - t * 2.8f)
            close()
        }
        drawPath(flag, FoxOrange)

        // Earlier trail days.
        trail.marks.forEach { m ->
            drawCircle(Cream.copy(alpha = 0.7f), radius = 4.dp.toPx(), center = measure.getPosition(length * m.toFloat()))
        }

        // The fox: a small face marker.
        val p = measure.getPosition(length * walk.value)
        val r = 13.dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.18f), radius = r, center = p + Offset(0f, 3.dp.toPx()))
        val ears = Path().apply {
            moveTo(p.x - r * 0.95f, p.y - r * 0.2f); lineTo(p.x - r * 0.75f, p.y - r * 1.45f); lineTo(p.x - r * 0.15f, p.y - r * 0.75f); close()
            moveTo(p.x + r * 0.95f, p.y - r * 0.2f); lineTo(p.x + r * 0.75f, p.y - r * 1.45f); lineTo(p.x + r * 0.15f, p.y - r * 0.75f); close()
        }
        drawPath(ears, FoxOrange)
        drawCircle(FoxOrange, radius = r, center = p)
        drawCircle(Cream, radius = r * 0.55f, center = p + Offset(0f, r * 0.35f))
        drawCircle(Dusk, radius = r * 0.12f, center = p + Offset(-r * 0.38f, -r * 0.1f))
        drawCircle(Dusk, radius = r * 0.12f, center = p + Offset(r * 0.38f, -r * 0.1f))
        drawCircle(Dusk, radius = r * 0.14f, center = p + Offset(0f, r * 0.3f))
    }
}

// ---- The lookout ----

@Composable
fun LookoutScreen(info: LookoutInfo, onRecap: () -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(storyBackgrounds[1])
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("The lookout", color = Cream, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            TrailMap(info.trail, Modifier.fillMaxWidth().height(320.dp).padding(vertical = 12.dp))
            Text(info.line, color = Cream, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            val trail = info.trail
            val detail = when {
                !trail.hasGoal -> "Add a goal weight in Settings and the lookout will mark where it is."
                trail.hideNumber -> "${(trail.progress * 100).toInt()}% of the way to the lookout."
                trail.toGoKg != null && trail.toGoKg > 0.05 -> "About ${Units.formatLb(trail.toGoKg)} lb of trail left to the lookout."
                else -> "We made it to the lookout. What a view!"
            }
            Text(detail, color = Cream.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onRecap,
                colors = ButtonDefaults.buttonColors(containerColor = Cream, contentColor = MossDeep),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("See our week", style = MaterialTheme.typography.titleMedium) }
            TextButton(onClick = onClose, modifier = Modifier.padding(top = 4.dp)) {
                Text("Back home", color = Cream)
            }
        }
    }
}

// ---- The weekly recap story ----

/**
 * A tap-through story of the week, wins only. Tap the right side for the next card, the left side to go
 * back. Cards move on by themselves after a few seconds, except the last one.
 */
@Composable
fun RecapStory(cards: List<RecapCard>, accessories: Set<Accessory>, onClose: () -> Unit) {
    if (cards.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    val last = cards.lastIndex
    val timer = remember { Animatable(0f) }
    LaunchedEffect(index) {
        timer.snapTo(0f)
        timer.animateTo(1f, tween(if (index == 0) 3500 else 5500, easing = LinearEasing))
        if (index < last) index++
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(storyBackgrounds[index % storyBackgrounds.size])
                .pointerInput(cards.size) {
                    detectTapGestures { offset ->
                        if (offset.x < size.width / 3f) {
                            if (index > 0) index--
                        } else if (index < last) {
                            index++
                        }
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    cards.indices.forEach { i ->
                        val fill = when {
                            i < index -> 1f
                            i == index -> timer.value
                            else -> 0f
                        }
                        Box(
                            Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Cream.copy(alpha = 0.3f)),
                        ) {
                            Box(Modifier.fillMaxWidth(fill).height(4.dp).background(Cream))
                        }
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Cream) }
                }
                AnimatedContent(
                    targetState = index,
                    transitionSpec = { (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 12 }) togetherWith fadeOut(tween(200)) },
                    label = "recap",
                    modifier = Modifier.weight(1f),
                ) { i ->
                    RecapCardView(cards[i], i, accessories, isLast = i == last, onClose = onClose)
                }
            }
        }
    }
}

@Composable
private fun RecapCardView(card: RecapCard, index: Int, accessories: Set<Accessory>, isLast: Boolean, onClose: () -> Unit) {
    val pop = remember { Animatable(0.6f) }
    val count = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(250)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        card.count?.let { count.animateTo(it.toFloat(), tween(900, delayMillis = 300, easing = FastOutSlowInEasing)) }
    }
    val big = card.count?.let { n -> card.big.replaceFirst(n.toString(), count.value.toInt().toString()) } ?: card.big
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FoxView(
            mood = if (isLast) Mood.COZY else Mood.JOYFUL,
            accessories = accessories,
            hopKey = index,
            modifier = Modifier.fillMaxWidth().height(190.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(card.title, color = Cream.copy(alpha = 0.9f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            big,
            color = Cream,
            fontSize = if (big.length > 16) 34.sp else 52.sp,
            lineHeight = if (big.length > 16) 40.sp else 58.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp).scale(pop.value),
        )
        Text(card.line, color = Cream.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (isLast) {
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Cream, contentColor = Dusk),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Back to our day", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

// ---- Welcome after onboarding ----

/**
 * A few seconds of hello after the welcome questions: the fox arrives, says hi, mentions the plan, and the
 * home screen fades in underneath. Tap anywhere to skip.
 */
@Composable
fun WelcomeOverlay(info: WelcomeInfo, onDone: () -> Unit) {
    val arrive = remember { Animatable(0f) }
    var stage by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        arrive.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        stage = 1
        delay(1300)
        stage = 2
        delay(1500)
        stage = 3
        delay(2200)
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(storyBackgrounds[0])
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FoxView(
                mood = Mood.JOYFUL,
                accessories = emptySet(),
                hopKey = stage.takeIf { it > 0 },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .scale(0.5f + 0.5f * arrive.value)
                    .alpha(arrive.value.coerceIn(0f, 1f)),
            )
            Spacer(Modifier.height(20.dp))
            AnimatedVisibility(stage >= 1, enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 3 }) {
                Text("Hi, I'm ${info.foxName}!", color = Cream, fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            AnimatedVisibility(stage >= 2, enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 3 }) {
                val plan = info.calorieTarget?.let { "We'll aim for about ${NumberFormat.getIntegerInstance().format(it)} calories a day." }
                    ?: "We'll take it one gentle day at a time."
                Text(plan, color = Cream, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            }
            AnimatedVisibility(stage >= 3, enter = fadeIn(tween(500))) {
                Text("And we'll do this together.", color = Cream, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            }
        }
        Text(
            "Tap anywhere to start",
            color = Cream.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
