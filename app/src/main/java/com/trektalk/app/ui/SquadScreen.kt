package com.trektalk.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.client.android.Intents
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.trektalk.app.R
import com.trektalk.app.data.Member
import com.trektalk.app.data.Role
import com.trektalk.app.squad.JoinRequest
import com.trektalk.app.squad.LinkState
import com.trektalk.app.squad.Notice
import com.trektalk.app.squad.ONLINE_SECONDS
import com.trektalk.app.tracking.TrackingService
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.voice.TalkId
import kotlinx.coroutines.delay
import android.graphics.Color as AndroidColor

@Composable
fun SquadScreen(viewModel: SquadViewModel, sosViewModel: SosViewModel) {
    if (!viewModel.isSetUp) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.squads_not_set_up))
        }
        return
    }
    LifecycleStartEffect(viewModel) {
        viewModel.setWatching(true)
        onStopOrDispose { viewModel.setWatching(false) }
    }
    val invite by viewModel.invite.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val waitingNumber by viewModel.waitingNumber.collectAsStateWithLifecycle()
        val current = invite
        val number = waitingNumber
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (current != null) ConnectionState(viewModel) }
            SosButton(sosViewModel, onTooShort = { viewModel.show(R.string.sos_hold) })
        }
        when {
            current != null -> InSquad(viewModel, sosViewModel, current, number, busy)
            number != null -> Waiting(viewModel, number, busy)
            else -> NoSquad(viewModel, sosViewModel, busy)
        }
    }
}

@Composable
private fun NoSquad(viewModel: SquadViewModel, sosViewModel: SosViewModel, busy: Boolean) {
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
        EmergencyContact(sosViewModel)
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

/** These dialogs are shown over every tab, because an invite or an answer can arrive at any time. */
@Composable
fun SquadDialogs(viewModel: SquadViewModel) {
    if (!viewModel.isSetUp) return
    OfferedInvite(viewModel)
    SwitchQuestion(viewModel)
    NoticeDialog(viewModel)
}

@Composable
private fun OfferedInvite(viewModel: SquadViewModel) {
    if (viewModel.offered.collectAsStateWithLifecycle().value == null) return
    val inSquad = viewModel.invite.collectAsStateWithLifecycle().value != null
    val name by viewModel.name.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = viewModel::declineInvite,
        title = { Text(stringResource(R.string.join_question)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (inSquad) R.string.join_text_in_squad else R.string.join_text))
                NameField(viewModel)
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::ask, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.ask_to_join))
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

@Composable
private fun SwitchQuestion(viewModel: SquadViewModel) {
    if (!viewModel.canSwitch.collectAsStateWithLifecycle().value) return
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.accepted)) },
        text = { Text(stringResource(R.string.switch_text)) },
        confirmButton = {
            TextButton(onClick = viewModel::switchSquad) { Text(stringResource(R.string.leave_and_switch)) }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelRequest) { Text(stringResource(R.string.stay)) }
        },
    )
}

@Composable
private fun NoticeDialog(viewModel: SquadViewModel) {
    val notice = viewModel.notice.collectAsStateWithLifecycle().value ?: return
    val text = when (notice) {
        Notice.Removed -> R.string.notice_removed
        Notice.Declined -> R.string.notice_declined
        Notice.RequestExpired -> R.string.notice_expired
        Notice.RequestedSquadGone -> R.string.notice_gone
    }
    AlertDialog(
        onDismissRequest = viewModel::noticeSeen,
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = viewModel::noticeSeen) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
private fun Waiting(viewModel: SquadViewModel, number: String, busy: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.waiting), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.your_number))
        Text(number, style = MaterialTheme.typography.displayLarge)
        Text(stringResource(R.string.waiting_text))
        OutlinedButton(onClick = viewModel::cancelRequest, enabled = !busy) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun InSquad(
    viewModel: SquadViewModel, sosViewModel: SosViewModel, invite: Invite, waitingNumber: String?, busy: Boolean,
) {
    val name by viewModel.name.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val role by viewModel.role.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val missed by viewModel.missed.collectAsStateWithLifecycle()
    val playing by viewModel.voice.playing.collectAsStateWithLifecycle()
    val requests by viewModel.requests.collectAsStateWithLifecycle()
    var inviting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Member?>(null) }
    val now = currentSeconds()

    val recording by TrackingService.running.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        LazyColumn(Modifier.weight(1f)) {
            if (waitingNumber != null) {
                item { OwnRequest(waitingNumber, busy, onCancel = viewModel::cancelRequest) }
            }
            items(requests, key = { it.id }) { request ->
                RequestRow(request, busy, viewModel::accept, viewModel::decline)
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.you, name)) },
                    overlineContent = roleLabel(role),
                )
                HorizontalDivider()
            }
            items(members, key = { it.userId }) { member ->
                val canChange = role == Role.Creator || (role == Role.Admin && member.role == Role.Member)
                MemberRow(member, now, Modifier.clickable(enabled = canChange) { selected = member })
                HorizontalDivider()
            }
            when {
                members.isEmpty() -> item { Hint(R.string.nobody_yet) }
                role == Role.Creator && members.none { it.role == Role.Admin } -> item { Hint(R.string.suggest_admin) }
            }
            if (missed.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.missed_talks),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp),
                    )
                }
            }
            items(missed, key = { "${it.senderId} ${it.talkId}" }) { talk ->
                val isPlaying = playing == TalkId(talk.senderId, talk.talkId)
                MissedTalkRow(talk, isPlaying, onPlay = { viewModel.voice.playOrStop(talk) })
                HorizontalDivider()
            }
            item { Hint(if (recording) R.string.position_shared else R.string.position_not_shared) }
            item { EmergencyContact(sosViewModel, Modifier.padding(horizontal = 4.dp)) }
        }
        VoicePanel(viewModel.voice, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { leaving = true }, enabled = !busy, modifier = Modifier.weight(1f)) {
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
        Question(
            title = stringResource(R.string.leave_question),
            text = stringResource(R.string.leave_text),
            action = stringResource(R.string.leave_squad),
            onConfirm = viewModel::leave,
            onClose = { leaving = false },
        )
    }
    selected?.let { MemberDialogs(viewModel, it, role, onClose = { selected = null }) }
}

