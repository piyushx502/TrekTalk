package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.SecondButton
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.squad.R

/** Screen readers say the digits one by one, because two people compare them. */
internal fun Modifier.saysDigits(number: String) =
    semantics { contentDescription = number.toList().joinToString(" ") }

/** Somebody waits for an answer, so this has a ground of its own, unlike everything else that is only read. */
@Composable
internal fun RequestRow(
    request: JoinRequest,
    isBusy: Boolean,
    onAccept: (JoinRequest) -> Unit,
    onDecline: (JoinRequest) -> Unit,
) = AnswerArea(stringResource(R.string.wants_to_join, request.name)) {
    val haptics = LocalHapticFeedback.current
    val isTextLarge = isTextLarge()
    val help = @Composable { modifier: Modifier ->
        Text(stringResource(R.string.check_number_help), modifier, style = MaterialTheme.typography.bodySmall)
    }
    if (isTextLarge) {
        CheckNumber(request.checkNumber)
        help(Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
            CheckNumber(request.checkNumber)
            help(Modifier.weight(1f))
        }
    }
    // Pale, so that they do not compete with the talk key.
    val accept = @Composable { modifier: Modifier ->
        SecondButton(
            stringResource(R.string.accept),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onAccept(request)
            },
            modifier, DesignR.drawable.ic_check, enabled = !isBusy,
            description = stringResource(R.string.accept_person, request.name),
        )
    }
    val decline = @Composable { modifier: Modifier ->
        SecondButton(
            stringResource(R.string.decline),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                onDecline(request)
            },
            modifier, enabled = !isBusy, description = stringResource(R.string.decline_person, request.name),
        )
    }
    if (isTextLarge) {
        accept(Modifier)
        decline(Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            decline(Modifier.weight(2f))
            accept(Modifier.weight(3f))
        }
    }
}

/** This phone waits for another squad, while it is still in this one. */
@Composable
internal fun OwnRequest(number: String, isBusy: Boolean, onCancel: () -> Unit) =
    AnswerArea(stringResource(R.string.waiting_other_squad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CheckNumber(number, Modifier.weight(1f))
            SecondButton(stringResource(DesignR.string.cancel), onCancel, enabled = !isBusy, isWide = false)
        }
    }

@Composable
private fun AnswerArea(title: String, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(bottom = Space.m).background(MaterialTheme.colorScheme.secondaryContainer)
        .padding(horizontal = Space.l, vertical = Space.m),
    Arrangement.spacedBy(Space.s),
) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    content()
}

@Composable
private fun CheckNumber(number: String, modifier: Modifier = Modifier) =
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text(stringResource(R.string.number), style = MaterialTheme.typography.bodySmall)
        Text(
            number, Modifier.saysDigits(number), softWrap = false, maxLines = 1,
            style = MaterialTheme.typography.displayMedium.copy(textDirection = TextDirection.Ltr),
        )
    }
