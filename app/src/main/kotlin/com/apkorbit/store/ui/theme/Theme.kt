package com.apkorbit.store.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Every color a theme can change. Screens read them through [OrbitColors]. */
data class Palette(
    val night: Color,
    val deep: Color,
    val stroke: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val text: Color,
    val textDim: Color,
    val onAccent: Color,
    val bar: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val isLight: Boolean = false,
)

/** The themes the user can pick in Settings. */
enum class ThemeChoice(val palette: Palette) {
    ORBIT(
        Palette(
            night = Color(0xFF060A1A), deep = Color(0xFF0D1426), stroke = Color(0xFF26335A),
            primary = Color(0xFF4C8DFF), secondary = Color(0xFF2EE6C5), tertiary = Color(0xFF8B5CF6),
            text = Color(0xFFEAF0FF), textDim = Color(0xFF9AA6C7), onAccent = Color(0xFF060A1A), bar = Color(0xE0101833),
            glassTop = Color(0x21FFFFFF), glassBottom = Color(0x0DFFFFFF), rimTop = Color(0x61FFFFFF), rimBottom = Color(0x0FFFFFFF),
        ),
    ),
    /** Pure black for OLED screens, silver accents, clear glass. */
    DARK(
        Palette(
            night = Color(0xFF000000), deep = Color(0xFF0D0D10), stroke = Color(0xFF2A2A30),
            primary = Color(0xFFE8E8EE), secondary = Color(0xFF8E95A8), tertiary = Color(0xFF3A3F55),
            text = Color(0xFFF2F2F5), textDim = Color(0xFF8D8F99), onAccent = Color(0xFF000000), bar = Color(0xE6101014),
            glassTop = Color(0x1AFFFFFF), glassBottom = Color(0x08FFFFFF), rimTop = Color(0x4DFFFFFF), rimBottom = Color(0x0DFFFFFF),
        ),
    ),
    AURORA(
        Palette(
            night = Color(0xFF0B0618), deep = Color(0xFF150C28), stroke = Color(0xFF3A2858),
            primary = Color(0xFFA855F7), secondary = Color(0xFFF472B6), tertiary = Color(0xFF22D3EE),
            text = Color(0xFFF5EEFF), textDim = Color(0xFFB4A6CC), onAccent = Color(0xFF0B0618), bar = Color(0xE0180E2C),
            glassTop = Color(0x21FFFFFF), glassBottom = Color(0x0DFFFFFF), rimTop = Color(0x61FFFFFF), rimBottom = Color(0x0FFFFFFF),
        ),
    ),
    OCEAN(
        Palette(
            night = Color(0xFF031317), deep = Color(0xFF082128), stroke = Color(0xFF184450),
            primary = Color(0xFF06B6D4), secondary = Color(0xFF34D399), tertiary = Color(0xFF3B82F6),
            text = Color(0xFFE6FBFF), textDim = Color(0xFF93B8BF), onAccent = Color(0xFF031317), bar = Color(0xE00A2228),
            glassTop = Color(0x21FFFFFF), glassBottom = Color(0x0DFFFFFF), rimTop = Color(0x61FFFFFF), rimBottom = Color(0x0FFFFFFF),
        ),
    ),
    SUNSET(
        Palette(
            night = Color(0xFF14080B), deep = Color(0xFF221015), stroke = Color(0xFF4A2630),
            primary = Color(0xFFFB7185), secondary = Color(0xFFFBBF24), tertiary = Color(0xFFF97316),
            text = Color(0xFFFFF1EC), textDim = Color(0xFFC9A9A4), onAccent = Color(0xFF14080B), bar = Color(0xE0241016),
            glassTop = Color(0x21FFFFFF), glassBottom = Color(0x0DFFFFFF), rimTop = Color(0x61FFFFFF), rimBottom = Color(0x0FFFFFFF),
        ),
    ),
    DAYLIGHT(
        Palette(
            night = Color(0xFFE9EEFB), deep = Color(0xFFF4F6FD), stroke = Color(0xFFCCD5EC),
            primary = Color(0xFF3B6CF6), secondary = Color(0xFF0FB39B), tertiary = Color(0xFFA78BFA),
            text = Color(0xFF0F172A), textDim = Color(0xFF55607A), onAccent = Color(0xFFFFFFFF), bar = Color(0xE6FFFFFF),
            glassTop = Color(0xB3FFFFFF), glassBottom = Color(0x73FFFFFF), rimTop = Color(0xFFFFFFFF), rimBottom = Color(0x4D8FA0C8),
            isLight = true,
        ),
    ),
}

