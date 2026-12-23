package com.trektalk.app.view.components

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STEP = 2

class TabGlideTest {
    /** The names as wide as they are drawn, with the gap before them. */
    private val names = listOf(31.9f, 42.8f, 37f, 49.4f)
    private val drawn = TabPlaces(358f, names, 7.3f)
    private val all = listOf(
        "drawn" to drawn,
        "wide" to TabPlaces(BarSpace.MOST_LENGTH, names, 7.3f),
        "narrow" to TabPlaces(344f, names, 4f),
        "without names" to TabPlaces(304f, List(4) { 0f }, 0f),
        "upright" to TabPlaces(312f, List(4) { 21f }, 12f, leastTab = 44f),
    )
    private val tabs = 0 until TabPlaces.COUNT

    private fun ways(check: (what: String, TabPlaces, from: Int, TabGlide) -> Unit) {
        for ((name, places) in all) {
            for ((from, to) in tabs.flatMap { from -> (tabs - from).map { from to it } }) {
                check("$name $from>$to", places, from, TabGlide.at(places, from).turnTo(to, 0f))
            }
        }
    }

    private fun TabGlide.times() = 0..millis.toInt() + 20 step STEP

    @Test
    fun `the places are those of the drawing`() {
        assertEquals(90f, drawn.size(0, 0), 0.1f)
        assertEquals(48f, drawn.size(1, 0), 0.1f)
        assertEquals(69f, drawn.size(3, 0), 0.1f)
        assertEquals(-174f, drawn.start(0, 2), 0.1f)
        assertEquals(36f, drawn.start(2, 0), 0.1f)
    }

    @Test
    fun `every tab is large enough and they never overlap`() {
        for ((name, places, open) in all.flatMap { (name, places) -> tabs.map { Triple(name, places, it) } }) {
            for (tab in tabs) assertTrue("$name $tab", places.size(tab, open) >= 44f - 0.01f)
            for (tab in listOf(0, 2)) {
                assertEquals(places.start(tab, open) + places.size(tab, open), places.start(tab + 1, open), 0.01f)
            }
            assertEquals(-HALF_TALK, places.start(1, open) + places.size(1, open), 0.01f)
        }
    }

    @Test
    fun `it ends exactly at the new tab, in time`() = ways { what, places, from, glide ->
        val end = glide.frame(glide.millis)
        val rest = TabGlide.at(places, glide.tab).frame(0f)
        assertEquals(what, rest.shape.left, end.shape.left, 0.01f)
        assertEquals(what, rest.shape.right, end.shape.right, 0.01f)
        assertEquals(what, rest.icons, end.icons)
        assertEquals(what, List(4) { if (it == glide.tab) 1f else 0f }, end.open)
        val isNeighbour = from / 2 == glide.tab / 2
        val millis = glide.millis * SLOWNESS
        assertTrue("$what takes $millis", millis < if (isNeighbour) 750 else 1_201)
    }

    /** Compares every picture with the one before it. */
    private fun assertSmooth(what: String, glide: TabGlide) {
        var last: List<Float>? = null
        for (now in glide.times() step STEP) {
            val shape = glide.frame(now.toFloat()).shape
            val outline = (-170..170 step 5).flatMap { x ->
                val isInside = x > shape.left + 1 && x < shape.right - 1
                if (isInside) listOf(shape.top(x.toFloat()), shape.bottom(x.toFloat())) else listOf(-1f, -1f)
            }
            val picture = listOf(shape.left, shape.right) + outline
            assertTrue("$what $now", picture.all { it.isFinite() })
            last?.forEachIndexed { i, before ->
                val after = picture[i]
                val isShown = i < 2 || (before >= 0 && after >= 0)
                if (isShown) assertTrue("$what $now: $before to $after", abs(after - before) < 3.5f * STEP)
            }
            last = picture
        }
    }

    @Test
    fun `nothing jumps on the way`() = ways { what, _, _, glide -> assertSmooth(what, glide) }

    @Test
    fun `another tap turns it round from where it is`() = ways { what, _, _, glide ->
        for ((cut, to) in listOf(80f, 200f, 320f, 440f).flatMap { cut -> (tabs - glide.tab).map { cut to it } }) {
            val before = glide.frame(cut)
            val turned = glide.turnTo(to, cut)
            val after = turned.frame(0f)
            assertEquals(what, before.shape.left, after.shape.left, 0.01f)
            assertEquals(what, before.shape.right, after.shape.right, 0.01f)
            for (tab in tabs) assertEquals(what, before.icons[tab], after.icons[tab], 0.01f)
            assertSmooth("$what, after $cut to $to", turned)
        }
    }

    /** The front never comes back. When it goes left, the container stretches to the right again at the end. */
    @Test
    fun `it never moves back`() = ways { what, _, from, glide ->
        val isForward = glide.tab > from
        var last = glide.frame(0f).shape
        for (now in glide.times()) {
            val shape = glide.frame(now.toFloat()).shape
            if (isForward) {
                assertTrue("$what $now", shape.right >= last.right - 0.01f && shape.left >= last.left - 0.01f)
            } else {
                assertTrue("$what $now", shape.left <= last.left + 0.01f)
            }
            last = shape
        }
    }

    @Test
    fun `it is never on Talk and never outside the bar`() = ways { what, _, _, glide ->
        // Beside Talk it is also pressed up a little.
        val highest = ContainerShape.TOP - 4.1f
        for (now in glide.times()) {
            val shape = glide.frame(now.toFloat()).shape
            for (i in 0..ContainerShape.STEPS) {
                val x = shape.at(i)
                val part = shape.top(x)..shape.bottom(x)
                assertTrue("$what $now at $x: $part", part.start >= highest && part.endInclusive <= 72.1f)
                // The straight part of the lower edge of Talk is at 56.
                if (abs(x) < 9) assertTrue("$what $now at $x: ${shape.top(x)}", shape.top(x) >= 56f)
            }
        }
    }

    /** Only the part at Talk gives way. What has not arrived keeps its height. */
    @Test
    fun `it is pushed down part by part`() {
        val glide = TabGlide.at(drawn, 1).turnTo(2, 0f)
        val touching = glide.times().map { glide.frame(it.toFloat()).shape }
            .first { it.right > 0 && it.left < -HALF_TALK - 30 }
        val behind = (touching.left + -HALF_TALK) / 2
        val high = touching.bottom(behind) - touching.top(behind)
        val pressed = touching.bottom(0f) - touching.top(0f)
        assertTrue("$high and $pressed", high > 2 * pressed && pressed <= 10.1f)
    }
}
