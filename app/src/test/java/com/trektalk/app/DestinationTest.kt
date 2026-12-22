package com.trektalk.app

import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test
    fun `every screen has its own route`() {
        val routes = Destination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun `the app opens on the trek screen`() {
        assertEquals(Destination.Trek, Destination.Start)
    }
}
