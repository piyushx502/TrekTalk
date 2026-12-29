package com.trektalk.app.push

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.window.SplashScreen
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

    /** The Trek tab, with the question whether to go on the trek of the squad. Nothing is recorded yet. */
    data class JoinTrek(val roomId: String) : Tap
    data object Squads : Tap
    data object TestAlarm : Tap

    /**
     * From the widget, the notification of a trek or the held icon: the Trek tab, with the SOS button. It only opens
     * the page.
     */
    data object TrekTab : Tap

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
        is Notice.TrekStarts -> Tap.Chat(roomId)
        is Notice.WantsToJoin -> Tap.Details(roomId)
        is Notice.Photos -> Tap.Photos(roomId)
        Notice.General.Message, Notice.General.Request, Notice.General.Trek -> Tap.Squads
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
        is Tap.JoinTrek -> JOIN_TREK to tap.roomId
        Tap.Squads -> "squads" to null
        Tap.TestAlarm -> "test" to null
        Tap.TrekTab -> WIDGET_TREK to null
        Tap.App -> "app" to null
    }
    return Intent(context, MainActivity::class.java).setIdentifier(tag)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_KIND, kind).putExtra(EXTRA_ABOUT, about)
}

private const val JOIN_TREK = "join-trek"

/** For the button Join. It only opens the question. */
fun joinTrekIntent(context: Context, roomId: String): Intent =
    Intent(context, MainActivity::class.java).setIdentifier("$JOIN_TREK $roomId")
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_KIND, JOIN_TREK).putExtra(EXTRA_ABOUT, roomId)

/** For the notification of an SOS without a trek: the page of the own SOS. */
fun ownSosIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setIdentifier("own-sos")
    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    .putExtra(EXTRA_KIND, "own")

/**
 * For what a tapped notification opens: no logo on the way. Android 13 and newer can be told so. Older ones decide by
 * themselves.
 */
fun withoutSplashIcon(): Bundle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return ActivityOptions.makeBasic().setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR).toBundle()
}

private const val WIDGET_TREK = "trek"

/** Also in xml/shortcuts.xml, for the held icon. */
private const val WIDGET_SOS = "sos"

/**
 * For the widget and the notification of a trek. The SOS leads to the same page as Start trek, where the SOS button has
 * to be held.
 */
fun widgetIntent(context: Context, isSos: Boolean): Intent {
    val kind = if (isSos) WIDGET_SOS else WIDGET_TREK
    return Intent(context, MainActivity::class.java).setIdentifier("widget-$kind")
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_KIND, kind)
}

/** Null if the intent does not come from a notification or the widget, or was used before. It only opens a page. */
fun tapOf(intent: Intent): Tap? {
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val about = intent.getStringExtra(EXTRA_ABOUT)
    return when (intent.getStringExtra(EXTRA_KIND)) {
        "alert" -> about?.let(Tap::Alert)
        "own" -> Tap.OwnSos
        "chat" -> about?.let(Tap::Chat)
        "details" -> about?.let(Tap::Details)
        "photos" -> about?.let(Tap::Photos)
        JOIN_TREK -> about?.let(Tap::JoinTrek)
        "squads" -> Tap.Squads
        "test" -> Tap.TestAlarm
        WIDGET_TREK, WIDGET_SOS -> Tap.TrekTab
        else -> null
    }
}
