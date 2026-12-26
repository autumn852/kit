package dev.autumn852.kit.ui.fox

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.Mood

private val Orange = Color(0xFFE8813F)
private val OrangeDeep = Color(0xFFCF6A2E)
private val Cream = Color(0xFFFFF4E6)
private val Dark = Color(0xFF3B2A24)
private val EarInner = Color(0xFF6B4436)
private val Blush = Color(0x66FF8FA3)

/**
 * The fox, drawn with plain vector shapes on one Canvas: no images, so it's crisp on any screen and
 * cheap on low-end phones. Only three values animate (breathing, tail, blink), plus a hop when she
 * logs care. Drawing happens in a 200 x 200 box that is scaled to fit.
 */
@Composable
fun FoxView(
    mood: Mood,
    accessories: Set<Accessory>,
    modifier: Modifier = Modifier,
    hopKey: Any? = null,
) {
    val transition = rememberInfiniteTransition(label = "fox")
    val breathe = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val tailMs = when (mood) {
        Mood.JOYFUL -> 420
        Mood.CONTENT, Mood.RESTLESS -> 1300
        else -> 2600
    }
    val tail = transition.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(tailMs), RepeatMode.Reverse),
        label = "tail",
    )
    val blink = transition.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4200
                1f at 3900
                0.1f at 4000
                1f at 4100
            },
        ),
        label = "blink",
    )
    val hop = remember { Animatable(0f) }
    LaunchedEffect(hopKey) {
        if (hopKey != null) {
            hop.animateTo(-16f, tween(140))
            hop.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier) {
        val s = size.minDimension / 200f
        translate(left = (size.width - 200f * s) / 2f, top = (size.height - 200f * s) / 2f) {
            scale(s, pivot = Offset.Zero) {
                drawFox(mood, accessories, breathe.value, tail.value, blink.value, hop.value, textMeasurer)
            }
        }
    }
}

private fun DrawScope.drawFox(
    mood: Mood,
    accessories: Set<Accessory>,
    breathe: Float,
    tail: Float,
    blink: Float,
    hop: Float,
    textMeasurer: TextMeasurer,
) {
    val cozy = mood == Mood.COZY
    val sleepy = mood == Mood.SLEEPY || cozy

    // Shadow stays on the ground while the fox hops.
    drawOval(Color(0x14000000), topLeft = Offset(40f, 175f), size = Size(120f, 14f))

    drawProps(mood, breathe, textMeasurer)

    translate(top = hop + if (cozy) 8f else 0f) {
        scale(1f, 1f + 0.018f * breathe, pivot = Offset(100f, 180f)) {
            if (Accessory.STAR_CLOAK in accessories) drawCloak()

            // Tail, wagging around its base.
            val amplitude = if (sleepy) 3f else if (mood == Mood.JOYFUL) 14f else 9f
            rotate(degrees = tail * amplitude, pivot = Offset(128f, 160f)) { drawTail() }

            // Body and belly.
            drawOval(Orange, topLeft = Offset(60f, 108f), size = Size(80f, 72f))
            drawOval(Cream, topLeft = Offset(78f, 126f), size = Size(44f, 50f))
            drawRoundRect(Dark, topLeft = Offset(80f, 170f), size = Size(15f, 10f), cornerRadius = CornerRadius(5f))
            drawRoundRect(Dark, topLeft = Offset(105f, 170f), size = Size(15f, 10f), cornerRadius = CornerRadius(5f))

            if (Accessory.BACKPACK in accessories) drawBackpack()

            drawHead(mood, sleepy, blink, accessories)

            if (Accessory.SCARF in accessories) drawScarf()
            if (Accessory.GOLDEN_BELL in accessories) drawBell()
        }
        if (cozy) drawBlanket()
    }
}

private fun DrawScope.drawTail() {
    val tail = Path().apply {
        moveTo(124f, 166f)
        cubicTo(152f, 160f, 182f, 132f, 178f, 98f)
        cubicTo(176f, 80f, 160f, 74f, 154f, 88f)
        cubicTo(160f, 112f, 146f, 140f, 120f, 152f)
        close()
    }
    drawPath(tail, Orange)
    val tip = Path().apply {
        moveTo(154f, 88f)
        cubicTo(158f, 72f, 180f, 76f, 178f, 98f)
        cubicTo(172f, 94f, 162f, 92f, 154f, 88f)
        close()
    }
    drawPath(tip, Cream)
}

