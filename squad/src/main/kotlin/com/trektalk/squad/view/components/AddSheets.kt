package com.trektalk.squad.view.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageField
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.squad.R

/** The ways into another squad. */
internal enum class AddSheet { Choose, Create, Join }

@Composable
internal fun AddContent(isBusy: Boolean, onCreate: () -> Unit, onJoin: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WayRow(
            DesignR.drawable.ic_squad, stringResource(R.string.squad_create),
            stringResource(R.string.squad_create_text), isBusy, onCreate,
        )
        WayRow(
            R.drawable.ic_squad_code, stringResource(R.string.squad_join), stringResource(R.string.squad_join_text),
            isBusy, onJoin,
        )
    }

@Composable
private fun WayRow(@DrawableRes icon: Int, title: String, text: String, isBusy: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth()
        .clickable(null, indication = null, enabled = !isBusy, role = Role.Button, onClick = onClick)
        .background(LocalPageColors.current.card, RoundedCornerShape(28.dp)).padding(14.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    SignTile(icon)
    Column(Modifier.weight(1f)) {
        Text(title, color = page.content, style = MaterialTheme.typography.titleMedium)
        Text(text, color = page.quiet, style = MaterialTheme.typography.bodyMedium)
    }
    Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(24.dp), tint = page.quiet)
}

/** Much longer than a message with an invite. */
private const val MAX_INVITE_INPUT = 4096

/** A scanned or pasted text goes to [onInviteText]. If there is no invite in it, the sheet stays and says so. */
@Composable
internal fun JoinContent(onInviteText: (String) -> Unit, onCameraRefused: () -> Unit) {
    var pasted by rememberSaveable { mutableStateOf("") }
    val scanPrompt = stringResource(R.string.squad_scan_prompt)
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        when {
            result.contents != null -> onInviteText(result.contents)
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true -> onCameraRefused()
        }
    }
    PillButton(
        stringResource(R.string.squad_scan),
        {
            scan.launch(
                ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(scanPrompt)
                    .setBeepEnabled(false).setOrientationLocked(false),
            )
        },
        Modifier.fillMaxWidth(), R.drawable.ic_squad_code,
    )
    PageField(
        pasted, { pasted = it.take(MAX_INVITE_INPUT) }, stringResource(R.string.squad_paste),
        Modifier.padding(vertical = Space.l),
    )
    PillButton(
        stringResource(R.string.squad_next), { onInviteText(pasted) }, Modifier.fillMaxWidth(), isQuiet = true,
        enabled = pasted.isNotBlank(),
    )
}
