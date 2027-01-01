package com.trektalk.shared.data.settings

import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.LocalSettings
import kotlin.test.*

class AppSettingsTest {
    private class Kept : LocalSettings {
        val values = mutableMapOf<String, String?>()
        val flags = mutableMapOf<String, Boolean>()
        override fun text(name: String) = values[name]
        override fun setText(name: String, value: String?, safely: Boolean) {
            values[name] = value
        }

        override fun texts(name: String) = emptySet<String>()
        override fun setTexts(name: String, values: Set<String>) = Unit
        override fun flag(name: String) = flags[name] == true
        override fun setFlag(name: String, value: Boolean) {
            flags[name] = value
        }
        override fun remove(vararg names: String) = names.forEach {
            values.remove(it)
            flags.remove(it)
        }
    }

    private val kept = Kept()

    @Test
    fun `without a choice the mode is asked every time, and it looks like the phone`() {
        val settings = AppSettings(kept)
        assertNull(settings.usualMode.value)
        assertEquals(Appearance.LikePhone, settings.appearance.value)
    }

    @Test
    fun `a choice counts at once and after the app was closed`() {
        val settings = AppSettings(kept)
        settings.setUsualMode(TrackingMode.Performance)
        settings.setAppearance(Appearance.Dark)
        for (now in listOf(settings, AppSettings(kept))) {
            assertEquals(TrackingMode.Performance, now.usualMode.value)
            assertEquals(Appearance.Dark, now.appearance.value)
        }
    }

    @Test
    fun `Ask every time takes a chosen mode away again`() {
        val settings = AppSettings(kept)
        settings.setUsualMode(TrackingMode.Endurance)
        settings.setUsualMode(null)
        assertNull(settings.usualMode.value)
        assertNull(AppSettings(kept).usualMode.value)
    }

    @Test
    fun `a choice that this version does not know is left out`() {
        kept.values += mapOf("usualMode" to "Turbo", "appearance" to "Pink")
        val settings = AppSettings(kept)
        assertNull(settings.usualMode.value)
        assertEquals(Appearance.LikePhone, settings.appearance.value)
    }

    @Test
    fun `the tutorial starts unseen and stays seen after it is marked`() {
        val settings = AppSettings(kept)
        assertFalse(settings.tutorialSeen.value)
        assertFalse(settings.tutorialPending)
        settings.setTutorialPending(true)
        assertTrue(settings.tutorialPending)
        assertTrue(AppSettings(kept).tutorialPending)
        settings.setTutorialSeen()
        assertTrue(settings.tutorialSeen.value)
        assertTrue(AppSettings(kept).tutorialSeen.value)
        assertFalse(settings.tutorialPending)
        assertFalse(AppSettings(kept).tutorialPending)
    }
}
