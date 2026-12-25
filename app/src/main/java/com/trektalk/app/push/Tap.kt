package com.trektalk.app.push

import android.content.Context
import android.content.Intent
import com.trektalk.app.MainActivity
import com.trektalk.shared.data.push.Notice

/** What a tap on a notification opens. */
sealed interface Tap {
    /** The SOS of somebody else, with the map. */
    data class Alert(val key: String) : Tap
    data object OwnSos : Tap
    data class Chat(val roomId: String) : Tap

    /** With the button to accept somebody. */
    data class Details(val roomId: String) : Tap

    /** The chat, with the question to save its photos. */
    data class Photos(val roomId: String) : Tap
    data object Squads : Tap
    data object TestAlarm : Tap

    /** An SOS that is not known yet appears by itself. */
    data object App : Tap
}

private const val EXTRA_KIND = "tap"
private const val EXTRA_ABOUT = "about"

private val Notice.tap: Tap
    get() = when (this) {
        is Notice.NeedsHelp -> Tap.Alert(key)
        is Notice.OldSos -> Tap.Alert(key)
        is Notice.SosOver -> Tap.Alert(key)
        is Notice.SosSeen, Notice.General.OwnSosNews -> Tap.OwnSos
        is Notice.Messages -> Tap.Chat(roomId)
        is Notice.WantsToJoin -> Tap.Details(roomId)
        is Notice.Photos -> Tap.Photos(roomId)
        Notice.General.Message, Notice.General.Request -> Tap.Squads
        Notice.General.Sos, Notice.General.SosNews -> Tap.App
        Notice.Test -> Tap.TestAlarm
    }

/** Opens the app at the right place. Each notification needs an intent that differs from the others. */
fun Notice.intent(context: Context): Intent {
    val (kind, about) = when (val tap = tap) {
        is Tap.Alert -> "alert" to tap.key
        Tap.OwnSos -> "own" to null
        is Tap.Chat -> "chat" to tap.roomId
        is Tap.Details -> "details" to tap.roomId
        is Tap.Photos -> "photos" to tap.roomId
        Tap.Squads -> "squads" to null
        Tap.TestAlarm -> "test" to null
        Tap.App -> "app" to null
    }
    return Intent(context, MainActivity::class.java).setIdentifier(tag)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_KIND, kind).putExtra(EXTRA_ABOUT, about)
}

/** Null if the intent does not come from a notification, or was used before. Another app can only open a page. */
fun tapOf(intent: Intent): Tap? {
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val about = intent.getStringExtra(EXTRA_ABOUT)
    return when (intent.getStringExtra(EXTRA_KIND)) {
        "alert" -> about?.let(Tap::Alert)
        "own" -> Tap.OwnSos
        "chat" -> about?.let(Tap::Chat)
        "details" -> about?.let(Tap::Details)
        "photos" -> about?.let(Tap::Photos)
        "squads" -> Tap.Squads
        "test" -> Tap.TestAlarm
        else -> null
    }
}
