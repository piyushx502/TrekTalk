package com.trektalk.maps.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.trektalk.maps.R
import com.trektalk.shared.presentation.maps.OfflineMapsEffect
import com.trektalk.shared.presentation.maps.OfflineMapsViewModel

/** Use it on every tab, because a download can fail after the user has left the offline maps. */
@Composable
fun OfflineMapMessages(viewModel: OfflineMapsViewModel, onMessage: (String) -> Unit) {
    val show by rememberUpdatedState(onMessage)
    val downloadFailed by rememberUpdatedState(stringResource(R.string.download_failed))
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                OfflineMapsEffect.DownloadFailed -> show(downloadFailed)
            }
        }
    }
}
