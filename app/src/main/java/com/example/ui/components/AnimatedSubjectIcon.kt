package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.*

/**
 * High-fidelity animated subject icon renderer.
 * Vibrant, modern, colorful vector art matching each subject's identity.
 */
@Composable
fun AnimatedSubjectIcon(
    iconType: String,
    modifier: Modifier = Modifier.size(38.dp),
    sizeDp: Dp = 38.dp,
    animateContinuously: Boolean = false
) {
    val infiniteTransition = if (animateContinuously) {
        rememberInfiniteTransition(label = "subject_icon")
    } else null

    val rotAngle by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation"
    ) ?: remember { mutableFloatStateOf(0f) })

    val pulse by (infiniteTransition?.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    ) ?: remember { mutableFloatStateOf(1f) })

    val bounceY by (infiniteTransition?.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bounce"
    ) ?: remember { mutableFloatStateOf(0f) })

    val bubbleShift by (infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "bubbles"
    ) ?: remember { mutableFloatStateOf(0.35f) })

    val cleanType = iconType.trim().lowercase()

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        when {
            // ================= 1. GEOGRAPHY (भूगोल) =================
            cleanType.contains("geo") || cleanType.contains("globe") -> {
                val r = w * 0.42f
                // Atmosphere Glow (Inner & Outer)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF7DD3FC).copy(alpha = 0.6f),
                        0.7f to Color(0xFF0EA5E9).copy(alpha = 0.3f),
                        1.0f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = r * 1.6f
                    ),
                    radius = r * 1.6f,
                    center = Offset(cx, cy)
                )
                // Ocean with deep gradient
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF38BDF8), Color(0xFF0EA5E9), Color(0xFF0369A1)),
                        center = Offset(cx - r * 0.3f, cy - r * 0.3f),
                        radius = r * 1.8f
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
                // Continents (Textured Green)
                val land1 = Path().apply {
                    moveTo(cx - r * 0.6f, cy - r * 0.2f)
                    cubicTo(cx - r * 0.3f, cy - r * 0.8f, cx + r * 0.4f, cy - r * 0.5f, cx + r * 0.3f, cy)
                    cubicTo(cx + r * 0.5f, cy + r * 0.5f, cx - r * 0.1f, cy + r * 0.7f, cx - r * 0.6f, cy + r * 0.4f)
                    close()
                }
                drawPath(land1, brush = Brush.linearGradient(listOf(Color(0xFF86EFAC), Color(0xFF22C55E), Color(0xFF166534))))
                
                // Clouds (Semi-transparent white)
                val cloudA = Math.toRadians(rotAngle.toDouble() * 0.5)
                listOf(-0.35f to 0.15f, 0.45f to -0.25f, -0.1f to -0.5f).forEach { (ox, oy) ->
                    val x = cx + r * (ox * cos(cloudA) - oy * sin(cloudA)).toFloat()
                    val y = cy + r * (ox * sin(cloudA) + oy * cos(cloudA)).toFloat()
                    drawCircle(Color.White.copy(alpha = 0.4f), radius = r * 0.28f, center = Offset(x, y))
                }

                // Glossy reflection highlight
                drawOval(
                    color = Color.White.copy(alpha = 0.3f),
                    topLeft = Offset(cx - r * 0.7f, cy - r * 0.9f),
                    size = Size(r * 1.4f, r * 0.6f),
                    style = Fill
                )
                
                // Latitude / Longitude lines (Gold)
                drawOval(
                    color = Color(0xFFFDE047).copy(alpha = 0.3f),
                    topLeft = Offset(cx - r * 0.95f, cy - r * 0.4f),
                    size = Size(r * 1.9f, r * 0.8f),
                    style = Stroke(width = w * 0.03f)
                )
            }

            // ================= 2. HISTORY (इतिहास) =================
            cleanType.contains("hist") || cleanType.contains("helmet") || cleanType.contains("ancient") -> {
                // 3D Shadow
                drawRoundRect(Color.Black.copy(alpha = 0.15f), Offset(cx - w * 0.4f, cy - h * 0.4f + 5.dp.toPx()), Size(w * 0.8f, h * 0.8f), CornerRadius(10.dp.toPx()))

                // Ancient Scroll (Background)
                val scrollPath = Path().apply {
                    moveTo(cx - w * 0.38f, cy - h * 0.38f)
                    lineTo(cx + w * 0.28f, cy - h * 0.38f)
                    cubicTo(cx + w * 0.48f, cy - h * 0.38f, cx + w * 0.48f, cy - h * 0.18f, cx + w * 0.28f, cy - h * 0.18f)
                    lineTo(cx - w * 0.28f, cy - h * 0.18f)
                    lineTo(cx - w * 0.28f, cy + h * 0.38f)
                    lineTo(cx + w * 0.38f, cy + h * 0.38f)
                    close()
                }
                drawPath(scrollPath, brush = Brush.verticalGradient(listOf(Color(0xFFFEF3C7), Color(0xFFFDE68A), Color(0xFFF59E0B))))
                
                // Greek Pillar (Foreground - 3D Marble)
                val pTop = cy - h * 0.35f
                val pBot = cy + h * 0.35f
                val pW = w * 0.22f
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0), Color(0xFFCBD5E1))),
                    topLeft = Offset(cx - pW / 2, pTop),
                    size = Size(pW, pBot - pTop),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                // Pillar Fluting
                listOf(-0.06f, 0f, 0.06f).forEach { xOff ->
                    drawLine(Color(0xFF94A3B8), Offset(cx + w * xOff, pTop + 6.dp.toPx()), Offset(cx + w * xOff, pBot - 6.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                }
                // Capital & Base (Golden)
                drawRoundRect(Color(0xFFCA8A04), Offset(cx - pW * 0.8f, pTop - h * 0.06f), Size(pW * 1.6f, h * 0.10f), CornerRadius(4.dp.toPx()))
                drawRoundRect(Color(0xFFCA8A04), Offset(cx - pW * 0.8f, pBot - h * 0.04f), Size(pW * 1.6f, h * 0.10f), CornerRadius(4.dp.toPx()))
            }

            // ================= 3. POLITY & CONSTITUTION (भारतीय संविधान व राजव्यवस्था) =================
            cleanType.contains("polity") || cleanType.contains("gavel") || cleanType.contains("law") -> {
                // Scales of Justice / Constitution Book & Gavel
                // Central beam
                val beamY = cy - h * 0.15f
                val tilt = sin(Math.toRadians(rotAngle.toDouble() * 1.2)).toFloat() * (h * 0.08f)
                
                // Stand
                drawLine(Color(0xFF92400E), Offset(cx, cy - h * 0.38f), Offset(cx, cy + h * 0.36f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
                drawRoundRect(Color(0xFF78350F), Offset(cx - w * 0.32f, cy + h * 0.32f), Size(w * 0.64f, h * 0.10f), CornerRadius(3.dp.toPx()))

                // Balance Beam
                drawLine(Color(0xFFF59E0B), Offset(cx - w * 0.38f, beamY + tilt), Offset(cx + w * 0.38f, beamY - tilt), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                
                // Left & Right Scale Plates
                val leftPlateY = beamY + tilt + h * 0.22f
                drawLine(Color(0xFFB45309), Offset(cx - w * 0.38f, beamY + tilt), Offset(cx - w * 0.38f, leftPlateY), strokeWidth = w * 0.03f)
                drawArc(Color(0xFFFBBF24), 0f, 180f, true, Offset(cx - w * 0.48f, leftPlateY - h * 0.04f), Size(w * 0.20f, h * 0.12f))

                val rightPlateY = beamY - tilt + h * 0.22f
                drawLine(Color(0xFFB45309), Offset(cx + w * 0.38f, beamY - tilt), Offset(cx + w * 0.38f, rightPlateY), strokeWidth = w * 0.03f)
                drawArc(Color(0xFFFBBF24), 0f, 180f, true, Offset(cx + w * 0.28f, rightPlateY - h * 0.04f), Size(w * 0.20f, h * 0.12f))
            }

            // ================= 4. ECONOMY & COMMERCE (अर्थव्यवस्था व वाणिज्य) =================
            cleanType.contains("econ") || cleanType.contains("rupee") || cleanType.contains("finance") -> {
                // Golden ₹ Rupee Coin with Ascending Bar Chart
                // Back Glow
                drawCircle(Color(0xFFFEF08A).copy(alpha = 0.5f), radius = w * 0.46f, center = Offset(cx, cy))
                
                // Outer Coin
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFCA8A04))),
                    radius = w * 0.40f,
                    center = Offset(cx, cy)
                )
                drawCircle(Color(0xFFEAB308), radius = w * 0.33f, center = Offset(cx, cy))
                
                // Rupee Symbol ₹ Lines
                val topY = cy - h * 0.18f
                val midY = cy - h * 0.06f
                // Top Bars
                drawLine(Color(0xFF713F12), Offset(cx - w * 0.20f, topY), Offset(cx + w * 0.20f, topY), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                drawLine(Color(0xFF713F12), Offset(cx - w * 0.20f, midY), Offset(cx + w * 0.14f, midY), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                // R Curve & Leg
                val rPath = Path().apply {
                    moveTo(cx - w * 0.08f, topY)
                    lineTo(cx - w * 0.08f, cy + h * 0.04f)
                    cubicTo(cx + w * 0.18f, cy + h * 0.04f, cx + w * 0.18f, topY, cx - w * 0.08f, topY)
                }
                drawPath(rPath, Color(0xFF713F12), style = Stroke(width = w * 0.06f))
                drawLine(Color(0xFF713F12), Offset(cx - w * 0.02f, cy + h * 0.02f), Offset(cx + w * 0.18f, cy + h * 0.22f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)

                // Growth Arrow Sparkle
                val arrowX = cx + w * 0.26f
                val arrowY = cy - h * 0.24f
                drawCircle(Color.White, radius = w * 0.045f, center = Offset(arrowX, arrowY))
            }

            // ================= 5. MATHEMATICS (गणित) =================
            cleanType.contains("math") || cleanType.contains("pi") || cleanType.contains("calc") -> {
                // 3D Glassy Neon Pi with floating symbols
                // Inner Glow
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFF10B981).copy(alpha = 0.3f), Color.Transparent)),
                    radius = w * 0.5f,
                    center = Offset(cx, cy)
                )
                
                val piTop = cy - h * 0.25f
                val piBot = cy + h * 0.25f
                
                // Pi Symbol Shadow
                val shadowOff = 4.dp.toPx()
                drawLine(Color.Black.copy(alpha = 0.1f), Offset(cx - w * 0.26f + shadowOff, piTop + shadowOff), Offset(cx + w * 0.26f + shadowOff, piTop + shadowOff), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
                
                // Pi Symbol (Neon 3D)
                drawLine(Color(0xFF059669), Offset(cx - w * 0.26f, piTop), Offset(cx + w * 0.26f, piTop), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
                drawLine(Color(0xFF059669), Offset(cx - w * 0.12f, piTop), Offset(cx - w * 0.18f, piBot), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                drawLine(Color(0xFF059669), Offset(cx + w * 0.12f, piTop), Offset(cx + w * 0.14f, piBot), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                
                // Highlighting top face
                drawLine(Color(0xFF34D399), Offset(cx - w * 0.24f, piTop - 2.dp.toPx()), Offset(cx + w * 0.24f, piTop - 2.dp.toPx()), strokeWidth = w * 0.04f, cap = StrokeCap.Round)
                
                // Floating math symbols (+, x)
                val symOff = sin(Math.toRadians(rotAngle.toDouble())).toFloat() * 5.dp.toPx()
                drawCircle(Color(0xFFFBBF24), radius = w * 0.06f, center = Offset(cx - w * 0.35f, cy - h * 0.2f + symOff))
                drawCircle(Color(0xFF3B82F6), radius = w * 0.05f, center = Offset(cx + w * 0.35f, cy + h * 0.2f - symOff))
            }

            // ================= 6. REASONING & APTITUDE (रीजनिंग व तर्कशक्ति) =================
            cleanType.contains("reasoning") || cleanType.contains("brain") || cleanType.contains("logic") -> {
                // 3D Glowing Neon Brain with puzzle gears
                val brainPulse = 1f + sin(Math.toRadians(rotAngle.toDouble() * 2)).toFloat() * 0.05f
                
                // Left & Right Lobe with deep depth
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFF472B6).copy(alpha = 0.4f), Color.Transparent)),
                    radius = w * 0.5f,
                    center = Offset(cx, cy)
                )

                val leftLobe = Path().apply {
                    moveTo(cx - w * 0.02f, cy - h * 0.35f)
                    cubicTo(cx - w * 0.45f, cy - h * 0.40f, cx - w * 0.50f, cy + h * 0.15f, cx - w * 0.35f, cy + h * 0.30f)
                    cubicTo(cx - w * 0.20f, cy + h * 0.45f, cx - w * 0.05f, cy + h * 0.30f, cx - w * 0.02f, cy + h * 0.30f)
                    close()
                }
                drawPath(leftLobe, brush = Brush.linearGradient(listOf(Color(0xFFF472B6), Color(0xFFDB2777))))

                val rightLobe = Path().apply {
                    moveTo(cx + w * 0.02f, cy - h * 0.35f)
                    cubicTo(cx + w * 0.45f, cy - h * 0.40f, cx + w * 0.50f, cy + h * 0.15f, cx + w * 0.35f, cy + h * 0.30f)
                    cubicTo(cx + w * 0.20f, cy + h * 0.45f, cx + w * 0.05f, cy + h * 0.30f, cx + w * 0.02f, cy + h * 0.30f)
                    close()
                }
                drawPath(rightLobe, brush = Brush.linearGradient(listOf(Color(0xFFC084FC), Color(0xFF9333EA))))

                // Glowing synapses (Dots)
                listOf(-0.2f to -0.1f, 0.2f to -0.1f, -0.1f to 0.2f, 0.1f to 0.2f).forEach { (ox, oy) ->
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = 2.dp.toPx() * brainPulse, center = Offset(cx + w * ox, cy + h * oy))
                }
                
                // Puzzle gear at center
                drawCircle(Color(0xFFFEF3C7), radius = w * 0.1f, center = Offset(cx, cy - h * 0.1f))
                drawCircle(Color(0xFFF59E0B), radius = w * 0.06f, center = Offset(cx, cy - h * 0.1f))
            }

            // ================= 7. BIOLOGY (जीव विज्ञान) =================
            cleanType.contains("bio") || cleanType.contains("dna") -> {
                // Double Helix DNA Strand with Genetic Base Pairs
                val numPoints = 8
                val stepH = (h * 0.74f) / numPoints
                val startY = cy - h * 0.37f

                for (i in 0..numPoints) {
                    val angle = Math.toRadians((rotAngle * 1.5 + i * 45).toDouble())
                    val xOffset = (w * 0.32f * sin(angle)).toFloat()
                    val y = startY + i * stepH

                    // Rung Connecting Strands
                    drawLine(
                        Color(0xFF93C5FD).copy(alpha = 0.8f),
                        Offset(cx - xOffset, y),
                        Offset(cx + xOffset, y),
                        strokeWidth = w * 0.035f
                    )

                    // Strand 1 (Cyan/Teal Node)
                    drawCircle(Color(0xFF06B6D4), radius = w * 0.055f, center = Offset(cx - xOffset, y))
                    // Strand 2 (Rose/Pink Node)
                    drawCircle(Color(0xFFF43F5E), radius = w * 0.055f, center = Offset(cx + xOffset, y))
                }
            }

            // ================= 8. CHEMISTRY (रसायन विज्ञान) =================
            cleanType.contains("chem") || cleanType.contains("flask") -> {
                // Laboratory Conical Flask with Glowing Purple-Blue Liquid & Bubbles
                val flask = Path().apply {
                    moveTo(cx - w * 0.12f, cy - h * 0.40f)
                    lineTo(cx + w * 0.12f, cy - h * 0.40f)
                    lineTo(cx + w * 0.12f, cy - h * 0.14f)
                    lineTo(cx + w * 0.42f, cy + h * 0.34f)
                    cubicTo(cx + w * 0.44f, cy + h * 0.44f, cx + w * 0.34f, cy + h * 0.44f, cx + w * 0.28f, cy + h * 0.44f)
                    lineTo(cx - w * 0.28f, cy + h * 0.44f)
                    cubicTo(cx - w * 0.34f, cy + h * 0.44f, cx - w * 0.44f, cy + h * 0.44f, cx - w * 0.42f, cy + h * 0.34f)
                    lineTo(cx - w * 0.12f, cy - h * 0.14f)
                    close()
                }

                val liquid = Path().apply {
                    val fillTop = cy + h * 0.06f
                    moveTo(cx - w * 0.26f, fillTop)
                    lineTo(cx + w * 0.26f, fillTop)
                    lineTo(cx + w * 0.42f, cy + h * 0.34f)
                    lineTo(cx + w * 0.28f, cy + h * 0.44f)
                    lineTo(cx - w * 0.28f, cy + h * 0.44f)
                    lineTo(cx - w * 0.42f, cy + h * 0.34f)
                    close()
                }
                drawPath(liquid, brush = Brush.verticalGradient(listOf(Color(0xFFC084FC), Color(0xFF7E22CE))))
                drawPath(flask, Color(0xFF6B21A8), style = Stroke(width = w * 0.055f))
                
                // Glass shine
                drawLine(Color.White.copy(alpha = 0.5f), Offset(cx - w * 0.08f, cy - h * 0.35f), Offset(cx - w * 0.08f, cy - h * 0.12f), strokeWidth = w * 0.025f)

                // Animated Bubbles
                listOf(-0.08f to 0.4f, 0.06f to 0.7f, 0.16f to 0.3f).forEachIndexed { i, (xOff, speed) ->
                    val bY = 0.38f - ((bubbleShift * speed + i * 0.33f) % 0.5f)
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = w * (0.035f + i * 0.01f), center = Offset(cx + w * xOff, cy + h * bY))
                }
            }

            // ================= 9. PHYSICS (भौतिक विज्ञान) =================
            cleanType.contains("physics") || cleanType.contains("atom") -> {
                // Quantum Orbital Atom with Orbiting Electrons
                // Center Nucleus
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFF059669), Color(0xFF064E3B))),
                    radius = w * 0.14f,
                    center = Offset(cx, cy)
                )
                drawCircle(Color.White, radius = w * 0.045f, center = Offset(cx - w * 0.03f, cy - h * 0.03f))

                // Orbit 1
                drawOval(
                    Color(0xFF34D399),
                    topLeft = Offset(cx - w * 0.42f, cy - h * 0.15f),
                    size = Size(w * 0.84f, h * 0.30f),
                    style = Stroke(width = w * 0.035f)
                )

                // Electron 1
                val e1A = Math.toRadians((rotAngle * 1.8).toDouble())
                val e1X = cx + (w * 0.42f * cos(e1A)).toFloat()
                val e1Y = cy + (h * 0.15f * sin(e1A)).toFloat()
                drawCircle(Color(0xFF10B981), radius = w * 0.05f, center = Offset(e1X, e1Y))

                // Orbit 2 (Tilted)
                val e2A = Math.toRadians((rotAngle * 1.5 + 120).toDouble())
                val e2X = cx + (w * 0.35f * cos(e2A)).toFloat()
                val e2Y = cy + (h * 0.35f * sin(e2A)).toFloat()
                drawCircle(Color(0xFF0F766E), radius = w * 0.05f, center = Offset(e2X, e2Y))
            }

            // ================= 10. ENVIRONMENT & ECOLOGY (पर्यावरण) =================
            cleanType.contains("env") || cleanType.contains("leaf") || cleanType.contains("ecology") -> {
                // Eco Green Leaf with Dewdrops
                val leaf = Path().apply {
                    moveTo(cx - w * 0.34f, cy + h * 0.34f)
                    cubicTo(cx - w * 0.44f, cy - h * 0.10f, cx - h * 0.10f, cy - h * 0.42f, cx + w * 0.36f, cy - h * 0.38f)
                    cubicTo(cx + w * 0.42f, cy - h * 0.08f, cx + w * 0.12f, cy + h * 0.30f, cx - w * 0.34f, cy + h * 0.34f)
                    close()
                }
                drawPath(leaf, brush = Brush.linearGradient(listOf(Color(0xFF86EFAC), Color(0xFF22C55E), Color(0xFF15803D))))
                
                // Main vein
                drawLine(Color(0xFFDCFCE7), Offset(cx - w * 0.34f, cy + h * 0.34f), Offset(cx + w * 0.34f, cy - h * 0.36f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
                // Dewdrop
                drawCircle(Color.White.copy(alpha = 0.9f), radius = w * 0.055f, center = Offset(cx + w * 0.06f, cy - h * 0.08f))
            }

            // ================= 11. STATIC GK & MONUMENTS (सामान्य ज्ञान) =================
            cleanType.contains("gk") || cleanType.contains("landmark") || cleanType.contains("general") -> {
                // India Gate / Taj Mahal Monument Dome with Tricolor aura
                val domeTop = cy - h * 0.38f
                val wallTop = cy - h * 0.06f
                val baseBot = cy + h * 0.36f

                // Dome
                val monument = Path().apply {
                    moveTo(cx - w * 0.36f, baseBot)
                    lineTo(cx - w * 0.36f, wallTop)
                    cubicTo(cx - w * 0.36f, domeTop, cx + w * 0.36f, domeTop, cx + w * 0.36f, wallTop)
                    lineTo(cx + w * 0.36f, baseBot)
                    close()
                }
                drawPath(monument, brush = Brush.verticalGradient(listOf(Color(0xFFFB923C), Color(0xFFEA580C))))

                // Arch doorway
                drawArc(Color(0xFF431407), 180f, 180f, true, Offset(cx - w * 0.16f, cy + h * 0.04f), Size(w * 0.32f, h * 0.32f))
                
                // Spire Finial Top
                drawLine(Color(0xFFFEF08A), Offset(cx, domeTop - h * 0.10f), Offset(cx, domeTop), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
                drawCircle(Color(0xFFFEF08A), radius = w * 0.045f, center = Offset(cx, domeTop - h * 0.10f))
            }

            // ================= 12. ENGLISH LANGUAGE & LITERATURE (अंग्रेजी) =================
            cleanType.contains("english") || cleanType.contains("grammar") || cleanType.contains("vocab") -> {
                // Open Book with Quill Pen & 'A'
                // Open Book Left & Right Pages
                val bookLeft = Path().apply {
                    moveTo(cx, cy - h * 0.28f)
                    cubicTo(cx - w * 0.20f, cy - h * 0.32f, cx - w * 0.38f, cy - h * 0.22f, cx - w * 0.42f, cy - h * 0.20f)
                    lineTo(cx - w * 0.42f, cy + h * 0.26f)
                    cubicTo(cx - w * 0.38f, cy + h * 0.24f, cx - w * 0.20f, cy + h * 0.18f, cx, cy + h * 0.24f)
                    close()
                }
                drawPath(bookLeft, brush = Brush.linearGradient(listOf(Color(0xFF60A5FA), Color(0xFF2563EB))))

                val bookRight = Path().apply {
                    moveTo(cx, cy - h * 0.28f)
                    cubicTo(cx + w * 0.20f, cy - h * 0.32f, cx + w * 0.38f, cy - h * 0.22f, cx + w * 0.42f, cy - h * 0.20f)
                    lineTo(cx + w * 0.42f, cy + h * 0.26f)
                    cubicTo(cx + w * 0.38f, cy + h * 0.24f, cx + w * 0.20f, cy + h * 0.18f, cx, cy + h * 0.24f)
                    close()
                }
                drawPath(bookRight, brush = Brush.linearGradient(listOf(Color(0xFF93C5FD), Color(0xFF3B82F6))))

                // Center Spine
                drawLine(Color(0xFF1E3A8A), Offset(cx, cy - h * 0.28f), Offset(cx, cy + h * 0.24f), strokeWidth = w * 0.05f)
                
                // Quill pen diagonal
                drawLine(Color(0xFFF59E0B), Offset(cx + w * 0.28f, cy - h * 0.38f), Offset(cx - w * 0.05f, cy + h * 0.05f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
            }

            // ================= 13. HINDI LANGUAGE (हिंदी) =================
            cleanType.contains("hindi") || cleanType.contains("varnamala") -> {
                // Saffron Parchment with 'अ' Devanagari character
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFF7ED), Color(0xFFFFEDD5))),
                    topLeft = Offset(cx - w * 0.42f, cy - h * 0.40f),
                    size = Size(w * 0.84f, h * 0.80f),
                    cornerRadius = CornerRadius(8.dp.toPx())
                )
                drawRoundRect(
                    Color(0xFFEA580C),
                    topLeft = Offset(cx - w * 0.42f, cy - h * 0.40f),
                    size = Size(w * 0.84f, h * 0.80f),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(width = w * 0.045f)
                )
                // 'अ' Devanagari Shirorekha & 3 curve
                drawLine(Color(0xFFC2410C), Offset(cx - w * 0.24f, cy - h * 0.22f), Offset(cx + w * 0.24f, cy - h * 0.22f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
                drawLine(Color(0xFFC2410C), Offset(cx + w * 0.12f, cy - h * 0.22f), Offset(cx + w * 0.12f, cy + h * 0.26f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
                // Mid connecting bar
                drawLine(Color(0xFFC2410C), Offset(cx - w * 0.05f, cy + h * 0.02f), Offset(cx + w * 0.12f, cy + h * 0.02f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
            }

            // ================= 14. COMPUTER & IT (कंप्यूटर व कोडिंग) =================
            cleanType.contains("comp") || cleanType.contains("tech") || cleanType.contains("code") || cleanType.contains("python") -> {
                // Laptop / Terminal Screen with Code <>
                drawRoundRect(
                    Color(0xFF0F172A),
                    topLeft = Offset(cx - w * 0.38f, cy - h * 0.36f),
                    size = Size(w * 0.76f, h * 0.54f),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    Color(0xFF38BDF8),
                    topLeft = Offset(cx - w * 0.38f, cy - h * 0.36f),
                    size = Size(w * 0.76f, h * 0.54f),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = w * 0.035f)
                )
                // Laptop Base
                drawRoundRect(Color(0xFF64748B), Offset(cx - w * 0.46f, cy + h * 0.18f), Size(w * 0.92f, h * 0.08f), CornerRadius(2.dp.toPx()))

                // Neon Code Prompt >_
                drawLine(Color(0xFF22C55E), Offset(cx - w * 0.22f, cy - h * 0.16f), Offset(cx - w * 0.10f, cy - h * 0.06f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
                drawLine(Color(0xFF22C55E), Offset(cx - w * 0.10f, cy - h * 0.06f), Offset(cx - w * 0.22f, cy + h * 0.04f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
                drawLine(Color(0xFF38BDF8), Offset(cx - w * 0.04f, cy + h * 0.04f), Offset(cx + w * 0.16f, cy + h * 0.04f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
            }

            // ================= 15. ALL SUBJECTS / DEFAULT CALENDAR (सभी विषय) =================
            else -> {
                // Multi-colored Master Learning Grid with Sparkle
                val boxR = w * 0.14f
                val colors = listOf(Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEC4899))
                val offsets = listOf(
                    Offset(cx - w * 0.22f, cy - h * 0.22f),
                    Offset(cx + w * 0.22f, cy - h * 0.22f),
                    Offset(cx - w * 0.22f, cy + h * 0.22f),
                    Offset(cx + w * 0.22f, cy + h * 0.22f)
                )
                offsets.forEachIndexed { i, off ->
                    drawCircle(colors[i], radius = boxR * pulse, center = off)
                }
                // Center Star / Sparkle
                drawCircle(Color.White, radius = w * 0.07f, center = Offset(cx, cy))
            }
        }
    }
}
