package com.trektalk.history.view.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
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
import com.trektalk.history.view.components.DeleteTrekSheet
import com.trektalk.history.view.components.DetailsActions
import com.trektalk.history.view.components.Folding
import com.trektalk.history.view.components.KILOMETERS
import com.trektalk.history.view.components.LOOK_MILLIS
import com.trektalk.history.view.components.MapTop
import com.trektalk.history.view.components.Marked
import com.trektalk.history.view.components.Opening
import com.trektalk.history.view.components.PlaceGlide
import com.trektalk.history.view.components.SheetState
import com.trektalk.history.view.components.SheetStop
import com.trektalk.history.view.components.TrekDetailsList
import com.trektalk.history.view.components.TrekHead
import com.trektalk.history.view.components.TrekMenu
import com.trektalk.history.view.components.TrekPage
import com.trektalk.history.view.components.kilometerKey
import com.trektalk.history.view.components.movesSheet
import com.trektalk.history.view.components.noticesTaps
import com.trektalk.history.view.components.rememberOpening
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
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The page grows [from] its card while [part] goes from 0 to 1. */
@Composable
fun TrekDetailsRoute(
    trekId: Long,
    from: Rect?,
    part: () -> Float,
    onBack: (() -> Unit)? = null,
    onDeleted: () -> Unit = {},
    viewModel: TrekDetailsViewModel = koinViewModel {
        parametersOf(trekId)
    },
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val close by rememberUpdatedState(onBack ?: { dispatcher?.onBackPressed() })
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is TrekDetailsEffect.Share -> context.shareGpx(effect.name, effect.gpx)

                TrekDetailsEffect.Deleted -> {
                    onDeleted()
                    // The way back only counts while the page is in front.
                    lifecycle.withResumed { close() }
                }
            }
        }
    }
    TrekDetailsScreen(
        state, onExport = viewModel::export, onDelete = viewModel::delete, from = from, part = part, onBack = onBack,
    )
}

/** [place] is where the sheet stands, [list] what is in it, and [opening] how the page begins. */
@Composable
fun TrekDetailsScreen(
    state: TrekDetailsState, onExport: () -> Unit, background: CoroutineContext = Dispatchers.Default,
    from: Rect? = null, part: () -> Float = { 1f },
    place: SheetState = rememberSaveable(saver = SheetState.Saver) { SheetState() },
    list: LazyListState = rememberLazyListState(), opening: Opening = rememberOpening(),
    onBack: (() -> Unit)? = null, onDelete: () -> Unit = {},
) {
    val view = state.view
    val computedTrek by produceState<FinishedTrek?>(state.preview, state.preview, view, background) {
        value = state.preview ?: view?.let { withContext(background) { FinishedTrek(it.trek, it.summary()) } }
    }
    val trek = state.preview ?: computedTrek
    val known = rememberWay(view, background)
    val way = known?.way
    val route = known?.route?.takeIf { view != null }
    val scope = rememberCoroutineScope()
    val hasAnimations = areAnimationsOn()
    val folding = remember(list, hasAnimations) { Folding(list, hasAnimations) }
    var isMapShown by remember { mutableStateOf(false) }
    val loaded by animateFloatAsState(if (isMapShown) 1f else 0f, tween(300), label = "map")
    val at by rememberUpdatedState(part)
    val isReady by rememberUpdatedState(isMapShown && way != null)
    LaunchedEffect(opening) { opening.play(isOpen = { at() >= 1f }, isReady = { isReady }) }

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
    LaunchedEffect(opening, glide) { opening.lead { glide.mark != null } }
    val roomAbove = with(LocalDensity.current) { MapTop.toPx() }
    val look = {
        val kilometer = marked.kilometer?.let { way?.kilometers?.getOrNull(it) }
        RouteLook(
            drawn = opening.drawn, mark = opening.mark(glide.mark),
            // After a tap, the map goes back to the whole route while the rest is still drawn.
            isFollowed = isNear || opening.isRunning && !opening.isHurried && marked == Marked(),
            part = kilometer?.let { share(it.from)..share(it.to) },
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
    )
    var isAskingToDelete by rememberSaveable { mutableStateOf(false) }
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
                    onClick = { onBack?.invoke() ?: dispatcher?.onBackPressed() },
                )
            },
            more = {
                if (view != null) {
                    TrekMenu(
                        onExport = onExport.takeIf { view.points.isNotEmpty() },
                        // A trek that is not over cannot be deleted.
                        onDelete = { isAskingToDelete = true }.takeIf { view.trek.endedAt != null },
                    )
                }
            },
            // A finger that slides lets the opening go on.
            Modifier.noticesTaps(remember(opening) { opening::skip }),
        )
    }
    if (isAskingToDelete) DeleteTrekSheet(onDelete, onClose = { isAskingToDelete = false })
}

