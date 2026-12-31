package com.trektalk.history.view.screens

import android.content.*
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.components.part
import com.trektalk.design.theme.*
import com.trektalk.history.R
import com.trektalk.history.view.components.*
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.history.*
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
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
    viewModel: TrekDetailsViewModel = koinViewModel { parametersOf(trekId) },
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
        state, onExport = viewModel::export, onDelete = viewModel::delete, from = from, part = part,
        onBack = { close() },
    )
}

/** [place] is where the sheet stands, [list] what is in it, and [opening] how the page begins. */
@Composable
fun TrekDetailsScreen(
    state: TrekDetailsState, onExport: () -> Unit, background: CoroutineContext = Dispatchers.Default,
    from: Rect? = null, part: () -> Float = { 1f },
    place: SheetState = rememberSaveable(saver = SheetState.Saver) { SheetState() },
    list: LazyListState = rememberLazyListState(), opening: Opening = rememberOpening(),
    onBack: () -> Unit = {}, onDelete: () -> Unit = {},
) {
    val view = state.view
    val trek = rememberTrek(state, background)
    val known = rememberWay(view, background)
    val way = known?.way
    val route = known?.route?.takeIf { view != null }
    val scope = rememberCoroutineScope()
    val hasAnimations = areAnimationsOn()
    val folding = remember(list, hasAnimations) { Folding(list, hasAnimations) }
    var isMapShown by remember { mutableStateOf(false) }
    val loaded by animateFloatAsState(if (isMapShown) 1f else 0f, Flow.open(), label = "map")
    val at by rememberUpdatedState(part)
    val isReady by rememberUpdatedState(isMapShown && way != null)
    LaunchedEffect(opening) { opening.play(isOpen = { at() >= 1f }, isReady = { isReady }) }

    val marks = rememberSaveable(saver = TrekMarks.Saver) { TrekMarks() }
    val glide = rememberGlide(way, marks, hasAnimations)
    LaunchedEffect(marks) { marks.leavesPlace() }
    LaunchedEffect(opening, glide) { opening.lead { glide.mark != null } }
    val roomAbove = with(LocalDensity.current) { MapTop.toPx() }
    val look = {
        RouteLook(
            drawn = opening.drawn, mark = opening.mark(glide.mark),
            // After a tap, the map goes back to the whole route while the rest is still drawn.
            isFollowed = marks.isNear || opening.isRunning && !opening.isHurried && marks.isEmpty,
            part = way?.partOf(marks.kilometer), top = roomAbove, covered = place.covered, sheet = place.height,
        )
    }
    val onKilometer = { index: Int ->
        if (marks.chooseKilometer(index)) {
            place.follow(scope.launch { showBelowMap(index, place, list, hasAnimations) })
        }
    }
    CompositionLocalProvider(LocalContentColor provides LocalPageColors.current.content) {
        TrekPage(
            trek, from, part, loaded = { loaded }, place,
            map = { isBeside ->
                // A map can only be given its signs once.
                if (route != null) {
                    key(route) {
                        RouteMap(route, look, Modifier.fillMaxSize(), isBeside, marks::clear) { isMapShown = true }
                    }
                }
            },
            head = { isBeside -> SheetHead(place, isBeside, trek) },
            body = {
                if (trek == null) {
                    LoadingState(Modifier.height(TouchSize.sos))
                } else {
                    TrekDetailsList(trek, view, way, marks, glide, folding, { opening.drawn }, onKilometer)
                }
            },
            back = { PillSign(DesignR.drawable.ic_back, stringResource(DesignR.string.back), onBack) },
            more = { if (view != null) MenuOf(view, onExport, onDelete) },
            // A finger that slides lets the opening go on.
            Modifier.noticesTaps(remember(opening) { opening::skip }),
        )
    }
}

/** Asks first before the trek is deleted. */
@Composable
private fun MenuOf(view: TrekView, onExport: () -> Unit, onDelete: () -> Unit) {
    var isAskingToDelete by rememberSaveable { mutableStateOf(false) }
    TrekMenu(
        onExport = onExport.takeIf { view.points.isNotEmpty() },
        // A trek that is not over cannot be deleted.
        onDelete = { isAskingToDelete = true }.takeIf { view.trek.endedAt != null },
    )
    if (isAskingToDelete) {
        DeleteSheet(stringResource(R.string.delete_trek_question), onDelete, onClose = { isAskingToDelete = false })
    }
}

/** What the list already knew, or what is worked out from the points in the [background]. */
@Composable
private fun rememberTrek(state: TrekDetailsState, background: CoroutineContext): FinishedTrek? {
    val (view, preview) = state
    val trek by produceState(preview, preview, view, background) {
        value = preview ?: view?.let { withContext(background) { FinishedTrek(it.trek, it.summary()) } }
    }
    return preview ?: trek
}

/** The mark on the climb. It follows a finger, and once that has left, it goes to the place the words are about. */
@Composable
private fun rememberGlide(way: TrekWay?, marks: TrekMarks, hasAnimations: Boolean): PlaceGlide {
    fun chosen() = marks.place?.let { way?.climb?.getOrNull(it) }?.let { way?.part(it.meters) }
    val glide = remember(way) { PlaceGlide(chosen()) }
    LaunchedEffect(glide, hasAnimations) {
        glide.follow(hasAnimations, isHeld = { marks.slide != null }) { marks.slide ?: chosen() }
    }
    return glide
}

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

/** Where a kilometre begins and ends on the way. */
private fun TrekWay.partOf(kilometer: Int?): ClosedFloatingPointRange<Float>? {
    val chosen = kilometer?.let(kilometers::getOrNull) ?: return null
    return part(chosen.from)..part(chosen.to)
}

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
        val isElsewhere = place.height > 0f && place.position != SheetStop.Middle.position
        if (isElsewhere) place.moveTo(SheetStop.Middle, animate = hasAnimations)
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

    // It offers only a stop where the sheet does not already stand.
    fun action(name: String, stop: SheetStop) = CustomAccessibilityAction(name) {
        move(stop)
        true
    }.takeIf { place.stop != stop }
    val details = stringResource(R.string.details)
    val moreMap = stringResource(R.string.more_map)
    val moreDetails = stringResource(R.string.more_details)
    Box(
        Modifier.align(Alignment.CenterHorizontally).width(120.dp).height(20.dp)
            .clickable(interactionSource = null, indication = null) { move(place.next) }
            .semantics {
                contentDescription = details
                customActions = listOfNotNull(action(moreMap, SheetStop.Low), action(moreDetails, SheetStop.High))
            },
        Alignment.Center,
    ) { Box(Modifier.size(40.dp, 5.dp).background(color.copy(alpha = 0.55f), CircleShape)) }
}

private const val GPX_KEEP_MILLIS = 60 * 60 * 1000L

private suspend fun Context.shareGpx(name: String, text: String) {
    val safeName = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "trek" }
    val file = withContext(Dispatchers.IO) { writeGpx(safeName, text) } ?: return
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

/** Writes the file for another app, and deletes old ones. Null if it cannot be written. Blocks while it works. */
private fun Context.writeGpx(name: String, text: String): File? {
    try {
        val folder = File(cacheDir, "gpx")
        if (!folder.exists() && !folder.mkdirs()) return null
        val now = System.currentTimeMillis()
        folder.listFiles()?.filter { it.lastModified() < now - GPX_KEEP_MILLIS }?.forEach { it.delete() }
        val file = File(folder, "$name-$now.gpx")
        if (!file.canonicalPath.startsWith(folder.canonicalPath + File.separator)) return null
        file.writeText(text)
        return file
    } catch (_: IOException) {
        return null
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
