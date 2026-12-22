package com.trektalk.app.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.trektalk.app.Destination
import com.trektalk.app.R
import com.trektalk.app.data.SosAlert

private val OFFLINE_MAPS = "${Destination.Trek.route}/offline"
private val NEW_AREA = "$OFFLINE_MAPS/new"
private val TREK_CHECK = "${Destination.Trek.route}/check"
private val PRIVACY = "$TREK_CHECK/privacy"

@Composable
fun TrekTalkApp(squadViewModel: SquadViewModel) {
    val navController = rememberNavController()
    val viewModel: TrekViewModel = viewModel()
    val sosViewModel: SosViewModel = viewModel()
    val offlineViewModel: OfflineMapViewModel = viewModel()
    var ownSosHidden by rememberSaveable { mutableStateOf(false) }
    var openedAlert by remember { mutableStateOf<SosAlert?>(null) }
    val ownSos by sosViewModel.own.collectAsStateWithLifecycle()
    LaunchedEffect(ownSos == null) { if (ownSos == null) ownSosHidden = false }
    val sosTooShort = { squadViewModel.show(R.string.sos_hold) }
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    val microphoneFailed by squadViewModel.voice.microphoneFailed.collectAsStateWithLifecycle()
    LaunchedEffect(microphoneFailed) {
        if (microphoneFailed) {
            squadViewModel.show(R.string.microphone_failed)
            squadViewModel.voice.microphoneFailureSeen()
        }
    }
    val requests by squadViewModel.requests.collectAsStateWithLifecycle()
    val requestsText = stringResource(R.string.someone_waiting)
    val snackbar = remember { SnackbarHostState() }
    val message by squadViewModel.message.collectAsStateWithLifecycle()
    val messageText = message?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            squadViewModel.messageShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { SosBars(sosViewModel, onOpenOwn = { ownSosHidden = false }, onOpen = { openedAlert = it }) },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute?.substringBefore("/") == destination.route,
                        onClick = { navController.open(destination) },
                        icon = {
                            BadgedBox(badge = {
                                if (destination == Destination.Squad && requests.isNotEmpty()) {
                                    Badge(Modifier.semantics { contentDescription = requestsText })
                                }
                            }) {
                                // The visible label already names the tab for screen readers.
                                Icon(painterResource(destination.icon), contentDescription = null)
                            }
                        },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Start.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(Destination.Trek.route) { 
                TrekScreen(
                    viewModel, sosViewModel, sosTooShort,
                    onOfflineMaps = { navController.navigate(OFFLINE_MAPS) },
                    onCheck = { navController.navigate(TREK_CHECK) },
                )
            }
            composable(TREK_CHECK) { TrekCheckScreen(onPrivacy = { navController.navigate(PRIVACY) }) }
            composable(PRIVACY) { PrivacyScreen() }
            composable(OFFLINE_MAPS) { OfflineMapsScreen(offlineViewModel, onAdd = { navController.navigate(NEW_AREA) }) }
            composable(NEW_AREA) {
                val position by sosViewModel.position.collectAsStateWithLifecycle()
                NewAreaScreen(
                    offlineViewModel, position?.let { Place(it.latitude, it.longitude) },
                    onDone = { navController.popBackStack(OFFLINE_MAPS, inclusive = false) },
                    onError = { squadViewModel.show(R.string.download_failed) },
                )
            }
            composable(Destination.Squad.route) { SquadScreen(squadViewModel, sosViewModel) }
            composable(Destination.History.route) {
                HistoryScreen(viewModel, onOpen = { navController.navigate("${Destination.History.route}/$it") })
            }
            composable(
                "${Destination.History.route}/{trekId}",
                arguments = listOf(navArgument("trekId") { type = NavType.LongType }),
            ) { entry ->
                TrekDetailsScreen(viewModel, checkNotNull(entry.arguments).getLong("trekId"))
            }
        }

        // After NavHost, because opening a tab needs the tabs to exist.
        val offered by squadViewModel.offered.collectAsStateWithLifecycle()
        LaunchedEffect(offered) { if (offered != null) navController.open(Destination.Squad) }
        SquadDialogs(squadViewModel)
        SosDialogs(
            sosViewModel, ownSosHidden, onHide = { ownSosHidden = true }, openedAlert, onOpen = { openedAlert = it },
            onShowMap = {
                sosViewModel.focus.value = it
                navController.open(Destination.Trek)
            },
        )
    }
}

private fun NavHostController.open(destination: Destination) = navigate(destination.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
