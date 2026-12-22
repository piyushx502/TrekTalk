package com.trektalk.squad.view.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.hasPermission
import com.trektalk.design.components.openAppSettings
import com.trektalk.squad.R

/** Gives what the talk button does: [onStart], or a question first if the microphone is not allowed yet. */
@Composable
internal fun rememberTalkAction(onStart: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refused = !it
    }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(R.string.microphone_title)) },
            text = { Text(stringResource(if (refused) R.string.microphone_refused else R.string.microphone_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        explaining = false
                        if (refused) context.openAppSettings() else request.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) {
                    Text(stringResource(if (refused) DesignR.string.open_settings else DesignR.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { explaining = false }) { Text(stringResource(DesignR.string.cancel)) }
            },
        )
    }
    return {
        if (context.hasPermission(Manifest.permission.RECORD_AUDIO)) onStart() else explaining = true
    }
}
