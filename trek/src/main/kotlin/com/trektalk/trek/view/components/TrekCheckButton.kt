package com.trektalk.trek.view.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.trektalk.trek.R

/** Shown before a trek, with the number of things to fix. */
@Composable
fun TrekCheckButton(onClick: () -> Unit) {
    val open = rememberChecks().count { !it.isReady }
    TextButton(onClick = onClick) {
        if (open == 0) {
            Text(stringResource(R.string.trek_check_ready))
        } else {
            Text(stringResource(R.string.trek_check_open, open), color = MaterialTheme.colorScheme.error)
        }
    }
}
