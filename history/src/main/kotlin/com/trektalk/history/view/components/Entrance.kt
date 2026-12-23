package com.trektalk.history.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

private const val ENTRANCE_MILLIS = 400
private const val STEP_MILLIS = 30

/** More rows than this are not on a screen. The rest come with the last of them. */
private const val STEPS = 6

/** Rows that come one after the other, all from one clock. */
internal class Entrance(private val clock: Animatable<Float, *>) {
    /** How far the row at this [place] of the list has come, from 0 to 1. */
    fun part(place: Int): Float {
        val begin = place.coerceAtMost(STEPS) * STEP_MILLIS
        val length = ENTRANCE_MILLIS - STEPS * STEP_MILLIS
        return LinearOutSlowInEasing.transform(((clock.value * ENTRANCE_MILLIS - begin) / length).coerceIn(0f, 1f))
    }
}

/** It runs only the first time. Coming back from a trek or turning the phone shows every row at once. */
@Composable
internal fun rememberEntrance(): Entrance {
    var hasRun by rememberSaveable { mutableStateOf(false) }
    val clock = remember { Animatable(if (hasRun) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Already now, because somebody may open a trek before the last row has come.
        hasRun = true
        clock.animateTo(1f, tween(ENTRANCE_MILLIS, easing = LinearEasing))
    }
    return remember(clock) { Entrance(clock) }
}
