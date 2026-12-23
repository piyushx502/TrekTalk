package com.trektalk.trek.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckRoute
import com.trektalk.trek.view.screens.TrekRoute
import kotlinx.serialization.Serializable

@Serializable
data object TrekHome

@Serializable
data object TrekCheck

@Serializable
data object Privacy

/** The same two screens, opened from Profile. They belong to its tab, so that it stays marked. */
@Serializable
data object ProfileCheck

@Serializable
data object ProfilePrivacy

/** [usualMode] is what a new trek starts with. */
fun NavGraphBuilder.trekScreens(
    viewModel: TrekViewModel,
    usualMode: () -> TrackingMode,
    sosButton: @Composable (Modifier) -> Unit,
    onCheck: () -> Unit,
    onPrivacy: () -> Unit,
    onPrivacyFromProfile: () -> Unit,
) {
    composable<TrekHome> { TrekRoute(viewModel, usualMode(), sosButton, onCheck) }
    composable<TrekCheck> { TrekCheckRoute(onPrivacy) }
    composable<Privacy> { PrivacyScreen() }
    composable<ProfileCheck> { TrekCheckRoute(onPrivacyFromProfile) }
    composable<ProfilePrivacy> { PrivacyScreen() }
}
