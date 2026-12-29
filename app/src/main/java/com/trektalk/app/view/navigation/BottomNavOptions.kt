package com.trektalk.app.view.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.trektalk.app.R
import com.trektalk.design.R as DesignR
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
        setOf(TrekHome::class, TrekCheck::class),
    ),
    Squad(
        SquadHome, DesignR.string.squad, R.drawable.ic_nav_squad_outline, R.drawable.ic_nav_squad_solid,
        setOf(SquadHome::class, SquadChat::class),
    ),
    History(
        HistoryHome, R.string.history, R.drawable.ic_nav_history_outline, R.drawable.ic_nav_history_solid,
        setOf(HistoryHome::class, TrekDetails::class),
    ),
    Profile(
        ProfileHome, R.string.profile, R.drawable.ic_nav_profile_outline, R.drawable.ic_nav_profile_solid,
        setOf(
            ProfileHome::class, Statistics::class, Settings::class, About::class, OfflineMapsHome::class,
            NewArea::class, ProfileCheck::class, Privacy::class, ProfileTrek::class,
        ),
    ),
    ;

    companion object {
        val Start = Trek
    }
}
