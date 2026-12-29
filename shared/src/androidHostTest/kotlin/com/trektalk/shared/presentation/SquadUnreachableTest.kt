package com.trektalk.shared.presentation

import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.shared.presentation.trek.TrekViewModel
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the Trek screen says that there is no connection. */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadUnreachableTest : PhonesTest() {
    private object NoControl : TrackingControl {
        override fun start(mode: TrackingMode) = Unit
        override fun changeMode(mode: TrackingMode) = Unit
        override fun finish() = Unit
        override fun followSos() = Unit
    }

    /** A phone in one squad, and what its Trek screen gets. */
    private inner class Trekker(val scope: TestScope, val server: FakeServer, val phone: Phone) {
        private val recorder = TrekRecorder(phone.database.trekDao(), phone.map) { phone.now() * 1000 }
        private val treks = TrekRepository(
            phone.database.trekDao(), FakePhone(), EmptyCoroutineContext, EmptyCoroutineContext,
        ) { phone.now() * 1000 }
        val model = TrekViewModel(
            treks, recorder, NoControl, phone.sos,
            WhereaboutsSource(phone.squads, phone.sos, treks, EmptyCoroutineContext, phone.now), phone.squads,
        )
        val seen = mutableListOf<TrekState>()
        val squad = TrekCompany.OneSquad(phone.squads.roomIds.single())
        val isUnreachable get() = model.state.value.isSquadUnreachable

        fun look(): Job = scope.backgroundScope.launch { model.state.collect { seen += it } }

        suspend fun record(company: TrekCompany?) {
            phone.squads.chooseCompany(company)
            recorder.begin(TrackingMode.Endurance)
            setRecording(true)
        }

        fun setRecording(isRecording: Boolean) {
            phone.isRecording.value = isRecording
            recorder.setRecording(isRecording)
            scope.runCurrent()
        }

        fun seconds(count: Long) {
            scope.advanceTimeBy(count * 1000)
            scope.runCurrent()
        }
    }

    private fun trek(test: suspend Trekker.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val server = server()
        val trekker = Trekker(this, server, creator(server))
        try {
            trekker.look()
            trekker.seconds(2)
            trekker.test()
        } finally {
            trekker.model.viewModelScope.cancel()
        }
    }

    @After
    fun reset() = Dispatchers.resetMain()

    @Test
    fun `it is said after 10 seconds, also while the phone tries again, and ends at once`() = trek {
        record(squad)
        seconds(60)
        assertFalse(isUnreachable)
        server.loseSignal()
        seconds(9)
        assertEquals(LinkState.NoConnection, phone.link())
        assertFalse("too early", isUnreachable)
        // By now the phone has tried again after 1, 2 and 4 seconds.
        seconds(1)
        assertTrue(isUnreachable)
        seconds(300)
        assertTrue(isUnreachable)
        server.signal = true
        while (phone.link() != LinkState.Connected) seconds(1)
        assertFalse(isUnreachable)
        val changes = seen.map { it.isSquadUnreachable }.zipWithNext().count { (old, new) -> old != new }
        assertEquals("it came and went once", 2, changes)
    }

    @Test
    fun `a short gap is not mentioned, and the next one is measured anew`() = trek {
        record(squad)
        repeat(3) {
            server.loseSignal()
            seconds(5)
            server.signal = true
            seconds(20)
            assertEquals(LinkState.Connected, phone.link())
        }
        assertTrue(seen.none { it.isSquadUnreachable })
    }

    @Test
    fun `starting to connect anew is not a connection`() = trek {
        record(squad)
        server.loseSignal()
        seconds(6)
        phone.active.value = false
        seconds(1)
        phone.active.value = true
        seconds(3)
        assertTrue(isUnreachable)
    }

    @Test
    fun `it is not said before a trek or after it`() = trek {
        phone.squads.chooseCompany(squad)
        server.loseSignal()
        seconds(60)
        assertFalse(isUnreachable)
        record(squad)
        seconds(9)
        assertFalse(isUnreachable)
        seconds(1)
        assertTrue(isUnreachable)
        setRecording(false)
        assertFalse(isUnreachable)
    }

    @Test
    fun `it is not said with only me or without a choice`() = trek {
        record(TrekCompany.OnlyMe)
        server.loseSignal()
        seconds(60)
        phone.squads.chooseCompany(null)
        seconds(60)
        assertTrue(seen.none { it.isSquadUnreachable })
        phone.squads.chooseCompany(squad)
        seconds(9)
        assertFalse("it is measured from the choice on", isUnreachable)
        seconds(1)
        assertTrue(isUnreachable)
        phone.squads.chooseCompany(TrekCompany.OnlyMe)
        seconds(0)
        assertFalse(isUnreachable)
    }

    @Test
    fun `it is not said about a squad that the phone is not in`() = trek {
        val room = squad.roomId
        record(TrekCompany.OneSquad("another"))
        server.loseSignal()
        seconds(60)
        assertFalse(isUnreachable)
        phone.squads.chooseCompany(squad)
        seconds(10)
        assertTrue(isUnreachable)
        phone.leave()
        seconds(0)
        assertFalse(isUnreachable)
        assertNull(phone.squads.link(room).first())
    }

    @Test
    fun `it is not said during an own SOS, and is there again after it`() = trek {
        record(squad)
        server.loseSignal()
        seconds(20)
        assertTrue(isUnreachable)
        phone.sos.start()
        seconds(0)
        assertTrue(model.state.value.isSosActive)
        seconds(60)
        assertFalse(isUnreachable)
        phone.sos.end()
        seconds(0)
        assertTrue(isUnreachable)
        assertTrue("never together with the SOS", seen.none { it.isSosActive && it.isSquadUnreachable })
    }

    @Test
    fun `it is known as soon as the phone is taken out`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val server = server()
        val trekker = Trekker(this, server, creator(server))
        try {
            trekker.record(trekker.squad)
            trekker.seconds(2)
            server.loseSignal()
            trekker.seconds(60)
            trekker.look()
            trekker.seconds(0)
            assertTrue(trekker.isUnreachable)
        } finally {
            trekker.model.viewModelScope.cancel()
        }
    }
}
