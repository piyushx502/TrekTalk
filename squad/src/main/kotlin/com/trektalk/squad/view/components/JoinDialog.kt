package com.trektalk.squad.view.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.TrekTalkDialog
import com.trektalk.squad.R

@Composable
internal fun JoinDialog(onInviteText: (String) -> Unit, onCameraRefused: () -> Unit, onClose: () -> Unit) {
    var pasted by rememberSaveable { mutableStateOf("") }
    val scanPrompt = stringResource(R.string.scan_prompt)
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        when {
            result.contents != null -> {
                onInviteText(result.contents)
                onClose()
            }
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true -> {
                onClose()
                onCameraRefused()
            }
        }
    }
    TrekTalkDialog(
        onDismiss = onClose,
        title = stringResource(R.string.join_squad),
        confirm = {
            SecondButton(
                stringResource(R.string.next),
                onClick = {
                    onInviteText(pasted)
                    onClose()
                },
                enabled = pasted.isNotBlank(),
                isWide = false,
            )
        },
        dismiss = { SecondButton(stringResource(DesignR.string.cancel), onClose, isWide = false) },
    ) {
        MainButton(
            stringResource(R.string.scan_qr),
            onClick = {
                scan.launch(
                    ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(scanPrompt)
                        .setBeepEnabled(false).setOrientationLocked(false),
                )
            },
            icon = DesignR.drawable.ic_scan,
        )
        OutlinedTextField(
            value = pasted,
            onValueChange = { pasted = it.take(MAX_INVITE_INPUT) },
            label = { Text(stringResource(R.string.paste_invite)) },
            maxLines = 3,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val MAX_INVITE_INPUT = 4096
