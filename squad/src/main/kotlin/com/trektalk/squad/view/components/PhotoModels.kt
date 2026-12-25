package com.trektalk.squad.view.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.PhotoAlbums
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.data.push.PhotoWarningState
import com.trektalk.shared.presentation.chat.PlaceViewModel
import com.trektalk.shared.presentation.chat.SavePhotosViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import org.koin.core.Koin
import org.koin.mp.KoinPlatformTools

/** Null in a test or a picture. Then a page has nothing to save to and no place, and works without them. */
private fun koin(): Koin? = KoinPlatformTools.defaultContext().getOrNull()

@Composable
internal fun savePhotosViewModel(): SavePhotosViewModel = viewModel {
    val koin = koin()
    SavePhotosViewModel(
        koin?.getOrNull<Chats>(), koin?.getOrNull<PhotoAlbums>(), koin?.getOrNull<CoroutineScope>() ?: MainScope(),
    )
}

@Composable
internal fun placeViewModel(): PlaceViewModel = viewModel { PlaceViewModel(koin()?.getOrNull<PlaceFinder>()) }

internal fun placeFinder(): PlaceFinder? = koin()?.getOrNull()

/** Whether a notification says that photos are deleted soon. Otherwise the chat has to say it. */
internal fun isPhotoWarningOn(context: Context): Boolean = koin()?.getOrNull<PhotoWarningState>()?.isOn()
    ?: NotificationManagerCompat.from(context).areNotificationsEnabled()
