package com.trektalk.squad.view.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.hasPermission
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.Space
import com.trektalk.squad.R

/** Whether this phone may listen. If not, [isAllowed] is false and opens a sheet that explains it. */
internal class Microphone(val isAllowed: () -> Boolean)

/**
 * For live talk and for voice messages. Nothing starts by itself after the answer, because the finger is no longer on
 * the button by then.
 */
@Composable
internal fun rememberMicrophone(sosButton: @Composable (Modifier) -> Unit, onRefused: () -> Unit): Microphone {
    val context = LocalContext.current
    val refused by rememberUpdatedState(onRefused)
    var isAsking by rememberSaveable { mutableStateOf(false) }
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        isRefused = !it
        if (!it) refused()
    }
    if (isAsking) {
        PageSheet(stringResource(R.string.squad_microphone_title), { isAsking = false }, sosButton) { close ->
            // It may have been allowed in Android's settings meanwhile.
            LifecycleResumeEffect(Unit) {
                if (context.hasPermission(Manifest.permission.RECORD_AUDIO)) close { }
                onPauseOrDispose { }
            }
            MicrophoneContent(
                isRefused,
                onAllow = {
                    close {
                        if (isRefused) context.openAppSettings() else request.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onCancel = { close { } },
            )
        }
    }
    return remember(context) {
        Microphone {
            context.hasPermission(Manifest.permission.RECORD_AUDIO).also {
                // A sheet that opens over a held SOS button could take the finger away from it.
                if (!it && !SosTouch.isHeld) isAsking = true
            }
        }
    }
}

/** Why the microphone is needed. Android asks after that, or its settings open if it no longer does. */
@Composable
internal fun MicrophoneContent(isRefused: Boolean, onAllow: () -> Unit, onCancel: () -> Unit) {
    SheetText(
        stringResource(if (isRefused) R.string.squad_microphone_refused else R.string.squad_microphone_text),
        Modifier.padding(top = Space.s),
    )
    Answers(
        Answer(stringResource(DesignR.string.cancel), onClick = onCancel),
        Answer(
            stringResource(if (isRefused) DesignR.string.open_settings else DesignR.string.allow), onClick = onAllow,
        ),
        Modifier.padding(top = Space.l),
    )
}
