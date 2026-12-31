package com.trektalk.squad.view.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.trektalk.design.components.OverMap
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.growth
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.presentation.chat.messageIdOf
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.view.components.chat.ChatCard
import com.trektalk.squad.view.components.chat.ChatPart
import com.trektalk.squad.view.components.talk.TalkKey
import com.trektalk.squad.view.screens.ChatRoute
import com.trektalk.squad.view.screens.SquadRoute
import kotlinx.serialization.Serializable

@Serializable
data object SquadHome

/**
 * The chat of one squad. [at] is a message that the search found, or null for the newest. With [isAboutPeople] the
 * squad's details are open, because somebody wants to join. With [savePhotos] the chat asks at once whether to save the
 * photos that are deleted soon, because a notification said so.
 */
@Serializable
data class SquadChat(
    val roomId: String, val at: String? = null, val isAboutPeople: Boolean = false, val savePhotos: Boolean = false,
)

/**
 * The list and the chats that grow out of it. [talk] is the key to talk live. [isTabOpen] tells whether the next screen
 * still belongs to Squad. [onSwitch] goes from one chat to another, and [onLeft] leads back to the list from a chat
 * whose squad is gone. [onSos] shows an SOS that goes on. [onJoinTrek] asks whether to go on the trek of a squad.
 * [glidesFrom] tells where the list comes from if another tab was open: 1 is where reading ends, -1 where it begins,
 * and 0 is nowhere.
 */
fun NavGraphBuilder.squadScreens(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, card: ChatCard, talk: () -> TalkKey,
    sosButton: @Composable (Modifier) -> Unit, onMessage: (String) -> Unit, onOpen: (SquadChat) -> Unit,
    onSwitch: (roomId: String) -> Unit, onLeft: () -> Unit, isTabOpen: () -> Boolean,
    onSos: (ChatEntry.Sos) -> Unit, onJoinTrek: (roomId: String) -> Unit, glidesFrom: () -> Int,
) {
    composable<SquadHome> { entry ->
        OverMap(SquadHome::class) { isGoing ->
            SquadRoute(
                viewModel, voiceViewModel,
                // The one on the map is in its place already, and this one must not glide.
                sosButton = { sosButton(it.graphicsLayer { alpha = if (isGoing) 0f else 1f }) },
                onMessage, card,
                onOpen = {
                    // A second tap comes while the first one already opens a chat. An SOS must not lose its button.
                    if (entry.isInFront && !SosTouch.isHeld) onOpen(it)
                },
                glidesFrom,
            )
        }
    }
    composable<SquadChat> { entry ->
        val chat = entry.toRoute<SquadChat>()
        val part = growth(card.place, chat, isTabOpen)
        val isLeaving = transition.targetState != EnterExitState.Visible && isTabOpen()
        val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        ChatRoute(
            chat.roomId, messageIdOf(chat.at), card.growth(chat, part, isLeaving),
            viewModel, voiceViewModel, talk, sosButton, onMessage,
            onBack = { if (entry.isInFront) dispatcher?.onBackPressed() },
            onOpen = onSwitch,
            onGone = onLeft,
            // Nothing may cover a button that is held.
            onSos = { if (!SosTouch.isHeld) onSos(it) },
            onJoinTrek = { if (!SosTouch.isHeld) onJoinTrek(chat.roomId) },
            first = when {
                chat.savePhotos -> ChatPart.SavePhotos
                chat.isAboutPeople -> ChatPart.Details
                else -> null
            },
        )
    }
}

/** The page is there whole. While it comes or goes, it is not. */
private val NavBackStackEntry.isInFront: Boolean
    get() = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
