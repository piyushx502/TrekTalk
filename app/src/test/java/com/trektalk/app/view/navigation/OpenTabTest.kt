package com.trektalk.app.view.navigation

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import kotlin.reflect.KClass
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OpenTabTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var navController: NavHostController

    @Before
    fun show() = rule.setContent {
        navController = rememberNavController()
        NavHost(navController, startDestination = TrekHome) {
            composable<TrekHome> { }
            composable<TrekCheck> { }
            composable<HistoryHome> { }
            composable<TrekDetails> { }
            composable<ProfileHome> { }
            composable<OfflineMapsHome> { }
        }
    }

    private fun go(action: NavHostController.() -> Unit) = rule.runOnIdle { navController.action() }

    private fun assertOpen(screen: KClass<*>) = rule.runOnIdle {
        val open = navController.currentDestination
        assertTrue("$open is open", open?.hasRoute(screen) == true)
    }

    @Test
    fun `the tab of Profile leads out of the offline maps`() {
        go { open(BottomNavOptions.Profile) }
        go { navigate(OfflineMapsHome) }
        go { open(BottomNavOptions.Profile) }
        assertOpen(ProfileHome::class)
        go { popBackStack() }
        assertOpen(TrekHome::class)
    }

    @Test
    fun `Profile opens on its first screen also from another tab`() {
        go { open(BottomNavOptions.Profile) }
        go { navigate(OfflineMapsHome) }
        go { open(BottomNavOptions.History) }
        go { open(BottomNavOptions.Profile) }
        assertOpen(ProfileHome::class)
    }

    @Test
    fun `the list of History opens, also if a trek was left open there`() {
        go { open(BottomNavOptions.History) }
        go { navigate(TrekDetails(1)) }
        go { open(BottomNavOptions.Profile) }
        go { openHistory() }
        assertOpen(HistoryHome::class)
    }

    @Test
    fun `the other tabs come back as they were left`() {
        go { navigate(TrekCheck) }
        go { open(BottomNavOptions.Profile) }
        go { open(BottomNavOptions.Trek) }
        assertOpen(TrekCheck::class)
    }
}
