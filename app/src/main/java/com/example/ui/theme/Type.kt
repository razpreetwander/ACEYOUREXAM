package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

// Pixel font family for optimal Minecraft style
val MinecraftFontFamily = FontFamily(
    Font(R.font.vt323, FontWeight.Normal)
)

// Title font family set to clean pixel bold
val MinecraftTitleFontFamily = FontFamily(
    Font(R.font.press_start_2p, FontWeight.Normal)
)

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = (-0.5).sp,
        color = AceTextDark
    ),
    displayMedium = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = (-0.25).sp,
        color = AceTextDark
    ),
    displaySmall = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = AceTextDark
    ),
    headlineLarge = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = AceTextDark
    ),
    headlineMedium = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = AceTextDark
    ),
    headlineSmall = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = AceTextDark
    ),
    titleLarge = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        color = AceTextDark
    ),
    titleMedium = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = AceTextDark
    ),
    titleSmall = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = AceTextDark
    ),
    bodyLarge = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = AceTextDark
    ),
    bodyMedium = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = AceTextDark
    ),
    bodySmall = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        color = AceTextMuted
    ),
    labelLarge = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = AceTextDark
    ),
    labelMedium = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        color = AceTextDark
    ),
    labelSmall = TextStyle(
        fontFamily = MinecraftFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.2.sp,
        color = AceTextMuted
    )
)
