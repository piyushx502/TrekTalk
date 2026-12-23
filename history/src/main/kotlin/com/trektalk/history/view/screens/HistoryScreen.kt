package com.trektalk.history.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.EmptyState
import com.trektalk.design.components.LoadingState
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.ScreenTitle
import com.trektalk.design.components.SectionTitle
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.history.R
import com.trektalk.history.view.components.HourScale
import com.trektalk.history.view.components.TrekRow
import com.trektalk.history.view.components.byMonth
import com.trektalk.history.view.components.dayColumn
import com.trektalk.history.view.components.hourRuler
import com.trektalk.history.view.components.rememberEntrance
import com.trektalk.history.view.components.text
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.HistoryViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HistoryRoute(onOpen: (Long) -> Unit, viewModel: HistoryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryScreen(state, onOpen)
}

@Composable
fun HistoryScreen(state: HistoryState, onOpen: (Long) -> Unit) {
    val treks = state.treks
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenTitle(stringResource(R.string.history_title), Modifier.widthIn(max = MaxWidth.list))
        when {
            treks == null -> LoadingState(Modifier.aboveTabs())
            treks.isEmpty() ->
                EmptyState(stringResource(R.string.history_empty), DesignR.drawable.ic_history, Modifier.aboveTabs())
            else -> TrekLog(treks, onOpen)
        }
    }
}

/** Every trek stands below the same ruler of hours, so that long and short ones are told apart at a glance. */
@Composable
private fun TrekLog(treks: List<Trek>, onOpen: (Long) -> Unit) {
    val months = remember(treks) { byMonth(treks) }
    val ruler = remember(treks) { hourRuler(treks) }
    val dayColumn = dayColumn()
    val entrance = rememberEntrance()
    HourScale(
        ruler,
        Modifier.widthIn(max = MaxWidth.list).padding(start = Space.l + (dayColumn ?: 0.dp), end = Space.l),
    )
    // The list is as wide as the screen, so that it can also be scrolled beside the rows.
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl + tabRoom()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var place = 0
        months.forEach { (month, inMonth) ->
            item(key = month.toString(), contentType = "month") {
                SectionTitle(
                    month.text(),
                    Modifier.animateItem().widthIn(max = MaxWidth.list).fillMaxWidth()
                        .padding(start = Space.l, end = Space.l, top = Space.xl, bottom = Space.xs),
                )
            }
            val first = place
            place += inMonth.size
            itemsIndexed(inMonth, key = { _, trek -> trek.id }, contentType = { _, _ -> "trek" }) { index, trek ->
                TrekRow(
                    trek, ruler, dayColumn, entered = { entrance.part(first + index) }, onOpen = { onOpen(trek.id) },
                    Modifier.animateItem().widthIn(max = MaxWidth.list),
                )
            }
        }
    }
}

@ScreenPreviews
@Composable
private fun HistoryPreview() = TrekTalkTheme {
    val treks = List(4) {
        val start = 1_790_000_000_000 - it * 900_000_000L
        Trek(it + 1L, start, start + (it + 1) * 4_461_000L, TrackingMode.Endurance)
    }
    Surface { HistoryScreen(HistoryState(treks), onOpen = {}) }
}

@ScreenPreviews
@Composable
private fun EmptyHistoryPreview() = TrekTalkTheme {
    Surface { HistoryScreen(HistoryState(emptyList()), onOpen = {}) }
}
