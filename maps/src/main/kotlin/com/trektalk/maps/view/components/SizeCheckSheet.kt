package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BusyBar
import com.trektalk.design.components.FlowRoom
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.SizeCheck

/** Shows how large the area will be, or why it cannot be downloaded. */
@Composable
internal fun SizeCheckSheet(name: String, check: SizeCheck, onDownload: (Bounds) -> Unit, onCancel: () -> Unit) =
    PageSheet(sizeQuestion(name, check), onCancel) { close ->
        SizeChoice(check, onDownload = { bounds -> close { onDownload(bounds) } }, onCancel = { close { } })
    }

private val SizeCheck.canGoOn: Boolean get() = this is SizeCheck.Ready || this == SizeCheck.Checking

/** Null if there is nothing left to ask. */
@Composable
internal fun sizeQuestion(name: String, check: SizeCheck): String? =
    if (check.canGoOn) stringResource(R.string.download_question, name) else null

/** What stands below the question. */
@Composable
internal fun SizeChoice(check: SizeCheck, onDownload: (Bounds) -> Unit, onCancel: () -> Unit) {
    val ready = check as? SizeCheck.Ready
    val wide = Modifier.fillMaxWidth()
    Column(wide.padding(top = Space.l), Arrangement.spacedBy(Space.s)) {
        SizeResult(check, Modifier.padding(start = Space.xs, end = Space.xs, bottom = Space.l))
        if (check.canGoOn) {
            // Already there during the check. If it came later, it would take the place of Cancel under a finger.
            PillButton(
                stringResource(R.string.download), { ready?.let { onDownload(it.bounds) } }, wide,
                enabled = ready != null,
            )
            PillButton(stringResource(DesignR.string.cancel), onCancel, wide, isQuiet = true)
        } else {
            PillButton(stringResource(DesignR.string.ok), onCancel, wide)
        }
    }
}

@Composable
internal fun SizeResult(check: SizeCheck, modifier: Modifier = Modifier) {
    val onMobileData = stringResource(R.string.on_mobile_data)
    val result = words(check)
    // One text that stays while the answer changes, because screen readers announce only changes.
    val spoken = if ((check as? SizeCheck.Ready)?.onMobileData == true) "$result. $onMobileData" else result
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = spoken
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        // The answer makes way for the question, and the height flows to it.
        FlowSwap(check, key = { it.canGoOn }) { shown ->
            if (shown.canGoOn) {
                WithMap((shown as? SizeCheck.Ready)?.bounds) {
                    FlowSwap(shown, key = { it is SizeCheck.Ready }) {
                        if (it is SizeCheck.Ready) Column { Size(it.bytes) } else Column { Busy(words(it)) }
                    }
                }
            } else {
                ProblemLine(words(shown))
            }
        }
        FlowRoom((check as? SizeCheck.Ready)?.onMobileData == true) {
            ProblemLine(onMobileData, Modifier.padding(top = Space.m))
        }
    }
}

@Composable
private fun words(check: SizeCheck): String = when (check) {
    SizeCheck.Checking -> stringResource(R.string.checking_size)
    is SizeCheck.Ready -> stringResource(R.string.size_figure, megabytes(check.bytes))
    SizeCheck.TooLarge -> stringResource(R.string.area_over_limit)
    SizeCheck.NoStorage -> stringResource(R.string.no_storage)
    SizeCheck.NoConnection -> stringResource(R.string.area_no_connection)
}

/** The map keeps its place during the check, so that nothing jumps when the size is known. */
@Composable
private fun WithMap(bounds: Bounds?, words: @Composable () -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        MapTile(bounds)
        Column(Modifier.weight(1f)) { words() }
    }

@Composable
private fun Size(bytes: Long) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Text(stringResource(R.string.maps_about), color = page.quiet, style = type.labelMedium)
    Text(smallUnit(megabytes(bytes)), color = page.content, style = type.displaySmall)
}

@Composable
private fun Busy(text: String) {
    val page = LocalPageColors.current
    Text(
        text, Modifier.padding(bottom = Space.m), page.content, style = MaterialTheme.typography.bodyLarge,
    )
    // The bar has Material's colours, which are those of the deck.
    MaterialTheme(
        MaterialTheme.colorScheme.copy(primary = page.key, secondaryContainer = page.tile),
        MaterialTheme.motionScheme,
    ) { BusyBar(isBusy = true) }
}
