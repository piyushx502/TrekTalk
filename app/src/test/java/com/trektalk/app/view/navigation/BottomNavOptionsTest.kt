package com.trektalk.app.view.navigation

import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.trek.view.navigation.Privacy
import com.trektalk.trek.view.navigation.TrekCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomNavOptionsTest {
    @Test
    fun `every screen belongs to one tab only`() {
        val screens = BottomNavOptions.entries.flatMap { it.screens }
        assertEquals(screens.size, screens.toSet().size)
    }

    @Test
    fun `every tab is marked while its own first screen is shown`() {
        for (option in BottomNavOptions.entries) assertTrue(option.name, option.home::class in option.screens)
    }

    @Test
    fun `the app opens on the trek screen`() {
        assertEquals(BottomNavOptions.Trek, BottomNavOptions.Start)
    }

    @Test
    fun `the trek check belongs to the trek, and a new area to the maps`() {
        assertTrue(BottomNavOptions.Trek.screens.containsAll(setOf(TrekCheck::class, Privacy::class)))
        assertEquals(setOf(OfflineMapsHome::class, NewArea::class), BottomNavOptions.Maps.screens)
    }

    @Test
    fun `the tabs are in the order of the bar`() {
        assertEquals(listOf("Trek", "Squad", "Maps", "History"), BottomNavOptions.entries.map { it.name })
    }
}
