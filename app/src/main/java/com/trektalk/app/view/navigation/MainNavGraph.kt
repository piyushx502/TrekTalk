package com.trektalk.app.view.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.TalkTabs
import com.trektalk.design.components.LocalMapStyle
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TouchSize
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.maps.view.components.OfflineMapMessages
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosButton
import com.trektalk.sos.view.components.SosOverlay
import com.trektalk.sos.view.components.TextQuestion
import com.trektalk.squad.view.components.SquadOverlay
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.rememberTalkKey
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Messages stay below the title, because the way back and the SOS button of the squad are beside it. */
private val TitleHeight = 72.dp

/** Letters. A longer message stays longer, because nobody reads it in 4 seconds while walking. */
private const val LONG_MESSAGE = 50

/** On a small phone or with large text, a message also leaves the side free where the SOS button is. */
@Composable
private fun messageEdges(entry: NavBackStackEntry?): PaddingValues {
    val height = LocalWindowInfo.current.containerDpSize.height / LocalDensity.current.fontScale.coerceAtLeast(0.1f)
    val besideSos = if (height < 600.dp) TouchSize.sos else 0.dp
    val screen = entry?.destination
    return when {
        screen?.hasRoute(TrekHome::class) == true -> PaddingValues(end = besideSos)
        screen?.hasRoute(SquadHome::class) == true -> PaddingValues(top = TitleHeight, end = besideSos)
        else -> PaddingValues(top = TitleHeight)
    }
}

/** The frame around every screen: an SOS on top, the tabs, and messages and dialogs over each screen. */
@Composable
fun MainNavGraph(squadViewModel: SquadViewModel) {
    // Sets up the map library, so it comes before the first map.
    val offlineMaps: PhoneOfflineMaps = koinInject()
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val trekViewModel: TrekViewModel = koinViewModel()
    val voiceViewModel: VoiceViewModel = koinViewModel()
    val sosViewModel: SosViewModel = koinViewModel()
    val offlineMapsViewModel: OfflineMapsViewModel = koinViewModel()
    val sos = sosViewModel.state.collectAsStateWithLifecycle()
    val isSosOpen by remember(sos) { derivedStateOf { sos.value.isOwnShown || sos.value.shownAlert != null } }
    val usualMode by koinInject<AppSettings>().usualMode.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val onMessage = remember { { text: String -> message = text } }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(
                it, duration = if (it.length > LONG_MESSAGE) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
        message = null
    }

    // Above the frame, so that turning the phone does not close its question.
    val talk = rememberTalkKey(
        squadViewModel, voiceViewModel, onMessage, onOpenSquad = { navController.open(BottomNavOptions.Squad) },
    )

    CompositionLocalProvider(LocalMapStyle provides offlineMaps.styleUrl) {
        AppFrame(
            snackbar,
            sosBars = { SosBars(sosViewModel) },
            tabs = { areBeside -> Tabs(entry, navController, squadViewModel, talk, areBeside) },
            messageEdges = { messageEdges(entry) },
            ground = ground(entry),
        ) {
            HomeNavGraph(
                navController, trekViewModel, squadViewModel, voiceViewModel, sosViewModel, offlineMapsViewModel,
                usualMode = { usualMode }, onMessage,
            )

            // After the screens, because opening a tab needs the tabs to exist.
            SquadOverlay(
                squadViewModel, voiceViewModel, onMessage,
                onOpenSquad = { navController.open(BottomNavOptions.Squad) },
                isSquadOpen = { navController.currentDestination?.hasRoute(SquadHome::class) == true },
                isSosOpen = isSosOpen,
                sosButton = { SosButton(sosViewModel, onMessage, it) },
            )
            TextQuestion(sosViewModel, sosButton = { SosButton(sosViewModel, onMessage, it) })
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

@Composable
private fun Tabs(
    entry: NavBackStackEntry?,
    navController: NavHostController,
    squadViewModel: SquadViewModel,
    talk: TalkKey,
    areBeside: Boolean,
) {
    val squad by squadViewModel.state.collectAsStateWithLifecycle()
    val selected = BottomNavOptions.entries.find { entry?.destination.isIn(it) }
    TalkTabs(selected, squad.hasRequests, talk, navController::open, areBeside)
}

internal fun NavDestination?.isIn(option: BottomNavOptions): Boolean =
    this != null && option.screens.any { hasRoute(it) }

/** The screens that already have the new look, also behind the bar of the phone. */
private val NewScreens = BottomNavOptions.History.screens + BottomNavOptions.Profile.screens +
    BottomNavOptions.Squad.screens + TrekCheck::class

@Composable
private fun ground(entry: NavBackStackEntry?): Color {
    val isNew = NewScreens.any { entry?.destination?.hasRoute(it) == true }
    return if (isNew) LocalPageColors.current.ground else MaterialTheme.colorScheme.background
}

/**
 * Every tab comes back as it was left. Only Profile always opens on its first screen, because the offline maps would
 * otherwise stand in its place.
 */
internal fun NavHostController.open(option: BottomNavOptions) {
    if (option == BottomNavOptions.Profile && popBackStack(ProfileHome, inclusive = false)) return
    // It may stand on top of Profile. Opening it anew would lose the way back.
    if (option == BottomNavOptions.History && currentDestination.isIn(option)) return
    navigate(option.home) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = option != BottomNavOptions.Profile
    }
}

/** The list of all treks on top of Profile, so that going back leads there again. */
internal fun NavHostController.openHistory() = navigate(HistoryHome) { launchSingleTop = true }
