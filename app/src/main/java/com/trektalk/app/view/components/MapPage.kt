package com.trektalk.app.view.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.recalculateWindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

/**
 * How far a page with a map goes on past the room of the other pages. [above] is what the clock of the phone takes, and
 * nothing while a red SOS bar covers it. [beside] is what the tabs beside the page take, and [tabs] the part of it that
 * the phone does not keep for itself.
 */
internal data class RoomAround(val above: Dp = 0.dp, val beside: Dp = 0.dp, val tabs: Dp = 0.dp)

internal val LocalRoomAround = compositionLocalOf { RoomAround() }

/**
 * For a page with a map, which goes on behind the clock while no red SOS bar is above it, and behind the tabs beside
 * it. The page has this rule and not the frame, because two pages can be seen at once while one makes way for another.
 */
@Composable
internal fun Modifier.behindClock(): Modifier {
    val around = LocalRoomAround.current
    return reaching(around)
        // The frame has used this room already. From here on it counts again, by where the page really is.
        .recalculateWindowInsets()
        // The phone knows nothing about the tabs. So the page still has to keep their room free at its start.
        .consumeWindowInsets(remember(around.tabs) { StillToKeep(around.tabs) })
}

private fun Modifier.reaching(around: RoomAround) = layout { page, room ->
    val above = around.above.roundToPx()
    val beside = around.beside.roundToPx()
    val placed = page.measure(Constraints.fixed(room.maxWidth + beside, room.maxHeight + above))
    layout(room.maxWidth, room.maxHeight) { placed.placeRelative(-beside, -above) }
}

/**
 * The opposite of room that is used already, so whatever pads for the start of the phone pads for the tabs too.
 * Whatever pads only for another edge does it as well. So a page [behindClock] has to measure the end with the start.
 */
private data class StillToKeep(val start: Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Ltr) -start else 0.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Rtl) -start else 0.dp

    override fun calculateTopPadding() = 0.dp
    override fun calculateBottomPadding() = 0.dp
}

/**
 * The room below a page as [LocalTabRoom]. Its start makes up for [StillToKeep], or what stands above the tabs would
 * keep the room beside it free once more.
 */
internal data class RoomBelow(private val bottom: Dp, private val tabs: Dp) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Ltr) with(density) { -tabs.roundToPx() } else 0

    override fun getRight(density: Density, layoutDirection: LayoutDirection) =
        if (layoutDirection == LayoutDirection.Rtl) with(density) { -tabs.roundToPx() } else 0

    override fun getTop(density: Density) = 0
    override fun getBottom(density: Density) = with(density) { bottom.roundToPx() }
}

/** In a window that has just room for a sheet beside the map, the tabs would lie where SOS is. */
internal fun fitsBehindTabs(width: Dp, height: Dp, tabs: Dp): Boolean =
    isPanelBeside(width, height) == isPanelBeside(width - tabs, height)

/** In a window lower than this, a message stands beside the SOS button if it can be this wide. */
private val LowWindow = 480.dp
private val LeastBeside = 240.dp

/**
 * Keeps a message in the [frame] away from the SOS button at the top of a map. Both places are in the window, in
 * pixels. [sos] is null until the button is there.
 */
@Composable
internal fun edgesAroundSos(sos: IntRect?, frame: IntRect): PaddingValues = with(LocalDensity.current) {
    if (sos == null || frame.isEmpty) return PaddingValues(top = Space.l + TouchSize.sosHeight)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isLow = LocalWindowInfo.current.containerDpSize.height < LowWindow
    val beside = if (isRtl) frame.right - sos.right else sos.left - frame.left
    if (isLow && beside.toDp() >= LeastBeside) {
        PaddingValues(end = (frame.width - beside).coerceAtLeast(0).toDp())
    } else {
        PaddingValues(top = (sos.bottom - frame.top).coerceAtLeast(0).toDp())
    }
}
