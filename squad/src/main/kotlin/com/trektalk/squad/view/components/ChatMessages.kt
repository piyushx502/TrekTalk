package com.trektalk.squad.view.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.flowItem
import com.trektalk.design.components.growsFrom
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.squad.R
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Between two messages. */
private val Gap = 8.dp

/** Someone who is this close to the end reads along, so new messages push the others up. */
private val AtEnd = 48.dp

/** Only one of so many newest lines can have just arrived. */
private const val NEWEST = 3
private val SeedSize = DpSize(40.dp, 8.dp)

/** A message that has just arrived grows out of its lower corner. */
@Composable
private fun Modifier.opens(line: ChatLine.Message, isNew: Boolean, known: MutableSet<Any>): Modifier {
    val isArriving = remember(line.key) { known.add(line.key) && isNew }
    val part = rememberArrival(isArriving)
    val corner = if (line.message.person.isMe) Alignment.BottomEnd else Alignment.BottomStart
    return growsFrom(corner, SeedSize, 22.dp, part)
}

/** The arrow grows out of a drop of this size. */
private const val DROP = 0.2f

/** Where a message stands after a quote or the search led to it: so much of the page is below it. */
private const val FOUND_AT = 0.55f

/** The line with the number of new messages stands so far below the upper edge. */
private val NewLineRoom = 56.dp

/** Farther away than this, the page is there at once. Hundreds of messages rushing past would tell nothing. */
private const val NEAR = 25

/**
 * Leads to places in the messages. The newest one is the first in the list and stands at the bottom, so nothing moves
 * when the keyboard comes or when a message arrives while older ones are read.
 */
internal class ChatPlace(val list: LazyListState) {
    var foundId: MessageId? by mutableStateOf(null)
        private set
    val found = Animatable(0f)

    /** Goes to a message and marks it for a moment. False if it is not here. */
    suspend fun goTo(id: MessageId, lines: List<ChatLine>, glides: Boolean = true): Boolean {
        val at = lines.placeOf(id) ?: return false
        found.snapTo(0f)
        foundId = id
        go(at, list.layoutInfo.viewportSize.height * FOUND_AT, glides)
        found.animateTo(1f, Flow.glideFor(Flow.LONGEST))
        found.animateTo(0f, Flow.glideFor(Flow.LONGEST * 2))
        foundId = null
        return true
    }

    suspend fun goToEnd() = go(0, 0f, glides = true)

    /** The item gets [room] pixels below it. */
    suspend fun go(at: Int, room: Float, glides: Boolean) {
        val shown = list.layoutInfo.visibleItemsInfo.find { it.index == at }
        when {
            !glides -> list.scrollToItem(at, -room.toInt())

            shown != null -> list.animateScrollBy(
                shown.offset - room, Flow.glideFor(GLIDE_MILLIS),
            )

            else -> {
                val from = list.firstVisibleItemIndex
                if (from - at > NEAR) list.scrollToItem(at + NEAR)
                if (at - from > NEAR) list.scrollToItem(at - NEAR)
                list.animateScrollToItem(at, -room.toInt())
            }
        }
    }
}

/** Counted from the newest, as the list does. */
internal fun List<ChatLine>.placeOf(id: MessageId): Int? =
    indexOfLast { it is ChatLine.Message && it.message.id == id }.takeIf { it >= 0 }?.let { lastIndex - it }

/** The newest message of which at least half can be seen, or as much as fits on the page. */
internal fun LazyListState.newestSeen(lines: List<ChatLine>): MessageId? {
    val now = layoutInfo
    val page = now.viewportEndOffset - now.viewportStartOffset
    for (item in now.visibleItemsInfo) {
        val message = lines.getOrNull(lines.lastIndex - item.index) as? ChatLine.Message ?: continue
        val from = maxOf(item.offset, now.viewportStartOffset)
        val to = minOf(item.offset + item.size, now.viewportEndOffset)
        if (to - from >= minOf(item.size, page) / 2) return message.message.id
    }
    return null
}

