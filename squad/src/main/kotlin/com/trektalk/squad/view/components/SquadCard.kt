package com.trektalk.squad.view.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SquadTile
import com.trektalk.design.components.momentText
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.SquadTrek
import com.trektalk.squad.R

/** The room beside a row, and its picture. A line between two rows begins after the picture. */
internal val RowSide = Space.l
private val PictureSize = 56.dp
private val PictureGap = 14.dp
private val PictureRadius = 17.dp
internal val RowHeight = 80.dp

/**
 * One squad in the list, as in every chat app: its picture and name, what was said last, and what is new. With
 * [isAllOffline] the page says that there is no connection. [preview] is null until the chats are read.
 */
@Composable
internal fun SquadRow(
    squad: SquadSummary, preview: ChatPreview?, isOnTrek: Boolean, isAllOffline: Boolean, now: () -> Long,
    modifier: Modifier = Modifier, hasLine: Boolean = false,
) {
    val page = LocalPageColors.current
    val name = squad.name()
    Row(
        modifier.fillMaxWidth().background(if (isOnTrek) page.chat.row else Color.Transparent).drawBehind {
            if (!hasLine) return@drawBehind
            val start = (RowSide + PictureSize + PictureGap).toPx()
            val end = RowSide.toPx()
            val isRtl = layoutDirection == LayoutDirection.Rtl
            drawLine(
                page.chat.line, Offset(if (isRtl) end else start, size.height),
                Offset(size.width - if (isRtl) start else end, size.height), 1.dp.toPx(),
            )
        }.heightIn(min = RowHeight).padding(horizontal = RowSide, vertical = Space.m),
        Arrangement.spacedBy(PictureGap), Alignment.CenterVertically,
    ) {
        SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = PictureSize, radius = PictureRadius)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            // Who is on it stands below, unless nobody has said so yet.
            NameLine(name, squad.newCount(preview) > 0, preview?.last?.time, isOnTrek && squad.trek == null, now)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { LastLine(squad, preview, isAllOffline, now) }
                if (squad.isPinned) SmallSign(R.drawable.ic_squad_pin, stringResource(R.string.squad_is_pinned))
                if (squad.isMuted) SmallSign(R.drawable.ic_squad_mute, stringResource(R.string.squad_is_muted))
                val count = squad.newCount(preview)
                NewCount(count)
            }
            squad.trek?.let { TrekLine(squad, it) }
        }
    }
}

