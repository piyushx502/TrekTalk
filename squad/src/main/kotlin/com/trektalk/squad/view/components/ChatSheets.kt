package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.voice.Microphone
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.ONLINE_SECONDS
import com.trektalk.shared.domain.squad.Role as MemberRole
import com.trektalk.squad.R

/** What can lie over a chat. */
internal enum class ChatPart { Details, Invite, ReadBy, Reactions, DeleteForMe, DeleteForAll, Microphone }

/** Who has read an own message, and who has not. [members] tell when somebody was last seen. */
@Composable
internal fun ReadContent(readBy: ReadBy, members: List<Member>, now: () -> Long) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val all = readBy.read.size + readBy.notYet.size
        if (readBy.read.isNotEmpty()) {
            SheetCard {
                CountedTitle(
                    stringResource(R.string.chat_read_title),
                    stringResource(R.string.chat_count_of, readBy.read.size, all),
                )
                for (person in readBy.read) PersonLine(person, null) { Ticks(isRead = true) }
            }
        }
        if (readBy.notYet.isNotEmpty()) {
            SheetCard {
                CardTitle(stringResource(R.string.chat_not_yet_read))
                for (person in readBy.notYet) {
                    val member = members.find { it.senderId == person.key }
                    val seen = member?.let { it.lastSeen?.let { seen -> now() - seen } }
                    PersonLine(
                        person,
                        member?.let {
                            roleAndSeen(MemberRole.Member, seen, seen != null && seen <= ONLINE_SECONDS)
                        },
                    ) { Ticks(isRead = false) }
                }
            }
        }
    }

@Composable
private fun CountedTitle(title: String, count: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() }
        .padding(horizontal = 14.dp, vertical = 6.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Text(title, Modifier.weight(1f), page.content, style = MaterialTheme.typography.titleMedium)
    Text(count, color = page.quiet, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun PersonLine(
    person: ChatPerson, detail: String?, modifier: Modifier = Modifier, sign: @Composable () -> Unit,
) = Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.heightIn(min = TouchSize.button)
        .padding(horizontal = 14.dp, vertical = 6.dp),
    Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val name = person.shownName()
    PersonTile(person, name, size = 40.dp)
    Column(Modifier.weight(1f)) {
        Text(name, color = page.content, style = MaterialTheme.typography.titleSmall)
        if (detail != null) Text(detail, color = page.quiet, style = MaterialTheme.typography.bodySmall)
    }
    sign()
}

/** Who gave which reaction. A tap on the own one takes it away. */
@Composable
internal fun ReactionsContent(reactions: List<ReactionCount>, onRemove: () -> Unit) = SheetCard {
    for ((reaction, people) in reactions) {
        val label = stringResource(reaction.label)
        for (person in people) {
            val touch = if (person.isMe) {
                Modifier.clickable(null, indication = null, role = Role.Button, onClick = onRemove)
            } else {
                Modifier
            }
            val detail = if (person.isMe) stringResource(R.string.chat_remove_reaction) else null
            PersonLine(person, detail, touch) {
                Icon(
                    painterResource(reaction.icon), label, Modifier.size(26.dp),
                    tint = LocalPageColors.current.content,
                )
            }
        }
    }
}

/** Asks before a message goes away. One that is still waiting was not seen by anybody. */
@Composable
internal fun DeleteContent(message: ChatEntry.Message, isForAll: Boolean, onCancel: () -> Unit, onDelete: () -> Unit) =
    SureContent(
        listOf(
            stringResource(
                when {
                    !message.isOut -> R.string.chat_delete_waiting_text
                    isForAll -> R.string.chat_delete_all_text
                    else -> R.string.chat_delete_me_text
                },
            ),
        ),
        stringResource(R.string.chat_delete), onCancel, onDelete,
    )

@StringRes
internal fun deleteQuestion(message: ChatEntry.Message, isForAll: Boolean): Int = when {
    !message.isOut -> R.string.chat_delete_waiting_question
    isForAll -> R.string.chat_delete_all_question
    else -> R.string.chat_delete_me_question
}

/** Why the microphone is needed. Android asks after that, or its settings open if it no longer does. */
@Composable
internal fun MicrophoneContent(isRefused: Boolean, onAllow: () -> Unit, onCancel: () -> Unit) {
    SheetText(
        stringResource(if (isRefused) R.string.chat_microphone_refused else R.string.chat_microphone_text),
        Modifier.padding(top = Space.s),
    )
    Answers(
        Answer(stringResource(DesignR.string.cancel), onClick = onCancel),
        Answer(
            stringResource(if (isRefused) DesignR.string.open_settings else DesignR.string.allow), onClick = onAllow,
        ),
        Modifier.padding(top = Space.l),
    )
}

/** Somebody wants to join. The answer is given in the details. */
@Composable
internal fun RequestStrip(requests: List<JoinRequest>, onOpen: () -> Unit) {
    val first = requests.firstOrNull() ?: return
    val words = if (requests.size == 1) {
        stringResource(R.string.chat_request, first.name)
    } else {
        pluralStringResource(R.plurals.chat_requests, requests.size, requests.size)
    }
    LeadStrip(words, onOpen)
}

/** One line below the title that leads to something that waits for an answer. */
@Composable
internal fun LeadStrip(words: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    Row(
        modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs)
            .clickable(null, indication = null, role = Role.Button, onClick = onOpen)
            .background(page.tile, RoundedCornerShape(20.dp)).heightIn(min = TouchSize.least)
            .padding(horizontal = 18.dp, vertical = Space.s),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Text(words, Modifier.weight(1f), page.content, style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(20.dp), tint = page.content)
    }
}
