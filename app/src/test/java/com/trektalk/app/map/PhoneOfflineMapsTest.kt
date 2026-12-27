package com.trektalk.app.map

import com.trektalk.design.components.formatMegabytes
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneOfflineMapsTest {
    private val hills = Area(1, "Hills", AreaState.Paused, 40, 7_000_000)
    private val valley = Area(2, "Valley", AreaState.Downloading, 10, 20_000_000)
    private val areas = listOf(hills, valley)

    @Test
    fun `a step of a download that nobody can see leaves the list as it is`() {
        assertSame(areas, areas.with(valley.copy(bytes = 20_300_000)))
    }

    @Test
    fun `every step that can be seen is shown`() {
        val steps = listOf(
            valley.copy(bytes = 21_000_000), valley.copy(percent = 11),
            valley.copy(state = AreaState.Complete, percent = 100), valley.copy(state = AreaState.WaitingForSignal),
        )
        for (step in steps) assertEquals(listOf(hills, step), areas.with(step))
    }

    @Test
    fun `small steps add up until they can be seen`() {
        var shown = areas
        for (bytes in 20_000_000L..21_000_000L step 100_000) shown = shown.with(valley.copy(bytes = bytes))
        assertEquals("21 MB", formatMegabytes(shown.last().bytes))
    }

    @Test
    fun `a new area comes to its place`() {
        assertEquals(areas, listOf(valley).with(hills))
        assertEquals(listOf(hills), emptyList<Area>().with(hills))
    }
}
