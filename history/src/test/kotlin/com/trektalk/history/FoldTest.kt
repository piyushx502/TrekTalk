package com.trektalk.history

import com.trektalk.history.view.components.Fold
import com.trektalk.history.view.components.calm
import com.trektalk.history.view.components.monthPlace
import com.trektalk.history.view.components.soft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldTest {
    private fun card(y: Float) = Fold.at(y, full = 112f, topLine = 50f, endLine = 600f)

    @Test
    fun `a card between the lines is whole`() {
        for (y in listOf(50f, 300f, 488f)) {
            val fold = card(y)
            assertFalse(fold.isFolded)
            val parts = fold.run { listOf(left, alpha, detailAlpha, distanceScale, width) }
            assertEquals(List(5) { 1f }, parts)
        }
    }

    @Test
    fun `what is left of a card ends exactly at the line`() {
        for (y in listOf(49f, 10f, -40f)) assertEquals(50f, y + card(y).top, 0.001f)
        for (y in listOf(489f, 550f, 590f)) assertEquals(600f, y + 112 - card(y).bottom, 0.001f)
    }

    @Test
    fun `a card folds steadily, loses its details before its distance, and closes`() {
        val way = (50 downTo -62).map { card(it.toFloat()) }
        way.zipWithNext { a, b ->
            assertTrue(b.height <= a.height && b.detailAlpha <= a.detailAlpha && b.distanceScale <= a.distanceScale)
            assertTrue(b.alpha <= a.alpha && b.width <= a.width)
        }
        val strip = card(-20f)
        assertEquals(0f, strip.detailAlpha)
        assertEquals(1f, strip.contentAlpha)
        assertEquals(0f, way.last().alpha)
        assertFalse(way.last().canBeTouched)
    }

    @Test
    fun `the month stays until the next one takes its place`() {
        assertEquals(1f, monthPlace(0f, next = null, endLine = 600f, dp = 1f).alpha)
        assertEquals(1f, monthPlace(0f, next = 60f, endLine = 600f, dp = 1f).alpha)
        // The list has already pushed it up by 30. It is drawn where it was, a little higher.
        val leaving = monthPlace(-30f, next = 20f, endLine = 600f, dp = 1f)
        assertTrue(leaving.alpha in 0.01f..0.99f)
        assertTrue(leaving.shift in 16f..30f)
        assertEquals(0f, monthPlace(-48f, next = 5f, endLine = 600f, dp = 1f).alpha)
    }

    @Test
    fun `movement begins and ends exactly and never goes past the end`() {
        for (ease in listOf(::soft, ::calm)) {
            val way = (0..100).map { ease(it / 100f) }
            assertEquals(0f, way.first())
            assertEquals(1f, way.last(), 0.0001f)
            way.zipWithNext { a, b -> assertTrue(b >= a - 0.0001f && b <= 1.0001f) }
        }
    }
}
