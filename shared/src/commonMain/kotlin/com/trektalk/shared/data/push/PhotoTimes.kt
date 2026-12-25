package com.trektalk.shared.data.push

import com.trektalk.shared.domain.chat.ExpiringPhotos
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private const val FIRST_HOUR = 9
private const val END_HOUR = 21
private const val DAY_SECONDS = 24 * 60 * 60L

/** Android may look up to an hour late, and by then the photos must still be there. */
private const val LATE_SECONDS = 60 * 60L

/** When a closed app looks for photos that are deleted soon. The last one leaves room to be late before 21:00. */
private val LookHours = listOf(FIRST_HOUR, 12, 15, 18, 20)

internal enum class WarningTime {
    Now,

    /** The phone was off or the photos came late, and in the morning they would be gone. Without a sound. */
    NowQuietly,
    NotNow,
}

/**
 * When to say that photos are deleted soon: from 9:00 to 21:00, and once on each day. [lastTold] is when this squad had
 * its last notification. All times are in Unix seconds.
 */
internal class PhotoTimes(private val zone: TimeZone) {
    fun of(deleteAt: Long, lastTold: Long?, now: Long): WarningTime {
        if (deleteAt <= now) return WarningTime.NotNow
        // Somebody may have set the clock back.
        val told = lastTold?.takeIf { it <= now }
        val time = local(now)
        if (time.hour in FIRST_HOUR until END_HOUR) {
            return if (told != null && dayOf(told) == time.date) WarningTime.NotNow else WarningTime.Now
        }
        val morning = if (time.hour < FIRST_HOUR) time.date else time.date.next()
        val isTooLate = deleteAt <= at(morning, FIRST_HOUR) + LATE_SECONDS
        val wasTold = told != null && now - told < DAY_SECONDS
        return if (isTooLate && !wasTold) WarningTime.NowQuietly else WarningTime.NotNow
    }

    /** At fixed hours, and when a notification becomes wrong: at midnight, and when photos are deleted. */
    fun nextLook(photos: List<ExpiringPhotos>, now: Long): Long {
        val today = dayOf(now)
        val hours = LookHours.map { at(today, it) } + at(today.next(), FIRST_HOUR)
        val changes = photos.map { it.deleteAt + 1 }
        val midnight = if (photos.isEmpty()) emptyList() else listOf(today.next().atStartOfDayIn(zone).epochSeconds)
        return (hours + changes + midnight).filter { it > now }.min()
    }

    private fun local(time: Long) = Instant.fromEpochSeconds(time).toLocalDateTime(zone)
    private fun dayOf(time: Long) = local(time).date
    private fun LocalDate.next() = plus(1, DateTimeUnit.DAY)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).toInstant(zone).epochSeconds
}