@Composable
private fun ConnectionState(viewModel: SquadViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val (text, isProblem) = when (state) {
        LinkState.Connected -> R.string.connected to false
        LinkState.NoConnection -> R.string.no_connection to true
        LinkState.SquadGone -> R.string.squad_gone to true
        LinkState.Connecting, LinkState.Removed, null -> R.string.connecting to false
    }
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = if (isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun OwnRequest(number: String, busy: Boolean, onCancel: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.waiting_other_squad)) },
        supportingContent = { Text(stringResource(R.string.check_number, number)) },
        trailingContent = {
            TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        },
    )
    HorizontalDivider()
}

@Composable
private fun RequestRow(
    request: JoinRequest, busy: Boolean, onAccept: (JoinRequest) -> Unit, onDecline: (JoinRequest) -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.wants_to_join, request.name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.check_number, request.checkNumber))
            Text(stringResource(R.string.check_number_help), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onDecline(request) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.decline))
                }
                Button(onClick = { onAccept(request) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.accept))
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: Member, now: Long, modifier: Modifier) {
    val silent = member.lastSeen?.let { now - it }
    val seen = when {
        silent == null -> stringResource(R.string.never_seen)
        silent <= ONLINE_SECONDS -> stringResource(R.string.online)
        silent < 3600 -> stringResource(R.string.seen_minutes, silent / 60)
        silent < 48 * 3600 -> stringResource(R.string.seen_hours, silent / 3600)
        else -> stringResource(R.string.seen_days, silent / 86_400)
    }
    ListItem(
        modifier = modifier,
        overlineContent = roleLabel(member.role),
        headlineContent = { Text(member.name) },
        supportingContent = { Text(seen) },
        trailingContent = { member.batteryPercent?.let { Text(stringResource(R.string.battery, it)) } },
    )
}

private fun roleLabel(role: Role): (@Composable () -> Unit)? = when (role) {
    Role.Creator -> { { Text(stringResource(R.string.role_creator)) } }
    Role.Admin -> { { Text(stringResource(R.string.role_admin)) } }
    Role.Member -> null
}

@Composable
private fun MemberDialogs(viewModel: SquadViewModel, member: Member, ownRole: Role, onClose: () -> Unit) {
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        Question(
            title = stringResource(R.string.remove_question, member.name),
            text = stringResource(R.string.remove_text),
            action = stringResource(R.string.remove),
            onConfirm = { viewModel.remove(member) },
            onClose = onClose,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(member.name) },
        text = {
            Column {
                if (ownRole == Role.Creator) {
                    val isAdmin = member.role == Role.Admin
                    TextButton(onClick = { viewModel.setAdmin(member, !isAdmin); onClose() }) {
                        Text(stringResource(if (isAdmin) R.string.remove_admin else R.string.make_admin))
                    }
                }
                TextButton(onClick = { removing = true }) { Text(stringResource(R.string.remove_from_squad)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun Question(title: String, text: String, action: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onClose(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Hint(text: Int) = Text(stringResource(text), Modifier.padding(16.dp))
