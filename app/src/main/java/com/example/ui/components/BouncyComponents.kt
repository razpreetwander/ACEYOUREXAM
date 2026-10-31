package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlin.math.*

/**
 * 1. TACTILE 3D PUSH BUTTON (दबाने पर 4px नीचे दबेगा, with solid 3D bottom bevel extrusion)
 * Defaulted to beautiful Sky Blue (#0284C7 / #0369A1) as requested by user.
 */
@Composable
fun Tactile3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    baseColor: Color = AceGreen,          // Vibrant AceGreen base
    shadowColor: Color = AceGreenDark,    // Darker AceGreen 3D bevel shadow
    contentColor: Color = Color.White,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    shapeRadius: Dp = 16.dp,
    fontSize: TextUnit = 16.sp,
    horizontalPadding: Dp = 12.dp,
    iconSize: Dp = 18.dp,
    useMinecraftFont: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pushOffset by animateDpAsState(
        targetValue = if (isPressed) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 60),
        label = "tactile_push"
    )

    Box(
        modifier = modifier
            .height(height + 4.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { onClick() }
    ) {
        // 3D Bottom Bevel Shadow (4px solid extrusion with 0 blur)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = 4.dp)
                .clip(RoundedCornerShape(shapeRadius))
                .background(if (enabled) shadowColor else Color(0xFF94A3B8))
        )

        // Top button face (presses down by 4px on tap)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = pushOffset)
                .clip(RoundedCornerShape(shapeRadius))
                .background(if (enabled) baseColor else Color(0xFFCBD5E1)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = horizontalPadding)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(iconSize)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = text,
                    color = contentColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize,
                    fontFamily = if (useMinecraftFont) MinecraftFontFamily else FontFamily.Default,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * 2. CHUNKY 3D EXAM CHIP (एग्जाम फिल्टर चिप्स)
 * With 3px tactile bottom bevel shadow and smooth Sky Blue selection.
 */
@Composable
fun Exam3DChip(
    label: String,
    isSelected: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    selectedBaseColor: Color = Color(0xFFE8F5E9),
    selectedBorderColor: Color = Color(0xFF0F4739),
    selectedShadowColor: Color = Color(0xFF10392D),
    selectedTextColor: Color = Color(0xFF0F4739)
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pushOffset by animateDpAsState(
        targetValue = if (isPressed) 3.dp else 0.dp,
        animationSpec = tween(durationMillis = 60),
        label = "chip_push"
    )

    Box(
        modifier = modifier
            .padding(bottom = 3.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onTap() }
    ) {
        // Bottom bevel shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 3.dp)
                .clip(CircleShape)
                .background(if (isSelected) selectedShadowColor else Color(0xFFCBD5E1))
        )

        // Main Chip face
        Box(
            modifier = Modifier
                .offset(y = pushOffset)
                .clip(CircleShape)
                .background(if (isSelected) selectedBaseColor else Color.White)
                .border(
                    width = 2.dp,
                    color = if (isSelected) selectedBorderColor else Color(0xFFE2E8F0),
                    shape = CircleShape
                )
                .padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isSelected) selectedTextColor else Color(0xFF475569),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

/**
 * High-performance tactile modifier for buttons, cards, and interactive items.
 * Uses graphicsLayer to avoid layout passes and maintain high FPS.
 */
@Composable
fun Modifier.bouncyClick(
    scaleDown: Float = 0.96f,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = tween(durationMillis = 70),
        label = "bouncy_scale"
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null
        ) { onClick() }
}

/**
 * Tactile 3D button with bottom bevel shadow depth and spring physics.
 */
@Composable
fun Ace3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AceGreen,
    contentColor: Color = Color.White,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    shapeRadius: Dp = 16.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f),
        label = "button_scale"
    )

    val shadowElevation by animateDpAsState(
        targetValue = if (isPressed) 1.dp else 4.dp,
        label = "button_shadow"
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .height(height)
            .shadow(shadowElevation, RoundedCornerShape(shapeRadius)),
        shape = RoundedCornerShape(shapeRadius),
        color = if (enabled) containerColor else Color(0xFFCBD5E1)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled
                ) { onClick() }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
    }
}