private val MarkedSaver = listSaver<Marked, Int?>({ listOf(it.place, it.kilometer) }, { Marked(it[0], it[1]) })

/** Both come together, so that the map and the climb belong to the same points. */
private class KnownWay(val way: TrekWay, val route: RouteOnMap)

/** Null until it is known. A long trek has thousands of points, so it is worked out in the [background]. */
@Composable
private fun rememberWay(view: TrekView?, background: CoroutineContext): KnownWay? {
    val known by produceState<KnownWay?>(null, view) {
        if (view != null) {
            value = withContext(background) {
                val way = view.way()
                KnownWay(way, view.route(way, MapColors.Steepness))
            }
        }
    }
    return known
}

/** How much of the way so many [meters] are, from 0 to 1. */
private fun TrekWay.part(meters: Double) = if (this.meters > 0) (meters / this.meters).toFloat() else 0f

/** The route as the map shows it. Without heights it has one colour. */
private fun TrekView.route(way: TrekWay, colors: List<Color>): RouteOnMap {
    val pieces = way.slopes.map { RoutePiece(way.part(it.from), way.part(it.to), colors[it.steepness.ordinal]) }
    return RouteOnMap(
        points.map { MapPoint(it.latitude, it.longitude) },
        // What comes after the last height has its colour too.
        pieces.dropLast(1) + (pieces.lastOrNull()?.copy(to = 1f) ?: RoutePiece(0f, 1f, MapColors.Trail)),
        way.walked.takeIf { way.meters > 0 },
        way.highest?.let { RouteTop(way.part(it.meters), formatElevation(it.altitude)) },
    )
}

/**
 * A kilometre that is shown on the map stays in sight below it, with the ones around it. The sheet goes to the middle
 * at the same time, and the list can scroll only as far as the sheet has already come. So each step looks at where the
 * row really is. A finger on the sheet stops both, and one on the list stops the list.
 */
private suspend fun showBelowMap(
    index: Int, place: SheetState, list: LazyListState, hasAnimations: Boolean,
) = coroutineScope {
    val sheet = launch {
        if (place.height > 0f && place.position != MIDDLE) place.moveTo(SheetStop.Middle, animate = hasAnimations)
    }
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
                val now = withFrameNanos { it }
                val passed = if (hasAnimations) (now - begin) / 1_000_000f / SHOW_MILLIS else 1f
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
    val hasAnimations = areAnimationsOn()
    fun move(stop: SheetStop) = place.follow(scope.launch { place.moveTo(stop, animate = hasAnimations) })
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

private const val GPX_KEEP_MILLIS = 60 * 60 * 1000L

private suspend fun Context.shareGpx(name: String, text: String) {
    val safeName = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "trek" }
    val file = withContext(Dispatchers.IO) {
        try {
            val folder = File(cacheDir, "gpx")
            if (!folder.exists() && !folder.mkdirs()) return@withContext null
            val cutoff = System.currentTimeMillis() - GPX_KEEP_MILLIS
            folder.listFiles()?.forEach { old -> if (old.lastModified() < cutoff) old.delete() }
            val target = File(folder, "$safeName-${System.currentTimeMillis()}.gpx")
            if (!target.canonicalPath.startsWith(folder.canonicalPath + File.separator)) return@withContext null
            target.apply { writeText(text) }
        } catch (_: IOException) {
            null
        }
    } ?: return
    try {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/gpx+xml")
            .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, safeName)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // No app on this phone can share a file.
    } catch (_: IllegalArgumentException) {
        // FileProvider could not resolve the temporary file.
    }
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
