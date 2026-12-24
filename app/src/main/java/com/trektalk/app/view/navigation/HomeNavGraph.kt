package com.trektalk.app.view.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.trektalk.app.BuildConfig
import com.trektalk.design.components.OpenCard
import com.trektalk.history.view.navigation.ProfileTrek
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.history.view.navigation.historyScreens
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.maps.view.navigation.offlineMapScreens
import com.trektalk.profile.view.navigation.About
import com.trektalk.profile.view.navigation.profileScreens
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
import com.trektalk.trek.view.navigation.trekScreens

/** The screens of every tab, and the ways between them. */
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
    usualMode: () -> TrackingMode,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sosButton: @Composable (Modifier) -> Unit = { SosButton(sosViewModel, onMessage, it) }
    val motion = MaterialTheme.motionScheme
    val card = remember { OpenCard() }
    val chatCard = remember { ChatCard() }
    val transitions = remember(motion) { PageTransitions(motion) }
    NavHost(
        navController,
        startDestination = BottomNavOptions.Start.home,
        modifier = modifier,
        enterTransition = { transitions.enter(this) },
        exitTransition = { transitions.exit(this) },
        popEnterTransition = { transitions.popEnter(this) },
        popExitTransition = { transitions.popExit(this) },
        predictivePopEnterTransition = { EnterTransition.None },
        predictivePopExitTransition = { transitions.swipeExit(this) },
    ) {
        trekScreens(
            trekViewModel, sosViewModel, pushViewModel, usualMode, sosButton,
            onCheck = { navController.navigate(TrekCheck) { launchSingleTop = true } },
        )
        profileScreens(
            squadViewModel, sosViewModel, offlineMapsViewModel, BuildConfig.VERSION_NAME,
            openPoints = {
                val push by pushViewModel.state.collectAsStateWithLifecycle()
                rememberChecks(push.push).count { !it.isReady }
            },
            onStart = { navController.open(BottomNavOptions.Trek) },
            onHistory = { navController.openHistory() },
            onTrek = { navController.navigate(ProfileTrek(it)) { launchSingleTop = true } },
            onMaps = { navController.navigate(OfflineMapsHome) { launchSingleTop = true } },
            onCheck = { navController.navigate(ProfileCheck) { launchSingleTop = true } },
            onPrivacy = { navController.navigate(Privacy) { launchSingleTop = true } },
            onAbout = { navController.navigate(About) { launchSingleTop = true } },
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
                navController.popBackStack(SquadHome, inclusive = false)
                navController.navigate(SquadChat(it)) { launchSingleTop = true }
            },
            onLeft = { navController.popBackStack(SquadHome, inclusive = false) },
            isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.Squad) },
        )
        historyScreens(
            card,
            onOpen = { navController.navigate(TrekDetails(it)) { launchSingleTop = true } },
            onStart = { navController.open(BottomNavOptions.Trek) },
            isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.History) },
        )
    }
}
