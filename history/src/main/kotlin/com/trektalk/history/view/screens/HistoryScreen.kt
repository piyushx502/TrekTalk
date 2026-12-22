package com.trektalk.history.view.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.formatDuration
import com.trektalk.history.R
import com.trektalk.history.view.components.startText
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
    val treks = state.treks ?: return
    if (treks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.history_empty), textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(treks, key = { it.id }) { trek ->
            ListItem(
                headlineContent = { Text(trek.startText()) },
                supportingContent = { Text(formatDuration(trek.durationMillis)) },
                modifier = Modifier.clickable { onOpen(trek.id) },
            )
            HorizontalDivider()
        }
    }
}
