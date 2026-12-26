package com.trektalk.squad.view.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.PhotoState
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.squad.R
import kotlin.math.roundToInt

private const val HOLD_MILLIS = 460
private val PillHeight = 64.dp
private val Around = 10.dp

/** A long message is shown only so far, or the answers would be out of sight. */
private const val MOST_MESSAGE = 0.4f

/** What can be done with one message. */
internal class HoldWays(
    val onReact: (Reaction?) -> Unit = {},
    val onReply: () -> Unit = {},
    val onCopy: () -> Unit = {},
    /** Puts a photo into the gallery. Null where that is not possible. */
    val onSave: (() -> Unit)? = null,
    val onReadBy: () -> Unit = {},
    val onDeleteForMe: () -> Unit = {},
    val onDeleteForAll: () -> Unit = {},
    /** This phone is no longer in the squad, so the message can only be read and kept. */
    val isReadOnly: Boolean = false,
    /** False if the squad no longer exists. Then nobody would get an answer or a reaction. */
    val canSend: Boolean = true,
)

/** Whether a message in a chat that can only be read has anything to offer. */
internal fun ChatBody.canBeKept(canSave: Boolean): Boolean = words != null || (canSave && isSavable)

private val ChatBody.isSavable: Boolean get() = this is ChatBody.Photo && state != PhotoState.Gone

/** Nobody else has it yet, so nobody can react to it or answer it. */
internal val ChatEntry.Message.isOut: Boolean
    get() = state == null || state == SendState.Sent || state == SendState.Read

/**
 * One message that is held: the page is dimmed, the message glides to where everything fits, and around it stands what
 * can be done. It lies in the page and not in a window of its own, so the SOS button above it stays as it was. [from]
 * is where the message stood on the page. [onGone] comes after everything has faded.
 */
@Composable
internal fun HoldMenu(
    message: ChatEntry.Message, showsName: Boolean, from: Rect, readBy: ReadBy?, playing: () -> Playing?,
    ways: HoldWays, onGone: () -> Unit,
) {
    val shown = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(isClosing) {
        shown.animateTo(if (isClosing) 0f else 1f, tween(HOLD_MILLIS, easing = FastOutSlowInEasing))
        if (isClosing) gone()
    }
    val close: (() -> Unit) -> () -> Unit = { action ->
        {
            // Only the first answer counts.
            if (!isClosing) {
                isClosing = true
                action()
            }
        }
    }
    BackHandler { close { }() }
    val dim = LocalPageColors.current.chat.dim
    val density = LocalDensity.current
    val isMine = message.person.isMe
    val closeLabel = stringResource(DesignR.string.cancel)
    val barTop = LocalView.current.let { view ->
        ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemBars())?.top ?: 0
    }
    Box(
        Modifier.fillMaxSize().drawBehind {
            // The page begins below the bar of the phone, and the bar belongs to what is dimmed.
            val above = barTop.toFloat()
            val whole = Size(size.width, size.height + above)
            drawRect(dim, Offset(0f, -above), whole, alpha = dim.alpha * shown.value)
        }
            .clickable(null, indication = null, onClickLabel = closeLabel) { close { }() },
    )
    // How far the message is from its place in the chat once everything has come.
    val way = remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(top = HeadHeight + Space.s)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
        Alignment.TopCenter,
    ) {
        val room = maxHeight
        val top = with(density) { (HeadHeight + Space.s).toPx() }
        Column(
            Modifier.layout { menu, limits ->
                val placed = menu.measure(limits.copy(minHeight = 0))
                val before = if (message.isOut) (PillHeight + Around).toPx() else 0f
                val wanted = from.top - top - before
                val y = wanted.coerceIn(0f, (limits.maxHeight - placed.height).coerceAtLeast(0).toFloat())
                way.floatValue = wanted - y
                layout(placed.width, placed.height) { placed.place(0, y.roundToInt()) }
            }.widthIn(max = MaxWidth.list).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Space.s).padding(bottom = Space.m),
            Arrangement.spacedBy(Around), if (isMine) Alignment.End else Alignment.Start,
        ) {
            // In a wide window the column stands in the middle.
            val aside = (this@BoxWithConstraints.maxWidth - MaxWidth.list).coerceAtLeast(0.dp) / 2
            val left = with(density) { from.left.toDp() - aside - Space.s }.coerceAtLeast(0.dp)
            val fades = Modifier.graphicsLayer { alpha = shown.value }
            if (ways.isReadOnly) {
                Spacer(Modifier.height(PillHeight))
            } else if (message.isOut && ways.canSend && message.body != ChatBody.Deleted) {
                val mine = message.reactions.find { count -> count.people.any { it.isMe } }?.reaction
                ReactionPill(mine, fades) { close { ways.onReact(it.takeIf { it != mine }) }() }
            } else if (message.isOut) {
                Spacer(Modifier.height(PillHeight))
            }
            Box(
                Modifier.graphicsLayer { translationY = way.floatValue * (1 - shown.value) }
                    .padding(start = if (isMine) 0.dp else left, end = if (isMine) Space.s else 0.dp)
                    .heightIn(max = room * MOST_MESSAGE)
                    .clip(RoundedCornerShape(22.dp)),
            ) {
                Bubble(
                    message, showsName, playing,
                    Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
                        .width(with(density) { from.width.toDp() }),
                )
            }
            HoldActions(message, readBy, ways, close, fades.padding(horizontal = Space.s))
        }
    }
}

