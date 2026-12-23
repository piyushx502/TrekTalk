package com.trektalk.history.view.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.MapAndPanel
import com.trektalk.design.components.MapPoint
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.TrackMap
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.R
import com.trektalk.history.view.components.ClimbPanel
import com.trektalk.history.view.components.TrekFlow
import com.trektalk.history.view.components.TrekLine
import com.trektalk.history.view.components.TrekTable
import com.trektalk.history.view.components.aboutText
import com.trektalk.history.view.components.dateText
import com.trektalk.shared.domain.trek.ClimbPoint
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
import com.trektalk.shared.presentation.history.TrekDetailsEffect
import com.trektalk.shared.presentation.history.TrekDetailsState
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun TrekDetailsRoute(
    trekId: Long,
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
    TrekDetailsScreen(state, onExport = viewModel::export)
}

@Composable
fun TrekDetailsScreen(
    state: TrekDetailsState, onExport: () -> Unit, background: CoroutineContext = Dispatchers.Default,
) {
    val view = state.view
    if (view == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle("", hasBack = true)
            LoadingState(Modifier.aboveTabs())
        }
    } else {
        Details(view, onExport, rememberClimb(view.points, background))
    }
}

/** Null until it is known. A long trek has thousands of points, so it is worked out in the [background]. */
@Composable
private fun rememberClimb(points: List<TrackPoint>, background: CoroutineContext): List<ClimbPoint>? {
    val climb by produceState<List<ClimbPoint>?>(null, points) {
        value = withContext(background) { climb(points) }
    }
    return climb
}

/** With less room than this for each unit of text size, figures above the map would leave too little for the map. */
private val HeightForFigures = 540.dp
private val WidthForFigures = 340.dp

/** From here on there is room for a high climb and a high key. */
private val RoomForAll = 680.dp

private enum class Figures { Table, Line, OnDeck }

@Composable
private fun Details(view: TrekView, onExport: () -> Unit, climb: List<ClimbPoint>?) = BoxWithConstraints(
    Modifier.fillMaxSize(),
) {
    val fontScale = LocalDensity.current.fontScale
    val isBeside = isPanelBeside(maxWidth, maxHeight)
    val height = maxHeight - tabRoom()
    val figures = when {
        isBeside -> if (fontScale < 1.3f) Figures.Line else Figures.OnDeck
        height / fontScale < HeightForFigures || maxWidth / fontScale < WidthForFigures -> Figures.OnDeck
        else -> Figures.Table
    }
    val isHigh = height >= RoomForAll
    val chartHeight = when {
        isHigh -> 132.dp
        isBeside -> 72.dp
        else -> 88.dp
    }
    val route = remember(view.points) { view.points.map { MapPoint(it.latitude, it.longitude) } }
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val place = remember(climb, chosen) {
        chosen?.let { climb?.getOrNull(it) }?.let { MapPoint(it.latitude, it.longitude) }
    }
    Column {
        TrekHeader(view, figures)
        MapAndPanel(
            map = { TrackMap(route, followPosition = false, chosen = place) },
            panel = {
                if (figures == Figures.OnDeck) TrekFlow(view, LocalDeckColors.current.quietContent)
                if (climb != null) {
                    ClimbPanel(climb, chosen, onChoose = { chosen = it }, chartHeight)
                } else if (view.points.any { it.altitude != null }) {
                    // Keeps the place for a moment, or the map would be resized when the climb comes.
                    Spacer(Modifier.height(chartHeight))
                }
            },
            actions = {
                if (view.points.isNotEmpty()) {
                    MainButton(
                        stringResource(R.string.export_gpx), onExport, Modifier.align(Alignment.CenterHorizontally),
                        icon = DesignR.drawable.ic_share, isWide = isHigh,
                    )
                }
            },
        )
    }
}

/** A trek has no name but its day. When it began and how it was recorded stand below. */
@Composable
private fun TrekHeader(view: TrekView, figures: Figures) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        ScreenTitle(view.trek.dateText(), hasBack = true)
        val edges = Modifier.padding(horizontal = Space.l)
        Text(view.trek.aboutText(), edges, style = MaterialTheme.typography.titleSmall)
        if (figures == Figures.Table) TrekTable(view, edges.padding(top = Space.xs))
        Spacer(Modifier.height(if (figures == Figures.Line) Space.s else Space.m))
    }
    if (figures == Figures.Line) TrekLine(view, Modifier.padding(end = Space.l))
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
    Surface { TrekDetailsScreen(TrekDetailsState(TrekView(trek, points, TrackStats(8_430.0, 642.0))), onExport = {}) }
}
