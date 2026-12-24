package com.trektalk.trek.view.components

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.trektalk.design.components.PillButton
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.presentation.push.TestAlarm
import com.trektalk.trek.R

/** Android's page with the notifications of this app. */
internal fun Context.notificationSettings(): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

/** Whether an SOS reaches this phone while the app is closed. Null in no squad, because then nobody sends one. */
internal fun pushCheck(state: PushState, settings: Intent): Check? {
    fun open(@StringRes advice: Int, settings: Intent? = null, isQuestion: Boolean = false) =
        Check(R.string.check_push, false, advice, settings, isQuestion)
    return when (state) {
        PushState.NoSquad -> null
        PushState.Ready -> Check(R.string.check_push, true, R.string.check_push_waiting, null)
        PushState.NotAsked -> open(R.string.check_push_not_asked, isQuestion = true)
        PushState.Refused -> open(R.string.check_push_refused, settings)
        PushState.SosOff -> open(R.string.check_push_sos_off, settings)
        PushState.NoGoogle -> open(R.string.check_push_no_google)
        PushState.NotSetUp -> open(R.string.check_push_not_set_up)
        PushState.ServerMissing -> open(R.string.check_push_server)
        PushState.Waiting -> open(R.string.check_push_waiting)
    }
}

internal val PushState.canTest: Boolean get() = this == PushState.Ready || this == PushState.SosOff

/** These phones start no closed app unless the user allows it, and no app can see whether they did. */
internal val needsAutostart: Boolean
    get() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

/** The only way to find out before a trek whether this phone really rings. */
@Composable
internal fun TestAlarmCard(test: TestAlarm, onTest: () -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(Space.m),
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Text(stringResource(R.string.test_alarm), Modifier.semantics { heading() }, page.content, style = type.titleMedium)
    Text(stringResource(R.string.test_alarm_text), color = page.quiet, style = type.bodyLarge)
    val result = when (test) {
        TestAlarm.No -> null
        TestAlarm.Sending -> R.string.test_alarm_sending
        TestAlarm.Sent -> R.string.test_alarm_sent
        TestAlarm.TooMany -> R.string.test_alarm_too_many
        TestAlarm.NoConnection -> R.string.test_alarm_no_connection
        TestAlarm.NoAddress -> R.string.test_alarm_no_address
        TestAlarm.Failed -> R.string.test_alarm_failed
    }
    if (result != null) {
        Text(
            stringResource(result), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, page.content,
            style = type.bodyLarge,
        )
    }
    PillButton(stringResource(R.string.test_alarm_send), onTest, Modifier.fillMaxWidth())
}
