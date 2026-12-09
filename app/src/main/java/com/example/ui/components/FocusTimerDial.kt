package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.*

@Composable
fun FocusTimerDial(
    initialMinutes: Int = 13,
    onSessionComplete: (Int, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedMinutes by remember { mutableStateOf(initialMinutes) }
    var secondsLeft by remember { mutableStateOf(initialMinutes * 60) }
    var isRunning by remember { mutableStateOf(false) }
    var isBreakMode by remember { mutableStateOf(false) }
    var currentSubject by remember { mutableStateOf("Math") }
    var showAmbientDialog by remember { mutableStateOf(false) }
    var selectedAmbient by remember { mutableStateOf("Lo-Fi Study Beats") }

    // Countdown Timer logic
    LaunchedEffect(isRunning, secondsLeft) {
        if (isRunning && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        } else if (isRunning && secondsLeft == 0) {
            isRunning = false
            onSessionComplete(selectedMinutes, currentSubject)
        }
    }

    val displayMin = secondsLeft / 60
    val displaySec = secondsLeft % 60
    val formattedTime = "%02d:%02d".format(displayMin, displaySec)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // Status chip "... focussing"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(AceGreenLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = AceGreenDark,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isRunning) "Focussing on $currentSubject" else "Ready to Focus",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = AceTextDark
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Big Analog & Digital Study Dial
        Box(
            modifier = Modifier
                .size(280.dp)
                .shadow(8.dp, CircleShape, spotColor = Color(0x3300C0FF))
                .clip(CircleShape)
                .background(Color.White)
                .pointerInput(isRunning) {
                    if (isRunning) return@pointerInput
                    detectDragGestures { change, _ ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val touch = change.position
                        val dx = touch.x - center.x
                        val dy = touch.y - center.y
                        var angleDeg = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90).toFloat()
                        if (angleDeg < 0) angleDeg += 360f

                        val mins = ((angleDeg / 360f) * 60).toInt().coerceIn(1, 60)
                        if (!isRunning) {
                            selectedMinutes = mins
                            secondsLeft = mins * 60
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Draw Dial Marks & Swept Fill
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width / 2f - 24.dp.toPx()

                // Dial track
                drawCircle(
                    color = Color(0xFFF1F5F9),
                    radius = radius,
                    style = Stroke(width = 16.dp.toPx())
                )

                // Swept active arc (Light Cyan to Sky Blue)
                val sweepFraction = (selectedMinutes.toFloat() / 60f).coerceIn(0.01f, 1f)
                val sweepAngle = sweepFraction * 360f

                drawArc(
                    color = Color(0xFFB3E5FC),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2)
                )

                // Outer progress arc line
                drawArc(
                    color = AceCyan,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                )

                // Draggable knob indicator
                val knobAngleRad = Math.toRadians((sweepAngle - 90).toDouble())
                val knobCenter = Offset(
                    center.x + radius * cos(knobAngleRad).toFloat(),
                    center.y + radius * sin(knobAngleRad).toFloat()
                )
                drawCircle(color = AceCyan, radius = 12.dp.toPx(), center = knobCenter)
                drawCircle(color = Color.White, radius = 5.dp.toPx(), center = knobCenter)

                // Minute tick marks (0, 10, 20, 30, 40, 50)
                for (i in 0 until 60 step 10) {
                    val markAngleRad = Math.toRadians(((i.toFloat() / 60f * 360f) - 90).toDouble())
                    val innerPoint = Offset(
                        center.x + (radius - 20.dp.toPx()) * cos(markAngleRad).toFloat(),
                        center.y + (radius - 20.dp.toPx()) * sin(markAngleRad).toFloat()
                    )
                    val outerPoint = Offset(
                        center.x + (radius - 8.dp.toPx()) * cos(markAngleRad).toFloat(),
                        center.y + (radius - 8.dp.toPx()) * sin(markAngleRad).toFloat()
                    )
                    drawLine(
                        color = Color(0xFF94A3B8),
                        start = innerPoint,
                        end = outerPoint,
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Dial Number Labels (0, 10, 20, 30, 40, 50)
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "0",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                )
                Text(
                    text = "10",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 22.dp, bottom = 65.dp)
                )
                Text(
                    text = "20",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 22.dp, top = 65.dp)
                )
                Text(
                    text = "30",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                )
                Text(
                    text = "40",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 22.dp, top = 65.dp)
                )
                Text(
                    text = "50",
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AceTextDark,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 22.dp, bottom = 65.dp)
                )
            }

            // Center Digital Time & Take a break button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = formattedTime,
                    fontFamily = MinecraftFontFamily,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextPixel,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isBreakMode) AceOrangeLight else Color(0xFFF1F5F9),
                    modifier = Modifier.clickable {
                        isBreakMode = !isBreakMode
                        if (isBreakMode) {
                            selectedMinutes = 5
                            secondsLeft = 5 * 60
                            isRunning = true
                        }
                    }
                ) {
                    Text(
                        text = if (isBreakMode) "Short break (5m)" else "Take a break",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isBreakMode) AceOrange else AceTextDark,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Control Row: Ambient, Pause/Play, Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ambient Music
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { showAmbientDialog = true }
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Ambient Sound",
                        tint = AceCyan,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Ambient", fontSize = 12.sp, color = AceCyan, fontWeight = FontWeight.SemiBold)
            }

            // Pause / Play Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable {
                    if (secondsLeft <= 0) secondsLeft = selectedMinutes * 60
                    isRunning = !isRunning
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isRunning) "Pause" else "Play",
                        tint = AceTextDark,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRunning) "Pause" else "Start",
                    fontSize = 12.sp,
                    color = AceTextDark,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Done Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable {
                    isRunning = false
                    val finishedMinutes = selectedMinutes - (secondsLeft / 60)
                    onSessionComplete(finishedMinutes.coerceAtLeast(1), currentSubject)
                    secondsLeft = selectedMinutes * 60
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Done",
                        tint = AceGreen,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Done", fontSize = 12.sp, color = AceGreen, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // Ambient sound dialog
    if (showAmbientDialog) {
        AlertDialog(
            onDismissRequest = { showAmbientDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    "Study Ambient Sound",
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Gentle Rain",
                        "Library Cafe",
                        "Quiet Forest",
                        "Lo-Fi Beats",
                        "Soft Waterfall"
                    ).forEach { sound ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedAmbient = sound
                                    showAmbientDialog = false
                                },
                            color = if (selectedAmbient == sound) AceGreenLight else Color(0xFFF8FAFC)
                        ) {
                            Text(
                                text = sound,
                                modifier = Modifier.padding(12.dp),
                                fontWeight = if (selectedAmbient == sound) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAmbientDialog = false }) {
                    Text("Close", color = AceGreen)
                }
            }
        )
    }
}