// =========================================================================
// 3D ANIMATED EMOJIS & VIBRANT MICRO-ASSETS
// =========================================================================

/**
 * 3D Golden Star with sparkle glint (For Rate App)
 */
@Composable
fun Star3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val shimmerRotation = 0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Star 3D Drop Shadow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x55F59E0B), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.5f
            ),
            radius = w * 0.5f,
            center = Offset(cx, cy + h * 0.08f)
        )

        // Draw 5-pointed 3D Star Path
        val path = Path()
        val numPoints = 5
        val outerRadius = w * 0.44f
        val innerRadius = w * 0.20f
        val angleOffset = -Math.PI / 2.0 + Math.toRadians(shimmerRotation.toDouble())

        for (i in 0 until numPoints * 2) {
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val angle = angleOffset + (i * Math.PI / numPoints)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()

        // Vibrant 3D Golden Gradient fill
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706)),
                start = Offset(cx - outerRadius, cy - outerRadius),
                end = Offset(cx + outerRadius, cy + outerRadius)
            )
        )

        // Star 3D Bevel Highlight
        val highlightPath = Path()
        for (i in 0 until numPoints) {
            val outerAngle = angleOffset + (i * 2 * Math.PI / numPoints)
            val innerAngle = angleOffset + ((i * 2 + 1) * Math.PI / numPoints)
            highlightPath.moveTo(cx, cy)
            highlightPath.lineTo(cx + (outerRadius * cos(outerAngle)).toFloat(), cy + (outerRadius * sin(outerAngle)).toFloat())
            highlightPath.lineTo(cx + (innerRadius * cos(innerAngle)).toFloat(), cy + (innerRadius * sin(innerAngle)).toFloat())
            highlightPath.close()
        }
        drawPath(highlightPath, color = Color.White.copy(alpha = 0.25f))

        // Sparkle glint on top-right
        val glintX = cx + outerRadius * 0.35f
        val glintY = cy - outerRadius * 0.35f
        drawCircle(Color.White, radius = w * 0.08f, center = Offset(glintX, glintY))
    }
}

/**
 * 3D Lightbulb / FAQ with radiant glowing aura (For Help Center & FAQs)
 */
@Composable
fun HelpFaq3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val auraAlpha = 0.5f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.44f

        // Glowing warm aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFBBF24).copy(alpha = auraAlpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.48f
            ),
            radius = w * 0.48f,
            center = Offset(cx, cy)
        )

        // Bulb Glass Body
        val bulbRadius = w * 0.28f
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFEF08A), Color(0xFFFBBF24), Color(0xFFF59E0B)),
                start = Offset(cx - bulbRadius, cy - bulbRadius),
                end = Offset(cx + bulbRadius, cy + bulbRadius)
            ),
            radius = bulbRadius,
            center = Offset(cx, cy)
        )

        // Bulb Base
        drawRoundRect(
            color = Color(0xFF94A3B8),
            topLeft = Offset(cx - w * 0.14f, cy + bulbRadius * 0.7f),
            size = Size(w * 0.28f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawCircle(Color(0xFF64748B), radius = w * 0.07f, center = Offset(cx, cy + bulbRadius * 0.7f + h * 0.18f))

        // Filament 3D Glow
        val filamentPath = Path().apply {
            moveTo(cx - w * 0.09f, cy + w * 0.06f)
            lineTo(cx - w * 0.05f, cy - w * 0.08f)
            lineTo(cx, cy - w * 0.02f)
            lineTo(cx + w * 0.05f, cy - w * 0.08f)
            lineTo(cx + w * 0.09f, cy + w * 0.06f)
        }
        drawPath(filamentPath, color = Color.White, style = Stroke(width = w * 0.045f, cap = StrokeCap.Round))

        // Shine reflection
        drawCircle(Color.White.copy(alpha = 0.8f), radius = w * 0.06f, center = Offset(cx - bulbRadius * 0.4f, cy - bulbRadius * 0.4f))
    }
}

