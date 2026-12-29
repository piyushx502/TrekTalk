package com.trektalk.history.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import com.trektalk.design.components.EmptyLand
import com.trektalk.design.components.EmptyRidges
import com.trektalk.design.components.FlowRoomOf
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.OpenCard
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.find
import com.trektalk.design.components.flowItem
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.hasRoomForRidges
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.areAnimationsOn
import com.trektalk.history.R
import com.trektalk.history.view.components.CardGap
import com.trektalk.history.view.components.ChosenPeriod
import com.trektalk.history.view.components.DatesDialog
import com.trektalk.history.view.components.MONTH
import com.trektalk.history.view.components.MonthPlace
import com.trektalk.history.view.components.PeriodSheet
import com.trektalk.history.view.components.TrekCard
import com.trektalk.history.view.components.TrekMonth
import com.trektalk.history.view.components.UNFOLD_MILLIS
import com.trektalk.history.view.components.byMonth
import com.trektalk.history.view.components.fold
import com.trektalk.history.view.components.monthPlace
import com.trektalk.history.view.components.months
import com.trektalk.history.view.components.text
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.ShapePoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekPeriod
import com.trektalk.shared.domain.trek.TrekSummary
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.HistoryViewModel
import kotlin.math.abs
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

/** [onStart] leads to the place where a trek is started. */
@Composable
fun HistoryScreen(
    state: HistoryState, onOpen: (Long) -> Unit, onStart: () -> Unit = {}, card: OpenCard = remember { OpenCard() },
    list: LazyListState = rememberLazyListState(), onPeriod: (TrekPeriod?) -> Unit = {},
) {
    val page = LocalPageColors.current
    val treks = state.treks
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
            Row(
                Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
                    .padding(start = Space.l, end = Space.l, top = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.history_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (!treks.isNullOrEmpty()) {
                    PillSign(R.drawable.ic_filter, stringResource(R.string.filter_title), { isChoosing = true })
                }
            }
            FlowRoomOf(state.period) {
                ChosenPeriod(
                    it, { choose(null) },
                    Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().wrapContentWidth(Alignment.Start)
                        .padding(horizontal = Space.l, vertical = Space.xs),
                )
            }
            val now = when {
                treks == null -> Shown.Loading
                treks.isEmpty() -> Shown.NoTreks
                state.shown.isEmpty() -> Shown.NoneInTime
                else -> Shown.Treks
            }
            FlowSwap(now to state.shown, Modifier.fillMaxSize(), key = { it.first }) { (kind, shown) ->
                Box(Modifier.fillMaxSize().deaf(kind != now)) {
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

/** What stands below the name of the page. */
private enum class Shown { Loading, NoTreks, NoneInTime, Treks }

/** What is on its way out cannot be touched. */
private fun Modifier.deaf(isGone: Boolean): Modifier = if (!isGone) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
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
                    trek,
                    onOpen = {
                        if (openingJob?.isActive != true) {
                            openingJob = scope.launch {
                                list.unfold(id, gap, hasAnimations)
                                val from = place.value?.takeIf { it.isAttached }
                                val whole = screen.value?.takeIf { it.isAttached }
                                if (from != null && whole != null) {
                                    card.open(id, whole.localBoundingBoxOf(from, clipBounds = false))
                                }
                                onOpen(id)
                            }
                        }
                    },
                    flowItem(inList).padding(bottom = CardGap).onPlaced { place.value = it },
                    fold = { list.layoutInfo.fold(id, gap) },
                    isHidden = { card.hides(id) },
                )
            }
        }
    }
}

/** A folded card first comes out in full, because it grows into its page from there. */
private suspend fun LazyListState.unfold(id: Long, gap: Float, hasAnimations: Boolean) {
    val fold = layoutInfo.fold(id, gap) ?: return
    val way = if (fold.top > 0f) -fold.top else fold.bottom
    if (abs(way) < 1f) return
    if (hasAnimations) {
        animateScrollBy(way, Flow.glideFor(UNFOLD_MILLIS))
    } else {
        dispatchRawDelta(way)
    }
}

/** With large text the total stands below the name, so that every month is equally high. */
private const val LARGE_TEXT = 1.3f

@Composable
private fun MonthHeading(month: TrekMonth, list: LazyListState, key: String, modifier: Modifier) {
    val count = pluralStringResource(R.plurals.treks, month.treks.size, month.treks.size)
    val total = month.distanceMeters?.let { stringResource(R.string.month_total, count, formatDistance(it)) } ?: count
    val place = modifier.graphicsLayer {
        val now = list.layoutInfo
        val here = now.find(key)
        val next = here?.let { now.months().firstOrNull { month -> month.index > it.index } }
        val at = if (here == null) {
            MonthPlace(0f, 1f)
        } else {
            monthPlace(here.offset.toFloat(), next?.offset?.toFloat(), now.viewportEndOffset.toFloat(), density)
        }
        alpha = at.alpha
        translationY = at.shift
    }.padding(start = Space.xs, end = Space.xs, top = Space.l, bottom = Space.s).semantics(true) { heading() }
    val name: @Composable (Modifier) -> Unit = {
        Text(month.month.text(), it, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    val sum: @Composable (Modifier) -> Unit = {
        val style = MaterialTheme.typography.labelMedium
        Text(total, it, LocalPageColors.current.quiet, style = style, maxLines = 1)
    }
    if (LocalDensity.current.fontScale < LARGE_TEXT) {
        Row(place, Arrangement.spacedBy(Space.m)) {
            name(Modifier.weight(1f).alignByBaseline())
            sum(Modifier.alignByBaseline())
        }
    } else {
        Column(place) {
            name(Modifier)
            sum(Modifier)
        }
    }
}

@Composable
private fun NoTreks(onStart: () -> Unit) = Box(Modifier.fillMaxSize().aboveTabs(), Alignment.Center) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text).padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyRidges(EmptyLand.Untouched, Modifier.widthIn(max = 300.dp))
        Spacer(Modifier.height(Space.xl))
        Text(
            stringResource(R.string.empty_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.s))
        Text(
            stringResource(R.string.empty_text), Modifier.widthIn(max = 320.dp), LocalPageColors.current.quiet,
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.xl))
        PillButton(stringResource(R.string.go_to_trek), onStart)
    }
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
