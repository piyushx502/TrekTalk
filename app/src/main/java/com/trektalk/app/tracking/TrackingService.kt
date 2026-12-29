package com.trektalk.app.tracking

import android.Manifest
import android.annotation.SuppressLint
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
import android.os.SystemClock
import android.util.Log
import com.trektalk.app.MainActivity
import com.trektalk.app.R
import com.trektalk.app.push.ownSosIntent
import com.trektalk.app.push.widgetIntent
import com.trektalk.app.push.withoutSplashIcon
import com.trektalk.app.widget.TrekWidgets
import com.trektalk.design.R as DesignR
import com.trektalk.shared.data.phone.Motion
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Gives the phone's positions to [TrekRecorder], including while the screen is locked. During an SOS without a trek it
 * measures them too, but saves no trek.
 */
class TrackingService : Service(), LocationListener {
    private val recorder: TrekRecorder by inject()
    private val widgets: TrekWidgets by inject()
    private val motion: Motion by inject()
    private val treks: TrekRepository by inject()
    private val sos: SosCenter by inject()
    private lateinit var locationManager: LocationManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private val thread = HandlerThread("tracking")
    private lateinit var handler: Handler

    // Used only on the tracking thread.
    private var trekId: Long? = null
    private var lastStartId = 0
    private var widgetsDrawnAt = 0L
    private var isFollowingSos = false
    private var sosEnd: Job? = null
    private lateinit var scope: CoroutineScope

