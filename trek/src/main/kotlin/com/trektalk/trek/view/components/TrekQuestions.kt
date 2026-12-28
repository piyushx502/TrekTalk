package com.trektalk.trek.view.components

import android.content.Intent
import android.location.LocationManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.openSettings
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.R
import kotlinx.coroutines.delay

/**
 * A second tap on a button that is gone is over by then, whatever the phone's animation speed is. What stands at its
 * place now takes no touch before.
 */
internal const val SECOND_TAP_MILLIS = 700L

/**
 * Asks before the trek with the id [asked] is finished. The question belongs to this trek alone, and goes away when it
 * is no longer recorded. It goes away for an SOS too, because a trek cannot be finished during one.
 */
@Composable
internal fun FinishSheet(
    asked: Long?, state: TrekState, sosButton: @Composable (Modifier) -> Unit, onFinish: () -> Unit,
    onClose: () -> Unit,
) {
    if (asked == null) return
    val mayFinish = state.isRecording && state.current?.trek?.id == asked && !state.isSosActive
    // While the SOS button in the sheet is held, only the SOS itself takes the sheet away.
    val isOpen = keptDuringSos(mayFinish) && !state.isSosActive
    if (!isOpen) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val mayStill by rememberUpdatedState(mayFinish)
    val haptics = LocalHapticFeedback.current
    PageSheet(stringResource(R.string.finish_question), onClose, sosButton) { close ->
        var isReady by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(SECOND_TAP_MILLIS)
            isReady = true
        }
        FinishContent(
            onFinish = {
                if (isReady) {
                    close {
                        if (mayStill) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onFinish()
                        }
                    }
                }
            },
            onKeep = { close { } },
        )
    }
}

/** The two modes for the running trek. It has a sheet of its own, so that the one below never changes its height. */
@Composable
internal fun ModeSheet(
    isAsked: Boolean, state: TrekState, sosButton: @Composable (Modifier) -> Unit, onChange: (TrackingMode) -> Unit,
    onClose: () -> Unit,
) {
    if (!isAsked) return
    val trek = state.current?.trek
    val mayChange = state.isRecording && trek != null && !state.isSosActive
    // While the SOS button in the sheet is held, only the SOS itself takes the sheet away.
    if (trek == null || !keptDuringSos(mayChange) || state.isSosActive) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    PageSheet(stringResource(R.string.change_mode), onClose, sosButton) { close ->
        // The tick moves at once, and the trek follows when the sheet is gone.
        var chosen by remember { mutableStateOf(trek.mode) }
        ModeChoice(chosen, { mode ->
            chosen = mode
            close { onChange(mode) }
        })
    }
}

/** What stands below the question. */
@Composable
internal fun FinishContent(onFinish: () -> Unit, onKeep: () -> Unit) = Answers(
    stringResource(R.string.finish_text), stringResource(R.string.finish_trek), stringResource(R.string.keep_recording),
    onFinish, onKeep,
)

/** Says that no trek can start without location. It goes away when location is on, and for an SOS. */
@Composable
internal fun LocationOffSheet(
    isAsked: Boolean, isSosActive: Boolean, sosButton: @Composable (Modifier) -> Unit, onClose: () -> Unit,
) {
    if (!isAsked) return
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (context.getSystemService(LocationManager::class.java).isLocationEnabled) onClose()
    }
    if (isSosActive) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    PageSheet(stringResource(R.string.location_off_title), onClose, sosButton) { close ->
        LocationOffContent(
            onSettings = { close { context.openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } },
            onCancel = { close { } },
        )
    }
}

@Composable
internal fun LocationOffContent(onSettings: () -> Unit, onCancel: () -> Unit) = Answers(
    stringResource(R.string.location_off_text), stringResource(DesignR.string.open_settings),
    stringResource(DesignR.string.cancel), onSettings, onCancel,
)

/** The answer that changes nothing stands last. The pills stand below each other where they have no room. */
@Composable
private fun Answers(
    text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
    Text(
        text, Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s, bottom = Space.s),
        LocalPageColors.current.quiet, style = MaterialTheme.typography.bodyLarge,
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m), Arrangement.spacedBy(Space.m)) {
        PillButton(confirm, onConfirm, Modifier.weight(1f))
        PillButton(dismiss, onDismiss, Modifier.weight(1f), isQuiet = true)
    }
}
