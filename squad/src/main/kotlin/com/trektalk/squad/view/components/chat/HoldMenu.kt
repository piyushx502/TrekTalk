package com.trektalk.squad.view.components.chat

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.*
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.domain.chat.*
import com.trektalk.squad.R
import com.trektalk.squad.view.components.HeadHeight
import com.trektalk.squad.view.components.details.SettingRow
import kotlin.math.roundToInt

private val PillHeight = 64.dp
private val Around = 10.dp

/** A long message is shown only so far, or the answers would be out of sight. */
private const val MOST_MESSAGE = 0.4f

/** What this phone can still do in a chat. */
internal enum class ChatAccess {
    Full,

    /** The squad no longer exists, so nobody would get an answer or a reaction. */
    NoSending,

    /** This phone is no longer in the squad. Its messages can only be read and kept. */
    ReadOnly,
}

/** What can be done with one message. */
internal class HoldWays(
    val onReact: (Reaction?) -> Unit,
    val onReply: () -> Unit,
    val onCopy: () -> Unit,
    /** Puts a photo into the gallery. Null where that is not possible. */
    val onSave: (() -> Unit)?,
    val onReadBy: () -> Unit,
    val onDeleteForMe: () -> Unit,
    val onDeleteForAll: () -> Unit,
)

/** Whether a message in a chat that can only be read has anything to offer. */
internal fun ChatBody.canBeKept(canSave: Boolean): Boolean = words != null || (canSave && isSavable)

private val ChatBody.isSavable: Boolean get() = this is ChatBody.Photo && state != PhotoState.Gone

/** Nobody else has it yet, so nobody can react to it or answer it. */
internal val ChatEntry.Message.isOut: Boolean
    get() = state == null || state == SendState.Sent || state == SendState.Read

/** Runs an answer and closes the menu. */
private typealias Close = (answer: () -> Unit) -> Unit

/**
 * One message that is held: the page is dimmed, the message glides to where everything fits, and around it stands what
 * can be done. It lies in the page and not in a window of its own, so the SOS button above it stays as it was. [from]
 * is where the message stood on the page. [onGone] comes after everything has faded.
 */
@Composable
internal fun HoldMenu(
    message: ChatEntry.Message, showsName: Boolean, from: Rect, readBy: ReadBy?, playing: () -> Playing?,
    access: ChatAccess, ways: HoldWays, onGone: () -> Unit,
) {
    val shown = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(isClosing) {
        shown.animateTo(if (isClosing) 0f else 1f, Flow.glideFor(GLIDE_MILLIS))
        if (isClosing) gone()
    }
    val close: Close = { answer ->
        // Only the first answer counts.
        if (!isClosing) {
            isClosing = true
            answer()
        }
    }
    BackHandler { close {} }
    val dim = LocalPageColors.current.chat.dim
    Box(
        Modifier.fillMaxSize().groundAndBar(dim) { dim.alpha * shown.value }
            .clickable(null, indication = null, onClickLabel = stringResource(DesignR.string.cancel)) { close {} },
    )
    // How far the message is from its place in the chat once everything has come.
    val way = remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(top = HeadHeight + Space.s)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
        Alignment.TopCenter,
    ) {
        val isMine = message.person.isMe
        Column(
            Modifier.nearTo(from.top, message.isOut) { way.floatValue = it }
                .widthIn(max = MaxWidth.list).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Space.s).padding(bottom = Space.m),
            Arrangement.spacedBy(Around), if (isMine) Alignment.End else Alignment.Start,
        ) {
            val fades = Modifier.graphicsLayer { alpha = shown.value }
            PillOrRoom(message, access, fades) { reaction -> close { ways.onReact(reaction) } }
            // In a wide window the column stands in the middle.
            val aside = (this@BoxWithConstraints.maxWidth - MaxWidth.list).coerceAtLeast(0.dp) / 2
            val density = LocalDensity.current
            val left = with(density) { from.left.toDp() - aside - Space.s }.coerceAtLeast(0.dp)
            Box(
                Modifier.graphicsLayer { translationY = way.floatValue * (1 - shown.value) }
                    .padding(start = if (isMine) 0.dp else left, end = if (isMine) Space.s else 0.dp)
                    .heightIn(max = this@BoxWithConstraints.maxHeight * MOST_MESSAGE)
                    .clip(RoundedCornerShape(22.dp)),
            ) {
                Bubble(
                    message, showsName, playing,
                    Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
                        .width(with(density) { from.width.toDp() }),
                )
            }
            HoldActions(message, readBy, access, ways, close, fades.padding(horizontal = Space.s))
        }
    }
}

