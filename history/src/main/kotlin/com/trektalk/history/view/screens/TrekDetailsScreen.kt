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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.MapRoom
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.TrackMap
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.R
import com.trektalk.history.view.components.ClimbView
import com.trektalk.history.view.components.DRAW_MILLIS
import com.trektalk.history.view.components.MapTop
import com.trektalk.history.view.components.SheetRadius
import com.trektalk.history.view.components.TrekFacts
import com.trektalk.history.view.components.TrekHead
import com.trektalk.history.view.components.TrekPage
import com.trektalk.history.view.components.soft
import com.trektalk.history.view.components.text
import com.trektalk.shared.domain.trek.ClimbPoint
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.domain.trek.summary
import com.trektalk.shared.presentation.history.TrekDetailsEffect
import com.trektalk.shared.presentation.history.TrekDetailsState
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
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

/** The drawing waits no longer than this for a map that is slow to load. */
private const val MAP_WAIT_MILLIS = 1_500L
private val ClimbHeight = 104.dp

@Composable
fun TrekDetailsScreen(
    state: TrekDetailsState, onExport: () -> Unit, background: CoroutineContext = Dispatchers.Default,
    from: Rect? = null, part: () -> Float = { 1f },
) {
    val view = state.view
    val trek = remember(state) { state.preview ?: view?.let { FinishedTrek(it.trek, it.summary()) } }
    val points = view?.points
    val climb = rememberClimb(points, background)
    val route = remember(points) { points.orEmpty().map { MapPoint(it.latitude, it.longitude) } }
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val place = remember(climb, chosen) {
        chosen?.let { climb?.getOrNull(it) }?.let { MapPoint(it.latitude, it.longitude) }
    }
    var isMapShown by remember { mutableStateOf(false) }
    val loaded by animateFloatAsState(if (isMapShown) 1f else 0f, tween(300), label = "map")

    // Only once for each trek that is opened. Turning the phone shows all of it at once.
    var wasDrawn by rememberSaveable { mutableStateOf(false) }
    val drawing = remember { Animatable(if (wasDrawn) 1f else 0f) }
    val scope = rememberCoroutineScope()
    val isReady by rememberUpdatedState(isMapShown && climb != null)
    val at by rememberUpdatedState(part)
    LaunchedEffect(Unit) {
        if (wasDrawn) return@LaunchedEffect
        snapshotFlow { at() }.first { it >= 1f }
        withTimeoutOrNull(MAP_WAIT_MILLIS) { snapshotFlow { isReady }.first { it } }
        wasDrawn = true
        if (drawing.value < 1f) drawing.animateTo(1f, tween(DRAW_MILLIS, easing = LinearEasing))
    }
    val drawn = { soft(drawing.value) }
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    CompositionLocalProvider(LocalContentColor provides LocalPageColors.current.content) {
        TrekPage(
            trek, from, part, loaded = { loaded },
            map = { covered ->
                if (points != null) {
                    TrackMap(
                        route, followPosition = false, Modifier.fillMaxSize(), chosen = place,
                        trail = MapColors.PastTrail, room = MapRoom(MapTop, covered), drawn = drawn,
                        onShown = { isMapShown = true }, canMove = true,
                    )
                }
            },
            sheet = { isBeside ->
                Sheet(isBeside, actions = { if (!points.isNullOrEmpty()) ExportKey(onExport) }) {
                    if (trek == null) {
                        LoadingState(Modifier.height(ClimbHeight))
                    } else {
                        TrekHead(trek, isNarrow = isBeside)
                        TrekFacts(trek)
                        Climb(
                            climb, trek.summary?.elevationGainMeters != null, chosen, drawn,
                            onChoose = {
                                chosen = it
                                if (drawing.value < 1f) scope.launch { drawing.snapTo(1f) }
                            },
                        )
                    }
                }
            },
            back = {
                PillSign(
                    DesignR.drawable.ic_back, stringResource(DesignR.string.back),
                    onClick = { dispatcher?.onBackPressed() },
                )
            },
        )
    }
}

/** Null until it is known. A long trek has thousands of points, so it is worked out in the [background]. */
@Composable
private fun rememberClimb(points: List<TrackPoint>?, background: CoroutineContext): List<ClimbPoint>? {
    val climb by produceState<List<ClimbPoint>?>(null, points) {
        if (points != null) value = withContext(background) { climb(points) }
    }
    return climb
}

/** The [actions] always stay in sight. What is above them scrolls if it is too long. */
@Composable
private fun Sheet(
    isBeside: Boolean, actions: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val page = LocalPageColors.current
    val shape = if (isBeside) {
        RoundedCornerShape(topStart = SheetRadius, bottomStart = SheetRadius)
    } else {
        RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
    }
    Column(
        Modifier.fillMaxWidth().then(if (isBeside) Modifier.fillMaxHeight() else Modifier)
            .background(page.ground, shape).padding(top = Space.l).aboveTabs(),
    ) {
        Column(
            Modifier.weight(1f, fill = isBeside).scrollsVisibly(page.quiet).padding(horizontal = Space.l),
            Arrangement.spacedBy(Space.m), content = content,
        )
        Column(
            Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.m),
            horizontalAlignment = Alignment.CenterHorizontally, content = actions,
        )
    }
}

@Composable
private fun ExportKey(onExport: () -> Unit) = PillButton(
    stringResource(R.string.export_gpx), onExport, Modifier.widthIn(max = MaxWidth.action).fillMaxWidth(),
    icon = DesignR.drawable.ic_share,
)

/** Keeps its place until it is known, or the map would be resized when it comes. */
@Composable
private fun ColumnScope.Climb(
    climb: List<ClimbPoint>?, hasHeights: Boolean, chosen: Int?, drawn: () -> Float, onChoose: (Int) -> Unit,
) {
    if (climb?.isEmpty() ?: !hasHeights) return
    // The names of the highest and the lowest place grow with the text.
    val height = ClimbHeight + with(LocalDensity.current) { (MaterialTheme.typography.labelSmall.lineHeight).toDp() }
    if (climb == null) Spacer(Modifier.height(height)) else ClimbView(climb, chosen, onChoose, drawn, height)
    Text(
        chosen?.let { climb?.getOrNull(it) }?.text() ?: stringResource(R.string.slide_along),
        color = LocalPageColors.current.quiet, style = MaterialTheme.typography.bodySmall,
    )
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
