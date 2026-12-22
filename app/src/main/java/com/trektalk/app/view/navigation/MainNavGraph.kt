package com.trektalk.app.view.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.view.components.BottomNavBar
import com.trektalk.design.components.LocalMapStyle
import com.trektalk.maps.view.components.OfflineMapMessages
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosOverlay
import com.trektalk.squad.view.components.SquadOverlay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** The frame around every screen: an SOS on top, the tabs below, and messages and dialogs over each of them. */
@Composable
fun MainNavGraph(squadViewModel: SquadViewModel) {
    // Sets up the map library, so it comes before the first map.
    val offlineMaps: PhoneOfflineMaps = koinInject()
    val navController = rememberNavController()
    val trekViewModel: TrekViewModel = koinViewModel()
    val voiceViewModel: VoiceViewModel = koinViewModel()
    val sosViewModel: SosViewModel = koinViewModel()
    val offlineMapsViewModel: OfflineMapsViewModel = koinViewModel()

    val snackbar = remember { SnackbarHostState() }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val onMessage: (String) -> Unit = { message = it }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it) }
        message = null
    }

    CompositionLocalProvider(LocalMapStyle provides offlineMaps.styleUrl) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = { SosBars(sosViewModel) },
            bottomBar = {
                val entry by navController.currentBackStackEntryAsState()
                val squad by squadViewModel.state.collectAsStateWithLifecycle()
                BottomNavBar(
                    selected = BottomNavOptions.entries.find { option ->
                        option.screens.any { entry?.destination?.hasRoute(it) == true }
                    },
                    isSomeoneWaiting = squad.requests.isNotEmpty(),
                    onOpen = navController::open,
                )
            },
        ) { innerPadding ->
            HomeNavGraph(
                navController, trekViewModel, squadViewModel, voiceViewModel, sosViewModel, offlineMapsViewModel,
                onMessage, Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            )

            // After the screens, because opening a tab needs the tabs to exist.
            SquadOverlay(
                squadViewModel, voiceViewModel, onMessage,
                onOpenSquad = { navController.open(BottomNavOptions.Squad) },
            )
            SosOverlay(
                sosViewModel,
                onShowMap = {
                    trekViewModel.show(it)
                    navController.open(BottomNavOptions.Trek)
                },
            )
            OfflineMapMessages(offlineMapsViewModel, onMessage)
        }
    }
}

private fun NavHostController.open(option: BottomNavOptions) = navigate(option.home) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
