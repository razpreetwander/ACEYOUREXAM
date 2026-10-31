package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun TopAppBarHeader(
    streakCount: Int = 0,
    protectorCount: Int = 1,
    diamondCount: Int = 0,
    isFriendsTab: Boolean = false,
    onMenuClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onAddFriendClick: () -> Unit = {},
    onStreakClick: () -> Unit = {},
    onTargetClick: () -> Unit = {}
) {
    Surface(
        color = AceBackground,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Hamburger menu (3 horizontal bars) - larger & prominent
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Menu Drawer",
                    tint = AceTextDark,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Title: AceYourExam in Minecraft / Pixel font with green Exam - larger
            Text(
                text = buildAnnotatedString {
                    withStyle(style = SpanStyle(color = AceTextDark, fontWeight = FontWeight.Bold)) {
                        append("AceYour")
                    }
                    withStyle(style = SpanStyle(color = AceGreen, fontWeight = FontWeight.Bold)) {
                        append("Exam")
                    }
                },
                fontFamily = MinecraftFontFamily,
                fontSize = 23.sp,
                letterSpacing = 0.5.sp
            )

            // Right Badges: Streak (🔥) | Diamond / Protector (💎) - Larger & bolder
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Streak Flame
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onStreakClick() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Box(modifier = Modifier.size(29.dp), contentAlignment = Alignment.Center) {
                        FlameCanvas(modifier = Modifier.fillMaxSize())
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "$streakCount",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AceTextDark
                    )
                }

                // Vertical Divider Line
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(26.dp)
                        .background(Color(0xFFCBD5E1))
                )

                // 2. Cyan Diamond Gem (Streak Protector)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onTargetClick() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    CyanDiamondIcon(modifier = Modifier.size(27.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "$diamondCount",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AceTextDark
                    )
                }
            }
        }
    }
}

/**
 * Professional 3D Animated Flickering Fire Flame Badge with press depth,
 * radiant glow aura, and interactive Duolingo calendar trigger.
 */
@Composable
fun AnimatedFireStreakBadge(
    streakCount: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .padding(bottom = 2.dp)
            .then(if (onClick != null) Modifier.bouncyClick(scaleDown = 0.92f, onClick = onClick) else Modifier)
    ) {
        // 3D Bottom Bevel Shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 2.5.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFEA580C).copy(alpha = 0.5f))
        )

        // Card Face
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFFFF7ED),
            border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFFED7AA))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Box(
                    modifier = Modifier.size(26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FlameCanvas(
                        sparkAlpha = 1f,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Bold dark streak count badge matching IMG_20261005_194125
                Text(
                    text = "$streakCount",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E293B)
                )
            }
        }
    }
}

/**
 * Authentic Duolingo-style dual-flame fire with rear accent lobe,
 * bulbous main flame, inner white highlight arc, and floating ember sparks
 * precisely matching IMG_20261005_194125.png.
 */
