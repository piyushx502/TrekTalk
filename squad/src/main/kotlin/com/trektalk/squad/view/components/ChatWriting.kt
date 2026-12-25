package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.squad.R

/** The counter comes when so many letters are left. */
private const val COUNTED = 100
internal const val MOST_LINES = 5

/** What is too long is cut off, but never in the middle of an emoji. */
internal fun fitting(typed: TextFieldValue): TextFieldValue {
    val text = typed.text
    if (text.length <= MAX_CHAT_TEXT) return typed
    val end = if (text[MAX_CHAT_TEXT - 1].isHighSurrogate()) MAX_CHAT_TEXT - 1 else MAX_CHAT_TEXT
    return typed.copy(
        text.substring(0, end),
        TextRange(typed.selection.start.coerceAtMost(end), typed.selection.end.coerceAtMost(end)), null,
    )
}

/** With [onAdd], the button for photos and the own place stands in the field, at its start. */
@Composable
internal fun MessageField(
    text: TextFieldValue, onText: (TextFieldValue) -> Unit, modifier: Modifier = Modifier,
    label: String = stringResource(R.string.chat_message), onAdd: (() -> Unit)? = null, maxLines: Int = MOST_LINES,
) = Box(modifier) {
    WordsField(text, onText, label, isAfterKey = onAdd != null, maxLines)
    // Beside the field and not within it, or a screen reader would take both for one.
    if (onAdd != null) AddKey(onAdd, Modifier.align(Alignment.BottomStart).padding(Space.xs))
}

@Composable
private fun AddKey(onAdd: () -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.chat_add)
    Box(
        modifier.size(TouchSize.least).semantics { contentDescription = description }
            .clickable(null, indication = null, role = Role.Button, onClick = onAdd),
        Alignment.Center,
    ) {
        Icon(
            painterResource(DesignR.drawable.ic_add), null, Modifier.size(26.dp),
            tint = LocalPageColors.current.content,
        )
    }
}

@Composable
private fun WordsField(
    text: TextFieldValue, onText: (TextFieldValue) -> Unit, label: String, isAfterKey: Boolean, maxLines: Int,
) {
    val page = LocalPageColors.current
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        text, { onText(fitting(it)) }, Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = style.copy(color = page.content), maxLines = maxLines,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), cursorBrush = SolidColor(page.content),
    ) { field ->
        Column(
            Modifier.fillMaxWidth().heightIn(min = TouchSize.button)
                .background(page.card, RoundedCornerShape(TouchSize.button / 2))
                .padding(
                    start = if (isAfterKey) TouchSize.least + Space.xs else 20.dp, end = 20.dp, top = Space.s,
                    bottom = Space.s,
                ),
            Arrangement.Center,
        ) {
            Box(Modifier.weight(1f, fill = false)) {
                if (text.text.isEmpty()) {
                    Text(
                        label, Modifier.clearAndSetSemantics { }, page.quiet, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = style,
                    )
                }
                field()
            }
            val left = MAX_CHAT_TEXT - text.text.length
            if (left <= COUNTED) {
                Text(
                    stringResource(R.string.chat_letters_left, left), Modifier.align(Alignment.End), page.quiet,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Above the field: what the message will answer. */
@Composable
internal fun ReplyStrip(message: ChatEntry.Message, onStop: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(22.dp))
        .padding(start = 14.dp, end = Space.s, top = Space.s, bottom = Space.s),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Icon(painterResource(R.drawable.ic_chat_reply), null, Modifier.size(24.dp), tint = page.content)
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
        Text(
            if (message.person.isMe) {
                stringResource(R.string.chat_reply_to_you)
            } else {
                stringResource(R.string.chat_reply_to, message.person.shownName())
            },
            color = page.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            message.body.shortText(), color = page.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    CardSign(DesignR.drawable.ic_close, stringResource(R.string.chat_stop_reply), onStop)
}
