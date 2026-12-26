package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.trek.TrackingMode
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrekRecorderTest : PhonesTest() {
    private fun Phone.recorder() = TrekRecorder(database.trekDao(), map) { now() * 1000 }

    private fun Phone.saved(trekId: Long) = database.trekDao().points(trekId).map { it.latitude }

    @Test
    fun `points that found no storage are saved in their order as soon as there is some`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val trek = checkNotNull(recorder.begin(TrackingMode.Performance))
        val latitudes = List(300) { 30.0 + it * 0.001 }
        recorder.add(asha.at(latitudes.first()).copy(trekId = trek.id))
        asha.fillStorage("INSERT ON track_points")
        for (latitude in latitudes.drop(1).dropLast(1)) recorder.add(asha.at(latitude).copy(trekId = trek.id))
        assertEquals(latitudes.take(1), asha.saved(trek.id))

        asha.freeStorage()
        recorder.add(asha.at(latitudes.last()).copy(trekId = trek.id))
        assertEquals(latitudes, asha.saved(trek.id))
    }

    @Test
    fun `a trek is not finished before its last points are saved`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val trek = checkNotNull(recorder.begin(TrackingMode.Performance))
        recorder.add(asha.at(30.0).copy(trekId = trek.id))
        asha.fillStorage("INSERT ON track_points")
        recorder.add(asha.at(30.1).copy(trekId = trek.id))
        assertThrows(RuntimeException::class.java) { recorder.finish() }
        assertEquals(trek.id, asha.database.trekDao().findUnfinished()?.id)

        asha.freeStorage()
        recorder.finish()
        assertNull(asha.database.trekDao().findUnfinished())
        assertEquals(listOf(30.0, 30.1), asha.saved(trek.id))
    }

    @Test
    fun `the squad sees where somebody is even if their storage is full`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.trekTogether()
        val recorder = asha.recorder()
        val trek = checkNotNull(recorder.begin(TrackingMode.Performance))
        asha.fillStorage("INSERT ON track_points")
        recorder.add(asha.at(30.5).copy(trekId = trek.id))
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(30.5, ravi.squads.positions.first().single().latitude, 0.0001)
    }

    @Test
    fun `nothing is added to a trek that is over`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val treks = TrekRepository(
            asha.database.trekDao(), FakePhone(), EmptyCoroutineContext, EmptyCoroutineContext,
        ) { asha.now() * 1000 }
        val first = checkNotNull(recorder.begin(TrackingMode.Performance))
        recorder.add(asha.at(30.0).copy(trekId = first.id))
        treks.finishInterrupted()
        recorder.add(asha.at(30.1).copy(trekId = first.id))
        assertEquals(listOf(30.0), asha.saved(first.id))

        val second = checkNotNull(recorder.begin(TrackingMode.Performance))
        assertNotEquals(first.id, second.id)
        treks.finishInterrupted()
        recorder.add(asha.at(30.2).copy(trekId = second.id))
        assertEquals("it had no point and was removed", emptyList<Double>(), asha.saved(second.id))
    }
}
