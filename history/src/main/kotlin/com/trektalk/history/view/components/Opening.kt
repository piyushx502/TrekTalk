package com.trektalk.history.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.trektalk.design.components.soft
import com.trektalk.design.theme.areAnimationsOn
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The opening waits no longer than this for a map that is slow to load. */
private const val MAP_WAIT_MILLIS = 1_500L

/** After a tap, the rest of the route is drawn in this time. */
private const val HURRY_MILLIS = 300

/** The mark goes from the end of the drawn route to the finger in this time. */
private const val LEAD_MILLIS = 300

/** The route and the climb draw themselves once each time a trek is opened. Only a tap skips that, not a slide. */
@Stable
class Opening internal constructor(internal var wasShown: Boolean = false) {
    private val way = Animatable(if (wasShown) 1f else 0f)
    private val lead = Animatable(1f)

    /** How much is drawn already, from 0 to 1. */
    internal val drawn: Float get() = soft(way.value)
    internal var isRunning: Boolean by mutableStateOf(false)
        private set
    internal var isHurried: Boolean by mutableStateOf(false)
        private set

    /** It begins when the page is open and [isReady]. */
    internal suspend fun play(isOpen: () -> Boolean, isReady: () -> Boolean) {
        if (wasShown) {
            way.snapTo(1f)
            return
        }
        snapshotFlow { isOpen() }.first { it }
        withTimeoutOrNull(MAP_WAIT_MILLIS) { snapshotFlow { isHurried || isReady() }.first { it } }
        // Turning the phone shows the whole route at once.
        wasShown = true
        isRunning = true
        try {
            coroutineScope {
                val drawing = launch {
                    delay(APPROACH_MILLIS.toLong())
                    way.animateTo(1f, tween(DRAW_MILLIS, easing = LinearEasing))
                }
                val hurry = launch {
                    snapshotFlow { isHurried }.first { it }
                    drawing.cancelAndJoin()
                    way.animateTo(1f, tween(HURRY_MILLIS, easing = LinearEasing))
                }
                drawing.join()
                if (!isHurried) hurry.cancel()
            }
        } finally {
            isRunning = false
        }
    }

    internal fun skip() {
        if (drawn < 1f) isHurried = true
    }

    /** Where the mark on the map is. It goes along with the drawing until a finger leads it to a [chosen] place. */
    internal fun mark(chosen: Float?): Float? = when {
        chosen == null -> drawn.takeIf { isRunning }
        else -> drawn + (chosen - drawn) * soft(lead.value)
    }

    /** Hands the mark over softly, for as long as the page is there. */
    internal suspend fun lead(hasPlace: () -> Boolean) {
        snapshotFlow { hasPlace() || !isRunning }.collectLatest { isLed ->
            // Without a place, nobody can see where it begins.
            if (isLed) lead.animateTo(1f, tween(LEAD_MILLIS, easing = LinearEasing)) else lead.snapTo(0f)
        }
    }

    internal companion object {
        val Saver = Saver<Opening, Boolean>({ it.wasShown }, { Opening(it) })
    }
}

/** Without animations, everything is there at once. */
@Composable
internal fun rememberOpening(): Opening {
    val hasAnimations = areAnimationsOn()
    return rememberSaveable(saver = Opening.Saver) { Opening(wasShown = !hasAnimations) }
}

/** Calls [onTap] for a short tap, wherever it is. What is tapped still gets it. A slide or a long touch is no tap. */
internal fun Modifier.noticesTaps(onTap: () -> Unit) = pointerInput(onTap) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val finger = event.changes.singleOrNull { it.id == down.id } ?: break
            if ((finger.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            if (finger.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
            if (!finger.pressed) {
                onTap()
                break
            }
        }
    }
}
