package com.trektalk.history.view.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.trektalk.history.view.screens.HistoryRoute
import com.trektalk.history.view.screens.TrekDetailsRoute
import kotlinx.serialization.Serializable

@Serializable
data object HistoryHome

@Serializable
data class TrekDetails(val trekId: Long)

fun NavGraphBuilder.historyScreens(onOpen: (Long) -> Unit) {
    composable<HistoryHome> { HistoryRoute(onOpen) }
    composable<TrekDetails> { entry -> TrekDetailsRoute(entry.toRoute<TrekDetails>().trekId) }
}
