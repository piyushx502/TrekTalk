package com.trektalk.sos.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.view.screens.AlertScreen
import com.trektalk.sos.view.screens.OwnSosRoute

/** Shown over every tab: this phone's own SOS, and the SOS of others. */
@Composable
fun SosOverlay(viewModel: SosViewModel, onShowMap: (Place) -> Unit) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    // The state changes every second, because it has a clock. Only what is shown should follow it.
    val ownId by remember(state) { derivedStateOf { state.value.own?.sosId } }
    val isOwnShown by remember(state) { derivedStateOf { state.value.isOwnShown } }
    val shownAlert by remember(state) { derivedStateOf { state.value.shownAlert } }
    ownId?.let { FollowDuringSos(it, onFollow = viewModel::followPosition) }
    if (isOwnShown) OwnSosRoute(viewModel, state)
    shownAlert?.let { alert ->
        AlertRoute(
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

@Composable
private fun AlertRoute(
    state: State<SosState>, alert: SosAlert, onSeen: () -> Unit, onHide: () -> Unit, onShowMap: (Place) -> Unit,
) = AlertScreen(state.value, alert, onSeen, onHide, onShowMap)

/** So that the phone keeps its position and its connection with the screen off. */
@Composable
private fun FollowDuringSos(sosId: Long, onFollow: () -> Unit) {
    val context = LocalContext.current
    fun follow() {
        if (context.hasPreciseLocation()) onFollow()
    }
    LaunchedEffect(sosId) { follow() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { follow() }
}