/**
 * 3D Rocket with jet thrust fire (For Follow Us / Community)
 */
@Composable
fun FollowRocket3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val floatOffset = 0f
    val fireScale = 1.0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.52f
        val cy = h * 0.45f + floatOffset

        // Thruster Fire (Orange/Yellow flicker)
        val firePath = Path().apply {
            moveTo(cx - w * 0.12f, cy + h * 0.22f)
            lineTo(cx + w * 0.02f, cy + h * 0.42f * fireScale)
            lineTo(cx + w * 0.16f, cy + h * 0.22f)
            close()
        }
        drawPath(
            path = firePath,
            brush = Brush.verticalGradient(listOf(Color(0xFFF97316), Color(0xFFFDE047), Color.Transparent))
        )

        // Wings (Red 3D fins)
        val leftFin = Path().apply {
            moveTo(cx - w * 0.15f, cy + h * 0.05f)
            lineTo(cx - w * 0.38f, cy + h * 0.24f)
            lineTo(cx - w * 0.12f, cy + h * 0.20f)
            close()
        }
        drawPath(leftFin, color = Color(0xFFDC2626))

        val rightFin = Path().apply {
            moveTo(cx + w * 0.15f, cy + h * 0.05f)
            lineTo(cx + w * 0.38f, cy + h * 0.24f)
            lineTo(cx + w * 0.12f, cy + h * 0.20f)
            close()
        }
        drawPath(rightFin, color = Color(0xFFB91C1C))

        // Rocket Body (White/Silver 3D Capsule)
        val bodyPath = Path().apply {
            moveTo(cx, cy - h * 0.38f)
            cubicTo(cx + w * 0.22f, cy - h * 0.15f, cx + w * 0.22f, cy + h * 0.18f, cx + w * 0.14f, cy + h * 0.22f)
            lineTo(cx - w * 0.14f, cy + h * 0.22f)
            cubicTo(cx - w * 0.22f, cy + h * 0.18f, cx - w * 0.22f, cy - h * 0.15f, cx, cy - h * 0.38f)
            close()
        }
        drawPath(
            bodyPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0), Color(0xFFCBD5E1)),
                startX = cx - w * 0.25f,
                endX = cx + w * 0.25f
            )
        )

        // Nose Cone (Red tip)
        val nosePath = Path().apply {
            moveTo(cx, cy - h * 0.38f)
            lineTo(cx + w * 0.14f, cy - h * 0.18f)
            lineTo(cx - w * 0.14f, cy - h * 0.18f)
            close()
        }
        drawPath(nosePath, color = Color(0xFFDC2626))

        // Porthole Window
        drawCircle(Color(0xFF0F4739), radius = w * 0.09f, center = Offset(cx, cy - h * 0.04f))
        drawCircle(Color(0xFF1E5144), radius = w * 0.07f, center = Offset(cx, cy - h * 0.04f))
        drawCircle(Color.White, radius = w * 0.025f, center = Offset(cx - w * 0.025f, cy - h * 0.065f))
    }
}

/**
 * 3D Alarm Clock (For Lesson Reminders)
 */
