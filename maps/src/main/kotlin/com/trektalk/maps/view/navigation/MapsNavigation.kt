package com.trektalk.maps.view.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.design.components.GrowingPage
import com.trektalk.maps.view.screens.NewAreaRoute
import com.trektalk.maps.view.screens.OfflineMapsRoute
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel
import kotlinx.serialization.Serializable

@Serializable
data object OfflineMapsHome

@Serializable
data object NewArea

/** Both screens share [viewModel], so that a download goes on when the user goes back to the list. */
fun NavGraphBuilder.offlineMapScreens(viewModel: OfflineMapsViewModel, onAdd: () -> Unit, onDone: () -> Unit) {
    composable<OfflineMapsHome> { GrowingPage(OfflineMapsHome::class) { OfflineMapsRoute(viewModel, onAdd) } }
    composable<NewArea> { NewAreaRoute(viewModel, onDone) }
}
