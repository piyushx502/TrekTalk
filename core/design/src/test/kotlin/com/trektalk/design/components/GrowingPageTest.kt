package com.trektalk.design.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val Whole = Rect(0f, 0f, 400f, 900f)

class GrowingPageTest {
    @Test
    fun `at rest nothing of a page is cut off or faded`() {
        assertNull(pageArea(Offset(50f, 700f), Whole, 56f, 1f))
        assertEquals(1f, contentShown(1f), 0f)
    }

    @Test
    fun `a page grows out of the tapped place, or out of the middle`() {
        assertEquals(Offset(50f, 700f), pageArea(Offset(50f, 700f), Whole, 56f, 0f)?.center)
        assertEquals(Whole.center, pageArea(null, Whole, 56f, 0f)?.center)
        assertEquals(0f, contentShown(0f), 0f)
    }

    @Test
    fun `on the way it only grows`() {
        var last = 0f
        for (step in 0..99) {
            val area = pageArea(Offset(50f, 700f), Whole, 56f, step / 100f)!!
            assertTrue(area.width * area.height >= last)
            last = area.width * area.height
        }
    }
}
