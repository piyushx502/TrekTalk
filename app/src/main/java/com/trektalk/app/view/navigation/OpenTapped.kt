package com.trektalk.app.view.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import com.trektalk.app.push.Tap
import com.trektalk.design.components.SosTouch
import com.trektalk.shared.data.push.PushSignals
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.squad.view.navigation.SquadChat
import com.trektalk.squad.view.navigation.SquadHome
import com.trektalk.trek.view.navigation.TrekCheck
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
) {
    val signals: PushSignals = koinInject()
    LaunchedEffect(tap) {
        // Nothing may take the page away from under a finger on the SOS button.
        if (tap == null || SosTouch.isHeld) return@LaunchedEffect onDone()
        when (tap) {
            is Tap.Alert -> withTimeoutOrNull(READ_MILLIS) {
                sos.open(sos.state.mapNotNull { state -> state.alerts.find { it.key == tap.key } }.first())
            }

            Tap.OwnSos -> sos.openOwn()

            is Tap.Chat -> navController.openChat(squads, SquadChat(tap.roomId))

            is Tap.Details -> navController.openChat(squads, SquadChat(tap.roomId, isAboutPeople = true))

            Tap.Squads -> navController.open(BottomNavOptions.Squad)

            Tap.TestAlarm -> {
                signals.endTest()
                navController.open(BottomNavOptions.Trek)
                navController.navigate(TrekCheck) { launchSingleTop = true }
            }

            Tap.App -> Unit
        }
        onDone()
    }
}

/** The squad may be gone by the time somebody taps. */
private suspend fun NavHostController.openChat(squads: SquadViewModel, chat: SquadChat) {
    withTimeoutOrNull(READ_MILLIS) { squads.state.first { it.isKnown && it.squad(chat.roomId) != null } }
    open(BottomNavOptions.Squad)
    popBackStack(SquadHome, inclusive = false)
    if (squads.state.value.squad(chat.roomId) != null) navigate(chat) { launchSingleTop = true }
}
