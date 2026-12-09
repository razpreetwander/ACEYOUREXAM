package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import kotlin.math.*

/**
 * 3D Animated Home Icon: House with bouncing door/roof
 */
@Composable
fun AnimatedHomeNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_home_anim") else null
    val bounce by (infiniteTransition?.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home_bounce"
    ) ?: remember { mutableFloatStateOf(1f) })

    Canvas(modifier = modifier.scale(if (isSelected) bounce else 1f)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.5f

        val color = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B)

        // House Roof
        val roofPath = Path().apply {
            moveTo(cx, cy - h * 0.42f)
            lineTo(cx + w * 0.44f, cy - h * 0.08f)
            lineTo(cx - w * 0.44f, cy - h * 0.08f)
            close()
        }
        drawPath(roofPath, color = color)

        // House Body
        drawRoundRect(
            color = color,
            topLeft = Offset(cx - w * 0.32f, cy - h * 0.06f),
            size = Size(w * 0.64f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )

        // Door / Window cutout
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - w * 0.12f, cy + h * 0.08f),
            size = Size(w * 0.24f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
    }
}

/**
 * 3D Animated Lesson Icon: Open Study Book with turning page & mortarboard touch
 */
@Composable
fun AnimatedLessonNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_lesson_anim") else null
    val pageSway by (infiniteTransition?.animateFloat(
        initialValue = -4f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "page_sway"
    ) ?: remember { mutableFloatStateOf(0f) })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.52f

        val primaryBlue = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B)
        val lightBlue = if (isSelected) Color(0xFFBAE6FD) else Color(0xFFCBD5E1)
        val coverColor = if (isSelected) Color(0xFF10392D) else Color(0xFF475569)

        // Book Base Cover
        val coverPath = Path().apply {
            moveTo(cx, cy + h * 0.32f)
            lineTo(cx - w * 0.44f, cy + h * 0.22f)
            lineTo(cx - w * 0.44f, cy - h * 0.18f)
            lineTo(cx, cy - h * 0.10f)
            lineTo(cx + w * 0.44f, cy - h * 0.18f)
            lineTo(cx + w * 0.44f, cy + h * 0.22f)
            close()
        }
        drawPath(coverPath, color = coverColor)

        // Left Page (Thick 3D book spread)
        val leftPage = Path().apply {
            moveTo(cx, cy + h * 0.26f)
            cubicTo(cx - w * 0.2f, cy + h * 0.20f, cx - w * 0.35f, cy + h * 0.12f, cx - w * 0.40f, cy + h * 0.15f)
            lineTo(cx - w * 0.40f, cy - h * 0.24f)
            cubicTo(cx - w * 0.35f, cy - h * 0.26f, cx - w * 0.2f, cy - h * 0.18f, cx, cy - h * 0.14f)
            close()
        }
        drawPath(
            leftPage,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFF8FAFC), Color.White, lightBlue),
                startX = cx - w * 0.40f,
                endX = cx
            )
        )

        // Right Page
        val rightPage = Path().apply {
            moveTo(cx, cy + h * 0.26f)
            cubicTo(cx + w * 0.2f, cy + h * 0.20f, cx + w * 0.35f, cy + h * 0.12f, cx + w * 0.40f, cy + h * 0.15f)
            lineTo(cx + w * 0.40f, cy - h * 0.24f)
            cubicTo(cx + w * 0.35f, cy - h * 0.26f, cx + w * 0.2f, cy - h * 0.18f, cx, cy - h * 0.14f)
            close()
        }
        drawPath(
            rightPage,
            brush = Brush.horizontalGradient(
                colors = listOf(lightBlue, Color.White, Color(0xFFF8FAFC)),
                startX = cx,
                endX = cx + w * 0.40f
            )
        )

        // Center spine / bookmark ribbon
        drawLine(primaryBlue, Offset(cx, cy - h * 0.24f), Offset(cx, cy + h * 0.36f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)

        // Animated turning page line
        drawLine(
            primaryBlue.copy(alpha = if (isSelected) 0.8f else 0.4f),
            Offset(cx + pageSway, cy - h * 0.10f),
            Offset(cx + pageSway * 1.5f, cy + h * 0.24f),
            strokeWidth = w * 0.04f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 3D Animated Focus Icon: Glowing Hourglass with animated dripping sand particles
 */
@Composable
fun AnimatedFocusNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_focus_anim") else null
    val sandY by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sand_drip"
    ) ?: remember { mutableFloatStateOf(0.45f) })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        val frameColor = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B)
        val sandColor = if (isSelected) Color(0xFFF59E0B) else Color(0xFF94A3B8)

        // Top and Bottom wooden caps
        drawRoundRect(
            frameColor,
            topLeft = Offset(cx - w * 0.38f, cy - h * 0.44f),
            size = Size(w * 0.76f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            frameColor,
            topLeft = Offset(cx - w * 0.38f, cy + h * 0.34f),
            size = Size(w * 0.76f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )

        // Glass Bulb Contour
        val bulbPath = Path().apply {
            moveTo(cx - w * 0.30f, cy - h * 0.34f)
            cubicTo(cx - w * 0.28f, cy - h * 0.12f, cx - w * 0.06f, cy - h * 0.04f, cx - w * 0.04f, cy)
            cubicTo(cx - w * 0.06f, cy + h * 0.04f, cx - w * 0.28f, cy + h * 0.12f, cx - w * 0.30f, cy + h * 0.34f)
            lineTo(cx + w * 0.30f, cy + h * 0.34f)
            cubicTo(cx + w * 0.28f, cy + h * 0.12f, cx + w * 0.06f, cy + h * 0.04f, cx + w * 0.04f, cy)
            cubicTo(cx + w * 0.06f, cy - h * 0.04f, cx + w * 0.28f, cy - h * 0.12f, cx + w * 0.30f, cy - h * 0.34f)
            close()
        }
        drawPath(bulbPath, color = frameColor.copy(alpha = 0.15f))
        drawPath(bulbPath, color = frameColor, style = Stroke(width = w * 0.05f))

        // Top Sand Pile (slowly draining)
        val topSand = Path().apply {
            moveTo(cx - w * 0.22f, cy - h * 0.24f)
            lineTo(cx + w * 0.22f, cy - h * 0.24f)
            lineTo(cx, cy - h * 0.02f)
            close()
        }
        drawPath(topSand, color = sandColor)

        // Dripping sand line
        if (isSelected) {
            drawLine(
                sandColor,
                Offset(cx, cy),
                Offset(cx, cy + h * 0.20f),
                strokeWidth = w * 0.04f,
                cap = StrokeCap.Round
            )
            // Falling sand particle
            drawCircle(sandColor, radius = w * 0.035f, center = Offset(cx, cy + h * 0.28f * sandY))
        }

        // Bottom Sand Pile (growing)
        val bottomSand = Path().apply {
            moveTo(cx - w * 0.26f, cy + h * 0.34f)
            lineTo(cx + w * 0.26f, cy + h * 0.34f)
            lineTo(cx, cy + h * 0.18f)
            close()
        }
        drawPath(bottomSand, color = sandColor)
    }
}

