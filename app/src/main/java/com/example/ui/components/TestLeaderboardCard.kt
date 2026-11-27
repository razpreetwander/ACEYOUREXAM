package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.AceTextMuted
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class TestLeaderboardEntry(
    val userId: String,
    val studentName: String,
    val score: Double,
    val maxMarks: Double,
    val accuracy: Int,
    val timeTakenSeconds: Int,
    val isCurrentUser: Boolean
)

@Composable
fun TestLeaderboardCard(
    testId: String,
    currentUserScore: Double,
    currentUserMaxMarks: Double,
    currentUserAccuracy: Int,
    currentUserTimeSeconds: Int
) {
    val repository = remember { runCatching { AppRepository.getInstance() }.getOrNull() }
    val currentUid = remember(repository) { repository?.getEffectiveUserId()?.trim().orEmpty() }
    val currentUserName = remember(repository) { repository?.userName?.value?.trim()?.ifBlank { "You" } ?: "You" }

    var isLoading by remember(testId) { mutableStateOf(true) }
    var entries by remember(testId) { mutableStateOf<List<TestLeaderboardEntry>>(emptyList()) }

    LaunchedEffect(testId, currentUserScore) {
        isLoading = true
        val merged = linkedMapOf<String, TestLeaderboardEntry>()

        // Always include the current student's live attempt
        val myKey = currentUid.ifBlank { "local_me" }
        merged[myKey] = TestLeaderboardEntry(
            userId = myKey,
            studentName = currentUserName,
            score = currentUserScore,
            maxMarks = currentUserMaxMarks,
            accuracy = currentUserAccuracy,
            timeTakenSeconds = currentUserTimeSeconds,
            isCurrentUser = true
        )

        if (testId.isNotBlank()) {
            try {
                val db = FirebaseFirestore.getInstance()
                val snap = db.collection("user_attempts")
                    .whereEqualTo("testId", testId)
                    .limit(120)
                    .get()
                    .await()

                val nameLookup = repository?.leaderboardUsers?.value?.associateBy({ it.uid }, { it.name }).orEmpty()

                for (doc in snap.documents) {
                    val uid = doc.getString("userId")?.trim().orEmpty().ifBlank { doc.id }
                    val docScore = (doc.get("score") as? Number)?.toDouble() ?: continue
                    val docMax = (doc.get("maxMarks") as? Number)?.toDouble() ?: currentUserMaxMarks
                    val docAcc = (doc.get("accuracy") as? Number)?.toInt() ?: 0
                    val docTime = (doc.get("timeTakenSeconds") as? Number)?.toInt() ?: 0
                    val rawName = doc.getString("studentName")?.takeIf { it.isNotBlank() }
                        ?: doc.getString("userName")?.takeIf { it.isNotBlank() }
                        ?: nameLookup[uid]?.takeIf { it.isNotBlank() }
                        ?: "Aspirant ${uid.take(4).uppercase(Locale.ROOT)}"

                    val isMe = uid == currentUid && currentUid.isNotBlank()
                    val existing = merged[uid]
                    if (existing == null || docScore > existing.score || (docScore == existing.score && docTime < existing.timeTakenSeconds)) {
                        merged[uid] = TestLeaderboardEntry(
                            userId = uid,
                            studentName = if (isMe) currentUserName else rawName,
                            score = if (isMe) maxOf(docScore, currentUserScore) else docScore,
                            maxMarks = docMax,
                            accuracy = docAcc,
                            timeTakenSeconds = docTime,
                            isCurrentUser = isMe
                        )
                    }
                }
            } catch (_: Exception) {
                // Keep local attempt visible even if offline
            }
        }

        entries = merged.values.sortedWith(
            compareByDescending<TestLeaderboardEntry> { it.score }
                .thenBy { it.timeTakenSeconds }
        )
        isLoading = false
    }

    val myRankIndex = entries.indexOfFirst { it.isCurrentUser }
    val myRank = if (myRankIndex >= 0) myRankIndex + 1 else 1
    val totalStudents = entries.size.coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Leaderboard",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Test Leaderboard",
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AceTextDark
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFECFDF5),
                    border = BorderStroke(1.dp, AceGreen.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Rank #$myRank / $totalStudents",
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AceGreenDark,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AceGreen)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Loading test rankings...", fontSize = 13.sp, color = AceTextMuted)
                }
            } else {
                val topList = entries.take(15)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topList.forEachIndexed { idx, entry ->
                        val rank = idx + 1
                        val rankLabel = when (rank) {
                            1 -> "🥇"
                            2 -> "🥈"
                            3 -> "🥉"
                            else -> "#$rank"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (entry.isCurrentUser) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                if (entry.isCurrentUser) 1.5.dp else 1.dp,
                                if (entry.isCurrentUser) AceGreen else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (rank <= 3) Color(0xFFFEF3C7) else Color(0xFFE2E8F0)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = rankLabel,
                                            fontSize = if (rank <= 3) 14.sp else 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceTextDark
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (entry.isCurrentUser) "${entry.studentName} (You)" else entry.studentName,
                                            fontFamily = FontFamily.Default,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = AceTextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Accuracy ${entry.accuracy}%",
                                            fontFamily = FontFamily.Default,
                                            fontSize = 11.5.sp,
                                            color = AceTextMuted
                                        )
                                    }
                                }

                                Text(
                                    text = "${String.format(Locale.US, "%.1f", entry.score)} / ${entry.maxMarks.toInt()}",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    color = if (entry.isCurrentUser) AceGreenDark else AceTextDark
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
