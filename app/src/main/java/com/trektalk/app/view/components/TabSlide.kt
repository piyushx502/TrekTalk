package com.trektalk.app.view.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import com.trektalk.app.view.navigation.BottomNavOptions
import kotlin.math.abs

/** A finger that slides the page towards [tab], and how far it is on the way there, from 0 to 1. */
internal data class SlideTo(val tab: Int, val part: Float)

/** What the page and the bar tell each other while a finger slides from one tab to the next. */
class TabSlide {
    internal var to by mutableStateOf<SlideTo?>(null)

    /** Set by the bar while a finger holds Talk. */
    internal var isTalkHeld = false

    private var roundAt: Long? = null

    /** Whether a finger just slid round between the last tab and the first. */
    internal val isRound: Boolean get() = roundAt?.let { System.nanoTime() - it < JUST_NOW } == true

    /** A slide [goesRound], a tap never does. */
    internal fun opens(goesRound: Boolean) {
        roundAt = if (goesRound) System.nanoTime() else null
    }
}

private const val JUST_NOW = 1_000_000_000L

/** Half of the page is the whole way. Let go after half of it, the next tab opens. */
private const val WAY_OF_PAGE = 0.5f
private const val FAR_ENOUGH = 0.5f

/** A short swipe opens it too, if it is this fast and at least this long. */
private val QuickSpeed = 400.dp
private val QuickWay = 24.dp

/** So much more sideways than up or down, or it is meant to scroll. */
private const val SIDEWAYS = 1.5f

/**
 * A slide to the side opens the tab beside the [open] one. Behind the last tab comes the first one again. [open] is
 * null on every page that cannot be left like that. A finger that comes down at a place in the window that [isOnMap]
 * moves the map.
 * It only takes a finger that nothing else wants: whatever moves sideways or scrolls inside the page takes it first.
 */
internal fun Modifier.slidingTabs(
    slide: TabSlide, open: () -> BottomNavOptions?, maySlide: () -> Boolean, onOpen: (BottomNavOptions) -> Unit,
    isOnMap: (Offset) -> Boolean = { false },
): Modifier = composed {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tab by rememberUpdatedState(open)
    val may by rememberUpdatedState { !slide.isTalkHeld && maySlide() }
    val opened by rememberUpdatedState(onOpen)
    val onMap by rememberUpdatedState(isOnMap)
    remember(slide, isRtl) {
        var place: LayoutCoordinates? = null
        Modifier.onPlaced { place = it }.pointerInput(slide, isRtl) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val from = tab() ?: return@awaitEachGesture
                if (place?.localToWindow(down.position)?.let(onMap) == true) return@awaitEachGesture
                val speed = VelocityTracker()
                speed.addPointerInputChange(down)
                val (start, last) = sideways(down, speed) { may() } ?: return@awaitEachGesture
                var way = start
                // Towards where reading ends lies the next tab.
                val isOn = (way.x < 0) != isRtl
                val tabs = BottomNavOptions.entries
                val next = tabs[(from.ordinal + if (isOn) 1 else -1).mod(tabs.size)]
                last.consume()
                val forward = if (way.x < 0) -1f else 1f
                val full = size.width * WAY_OF_PAGE
                var isLetGo = false
                try {
                    while (true) {
                        val change = nextOf(down) ?: break
                        if (change.isConsumed || !may() || tab() != from) break
                        speed.addPointerInputChange(change)
                        way += change.positionChange()
                        change.consume()
                        if (!change.pressed) {
                            isLetGo = true
                            break
                        }
                        slide.to = SlideTo(next.ordinal, (way.x * forward / full).coerceIn(0f, 1f))
                    }
                    val gone = way.x * forward
                    val flung = speed.calculateVelocity().x * forward
                    if (isLetGo && isMeant(gone, full, flung)) {
                        slide.opens(goesRound = abs(next.ordinal - from.ordinal) > 1)
                        opened(next)
                    }
                } finally {
                    slide.to = null
                }
            }
        }
    }
}

/** Whether a finger that has [gone] so far on the [full] way, and is let go this fast, wants the next tab. */
private fun Density.isMeant(gone: Float, full: Float, flung: Float): Boolean {
    val isQuick = flung > QuickSpeed.toPx() && gone > QuickWay.toPx()
    // A finger that turned back quickly has changed its mind.
    val isFar = gone >= full * FAR_ENOUGH && flung > -QuickSpeed.toPx()
    return isQuick || isFar
}

/**
 * Waits until it is clear that the finger goes sideways, and takes nothing from anybody until then. Returns how far it
 * has gone, or null if it scrolls, is lifted, or belongs to somebody else.
 */
private suspend fun AwaitPointerEventScope.sideways(
    down: PointerInputChange, speed: VelocityTracker, may: () -> Boolean,
): Pair<Offset, PointerInputChange>? {
    var way = Offset.Zero
    val slop = viewConfiguration.touchSlop
    while (true) {
        val change = nextOf(down)?.takeIf { it.pressed && !it.isConsumed && may() } ?: return null
        speed.addPointerInputChange(change)
        way += change.positionChange()
        if (abs(way.x) > slop) return (way to change).takeIf { abs(way.x) >= abs(way.y) * SIDEWAYS }
        if (abs(way.y) > slop) return null
    }
}

private suspend fun AwaitPointerEventScope.nextOf(down: PointerInputChange): PointerInputChange? =
    awaitPointerEvent().changes.find { it.id == down.id }
