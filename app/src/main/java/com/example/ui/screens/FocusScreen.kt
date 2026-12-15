package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AppRepository
import com.example.ui.components.AnimatedSubjectIcon
import com.example.ui.components.bouncyClick
import com.example.ui.theme.*
import com.example.util.NotificationHelper
import kotlinx.coroutines.delay
import kotlin.math.*

/**
 * Exact replica of Canva Page 1 Focus Screen:
 * - Top Bar: Hamburger, AceYourExam, Flame streak (0), Diamonds (0)
 * - Subheader: [ ✕ ] close button, [Dino] --- focussing pill
 * - Real-Time Rotatable Clock Dial with 0, 10, 20, 30, 40, 50 numerals
 * - Light-blue swept sector & draggable circular knob
 * - Center: Large digital time (13:00) in Minecraft font + "Take a break" button
 * - 3 Floating Action Controls: Ambient (🎵), Pause/Resume (⏸), Done (✓)
 * - Today's Activity: 2h 2min with Math (50min), History (13min), English (3min)
 */
@Composable
fun FocusScreen(
    repository: AppRepository,
    onNavigateToTests: () -> Unit = {}
) {
    // Persistent Timer State: Load saved state from repository so timer resumes where user stopped
    val context = LocalContext.current
    // Persistent Timer State: Load saved state from repository (defaults to 0:00, stays on until manually stopped)
    val savedSecondsLeft by repository.savedFocusSecondsLeft.collectAsState()
    val savedSelectedMinutes by repository.savedFocusSelectedMinutes.collectAsState()
    val savedSubject by repository.savedFocusSubject.collectAsState()
    val savedHasStarted by repository.savedFocusHasStarted.collectAsState()
    val savedIsRunning by repository.savedFocusIsRunning.collectAsState()
    val focusEndTimestampMs by repository.focusEndTimestampMs.collectAsState()

    var selectedMinutes by remember { mutableIntStateOf(savedSelectedMinutes) }
    var secondsLeft by remember { mutableIntStateOf(savedSecondsLeft) }
    var isRunning by remember { mutableStateOf(savedIsRunning) }
    var hasStarted by remember { mutableStateOf(savedHasStarted) }
    var isBreakMode by remember { mutableStateOf(false) }
    var selectedSubject by remember { mutableStateOf(savedSubject) }
    var showAmbientDialog by remember { mutableStateOf(false) }
    var selectedAmbient by remember { mutableStateOf("Lo-Fi Deep Focus Beats") }
    var isAmbientActive by remember { mutableStateOf(false) }
    var showSubjectDialog by remember { mutableStateOf(false) }

    val availableSubjects = listOf(
        "Math", "Test", "History", "English", "Science", "Physics",
        "Chemistry", "Reasoning", "Aptitude", "Python", "General Knowledge",
        "Biology", "Economics", "Geography", "Polity"
    )

    // Check if a session was running when app was closed/backgrounded (timer never stops until manually closed)
    LaunchedEffect(Unit) {
        if (savedIsRunning && focusEndTimestampMs > 0L) {
            val now = System.currentTimeMillis()
            val diffSecs = ((focusEndTimestampMs - now) / 1000L).toInt()
            if (diffSecs > 0) {
                secondsLeft = diffSecs
                isRunning = true
                hasStarted = true
            } else {
                // Completed while away
                secondsLeft = 0
                isRunning = false
                hasStarted = true
                repository.logFocusSession(selectedMinutes.coerceAtLeast(1), selectedSubject)
                repository.claimDailyStreak()
                NotificationHelper.sendNotification(
                    context,
                    "Study Session Complete",
                    "Your $selectedSubject focus session finished and your streak was updated."
                )
            }
        }
    }

    // Save timer state whenever it changes so user can resume exactly from where they stopped
    LaunchedEffect(secondsLeft, selectedMinutes, selectedSubject, hasStarted, isRunning) {
        repository.saveFocusTimerState(secondsLeft, selectedMinutes, selectedSubject, hasStarted, isRunning)
    }

    // Repository states for Today's Activity
    val userStreak by repository.userStreak.collectAsState()
    val userDiamonds by repository.userDiamonds.collectAsState()
    val mathMins by repository.mathMinutes.collectAsState()
    val historyMins by repository.historyMinutes.collectAsState()
    val englishMins by repository.englishMinutes.collectAsState()

    // Real MediaPlayer integration for ambient soundscapes with exact pause/resume timestamp retention
    var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var lastAudioPosition by remember { mutableIntStateOf(0) }
    var ambientTracks by remember { mutableStateOf(listOf(
        Pair("Lo-Fi Deep Focus Beats", "https://stream.zeno.fm/f3wvbbqmdg8uv"),
        Pair("Rain & Thunderstorms", "https://actions.google.com/sounds/v1/weather/rain_heavy_loud.ogg"),
        Pair("Peaceful Library & Study Cafe", "https://actions.google.com/sounds/v1/ambiences/coffee_shop.ogg"),
        Pair("Gentle Ocean Waves", "https://actions.google.com/sounds/v1/water/waves_crashing.ogg"),
        Pair("Mountain Forest Breeze", "https://actions.google.com/sounds/v1/environments/forest_birds.ogg")
    )) }

    // Fetch audio tracks from Firebase Firestore collections only when online catalog mode is enabled
    LaunchedEffect(Unit) {
        if (com.example.data.LocalModeConfig.OFFLINE_CATALOG_ONLY) return@LaunchedEffect
        try {
            val db = repository.db
            val handleSnap: (com.google.firebase.firestore.QuerySnapshot?, com.google.firebase.firestore.FirebaseFirestoreException?) -> Unit = { snap, err ->
                if (err == null && snap != null && !snap.isEmpty) {
                    val list = mutableListOf<Pair<String, String>>()
                    for (doc in snap.documents) {
                        val name = doc.getString("name") ?: doc.getString("title") ?: doc.id
                        val link = doc.getString("link") ?: doc.getString("audioUrl") ?: doc.getString("url") ?: doc.getString("audio_url") ?: ""
                        if (link.isNotBlank()) {
                            list.add(Pair(name, link))
                        }
                    }
                    if (list.isNotEmpty()) {
                        ambientTracks = (list + ambientTracks).distinctBy { it.first }
                    }
                }
            }
            db.collection("ambient_music").addSnapshotListener(handleSnap)
            db.collection("focus_music").addSnapshotListener(handleSnap)
            db.collection("songs").addSnapshotListener(handleSnap)
        } catch (_: Exception) {}
    }

    // Playback logic: Audio plays in background while timer runs, pauses when paused, and resumes from exact same position
    LaunchedEffect(isAmbientActive, selectedAmbient, isRunning) {
        try {
            if (isAmbientActive && isRunning) {
                val matchUrl = ambientTracks.find { it.first == selectedAmbient }?.second ?: ambientTracks.firstOrNull()?.second
                if (!matchUrl.isNullOrBlank()) {
                    if (mediaPlayer == null) {
                        val mp = android.media.MediaPlayer().apply {
                            setDataSource(matchUrl)
                            isLooping = true
                            prepareAsync()
                            setOnPreparedListener {
                                if (lastAudioPosition > 0) seekTo(lastAudioPosition)
                                start()
                            }
                        }
                        mediaPlayer = mp
                    } else if (mediaPlayer?.isPlaying == false) {
                        if (lastAudioPosition > 0) mediaPlayer?.seekTo(lastAudioPosition)
                        mediaPlayer?.start()
                    }
                }
            } else {
                // Pause audio when timer is paused or ambient toggled off, remember exact position
                if (mediaPlayer?.isPlaying == true) {
                    lastAudioPosition = mediaPlayer?.currentPosition ?: 0
                    mediaPlayer?.pause()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    lastAudioPosition = mediaPlayer?.currentPosition ?: 0
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {}
        }
    }

    // Monotonic Countdown Timer (counts exact seconds, immune to clock changes)
    var targetEndTimeMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isRunning) {
        if (isRunning) {
            targetEndTimeMs = android.os.SystemClock.elapsedRealtime() + (secondsLeft * 1000L)
            repository.startFocusTimerPersistent(secondsLeft, selectedMinutes, selectedSubject)

            while (isRunning) {
                delay(250L)
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                val diffMs = targetEndTimeMs - nowElapsed
                if (diffMs <= 0L) {
                    secondsLeft = 0
                    isRunning = false
                    repository.resetFocusTimerState(0)
                    NotificationHelper.cancelFocusNotification(context)
                    if (!isBreakMode) {
                        repository.logFocusSessionSeconds((selectedMinutes.coerceAtLeast(1)) * 60, selectedSubject)
                        repository.claimDailyStreak()
                    }
                    break
                } else {
                    val newSecsLeft = ((diffMs + 999L) / 1000L).toInt()
                    if (newSecsLeft != secondsLeft) {
                        secondsLeft = newSecsLeft
                        val curMin = secondsLeft / 60
                        val curSec = secondsLeft % 60
                        NotificationHelper.showOngoingFocusNotification(
                            context,
                            "%02d:%02d".format(curMin, curSec),
                            selectedSubject
                        )
                    }
                }
            }
        } else {
            NotificationHelper.cancelFocusNotification(context)
        }
    }

    val displayMin = secondsLeft / 60
    val displaySec = secondsLeft % 60
    val formattedTime = if (secondsLeft <= 0 && !hasStarted) "00:00" else "%02d:%02d".format(displayMin, displaySec)

    // Calculate real-time swept angle based on remaining seconds
    val totalTimeSeconds = (selectedMinutes * 60).coerceAtLeast(1)
    val currentFraction = if (selectedMinutes <= 0) 0f else (secondsLeft.toFloat() / totalTimeSeconds.toFloat()).coerceIn(0f, 1f)
    val sweepAngle = (selectedMinutes.toFloat() / 60f * 360f) * currentFraction

    val subjectSecondsMap by repository.subjectSecondsMap.collectAsState()

    // Sum of activity in exact seconds
    val totalActivitySecs = subjectSecondsMap.values.sum()
    val actHours = totalActivitySecs / 3600
    val actMins = (totalActivitySecs % 3600) / 60
    val actSecs = totalActivitySecs % 60
    val totalActivityFormatted = when {
        actHours > 0 -> "${actHours}h ${actMins}m ${actSecs}s"
        actMins > 0 -> "${actMins}m ${actSecs}s"
        else -> "${actSecs}s"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .navigationBarsPadding()
    ) {
        // Living Undulating Water Wave Background — animate continuously ONLY while timer is running
        val waterTransition = if (isRunning) rememberInfiniteTransition(label = "water_wave") else null
        val wavePhase by (waterTransition?.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI.toFloat()),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        ) ?: remember { mutableFloatStateOf(0.8f) })
        val waveBobbing by (waterTransition?.animateFloat(
            initialValue = -6f,
            targetValue = 6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_bob"
        ) ?: remember { mutableFloatStateOf(0f) })

        val rearWavePath = remember { androidx.compose.ui.graphics.Path() }
        val frontWavePath = remember { androidx.compose.ui.graphics.Path() }
        val foamWavePath = remember { androidx.compose.ui.graphics.Path() }
        val rearWaveBrush = remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFB2D8D8).copy(alpha = 0.40f),
                    Color(0xFF90C2B6).copy(alpha = 0.55f)
                )
            )
        }
        val frontWaveBrush = remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFC8DCD3).copy(alpha = 0.70f),
                    Color(0xFFA5C4B8).copy(alpha = 0.85f)
                )
            )
        }
        val foamStroke = remember { androidx.compose.ui.graphics.drawscope.Stroke(width = 3.5f) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.50f)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height

            // 1. Deep Ocean Rear Wave (Flowing softly)
            rearWavePath.reset()
            val rearStartY = h * 0.28f + (sin(wavePhase.toDouble()).toFloat() * 12f) + waveBobbing
            rearWavePath.moveTo(0f, rearStartY)
            rearWavePath.cubicTo(
                w * 0.28f,
                h * 0.12f + (cos((wavePhase + 1.2f).toDouble()).toFloat() * 16f),
                w * 0.68f,
                h * 0.38f + (sin((wavePhase + 2.4f).toDouble()).toFloat() * 16f),
                w,
                h * 0.22f + (cos((wavePhase + 0.8f).toDouble()).toFloat() * 12f)
            )
            rearWavePath.lineTo(w, h)
            rearWavePath.lineTo(0f, h)
            rearWavePath.close()
            drawPath(path = rearWavePath, brush = rearWaveBrush)

            // 2. Main Foreground Living Water Wave (Undulating & rippling)
            val frontStartY = h * 0.20f + (cos(wavePhase.toDouble()).toFloat() * 14f)
            val frontCp1X = w * 0.35f
            val frontCp1Y = h * 0.05f + (sin(wavePhase.toDouble()).toFloat() * 18f) - waveBobbing
            val frontCp2X = w * 0.65f
            val frontCp2Y = h * 0.36f + (cos((wavePhase + 1.5f).toDouble()).toFloat() * 18f) + waveBobbing
            val frontEndY = h * 0.14f + (sin((wavePhase + 0.5f).toDouble()).toFloat() * 14f)

            frontWavePath.reset()
            frontWavePath.moveTo(0f, frontStartY)
            frontWavePath.cubicTo(frontCp1X, frontCp1Y, frontCp2X, frontCp2Y, w, frontEndY)
            frontWavePath.lineTo(w, h)
            frontWavePath.lineTo(0f, h)
            frontWavePath.close()
            drawPath(path = frontWavePath, brush = frontWaveBrush)

            // 3. Shimmering Water Foam Highlight along the crest
            foamWavePath.reset()
            foamWavePath.moveTo(0f, frontStartY)
            foamWavePath.cubicTo(frontCp1X, frontCp1Y, frontCp2X, frontCp2Y, w, frontEndY)
            drawPath(
                path = foamWavePath,
                color = Color.White.copy(alpha = 0.5f),
                style = foamStroke
            )
        }

        com.example.ui.components.ScreenEnterMotion(
            style = com.example.ui.components.EntranceStyle.RISE_UP
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // ================= 2. SUBHEADER: Interactive Subject Selector Pill =================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .border(2.dp, Color.Black, RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .clickable { showSubjectDialog = true }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFEF3C7)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_opening_splash_dino),
                                contentDescription = "Ace Dino Mascot",
                                modifier = Modifier.size(32.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBreakMode) {
                                if (isRunning) "On break ($selectedSubject)" else "Break ready"
                            } else {
                                if (isRunning) "Focussing ($selectedSubject)" else "$selectedSubject (Tap to change)"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F4739)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select Subject",
                            tint = Color(0xFF0F4739),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ================= 3. REAL-TIME CLOCK DIAL WIDGET =================
            Box(
                modifier = Modifier
                    .size(310.dp)
                    .shadow(10.dp, CircleShape, spotColor = Color(0x3300C0FF))
                    .clip(CircleShape)
                    .background(Color.White)
                    .pointerInput(isRunning) {
                        if (isRunning) return@pointerInput
                        // User can tap or drag anywhere on dial to set or adjust time whenever timer is stopped or paused
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun updateAngle(pos: Offset) {
                                if (isRunning) return
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val dx = pos.x - center.x
                                val dy = pos.y - center.y
                                var angleDeg = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90).toFloat()
                                if (angleDeg < 0) angleDeg += 360f

                                val mins = ((angleDeg / 360f) * 60).toInt().coerceIn(1, 60)
                                selectedMinutes = mins
                                secondsLeft = mins * 60
                                targetEndTimeMs = 0L
                                isBreakMode = false
                                isRunning = false
                                repository.pauseFocusTimerPersistent(mins * 60)
                            }
                            updateAngle(down.position)
                            drag(down.id) { change ->
                                change.consume()
                                updateAngle(change.position)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // Dial Canvas: Tick marks, Light-Blue Swept Sector, Outer Border, Knobs
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.width / 2f - 26.dp.toPx()

                    // Background white face circle with thin border
                    drawCircle(
                        color = Color.White,
                        radius = radius + 8.dp.toPx()
                    )

                    // Swept active sector (Mint Green)
                    if (sweepAngle > 0.5f) {
                        drawArc(
                            color = Color(0xFFC8DCD3),
                            startAngle = -90f,
                            sweepAngle = sweepAngle,
                            useCenter = true,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2)
                        )
                    }

                    // Circular rim track border
                    drawCircle(
                        color = Color(0xFFF1F5F9),
                        radius = radius,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    // Minute tick marks (every 5 mins: inner to outer lines)
                    for (i in 0 until 60 step 5) {
                        val isMajor = (i % 10 == 0)
                        val markAngleRad = Math.toRadians(((i.toFloat() / 60f * 360f) - 90).toDouble())
                        val innerLen = if (isMajor) 14.dp.toPx() else 8.dp.toPx()
                        val innerPoint = Offset(
                            center.x + (radius - innerLen) * cos(markAngleRad).toFloat(),
                            center.y + (radius - innerLen) * sin(markAngleRad).toFloat()
                        )
                        val outerPoint = Offset(
                            center.x + radius * cos(markAngleRad).toFloat(),
                            center.y + radius * sin(markAngleRad).toFloat()
                        )

                        drawLine(
                            color = Color(0xFFCBD5E1),
                            start = innerPoint,
                            end = outerPoint,
                            strokeWidth = (if (isMajor) 2f else 1.2f).dp.toPx()
                        )
                    }

                    // Draggable Green Knob Indicator on Outer Rim at current minute
                    if (sweepAngle > 0.5f) {
                        val knobAngleRad = Math.toRadians((sweepAngle - 90).toDouble())
                        val knobCenter = Offset(
                            center.x + radius * cos(knobAngleRad).toFloat(),
                            center.y + radius * sin(knobAngleRad).toFloat()
                        )
                        drawCircle(
                            color = Color(0xFF0F4739),
                            radius = 14.dp.toPx(),
                            center = knobCenter
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.35f),
                            radius = 7.dp.toPx(),
                            center = knobCenter
                        )
                    }
                }

                // Dial Numerals: 0, 10, 20, 30, 40, 50 (Minecraft/Blocky Bold Font)
                Box(modifier = Modifier.fillMaxSize()) {
                    // 0 at Top (12 o'clock)
                    Text(
                        text = "0",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp)
                    )

                    // 10 at 2 o'clock
                    Text(
                        text = "10",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 36.dp, bottom = 80.dp)
                    )

                    // 20 at 4 o'clock
                    Text(
                        text = "20",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 36.dp, top = 80.dp)
                    )

                    // 30 at Bottom (6 o'clock)
                    Text(
                        text = "30",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 34.dp)
                    )

                    // 40 at 8 o'clock
                    Text(
                        text = "40",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 36.dp, top = 80.dp)
                    )

                    // 50 at 10 o'clock
                    Text(
                        text = "50",
                        fontFamily = MinecraftFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = AceTextDark,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 36.dp, bottom = 80.dp)
                    )
                }

                // Center Content: Large Digital Time (13:00) & "Take a break" Button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = formattedTime,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.Black,
                        letterSpacing = 2.sp
                    )

                    Text(
                        text = when {
                            isRunning && isBreakMode -> "BREAK RUNNING"
                            isRunning -> "FOCUS SESSION RUNNING"
                            hasStarted -> "PAUSED • TAP RESUME"
                            else -> "READY • TAP START TO BEGIN"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isRunning -> Color(0xFF16A34A)
                            hasStarted -> Color(0xFFEA580C)
                            else -> Color(0xFF64748B)
                        },
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // "Take a break" Pill Button
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isBreakMode) Color(0xFFFED7AA) else Color(0xFFE2E8F0),
                        modifier = Modifier
                            .bouncyClick(scaleDown = 0.94f) {
                                isBreakMode = !isBreakMode
                                if (isBreakMode) {
                                    selectedMinutes = 5
                                    secondsLeft = 5 * 60
                                    isRunning = false
                                    hasStarted = false
                                } else {
                                    selectedMinutes = 0
                                    secondsLeft = 0
                                    isRunning = false
                                    hasStarted = false
                                    repository.resetFocusTimerState(0)
                                }
                            }
                    ) {
                        Text(
                            text = if (isBreakMode) "Back to Focus (0:00)" else "Take a break",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isBreakMode) Color(0xFFC2410C) else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Quick Preset Selection Chips (10m, 15m, 25m, 45m, 60m)
            Row(
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(10, 15, 25, 45, 60).forEach { presetMins ->
                    val isChosen = (selectedMinutes == presetMins)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isChosen) Color(0xFF0F4739) else Color(0xFFF1F5F9),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isChosen) Color(0xFF0F4739) else Color(0xFFE2E8F0)
                        ),
                        modifier = Modifier.clickable(enabled = !isRunning) {
                            selectedMinutes = presetMins
                            secondsLeft = presetMins * 60
                            targetEndTimeMs = 0L
                            isRunning = false
                            isBreakMode = false
                            repository.pauseFocusTimerPersistent(presetMins * 60)
                        }
                    ) {
                        Text(
                            text = "${presetMins}m",
                            fontSize = 12.sp,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                            color = if (isChosen) Color.White else Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ================= 4. THREE FLOATING ACTION BUTTONS =================
            // Ambient (🎵) | Pause/Start (⏸/▶) | Done (✓)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Ambient Button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { showAmbientDialog = true }
                ) {
                    Surface(
                        modifier = Modifier
                            .size(62.dp)
                            .shadow(4.dp, CircleShape, spotColor = Color(0x3300C0FF)),
                        shape = CircleShape,
                        color = if (isAmbientActive) Color(0xFFE8F5E9) else Color.White,
                        border = if (isAmbientActive) androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF0F4739)) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Ambient Sound",
                                tint = Color(0xFF0F4739),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isAmbientActive) "Playing" else "Ambient",
                        fontSize = 13.sp,
                        color = Color(0xFF0F4739),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // 2. Start / Pause / Resume Button - Tactile 3D Embossed
                val onToggleStartPause = {
                    if (isRunning) {
                        // Immediately pause the timer
                        isRunning = false
                        targetEndTimeMs = 0L
                        repository.pauseFocusTimerPersistent(secondsLeft)
                        NotificationHelper.cancelFocusNotification(context)
                    } else {
                        if (secondsLeft <= 0) {
                            val targetMins = if (selectedMinutes <= 0) 25 else selectedMinutes
                            selectedMinutes = targetMins
                            secondsLeft = targetMins * 60
                        }
                        hasStarted = true
                        isRunning = true
                        targetEndTimeMs = android.os.SystemClock.elapsedRealtime() + (secondsLeft * 1000L)
                        repository.startFocusTimerPersistent(secondsLeft, selectedMinutes, selectedSubject)
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleStartPause
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleStartPause),
                        contentAlignment = Alignment.Center
                    ) {
                        // 3D Bottom Bevel Shadow
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .offset(y = 6.dp)
                                .clip(CircleShape)
                                .background(if (isRunning) Color(0xFF94A3B8) else Color(0xFF042F24))
                        )

                        // Top Raised Tactile Face
                        Surface(
                            modifier = Modifier.size(82.dp),
                            shape = CircleShape,
                            color = if (isRunning) Color.White else Color(0xFF0F4739),
                            border = androidx.compose.foundation.BorderStroke(
                                2.5.dp,
                                if (isRunning) Color(0xFFCBD5E1) else Color(0xFF34D399)
                            ),
                            shadowElevation = 8.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            if (isRunning) listOf(Color.White, Color(0xFFF1F5F9))
                                             else listOf(Color(0xFF15803D), Color(0xFF0F4739))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isRunning) "Pause" else "Start",
                                    tint = if (isRunning) Color(0xFF0F4739) else Color.White,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = when {
                            isRunning -> "Pause"
                            !hasStarted || secondsLeft == selectedMinutes * 60 -> "Start"
                            else -> "Resume"
                        },
                        fontSize = 15.sp,
                        color = Color(0xFF0F4739),
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = MinecraftFontFamily
                    )
                }

                // 3. Done / Reset Button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        if (hasStarted && secondsLeft < selectedMinutes * 60) {
                            val spentSeconds = (selectedMinutes * 60) - secondsLeft
                            if (spentSeconds > 0) {
                                repository.logFocusSessionSeconds(spentSeconds, selectedSubject)
                                repository.claimDailyStreak()
                            }
                        }
                        isRunning = false
                        hasStarted = false
                        secondsLeft = 0
                        selectedMinutes = 0
                        repository.resetFocusTimerState(0)
                    }
                ) {
                    Surface(
                        modifier = Modifier
                            .size(62.dp)
                            .shadow(4.dp, CircleShape, spotColor = Color(0x3300C0FF)),
                        shape = CircleShape,
                        color = Color.White
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Done",
                                tint = Color.Black,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Done",
                        fontSize = 13.sp,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

            // ================= 5. TODAY'S ACTIVITY SECTION =================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                // Header: Calendar Icon + Today's Activity
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = Color(0xFF475569),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Today's activity",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Big Total Time: "2h 2min" in Minecraft font
                    Text(
                        text = totalActivityFormatted,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.weight(1.1f)
                    )

                    Spacer(modifier = Modifier.width(16.dp))

                    // Subject Breakdown Table with horizontal divider lines
                    Column(
                        modifier = Modifier.weight(1.4f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (subjectSecondsMap.isEmpty()) {
                            Text(
                                text = "No activity yet today",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            subjectSecondsMap.entries.forEach { (subj, secs) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val isTestSubj = subj.equals("Test", ignoreCase = true)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        if (isTestSubj) {
                                            Icon(
                                                imageVector = Icons.Default.Quiz,
                                                contentDescription = null,
                                                tint = Color(0xFF0F4739),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = if (isTestSubj) "Test" else subj,
                                            fontSize = 13.sp,
                                            color = if (isTestSubj) Color(0xFF0F4739) else Color(0xFF334155),
                                            fontWeight = if (isTestSubj) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = ": ${repository.formatDurationExactSeconds(secs)}",
                                        fontSize = 13.sp,
                                        color = if (isTestSubj) Color(0xFF0F4739) else Color(0xFF334155),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 0.8.dp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
        }

        // ================= AMBIENT SOUND & FIREBASE MUSIC DIALOG =================
        if (showAmbientDialog) {
            var customUrlInput by remember { mutableStateOf("") }
            var customTitleInput by remember { mutableStateOf("") }
            var showCustomInputSection by remember { mutableStateOf(false) }

            Dialog(
                onDismissRequest = { showAmbientDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .clip(RoundedCornerShape(24.dp)),
                    color = Color.White
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        // Title bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE8F5E9)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = Color(0xFF0F4739),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ambient & Focus Music",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = AceTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Cloud & Custom Streams",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(onClick = { showAmbientDialog = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Custom URL / YouTube stream toggle button
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showCustomInputSection = !showCustomInputSection },
                            color = Color(0xFFF0FDF4),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AddLink, contentDescription = null, tint = Color(0xFF0F4739), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Add Custom Audio / YouTube Stream Link",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F4739)
                                    )
                                }
                                Icon(
                                    imageVector = if (showCustomInputSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = Color(0xFF0F4739)
                                )
                            }
                        }

                        if (showCustomInputSection) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customTitleInput,
                                    onValueChange = { customTitleInput = it },
                                    label = { Text("Track Title (e.g. My Study Beats)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = customUrlInput,
                                    onValueChange = { customUrlInput = it },
                                    label = { Text("Audio URL / YouTube Stream Link") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                Button(
                                    onClick = {
                                        if (customUrlInput.isNotBlank()) {
                                            val title = customTitleInput.ifBlank { "Custom Focus Track" }
                                            repository.addCustomAmbientTrack(title, customUrlInput.trim())
                                            ambientTracks = (listOf(Pair(title, customUrlInput.trim())) + ambientTracks).distinctBy { it.first }
                                            selectedAmbient = title
                                            isAmbientActive = true
                                            customUrlInput = ""
                                            customTitleInput = ""
                                            showCustomInputSection = false
                                            showAmbientDialog = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Save to Cloud & Play", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Available Cloud & Ambient Soundscapes (${ambientTracks.size}):",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF64748B)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Mute option
                            item {
                                val isMuted = !isAmbientActive
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            isAmbientActive = false
                                            showAmbientDialog = false
                                        },
                                    color = if (isMuted) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isMuted) Color(0xFF64748B) else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.VolumeOff,
                                            contentDescription = null,
                                            tint = if (isMuted) Color(0xFF0F172A) else Color(0xFF94A3B8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Mute / Turn Off Audio",
                                            fontSize = 13.sp,
                                            fontWeight = if (isMuted) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isMuted) Color(0xFF0F172A) else Color(0xFF64748B)
                                        )
                                    }
                                }
                            }

                            items(ambientTracks, key = { it.first }) { track ->
                                val isSelected = isAmbientActive && selectedAmbient == track.first
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedAmbient = track.first
                                            isAmbientActive = true
                                            showAmbientDialog = false
                                        },
                                    color = if (isSelected) Color(0xFFE8F5E9) else Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF0F4739) else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = if (isSelected) Color(0xFF0F4739) else Color(0xFF94A3B8),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = track.first,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color(0xFF0F4739) else AceTextDark,
                                                maxLines = 1
                                            )
                                        }

                                        if (isSelected) {
                                            Surface(
                                                color = Color(0xFF0F4739),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "PLAYING",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        TextButton(
                            onClick = { showAmbientDialog = false },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Done", color = Color(0xFF0F4739), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ================= SUBJECT SELECTION DIALOG =================
        if (showSubjectDialog) {
            Dialog(
                onDismissRequest = { showSubjectDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.White
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showSubjectDialog = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = AceTextDark)
                            }

                            Text(
                                text = "Select Study Subject",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = AceTextDark
                            )

                            IconButton(onClick = { showSubjectDialog = false }) {
                                Icon(Icons.Default.Check, contentDescription = "Done", tint = AceGreen)
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text(
                                    text = "Choose a subject to focus on. Your study minutes will be logged under this category.",
                                    fontSize = 13.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            items(availableSubjects, key = { it }) { subj ->
                                val isSelected = selectedSubject == subj
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            selectedSubject = subj
                                            showSubjectDialog = false
                                        },
                                    color = if (isSelected) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) AceGreen else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            val subjectLogoUri = remember(subj) {
                                                com.example.ui.components.BrandLogoResolver.resolveLogoAssetUri(title = subj)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        when {
                                                            subjectLogoUri != null -> Color.White
                                                            isSelected -> AceGreen
                                                            else -> Color(0xFFE2E8F0)
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (subjectLogoUri != null) {
                                                    com.example.ui.components.BrandLogoImage(
                                                        assetUri = subjectLogoUri,
                                                        contentDescription = subj,
                                                        modifier = Modifier.size(38.dp)
                                                    )
                                                } else {
                                                    AnimatedSubjectIcon(
                                                        iconType = subj.lowercase(),
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Text(
                                                text = subj,
                                                fontSize = 15.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color(0xFF065F46) else AceTextDark
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = AceGreen,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
