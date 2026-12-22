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
}
