package com.trektalk.shared.data

import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.opusPacketsFrom
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.storage.toEntity
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LongTrekTest : PhonesTest() {
    private fun usedMemory(): Long {
        repeat(3) {
            System.gc()
            Thread.sleep(50)
        }
        return Runtime.getRuntime().run { totalMemory() - freeMemory() }
    }

    /** Six hours in Endurance mode. Signal comes and goes for each phone, and people talk now and then. */
    @Test
    fun `six hours with bad signal lose no point and no talk`() = runTest(timeout = kotlin.time.Duration.parse("5m")) {
        val chance = Random(7)
        val phones = squadOf(server(), "Ravi", "Meena")
        phones.forEach { it.trekTogether() }
        val treks = phones.map {
            it.database.trekDao().resumeOrStart(it.now() * 1000, TrackingMode.Endurance).id
        }
        val online = BooleanArray(3) { true }
        val spoken = List(3) { mutableListOf<List<OpusPacket>>() }
        val talked = IntArray(3)
        var memoryAfterAnHour = 0L
        val steps = 6 * 60 * 5 // One step is 12 seconds.
        for (step in 1..steps) {
            for ((i, phone) in phones.withIndex()) {
                val point = phone.at(30.0 + step * 1e-4 + i * 1e-3).copy(trekId = treks[i])
                phone.database.trekDao().insertPoint(point.toEntity())
                phone.map.share(point)
                // On average 5 minutes with signal, then 3 minutes without.
                if (online[i] && chance.nextInt(25) == 0) {
                    online[i] = false
                    phone.server.goOffline()
                } else if (!online[i] && chance.nextInt(15) == 0) {
                    online[i] = true
                    phone.server.goOnline()
                }
            }
            if (step % 20 == 0) {
                val i = chance.nextInt(3)
                val before = phones[i].microphone.spoken.size
                phones[i].voice.startTalking()
                advanceTimeBy(3_000)
                phones[i].voice.stopTalking()
                advanceTimeBy(30)
                // The button does nothing while somebody else is talking.
                val said = phones[i].microphone.spoken.drop(before)
                if (said.isNotEmpty()) {
                    spoken[i] += said
                    talked[i]++
                }
                advanceTimeBy(8_970)
            } else {
                advanceTimeBy(12_000)
            }
            runCurrent()
            if (step == steps / 6) memoryAfterAnHour = usedMemory()
        }
        val growth = (usedMemory() - memoryAfterAnHour) / 1_000_000
        phones.forEach { it.server.goOnline() }
        advanceTimeBy(60_000)
        runCurrent()

        for ((i, phone) in phones.withIndex()) {
            val points = phone.database.trekDao().observePoints(treks[i]).first()
            assertEquals(steps, points.size)
            assertEquals(LinkState.Connected, phone.link())
            assertEquals(0, phone.database.messageDao().outbox(phone.squads.roomIds.single()).size)
            assertTrue(phone.voice.status.value == TalkStatus.Sent)
            // Everything the others said was either heard live or is in the list, and never twice.
            val listed = phone.database.voiceDao().observeMissed(phone.squads.roomIds.single()).first()
            assertTrue(listed.all { it.state == RecordingState.New })
            val missed = listed.map {
                opusPacketsFrom(checkNotNull(phone.database.voiceDao().sound(it.roomId, it.senderId, it.talkId)))
            }
            assertEquals(missed.size, missed.distinct().size)
            val heard = phone.loudspeaker.heard.toSet()
            for (j in phones.indices) {
                if (j != i) {
                    for (talk in spoken[j]) assertTrue("a talk was lost", talk in missed || heard.containsAll(talk))
                }
            }
            for (other in phones) {
                if (other !== phone) {
                    val last = phone.squads.positions.first().maxOf { it.latitude }
                    assertTrue("$last", last > 30.0 + steps * 0.9e-4)
                }
            }
        }
        val memory = "memory after one hour ${memoryAfterAnHour / 1_000_000} MB, growth $growth MB"
        println("Long trek: ${talked.sum()} talks, $memory")
        assertTrue("talks ${talked.sum()}", talked.sum() > 60)
        assertTrue("memory grew by $growth MB", growth < 60)
    }

    @Test
    fun `at the hourly limit voice waits, and SOS and the connection go on`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.trekTogether()
        server.storeLimit = 0
        val attempts = server.attempts.size
        asha.voice.startTalking()
        advanceTimeBy(2_000)
        asha.voice.stopTalking()
        advanceTimeBy(5_000)
        assertEquals(TalkStatus.Waiting, asha.voice.status.value)
        assertEquals("live voice still works", asha.microphone.spoken, ravi.loudspeaker.heard)
        assertEquals(LinkState.Connected, asha.link())
        asha.sos.start()
        advanceTimeBy(3_000)
        assertTrue(ravi.sos.alarm.first())
        advanceTimeBy(120_000)
        assertEquals(LinkState.Connected, asha.link())
        assertTrue("it must not reconnect again and again", server.attempts.size - attempts < 15)
        server.storeLimit = 3 // The two messages that the trek has started count too.
        advanceTimeBy(5 * 60_000)
        assertEquals(TalkStatus.Sent, asha.voice.status.value)
        assertEquals(1, server.stored.count { it.third.message!![1] == MessageType.VoiceClip.code })
    }
}
