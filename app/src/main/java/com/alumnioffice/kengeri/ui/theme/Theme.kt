package com.alumnioffice.kengeri.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Neutral placeholder palette (navy + gold). Replace with your office's approved colours.
val Navy = Color(0xFF1F3A5F)
val Gold = Color(0xFFB8892B)

private val Light = lightColorScheme(
    primary = Navy, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3F5), onPrimaryContainer = Color(0xFF0B1F36),
    secondary = Gold, onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E7C4), onSecondaryContainer = Color(0xFF3A2A00),
    background = Color(0xFFF8F9FC), surface = Color(0xFFF8F9FC),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA9C7EE), onPrimary = Color(0xFF0B2442),
    primaryContainer = Color(0xFF2B4A72), onPrimaryContainer = Color(0xFFD6E3F5),
    secondary = Color(0xFFE6C06A), onSecondary = Color(0xFF3A2A00),
    secondaryContainer = Color(0xFF574100), onSecondaryContainer = Color(0xFFF6E7C4),
)

@Composable
fun AlumniTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
