package dev.autumn852.kit.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.data.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun CareKind.label(): String = when (this) {
    CareKind.MEAL -> "Meal"
    CareKind.SNACK -> "Snack"
    CareKind.WATER -> "Water"
    CareKind.REST -> "Break"
    CareKind.SLEEP -> "Sleep"
    CareKind.MOVE -> "Movement"
}

fun CareKind.icon(): ImageVector = when (this) {
    CareKind.MEAL -> Icons.Rounded.Restaurant
    CareKind.SNACK -> Icons.Rounded.Cookie
    CareKind.WATER -> Icons.Rounded.WaterDrop
    CareKind.REST -> Icons.Rounded.SelfImprovement
    CareKind.SLEEP -> Icons.Rounded.Bedtime
    CareKind.MOVE -> Icons.AutoMirrored.Rounded.DirectionsWalk
}

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFormat)

/** A photo thumbnail decoded off the main thread and cached. */
@Composable
fun Thumbnail(path: String, size: Dp, modifier: Modifier = Modifier) {
    val bitmap by produceState(initialValue = null as android.graphics.Bitmap?, path) {
        value = withContext(Dispatchers.IO) { Photos.thumbnail(path) }
    }
    val shape = RoundedCornerShape(12.dp)
    val b = bitmap
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape),
        )
    } else {
        Box(modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

/** A labelled number with big minus and plus buttons. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onChange((value - 1).coerceIn(range)) }, enabled = value > range.first) {
            androidx.compose.material3.Icon(Icons.Rounded.Remove, contentDescription = "Less $label")
        }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.width(40.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        FilledTonalIconButton(onClick = { onChange((value + 1).coerceIn(range)) }, enabled = value < range.last) {
            androidx.compose.material3.Icon(Icons.Rounded.Add, contentDescription = "More $label")
        }
        Spacer(Modifier.width(4.dp))
    }
}
