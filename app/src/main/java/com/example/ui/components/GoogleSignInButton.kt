package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily

/**
 * High-definition vector-drawn Google "G" Logo.
 */
@Composable
fun GoogleLogoIcon(modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = w / 2f

        // Blue bar (#4285F4)
        val bluePath = Path().apply {
            moveTo(cx, cy)
            lineTo(w, cy)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 45f,
                forceMoveTo = false
            )
            close()
        }
        drawPath(bluePath, Color(0xFF4285F4))

        // Red arc (#EA4335)
        val redPath = Path().apply {
            moveTo(cx, cy)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                startAngleDegrees = 195f,
                sweepAngleDegrees = 135f,
                forceMoveTo = false
            )
            close()
        }
        drawPath(redPath, Color(0xFFEA4335))

        // Yellow arc (#FBBC05)
        val yellowPath = Path().apply {
            moveTo(cx, cy)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                startAngleDegrees = 135f,
                sweepAngleDegrees = 60f,
                forceMoveTo = false
            )
            close()
        }
        drawPath(yellowPath, Color(0xFFFBBC05))

        // Green arc (#34A853)
        val greenPath = Path().apply {
            moveTo(cx, cy)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, h),
                startAngleDegrees = 45f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            close()
        }
        drawPath(greenPath, Color(0xFF34A853))

        // Inner white cutout for the "G" shape
        drawCircle(
            color = Color.White,
            radius = radius * 0.60f,
            center = Offset(cx, cy)
        )

        // Center right bar of "G"
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(cx, cy - (radius * 0.20f)),
            size = Size(radius * 0.95f, radius * 0.40f)
        )

        // Upper inner mask to complete the G gap
        val gapPath = Path().apply {
            moveTo(cx, cy - (radius * 0.20f))
            lineTo(w, cy - (radius * 0.20f))
            lineTo(w, 0f)
            lineTo(cx, 0f)
            close()
        }
        drawPath(gapPath, Color.White)
    }
}

/**
 * Standardized Google Sign-In button adhering to Google Brand Guidelines.
 */
@Composable
fun GoogleSignInButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    text: String = "Sign in with Google"
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
            .clickable(enabled = !isLoading) { onClick() },
        color = Color.White,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color(0xFF0F4739),
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Connecting Google account...",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B)
                )
            } else {
                GoogleLogoIcon(modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark
                )
            }
        }
    }
}
