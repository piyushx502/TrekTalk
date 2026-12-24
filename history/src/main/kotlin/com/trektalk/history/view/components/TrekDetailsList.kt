package com.trektalk.history.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Fold
import com.trektalk.design.components.find
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.TrekWay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What is marked on the page of a trek: a place on the climb, or a kilometre. */
internal data class Marked(val place: Int? = null, val kilometer: Int? = null)

/** What a finger does on the details. */
internal class DetailsActions(
    val onPlace: (Int) -> Unit, val onSlide: (Float?) -> Unit, val onKilometer: (Int) -> Unit, val onExport: () -> Unit,
)

private const val CLIMB = "climb"
private const val KILOMETER = "kilometer"
internal const val KILOMETERS = "kilometers"
private val ClimbHeight = 112.dp

/** Beside the map, the sheet is so narrow that three tiles have no room beside each other. */
private val NarrowSheet = 340.dp

private val ClimbGap = 5.dp

/** So much of the climb must be there to choose a place on it. */
private const val LEAST_CLIMB = 0.75f

/** The rounded ground of the kilometres is so much larger than they are. */
private val CardEdge = 6.dp

internal fun kilometerKey(index: Int) = "$KILOMETER $index"

/**
 * Everything below the date of a trek. It folds like the cards of History, at the line above it and at the one above
 * the tabs. [drawn] is how much of the climb is there already.
 */
@Composable
internal fun TrekDetailsList(
    trek: FinishedTrek, view: TrekView?, way: TrekWay?, marked: () -> Marked, glide: PlaceGlide,
    actions: DetailsActions, folding: Folding, drawn: () -> Float, modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier) {
    val page = LocalPageColors.current
    val rows = trek.tiles(view, way).rows(LocalDensity.current.fontScale, isNarrow = maxWidth < NarrowSheet)
    LazyColumn(Modifier.fillMaxSize().drawBehind { drawCard(folding, page.card) }, folding.list) {
        rows.forEachIndexed { i, tiles ->
            folds(folding, "tiles $i", Space.s) { fold -> TileRow(tiles, fold) }
        }
        climb(way, marked, glide, actions, folding, drawn)
        kilometers(way, marked, actions, folding)
        if (view != null && view.points.isNotEmpty()) {
            folds(folding, "export", Space.l) { fold ->
                val unfold = rememberUnfold(folding, "export", Space.l, actions.onExport)
                ExportKey(unfold, fold)
            }
        }
    }
}

/** One part of the details with some [room] below it. */
private fun LazyListScope.folds(
    folding: Folding, key: String, room: Dp, type: String = key,
    content: @Composable LazyItemScope.(fold: () -> Fold?) -> Unit,
) = item(key, type) {
    val gap = with(LocalDensity.current) { room.toPx() }
    val fold = remember(folding, key, gap) { { folding.of(key, gap) } }
    Box(
        Modifier.padding(start = Space.l, end = Space.l, bottom = room),
    ) { content(fold) }
}

/** The first tap on something folded only brings it out. */
@Composable
private fun rememberUnfold(folding: Folding, key: String, room: Dp, onTap: () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val gap = with(LocalDensity.current) { room.toPx() }
    val running = remember { arrayOfNulls<Job>(1) }
    // A finger that goes on sliding does not begin again and again.
    return {
        if (running[0]?.isActive != true) running[0] = scope.launch { if (!folding.unfold(key, gap)) onTap() }
    }
}

