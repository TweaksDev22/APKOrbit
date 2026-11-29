package com.apkorbit.store.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/**
 * Frosted glass, drawn without blur so it looks the same on every Android version: a faint white
 * fill that is brighter at the top (light falling on glass), and a hairline rim that catches the
 * light at the top edge and fades towards the bottom.
 */
object Glass {
    private val p get() = ThemeState.palette
    val Fill get() = Brush.verticalGradient(listOf(p.glassTop, p.glassBottom))
    val FillStrong get() = Brush.verticalGradient(listOf(p.glassTop.boost(), p.glassBottom.boost()))
    val Rim get() = Brush.verticalGradient(listOf(p.rimTop, p.rimBottom))
    /** Opaque stand-in for places that cannot be translucent, e.g. image placeholders. */
    val Solid get() = p.deep
    /** Text field fill, focused and not. */
    val Field get() = p.glassTop
    val FieldFocused get() = p.glassTop.boost()

    private fun Color.boost() = copy(alpha = (alpha * 1.4f).coerceAtMost(1f))
}

fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp), strong: Boolean = false): Modifier =
    this
        .clip(shape)
        .background(if (strong) Glass.FillStrong else Glass.Fill, shape)
        .border(1.dp, Glass.Rim, shape)

/**
 * The deep-space backdrop every screen floats on: navy night with soft colored nebulae, so the
 * glass panels above it have something to tint.
 */
@Composable
fun OrbitBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(OrbitColors.Night)) {
        Canvas(Modifier.fillMaxSize()) {
            fun nebula(center: Offset, radius: Float, color: Color) = drawCircle(
                Brush.radialGradient(listOf(color, Color.Transparent), center, radius),
                radius,
                center,
            )
            val k = if (ThemeState.palette.isLight) 1.4f else 1f
            nebula(Offset(size.width * 0.85f, size.height * 0.08f), size.width * 0.75f, OrbitColors.Blue.copy(alpha = 0.32f * k))
            nebula(Offset(size.width * 0.05f, size.height * 0.42f), size.width * 0.70f, OrbitColors.Violet.copy(alpha = 0.22f * k))
            nebula(Offset(size.width * 0.80f, size.height * 0.88f), size.width * 0.80f, OrbitColors.Teal.copy(alpha = 0.18f * k))
        }
        content()
    }
}

/**
 * APKOrbit's mark: a glass planet inside a tilted orbit, with a glowing satellite.
 * [satelliteAngle] (degrees along the orbit) animates the satellite; null keeps it at rest.
 */
@Composable
fun OrbitMark(modifier: Modifier = Modifier, satelliteAngle: Float? = null) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension * 0.30f
        // Halo
        drawCircle(Brush.radialGradient(listOf(OrbitColors.Teal.copy(alpha = 0.35f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
        val ring = Size(r * 3.3f, r * 1.25f)
        val ringTopLeft = Offset(c.x - ring.width / 2, c.y - ring.height / 2)
        val ringBrush = Brush.horizontalGradient(listOf(OrbitColors.Teal, Color.White.copy(alpha = 0.9f), OrbitColors.Blue))
        val ringStroke = Stroke(width = size.minDimension * 0.035f)
        // Back half of the orbit, behind the planet
        rotate(-20f, c) { drawArc(ringBrush, 180f, 180f, false, ringTopLeft, ring, alpha = 0.45f, style = ringStroke) }
        // Planet: glass sphere with a colored core
        drawCircle(Brush.linearGradient(listOf(OrbitColors.Blue, OrbitColors.Teal), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r, c)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(c.x - r * 0.35f, c.y - r * 0.4f), r * 0.9f), r, c)
        drawCircle(Color.White.copy(alpha = 0.45f), r, c, style = Stroke(width = size.minDimension * 0.012f))
        // Front half of the orbit, and the satellite
        rotate(-20f, c) {
            drawArc(ringBrush, 0f, 180f, false, ringTopLeft, ring, style = ringStroke)
            val sat = if (satelliteAngle == null) {
                Offset(c.x + ring.width / 2 * 0.86f, c.y - ring.height / 2 * 0.52f)
            } else {
                val a = Math.toRadians(satelliteAngle.toDouble())
                Offset(c.x + (ring.width / 2 * kotlin.math.cos(a)).toFloat(), c.y + (ring.height / 2 * kotlin.math.sin(a)).toFloat())
            }
            drawCircle(Brush.radialGradient(listOf(Color.White, OrbitColors.Teal.copy(alpha = 0f)), sat, r * 0.45f), r * 0.45f, sat)
            drawCircle(Color.White, r * 0.13f, sat)
        }
    }
}
