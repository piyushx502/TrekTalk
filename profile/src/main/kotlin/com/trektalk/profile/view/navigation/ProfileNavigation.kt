package com.trektalk.profile.view.navigation

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.design.components.GrowingPage
import com.trektalk.design.components.OverMap
import com.trektalk.profile.view.screens.*
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import kotlinx.serialization.Serializable

@Serializable
data object ProfileHome

@Serializable
data object Statistics

@Serializable
data object Settings

@Serializable
data object About

/** A second tap comes while the first one already opens a page. */
private fun NavBackStackEntry.once(open: () -> Unit): () -> Unit =
    { if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) open() }

/**
 * [openPoints] is how much the trek check still asks for. It is worked out in the app, because the check belongs to
 * another feature. Profile and its pages share their numbers, so that nothing is worked out twice.
 */
fun NavGraphBuilder.profileScreens(
    squadViewModel: SquadViewModel, sosViewModel: SosViewModel, offlineMapsViewModel: OfflineMapsViewModel,
    version: String, openPoints: @Composable () -> Int, ways: ProfileWays,
) {
    composable<ProfileHome> { entry ->
        OverMap(ProfileHome::class) {
            ProfileRoute(squadViewModel, sosViewModel, openPoints(), rememberOnce(entry, ways))
        }
    }
    composable<Statistics> { entry ->
        GrowingPage(Statistics::class) {
            StatisticsRoute(keptProfileViewModel(), rememberOnce(entry, ways))
        }
    }
    composable<Settings> { entry ->
        GrowingPage(Settings::class) {
            SettingsRoute(keptProfileViewModel(), offlineMapsViewModel, version, rememberOnce(entry, ways))
        }
    }
    composable<About> { GrowingPage(About::class) { AboutScreen(version) } }
}

@Composable
private fun rememberOnce(entry: NavBackStackEntry, ways: ProfileWays): ProfileWays {
    val now by rememberUpdatedState(ways)
    return remember(entry) {
        ProfileWays(
            entry.once { now.onStart() }, entry.once { now.onHistory() },
            onTrek = { trekId -> entry.once { now.onTrek(trekId) }() }, entry.once { now.onMaps() },
            entry.once { now.onCheck() }, entry.once { now.onPrivacy() }, entry.once { now.onAbout() },
            entry.once { now.onStatistics() }, entry.once { now.onSettings() },
            entry.once { now.onTutorial() },
        )
    }
}
