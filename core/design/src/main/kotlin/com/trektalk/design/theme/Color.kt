package com.trektalk.design.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Everything about an SOS has this colour, in light and dark mode. */
val SosRed = Color(0xFFB3261E)

internal val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B45),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F0CC),
    onPrimaryContainer = Color(0xFF00210F),
    secondaryContainer = Color(0xFFD3E8D8),
    onSecondaryContainer = Color(0xFF0D1F14),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD6AC),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005230),
    onPrimaryContainer = Color(0xFFB9F0CC),
    secondaryContainer = Color(0xFF364B3D),
    onSecondaryContainer = Color(0xFFD3E8D8),
)