/**
 * Puts the menu where its message stays at [top], its place in the chat, or as near to it as everything fits. [onWay]
 * is told how far it had to move.
 */
private fun Modifier.nearTo(top: Float, hasPill: Boolean, onWay: (Float) -> Unit): Modifier = layout { menu, limits ->
    val placed = menu.measure(limits.copy(minHeight = 0))
    val before = if (hasPill) (PillHeight + Around).toPx() else 0f
    val wanted = top - (HeadHeight + Space.s).toPx() - before
    val y = wanted.coerceIn(0f, (limits.maxHeight - placed.height).coerceAtLeast(0).toFloat())
    onWay(wanted - y)
    layout(placed.width, placed.height) { placed.place(0, y.roundToInt()) }
}

/** The reactions, or only their room where nobody can react. [onReact] gets null to take the own one away. */
@Composable
private fun PillOrRoom(
    message: ChatEntry.Message, access: ChatAccess, modifier: Modifier, onReact: (Reaction?) -> Unit,
) {
    if (access == ChatAccess.Full && message.isOut && message.body != ChatBody.Deleted) {
        val mine = message.reactions.find { count -> count.people.any { it.isMe } }?.reaction
        ReactionPill(mine, modifier) { chosen -> onReact(chosen.takeIf { it != mine }) }
    } else if (access == ChatAccess.ReadOnly || message.isOut) {
        Spacer(Modifier.height(PillHeight))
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
    message: ChatEntry.Message, readBy: ReadBy?, access: ChatAccess, ways: HoldWays, close: Close, modifier: Modifier,
) = Column(
    modifier.widthIn(max = 300.dp).fillMaxWidth()
        .background(LocalPageColors.current.card, RoundedCornerShape(24.dp)).padding(vertical = 6.dp),
) {
    val isDeleted = message.body == ChatBody.Deleted
    val isComplete = message.isOut && !isDeleted
    if (isComplete && access == ChatAccess.Full) {
        HoldRow(R.drawable.ic_chat_reply, stringResource(R.string.chat_reply), { close(ways.onReply) })
    }
    if (message.body.words != null) {
        HoldRow(R.drawable.ic_chat_copy, stringResource(R.string.chat_copy), { close(ways.onCopy) })
    }
    if (ways.onSave != null && message.body.isSavable) {
        HoldRow(R.drawable.ic_chat_load, stringResource(R.string.squad_save), { close(ways.onSave) })
    }
    if (access == ChatAccess.ReadOnly) return@Column
    if (readBy != null && message.person.isMe && isComplete) {
        val all = readBy.read.size + readBy.notYet.size
        // It is zero while nobody else is in the squad.
        if (all > 0) {
            val words = stringResource(R.string.chat_read_by, readBy.read.size, all)
            HoldRow(R.drawable.ic_chat_ticks, words, { close(ways.onReadBy) }, leadsOn = true)
        }
    }
    if (!message.isOut) {
        // It is only on this phone, so both would be the same.
        val delete = if (message.canDeleteForAll) ways.onDeleteForAll else ways.onDeleteForMe
        HoldRow(R.drawable.ic_squad_bin, stringResource(R.string.chat_delete), { close(delete) })
        return@Column
    }
    HoldRow(R.drawable.ic_squad_bin, stringResource(R.string.chat_delete_for_me), { close(ways.onDeleteForMe) })
    if (message.canDeleteForAll && !isDeleted) {
        HoldRow(R.drawable.ic_squad_bin, stringResource(R.string.chat_delete_for_all), { close(ways.onDeleteForAll) })
    }
}

@Composable
private fun HoldRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit, leadsOn: Boolean = false) = SettingRow(
    icon, text, null, Modifier.clickable(null, indication = null, role = Role.Button, onClick = onClick), leadsOn,
)
