package com.trektalk.design.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

/** The tabs stand at the side in a wide window, and in a low one, where a bar below would take too much height. */
fun needsRail(width: Dp, height: Dp): Boolean = width >= 600.dp || (height < 480.dp && width >= 480.dp)

/** Below each other, a map and its panel would both be too low in a wide window. */
fun isPanelBeside(width: Dp, height: Dp): Boolean = width >= 480.dp && width > height

/** How wide the panel beside a map or a list is. */
fun panelWidth(width: Dp): Dp = (width * 0.4f).coerceIn(280.dp, 400.dp)

/** Too low for the largest figures: a small phone, or a phone on its side. */
internal fun isLow(width: Dp, height: Dp): Boolean = height < if (width > height) 400.dp else 600.dp

/** The panel leaves the map enough height for the SOS button that floats on it. */
internal fun panelMaxHeight(height: Dp): Dp {
    val safeHeight = height.coerceAtLeast(0.dp)
    return minOf(safeHeight * 0.6f, safeHeight - 104.dp).coerceIn(0.dp, safeHeight)
}
