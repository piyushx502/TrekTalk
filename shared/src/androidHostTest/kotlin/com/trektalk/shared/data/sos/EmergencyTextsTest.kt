package com.trektalk.shared.data.sos

import com.trektalk.shared.data.phone.FakeTextSender
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.shared.domain.sos.dialable
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.OwnSosEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowLog

private const val NUMBER = "+91 98765-43210"
private const val CLEANED = "+919876543210"

/** The phone company is a stand-in. No test sends a real text. */
@OptIn(ExperimentalCoroutinesApi::class)
class EmergencyTextsTest : PhonesTest() {
    private val Phone.given get() = textSender.given
    private fun Phone.kinds() = given.map { it.ticket.kind }

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private suspend fun Phone.status(): TextStatus = texts.status(checkNotNull(sos.own.value).sosId).first()

    private suspend fun Phone.result(
        outcome: TextOutcome, given: FakeTextSender.Given = this.given.last(), parts: Int = 1,
    ) = texts.report(given.ticket, parts, outcome)

    /** Has a contact and may text. */
    private fun TestScope.phone(name: String = "Asha"): Phone = Phone(this, server(), name).also {
        it.store.emergencyNumber = NUMBER
        it.textSender.readiness = TextReadiness.Ready
        it.point = it.at(30.5)
        it.restart()
    }

    private fun TestScope.startedPhone(): Phone = phone().also {
        it.sos.start()
        runCurrent()
    }

