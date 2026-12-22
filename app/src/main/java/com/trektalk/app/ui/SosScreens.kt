package com.trektalk.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.R
import com.trektalk.app.data.OwnSos
import com.trektalk.app.data.SosAlert
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.TrackingMode
import com.trektalk.app.tracking.TrackingService
import com.trektalk.app.tracking.formatAway
import com.trektalk.app.tracking.metersBetween
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SosRed = Color(0xFFB3261E)
private const val HOLD_MILLIS = 3_000

/** After this long without being sent, calling 112 becomes the main thing on the screen. */
private const val CALL_INSTEAD_SECONDS = 30

/** Holding it for 3 seconds starts an SOS. */
@Composable
fun SosButton(viewModel: SosViewModel, onTooShort: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var confirming by remember { mutableStateOf(false) }
    val tooShort by rememberUpdatedState(onTooShort)
    val description = stringResource(R.string.sos_description)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(72.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                // A screen reader cannot hold the button, so it asks instead.
                onClick { confirming = true; true }
            }
            .pointerInput(viewModel) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val holding = scope.launch {
                        context.vibrate(40)
                        launch {
                            repeat(HOLD_MILLIS / 1000 - 1) {
                                delay(1_000)
                                context.vibrate(40)
                            }
                        }
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing))
                        viewModel.start()
                        context.vibrate(500)
                    }
                    try {
                        // A finger that slides off in a panic must not stop it. Only lifting it does.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        if (progress.value < 1f) tooShort()
                        holding.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            },
    ) {
        Surface(color = SosRed, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(60.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("SOS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (progress.value > 0f) {
            CircularProgressIndicator(
                progress = { progress.value },
                color = SosRed, trackColor = Color.White, strokeWidth = 6.dp,
                modifier = Modifier.size(72.dp),
            )
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.sos_question)) },
            text = { Text(stringResource(R.string.sos_question_text)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; viewModel.start() }) {
                    Text(stringResource(R.string.send_sos))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Shown over every tab: this phone's own SOS, and the SOS of others. */
@Composable
fun SosDialogs(viewModel: SosViewModel, hidden: Boolean, onHide: () -> Unit, opened: SosAlert?, onOpen: (SosAlert?) -> Unit, onShowMap: (Place) -> Unit) {
    val own by viewModel.own.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    own?.let {
        RecordDuringSos(it)
        if (!hidden) OwnSosScreen(viewModel, it, onHide)
    }
    fun SosAlert.isSame(other: SosAlert?) =
        senderId == other?.senderId && sosId == other.sosId && roomId == other.roomId
    val unseen = alerts.filter { !it.seen && it.endedAt == null }.minByOrNull { it.time }
    val shown = unseen ?: alerts.find { it.isSame(opened) }
    if (shown != null) {
        AlertScreen(
            viewModel, shown,
            onSeen = { viewModel.seen(shown); onOpen(shown) },
            onHide = { onOpen(null) },
            onShowMap = { onOpen(null); onShowMap(it) },
        )
    }
}

/** An SOS also records a trek, so that the phone keeps its position and its connection with the screen off. */
@Composable
private fun RecordDuringSos(sos: OwnSos) {
    val context = LocalContext.current
    fun record() {
        if (!TrackingService.running.value && context.mayLocate()) TrackingService.start(context, TrackingMode.Endurance)
    }
    LaunchedEffect(sos.sosId) { record() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { record() }
}

@Composable
private fun OwnSosScreen(viewModel: SosViewModel, sos: OwnSos, onHide: () -> Unit) {
    val context = LocalContext.current
    val answers by viewModel.answers.collectAsStateWithLifecycle()
    val invite by viewModel.invite.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    val number by viewModel.emergencyNumber.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    var ending by rememberSaveable { mutableStateOf(false) }
    var mayLocate by remember { mutableStateOf(context.mayLocate()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mayLocate = context.mayLocate() }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mayLocate = context.mayLocate()
        if (mayLocate && !TrackingService.running.value) TrackingService.start(context, TrackingMode.Endurance)
    }
    val isSent = sos.sentRoomId != null && sos.sentRoomId == invite?.roomId
    val callInstead = answers.isEmpty() && !isSent && (invite == null || now - sos.startedAt >= CALL_INSTEAD_SECONDS)

    FullScreen(onDismiss = onHide) {
        Text(
            stringResource(R.string.sos_is_on), style = MaterialTheme.typography.titleMedium,
        )
        if (answers.isNotEmpty()) {
            val someone = stringResource(R.string.someone)
            for (answer in answers) {
                Text(
                    stringResource(R.string.has_seen_it, answer.name ?: someone),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Text(
                stringResource(
                    when {
                        invite == null -> R.string.sos_no_squad
                        isSent -> R.string.sos_sent
                        else -> R.string.sos_not_sent
                    },
                ),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
        }
        sos.sentAt?.takeIf { isSent }?.let { Text(stringResource(R.string.last_sent, context.clockTime(it))) }

        val buttonHeight = if (callInstead) 112.dp else 56.dp
        val textStyle = if (callInstead) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium
        WhiteButton(onClick = context::openDialler, Modifier.heightIn(min = buttonHeight)) {
            Text(stringResource(R.string.call_112), style = textStyle)
        }
        WhiteButton(
            onClick = { context.openMessage(number, position, viewModel.now.value) },
            Modifier.heightIn(min = buttonHeight),
        ) { Text(stringResource(R.string.text_contact), style = textStyle, textAlign = TextAlign.Center) }
        Text(stringResource(R.string.not_emergency_services))

        HorizontalDivider(color = Color.White.copy(alpha = 0.5f))
        val point = position
        if (point != null) {
            val place = coordinates(point.latitude, point.longitude)
            Text(stringResource(R.string.your_position, place, agoText(now - point.time / 1000)))
        } else {
            Text(stringResource(R.string.no_position_yet))
        }
        if (!mayLocate) {
            Text(stringResource(R.string.sos_no_permission))
            WhiteButton(
                onClick = {
                    request.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                },
            ) { Text(stringResource(R.string.allow)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RedOutlinedButton(onClick = onHide, Modifier.weight(1f)) { Text(stringResource(R.string.back_to_app)) }
            RedOutlinedButton(onClick = { ending = true }, Modifier.weight(1f)) { Text(stringResource(R.string.i_am_safe)) }
        }
    }
    if (ending) {
        AlertDialog(
            onDismissRequest = { ending = false },
            title = { Text(stringResource(R.string.safe_question)) },
            text = { Text(stringResource(R.string.safe_text)) },
            confirmButton = {
                TextButton(onClick = { ending = false; viewModel.end() }) { Text(stringResource(R.string.i_am_safe)) }
            },
            dismissButton = {
                TextButton(onClick = { ending = false }) { Text(stringResource(R.string.keep_sos)) }
            },
        )
    }
}

@Composable
private fun AlertScreen(
    viewModel: SosViewModel, alert: SosAlert, onSeen: () -> Unit, onHide: () -> Unit, onShowMap: (Place) -> Unit,
) {
    val context = LocalContext.current
    val now by viewModel.now.collectAsStateWithLifecycle()
    val markers by viewModel.markers.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    val name = alert.name ?: stringResource(R.string.someone)
    // Newer than the SOS itself if the person is also recording a trek.
    val marker = markers.find { it.senderId == alert.senderId }
    val latitude = marker?.latitude ?: alert.latitude
    val longitude = marker?.longitude ?: alert.longitude
    val isOver = alert.endedAt != null
    FullScreen(onDismiss = { if (alert.seen || isOver) onHide() }) {
        Text(
            stringResource(
                when {
                    isOver -> R.string.is_safe
                    now >= alert.alarmUntil -> R.string.old_sos
                    else -> R.string.needs_help
                },
                name,
            ),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.sos_time, context.clockTime(alert.time), agoText(now - alert.time)))
        if (latitude != null && longitude != null) {
            val time = marker?.time ?: alert.positionTime ?: alert.time
            position?.let {
                val meters = metersBetween(it.latitude, it.longitude, latitude, longitude)
                Text(stringResource(R.string.away_from_you, formatAway(meters)), style = MaterialTheme.typography.titleLarge)
            }
            Text(stringResource(R.string.their_position, coordinates(latitude, longitude), agoText(now - time)))
        } else {
            Text(stringResource(R.string.no_position_known))
        }
        (marker?.batteryPercent ?: alert.batteryPercent)?.let { Text(stringResource(R.string.battery, it)) }

        if (!alert.seen && !isOver) {
            WhiteButton(onClick = onSeen, Modifier.heightIn(min = 112.dp)) {
                Text(stringResource(R.string.i_have_seen_this), style = MaterialTheme.typography.headlineSmall)
            }
        } else {
            if (latitude != null && longitude != null) {
                WhiteButton(onClick = { onShowMap(Place(latitude, longitude)) }) { Text(stringResource(R.string.show_on_map)) }
            }
            RedOutlinedButton(onClick = onHide, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back_to_app)) }
        }
        WhiteButton(onClick = context::openDialler) { Text(stringResource(R.string.call_112)) }
    }
}

/** Reminders at the top of every tab for as long as an SOS matters. */
@Composable
fun SosBars(viewModel: SosViewModel, onOpenOwn: () -> Unit, onOpen: (SosAlert) -> Unit) {
    val own by viewModel.own.collectAsStateWithLifecycle()
    val answers by viewModel.answers.collectAsStateWithLifecycle()
    val invite by viewModel.invite.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val shown = alerts.filter { it.seen || it.endedAt != null }
    if (own == null && shown.isEmpty()) return
    val someone = stringResource(R.string.someone)
    Surface(color = SosRed, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            own?.let { sos ->
                val status = when {
                    answers.isNotEmpty() -> stringResource(R.string.has_seen_it, answers.joinToString { it.name ?: someone })
                    invite == null -> stringResource(R.string.sos_no_squad_short)
                    sos.sentRoomId == invite?.roomId -> stringResource(R.string.sos_sent)
                    else -> stringResource(R.string.sos_not_sent)
                }
                Bar(stringResource(R.string.own_sos_bar, status), onOpenOwn, stringResource(R.string.open), onOpenOwn)
            }
            for (alert in shown) {
                val isOver = alert.endedAt != null
                val name = alert.name ?: someone
                val text = when {
                    isOver -> stringResource(R.string.is_safe, name)
                    now >= alert.alarmUntil -> stringResource(R.string.old_sos, name)
                    else -> stringResource(R.string.needs_help, name)
                }
                // An SOS that is still being sent stays, so that nobody forgets it.
                val mayClose = isOver || now >= alert.alarmUntil
                Bar(
                    text, onOpen = { onOpen(alert) },
                    action = stringResource(if (mayClose) R.string.close else R.string.open),
                    onAction = { if (mayClose) viewModel.close(alert) else onOpen(alert) },
                )
            }
        }
    }
}

@Composable
private fun Bar(text: String, onOpen: () -> Unit, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
        TextButton(onClick = onAction, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text(action) }
    }
}

@Composable
fun EmergencyContact(viewModel: SosViewModel, modifier: Modifier = Modifier) {
    val number by viewModel.emergencyNumber.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { editing = true }, modifier = modifier) {
        Text(
            if (number.isEmpty()) stringResource(R.string.add_contact) else stringResource(R.string.contact, number),
        )
    }
    if (editing) {
        var text by rememberSaveable { mutableStateOf(number) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.contact_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.contact_text))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { typed -> text = typed.filter { it.isDigit() || it in "+ -()" }.take(30) },
                        label = { Text(stringResource(R.string.phone_number)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { editing = false; viewModel.setEmergencyNumber(text.trim()) }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun FullScreen(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        ),
    ) {
        Surface(color = SosRed, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }
}

@Composable
private fun WhiteButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SosRed),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { content() }
}

@Composable
private fun RedOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White),
        modifier = modifier.heightIn(min = 56.dp),
    ) { content() }
}