@Composable
fun FlameCanvas(
    sparkAlpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // ---------------- 1. REAR FLAME LOBE (Darker accent on right) ----------------
        val rearFlamePath = Path().apply {
            moveTo(w * 0.52f, h * 0.35f)
            cubicTo(w * 0.56f, h * 0.24f, w * 0.74f, h * 0.14f, w * 0.84f, h * 0.16f) // top tip
            cubicTo(w * 0.90f, h * 0.22f, w * 0.96f, h * 0.44f, w * 0.88f, h * 0.65f) // outer right curve
            cubicTo(w * 0.82f, h * 0.82f, w * 0.68f, h * 0.92f, w * 0.56f, h * 0.92f) // down to base
            cubicTo(w * 0.60f, h * 0.74f, w * 0.56f, h * 0.52f, w * 0.52f, h * 0.35f) // back to start
            close()
        }
        drawPath(
            path = rearFlamePath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFF5722), Color(0xFFE64A19), Color(0xFFC2410C))
            )
        )

        // ---------------- 3. MAIN FRONT FLAME (Vibrant warm orange body) ----------------
        val frontFlamePath = Path().apply {
            // Start at bottom base
            moveTo(w * 0.48f, h * 0.94f)
            // Left bulbous belly
            cubicTo(w * 0.28f, h * 0.94f, w * 0.12f, h * 0.78f, w * 0.14f, h * 0.56f)
            // Left shoulder / peak
            cubicTo(w * 0.16f, h * 0.44f, w * 0.24f, h * 0.34f, w * 0.30f, h * 0.34f)
            // Dip to central valley
            cubicTo(w * 0.34f, h * 0.38f, w * 0.36f, h * 0.42f, w * 0.40f, h * 0.36f)
            // Rise to tallest center peak
            cubicTo(w * 0.44f, h * 0.26f, w * 0.48f, h * 0.14f, w * 0.52f, h * 0.14f)
            // Curve down right side of center peak into right valley
            cubicTo(w * 0.56f, h * 0.24f, w * 0.60f, h * 0.36f, w * 0.64f, h * 0.40f)
            // Right lobe curve
            cubicTo(w * 0.72f, h * 0.46f, w * 0.78f, h * 0.60f, w * 0.76f, h * 0.74f)
            // Bottom right rounded curve back to base
            cubicTo(w * 0.74f, h * 0.88f, w * 0.62f, h * 0.94f, w * 0.48f, h * 0.94f)
            close()
        }
        drawPath(
            path = frontFlamePath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFA000), Color(0xFFFF7A00), Color(0xFFFF4500))
            )
        )

        // ---------------- 4. INNER GOLDEN GLOW CORE ----------------
        val innerGlowPath = Path().apply {
            moveTo(w * 0.48f, h * 0.88f)
            cubicTo(w * 0.36f, h * 0.88f, w * 0.26f, h * 0.76f, w * 0.28f, h * 0.62f)
            cubicTo(w * 0.30f, h * 0.52f, w * 0.36f, h * 0.46f, w * 0.42f, h * 0.44f)
            cubicTo(w * 0.46f, h * 0.34f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.24f)
            cubicTo(w * 0.52f, h * 0.34f, w * 0.56f, h * 0.46f, w * 0.60f, h * 0.52f)
            cubicTo(w * 0.64f, h * 0.64f, w * 0.60f, h * 0.82f, w * 0.48f, h * 0.88f)
            close()
        }
        drawPath(
            path = innerGlowPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFF9C4), Color(0xFFFFD54F), Color(0xFFFF9800).copy(alpha = 0.5f))
            )
        )

        // ---------------- 5. CRISP WHITE HIGHLIGHT ARC (Right curve accent) ----------------
        val highlightPath = Path().apply {
            moveTo(w * 0.58f, h * 0.26f)
            cubicTo(w * 0.64f, h * 0.38f, w * 0.73f, h * 0.54f, w * 0.70f, h * 0.70f)
            cubicTo(w * 0.67f, h * 0.80f, w * 0.58f, h * 0.88f, w * 0.48f, h * 0.90f)
        }
        drawPath(
            path = highlightPath,
            color = Color.White.copy(alpha = 0.85f),
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun CyanDiamondIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topLeft = Offset(w * 0.22f, h * 0.15f)
        val topRight = Offset(w * 0.78f, h * 0.15f)
        val midLeft = Offset(w * 0.04f, h * 0.42f)
        val midRight = Offset(w * 0.96f, h * 0.42f)
        val bottom = Offset(w * 0.50f, h * 0.90f)

        val outerPath = Path().apply {
            moveTo(topLeft.x, topLeft.y)
            lineTo(topRight.x, topRight.y)
            lineTo(midRight.x, midRight.y)
            lineTo(bottom.x, bottom.y)
            lineTo(midLeft.x, midLeft.y)
            close()
        }
        drawPath(outerPath, color = Color(0xFF38BDF8))

        // Top center facet
        val topFacet = Path().apply {
            moveTo(topLeft.x, topLeft.y)
            lineTo(topRight.x, topRight.y)
            lineTo(w * 0.68f, h * 0.42f)
            lineTo(w * 0.32f, h * 0.42f)
            close()
        }
        drawPath(topFacet, color = Color(0xFF7DD3FC))

        // Bottom center facet
        val bottomFacet = Path().apply {
            moveTo(w * 0.32f, h * 0.42f)
            lineTo(w * 0.68f, h * 0.42f)
            lineTo(bottom.x, bottom.y)
            close()
        }
        drawPath(bottomFacet, color = Color(0xFF0284C7))

        // Right dark facet
        val rightFacet = Path().apply {
            moveTo(w * 0.68f, h * 0.42f)
            lineTo(midRight.x, midRight.y)
            lineTo(bottom.x, bottom.y)
            close()
        }
        drawPath(rightFacet, color = Color(0xFF0369A1))
    }
}
