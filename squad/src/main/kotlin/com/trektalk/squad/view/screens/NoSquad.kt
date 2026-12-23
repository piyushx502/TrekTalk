package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Deck
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.KeyShape
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.JoinDialog
import com.trektalk.squad.view.components.NameField
import com.trektalk.squad.view.components.isTextLarge
import com.trektalk.squad.view.components.saysDigits

@Composable
internal fun NoSquad(
    state: SquadState, onName: (String) -> Unit, emergencyContact: @Composable (Modifier) -> Unit,
) = ReadingColumn(Arrangement.SpaceBetween) {
    Column(Modifier.padding(horizontal = Space.l), Arrangement.spacedBy(Space.xl)) {
        // Not too large, so that the name is in sight. The keys wait for it.
        Text(
            stringResource(R.string.squad_intro),
            style = MaterialTheme.typography.run { if (isTextLarge()) titleSmall else titleLarge },
        )
        NameField(state, onName)
    }
    emergencyContact(Modifier)
}

/** The two ways into a squad. */
@Composable
internal fun NoSquadKeys(state: SquadState, actions: SquadActions) {
    var joining by rememberSaveable { mutableStateOf(false) }
    val ready = state.name.isNotBlank() && !state.isBusy
    KeyColumn {
        MainButton(stringResource(R.string.create_squad), actions.onCreate, enabled = ready, shape = KeyShape.Go)
        SecondButton(stringResource(R.string.join_squad), onClick = { joining = true }, enabled = ready)
    }
    if (joining) {
        JoinDialog(
            onInviteText = actions.onInviteText,
            onCameraRefused = actions.onCameraRefused,
            onClose = { joining = false },
        )
    }
}

/** Two people compare the number, perhaps at arm's length, so it is the largest thing in the whole app. */
@Composable
internal fun Waiting(number: String) = ReadingColumn(Arrangement.Top) {
    Column(Modifier.padding(horizontal = Space.l), Arrangement.spacedBy(Space.xl)) {
        Text(
            stringResource(R.string.waiting), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Column(Modifier.semantics(mergeDescendants = true) { }) {
            val style = MaterialTheme.typography.displayLarge
            Text(
                number, Modifier.saysDigits(number), maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 168.sp),
                style = style.copy(lineHeight = 1.em, textDirection = TextDirection.Ltr),
            )
            Text(
                stringResource(R.string.your_number), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(stringResource(R.string.waiting_text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun WaitingKeys(isBusy: Boolean, onCancel: () -> Unit) = KeyColumn {
    SecondButton(stringResource(DesignR.string.cancel), onCancel, enabled = !isBusy)
}

/** The keys of a screen without voice. They scroll if the keyboard leaves too little room. */
@Composable
private fun KeyColumn(content: @Composable ColumnScope.() -> Unit) = Deck {
    Column(
        Modifier.scrollsVisibly(LocalDeckColors.current.quietContent).fillMaxWidth().padding(Space.l),
        Arrangement.spacedBy(Space.m), Alignment.CenterHorizontally, content,
    )
}

/** A page of text that scrolls and does not get wider than a line can be read. */
@Composable
private fun ReadingColumn(
    arrangement: Arrangement.Vertical, content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = MaxWidth.text).fillMaxWidth()
            .heightIn(min = maxHeight).padding(vertical = Space.m),
        arrangement, content = content,
    )
}
