package com.trektalk.profile

import com.trektalk.profile.view.components.Framing
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureTest {
    @Test
    fun `the square never leaves the photo`() {
        val start = Framing.middleOf(400, 200)
        assertEquals(200f, start.side)
        assertEquals(start, start.moved(0f, 5f, 0.2f))
        assertEquals(100f, start.moved(9f, 0f, 1f).x)
        assertEquals(300f, start.moved(-9f, 0f, 1f).x)
        val near = start.moved(0f, 0f, 2f)
        assertEquals(100f, near.side)
        assertEquals(50f, near.moved(0f, 9f, 1f).y)
        assertEquals("not endlessly", 6f, start.moved(0f, 0f, 100f).zoom)
    }
}
