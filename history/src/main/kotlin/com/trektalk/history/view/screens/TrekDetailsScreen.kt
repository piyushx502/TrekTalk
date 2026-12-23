package com.trektalk.history.view.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.RouteLook
import com.trektalk.design.components.RouteMap
import com.trektalk.design.components.RouteOnMap
import com.trektalk.design.components.RoutePiece
import com.trektalk.design.components.RouteTop
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.find
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.part
import com.trektalk.design.components.soft
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.areAnimationsOn
import com.trektalk.history.R
import com.trektalk.history.view.components.APPROACH_MILLIS
import com.trektalk.history.view.components.DRAW_MILLIS
import com.trektalk.history.view.components.DetailsActions
import com.trektalk.history.view.components.Folding
import com.trektalk.history.view.components.KILOMETERS
import com.trektalk.history.view.components.LOOK_MILLIS
import com.trektalk.history.view.components.MapTop
import com.trektalk.history.view.components.Marked
import com.trektalk.history.view.components.PlaceGlide
import com.trektalk.history.view.components.SheetState
import com.trektalk.history.view.components.SheetStop
import com.trektalk.history.view.components.TrekDetailsList
import com.trektalk.history.view.components.TrekHead
import com.trektalk.history.view.components.TrekPage
import com.trektalk.history.view.components.kilometerKey
import com.trektalk.history.view.components.movesSheet
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.TrekWay
import com.trektalk.shared.domain.trek.summary
import com.trektalk.shared.domain.trek.way
import com.trektalk.shared.presentation.history.TrekDetailsEffect
import com.trektalk.shared.presentation.history.TrekDetailsState
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The page grows [from] its card while [part] goes from 0 to 1. */
@Composable
fun TrekDetailsRoute(
    trekId: Long,
    from: Rect?,
    part: () -> Float,
    viewModel: TrekDetailsViewModel = koinViewModel {
        parametersOf(trekId)
    },
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is TrekDetailsEffect.Share -> context.shareGpx(effect.name, effect.gpx)
            }
        }
    }
    TrekDetailsScreen(state, onExport = viewModel::export, from = from, part = part)
}

/** The opening waits no longer than this for a map that is slow to load. */
private const val MAP_WAIT_MILLIS = 1_500L

/** [place] is where the sheet stands, and [list] what is in it. */
@Composable
fun TrekDetailsScreen(
    state: TrekDetailsState, onExport: () -> Unit, background: CoroutineContext = Dispatchers.Default,
    from: Rect? = null, part: () -> Float = { 1f },
    place: SheetState = rememberSaveable(saver = SheetState.Saver) { SheetState() },
    list: LazyListState = rememberLazyListState(),
) {
    val view = state.view
    val trek = remember(state) { state.preview ?: view?.let { FinishedTrek(it.trek, it.summary()) } }
    val way = rememberWay(view, background)
    val steepness = MapColors.Steepness
    val route = remember(view, way) { if (view != null && way != null) view.route(way, steepness) else null }
    val scope = rememberCoroutineScope()
    val hasAnimations = areAnimationsOn()
    val folding = remember(list, hasAnimations) { Folding(list, hasAnimations) }
    var isMapShown by remember { mutableStateOf(false) }
    val loaded by animateFloatAsState(if (isMapShown) 1f else 0f, tween(300), label = "map")
    val opening = rememberOpening(part, hasAnimations) { isMapShown && way != null }

    var marked by rememberSaveable(stateSaver = MarkedSaver) { mutableStateOf(Marked()) }
    // Exactly where a finger is on the climb. Nothing here is read by the page itself, only while drawing.
    var slide by remember { mutableStateOf<Float?>(null) }
    var isNear by remember { mutableStateOf(false) }
    fun share(meters: Double) = way?.part(meters) ?: 0f
    fun placed() = marked.place?.let { way?.climb?.getOrNull(it) }?.let { share(it.meters) }
    val glide = remember(way) { PlaceGlide(placed()) }
    LaunchedEffect(glide, hasAnimations) {
        // Once the finger has left, the mark goes to the place that the words are about.
        glide.follow(hasAnimations, isHeld = { slide != null }) { slide ?: placed() }
    }
    LaunchedEffect(Unit) {
        // The map stays close for a moment after the finger has left the climb.
        snapshotFlow { Triple(marked, slide != null, isNear) }.collectLatest { (_, isHeld, isClose) ->
            if (isClose && !isHeld) {
                delay(LOOK_MILLIS)
                isNear = false
            }
        }
    }
    val roomAbove = with(LocalDensity.current) { MapTop.toPx() }
    val look = {
        val kilometer = marked.kilometer?.let { way?.kilometers?.getOrNull(it) }
        RouteLook(
            drawn = opening.drawn, mark = if (opening.isRunning) opening.drawn else glide.mark,
            isFollowed = opening.isRunning || isNear, part = kilometer?.let { share(it.from)..share(it.to) },
            top = roomAbove, covered = place.covered, sheet = place.height,
        )
    }
    val actions = DetailsActions(
        onPlace = {
            marked = Marked(place = it)
            isNear = true
        },
        onSlide = { slide = it },
        onKilometer = {
            val isNew = marked.kilometer != it
            marked = if (isNew) Marked(kilometer = it) else Marked()
            isNear = false
            if (isNew) place.follow(scope.launch { showBelowMap(it, place, list, hasAnimations) })
        },
        onExport = onExport,
    )
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    CompositionLocalProvider(LocalContentColor provides LocalPageColors.current.content) {
        TrekPage(
            trek, from, part, loaded = { loaded }, place,
            map = { isBeside ->
                if (route != null) {
                    // A map can only be given its signs once.
                    key(route) {
                        RouteMap(
                            route, look, Modifier.fillMaxSize(), isSourceAtStart = isBeside,
                            onTap = {
                                marked = Marked()
                                isNear = false
                            },
                            onShown = { isMapShown = true },
                        )
                    }
                }
            },
            head = { isBeside -> SheetHead(place, isBeside, trek) },
            body = {
                if (trek == null) {
                    LoadingState(Modifier.height(TouchSize.sos))
                } else {
                    TrekDetailsList(trek, view, way, { marked }, glide, actions, folding, drawn = { opening.drawn })
                }
            },
            back = {
                PillSign(
                    DesignR.drawable.ic_back, stringResource(DesignR.string.back),
                    onClick = { dispatcher?.onBackPressed() },
                )
            },
            // Any touch ends the opening, wherever it is.
            Modifier.pointerInput(opening) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (opening.drawn < 1f) scope.launch { opening.skip() }
                }
            },
        )
    }
}