private fun DrawScope.drawHead(mood: Mood, sleepy: Boolean, blink: Float, accessories: Set<Accessory>) {
    // Ears droop outward a little when sleepy.
    val droop = if (sleepy) 18f else if (mood == Mood.RESTLESS) -4f else 0f
    rotate(-droop, pivot = Offset(82f, 70f)) {
        drawPath(Path().apply { moveTo(64f, 82f); lineTo(72f, 38f); lineTo(96f, 64f); close() }, OrangeDeep)
        drawPath(Path().apply { moveTo(71f, 72f); lineTo(75f, 50f); lineTo(88f, 64f); close() }, EarInner)
    }
    rotate(droop, pivot = Offset(118f, 70f)) {
        drawPath(Path().apply { moveTo(136f, 82f); lineTo(128f, 38f); lineTo(104f, 64f); close() }, OrangeDeep)
        drawPath(Path().apply { moveTo(129f, 72f); lineTo(125f, 50f); lineTo(112f, 64f); close() }, EarInner)
    }

    val head = Path().apply {
        moveTo(100f, 56f)
        cubicTo(125f, 56f, 142f, 70f, 142f, 88f)
        cubicTo(142f, 103f, 125f, 117f, 100f, 123f)
        cubicTo(75f, 117f, 58f, 103f, 58f, 88f)
        cubicTo(58f, 70f, 75f, 56f, 100f, 56f)
        close()
    }
    drawPath(head, Orange)
    drawPath(Path().apply { moveTo(59f, 92f); cubicTo(70f, 96f, 85f, 103f, 100f, 123f); cubicTo(80f, 118f, 63f, 106f, 59f, 92f); close() }, Cream)
    drawPath(Path().apply { moveTo(141f, 92f); cubicTo(130f, 96f, 115f, 103f, 100f, 123f); cubicTo(120f, 118f, 137f, 106f, 141f, 92f); close() }, Cream)
    drawPath(Path().apply { moveTo(100f, 92f); cubicTo(109f, 92f, 115f, 100f, 115f, 108f); cubicTo(115f, 116f, 106f, 121f, 100f, 123f); cubicTo(94f, 121f, 85f, 116f, 85f, 108f); cubicTo(85f, 100f, 91f, 92f, 100f, 92f); close() }, Cream)

    if (mood == Mood.JOYFUL || mood == Mood.CONTENT || mood == Mood.COZY) {
        drawOval(Blush, topLeft = Offset(70f, 97f), size = Size(12f, 7f))
        drawOval(Blush, topLeft = Offset(118f, 97f), size = Size(12f, 7f))
    }

    drawEyes(mood, sleepy, blink)

    // Nose and a small "w" mouth.
    drawPath(Path().apply { moveTo(95f, 104f); cubicTo(95f, 101f, 105f, 101f, 105f, 104f); cubicTo(105f, 107f, 101f, 109.5f, 100f, 109.5f); cubicTo(99f, 109.5f, 95f, 107f, 95f, 104f); close() }, Dark)
    val mouth = Path().apply { moveTo(94f, 112.5f); quadraticTo(97f, 115.5f, 100f, 112.5f); quadraticTo(103f, 115.5f, 106f, 112.5f) }
    drawPath(mouth, Dark, style = Stroke(width = 1.8f, cap = StrokeCap.Round))

    if (Accessory.FLOWER_CROWN in accessories) drawFlowerCrown()
}

private fun DrawScope.drawEyes(mood: Mood, sleepy: Boolean, blink: Float) {
    val stroke = Stroke(width = 3f, cap = StrokeCap.Round)
    when {
        sleepy -> listOf(84f, 116f).forEach { x ->
            drawPath(Path().apply { moveTo(x - 6f, 87f); quadraticTo(x, 93f, x + 6f, 87f) }, Dark, style = stroke)
        }
        mood == Mood.JOYFUL -> listOf(84f, 116f).forEach { x ->
            drawPath(Path().apply { moveTo(x - 6f, 90f); quadraticTo(x, 81f, x + 6f, 90f) }, Dark, style = stroke)
        }
        else -> {
            // Peckish and thirsty glance down toward the dish on the left.
            val look = if (mood == Mood.PECKISH || mood == Mood.THIRSTY || mood == Mood.RESTLESS) Offset(-2.5f, 2f) else Offset.Zero
            listOf(84f, 116f).forEach { x ->
                val c = Offset(x, 88f) + look
                val h = 11f * blink
                drawOval(Dark, topLeft = Offset(c.x - 4.5f, c.y - h / 2f), size = Size(9f, h))
                if (blink > 0.5f) drawCircle(Color.White, radius = 1.8f, center = c + Offset(1.8f, -2.4f))
            }
        }
    }
}

