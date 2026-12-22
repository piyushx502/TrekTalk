package com.trektalk.app.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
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
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.TrackingMode
import com.trektalk.app.data.TrekDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Records the trek, including while the screen is locked. Each point is saved as soon as it arrives. */
class TrackingService : Service(), LocationListener {
    private lateinit var dao: TrekDao
    private lateinit var locationManager: LocationManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private val thread = HandlerThread("tracking")
    private lateinit var handler: Handler

    // Used only on the tracking thread.
    private var trekId: Long? = null

    override fun onCreate() {
        super.onCreate()
        dao = (application as TrekTalkApplication).trekDao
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
                dao.finish(System.currentTimeMillis(), interrupted = false)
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
        if (!wakeLock.isHeld) @Suppress("WakelockTimeout") wakeLock.acquire()
        mutableRunning.value = true
        handler.post { startRecording(mode) }
        return START_STICKY
    }

    private fun startRecording(mode: TrackingMode?) {
        if (trekId != null) return
        val trek = if (mode == null) {
            dao.findUnfinished()
        } else {
            dao.resumeOrStart(System.currentTimeMillis(), mode)
        }
        if (trek == null ||
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
            LocationManager.GPS_PROVIDER !in locationManager.allProviders
        ) {
            stopSelf()
            return
        }
        trekId = trek.id
        mutableGpsOn.value = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            trek.mode.intervalMillis,
            0f,
            this,
            thread.looper,
        )
    }

    override fun onLocationChanged(location: Location) {
        dao.insertPoint(
            TrackPoint(
                trekId = trekId ?: return,
                time = location.time,
                latitude = location.latitude,
                longitude = location.longitude,
                accuracy = if (location.hasAccuracy()) location.accuracy else null,
                altitude = if (location.hasAltitude()) location.altitude else null,
                speed = if (location.hasSpeed()) location.speed else null,
                bearing = if (location.hasBearing()) location.bearing else null,
            ),
        )
    }

    // Android 10 crashes if these three are missing.
    override fun onProviderEnabled(provider: String) {
        mutableGpsOn.value = true
    }

    override fun onProviderDisabled(provider: String) {
        mutableGpsOn.value = false
    }

    @Deprecated("Never called on Android 10 and newer")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onDestroy() {
        locationManager.removeUpdates(this)
        thread.quitSafely()
        if (wakeLock.isHeld) wakeLock.release()
        mutableRunning.value = false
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
                .setContentTitle(getString(R.string.interrupted_title))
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
        private const val ACTION_FINISH = "com.trektalk.app.FINISH"
        private const val EXTRA_MODE = "mode"

        private val mutableRunning = MutableStateFlow(false)
        val running: StateFlow<Boolean> = mutableRunning.asStateFlow()

        private val mutableGpsOn = MutableStateFlow(true)
        val gpsOn: StateFlow<Boolean> = mutableGpsOn.asStateFlow()

        /** Starts a trek, or continues the unfinished one. Call only while the app is on screen. */
        fun start(context: Context, mode: TrackingMode) {
            context.startForegroundService(
                Intent(context, TrackingService::class.java).putExtra(EXTRA_MODE, mode.name),
            )
        }

        fun finish(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_FINISH))
        }
    }
}
