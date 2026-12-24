package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BusyBar
import com.trektalk.design.components.PillSign
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SosOnPage
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.squad.R

/** High enough for the title and the line below it. The SOS button stands in the middle of it, whatever happens. */
private val HeadHeight = 80.dp

/**
 * The SOS button has one place here, with or without a squad, and is always whole. If it moved while it is held, the
 * SOS would stop. It stays at the top, because a message leaves only that place free. Sheets leave it free too.
 */
@Composable
internal fun SquadHead(
    isOffline: Boolean, isBusy: Boolean, onAdd: (() -> Unit)?, sosButton: @Composable (Modifier) -> Unit,
) = Box(Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()) {
    val page = LocalPageColors.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
        Arrangement.spacedBy(Space.s), Alignment.Top,
    ) {
        Column(Modifier.weight(1f).heightIn(min = HeadHeight), Arrangement.Center) {
            val style = MaterialTheme.typography.headlineMedium
            Text(
                stringResource(DesignR.string.squad), Modifier.semantics { heading() }, page.content,
                maxLines = 1, softWrap = false, style = style,
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = style.fontSize),
            )
            // Always there, so that screen readers notice when the text comes.
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (isOffline) ProblemLine(stringResource(R.string.squad_no_connection))
            }
        }
        if (onAdd != null) {
            Box(Modifier.height(HeadHeight), Alignment.Center) {
                PillSign(DesignR.drawable.ic_add, stringResource(R.string.squad_add), onAdd)
            }
        }
        Box(Modifier.height(HeadHeight), Alignment.Center) { SosOnPage { sosButton(Modifier) } }
    }
    BusyBar(isBusy)
}
