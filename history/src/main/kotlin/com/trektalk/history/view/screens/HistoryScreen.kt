package com.trektalk.history.view.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.history.R
import com.trektalk.history.view.components.*
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.HistoryViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HistoryRoute(
    card: OpenCard, onOpen: (Long) -> Unit, onStart: () -> Unit, viewModel: HistoryViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryScreen(state, onOpen, onStart, card, onPeriod = viewModel::choose)
}

/** What stands below the name of the page. */
private enum class Shown { Loading, NoTreks, NoneInTime, Treks }

private fun HistoryState.kind(): Shown = when {
    treks == null -> Shown.Loading
    treks.isNullOrEmpty() -> Shown.NoTreks
    shown.isEmpty() -> Shown.NoneInTime
    else -> Shown.Treks
}

/** [onStart] leads to the place where a trek is started. */
@Composable
fun HistoryScreen(
    state: HistoryState, onOpen: (Long) -> Unit, onStart: () -> Unit = {}, card: OpenCard = remember { OpenCard() },
    list: LazyListState = rememberLazyListState(), onPeriod: (TrekPeriod?) -> Unit = {},
) {
    val page = LocalPageColors.current
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    var isPicking by rememberSaveable { mutableStateOf(false) }
    fun choose(period: TrekPeriod?) {
        list.requestScrollToItem(0)
        onPeriod(period)
    }
    val screen = remember { Ref<LayoutCoordinates>() }
    CompositionLocalProvider(LocalContentColor provides page.content) {
        Column(
            Modifier.fillMaxSize().background(page.ground).onPlaced { screen.value = it },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Head(hasFilter = !state.treks.isNullOrEmpty(), onFilter = { isChoosing = true })
            FlowRoomOf(state.period) {
                ChosenPeriod(
                    it, { choose(null) },
                    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().wrapContentWidth(Alignment.Start)
                        .padding(horizontal = Space.l, vertical = Space.xs),
                )
            }
            val now = state.kind()
            FlowSwap(now to state.shown, Modifier.fillMaxSize(), key = { it.first }) { (kind, shown) ->
                Box(Modifier.fillMaxSize().untouched(kind != now)) {
                    when (kind) {
                        Shown.Loading -> LoadingState(Modifier.aboveTabs())
                        Shown.NoTreks -> NoTreks(onStart)
                        Shown.NoneInTime -> NoneInTime()
                        Shown.Treks -> TrekLog(shown, card, list, screen, onOpen)
                    }
                }
            }
        }
    }
    if (isChoosing) {
        PeriodSheet(onChoose = ::choose, onDates = { isPicking = true }, onClose = { isChoosing = false })
    }
    if (isPicking) DatesDialog(onChoose = ::choose, onClose = { isPicking = false })
}

/** The name of the page, and the sign that opens the filter. */
@Composable
private fun Head(hasFilter: Boolean, onFilter: () -> Unit) = Row(
    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        stringResource(R.string.history_title), Modifier.weight(1f).semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
    if (hasFilter) PillSign(R.drawable.ic_filter, stringResource(R.string.filter_title), onFilter)
}

@Composable
private fun NoneInTime() = Box(Modifier.fillMaxSize().aboveTabs(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Space.xl), Arrangement.spacedBy(Space.xl),
        Alignment.CenterHorizontally,
    ) {
        if (hasRoomForRidges()) EmptyRidges(EmptyLand.Missing, Modifier.widthIn(max = 300.dp))
        Text(
            stringResource(R.string.no_treks_in_time), color = LocalPageColors.current.quiet,
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
    }
}

/**
 * The months with their cards. The list ends above the tabs. A month stays at the top until its last card has folded.
 * The whole movement is worked out while drawing, from where the list has put things.
 */
@Composable
private fun TrekLog(
    treks: List<FinishedTrek>, card: OpenCard, list: LazyListState, screen: Ref<LayoutCoordinates>,
    onOpen: (Long) -> Unit,
) {
    val months = remember(treks) { byMonth(treks) }
    val scope = rememberCoroutineScope()
    val hasAnimations = areAnimationsOn()
    val gap = with(LocalDensity.current) { CardGap.toPx() }
    var openingJob by remember { mutableStateOf<Job?>(null) }
    fun open(id: Long, place: Ref<LayoutCoordinates>) {
        // A second tap comes while the first one already opens a trek.
        if (openingJob?.isActive == true) return
        openingJob = scope.launch {
            // A folded card first comes out in full, because it grows into its page from there.
            list.unfold(list.layoutInfo.fold(id, gap), hasAnimations)
            val from = place.value?.takeIf { it.isAttached }
            val whole = screen.value?.takeIf { it.isAttached }
            if (from != null && whole != null) card.open(id, whole.localBoundingBoxOf(from, clipBounds = false))
            onOpen(id)
        }
    }
    val inList = Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l)
    // The list is as wide as the screen, so that it can also be scrolled beside the cards.
    LazyColumn(Modifier.fillMaxSize().aboveTabs(), list, horizontalAlignment = Alignment.CenterHorizontally) {
        months.forEach { month ->
            val key = month.month.toString()
            stickyHeader(key, MONTH) { MonthHeading(month, list, key, flowItem(inList)) }
            items(month.treks, key = { it.trek.id }, contentType = { "trek" }) { trek ->
                val id = trek.trek.id
                val place = remember { Ref<LayoutCoordinates>() }
                TrekCard(
                    trek, onOpen = { open(id, place) },
                    flowItem(inList).padding(bottom = CardGap).onPlaced { place.value = it },
                    fold = { list.layoutInfo.fold(id, gap) }, isHidden = { card.hides(id) },
                )
            }
        }
    }
}

@Composable
private fun MonthHeading(month: TrekMonth, list: LazyListState, key: String, modifier: Modifier) {
    val count = pluralStringResource(R.plurals.treks, month.treks.size, month.treks.size)
    val total = month.distanceMeters?.let { stringResource(R.string.month_total, count, formatDistance(it)) } ?: count
    val place = modifier.graphicsLayer {
        val at = list.layoutInfo.monthPlace(key, density)
        alpha = at.alpha
        translationY = at.shift
    }.padding(start = Space.xs, end = Space.xs, top = Space.l, bottom = Space.s).semantics(true) { heading() }
    NameAndFigure(month.month.text(), total, place, maxLines = 1)
}

@Composable
private fun NoTreks(onStart: () -> Unit) = Box(Modifier.fillMaxSize().aboveTabs(), Alignment.Center) {
    EmptyWords(
        EmptyLand.Untouched, stringResource(R.string.empty_title), stringResource(R.string.empty_text),
        Modifier.verticalScroll(rememberScrollState()),
    ) { PillButton(stringResource(R.string.go_to_trek), onStart) }
}

@ScreenPreviews
@Composable
private fun HistoryPreview() = TrekTalkTheme {
    val route = List(40) { ShapePoint(it / 40f - 0.5f, (it % 7) / 30f) }
    val treks = List(7) {
        val start = 1_790_000_000_000 - it * 900_000_000L
        val trek = Trek(it + 1L, start, start + (it + 1) * 4_461_000L, TrackingMode.Endurance)
        FinishedTrek(trek, TrekSummary(5_040.0 + it * 700, 299.0, route))
    }
    HistoryScreen(HistoryState(treks), onOpen = {})
}

@ScreenPreviews
@Composable
private fun EmptyHistoryPreview() = TrekTalkTheme { HistoryScreen(HistoryState(emptyList()), onOpen = {}) }
