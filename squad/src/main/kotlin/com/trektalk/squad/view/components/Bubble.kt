package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.Quote
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.squad.R

/** The page stays free on the other side, so that it is seen at a glance who writes. */
private const val WIDEST_PART = 0.81f
private val Widest = 480.dp
private val VoiceWidth = 282.dp

/** A letter tile, and its distance from the bubble. */
private val Beside = 44.dp

/** So far the reactions hang out below the bubble, with the room around them that can be touched. */
private val BelowBubble = 30.dp

/** What can be done with a message in the chat. */
internal class MessageWays(
    /** The bubble is where the menu begins. */
    val onHold: (ChatEntry.Message, LayoutCoordinates) -> Unit = { _, _ -> },
    val onQuote: (MessageId) -> Unit = {},
    /** Answers a message that is pulled aside. Null where nothing can be answered. */
    val onReply: ((MessageId) -> Unit)? = null,
    val onReactions: (MessageId) -> Unit = {},
    val onPlay: (MessageId) -> Unit = {},
    /** Opens a photo in full. */
    val onPhoto: (MessageId) -> Unit = {},
    val onLoad: (MessageId) -> Unit = {},
    /** Opens a place on the map. */
    val onPlace: (MessageId) -> Unit = {},
    /** Where the photo or the map of a message is, by the key of its ID. A page grows out of there. */
    val places: MutableMap<String, LayoutCoordinates> = mutableMapOf(),
    /** Null in a chat that nothing can be sent to. */
    val onTryAgain: ((MessageId) -> Unit)? = {},
    /** Null there too. The whole chat goes at once. */
    val onDelete: ((MessageId) -> Unit)? = {},
)

/**
 * One message with its sender beside it. [isFirst] is the first of several from one person. [found] is how strongly it
 * is marked, because a quote or the search led to it. [isHidden] while a copy of it lies over the page.
 */
@Composable
internal fun MessageRow(
    message: ChatEntry.Message, isFirst: Boolean, playing: () -> Playing?, ways: MessageWays,
    modifier: Modifier = Modifier, isHidden: Boolean = false, found: () -> Float = { 0f },
) {
    val isMine = message.person.isMe
    val mark = LocalPageColors.current.bar
    // As where a held message offers Reply.
    val reply = ways.onReply?.takeIf { message.isOut && message.body != ChatBody.Deleted }
    SwipeToReply(reply?.let { { it(message.id) } }, modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().drawBehind {
                val part = found()
                if (part > 0f) drawRoundRect(mark, cornerRadius = CornerRadius(22.dp.toPx()), alpha = part * 0.6f)
            }.graphicsLayer { alpha = if (isHidden) 0f else 1f },
            if (isMine) Arrangement.End else Arrangement.Start,
        ) {
            if (!isMine) {
                Box(Modifier.width(Beside)) { if (isFirst) PersonTile(message.person, message.person.shownName()) }
            }
            Box(
                Modifier.weight(1f, fill = false).widthIn(max = Widest)
                    .fillMaxWidth(if (isMine) WIDEST_PART else 0.92f),
                if (isMine) Alignment.TopEnd else Alignment.TopStart,
            ) {
                Box {
                    val place = remember { Ref<LayoutCoordinates>() }
                    // A deleted message gathers to its short line.
                    Column(Modifier.animateContentSize(Flow.glideFor(Flow.OPEN))) {
                        Bubble(message, isFirst, playing, Modifier.onPlaced { place.value = it }, ways) {
                            place.value?.takeIf { it.isAttached }?.let { ways.onHold(message, it) }
                        }
                        if (message.reactions.isNotEmpty()) Spacer(Modifier.height(BelowBubble))
                    }
                    GrowingReactions(message.reactions, Modifier.align(Alignment.BottomEnd)) {
                        ways.onReactions(message.id)
                    }
                }
            }
        }
    }
}

