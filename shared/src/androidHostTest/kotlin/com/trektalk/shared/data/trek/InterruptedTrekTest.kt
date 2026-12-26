package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.trek.TrackingMode
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterruptedTrekTest : PhonesTest() {
    @Test
    fun `with a full storage an interrupted trek waits until its last points can be saved`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val dao = asha.database.trekDao()
        val sql = asha.database.openHelper.writableDatabase
        val recorder = TrekRecorder(dao, asha.map) { asha.now() * 1000 }
        var timesOver = 0
        val treks = TrekRepository(
            dao, FakePhone(), EmptyCoroutineContext, EmptyCoroutineContext, { timesOver++ },
            { recorder.saveWaiting() },
        ) { asha.now() * 1000 }
        val trek = checkNotNull(recorder.begin(TrackingMode.Performance))
        recorder.add(asha.at(30.0).copy(trekId = trek.id))
        sql.execSQL("CREATE TRIGGER storage_full BEFORE INSERT ON track_points BEGIN SELECT RAISE(ABORT, 'full'); END")
        recorder.add(asha.at(30.1).copy(trekId = trek.id))
        treks.finishInterrupted()
        assertEquals(trek.id, dao.findUnfinished()?.id)
        assertEquals(0, timesOver)

        sql.execSQL("DROP TRIGGER storage_full")
        treks.finishInterrupted()
        assertNull(dao.findUnfinished())
        assertEquals(1, timesOver)
        assertEquals(listOf(30.0, 30.1), dao.points(trek.id).map { it.latitude })
    }
}
