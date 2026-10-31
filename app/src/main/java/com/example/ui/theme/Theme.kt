package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

private val DarkColorScheme = darkColorScheme(
    primary = AceGreen,
    onPrimary = Color.White,
    primaryContainer = AceGreenDark,
    secondary = AceOrange,
    background = Color(0xFF121815),
    surface = Color(0xFF1E2621),
    onBackground = Color(0xFFF1F5F2),
    onSurface = Color(0xFFF1F5F2)
)

private val LightColorScheme = lightColorScheme(
    primary = AceGreen,
    onPrimary = Color.White,
    primaryContainer = AceGreenLight,
    secondary = AceOrange,
    tertiary = AceCyan,
    background = AceBackground,
    surface = AceSurface,
    surfaceVariant = AceSurfaceVariant,
    onBackground = AceTextDark,
    onSurface = AceTextDark
)

@Composable
fun AceYourExamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // We emphasize the authentic Canva light app look with custom palette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(
                fontFamily = MinecraftFontFamily,
                color = if (darkTheme) Color(0xFFF1F5F2) else AceTextDark
            )
        ) {
            content()
        }
    }
}

// Backward compatibility alias
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    AceYourExamTheme(darkTheme = darkTheme, content = content)
}
