package com.trektalk.app.sos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import com.trektalk.app.MainActivity
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import com.trektalk.shared.domain.sos.SosAlert
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Makes the noise and the notifications for the SOS of others. Call from the main thread. */
class SosRinger(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var siren: AudioTrack? = null
    private var volumeBefore: Int? = null
    private var shown = emptySet<String>()

    init {
        notifications.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.sos_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { setSound(null, null) }, // The siren already plays.
        )
    }

    fun ring(on: Boolean) = if (on) start() else stop()

    private fun start() {
        if (siren != null) return
        // If one of these fails, the others must still work.
        @Suppress("DEPRECATION") // The replacement needs Android 13.
        attempt {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0), attributes)
        }
        attempt {
            val loudest = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val before = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            if (before < loudest) {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, loudest, 0)
                if (volumeBefore == null) volumeBefore = before
            }
        }
        attempt {
            val track = createSiren()
            try {
                track.play()
                siren = track
            } catch (e: RuntimeException) {
                track.release()
                throw e
            }
        }
    }

    private fun stop() {
        attempt { vibrator.cancel() }
        attempt { siren?.release() }
        siren = null
        attempt { volumeBefore?.let { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) } }
        volumeBefore = null
    }

    /** The app's own sound, because the phone's alarm sound may be missing, quiet or set to none. */
    private fun createSiren(): AudioTrack {
        val rate = 44_100
        var phase = 0.0
        val samples = ShortArray(rate) { i ->
            // One second: up from 900 to 2,100 Hz and down again, where phone loudspeakers are loudest.
            val sweep = 1 - abs(2.0 * i / rate - 1)
            phase += 2 * PI * (900 + 1_200 * sweep) / rate
            val fade = minOf(1.0, i / 200.0, (rate - 1 - i) / 200.0)
            (sin(phase) * fade * Short.MAX_VALUE * 0.95).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        return try {
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, -1)
            track
        } catch (e: RuntimeException) {
            track.release()
            throw e
        }
    }

    /** One notification for each SOS that nobody has seen on this phone. */
    fun show(alerts: List<SosAlert>) {
        val unseen = alerts.filter {
            !it.seen && it.endedAt == null
        }.associateBy { it.key }
        for (key in shown - unseen.keys) notifications.cancel(key, NOTIFICATION_ID)
        val nextShown = (shown intersect unseen.keys).toMutableSet()
        for ((key, alert) in unseen - shown) {
            attempt {
                notifications.notify(key, NOTIFICATION_ID, notification(alert))
                nextShown += key
            }
        }
        shown = nextShown
    }

    private fun notification(alert: SosAlert): Notification {
        val openApp = PendingIntent.getActivity(
            context, REQUEST_CODE_OPEN,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val name = alert.name ?: context.getString(DesignR.string.someone)
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(DesignR.drawable.ic_squad)
            .setContentTitle(context.getString(DesignR.string.needs_help, name))
            .setContentText(context.getString(R.string.tap_to_answer))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
    }

    private fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: RuntimeException) {
            Log.w("SosRinger", "Part of the alarm failed", e)
        }
    }

    private companion object {
        const val CHANNEL_ID = "sos"
        const val NOTIFICATION_ID = 3
        const val REQUEST_CODE_OPEN = 3
    }
}