@Composable
fun ReminderClock3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val tilt = 0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.52f

        // Top Bells
        drawCircle(Color(0xFFE11D48), radius = w * 0.11f, center = Offset(cx - w * 0.26f, cy - h * 0.32f))
        drawCircle(Color(0xFFE11D48), radius = w * 0.11f, center = Offset(cx + w * 0.26f, cy - h * 0.32f))

        // Legs
        drawLine(Color(0xFF475569), Offset(cx - w * 0.22f, cy + h * 0.28f), Offset(cx - w * 0.32f, cy + h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
        drawLine(Color(0xFF475569), Offset(cx + w * 0.22f, cy + h * 0.28f), Offset(cx + w * 0.32f, cy + h * 0.42f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)

        // Clock Outer Ring (3D Emerald/Red)
        val clockRadius = w * 0.34f
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF43F5E), Color(0xFFBE123C)),
                start = Offset(cx - clockRadius, cy - clockRadius),
                end = Offset(cx + clockRadius, cy + clockRadius)
            ),
            radius = clockRadius,
            center = Offset(cx, cy)
        )

        // Clock White Dial
        drawCircle(Color.White, radius = clockRadius * 0.82f, center = Offset(cx, cy))

        // Center Pivot
        drawCircle(Color(0xFF0F172A), radius = w * 0.035f, center = Offset(cx, cy))

        // Hands (Showing 10:10 / 6:00)
        val hourAngle = Math.toRadians((10 * 30 - 90 + tilt).toDouble())
        val minAngle = Math.toRadians((2 * 30 - 90 - tilt).toDouble())

        drawLine(
            Color(0xFF0F172A),
            Offset(cx, cy),
            Offset(cx + (clockRadius * 0.45f * cos(hourAngle)).toFloat(), cy + (clockRadius * 0.45f * sin(hourAngle)).toFloat()),
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round
        )
        drawLine(
            Color(0xFFE11D48),
            Offset(cx, cy),
            Offset(cx + (clockRadius * 0.65f * cos(minAngle)).toFloat(), cy + (clockRadius * 0.65f * sin(minAngle)).toFloat()),
            strokeWidth = w * 0.035f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 3D Megaphone with soundwaves (For Official Notice Board)
 */
@Composable
fun NoticeMegaphone3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val waveScale = 0.9f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.42f
        val cy = h * 0.5f

        // Handle
        val handlePath = Path().apply {
            moveTo(cx - w * 0.08f, cy + h * 0.08f)
            lineTo(cx - w * 0.16f, cy + h * 0.35f)
            lineTo(cx - w * 0.06f, cy + h * 0.36f)
            lineTo(cx + w * 0.02f, cy + h * 0.09f)
            close()
        }
        drawPath(handlePath, color = Color(0xFF475569))

        // Cone Body
        val cone = Path().apply {
            moveTo(cx - w * 0.22f, cy - h * 0.12f)
            lineTo(cx + w * 0.22f, cy - h * 0.32f)
            lineTo(cx + w * 0.22f, cy + h * 0.32f)
            lineTo(cx - w * 0.22f, cy + h * 0.12f)
            close()
        }
        drawPath(
            cone,
            brush = Brush.horizontalGradient(listOf(Color(0xFF22C55E), Color(0xFF16A34A), Color(0xFF15803D)))
        )

        // Bell Ring on cone end
        drawRoundRect(
            color = Color(0xFFDCFCE7),
            topLeft = Offset(cx + w * 0.19f, cy - h * 0.34f),
            size = Size(w * 0.07f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )

        // Soundwave Arcs
        drawArc(
            color = Color(0xFF16A34A).copy(alpha = 0.7f),
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(cx + w * 0.15f, cy - h * 0.4f * waveScale),
            size = Size(w * 0.45f * waveScale, h * 0.8f * waveScale),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )
    }
}

/**
 * 3D Gift Box with ribbon (For Share this App)
 */
@Composable
fun ShareGift3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val bounceY = 0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.54f + bounceY

        // Box Body
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))),
            topLeft = Offset(cx - w * 0.32f, cy - h * 0.12f),
            size = Size(w * 0.64f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )

        // Box Lid
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFA78BFA), Color(0xFF7C3AED))),
            topLeft = Offset(cx - w * 0.36f, cy - h * 0.25f),
            size = Size(w * 0.72f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )

        // Gold Ribbon - Vertical
        drawRoundRect(
            color = Color(0xFFFBBF24),
            topLeft = Offset(cx - w * 0.06f, cy - h * 0.25f),
            size = Size(w * 0.12f, h * 0.57f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )

        // Gold Ribbon - Horizontal
        drawRoundRect(
            color = Color(0xFFFBBF24),
            topLeft = Offset(cx - w * 0.32f, cy + h * 0.05f),
            size = Size(w * 0.64f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )

        // Bow Loops
        drawCircle(Color(0xFFFDE047), radius = w * 0.09f, center = Offset(cx - w * 0.10f, cy - h * 0.28f))
        drawCircle(Color(0xFFFDE047), radius = w * 0.09f, center = Offset(cx + w * 0.10f, cy - h * 0.28f))
        drawCircle(Color(0xFFF59E0B), radius = w * 0.045f, center = Offset(cx, cy - h * 0.26f))
    }
}

