package com.trektalk.sos.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.SosEdge
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.R
import com.trektalk.sos.view.util.Reach
import com.trektalk.sos.view.util.WhiteStatusIcons
import com.trektalk.sos.view.util.hasIt
import com.trektalk.sos.view.util.reach

/** What the bars say. The state itself changes every second, because it has a clock. */
internal data class SosLines(val own: OwnLine?, val others: List<OtherLine>)

internal data class OwnLine(
    val reach: Reach, val answers: List<SosAnswer> = emptyList(), val sent: Int = 0, val squads: Int = 0,
    val text: TextStatus = TextStatus.ByHand,
)

internal data class OtherLine(val alert: SosAlert, val isOld: Boolean, val mayClose: Boolean)

internal fun SosState.toLines() = SosLines(
    own = own?.let { OwnLine(it.reach, answers, it.squads.count { squad -> squad.hasIt }, it.squads.size, text) },
    others = reminders.map { OtherLine(it, isOld(it), mayClose(it)) },
)

/** Reminders at the top of every tab for as long as an SOS matters. */
@Composable
fun SosBars(viewModel: SosViewModel) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    val lines by remember(state) { derivedStateOf { state.value.toLines() } }
    SosBars(lines, onOpenOwn = viewModel::openOwn, onOpen = viewModel::open, onClose = viewModel::close)
}

/**
 * Without an SOS there is nothing at all, so that the screens below keep the place under the clock. While a finger
 * holds an SOS button nothing changes: a bar that comes, grows or goes would move the button away from the finger.
 */
@Composable
internal fun SosBars(
    newest: SosLines,
    onOpenOwn: () -> Unit,
    onOpen: (SosAlert) -> Unit,
    onClose: (SosAlert) -> Unit,
) {
    val lines = keptDuringSos(newest)
    if (lines.own == null && lines.others.isEmpty()) return
    WhiteStatusIcons()
    // Many of them must not push the screen below out of sight.
    val most = (LocalWindowInfo.current.containerDpSize.height * 0.4f).coerceAtLeast(TouchSize.button)
    Surface(color = SosRed, contentColor = Color.White) {
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ).heightIn(max = most).scrollsVisibly(Color.White),
        ) {
            lines.own?.let { Bar(ownText(it), BarLook.Active, onOpenOwn) }
            lines.others.forEachIndexed { index, line ->
                key(line.alert.key) {
                    if (index > 0 || lines.own != null) WhiteRule()
                    Bar(
                        otherText(line), lookOf(line),
                        onOpen = { onOpen(line.alert) },
                        onClose = if (line.mayClose) ({ onClose(line.alert) }) else null,
                    )
                }
            }
        }
    }
}

private fun lookOf(line: OtherLine) = when {
    line.alert.endedAt != null -> BarLook.Over
    line.isOld -> BarLook.Old
    else -> BarLook.Active
}

/** Between two bars, as wide as both. */
@Composable
private fun WhiteRule() = Box(Modifier.fillMaxWidth().height(Line.strong).background(Color.White))

@Composable
private fun ownText(line: OwnLine): String {
    val someone = stringResource(DesignR.string.someone)
    val status = when (line.reach) {
        Reach.OnlyContact ->
            if (line.text == TextStatus.ByHand) stringResource(R.string.only_contact_short) else textWords(line.text)

        Reach.NoSquad ->
            if (line.text == TextStatus.ByHand) stringResource(R.string.sos_no_squad_short) else textWords(line.text)

        Reach.NotSent -> stringResource(R.string.sos_not_sent)

        Reach.Partly -> {
            val sent = stringResource(R.string.sent_to_some, line.sent, line.squads)
            if (line.answers.isEmpty()) sent else "$sent. ${seenBy(line.answers)}"
        }

        Reach.Sent -> when {
            line.answers.isEmpty() -> stringResource(R.string.sos_sent)
            line.answers.size == 1 -> stringResource(R.string.has_seen_it, line.answers.first().name ?: someone)
            else -> seenBy(line.answers)
        }
    }
    return stringResource(R.string.own_sos_bar, status)
}

@Composable
private fun otherText(line: OtherLine): String {
    val name = line.alert.name ?: stringResource(DesignR.string.someone)
    return when {
        line.alert.endedAt != null -> stringResource(R.string.is_safe, name)
        line.isOld -> stringResource(R.string.old_sos, name)
        else -> stringResource(DesignR.string.needs_help, name)
    }
}

/** A touch anywhere opens it, except on Close, which is there only if it may be closed. */
@Composable
private fun Bar(text: String, look: BarLook, onOpen: () -> Unit, onClose: (() -> Unit)? = null) = Row(
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier.weight(1f)
            .clickable(onClickLabel = stringResource(R.string.open), role = Role.Button, onClick = onOpen)
            .heightIn(min = TouchSize.button).padding(horizontal = Space.l, vertical = Space.s),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Sign(look)
        Text(
            text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
        )
        if (onClose == null) Icon(painterResource(DesignR.drawable.ic_chevron), null)
    }
    if (onClose != null) {
        SosKey(
            stringResource(DesignR.string.close), onClose,
            Modifier.width(IntrinsicSize.Max).padding(end = Space.l, top = Space.s, bottom = Space.s),
        )
    }
}

private enum class BarLook { Active, Old, Over }

/** Filled as long as somebody may need help now, otherwise only a frame. The text says it too. */
@Composable
private fun Sign(look: BarLook) {
    val isActive = look == BarLook.Active
    Box(
        Modifier.size(36.dp).then(
            if (isActive) Modifier.background(Color.White) else Modifier.border(Line.strong, Color.White),
        ),
        Alignment.Center,
    ) {
        val icon = if (look == BarLook.Over) DesignR.drawable.ic_check else DesignR.drawable.ic_warning
        Icon(painterResource(icon), null, tint = if (isActive) SosEdge else Color.White)
    }
}
