package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.components.PillBar
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

/** What stands on the card of one area: where it is, its name, and what is happening to it. */
@Composable
internal fun AreaCard(area: Area, onResume: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val isRunning = area.state == AreaState.Downloading || area.state == AreaState.WaitingForSignal
    val sign = @Composable {
        CardSign(
            if (isRunning) DesignR.drawable.ic_close else R.drawable.ic_bin,
            stringResource(if (isRunning) R.string.stop_named else R.string.delete_named, area.name),
            onDelete,
        )
    }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m)) {
        if (LocalDensity.current.fontScale < 1.5f) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MapTile(area.bounds)
                About(area, Modifier.weight(1f).padding(start = 14.dp))
                sign()
            }
        } else {
            // Beside the map, only one word of the name would fit in a line.
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                MapTile(area.bounds)
                sign()
            }
            About(area, Modifier.fillMaxWidth())
        }
        if (area.state == AreaState.Paused) {
            PillButton(
                stringResource(R.string.resume), onResume, Modifier.fillMaxWidth(), isQuiet = true,
                description = stringResource(R.string.resume_named, area.name),
            )
        }
    }
}

/** Screen readers get all of it together. They hear every change but the percentage, which changes all the time. */
@Composable
private fun About(area: Area, modifier: Modifier) = Column(
    modifier.semantics(mergeDescendants = true) {
        if (area.state != AreaState.Downloading) liveRegion = LiveRegionMode.Polite
    },
    Arrangement.spacedBy(Space.xs),
) {
    val page = LocalPageColors.current
    Text(area.name, color = page.content, style = MaterialTheme.typography.titleMedium)
    if (area.state == AreaState.TooLarge) {
        ProblemLine(stringResource(R.string.area_over_limit))
        return@Column
    }
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 20.sp)
    // If both do not fit in one line, the size goes below.
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(area.stateText(), Modifier.padding(end = Space.s), page.quiet, style = style)
        Text(megabytes(area.bytes), color = page.content, style = style)
    }
    if (area.state != AreaState.Complete) {
        PillBar(
            area.percent / 100f, Modifier.padding(top = Space.xs), isMoving = area.state == AreaState.Downloading,
        )
    }
}

/** While something is missing, it also says how much is here. */
@Composable
private fun Area.stateText(): String {
    val text = stringResource(
        when (state) {
            AreaState.Downloading -> R.string.area_downloading
            AreaState.WaitingForSignal -> R.string.area_waiting
            AreaState.Paused -> R.string.area_paused
            AreaState.Complete -> R.string.area_complete
            AreaState.TooLarge -> R.string.area_over_limit
        },
    )
    val isWhole = state == AreaState.Complete || state == AreaState.TooLarge
    return if (isWhole) text else stringResource(R.string.maps_area_progress, text, percent)
}
