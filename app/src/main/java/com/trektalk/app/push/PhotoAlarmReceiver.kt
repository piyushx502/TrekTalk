package com.trektalk.app.push

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import com.trektalk.shared.data.push.PhotoAlarm
import com.trektalk.shared.data.push.PhotoWarnings
import kotlinx.coroutines.*
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private const val ACTION_LOOK = "com.trektalk.app.LOOK_FOR_PHOTOS"

/**
 * A job as for [RenewJob] may wait for a day if the app is rarely opened, and then the photos would be gone. An alarm
 * that need not be exact comes within about an hour, also from a phone that lies still, and needs no permission.
 */
class PhonePhotoAlarm(private val context: Context) : PhotoAlarm {
    override fun planAt(time: Long) = context.getSystemService(AlarmManager::class.java)
        .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time * 1000, intent())

    /** Always the same, so a new plan replaces the one before. */
    private fun intent() = PendingIntent.getBroadcast(
        context, 0, Intent(context, PhotoAlarmReceiver::class.java).setAction(ACTION_LOOK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Looks for photos that are deleted soon. After a restart of the phone and an update, Android has lost the plan. */
class PhotoAlarmReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        val isKnown = intent.action in setOf(
            ACTION_LOOK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        if (!isKnown) return
        val warnings = get<PhotoWarnings>()
        // Until the notification is there.
        keepAlive(get()) { warnings.look() }
    }
}

/** Android stops an app that takes longer. */
private const val MOST_MILLIS = 8_000L

/** Keeps the app alive until [work] is done, although Android's call to this receiver returns at once. */
internal fun BroadcastReceiver.keepAlive(scope: CoroutineScope, work: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            withTimeoutOrNull(MOST_MILLIS) { work() }
        } finally {
            pending?.finish()
        }
    }
}
