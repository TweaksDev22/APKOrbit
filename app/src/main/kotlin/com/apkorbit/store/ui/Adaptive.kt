package com.apkorbit.store.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Where a foldable's hinge is, in window pixels; only vertical, separating folds matter here. */
@Immutable
data class Hinge(val leftPx: Int, val rightPx: Int)

/**
 * How APKOrbit lays itself out for the window it has (phone, landscape phone, foldable, tablet):
 *  - compact (< 600dp): floating bar at the bottom, one pane;
 *  - medium (600–839dp) and short landscape windows: navigation rail on the side, one pane,
 *    lists in two columns;
 *  - expanded (≥ 840dp) or an unfolded phone with a vertical hinge: rail plus list and app page
 *    side by side (split at the hinge, so nothing sits on the fold).
 */
@Immutable
data class OrbitLayout(
    val widthDp: Int,
    val heightDp: Int,
    val rail: Boolean,
    val twoPane: Boolean,
    /** Share of the width the list takes when [twoPane]. */
    val listFraction: Float,
    /** Space kept free over the hinge, between the panes. */
    val hingeGap: Dp,
    /** Large text (accessibility): compact pieces drop secondary labels. */
    val largeText: Boolean,
) {
    val compact get() = widthDp < 600

    /** Width of the list pane, rail excluded. */
    val listWidthDp: Int
        get() = ((if (twoPane) widthDp * listFraction else widthDp.toFloat()) - (if (rail) RAIL_WIDTH.value else 0f)).toInt()

    /** Columns for a list of items at least [minItemDp] wide, between [min] and [max]. */
    fun columns(minItemDp: Int, min: Int = 1, max: Int = 4) = (listWidthDp / minItemDp).coerceIn(min, max)

    companion object {
        val RAIL_WIDTH = 88.dp
        const val LIST_FRACTION = 0.42f

        fun from(widthDp: Int, heightDp: Int, fontScale: Float, hinge: Hinge?, windowWidthPx: Int, density: Float): OrbitLayout {
            val split = hinge?.takeIf { windowWidthPx > 0 && it.leftPx > 0 && it.rightPx < windowWidthPx }
            val twoPane = split != null || widthDp >= 840
            val shortLandscape = widthDp > heightDp && heightDp < 480
            return OrbitLayout(
                widthDp = widthDp,
                heightDp = heightDp,
                rail = widthDp >= 600 || shortLandscape,
                twoPane = twoPane,
                listFraction = split?.let { it.leftPx.toFloat() / windowWidthPx } ?: LIST_FRACTION,
                hingeGap = split?.let { ((it.rightPx - it.leftPx) / density).dp } ?: 0.dp,
                largeText = fontScale >= 1.3f,
            )
        }
    }
}

val LocalOrbitLayout = staticCompositionLocalOf { OrbitLayout(411, 891, false, false, OrbitLayout.LIST_FRACTION, 0.dp, false) }

/** The layout for the current window; [hinge] comes from MainActivity's fold tracking. */
@Composable
fun rememberOrbitLayout(hinge: Hinge?): OrbitLayout {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    return OrbitLayout.from(config.screenWidthDp, config.screenHeightDp, config.fontScale, hinge, widthPx, density.density)
}
