package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.phone.KnownPlaces
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.summary
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrekRepositoryTest : PhonesTest() {
    private val phone = FakePhone()

    private fun TestScope.asha() = Phone(this, server(), "Asha")
    private fun Phone.treks() =
        TrekRepository(database.trekDao(), phone, EmptyCoroutineContext, EmptyCoroutineContext) {
            now() * 1000
        }

    @Test
    fun `an exact place wins until another one is two minutes newer`() = runTest {
        val asha = asha()
        val treks = asha.treks()
        assertNull(treks.lastPosition())

        fun latitude(gps: TrackPoint?, other: TrackPoint?): Double? {
            phone.places = KnownPlaces(gps, other)
            return treks.lastPosition()?.latitude
        }
        assertEquals(31.0, latitude(null, asha.at(31.0, 600)))
        assertEquals(30.0, latitude(asha.at(30.0, 600), null))
        assertEquals(30.0, latitude(asha.at(30.0, 119), asha.at(31.0)))
        assertEquals(31.0, latitude(asha.at(30.0, 120), asha.at(31.0)))
        assertEquals(30.0, latitude(asha.at(30.0), asha.at(31.0, 600)))
    }

    @Test
    fun `the newest saved point counts as an exact place`() = runTest {
        val asha = asha()
        val treks = asha.treks()
        val recorder = TrekRecorder(asha.database.trekDao(), asha.map) { asha.now() * 1000 }
        val trek = checkNotNull(recorder.begin(TrackingMode.Performance))
        recorder.add(asha.at(29.0, 60).copy(trekId = trek.id))
        recorder.add(asha.at(29.5, 30).copy(trekId = trek.id))

        phone.places = KnownPlaces(asha.at(30.0, 90), asha.at(31.0))
        assertEquals(29.5, treks.lastPosition()?.latitude)
        phone.places = KnownPlaces(asha.at(30.0, 10), null)
        assertEquals(30.0, treks.lastPosition()?.latitude)
    }

    @Test
    fun `an interrupted trek ends at its last point, and nothing restarts by itself after that`() = runTest {
        val asha = asha()
        val treks = asha.treks()
        val recorder = TrekRecorder(asha.database.trekDao(), asha.map) { asha.now() * 1000 }
        assertNull("there was no trek to continue", recorder.begin(null))
        val trek = checkNotNull(recorder.begin(TrackingMode.Endurance))
        recorder.add(asha.at(29.0).copy(trekId = trek.id, time = trek.startedAt + 60_500))
        assertEquals(trek.id, recorder.begin(null)?.id)
        assertEquals(trek.id, treks.unfinished.first()?.trek?.id)

        treks.finishInterrupted()
        assertNull(treks.unfinished.first())
        assertNull(recorder.begin(null))
        assertEquals(listOf(60_500L), treks.finished.first().map { it.trek.durationMillis })
    }

    @Test
    fun `the list gets the same numbers as the page of a trek, and remembers them`() = runTest {
        val asha = asha()
        val treks = asha.treks()
        val recorder = TrekRecorder(asha.database.trekDao(), asha.map) { asha.now() * 1000 }
        val trek = checkNotNull(recorder.begin(TrackingMode.Endurance))
        repeat(20) {
            recorder.add(asha.at(29.0 + it * 0.001).copy(trekId = trek.id, time = trek.startedAt + it * 60_000))
        }
        treks.finishInterrupted()
        assertNull(treks.known(trek.id))
        val listed = treks.finished.first { all -> all.isNotEmpty() && all.all { it.summary != null } }.single()
        val page = checkNotNull(treks.trek(trek.id).first())
        assertEquals(page.stats.distanceMeters, checkNotNull(listed.summary).distanceMeters, 0.0)
        assertEquals(page.summary(), listed.summary)
        assertEquals(listed, treks.known(trek.id))
        assertEquals("known at once", listed, treks.finished.first().single())
    }

    @Test
    fun `an open finished trek is not worked out again while the next one is recorded`() = runTest {
        val asha = asha()
        val treks = asha.treks()
        val recorder = TrekRecorder(asha.database.trekDao(), asha.map) { asha.now() * 1000 }
        val first = checkNotNull(recorder.begin(TrackingMode.Performance))
        recorder.add(asha.at(29.0).copy(trekId = first.id))
        recorder.finish()

        val seen = mutableListOf<TrekView?>()
        backgroundScope.launch { treks.trek(first.id).collect { seen += it } }
        runCurrent()
        assertEquals(listOf(1), seen.map { it?.points?.size })
        val second = checkNotNull(recorder.begin(TrackingMode.Performance))
        repeat(3) {
            recorder.add(asha.at(29.0 + it * 0.0001, 2L - it).copy(trekId = second.id))
            runCurrent()
        }
        assertEquals(1, seen.size)
        assertEquals(3, treks.unfinished.first()?.points?.size)
    }
}
