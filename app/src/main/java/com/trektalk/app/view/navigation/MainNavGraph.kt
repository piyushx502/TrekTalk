package com.trektalk.app.view.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.*
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trektalk.app.map.PhoneOfflineMaps
import com.trektalk.app.push.Tap
import com.trektalk.app.tutorial.*
import com.trektalk.app.view.components.*
import com.trektalk.design.components.*
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.TouchSize
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.components.OfflineMapMessages
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.sos.view.components.*
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.talk.*
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekHome
import kotlinx.coroutines.Dispatchers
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

/** Decides whether the tutorial comes, and lets an invite go first. */
@Composable
private fun TutorialEvents(start: TutorialStart, squadViewModel: SquadViewModel) {
    val step by start.step.collectAsStateWithLifecycle()
    val squads by squadViewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.applicationContext.resources
    LaunchedEffect(step) {
        if (step != TutorialStep.Checking) return@LaunchedEffect
        launch(Dispatchers.Default) { tutorialDrawings(resources) }
        start.decide()
    }
    // An invite at the start is only known together with the squads.
    LaunchedEffect(squads.isKnown, squads.offered) {
        if (squads.offered == null && !squads.isKnown) return@LaunchedEffect
        SosTouch.awaitEnd()
        start.onInviteOpen(squads.offered != null)
    }
}

/** The tutorial over the whole screen, with the real SOS above it at its place on the Trek tab. */
@Composable
private fun TutorialOverlay(
    start: TutorialStart,
    isFirst: Boolean,
    onOpenTrek: () -> Unit,
    sosButton: @Composable (Modifier) -> Unit,
) {
    LaunchedEffect(isFirst) { if (isFirst) onOpenTrek() }
    BackHandler(enabled = !isFirst, onBack = start::close)
    SubcomposeLayout(Modifier.fillMaxSize().behindClock()) { limits ->
        val sos = placeSos("sos", limits, pageEdges("edges"), sosButton)
        val screen = subcompose("tutorial") { TutorialScreen(onDone = start::finish) }.first()
            .measure(Constraints.fixed(limits.maxWidth, limits.maxHeight))
        layout(limits.maxWidth, limits.maxHeight) {
            screen.place(0, 0)
            sos.button.placeRelative(sos.start, sos.top)
        }
    }
}

