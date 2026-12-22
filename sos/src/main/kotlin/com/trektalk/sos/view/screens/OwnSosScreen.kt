package com.trektalk.sos.view.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.agoText
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import com.trektalk.sos.view.components.FullScreen
import com.trektalk.sos.view.components.RedOutlinedButton
import com.trektalk.sos.view.components.WhiteButton
import com.trektalk.sos.view.util.clockTime
import com.trektalk.sos.view.util.coordinates
import com.trektalk.sos.view.util.openDialler
import com.trektalk.sos.view.util.openMessage

@Composable
internal fun OwnSosRoute(viewModel: SosViewModel, state: SosState, sos: OwnSos) {
    val context = LocalContext.current
    var mayLocate by remember { mutableStateOf(context.hasPreciseLocation()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mayLocate = context.hasPreciseLocation() }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mayLocate = context.hasPreciseLocation()
        if (mayLocate) viewModel.record()
    }
    OwnSosScreen(
        state,
        sos,
        mayLocate,
        onCall = context::openDialler,
        onText = { context.openMessage(state.emergencyNumber, state.whereabouts.position, state.whereabouts.now) },
        onAllowLocation = {
            request.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        },
        onHide = viewModel::hideOwn,
        onEnd = viewModel::end,
    )
}

@Composable
internal fun OwnSosScreen(
    state: SosState,
    sos: OwnSos,
    mayLocate: Boolean,
    onCall: () -> Unit,
    onText: () -> Unit,
    onAllowLocation: () -> Unit,
    onHide: () -> Unit,
    onEnd: () -> Unit,
) {
    var ending by rememberSaveable { mutableStateOf(false) }
    FullScreen(onDismiss = onHide) {
        Text(stringResource(R.string.sos_is_on), style = MaterialTheme.typography.titleMedium)
        WhoKnows(state)
        sos.sentAt?.takeIf { state.isSent }?.let {
            Text(stringResource(R.string.last_sent, LocalContext.current.clockTime(it)))
        }
        CallForHelp(isMain = state.shouldCallInstead, onCall, onText)
        HorizontalDivider(color = Color.White.copy(alpha = 0.5f))
        OwnPosition(state.whereabouts)
        if (!mayLocate) {
            Text(stringResource(R.string.sos_no_permission))
            WhiteButton(onClick = onAllowLocation) { Text(stringResource(DesignR.string.allow)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RedOutlinedButton(onClick = onHide, Modifier.weight(1f)) {
                Text(stringResource(R.string.back_to_app))
            }
            RedOutlinedButton(onClick = { ending = true }, Modifier.weight(1f)) {
                Text(stringResource(R.string.i_am_safe))
            }
        }
    }
    if (ending) SafeQuestion(onConfirm = onEnd, onClose = { ending = false })
}

/** Who has seen the SOS, or how far it got. */
@Composable
private fun WhoKnows(state: SosState) {
    if (state.answers.isNotEmpty()) {
        val someone = stringResource(DesignR.string.someone)
        for (answer in state.answers) {
            Text(
                stringResource(R.string.has_seen_it, answer.name ?: someone),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    } else {
        Text(
            stringResource(
                when {
                    state.roomId == null -> R.string.sos_no_squad
                    state.isSent -> R.string.sos_sent
                    else -> R.string.sos_not_sent
                },
            ),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CallForHelp(isMain: Boolean, onCall: () -> Unit, onText: () -> Unit) {
    val height = if (isMain) 112.dp else 56.dp
    val style = if (isMain) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium
    WhiteButton(onClick = onCall, Modifier.heightIn(min = height)) {
        Text(stringResource(R.string.call_112), style = style)
    }
    WhiteButton(onClick = onText, Modifier.heightIn(min = height)) {
        Text(stringResource(R.string.text_contact), style = style, textAlign = TextAlign.Center)
    }
    Text(stringResource(R.string.not_emergency_services))
}

@Composable
private fun OwnPosition(whereabouts: Whereabouts) {
    val point = whereabouts.position
    if (point != null) {
        val place = coordinates(point.latitude, point.longitude)
        Text(stringResource(R.string.your_position, place, agoText(whereabouts.now - point.time / 1000)))
    } else {
        Text(stringResource(R.string.no_position_yet))
    }
}

@Composable
private fun SafeQuestion(onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.safe_question)) },
        text = { Text(stringResource(R.string.safe_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onConfirm()
                },
            ) { Text(stringResource(R.string.i_am_safe)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.keep_sos)) } },
    )
}
