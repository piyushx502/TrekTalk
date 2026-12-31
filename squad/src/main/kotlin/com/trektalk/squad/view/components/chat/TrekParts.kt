package com.trektalk.squad.view.components.chat

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.details.Me

private fun SquadSummary.face(person: TrekPerson, me: Me): Face? = if (person.isMe) {
    Face(me.name, person.senderId.toInt(), me.picture)
} else {
    member(person)?.let { Face(it.name, it.senderId.toInt(), it.picture?.bytes) }
}

/** The names of those on the trek, this phone's own as "You". */
@Composable
internal fun SquadSummary.walkerNames(trek: SquadTrek): String {
    val you = stringResource(DesignR.string.you)
    return trek.onTrek.mapNotNull { if (it.isMe) you else member(it)?.name }.joinToString(", ")
}

/** Always at the top of the chat while a trek of the squad runs, below the head with the SOS button. */
@Composable
internal fun ChatTrekBar(squad: SquadSummary, trek: SquadTrek, me: Me, onWho: () -> Unit, onJoin: () -> Unit) {
    val faces = trek.onTrek.mapNotNull { squad.face(it, me) }
    val silent = trek.silentSince
    val count = trek.onTrek.size
    val (title, detail) = when {
        silent != null ->
            stringResource(DesignR.string.trek_no_news, momentText(silent)) to
                stringResource(DesignR.string.trek_no_news_text)

        trek.isMine ->
            pluralStringResource(DesignR.plurals.count_on_trek, count, count) to
                stringResource(DesignR.string.trek_since, momentText(trek.startedAt))

        else -> stringResource(DesignR.string.trek_running) to squad.walkerNames(trek)
    }
    TrekBar(
        faces, title, detail, onWho, onJoin.takeIf { !trek.isMine && silent == null },
        Modifier.widthIn(max = MaxWidth.list).padding(horizontal = Space.m, vertical = Space.xs),
        isSilent = silent != null,
    )
}

/** Everybody in the squad, and how it stands with them and the trek. */
@Composable
internal fun ChatTrekSheet(
    squad: SquadSummary?, state: SquadState, news: SquadNews, sosButton: @Composable (Modifier) -> Unit,
    onClose: () -> Unit, onJoin: () -> Unit,
) {
    val trek = squad?.trek
    if (trek == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    SquadSheet(
        news, onClose, sosButton, head = { SheetHead(stringResource(DesignR.string.trek_with, squad.name())) },
    ) { close ->
        ChatTrekContent(
            squad, trek, Me(state.name, picture = state.ownPicture), onDone = { close { } },
            onJoin = { close(onJoin) },
        )
    }
}

@Composable
internal fun ChatTrekContent(
    squad: SquadSummary, trek: SquadTrek, me: Me, onDone: () -> Unit, onJoin: () -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
    val starter = squad.members.find { it.senderId == trek.starterId }?.name
    val time = momentText(trek.startedAt)
    QuietText(
        when {
            starter != null -> stringResource(DesignR.string.trek_started_by, starter, time)
            trek.starterId != null -> stringResource(DesignR.string.trek_started_by_you, time)
            else -> stringResource(DesignR.string.trek_started_at, time)
        },
        Modifier.padding(horizontal = Space.xs), style = MaterialTheme.typography.bodyMedium,
    )
    WalkerList(
        trek.people.mapNotNull { person ->
            val face = squad.face(person, me) ?: return@mapNotNull null
            Walker(face, person.isMe, WalkerStatus.valueOf(person.status.name), person.since, person.silentSince)
        },
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        PillButton(
            stringResource(DesignR.string.trek_done), onDone, Modifier.weight(1f), isQuiet = !trek.isMine,
        )
        if (!trek.isMine) {
            PillButton(stringResource(DesignR.string.trek_join_it), onJoin, Modifier.weight(1.4f))
        }
    }
}
