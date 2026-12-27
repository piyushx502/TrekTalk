package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals

class GpsSignalTest {
    @Test
    fun `without a fresh position it is looking`() {
        assertEquals(GpsSignal.Looking, gpsSignal(null, null))
        assertEquals(GpsSignal.Looking, gpsSignal(null, 0))
        assertEquals(GpsSignal.Looking, gpsSignal(5f, 10_001))
        assertEquals(GpsSignal.Ready(5), gpsSignal(5f, 10_000))
    }

    @Test
    fun `worse than 20 metres is inexact, in whole metres`() {
        assertEquals(GpsSignal.Ready(20), gpsSignal(20.4f, 0))
        assertEquals(GpsSignal.Inexact(21), gpsSignal(20.6f, 0))
        assertEquals(GpsSignal.Inexact(40), gpsSignal(40f, 0))
        assertEquals(GpsSignal.Ready(6), gpsSignal(6.2f, 0))
    }

    @Test
    fun `another state is shown only after it has held for two seconds`() {
        val steady = Steady<GpsSignal>(GpsSignal.Looking) { it::class }
        val ready = GpsSignal.Ready(6)
        val inexact = GpsSignal.Inexact(40)
        assertEquals(GpsSignal.Looking, steady.next(ready, 0))
        assertEquals(GpsSignal.Looking, steady.next(ready, 1_999))
        assertEquals(ready, steady.next(ready, 2_000))
        assertEquals(ready, steady.next(inexact, 3_000))
        assertEquals(ready, steady.next(ready, 4_000))
        assertEquals(ready, steady.next(inexact, 5_000), "the time begins anew")
        assertEquals(ready, steady.next(inexact, 6_999))
        assertEquals(inexact, steady.next(inexact, 7_000))
    }

    @Test
    fun `the number of metres does not change at every reading`() {
        val steady = Steady<GpsSignal>(GpsSignal.Ready(6)) { it::class }
        assertEquals(GpsSignal.Ready(7), steady.next(GpsSignal.Ready(7), 0))
        assertEquals(GpsSignal.Ready(7), steady.next(GpsSignal.Ready(8), 1_000))
        assertEquals(GpsSignal.Ready(8), steady.next(GpsSignal.Ready(8), 2_000))
    }
}
