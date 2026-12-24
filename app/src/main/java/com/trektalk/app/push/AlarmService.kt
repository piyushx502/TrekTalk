package com.trektalk.app.push

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.trektalk.shared.data.push.CLOSED_ALARM_SECONDS
import org.koin.android.ext.android.inject

/** Keeps a closed app running for up to 3 minutes while an SOS rings. It needs no permission and no location. */
class AlarmService : Service() {
    private val siren: PhoneSiren by inject()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        // The alarm must also end by itself while the screen is off.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrekTalk:alarm")
            .also { it.acquire((CLOSED_ALARM_SECONDS + 5) * 1000) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        siren.started(this)
        return START_NOT_STICKY
    }

    internal fun show(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                PhoneNoticeBoard.SERVICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
        } else {
            startForeground(PhoneNoticeBoard.SERVICE_ID, notification)
        }
    }

    /** The app ends it earlier by itself. This is only in case its clock stood still. */
    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        siren.ended(this)
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
