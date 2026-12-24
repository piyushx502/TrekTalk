package com.trektalk.profile

import android.app.Application
import com.trektalk.profile.view.components.NameProblem
import com.trektalk.profile.view.components.barHeight
import com.trektalk.profile.view.components.dayText
import com.trektalk.profile.view.components.dayToShow
import com.trektalk.profile.view.components.firstLetter
import com.trektalk.profile.view.components.flatCalendar
import com.trektalk.profile.view.components.hoursText
import com.trektalk.profile.view.components.kilometersText
import com.trektalk.profile.view.components.licenceName
import com.trektalk.profile.view.components.mapsSquare
import com.trektalk.profile.view.components.megabytesText
import com.trektalk.profile.view.components.metersText
import com.trektalk.profile.view.components.monthLetter
import com.trektalk.profile.view.components.monthName
import com.trektalk.profile.view.components.nameProblem
import com.trektalk.profile.view.components.numberFrom
import com.trektalk.profile.view.components.readLicences
import com.trektalk.profile.view.components.spokenHours
import com.trektalk.profile.view.components.tilesInRow
import com.trektalk.profile.view.components.unfinished
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.Place
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The phone's own dates and languages are needed here, so Android is imitated. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProfilePartsTest {
    @Test
    fun `numbers are short and have their unit`() {
        assertEquals("214.3 km", kilometersText(214_300.0))
        assertEquals("1,214.3 km", kilometersText(1_214_300.0))
        assertEquals("8,420 m", metersText(8_420.0))
        assertEquals("61:40 h", hoursText(totals.durationMillis))
        assertEquals("0:05 h", hoursText(5 * 60_000L))
        assertEquals("61 hours, 40 minutes", spokenHours(totals.durationMillis))
        assertEquals("64 MB", megabytesText(64_000_000))
        assertEquals("0 MB", megabytesText(0))
        assertEquals("< 1 MB", megabytesText(500))
    }

    @Test
    fun `a day has its year only if it is another one`() {
        assertEquals("Sunday, October 11", dayText(longest.startedAt, LocalDate.of(2026, 12, 24)))
        assertEquals("Sunday, October 11, 2026", dayText(longest.startedAt, LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `the months have the names of the phone's language`() {
        assertEquals("January", monthName(0))
        assertEquals("December", monthName(11))
        assertEquals("JFMAMJJASOND", (0..11).joinToString("") { monthLetter(it) })
    }

    @Test
    fun `the best month has the highest bar, and an empty one can still be seen`() {
        assertEquals(92f, barHeight(32_600.0, 32_600.0))
        assertEquals(46f, barHeight(16_300.0, 32_600.0), 0.01f)
        assertEquals(6f, barHeight(0.0, 32_600.0))
        assertEquals(6f, barHeight(0.0, 0.0))
    }

    @Test
    fun `a year that is not known has twelve empty months, and the first year is always there`() {
        val flat = flatCalendar(LocalDate.of(2027, 3, 1))
        assertEquals(listOf(2026, 2027), flat.years.map { it.year })
        assertEquals(2 to 1, flat.month to flat.day)
        assertEquals(List(12) { 0.0 }, flat.years.last().monthMeters)
    }

    @Test
    fun `a month opens on today, on its last trek, or on its first day`() {
        assertEquals(24, calendar.dayToShow(monthNumber = 11))
        assertEquals(11, calendar.dayToShow(monthNumber = 9))
        assertEquals(1, calendar.dayToShow(monthNumber = 1))
    }

    @Test
    fun `the first letter is what a reader sees as one`() {
        assertEquals("A", firstLetter("  asha"))
        assertEquals("a letter with its accent", "E\u0301", firstLetter("e\u0301lise"))
        assertNull(firstLetter("  "))
    }

    @Test
    fun `a name must not be empty or longer than 48 bytes`() {
        assertEquals(NameProblem.Empty, nameProblem("  "))
        assertNull(nameProblem("a".repeat(48)))
        assertNull("spaces around it are not saved", nameProblem(" ${"a".repeat(48)} "))
        assertEquals(NameProblem.TooLong, nameProblem("a".repeat(49)))
        assertEquals("a letter can have three bytes", NameProblem.TooLong, nameProblem("आ".repeat(17)))
    }

    @Test
    fun `a phone number has only what can be dialled`() {
        assertEquals("+91 (98000) 000-00", numberFrom("+91 (98000) 000-00 call").trim())
        assertEquals(30, numberFrom("1".repeat(50)).length)
    }

    @Test
    fun `the area that is being downloaded comes first`() {
        assertEquals("Triund", unfinished(areas)?.name)
        val waiting = area(4, "Waiting", AreaState.WaitingForSignal)
        val tooLarge = area(5, "Too large", AreaState.TooLarge)
        assertEquals("Waiting", unfinished(areas.dropLast(1) + tooLarge + waiting)?.name)
        assertEquals("Too large", unfinished(areas.dropLast(1) + tooLarge)?.name)
        assertEquals("Kheerganga", unfinished(areas.dropLast(1))?.name)
        assertNull(unfinished(areas.take(1)))
        assertNull(unfinished(emptyList()))
    }

    @Test
    fun `the map shows the newest area, or else the place of the phone`() {
        val old = areas[0].copy(bounds = Bounds(10.0, 70.0, 11.0, 71.0))
        val new = areas[1].copy(bounds = Bounds(30.0, 77.0, 30.2, 77.2))
        val here = Place(32.241, 77.189)
        val square = checkNotNull(mapsSquare(listOf(new, old, areas[2]), here, 360))
        assertEquals(30.1, square.latitude, 0.001)
        assertEquals(360, square.side)
        assertEquals("only the strip that is seen", 124, square.high)
        assertEquals(32.24, checkNotNull(mapsSquare(areas, here, 360)).latitude, 0.001)
        assertNull(mapsSquare(areas, null, 360))
        assertNull(mapsSquare(null, here, 0))
    }

    @Test
    fun `a few steps do not draw the map again`() {
        val here = mapsSquare(null, Place(32.2411, 77.1892), 360)
        assertEquals(here, mapsSquare(null, Place(32.2412, 77.1893), 360))
        assertNotEquals(here, mapsSquare(null, Place(32.29, 77.1892), 360))
    }

    @Test
    fun `with larger text fewer tiles stand beside each other`() {
        assertEquals(listOf(3, 2, 1), listOf(1f, 1.3f, 2f).map(::tilesInRow))
    }

    @Test
    fun `every licence in the app can be read`() {
        assertEquals("Anek Latin", licenceName("anek-latin-OFL.txt"))
        val licences = readLicences(RuntimeEnvironment.getApplication().assets)
        assertEquals(listOf("Anek Latin", "Material Symbols"), licences.map { it.name })
        assertTrue(licences.all { it.text.length > 1_000 })
        assertEquals("Anek", licenceName("anek-OFL.a-b"))
    }
}