@Composable
fun agoText(seconds: Long): String = when {
    seconds < 60 -> stringResource(R.string.just_now)
    seconds < 3600 -> stringResource(R.string.minutes_ago, seconds / 60)
    seconds < 48 * 3600 -> stringResource(R.string.hours_ago, seconds / 3600)
    else -> stringResource(R.string.days_ago, seconds / 86_400)
}

private fun coordinates(latitude: Double, longitude: Double) = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

private fun Context.clockTime(seconds: Long): String =
    DateUtils.formatDateTime(this, seconds * 1000, DateUtils.FORMAT_SHOW_TIME)

private fun Context.mayLocate() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Only opens the dialler. The person presses the call button. */
private fun Context.openDialler() = open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))

/** Only opens the message app. The person presses send. */
private fun Context.openMessage(number: String, position: TrackPoint?, now: Long) {
    val text = if (position == null) {
        getString(R.string.help_text_no_position)
    } else {
        val place = String.format(Locale.US, "%.5f,%.5f", position.latitude, position.longitude)
        val minutes = ((now - position.time / 1000) / 60).coerceAtLeast(0)
        getString(R.string.help_text, minutes, place, "https://www.google.com/maps?q=$place")
    }
    open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", text))
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(this, R.string.no_app_for_this, android.widget.Toast.LENGTH_LONG).show()
    }
}
