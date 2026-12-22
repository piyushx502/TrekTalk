package com.trektalk.app.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.trektalk.app.MainActivity
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.domain.trek.TrackingMode
import org.koin.android.ext.android.inject

/** Gives the phone's positions to [TrekRecorder], including while the screen is locked. */
class TrackingService : Service(), LocationListener {
    private val recorder: TrekRecorder by inject()
    private lateinit var locationManager: LocationManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private val thread = HandlerThread("tracking")
    private lateinit var handler: Handler

    // Used only on the tracking thread.
    private var trekId: Long? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LocationManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrekTalk:tracking")
        thread.start()
        handler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_FINISH) {
            handler.post {
                locationManager.removeUpdates(this)
                trekId = null
                recorder.finish()
                stopSelf(startId) // Does nothing if a new trek was started meanwhile.
            }
            return START_NOT_STICKY
        }

        // A null intent means Android restarted the service after killing the app.
        val mode = intent?.getStringExtra(EXTRA_MODE)?.let(TrackingMode::valueOf)
        try {
            startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: RuntimeException) {
            // Newer Android versions may refuse location in the background. The trek stays unfinished
            // in the database, and the app offers to continue it.
            Log.w(TAG, "Could not start recording", e)
            notifyInterrupted()
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).cancel(INTERRUPTED_NOTIFICATION_ID)
        if (!wakeLock.isHeld) {
            @Suppress("WakelockTimeout")
            wakeLock.acquire()
        }
        recorder.setRecording(true)
        handler.post { startRecording(mode) }
        return START_STICKY
    }

    private fun startRecording(mode: TrackingMode?) {
        if (trekId != null) return
        val trek = recorder.begin(mode)
        if (trek == null ||
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
            LocationManager.GPS_PROVIDER !in locationManager.allProviders
        ) {
            stopSelf()
            return
        }
        trekId = trek.id
        recorder.setGpsOn(locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            trek.mode.intervalMillis,
            0f,
            this,
            thread.looper,
        )
    }

    override fun onLocationChanged(location: Location) {
        recorder.add(location.toPoint(trekId ?: return))
    }

    // Android 10 crashes if these three are missing.
    override fun onProviderEnabled(provider: String) {
        recorder.setGpsOn(true)
    }

    override fun onProviderDisabled(provider: String) {
        recorder.setGpsOn(false)
    }

    @Deprecated("Never called on Android 10 and newer")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onDestroy() {
        locationManager.removeUpdates(this)
        thread.quitSafely()
        if (wakeLock.isHeld) wakeLock.release()
        recorder.setRecording(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification = notificationBuilder()
        .setContentTitle(getString(R.string.recording_title))
        .setContentText(getString(R.string.recording_text))
        .setOngoing(true)
        .build()

    private fun notifyInterrupted() {
        getSystemService(NotificationManager::class.java).notify(
            INTERRUPTED_NOTIFICATION_ID,
            notificationBuilder()
                .setContentTitle(getString(DesignR.string.interrupted_title))
                .setContentText(getString(R.string.interrupted_notification))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun notificationBuilder(): Notification.Builder {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.recording_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_trek)
            .setContentIntent(openApp)
    }

    companion object {
        private const val TAG = "TrackingService"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val INTERRUPTED_NOTIFICATION_ID = 2
        const val ACTION_FINISH = "com.trektalk.app.FINISH"
        const val EXTRA_MODE = "mode"
    }
}
