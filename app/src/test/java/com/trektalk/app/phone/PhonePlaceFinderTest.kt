package com.trektalk.app.phone

import android.Manifest
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import com.trektalk.shared.data.chat.PlaceFinder.Result
import java.time.Duration
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

private const val GPS = LocationManager.GPS_PROVIDER
private const val NETWORK = LocationManager.NETWORK_PROVIDER

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class PhonePlaceFinderTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = shadowOf(app.getSystemService(LocationManager::class.java))
    private val finder = PhonePlaceFinder(app, EmptyCoroutineContext)

    @Before
    fun prepare() {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(GPS, true)
        manager.setProviderEnabled(NETWORK, true)
    }

    private fun location(provider: String, meters: Float, secondsAgo: Long = 0, latitude: Double = 19.1) =
        Location(provider).apply {
            this.latitude = latitude
            longitude = 73.5
            accuracy = meters
            time = System.currentTimeMillis() - secondsAgo * 1000
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - secondsAgo * 1_000_000_000
        }

    private fun TestScope.arrives(location: Location) {
        manager.simulateLocation(location)
        shadowOf(app.mainLooper).idle()
        runCurrent()
    }

    private fun TestScope.search(): Deferred<Result> = async { finder.find() }.also { runCurrent() }

    /** The clock of the phone and the one of the test go together. */
    private fun TestScope.seconds(count: Long) = repeat(count.toInt()) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun Result.meters() = (this as Result.Found).place.accuracy

    private fun assertQuiet() {
        for (name in listOf(GPS, NETWORK)) assertEquals(0, manager.getLocationRequests(name).size)
    }

    @Test
    fun `an exact place is taken at once, and nothing listens any more`() = runTest {
        val result = search()
        assertEquals(1, manager.getLocationRequests(GPS).size)
        arrives(location(GPS, 8f))
        val place = (result.await() as Result.Found).place
        assertEquals(listOf(19.1, 73.5, 8f), listOf(place.latitude, place.longitude, place.accuracy))
        assertTrue(System.currentTimeMillis() / 1000 - place.time in 0..2)
        assertEquals(0, currentTime)
        assertQuiet()
    }

    @Test
    fun `a new position that the phone knows already, as during a trek, needs no waiting`() = runTest {
        manager.setLastKnownLocation(GPS, location(GPS, 6f, secondsAgo = 5))
        assertEquals(6f, finder.find().meters())
        assertEquals(0, currentTime)
    }

    @Test
    fun `an inexact place gets 10 seconds to become better`() = runTest {
        val result = search()
        arrives(location(NETWORK, 900f))
        seconds(4)
        arrives(location(GPS, 60f))
        arrives(location(NETWORK, 800f))
        assertFalse(result.isCompleted)
        seconds(7)
        assertEquals(60f, result.await().meters())
        assertQuiet()
    }

    @Test
    fun `an old place is never sent as if it were new`() = runTest {
        manager.setLastKnownLocation(GPS, location(GPS, 5f, secondsAgo = 61))
        val result = search()
        seconds(29)
        assertFalse(result.isCompleted)
        seconds(2)
        assertEquals(Result.NotFound, result.await())
        assertQuiet()
    }

    @Test
    fun `a place that gets too old while waiting does not count`() = runTest {
        manager.setLastKnownLocation(GPS, location(GPS, 50f, secondsAgo = 55))
        val result = search()
        seconds(15)
        assertFalse(result.isCompleted)
        arrives(location(NETWORK, 500f))
        assertEquals(500f, result.await().meters())
    }

    @Test
    fun `it says why there is no place`() = runTest {
        manager.setLocationEnabled(false)
        assertEquals(Result.SwitchedOff, finder.find())
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertEquals(Result.NotAllowed, finder.find())
    }

    @Test
    fun `whoever closes the page ends the search`() = runTest {
        val result = search()
        assertEquals(1, manager.getLocationRequests(GPS).size)
        result.cancel()
        runCurrent()
        assertQuiet()
    }
}
