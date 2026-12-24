package com.trektalk.profile

import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState
import com.trektalk.shared.domain.trek.TrekCalendar
import com.trektalk.shared.domain.trek.TrekRecord
import com.trektalk.shared.domain.trek.TrekSums
import com.trektalk.shared.domain.trek.TrekTotals
import com.trektalk.shared.domain.trek.TrekYear
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** This time on this phone's clock. */
internal fun time(text: String): Long =
    LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal val longest = TrekRecord(18_400.0, time("2026-10-11T07:05"), trekId = 7)
internal val highest = TrekRecord(2_875.0, time("2026-05-23T06:10"), trekId = 4)

/** 148.6 km in all, most of them in October. All treks of a month were on its 11th, only December has two. */
internal val year = TrekYear(
    2026,
    listOf(8.2, 0.0, 14.6, 9.4, 21.8, 6.1, 0.0, 4.9, 17.3, 32.6, 19.5, 14.2).mapIndexed { month, all ->
        List(LocalDate.of(2026, month + 1, 1).lengthOfMonth()) { day ->
            when {
                month == 11 && day == 22 -> 4_200.0
                day == 10 -> all * 1000 - if (month == 11) 4_200.0 else 0.0
                else -> 0.0
            }
        }
    },
)
internal val calendar = TrekCalendar(listOf(year), month = 11, day = 24)
internal val sums = TrekSums(214_300.0, 8_420.0, longest, highest.copy(value = 1_140.0), highest, calendar)

/** 61 hours and 40 minutes. */
internal val totals = TrekTotals(23, (61 * 60 + 40) * 60_000L, sums)

internal fun area(id: Long, name: String, state: AreaState, megabytes: Int = 17) =
    Area(id, name, state, percent = 46, bytes = megabytes * 1_000_000L)

internal val areas = listOf(
    area(1, "Hampta Pass", AreaState.Complete, 38), area(2, "Kheerganga", AreaState.Paused, 9),
    area(3, "Triund", AreaState.Downloading),
)
