package com.example.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

private val LightColorScheme = lightColorScheme(
    primary = AceGreen,
    onPrimary = Color.White,
    primaryContainer = AceGreenLight,
    onPrimaryContainer = AceGreenDark,
    secondary = AceOrange,
    onSecondary = Color.White,
    tertiary = AceCyan,
    background = AceBackground,
    surface = AceSurface,
    surfaceVariant = AceSurfaceVariant,
    surfaceContainerLowest = AceSurface,
    surfaceContainerLow = AceBackground,
    surfaceContainer = AceSurface,
    surfaceContainerHigh = AceSurface,
    surfaceContainerHighest = AceSurfaceVariant,
    onBackground = AceTextDark,
    onSurface = AceTextDark,
    onSurfaceVariant = AceTextMuted
)

@Composable
fun AceYourExamTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    // App uses a unified bright light surface design across screens & Material3 dialogs
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(
                fontFamily = MinecraftFontFamily,
                color = AceTextDark
            )
        ) {
            content()
        }
    }
}

// Backward compatibility alias
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    AceYourExamTheme(darkTheme = darkTheme, content = content)
}