/**
 * 3D Animated World Icon: Golden Championship Trophy with shine glimmers
 */
@Composable
fun AnimatedWorldNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_world_anim") else null
    val shineOffset by (infiniteTransition?.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "trophy_shine"
    ) ?: remember { mutableFloatStateOf(-0.3f) })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.44f

        val goldPrimary = if (isSelected) Color(0xFFF59E0B) else Color(0xFF64748B)
        val goldHighlight = if (isSelected) Color(0xFFFDE047) else Color(0xFF94A3B8)
        val goldDark = if (isSelected) Color(0xFFB45309) else Color(0xFF475569)

        // Trophy Base & Pedestal
        drawRoundRect(
            goldDark,
            topLeft = Offset(cx - w * 0.28f, cy + h * 0.34f),
            size = Size(w * 0.56f, h * 0.12f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
        // Stem
        drawRoundRect(
            goldPrimary,
            topLeft = Offset(cx - w * 0.08f, cy + h * 0.18f),
            size = Size(w * 0.16f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )

        // Cup Body
        val cupPath = Path().apply {
            moveTo(cx - w * 0.28f, cy - h * 0.32f)
            lineTo(cx + w * 0.28f, cy - h * 0.32f)
            cubicTo(cx + w * 0.28f, cy + h * 0.08f, cx + w * 0.14f, cy + h * 0.20f, cx, cy + h * 0.20f)
            cubicTo(cx - w * 0.14f, cy + h * 0.20f, cx - w * 0.28f, cy + h * 0.08f, cx - w * 0.28f, cy - h * 0.32f)
            close()
        }
        drawPath(
            cupPath,
            brush = Brush.horizontalGradient(
                colors = listOf(goldPrimary, goldHighlight, goldDark),
                startX = cx - w * 0.28f,
                endX = cx + w * 0.28f
            )
        )

        // Handles
        drawArc(
            color = goldPrimary,
            startAngle = 140f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.44f, cy - h * 0.28f),
            size = Size(w * 0.24f, h * 0.32f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )
        drawArc(
            color = goldPrimary,
            startAngle = -140f,
            sweepAngle = -180f,
            useCenter = false,
            topLeft = Offset(cx + w * 0.20f, cy - h * 0.28f),
            size = Size(w * 0.24f, h * 0.32f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )

        // Animated shine star
        if (isSelected) {
            val shineX = cx - w * 0.18f + w * 0.36f * shineOffset
            drawCircle(Color.White.copy(alpha = 0.8f), radius = w * 0.04f, center = Offset(shineX, cy - h * 0.12f))
        }
    }
}

/**
 * 3D Animated Chat Icon: Speech bubbles with popping typing dots
 */
@Composable
fun AnimatedChatNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_chat_anim") else null
    val dotOffset by (infiniteTransition?.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pop"
    ) ?: remember { mutableFloatStateOf(0f) })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.48f

        val mainBubbleColor = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B)
        val dotColor = if (isSelected) Color.White else Color(0xFFE2E8F0)

        // Main 3D Speech Bubble
        val bubblePath = Path().apply {
            moveTo(cx - w * 0.36f, cy - h * 0.26f)
            lineTo(cx + w * 0.36f, cy - h * 0.26f)
            cubicTo(cx + w * 0.44f, cy - h * 0.26f, cx + w * 0.44f, cy + h * 0.16f, cx + w * 0.36f, cy + h * 0.16f)
            lineTo(cx - w * 0.10f, cy + h * 0.16f)
            lineTo(cx - w * 0.26f, cy + h * 0.36f)
            lineTo(cx - w * 0.22f, cy + h * 0.16f)
            lineTo(cx - w * 0.36f, cy + h * 0.16f)
            cubicTo(cx - w * 0.44f, cy + h * 0.16f, cx - w * 0.44f, cy - h * 0.26f, cx - w * 0.36f, cy - h * 0.26f)
            close()
        }
        drawPath(
            bubblePath,
            brush = Brush.verticalGradient(
                colors = listOf(mainBubbleColor, mainBubbleColor.copy(alpha = 0.85f))
            )
        )

        // 3 Animated Chat Typing Dots
        val dotRadius = w * 0.045f
        drawCircle(dotColor, radius = dotRadius, center = Offset(cx - w * 0.18f, cy - h * 0.05f + (if (isSelected) dotOffset else 0f)))
        drawCircle(dotColor, radius = dotRadius, center = Offset(cx, cy - h * 0.05f - (if (isSelected) dotOffset else 0f)))
        drawCircle(dotColor, radius = dotRadius, center = Offset(cx + w * 0.18f, cy - h * 0.05f + (if (isSelected) dotOffset else 0f)))
    }
}

