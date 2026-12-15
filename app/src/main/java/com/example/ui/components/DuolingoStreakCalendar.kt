package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppRepository
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

/**
 * EXACT REPLICA OF USER-REQUESTED STREAK SYSTEM
 * 1. Interface matching IMG_20261027_115739_2d22781c.jpg:
 *    - Top vivid solid orange banner (X close, "Streak", Share icon)
 *    - "$streakCount day streak!" + Stylized white-bordered Duolingo flame icon
 *    - Rounded white card inside orange banner:
 *      Calendar-flame icon + 2-day off policy note:
 *      "2 Weekly Rest Days Allowed: Up to 2 off days allowed per week without breaking streak. Streak only resets on 3 consecutive absent days!"
 *    - "Streak Calendar" title
 *    - Month navigation (< Month Year >), Su Mo Tu We Th Fr Sa
 *    - Connected orange connector capsule between consecutive active days (e.g. 21 and 22)
 *    - DATE TAP BEHAVIOR: ONLY when a date is clicked do that day's activity breakdown and study note editor appear!
 * 2. Celebration flip animation matching VID_20261027_115153_1_2866bf5c.mp4:
 *    - Dark background with animated blazing fire at the bottom
 *    - Calendar card with red "DAY" header and big flipping numbers (e.g., 11 -> 12 -> 13 -> 14)
 */
