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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.components.FlowRoom
import com.trektalk.design.components.FlowSwap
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
    Column(modifier.fillMaxWidth()) {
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
            About(area, Modifier.fillMaxWidth().padding(top = Space.m))
        }
        val isPaused = area.state == AreaState.Paused
        FlowRoom(isPaused) {
            PillButton(
                // It does nothing any more while it goes.
                stringResource(R.string.resume), { if (isPaused) onResume() },
                Modifier.fillMaxWidth().padding(top = Space.m)
                    .then(if (isPaused) Modifier else Modifier.clearAndSetSemantics { }),
                isQuiet = true,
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
) {
    val page = LocalPageColors.current
    Text(area.name, color = page.content, style = MaterialTheme.typography.titleMedium)
    if (area.state == AreaState.TooLarge) {
        ProblemLine(stringResource(R.string.area_over_limit), Modifier.padding(top = Space.xs))
        return@Column
    }
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 20.sp)
    // If both do not fit in one line, the size goes below.
    FlowRow(Modifier.fillMaxWidth().padding(top = Space.xs), Arrangement.SpaceBetween) {
        // The words change over softly, the percentage at once.
        FlowSwap(area, Modifier.padding(end = Space.s), key = { it.state }) {
            Text(it.stateText(), color = page.quiet, style = style)
        }
        Text(megabytes(area.bytes), color = page.content, style = style)
    }
    FlowRoom(area.state != AreaState.Complete) {
        PillBar(
            area.percent / 100f, Modifier.padding(top = Space.s), isMoving = area.state == AreaState.Downloading,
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
    val isWhole = state == AreaState.Complete
    return if (isWhole) text else stringResource(R.string.maps_area_progress, text, percent)
}
