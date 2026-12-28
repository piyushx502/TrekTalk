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
    private val mutableUsualMode =
        MutableStateFlow(TrackingMode.entries.find { it.name == settings.text(USUAL_MODE) })

    /** What a new trek starts with, or null to ask every time. An SOS does not use it. */
    val usualMode: StateFlow<TrackingMode?> = mutableUsualMode.asStateFlow()

    private val mutableAppearance = saved(APPEARANCE, Appearance.LikePhone)
    val appearance: StateFlow<Appearance> = mutableAppearance.asStateFlow()

    private val mutablePhotoLoading = saved(PHOTO_LOADING, PhotoLoading.Always)
    val photoLoading: StateFlow<PhotoLoading> = mutablePhotoLoading.asStateFlow()

    fun setPhotoLoading(loading: PhotoLoading) = mutablePhotoLoading.save(PHOTO_LOADING, loading)
    fun setUsualMode(mode: TrackingMode?) {
        settings.setText(USUAL_MODE, mode?.name)
        mutableUsualMode.value = mode
    }
    fun setAppearance(appearance: Appearance) = mutableAppearance.save(APPEARANCE, appearance)

    private inline fun <reified E : Enum<E>> saved(key: String, usual: E) =
        MutableStateFlow(enumValues<E>().find { it.name == settings.text(key) } ?: usual)

    private fun <E : Enum<E>> MutableStateFlow<E>.save(key: String, chosen: E) {
        settings.setText(key, chosen.name)
        value = chosen
    }

    private companion object {
        const val USUAL_MODE = "usualMode"
        const val APPEARANCE = "appearance"
        const val PHOTO_LOADING = "photoLoading"
    }
}
