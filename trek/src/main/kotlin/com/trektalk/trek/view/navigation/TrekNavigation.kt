package com.trektalk.trek.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.trek.TrekViewModel
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckRoute
import com.trektalk.trek.view.screens.TrekRoute
import kotlinx.serialization.Serializable

@Serializable
data object TrekHome

@Serializable
data object TrekCheck

/** Opened from Profile only. */
@Serializable
data object Privacy

/** The trek check, opened from Profile. It belongs to that tab, so that it stays marked. */
@Serializable
data object ProfileCheck

/** [usualMode] is what a new trek starts with. */
fun NavGraphBuilder.trekScreens(
    viewModel: TrekViewModel,
    sosViewModel: SosViewModel,
    usualMode: () -> TrackingMode,
    sosButton: @Composable (Modifier) -> Unit,
    onCheck: () -> Unit,
) {
    composable<TrekHome> { TrekRoute(viewModel, sosViewModel, usualMode(), sosButton, onCheck) }
    composable<TrekCheck> { TrekCheckRoute() }
    composable<Privacy> { PrivacyScreen() }
    composable<ProfileCheck> { TrekCheckRoute() }
}
