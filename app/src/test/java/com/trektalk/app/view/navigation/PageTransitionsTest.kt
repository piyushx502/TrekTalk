package com.trektalk.app.view.navigation

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.ProfileTrek
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.profile.view.navigation.About
import com.trektalk.profile.view.navigation.ProfileHome
import com.trektalk.profile.view.navigation.Settings
import com.trektalk.profile.view.navigation.Statistics
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.Privacy
import com.trektalk.trek.view.navigation.ProfileCheck
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import org.junit.Assert.assertEquals
import org.junit.Test

class PageTransitionsTest {
    @Test
    fun `another tab is not a page of this one`() {
        assertEquals(PageChange.Tab, pageChange(SquadHome::class, HistoryHome::class))
        assertEquals(PageChange.Tab, pageChange(TrekCheck::class, SquadHome::class))
        assertEquals(PageChange.Tab, pageChange(OfflineMapsHome::class, TrekCheck::class))
    }

    @Test
    fun `tabs slide the way the mark goes`() {
        assertEquals(SlideDirection.Start, tabDirection(SquadHome::class, HistoryHome::class))
        assertEquals(SlideDirection.End, tabDirection(HistoryHome::class, SquadHome::class))
        assertEquals(null, tabDirection(ProfileHome::class, About::class))
    }

    @Test
    fun `SOS never slides and no page slides off over it`() {
        assertEquals(true, hasSos(SquadHome::class))
        assertEquals(true, hasSos(SquadChat::class))
        assertEquals(null, slideAwayDirection(HistoryHome::class, SquadHome::class))
        assertEquals(null, slideAwayDirection(SquadHome::class, ProfileHome::class))
        assertEquals(null, slideAwayDirection(SquadChat::class, HistoryHome::class))
        assertEquals(SlideDirection.Start, slideAwayDirection(HistoryHome::class, ProfileHome::class))
    }

    @Test
    fun `no page that grows has SOS, and Trek's check opens at once`() {
        assertEquals(false, GrowingPages.any(::hasSos))
        assertEquals(false, TrekCheck::class in GrowingPages)
        assertEquals(false, TrekHome::class in GrowingPages)
    }

    @Test
    fun `a screen of the same tab is a page`() {
        val pages = listOf(
            OfflineMapsHome::class, About::class, ProfileCheck::class, Privacy::class, ProfileTrek::class,
            Statistics::class, Settings::class,
        )
        for (page in pages) {
            assertEquals(PageChange.Page, pageChange(ProfileHome::class, page))
            assertEquals(PageChange.Page, pageChange(page, ProfileHome::class))
        }
    }

    @Test
    fun `a trek grows out of its card and back, but not from another tab`() {
        assertEquals(PageChange.Card, pageChange(HistoryHome::class, TrekDetails::class))
        assertEquals(PageChange.Card, pageChange(TrekDetails::class, HistoryHome::class))
        assertEquals(PageChange.WithMap, pageChange(TrekDetails::class, SquadHome::class))
    }

    @Test
    fun `a chat grows out of its row and back, but not from another tab`() {
        assertEquals(PageChange.Card, pageChange(SquadHome::class, SquadChat::class))
        assertEquals(PageChange.Card, pageChange(SquadChat::class, SquadHome::class))
        assertEquals(PageChange.Tab, pageChange(SquadChat::class, HistoryHome::class))
        assertEquals(PageChange.WithMap, pageChange(TrekHome::class, SquadChat::class))
    }

    @Test
    fun `a screen with a map never moves, whichever way it goes`() {
        for (map in listOf(TrekHome::class, TrekDetails::class, NewArea::class)) {
            for (other in listOf(SquadHome::class, OfflineMapsHome::class, TrekCheck::class)) {
                assertEquals(PageChange.WithMap, pageChange(map, other))
                assertEquals(PageChange.WithMap, pageChange(other, map))
            }
        }
    }
}
