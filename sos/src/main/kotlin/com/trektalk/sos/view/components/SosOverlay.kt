package com.trektalk.sos.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.view.screens.AlertScreen
import com.trektalk.sos.view.screens.OwnSosRoute

/** Shown over every tab: this phone's own SOS, and the SOS of others. */
@Composable
fun SosOverlay(viewModel: SosViewModel, onShowMap: (Place) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state.own?.let { own ->
        RecordDuringSos(own.sosId, onRecord = viewModel::record)
        if (state.isOwnShown) OwnSosRoute(viewModel, state, own)
    }
    state.shownAlert?.let { alert ->
        AlertScreen(
            state,
            alert,
            onSeen = { viewModel.seen(alert) },
            onHide = { viewModel.open(null) },
            onShowMap = { place ->
                viewModel.open(null)
                onShowMap(place)
            },
        )
    }
}

/** An SOS also records a trek, so that the phone keeps its position and its connection with the screen off. */
@Composable
private fun RecordDuringSos(sosId: Long, onRecord: () -> Unit) {
    val context = LocalContext.current
    fun record() {
        if (context.hasPreciseLocation()) onRecord()
    }
    LaunchedEffect(sosId) { record() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { record() }
}
