package com.trektalk.app.view.components

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import com.trektalk.design.theme.LocalPageColors

/** Behind the buttons of old phones, as Android does it by itself. */
private val LightScrim = AndroidColor.argb(0xe6, 0xff, 0xff, 0xff)
private val DarkScrim = AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)

/** The signs in the bars of the phone must be seen on the page, whatever the phone itself uses. */
@Composable
internal fun PhoneBars(isDark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    // At once, or it would undo what a page has chosen for itself.
    DisposableEffect(activity, isDark) {
        activity.enableEdgeToEdge(
            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { isDark },
            SystemBarStyle.auto(LightScrim, DarkScrim) { isDark },
        )
        onDispose { }
    }
}

@Composable
internal fun isDarkPage(): Boolean = LocalPageColors.current.ground.luminance() < 0.5f

/**
 * The map is light in dark mode too, so the clock over it must be dark. In light mode that is so on every page, and a
 * red SOS bar cares for itself. When that goes it puts back what was there before it came, but another page may be open
 * by then. So this must stand after the bar, and decides anew.
 */
@Composable
internal fun ClockOverMap(isOverMap: Boolean, hasRedBar: Boolean) {
    val window = LocalActivity.current?.window ?: return
    if (!isDarkPage()) return
    DisposableEffect(window, isOverMap, hasRedBar) {
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = isOverMap
        onDispose { }
    }
}
