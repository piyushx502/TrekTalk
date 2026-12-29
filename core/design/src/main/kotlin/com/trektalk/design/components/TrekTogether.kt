package com.trektalk.design.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize

private const val DAY_MILLIS = 86_400_000L

/** More than these stand as a number beside them. */
private const val MOST_FACES = 3
private const val MOST_NAMES = 2

/** From this text size on, the words need the room of the pictures. */
private const val LARGE_TEXT = 1.3f

/** Somebody in a squad. The [color] is any number that always stays the same. */
@Immutable
class Face(val name: String, val color: Int, val picture: ByteArray? = null)

/** How it stands with somebody and the trek of the squad. */
enum class WalkerStatus { OnTrek, Finished, NotComing, NoAnswer, NotAsked, Unknown }

/** One person in the list of who is on the trek. All times are in Unix seconds. */
@Immutable
class Walker(
    val face: Face,
    val isMe: Boolean,
    val status: WalkerStatus,
    val since: Long? = null,
    /** The last sign, if it is too long ago. */
    val silentSince: Long? = null,
    /** How far away they are, or how far this phone has walked. */
    val meters: Double? = null,
)

/** The time of day, with the weekday if it is more than a day ago. [time] is in Unix seconds. */
@Composable
fun momentText(time: Long): String {
    val millis = time * 1000
    val isRecent = System.currentTimeMillis() - millis < DAY_MILLIS / 2 || DateUtils.isToday(millis)
    val day = if (isRecent) 0 else DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
    return DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_TIME or day)
}

/** Such as: Ravi and Meera, or: Ravi, Meera and 3 others. */
@Composable
fun namesText(names: List<String>): String = when {
    names.size <= 1 -> names.firstOrNull().orEmpty()

    names.size <= MOST_NAMES + 1 ->
        stringResource(R.string.names_and, names.dropLast(1).joinToString(", "), names.last())

    else -> pluralStringResource(
        R.plurals.names_others, names.size - MOST_NAMES, names.take(MOST_NAMES).joinToString(", "),
        names.size - MOST_NAMES,
    )
}

@Composable
fun onTrekText(names: List<String>): String = pluralStringResource(R.plurals.are_on_trek, names.size, namesText(names))

/** A few pictures that lie a little over each other. They are silent, because the names stand beside them. */
@Composable
fun Faces(faces: List<Face>, modifier: Modifier = Modifier, size: Dp = 36.dp, edge: Color) {
    val shape = RoundedCornerShape(size * 0.34f)
    Row(modifier.clearAndSetSemantics { }, Arrangement.spacedBy(-size * 0.25f)) {
        for (face in faces.take(MOST_FACES)) {
            SquadTile(
                face.name, face.color, face.picture, Modifier.border(2.dp, edge, shape).padding(1.dp), size,
            )
        }
    }
}

/**
 * That a trek is running, and who is on it. It is one button that opens the list with [onOpen], and beside it stands
 * [onJoin], or an arrow if this phone is on the trek. With [isSilent] it is amber.
 */
@Composable
fun TrekBar(
    faces: List<Face>, title: String, detail: String, onOpen: () -> Unit, onJoin: (() -> Unit)?,
    modifier: Modifier = Modifier, isSilent: Boolean = false, ground: Color = LocalPageColors.current.tile,
) {
    val page = LocalPageColors.current
    val scheme = MaterialTheme.colorScheme
    val under = if (isSilent) scheme.errorContainer else ground
    val words = if (isSilent) scheme.onErrorContainer else page.content
    val isLarge = LocalDensity.current.fontScale >= LARGE_TEXT
    Row(
        modifier.fillMaxWidth().background(under, RoundedCornerShape(24.dp)).padding(end = 10.dp),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .clickable(
                    null, indication = null, onClickLabel = stringResource(R.string.trek_who), role = Role.Button,
                    onClick = onOpen,
                )
                .heightIn(min = 68.dp).padding(start = Space.m, top = 10.dp, bottom = 10.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            if (isSilent) {
                Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(24.dp), words)
            } else if (!isLarge && faces.isNotEmpty()) {
                Faces(faces, edge = if (ground == page.card) page.ground else page.card)
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = words, style = MaterialTheme.typography.titleSmall)
                Text(
                    detail, color = if (isSilent) words else page.quiet, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (onJoin != null) {
            Box(
                Modifier.pressedGently(page.key, CircleShape, content = page.onKey, onClick = onJoin)
                    .heightIn(min = TouchSize.least).padding(horizontal = 20.dp, vertical = Space.s),
                Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.trek_join), color = page.onKey, maxLines = 1,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        } else {
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(24.dp), words)
        }
    }
}

/** Everybody in the squad, and how it stands with them and the trek. */
@Composable
fun WalkerList(walkers: List<Walker>, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth().background(LocalPageColors.current.card, RoundedCornerShape(24.dp))
        .padding(horizontal = 14.dp, vertical = 6.dp),
) { for (walker in walkers) WalkerRow(walker) }

@Composable
private fun WalkerRow(walker: Walker) {
    val page = LocalPageColors.current
    val name = if (walker.isMe) stringResource(R.string.you) else walker.face.name
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.heightIn(min = 60.dp)
            .padding(vertical = Space.s),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        SquadTile(name, walker.face.color, walker.face.picture, size = 44.dp)
        // The status goes below the name if there is no room beside it.
        FlowRow(
            Modifier.weight(1f), Arrangement.SpaceBetween, Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.padding(end = Space.s)) {
                Text(name, color = page.content, style = MaterialTheme.typography.titleSmall)
                val silent = walker.silentSince
                if (silent != null) {
                    ProblemLine(stringResource(R.string.trek_no_news, momentText(silent)))
                } else {
                    Text(walker.detail(), color = page.quiet, style = MaterialTheme.typography.bodySmall)
                }
            }
            Status(walker.status)
        }
    }
}

@Composable
private fun Walker.detail(): String {
    val time = since?.let { momentText(it) }
    return when (status) {
        WalkerStatus.OnTrek -> when {
            meters == null -> if (time == null) "" else stringResource(R.string.trek_since, time)
            isMe -> stringResource(R.string.trek_so_far, formatDistance(meters))
            else -> stringResource(R.string.trek_away, formatAway(meters))
        }

        WalkerStatus.Finished -> if (time == null) "" else stringResource(R.string.trek_at, time)

        WalkerStatus.NotComing -> if (time == null) "" else stringResource(R.string.trek_answered_at, time)

        WalkerStatus.NoAnswer -> if (time == null) "" else stringResource(R.string.trek_asked_at, time)

        WalkerStatus.NotAsked, WalkerStatus.Unknown -> stringResource(R.string.trek_can_join)
    }
}

@Composable
private fun Status(status: WalkerStatus) {
    val page = LocalPageColors.current
    val isOn = status == WalkerStatus.OnTrek
    val words = stringResource(
        when (status) {
            WalkerStatus.OnTrek -> R.string.trek_status_on
            WalkerStatus.Finished -> R.string.trek_status_finished
            WalkerStatus.NotComing -> R.string.trek_status_not_coming
            WalkerStatus.NoAnswer -> R.string.trek_status_no_answer
            WalkerStatus.NotAsked -> R.string.trek_status_not_asked
            WalkerStatus.Unknown -> R.string.trek_status_unknown
        },
    )
    val pill = Modifier.background(page.key, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 3.dp)
    Text(
        words, if (isOn) pill else Modifier, if (isOn) page.onKey else page.quiet,
        style = MaterialTheme.typography.labelMedium,
    )
}
