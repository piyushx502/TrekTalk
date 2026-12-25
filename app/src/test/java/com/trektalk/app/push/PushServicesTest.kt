package com.trektalk.app.push

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.RemoteMessage
import com.trektalk.app.StartedByTest
import com.trektalk.shared.data.push.Manner
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.push.PhotoAlarm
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
    fun `the look for photos is planned without a question to the user, and replaced by the next plan`() {
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val before = alarms.scheduledAlarms.size
        val alarm = GlobalContext.get().get<PhotoAlarm>()
        alarm.planAt(2_000_000_000)
        alarm.planAt(2_000_003_600)
        assertEquals(before + 1, alarms.scheduledAlarms.size)
        val planned = alarms.scheduledAlarms.single { it.triggerAtMs == 2_000_003_600_000 }
        assertEquals(AlarmManager.RTC_WAKEUP, planned.type)
        assertTrue("it also comes while the phone lies still", planned.isAllowWhileIdle)
        val intent = shadowOf(planned.operation).savedIntent
        assertEquals(PhotoAlarmReceiver::class.java.name, intent.component?.className)
        // Without a squad there is nothing to look for, and nothing fails.
        app.sendBroadcast(intent)
        shadowOf(app.mainLooper).idle()
        assertEquals(emptySet<String>(), board.shown())
    }

    @Test
    fun `after a restart of the phone and an update, the app looks for photos again`() {
        for (action in listOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED,
        )) {
            val receivers = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertTrue(action, receivers.any { it.activityInfo.name == PhotoAlarmReceiver::class.java.name })
        }
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.RECEIVE_BOOT_COMPLETED in asked)
        // The gallery and the chooser for photos work without these.
        for (name in listOf("READ_MEDIA_IMAGES", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE")) {
            assertFalse(name, "android.permission.$name" in asked)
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
