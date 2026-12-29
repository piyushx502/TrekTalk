package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.squad.MAX_PICTURE_BYTES
import com.trektalk.shared.storage.LocalSettings
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** This phone's picture. It is the same in all squads, and there without any squad. */
class OwnPicture(private val settings: LocalSettings) {
    private val mutable = MutableStateFlow(read())
    val bytes: StateFlow<ByteArray?> = mutable.asStateFlow()

    /** Null removes it. One that is too large for the server is not taken. */
    fun set(picture: ByteArray?) {
        if (picture != null && picture.size !in 1..MAX_PICTURE_BYTES) return
        settings.setText("ownPicture", picture?.let { Base64.encode(it) }, safely = true)
        mutable.value = picture
    }

    private fun read(): ByteArray? = settings.text("ownPicture")?.let {
        try {
            Base64.decode(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
