package com.trektalk.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Follows the phone, unless the user has chosen [isDark]. */
@Composable
fun TrekTalkTheme(isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalDeckColors provides if (isDark) DarkDeck else LightDeck,
        LocalBarColors provides if (isDark) DarkBar else LightBar,
        LocalPageColors provides if (isDark) DarkPage else LightPage,
    ) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            motionScheme = MotionScheme.standard(),
            shapes = TrekTalkShapes,
            typography = TrekTalkTypography,
            content = content,
        )
    }
}
