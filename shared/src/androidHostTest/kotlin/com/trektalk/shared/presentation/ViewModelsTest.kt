package com.trektalk.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.maps.OfflineMaps
import com.trektalk.shared.data.phone.FakePhone
import com.trektalk.shared.data.phone.KnownPlaces
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.maps.SizeCheck
import com.trektalk.shared.domain.maps.expectedBytes
import com.trektalk.shared.domain.sos.TextAsk
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.network.AppError
import com.trektalk.shared.presentation.history.HistoryViewModel
import com.trektalk.shared.presentation.history.TrekDetailsEffect
import com.trektalk.shared.presentation.history.TrekDetailsViewModel
import com.trektalk.shared.presentation.maps.OfflineMapsEffect
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadEffect
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.shared.presentation.voice.VoiceEffect
import com.trektalk.shared.presentation.voice.VoiceViewModel
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest : PhonesTest() {
    private val viewModels = mutableListOf<ViewModel>()
    private val commands = mutableListOf<String>()
    private val status = FakePhone()

    private val control = object : TrackingControl {
        override fun start(mode: TrackingMode) {
            commands += "start $mode"
        }

        override fun changeMode(mode: TrackingMode) {
            commands += "mode $mode"
        }

        override fun finish() {
            commands += "finish"
        }

        override fun followSos() {
            commands += "follow SOS"
        }
    }

    private fun runModels(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            test()
        } finally {
            viewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    @After
    fun reset() = Dispatchers.resetMain()

    private fun <T : ViewModel> T.used(): T = also { viewModels += it }

    /** What a screen does: it keeps looking at the state. */
    private fun <T> TestScope.show(flow: Flow<T>): List<T> {
        val seen = mutableListOf<T>()
        backgroundScope.launch { flow.collect { seen += it } }
        runCurrent()
        return seen
    }

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private fun Phone.recorder() = TrekRecorder(database.trekDao(), map) { now() * 1000 }
    private fun Phone.treks() =
        TrekRepository(database.trekDao(), status, EmptyCoroutineContext, EmptyCoroutineContext) {
            now() * 1000
        }
    private fun Phone.whereabouts() = WhereaboutsSource(squads, sos, treks(), EmptyCoroutineContext, now)
    private fun Phone.sosModel(recorder: TrekRecorder = recorder()) =
        SosViewModel(sos, squads, store, recorder, control, whereabouts(), texts).used()

    @Test
    fun `the squad screen creates a squad, offers invites and shows problems`() = runModels {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        val model = SquadViewModel(ravi.squads, ravi.recorder()).used()
        val effects = show(model.effects)
        assertEquals("Ravi", model.state.value.name)
        assertTrue(model.state.value.squads.isEmpty())

        model.offerInvite("hello")
        model.offerInvite("Join us: ${asha.invite().toLink()}")
        runCurrent()
        assertEquals(asha.invite().roomId, model.state.value.offered?.roomId)
        model.declineInvite()
        runCurrent()
        assertNull(model.state.value.offered)

        server.signal = false
        model.create("Family", 3)
        runCurrent()
        assertFalse(model.state.value.isBusy)
        server.signal = true
        model.create("Family", 3)
        seconds(2)
        val squad = model.state.value.squads.single()
        assertEquals(Role.Creator, squad.role)
        assertEquals("Family", squad.title)
        assertNull("live talk needs a trek", model.state.value.talkRoomId)
        model.offerInvite(squad.invite.toLink())
        runCurrent()
        assertEquals(
            listOf(
                SquadEffect.InviteNotValid,
                SquadEffect.ShowProblem(SquadProblem.NoConnection),
                SquadEffect.Created(squad.roomId),
                SquadEffect.AlreadyInSquad,
            ),
            effects,
        )
    }

    @Test
    fun `a name that is too long for a message is not taken`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val model = SquadViewModel(asha.squads, asha.recorder()).used()
        model.setName("आशा")
        model.setName("आ".repeat(100))
        runCurrent()
        assertEquals("आशा", model.state.value.name)
    }

    @Test
    fun `a build without a server says so`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val model = SquadViewModel(null, asha.recorder()).used()
        model.create("Family", 0)
        model.setName("Someone")
        runCurrent()
        assertFalse(model.state.value.isSetUp)
    }

    @Test
    fun `a failing microphone is reported once`() = runModels {
        val (asha) = squadOf(server(), "Ravi")
        asha.trekTogether()
        val model = VoiceViewModel(asha.voice).used()
        val effects = show(model.effects)
        asha.microphone.isBroken = true
        model.startTalking()
        seconds(2)
        assertFalse(model.state.value.isTalking)
        assertEquals(listOf(VoiceEffect.MicrophoneFailed), effects)

        asha.microphone.isBroken = false
        model.startTalking()
        seconds(2)
        assertTrue(model.state.value.isTalking)
        model.stopTalking()
        seconds(2)
        assertFalse(model.state.value.isTalking)
        assertEquals(1, effects.size)
    }

    @Test
    fun `without signal, calling comes first after 30 seconds`() = runModels {
        val server = server()
        val (asha) = squadOf(server, "Ravi")
        val model = asha.sosModel()
        show(model.state)
        server.signal = false
        model.start()
        seconds(10)
        assertTrue(model.state.value.isOwnShown)
        assertFalse(model.state.value.isSent)
        assertFalse(model.state.value.shouldCallInstead)
        seconds(21)
        assertTrue(model.state.value.shouldCallInstead)

        server.signal = true
        seconds(120)
        assertTrue(model.state.value.isSent)
        assertFalse(model.state.value.shouldCallInstead)
        model.hideOwn()
        runCurrent()
        assertFalse(model.state.value.isOwnShown)
        model.openOwn()
        runCurrent()
        assertTrue(model.state.value.isOwnShown)
        model.end()
        runCurrent()
        assertNull(model.state.value.own)
    }

    @Test
    fun `outside a squad, calling comes first at once`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = asha.sosModel(recorder)
        show(model.state)
        model.start()
        model.followPosition()
        seconds(1)
        assertTrue(model.state.value.shouldCallInstead)
        recorder.setRecording(true)
        model.followPosition()
        assertEquals("a trek measures the position already", listOf("follow SOS"), commands)
    }

    @Test
    fun `an SOS without a trek starts none, also if one was interrupted`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = asha.sosModel(recorder)
        model.followPosition()
        recorder.begin(TrackingMode.Endurance)
        model.followPosition()
        runCurrent()
        assertEquals(listOf("follow SOS", "follow SOS"), commands)
    }

    /** A trek of [count] points that is being recorded. */
    private fun Phone.records(recorder: TrekRecorder, count: Int): Long {
        val trek = checkNotNull(recorder.begin(TrackingMode.Endurance))
        repeat(count) {
            recorder.add(at(30.0 + it * 0.001).copy(trekId = trek.id, time = trek.startedAt + it * 60_000))
        }
        recorder.setRecording(true)
        return trek.id
    }

    @Test
    fun `a finished trek is shown until it is closed, and the start does not flash up before`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = TrekViewModel(asha.treks(), recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        val states = show(model.state)
        val id = asha.records(recorder, 6)
        seconds(1)
        val before = states.size
        model.finish()
        runCurrent()
        assertNull("not saved yet", model.state.value.saved)
        recorder.finish()
        recorder.setRecording(false)
        seconds(1)
        assertEquals(id, model.state.value.saved?.trek?.id)
        assertEquals(6, model.state.value.saved?.points?.size)
        assertTrue(states.drop(before).none { it.current == null && it.saved == null })
        model.closeSaved()
        runCurrent()
        assertNull(model.state.value.saved)
        assertNull(model.state.value.current)
    }

    @Test
    fun `an SOS, a new trek and deleting take the card of a finished trek away`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val treks = asha.treks()
        val model = TrekViewModel(treks, recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        show(model.state)
        suspend fun finishOne(): Long {
            val id = asha.records(recorder, 6)
            seconds(1)
            model.finish()
            recorder.finish()
            recorder.setRecording(false)
            seconds(1)
            assertEquals(id, model.state.value.saved?.trek?.id)
            return id
        }
        assertTrue(treks.delete(finishOne()))
        seconds(1)
        assertNull("deleted", model.state.value.saved)
        finishOne()
        model.start(TrackingMode.Endurance)
        runCurrent()
        assertNull("a new trek", model.state.value.saved)
        finishOne()
        asha.sos.start()
        seconds(1)
        assertNull("SOS", model.state.value.saved)
        assertTrue(model.state.value.isSosActive)
    }

    @Test
    fun `a trek without a position is not saved and gets no card, an interrupted one does`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = TrekViewModel(asha.treks(), recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        show(model.state)
        asha.records(recorder, 0)
        seconds(1)
        model.finish()
        recorder.finish()
        recorder.setRecording(false)
        seconds(1)
        assertNull(model.state.value.current)
        assertNull(model.state.value.saved)
        val id = asha.records(recorder, 4)
        recorder.setRecording(false)
        seconds(1)
        model.finishInterrupted()
        seconds(1)
        assertEquals(id, model.state.value.saved?.trek?.id)
    }

    @Test
    fun `an interrupted trek without a choice gets the one that is made now`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        recorder.begin(TrackingMode.Performance)
        val model = TrekViewModel(asha.treks(), recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        show(model.state)
        seconds(1)
        assertNull(asha.create())
        val company = TrekCompany.OneSquad(asha.squads.roomIds.single())
        model.start(TrackingMode.Endurance, company)
        assertEquals(company, asha.squads.trekCompany.value)
        assertEquals(listOf("start Performance"), commands)
    }

    @Test
    fun `an SOS that nobody has seen is shown before one that was opened again`() = runModels {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val model = meera.sosModel()
        show(model.state)
        asha.sos.start()
        seconds(2)
        val first = checkNotNull(model.state.value.shownAlert)
        assertEquals("Asha", first.name)
        assertEquals("not seen yet, so it is on the whole screen", 0, model.state.value.reminders.size)
        model.seen(first)
        seconds(1)
        assertEquals("it stays open", "Asha", model.state.value.shownAlert?.name)

        ravi.sos.start()
        seconds(2)
        val second = checkNotNull(model.state.value.shownAlert)
        assertEquals("Ravi", second.name)
        assertFalse("it is still going on", model.state.value.mayClose(second))
        model.seen(second)
        model.open(null)
        seconds(1)
        assertNull(model.state.value.shownAlert)
        assertEquals(2, model.state.value.reminders.size)

        asha.sos.end()
        seconds(2)
        val ended = model.state.value.alerts.single { it.name == "Asha" }
        assertTrue(model.state.value.mayClose(ended))
        model.close(ended)
        seconds(1)
        assertEquals(listOf("Ravi"), model.state.value.alerts.map { it.name })
    }

    @Test
    fun `the question about texts comes once in calm times and never during an SOS`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val model = asha.sosModel()
        show(model.state)
        fun ask() = runCurrent().let { model.state.value.textAsk }
        fun isAsking() = ask() != TextAsk.No

        model.trekStarted()
        assertFalse("nobody could get a text", isAsking())
        model.start()
        runCurrent()
        model.setEmergencyNumber("98765 43210")
        model.trekStarted()
        model.askToText()
        assertFalse("during an SOS", isAsking())
        model.end()
        assertFalse("not by itself after it either", isAsking())

        model.trekStarted()
        assertEquals(TextAsk.Explain, ask())
        model.start()
        assertFalse("an SOS takes it away", isAsking())
        model.end()
        assertFalse(isAsking())

        assertTrue("the sheet for the number explains it", model.state.value.textsItself)
        model.setEmergencyNumber("98765 43211")
        assertEquals("so only Android asks", TextAsk.OnlyAndroid, ask())
        model.trekStarted()
        assertEquals("one question is enough", TextAsk.OnlyAndroid, ask())
        model.textQuestionAnswered()
        assertFalse(isAsking())
        assertFalse("it was refused", model.state.value.textsItself)
        model.trekStarted()
        model.setEmergencyNumber("98765 43212")
        assertFalse("asked once", isAsking())
        model.askToText()
        assertTrue("the user wants it", isAsking())

        assertTrue(asha.textSender.given.isEmpty())
    }

    @Test
    fun `nobody is asked who has allowed it, or whose phone cannot text`() = runModels {
        for (readiness in listOf(TextReadiness.Ready, TextReadiness.Impossible)) {
            val phone = Phone(this, server(), "Asha $readiness")
            phone.textSender.readiness = readiness
            phone.texts.checkAbility()
            val model = phone.sosModel()
            show(model.state)
            model.setEmergencyNumber("98765 43210")
            model.trekStarted()
            runCurrent()
            assertEquals("$readiness", TextAsk.No, model.state.value.textAsk)
            assertEquals(readiness == TextReadiness.Ready, model.state.value.textsItself)
        }
    }

    @Test
    fun `the emergency number is kept`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val model = asha.sosModel()
        show(model.state)
        model.setEmergencyNumber("123")
        runCurrent()
        assertEquals("123", model.state.value.emergencyNumber)
        assertEquals("123", asha.store.emergencyNumber)
    }

    @Test
    fun `the mode changes only while a trek is recorded, and not during an SOS`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = TrekViewModel(asha.treks(), recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        show(model.state)
        model.changeMode(TrackingMode.Performance)
        val trek = checkNotNull(recorder.begin(TrackingMode.Endurance))
        runCurrent()
        model.changeMode(TrackingMode.Performance) // Interrupted, so nothing records it.
        recorder.setRecording(true)
        runCurrent()
        model.changeMode(TrackingMode.Endurance) // It has this mode already.
        assertTrue(commands.isEmpty())
        model.changeMode(TrackingMode.Performance)
        assertEquals(listOf("mode Performance"), commands)

        assertEquals(trek.id, recorder.changeMode(TrackingMode.Performance)?.id)
        assertEquals(TrackingMode.Performance, recorder.begin(null)?.mode)
        asha.sos.start()
        runCurrent()
        model.changeMode(TrackingMode.Endurance)
        assertEquals(listOf("mode Performance"), commands)
    }

    @Test
    fun `an unfinished trek goes on in its own mode, and its file can be shared`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val recorder = asha.recorder()
        val model = TrekViewModel(asha.treks(), recorder, control, asha.sos, asha.whereabouts(), asha.squads).used()
        show(model.state)
        assertNull(asha.create())
        val company = TrekCompany.OneSquad(asha.squads.roomIds.single())
        model.start(TrackingMode.Performance, company)
        val trek = checkNotNull(recorder.begin(TrackingMode.Endurance))
        for (i in 0..5) {
            val time = trek.startedAt + i * 60_000
            recorder.add(asha.at(30.0 + i * 0.001).copy(trekId = trek.id, time = time))
        }
        recorder.setRecording(true)
        status.places = KnownPlaces(asha.at(31.0), null)
        seconds(5)
        assertEquals(6, model.state.value.current?.points?.size)
        assertTrue(model.state.value.isRecording)
        assertNotNull(model.state.value.whereabouts.position)
        model.start(TrackingMode.Performance, TrekCompany.OnlyMe)
        runCurrent()
        assertEquals("the company of the unfinished trek stays", company, model.state.value.company.chosen)
        assertEquals("Friends", model.state.value.company.chosenSquad?.title)
        model.show(Place(1.0, 2.0))
        asha.sos.start()
        runCurrent()
        model.changeCompany(TrekCompany.OnlyMe)
        assertEquals("not during an SOS", company, asha.squads.trekCompany.value)
        assertEquals(Place(1.0, 2.0), model.state.value.focus)
        assertTrue(model.state.value.isSosActive)
        model.followPhone()
        model.finish()
        runCurrent()
        assertNull(model.state.value.focus)
        assertEquals(listOf("start Performance", "start Endurance", "finish"), commands)

        recorder.finish()
        val history = HistoryViewModel(asha.treks()).used()
        show(history.state)
        assertEquals(listOf(trek.id), history.state.value.treks?.map { it.trek.id })
        val details = TrekDetailsViewModel(trek.id, asha.treks(), EmptyCoroutineContext).used()
        val effects = show(details.effects)
        details.export()
        show(details.state)
        details.export()
        runCurrent()
        val share = effects.single() as TrekDetailsEffect.Share
        assertEquals(6, share.gpx.split("<trkpt ").size - 1)
        assertTrue(share.name, share.name in share.gpx)
    }

    private class FakeMaps : OfflineMaps {
        override val areas = MutableStateFlow<List<Area>?>(emptyList())
        var bytes: Long? = 0
        var free = Long.MAX_VALUE
        var onError = {}

        override suspend fun expectedBytes(bounds: Bounds) = bytes ?: throw AppError.Offline()
        override fun isOnMobileData() = true
        override suspend fun freeBytes() = free
        override fun download(name: String, bounds: Bounds, onError: () -> Unit) {
            this.onError = onError
        }

        override fun resume(id: Long) = Unit
        override fun delete(id: Long) = Unit
    }

    @Test
    fun `the overview leaves out steps of a download that nobody can see`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val maps = FakeMaps()
        val model = OfflineMapsViewModel(maps, asha.whereabouts()).used()
        val seen = show(model.overview)
        fun step(percent: Int, bytes: Long) {
            maps.areas.value = listOf(Area(1, "Triund", AreaState.Downloading, percent, bytes))
            runCurrent()
        }
        step(percent = 10, bytes = 2_000_000)
        val before = seen.size
        step(percent = 10, bytes = 2_100_000)
        assertEquals(before, seen.size)
        step(percent = 11, bytes = 2_100_000)
        step(percent = 11, bytes = 3_000_000)
        assertEquals(before + 2, seen.size)
    }

    @Test
    fun `an area is checked for size, storage and signal before the download`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val maps = FakeMaps()
        val model = OfflineMapsViewModel(maps, asha.whereabouts()).used()
        show(model.state)
        val effects = show(model.effects)
        val area = Bounds(32.20, 77.15, 32.28, 77.25)
        fun check(bytes: Long?, free: Long = Long.MAX_VALUE): SizeCheck? {
            maps.bytes = bytes
            maps.free = free
            model.check(area)
            runCurrent()
            return model.state.value.check
        }

        val extra = 8_500_000L
        assertEquals(SizeCheck.Ready(area, 1_000_000 + extra, true), check(1_000_000))
        assertEquals(SizeCheck.TooLarge, check(1_000_000_000))
        assertEquals(SizeCheck.NoStorage, check(1_000_000, free = 2 * (1_000_000 + extra) - 1))
        assertEquals(SizeCheck.NoConnection, check(null))
        model.cancelCheck()
        runCurrent()
        assertNull(model.state.value.check)

        model.download("Manali", area)
        maps.onError()
        runCurrent()
        assertEquals(listOf(OfflineMapsEffect.DownloadFailed), effects)
    }

    @Test
    fun `a map for a new area begins where the phone is, and does not change with every step`() = runModels {
        val asha = Phone(this, server(), "Asha")
        val model = OfflineMapsViewModel(FakeMaps(), asha.whereabouts()).used()
        val seen = show(model.state)
        seconds(5)
        assertNull(model.state.value.position)
        status.places = KnownPlaces(asha.at(31.0), null)
        seconds(5)
        assertEquals(Place(31.0, 77.0), model.state.value.position)
        val before = seen.size
        repeat(3) {
            status.places = KnownPlaces(asha.at(31.1 + it), null)
            seconds(5)
        }
        assertEquals(before, seen.size)
    }
}
