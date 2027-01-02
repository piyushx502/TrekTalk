package com.trektalk.app.tracking

import android.Manifest
import android.app.*
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import android.location.LocationManager
import android.os.*
import com.trektalk.app.*
import com.trektalk.app.push.Tap
import com.trektalk.app.push.tapOf
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.trek.TrackingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val INTERRUPTED = 2

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = StartedByTest::class)
class TrackingServiceTest {
    private val app = RuntimeEnvironment.getApplication()
    private val treks: TrekRepository = GlobalContext.get().get()
    private val recorder: TrekRecorder = GlobalContext.get().get()
    private var service = newService()

    private fun newService() = Robolectric.buildService(TrackingService::class.java).create().get()

    @After
    fun stop() {
        service.onDestroy()
        stopApp()
    }

    private fun allowLocation() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    /** The service works on a thread of its own. */
    private fun looper(): Looper {
        val thread = TrackingService::class.java.getDeclaredField("thread").apply { isAccessible = true }
        return (thread.get(service) as HandlerThread).looper
    }

    private fun start(startId: Int, mode: TrackingMode? = TrackingMode.Performance) {
        val intent = mode?.let {
            Intent(app, TrackingService::class.java).putExtra(TrackingService.EXTRA_MODE, it.name)
        }
        service.onStartCommand(intent, 0, startId)
        shadowOf(looper()).idle()
    }

    private fun arriveAt(latitude: Double) {
        val location = Location(LocationManager.GPS_PROVIDER)
        location.latitude = latitude
        location.longitude = 77.0
        location.accuracy = 5f
        location.time = System.currentTimeMillis()
        Handler(looper()).post { service.onLocationChanged(location) }
        shadowOf(looper()).idle()
    }

    private fun followSos(startId: Int): Int {
        val intent = Intent(app, TrackingService::class.java).setAction(TrackingService.ACTION_SOS)
        val result = service.onStartCommand(intent, 0, startId)
        shadowOf(looper()).idle()
        return result
    }

    /** The storage answers on threads of its own. */
    private fun waitFor(what: String, isTrue: () -> Boolean) {
        repeat(500) {
            shadowOf(looper()).idle()
            if (isTrue()) return
            Thread.sleep(10)
        }
        throw AssertionError(what)
    }

    private fun requests() = shadowOf(app.getSystemService(LocationManager::class.java))
        .getLegacyLocationRequests(LocationManager.GPS_PROVIDER).map { it.intervalMillis }

    @Test
    fun `an SOS without a trek measures the position, starts no trek and ends with the SOS`() {
        allowLocation()
        val sos: SosCenter = GlobalContext.get().get()
        sos.start()
        waitFor("saved") { runBlocking { sos.savedOwn.first() } != null }
        assertEquals("the same order again after a kill", Service.START_REDELIVER_INTENT, followSos(1))
        arriveAt(32.5)
        assertEquals(32.5, runBlocking(Dispatchers.IO) { treks.lastPosition() }?.latitude)
        assertNull(unfinishedId())
        assertFalse(recorder.isRecording.value)
        assertTrue(recorder.isFollowingSos.value)
        assertEquals(listOf(TrackingMode.Endurance.intervalMillis), requests())
        val shown = shadowOf(service).lastForegroundNotification
        assertEquals(app.getString(R.string.sos_on_title), shadowOf(shown).contentTitle)
        shown.contentIntent.send()
        assertEquals(Tap.OwnSos, tapOf(shadowOf(app).nextStartedActivity))
        assertFalse(shadowOf(service).isStoppedBySelf)

        sos.end()
        waitFor("stopped") { shadowOf(service).isStoppedBySelf }
        assertEquals(emptyList<Long>(), requests())
        assertFalse(recorder.isFollowingSos.value)
    }

    @Test
    fun `a trek that is started during an SOS records as usual`() {
        allowLocation()
        val sos: SosCenter = GlobalContext.get().get()
        sos.start()
        waitFor("saved") { runBlocking { sos.savedOwn.first() } != null }
        followSos(1)
        start(2, TrackingMode.Performance)
        arriveAt(32.0)
        assertEquals(1, points(checkNotNull(unfinishedId())))
        assertTrue(recorder.isRecording.value)
        assertFalse(recorder.isFollowingSos.value)
        sos.end()
        waitFor("ended") { runBlocking { sos.savedOwn.first() } == null }
        assertEquals("only the order of the SOS is over, so the trek goes on", 1, shadowOf(service).stopSelfId)
        // Changes nothing during a trek, which must go on after a kill.
        assertEquals(Service.START_STICKY, followSos(3))
        assertEquals(listOf(TrackingMode.Performance.intervalMillis), requests())
    }

