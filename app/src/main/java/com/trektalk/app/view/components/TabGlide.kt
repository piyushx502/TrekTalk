package com.trektalk.app.view.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** How many times longer the whole movement takes on the screen than the times in this file. */
internal const val SLOWNESS = 1.5f

private const val STRETCH_MILLIS = 230f
private const val STRETCH_EARLY = 50f
private const val SHRINK_MILLIS = 170f

/** With the stretch at the end and [SLOWNESS], no movement takes more than 1.2 seconds. */
private const val LONGEST_GLIDE = 620f

/** Pressed through the gap, the container gets this much longer, because nothing of it is lost. */
private const val LONGER = 62f

private fun mix(a: Float, b: Float, part: Float) = a + (b - a) * part

/** From 0 to 1 with a gentle start and end. */
internal fun soft(part: Float): Float {
    val t = part.coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Starts and stops gently and is even between, so that the way past Talk has no sudden rush. */
private fun glide(part: Float): Float {
    val t = part.coerceIn(0f, 1f)
    val k = 2 * GENTLE * (1 - GENTLE)
    return when {
        t < GENTLE -> t * t / k
        t > 1 - GENTLE -> 1 - (1 - t) * (1 - t) / k
        else -> (t - GENTLE / 2) / (1 - GENTLE)
    }
}

private const val GENTLE = 0.35f

/** How much a round corner of this [radius] cuts off at a [distance] from the end. */
private fun corner(distance: Float, radius: Float): Float = if (distance >= radius || radius <= 0) {
    0f
} else {
    radius - sqrt(max(0f, radius * radius - (radius - distance) * (radius - distance)))
}

/**
 * The container that marks the open tab, from [left] to [right]. Talk stands in its way. Only the part that is at Talk
 * is pushed down into the gap below it. The rest keeps its shape, and what is through rises again at once.
 */
internal class ContainerShape(val left: Float, val right: Float) {
    private val touchesTalk = right > -HALF_TALK && left < HALF_TALK
    private val press = min(soft((right + HALF_TALK) / 30), soft((HALF_TALK - left) / 30))

    // How much is still before Talk, or already behind it, decides how high that part stands.
    private val topBefore = standing(-HALF_TALK - left)
    private val topBehind = standing(right - HALF_TALK)
    private val roundLeft = roundEnd(left, HALF_TALK - left)
    private val roundRight = roundEnd(right, right + HALF_TALK)

    // Where the round end is higher than the container, both edges meet in the middle.
    fun top(x: Float): Float = min(rawTop(x) + cut(x), middle(x))
    fun bottom(x: Float): Float = max(rawBottom(x) - cut(x), middle(x))

    private fun middle(x: Float) = (rawTop(x) + rawBottom(x)) / 2

    private fun cut(x: Float) = max(corner(x - left, roundLeft), corner(right - x, roundRight))

    private fun standing(room: Float) =
        if (room <= 0) BOTTOM else mix(BOTTOM, TOP, soft(room / 46)) - 4 * press * soft((room - 16) / 26)

    private fun room(x: Float) = if (x < 0) -HALF_TALK - left else right - HALF_TALK

    private fun rawTop(x: Float): Float {
        if (!touchesTalk) return TOP
        val away = abs(x)
        val standing = if (x < 0) topBefore else topBehind
        if (away > HALF_TALK) return standing + corner(away - HALF_TALK, 12 * soft((room(x) - 26) / 24) * press)
        // Along the round corners of Talk.
        val along = ((away - 9) / 27).coerceAtLeast(0f)
        return max(standing, 32 + 30 * sqrt(max(0f, 1 - along * along)))
    }

    private fun rawBottom(x: Float): Float {
        if (!touchesTalk) return BOTTOM
        val beside = abs(x) - HALF_TALK
        if (beside <= 0) return BOTTOM + GAP * press
        return BOTTOM + GAP * press * max(soft((30 - beside) / 30), 1 - soft(room(x) / 46))
    }

    /** An end is as round as a pill outside, and as thin as the gap below Talk. */
    private fun roundEnd(x: Float, passed: Float) = if (abs(x) < HALF_TALK) {
        mix(ROUND, GAP / 2, soft(passed / 30))
    } else {
        minOf((rawBottom(x) - rawTop(x)) / 2, (right - left) / 2, ROUND)
    }

    /** Calls [point] for each point of the outline. */
    inline fun outline(point: (x: Float, y: Float) -> Unit) {
        for (i in 0..STEPS) at(i).let { point(it, top(it)) }
        for (i in STEPS downTo 0) at(i).let { point(it, bottom(it)) }
    }

    /** Closer together at the round ends. */
    fun at(step: Int): Float = mix(left, right, (1 - cos(PI.toFloat() * step / STEPS)) / 2)

    companion object {
        const val TOP = 14f
        const val BOTTOM = 62f
        private const val GAP = 10f
        private const val ROUND = 24f
        const val STEPS = 64
    }
}

/** One picture of the movement. The lists have a value for each tab. */
internal class TabFrame(
    val container: Float,
    /** How far it reaches past its glide size, on each side. */
    val before: Float,
    val after: Float,
    val shape: ContainerShape,
    /** The middle of each icon. */
    val icons: List<Float>,
    /** From 0 to 1: how far each tab shows that it is open, with a solid icon and a name. */
    val open: List<Float>,
    /** From 0 to 1: how much of each icon lies on the container and needs the dark colour. */
    val onContainer: List<Float>,
)

/** A movement to a [tab], from where everything was at the tap. That can be in the middle of another movement. */
internal class TabGlide private constructor(
    private val places: TabPlaces,
    val tab: Int,
    from: TabFrame?,
) {
    private val target = places.container(tab)
    private val icons = from?.icons ?: List(TabPlaces.COUNT) { places.icon(it, tab) }
    private val open = from?.open ?: List(TabPlaces.COUNT) { if (it == tab) 1f else 0f }
    private val start: Float
    private val before: Float
    private val after: Float
    private val glideMillis: Float

    init {
        var start = from?.container ?: target
        var before = from?.before ?: 0f
        var after = from?.after ?: places.stretch
        // What stands out on the side it goes to belongs to the front, so neither end ever goes back.
        val front = if (target > start) after else -before
        if (target != start && longer(start) == 0f && longer(start + front) == 0f) {
            start += front
            before += front
            after -= front
        }
        this.start = start
        this.before = before
        this.after = after
        val way = abs(target - start)
        val passesTalk = way > 0 && (start < 0) != (target < 0)
        glideMillis = if (passesTalk) (200 + way * 1.7f).coerceAtMost(LONGEST_GLIDE) else 180 + way * 0.8f
    }

    val millis: Float = if (from == null) 0f else glideMillis + STRETCH_MILLIS - STRETCH_EARLY

    /** From wherever it is after [now], also in the middle of the way. */
    fun turnTo(tab: Int, now: Float) = TabGlide(places, tab, frame(now))

    /** When the container is this [part] of its way there, so that it can follow a finger. */
    fun timeFor(part: Float): Float {
        var low = 0f
        var high = 1f
        repeat(HALVINGS) {
            val middle = (low + high) / 2
            if (glide(middle) < part) low = middle else high = middle
        }
        return low * glideMillis
    }

    fun frame(now: Float): TabFrame {
        val isOver = now >= millis
        val way = if (isOver) 1f else glide(now / glideMillis)
        val stretched = if (isOver) 1f else soft((now - glideMillis + STRETCH_EARLY) / STRETCH_MILLIS)
        val left = if (isOver) 0f else 1 - soft(now / SHRINK_MILLIS)
        val container = mix(start, target, way)
        val before = before * left
        val after = after * left + places.stretch * stretched
        val half = CONTAINER / 2 + longer(container) / 2
        val shape = ContainerShape(container - half - before, container + half + after)
        val icons = List(TabPlaces.COUNT) {
            if (it == tab) {
                mix(mix(icons[it], target, way), places.icon(it, tab), stretched)
            } else {
                mix(icons[it], places.icon(it, tab), way)
            }
        }
        val open = List(TabPlaces.COUNT) {
            if (it == tab) mix(open[it], 1f, stretched) else open[it] * if (isOver) 0f else 1 - soft(now / 110)
        }
        return TabFrame(
            container, before, after, shape, icons, open,
            onContainer = List(TabPlaces.COUNT) { max(open[it], shape.covers(icons[it])) },
        )
    }

    private fun longer(container: Float) = LONGER * soft(1 - abs(container) / 60)

    /** How much of an icon with its middle at [x] lies on the container. */
    private fun ContainerShape.covers(x: Float): Float {
        val inside = min(x - left, right - x)
        if (inside <= -6) return 0f
        // Where it is pushed down, the container is below the icon.
        val height = (34 - top(x.coerceIn(left, right))) / 12 + if (inside < 8) 1 else 0
        return soft((inside + 6) / 12) * soft(height)
    }

    companion object {
        private const val HALVINGS = 16

        /** No movement: the [tab] is open. */
        fun at(places: TabPlaces, tab: Int) = TabGlide(places, tab, null)
    }
}
