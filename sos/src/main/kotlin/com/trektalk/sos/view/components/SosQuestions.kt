package com.trektalk.sos.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.sos.R
import kotlinx.coroutines.delay

/** A second tap on "I am safe" of the page is over by then, whatever the phone's animation speed is. */
internal const val SAFE_AFTER_MILLIS = 700L

/** Asks before the own SOS ends. The sheet sinks first, so if anything comes between, the SOS goes on. */
@Composable
internal fun SafeSheet(
    squadCount: Int, tellsContact: Boolean, onEnd: () -> Unit, onClose: () -> Unit, severalContacts: Boolean = false,
) = PageSheet(stringResource(R.string.safe_question), onClose) { close ->
    val haptics = LocalHapticFeedback.current
    var isReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SAFE_AFTER_MILLIS)
        isReady = true
    }
    SafeContent(
        squadCount,
        onSafe = {
            if (isReady) {
                close {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onEnd()
                }
            }
        },
        onKeep = { close { } },
        tellsContact, severalContacts,
    )
}

/** What stands below the question. The app texts the contact again only if it has texted before. */
@Composable
internal fun SafeContent(
    squadCount: Int, onSafe: () -> Unit, onKeep: () -> Unit, tellsContact: Boolean = false,
    severalContacts: Boolean = false,
) = SosAnswers(
    text = listOfNotNull(
        stringResource(
            when (squadCount) {
                0 -> when {
                    !tellsContact -> R.string.safe_text_nobody
                    severalContacts -> R.string.safe_text_contacts
                    else -> R.string.safe_text_contact
                }
                1 -> R.string.safe_text
                else -> R.string.safe_text_squads
            },
        ),
        stringResource(if (severalContacts) R.string.safe_text_also_several else R.string.safe_text_also)
            .takeIf { tellsContact && squadCount > 0 },
    ).joinToString(" "),
    confirm = stringResource(R.string.i_am_safe),
    dismiss = stringResource(R.string.keep_sos),
    onConfirm = onSafe,
    onDismiss = onKeep,
)

/**
 * Asks before an SOS is sent, for people who cannot hold the button. The SOS never waits for the sheet to sink:
 * [onConfirm] is called at once and takes the sheet away.
 */
@Composable
internal fun SendSheet(hold: SosHold, onConfirm: () -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.sos_question), onClose) { close ->
        // While the sheet sinks, a second tap on Cancel could hit the key that was above it.
        var isCancelled by remember { mutableStateOf(false) }
        SendContent(
            hold,
            onSend = { if (!isCancelled) onConfirm() },
            onCancel = {
                isCancelled = true
                close { }
            },
        )
    }

@Composable
internal fun SendContent(hold: SosHold, onSend: () -> Unit, onCancel: () -> Unit) = SosAnswers(
    stringResource(hold.question), stringResource(R.string.send_sos), stringResource(DesignR.string.cancel), onSend,
    onCancel,
)

/**
 * The answer that changes nothing stands last. "I am safe" of the page is in that corner too, so a finger that is
 * still there is over the harmless one.
 */
@Composable
private fun SosAnswers(
    text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
    Text(
        text, Modifier.padding(start = Space.xs, end = Space.xs, top = Space.s, bottom = Space.s),
        LocalPageColors.current.quiet, style = MaterialTheme.typography.bodyLarge,
    )
    KeyPair(
        { PageKey(confirm, onConfirm, it, isMain = true) },
        { PageKey(dismiss, onDismiss, it) },
    )
}
