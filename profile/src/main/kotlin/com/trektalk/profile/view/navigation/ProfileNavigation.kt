package com.trektalk.profile.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.profile.view.screens.AboutScreen
import com.trektalk.profile.view.screens.ProfileRoute
import com.trektalk.profile.view.screens.ProfileWays
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import kotlinx.serialization.Serializable

@Serializable
data object ProfileHome

@Serializable
data object About

/** A second tap comes while the first one already opens a page. */
private fun NavBackStackEntry.once(open: () -> Unit): () -> Unit =
    { if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) open() }

/**
 * [openPoints] is how much the trek check still asks for. It is worked out in the app, because the check belongs to
 * another feature.
 */
@Suppress("LongParameterList") // Profile leads to more places than any other tab.
fun NavGraphBuilder.profileScreens(
    squadViewModel: SquadViewModel, sosViewModel: SosViewModel, offlineMapsViewModel: OfflineMapsViewModel,
    version: String, openPoints: @Composable () -> Int,
    onStart: () -> Unit, onHistory: () -> Unit, onTrek: (Long) -> Unit, onMaps: () -> Unit, onCheck: () -> Unit,
    onPrivacy: () -> Unit, onAbout: () -> Unit,
) {
    composable<ProfileHome> { entry ->
        val ways = remember(entry) {
            ProfileWays(
                entry.once(onStart), entry.once(onHistory),
                onTrek = { trekId -> entry.once { onTrek(trekId) }() }, entry.once(onMaps),
                entry.once(onCheck), entry.once(onPrivacy), entry.once(onAbout),
            )
        }
        ProfileRoute(squadViewModel, sosViewModel, offlineMapsViewModel, version, openPoints(), ways)
    }
    composable<About> { AboutScreen(version) }
}
