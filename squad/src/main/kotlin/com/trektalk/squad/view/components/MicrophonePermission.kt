package com.trektalk.squad.view.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Question
import com.trektalk.design.components.hasPermission
import com.trektalk.design.components.openAppSettings
import com.trektalk.squad.R

/** Gives what the talk button does: [onStart], or a question first if the microphone is not allowed yet. */
@Composable
internal fun rememberTalkAction(onStart: () -> Unit, onRefused: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refused = !it
        if (!it) onRefused()
    }
    if (explaining) {
        Question(
            title = stringResource(R.string.squad_microphone_title),
            text = stringResource(if (refused) R.string.squad_microphone_refused else R.string.squad_microphone_text),
            confirm = stringResource(if (refused) DesignR.string.open_settings else DesignR.string.allow),
            dismiss = stringResource(DesignR.string.cancel),
            onConfirm = {
                if (refused) context.openAppSettings() else request.launch(Manifest.permission.RECORD_AUDIO)
            },
            onClose = { explaining = false },
        )
    }
    return {
        if (context.hasPermission(Manifest.permission.RECORD_AUDIO)) onStart() else explaining = true
    }
}
