package com.trektalk.squad.view.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BusyBar
import com.trektalk.design.components.FlowRoom
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SosOnPage
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.squad.R

/** High enough for the title and the line below it. The SOS button stands in the middle of it, whatever happens. */
internal val HeadHeight = 80.dp

/** What is searched for in the chats. [text] is null while nobody searches. */
internal class ChatSearch(
    val text: String?,
    val onText: (String?) -> Unit,
    /** The keyboard comes with the field, but not when somebody returns to it. */
    val wantsFocus: Boolean = false,
)

/**
 * The SOS button has one place here, with or without a squad and while searching, and is always whole. If it moved
 * while it is held, the SOS would stop. It stays at the top, because a message leaves only that place free. Sheets
 * leave it free too, and the chat has its own at the same place.
 */
@Composable
internal fun SquadHead(
    isOffline: Boolean, isBusy: Boolean, search: ChatSearch, sosButton: @Composable (Modifier) -> Unit,
) = Box(Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
        Arrangement.spacedBy(Space.s), Alignment.Top,
    ) {
        Box(Modifier.weight(1f).heightIn(min = HeadHeight), Alignment.CenterStart) {
            if (search.text == null) {
                ListTitle(isOffline)
            } else {
                Row(Modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
                    PillSign(DesignR.drawable.ic_back, stringResource(DesignR.string.back), { search.onText(null) })
                    SearchField(search.text, search.onText, search.wantsFocus)
                }
            }
        }
        Box(Modifier.height(HeadHeight), Alignment.Center) { SosOnPage { sosButton(Modifier) } }
    }
    BusyBar(isBusy)
}

@Composable
private fun ListTitle(isOffline: Boolean) = Column {
    val style = MaterialTheme.typography.headlineMedium
    Text(
        stringResource(R.string.squad_list_title), Modifier.semantics { heading() }, LocalPageColors.current.content,
        maxLines = 1, softWrap = false, style = style,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = style.fontSize),
    )
    // Always there, so that screen readers notice when the text comes.
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        FlowRoom(isOffline) { ProblemLine(stringResource(R.string.squad_no_connection)) }
    }
}

/** The SOS button of a chat, over its page and at the same place as in the list. [onPlace] is told where that is. */
@Composable
internal fun ChatSos(
    sosButton: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier, onPlace: (LayoutCoordinates) -> Unit = {},
) = Box(
    modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
    Alignment.TopEnd,
) {
    Box(Modifier.height(HeadHeight), Alignment.Center) {
        Box(Modifier.onPlaced(onPlace)) { SosOnPage { sosButton(Modifier) } }
    }
}

/** The name of the squad and who is there. A tap on it goes to [onDetails]. It leaves room for the SOS button. */
@Composable
internal fun ChatHead(
    squad: SquadSummary?, now: () -> Long, onBack: () -> Unit, onDetails: () -> Unit, modifier: Modifier = Modifier,
    /** The name of a squad that this phone is no longer in. It has no details. */
    left: String? = null,
) = Row(
    modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs)
        .heightIn(min = HeadHeight),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    PillSign(DesignR.drawable.ic_back, stringResource(R.string.chat_back), onBack)
    val toDetails = if (left != null) {
        Modifier
    } else {
        Modifier.clickable(
            null, indication = null, onClickLabel = stringResource(R.string.chat_details), role = Role.Button,
            onClick = onDetails,
        )
    }
    Column(
        Modifier.weight(1f).semantics { heading() }.then(toDetails).heightIn(min = TouchSize.least), Arrangement.Center,
    ) {
        if (left != null) {
            Text(
                left, color = page.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
            )
            Text(
                stringResource(R.string.squad_left_line), color = page.quiet, maxLines = if (isTextLarge()) 2 else 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
            )
        } else if (squad != null) {
            Text(
                squad.name(), color = page.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) { ChatStatus(squad, now) }
                Icon(painterResource(R.drawable.ic_chat_open), null, Modifier.size(20.dp), tint = page.quiet)
            }
        }
    }
    Spacer(Modifier.width(TouchSize.sos))
}

@Composable
private fun ChatStatus(squad: SquadSummary, now: () -> Long) {
    val text = when (squad.link) {
        LinkState.Connected -> onlineText(squad, now())
        LinkState.Connecting -> stringResource(R.string.squad_connecting)
        LinkState.NoConnection -> stringResource(R.string.squad_no_connection)
        LinkState.SquadGone -> stringResource(R.string.squad_no_longer_exists)
        // The page closes in a moment.
        LinkState.Removed -> peopleText(squad.people)
    }
    if (squad.link == LinkState.NoConnection || squad.link == LinkState.SquadGone) {
        ProblemLine(text)
    } else {
        Text(
            text, color = LocalPageColors.current.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
