package com.trektalk.shared.data.settings

import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.storage.LocalSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Appearance { LikePhone, Light, Dark }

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
    }
}
