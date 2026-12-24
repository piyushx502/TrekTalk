package com.trektalk.shared.domain.maps

enum class AreaState { Downloading, WaitingForSignal, Paused, Complete, TooLarge }

/** An area of the map that works without signal. */
data class Area(
    val id: Long, val name: String, val state: AreaState, val percent: Int, val bytes: Long,
    /** Where it is, or null if that is not known. */
    val bounds: Bounds? = null,
)

/** The answer to: can this area be downloaded? */
sealed interface SizeCheck {
    data object Checking : SizeCheck
    data class Ready(val bounds: Bounds, val bytes: Long, val onMobileData: Boolean) : SizeCheck
    data object TooLarge : SizeCheck
    data object NoStorage : SizeCheck
    data object NoConnection : SizeCheck
}
