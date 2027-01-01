package com.trektalk.app.tutorial

import com.trektalk.shared.data.settings.AppSettings
import com.trektalk.shared.storage.LocalSettings
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

class TutorialStartTest {
    private class Kept : LocalSettings {
        val flags = mutableMapOf<String, Boolean>()

        override fun text(name: String): String? = null

        override fun setText(name: String, value: String?, safely: Boolean) = Unit

        override fun texts(name: String): Set<String> = emptySet()

        override fun setTexts(name: String, values: Set<String>) = Unit

        override fun flag(name: String) = flags[name] == true

        override fun setFlag(name: String, value: Boolean) {
            flags[name] = value
        }

        override fun remove(vararg names: String) = names.forEach { flags.remove(it) }
    }

    private fun start(
        settings: AppSettings = AppSettings(Kept()),
        hasTrek: suspend () -> Boolean = { false },
        hasSquad: () -> Boolean = { false },
        hasName: () -> Boolean = { false },
        hasContact: () -> Boolean = { false },
        io: CoroutineContext,
    ) = TutorialStart(settings, hasTrek, hasSquad, hasName, hasContact, io)

    @Test
    fun `new user gets tutorial and only finish marks seen`() = runTest {
        val kept = Kept()
        val io = StandardTestDispatcher(testScheduler)
        val first = start(AppSettings(kept), io = io)
        assertEquals(TutorialStep.Checking, first.step.value)
        first.decide()
        assertEquals(TutorialStep.AutoOpen, first.step.value)
        assertTrue(AppSettings(kept).tutorialPending)
        val second = start(AppSettings(kept), hasTrek = { true }, hasName = { true }, io = io)
        second.decide()
        assertEquals(TutorialStep.AutoOpen, second.step.value)
        second.finish()
        assertEquals(TutorialStep.Closed, second.step.value)
        assertTrue(AppSettings(kept).tutorialSeen.value)
    }

    @Test
    fun `existing users are quietly marked seen and error stays quiet`() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val cases = listOf(
            { s: AppSettings -> start(s, hasTrek = { true }, io = io) },
            { s: AppSettings -> start(s, hasSquad = { true }, io = io) },
            { s: AppSettings -> start(s, hasName = { true }, io = io) },
            { s: AppSettings -> start(s, hasContact = { true }, io = io) },
        )
        for (make in cases) {
            val s = AppSettings(Kept())
            val tutorialStart = make(s)
            tutorialStart.decide()
            assertEquals(TutorialStep.Closed, tutorialStart.step.value)
            assertTrue(s.tutorialSeen.value)
        }
        val err = AppSettings(Kept())
        start(err, hasTrek = { error("boom") }, io = io).decide()
        assertFalse(err.tutorialSeen.value)
    }

    @Test
    fun `invite, direct open and settings work`() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val s = AppSettings(Kept())
        val t = start(s, io = io)
        t.onStart(false, true)
        t.decide()
        assertEquals(TutorialStep.WaitingForInvite, t.step.value)
        t.onInviteOpen(false)
        assertEquals(TutorialStep.AutoOpen, t.step.value)
        t.close()
        assertEquals(TutorialStep.Closed, t.step.value)
        assertFalse(s.tutorialSeen.value)
        s.setTutorialSeen()
        t.openFromSettings()
        assertEquals(TutorialStep.FromSettings, t.step.value)
        t.close()
        assertEquals(TutorialStep.Closed, t.step.value)
    }
}
