package com.trektalk.app.view.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.round
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.trektalk.app.BuildConfig
import com.trektalk.app.view.components.LocalRoomAround
import com.trektalk.app.view.components.behindClock
import com.trektalk.design.components.*
import com.trektalk.history.view.navigation.*
import com.trektalk.maps.view.navigation.*
import com.trektalk.profile.view.navigation.*
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.SosButton
import com.trektalk.squad.view.components.chat.ChatCard
import com.trektalk.squad.view.components.talk.TalkKey
import com.trektalk.squad.view.navigation.*
import com.trektalk.trek.view.components.rememberChecks
import com.trektalk.trek.view.navigation.*
import com.trektalk.trek.view.screens.TrekRoute
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The screens of every tab, and the ways between them. [onMapSos] is told where SOS is in the window on the map. The
 * view models that Koin gives here are the same ones as in the frame around it.
 */
@Composable
fun HomeNavGraph(
    navController: NavHostController,
    squadViewModel: SquadViewModel,
    sosViewModel: SosViewModel,
    talk: () -> TalkKey,
    onMessage: (String) -> Unit,
    overMap: PagesOverMap,
    onMapSos: (IntRect) -> Unit,
    modifier: Modifier = Modifier,
    onTutorial: () -> Unit = {},
) {
    val trekViewModel: TrekViewModel = koinViewModel()
    val voiceViewModel: VoiceViewModel = koinViewModel()
    val offlineMapsViewModel: OfflineMapsViewModel = koinViewModel()
    val pushViewModel: PushViewModel = koinViewModel()
    val usualMode by koinInject<AppSettings>().usualMode.collectAsStateWithLifecycle()
    val sosButton: @Composable (Modifier) -> Unit = { SosButton(sosViewModel, onMessage, it) }
    val motion = MaterialTheme.motionScheme
    val card = remember { OpenCard() }
    val chatCard = remember { ChatCard() }
    val places = remember { TappedPlaces() }
    val width = LocalWindowInfo.current.containerDpSize.width
    val transitions = remember(motion, width, overMap) { PageTransitions(motion, width, places, overMap) }
    val openGrowing = { page: Any ->
        places.opens(page::class)
        navController.openPage(page)
    }
    val around = LocalRoomAround.current
    SideEffect { overMap.reach = DpSize(around.beside, around.above) }
    CompositionLocalProvider(LocalGrownPages provides places.grown, LocalPagesOverMap provides overMap) {
        NavHost(
            navController,
            startDestination = BottomNavOptions.Start.home,
            modifier = modifier.notingTaps(places),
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
                // While another page glides over it, SOS must not be held on a page that is about to go.
                val isGoing = transition.targetState == EnterExitState.PostExit
                Box(Modifier.behindClock().leaving(isGoing), propagateMinConstraints = true) {
                    TrekRoute(
                        trekViewModel, sosViewModel, pushViewModel, usualMode,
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
                openPoints = {
                    val push by pushViewModel.state.collectAsStateWithLifecycle()
                    rememberChecks(push.push).count { !it.isReady }
                },
                profileWays(navController, openGrowing, onTutorial),
            )
            offlineMapScreens(
                offlineMapsViewModel,
                onAdd = { navController.openPage(NewArea) },
                onDone = { navController.popBackStack(OfflineMapsHome, inclusive = false) },
            )
            squadScreens(
                squadViewModel, voiceViewModel, chatCard, talk, sosButton, onMessage,
                onOpen = navController::openPage,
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
                glidesFrom = {
                    when {
                        places.isFromTrek -> 1
                        places.isFromTab -> -1
                        else -> 0
                    }
                },
            )
            historyScreens(
                card,
                onOpen = { navController.openPage(TrekDetails(it)) },
                onStart = { navController.open(BottomNavOptions.Trek) },
                isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.History) },
            )
        }
    }
}

/** Only looks where a finger comes down. The touch goes on as before. */
private fun Modifier.notingTaps(places: TappedPlaces) = pointerInput(places) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        places.tapped(down.position, size.width, size.height)
    }
}

/** Where Profile and Settings lead to. [openGrowing] opens a page that grows out of the tapped place. */
private fun profileWays(
    navController: NavHostController,
    openGrowing: (Any) -> Unit,
    onTutorial: () -> Unit,
) = ProfileWays(
    onStart = { navController.open(BottomNavOptions.Trek) },
    onHistory = navController::openHistory,
    onTrek = { openGrowing(ProfileTrek(it)) },
    onMaps = { openGrowing(OfflineMapsHome) },
    onCheck = { openGrowing(ProfileCheck) },
    onPrivacy = { openGrowing(Privacy) },
    onAbout = { openGrowing(About) },
    onStatistics = { openGrowing(Statistics) },
    onSettings = { openGrowing(Settings) },
    onTutorial = onTutorial,
)
