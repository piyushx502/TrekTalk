package com.trektalk.app.view.navigation

import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.profile.view.navigation.About
import com.trektalk.profile.view.navigation.Settings
import com.trektalk.profile.view.navigation.Statistics
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.trek.view.navigation.Privacy
import com.trektalk.trek.view.navigation.ProfileCheck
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
    fun `the trek check belongs to the trek, and the maps to the profile`() {
        assertTrue(TrekCheck::class in BottomNavOptions.Trek.screens)
        val inProfile = setOf(
            OfflineMapsHome::class, NewArea::class, About::class, ProfileCheck::class, Privacy::class,
            Statistics::class, Settings::class,
        )
        assertTrue(BottomNavOptions.Profile.screens.containsAll(inProfile))
        assertTrue(SquadChat::class in BottomNavOptions.Squad.screens)
    }

    @Test
    fun `the tabs are in the order of the bar`() {
        assertEquals(listOf("Trek", "Squad", "History", "Profile"), BottomNavOptions.entries.map { it.name })
    }
}
