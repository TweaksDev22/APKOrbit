package com.apkorbit.store.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import kotlin.math.cos
import kotlin.math.sin

/**
 * The download bar: a glass capsule whose fill is a flowing gradient, with a light sweep running
 * across it and a glowing "satellite" riding the leading edge. [progress] null = still preparing,
 * shown as a comet gliding back and forth.
 */
@Composable
fun OrbitProgressBar(
    progress: Float?,
    title: String,
    detail: String?,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = rememberInfiniteTransition(label = "orbit-progress")
    val flow by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "flow")
    val sweep by motion.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "sweep")
    val comet by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "comet")
    val pulse by motion.animateFloat(0.6f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    val shown by animateFloatAsState(progress ?: 0f, spring(stiffness = 120f), label = "value")

    val blue = OrbitColors.Blue
    val teal = OrbitColors.Teal
    val violet = OrbitColors.Violet

    Column(modifier.glass(RoundedCornerShape(24.dp), strong = true).padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (progress != null) "${(shown * 100).toInt()}%" else title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                val sub = if (progress != null) listOfNotNull(title, detail).joinToString(" · ") else detail
                if (!sub.isNullOrBlank()) {
                    Text(sub, style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim, maxLines = 1)
                }
            }
            if (onCancel != null) {
                Box(
                    Modifier.size(36.dp).glass(CircleShape).clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, null, tint = OrbitColors.TextDim, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().padding(end = 8.dp).height(14.dp)) {
            val h = size.height
            val radius = CornerRadius(h / 2, h / 2)
            // Track: recessed glass groove
            drawRoundRect(Color.Black.copy(alpha = if (OrbitColors.OnAccent == Color.White) 0.08f else 0.28f), cornerRadius = radius)
            drawRoundRect(Color.White.copy(alpha = 0.10f), cornerRadius = radius, style = Stroke(1.dp.toPx()))

            fun flowing(width: Float) = Brush.linearGradient(
                listOf(blue, teal, violet, blue),
                start = Offset(-width + flow * width * 2, 0f),
                end = Offset(flow * width * 2, 0f),
            )

            if (progress == null) {
                val w = size.width * 0.32f
                val x = (size.width - w) * comet
                val left = if (rtl) size.width - x - w else x
                drawRoundRect(flowing(size.width), Offset(left, 0f), Size(w, h), radius)
                return@Canvas
            }

            val filled = (size.width * shown).coerceAtLeast(h)
            val left = if (rtl) size.width - filled else 0f
            drawRoundRect(flowing(size.width), Offset(left, 0f), Size(filled, h), radius)
            // Glass sheen on the fill
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), 0f, h * 0.6f),
                Offset(left, 0f), Size(filled, h * 0.55f), radius,
            )
            // Light sweep, clipped to the filled part
            clipRect(left, 0f, left + filled, h) {
                val x = size.width * sweep
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                        start = Offset(x - h * 3, 0f), end = Offset(x + h * 3, h),
                    ),
                )
            }
            // Satellite on the leading edge
            val edge = Offset(if (rtl) left else left + filled, h / 2)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f * pulse), teal.copy(alpha = 0f)), edge, h * 1.6f), h * 1.6f, edge)
            drawCircle(Color.White, h * 0.32f, edge)
        }
    }
}

/** Compact version for list rows: a gradient orbit ring with a satellite and the percentage. */
@Composable
fun OrbitProgressRing(progress: Float?, size: Dp = 40.dp) {
    val motion = rememberInfiniteTransition(label = "ring")
    val spin by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    val shown by animateFloatAsState(progress ?: 0f, spring(stiffness = 120f), label = "ring-value")
    val blue = OrbitColors.Blue
    val teal = OrbitColors.Teal
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = this.size.minDimension * 0.11f
            val inset = stroke / 2 + 1f
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val brush = Brush.sweepGradient(listOf(blue, teal, blue), center)
            val start = if (progress == null) spin else -90f
            val sweepAngle = if (progress == null) 90f else 360f * shown
            drawArc(brush, start, sweepAngle, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            val angle = Math.toRadians((start + sweepAngle).toDouble())
            val r = arcSize.width / 2
            val dot = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
            drawCircle(Color.White, stroke * 0.7f, dot)
        }
        if (progress != null) {
            Text("${(shown * 100).toInt()}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}
