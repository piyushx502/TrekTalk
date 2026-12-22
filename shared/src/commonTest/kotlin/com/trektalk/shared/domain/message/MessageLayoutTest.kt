package com.trektalk.shared.domain.message

import kotlin.test.Test
import kotlin.test.assertEquals

class MessageLayoutTest {
    @Test
    fun `overhead matches the 50 bytes in the plan`() {
        assertEquals(50, MessageLayout.OVERHEAD_BYTES)
    }
}