    @Test
    fun `an SOS texts the contact at once, and I am safe texts again`() = runTest {
        val asha = startedPhone()
        val first = asha.given.single()
        assertEquals(CLEANED, first.number)
        assertEquals(30.5, (first.text as EmergencyText.Help).position!!.latitude, 1e-6)
        assertEquals(TextStatus.Sending(), asha.status())
        seconds(3)
        asha.result(TextOutcome.Sent)
        runCurrent()
        assertEquals(TextStatus.Sent(asha.now(), hasPosition = true), asha.status())
        seconds(3600)
        assertEquals("one is enough", 1, asha.given.size)

        asha.sos.end()
        runCurrent()
        assertEquals(EmergencyText.Safe, asha.given.last().text)
        assertEquals(CLEANED, asha.given.last().number)
        asha.result(TextOutcome.Sent)
        seconds(24 * 3600)
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())
        assertNull("the number is not kept longer than needed", asha.settings.text("sosTexts"))
    }

    @Test
    fun `it goes out with a squad, without one, and with only me`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.store.emergencyNumber = NUMBER
        asha.textSender.readiness = TextReadiness.Ready
        for ((count, company) in listOf(null, TrekCompany.OnlyMe).withIndex()) {
            asha.squads.chooseCompany(company)
            asha.isRecording.value = company != null
            runCurrent()
            asha.sos.start()
            seconds(2)
            assertEquals(company == null, asha.sos.own.value?.sentAt != null)
            assertEquals(2 * count + 1, asha.given.size)
            asha.result(TextOutcome.Sent)
            asha.sos.end()
            runCurrent()
            asha.result(TextOutcome.Sent)
            seconds(2)
        }
        assertTrue(ravi.given.isEmpty())
        val alone = startedPhone()
        assertEquals(1, alone.given.size)
    }

    @Test
    fun `whatever the SMS code does, the squad gets the SOS`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.store.emergencyNumber = NUMBER
        asha.textSender.readiness = TextReadiness.Ready
        asha.textSender.error = SecurityException("no")
        asha.sos.start()
        seconds(2)
        assertTrue(ravi.sos.alarm.first())
        assertEquals("nobody knows whether the phone took it", TextStatus.Unknown, asha.status())
        seconds(3600)
        assertEquals(1, asha.given.size)
    }

    @Test
    fun `without signal for hours one text arrives, with the newest position`() = runTest {
        val asha = startedPhone()
        var tries = 0
        while (asha.now() < asha.sos.own.value!!.startedAt + 5 * 3600) {
            if (asha.given.size > tries) {
                tries = asha.given.size
                asha.result(TextOutcome.NoSignal)
                runCurrent()
                assertEquals(TextStatus.Trying, asha.status())
            }
            seconds(5)
        }
        // Android asks the user before more than 30 in half an hour.
        val inHalfAnHour = tries / 10
        assertTrue("$inHalfAnHour", inHalfAnHour in 10..23)
        asha.point = asha.at(31.0)
        seconds(100)
        assertEquals(31.0, (asha.given.last().text as EmergencyText.Help).position!!.latitude, 1e-6)
        asha.result(TextOutcome.Sent)
        val sent = asha.given.size
        seconds(3600)
        assertEquals(sent, asha.given.size)
    }

    @Test
    fun `a refusal is tried a few times, and a final one never again`() = runTest {
        val asha = startedPhone()
        repeat(MAX_REFUSALS) {
            assertEquals(it + 1, asha.given.size)
            asha.result(TextOutcome.Refused)
            seconds(91)
        }
        assertEquals(TextStatus.Failed, asha.status())
        seconds(3600)
        assertEquals(MAX_REFUSALS, asha.given.size)
        asha.sos.end()
        seconds(60)
        assertFalse("nobody was worried", TextKind.Safe in asha.kinds())

        asha.textSender.refusal = TextOutcome.Never
        asha.sos.start()
        seconds(3600)
        assertEquals(TextStatus.Failed, asha.status())
        assertEquals(MAX_REFUSALS + 1, asha.given.size)
    }

    @Test
    fun `a text without a position is followed by one that has it, and there are never more than three`() = runTest {
        val asha = phone()
        asha.point = null
        asha.sos.start()
        runCurrent()
        assertNull((asha.given.single().text as EmergencyText.Help).position)
        asha.point = asha.at(30.7)
        seconds(8)
        assertEquals("one after the other", 1, asha.given.size)
        asha.result(TextOutcome.Sent)
        runCurrent()
        assertEquals(TextStatus.Sent(asha.now(), hasPosition = false), asha.status())
        seconds(6)
        assertEquals(30.7, (asha.given.last().text as EmergencyText.Help).position!!.latitude, 1e-6)
        asha.result(TextOutcome.Sent)
        runCurrent()
        assertEquals(TextStatus.Sent(asha.now(), hasPosition = true), asha.status())
        asha.point = asha.at(30.8)
        seconds(3600)
        asha.sos.end()
        runCurrent()
        asha.result(TextOutcome.Sent)
        seconds(3600)
        assertEquals(listOf(TextKind.Help, TextKind.Position, TextKind.Safe), asha.kinds())
    }

    @Test
    fun `an app that is closed at any moment never sends a text twice`() = runTest {
        val asha = startedPhone()
        val first = asha.given.single()
        asha.restart()
        seconds(3600)
        assertEquals("the result is not known", TextStatus.Unknown, asha.status())
        assertEquals(1, asha.given.size)
        // It comes late, after the app was started by it.
        asha.restart()
        asha.result(TextOutcome.Sent, first)
        runCurrent()
        assertTrue(asha.status() is TextStatus.Sent)
        asha.restart()
        seconds(3600)
        assertEquals(1, asha.given.size)

        asha.sos.end()
        runCurrent()
        assertEquals(2, asha.given.size)
        asha.restart()
        seconds(3600)
        assertEquals(2, asha.given.size)
        asha.result(TextOutcome.Sent)
        asha.restart()
        seconds(3600)
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())
    }

    @Test
    fun `a try that failed for certain goes on after a restart`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.NoSignal)
        asha.restart()
        assertEquals(1, asha.given.size)
        seconds(16)
        assertEquals(2, asha.given.size)
        // The app is closed again, and only then the phone says that this one failed too.
        asha.restart()
        seconds(300)
        assertEquals(2, asha.given.size)
        asha.result(TextOutcome.NoSignal)
        seconds(31)
        assertEquals(3, asha.given.size)
        assertEquals("only the newest try counts", TextStatus.Sending(), asha.status())
        asha.result(TextOutcome.Sent, asha.given.first())
        runCurrent()
        assertEquals(TextStatus.Sending(), asha.status())
    }

    @Test
    fun `the app closed before the text was given to the phone still sends it`() = runTest {
        val asha = phone()
        asha.textSender.readiness = TextReadiness.NoSim
        asha.sos.start()
        runCurrent()
        assertEquals(TextStatus.Trying, asha.status())
        asha.restart()
        asha.textSender.readiness = TextReadiness.Ready
        seconds(31)
        assertEquals(1, asha.given.size)
    }

    @Test
    fun `the app closed right after the SOS was saved still texts, and only once`() = runTest {
        val asha = phone()
        asha.settings.setText("sosToText", "7")
        asha.restart()
        seconds(60)
        assertTrue("without an SOS there is no text", asha.given.isEmpty())
        asha.database.sosDao().addOwn(OwnSosEntity(7, asha.now()))
        asha.restart()
        runCurrent()
        assertEquals(1, asha.given.size)
        asha.settings.setText("sosToText", "7")
        asha.restart()
        seconds(3600)
        assertEquals(1, asha.given.size)
    }

    @Test
    fun `an SOS from before the update does not text`() = runTest {
        val asha = phone()
        asha.database.sosDao().addOwn(OwnSosEntity(7, asha.now()))
        asha.restart()
        seconds(3600)
        assertNotNull(asha.sos.own.value)
        assertEquals(TextStatus.ByHand, asha.status())
        asha.sos.start() // Changes nothing, because one is active.
        seconds(3600)
        assertEquals(TextStatus.ByHand, asha.status())
        asha.sos.end()
        seconds(3600)
        assertTrue(asha.given.isEmpty())
    }

    @Test
    fun `full storage does not keep the text back, and it goes out only once`() = runTest {
        val asha = phone()
        asha.fillStorage("INSERT ON own_sos")
        asha.sos.start()
        seconds(5)
        assertEquals(listOf(TextKind.Help), asha.kinds())
        asha.sos.start()
        seconds(5)
        asha.result(TextOutcome.Sent)
        asha.freeStorage()
        seconds(5)
        assertEquals(TextStatus.Sent(asha.now() - 5, hasPosition = true), asha.status())
        assertEquals("still one", 1, asha.given.size)
        asha.sos.end()
        seconds(1)
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())
    }

    @Test
    fun `I am safe is texted also if the SOS was never saved, but not because the app was closed`() = runTest {
        for (isSafe in listOf(true, false)) {
            val asha = phone()
            asha.fillStorage("INSERT ON own_sos")
            asha.sos.start()
            seconds(2)
            asha.result(TextOutcome.Sent)
            if (isSafe) asha.sos.end()
            seconds(2)
            asha.restart()
            seconds(60)
            assertEquals(if (isSafe) listOf(TextKind.Help, TextKind.Safe) else listOf(TextKind.Help), asha.kinds())
        }
    }

    @Test
    fun `the texts go on if the SOS gets a new number`() = runTest {
        val asha = startedPhone()
        val before = checkNotNull(asha.sos.own.value).sosId
        asha.texts.renumber(before, before + 1) { asha.database.sosDao().renumber(before, before + 1) }
        asha.restart()
        runCurrent()
        asha.result(TextOutcome.Sent)
        seconds(60)
        assertEquals("no second text", listOf(TextKind.Help), asha.kinds())
        asha.sos.end()
        seconds(1)
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())
    }

    @Test
    fun `a new number that could not be saved does not lose the texts`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.Sent)
        val before = checkNotNull(asha.sos.own.value).sosId
        assertTrue(runCatching { asha.texts.renumber(before, before + 1) { error("full") } }.isFailure)
        assertEquals(TextStatus.Sent(asha.now(), hasPosition = true), asha.status())
        asha.texts.renumber(before, before + 2) { asha.database.sosDao().renumber(before, before + 2) }
        seconds(60)
        asha.sos.end()
        seconds(1)
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())
    }

    @Test
    fun `the button pressed twice is one text`() = runTest {
        val asha = phone()
        asha.sos.start()
        asha.sos.start()
        seconds(5)
        asha.result(TextOutcome.Sent)
        asha.sos.start()
        seconds(3600)
        assertEquals(1, asha.given.size)
        assertTrue(asha.status() is TextStatus.Sent)
    }

    @Test
    fun `without permission, or without a chosen SIM card, the user presses send for all of this SOS`() = runTest {
        for (readiness in listOf(
            TextReadiness.NotAllowed, TextReadiness.SimNotChosen, TextReadiness.Impossible,
        )) {
            val asha = phone("Asha $readiness")
            asha.textSender.readiness = readiness
            asha.texts.checkAbility()
            runCurrent()
            asha.sos.start()
            runCurrent()
            assertEquals(TextStatus.ByHand, asha.status())
            // The user may have pressed send meanwhile, so the app must not text as well.
            asha.textSender.readiness = TextReadiness.Ready
            seconds(3600)
            asha.restart()
            asha.sos.end()
            seconds(3600)
            assertTrue("$readiness", asha.given.isEmpty())
        }
    }

    @Test
    fun `without a contact there is no text, until one is saved`() = runTest {
        val asha = phone()
        asha.store.emergencyNumber = " +-() "
        asha.restart()
        asha.sos.start()
        seconds(600)
        assertTrue(asha.given.isEmpty())
        assertEquals(TextStatus.ByHand, asha.status())
        asha.store.emergencyNumber = NUMBER
        asha.texts.contactChanged()
        runCurrent()
        assertEquals(CLEANED, asha.given.single().number)
    }

    @Test
    fun `a changed number during an SOS gets the help text too, and both hear that all is safe`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.Sent)
        asha.store.emergencyNumber = "555"
        asha.texts.contactChanged()
        runCurrent()
        assertEquals(listOf(CLEANED, "555"), asha.given.map { it.number })
        asha.result(TextOutcome.Sent)
        seconds(600)
        asha.sos.end()
        runCurrent()
        asha.result(TextOutcome.Sent, asha.given[2])
        asha.result(TextOutcome.Sent, asha.given[3])
        seconds(3600)
        val numbers = asha.given.map { it.number }
        assertEquals("whoever was worried hears it", listOf(CLEANED, "555", "555", CLEANED), numbers)
        assertEquals(EmergencyText.Safe, asha.given.last().text)
    }

    @Test
    fun `a corrected number gets a new chance`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.Never)
        seconds(600)
        assertEquals(1, asha.given.size)
        asha.store.emergencyNumber = "555"
        asha.texts.contactChanged()
        runCurrent()
        assertEquals(listOf(CLEANED, "555"), asha.given.map { it.number })
        assertEquals(TextStatus.Sending(), asha.status())
    }

    @Test
    fun `I am safe without signal is tried for twelve hours`() = runTest {
        for (gets in listOf(true, false)) {
            val asha = phone("Asha $gets")
            asha.sos.start()
            runCurrent()
            asha.result(TextOutcome.Sent)
            asha.sos.end()
            runCurrent()
            asha.result(TextOutcome.NoSignal)
            asha.restart()
            var tries = asha.given.size
            val until = asha.now() + if (gets) 11 * 3600 else 13 * 3600
            while (asha.now() < until) {
                if (asha.given.size > tries) {
                    tries = asha.given.size
                    asha.result(TextOutcome.NoSignal)
                }
                seconds(20)
            }
            seconds(120)
            assertEquals(gets, asha.given.size > tries)
            asha.textSender.given.clear()
            seconds(3600)
            if (!gets) assertTrue(asha.given.isEmpty())
        }
    }

    @Test
    fun `I am safe waits for the result of the first text`() = runTest {
        val asha = startedPhone()
        asha.sos.end()
        seconds(5)
        assertEquals(1, asha.given.size)
        asha.result(TextOutcome.Sent)
        runCurrent()
        assertEquals(listOf(TextKind.Help, TextKind.Safe), asha.kinds())

        val ravi = phone("Ravi")
        ravi.sos.start()
        runCurrent()
        ravi.sos.end()
        runCurrent()
        ravi.result(TextOutcome.NoSignal)
        seconds(3600)
        assertEquals("the SOS is over, and nobody knows of it", listOf(TextKind.Help), ravi.kinds())
    }

    @Test
    fun `an old I am safe never arrives during a new SOS`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.Sent)
        asha.sos.end()
        runCurrent()
        val safe = asha.given.last()
        asha.result(TextOutcome.NoSignal)
        asha.sos.start()
        runCurrent()
        assertEquals(TextKind.Help, asha.given.last().ticket.kind)
        asha.result(TextOutcome.Sent, safe)
        runCurrent()
        assertEquals(TextStatus.Sending(), asha.status())
        asha.result(TextOutcome.Sent)
        seconds(3600)
        assertEquals(listOf(TextKind.Help, TextKind.Safe, TextKind.Help), asha.kinds())
    }

    @Test
    fun `a phone that never answers gives the user the button`() = runTest {
        val asha = startedPhone()
        seconds(SLOW_SECONDS)
        assertEquals(TextStatus.Sending(isSlow = true), asha.status())
        seconds(NO_RESULT_SECONDS)
        assertEquals(TextStatus.Unknown, asha.status())
        assertEquals(1, asha.given.size)
    }

    @Test
    fun `a long text counts as sent only with all its parts`() = runTest {
        val asha = startedPhone()
        asha.result(TextOutcome.Sent, parts = 2)
        runCurrent()
        assertEquals(TextStatus.Sending(), asha.status())
        asha.result(TextOutcome.NoSignal, parts = 2)
        seconds(3600)
        assertEquals("half of it went out, so it is not sent again", 1, asha.given.size)
        assertEquals(TextStatus.Unknown, asha.status())
    }

    @Test
    fun `numbers are cleaned, and nothing is written to the log`() = runTest {
        assertEquals(CLEANED, dialable("(+91) 98765 43210"))
        assertEquals("00919", dialable("0091 9"))
        assertEquals("919", dialable("91+9"))
        assertEquals("", dialable("+ -"))
        val asha = startedPhone()
        asha.textSender.error = IllegalStateException(CLEANED)
        asha.result(TextOutcome.NoSignal)
        seconds(120)
        for (line in ShadowLog.getLogs()) {
            assertFalse(line.msg, "43210" in line.msg.orEmpty() || "43210" in line.throwable?.message.orEmpty())
        }
    }

    @Test
    fun `a result for something else changes nothing`() = runTest {
        val asha = startedPhone()
        val ticket = asha.given.single().ticket
        asha.texts.report(TextTicket(1, TextKind.Help, 1), 1, TextOutcome.Sent)
        asha.texts.report(ticket.copy(kind = TextKind.Safe), 1, TextOutcome.Sent)
        asha.texts.report(ticket.copy(attempt = 2), 1, TextOutcome.Sent)
        runCurrent()
        assertEquals(TextStatus.Sending(), asha.status())
    }
}