private val MarkedSaver = listSaver<Marked, Int?>({ listOf(it.place, it.kilometer) }, { Marked(it[0], it[1]) })

/** Null until it is known. A long trek has thousands of points, so it is worked out in the [background]. */
@Composable
private fun rememberWay(view: TrekView?, background: CoroutineContext): TrekWay? {
    val way by produceState<TrekWay?>(null, view) {
        if (view != null) value = withContext(background) { view.way() }
    }
    return way
}

/** How much of the way so many [meters] are, from 0 to 1. */
private fun TrekWay.part(meters: Double) = if (this.meters > 0) (meters / this.meters).toFloat() else 0f

/** The route as the map shows it. Without heights it has one colour. */
private fun TrekView.route(way: TrekWay, colors: List<Color>): RouteOnMap {
    val pieces = way.slopes.map { RoutePiece(way.part(it.from), way.part(it.to), colors[it.steepness.ordinal]) }
    return RouteOnMap(
        points.map { MapPoint(it.latitude, it.longitude) },
        // What comes after the last height has its colour too.
        pieces.dropLast(1) + (pieces.lastOrNull()?.copy(to = 1f) ?: RoutePiece(0f, 1f, MapColors.PastTrail)),
        way.walked.takeIf { way.meters > 0 },
        way.highest?.let { RouteTop(way.part(it.meters), formatElevation(it.altitude)) },
    )
}

/** The route draws itself once each time a trek is opened. [drawn] is how far it has come. */
@Stable
private class Opening(wasShown: Boolean) {
    private val way = Animatable(if (wasShown) 1f else 0f)
    var isRunning by mutableStateOf(false)
        private set
    private var isSkipped = wasShown
    val drawn: Float get() = soft(way.value)

    suspend fun play() {
        if (isSkipped) return
        try {
            isRunning = true
            delay(APPROACH_MILLIS.toLong())
            way.animateTo(1f, tween(DRAW_MILLIS, easing = LinearEasing))
        } finally {
            isRunning = false
        }
    }

    suspend fun skip() {
        isSkipped = true
        isRunning = false
        way.snapTo(1f)
    }
}

/** It begins when the page is open and [isReady]. Turning the phone shows the whole route at once. */
@Composable
private fun rememberOpening(part: () -> Float, hasAnimations: Boolean, isReady: () -> Boolean): Opening {
    var wasShown by rememberSaveable { mutableStateOf(false) }
    val opening = remember { Opening(wasShown || !hasAnimations) }
    val at by rememberUpdatedState(part)
    val ready by rememberUpdatedState(isReady)
    LaunchedEffect(opening) {
        snapshotFlow { at() }.first { it >= 1f }
        withTimeoutOrNull(MAP_WAIT_MILLIS) { snapshotFlow { ready() }.first { it } }
        wasShown = true
        opening.play()
    }
    return opening
}