private fun DrawScope.drawProps(mood: Mood, breathe: Float, textMeasurer: TextMeasurer) {
    when (mood) {
        Mood.PECKISH -> drawBowl(Color(0xFF9C6B4E), null)
        Mood.THIRSTY -> drawBowl(Color(0xFF5F8FA8), Color(0xFFBFE3F2))
        Mood.RESTLESS -> {
            drawCircle(Color(0xFF4F9C8A), radius = 10f, center = Offset(38f, 170f))
            drawArc(Color(0xFFF5E6C8), startAngle = 200f, sweepAngle = 140f, useCenter = false, topLeft = Offset(28f, 160f), size = Size(20f, 20f), style = Stroke(3f))
        }
        Mood.JOYFUL -> listOf(Offset(40f, 70f), Offset(162f, 56f), Offset(150f, 22f), Offset(52f, 30f)).forEachIndexed { i, p ->
            val r = 4f + 3f * if (i % 2 == 0) breathe else 1f - breathe
            drawSparkle(p, r)
        }
        Mood.SLEEPY, Mood.COZY -> {
            val style = TextStyle(color = Color(0xFF8C7A70), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            drawText(textMeasurer, "z", topLeft = Offset(140f + breathe * 4f, 46f - breathe * 8f), style = style)
            drawText(textMeasurer, "Z", topLeft = Offset(152f + breathe * 6f, 24f - breathe * 10f), style = style.copy(fontSize = 20.sp))
        }
        Mood.CONTENT -> Unit
    }
}

private fun DrawScope.drawBowl(color: Color, water: Color?) {
    val bowl = Path().apply { moveTo(16f, 164f); lineTo(60f, 164f); cubicTo(58f, 181f, 18f, 181f, 16f, 164f); close() }
    drawPath(bowl, color)
    drawOval(water ?: color.copy(alpha = 0.6f), topLeft = Offset(18f, 160f), size = Size(40f, 8f))
}

private fun DrawScope.drawSparkle(center: Offset, r: Float) {
    val p = Path().apply {
        moveTo(center.x, center.y - r * 2f)
        quadraticTo(center.x, center.y, center.x + r * 2f, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r * 2f)
        quadraticTo(center.x, center.y, center.x - r * 2f, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r * 2f)
        close()
    }
    drawPath(p, Color(0xFFFFC94D))
}

private fun DrawScope.drawBlanket() {
    val blanket = Path().apply {
        moveTo(48f, 150f)
        cubicTo(78f, 138f, 122f, 138f, 152f, 150f)
        lineTo(158f, 184f)
        lineTo(42f, 184f)
        close()
    }
    drawPath(blanket, Color(0xFF7FA79A))
    listOf(156f, 166f, 176f).forEach { y ->
        drawLine(Color(0xFFDCEBE4), Offset(50f, y), Offset(152f, y), strokeWidth = 3f)
    }
}

private fun DrawScope.drawScarf() {
    drawPath(Path().apply { moveTo(72f, 114f); cubicTo(90f, 126f, 110f, 126f, 128f, 114f); lineTo(129f, 123f); cubicTo(110f, 135f, 90f, 135f, 71f, 123f); close() }, Color(0xFFD23C3C))
    drawPath(Path().apply { moveTo(110f, 126f); lineTo(121f, 150f); lineTo(111f, 151f); lineTo(104f, 128f); close() }, Color(0xFFB52F2F))
}

private fun DrawScope.drawBell() {
    drawCircle(Color(0xFFE8B931), radius = 6.5f, center = Offset(100f, 131f))
    drawLine(Dark, Offset(97f, 133f), Offset(103f, 133f), strokeWidth = 1.5f)
}

private fun DrawScope.drawFlowerCrown() {
    val petals = listOf(Color(0xFFFF9EB5), Color(0xFFFFE07A), Color.White, Color(0xFFFFE07A), Color(0xFFFF9EB5))
    listOf(Offset(76f, 66f), Offset(87f, 60f), Offset(100f, 57f), Offset(113f, 60f), Offset(124f, 66f)).forEachIndexed { i, c ->
        drawCircle(petals[i], radius = 5f, center = c)
        drawCircle(Color(0xFFE8813F), radius = 1.8f, center = c)
    }
}

private fun DrawScope.drawBackpack() {
    drawRoundRect(Color(0xFF7C8A4E), topLeft = Offset(126f, 122f), size = Size(22f, 30f), cornerRadius = CornerRadius(6f))
    drawRoundRect(Color(0xFF66733F), topLeft = Offset(126f, 122f), size = Size(22f, 11f), cornerRadius = CornerRadius(6f))
}

private fun DrawScope.drawCloak() {
    val cloak = Path().apply { moveTo(78f, 112f); lineTo(52f, 178f); lineTo(148f, 178f); lineTo(122f, 112f); close() }
    drawPath(cloak, Color(0xFF5B4B8A))
    listOf(Offset(64f, 166f), Offset(136f, 160f), Offset(70f, 140f)).forEach { drawSparkle(it, 2.5f) }
}