@Composable
internal fun rememberChatPlace(): ChatPlace {
    val list = rememberLazyListState()
    return remember(list) { ChatPlace(list) }
}

/**
 * All messages of a chat. It opens at the message [at] if the search led here, otherwise at the first new one.
 * [hidden] is the message that is held, because a copy of it lies over the page.
 */
@Composable
internal fun ChatMessages(
    chat: ChatState, place: ChatPlace, at: MessageId?, hidden: MessageId?, playing: () -> Playing?, now: () -> Long,
    ways: MessageWays, onVisible: (MessageId?) -> Unit, onSos: (ChatEntry.Sos) -> Unit, modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize(), Alignment.BottomCenter) {
    val list = place.list
    val lines by rememberUpdatedState(chat.lines)
    val seen by rememberUpdatedState(onVisible)
    val density = LocalDensity.current
    var isPlaced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(place) {
        if (!isPlaced) {
            val page = snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
            val first = lines.indexOfFirst { it is ChatLine.New }
            if (at != null && lines.placeOf(at) != null) {
                // The mark fades while the page is already used.
                launch { place.goTo(at, lines, glides = false) }
            } else if (first >= 0) {
                val room = page - with(density) { NewLineRoom.toPx() }
                place.go(lines.lastIndex - first, room, glides = false)
            }
            isPlaced = true
        }
    }
    LaunchedEffect(place, isPlaced) {
        if (isPlaced) snapshotFlow { list.newestSeen(lines) }.distinctUntilChanged().collect { seen(it) }
    }
    FollowNew(place, chat.lines)
    // What is here when the chat opens does not move.
    val known = remember { chat.lines.mapTo(HashSet<Any>()) { it.key } }

    LazyColumn(
        Modifier.fillMaxSize().graphicsLayer { alpha = if (isPlaced) 1f else 0f }, list,
        contentPadding = PaddingValues(horizontal = Space.l, vertical = Gap), reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(Gap, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val shown = chat.lines
        items(
            shown.size, key = { shown[shown.lastIndex - it].key },
            contentType = { shown[shown.lastIndex - it]::class },
        ) {
            // A message that arrives gets its room. Nothing moves while the chat opens.
            Box(if (isPlaced) flowItem() else Modifier, Alignment.Center) {
                // As wide as what is written below, which has its edges inside.
                val wide = Modifier.widthIn(max = MaxWidth.list - Space.l * 2).fillMaxWidth()
                when (val line = shown[shown.lastIndex - it]) {
                    ChatLine.Start -> MiddleLine(keptText(chat.isServerOld))

                    is ChatLine.Day -> MiddleLine(dayText(line.time, now()), isDay = true)

                    is ChatLine.New -> NewLine(line.count, wide)

                    is ChatLine.Event -> MiddleLine(line.event.text())

                    is ChatLine.Sos -> SosLine(line.sos, now, { onSos(line.sos) }, wide)

                    is ChatLine.Message -> {
                        val id = line.message.id
                        MessageRow(
                            line.message, line.isFirst, playing, ways,
                            wide.opens(line, isNew = isPlaced && it < NEWEST, known),
                            isHidden = id == hidden,
                            found = { if (place.foundId == id) place.found.value else 0f },
                        )
                    }
                }
            }
        }
    }
    ToEnd(place, chat.unread, Modifier.align(Alignment.BottomCenter))
}

/** An own message is always shown. Others only push the page up if the reader is at the end anyway. */
@Composable
private fun FollowNew(place: ChatPlace, lines: List<ChatLine>) {
    val newest = lines.last()
    var last by remember { mutableStateOf(newest.key) }
    val near = with(LocalDensity.current) { AtEnd.toPx() }
    LaunchedEffect(newest.key) {
        if (newest.key == last) return@LaunchedEffect
        val before = lines.indexOfLast { it.key == last }
        last = newest.key
        val added = if (before < 0) 0 else lines.lastIndex - before
        val list = place.list
        val wasAtEnd = list.firstVisibleItemIndex <= added && list.firstVisibleItemScrollOffset < near
        val isMine = (newest as? ChatLine.Message)?.message?.person?.isMe == true
        if (added > 0 && (isMine || wasAtEnd)) place.goToEnd()
    }
}

/** The way back to the newest message, with the number of those that were not read yet. */
@Composable
private fun ToEnd(place: ChatPlace, unread: Int, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { AtEnd.toPx() * 2 }
    val isAway by remember(place) {
        derivedStateOf { place.list.run { firstVisibleItemIndex > 1 || firstVisibleItemScrollOffset > far } }
    }
    Box(modifier.widthIn(max = MaxWidth.list).fillMaxWidth(), Alignment.BottomEnd) {
        AnimatedVisibility(
            isAway, enter = scaleIn(Flow.glideFor(Flow.OPEN), DROP) + fadeIn(Flow.open()),
            exit = scaleOut(Flow.glideFor(Flow.GATHER), DROP) + fadeOut(Flow.gather()),
        ) {
            Box(Modifier.gone(!isAway).padding(horizontal = Space.l, vertical = Gap)) {
                val words = if (unread > 0) {
                    stringResource(R.string.chat_to_end_new, unread)
                } else {
                    stringResource(R.string.chat_to_end)
                }
                PillSign(
                    R.drawable.ic_chat_open, words, { scope.launch { place.goToEnd() } },
                    Modifier.padding(top = Space.m),
                )
                if (unread > 0) {
                    CountSign(unread, Modifier.align(Alignment.TopCenter).clearAndSetSemantics { })
                }
            }
        }
    }
}

/** A quiet line between the messages. It has a ground, because hills can lie behind it. */
@Composable
private fun MiddleLine(text: String, isDay: Boolean = false) = Box(
    Modifier.widthIn(max = MaxWidth.text).padding(horizontal = Space.l, vertical = 2.dp),
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Text(
        text,
        Modifier.semantics { if (isDay) heading() }.background(page.ground, CircleShape)
            .padding(horizontal = Space.m, vertical = 2.dp),
        page.quiet, textAlign = TextAlign.Center, style = if (isDay) type.labelSmall else type.bodySmall,
    )
}

@Composable
private fun NewLine(count: Int, modifier: Modifier) = Box(modifier, Alignment.Center) {
    val page = LocalPageColors.current
    Text(
        pluralStringResource(R.plurals.chat_new, count, count),
        Modifier.semantics { heading() }.fillMaxWidth().background(page.tile, CircleShape)
            .padding(horizontal = Space.m, vertical = 5.dp),
        page.content, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
    )
}

/** How long messages are kept, and whether a phone can miss some of them earlier. */
@Composable
private fun keptText(isServerOld: Boolean) =
    stringResource(if (isServerOld) R.string.chat_15_days_old_server else R.string.chat_15_days)

/** Before the first message. [onInvite] is null if somebody could read one already. */
@Composable
internal fun EmptyChat(
    onInvite: (() -> Unit)?, isServerOld: Boolean, modifier: Modifier = Modifier,
) = Box(modifier, Alignment.Center) {
    val page = LocalPageColors.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = 360.dp)
            .padding(horizontal = Space.xl, vertical = Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.chat_say_hello), Modifier.semantics { heading() }, page.content,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge,
        )
        Text(
            stringResource(if (onInvite == null) R.string.chat_nobody_wrote else R.string.chat_only_you),
            Modifier.padding(top = 6.dp), page.quiet, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (onInvite != null) {
            PillButton(
                stringResource(R.string.squad_invite), onInvite, Modifier.padding(top = 20.dp),
                R.drawable.ic_squad_code,
            )
        }
        Text(
            keptText(isServerOld), Modifier.padding(top = 20.dp), page.quiet,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
        )
    }
}
