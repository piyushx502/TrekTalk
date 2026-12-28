package com.trektalk.app.sos

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.trektalk.shared.data.phone.TextSender
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.sos.view.util.helpText
import com.trektalk.sos.view.util.safeText

/** Texts with the phone's own SIM card. Neither the number nor the text may ever be written to the log. */
class PhoneTextSender(
    private val context: Context, private val managerOf: (simId: Int) -> SmsManager = context::smsManager,
) : TextSender {
    private val packages = context.packageManager

    override fun readiness(): TextReadiness = when {
        !mayAsk() || !canText() -> TextReadiness.Impossible

        context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED ->
            TextReadiness.NotAllowed

        SmsManager.getDefaultSmsSubscriptionId() != SubscriptionManager.INVALID_SUBSCRIPTION_ID -> TextReadiness.Ready
        countSims() > 1 -> TextReadiness.SimNotChosen
        else -> TextReadiness.NoSim
    }

    /** A version for the store may have to leave the permission out of its manifest. Then the user presses send. */
    private fun mayAsk(): Boolean = packages.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        .requestedPermissions.orEmpty().contains(Manifest.permission.SEND_SMS)

    private fun canText(): Boolean = packages.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) && (
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            packages.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING)
        )

    @Suppress("DEPRECATION") // The replacement needs Android 11.
    private fun countSims(): Int {
        val phone = context.getSystemService(TelephonyManager::class.java)
        return (0 until phone.phoneCount).count { phone.getSimState(it) == TelephonyManager.SIM_STATE_READY }
    }

    override fun parts(text: EmergencyText): Int =
        managerOf(SmsManager.getDefaultSmsSubscriptionId()).divideMessage(words(text)).size

    private fun words(text: EmergencyText) = when (text) {
        is EmergencyText.Help -> context.helpText(text.position, text.now)
        EmergencyText.Safe -> context.safeText()
    }

    @SuppressLint("MissingPermission") // Asked for in readiness(). Without it Android throws.
    override fun send(text: EmergencyText, number: String, ticket: TextTicket): TextOutcome? {
        val words = words(text)
        val sms = managerOf(SmsManager.getDefaultSmsSubscriptionId())
        val parts = sms.divideMessage(words)
        val results = parts.indices.mapTo(ArrayList()) { resultOf(ticket, it, parts.size) }
        return try {
            sms.sendMultipartTextMessage(number, null, parts, results, null)
            null
        } catch (_: IllegalArgumentException) {
            TextOutcome.Never // Android looks at the number before it takes anything.
        }
    }

    /** Android starts the app with it if it was closed meanwhile. Every part needs an address of its own. */
    private fun resultOf(ticket: TextTicket, part: Int, parts: Int): PendingIntent {
        val address = Uri.Builder().scheme("trektalk-text").authority("result").appendPath("${ticket.sosId}")
            .appendPath(ticket.kind.name).appendPath("${ticket.attempt}").appendPath("$part").appendPath("$parts")
        return PendingIntent.getBroadcast(
            context, 0, Intent(context, TextResultReceiver::class.java).setData(address.build()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
        )
    }
}

@Suppress("DEPRECATION") // The replacement needs Android 12.
internal fun Context.smsManager(simId: Int): SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    getSystemService(SmsManager::class.java).createForSubscriptionId(simId)
} else {
    SmsManager.getSmsManagerForSubscriptionId(simId)
}
