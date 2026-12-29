package com.trektalk.shared.data.push

import com.trektalk.shared.domain.message.SOS_FRESH_SECONDS
import kotlinx.coroutines.flow.StateFlow

/** What our server does for notifications. The functions are missing until the owner has run their file. */
interface PushServer {
    /** Grows each time this phone had to sign in as a new user, who has no address yet. */
    val newUsers: StateFlow<Int>

    /** The server needs the [muted] squads only to send no signal for their messages. */
    suspend fun setPushAddress(address: String, muted: List<String>)
    suspend fun deletePushAddress()

    /** Sends a signal to this phone only. */
    suspend fun sendTestAlarm()
}

/** Whether this phone and this build can get signals at all. */
enum class PushService {
    Ready,
    NoGoogle,

    /** Built without the Firebase file. */
    NotSetUp,
}

/** What only the phone can do. Nothing here may contact Google except [register] and [unregister]. */
interface PushPhone {
    val service: PushService

    /** Android lets the app show notifications. */
    fun isAllowed(): Boolean

    /** SOS is not switched off in Android's settings for this app. */
    fun isSosOn(): Boolean

    /** Returns the address at which Google finds this phone. */
    suspend fun register(): String
    suspend fun unregister()
}

/** The kinds are fixed together with the server. */
enum class PushKind(val code: String) {
    Sos("sos"),

    /** Somebody has seen an SOS, or it is over. */
    SosNews("sos_news"),
    Message("message"),
    Request("request"),

    /** Somebody has started a trek with a squad. */
    Trek("trek"),
    Test("test"),
}

/** "Look now". It says nothing about who or what. [at] is when the server stored the reason, in Unix seconds. */
data class PushSignal(val kind: PushKind, val at: Long) {
    fun isOld(now: Long): Boolean = now - at > SOS_FRESH_SECONDS

    companion object {
        /** Null if a newer server sends something that this version does not know. */
        fun of(data: Map<String, String>): PushSignal? {
            val kind = PushKind.entries.find { it.code == data["kind"] } ?: return null
            return PushSignal(kind, data["at"]?.toLongOrNull() ?: return null)
        }
    }
}
