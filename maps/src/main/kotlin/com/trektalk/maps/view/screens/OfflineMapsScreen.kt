package com.trektalk.maps.view.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Deck
import com.trektalk.design.components.EmptyState
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.maps.R
import com.trektalk.maps.view.components.AreaRow
import com.trektalk.maps.view.components.DeleteAreaDialog
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel

private val LeastForDeck = 400.dp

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
    var deleting by remember { mutableStateOf<Area?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a phone on its side, a deck would hide every area but one.
        val hasDeck = maxHeight - tabRoom() >= LeastForDeck
        Column(
            if (hasDeck) Modifier else Modifier.aboveTabs(), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenTitle(
                stringResource(DesignR.string.offline_maps), Modifier.widthIn(max = MaxWidth.list),
                action = { if (!hasDeck) AddButton(onAdd, isWide = false) },
            )
            if (areas.isNullOrEmpty()) {
                if (areas == null) {
                    LoadingState(Modifier.weight(1f))
                } else {
                    EmptyState(stringResource(R.string.no_areas), DesignR.drawable.ic_map, Modifier.weight(1f))
                }
                Credits()
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    items(areas, key = { it.id }, contentType = { "area" }) { area ->
                        AreaRow(
                            area, onResume = { onResume(area) }, onDelete = { deleting = area },
                            Modifier.animateItem().widthIn(max = MaxWidth.list),
                        )
                    }
                    // In the list, so that the areas keep their room in a low window or with large text.
                    item(key = "credits", contentType = "credits") { Credits(Modifier.animateItem()) }
                }
            }
            if (hasDeck) {
                Deck {
                    AddButton(onAdd, isWide = true, Modifier.align(Alignment.CenterHorizontally).padding(Space.l))
                }
            }
        }
    }
    deleting?.let { area ->
        DeleteAreaDialog(area, onDelete = { onDelete(area) }, onClose = { deleting = null })
    }
}

@Composable
private fun AddButton(onAdd: () -> Unit, isWide: Boolean, modifier: Modifier = Modifier) =
    MainButton(stringResource(R.string.add_area), onAdd, modifier, icon = DesignR.drawable.ic_add, isWide = isWide)

@Composable
private fun Credits(modifier: Modifier = Modifier) = Text(
    stringResource(R.string.map_credits),
    modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
)

@ScreenPreviews
@Composable
private fun OfflineMapsPreview() = TrekTalkTheme {
    val areas = AreaState.entries.mapIndexed { index, state ->
        Area(index + 1L, "Kedarkantha ${index + 1}", state, percent = 46, bytes = 17_000_000)
    }
    Surface { OfflineMapsScreen(OfflineMapsState(areas), onAdd = {}, onResume = {}, onDelete = {}) }
}

@ScreenPreviews
@Composable
private fun NoAreasPreview() = TrekTalkTheme {
    Surface { OfflineMapsScreen(OfflineMapsState(emptyList()), onAdd = {}, onResume = {}, onDelete = {}) }
}
