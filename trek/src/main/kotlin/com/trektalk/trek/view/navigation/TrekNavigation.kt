package com.trektalk.trek.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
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

fun NavGraphBuilder.trekScreens(
    viewModel: TrekViewModel,
    sosButton: @Composable (Modifier) -> Unit,
    onOfflineMaps: () -> Unit,
    onCheck: () -> Unit,
    onPrivacy: () -> Unit,
) {
    composable<TrekHome> { TrekRoute(viewModel, sosButton, onOfflineMaps, onCheck) }
    composable<TrekCheck> { TrekCheckRoute(onPrivacy) }
    composable<Privacy> { PrivacyScreen() }
}
