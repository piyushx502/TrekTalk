package com.trektalk.squad.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SquadTile
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.R

/** The name of a part of the list, and how much is in it. */
@Composable
internal fun ListHeading(title: String, count: String) {
    val name = @Composable { modifier: Modifier ->
        Text(title, modifier, LocalPageColors.current.content, style = MaterialTheme.typography.titleMedium)
    }
    val number = @Composable { modifier: Modifier ->
        Text(count, modifier, LocalPageColors.current.quiet, style = MaterialTheme.typography.labelMedium)
    }
    val place = Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) { heading() }
    if (isTextLarge()) {
        Column(place) {
            name(Modifier)
            number(Modifier)
        }
    } else {
        Row(place, Arrangement.spacedBy(Space.m)) {
            name(Modifier.weight(1f).alignByBaseline())
            number(Modifier.alignByBaseline())
        }
    }
}

/** What stands on the card of a squad. With [isAllOffline] the page says that there is no connection. */
@Composable
internal fun SquadFace(squad: SquadSummary, isOnTrek: Boolean, isAllOffline: Boolean, now: () -> Long) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    val name = squad.name()
    SquadTile(name, squad.look.color, squad.look.picture?.bytes, size = 88.dp, radius = 16.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        if (isOnTrek || squad.isPinned || squad.isMuted) CardSigns(squad, isOnTrek)
        Text(
            name, color = page.content, maxLines = if (isTextLarge()) 3 else 1, overflow = TextOverflow.Ellipsis,
            style = type.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SquadLine(squad, isAllOffline, now) }
            val count = squad.newCount()
            if (count > 0) NewCount(count)
        }
    }
}

@Composable
private fun CardSigns(squad: SquadSummary, isOnTrek: Boolean) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    if (squad.isPinned) SmallSign(R.drawable.ic_squad_pin, stringResource(R.string.squad_is_pinned))
    if (squad.isMuted) SmallSign(R.drawable.ic_squad_mute, stringResource(R.string.squad_is_muted))
    if (isOnTrek) {
        val page = LocalPageColors.current
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.squad_on_trek),
            Modifier.background(page.tile, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
            page.content, maxLines = 1, style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun SquadLine(squad: SquadSummary, isAllOffline: Boolean, now: () -> Long) {
    val isGone = squad.link == LinkState.SquadGone
    if (isGone || (squad.link == LinkState.NoConnection && !isAllOffline)) {
        ProblemLine(stringResource(if (isGone) R.string.squad_no_longer_exists else R.string.squad_no_connection))
        return
    }
    val text = when (squad.link) {
        LinkState.Connected -> onlineText(squad, now())
        LinkState.Connecting -> stringResource(R.string.squad_connecting)
        // Without a connection nobody knows who is online.
        else -> peopleText(squad.people)
    }
    val hasNews = squad.newCount() > 0
    Text(
        text, color = LocalPageColors.current.run { if (hasNews) content else quiet },
        style = MaterialTheme.typography.run {
            if (hasNews) labelMedium.copy(fontSize = 16.sp, lineHeight = 22.sp) else bodyMedium
        },
    )
}

@Composable
private fun SmallSign(@DrawableRes icon: Int, description: String) =
    Icon(painterResource(icon), description, Modifier.size(20.dp), tint = LocalPageColors.current.quiet)

@Composable
private fun NewCount(count: Int) {
    val page = LocalPageColors.current
    val spoken = stringResource(R.string.squad_new_count, count)
    Text(
        "$count",
        Modifier.semantics { contentDescription = spoken }.background(page.key, RoundedCornerShape(10.dp))
            .widthIn(min = 26.dp).padding(horizontal = Space.s, vertical = 3.dp),
        page.onKey, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
    )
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
