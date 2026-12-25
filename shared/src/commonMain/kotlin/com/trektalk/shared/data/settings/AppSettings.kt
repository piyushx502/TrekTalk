package com.trektalk.shared.data.settings

import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.LocalSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Appearance { LikePhone, Light, Dark }

/** When photos in the chats are loaded. The names are saved. */
enum class PhotoLoading { Always, OnlyWifi, AfterTap }

/** What the user has chosen for the whole app. It stays on this phone. */
class AppSettings(private val settings: LocalSettings) {
    private val mutableUsualMode = MutableStateFlow(
        TrackingMode.entries.find { it.name == settings.text(USUAL_MODE) } ?: TrackingMode.Endurance,
    )

    /** What a new trek starts with. An SOS does not ask for it. */
    val usualMode: StateFlow<TrackingMode> = mutableUsualMode.asStateFlow()

    private val mutableAppearance = MutableStateFlow(
        Appearance.entries.find { it.name == settings.text(APPEARANCE) } ?: Appearance.LikePhone,
    )
    val appearance: StateFlow<Appearance> = mutableAppearance.asStateFlow()

    private val mutablePhotoLoading = MutableStateFlow(
        PhotoLoading.entries.find { it.name == settings.text(PHOTO_LOADING) } ?: PhotoLoading.Always,
    )
    val photoLoading: StateFlow<PhotoLoading> = mutablePhotoLoading.asStateFlow()

    fun setPhotoLoading(loading: PhotoLoading) {
        settings.setText(PHOTO_LOADING, loading.name)
        mutablePhotoLoading.value = loading
    }

    fun setUsualMode(mode: TrackingMode) {
        settings.setText(USUAL_MODE, mode.name)
        mutableUsualMode.value = mode
    }

    fun setAppearance(appearance: Appearance) {
        settings.setText(APPEARANCE, appearance.name)
        mutableAppearance.value = appearance
    }

    private companion object {
        const val USUAL_MODE = "usualMode"
        const val APPEARANCE = "appearance"
        const val PHOTO_LOADING = "photoLoading"
    }
}
