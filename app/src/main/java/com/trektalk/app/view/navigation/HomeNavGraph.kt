package com.trektalk.app.view.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.trektalk.history.view.components.OpenCard
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.history.view.navigation.historyScreens
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.maps.view.navigation.offlineMapScreens
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.EmergencyContact
import com.trektalk.sos.view.components.SosButton
import com.trektalk.squad.view.navigation.squadScreens
import com.trektalk.trek.view.navigation.Privacy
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
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sosButton: @Composable (Modifier) -> Unit = { SosButton(sosViewModel, onMessage, it) }
    val emergencyContact: @Composable (Modifier) -> Unit = { EmergencyContact(sosViewModel, it) }
    val motion = MaterialTheme.motionScheme
    val card = remember { OpenCard() }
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
            trekViewModel, sosButton,
            onCheck = { navController.navigate(TrekCheck) },
            onPrivacy = { navController.navigate(Privacy) },
        )
        offlineMapScreens(
            offlineMapsViewModel,
            onAdd = { navController.navigate(NewArea) },
            onDone = { navController.popBackStack(OfflineMapsHome, inclusive = false) },
        )
        squadScreens(squadViewModel, voiceViewModel, sosButton, emergencyContact, onMessage)
        historyScreens(
            card,
            onOpen = { navController.navigate(TrekDetails(it)) },
            onStart = { navController.open(BottomNavOptions.Trek) },
            isTabOpen = { navController.currentDestination.isIn(BottomNavOptions.History) },
        )
    }
}
