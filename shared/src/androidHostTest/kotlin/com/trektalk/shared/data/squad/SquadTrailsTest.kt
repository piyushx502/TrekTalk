package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.toEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The way of one phone, seen from another. */
class SquadTrailsTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) = testScheduler.run {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    /** GPS has the right time on every phone. One that [isOld] never answers. */
    private fun TestScope.walk(phone: Phone, vararg latitudes: Double, pause: Long = 12, isOld: Boolean = false) {
        for (latitude in latitudes) {
            val point = phone.at(latitude, secondsAgo = phone.clockError)
            val dao = phone.database.trekDao()
            if (!isOld) dao.insertPoint(point.copy(trekId = dao.resumeOrStart(0, TrackingMode.Endurance).id).toEntity())
            phone.map.share(point)
            seconds(pause)
        }
    }

    /** The parts of each trail that shows. */
    private suspend fun Phone.sees() =
        trails.shown.first().values.map { way -> way.map { part -> part.map { it.latitude } } }

    private fun Phone.tap(other: Phone) = trails.tap(other.store.senderId(other.squads.roomIds.single()))

    @Test
    fun `a slow clock sends the whole way, but nothing from before the trek`() = comesLate(clockError = -600)

    @Test
    fun `a fast clock loses nothing`() = comesLate(clockError = 600)

    private fun comesLate(clockError: Long) = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.clockError = clockError
        ravi.server.goOffline()
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        walk(asha, 27.0, 27.001, pause = 60)
        asha.trekTogether()
        seconds(2)
        walk(asha, 28.0, 28.001)
        ravi.server.goOnline()
        seconds(90)
        walk(asha, 28.002)
        assertEquals("none shows by itself", emptyList<Any>(), ravi.sees())
        ravi.tap(asha)
        assertEquals(listOf(listOf(listOf(28.0, 28.001, 28.002))), ravi.sees())
        asha.squads.chooseCompany(null)
        asha.isRecording.value = false
        seconds(2)
        assertEquals(emptyList<Any>(), ravi.sees())
    }

    @Test
    fun `a gap stays until the phone answers`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.trekTogether()
        seconds(2)
        walk(asha, 28.0, pause = 120, isOld = true)
        walk(asha, 28.001, 28.00101, 28.002, isOld = true)
        ravi.tap(asha)
        assertEquals(listOf(listOf(listOf(28.0), listOf(28.001, 28.002))), ravi.sees())
        walk(asha, 28.003, 28.004, 28.005, pause = 50)
        assertEquals(listOf(listOf(listOf(28.003, 28.004, 28.005))), ravi.sees())
        ravi.tap(asha)
        assertEquals(emptyList<Any>(), ravi.sees())
    }
}
