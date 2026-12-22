package com.trektalk.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageLayoutTest {
    @Test
    fun `overhead matches the 50 bytes in the plan`() {
        assertEquals(50, MessageLayout.OVERHEAD_BYTES)
    }
}
