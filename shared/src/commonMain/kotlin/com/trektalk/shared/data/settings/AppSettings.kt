package com.trektalk.shared.data.settings

import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.LocalSettings
import kotlinx.coroutines.flow.*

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

    private val mutableTutorialSeen = MutableStateFlow(settings.flag(TUTORIAL_SEEN))

    /** Whether the user has finished or skipped the tutorial, or already used the app before it existed. */
    val tutorialSeen: StateFlow<Boolean> = mutableTutorialSeen.asStateFlow()

    /** True once this phone was confirmed new and the user has not finished or skipped the tutorial yet. */
    val tutorialPending: Boolean get() = settings.flag(TUTORIAL_PENDING)

    fun setPhotoLoading(loading: PhotoLoading) = mutablePhotoLoading.save(PHOTO_LOADING, loading)
    fun setUsualMode(mode: TrackingMode?) {
        settings.setText(USUAL_MODE, mode?.name)
        mutableUsualMode.value = mode
    }
    fun setAppearance(appearance: Appearance) = mutableAppearance.save(APPEARANCE, appearance)
    fun setTutorialSeen() {
        settings.setFlag(TUTORIAL_SEEN, true)
        mutableTutorialSeen.value = true
        setTutorialPending(false)
    }
    fun setTutorialPending(pending: Boolean) = settings.setFlag(TUTORIAL_PENDING, pending)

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
        const val TUTORIAL_SEEN = "tutorialSeen"
        const val TUTORIAL_PENDING = "tutorialPending"
    }
}