/** Mint and on the right for own messages, white and on the left for others. [onHold] is null for a copy of it. */
@Composable
internal fun Bubble(
    message: ChatEntry.Message, showsName: Boolean, playing: () -> Playing?, modifier: Modifier = Modifier,
    ways: MessageWays = MessageWays(), onHold: (() -> Unit)? = null,
) {
    val page = LocalPageColors.current
    val isMine = message.person.isMe
    val body = message.body
    val spoken = message.spoken()
    val options = stringResource(R.string.chat_options)
    val haptics = LocalHapticFeedback.current
    val hold by rememberUpdatedState {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onHold?.invoke()
    }
    val shape = if (isMine) {
        RoundedCornerShape(22.dp, 22.dp, 8.dp, 22.dp)
    } else {
        RoundedCornerShape(8.dp, 22.dp, 22.dp, 22.dp)
    }
    val hasPicture = body is ChatBody.Photo || body is ChatBody.Place
    Column(
        // As wide as its longest line, and all of it can be held.
        modifier.width(IntrinsicSize.Max)
            .then(
                when {
                    hasPicture -> Modifier.width(PictureBubbleWidth)
                    body is ChatBody.Voice -> Modifier.width(VoiceWidth)
                    else -> Modifier
                },
            )
            .background(if (isMine) page.tile else page.card, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                if (onHold != null) {
                    onLongClick(options) {
                        hold()
                        true
                    }
                }
            }
            .then(
                if (onHold == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { hold() }) }
                },
            )
            .then(
                if (hasPicture) {
                    Modifier.padding(AroundPicture)
                } else {
                    Modifier.padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 7.dp)
                },
            ),
    ) {
        // Words begin where they do in the other bubbles, and only the picture goes nearer to the edge.
        val beside = if (hasPicture) Modifier.padding(horizontal = 6.dp) else Modifier
        if (!isMine && showsName) {
            Text(
                message.person.shownName(), beside.padding(bottom = if (hasPicture) Space.xs else 0.dp), page.content,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        message.quote?.let { QuoteBox(it, ways.onQuote, { hold() }) }
        val held: (() -> Unit)? = if (onHold == null) null else ({ hold() })
        when (body) {
            is ChatBody.Text -> Text(body.text, color = page.content, style = MaterialTheme.typography.bodyLarge)

            is ChatBody.Voice -> VoiceBody(message, body, playing, ways)

            is ChatBody.Photo -> {
                PhotoBody(message.id, body, ways, held)
                if (body.text.isNotEmpty()) {
                    Text(
                        body.text, beside.padding(top = 6.dp), page.content,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            is ChatBody.Place -> {
                PlaceBody(message.id, ways, held)
                Text(
                    body.shortText(), beside.padding(top = 6.dp), page.content,
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            ChatBody.Deleted -> DeletedBody()
        }
        Foot(message, beside)
        val isFailed = message.state == SendState.Failed
        val tryAgain = ways.onTryAgain?.takeIf { isFailed || message.state == SendState.WaitingForAllowance }
        val delete = ways.onDelete?.takeIf { isFailed }
        if (tryAgain != null || delete != null) {
            FlowRow(beside, horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                if (tryAgain != null) TextKey(stringResource(R.string.chat_try_again)) { tryAgain(message.id) }
                if (delete != null) TextKey(stringResource(R.string.chat_delete)) { delete(message.id) }
            }
        }
    }
}

@Composable
private fun DeletedBody() = Row(
    Modifier.padding(vertical = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    val quiet = LocalPageColors.current.quiet
    Icon(painterResource(R.drawable.ic_squad_bin), null, Modifier.size(18.dp), tint = quiet)
    Text(stringResource(R.string.chat_deleted), color = quiet, style = MaterialTheme.typography.bodyMedium)
}

/** The time, and how far an own message got. */
@Composable
private fun ColumnScope.Foot(message: ChatEntry.Message, modifier: Modifier) {
    val page = LocalPageColors.current
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp, lineHeight = 18.sp)
    val voice = message.body as? ChatBody.Voice
    val state = message.state
    FlowRow(
        modifier.align(Alignment.End), Arrangement.spacedBy(Space.s, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (voice?.isNew == true) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(Space.s).background(page.content, CircleShape))
                Text(
                    stringResource(R.string.chat_is_new), color = page.content,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        when (state) {
            SendState.Waiting, SendState.WaitingForAllowance, SendState.Failed -> ProblemLine(state.text())
            else -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
            val time = clockText(message.time)
            Text(
                if (voice?.isLiveTalk == true) stringResource(R.string.chat_live_at, time) else time,
                color = page.quiet, style = style,
            )
            when (state) {
                SendState.Sent, SendState.Read -> FlowSwap(state == SendState.Read) { Ticks(isRead = it) }
                else -> Unit
            }
        }
    }
}

/** One for stored on the server, two for read by somebody. */
@Composable
internal fun Ticks(isRead: Boolean, modifier: Modifier = Modifier) = Icon(
    painterResource(if (isRead) R.drawable.ic_chat_ticks else R.drawable.ic_chat_tick), null, modifier.size(18.dp),
    tint = LocalPageColors.current.run { if (isRead) content else quiet },
)

/** What the message answers. A tap leads there, if this phone has it. */
@Composable
private fun QuoteBox(quote: Quote, onOpen: (MessageId) -> Unit, onHold: () -> Unit) {
    val page = LocalPageColors.current
    val person = quote.person
    val body = quote.body
    val name = person?.shownName()
    val spoken = if (name == null || body == null) {
        stringResource(R.string.chat_answers_unknown)
    } else {
        stringResource(R.string.chat_answers, name, body.spokenText())
    }
    val touch = if (body == null) {
        Modifier.semantics { contentDescription = spoken }
    } else {
        Modifier.semantics { contentDescription = spoken }.combinedClickable(
            null, indication = null, onClickLabel = stringResource(R.string.chat_go_to_quote), role = Role.Button,
            onLongClick = onHold, onClick = { onOpen(quote.id) },
        )
    }
    Column(
        Modifier.padding(top = 2.dp, bottom = 5.dp).fillMaxWidth().then(touch).heightIn(min = TouchSize.least)
            .background(page.ground, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.Center,
    ) {
        if (name != null && body != null) {
            Text(name, color = page.content, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            body.shortText(), color = if (body is ChatBody.Text) page.content else page.quiet, maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun VoiceBody(
    message: ChatEntry.Message, voice: ChatBody.Voice, playing: () -> Playing?, ways: MessageWays,
) {
    val page = LocalPageColors.current
    if (voice.isMissing) {
        // Sound comes together with its message, so there is nothing that could be loaded again.
        ProblemLine(stringResource(R.string.chat_sound_missing), Modifier.padding(top = Space.xs))
        return
    }
    val newest by rememberUpdatedState(playing)
    val isPlaying by remember(message.id) { derivedStateOf { newest()?.id == message.id } }
    val what = voice.spokenText()
    Row(
        Modifier.padding(top = 3.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        ChatKey(
            if (isPlaying) R.drawable.ic_chat_stop else R.drawable.ic_chat_play,
            stringResource(if (isPlaying) R.string.chat_stop else R.string.chat_play, what),
            { ways.onPlay(message.id) }, size = TouchSize.least,
        )
        Wave(
            voice.bars, { newest()?.takeIf { it.id == message.id }?.progress ?: 0f },
            Modifier.weight(1f).height(30.dp),
        )
        Text(lengthText(voice.seconds), color = page.content, style = MaterialTheme.typography.labelMedium)
    }
}

/** The sign grows out of the lower edge of the bubble. While it goes, it keeps what it showed. */
@Composable
private fun GrowingReactions(reactions: List<ReactionCount>, modifier: Modifier, onOpen: () -> Unit) {
    var last by remember { mutableStateOf(reactions) }
    val isThere = reactions.isNotEmpty()
    if (isThere) last = reactions
    AnimatedVisibility(
        isThere, modifier,
        scaleIn(Flow.glideFor(Flow.OPEN), transformOrigin = TransformOrigin(0.5f, 0f)) + fadeIn(Flow.open()),
        fadeOut(Flow.gather()),
    ) { Staying(!isThere) { Reactions(last) { if (isThere) onOpen() } } }
}

/** All reactions share one sign below the bubble. A tap tells who gave them. */
@Composable
private fun Reactions(reactions: List<ReactionCount>, onOpen: () -> Unit) {
    val page = LocalPageColors.current
    val spoken = reactions.map {
        stringResource(R.string.chat_reaction_from, stringResource(it.reaction.label), names(it.people))
    }.joinToString()
    Box(
        Modifier.padding(end = Space.m).heightIn(min = TouchSize.least)
            .semantics(mergeDescendants = true) { contentDescription = spoken }.clickable(
                null, indication = null, onClickLabel = stringResource(R.string.chat_who_reacted), role = Role.Button,
                onClick = onOpen,
            ),
        Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(min = TouchSize.least).background(page.card, CircleShape)
                .border(2.dp, page.ground, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
            Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            for ((reaction, people) in reactions) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(reaction.icon), null, Modifier.size(18.dp), tint = page.content)
                    Text("${people.size}", color = page.content, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** Words that can be tapped, inside something that has a ground already. */
@Composable
internal fun TextKey(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
    text,
    modifier.clickable(null, indication = null, role = Role.Button, onClick = onClick)
        .heightIn(min = TouchSize.least).widthIn(min = TouchSize.least).wrapContentHeight(),
    LocalPageColors.current.content, style = MaterialTheme.typography.titleSmall,
)
