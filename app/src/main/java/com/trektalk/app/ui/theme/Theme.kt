package com.trektalk.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B45),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F0CC),
    onPrimaryContainer = Color(0xFF00210F),
    secondaryContainer = Color(0xFFD3E8D8),
    onSecondaryContainer = Color(0xFF0D1F14),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD6AC),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005230),
    onPrimaryContainer = Color(0xFFB9F0CC),
    secondaryContainer = Color(0xFF364B3D),
    onSecondaryContainer = Color(0xFFD3E8D8),
)

@Composable
fun TrekTalkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
