package dev.autumn852.kit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val FoxOrange = Color(0xFFE8813F)
val FoxDeep = Color(0xFFC9632A)
val Cream = Color(0xFFFFF4E6)
val Bark = Color(0xFF3B2A24)

private val Light = lightColorScheme(
    primary = Color(0xFFB8561E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC8),
    onPrimaryContainer = Color(0xFF3A1500),
    secondary = Color(0xFF4F7A68),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2EBDD),
    onSecondaryContainer = Color(0xFF0B2018),
    tertiary = Color(0xFF7A5C8F),
    tertiaryContainer = Color(0xFFF1DBFF),
    background = Color(0xFFFBF5EE),
    onBackground = Bark,
    surface = Color(0xFFFBF5EE),
    onSurface = Bark,
    surfaceVariant = Color(0xFFF3E4D6),
    onSurfaceVariant = Color(0xFF5C4A40),
    surfaceContainer = Color(0xFFF6EBE0),
    surfaceContainerHigh = Color(0xFFF1E3D6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB68C),
    onPrimary = Color(0xFF5A2300),
    primaryContainer = Color(0xFF7D3A10),
    onPrimaryContainer = Color(0xFFFFDBC8),
    secondary = Color(0xFFB6CFC2),
    secondaryContainer = Color(0xFF37594A),
    tertiaryContainer = Color(0xFF5A4370),
    background = Color(0xFF1E1916),
    onBackground = Color(0xFFF0E0D6),
    surface = Color(0xFF1E1916),
    onSurface = Color(0xFFF0E0D6),
    surfaceVariant = Color(0xFF4C3F37),
    onSurfaceVariant = Color(0xFFD8C2B5),
    surfaceContainer = Color(0xFF2A231F),
    surfaceContainerHigh = Color(0xFF352D28),
)

private val KitTypography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
    )
}

@Composable
fun KitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = KitTypography,
        content = content,
    )
}
