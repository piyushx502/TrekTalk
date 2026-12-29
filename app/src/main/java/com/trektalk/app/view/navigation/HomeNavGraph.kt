package com.trektalk.app.view.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.round
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.trektalk.app.BuildConfig
import com.trektalk.app.view.components.behindClock
import com.trektalk.design.components.LocalGrownPages
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.SosTouch
import com.trektalk.history.view.navigation.ProfileTrek
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.history.view.navigation.historyScreens
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.maps.view.navigation.offlineMapScreens
import com.trektalk.profile.view.navigation.About
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.profile.view.navigation.Settings
import com.trektalk.profile.view.navigation.Statistics
import com.trektalk.profile.view.navigation.profileScreens
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.SosButton
import com.trektalk.squad.view.components.ChatCard
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.squad.view.navigation.squadScreens
import com.trektalk.trek.view.components.rememberChecks
import com.trektalk.trek.view.navigation.Privacy
import com.trektalk.trek.view.navigation.ProfileCheck
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import com.trektalk.trek.view.navigation.trekScreens
import com.trektalk.trek.view.screens.TrekRoute

/** The screens of every tab, and the ways between them. [onMapSos] is told where SOS is in the window on the map. */
@Composable
fun HomeNavGraph(
    navController: NavHostController,
    trekViewModel: TrekViewModel,
    squadViewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    sosViewModel: SosViewModel,
    offlineMapsViewModel: OfflineMapsViewModel,
    pushViewModel: PushViewModel,
    talk: () -> TalkKey,
    usualMode: () -> TrackingMode?,
    onMessage: (String) -> Unit,
    onMapSos: (IntRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sosButton: @Composable (Modifier) -> Unit = { SosButton(sosViewModel, onMessage, it) }
    val motion = MaterialTheme.motionScheme
    val card = remember { OpenCard() }
    val chatCard = remember { ChatCard() }
    val places = remember { TappedPlaces() }
    val width = LocalWindowInfo.current.containerDpSize.width
    val transitions = remember(motion, width) { PageTransitions(motion, width, places) }
    fun <T : Any> openPage(page: T) {
        places.opens(page::class)
        navController.navigate(page) { launchSingleTop = true }
    }
    CompositionLocalProvider(LocalGrownPages provides places.grown) {
        NavHost(
            navController,
            startDestination = BottomNavOptions.Start.home,
            // Only looks where a finger comes down. The touch goes on as before.
            modifier = modifier.pointerInput(places) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
                    places.tapped(down.position, size.width, size.height)
                }
            },
            enterTransition = { transitions.enter(this) },
            exitTransition = { transitions.exit(this) },
            popEnterTransition = { transitions.popEnter(this) },
            popExitTransition = { transitions.popExit(this) },
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { transitions.swipeExit(this) },
        ) {
            // Another page would take SOS away from the finger that holds it, and nobody would get it.
            val onCheck = { if (!SosTouch.isHeld) navController.navigate(TrekCheck) { launchSingleTop = true } }
            trekScreens(pushViewModel)
            // Here and not in its module, because only the frame knows what is behind the clock.
            composable<TrekHome> {
                Box(Modifier.behindClock(), propagateMinConstraints = true) {
                    TrekRoute(
                        trekViewModel, sosViewModel, pushViewModel, usualMode(),
                        sosButton = { button ->
                            sosButton(
                                button.onGloballyPositioned {
                                    onMapSos(IntRect(it.positionInWindow().round(), it.size))
                                },
                            )
                        },
                        onCheck,
                        onTrek = navController::openTrek,
                    )
                }
            }
            profileScreens(
                squadViewModel, sosViewModel, offlineMapsViewModel, BuildConfig.VERSION_NAME,
                home = { navController.getBackStackEntry(ProfileHome) },
                openPoints = {
                    val push by pushViewModel.state.collectAsStateWithLifecycle()
                    rememberChecks(push.push).count { !it.isReady }
                },
                ProfileWays(
                    onStart = { navController.open(BottomNavOptions.Trek) },
                    onHistory = { navController.openHistory() },
                    onTrek = { openPage(ProfileTrek(it)) },
                    onMaps = { openPage(OfflineMapsHome) },
                    onCheck = { openPage(ProfileCheck) },
                    onPrivacy = { openPage(Privacy) },
                    onAbout = { openPage(About) },
                    onStatistics = { openPage(Statistics) },
                    onSettings = { openPage(Settings) },
                ),
            )
            offlineMapScreens(
                offlineMapsViewModel,
                onAdd = { navController.navigate(NewArea) { launchSingleTop = true } },
                onDone = { navController.popBackStack(OfflineMapsHome, inclusive = false) },
            )
            squadScreens(
                squadViewModel, voiceViewModel, chatCard, talk, sosButton, onMessage,
                onOpen = { navController.navigate(it) { launchSingleTop = true } },
                onSwitch = {
                    if (!SosTouch.isHeld) {
                        navController.popBackStack(SquadHome, inclusive = false)
                        navController.navigate(SquadChat(it)) { launchSingleTop = true }
                    }
                },
                onLeft = { navController.popBackStack(SquadHome, inclusive = false) },
                isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.Squad) },
                onSos = sosViewModel::open,
                onJoinTrek = {
                    trekViewModel.askToJoin(it)
                    navController.openTrekHome()
                },
                glidesIn = { places.isFromTab },
            )
            historyScreens(
                card,
                onOpen = { navController.navigate(TrekDetails(it)) { launchSingleTop = true } },
                onStart = { navController.open(BottomNavOptions.Trek) },
                isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.History) },
            )
        }
    }
}