/**
 * A kilometre that is shown on the map stays in sight below it, with the ones around it. The sheet goes to the middle
 * at the same time, and the list can scroll only as far as the sheet has already come. So each step looks at where the
 * row really is. A finger on the sheet stops both, and one on the list stops the list.
 */
private suspend fun showBelowMap(
    index: Int, place: SheetState, list: LazyListState, hasAnimations: Boolean,
) = coroutineScope {
    val sheet = launch { if (place.position != MIDDLE) place.moveTo(SheetStop.Middle) }
    val info = list.layoutInfo
    val row = info.find(kilometerKey(index)) ?: return@coroutineScope
    // How far the row is below everything else. It may itself be out of sight on the way.
    val below = info.visibleItemsInfo.associate { it.key to row.offset - it.offset }
    fun offset() = list.layoutInfo.visibleItemsInfo
        .firstNotNullOfOrNull { item -> below[item.key]?.let { it + item.offset } }
    // The heading goes to the upper line if the row then still has room below it.
    val goal = listOfNotNull(below[KILOMETERS], row.size).firstOrNull { it + row.size <= place.middleRoom } ?: 0
    launch {
        list.scroll {
            val begin = withFrameNanos { it }
            var rests = 0
            while (rests < 2) {
                val passed = if (hasAnimations) (withFrameNanos { it } - begin) / 1_000_000f / SHOW_MILLIS else 1f
                if (!hasAnimations) withFrameNanos { }
                val wanted = goal + (row.offset - goal) * (1 - soft(passed.coerceIn(0f, 1f)))
                offset()?.let { scrollBy(it - wanted) }
                // The page is laid out once more after the sheet has arrived.
                if (passed >= 1f && sheet.isCompleted) rests++
            }
        }
    }
}

/** The place of a sheet that rests in the middle. */
private const val MIDDLE = 1f

private const val SHOW_MILLIS = 600

/** The [trek] itself always stays in sight and moves the sheet. */
@Composable
private fun SheetHead(place: SheetState, isBeside: Boolean, trek: FinishedTrek?) = Column(
    Modifier.fillMaxWidth().then(if (isBeside) Modifier else Modifier.movesSheet(place))
        .padding(start = Space.l, end = Space.l, bottom = Space.s),
) {
    if (isBeside) Spacer(Modifier.height(Space.l)) else Handle(place)
    if (trek != null) TrekHead(trek, isNarrow = isBeside)
}

/** A tap moves the sheet as well. For screen readers it can do both. */
@Composable
private fun ColumnScope.Handle(place: SheetState) {
    val scope = rememberCoroutineScope()
    val color = LocalPageColors.current.quiet
    fun move(stop: SheetStop) = place.follow(scope.launch { place.moveTo(stop) })
    val details = stringResource(R.string.details)
    val moreMap = stringResource(R.string.more_map)
    val moreDetails = stringResource(R.string.more_details)
    Box(
        Modifier.align(Alignment.CenterHorizontally).width(120.dp).height(20.dp)
            .clickable(interactionSource = null, indication = null) { move(place.next) }
            .semantics {
                contentDescription = details
                customActions = listOfNotNull(
                    CustomAccessibilityAction(moreMap) {
                        move(SheetStop.Low)
                        true
                    }.takeIf { place.stop != SheetStop.Low },
                    CustomAccessibilityAction(moreDetails) {
                        move(SheetStop.High)
                        true
                    }.takeIf { place.stop != SheetStop.High },
                )
            },
        Alignment.Center,
    ) { Box(Modifier.size(40.dp, 5.dp).background(color.copy(alpha = 0.55f), CircleShape)) }
}

private suspend fun Context.shareGpx(name: String, text: String) {
    val file = withContext(Dispatchers.IO) {
        val folder = File(cacheDir, "gpx")
        folder.deleteRecursively() // Earlier exports are not needed any more.
        folder.mkdirs()
        File(folder, "$name.gpx").apply { writeText(text) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/gpx+xml")
        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}

@ScreenPreviews
@Composable
private fun TrekDetailsPreview() = TrekTalkTheme {
    val start = 1_790_000_000_000
    val trek = Trek(1, start, start + 9_661_000, TrackingMode.Endurance)
    val points = List(300) {
        TrackPoint(it + 1L, 1, start + it * 12_000L, 30.05 + it * 0.0002, 79.2, 6f, 2100.0 + it, 1.1f, 20f)
    }
    TrekDetailsScreen(TrekDetailsState(TrekView(trek, points, TrackStats(8_430.0, 642.0))), onExport = {})
}