/** The active theme. Reading it inside composition recomposes the app when it changes. */
object ThemeState {
    var choice by mutableStateOf(ThemeChoice.ORBIT)

    /**
     * When set (Material You, Android 12+), its colors win over [choice]; the chosen theme still
     * drives the launcher icon and is the fallback when dynamic color is off. Null = off.
     */
    var dynamic: Palette? by mutableStateOf(null)

    val palette: Palette get() = dynamic ?: choice.palette
}

/**
 * A [Palette] built from the device wallpaper's colors (Material You), in the app's signature dark
 * glass style. Null below Android 12, where the system has no dynamic scheme. The glass overlays
 * are the shared dark-theme values, so the fade and rim match the other dark themes.
 */
fun dynamicPalette(context: android.content.Context): Palette? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return null
    val s = androidx.compose.material3.dynamicDarkColorScheme(context)
    return Palette(
        night = s.background,
        deep = s.surfaceContainer,
        stroke = s.outlineVariant,
        primary = s.primary,
        secondary = s.tertiary,
        tertiary = s.secondary,
        text = s.onBackground,
        textDim = s.onSurfaceVariant,
        onAccent = s.onPrimary,
        bar = s.surface.copy(alpha = 0.88f),
        glassTop = Color(0x21FFFFFF), glassBottom = Color(0x0DFFFFFF),
        rimTop = Color(0x61FFFFFF), rimBottom = Color(0x0FFFFFFF),
        isLight = false,
    )
}

/** Text size and layout density chosen in Settings; reading them recomposes the app. */
object DisplayState {
    var textScale by mutableStateOf(1f)
    var compact by mutableStateOf(false)
    fun apply(text: Float, compact: Boolean) {
        textScale = text
        this.compact = compact
    }
}

/** The current theme's colors. Names are kept from the first, night-only design. */
object OrbitColors {
    val Night get() = ThemeState.palette.night
    val Deep get() = ThemeState.palette.deep
    val Stroke get() = ThemeState.palette.stroke
    val Blue get() = ThemeState.palette.primary
    val Teal get() = ThemeState.palette.secondary
    val Violet get() = ThemeState.palette.tertiary
    val Text get() = ThemeState.palette.text
    val TextDim get() = ThemeState.palette.textDim
    val OnAccent get() = ThemeState.palette.onAccent
    val Bar get() = ThemeState.palette.bar
    val Star = Color(0xFFFFC857)
    val Danger = Color(0xFFFF5C77)

    val Accent get() = Brush.linearGradient(listOf(Blue, Teal))
}

private fun schemeFor(p: Palette) = if (p.isLight) {
    lightColorScheme(
        primary = p.primary, onPrimary = p.onAccent, secondary = p.secondary, onSecondary = p.onAccent,
        background = p.night, onBackground = p.text, surface = p.deep, onSurface = p.text,
        surfaceVariant = p.deep, onSurfaceVariant = p.textDim, surfaceContainer = p.deep, surfaceContainerHigh = p.deep,
        outline = p.stroke, outlineVariant = p.stroke, error = OrbitColors.Danger,
    )
} else {
    darkColorScheme(
        primary = p.primary, onPrimary = p.onAccent, secondary = p.secondary, onSecondary = p.onAccent,
        background = p.night, onBackground = p.text, surface = p.deep, onSurface = p.text,
        surfaceVariant = p.deep, onSurfaceVariant = p.textDim, surfaceContainer = p.deep, surfaceContainerHigh = p.deep,
        outline = p.stroke, outlineVariant = p.stroke, error = OrbitColors.Danger,
    )
}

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

/** Text direction follows the chosen language (right-to-left for Arabic and Urdu). */
@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    val palette = ThemeState.palette
    val base = androidx.compose.ui.platform.LocalDensity.current
    // Compact shrinks everything ~10% (more apps per screen); text size scales only the text.
    val density = androidx.compose.ui.unit.Density(
        density = base.density * (if (DisplayState.compact) 0.9f else 1f),
        fontScale = base.fontScale * DisplayState.textScale,
    )
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density) {
        MaterialTheme(colorScheme = schemeFor(palette), typography = type, shapes = shapes) {
            // Gives every Text the theme's default color, not Material's fallback.
            CompositionLocalProvider(LocalContentColor provides palette.text, content = content)
        }
    }
}
