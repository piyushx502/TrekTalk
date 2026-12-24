package com.trektalk.app.sos

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import com.trektalk.shared.data.sos.EmergencyTexts
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextTicket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Hears from Android what became of a text, also if the app was closed meanwhile. */
class TextResultReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        val (ticket, parts) = intent.data?.let(::readTicket) ?: return
        val outcome = outcomeOf(resultCode)
        val texts = get<EmergencyTexts>()
        // Keeps the app alive until the result is saved.
        val pending = goAsync()
        get<CoroutineScope>().launch {
            try {
                texts.report(ticket, parts, outcome)
            } finally {
                pending?.finish()
            }
        }
    }

    private fun readTicket(address: Uri): Pair<TextTicket, Int>? {
        val path = address.pathSegments
        if (path.size != 5) return null
        val ticket = TextTicket(
            path[0].toLongOrNull() ?: return null,
            TextKind.entries.find { it.name == path[1] } ?: return null,
            path[2].toIntOrNull() ?: return null,
        )
        return path[4].toIntOrNull()?.let { ticket to it }
    }
}

/**
 * Older Android versions know only the first few, and call almost everything else a generic failure. Whatever is not
 * listed here is tried a few more times.
 */
@SuppressLint("InlinedApi") // Only numbers. An older version never uses the new ones.
internal fun outcomeOf(resultCode: Int): TextOutcome = when (resultCode) {
    Activity.RESULT_OK -> TextOutcome.Sent

    SmsManager.RESULT_ERROR_NO_SERVICE, SmsManager.RESULT_ERROR_RADIO_OFF, SmsManager.RESULT_RADIO_NOT_AVAILABLE,
    SmsManager.RESULT_SMS_BLOCKED_DURING_EMERGENCY, SmsManager.RESULT_RIL_RADIO_NOT_AVAILABLE,
    SmsManager.RESULT_RIL_NETWORK_NOT_READY, SmsManager.RESULT_RIL_SIM_ABSENT,
    SmsManager.RESULT_RIL_SIMULTANEOUS_SMS_AND_CALL_NOT_ALLOWED, SmsManager.RESULT_RIL_ACCESS_BARRED,
    SmsManager.RESULT_RIL_BLOCKED_DUE_TO_CALL, SmsManager.RESULT_RIL_REQUEST_RATE_LIMITED,
    SmsManager.RESULT_RIL_INVALID_MODEM_STATE, SmsManager.RESULT_RIL_SUBSCRIPTION_NOT_AVAILABLE,
    SmsManager.RESULT_RIL_INVALID_SIM_STATE, SmsManager.RESULT_RIL_SIM_BUSY, SmsManager.RESULT_RIL_NO_SUBSCRIPTION,
    SmsManager.RESULT_RIL_NO_NETWORK_FOUND, SmsManager.RESULT_RIL_DEVICE_IN_USE,
    -> TextOutcome.NoSignal

    SmsManager.RESULT_ERROR_NULL_PDU, SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
    SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED, SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE,
    SmsManager.RESULT_INVALID_ARGUMENTS, SmsManager.RESULT_INVALID_SMS_FORMAT, SmsManager.RESULT_ENCODING_ERROR,
    SmsManager.RESULT_OPERATION_NOT_ALLOWED, SmsManager.RESULT_REQUEST_NOT_SUPPORTED,
    SmsManager.RESULT_UNEXPECTED_EVENT_STOP_SENDING, SmsManager.RESULT_USER_NOT_ALLOWED,
    SmsManager.RESULT_RIL_INVALID_ARGUMENTS, SmsManager.RESULT_RIL_INVALID_SMS_FORMAT,
    SmsManager.RESULT_RIL_ENCODING_ERR, SmsManager.RESULT_RIL_REQUEST_NOT_SUPPORTED,
    SmsManager.RESULT_RIL_OPERATION_NOT_ALLOWED,
    -> TextOutcome.Never

    else -> TextOutcome.Refused
}
