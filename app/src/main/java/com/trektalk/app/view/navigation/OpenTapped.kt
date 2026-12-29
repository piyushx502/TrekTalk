package com.trektalk.app.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import com.trektalk.app.push.Tap
import com.trektalk.design.components.SosTouch
import com.trektalk.shared.data.push.Notice
import com.trektalk.shared.data.push.NoticeBoard
import com.trektalk.shared.data.push.PushSignals
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekCheck
import com.trektalk.trek.view.navigation.TrekHome
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject

/** A closed app first has to read what is saved. */
private const val READ_MILLIS = 5_000L

/** Opens the page that belongs to a tapped notification. An SOS that nobody has seen covers every page anyway. */
@Composable
internal fun OpenTapped(
    tap: Tap?, onDone: () -> Unit, navController: NavHostController, squads: SquadViewModel, sos: SosViewModel,
    onJoinTrek: (roomId: String) -> Unit,
) {
    val signals: PushSignals = koinInject()
    val board: NoticeBoard = koinInject()
    LaunchedEffect(tap) {
        // Nothing may take the page away from under a finger on the SOS button.
        if (tap == null || SosTouch.isHeld) return@LaunchedEffect onDone()
        when (tap) {
            is Tap.Alert -> withTimeoutOrNull(READ_MILLIS) {
                sos.open(sos.state.mapNotNull { state -> state.alerts.find { it.key == tap.key } }.first())
            }

            Tap.OwnSos -> sos.openOwn()

            is Tap.Chat, is Tap.Details -> tap.chat()?.let { navController.openChat(squads, it) }

            is Tap.Photos -> {
                // The button in a notification does not close it by itself.
                board.remove(Notice.PHOTOS + tap.roomId)
                tap.chat()?.let { navController.openChat(squads, it) }
            }

            Tap.Squads -> navController.open(BottomNavOptions.Squad)

            Tap.TestAlarm -> {
                signals.endTest()
                navController.open(BottomNavOptions.Trek)
                navController.navigate(TrekCheck) { launchSingleTop = true }
            }

            is Tap.JoinTrek -> {
                // The button in a notification does not close it by itself.
                board.remove(Notice.TREK + tap.roomId)
                onJoinTrek(tap.roomId)
            }

            Tap.TrekTab -> navController.openTrekHome()

            Tap.App -> Unit
        }
        onDone()
    }
}

/** The tab comes back as it was left, and the SOS button must be there. */
internal fun NavHostController.openTrekHome() {
    open(BottomNavOptions.Trek)
    popBackStack(TrekHome, inclusive = false)
}

/** The chat that belongs to a notification, and what is open in it at once. */
internal fun Tap.chat(): SquadChat? = when (this) {
    is Tap.Chat -> SquadChat(roomId)
    is Tap.Details -> SquadChat(roomId, isAboutPeople = true)
    is Tap.Photos -> SquadChat(roomId, savePhotos = true)
    else -> null
}

/** The squad may be gone by the time somebody taps. */
private suspend fun NavHostController.openChat(squads: SquadViewModel, chat: SquadChat) =
    openChat(squads.state, chat)

internal suspend fun NavHostController.openChat(squads: StateFlow<SquadState>, chat: SquadChat) {
    withTimeoutOrNull(READ_MILLIS) { squads.first { it.isKnown && it.squad(chat.roomId) != null } }
    // Meanwhile a finger may have come down on the SOS button.
    SosTouch.awaitEnd()
    open(BottomNavOptions.Squad)
    popBackStack(SquadHome, inclusive = false)
    if (squads.value.squad(chat.roomId) != null) navigate(chat) { launchSingleTop = true }
}
