package com.trektalk.app.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.trektalk.shared.data.push.PushPhone
import com.trektalk.shared.data.push.PushService
import java.util.concurrent.TimeUnit

private const val MOST_SECONDS = 30L

/** Firebase does not start with the app, as it usually does, but only here. False without the Firebase file. */
fun startFirebase(context: Context): Boolean =
    FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null

/** The only place that contacts Google. Its address for this phone is the Firebase installation ID. */
class GooglePushPhone(private val context: Context, private val board: PhoneNoticeBoard) : PushPhone {
    /** Both answers come from the phone itself. */
    override val service: PushService
        get() = when {
            FirebaseOptions.fromResource(context) == null -> PushService.NotSetUp

            GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) !=
                ConnectionResult.SUCCESS -> PushService.NoGoogle

            else -> PushService.Ready
        }

    override fun isAllowed(): Boolean = board.isAllowed()
    override fun isSosOn(): Boolean = board.isSosOn()

    override suspend fun register(): String {
        check(startFirebase(context)) { "No Firebase file" }
        FirebaseMessaging.getInstance().register().wait()
        return FirebaseInstallations.getInstance().id.wait()
    }

    override suspend fun unregister() {
        if (!startFirebase(context)) return
        FirebaseMessaging.getInstance().unregister().wait()
        // Otherwise Google would keep the address.
        FirebaseInstallations.getInstance().delete().wait()
    }

    /** Only for threads that may wait. */
    private fun <T> Task<T>.wait(): T = Tasks.await(this, MOST_SECONDS, TimeUnit.SECONDS)
}
