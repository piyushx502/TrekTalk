package com.trektalk.app.push

import android.os.PowerManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.trektalk.shared.data.push.LONGEST_MILLIS
import com.trektalk.shared.data.push.PushAddress
import com.trektalk.shared.data.push.PushKind
import com.trektalk.shared.data.push.PushSignal
import com.trektalk.shared.data.push.PushSignals
import com.trektalk.shared.data.push.QUICK_MILLIS
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * The one place where signals from Google arrive. If Google's newer way of sending (RemoteNotification) is released,
 * only this class has to change.
 */
class SignalService : FirebaseMessagingService() {
    private val signals: PushSignals by inject()
    private val address: PushAddress by inject()
    private val scope: CoroutineScope by inject()

    override fun onCreate() {
        super.onCreate()
        // Google can only wake a phone that has registered, so the user has agreed.
        startFirebase(this)
    }

    /** Runs on a thread of its own, one signal after the other. The app may be stopped soon after it returns. */
    override fun onMessageReceived(message: RemoteMessage) {
        PushSignal.of(message.data)?.let(::handle)
    }

    /** Too many were waiting, so Google has thrown them away. */
    override fun onDeletedMessages() = handle(PushSignal(PushKind.Message, System.currentTimeMillis() / 1000))

    private fun handle(signal: PushSignal) {
        val wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrekTalk:signal")
        wakeLock.acquire(LONGEST_MILLIS + 1_000)
        val isDone = CountDownLatch(1)
        scope.launch {
            try {
                signals.received(signal)
            } finally {
                isDone.countDown()
            }
        }
        // By then something is shown. No longer, because the next signal can be an SOS and waits behind this one.
        if (isDone.await(QUICK_MILLIS + 500, TimeUnit.MILLISECONDS) && wakeLock.isHeld) wakeLock.release()
    }

    override fun onRegistered(installationId: String) {
        scope.launch { address.changed(installationId) }
    }
}