/**
 * 3D Homescreen Widget with tiles
 */
@Composable
fun Widget3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val floatOffset = 0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f + floatOffset

        // Phone canvas backdrop
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF1E5144), Color(0xFF0F4739))),
            topLeft = Offset(cx - w * 0.36f, cy - h * 0.36f),
            size = Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )

        // Widget Card 1 (Streak Flame Tile)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.95f),
            topLeft = Offset(cx - w * 0.26f, cy - h * 0.26f),
            size = Size(w * 0.24f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawCircle(Color(0xFFF97316), radius = w * 0.06f, center = Offset(cx - w * 0.14f, cy - h * 0.14f))

        // Widget Card 2 (Timer Tile)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.95f),
            topLeft = Offset(cx + w * 0.04f, cy - h * 0.26f),
            size = Size(w * 0.24f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawCircle(Color(0xFF22C55E), radius = w * 0.06f, center = Offset(cx + w * 0.16f, cy - h * 0.14f))

        // Long Bar Widget
        drawRoundRect(
            color = Color.White.copy(alpha = 0.95f),
            topLeft = Offset(cx - w * 0.26f, cy + h * 0.06f),
            size = Size(w * 0.54f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawRoundRect(
            color = Color(0xFF2563EB),
            topLeft = Offset(cx - w * 0.20f, cy + h * 0.11f),
            size = Size(w * 0.34f, h * 0.07f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )
    }
}

/**
 * 3D Headset / Support Agent
 */
@Composable
fun SupportAgent3DEmoji(modifier: Modifier = Modifier.size(36.dp)) {
    val pulse = 1.0f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.48f

        // Headset Headband arc
        drawArc(
            brush = Brush.horizontalGradient(listOf(Color(0xFF0D9488), Color(0xFF14B8A6), Color(0xFF0F766E))),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.32f, cy - h * 0.36f),
            size = Size(w * 0.64f, h * 0.64f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        )

        // Left Ear Cushion
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF0F766E), Color(0xFF115E59))),
            topLeft = Offset(cx - w * 0.36f, cy - h * 0.08f),
            size = Size(w * 0.12f, h * 0.32f * pulse),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )

        // Right Ear Cushion
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF0F766E), Color(0xFF115E59))),
            topLeft = Offset(cx + w * 0.24f, cy - h * 0.08f),
            size = Size(w * 0.12f, h * 0.32f * pulse),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )

        // Mic boom
        val micPath = Path().apply {
            moveTo(cx + w * 0.28f, cy + h * 0.16f)
            cubicTo(cx + w * 0.24f, cy + h * 0.34f, cx + w * 0.10f, cy + h * 0.36f, cx, cy + h * 0.34f)
        }
        drawPath(micPath, color = Color(0xFF334155), style = Stroke(width = w * 0.045f, cap = StrokeCap.Round))
        drawCircle(Color(0xFF14B8A6), radius = w * 0.06f, center = Offset(cx, cy + h * 0.34f))
    }
}

/**
 * Tactile 3D Keypad Button with 4px press-down and solid bevel extrusion
 */