@Composable
fun DuolingoStreakModalDialog(
    repository: AppRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val streakCount by repository.userStreak.collectAsState()
    val highestStreak by repository.highestStreak.collectAsState()
    val streakDates by repository.streakDates.collectAsState()
    val restDates by repository.restDates.collectAsState()
    val dailyNotes by repository.dailyNotes.collectAsState()
    val dailyMinutesMap by repository.dailyStudyMinutesMap.collectAsState()

    BackHandler(onBack = onDismiss)

    val todayCalendar = remember { Calendar.getInstance() }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val displayDayFormat = remember { SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US) }
    val monthYearFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.US) }

    val todayDateStr = remember { dateFormat.format(todayCalendar.time) }
    val isTodayClaimed = streakDates.contains(todayDateStr)

    // Current displayed calendar month
    var displayedCalendar by remember {
        mutableStateOf(Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) })
    }

    // Selected date for viewing details — null by default so details ONLY show when a date is tapped!
    var selectedDateStr by remember { mutableStateOf<String?>(null) }

    // Note input state for the selected date
    var noteInputText by remember(selectedDateStr, dailyNotes) {
        mutableStateOf(selectedDateStr?.let { dailyNotes[it] }.orEmpty())
    }
    var noteSavedFeedback by remember { mutableStateOf(false) }

    // Celebration animation modal toggle
    var showFlipCelebration by remember { mutableStateOf(false) }

    val currentMonthYearText = monthYearFormat.format(displayedCalendar.time)
    val daysInMonth = displayedCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)

    // First day of week index: Sunday = 0, Monday = 1, ..., Saturday = 6 (matching Su Mo Tu We Th Fr Sa in screenshot)
    val firstDayOfWeekIndex = run {
        val cal = displayedCalendar.clone() as Calendar
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.get(Calendar.DAY_OF_WEEK) - 1
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // ================= 1. ORANGE HEADER (EXACT REPLICA OF SCREENSHOT) =================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF59E0B))
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top Navigation Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            Text(
                                text = "Streak",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )

                            IconButton(
                                onClick = {
                                    Toast.makeText(context, "Sharing your $streakCount-day streak", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "Share",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Streak Count + Stylized Flame Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "$streakCount",
                                    fontSize = 54.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    lineHeight = 54.sp
                                )
                                Text(
                                    text = if (streakCount == 1) "day streak" else "days streak",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )

                                if (highestStreak > streakCount) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Best: $highestStreak ${if (highestStreak == 1) "Day" else "Days"}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            // Stylized Flame with White Outline (Tappable for Celebration Animation)
                            Box(
                                modifier = Modifier
                                    .size(102.dp)
                                    .clickable { showFlipCelebration = true },
                                contentAlignment = Alignment.Center
                            ) {
                                DuolingoWhiteOutlinedFlame(modifier = Modifier.fillMaxSize())
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // White Rounded Card inside Orange Header
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Calendar with Flame Horns Icon
                                CalendarFlameIcon(modifier = Modifier.size(40.dp))

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "2 Weekly Rest Days",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E293B)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Resets only after 3 consecutive absent days.",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }

                        // Daily Streak Claim Button (if not claimed yet today)
                        if (!isTodayClaimed) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    val success = repository.claimDailyStreak()
                                    if (success) {
                                        showFlipCelebration = true
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Claim Today (+1 Day)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ================= 2. STREAK STATS SUMMARY (CURRENT, RECORD, TOTAL) =================
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Current Streak
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFFBEB),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFDE68A)),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = "Current Streak",
                                tint = Color(0xFFEA580C),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$streakCount ${if (streakCount == 1) "Day" else "Days"}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFD97706)
                            )
                            Text(
                                text = "Current",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E)
                            )
                        }
                    }

                    // Previous / All-Time Best Record
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF2F2),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFECACA)),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Best Record",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$highestStreak ${if (highestStreak == 1) "Day" else "Days"}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFDC2626)
                            )
                            Text(
                                text = "Best Record",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF991B1B)
                            )
                        }
                    }

                    // Total Active Practiced Days
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF0FDF4),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFBBF7D0)),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Total Active",
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${streakDates.size} ${if (streakDates.size == 1) "Day" else "Days"}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF16A34A)
                            )
                            Text(
                                text = "Total Active",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF166534)
                            )
                        }
                    }
                }

                // ================= 3. STREAK CALENDAR (WHITE BODY) =================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Streak Calendar",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (highestStreak > streakCount) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Best: $highestStreak d",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Calendar Card Container
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            // Month & Year Navigation Header with Year skip (« / ») and Month skip (‹ / ›)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Prev Year «
                                    IconButton(
                                        onClick = {
                                            val prev = displayedCalendar.clone() as Calendar
                                            prev.add(Calendar.YEAR, -1)
                                            displayedCalendar = prev
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Text("«", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                    }

                                    // Prev Month ‹
                                    IconButton(
                                        onClick = {
                                            val prev = displayedCalendar.clone() as Calendar
                                            prev.add(Calendar.MONTH, -1)
                                            displayedCalendar = prev
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBackIos,
                                            contentDescription = "Previous Month",
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = currentMonthYearText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B)
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Next Month ›
                                    IconButton(
                                        onClick = {
                                            val next = displayedCalendar.clone() as Calendar
                                            next.add(Calendar.MONTH, 1)
                                            displayedCalendar = next
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                                            contentDescription = "Next Month",
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }

                                    // Next Year »
                                    IconButton(
                                        onClick = {
                                            val next = displayedCalendar.clone() as Calendar
                                            next.add(Calendar.YEAR, 1)
                                            displayedCalendar = next
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Text("»", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                    }
                                }
                            }

                            // Quick Navigation Chips (Today, Prev Year, Best Streak Period)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val currentDisplayedYear = displayedCalendar.get(Calendar.YEAR)
                                val currentDisplayedMonth = displayedCalendar.get(Calendar.MONTH)
                                val isShowingThisMonth = currentDisplayedYear == todayCalendar.get(Calendar.YEAR) &&
                                        currentDisplayedMonth == todayCalendar.get(Calendar.MONTH)

                                // Jump to This Month
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isShowingThisMonth) Color(0xFFE2E8F0) else Color(0xFFF1F5F9),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.clickable {
                                        displayedCalendar = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Today,
                                            contentDescription = null,
                                            tint = Color(0xFF334155),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "This Month",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF334155)
                                        )
                                    }
                                }

                                // Jump to Previous Year
                                val prevYearVal = todayCalendar.get(Calendar.YEAR) - 1
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.clickable {
                                        val past = todayCalendar.clone() as Calendar
                                        past.add(Calendar.YEAR, -1)
                                        past.set(Calendar.DAY_OF_MONTH, 1)
                                        displayedCalendar = past
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FastRewind,
                                            contentDescription = null,
                                            tint = Color(0xFF475569),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$prevYearVal",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF475569)
                                        )
                                    }
                                }

                                // Jump to Past Peak Streak Period
                                if (highestStreak > 1 && streakDates.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
                                        modifier = Modifier.clickable {
                                            val sorted = streakDates.sorted()
                                            val target = sorted.firstOrNull() ?: todayDateStr
                                            try {
                                                val parsed = dateFormat.parse(target)
                                                if (parsed != null) {
                                                    val cal = Calendar.getInstance().apply {
                                                        time = parsed
                                                        set(Calendar.DAY_OF_MONTH, 1)
                                                    }
                                                    displayedCalendar = cal
                                                }
                                            } catch (_: Exception) {}
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = null,
                                                tint = Color(0xFFB45309),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Peak (${highestStreak}d)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFB45309)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Weekday Row: Su Mo Tu We Th Fr Sa (Exact labels from screenshot)
                            val weekdayLabels = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                weekdayLabels.forEach { label ->
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Calendar Days Grid with Orange Connector Pills for Consecutive Active Days
                            val totalCells = ((firstDayOfWeekIndex + daysInMonth + 6) / 7) * 7
                            val currentMonthVal = displayedCalendar.get(Calendar.MONTH)
                            val currentYearVal = displayedCalendar.get(Calendar.YEAR)

                            for (row in 0 until (totalCells / 7)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(vertical = 2.dp)
                                ) {
                                    // Row data
                                    val rowDays = (0 until 7).map { col ->
                                        val cellIndex = row * 7 + col
                                        val dayNumber = cellIndex - firstDayOfWeekIndex + 1
                                        if (dayNumber in 1..daysInMonth) {
                                            val dayCal = Calendar.getInstance().apply {
                                                set(Calendar.YEAR, currentYearVal)
                                                set(Calendar.MONTH, currentMonthVal)
                                                set(Calendar.DAY_OF_MONTH, dayNumber)
                                            }
                                            val dStr = dateFormat.format(dayCal.time)
                                            val isStreak = streakDates.contains(dStr)
                                            Triple(dayNumber, dStr, isStreak)
                                        } else {
                                            Triple(0, "", false)
                                        }
                                    }

                                    // Render Orange Connector Pill behind consecutive active streak days
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val cellWidth = size.width / 7f
                                        val centerY = size.height / 2f
                                        val radius = 18.dp.toPx()

                                        for (col in 0 until 6) {
                                            val current = rowDays[col]
                                            val next = rowDays[col + 1]
                                            if (current.third && next.third) {
                                                val startX = col * cellWidth + cellWidth / 2f
                                                val endX = (col + 1) * cellWidth + cellWidth / 2f
                                                drawRoundRect(
                                                    color = Color(0xFFFED7AA).copy(alpha = 0.55f),
                                                    topLeft = Offset(startX, centerY - radius),
                                                    size = Size(endX - startX, radius * 2),
                                                    cornerRadius = CornerRadius(radius, radius)
                                                )
                                            }
                                        }
                                    }

                                    // Render Individual Day Numbers
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (col in 0 until 7) {
                                            val (dayNumber, dStr, isStreak) = rowDays[col]
                                            val isSelected = dStr == selectedDateStr
                                            val isRest = restDates.contains(dStr)

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (dayNumber > 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                when {
                                                                    isStreak -> Color(0xFFF59E0B)
                                                                    isRest -> Color(0xFF38BDF8)
                                                                    isSelected -> Color(0xFFE2E8F0)
                                                                    else -> Color.Transparent
                                                                }
                                                            )
                                                            .clickable {
                                                                selectedDateStr = dStr
                                                                noteSavedFeedback = false
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "$dayNumber",
                                                            fontSize = 15.sp,
                                                            fontWeight = if (isStreak || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            color = when {
                                                                isStreak || isRest -> Color.White
                                                                isSelected -> Color(0xFF0F172A)
                                                                else -> Color(0xFF64748B)
                                                            }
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

                    // ================= 3. ON-DATE-TAP EXPANDED DETAILS & NOTE EDITOR =================
                    // CRITICAL: Shown ONLY when a date is tapped by the user!
                    AnimatedVisibility(
                        visible = selectedDateStr != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        selectedDateStr?.let { dStr ->
                            val selectedDateCal = remember(dStr) {
                                Calendar.getInstance().apply {
                                    time = dateFormat.parse(dStr) ?: Date()
                                }
                            }
                            val dateHeader = displayDayFormat.format(selectedDateCal.time)
                            val isStreakDay = streakDates.contains(dStr)
                            val isRestDay = restDates.contains(dStr)
                            val dayMinutes = dailyMinutesMap[dStr] ?: if (dStr == todayDateStr) repository.todayStudyMinutes.value else 0
                            val dayHours = dayMinutes / 60
                            val dayMins = dayMinutes % 60
                            val studyStr = if (dayHours > 0) "${dayHours}h ${dayMins}m" else "${dayMins}m"

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp, bottom = 24.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = dateHeader,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A)
                                        )
                                        IconButton(
                                            onClick = { selectedDateStr = null },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Close details", tint = Color.Gray, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Activity Stats Row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("Study Time", fontSize = 11.sp, color = Color(0xFF64748B))
                                                Text(studyStr, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                            }
                                        }

                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("Streak Status", fontSize = 11.sp, color = Color(0xFF64748B))
                                                Text(
                                                    text = when {
                                                        isStreakDay -> if (highestStreak > 1) "Active (+1) • $highestStreak-d Record" else "Active (+1)"
                                                        isRestDay -> "Rest Grace"
                                                        else -> "Inactive"
                                                    },
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        isStreakDay -> Color(0xFFEA580C)
                                                        isRestDay -> Color(0xFF0284C7)
                                                        else -> Color(0xFF64748B)
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    // Personal Study Note Editor for this day
                                    Text(
                                        text = "Study Note for $dStr",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF334155)
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = noteInputText,
                                        onValueChange = {
                                            noteInputText = it
                                            noteSavedFeedback = false
                                        },
                                        placeholder = { Text("Add topics revised or goals...", fontSize = 12.sp) },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 3,
                                        maxLines = 5,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color(0xFFF59E0B),
                                            unfocusedBorderColor = Color(0xFFCBD5E1),
                                            focusedContainerColor = Color.White,
                                            unfocusedContainerColor = Color.White
                                        )
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Rest Day Toggle
                                        TextButton(
                                            onClick = {
                                                val nowRest = repository.toggleRestDay(dStr)
                                                Toast.makeText(
                                                    context,
                                                    if (nowRest) "Marked as Grace Rest Day" else "Rest day removed",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .padding(end = 8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (isRestDay) "Remove Rest Day" else "Mark Rest Day (2/wk)",
                                                fontSize = 12.sp,
                                                color = Color(0xFF0284C7),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Save Note Button
                                        Button(
                                            onClick = {
                                                repository.saveDailyNote(dStr, noteInputText)
                                                noteSavedFeedback = true
                                                Toast.makeText(context, "Note saved", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (noteSavedFeedback) "Saved" else "Save Note",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))
                }
            }
        }
    }

    // ================= 4. CELEBRATION FLIP ANIMATION MODAL (MATCHING VIDEO) =================
    if (showFlipCelebration) {
        StreakCelebrationModal(
            currentStreak = streakCount,
            onDismiss = { showFlipCelebration = false }
        )
    }
}

/**
 * Celebration Animation Modal matching VID_20261027_115153_1_2866bf5c.mp4:
 * - Dark background
 * - Blazing animated flame canvas at bottom
 * - Realistic calendar card with red "DAY" header banner
 * - Day number flips up sequentially (e.g. 11 -> 12 -> 13 -> 14) over the fire!
 */
@Composable
fun StreakCelebrationModal(
    currentStreak: Int,
    onDismiss: () -> Unit
) {
    var animatedDay by remember {
        mutableStateOf(maxOf(1, currentStreak - 3))
    }
    val targetDay = maxOf(1, currentStreak)

    // Sequential day counter animation from (streak-3) up to target
    LaunchedEffect(targetDay) {
        while (animatedDay < targetDay) {
            delay(350)
            animatedDay += 1
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "fire_anim")
    val flamePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flame_phase"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            // Blazing Fire Strip across the bottom of the screen (Matching Video)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val w = size.width
                val h = size.height
                val numTongues = 16
                val tongueWidth = w / numTongues

                // Outer Red/Orange Flames
                val outerPath = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..numTongues) {
                        val x = i * tongueWidth
                        val wave = kotlin.math.sin(flamePhase + i * 0.8f).toFloat()
                        val peakY = h * 0.35f + wave * 25f
                        val midX = x - tongueWidth / 2f
                        if (i > 0) {
                            quadraticTo(midX, peakY, x, h)
                        }
                    }
                    close()
                }
                drawPath(
                    outerPath,
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEA580C))
                    )
                )

                // Inner Bright Yellow / Golden Flames
                val innerPath = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..numTongues) {
                        val x = i * tongueWidth
                        val wave = kotlin.math.cos(flamePhase + i * 0.9f).toFloat()
                        val peakY = h * 0.55f + wave * 18f
                        val midX = x - tongueWidth / 2f
                        if (i > 0) {
                            quadraticTo(midX, peakY, x, h)
                        }
                    }
                    close()
                }
                drawPath(
                    innerPath,
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFEA580C))
                    )
                )
            }

            // Central Calendar Card with Red "DAY" Header (Matching Video)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 60.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    shadowElevation = 24.dp,
                    modifier = Modifier
                        .size(width = 175.dp, height = 210.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Red "DAY" Banner Header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .background(Color(0xFFEF4444)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "DAY",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                letterSpacing = 2.sp
                            )
                        }

                        // Big Bold Day Number flipping up
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = animatedDay,
                                transitionSpec = {
                                    (slideInVertically { height -> height } + fadeIn())
                                        .togetherWith(slideOutVertically { height -> -height } + fadeOut())
                                },
                                label = "day_number_flip"
                            ) { dayVal ->
                                Text(
                                    text = "$dayVal",
                                    fontSize = 72.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF1E293B)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                // Continue / Claim Button
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .height(50.dp)
                ) {
                    Text(
                        text = if (animatedDay >= targetDay) "View Calendar" else "Keep Going",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Duolingo Stylized Flame with Thick White Outline (matching IMG_20261027_115739_2d22781c.jpg)
 */
@Composable
private fun DuolingoWhiteOutlinedFlame(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Outer White Flame Shape
        val outerFlame = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            cubicTo(w * 0.76f, h * 0.16f, w * 0.96f, h * 0.44f, w * 0.88f, h * 0.72f)
            cubicTo(w * 0.82f, h * 0.94f, w * 0.58f, h * 0.98f, w * 0.45f, h * 0.95f)
            cubicTo(w * 0.22f, h * 0.92f, w * 0.12f, h * 0.72f, w * 0.16f, h * 0.54f)
            cubicTo(w * 0.20f, h * 0.36f, w * 0.38f, h * 0.26f, w * 0.42f, h * 0.16f)
            close()
        }

        // Draw Thick White Border
        drawPath(
            path = outerFlame,
            color = Color.White,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 9.dp.toPx(),
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )

        // Warm Yellow/Orange Flame Fill
        drawPath(
            path = outerFlame,
            color = Color(0xFFF59E0B)
        )

        // Inner Core Droplet (Bright Gold)
        val innerDroplet = Path().apply {
            moveTo(w * 0.52f, h * 0.44f)
            cubicTo(w * 0.65f, h * 0.52f, w * 0.68f, h * 0.68f, w * 0.62f, h * 0.78f)
            cubicTo(w * 0.56f, h * 0.86f, w * 0.44f, h * 0.86f, w * 0.38f, h * 0.78f)
            cubicTo(w * 0.32f, h * 0.68f, w * 0.40f, h * 0.54f, w * 0.52f, h * 0.44f)
            close()
        }
        drawPath(
            path = innerDroplet,
            color = Color(0xFFFDE047)
        )
    }
}

/**
 * Calendar Icon with Flame Horns (inside the white card in header)
 */
@Composable
private fun CalendarFlameIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Calendar body
        drawRoundRect(
            color = Color(0xFFF97316),
            topLeft = Offset(w * 0.15f, h * 0.28f),
            size = Size(w * 0.7f, h * 0.62f),
            cornerRadius = CornerRadius(10f, 10f)
        )

        // Top flame horns
        val flameHorns = Path().apply {
            moveTo(w * 0.25f, h * 0.28f)
            lineTo(w * 0.28f, h * 0.12f)
            lineTo(w * 0.40f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.60f, h * 0.28f)
            lineTo(w * 0.72f, h * 0.12f)
            lineTo(w * 0.75f, h * 0.28f)
            close()
        }
        drawPath(flameHorns, Color(0xFFEA580C))

        // White inner card
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.22f, h * 0.42f),
            size = Size(w * 0.56f, h * 0.42f),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Checkmark inside
        val checkPath = Path().apply {
            moveTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.45f, h * 0.74f)
            lineTo(w * 0.66f, h * 0.50f)
        }
        drawPath(
            path = checkPath,
            color = Color(0xFFEA580C),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 3.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}
