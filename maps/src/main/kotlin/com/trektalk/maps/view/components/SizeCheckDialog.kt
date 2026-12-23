package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BusyBar
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.Notice
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.TrekTalkDialog
import com.trektalk.design.components.smallUnit
import com.trektalk.design.theme.Space
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.SizeCheck

/** Shows how large the area will be, or why it cannot be downloaded. */
@Composable
internal fun SizeCheckDialog(name: String, check: SizeCheck, onDownload: (Bounds) -> Unit, onCancel: () -> Unit) {
    val ready = check as? SizeCheck.Ready
    val canGoOn = ready != null || check == SizeCheck.Checking
    TrekTalkDialog(
        onDismiss = onCancel,
        title = if (canGoOn) stringResource(R.string.download_question, name) else null,
        confirm = {
            if (canGoOn) {
                // Already there during the check. If it came later, it would take the place of Cancel under a finger.
                MainButton(
                    stringResource(R.string.download), onClick = { ready?.let { onDownload(it.bounds) } },
                    enabled = ready != null, isWide = false,
                )
            } else {
                MainButton(stringResource(DesignR.string.ok), onCancel, isWide = false)
            }
        },
        dismiss = {
            if (canGoOn) SecondButton(stringResource(DesignR.string.cancel), onCancel, isWide = false)
        },
    ) { SizeResult(check) }
}

@Composable
internal fun SizeResult(check: SizeCheck) {
    val onMobileData = stringResource(R.string.on_mobile_data)
    val result = when (check) {
        SizeCheck.Checking -> stringResource(R.string.checking_size)
        is SizeCheck.Ready -> stringResource(R.string.size_figure, megabytes(check.bytes))
        SizeCheck.TooLarge -> stringResource(R.string.area_over_limit)
        SizeCheck.NoStorage -> stringResource(R.string.no_storage)
        SizeCheck.NoConnection -> stringResource(R.string.area_no_connection)
    }
    // One text that stays while the answer changes, because screen readers announce only changes.
    val spoken = if ((check as? SizeCheck.Ready)?.onMobileData == true) "$result. $onMobileData" else result
    Column(
        Modifier.clearAndSetSemantics {
            contentDescription = spoken
            liveRegion = LiveRegionMode.Polite
        },
        Arrangement.spacedBy(Space.m),
    ) {
        when (check) {
            is SizeCheck.Ready -> {
                Text(smallUnit(result), style = MaterialTheme.typography.displaySmall)
                if (check.onMobileData) Notice(onMobileData, isProblem = true)
            }

            SizeCheck.Checking -> {
                Text(result, style = MaterialTheme.typography.bodyLarge)
                BusyBar(isBusy = true)
            }

            else -> Notice(result, isProblem = true)
        }
    }
}
