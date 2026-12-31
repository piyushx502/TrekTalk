package com.trektalk.maps.view.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.maps.R
import com.trektalk.maps.view.components.AreaCard
import com.trektalk.maps.view.components.DeleteAreaSheet
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel

private val LeastForButton = 400.dp

@Composable
internal fun OfflineMapsRoute(viewModel: OfflineMapsViewModel, onAdd: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OfflineMapsScreen(state, onAdd = onAdd, onResume = viewModel::resume, onDelete = viewModel::delete)
}

@Composable
internal fun OfflineMapsScreen(
    state: OfflineMapsState, onAdd: () -> Unit, onResume: (Area) -> Unit, onDelete: (Area) -> Unit,
) {
    val areas = state.areas
    val list = rememberLazyListState()
    // Only its number, so that the question is still there after the phone was turned.
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val add = @Composable {
        PillButton(stringResource(R.string.add_area), onAdd, Modifier.fillMaxWidth(), DesignR.drawable.ic_add)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a phone on its side, a button that stands still would hide every area but one.
        val hasRoom = maxHeight - tabRoom() >= LeastForButton
        CardPage(
            stringResource(DesignR.string.offline_maps), hasBack = true, list = list,
            below = if (hasRoom && !areas.isNullOrEmpty()) add else null,
        ) {
            if (areas == null) {
                item("loading") { LoadingState(Modifier.fillParentMaxSize()) }
            } else if (areas.isEmpty()) {
                item("empty") { NoAreas(onAdd) }
            } else {
                plain("total") { Total(areas) }
                if (!hasRoom) plain("add") { add() }
                areas.forEach { area ->
                    card(list, "area-${area.id}", padding = PaddingValues(Space.m), glides = true) {
                        AreaCard(area, onResume = { onResume(area) }, onDelete = { deleting = area.id })
                    }
                }
                plain("credits", glides = true) { Credits(Modifier.padding(vertical = Space.s)) }
            }
        }
    }
    areas?.firstOrNull { it.id == deleting }?.let { area ->
        DeleteAreaSheet(area, onDelete = { onDelete(area) }, onClose = { deleting = null })
    }
}

/** Where the maps come from. It must always be named. */
@Composable
internal fun Credits(modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = QuietText(
    stringResource(R.string.map_credits), modifier.fillMaxWidth(), textAlign = align,
)

@ScreenPreviews
@Composable
private fun OfflineMapsPreview() = TrekTalkTheme {
    val areas = AreaState.entries.mapIndexed { index, state ->
        Area(index + 1L, "Kedarkantha ${index + 1}", state, percent = 46, bytes = 17_000_000)
    }
    OfflineMapsScreen(OfflineMapsState(areas), onAdd = {}, onResume = {}, onDelete = {})
}

@ScreenPreviews
@Composable
private fun NoAreasPreview() = TrekTalkTheme {
    OfflineMapsScreen(OfflineMapsState(emptyList()), onAdd = {}, onResume = {}, onDelete = {})
}

/** How many areas there are, and how much room they take on the phone. */
@Composable
private fun Total(areas: List<Area>) {
    val count = pluralStringResource(R.plurals.maps_area_count, areas.size, areas.size)
    val total = stringResource(R.string.maps_area_total, count, formatMegabytes(areas.sumOf { it.bytes }))
    NameAndFigure(stringResource(R.string.maps_on_this_phone), total)
}

/** In the middle of the page. It scrolls if it is higher than that. */
@Composable
private fun LazyItemScope.NoAreas(onAdd: () -> Unit) = Box(contentAlignment = Alignment.Center) {
    Spacer(Modifier.fillParentMaxHeight())
    EmptyWords(EmptyLand.Framed, stringResource(R.string.no_areas_title), stringResource(R.string.no_areas_text)) {
        PillButton(stringResource(R.string.add_area), onAdd, icon = DesignR.drawable.ic_add)
        Credits(Modifier.padding(top = Space.xl), TextAlign.Center)
    }
}
