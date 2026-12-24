package com.trektalk.shared.data.chat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which chat the user is looking at. What arrives there needs no notification. */
class OpenChat {
    private val mutableRoomId = MutableStateFlow<String?>(null)
    val roomId: StateFlow<String?> = mutableRoomId.asStateFlow()

    fun shown(roomId: String) {
        mutableRoomId.value = roomId
    }

    /** The next chat may already be on the screen when the last one goes. */
    fun left(roomId: String) = mutableRoomId.update { if (it == roomId) null else it }
}
