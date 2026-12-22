package com.trektalk.maps.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.maps.R
import com.trektalk.maps.view.util.megabytes
import com.trektalk.shared.domain.maps.Bounds
import com.trektalk.shared.domain.maps.SizeCheck

/** Shows how large the area will be, or why it cannot be downloaded. */
@Composable
internal fun SizeCheckDialog(name: String, check: SizeCheck, onDownload: (Bounds) -> Unit, onCancel: () -> Unit) {
    val ready = check as? SizeCheck.Ready
    AlertDialog(
        onDismissRequest = onCancel,
        title = ready?.let { { Text(stringResource(R.string.download_question, name)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.Start) {
                when (check) {
                    SizeCheck.Checking -> {
                        Text(stringResource(R.string.checking_size))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    is SizeCheck.Ready -> {
                        Text(stringResource(R.string.expected_size, megabytes(check.bytes)))
                        if (check.onMobileData) {
                            Text(stringResource(R.string.on_mobile_data), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    SizeCheck.TooLarge -> Text(stringResource(R.string.area_over_limit))
                    SizeCheck.NoStorage -> Text(stringResource(R.string.no_storage))
                    SizeCheck.NoConnection -> Text(stringResource(R.string.area_no_connection))
                }
            }
        },
        confirmButton = {
            if (ready != null) {
                TextButton(onClick = { onDownload(ready.bounds) }) { Text(stringResource(R.string.download)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                val canGoOn = ready != null || check == SizeCheck.Checking
                Text(
                    stringResource(if (canGoOn) DesignR.string.cancel else DesignR.string.ok),
                    textAlign = TextAlign.End,
                )
            }
        },
    )
}