private fun LazyListScope.climb(
    way: TrekWay?, marked: () -> Marked, glide: PlaceGlide, actions: DetailsActions, folding: Folding,
    drawn: () -> Float,
) {
    // Its place is kept until it is known, or everything below would jump.
    if (way == null) {
        item(CLIMB) { Spacer(Modifier.height(ClimbHeight)) }
        return
    }
    if (way.climb.size < 2) return
    folds(folding, CLIMB, ClimbGap) { fold ->
        val unfold = rememberUnfold(folding, CLIMB, ClimbGap) { }

        // Nobody can choose a place on a strip. It first comes out.
        fun isStrip() = (fold()?.left ?: 1f) < LEAST_CLIMB
        ClimbView(
            way.climb, way.slopes, marked().place, glide,
            onChoose = { if (isStrip()) unfold() else actions.onPlace(it) },
            onSlide = { if (it == null || !isStrip()) actions.onSlide(it) }, drawn,
            above = { folding.list.layoutInfo.find(CLIMB)?.offset?.toFloat()?.coerceAtLeast(0f) ?: 0f },
            height = ClimbHeight, modifier = Modifier.foldsFlat(fold),
        )
    }
    folds(folding, "steepness", 14.dp) { fold ->
        val names = listOf(R.string.flat, R.string.sloping, R.string.steep).map { stringResource(it) }
        ColorKey(names, LocalPageColors.current.steepness, Modifier.foldsWords(fold))
    }
}

private fun LazyListScope.kilometers(
    way: TrekWay?, marked: () -> Marked, actions: DetailsActions, folding: Folding,
) {
    val all = way?.kilometers?.takeIf { it.isNotEmpty() } ?: return
    folds(folding, KILOMETERS, Space.s + CardEdge) { fold ->
        Text(
            stringResource(R.string.each_kilometer),
            Modifier.padding(horizontal = Space.xs).foldsWords(fold).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
    }
    val fastest = (all.filter { it.isWhole }.ifEmpty { all })
        .map { it.millisPerKilometer }
        .filter { it.isFinite() && it > 0.0 }
        .minOrNull() ?: 0.0
    all.forEachIndexed { i, kilometer ->
        val key = kilometerKey(i)
        val room = if (i == all.lastIndex) CardEdge + Space.m else 0.dp
        folds(folding, key, room, KILOMETER) { fold ->
            val isChosen by remember(i, marked) { derivedStateOf { marked().kilometer == i } }
            KilometerRow(
                kilometer, barLength(kilometer, fastest), isChosen,
                onTap = rememberUnfold(folding, key, room) { actions.onKilometer(i) },
                onOpen = { actions.onKilometer(i) }, fold, Modifier.padding(horizontal = CardEdge),
            )
        }
    }
}

/** One rounded ground for all kilometres. It ends at the lines where they fold. */
private fun DrawScope.drawCard(
    folding: Folding, color: Color,
) {
    val info = folding.list.layoutInfo
    val rows = info.visibleItemsInfo.filter { it.contentType == KILOMETER }
    val first = rows.firstOrNull() ?: return
    val last = rows.last()
    val edge = CardEdge.toPx()
    val isEnd = info.visibleItemsInfo.any { it.index > last.index } || last.index == info.totalItemsCount - 1
    // Below the last one there is some room that is not part of the ground.
    val end = last.offset + last.size - if (isEnd) Space.m.toPx() else 0f
    val top = (first.offset - edge).coerceAtLeast(0f)
    val height = end.coerceAtMost(info.viewportEndOffset.toFloat()) - top
    if (height <= 0f) return
    val side = Space.l.toPx()
    drawRoundRect(
        color, Offset(side, top), Size((size.width - 2 * side).coerceAtLeast(0f), height),
        CornerRadius(minOf(24.dp.toPx(), height / 2)),
    )
}

/** Like a pill button, but it folds. */
@Composable
private fun ExportKey(onExport: () -> Unit, fold: () -> Fold?) {
    val page = LocalPageColors.current
    val touches = remember { MutableInteractionSource() }
    val isDown by touches.collectIsPressedAsState()
    FoldingBox(
        fold, { if (isDown) lerp(page.key, page.onKey, 0.14f) else page.key }, 28.dp,
        Modifier.fillMaxWidth().heightIn(min = TouchSize.button)
            .clickable(touches, indication = null, role = Role.Button, onClick = onExport),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = Space.xl, vertical = Space.s),
            Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
        ) {
            Icon(painterResource(DesignR.drawable.ic_share), null, Modifier.size(24.dp), tint = page.onKey)
            Text(stringResource(R.string.export_gpx), color = page.onKey, style = MaterialTheme.typography.labelLarge)
        }
    }
}
