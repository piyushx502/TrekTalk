package com.trektalk.sos.view.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import com.trektalk.shared.domain.sos.dialable
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.sos.R
import java.util.Locale

internal fun coordinates(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

internal fun Context.clockTime(seconds: Long): String =
    DateUtils.formatDateTime(this, seconds * 1000, DateUtils.FORMAT_SHOW_TIME)

/** Only opens the dialler. The person presses the call button. */
internal fun Context.openDialler() = open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))

/** What the emergency contact reads, whoever sends it. The time [now] is in Unix seconds. */
fun Context.helpText(position: TrackPoint?, now: Long): String {
    if (position == null) return getString(R.string.help_text_no_position)
    val place = String.format(Locale.US, "%.5f,%.5f", position.latitude, position.longitude)
    val minutes = ((now - position.time / 1000) / 60).coerceAtLeast(0)
    return getString(R.string.help_text, minutes, place, "https://www.google.com/maps?q=$place")
}

/** What the same person reads when it is over. */
fun Context.safeText(): String = getString(R.string.safe_message)

/** Only opens the message app. The person presses send, and without a number also chooses who gets it. */
internal fun Context.openMessage(number: String, position: TrackPoint?, now: Long) = open(
    Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", dialable(number), null))
        .putExtra("sms_body", helpText(position, now)),
)

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app_for_this, Toast.LENGTH_LONG).show()
    }
}
