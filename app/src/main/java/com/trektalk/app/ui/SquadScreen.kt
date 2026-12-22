package com.trektalk.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.client.android.Intents
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.trektalk.app.R
import com.trektalk.app.data.Member
import com.trektalk.app.squad.LinkState
import com.trektalk.app.squad.ONLINE_SECONDS
import com.trektalk.shared.Invite
import kotlinx.coroutines.delay

@Composable
fun SquadScreen(viewModel: SquadViewModel) {
    if (!viewModel.isSetUp) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.squads_not_set_up))
        }
        return
    }
    val invite by viewModel.invite.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (val current = invite) {
            null -> NoSquad(viewModel, busy)
            else -> InSquad(viewModel, current)
        }
    }
}

@Composable
private fun NoSquad(viewModel: SquadViewModel, busy: Boolean) {
    val name by viewModel.name.collectAsStateWithLifecycle()
    var joining by rememberSaveable { mutableStateOf(false) }
    val ready = name.isNotBlank() && !busy
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.squad), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.squad_intro))
        NameField(viewModel)
        Button(onClick = viewModel::create, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.create_squad))
        }
        OutlinedButton(onClick = { joining = true }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.join_squad))
        }
    }
    if (joining) JoinDialog(viewModel, onClose = { joining = false })
}

@Composable
private fun NameField(viewModel: SquadViewModel) {
    val name by viewModel.name.collectAsStateWithLifecycle()
    OutlinedTextField(
        value = name,
        onValueChange = viewModel::setName,
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun JoinDialog(viewModel: SquadViewModel, onClose: () -> Unit) {
    var pasted by remember { mutableStateOf("") }
    val scanPrompt = stringResource(R.string.scan_prompt)
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        when {
            result.contents != null -> viewModel.offerInvite(result.contents)
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true ->
                viewModel.show(R.string.camera_refused)
        }
        if (result.contents != null) onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.join_squad)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = {
                        scan.launch(
                            ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(scanPrompt)
                                .setBeepEnabled(false).setOrientationLocked(false),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.scan_qr)) }
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    label = { Text(stringResource(R.string.paste_invite)) },
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = pasted.isNotBlank(),
                onClick = {
                    viewModel.offerInvite(pasted)
                    onClose()
                },
            ) { Text(stringResource(R.string.next)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun InSquad(viewModel: SquadViewModel, invite: Invite) {
    val name by viewModel.name.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    var inviting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val now = currentSeconds()

    Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
        Text(
            stringResource(
                when (state) {
                    LinkState.Connected -> R.string.connected
                    LinkState.NoConnection -> R.string.no_connection
                    LinkState.SquadGone -> R.string.squad_gone
                    LinkState.Connecting, null -> R.string.connecting
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            color = when (state) {
                LinkState.NoConnection, LinkState.SquadGone -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ListItem(headlineContent = { Text(stringResource(R.string.you, name)) })
            HorizontalDivider()
            members.filter { viewModel.isListed(it, now) }.forEach { member ->
                MemberRow(member, now)
                HorizontalDivider()
            }
            if (members.isEmpty()) Text(stringResource(R.string.nobody_yet), Modifier.padding(16.dp))
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { leaving = true }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.leave_squad))
            }
            Button(
                onClick = { inviting = true },
                enabled = state != LinkState.SquadGone,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.invite)) }
        }
    }

    if (inviting) InviteDialog(invite, onClose = { inviting = false })
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_question)) },
            text = { Text(stringResource(R.string.leave_text)) },
            confirmButton = {
                TextButton(onClick = { leaving = false; viewModel.leave() }) {
                    Text(stringResource(R.string.leave_squad))
                }
            },
            dismissButton = {
                TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun MemberRow(member: Member, now: Long) {
    val silent = now - member.lastSeen
    val seen = when {
        silent <= ONLINE_SECONDS -> stringResource(R.string.online)
        silent < 3600 -> stringResource(R.string.seen_minutes, silent / 60)
        else -> stringResource(R.string.seen_hours, silent / 3600)
    }
    ListItem(
        headlineContent = { Text(member.name) },
        supportingContent = { Text(seen) },
        trailingContent = { member.batteryPercent?.let { Text(stringResource(R.string.battery, it)) } },
    )
}

@Composable
private fun InviteDialog(invite: Invite, onClose: () -> Unit) {
    val context = LocalContext.current
    val link = remember(invite) { invite.toLink() }
    val code = remember(link) { qrCode(link).asImageBitmap() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.invite)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    code,
                    contentDescription = stringResource(R.string.qr_description),
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
                Text(stringResource(R.string.invite_warning))
            }
        },
        confirmButton = {
            TextButton(onClick = { context.shareInvite(link) }) { Text(stringResource(R.string.share_invite)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** Shown over every tab, because an invite link can arrive at any time. */
@Composable
fun OfferedInviteDialog(viewModel: SquadViewModel) {
    if (!viewModel.isSetUp || viewModel.offered.collectAsStateWithLifecycle().value == null) return
    val inSquad = viewModel.invite.collectAsStateWithLifecycle().value != null
    val name by viewModel.name.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = viewModel::declineInvite,
        title = { Text(stringResource(R.string.join_question)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (inSquad) R.string.join_replaces_squad else R.string.join_text))
                NameField(viewModel)
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::join, enabled = name.isNotBlank()) {
                Text(stringResource(if (inSquad) R.string.leave_and_join else R.string.join))
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::declineInvite) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun currentSeconds(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis() / 1000
            delay(5_000)
        }
    }
    return now
}

private fun Context.shareInvite(link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text, link))
    startActivity(Intent.createChooser(send, null))
}

private fun qrCode(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix[i % matrix.width, i / matrix.width]) AndroidColor.BLACK else AndroidColor.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}
