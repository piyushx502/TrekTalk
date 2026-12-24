package com.trektalk.sos.view.util

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** White clock and battery icons for as long as SOS red lies behind them. Dark ones are hard to see on it. */
@Composable
internal fun WhiteStatusIcons() {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    val isLight = !androidx.compose.foundation.isSystemInDarkTheme()
    DisposableEffect(window, isLight) {
        val bars = WindowCompat.getInsetsController(window, view)
        val wasDark = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = wasDark }
    }
}

/** For a dialog that fills the screen: icons that are seen on it, and it is there at once, without fading in. */
@Composable
internal fun SosDialogWindow(hasDarkIcons: Boolean) {
    val view = LocalView.current
    val window: Window = (view.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window, hasDarkIcons) {
        window.setWindowAnimations(0)
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = hasDarkIcons
            isAppearanceLightNavigationBars = hasDarkIcons
        }
        onDispose { } // The window ends together with the dialog.
    }
}
