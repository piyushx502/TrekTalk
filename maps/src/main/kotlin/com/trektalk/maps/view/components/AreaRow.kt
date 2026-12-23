package com.trektalk.maps.view.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Key
import com.trektalk.design.components.RulerBar
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.StateLine
import com.trektalk.design.components.StateLook
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Area
import com.trektalk.shared.domain.maps.AreaState

/** One area: its name, what is happening to it, and the one number that matters now. */
@Composable
internal fun AreaRow(area: Area, onResume: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val isRunning = area.state == AreaState.Downloading || area.state == AreaState.WaitingForSignal
    val isPaused = area.state == AreaState.Paused
    Column(modifier.fillMaxWidth().padding(Space.l), Arrangement.spacedBy(Space.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.l), verticalAlignment = Alignment.CenterVertically) {
            About(area, Modifier.weight(1f))
            SignKey(
                if (isRunning) DesignR.drawable.ic_close else DesignR.drawable.ic_delete,
                stringResource(if (isRunning) R.string.stop_named else R.string.delete_named, area.name),
                onDelete,
            )
        }
        if (isRunning || isPaused) DownloadBar(area.percent, isMoving = area.state == AreaState.Downloading)
        if (isPaused) {
            SecondButton(
                stringResource(R.string.resume), onResume, isWide = false,
                description = stringResource(R.string.resume_named, area.name),
            )
        }
    }
}

/** Screen readers get all of it together. */
@Composable
private fun About(area: Area, modifier: Modifier) {
    val name = @Composable { place: Modifier ->
        Column(place, Arrangement.spacedBy(Space.xs)) {
            Text(area.name, style = MaterialTheme.typography.titleLarge)
            StateLine(stringResource(area.state.text), area.state.look)
        }
    }
    val together = modifier.semantics(mergeDescendants = true) { }
    if (LocalDensity.current.fontScale < 1.5f) {
        Row(together, Arrangement.spacedBy(Space.m), Alignment.CenterVertically) {
            name(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) { AreaFigures(area) }
        }
    } else {
        // Beside each other, only one word of the name would fit in a line.
        Column(together, Arrangement.spacedBy(Space.s)) {
            name(Modifier)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                AreaFigures(area, Modifier.alignByBaseline())
            }
        }
    }
}

/** How much is here, while something is missing. Afterwards how much room it takes. */
@Composable
private fun AreaFigures(area: Area, modifier: Modifier = Modifier) {
    if (area.state == AreaState.TooLarge) return
    val size = megabytes(area.bytes)
    val type = MaterialTheme.typography
    if (area.state == AreaState.Complete) {
        Text(smallUnit(size), modifier, style = type.headlineSmall)
    } else {
        Text(stringResource(DesignR.string.percent, area.percent), modifier, style = type.headlineSmall)
        Text(size, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodySmall)
    }
}

/** Small, because there is one in each row. */
@Composable
private fun SignKey(@DrawableRes icon: Int, description: String, onClick: () -> Unit) =
    Key(onClick, Modifier.size(TouchSize.least), description = description, padding = PaddingValues(0.dp)) {
        Icon(painterResource(icon), null, Modifier.size(22.dp))
    }

/** Glides to its new value. Screen readers get the percentage from the number above it. */
@Composable
private fun DownloadBar(percent: Int, isMoving: Boolean) {
    val colors = MaterialTheme.colorScheme
    val progress = animateFloatAsState(
        percent / 100f, ProgressIndicatorDefaults.ProgressAnimationSpec, label = "download",
    )
    RulerBar(
        { progress.value }, steps = 10, longEvery = 5, color = if (isMoving) colors.primary else colors.outline,
        ruler = colors.onSurface,
    )
}

private val AreaState.text: Int
    get() = when (this) {
        AreaState.Downloading -> R.string.area_downloading
        AreaState.WaitingForSignal -> R.string.area_waiting
        AreaState.Paused -> R.string.area_paused
        AreaState.Complete -> R.string.area_complete
        AreaState.TooLarge -> R.string.area_over_limit
    }

/** Only a complete area is full: it can be relied on without signal. */
private val AreaState.look: StateLook
    get() = when (this) {
        AreaState.Complete -> StateLook.Good
        AreaState.TooLarge -> StateLook.Problem
        else -> StateLook.Waiting
    }
