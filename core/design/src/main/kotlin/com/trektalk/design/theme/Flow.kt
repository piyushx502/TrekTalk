package com.trektalk.design.theme

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import kotlin.math.abs

/**
 * The one movement of the app, taken from the mark in the tab bar: everything gathers, glides evenly, then opens out.
 * It never goes past its end, and it can turn around at any moment.
 */
object Flow {
    /** What was there gathers and goes. */
    const val GATHER = 255

    /** What is new opens out and appears. */
    const val OPEN = 345

    /** No single way takes longer. */
    const val LONGEST = 780

    /** How much later the side behind follows the side in front, as a part of the whole time. */
    const val LAG = 0.16f

    /** Between two contents in one place, the old one is nearly gone when the new one comes. */
    const val CHANGE = 215

    private const val SLOWNESS = 1.5f
    private const val LEAST = 180f
    private const val PER_DP = 0.8f

    /** The rule of the tab bar: a short [way] takes less time than a long one. */
    fun time(way: Dp): Int = (SLOWNESS * (LEAST + abs(way.value) * PER_DP)).toInt().coerceAtMost(LONGEST)

    /** Gentle at both ends and even between. For everything that goes from one place to another. */
    val Glide = Easing(::glidePart)

    /** For what appears, disappears or changes its colour. */
    val Soft = Easing { part ->
        val t = part.coerceIn(0f, 1f)
        t * t * (3 - 2 * t)
    }

    /** For a place or a size. */
    fun <T> glide(way: Dp, delay: Int = 0): FiniteAnimationSpec<T> = FlowSpec(time(way), delay, Glide)

    fun <T> glideFor(millis: Int, delay: Int = 0): FiniteAnimationSpec<T> = FlowSpec(millis, delay, Glide)

    /** For something that appears. */
    fun <T> open(delay: Int = 0): FiniteAnimationSpec<T> = FlowSpec(OPEN, delay, Soft)

    /** For something that goes. */
    fun <T> gather(delay: Int = 0): FiniteAnimationSpec<T> = FlowSpec(GATHER, delay, Soft)
}

private const val GENTLE = 0.35f

private fun glidePart(part: Float): Float {
    val t = part.coerceIn(0f, 1f)
    val k = 2 * GENTLE * (1 - GENTLE)
    return when {
        t < GENTLE -> t * t / k
        t > 1 - GENTLE -> 1 - (1 - t) * (1 - t) / k
        else -> (t - GENTLE / 2) / (1 - GENTLE)
    }
}

/** How far the side in front has come when the whole is this [part] of its time on its way. */
fun leading(part: Float): Float = glidePart(part / (1 - Flow.LAG))

/** The same for the side that follows. */
fun following(part: Float): Float = glidePart((part - Flow.LAG) / (1 - Flow.LAG))

/**
 * Something that grows from one place to another like a liquid: on each axis the side with the longer way goes ahead
 * and the other follows. [part] is even in time, from 0 to 1.
 */
fun flowing(from: Rect, to: Rect, part: Float): Rect {
    if (part <= 0f) return from
    if (part >= 1f) return to
    val lead = leading(part)
    val late = following(part)
    val isLeftFirst = abs(to.left - from.left) >= abs(to.right - from.right)
    val isTopFirst = abs(to.top - from.top) >= abs(to.bottom - from.bottom)
    fun mix(a: Float, b: Float, isFirst: Boolean) = a + (b - a) * if (isFirst) lead else late
    return Rect(
        mix(from.left, to.left, isLeftFirst), mix(from.top, to.top, isTopFirst),
        mix(from.right, to.right, !isLeftFirst), mix(from.bottom, to.bottom, !isTopFirst),
    )
}

/** Like a tween, but it goes on with the speed that something has already, so a turn halfway has no corner. */
private class FlowSpec<T>(
    private val millis: Int, private val delay: Int, private val easing: Easing,
) : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<T, V>): VectorizedFiniteAnimationSpec<V> =
        FlowVectors(millis, delay, easing)
}

private const val NANOS = 1_000_000L
private const val STEP = 1_000_000L

private class FlowVectors<V : AnimationVector>(
    private val millis: Int, private val delay: Int, private val easing: Easing,
) : VectorizedFiniteAnimationSpec<V> {
    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long =
        (millis + delay) * NANOS

    override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
        val all = (millis + delay).toFloat()
        val now = (playTimeNanos.toFloat() / NANOS).coerceIn(0f, all)
        val way = if (now >= all) 1f else easing.transform(((now - delay) / millis).coerceIn(0f, 1f))
        val left = 1 - now / all
        // The old speed runs out softly.
        val rest = now / MILLIS_IN_SECOND * left * left * left
        return vector(initialValue, targetValue) { from, to, i ->
            val value = from + (to - from) * way + initialVelocity.part(i) * rest
            // Even after a hard swipe it never passes its end.
            if (to >= from) value.coerceAtMost(to) else value.coerceAtLeast(to)
        }
    }

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
        if (playTimeNanos <= 0) return initialVelocity
        val before = getValueFromNanos(playTimeNanos - STEP, initialValue, targetValue, initialVelocity)
        val now = getValueFromNanos(playTimeNanos, initialValue, targetValue, initialVelocity)
        return vector(before, now) { a, b, _ -> (b - a) * MILLIS_IN_SECOND }
    }

    private companion object {
        const val MILLIS_IN_SECOND = 1_000f
    }
}

/** Everything that Material moves by itself then moves like the rest. */
object FlowMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = Flow.glideFor(GLIDE_MILLIS)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = Flow.glideFor(Flow.OPEN)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = Flow.glideFor(Flow.LONGEST)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = Flow.open()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = Flow.gather()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = Flow.open()
}