@Composable
private fun ReactionPill(mine: Reaction?, modifier: Modifier, onReact: (Reaction) -> Unit) = Row(
    modifier.widthIn(max = 344.dp).fillMaxWidth().height(PillHeight)
        .background(LocalPageColors.current.card, RoundedCornerShape(24.dp)).padding(horizontal = Space.xs)
        .selectableGroup(),
    verticalAlignment = Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    for (reaction in Reaction.entries) {
        val isMine = reaction == mine
        val label = stringResource(reaction.label)
        Box(
            Modifier.weight(1f).height(52.dp)
                .background(if (isMine) page.tile else page.card, RoundedCornerShape(18.dp))
                .selectable(isMine, null, indication = null, role = Role.RadioButton) { onReact(reaction) }
                .semantics { contentDescription = label },
            Alignment.Center,
        ) { Icon(painterResource(reaction.icon), null, Modifier.size(28.dp), tint = page.content) }
    }
}

@Composable
private fun HoldActions(
    message: ChatEntry.Message, readBy: ReadBy?, ways: HoldWays, close: (() -> Unit) -> () -> Unit, modifier: Modifier,
) = Column(
    modifier.widthIn(max = 300.dp).fillMaxWidth()
        .background(LocalPageColors.current.card, RoundedCornerShape(24.dp)).padding(vertical = 6.dp),
) {
    val isDeleted = message.body == ChatBody.Deleted
    val isComplete = message.isOut && !isDeleted
    // Zero for a message of somebody else, and while nobody else is in the squad.
    val readers = readBy?.run { read.size + notYet.size }.takeIf { message.person.isMe && isComplete } ?: 0
    if (isComplete && ways.canSend && !ways.isReadOnly) {
        HoldRow(R.drawable.ic_chat_reply, stringResource(R.string.chat_reply), close(ways.onReply))
    }
    if (message.body.words != null) {
        HoldRow(R.drawable.ic_chat_copy, stringResource(R.string.chat_copy), close(ways.onCopy))
    }
    if (ways.onSave != null && message.body.isSavable) {
        HoldRow(R.drawable.ic_chat_load, stringResource(R.string.squad_save), close(ways.onSave))
    }
    if (ways.isReadOnly) return@Column
    if (readBy != null && readers > 0) {
        HoldRow(
            R.drawable.ic_chat_ticks, stringResource(R.string.chat_read_by, readBy.read.size, readers),
            close(ways.onReadBy), leadsOn = true,
        )
    }
    if (message.isOut) {
        HoldRow(R.drawable.ic_squad_bin, stringResource(R.string.chat_delete_for_me), close(ways.onDeleteForMe))
        if (message.canDeleteForAll && !isDeleted) {
            HoldRow(
                R.drawable.ic_squad_bin, stringResource(R.string.chat_delete_for_all), close(ways.onDeleteForAll),
            )
        }
    } else {
        // It is only on this phone, so both would be the same.
        HoldRow(
            R.drawable.ic_squad_bin, stringResource(R.string.chat_delete),
            close(if (message.canDeleteForAll) ways.onDeleteForAll else ways.onDeleteForMe),
        )
    }
}

@Composable
private fun HoldRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit, leadsOn: Boolean = false) = Row(
    Modifier.fillMaxWidth().clickable(null, indication = null, role = Role.Button, onClick = onClick)
        .heightIn(min = 54.dp).padding(horizontal = Space.l, vertical = Space.s),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    Icon(painterResource(icon), null, Modifier.size(24.dp), tint = page.content)
    Text(text, Modifier.weight(1f), page.content, style = MaterialTheme.typography.titleSmall)
    if (leadsOn) Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(20.dp), tint = page.quiet)
}
