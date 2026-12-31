package com.trektalk.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

/** The tabs stand at the side in a wide window, and in a low one, where a bar below would take too much height. */
fun needsRail(width: Dp, height: Dp): Boolean = width >= 600.dp || (height < 480.dp && width >= 480.dp)

/** Below each other, a map and its panel would both be too low in a wide window. */
fun isPanelBeside(width: Dp, height: Dp): Boolean = width >= 480.dp && width > height

/** How wide the panel beside a map or a list is. */
fun panelWidth(width: Dp): Dp = (width * 0.4f).coerceIn(280.dp, 400.dp)

/** The panel leaves the map enough height for the SOS button that floats on it. */
internal fun panelMaxHeight(height: Dp): Dp {
    val safeHeight = height.coerceAtLeast(0.dp)
    return minOf(safeHeight * 0.6f, safeHeight - 104.dp).coerceIn(0.dp, safeHeight)
}

/** With larger text, two things no longer fit beside each other. */
@Composable
fun isTextLarge(): Boolean = LocalDensity.current.fontScale >= 1.3f
