package com.trektalk.app.push

import android.app.NotificationManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.RemoteMessage
import com.trektalk.app.StartedByTest
import com.trektalk.shared.data.push.Manner
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.push.Siren
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = StartedByTest::class)
class PushServicesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val siren get() = GlobalContext.get().get<Siren>()
    private val board get() = GlobalContext.get().get<NoticeBoard>()

    @After
    fun stop() = stopKoin()

    @Test
    fun `the service keeps the app running with one notification, and gives it back`() {
        assertTrue(siren.hold(Notice.General.Sos))
        assertEquals(ComponentName(app, AlarmService::class.java), shadowOf(app).nextStartedService.component)
        val service = Robolectric.buildService(AlarmService::class.java).create().startCommand(0, 1)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        assertTrue(Notice.General.Sos.tag in board.shown())
        siren.letGo()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    /** Android would stop the whole app if the service ended before it had shown its notification. */
    @Test
    fun `an alarm that ends before the service runs still shows the notification first`() {
        siren.hold(Notice.Test)
        siren.letGo()
        val service = Robolectric.buildService(AlarmService::class.java).create().startCommand(0, 1)
        assertEquals(PhoneNoticeBoard.SERVICE_ID, shadowOf(service.get()).lastForegroundNotificationId)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test
    fun `Android's time limit ends the service and keeps the text`() {
        board.show(Notice.Test, Manner.Normal)
        siren.hold(Notice.Test)
        val service = Robolectric.buildService(AlarmService::class.java).create().startCommand(0, 1)
        service.get().onTimeout(1)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        assertNotNull(
            shadowOf(manager).getNotification(Notice.Test.tag, PhoneNoticeBoard.NOTICE_ID),
        )
    }

    /** Runs without a server and without Firebase, as in a copy of the project. */
    @Test
    fun `a signal from Google shows the test alarm, and a strange one nothing`() {
        val service = Robolectric.buildService(SignalService::class.java).create().get()
        receive(service, mapOf("kind" to "strange", "at" to "1"))
        assertEquals(emptySet<String>(), board.shown())
        receive(service, mapOf("kind" to "test", "at" to (System.currentTimeMillis() / 1000).toString()))
        assertEquals(setOf(Notice.Test.tag), board.shown())
    }

    private fun receive(service: SignalService, data: Map<String, String>) {
        val message = RemoteMessage.Builder("1").setData(data).build()
        val worker = thread { service.onMessageReceived(message) }
        while (worker.isAlive) {
            shadowOf(app.mainLooper).idle()
            Thread.sleep(5)
        }
    }

    @Test
    fun `Firebase does not start with the app and collects nothing`() {
        assertEquals(0, FirebaseApp.getApps(app).size)
        assertNull(app.packageManager.resolveContentProvider("${app.packageName}.firebaseinitprovider", 0))
        val data = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA).metaData
        assertFalse(data.getBoolean("firebase_messaging_auto_init_enabled", true))
        assertFalse(data.getBoolean("firebase_analytics_collection_enabled", true))
        assertTrue(data.getBoolean("firebase_messaging_installation_id_enabled", false))
        assertTrue(runCatching { Class.forName("com.google.android.gms.measurement.AppMeasurement") }.isFailure)
    }

    @Test
    @Config(sdk = [34])
    fun `the alarm service is of the short kind, not the one for the location`() {
        val info = app.packageManager.getServiceInfo(ComponentName(app, AlarmService::class.java), 0)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE, info.foregroundServiceType)
        assertFalse(info.exported)
    }
}
