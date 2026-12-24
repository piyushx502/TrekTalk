package com.trektalk.design.components

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FormatTest {
    private val language = Locale.getDefault()

    @Before
    fun useEnglish() = Locale.setDefault(Locale.US)

    @After
    fun restoreLanguage() = Locale.setDefault(language)

    @Test
    fun `time and pace are written like on a watch`() {
        assertEquals("1:01:05", formatDuration(3_665_000))
        assertEquals("0:00:00", formatDuration(-5_000))
        assertEquals("12:30 /km", formatPace(1000.0, 750_000))
        assertEquals("–", formatPace(10.0, 60_000))
        assertEquals("–", formatPace(Double.NaN, 60_000))
        assertEquals("–", formatPace(1000.0, -1000))
    }

    @Test
    fun `distances and heights are rounded`() {
        assertEquals("1.23 km", formatDistance(1_234.0))
        assertEquals("250 m", formatElevation(250.4))
        assertEquals("999 m", formatAway(999.4))
        assertEquals("1.0 km", formatAway(999.5))
        assertEquals("1.0 km", formatAway(1_000.0))
        assertEquals("0 MB", formatMegabytes(0))
        assertEquals("< 1 MB", formatMegabytes(500))
        assertEquals("64 MB", formatMegabytes(64_000_000))
    }

    @Test
    fun `numbers follow the language of the phone`() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("1,23 km", formatDistance(1_234.0))
    }
}
