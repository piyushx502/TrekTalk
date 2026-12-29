package com.trektalk.shared.data.push

/** What a notification says. The app turns it into words. Two with the same [tag] replace each other. */
sealed interface Notice {
    val tag: String

    /** The squad it is about, if the phone knows it. */
    val roomId: String? get() = null

    /** The [name] is null if this phone does not know the person, and the [squad] if it has no name. */
    data class NeedsHelp(val key: String, override val roomId: String, val name: String?, val squad: String?) : Notice {
        override val tag get() = SOS + key
    }

    data class OldSos(val key: String, override val roomId: String, val name: String?, val squad: String?) : Notice {
        override val tag get() = SOS + key
    }

    data class SosOver(val key: String, override val roomId: String, val name: String?) : Notice {
        override val tag get() = SOS + key
    }

    /** Somebody has seen this phone's own SOS. */
    data class SosSeen(val key: String, val name: String?) : Notice {
        override val tag get() = SEEN + key
    }

    data class Messages(
        override val roomId: String, val squad: String?, val count: Int,
        /** Each person once. Null stands for somebody this phone does not know. */
        val names: List<String?>,
        val kind: Kind,
    ) : Notice {
        override val tag get() = MESSAGES + roomId

        /** What all of them are. */
        enum class Kind {
            /** Texts, or of different kinds. */
            Any,
            Voice,
            Photo,
            Place,
        }
    }

    /** Photos in the chat that are not saved and are deleted soon. */
    data class Photos(
        override val roomId: String, val squad: String?, val count: Int, val until: Until,
    ) : Notice {
        override val tag get() = PHOTOS + roomId

        enum class Until {
            Today,

            /** Some today and the others tomorrow. */
            ByTomorrow,
            Tomorrow,
        }
    }

    data class WantsToJoin(
        override val roomId: String, val requestId: String, val name: String, val squad: String?,
    ) : Notice {
        override val tag get() = "$REQUEST$roomId $requestId"
    }

    /** Somebody has started a trek with a squad. With [isAsked], this person was asked to come. */
    data class TrekStarts(
        override val roomId: String, val squad: String?, val name: String?, val isAsked: Boolean,
    ) : Notice {
        override val tag get() = TREK + roomId
    }

    /** What is known before the phone has fetched anything. */
    enum class General : Notice {
        Sos,
        Message,
        Request,
        Trek,
        OwnSosNews,

        /** Somebody else is safe, or a phone does not know what else it can be. */
        SosNews,
        ;

        override val tag get() = "general $name"
    }

    data object Test : Notice {
        override val tag get() = "test"
    }

    companion object {
        const val SOS = "sos "
        const val SEEN = "seen "
        const val MESSAGES = "messages "
        const val REQUEST = "request "
        const val PHOTOS = "photos "
        const val TREK = "trek "
    }
}

enum class Manner {
    /** Android itself plays the alarm, because the app may be stopped at any moment. Only for an SOS and its test. */
    Alarm,

    /** Appears at the top of the screen. Messages and requests make their sound. */
    Normal,

    /** Only in the list of notifications. */
    Quiet,
}

/** Where notifications are shown. */
interface NoticeBoard {
    /** The tags of everything that is shown now, also by an earlier start of the app. */
    fun shown(): Set<String>
    fun show(notice: Notice, manner: Manner)
    fun remove(tag: String)
}

/** Makes the noise of an SOS. */
interface Siren {
    fun ring(on: Boolean)

    /**
     * Keeps a closed app running for the alarm, with [first] as its notification. Returns false if Android does not
     * allow that now.
     */
    fun hold(first: Notice): Boolean
    fun letGo()
}