@Composable
fun Tactile3DKeypadButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOk: Boolean = false,
    isDel: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pushOffset by animateDpAsState(
        targetValue = if (isPressed) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 60),
        label = "keypad_push"
    )

    val baseColor = when {
        isOk -> Color(0xFF0F4739) // Sky Blue
        isDel -> Color(0xFFFFF1F2) // Soft Rose
        else -> Color.White
    }

    val shadowColor = when {
        isOk -> Color(0xFF10392D) // Dark Sky Blue bevel
        isDel -> Color(0xFFFECDD3)
        else -> Color(0xFFCBD5E1) // Solid Slate Bevel
    }

    val textColor = when {
        isOk -> Color.White
        isDel -> Color(0xFFE11D48)
        else -> AceTextDark
    }

    Box(
        modifier = modifier
            .height(60.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
    ) {
        // 3D Bottom Bevel Shadow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(shadowColor)
        )

        // Button Face
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pushOffset)
                .clip(RoundedCornerShape(16.dp))
                .background(baseColor)
                .border(
                    width = if (isOk) 0.dp else 1.5.dp,
                    color = if (isOk) Color.Transparent else Color(0xFFE2E8F0),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontFamily = MinecraftFontFamily,
                fontSize = if (isOk || isDel) 16.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

/**
 * Awesome 3D Quantum Portal Loading Animation
 * Multi-layer 3D rotating rings, glowing particles, and depth perspective
 */
@Composable
fun Awesome3DQuantumLoadingVisual(modifier: Modifier = Modifier.size(110.dp)) {
    val infiniteTransition = rememberInfiniteTransition(label = "quantum_loading")

    val rotationOuter by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_spin"
    )

    val rotationInner by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_spin"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val coreHueOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_hue"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Outer 3D Orbital Glow Ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1E5144).copy(alpha = 0.25f),
                    Color(0xFF0F4739).copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = w * 0.48f * pulseScale
            ),
            radius = w * 0.48f * pulseScale,
            center = Offset(cx, cy)
        )

        // Outer Rotating Dash Arc
        val outerRadius = w * 0.40f
        val angleRad = Math.toRadians(rotationOuter.toDouble())
        val arcRect = androidx.compose.ui.geometry.Rect(
            left = cx - outerRadius,
            top = cy - outerRadius * 0.85f, // 3D perspective squish
            right = cx + outerRadius,
            bottom = cy + outerRadius * 0.85f
        )
        drawArc(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFF0F4739),
                    Color(0xFF1E5144),
                    Color(0xFF2DD4BF),
                    Color(0xFF0F4739)
                )
            ),
            startAngle = rotationOuter,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = arcRect.topLeft,
            size = arcRect.size,
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )

        // Counter-rotating Inner Ring
        val innerRadius = w * 0.27f
        val innerRect = androidx.compose.ui.geometry.Rect(
            left = cx - innerRadius,
            top = cy - innerRadius,
            right = cx + innerRadius,
            bottom = cy + innerRadius
        )
        drawArc(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFF22C55E),
                    Color(0xFF1E5144),
                    Color(0xFF0F4739),
                    Color(0xFF22C55E)
                )
            ),
            startAngle = rotationInner,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = innerRect.topLeft,
            size = innerRect.size,
            style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
        )

        // Orbiting 3D Particle 1
        val p1Angle = Math.toRadians(rotationOuter.toDouble())
        val p1x = cx + (outerRadius * cos(p1Angle)).toFloat()
        val p1y = cy + (outerRadius * 0.85f * sin(p1Angle)).toFloat()
        drawCircle(Color(0xFF1E5144), radius = w * 0.045f, center = Offset(p1x, p1y))
        drawCircle(Color.White, radius = w * 0.02f, center = Offset(p1x, p1y))

        // Orbiting 3D Particle 2 (opposite side)
        val p2Angle = Math.toRadians((rotationInner + 180).toDouble())
        val p2x = cx + (innerRadius * cos(p2Angle)).toFloat()
        val p2y = cy + (innerRadius * sin(p2Angle)).toFloat()
        drawCircle(Color(0xFF4ADE80), radius = w * 0.035f, center = Offset(p2x, p2y))

        // Center Pulsing 3D Glowing Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White,
                    Color(0xFF1E5144),
                    Color(0xFF0F4739)
                ),
                center = Offset(cx - w * 0.03f, cy - h * 0.03f),
                radius = w * 0.16f * pulseScale
            ),
            radius = w * 0.14f * pulseScale,
            center = Offset(cx, cy)
        )
    }
}


