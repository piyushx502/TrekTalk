package com.trektalk.shared.data.settings

import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.LocalSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppSettingsTest {
    private class Kept : LocalSettings {
        val values = mutableMapOf<String, String?>()
        override fun text(name: String) = values[name]
        override fun setText(name: String, value: String?, safely: Boolean) {
            values[name] = value
        }

        override fun texts(name: String) = emptySet<String>()
        override fun setTexts(name: String, values: Set<String>) = Unit
        override fun flag(name: String) = false
        override fun setFlag(name: String, value: Boolean) = Unit
        override fun remove(vararg names: String) = names.forEach { values.remove(it) }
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
}
