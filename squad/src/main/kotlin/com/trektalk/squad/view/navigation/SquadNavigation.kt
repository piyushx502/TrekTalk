package com.trektalk.squad.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.view.screens.SquadRoute
import kotlinx.serialization.Serializable

@Serializable
data object SquadHome

fun NavGraphBuilder.squadScreens(
    viewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    sosButton: @Composable (Modifier) -> Unit,
    emergencyContact: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit,
) {
    composable<SquadHome> {
        SquadRoute(viewModel, voiceViewModel, sosButton, emergencyContact, onMessage)
    }
}
