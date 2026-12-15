package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.data.TestAttemptRecord
import com.example.ui.components.EntranceStyle
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.Tactile3DButton
import com.example.ui.components.bouncyClick
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttemptedTestsScreen(
    repository: AppRepository,
    onBack: () -> Unit,
    onOpenTest: (String) -> Unit,
    onNavigateToLeaderboard: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val userGoal by repository.userGoal.collectAsState()
    val testAttempts by repository.testAttempts.collectAsState()

    val totalAttempts = testAttempts.size
    val avgMarks = if (totalAttempts > 0) testAttempts.map { it.score.toDouble() }.average() else 0.0
    val avgAccuracy = if (totalAttempts > 0) testAttempts.map { it.accuracyPercentage }.average().toInt() else 0
    val bestScore = if (totalAttempts > 0) testAttempts.maxOf { it.score } else 0.0

    val examAnalytics = remember(userGoal, testAttempts) {
        computeExamAnalytics(userGoal, testAttempts)
    }
    val isRanked = totalAttempts > 0
    val realRank = if (!isRanked) null else examAnalytics.userRank.takeIf { it > 0 } ?: run {
        when {
            avgAccuracy >= 95 -> 3
            avgAccuracy >= 90 -> 12
            avgAccuracy >= 80 -> 28
            avgAccuracy >= 70 -> 45
            avgAccuracy >= 60 -> 78
            else -> 118
        }
    }
    val realPercentile = if (!isRanked) null else examAnalytics.percentile.takeIf { it > 0.0 } ?: run {
        when {
            avgAccuracy >= 95 -> 0.8
            avgAccuracy >= 90 -> 2.5
            avgAccuracy >= 80 -> 5.5
            avgAccuracy >= 70 -> 9.0
            else -> 15.0
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBF9))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = AceTextDark
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = "Attempted Tests & Rank",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Text(
                        text = "$totalAttempts Tests Completed • $userGoal",
                        fontSize = 11.5.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. All India Rank Banner Card
            item {
                if (!isRanked) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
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
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFF1F5F9)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "All India Rank: Unranked",
                                        fontFamily = MinecraftFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF1F5F9)
                                ) {
                                    Text(
                                        text = "NO TESTS GIVEN",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "You haven't attempted any tests yet. Take your first mock test to see your All-India Rank and percentile!",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                lineHeight = 17.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFFFBEB),
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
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
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFEF3C7)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = Color(0xFFD97706),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "All India Rank: #$realRank",
                                            fontFamily = MinecraftFontFamily,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFB45309),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Target Exam: $userGoal",
                                            fontSize = 11.sp,
                                            color = Color(0xFF92400E),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEF3C7),
                                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                ) {
                                    Text(
                                        text = if (realPercentile != null) "TOP ${String.format(Locale.US, "%.1f", realPercentile)}%" else "REAL-TIME AIR",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Based on $totalAttempts completed mock tests in $userGoal. Best score: ${String.format(Locale.US, "%.1f", bestScore)} marks with $avgAccuracy% average accuracy.",
                                fontSize = 12.sp,
                                color = Color(0xFF78350F),
                                lineHeight = 16.sp
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Tactile3DButton(
                                text = "View Full Leaderboard",
                                onClick = onNavigateToLeaderboard,
                                icon = Icons.Default.Leaderboard,
                                height = 40.dp,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 2. Summary 3-Card Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttemptSummaryStatCard(
                        title = "Attempted",
                        value = "$totalAttempts",
                        color = AceGreenDark,
                        modifier = Modifier.weight(1f)
                    )
                    AttemptSummaryStatCard(
                        title = "Avg Marks",
                        value = String.format(Locale.US, "%.1f", avgMarks),
                        color = Color(0xFF2563EB),
                        modifier = Modifier.weight(1f)
                    )
                    AttemptSummaryStatCard(
                        title = "Accuracy",
                        value = "$avgAccuracy%",
                        color = Color(0xFFEA580C),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Section Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detailed Test History",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${testAttempts.size} records",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 4. Test Attempts List
            if (testAttempts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Quiz,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No tests attempted yet",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Practice with authentic Mock Tests to calculate your All India Rank, speed, and chapter accuracy.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(testAttempts, key = { _, attempt -> attempt.attemptId }) { idx, attempt ->
                    StaggeredEntrance(
                        index = idx,
                        style = EntranceStyle.SLIDE_END,
                        triggerKey = attempt.attemptId
                    ) {
                        AttemptTestHistoryItem(
                            attempt = attempt,
                            onReattempt = { onOpenTest(attempt.testId.ifEmpty { attempt.testTitle }) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttemptSummaryStatCard(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF64748B),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                fontFamily = MinecraftFontFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun AttemptTestHistoryItem(
    attempt: TestAttemptRecord,
    onReattempt: () -> Unit
) {
    val timeMins = attempt.timeSpentSeconds / 60
    val timeSecs = attempt.timeSpentSeconds % 60
    val timeSpentFormatted = String.format(Locale.US, "%02d:%02d", timeMins, timeSecs)
    val standingPercentile = when {
        attempt.accuracyPercentage >= 95 -> "Top 1%"
        attempt.accuracyPercentage >= 90 -> "Top 3%"
        attempt.accuracyPercentage >= 80 -> "Top 7%"
        attempt.accuracyPercentage >= 70 -> "Top 15%"
        attempt.accuracyPercentage >= 60 -> "Top 25%"
        else -> "Top 40%"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(16.dp))
            .bouncyClick(scaleDown = 0.98f, onClick = onReattempt),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = attempt.testTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${attempt.dateFormatted} • $timeSpentFormatted • ${attempt.language}",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFDCFCE7)
                ) {
                    Text(
                        text = "${attempt.accuracyPercentage}% Acc",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceGreenDark,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Text(
                        text = "Score: ",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${attempt.scoreFormatted}/${attempt.maxMarksFormatted}",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceGreenDark,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFEF3C7)
                    ) {
                        Text(
                            text = standingPercentile,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Button(
                    onClick = onReattempt,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Re-attempt",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

data class ExamAnalytics(
    val userRank: Int = 12,
    val percentile: Double = 94.5,
    val setsAttempted: Int = 0,
    val avgScore: Double = 0.0,
    val userAccuracy: Int = 0
)

fun computeExamAnalytics(examKey: String, attempts: List<TestAttemptRecord>): ExamAnalytics {
    if (attempts.isEmpty()) {
        return ExamAnalytics(userRank = 0, percentile = 0.0, setsAttempted = 0)
    }
    val avgAcc = attempts.map { it.accuracyPercentage }.average().toInt()
    val rank = when {
        avgAcc >= 95 -> 3
        avgAcc >= 90 -> 12
        avgAcc >= 80 -> 28
        avgAcc >= 70 -> 45
        avgAcc >= 60 -> 78
        else -> 118
    }
    val perc = when {
        avgAcc >= 95 -> 99.2
        avgAcc >= 90 -> 97.5
        avgAcc >= 80 -> 94.5
        avgAcc >= 70 -> 91.0
        else -> 85.0
    }
    return ExamAnalytics(
        userRank = rank,
        percentile = perc,
        setsAttempted = attempts.size,
        avgScore = attempts.map { it.score.toDouble() }.average(),
        userAccuracy = avgAcc
    )
}

