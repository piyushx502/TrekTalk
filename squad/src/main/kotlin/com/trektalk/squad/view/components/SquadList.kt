package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.card
import com.trektalk.design.components.plain
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.screens.SquadActions

private val CardPadding = PaddingValues(Space.m)

/** Something without a height would not count as being in sight. */
private val TopEdge = 1.dp

/** The request that waits, the squad of the trek, and the others. [now] is read as late as possible. */
@Composable
internal fun SquadList(
    state: SquadState, isOffline: Boolean, list: LazyListState, now: () -> Long, actions: SquadActions,
    emergencyContact: @Composable (Modifier) -> Unit, onOpen: (String) -> Unit,
) {
    val openLabel = stringResource(R.string.squad_open_details)
    LazyColumn(Modifier.fillMaxSize(), list, horizontalAlignment = Alignment.CenterHorizontally) {
        // The list keeps the first thing in sight in its place. New things come below this one, so they are seen.
        item("top", contentType = "top") { Spacer(Modifier.height(TopEdge)) }
        val waitingNumber = state.waitingNumber
        if (waitingNumber != null) {
            card(list, "waiting", padding = PaddingValues(14.dp)) {
                WaitingFace(waitingNumber, state.isBusy, actions.onCancelRequest)
            }
            if (state.squads.isEmpty()) plain("waiting hint") { Quiet(stringResource(R.string.squad_waiting_hint)) }
        }
        val trekSquad = state.trekSquad
        val others = state.squads.filter { it.roomId != trekSquad?.roomId }
        if (trekSquad != null) {
            plain("trek") { ListHeading(stringResource(R.string.squad_trekking_now), peopleText(trekSquad.people)) }
            squad(trekSquad, isOnTrek = true, isOffline, list, openLabel, now, onOpen)
            if (others.isNotEmpty()) {
                plain("others") {
                    val count = pluralStringResource(R.plurals.squad_list_count, others.size, others.size)
                    ListHeading(stringResource(R.string.squad_others), count)
                }
            }
        }
        for (other in others) squad(other, isOnTrek = false, isOffline, list, openLabel, now, onOpen)
        if (state.squads.isNotEmpty()) {
            plain("position") {
                val text = positionText(state)
                if (text != null) Quiet(text)
            }
        }
        card(list, "contact", padding = PaddingValues(0.dp)) { emergencyContact(Modifier) }
    }
}

private fun LazyListScope.squad(
    squad: SquadSummary, isOnTrek: Boolean, isOffline: Boolean, list: LazyListState, openLabel: String,
    now: () -> Long, onOpen: (String) -> Unit,
) = card(
    list, "squad ${squad.roomId}", padding = CardPadding, onClick = { onOpen(squad.roomId) }, clickLabel = openLabel,
) {
    SquadFace(squad, isOnTrek, isOffline, now)
}

@Composable
private fun Quiet(text: String) = Text(
    text, Modifier.padding(vertical = Space.xs), LocalPageColors.current.quiet,
    style = MaterialTheme.typography.bodySmall,
)

/** Who sees where this phone is. Null if nobody was chosen yet, because then the Trek tab asks. */
@Composable
private fun positionText(state: SquadState): String? {
    val trekSquad = state.trekSquad
    return when {
        !state.isRecording -> stringResource(R.string.squad_position_off)
        trekSquad != null -> stringResource(R.string.squad_position_shared, trekSquad.name())
        state.company == TrekCompany.OnlyMe -> stringResource(R.string.squad_position_only_me)
        else -> null
    }
}
