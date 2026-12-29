package com.trektalk.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.history.view.components.SheetState
import com.trektalk.history.view.components.SheetStop
import com.trektalk.history.view.screens.HistoryScreen
import com.trektalk.history.view.screens.TrekDetailsScreen
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekPeriod
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.history.HistoryState
import com.trektalk.shared.presentation.history.TrekDetailsState
import kotlinx.coroutines.Dispatchers
import org.junit.Test

class HistoryPictures : Pictures() {
    private val few = listOf(
        trek(1, "2026-07-19T05:28", 4, 20, 33),
        trek(2, "2026-08-02T06:42", 1, 4, 51),
        trek(3, "2026-08-14T05:50", 2, 21, 8, TrackingMode.Performance),
        trek(4, "2026-09-26T07:35", 3, 12, 40),
        trek(5, "2026-09-27T06:10", 4, 38, 25),
        trek(6, "2026-09-27T16:45", 0, 10, 2, TrackingMode.Performance),
    )
    private val many = List(80) {
        val start = "%d-%02d-%02dT06:%02d".format(2024 + it / 36, it / 3 % 12 + 1, it % 28 + 1, it % 60)
        trek(it + 1L, start, it * 7 % 14, 13)
    }
    private val long = trek(5, "2026-09-27T06:10", 4, 38, 25)

    private fun list(name: String, look: Look, treks: List<Trek>?) =
        picture(name, look) { InApp(look) { HistoryScreen(HistoryState(treks?.map { it.finished() }), onOpen = {}) } }

    private fun details(
        name: String, look: Look, view: TrekView?, from: Rect? = null, part: () -> Float = { 1f },
    ) = picture(name, look) {
        InApp(look) { TrekDetailsScreen(TrekDetailsState(view), {}, Dispatchers.Unconfined, from, part) }
    }.also { opened(name, look) }

    /** The route and the climb first draw themselves. */
    private fun opened(name: String, look: Look) {
        rule.mainClock.advanceTimeBy(6_000)
        rule.waitForIdle()
        save(name, look)
    }

    @Test
    fun listLight() = list("history", Look.Light, few)

    @Test
    fun listDark() = list("history", Look.Dark, few)

    @Test
    fun listLargeText() = list("history", Look.LargeText, few)

    @Test
    fun listSideways() = list("history", Look.Sideways, few)

    @Test
    fun manyTreks() = list("history-many", Look.Light, many)

    @Test
    fun oneTrek() = list("history-one", Look.Light, few.takeLast(1))

    @Test
    fun forgottenTrek() = list("history-forgotten", Look.Light, few + trek(9, "2026-09-28T06:10", 53, 2))

    private fun noneInTime(look: Look) = picture("history-none-in-time", look) {
        InApp(look) {
            val all = few.map { it.finished() }
            HistoryScreen(HistoryState(all, TrekPeriod.ThisYear, emptyList()), onOpen = {})
        }
    }

    @Test
    fun noneInTimeLight() = noneInTime(Look.Light)

    @Test
    fun noneInTimeDark() = noneInTime(Look.Dark)

    @Test
    fun noneInTimeLarge() = noneInTime(Look.LargeText)

    @Test
    fun noneInTimeSideways() = noneInTime(Look.Sideways)

    @Test
    fun empty() = list("history-empty", Look.Light, emptyList())

    @Test
    fun detailsLight() = details("details", Look.Light, walk(long))

    @Test
    fun detailsDark() = details("details", Look.Dark, walk(long))

    @Test
    fun detailsLargeText() = details("details", Look.LargeText, walk(long))

    @Test
    fun detailsSideways() = details("details", Look.Sideways, walk(long))

    private fun sheet(name: String, look: Look, stop: SheetStop, index: Int = 0, offset: Int = 0) =
        picture(name, look) {
            InApp(look) {
                TrekDetailsScreen(
                    TrekDetailsState(walk(long)), {}, Dispatchers.Unconfined, place = SheetState(stop),
                    list = rememberLazyListState(index, offset),
                )
            }
        }.also { opened(name, look) }

    @Test
    fun detailsHigh() = sheet("details-high", Look.Light, SheetStop.High)

    @Test
    fun detailsHighDark() = sheet("details-high", Look.Dark, SheetStop.High)

    @Test
    fun detailsHighLargeText() = sheet("details-high", Look.LargeText, SheetStop.High, index = 5)

    @Test
    fun detailsLow() = sheet("details-low", Look.Light, SheetStop.Low)

    @Test
    fun detailsLowLargeText() = sheet("details-low", Look.LargeText, SheetStop.Low)

    @Test
    fun detailsFolding() = sheet("details-folding", Look.Light, SheetStop.High, index = 0, offset = 80)

    @Test
    fun detailsFoldingClimb() = sheet("details-climb", Look.Light, SheetStop.Middle, index = 2, offset = 60)

    @Test
    fun detailsEnd() = sheet("details-end", Look.Light, SheetStop.High, index = 30)

    @Test
    fun detailsMarked() {
        details("details-marked", Look.Light, walk(long))
        rule.onNode(hasContentDescription("Climb.", substring = true)).performTouchInput { click(center) }
        rule.waitForIdle()
        save("details-marked", Look.Light)
    }

    @Test
    fun detailsKilometer() {
        details("details-kilometer", Look.Light, walk(long))
        val row = hasContentDescription("Kilometre 3,", substring = true)
        rule.onNode(hasScrollAction()).performScrollToNode(row)
        rule.onNode(row).performClick()
        rule.waitForIdle()
        save("details-kilometer", Look.Light)
    }

    @Test
    fun detailsWithoutHeights() = details("details-no-heights", Look.Light, walk(long) { null })

    @Test
    fun rightToLeft() = picture("history-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HistoryScreen(HistoryState(few.map { it.finished() }), onOpen = {})
        }
    }

    @Test
    fun detailsRightToLeft() = picture("details-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }.also { opened("details-rtl", Look.Light) }

    @Test
    fun detailsOnSmallPhone() = picture("details-small", Look.Light) {
        Box(Modifier.size(360.dp, 510.dp)) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }.also { opened("details-small", Look.Light) }

    @Test
    fun detailsOnMediumPhone() = picture("details-medium", Look.Light) {
        Box(Modifier.size(360.dp, 640.dp)) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }.also { opened("details-medium", Look.Light) }

    @Test
    fun notYetKnown() = picture("history-unknown", Look.Light) {
        InApp(Look.Light) { HistoryScreen(HistoryState(few.map { FinishedTrek(it) }), onOpen = {}) }
    }

    @Test
    fun emptyDark() = list("history-empty", Look.Dark, emptyList())

    @Test
    fun emptyLargeText() = list("history-empty", Look.LargeText, emptyList())

    /** A card on its way into its page. */
    private fun growing(name: String, part: Float) = details(
        name, Look.Dark, walk(long), Rect(32f, 460f, 790f, 684f), { part },
    )

    @Test
    fun growingEarly() = growing("grow-1", 0.2f)

    @Test
    fun growingHalf() = growing("grow-2", 0.5f)

    @Test
    fun growingLate() = growing("grow-3", 0.75f)

    @Test
    fun scrolled() {
        val treks = many.map { it.finished() }
        picture("history-scrolled", Look.Light) {
            InApp(Look.Light) {
                HistoryScreen(HistoryState(treks), onOpen = {}, list = rememberLazyListState(3, 90))
            }
        }
    }
}
