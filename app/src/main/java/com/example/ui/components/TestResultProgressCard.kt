package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MockTestQuestion
import com.example.data.TestAttemptRecord
import com.example.data.MockTestEngine.TestEvaluation
import com.example.ui.theme.*
import java.util.Locale

private data class SubjectAccuracyStat(
    val subject: String,
    val total: Int,
    val correct: Int,
    val attempted: Int
) {
    val accuracyPct: Int
        get() = if (attempted > 0) ((correct * 100.0) / attempted).toInt().coerceIn(0, 100) else 0
}

/**
 * Rich, visual test performance and progress analytics card shown in TestResultReviewScreen.
 */
@Composable
fun TestResultProgressCard(
    evaluation: TestEvaluation,
    questions: List<MockTestQuestion>,
    userAnswers: Map<String, Int>,
    attemptHistory: List<TestAttemptRecord>,
    modifier: Modifier = Modifier
) {
    val totalQ = evaluation.totalQuestions.coerceAtLeast(1)
    val attemptedCount = (evaluation.correctCount + evaluation.incorrectCount).coerceAtLeast(0)
    val attemptRatePct = ((attemptedCount * 100.0) / totalQ).toInt().coerceIn(0, 100)
    val avgSecPerQuestion = if (totalQ > 0) (evaluation.timeSpentSeconds / totalQ.toFloat()) else 0f
    val avgSecFormatted = if (avgSecPerQuestion >= 10f || avgSecPerQuestion == 0f) {
        "${avgSecPerQuestion.toInt()}s / Q"
    } else {
        "${String.format(Locale.US, "%.1f", avgSecPerQuestion)}s / Q"
    }

    val tierLabel = when {
        evaluation.percentage >= 85.0 -> "Top Tier"
        evaluation.percentage >= 65.0 -> "Strong"
        evaluation.percentage >= 45.0 -> "Improving"
        else -> "Needs Revision"
    }
    val tierColor = when {
        evaluation.percentage >= 85.0 -> AceGreen
        evaluation.percentage >= 65.0 -> AceSkyBlue
        evaluation.percentage >= 45.0 -> AceOrange
        else -> AceRed
    }
    val tierBg = when {
        evaluation.percentage >= 85.0 -> AceGreenLight
        evaluation.percentage >= 65.0 -> AceSkyBlueLight
        evaluation.percentage >= 45.0 -> AceOrangeLight
        else -> Color(0xFFFEE2E2)
    }

    val subjectStats = remember(questions, userAnswers) {
        val grouped = linkedMapOf<String, MutableList<Pair<Int, MockTestQuestion>>>()
        questions.forEachIndexed { idx, q ->
            val raw = q.subject.trim()
            val label = when {
                raw.isBlank() || raw.equals("Pass", true) || raw.equals("Approved", true) -> "General"
                else -> raw
            }
            grouped.getOrPut(label) { mutableListOf() }.add(idx to q)
        }
        grouped.entries.map { (subj, pairs) ->
            var correct = 0
            var attempted = 0
            pairs.forEach { (idx, q) ->
                val ans = userAnswers[q.id]
                    ?: userAnswers[q.baseId]
                    ?: userAnswers["q${idx + 1}"]
                    ?: userAnswers[idx.toString()]
                if (ans != null) {
                    attempted++
                    if (ans == q.correctOptionIndex) correct++
                }
            }
            SubjectAccuracyStat(
                subject = subj,
                total = pairs.size,
                correct = correct,
                attempted = attempted
            )
        }.sortedByDescending { it.total }.take(6)
    }

    val hasMeaningfulSections = subjectStats.size > 1 ||
        (subjectStats.size == 1 && !subjectStats.first().subject.equals("General", ignoreCase = true))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, AceCardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Circular Score Ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = tierBg,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Insights,
                                contentDescription = null,
                                tint = tierColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Performance Analytics",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tierBg,
                            modifier = Modifier.padding(top = 3.dp)
                        ) {
                            Text(
                                text = tierLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tierColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Circular Score Arc Meter
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(62.dp)
                ) {
                    val sweepRatio = (evaluation.percentage / 100.0).toFloat().coerceIn(0f, 1f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 6.dp.toPx()
                        drawArc(
                            color = Color(0xFFE2E8F0),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (sweepRatio > 0f) {
                            drawArc(
                                color = tierColor,
                                startAngle = -90f,
                                sweepAngle = 360f * sweepRatio,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Text(
                        text = "${evaluation.percentageFormatted}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AceTextDark
                    )
                }
            }

            // 3 Core KPI Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProgressMetricTile(
                    icon = Icons.Rounded.TaskAlt,
                    label = "Attempt Rate",
                    value = "$attemptRatePct%",
                    subValue = "$attemptedCount/$totalQ",
                    accentColor = AceGreen,
                    bgColor = AceGreenLight,
                    modifier = Modifier.weight(1f)
                )
                ProgressMetricTile(
                    icon = Icons.Rounded.TrackChanges,
                    label = "Accuracy",
                    value = "${evaluation.accuracyPercentage}%",
                    subValue = "${evaluation.correctCount} right",
                    accentColor = AceSkyBlue,
                    bgColor = AceSkyBlueLight,
                    modifier = Modifier.weight(1f)
                )
                ProgressMetricTile(
                    icon = Icons.Rounded.Speed,
                    label = "Avg Pace",
                    value = avgSecFormatted,
                    subValue = "${evaluation.timeSpentSeconds}s total",
                    accentColor = Color(0xFF7C3AED),
                    bgColor = Color(0xFFF3E8FF),
                    modifier = Modifier.weight(1f)
                )
            }

            // Proportional Answer Distribution Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Question Distribution",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Text(
                        text = "${evaluation.correctCount} Right • ${evaluation.incorrectCount} Wrong • ${evaluation.unattemptedCount} Left",
                        fontSize = 11.sp,
                        color = AceTextMuted
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFFE2E8F0))
                ) {
                    if (evaluation.correctCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(evaluation.correctCount.toFloat())
                                .fillMaxHeight()
                                .background(AceGreen)
                        )
                    }
                    if (evaluation.incorrectCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(evaluation.incorrectCount.toFloat())
                                .fillMaxHeight()
                                .background(AceRed)
                        )
                    }
                    if (evaluation.unattemptedCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(evaluation.unattemptedCount.toFloat())
                                .fillMaxHeight()
                                .background(Color(0xFFCBD5E1))
                        )
                    }
                }
            }

            // Section / Subject Breakdown (when test includes named sections/subjects)
            if (hasMeaningfulSections) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AceCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Section-Wise Accuracy",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        subjectStats.forEach { stat ->
                            val ratio = if (stat.total > 0) (stat.correct.toFloat() / stat.total.toFloat()).coerceIn(0f, 1f) else 0f
                            val barColor = when {
                                ratio >= 0.7f -> AceGreen
                                ratio >= 0.4f -> AceSkyBlue
                                else -> AceOrange
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stat.subject,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AceTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${stat.correct}/${stat.total} (${stat.accuracyPct}% acc)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = barColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Progress Trend Across Attempts
            if (attemptHistory.size >= 2) {
                val recentAttempts = attemptHistory.takeLast(6)
                val bestScore = attemptHistory.maxOfOrNull { it.score } ?: evaluation.score
                val firstScore = attemptHistory.first().score
                val delta = evaluation.score - firstScore
                val deltaText = (if (delta >= 0) "+" else "") +
                    String.format(Locale.US, "%.1f", delta).trimEnd('0').trimEnd('.')

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AceCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Progress Trend (${attemptHistory.size} Attempts)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                            Text(
                                text = "Best: ${formatMarksCompact(bestScore)} • $deltaText vs #1",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (delta >= 0) AceGreenDark else AceRed
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            recentAttempts.forEachIndexed { idx, att ->
                                val barRatio = (att.percentage / 100.0).toFloat().coerceIn(0.08f, 1f)
                                val isLatest = idx == recentAttempts.lastIndex
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.55f)
                                            .weight(1f, fill = true),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(barRatio)
                                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                                .background(if (isLatest) AceGreen else Color(0xFF93C5FD))
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "#${att.attemptNumber.takeIf { it > 0 } ?: (idx + 1)}",
                                        fontSize = 9.5.sp,
                                        fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isLatest) AceGreenDark else AceTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Focused Action Recommendation
            val nextTip = when {
                evaluation.incorrectCount > 0 ->
                    "Review your ${evaluation.incorrectCount} wrong answers in Solutions to turn negative marks into gains."
                evaluation.unattemptedCount > 0 ->
                    "Attempt rate was $attemptRatePct%. Practice pacing slightly faster to cover the remaining ${evaluation.unattemptedCount} questions."
                else ->
                    "Zero errors on attempted questions. Try a timed full-length set next to maintain accuracy under pressure."
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = AceGreenDark,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = nextTip,
                    fontSize = 11.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun ProgressMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    subValue: String,
    accentColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AceCardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = AceTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AceTextDark,
                maxLines = 1
            )
            Text(
                text = subValue,
                fontSize = 10.sp,
                color = AceTextMuted,
                maxLines = 1
            )
        }
    }
}

private fun formatMarksCompact(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
