package com.trektalk.shared.storage

import android.app.Application
import androidx.room.Room
import com.trektalk.shared.domain.trek.TrackingMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val HOUR = 3_600_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrekDaoTest {
    private fun open() = Room.databaseBuilder(RuntimeEnvironment.getApplication(), TrekDatabase::class.java, "test.db")
        .allowMainThreadQueries().build()

    private var database = open()
    private val dao get() = database.trekDao()

    @After
    fun close() = database.close()

    private fun addPoint(trekId: Long, time: Long) = dao.insertPoint(
        TrackPointEntity(
            trekId = trekId, time = time, latitude = 30.0, longitude = 77.0,
            accuracy = 5f, altitude = null, speed = null, bearing = null,
        ),
    )

    @Test
    fun `an unfinished trek and its points survive a restart`() = runBlocking {
        val trek = dao.resumeOrStart(1_000, TrackingMode.Performance)
        addPoint(trek.id, 2_000)
        database.close()
        database = open()

        assertEquals(trek, dao.resumeOrStart(9_000, TrackingMode.Endurance))
        assertEquals(1, dao.observePoints(trek.id).first().size)
    }

    @Test
    fun `a finished trek is deleted with its points, and no other`() = runBlocking {
        val first = dao.resumeOrStart(1_000, TrackingMode.Endurance)
        addPoint(first.id, 5_000)
        dao.finish(6_000, interrupted = false)
        val second = dao.resumeOrStart(7_000, TrackingMode.Endurance)
        addPoint(second.id, 8_000)
        dao.finish(9_000, interrupted = false)

        assertEquals(1, dao.deleteFinishedTrek(first.id))
        assertEquals(emptyList<TrackPointEntity>(), dao.points(first.id))
        assertEquals(listOf(second.id), dao.observeFinished().first().map { it.id })
        assertEquals(1, dao.points(second.id).size)
    }

    @Test
    fun `a trek that is not over cannot be deleted`() = runBlocking {
        val trek = dao.resumeOrStart(1_000, TrackingMode.Endurance)
        addPoint(trek.id, 5_000)

        assertEquals(0, dao.deleteFinishedTrek(trek.id))
        assertEquals(trek, dao.findUnfinished())
        assertEquals(1, dao.points(trek.id).size)
    }

    @Test
    fun `an interrupted trek ends at its last point`() = runBlocking {
        val trek = dao.resumeOrStart(1_000, TrackingMode.Endurance)
        addPoint(trek.id, 5_000)
        dao.finish(90_000, interrupted = true)

        assertNull(dao.findUnfinished())
        assertEquals(5_000L, dao.observeFinished().first().single().endedAt)
    }

    @Test
    fun `a finished trek ends now and the next start is a new trek`() = runBlocking {
        val first = dao.resumeOrStart(1_000, TrackingMode.Endurance)
        addPoint(first.id, 5_000)
        dao.finish(6_000, interrupted = false)
        val second = dao.resumeOrStart(7_000, TrackingMode.Endurance)

        assertEquals(6_000L, dao.observeTrek(first.id).first()?.endedAt)
        assertEquals(first.id + 1, second.id)
    }

    @Test
    fun `a trek without points is not kept`() = runBlocking {
        dao.resumeOrStart(1_000, TrackingMode.Endurance)
        dao.finish(6_000, interrupted = false)
        assertEquals(emptyList<TrekEntity>(), dao.observeFinished().first())
    }

    @Test
    fun `a clock that was fast at the start and was corrected does not shorten the trek`() = runBlocking {
        val trek = dao.resumeOrStart(8 * HOUR, TrackingMode.Endurance)
        addPoint(trek.id, 5 * HOUR + 60_000)
        addPoint(trek.id, 9 * HOUR - 1_000)
        dao.finish(9 * HOUR, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(5 * HOUR + 60_000, finished.startedAt)
        assertEquals(9 * HOUR, finished.endedAt)
    }

    @Test
    fun `a clock that stays fast does not make the trek longer`() = runBlocking {
        val trek = dao.resumeOrStart(8 * HOUR, TrackingMode.Endurance)
        addPoint(trek.id, 5 * HOUR)
        addPoint(trek.id, 9 * HOUR - 1_000)
        dao.finish(12 * HOUR, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(5 * HOUR, finished.startedAt)
        assertEquals(9 * HOUR, finished.endedAt)
    }

    @Test
    fun `an interrupted trek keeps its time although the clock was fast`() = runBlocking {
        val trek = dao.resumeOrStart(8 * HOUR, TrackingMode.Endurance)
        addPoint(trek.id, 5 * HOUR)
        addPoint(trek.id, 6 * HOUR)
        dao.finish(20 * HOUR, interrupted = true)

        assertEquals(HOUR, dao.observeFinished().first().single().toTrek().durationMillis)
    }

    @Test
    fun `a trek never ends before its last point`() = runBlocking {
        val trek = dao.resumeOrStart(1_000, TrackingMode.Endurance)
        addPoint(trek.id, 5_000)
        dao.finish(3_000, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(1_000L, finished.startedAt)
        assertEquals(5_000L, finished.endedAt)
    }

    @Test
    fun `a first position that is a little old changes nothing`() = runBlocking {
        val trek = dao.resumeOrStart(8 * HOUR, TrackingMode.Endurance)
        addPoint(trek.id, 8 * HOUR - 20_000)
        dao.finish(9 * HOUR, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(8 * HOUR, finished.startedAt)
        assertEquals(9 * HOUR, finished.endedAt)
    }

    @Test
    fun `a wrong date from GPS does not move the trek by years`() = runBlocking {
        val start = 500_000 * HOUR
        val trek = dao.resumeOrStart(start, TrackingMode.Endurance)
        addPoint(trek.id, start - 1024 * 7 * 24 * HOUR)
        dao.finish(start + HOUR, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(start, finished.startedAt)
        assertEquals(start + HOUR, finished.endedAt)
    }

    @Test
    fun `a clock that is slow does not make the trek longer`() = runBlocking {
        val trek = dao.resumeOrStart(5 * HOUR, TrackingMode.Endurance)
        addPoint(trek.id, 8 * HOUR + 60_000)
        addPoint(trek.id, 9 * HOUR - 1_000)
        dao.finish(6 * HOUR, interrupted = false)

        val finished = dao.observeFinished().first().single()
        assertEquals(8 * HOUR - 1_000, finished.startedAt)
        assertEquals(9 * HOUR - 1_000, finished.endedAt)
    }
}
