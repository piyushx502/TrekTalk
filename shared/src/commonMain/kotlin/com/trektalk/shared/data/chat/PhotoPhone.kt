package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.chat.FoundPlace
import kotlinx.coroutines.flow.StateFlow

/** Whether the phone is on Wi-Fi or another connection that costs nothing. */
interface PhoneNetwork {
    val isFree: StateFlow<Boolean>
}

/** The gallery of the phone. */
interface PhotoAlbums {
    /** Returns what [has] needs later, or null if it could not be saved, for example without room. */
    suspend fun save(album: String, jpeg: ByteArray, time: Long): String?

    /** False if the user has deleted it from the gallery. */
    suspend fun has(saved: String): Boolean
}

/** Finds out where the phone is, also without a trek. */
interface PlaceFinder {
    sealed interface Result {
        data class Found(val place: FoundPlace) : Result

        /** Nothing newer than a minute was found in time. */
        data object NotFound : Result
        data object NotAllowed : Result
        data object SwitchedOff : Result
    }

    suspend fun find(): Result
}