    @Volatile
    private var destroyed = false

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LocationManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrekTalk:tracking")
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.recording_channel), NotificationManager.IMPORTANCE_LOW),
        )
        thread.start()
        handler = Handler(thread.looper)
        scope = CoroutineScope(SupervisorJob() + handler.asCoroutineDispatcher())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_FINISH) {
            handler.post {
                try {
                    locationManager.removeUpdates(this)
                    trekId = null
                    recorder.finish()
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Could not finish recording: ${e::class.simpleName}")
                } finally {
                    stopSelf(startId) // Does nothing if a new trek was started meanwhile.
                }
            }
            return START_NOT_STICKY
        }

        // A null intent means Android restarted the service after killing the app.
        val mode = intent?.getStringExtra(EXTRA_MODE)?.let { name -> TrackingMode.entries.find { it.name == name } }
        if (intent?.action == ACTION_MODE) {
            handler.post {
                lastStartId = startId
                changeMode(mode, startId)
            }
            return START_STICKY // A recording must still be started again after Android killed the app.
        }
        val isForSos = intent?.action == ACTION_SOS
        try {
            val notification = if (isForSos && !recorder.isRecording.value) sosNotification() else notification()
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: RuntimeException) {
            // Newer Android versions may refuse location in the background. The trek stays unfinished
            // in the database, and the app offers to continue it.
            Log.w(TAG, "Could not start recording: ${e::class.simpleName}")
            notifyInterrupted(isForSos)
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).cancel(INTERRUPTED_NOTIFICATION_ID)
        if (isForSos) {
            handler.post { followSos(startId) }
            // Android gives the same order again after it killed the app. Without it, an interrupted trek would go on.
            return START_REDELIVER_INTENT
        }
        handler.post { startRecording(mode, startId) }
        return START_STICKY
    }

    private fun followSos(startId: Int) {
        lastStartId = startId
        if (destroyed || trekId != null) return // A trek measures the position already.
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
            LocationManager.GPS_PROVIDER !in locationManager.allProviders
        ) {
            stopSelf(startId)
            return
        }
        try {
            keepAwake()
            isFollowingSos = true
            recorder.setFollowingSos(true)
            requestPositions(TrackingMode.Endurance)
            sosEnd?.cancel()
            sosEnd = scope.launch {
                sos.isOn.first { !it }
                stopFollowingSos()
                stopSelf(lastStartId) // Does nothing if a newer start is on its way.
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not follow the SOS: ${e::class.simpleName}")
            stopFollowingSos()
            notifyInterrupted(isForSos = true)
            stopSelf(startId)
        }
    }

    private fun stopFollowingSos() {
        if (!isFollowingSos) return
        isFollowingSos = false
        recorder.setFollowingSos(false)
        sosEnd?.cancel()
        locationManager.removeUpdates(this)
        treks.setSosPosition(null)
    }

    private fun keepAwake() {
        if (wakeLock.isHeld) return
        @Suppress("WakelockTimeout")
        wakeLock.acquire()
    }

    private fun startRecording(mode: TrackingMode?, startId: Int) {
        lastStartId = startId
        if (destroyed) return
        var trek: Trek? = null
        try {
            if (trekId?.let(recorder::isUnfinished) == true) return
            stopFollowingSos() // From here on the trek measures the position.
            trekId = null
            trek = recorder.begin(mode)
            if (trek == null ||
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
                LocationManager.GPS_PROVIDER !in locationManager.allProviders
            ) {
                if (trek != null) notifyInterrupted()
                stopSelf(startId) // Does nothing if a newer start is on its way.
                return
            }
            if (destroyed) {
                recorder.setRecording(false)
                return
            }
            keepAwake()
            trekId = trek.id
            recorder.setRecording(true)
            recorder.setGpsOn(locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
            requestPositions(trek.mode)
            motion.listen(this)
            // The service can have ended meanwhile.
            if (destroyed) motion.stop(this)
            drawWidgets()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not begin GPS updates: ${e::class.simpleName}")
            val wasRecorded = trekId != null || trek != null
            trekId = null
            if (wakeLock.isHeld) wakeLock.release()
            recorder.setRecording(false)
            if (wasRecorded) notifyInterrupted()
            drawWidgets()
            stopSelf(startId)
        }
    }

    /** Asking again for the same listener takes the place of what was asked before, without a gap. */
    @SuppressLint("MissingPermission") // Checked before the recording starts.
    private fun requestPositions(mode: TrackingMode) = locationManager.requestLocationUpdates(
        LocationManager.GPS_PROVIDER, mode.intervalMillis, 0f, this, thread.looper,
    )

    private fun changeMode(mode: TrackingMode?, startId: Int) {
        if (destroyed) return
        if (trekId == null) {
            stopSelf(startId) // Nothing is recorded, so the service has no reason to stay.
            return
        }
        try {
            requestPositions(recorder.changeMode(mode ?: return)?.mode ?: return)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not change the mode: ${e::class.simpleName}")
        }
    }

    private fun drawWidgets() {
        widgetsDrawnAt = SystemClock.elapsedRealtime()
        widgets.refresh()
    }

    override fun onLocationChanged(location: Location) {
        if (isFollowingSos) {
            val point = location.toPoint(0)
            treks.setSosPosition(point)
            recorder.shareDuringSos(point)
            return
        }
        if (recorder.add(location.toPoint(trekId ?: return), motion.isStill())) {
            if (SystemClock.elapsedRealtime() - widgetsDrawnAt >= WIDGET_MILLIS) drawWidgets()
            return
        }
        // The trek was finished as an interrupted one while its recording was starting.
        locationManager.removeUpdates(this)
        trekId = null
        recorder.setRecording(false)
        drawWidgets()
        stopSelf(lastStartId) // Does nothing if a new trek was started meanwhile.
    }

    // Android 10 crashes if these three are missing.
    override fun onProviderEnabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) recorder.setGpsOn(true)
    }

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) recorder.setGpsOn(false)
    }

    @Deprecated("Never called on Android 10 and newer")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onDestroy() {
        destroyed = true
        scope.cancel()
        treks.setSosPosition(null)
        recorder.setFollowingSos(false)
        locationManager.removeUpdates(this)
        motion.stop(this)
        thread.quitSafely()
        if (wakeLock.isHeld) wakeLock.release()
        recorder.setRecording(false)
        drawWidgets()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification = notificationBuilder()
        .setContentTitle(getString(R.string.recording_title))
        .setContentText(getString(R.string.recording_text))
        .setOngoing(true)
        .addAction(openSos())
        .build()

    private fun sosNotification(): Notification = notificationBuilder()
        .setContentTitle(getString(R.string.sos_on_title))
        .setContentText(getString(R.string.sos_on_text))
        .setContentIntent(
            PendingIntent.getActivity(
                this, REQUEST_CODE_OWN_SOS, ownSosIntent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, withoutSplashIcon(),
            ),
        )
        .setOngoing(true)
        .build()

    /** Only opens the page with the button, which must still be held. A locked phone asks to be unlocked first. */
    private fun openSos(): Notification.Action {
        val open = PendingIntent.getActivity(
            this, REQUEST_CODE_SOS, widgetIntent(this, isSos = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, withoutSplashIcon(),
        )
        return Notification.Action.Builder(null, getString(R.string.widget_sos), open).build()
    }

    private fun notifyInterrupted(isForSos: Boolean = false) {
        getSystemService(NotificationManager::class.java).notify(
            INTERRUPTED_NOTIFICATION_ID,
            notificationBuilder()
                .setContentTitle(
                    if (isForSos) getString(R.string.sos_on_title) else getString(DesignR.string.interrupted_title),
                )
                .setContentText(
                    getString(if (isForSos) R.string.sos_interrupted_text else R.string.interrupted_notification),
                )
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun notificationBuilder(): Notification.Builder {
        val openApp = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
            withoutSplashIcon(),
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
        private const val REQUEST_CODE_OPEN = 1
        private const val REQUEST_CODE_SOS = 2
        private const val REQUEST_CODE_OWN_SOS = 3
        const val ACTION_SOS = "com.trektalk.app.SOS"
        const val ACTION_FINISH = "com.trektalk.app.FINISH"
        const val EXTRA_MODE = "mode"
        const val ACTION_MODE = "com.trektalk.app.MODE"
        private const val WIDGET_MILLIS = 60_000L
    }
}
