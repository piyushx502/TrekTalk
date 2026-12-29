package com.trektalk.app.view.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.push.Tap
import com.trektalk.app.view.components.AppFrame
import com.trektalk.app.view.components.HiddenTabs
import com.trektalk.app.view.components.TabSlide
import com.trektalk.app.view.components.TalkTabs
import com.trektalk.app.view.components.edgesAroundSos
import com.trektalk.app.view.components.rememberTabSlide
import com.trektalk.app.view.components.slidingTabs
import com.trektalk.design.components.LocalMapStyle
import com.trektalk.design.components.LocalSteadyPlace
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.SteadyPlace
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.theme.TouchSize
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.components.OfflineMapMessages
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.SosButton
import com.trektalk.sos.view.components.SosOverlay
import com.trektalk.sos.view.components.TextQuestion
import com.trektalk.squad.view.components.PushQuestion
import com.trektalk.squad.view.components.SquadOverlay
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.squad.view.components.rememberTalkKey
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekHome
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Messages stay below the title, because the way back and the SOS button of the squad are beside it. */
private val TitleHeight = 72.dp

/** Letters. A longer message stays longer, because nobody reads it in 4 seconds while walking. */
private const val LONG_MESSAGE = 50

/** On a small phone or with large text, a message also leaves the side free where the SOS button is. */
@Composable
private fun messageEdges(entry: NavBackStackEntry?, mapSos: IntRect?, page: IntRect): PaddingValues {
    val height = LocalWindowInfo.current.containerDpSize.height / LocalDensity.current.fontScale.coerceAtLeast(0.1f)
    val besideSos = if (height < 600.dp) TouchSize.sos else 0.dp
    val screen = entry?.destination
    return when {
        screen?.hasRoute(TrekHome::class) == true -> edgesAroundSos(mapSos, page)
        screen.isIn(BottomNavOptions.Squad) -> PaddingValues(top = TitleHeight, end = besideSos)
        else -> PaddingValues(top = TitleHeight)
    }
}

