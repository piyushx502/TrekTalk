package com.trektalk.sos.view.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Question
import com.trektalk.design.components.agoText
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.SosEdge
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import com.trektalk.sos.view.components.Fact
import com.trektalk.sos.view.components.FactRow
import com.trektalk.sos.view.components.FullScreen
import com.trektalk.sos.view.components.HugeButton
import com.trektalk.sos.view.components.KeyPair
import com.trektalk.sos.view.components.OLD_SECONDS
import com.trektalk.sos.view.components.PlaceFact
import com.trektalk.sos.view.components.RedPage
import com.trektalk.sos.view.components.RedParts
import com.trektalk.sos.view.components.Room
import com.trektalk.sos.view.components.SosKey
import com.trektalk.sos.view.components.SosNotice
import com.trektalk.sos.view.components.largeDigits
import com.trektalk.sos.view.util.clockTime
import com.trektalk.sos.view.util.coordinates
import com.trektalk.sos.view.util.openDialler
import com.trektalk.sos.view.util.openMessage

@Composable
internal fun OwnSosRoute(viewModel: SosViewModel, allState: State<SosState>) {
    val state by allState
    val sos = state.own ?: return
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
    FullScreen(
        title = stringResource(R.string.sos_is_on),
        onDismiss = onHide,
        parts = ownParts(state, sos, mayLocate, onCall, onText, onAllowLocation, onHide, onEnd = { ending = true }),
    )
    if (ending) {
        Question(
            title = stringResource(R.string.safe_question),
            text = stringResource(R.string.safe_text),
            confirm = stringResource(R.string.i_am_safe),
            dismiss = stringResource(R.string.keep_sos),
            onConfirm = onEnd,
            onClose = { ending = false },
        )
    }
}

/** The same without a window of its own, for previews. */
@Composable
internal fun OwnSosPage(
    state: SosState,
    sos: OwnSos,
    mayLocate: Boolean,
    onCall: () -> Unit,
    onText: () -> Unit,
    onAllowLocation: () -> Unit,
    onHide: () -> Unit,
    onEnd: () -> Unit,
) = RedPage(
    title = stringResource(R.string.sos_is_on),
    parts = ownParts(state, sos, mayLocate, onCall, onText, onAllowLocation, onHide, onEnd),
)

private fun ownParts(
    state: SosState,
    sos: OwnSos,
    mayLocate: Boolean,
    onCall: () -> Unit,
    onText: () -> Unit,
    onAllowLocation: () -> Unit,
    onHide: () -> Unit,
    onEnd: () -> Unit,
): RedParts {
    val leave: @Composable () -> Unit = {
        KeyPair(
            { SosKey(stringResource(R.string.back_to_app), onHide, it) },
            // Square, like every key that ends something.
            { SosKey(stringResource(R.string.i_am_safe), onEnd, it, shape = KeyShape.Stop) },
        )
    }
    return RedParts(
        status = { OwnStatus(state) },
        facts = { room ->
            // Before the facts, because something can be done about it.
            if (!mayLocate) {
                SosNotice(stringResource(R.string.sos_no_permission), DesignR.drawable.ic_location_off) {
                    SosKey(stringResource(DesignR.string.allow), onAllowLocation)
                }
            }
            if (room == Room.Low) {
                TextKey(isHuge = false, onText)
                Disclaimer()
            }
            OwnFacts(state, sos)
            if (room == Room.Low) leave()
        },
        actions = { room ->
            // Above Call 112, so that both can grow upwards. Below it, a tap at that moment would hit the wrong one.
            TextKey(isHuge = state.shouldCallInstead && room != Room.Beside, onText)
            Disclaimer()
        },
        call = {
            // The largest thing on the screen if the SOS does not get through.
            val isHuge = state.shouldCallInstead
            val type = MaterialTheme.typography
            SosKey(
                stringResource(R.string.call_112), onCall, isMain = true, icon = DesignR.drawable.ic_call,
                height = if (isHuge) HugeButton else TouchSize.mainButton,
                style = if (isHuge) type.displaySmall else type.titleLarge,
            )
        },
        below = { leave() },
    )
}

@Composable
private fun TextKey(isHuge: Boolean, onText: () -> Unit) {
    val type = MaterialTheme.typography
    SosKey(
        stringResource(R.string.text_contact), onText, icon = DesignR.drawable.ic_sms,
        height = if (isHuge) 88.dp else TouchSize.button,
        style = if (isHuge) type.titleLarge else type.labelLarge,
    )
}

@Composable
private fun Disclaimer() =
    Text(stringResource(R.string.not_emergency_services), style = MaterialTheme.typography.bodyLarge)

/** White as long as nobody can have received it. Red like the rest as soon as it was sent. */
@Composable
private fun OwnStatus(state: SosState) {
    val isReceived = state.answers.isNotEmpty() || (state.roomId != null && state.isSent)
    val color = if (isReceived) Color.White else SosEdge
    Column(
        Modifier.fillMaxWidth().background(if (isReceived) SosRed else Color.White)
            .padding(horizontal = Space.l, vertical = Space.m),
    ) {
        Row(Modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
            val icon = if (state.answers.isNotEmpty()) DesignR.drawable.ic_check else DesignR.drawable.ic_warning
            Icon(painterResource(icon), null, Modifier.size(28.dp), tint = color)
            Text(
                stringResource(R.string.sos_is_on), Modifier.semantics { heading() }, color,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        CompositionLocalProvider(LocalContentColor provides color) { WhoKnows(state) }
    }
}

/**
 * Who has seen the SOS, or how far it got. Only this is read out at once when it changes, never a time or an age. The
 * first line stays the same text in every state, so that a change is always announced.
 */
@Composable
private fun WhoKnows(state: SosState) {
    // On the texts themselves, because a change is announced only from there.
    val spoken = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
    val type = MaterialTheme.typography
    val someone = stringResource(DesignR.string.someone)
    val lines = if (state.answers.isNotEmpty()) {
        state.answers.map { stringResource(R.string.has_seen_it, it.name ?: someone) }
    } else {
        listOf(
            stringResource(
                when {
                    state.roomId == null -> R.string.sos_no_squad
                    state.isSent -> R.string.sos_sent
                    else -> R.string.sos_not_sent
                },
            ),
        )
    }
    val style = when {
        lines.size > 2 -> type.headlineSmall
        state.roomId == null || lines.size == 2 -> type.displaySmall
        else -> type.displayMedium
    }
    for (line in lines) Text(line, spoken, style = style.copy(lineBreak = LineBreak.Heading))
}

/** The position comes first, because it may have to be read out to 112. */
@Composable
private fun OwnFacts(state: SosState, sos: OwnSos) {
    val now = state.whereabouts.now
    val point = state.whereabouts.position
    if (point != null) {
        PlaceFact(
            coordinates(point.latitude, point.longitude), stringResource(R.string.your_position_label),
            MaterialTheme.typography.displayMedium,
        )
    } else {
        Text(stringResource(R.string.no_position_yet), style = MaterialTheme.typography.titleLarge)
    }
    FactRow {
        if (point != null) {
            val age = now - point.time / 1000
            Fact(largeDigits(agoText(age)), stringResource(R.string.position_updated_label), isOld = age >= OLD_SECONDS)
        }
        sos.sentAt?.takeIf { state.isSent }?.let {
            Fact(largeDigits(LocalContext.current.clockTime(it)), stringResource(R.string.last_sent_label))
        }
    }
}
