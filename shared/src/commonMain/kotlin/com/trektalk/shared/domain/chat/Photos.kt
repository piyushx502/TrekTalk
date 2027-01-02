package com.trektalk.shared.domain.chat

import com.trektalk.shared.domain.message.MessageId

/** A photo that is ready to be sent: small, and without the place and other hidden facts. */
class OutgoingPhoto(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
    /** The user has it in the gallery already, so nobody needs to offer to save it. */
    val isFromGallery: Boolean,
)

/**
 * What became of some photos. [refused] are the indexes of those that are not sent: too many, too large, or not a JPEG
 * of the given size. All of them if the phone is not in the squad any more.
 */
data class PhotosSent(val refused: List<Int>, val isInSquad: Boolean = true)

/** [TooOld] means that the place must be looked for again. Only [Sent] has sent anything. */
enum class PlaceSent { Sent, TooOld, NotInSquad, NotSaved }

/** If it [isHere], Chats.photo has it. Not all at once, because hundreds of them are too much for the memory. */
data class PhotoToSave(val id: MessageId, val time: Long, val isHere: Boolean)

/** Photos in one squad that are deleted soon and that nobody has saved on this phone. */
data class ExpiringPhotos(
    val roomId: String,
    val count: Int,
    /** When the first of them is deleted. */
    val deleteAt: Long,
    /** How many of them are deleted today already. The others follow tomorrow. */
    val today: Int = 0,
)

/** The chat of a squad that this phone was removed from. It can be read until the user chooses. */
data class LeftChat(val roomId: String, val title: String, val photos: Int)

/** Where this phone is now. [time] is in Unix seconds, and [accuracy] in metres. */
data class FoundPlace(val latitude: Double, val longitude: Double, val accuracy: Float?, val time: Long)
