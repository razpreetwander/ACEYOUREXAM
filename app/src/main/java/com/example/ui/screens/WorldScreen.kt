package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.components.EntranceStyle
import com.example.ui.components.ScreenEnterMotion
import com.example.ui.components.StaggeredEntrance
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import androidx.compose.ui.window.Dialog
import com.example.data.AppRepository
import com.example.data.LeaderboardUser
import com.example.ui.theme.MinecraftFontFamily

/**
 * EXACT REPLICA OF USER-REQUESTED LEADERBOARD SCREEN
 * - Top 3 3D Podium Graph matching screenshot IMG_20261027_112829_a06953db.jpg:
 *   - Golden Trophy above #1
 *   - Center #1: Tallest Amber Pillar (Color(0xFFF59E0B)), Avatar 'A', Roman 'I' badge,
 *     Pill: "Accuracy :- 99% | 16h", inside pillar: "#1", Acc %, Points.
 *   - Left #2: Sky Blue Pillar (Color(0xFF38BDF8)), Avatar 'B', Roman 'II' badge,
 *     Pill: "Accuracy :- 98% \n | 19h 15m", inside pillar: "#2", Acc %, Points.
 *   - Right #3: Coral Pillar (Color(0xFFFB923C)), Avatar 'C', Roman 'III' badge,
 *     Pill: "Accuracy :-\n 97% | 19h 15m", inside pillar: "#3", Acc %, Points.
 * - Real-time Firebase Firestore synchronization with daily midnight & weekly resets.
 * - Tapping any podium or list row opens the User Profile modal with stats and direct chat action.
 */
