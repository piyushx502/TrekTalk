package com.trektalk.maps.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.maps.R
import com.trektalk.maps.view.components.AreaRow
import com.trektalk.maps.view.components.DeleteAreaDialog
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.presentation.maps.OfflineMapsState
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel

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
    Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
        Text(
            stringResource(DesignR.string.offline_maps), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyColumn(Modifier.weight(1f)) {
            if (areas?.isEmpty() == true) {
                item {
                    Text(stringResource(R.string.no_areas), Modifier.padding(16.dp))
                }
            }
            items(areas.orEmpty(), key = { it.id }) { area ->
                AreaRow(area, onResume = { onResume(area) }, onDelete = { deleting = area })
                HorizontalDivider()
            }
        }
        Text(
            stringResource(R.string.map_credits), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(16.dp),
        )
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.add_area))
        }
    }
    deleting?.let { area ->
        DeleteAreaDialog(area, onDelete = { onDelete(area) }, onClose = { deleting = null })
    }
}
