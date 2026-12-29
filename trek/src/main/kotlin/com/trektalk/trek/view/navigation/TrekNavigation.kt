package com.trektalk.trek.view.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.design.components.GrowingPage
import com.trektalk.shared.presentation.push.PushViewModel
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckRoute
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

/** Not [TrekHome]: the app adds it, because its map goes on behind the clock of the phone. */
fun NavGraphBuilder.trekScreens(pushViewModel: PushViewModel) {
    composable<TrekCheck> { TrekCheckRoute(pushViewModel) }
    composable<Privacy> { GrowingPage(Privacy::class) { PrivacyScreen() } }
    composable<ProfileCheck> { GrowingPage(ProfileCheck::class) { TrekCheckRoute(pushViewModel) } }
}
