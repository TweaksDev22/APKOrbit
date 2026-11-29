package com.apkorbit.store.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** APKOrbit's own night palette: deep navy sky, electric blue and a teal "cloud" glow. */
object OrbitColors {
    val Night = Color(0xFF060A1A)
    val Deep = Color(0xFF0D1426)
    val Card = Color(0xFF141D35)
    val CardHigh = Color(0xFF1B2644)
    val Stroke = Color(0xFF26335A)
    val Blue = Color(0xFF4C8DFF)
    val Teal = Color(0xFF2EE6C5)
    val Text = Color(0xFFEAF0FF)
    val TextDim = Color(0xFF9AA6C7)
    val Violet = Color(0xFF8B5CF6)
    val Star = Color(0xFFFFC857)
    val Danger = Color(0xFFFF6B81)

    val Sky = Brush.verticalGradient(listOf(Color(0xFF0F1A3A), Night))
    val Accent = Brush.linearGradient(listOf(Blue, Teal))
    /** Soft halo; a gradient instead of Modifier.blur, which does nothing before Android 12. */
    val Glow = Brush.radialGradient(listOf(Teal.copy(alpha = 0.35f), Blue.copy(alpha = 0.18f), Color.Transparent))
}

private val scheme = darkColorScheme(
    primary = OrbitColors.Blue,
    onPrimary = Color.White,
    secondary = OrbitColors.Teal,
    onSecondary = OrbitColors.Night,
    background = OrbitColors.Night,
    onBackground = OrbitColors.Text,
    surface = OrbitColors.Deep,
    onSurface = OrbitColors.Text,
    surfaceVariant = OrbitColors.Card,
    onSurfaceVariant = OrbitColors.TextDim,
    surfaceContainer = OrbitColors.Card,
    surfaceContainerHigh = OrbitColors.CardHigh,
    outline = OrbitColors.Stroke,
    outlineVariant = OrbitColors.Stroke,
    error = OrbitColors.Danger,
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

/** Always dark, always right-to-left: the whole store is Arabic-first. */
@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes) {
            // Gives every Text the light default color, not Material's fallback black.
            CompositionLocalProvider(LocalContentColor provides OrbitColors.Text, content = content)
        }
    }
}
