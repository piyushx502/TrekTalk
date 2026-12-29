package com.trektalk.shared.domain.squad

/** The names are also used by the server. */
enum class Role {
    Creator,
    Admin,
    Member,
    ;

    /** May accept and decline requests and remove members. */
    val isInCharge: Boolean get() = this != Member

    companion object {
        /** An unknown role gets no extra buttons. */
        fun of(name: String): Role = entries.find {
            it.name.equals(name, ignoreCase = true)
        } ?: Member
    }
}

/**
 * Another member of the squad. [userId] is the server's ID and [senderId] the one in messages.
 * [lastSeen] is when this phone last heard from them, in Unix seconds. Null means never.
 */
data class Member(
    val roomId: String,
    val userId: String,
    val senderId: Long,
    val name: String,
    val role: Role,
    val batteryPercent: Int? = null,
    val lastSeen: Long? = null,
    val picture: Portrait? = null,
)
