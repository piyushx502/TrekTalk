package com.trektalk.design.theme

import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.lifecycle.compose.LifecycleResumeEffect

/** So long a sheet rises, sinks or glides, and everything that goes with it. */
const val GLIDE_MILLIS = 460

/** The movement of a sheet: slow and even, and never past the end. */
fun <T> glide(): FiniteAnimationSpec<T> = Flow.glideFor(GLIDE_MILLIS)

/** For an animation whose length is a rule and not decoration. The phone's animation speed then leaves it alone. */
object RealTime : MotionDurationScale {
    override val scaleFactor = 1f
}

/**
 * False if the phone's animations are off. Compose then finishes its own animations at once, so only endless ones and
 * the map need this.
 */
@Composable
fun areAnimationsOn(): Boolean {
    var areOn by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    LifecycleResumeEffect(Unit) {
        areOn = ValueAnimator.areAnimatorsEnabled()
        onPauseOrDispose { }
    }
    return areOn
}