    @Test
    fun `another mode counts for the same trek, without a new one`() {
        allowLocation()
        start(1, TrackingMode.Endurance)
        val trekId = checkNotNull(unfinishedId())
        arriveAt(32.0)
        val change = Intent(app, TrackingService::class.java).setAction(TrackingService.ACTION_MODE)
            .putExtra(TrackingService.EXTRA_MODE, TrackingMode.Performance.name)
        assertEquals(Service.START_STICKY, service.onStartCommand(change, 0, 2))
        shadowOf(looper()).idle()
        Thread.sleep(1_100) // Otherwise it would count as a jump.
        arriveAt(32.00001)
        val trek = runBlocking { checkNotNull(treks.unfinished.first()).trek }
        assertEquals(trekId, trek.id)
        assertEquals(TrackingMode.Performance, trek.mode)
        assertEquals(2, points(trekId))
        assertTrue(recorder.isRecording.value)
        val requests = shadowOf(app.getSystemService(LocationManager::class.java))
            .getLegacyLocationRequests(LocationManager.GPS_PROVIDER)
        assertEquals(listOf(TrackingMode.Performance.intervalMillis), requests.map { it.intervalMillis })
    }

    private fun unfinishedId() = runBlocking { treks.unfinished.first()?.trek?.id }
    private fun points(trekId: Long) = runBlocking { treks.trek(trekId).first()?.points?.size }
    private fun notice(): Notification? =
        shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(INTERRUPTED)

    @Test
    fun `the notification of a trek leads to the SOS button, and sends nothing by itself`() {
        allowLocation()
        start(startId = 1)
        val sos = checkNotNull(shadowOf(service).lastForegroundNotification.actions).single()
        assertEquals(app.getString(R.string.widget_sos), sos.title.toString())
        sos.actionIntent.send()
        assertEquals(Tap.TrekTab, tapOf(shadowOf(app).nextStartedActivity))
        assertNull(runBlocking { GlobalContext.get().get<SosCenter>().savedOwn.first() })
    }

    @Test
    fun `a trek that is over gets no more points, and the recording stops`() {
        allowLocation()
        start(startId = 1)
        arriveAt(30.0)
        val trekId = checkNotNull(unfinishedId())
        assertTrue(recorder.isRecording.value)
        runBlocking { treks.finishInterrupted() }
        arriveAt(30.0001)
        assertEquals(1, points(trekId))
        assertFalse(recorder.isRecording.value)
        assertEquals("a newer start would go on", 1, shadowOf(service).stopSelfId)
    }

    @Test
    fun `a new trek can start although the old recording has not noticed its end`() {
        allowLocation()
        start(startId = 1)
        arriveAt(30.0)
        val first = checkNotNull(unfinishedId())
        start(startId = 2)
        assertEquals("a second start changes nothing", first, unfinishedId())
        runBlocking { treks.finishInterrupted() }

        start(startId = 3)
        val second = checkNotNull(unfinishedId())
        assertNotEquals(first, second)
        arriveAt(31.0)
        assertEquals(1, points(first))
        assertEquals(1, points(second))
        assertTrue(recorder.isRecording.value)
    }

    @Test
    fun `whoever takes away the exact location is told that the trek was interrupted`() {
        allowLocation()
        start(startId = 1)
        arriveAt(30.0)
        assertNull(notice())
        service.onDestroy()

        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        service = newService()
        start(startId = 1, mode = null)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNotNull(notice())
    }

    @Test
    fun `without an unfinished trek nothing is said`() {
        start(startId = 1, mode = null)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNull(notice())
    }

    @Test
    fun `a trek that cannot be saved does not end the measuring for an SOS`() {
        allowLocation()
        val sos: SosCenter = GlobalContext.get().get()
        sos.start()
        waitFor("saved") { runBlocking { sos.savedOwn.first() } != null }
        followSos(1)
        val file = app.getDatabasePath(app.databaseList().first { it.endsWith(".db") })
        fun inStorage(order: String) =
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL(order) }
        inStorage("CREATE TRIGGER full_storage BEFORE INSERT ON treks BEGIN SELECT RAISE(ABORT, 'full'); END")
        start(2)
        inStorage("DROP TRIGGER full_storage")
        assertFalse(recorder.isRecording.value)
        assertTrue(recorder.isFollowingSos.value)
        assertEquals(listOf(TrackingMode.Endurance.intervalMillis), requests())
        assertFalse(shadowOf(service).isStoppedBySelf)
    }
}