/** The frame around every screen: an SOS on top, the tabs, and messages and dialogs over each screen. */
@Composable
fun MainNavGraph(
    squadViewModel: SquadViewModel,
    tap: Tap? = null,
    onTapDone: () -> Unit = {},
    tutorialStart: TutorialStart = koinInject(),
) {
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
    val tutorial by tutorialStart.step.collectAsStateWithLifecycle()
    TutorialEvents(tutorialStart, squadViewModel)

    val snackbar = remember { SnackbarHostState() }
    val onMessage = rememberMessages(snackbar)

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
    var tutorialSos by remember { mutableStateOf<IntRect?>(null) }
    val hasTabs = !tutorial.isOpen && tutorial != TutorialStep.Checking
    val slide = remember { TabSlide() }
    val sheet = remember { SheetPlace() }
    val overMap = remember { PagesOverMap(slide::isRound) { mapSos } }
    CompositionLocalProvider(
        LocalMapStyle provides offlineMaps.styleUrl, LocalSteadyPlace provides steadyPlace,
        LocalSheetPlace provides sheet,
    ) {
        AppFrame(
            snackbar,
            sosBars = { SosBars(sosViewModel) },
            tabs = { areBeside -> if (hasTabs) Tabs(entry, navController, squadViewModel, talk, areBeside, slide) },
            messageEdges = {
                if (tutorial.isOpen) edgesAroundSos(tutorialSos, it) else messageEdges(entry, mapSos, it)
            },
            // Without the location, the Trek tab explains why it is needed, on the ground of the other pages.
            isMapOnTop = hasTabs && isAllowed && entry?.destination?.hasRoute(TrekHome::class) == true,
        ) {
            val showOnMap = { place: Place ->
                trekViewModel.show(place)
                tutorialStart.close()
                openLater(BottomNavOptions.Trek)
            }
            // So that the Trek tab does not show for a moment before the tutorial.
            if (tutorial == TutorialStep.Checking) {
                Box(Modifier.fillMaxSize().background(LocalPageColors.current.ground))
                SosOverlay(sosViewModel, showOnMap)
                return@AppFrame
            }
            HomeNavGraph(
                navController, squadViewModel, sosViewModel, { currentTalk }, onMessage, overMap,
                onMapSos = { mapSos = it },
                modifier = (if (tutorial.isOpen) Modifier.clearAndSetSemantics { } else Modifier).slidingTabs(
                    slide,
                    open = { slidingTab(navController.currentBackStackEntry) },
                    maySlide = { hasTabs && !SosTouch.isHeld && !isSosOpen && currentTalk.look !is TalkLook.Talking },
                    onOpen = navController::openByHand,
                    isOnMap = sheet::isOnMap,
                ),
                onTutorial = { if (!SosTouch.isHeld) tutorialStart.openFromSettings() },
            )
            if (tutorial.isOpen) {
                val isFirst = tutorial == TutorialStep.AutoOpen
                TutorialOverlay(tutorialStart, isFirst, navController::openTrekHome) { place ->
                    val seen = place.onGloballyPositioned {
                        tutorialSos = IntRect(it.positionInWindow().round(), it.size)
                    }
                    SosButton(sosViewModel, onMessage, seen)
                }
            }
            OpenTapped(tap, onTapDone, navController, squadViewModel, sosViewModel) {
                trekViewModel.askToJoin(it)
                navController.openTrekHome()
            }

            // After the screens, because opening a tab needs the tabs to exist.
            SquadOverlay(
                squadViewModel, voiceViewModel, onMessage,
                onOpenSquad = { openLater(BottomNavOptions.Squad) },
                isSquadOpen = { showsVoice(navController.currentBackStackEntry, squadViewModel.state.value) },
                isSosOpen = isSosOpen || tutorial.isOpen,
                sosButton = { SosButton(sosViewModel, onMessage, it) },
            )
            TextQuestion(sosViewModel, sosButton = { SosButton(sosViewModel, onMessage, it) })
            if (hasTabs) PushQuestion(pushViewModel, sosButton = { SosButton(sosViewModel, onMessage, it) })
            SosOverlay(sosViewModel, showOnMap)
            if (hasTabs) OfflineMapMessages(offlineMapsViewModel, onMessage)
            NoWayBackDuringSos()
        }
    }
}

/** Shows each text it gets at the top of the page, also when the phone is turned meanwhile. */
@Composable
private fun rememberMessages(snackbar: SnackbarHostState): (String) -> Unit {
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(
                it, duration = if (it.length > LONG_MESSAGE) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
        message = null
    }
    return remember { { text: String -> message = text } }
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
    val onOpen: (BottomNavOptions) -> Unit = {
        slide.opens(goesRound = false)
        navController.openByHand(it)
    }
    HiddenTabs(isHidden) { TalkTabs(selected, squad.hasRequests, talk, onOpen, areBeside, slide) }
}

/**
 * The tab that the page can be slid away from: only the first page of a tab. On the map of Trek, a slide moves the map.
 */
internal fun slidingTab(entry: NavBackStackEntry?): BottomNavOptions? {
    val screen = entry?.destination ?: return null
    return when {
        screen.hasRoute(TrekHome::class) -> BottomNavOptions.Trek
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

/** On top of the page that is open now, but not on top of itself. */
internal fun NavHostController.openPage(page: Any) = navigate(page) { launchSingleTop = true }

/** The list of all treks on top of Profile, so that going back leads there again. */
internal fun NavHostController.openHistory() = openPage(HistoryHome)

/** The page of a trek, from the Trek tab. Its way back leads to History, where the trek is kept. */
internal fun NavHostController.openTrek(trekId: Long) {
    open(BottomNavOptions.History)
    // Another trek may have been left open there.
    popBackStack(HistoryHome, inclusive = false)
    navigate(TrekDetails(trekId))
}
