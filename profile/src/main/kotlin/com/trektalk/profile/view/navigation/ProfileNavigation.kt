package com.trektalk.profile.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.design.components.GrowingPage
import com.trektalk.profile.view.screens.AboutScreen
import com.trektalk.profile.view.screens.ProfileRoute
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.profile.view.screens.SettingsRoute
import com.trektalk.profile.view.screens.StatisticsRoute
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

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
 * another feature. [home] is Profile itself, which stays below its pages. They share its numbers, so that nothing is
 * worked out twice.
 */
@Suppress("LongParameterList") // Profile leads to more places than any other tab.
fun NavGraphBuilder.profileScreens(
    squadViewModel: SquadViewModel, sosViewModel: SosViewModel, offlineMapsViewModel: OfflineMapsViewModel,
    version: String, home: () -> ViewModelStoreOwner, openPoints: @Composable () -> Int, ways: ProfileWays,
) {
    composable<ProfileHome> { entry ->
        ProfileRoute(squadViewModel, sosViewModel, openPoints(), rememberOnce(entry, ways))
    }
    composable<Statistics> { entry ->
        val owner = remember(entry) { home() }
        GrowingPage(Statistics::class) {
            StatisticsRoute(koinViewModel(viewModelStoreOwner = owner), rememberOnce(entry, ways))
        }
    }
    composable<Settings> { entry ->
        val owner = remember(entry) { home() }
        GrowingPage(Settings::class) {
            SettingsRoute(
                koinViewModel(viewModelStoreOwner = owner), offlineMapsViewModel, version, rememberOnce(entry, ways),
            )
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
        )
    }
}
