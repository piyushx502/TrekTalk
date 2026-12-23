package com.trektalk.app.view.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
import com.trektalk.history.view.navigation.HistoryHome
import com.trektalk.history.view.navigation.TrekDetails
import com.trektalk.maps.view.navigation.NewArea
import com.trektalk.maps.view.navigation.OfflineMapsHome
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.Privacy
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import kotlin.reflect.KClass

/**
 * The tabs, two on each side of Talk. A tab opens with [home] and stays marked while one of its [screens] is shown.
 */
enum class BottomNavOptions(
    val home: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val openIcon: Int,
    val screens: Set<KClass<*>>,
) {
    Trek(
        TrekHome, R.string.trek, R.drawable.ic_nav_trek_outline, R.drawable.ic_nav_trek_solid,
        setOf(TrekHome::class, TrekCheck::class, Privacy::class),
    ),
    Squad(
        SquadHome, DesignR.string.squad, R.drawable.ic_nav_squad_outline, R.drawable.ic_nav_squad_solid,
        setOf(SquadHome::class),
    ),
    Maps(
        OfflineMapsHome, R.string.maps, R.drawable.ic_nav_map_outline, R.drawable.ic_nav_map_solid,
        setOf(OfflineMapsHome::class, NewArea::class),
    ),
    History(
        HistoryHome, R.string.history, R.drawable.ic_nav_history_outline, R.drawable.ic_nav_history_solid,
        setOf(HistoryHome::class, TrekDetails::class),
    ),
    ;

    companion object {
        val Start = Trek
    }
}
