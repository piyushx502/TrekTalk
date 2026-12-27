package com.trektalk.app.phone

import android.app.Application
import android.location.Location
import android.location.LocationManager
import com.trektalk.shared.data.phone.Motion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PhoneSteadyPlaceTest {
    private var still = true
    private val place = PhoneSteadyPlace(
        object : Motion {
            override fun listen(who: Any) = Unit
            override fun stop(who: Any) = Unit
            override fun isStill() = still
        },
    )
    private var second = 0L

    private fun seen(at: Double, provider: String = LocationManager.GPS_PROVIDER, speed: Float = 0f): Double {
        val measured = Location(provider).apply {
            latitude = at
            longitude = 77.0
            accuracy = 10f
            this.speed = speed
            elapsedRealtimeNanos = ++second * 1_000_000_000
        }
        return place.shown(measured).latitude.also { assertEquals("not changed", at, measured.latitude, 0.0) }
    }

    @Test
    fun `the dot stays while the phone is still, and goes on with it`() {
        // 0.0001 degrees are about 11 m.
        assertEquals(listOf(30.0, 30.0, 30.0), listOf(30.0, 30.0004, 29.9997).map { seen(it) })
        still = false
        assertEquals(30.0004, seen(30.0004), 0.0)
        still = true
        assertEquals("a cable car", 30.0008, seen(30.0008, speed = 4f), 0.0)
    }

    @Test
    fun `a place from the network does not move the dot while GPS is fresh`() {
        still = false
        seen(30.0)
        assertEquals(30.0, seen(30.002, LocationManager.NETWORK_PROVIDER), 0.0)
        second += 60
        assertEquals("GPS is lost", 30.002, seen(30.002, LocationManager.NETWORK_PROVIDER), 0.0)
    }
}