/** That a trek is running, and who is on it. */
@Composable
private fun TrekLine(squad: SquadSummary, trek: SquadTrek) = FlowRow(
    Modifier.padding(top = Space.xs), Arrangement.spacedBy(Space.s), Arrangement.spacedBy(2.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val silent = trek.silentSince
    if (silent != null) {
        ProblemLine(stringResource(DesignR.string.trek_no_news, momentText(silent)))
    } else {
        TrekSign(stringResource(DesignR.string.trek_running))
        Text(
            squad.walkerNames(trek), color = LocalPageColors.current.quiet, maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** With large text, the time stands below the name, or nothing would be left of either. */
@Composable
private fun NameLine(name: String, isNew: Boolean, time: Long?, isOnTrek: Boolean, now: () -> Long) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val isLarge = isTextLarge()
    val title = @Composable { modifier: Modifier ->
        Text(
            name, modifier, page.content, maxLines = if (isLarge) 2 else 1, overflow = TextOverflow.Ellipsis,
            style = type.titleMedium,
        )
    }
    val sign = @Composable { if (isOnTrek) TrekSign(stringResource(R.string.squad_on_trek)) }
    val clock = @Composable {
        if (time != null) {
            Text(
                shortTimeText(time, now()), color = if (isNew) page.chat.fresh else page.quiet, maxLines = 1,
                style = if (isNew) type.labelSmall else type.bodySmall.copy(fontSize = 14.sp, lineHeight = 18.sp),
            )
        }
    }
    if (isLarge) {
        title(Modifier)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            sign()
            clock()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
                title(Modifier.weight(1f, fill = false))
                sign()
            }
            clock()
        }
    }
}

@Composable
private fun TrekSign(text: String) {
    val page = LocalPageColors.current
    Text(
        text,
        Modifier.background(page.key, RoundedCornerShape(10.dp)).padding(horizontal = Space.s, vertical = 1.dp),
        page.onKey, maxLines = 1, style = MaterialTheme.typography.labelSmall,
    )
}

/** What is most urgent about a squad: that it is gone, an SOS, that somebody waits, or what was said last. */
@Composable
private fun LastLine(squad: SquadSummary, preview: ChatPreview?, isAllOffline: Boolean, now: () -> Long) {
    val last = preview?.last
    val request = squad.shownRequests.firstOrNull()
    when {
        squad.link == LinkState.SquadGone -> ProblemLine(stringResource(R.string.squad_no_longer_exists))

        last is ChatEntry.Sos && last.endedAt == null -> Text(
            last.text(), color = LocalPageColors.current.sos, maxLines = if (isTextLarge()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
        )

        request != null -> OneLine(stringResource(R.string.squad_wants_to_join, request.name), isNew = true)

        last is ChatEntry.Message -> LastMessage(last, squad.newCount(preview) > 0)

        last is ChatEntry.Event -> OneLine(last.text(), isNew = false)

        last is ChatEntry.Sos -> OneLine(last.text(), isNew = false)

        squad.link == LinkState.NoConnection && !isAllOffline ->
            ProblemLine(stringResource(R.string.squad_no_connection))

        squad.members.isEmpty() -> OneLine(onlineText(squad, now()), isNew = false)

        preview != null -> OneLine(stringResource(R.string.chat_say_hello), isNew = false)

        else -> OneLine(peopleText(squad.people), isNew = false)
    }
}

@Composable
private fun LastMessage(message: ChatEntry.Message, isNew: Boolean) {
    if (message.state == SendState.Failed) {
        ProblemLine(stringResource(R.string.chat_not_sent))
        return
    }
    val page = LocalPageColors.current
    val spoken = stringResource(R.string.chat_says, message.person.shownName(), message.body.spokenText())
    val state = message.state?.text()
    Row(
        Modifier.clearAndSetSemantics { contentDescription = listOfNotNull(spoken, state).joinToString(". ") },
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        when (message.state) {
            SendState.Sent -> Ticks(isRead = false)
            SendState.Read -> Ticks(isRead = true)
            SendState.Waiting, SendState.WaitingForAllowance -> LineSign(DesignR.drawable.ic_time)
            else -> Unit
        }
        message.body.sign?.let { LineSign(it, if (isNew) page.content else page.quiet) }
        OneLine(
            stringResource(R.string.chat_says, message.person.shownName(), message.body.shortText()), isNew,
        )
    }
}

@Composable
private fun LineSign(@DrawableRes icon: Int, color: Color = LocalPageColors.current.quiet) =
    Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)

@Composable
private fun OneLine(text: String, isNew: Boolean) = Text(
    text, color = LocalPageColors.current.run { if (isNew) content else quiet }, maxLines = if (isTextLarge()) 2 else 1,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.run {
        if (isNew) labelMedium.copy(fontSize = 16.sp, lineHeight = 24.sp) else bodyMedium.copy(lineHeight = 24.sp)
    },
)

@Composable
private fun SmallSign(@DrawableRes icon: Int, description: String) =
    Icon(painterResource(icon), description, Modifier.size(20.dp), tint = LocalPageColors.current.quiet)

/** How much is new. */
@Composable
internal fun CountSign(count: Int, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val spoken = stringResource(R.string.squad_new_count, count)
    FlowSwap(
        count,
        modifier.semantics { contentDescription = spoken }.background(page.key, CircleShape)
            .widthIn(min = 24.dp).padding(horizontal = 7.dp, vertical = 3.dp),
        Alignment.Center,
    ) {
        Text("$it", color = page.onKey, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
    }
}

/** The sign grows out of a point. While it goes, it keeps its last number. */
@Composable
private fun NewCount(count: Int) {
    var last by remember { mutableIntStateOf(count) }
    if (count > 0) last = count
    AnimatedVisibility(
        count > 0, enter = scaleIn(Flow.glideFor(Flow.OPEN)) + fadeIn(Flow.open()),
        exit = scaleOut(Flow.glideFor(Flow.GATHER)) + fadeOut(Flow.gather()),
    ) { CountSign(last) }
}

/** This phone asked to join a squad and waits. The others compare the [number]. */
@Composable
internal fun WaitingFace(number: String, isBusy: Boolean, onTakeBack: () -> Unit) = Column(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m),
) {
    if (isTextLarge()) {
        SignTile(DesignR.drawable.ic_time)
        WaitingWords(number, Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            SignTile(DesignR.drawable.ic_time)
            WaitingWords(number, Modifier.weight(1f))
        }
    }
    PillButton(
        stringResource(R.string.squad_take_back), onTakeBack, Modifier.fillMaxWidth(), isQuiet = true,
        enabled = !isBusy,
    )
}

@Composable
private fun WaitingWords(number: String, modifier: Modifier) = Column(
    modifier.semantics(mergeDescendants = true) { },
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val text = stringResource(R.string.squad_waiting_number, number)
    val spoken = stringResource(R.string.squad_waiting_number, spokenDigits(number))
    Text(
        stringResource(R.string.squad_waiting), Modifier.semantics { heading() }, page.content,
        style = type.titleMedium,
    )
    Text(
        buildAnnotatedString {
            append(text)
            val at = text.indexOf(number)
            val strong = SpanStyle(page.content, fontWeight = FontWeight.Bold)
            if (at >= 0) addStyle(strong, at, at + number.length)
        },
        Modifier.semantics { contentDescription = spoken }, page.quiet, style = type.bodyMedium,
    )
}

/** A sign in a mint square, at the beginning of a card. */
@Composable
internal fun SignTile(@DrawableRes icon: Int) = Box(
    Modifier.size(60.dp).background(LocalPageColors.current.tile, RoundedCornerShape(20.dp)), Alignment.Center,
) { Icon(painterResource(icon), null, Modifier.size(32.dp), tint = LocalPageColors.current.content) }
