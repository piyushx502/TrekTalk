package com.trektalk.app.view.navigation

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.trektalk.design.components.SosTouch
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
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
    private lateinit var scope: CoroutineScope
    private lateinit var back: OnBackPressedDispatcher

    @Before
    fun show() = rule.setContent {
        navController = rememberNavController()
        scope = rememberCoroutineScope()
        back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
        NavHost(navController, startDestination = TrekHome) {
            composable<TrekHome> { }
            composable<TrekCheck> { }
            composable<HistoryHome> { }
            composable<TrekDetails> { }
            composable<ProfileHome> { }
            composable<OfflineMapsHome> { }
            composable<SquadHome> { }
            composable<SquadChat> { }
        }
        NoWayBackDuringSos()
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
    fun `the trek that was just saved opens, also if another one was left open in History`() {
        go { open(BottomNavOptions.History) }
        go { navigate(TrekDetails(1)) }
        go { open(BottomNavOptions.Trek) }
        go { openTrek(2) }
        assertOpen(TrekDetails::class)
        rule.runOnIdle { assertEquals(2L, navController.currentBackStackEntry?.toRoute<TrekDetails>()?.trekId) }
        go { popBackStack() }
        assertOpen(HistoryHome::class)
        go { popBackStack() }
        assertOpen(TrekHome::class)
    }

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    @Test
    fun `no tab opens while a finger holds SOS`() {
        SosTouch.began()
        for (tab in BottomNavOptions.entries) go { openByHand(tab) }
        assertOpen(TrekHome::class)
        SosTouch.ended()
        go { openByHand(BottomNavOptions.History) }
        assertOpen(HistoryHome::class)
    }

    @Test
    fun `the way back waits for the finger on SOS`() {
        go { navigate(TrekCheck) }
        SosTouch.began()
        rule.waitForIdle()
        rule.runOnUiThread { back.onBackPressed() }
        assertOpen(TrekCheck::class)
        SosTouch.ended()
        rule.waitForIdle()
        rule.runOnUiThread { back.onBackPressed() }
        assertOpen(TrekHome::class)
    }

    @Test
    fun `a tapped chat waits if a finger comes on SOS while it is looked for`() {
        val squad = Invite.create().let { SquadSummary(it.roomId, it) }
        val squads = MutableStateFlow(SquadState())
        rule.runOnUiThread { scope.launch { navController.openChat(squads, SquadChat(squad.roomId)) } }
        rule.waitForIdle()
        SosTouch.began()
        squads.value = SquadState(isKnown = true, squads = listOf(squad))
        rule.waitForIdle()
        assertOpen(TrekHome::class)
        SosTouch.ended()
        rule.waitForIdle()
        assertOpen(SquadChat::class)
    }

    @Test
    fun `the other tabs come back as they were left`() {
        go { navigate(TrekCheck) }
        go { open(BottomNavOptions.Profile) }
        go { open(BottomNavOptions.Trek) }
        assertOpen(TrekCheck::class)
    }
}
