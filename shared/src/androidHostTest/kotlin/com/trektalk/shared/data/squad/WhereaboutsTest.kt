package com.trektalk.shared.data.squad

import com.trektalk.shared.data.phone.KnownPlaces
import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.data.trek.TrekRepository
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WhereaboutsTest : PhonesTest() {
    private var looks = 0
    private val status = object : PhoneStatus {
        override fun batteryPercent() = 50
        override fun knownPlaces(): KnownPlaces {
            looks++
            return KnownPlaces(null, null)
        }
    }

    private fun Phone.source(scope: CoroutineScope? = null): WhereaboutsSource {
        val treks = TrekRepository(database.trekDao(), status, EmptyCoroutineContext, EmptyCoroutineContext) {
            now() * 1000
        }
        return WhereaboutsSource(squads, sos, treks, EmptyCoroutineContext, now, scope)
    }

    @Test
    fun `the time goes on once a second`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val seen = mutableListOf<Whereabouts>()
        backgroundScope.launch { asha.source().whereabouts.collect { seen += it } }
        runCurrent()
        seen.clear()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(asha.now(), seen.last().now)
        assertEquals(10, seen.map { it.now }.distinct().size)
        assertTrue("${seen.size} with 3 looks at the position", seen.size <= 13)
    }

    @Test
    fun `two who look at the same time share one look, and nobody looks after them`() = runTest {
        val asha = Phone(this, server(), "Asha")
        val source = asha.source(backgroundScope)
        val first = backgroundScope.launch { source.whereabouts.collect {} }
        runCurrent()
        val seen = mutableListOf<Whereabouts>()
        val second = backgroundScope.launch { source.whereabouts.collect { seen += it } }
        runCurrent()
        assertEquals("there at once", asha.now(), seen.last().now)
        val third = backgroundScope.launch { source.position.collect {} }
        advanceTimeBy(9_500)
        assertEquals(4, looks)

        listOf(first, second, third).forEach { it.cancel() }
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(4, looks)
        assertEquals("nothing old", asha.now(), source.whereabouts.first().now)
        assertNull(source.whereabouts.first().position)
    }
}
