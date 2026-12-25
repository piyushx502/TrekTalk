package com.trektalk.shared.data.push

import com.trektalk.shared.domain.chat.ExpiringPhotos
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoTimesTest {
    private val india = TimeZone.of("Asia/Kolkata")
    private val times = PhotoTimes(india)

    private fun at(day: Int, time: String, zone: TimeZone = india) =
        LocalDateTime.parse("2026-12-${day}T$time").toInstant(zone).epochSeconds

    @Test
    fun `it comes only between 9 and 21 on the clock of this phone`() {
        val gone = at(12, "09:30")
        val expected = mapOf(
            "08:59:59" to WarningTime.NotNow, "09:00" to WarningTime.Now, "20:59:59" to WarningTime.Now,
            "21:00" to WarningTime.NotNow, "23:59" to WarningTime.NotNow,
        )
        val late = at(12, "20:00")
        assertEquals(expected, expected.mapValues { times.of(late, lastTold = null, at(11, it.key)) })
        assertEquals(WarningTime.Now, times.of(gone, null, at(11, "09:30")))
    }

    @Test
    fun `it comes once a day, and again on the next`() {
        val gone = at(12, "20:00")
        val told = at(11, "09:00")
        assertEquals(WarningTime.NotNow, times.of(gone, told, at(11, "20:30")))
        assertEquals(WarningTime.Now, times.of(gone, told, at(12, "09:00")))
        assertEquals("the clock was set back", WarningTime.Now, times.of(gone, at(13, "09:00"), at(11, "10:00")))
    }

    @Test
    fun `at night it comes only if the morning is too late, and quietly`() {
        val early = at(12, "05:00")
        assertEquals(WarningTime.NowQuietly, times.of(early, null, at(11, "22:00")))
        assertEquals(WarningTime.NowQuietly, times.of(early, null, at(12, "04:00")))
        assertEquals("told in the evening", WarningTime.NotNow, times.of(early, at(11, "18:00"), at(12, "00:30")))
        // Android may wake the app later than planned.
        assertEquals(WarningTime.NowQuietly, times.of(at(12, "09:20"), null, at(11, "22:00")))
        assertEquals(WarningTime.NotNow, times.of(at(12, "10:20"), null, at(11, "22:00")))
        assertEquals("gone", WarningTime.NotNow, times.of(early, null, at(12, "05:00")))
    }

    /** Whatever the minute a photo was sent. The app knows of a photo from the start of the day before. */
    @Test
    fun `every photo is announced on the morning before`() {
        for (minute in 0 until 24 * 60 step 7) {
            val gone = at(12, "00:00") + minute * 60L
            var now = at(11, "00:00")
            var told: Long? = null
            while (now < gone && told == null) {
                if (times.of(gone, null, now) != WarningTime.NotNow) told = now
                now = times.nextLook(listOf(ExpiringPhotos("r", 1, gone)), now)
            }
            assertEquals("deleted $minute minutes after midnight", at(11, "09:00"), told)
        }
    }

    @Test
    fun `the next look is at a fixed hour, at midnight, or when photos are gone`() {
        assertEquals(at(11, "09:00"), times.nextLook(emptyList(), at(11, "03:00")))
        assertEquals(at(11, "12:00"), times.nextLook(emptyList(), at(11, "09:00")))
        assertEquals(at(12, "09:00"), times.nextLook(emptyList(), at(11, "20:00")))
        val photos = listOf(ExpiringPhotos("a", 1, at(12, "20:00")), ExpiringPhotos("b", 1, at(11, "13:00")))
        assertEquals(at(11, "13:00") + 1, times.nextLook(photos, at(11, "12:00")))
        assertEquals(at(12, "00:00"), times.nextLook(photos, at(11, "20:00")))
    }

    @Test
    fun `the days when the clocks change are no problem`() {
        val berlin = TimeZone.of("Europe/Berlin")
        fun time(text: String) = LocalDateTime.parse(text).toInstant(berlin).epochSeconds
        val times = PhotoTimes(berlin)
        assertEquals(time("2026-10-25T09:00"), times.nextLook(emptyList(), time("2026-10-24T20:30")))
        assertEquals(time("2026-03-29T09:00"), times.nextLook(emptyList(), time("2026-03-28T20:30")))
    }
}
