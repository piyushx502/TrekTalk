package com.trektalk.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.InApp
import com.trektalk.design.Look
import com.trektalk.design.Pictures
import com.trektalk.design.components.Deck
import com.trektalk.history.view.components.ClimbPanel
import com.trektalk.history.view.screens.HistoryScreen
import com.trektalk.history.view.screens.TrekDetailsScreen
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.climb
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
        picture(name, look) { InApp(look) { HistoryScreen(HistoryState(treks), onOpen = {}) } }

    private fun details(name: String, look: Look, view: TrekView?) = picture(name, look) {
        InApp(look) { TrekDetailsScreen(TrekDetailsState(view), onExport = {}, Dispatchers.Unconfined) }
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

    @Test
    fun detailsWithoutHeights() = details("details-no-heights", Look.Light, walk(long) { null })

    @Test
    fun chosenPlace() = picture("climb-chosen", Look.Light) {
        val climb = climb(walk(long).points)
        Deck {
            Box(Modifier.padding(16.dp)) { ClimbPanel(climb, chosen = 150, onChoose = {}, chartHeight = 132.dp) }
        }
    }

    @Test
    fun rightToLeft() = picture("history-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HistoryScreen(HistoryState(few), onOpen = {})
        }
    }

    @Test
    fun detailsRightToLeft() = picture("details-rtl", Look.Light) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }

    @Test
    fun detailsOnSmallPhone() = picture("details-small", Look.Light) {
        Box(Modifier.size(360.dp, 510.dp)) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }

    @Test
    fun detailsOnMediumPhone() = picture("details-medium", Look.Light) {
        Box(Modifier.size(360.dp, 640.dp)) {
            TrekDetailsScreen(TrekDetailsState(walk(long)), onExport = {}, Dispatchers.Unconfined)
        }
    }
}
