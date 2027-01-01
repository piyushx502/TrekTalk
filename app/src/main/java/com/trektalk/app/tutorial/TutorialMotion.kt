package com.trektalk.app.tutorial

import android.graphics.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import com.trektalk.design.components.SosTouch
import kotlin.math.*

internal const val TUTORIAL_PAGE_COUNT = 5
internal const val TUTORIAL_LAST_PAGE = 4
internal const val TUTORIAL_SOS_PAGE = 3

/** With animations off, each page stands still at this part of its run. */
private const val STILL_SHOWN = 0.22f
private const val RUN_MILLIS = 7_600
private const val ENDING_MILLIS = 1_100

/** Which of the three steps the phone shows at this part of its run. */
internal fun currentStep(shown: Float): Int = listOf(0.365f, 0.715f).count { shown >= it }

/** Where the user is on the climb, and how far the phone there is with its three steps. */
internal class TutorialState(page: Int = 0, shown: Float = 0f) {
    var hasMovement by mutableStateOf(true)
    var page by mutableIntStateOf(page)
        private set

    /** Between two pages while the picture moves. */
    var place by mutableFloatStateOf(page.toFloat())
    var shownPage by mutableIntStateOf(page)
    var shown by mutableFloatStateOf(shown)
    var isDragging by mutableStateOf(false)

    /** Goes up each time the picture has to move or the phone has to start again. */
    var run by mutableIntStateOf(0)
        private set

    /** How far the last phone has grown into the real app, or null before that. */
    var ending by mutableStateOf<Float?>(null)
    val isEnding by derivedStateOf { ending != null }
    val isLast: Boolean get() = place > TUTORIAL_LAST_PAGE - 0.5f

    /** While a finger holds SOS, nothing else may happen. */
    val mayAct: Boolean get() = !SosTouch.isHeld && !isEnding

    fun open(next: Int) {
        if (!mayAct) return
        page = next.coerceIn(0, TUTORIAL_LAST_PAGE)
        run++
    }

    fun replay() {
        if (!mayAct || !hasMovement || place != page.toFloat()) return
        shown = 0f
        run++
    }

    companion object {
        val Saver = listSaver<TutorialState, Any>(
            save = { listOf(it.page, if (it.shownPage == it.page) it.shown else 0f) },
            restore = { (page, shown) -> TutorialState(page as Int, shown as Float) },
        )
    }
}

/** Moves the picture to the chosen page and then lets the phone there show its steps. */
@Composable
internal fun TutorialPlay(state: TutorialState, onDone: () -> Unit) {
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.hasMovement, state.run, state.isDragging) {
        val to = state.page.toFloat()
        if (!state.hasMovement) {
            state.place = to
            state.shownPage = state.page
            state.shown = STILL_SHOWN
            return@LaunchedEffect
        }
        if (state.isDragging || state.isEnding) return@LaunchedEffect
        if (state.place != to) {
            val millis = 500 + (900 * abs(to - state.place).coerceAtMost(1f)).roundToInt()
            animate(state.place, to, animationSpec = tween(millis, easing = EaseInOutQuad)) { place, _ ->
                state.place = place
            }
        }
        if (state.shownPage != state.page) {
            state.shownPage = state.page
            state.shown = 0f
        }
        val rest = (RUN_MILLIS * (1f - state.shown)).roundToInt()
        animate(state.shown, 1f, animationSpec = tween(rest, easing = LinearEasing)) { shown, _ -> state.shown = shown }
    }
    LaunchedEffect(state.isEnding) {
        if (!state.isEnding) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(ENDING_MILLIS, easing = LinearEasing)) { part, _ -> state.ending = part }
        done()
    }
}

/** The hole through which the app appears: it grows from the four corners in [from] to the whole screen. */
internal fun endingHole(part: Float, width: Float, height: Float, from: FloatArray): Path {
    val grown = soft(part)
    val screen = floatArrayOf(0f, 0f, width, 0f, width, height, 0f, height)
    val corners = FloatArray(8) { from[it] + (screen[it] - from[it]) * grown }
    val glass = floatArrayOf(0f, 0f, GLASS_WIDTH, 0f, GLASS_WIDTH, GLASS_HEIGHT, 0f, GLASS_HEIGHT)
    val radius = GLASS_RADIUS * (1f - grown)
    return Path().apply {
        addRoundRect(0f, 0f, GLASS_WIDTH, GLASS_HEIGHT, radius, radius, Path.Direction.CW)
        transform(Matrix().apply { setPolyToPoly(glass, 0, corners, 0, 4) })
    }
}