/**
 * 3D Animated You (Me) Icon: Scholar Avatar with graduation cap
 */
@Composable
fun AnimatedYouNavIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(28.dp)
) {
    val infiniteTransition = if (isSelected) rememberInfiniteTransition(label = "nav_you_anim") else null
    val tasselWave by (infiniteTransition?.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tassel_wave"
    ) ?: remember { mutableFloatStateOf(0f) })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.52f

        val avatarColor = if (isSelected) Color(0xFF0F4739) else Color(0xFF64748B)
        val capColor = if (isSelected) Color(0xFF0F172A) else Color(0xFF334155)
        val tasselColor = if (isSelected) Color(0xFFF59E0B) else Color(0xFF94A3B8)

        // Body / Shoulders
        val bodyPath = Path().apply {
            moveTo(cx - w * 0.38f, cy + h * 0.38f)
            cubicTo(cx - w * 0.36f, cy + h * 0.14f, cx + w * 0.36f, cy + h * 0.14f, cx + w * 0.38f, cy + h * 0.38f)
            close()
        }
        drawPath(bodyPath, color = avatarColor)

        // Head
        drawCircle(
            brush = Brush.verticalGradient(listOf(Color(0xFFFED7AA), Color(0xFFFDBA74))),
            radius = w * 0.20f,
            center = Offset(cx, cy - h * 0.04f)
        )

        // Graduation Cap Diamond Top
        val capDiamond = Path().apply {
            moveTo(cx, cy - h * 0.44f)
            lineTo(cx + w * 0.34f, cy - h * 0.30f)
            lineTo(cx, cy - h * 0.18f)
            lineTo(cx - w * 0.34f, cy - h * 0.30f)
            close()
        }
        drawPath(capDiamond, color = capColor)

        // Tassel Ribbon & Ball
        drawLine(
            tasselColor,
            Offset(cx, cy - h * 0.31f),
            Offset(cx + w * 0.26f + (if (isSelected) tasselWave else 0f), cy - h * 0.16f),
            strokeWidth = w * 0.04f,
            cap = StrokeCap.Round
        )
        drawCircle(tasselColor, radius = w * 0.04f, center = Offset(cx + w * 0.26f + (if (isSelected) tasselWave else 0f), cy - h * 0.14f))
    }
}
