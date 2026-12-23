package com.trektalk.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun TrekTalkTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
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