@Composable
fun WorldScreen(
    repository: AppRepository,
    onBackClick: (() -> Unit)? = null,
    onNavigateToChat: ((String) -> Unit)? = null,
    onOpenProfile: ((String) -> Unit)? = null
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        repository.startListeningToLeaderboard()
    }

    val allUsers by repository.leaderboardUsers.collectAsState()
    val currentPeriod by repository.leaderboardPeriod.collectAsState()
    val currentUserAvatarUrl by repository.userAvatarUrl.collectAsState()

    // State for selected user profile dialog
    var selectedUserProfile by remember { mutableStateOf<LeaderboardUser?>(null) }

    val top1 = allUsers.getOrNull(0)
    val top2 = allUsers.getOrNull(1)
    val top3 = allUsers.getOrNull(2)
    val listUsers = remember(allUsers) { if (allUsers.size > 3) allUsers.drop(3) else emptyList() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // ================= 1. TOP HEADER WITH SUBTLE BOTTOM LINE =================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.Black
                        )
                    }
                }
                Text(
                    text = "Leaderboard",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Spacer(modifier = Modifier.weight(1f))

                // Time Period Filters: Today / Weekly / All-Time
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "TODAY" to "Today",
                            "WEEKLY" to "Week",
                            "ALL_TIME" to "All"
                        ).forEach { (periodKey, label) ->
                            val isSelected = currentPeriod == periodKey
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) Color(0xFF1E293B) else Color.Transparent)
                                    .clickable { repository.setLeaderboardPeriod(periodKey) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 1.dp,
                color = Color(0xFFE2E8F0)
            )
        }

        // ================= 2. SCROLLABLE CONTENT (PODIUM + RANKS 4-100) =================
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF9FAFB)),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                if (allUsers.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFECFDF5)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = "Leaderboard",
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "No tests completed today",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Complete a mock test to appear on today's leaderboard.",
                                    fontSize = 13.sp,
                                    color = Color(0xFF64748B),
                                    textAlign = TextAlign.Center,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                } else {
                    // Podium Section (White background)
                    item {
                        ScreenEnterMotion(
                            style = EntranceStyle.PODIUM_RISE,
                            triggerKey = currentPeriod
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .padding(top = 8.dp, bottom = 0.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                            // 3 PODIUM TOWERS STANDING ON THE BASELINE
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                // ---- RANK 2 (LEFT PODIUM TOWER) ----
                                if (top2 != null) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                val targetId = top2.uid.ifBlank { top2.name }
                                                if (onOpenProfile != null) onOpenProfile(targetId) else selectedUserProfile = top2
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        // Avatar + Shield
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            UserAvatarBox(
                                                name = top2.name,
                                                userCharId = top2.userCharId,
                                                userPoseIndex = top2.userPoseIndex,
                                                avatarBgColor = top2.avatarBgColor,
                                                photoUrl = top2.photoUrl,
                                                bgThemeIndex = top2.bgThemeIndex,
                                                avatarCropMode = top2.avatarCropMode,
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .border(2.dp, Color(0xFF94A3B8), CircleShape)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = 4.dp, y = 4.dp)
                                                    .size(width = 24.dp, height = 26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFD1D5DB))
                                                    .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(6.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "II",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF475569)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = top2.name,
                                            fontFamily = MinecraftFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1E293B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color(0xFFF3F0FF),
                                            border = BorderStroke(0.5.dp, Color(0xFFDDD6FE))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = "Acc :- ${top2.accuracy}%",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color.Black,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = top2.studyTime,
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF135A36),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(145.dp)
                                                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                                .background(Color(0xFF38BDF8)),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(top = 16.dp, bottom = 10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = "#2",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 32.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "${top2.accuracy}% Acc",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = top2.pointsFormatted,
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 12.sp,
                                                        color = Color.White.copy(alpha = 0.9f)
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .background(Color(0xFF0284C7))
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }

                                // ---- RANK 1 (CENTER PODIUM TOWER) ----
                                if (top1 != null) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1.15f)
                                            .clickable {
                                                val targetId = top1.uid.ifBlank { top1.name }
                                                if (onOpenProfile != null) onOpenProfile(targetId) else selectedUserProfile = top1
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        TrophyIcon(modifier = Modifier.size(28.dp))

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            UserAvatarBox(
                                                name = top1.name,
                                                userCharId = top1.userCharId,
                                                userPoseIndex = top1.userPoseIndex,
                                                avatarBgColor = top1.avatarBgColor,
                                                photoUrl = top1.photoUrl,
                                                bgThemeIndex = top1.bgThemeIndex,
                                                avatarCropMode = top1.avatarCropMode,
                                                modifier = Modifier
                                                    .size(92.dp)
                                                    .border(2.5.dp, Color(0xFFF59E0B), CircleShape)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = 4.dp, y = 4.dp)
                                                    .size(width = 26.dp, height = 28.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFE5A912))
                                                    .border(1.dp, Color(0xFFB45309), RoundedCornerShape(6.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "I",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF78350F)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = top1.name,
                                            fontFamily = MinecraftFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1E293B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color(0xFFFFF0C2),
                                            border = BorderStroke(0.5.dp, Color(0xFFFDE68A))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = "Acc :- ${top1.accuracy}%",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color.Black,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = top1.studyTime,
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF135A36),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(185.dp)
                                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                                .background(Color(0xFFF59E0B)),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(top = 20.dp, bottom = 10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = "#1",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 38.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "${top1.accuracy}% Acc",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = top1.pointsFormatted,
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 13.sp,
                                                        color = Color.White.copy(alpha = 0.9f)
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .background(Color(0xFFD97706))
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1.15f))
                                }

                                // ---- RANK 3 (RIGHT PODIUM TOWER) ----
                                if (top3 != null) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                val targetId = top3.uid.ifBlank { top3.name }
                                                if (onOpenProfile != null) onOpenProfile(targetId) else selectedUserProfile = top3
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            UserAvatarBox(
                                                name = top3.name,
                                                userCharId = top3.userCharId,
                                                userPoseIndex = top3.userPoseIndex,
                                                avatarBgColor = top3.avatarBgColor,
                                                photoUrl = top3.photoUrl,
                                                bgThemeIndex = top3.bgThemeIndex,
                                                avatarCropMode = top3.avatarCropMode,
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .border(2.dp, Color(0xFFCD7F32), CircleShape)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = 4.dp, y = 4.dp)
                                                    .size(width = 24.dp, height = 26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFCD7F32))
                                                    .border(1.dp, Color(0xFF92400E), RoundedCornerShape(6.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "III",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = top3.name,
                                            fontFamily = MinecraftFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1E293B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color(0xFFFED7AA),
                                            border = BorderStroke(0.5.dp, Color(0xFFFDBA74))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = "Acc :- ${top3.accuracy}%",
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color.Black,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = top3.studyTime,
                                                    fontFamily = MinecraftFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF135A36),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                                .background(Color(0xFFFB923C)),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(top = 14.dp, bottom = 10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = "#3",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 30.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "${top3.accuracy}% Acc",
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = top3.pointsFormatted,
                                                        fontFamily = MinecraftFontFamily,
                                                        fontSize = 12.sp,
                                                        color = Color.White.copy(alpha = 0.9f)
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .background(Color(0xFFEA580C))
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        }
                    }
                }

                // Divider spacing
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // ================= 3. RANKS 4 TO 100 LIST =================
                itemsIndexed(
                    items = listUsers,
                    key = { _, user -> user.rank },
                    contentType = { _, _ -> "leaderboard_row" }
                ) { _, user ->
                    LeaderboardRowItem(
                        user = user,
                        onClick = {
                            val targetId = user.uid.ifBlank { user.name }
                            if (onOpenProfile != null) onOpenProfile(targetId) else selectedUserProfile = user
                        }
                    )
                }
            }

            // STICKY BOTTOM USER RANK BAR (Showing Current User's Real Test Stats & Rank)
            val currentUserName by repository.userName.collectAsState()
            val currentUserBgColorLong by repository.userProfileBgColor.collectAsState()
            val currentUserBgColor = Color(currentUserBgColorLong)
            val currentUserCharId by repository.userCharId.collectAsState()
            val currentUserPoseIdx by repository.userPoseIndex.collectAsState()
            val currentUserBgThemeIdx by repository.userBgThemeIndex.collectAsState()
            val currentUserCropMode by repository.userAvatarCropMode.collectAsState()
            val myTestAttempts by repository.testAttempts.collectAsState()
            val myLeaderboardEntry = remember(allUsers) { allUsers.firstOrNull { it.isUser } }
            val myRealRankText = if (myLeaderboardEntry != null) "#${myLeaderboardEntry.rank}" else "--"
            val myRealScoreText = remember(myLeaderboardEntry, myTestAttempts) {
                when {
                    myLeaderboardEntry != null -> "${myLeaderboardEntry.pointsFormatted} Score | ${myLeaderboardEntry.accuracy}%"
                    myTestAttempts.isNotEmpty() -> {
                        val totalScore = myTestAttempts.sumOf { it.score.coerceAtLeast(0.0) }
                        val avgAcc = myTestAttempts.map { it.accuracyPercentage }.average().toInt().coerceIn(0, 100)
                        "${if (totalScore % 1.0 == 0.0) totalScore.toInt().toString() else "%.1f".format(totalScore)} Score | $avgAcc%"
                    }
                    else -> "No Test Yet"
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clickable {
                        onOpenProfile?.invoke(currentUserName)
                    },
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                shadowElevation = 10.dp,
                border = BorderStroke(2.dp, currentUserBgColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = myRealRankText,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = currentUserBgColor,
                        modifier = Modifier.width(42.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    UserAvatarBox(
                        name = currentUserName.ifBlank { "You" },
                        userCharId = currentUserCharId,
                        userPoseIndex = currentUserPoseIdx,
                        avatarBgColor = currentUserBgColorLong,
                        photoUrl = currentUserAvatarUrl.orEmpty(),
                        bgThemeIndex = currentUserBgThemeIdx,
                        avatarCropMode = currentUserCropMode,
                        modifier = Modifier.size(44.dp)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "${currentUserName.ifBlank { "Student" }} (You)",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (myLeaderboardEntry != null || myTestAttempts.isNotEmpty()) {
                                "${myLeaderboardEntry?.totalTests ?: myTestAttempts.size} Tests Attempted"
                            } else {
                                "Attempt a test to get ranked"
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = currentUserBgColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = myRealScoreText,
                            fontFamily = MinecraftFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = currentUserBgColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // ================= USER PROFILE DIALOG ON TAP =================
    selectedUserProfile?.let { user ->
        UserProfileInspectionDialog(
            user = user,
            onDismiss = { selectedUserProfile = null },
            onStartChat = {
                selectedUserProfile = null
                onNavigateToChat?.invoke(user.uid.ifBlank { user.name })
            },
            onSendRequest = {
                repository.sendMessageRequest(user.uid.ifBlank { "user_${user.rank}" }, "Hey ${user.name}, let's prepare together!")
                selectedUserProfile = null
            }
        )
    }
}

/**
 * Individual List Row for Ranks 4 to 100 matching the screenshot exactly
 */
@Composable
private fun LeaderboardRowItem(
    user: LeaderboardUser,
    onClick: () -> Unit
) {
    val bgColor = when (user.rank) {
        4 -> Color(0xFFE86B99) // Pink
        5 -> Color(0xFF78AEE5) // Sky Blue
        6 -> Color(0xFFFDC539) // Yellow
        7 -> Color(0xFFE86B99) // Pink
        else -> {
            val palette = listOf(
                Color(0xFFE86B99),
                Color(0xFF78AEE5),
                Color(0xFFFDC539),
                Color(0xFF9F75FF),
                Color(0xFF4ECDC4),
                Color(0xFFFC8181)
            )
            palette[(user.rank - 4) % palette.size]
        }
    }

    val initial = user.name.firstOrNull()?.uppercase() ?: "A"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rank Number
        Text(
            text = "${user.rank}",
            fontFamily = MinecraftFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            modifier = Modifier.width(36.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        // Circular Character Avatar (Always uses Dino Character Pose & Profile Background)
        UserAvatarBox(
            name = user.name,
            userCharId = user.userCharId,
            userPoseIndex = user.userPoseIndex,
            avatarBgColor = user.avatarBgColor,
            photoUrl = user.photoUrl,
            bgThemeIndex = user.bgThemeIndex,
            avatarCropMode = user.avatarCropMode,
            modifier = Modifier.size(48.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        // Aspirant Name & Points
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = user.name,
                fontFamily = MinecraftFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = user.pointsFormatted,
                fontSize = 12.sp,
                color = Color(0xFF64748B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Accuracy & Study Hours
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${user.accuracy}% | ",
                fontFamily = MinecraftFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = user.studyTime,
                fontFamily = MinecraftFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF135A36),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * 3D Golden Trophy Cup Icon drawn with Canvas
 */
@Composable
private fun TrophyIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Cup body
        val cupPath = Path().apply {
            moveTo(w * 0.25f, h * 0.15f)
            lineTo(w * 0.75f, h * 0.15f)
            lineTo(w * 0.68f, h * 0.55f)
            quadraticTo(w * 0.5f, h * 0.72f, w * 0.32f, h * 0.55f)
            close()
        }
        drawPath(cupPath, Color(0xFFF59E0B))

        // Handles
        drawCircle(
            color = Color(0xFFD97706),
            radius = w * 0.14f,
            center = Offset(w * 0.2f, h * 0.32f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.08f)
        )
        drawCircle(
            color = Color(0xFFD97706),
            radius = w * 0.14f,
            center = Offset(w * 0.8f, h * 0.32f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.08f)
        )

        // Stem
        drawRect(
            color = Color(0xFFD97706),
            topLeft = Offset(w * 0.44f, h * 0.65f),
            size = Size(w * 0.12f, h * 0.18f)
        )

        // Base
        drawRoundRect(
            color = Color(0xFFB45309),
            topLeft = Offset(w * 0.28f, h * 0.80f),
            size = Size(w * 0.44f, h * 0.14f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
        )
    }
}

/**
 * User Profile inspection modal when clicking any user from the leaderboard
 */
@Composable
private fun UserProfileInspectionDialog(
    user: LeaderboardUser,
    onDismiss: () -> Unit,
    onStartChat: () -> Unit,
    onSendRequest: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Aspirant Profile",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Avatar (Always uses Dino Character Pose & Profile Background)
                UserAvatarBox(
                    name = user.name,
                    userCharId = user.userCharId,
                    userPoseIndex = user.userPoseIndex,
                    avatarBgColor = user.avatarBgColor,
                    photoUrl = user.photoUrl,
                    bgThemeIndex = user.bgThemeIndex,
                    avatarCropMode = user.avatarCropMode,
                    modifier = Modifier.size(80.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = user.name,
                    fontFamily = MinecraftFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
                Text(
                    text = "${if (user.username.startsWith("@")) user.username else "@${user.username}"} • Rank #${user.rank} • UID #${user.userDigit}",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )

                if (user.bio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = user.bio,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF10B981),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Joined on ${user.joinedDate}",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Stats Cards Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "Accuracy",
                        value = "${user.accuracy}%",
                        color = Color(0xFF059669)
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "Study Time",
                        value = user.studyTime,
                        color = Color(0xFF2563EB)
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "Score",
                        value = "${user.pointsFormatted} pts",
                        color = Color(0xFFD97706)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSendRequest,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, Color(0xFF3B82F6))
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF3B82F6))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Friend", fontSize = 12.sp, color = Color(0xFF3B82F6))
                    }

                    Button(
                        onClick = onStartChat,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Direct Chat", fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = MinecraftFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                fontSize = 10.sp,
                color = Color(0xFF64748B)
            )
        }
    }
}