/** The frame around every screen: an SOS on top, the tabs, and messages and dialogs over each screen. */
@Composable
fun MainNavGraph(squadViewModel: SquadViewModel, tap: Tap? = null, onTapDone: () -> Unit = {}) {
    // Sets up the map library, so it comes before the first map.
    val offlineMaps: PhoneOfflineMaps = koinInject()
    val steadyPlace: SteadyPlace = koinInject()
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val trekViewModel: TrekViewModel = koinViewModel()
    val voiceViewModel: VoiceViewModel = koinViewModel()
    val sosViewModel: SosViewModel = koinViewModel()
    val pushViewModel: PushViewModel = koinViewModel()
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
        squadViewModel, voiceViewModel, { SosButton(sosViewModel, onMessage, it) }, onMessage,
        onOpenSquad = { navController.openByHand(BottomNavOptions.Squad) },
    )
    val scope = rememberCoroutineScope()
    val openLater: (BottomNavOptions) -> Unit = {
        scope.launch {
            SosTouch.awaitEnd()
            navController.open(it)
        }
    }

    val currentTalk by rememberUpdatedState(talk)
    val isAllowed = isLocationAllowed()
    var mapSos by remember { mutableStateOf<IntRect?>(null) }
    val slide = rememberTabSlide()
    CompositionLocalProvider(LocalMapStyle provides offlineMaps.styleUrl, LocalSteadyPlace provides steadyPlace) {
        AppFrame(
            snackbar,
            sosBars = { SosBars(sosViewModel) },
            tabs = { areBeside -> Tabs(entry, navController, squadViewModel, talk, areBeside, slide) },
            messageEdges = { messageEdges(entry, mapSos, it) },
            // Without the location, the Trek tab explains why it is needed, on the ground of the other pages.
            isMapOnTop = isAllowed && entry?.destination?.hasRoute(TrekHome::class) == true,
        ) {
            HomeNavGraph(
                navController, trekViewModel, squadViewModel, voiceViewModel, sosViewModel, offlineMapsViewModel,
                pushViewModel, { currentTalk }, usualMode = { usualMode }, onMessage,
                onMapSos = { mapSos = it },
                modifier = Modifier.slidingTabs(
                    slide,
                    open = { slidingTab(navController.currentBackStackEntry) },
                    maySlide = { !SosTouch.isHeld && !isSosOpen && currentTalk.look !is TalkLook.Talking },
                    onOpen = navController::openByHand,
                ),
            )
            OpenTapped(tap, onTapDone, navController, squadViewModel, sosViewModel) {
                trekViewModel.askToJoin(it)
                navController.openTrekHome()
            }

            // After the screens, because opening a tab needs the tabs to exist.
            SquadOverlay(
                squadViewModel, voiceViewModel, onMessage,
                onOpenSquad = { openLater(BottomNavOptions.Squad) },
                isSquadOpen = { showsVoice(navController.currentBackStackEntry, squadViewModel.state.value) },
                isSosOpen = isSosOpen,
                sosButton = { SosButton(sosViewModel, onMessage, it) },
            )
            TextQuestion(sosViewModel, sosButton = { SosButton(sosViewModel, onMessage, it) })
            PushQuestion(pushViewModel, sosButton = { SosButton(sosViewModel, onMessage, it) })
            SosOverlay(
                sosViewModel,
                onShowMap = {
                    trekViewModel.show(it)
                    openLater(BottomNavOptions.Trek)
                },
            )
            OfflineMapMessages(offlineMapsViewModel, onMessage)
            NoWayBackDuringSos()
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
    slide: TabSlide,
) {
    val squad by squadViewModel.state.collectAsStateWithLifecycle()
    val selected = BottomNavOptions.entries.find { entry?.destination.isIn(it) }
    // Beside the page they are in nobody's way, and the SOS button would move if they went.
    val isHidden = !areBeside && entry?.destination?.hasRoute(SquadChat::class) == true
    HiddenTabs(isHidden) { TalkTabs(selected, squad.hasRequests, talk, navController::openByHand, areBeside, slide) }
}

/**
 * The tab that the page can be slid away from: only the first page of a tab, and not the one with the map, or a slide
 * would move both.
 */
internal fun slidingTab(entry: NavBackStackEntry?): BottomNavOptions? {
    val screen = entry?.destination ?: return null
    return when {
        screen.hasRoute(SquadHome::class) -> BottomNavOptions.Squad
        screen.hasRoute(HistoryHome::class) -> BottomNavOptions.History
        screen.hasRoute(ProfileHome::class) -> BottomNavOptions.Profile
        else -> null
    }
}

/** Only while it is needed, because the handler that comes last is asked first. */
@Composable
internal fun NoWayBackDuringSos() {
    if (SosTouch.isHeld) BackHandler { }
}

/** The list, and the chat of the squad that hears this phone, say themselves what became of a talk. */
private fun showsVoice(entry: NavBackStackEntry?, squads: SquadState): Boolean {
    val screen = entry?.destination ?: return false
    if (screen.hasRoute(SquadHome::class)) return true
    return screen.hasRoute(SquadChat::class) && entry.toRoute<SquadChat>().roomId == squads.trekSquad?.roomId
}

internal fun NavDestination?.isIn(option: BottomNavOptions): Boolean =
    this != null && option.screens.any { hasRoute(it) }

/** Looked at whenever the app comes to the front, as the Trek tab does: a question of Android also leaves the app. */
@Composable
private fun isLocationAllowed(): Boolean {
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(context.hasPreciseLocation()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isAllowed = context.hasPreciseLocation() }
    return isAllowed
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

/** After a tap. A second finger must not take the page away from under the one that holds the SOS button. */
internal fun NavHostController.openByHand(option: BottomNavOptions) {
    if (!SosTouch.isHeld) open(option)
}

/** The list of all treks on top of Profile, so that going back leads there again. */
internal fun NavHostController.openHistory() = navigate(HistoryHome) { launchSingleTop = true }

/** The page of a trek, from the Trek tab. Its way back leads to History, where the trek is kept. */
internal fun NavHostController.openTrek(trekId: Long) {
    open(BottomNavOptions.History)
    // Another trek may have been left open there.
    popBackStack(HistoryHome, inclusive = false)
    navigate(TrekDetails(trekId))
}
