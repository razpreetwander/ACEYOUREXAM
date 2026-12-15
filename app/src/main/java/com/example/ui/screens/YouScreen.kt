package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.util.PlayBillingManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppRepository
import com.example.ui.components.CyanDiamondIcon
import com.example.ui.theme.*

data class DinoCharacterInfo(
    val id: Int,
    val name: String,
    val mainResId: Int,
    val poses: List<Int>,
    val diamondPrice: Int = 25
)

val dinoCharactersList = listOf(
    DinoCharacterInfo(
        id = 1,
        name = "Razz",
        mainResId = R.drawable.dino_char1_main,
        poses = listOf(
            R.drawable.dino_char1_pose1,
            R.drawable.dino_char1_pose2,
            R.drawable.dino_char1_pose3,
            R.drawable.dino_char1_pose4
        ),
        diamondPrice = 100
    ),
    DinoCharacterInfo(
        id = 2,
        name = "Hammu",
        mainResId = R.drawable.dino_char2_main,
        poses = listOf(
            R.drawable.dino_char2_pose1,
            R.drawable.dino_char2_pose2,
            R.drawable.dino_char2_pose3,
            R.drawable.dino_char2_pose4
        ),
        diamondPrice = 200
    ),
    DinoCharacterInfo(
        id = 3,
        name = "Ladki",
        mainResId = R.drawable.dino_char3_main,
        poses = listOf(
            R.drawable.dino_char3_pose1,
            R.drawable.dino_char3_pose2,
            R.drawable.dino_char3_pose3,
            R.drawable.dino_char3_pose4
        ),
        diamondPrice = 300
    ),
    DinoCharacterInfo(
        id = 4,
        name = "Dino Champ",
        mainResId = R.drawable.dino_char4_main,
        poses = listOf(
            R.drawable.dino_char4_pose1,
            R.drawable.dino_char4_pose2,
            R.drawable.dino_char4_pose3,
            R.drawable.dino_char4_pose4
        ),
        diamondPrice = 400
    )
)

data class ProfileBgOption(
    val id: Int,
    val name: String,
    val cardResId: Int,
    val profileResId: Int,
    val accentColor: Color = Color(0xFF10B981)
)

val profileBgOptions = listOf(
    ProfileBgOption(1, "BC 1 • Jungle Safari", R.drawable.bg_card_1, R.drawable.bg_profile_1, Color(0xFF16A34A)),
    ProfileBgOption(2, "BC 2 • Dino Desert", R.drawable.bg_card_2, R.drawable.bg_profile_2, Color(0xFFEA580C)),
    ProfileBgOption(3, "BC 3 • Mystic Valley", R.drawable.bg_card_3, R.drawable.bg_profile_3, Color(0xFF2563EB)),
    ProfileBgOption(4, "BC 4 • Sunset Horizon", R.drawable.bg_card_4, R.drawable.bg_profile_4, Color(0xFFD97706)),
    ProfileBgOption(5, "BC 5 • Emerald Grove", R.drawable.bg_card_5, R.drawable.bg_profile_5, Color(0xFF059669)),
    ProfileBgOption(6, "BC 6 • Obsidian Night", R.drawable.bg_card_6, R.drawable.bg_profile_6, Color(0xFF7C3AED))
)

@Composable
fun YouScreen(
    repository: AppRepository,
    onNavigate: (String) -> Unit,
    onOpenTest: (String) -> Unit = {},
    initialDinoAction: String? = null,
    initialDinoActionSeq: Int = 0,
    onConsumeInitialDinoAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val userName by repository.userName.collectAsState()
    val userHandle by repository.userHandle.collectAsState()
    val userGoal by repository.userGoal.collectAsState()
    val userStreak by repository.userStreak.collectAsState()
    val studyMedium by repository.studyMedium.collectAsState()
    val userAvatarUrl by repository.userAvatarUrl.collectAsState()
    val userCharId by repository.userCharId.collectAsState()
    val userPoseIndex by repository.userPoseIndex.collectAsState()
    val userProfileBgColor by repository.userProfileBgColor.collectAsState()
    val userBgThemeIndex by repository.userBgThemeIndex.collectAsState()
    val userBio by repository.userBio.collectAsState()
    val joinedDate by repository.joinedDate.collectAsState()
    val userAvatarCropMode by repository.userAvatarCropMode.collectAsState()
    val userDiamonds by repository.userDiamonds.collectAsState()
    val unlockedCharIds by repository.unlockedDinoCharIds.collectAsState()
    val unlockedFolderIds by repository.unlockedFolderIds.collectAsState()
    val accessExpiryTimestamps by repository.accessExpiryTimestamps.collectAsState()
    val revokedFolderIds by repository.revokedFolderIds.collectAsState()
    val fileSystemNodes by repository.fileSystemNodes.collectAsState()

    val activeBatchesList = remember(unlockedFolderIds, accessExpiryTimestamps, revokedFolderIds, fileSystemNodes) {
        val nowMs = System.currentTimeMillis()
        val lowerRevoked = revokedFolderIds.map { it.trim().lowercase(java.util.Locale.ROOT) }.toSet()
        val seenTitles = mutableSetOf<String>()
        val result = mutableListOf<Triple<String, Int, String>>() // Title, daysLeft (-1 = lifetime), expiryDateFormatted
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.ENGLISH)

        val candidateKeys = (unlockedFolderIds + accessExpiryTimestamps.keys).map { it.trim() }.filter { it.isNotBlank() }
        for (rawKey in candidateKeys) {
            val lowerKey = rawKey.lowercase(java.util.Locale.ROOT)
            if (lowerKey in lowerRevoked) continue
            if (rawKey !in unlockedFolderIds && unlockedFolderIds.none { it.equals(rawKey, ignoreCase = true) }) continue

            val expMs = accessExpiryTimestamps[rawKey]
                ?: accessExpiryTimestamps.entries.firstOrNull { it.key.equals(rawKey, ignoreCase = true) }?.value
                ?: 0L
            if (expMs in 1L..nowMs) continue // Already expired -> automatically locked

            // Resolve clean batch/exam name
            val matchedNode = fileSystemNodes.firstOrNull {
                it.id.equals(rawKey, ignoreCase = true) ||
                    it.fullPath.equals(rawKey, ignoreCase = true) ||
                    it.title.equals(rawKey, ignoreCase = true)
            }
            val rawName = matchedNode?.title ?: rawKey.substringAfterLast("/").replace("_", " ").trim()
            val cleanLower = rawName.lowercase(java.util.Locale.ROOT).trim()
            if (cleanLower in setOf(
                    "mock test", "mock tests", "pyq", "short practice set", "study notes",
                    "competitive", "government & competitive exams", "school", "skills", "university"
                )
            ) continue
            if (rawName.startsWith("test_", ignoreCase = true) || rawName.startsWith("sub_", ignoreCase = true)) continue

            val displayTitle = rawName.uppercase(java.util.Locale.ROOT)
            if (!seenTitles.add(displayTitle)) continue

            val daysLeft = if (expMs > nowMs) {
                kotlin.math.ceil((expMs - nowMs).toDouble() / (1000.0 * 60.0 * 60.0 * 24.0)).toInt().coerceAtLeast(1)
            } else {
                -1
            }
            val expDateStr = if (expMs > nowMs) sdf.format(java.util.Date(expMs)) else "Lifetime"
            result.add(Triple(displayTitle, daysLeft, expDateStr))
        }
        result
    }

    // Dialog & Full Screen States (rememberSaveable keeps Settings open when returning from sub-routes)
    var showFullEditProfile by rememberSaveable { mutableStateOf(false) }
    var showFullSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showCharacterPickerDialog by remember { mutableStateOf(false) }
    var showPosePickerDialog by remember { mutableStateOf(false) }
    var posePreviewCharId by remember(userCharId) {
        mutableIntStateOf(if (userCharId in 1..4) userCharId else 1)
    }
    var showBackgroundPickerDialog by remember { mutableStateOf(false) }
    var showEditHandleDialog by remember { mutableStateOf(false) }
    var showSelectExamDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialDinoAction, initialDinoActionSeq) {
        when (initialDinoAction) {
            "unlock_champ" -> {
                posePreviewCharId = 4
                showPosePickerDialog = true
                onConsumeInitialDinoAction()
            }
            "unlock_ladki", "see_poses" -> {
                posePreviewCharId = 3
                showPosePickerDialog = true
                onConsumeInitialDinoAction()
            }
            "choose_character" -> {
                showCharacterPickerDialog = true
                onConsumeInitialDinoAction()
            }
        }
    }

    val isCurrentCharUnlocked = userCharId > 0 && userCharId in unlockedCharIds
    val activeChar = dinoCharactersList.firstOrNull { it.id == userCharId } ?: dinoCharactersList[0]
    val activePoseRes = if (userPoseIndex == 0) {
        activeChar.poses.firstOrNull() ?: activeChar.mainResId
    } else {
        activeChar.poses.getOrElse(userPoseIndex - 1) { activeChar.poses.firstOrNull() ?: activeChar.mainResId }
    }
    val activeBgColor = Color(userProfileBgColor)
    val activeBgTheme = profileBgOptions.firstOrNull { it.id == userBgThemeIndex } ?: profileBgOptions[0]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ================= 1. TOP HEADER: Username, Diamonds Badge, Share Icon & Gear Settings Icon =================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (userHandle.isBlank()) "Username" else if (userHandle.startsWith("@")) userHandle.removePrefix("@") else userHandle,
                fontFamily = MinecraftFontFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B3B36),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFE0F2FE),
                    border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clickable { onNavigate("buy_diamonds") }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CyanDiamondIcon(modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$userDiamonds",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0284C7)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Connect with me on AceYourExam! Username: $userHandle"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.IosShare,
                        contentDescription = "Share Profile",
                        tint = Color(0xFF1B3B36),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = { showFullSettingsScreen = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color(0xFF1B3B36),
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ================= 2. HERO BUSH / PROFILE PICTURE PLACEHOLDER =================
        // Displays selected Theme's Background Card (BC 1 .. BC 6)
        com.example.ui.components.ScreenEnterMotion(
            style = com.example.ui.components.EntranceStyle.ZOOM_POP,
            triggerKey = "${activeBgTheme.id}_${userCharId}_${userPoseIndex}"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(activeBgColor)
                    .clickable { showBackgroundPickerDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = activeBgTheme.cardResId),
                    contentDescription = activeBgTheme.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                if (!isCurrentCharUnlocked) {
                    Image(
                        painter = painterResource(id = R.drawable.dino_bush_top_asset),
                        contentDescription = "Dino Bush Placeholder",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    )
                } else {
                    com.example.ui.components.MascotAvatarImage(
                        resId = activePoseRes,
                        cropMode = userAvatarCropMode,
                        contentDescription = "Selected Character Pose",
                        isCircleAvatar = false,
                        fullPadding = 12.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ================= 3. PROFILE SECTION (Avatar + Info + Edit profile + 3 Action Boxes Below) =================
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(activeBgColor)
                        .border(1.5.dp, Color(0xFF1B3B36), CircleShape)
                        .clickable { showCharacterPickerDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    // Profile background theme image overlay (PROFILE BACKGROUND 1..6)
                    Image(
                        painter = painterResource(id = activeBgTheme.profileResId),
                        contentDescription = activeBgTheme.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    val activeCharRes = if (isCurrentCharUnlocked) activePoseRes else R.drawable.dino_bush_top_asset
                    if (!isCurrentCharUnlocked) {
                        Image(
                            painter = painterResource(id = activeCharRes),
                            contentDescription = "Character Avatar",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .padding(4.dp)
                                .fillMaxSize()
                        )
                    } else {
                        com.example.ui.components.MascotAvatarImage(
                            resId = activeCharRes,
                            cropMode = userAvatarCropMode,
                            contentDescription = "Character Avatar",
                            isCircleAvatar = true,
                            fullPadding = 4.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }

                    // Edit Pencil Badge Overlay
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.dp, Color(0xFF1B3B36), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit",
                            tint = Color(0xFF1B3B36),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName.ifBlank { "Name" },
                        fontFamily = MinecraftFontFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1B3B36)
                    )
                    Text(
                        text = if (userHandle.isBlank()) "Username" else if (userHandle.startsWith("@")) userHandle else "@$userHandle",
                        fontSize = 13.sp,
                        color = Color(0xFF555555)
                    )
                    if (userBio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = userBio,
                            fontSize = 12.sp,
                            color = Color(0xFF10B981),
                            maxLines = 2
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Edit Profile Button -> Opens Full Screen Profile Edit Page!
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.Black),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showFullEditProfile = true }
            ) {
                Text(
                    text = "Edit profile",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 9.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3 Equal-Width Action Boxes Below Edit Profile: Pose | @ Username | Background
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Pose Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            posePreviewCharId = if (userCharId in 1..4) userCharId else 1
                            showPosePickerDialog = true
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4C7844)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = activePoseRes),
                                contentDescription = "Pose",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Pose",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                    }
                }

                // 2. @ Username Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showEditHandleDialog = true }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF334155)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "@",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Username",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                    }
                }

                // 3. Background Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showBackgroundPickerDialog = true }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0F4739)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "Background",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Background",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // ================= 4. STATS & MEDIUM CARD =================
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFF7F8FA),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (activeBatchesList.isNotEmpty()) {
                        "Active Batch Member (${activeBatchesList.size}) • Joined on $joinedDate"
                    } else {
                        "Free plan • Joined on $joinedDate"
                    },
                    fontSize = 12.sp,
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (activeBatchesList.isNotEmpty()) Color(0xFF059669) else Color(0xFF6B7280)
                )

                if (activeBatchesList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeBatchesList.forEach { (batchTitle, daysLeft, expDateStr) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFECFDF5),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6EE7B7)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = "$batchTitle Batch",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF065F46),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (daysLeft > 0) "Valid till $expDateStr" else "Full Access",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF047857),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF059669)
                                    ) {
                                        Text(
                                            text = if (daysLeft > 0) {
                                                "$daysLeft ${if (daysLeft == 1) "Day" else "Days"} Left"
                                            } else {
                                                "Active"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 3 Column Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Preparing For
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Preparing For", fontFamily = MinecraftFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B7280))
                    }

                    // Goal
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { showSelectExamDialog = true }
                    ) {
                        Text("Goal", fontFamily = MinecraftFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (userGoal.isBlank()) "UPSC" else userGoal,
                            fontFamily = MinecraftFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }

                    // streak
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("streak", fontFamily = MinecraftFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (userStreak > 0) "$userStreak" else "-",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B7280)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Your Medium Row
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEEF0F4),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Your Medium:",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )

                        Row(
                            modifier = Modifier
                                .background(Color(0xFFE2E6EC), RoundedCornerShape(10.dp))
                                .padding(3.dp)
                        ) {
                            // Hinglish
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (studyMedium == "Hinglish") Color.White else Color.Transparent,
                                modifier = Modifier.clickable {
                                    repository.setStudyMedium("Hinglish")
                                }
                            ) {
                                Text(
                                    text = "Hinglish",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (studyMedium == "Hinglish") Color(0xFF10B981) else Color(0xFF6B7280),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            // English
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (studyMedium == "English") Color.White else Color.Transparent,
                                modifier = Modifier.clickable {
                                    repository.setStudyMedium("English")
                                }
                            ) {
                                Text(
                                    text = "English",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (studyMedium == "English") Color(0xFF10B981) else Color(0xFF6B7280),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // ================= FULL PAGE EDIT PROFILE OVERLAY =================
    if (showFullEditProfile) {
        EditProfileFullScreen(
            repository = repository,
            onDismiss = { showFullEditProfile = false },
            onOpenCharacterPicker = { showCharacterPickerDialog = true },
            onOpenPosePicker = {
                posePreviewCharId = if (userCharId in 1..4) userCharId else 1
                showPosePickerDialog = true
            },
            onOpenBackgroundPicker = { showBackgroundPickerDialog = true },
            onAccountDeleted = {
                showFullEditProfile = false
                showFullSettingsScreen = false
                onNavigate("login")
            }
        )
    }

    // ================= CHARACTER PICKER DIALOG (4 MAIN DINO CHARACTERS) =================
    if (showCharacterPickerDialog) {
        Dialog(onDismissRequest = { showCharacterPickerDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose Main Character",
                                fontFamily = MinecraftFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = Color(0xFF1B3B36)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Attempt tests to earn Diamonds & unlock characters",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CyanDiamondIcon(modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$userDiamonds",
                                    fontFamily = MinecraftFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF0284C7)
                                )
                            }
                        }
                        IconButton(onClick = { showCharacterPickerDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(dinoCharactersList, key = { it.id }) { choice ->
                            val isUnlocked = choice.id in unlockedCharIds
                            val isSelected = isUnlocked && choice.id == userCharId
                            val canAfford = userDiamonds >= choice.diamondPrice

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    isSelected -> Color(0xFFDCFCE7)
                                    isUnlocked -> Color(0xFFF0FDF4)
                                    else -> Color(0xFFF8FAFC)
                                },
                                border = BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    when {
                                        isSelected -> Color(0xFF10B981)
                                        isUnlocked -> Color(0xFF86EFAC)
                                        canAfford -> Color(0xFF38BDF8)
                                        else -> Color(0xFFE2E8F0)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isUnlocked) {
                                            val targetPose = if (choice.id == userCharId && userPoseIndex in 1..4) userPoseIndex else 1
                                            repository.setDinoCharacterAndPose(choice.id, targetPose)
                                            Toast.makeText(context, "${choice.name} equipped", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val bought = repository.purchaseDinoCharacter(choice.id, choice.diamondPrice, 1)
                                            if (bought) {
                                                Toast.makeText(
                                                    context,
                                                    "${choice.name} unlocked for ${choice.diamondPrice} Diamonds",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    "Need ${choice.diamondPrice} Diamonds for ${choice.name} (Have $userDiamonds)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd, modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = choice.mainResId),
                                                contentDescription = choice.name,
                                                modifier = Modifier.size(76.dp)
                                            )
                                        }
                                        if (!isUnlocked) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF0F172A).copy(alpha = 0.75f),
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Lock,
                                                        contentDescription = "Locked",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = choice.name,
                                        fontSize = 12.sp,
                                        fontFamily = MinecraftFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B3B36),
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (isUnlocked) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) Color(0xFF10B981) else Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = if (isSelected) "Equipped" else "Set DP",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else Color(0xFF15803D),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (canAfford) Color(0xFF0284C7) else Color(0xFFE2E8F0)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Buy • ",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (canAfford) Color.White else Color(0xFF475569)
                                                )
                                                CyanDiamondIcon(modifier = Modifier.size(13.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = "${choice.diamondPrice}",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (canAfford) Color.White else Color(0xFF475569)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { showCharacterPickerDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B3B36)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // ================= POSE PICKER DIALOG (4 POSES FOR SELECTED CHARACTER) =================
    if (showPosePickerDialog) {
        val previewChar = dinoCharactersList.firstOrNull { it.id == posePreviewCharId } ?: dinoCharactersList[0]
        val isPreviewCharUnlocked = previewChar.id in unlockedCharIds
        val canAffordPreviewChar = userDiamonds >= previewChar.diamondPrice

        Dialog(onDismissRequest = { showPosePickerDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select Pose • ${previewChar.name}",
                                fontFamily = MinecraftFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color(0xFF1B3B36)
                            )
                            if (isPreviewCharUnlocked) {
                                Text(
                                    text = "Unlocked • Tap a pose to equip",
                                    fontSize = 11.sp,
                                    color = Color(0xFF10B981),
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Unlock ${previewChar.name} for ",
                                        fontSize = 11.sp,
                                        color = Color(0xFF0284C7),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    CyanDiamondIcon(modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${previewChar.diamondPrice}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF0284C7),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CyanDiamondIcon(modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$userDiamonds",
                                    fontFamily = MinecraftFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF0284C7)
                                )
                            }
                        }
                        IconButton(onClick = { showPosePickerDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Character Selector Tabs inside Pose Dialog
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dinoCharactersList.forEach { charItem ->
                            val isTabSelected = charItem.id == previewChar.id
                            val isCharOwned = charItem.id in unlockedCharIds
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isTabSelected) Color(0xFF1B3B36) else Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { posePreviewCharId = charItem.id }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = charItem.name.removePrefix("Dino "),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTabSelected) Color.White else Color(0xFF334155),
                                        maxLines = 1
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isCharOwned) {
                                            Text(
                                                text = "Owned",
                                                fontSize = 9.sp,
                                                color = if (isTabSelected) Color(0xFF86EFAC) else Color(0xFF64748B)
                                            )
                                        } else {
                                            CyanDiamondIcon(modifier = Modifier.size(10.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "${charItem.diamondPrice}",
                                                fontSize = 9.sp,
                                                color = if (isTabSelected) Color(0xFF86EFAC) else Color(0xFF64748B)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(previewChar.poses, key = { index, _ -> index }) { index, poseResId ->
                            val poseNum = index + 1
                            val isSelected = isPreviewCharUnlocked && previewChar.id == userCharId && poseNum == userPoseIndex
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color(0xFF10B981) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isPreviewCharUnlocked) {
                                            repository.setDinoCharacterAndPose(previewChar.id, poseNum)
                                        } else {
                                            val bought = repository.purchaseDinoCharacter(previewChar.id, previewChar.diamondPrice, poseNum)
                                            if (bought) {
                                                Toast.makeText(
                                                    context,
                                                    "${previewChar.name} (Pose $poseNum) purchased for ${previewChar.diamondPrice} Diamonds",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    "Need ${previewChar.diamondPrice} Diamonds for ${previewChar.name} (You have $userDiamonds)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        painter = painterResource(id = poseResId),
                                        contentDescription = "Pose $poseNum",
                                        modifier = Modifier.size(76.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Pose $poseNum",
                                        fontSize = 12.sp,
                                        fontFamily = MinecraftFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B3B36),
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    if (isSelected) {
                                        Text(
                                            text = "Equipped",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF10B981),
                                            textAlign = TextAlign.Center
                                        )
                                    } else if (isPreviewCharUnlocked) {
                                        Text(
                                            text = "Tap to Equip",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF10B981),
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "Buy • ",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (canAffordPreviewChar) Color(0xFF0284C7) else Color(0xFF64748B)
                                            )
                                            CyanDiamondIcon(modifier = Modifier.size(10.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "${previewChar.diamondPrice}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (canAffordPreviewChar) Color(0xFF0284C7) else Color(0xFF64748B)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!isPreviewCharUnlocked) {
                        Button(
                            onClick = {
                                val bought = repository.purchaseDinoCharacter(previewChar.id, previewChar.diamondPrice, 1)
                                if (bought) {
                                    Toast.makeText(
                                        context,
                                        "${previewChar.name} unlocked for ${previewChar.diamondPrice} Diamonds",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showPosePickerDialog = false
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Need ${previewChar.diamondPrice} Diamonds to unlock ${previewChar.name} (Have $userDiamonds)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (canAffordPreviewChar) Color(0xFF0284C7) else Color(0xFF64748B)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Buy ${previewChar.name} & Poses • ",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                CyanDiamondIcon(modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${previewChar.diamondPrice}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Button(
                        onClick = { showPosePickerDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B3B36)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // ================= BACKGROUND PICKER DIALOG =================
    if (showBackgroundPickerDialog) {
        Dialog(onDismissRequest = { showBackgroundPickerDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Select Profile Background",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF1B3B36)
                        )
                        IconButton(onClick = { showBackgroundPickerDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(profileBgOptions, key = { it.id }) { bgOpt ->
                            val isSelected = bgOpt.id == userBgThemeIndex
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = androidx.compose.foundation.BorderStroke(
                                    if (isSelected) 3.dp else 1.dp,
                                    if (isSelected) bgOpt.accentColor else Color(0xFFD1D5DB)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp)
                                    .clickable {
                                        repository.setUserBgThemeIndex(bgOpt.id)
                                    }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Image(
                                        painter = painterResource(id = bgOpt.cardResId),
                                        contentDescription = bgOpt.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.35f))
                                    )
                                    Text(
                                        text = bgOpt.name,
                                        fontSize = 11.5.sp,
                                        fontFamily = MinecraftFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { showBackgroundPickerDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B3B36)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // ================= EDIT HANDLE DIALOG (APP THEME + UNIQUE USERNAME CHECK) =================
    if (showEditHandleDialog) {
        var tempHandle by remember { mutableStateOf(userHandle.removePrefix("@")) }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        var isSavingHandle by remember { mutableStateOf(false) }
        val isTakenLocal = remember(tempHandle) {
            tempHandle.trim().length >= 2 && repository.isUsernameTakenByAnotherUser(tempHandle)
        }

        Dialog(onDismissRequest = { if (!isSavingHandle) showEditHandleDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                border = BorderStroke(2.dp, Color(0xFF0F4739)),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFDCFCE7),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "@",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = Color(0xFF0F4739)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Edit Username",
                                    fontFamily = MinecraftFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = Color(0xFF0F4739)
                                )
                                Text(
                                    text = "Unique ID handle for login & search",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSavingHandle) showEditHandleDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = tempHandle,
                        onValueChange = {
                            tempHandle = it.replace(" ", "").lowercase()
                            errorMsg = null
                        },
                        prefix = {
                            Text(
                                text = "@",
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F4739),
                                fontSize = 15.sp
                            )
                        },
                        placeholder = {
                            Text("your_unique_username", color = Color(0xFF94A3B8), fontSize = 14.sp)
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Color(0xFF0F172A),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color(0xFFF8FAFC),
                            unfocusedContainerColor = Color(0xFFF8FAFC),
                            focusedBorderColor = if (isTakenLocal || errorMsg != null) Color(0xFFEF4444) else Color(0xFF0F4739),
                            unfocusedBorderColor = if (isTakenLocal || errorMsg != null) Color(0xFFEF4444) else Color(0xFFCBD5E1),
                            cursorColor = Color(0xFF0F4739)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    when {
                        errorMsg != null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = errorMsg!!,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }
                        isTakenLocal -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Username already taken. Choose another.",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }
                        tempHandle.trim().length >= 3 -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "@${tempHandle.trim()} is available",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF16A34A)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (!isSavingHandle) showEditHandleDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = Color(0xFF475569), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (isTakenLocal) {
                                    errorMsg = "This username is already taken by another student!"
                                    return@Button
                                }
                                isSavingHandle = true
                                repository.verifyAndSaveUniqueUserHandle(tempHandle) { success, err ->
                                    isSavingHandle = false
                                    if (success) {
                                        Toast.makeText(context, "Username updated to @${tempHandle.trim().removePrefix("@")}!", Toast.LENGTH_SHORT).show()
                                        showEditHandleDialog = false
                                    } else {
                                        errorMsg = err ?: "Could not update username"
                                    }
                                }
                            },
                            enabled = !isSavingHandle && !isTakenLocal && tempHandle.trim().length >= 3,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0F4739),
                                disabledContainerColor = Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isSavingHandle) "Checking..." else "Save",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // ================= FULL SCREEN SETTINGS PAGE =================
    AnimatedVisibility(
        visible = showFullSettingsScreen && !showFullEditProfile,
        enter = com.example.ui.components.AppRouteTransitions.folderLayerEnter(),
        exit = com.example.ui.components.AppRouteTransitions.folderLayerExit()
    ) {
        FullSettingsScreen(
            repository = repository,
            onDismiss = { showFullSettingsScreen = false },
            onOpenEditProfile = {
                // Keep showFullSettingsScreen = true so closing Edit Profile returns to Settings!
                showFullEditProfile = true
            },
            onOpenSelectGoal = {
                showSelectExamDialog = true
            },
            onNavigate = { dest ->
                showFullSettingsScreen = false
                onNavigate(dest)
            }
        )
    }

    // ================= SELECT GOAL EXAM DIALOG (WITH CUSTOM GOAL) =================
    if (showSelectExamDialog) {
        val exams = listOf("SSC CGL", "SSC GD", "PSSSB", "Police", "Patwari", "Railway RRB", "Army", "Banking", "Teaching")
        var customGoalText by remember(userGoal) {
            mutableStateOf(if (userGoal in exams) "" else userGoal)
        }
        val isCustomOverLimit = customGoalText.length > 15

        Dialog(onDismissRequest = { showSelectExamDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Target Exam / Goal",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF1B3B36)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Custom Goal Input Field (turns red when > 15 chars including spaces, no character limit text)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customGoalText,
                            onValueChange = { customGoalText = it },
                            placeholder = {
                                Text(
                                    text = "Write custom goal...",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.5.sp
                                )
                            },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            singleLine = true,
                            isError = isCustomOverLimit,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                                unfocusedTextColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                                errorTextColor = Color(0xFFDC2626),
                                focusedContainerColor = if (isCustomOverLimit) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                                unfocusedContainerColor = if (isCustomOverLimit) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                                errorContainerColor = Color(0xFFFEF2F2),
                                focusedBorderColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F4739),
                                unfocusedBorderColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFFCBD5E1),
                                errorBorderColor = Color(0xFFDC2626),
                                cursorColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F4739),
                                errorCursorColor = Color(0xFFDC2626)
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = {
                                if (!isCustomOverLimit && customGoalText.isNotBlank()) {
                                    repository.setUserGoal(customGoalText.trim())
                                    Toast.makeText(context, "Goal saved: ${customGoalText.trim()}", Toast.LENGTH_SHORT).show()
                                    showSelectExamDialog = false
                                }
                            },
                            enabled = customGoalText.isNotBlank() && !isCustomOverLimit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCustomOverLimit) Color(0xFFDC2626) else Color(0xFF0F4739),
                                disabledContainerColor = if (isCustomOverLimit) Color(0xFFFCA5A5) else Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "Save",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    exams.forEach { exam ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (userGoal == exam) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    repository.setUserGoal(exam)
                                    showSelectExamDialog = false
                                }
                        ) {
                            Text(
                                text = exam,
                                fontWeight = FontWeight.Bold,
                                color = if (userGoal == exam) Color(0xFF10B981) else Color(0xFF334155),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ================= FULL SCREEN EDIT PROFILE PAGE =================
@Composable
fun EditProfileFullScreen(
    repository: AppRepository,
    onDismiss: () -> Unit,
    onOpenCharacterPicker: () -> Unit,
    onOpenPosePicker: () -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onAccountDeleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val userName by repository.userName.collectAsState()
    val userHandle by repository.userHandle.collectAsState()
    val userGoal by repository.userGoal.collectAsState()
    val userBio by repository.userBio.collectAsState()
    val joinedDate by repository.joinedDate.collectAsState()
    val userCharId by repository.userCharId.collectAsState()
    val userPoseIndex by repository.userPoseIndex.collectAsState()
    val userProfileBgColor by repository.userProfileBgColor.collectAsState()
    val userBgThemeIndex by repository.userBgThemeIndex.collectAsState()
    val userAvatarCropMode by repository.userAvatarCropMode.collectAsState()
    val unlockedCharIds by repository.unlockedDinoCharIds.collectAsState()
    val isCurrentCharUnlocked = userCharId > 0 && userCharId in unlockedCharIds

    var tempName by remember { mutableStateOf(userName) }
    var tempHandle by remember { mutableStateOf(userHandle.removePrefix("@")) }
    var tempGoal by remember { mutableStateOf(userGoal) }
    var tempBio by remember { mutableStateOf(userBio) }
    var tempCropMode by remember(userAvatarCropMode) { mutableStateOf(userAvatarCropMode) }

    val activeChar = dinoCharactersList.firstOrNull { it.id == userCharId } ?: dinoCharactersList[0]
    val activePoseRes = if (userPoseIndex == 0) {
        activeChar.poses.firstOrNull() ?: activeChar.mainResId
    } else {
        activeChar.poses.getOrElse(userPoseIndex - 1) { activeChar.poses.firstOrNull() ?: activeChar.mainResId }
    }
    val activeBgColor = Color(userProfileBgColor)
    val activeBgTheme = profileBgOptions.firstOrNull { it.id == userBgThemeIndex } ?: profileBgOptions[0]

    androidx.activity.compose.BackHandler { onDismiss() }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFF1B3B36))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Edit Profile",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B3B36)
                        )
                    }

                    var isSavingProfile by remember { mutableStateOf(false) }
                    val isHandleTaken = remember(tempHandle) {
                        tempHandle.trim().length >= 2 && repository.isUsernameTakenByAnotherUser(tempHandle)
                    }

                    val isGoalOverLimit = tempGoal.length > 35

                    Button(
                        onClick = {
                            if (tempName.trim().length < 2) {
                                Toast.makeText(context, "Please enter a valid Full Name!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (tempGoal.isBlank()) {
                                Toast.makeText(context, "Please enter or select a Target Goal!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (isGoalOverLimit) {
                                Toast.makeText(context, "Target Goal must be 35 characters or less!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (isHandleTaken) {
                                Toast.makeText(context, "This username is already taken by another student!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSavingProfile = true
                            repository.verifyAndSaveUniqueUserHandle(tempHandle) { handleOk, err ->
                                isSavingProfile = false
                                if (handleOk) {
                                    repository.setUserName(tempName.trim())
                                    repository.setUserGoal(tempGoal.trim())
                                    repository.setUserBio(tempBio.trim())
                                    repository.setUserAvatarCropMode(tempCropMode)
                                    Toast.makeText(context, "Profile & Bio updated successfully!", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, err ?: "Username already taken!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSavingProfile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F4739),
                            disabledContainerColor = Color(0xFFCBD5E1)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isSavingProfile) "Saving..." else "Save", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Profile Image Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(activeBgColor)
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(20.dp))
                        .clickable { onOpenCharacterPicker() },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = activeBgTheme.cardResId),
                        contentDescription = activeBgTheme.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!isCurrentCharUnlocked) {
                        Image(
                            painter = painterResource(id = R.drawable.dino_bush_top_asset),
                            contentDescription = "Bush Placeholder",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    } else {
                        com.example.ui.components.MascotAvatarImage(
                            resId = activePoseRes,
                            cropMode = tempCropMode,
                            contentDescription = "Selected DP",
                            isCircleAvatar = false,
                            fullPadding = 10.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Action Pills to Change Picture/Pose/Background
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenCharacterPicker() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Face, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Avatar", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenPosePicker() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Pose", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenBackgroundPicker() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Backdrop", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        }
                    }
                }

                // Character Framing Selection (Full, Half, Face)
                Spacer(modifier = Modifier.height(18.dp))
                Text("Profile Framing", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(8.dp))
                val cropOptions = listOf(
                    Triple("full", "Full Body", "Complete view"),
                    Triple("half", "Half Body", "Waist up"),
                    Triple("face", "Face Zoom", "Close-up")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cropOptions.forEach { (modeKey, modeLabel, modeDesc) ->
                        val isSelected = tempCropMode.equals(modeKey, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, if (isSelected) Color(0xFF10B981) else Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { tempCropMode = modeKey }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = modeLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF166534) else Color(0xFF334155)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = modeDesc,
                                    fontSize = 10.sp,
                                    color = if (isSelected) Color(0xFF15803D) else Color(0xFF64748B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Input Fields
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color(0xFF0F172A),
                    unfocusedTextColor = Color(0xFF0F172A),
                    focusedContainerColor = Color(0xFFF8FAFC),
                    unfocusedContainerColor = Color(0xFFF8FAFC),
                    focusedBorderColor = Color(0xFF0F4739),
                    unfocusedBorderColor = Color(0xFFCBD5E1),
                    cursorColor = Color(0xFF0F4739),
                    focusedPlaceholderColor = Color(0xFF94A3B8),
                    unfocusedPlaceholderColor = Color(0xFF94A3B8),
                    focusedPrefixColor = Color(0xFF0F4739),
                    unfocusedPrefixColor = Color(0xFF0F4739)
                )

                Text("Full Name", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    placeholder = { Text("Enter your full name", color = Color(0xFF94A3B8)) },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFF0F172A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                val isUsernameTakenInForm = remember(tempHandle) {
                    tempHandle.trim().length >= 2 && repository.isUsernameTakenByAnotherUser(tempHandle)
                }

                Text("Username", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempHandle,
                    onValueChange = { tempHandle = it.replace(" ", "").lowercase() },
                    prefix = {
                        Text(
                            text = "@",
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F4739),
                            fontSize = 15.sp
                        )
                    },
                    placeholder = { Text("unique_username", color = Color(0xFF94A3B8)) },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFF0F172A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (isUsernameTakenInForm) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Username already taken. Choose another.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFDC2626)
                        )
                    }
                } else if (tempHandle.trim().length >= 3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "@${tempHandle.trim()} is available",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF16A34A)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Target Exam", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(8.dp))
                val exams = listOf("SSC CGL", "SSC GD", "PSSSB", "Police", "Patwari", "Railway", "Army", "Banking")
                val isTempGoalOverLimit = tempGoal.length > 35
                OutlinedTextField(
                    value = tempGoal,
                    onValueChange = { tempGoal = it },
                    placeholder = { Text("Enter custom goal...", color = Color(0xFF94A3B8)) },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    singleLine = true,
                    isError = isTempGoalOverLimit,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                        unfocusedTextColor = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFF0F172A),
                        errorTextColor = Color(0xFFDC2626),
                        focusedContainerColor = if (isTempGoalOverLimit) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                        unfocusedContainerColor = if (isTempGoalOverLimit) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                        errorContainerColor = Color(0xFFFEF2F2),
                        focusedBorderColor = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFF0F4739),
                        unfocusedBorderColor = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFFCBD5E1),
                        errorBorderColor = Color(0xFFDC2626),
                        cursorColor = if (isTempGoalOverLimit) Color(0xFFDC2626) else Color(0xFF0F4739),
                        errorCursorColor = Color(0xFFDC2626)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        exams.take(4).forEach { exam ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (tempGoal == exam) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (tempGoal == exam) Color(0xFF10B981) else Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tempGoal = exam }
                            ) {
                                Text(
                                    text = exam,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tempGoal == exam) Color(0xFF10B981) else Color(0xFF0F172A),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        exams.drop(4).forEach { exam ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (tempGoal == exam) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (tempGoal == exam) Color(0xFF10B981) else Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { tempGoal = exam }
                            ) {
                                Text(
                                    text = exam,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tempGoal == exam) Color(0xFF10B981) else Color(0xFF0F172A),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Bio", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tempBio,
                    onValueChange = { tempBio = it },
                    placeholder = { Text("Write something about your preparation goal...", color = Color(0xFF94A3B8)) },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFF0F172A),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                var showDeleteAccountDialog by remember { mutableStateOf(false) }
                var isDeletingAccount by remember { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isDeletingAccount) { showDeleteAccountDialog = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Delete Account",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDeletingAccount) "Scheduling Deletion..." else "Delete Account",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }

                if (showDeleteAccountDialog) {
                    AlertDialog(
                        onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
                        containerColor = Color.White,
                        title = {
                            Text(
                                text = "Delete Account?",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFDC2626)
                            )
                        },
                        text = {
                            Text(
                                text = "Your account will be signed out and scheduled for permanent deletion.\n\nIf you do not log in again within 90 days, all your Firebase data (profile, tests, streaks, and progress) will be permanently deleted.\n\nLogging back in within 90 days will automatically cancel deletion and restore your account.",
                                fontSize = 13.5.sp,
                                color = Color(0xFF334155),
                                lineHeight = 19.sp
                            )
                        },
                        confirmButton = {
                            Button(
                                enabled = !isDeletingAccount,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                onClick = {
                                    isDeletingAccount = true
                                    com.example.util.AccountDeletionManager.requestAccountDeletion(
                                        context = context,
                                        repository = repository,
                                        onComplete = {
                                            isDeletingAccount = false
                                            showDeleteAccountDialog = false
                                            onAccountDeleted()
                                        },
                                        onError = { err ->
                                            isDeletingAccount = false
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            ) {
                                Text("Delete Account", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !isDeletingAccount,
                                onClick = { showDeleteAccountDialog = false }
                            ) {
                                Text("Cancel", color = Color(0xFF475569))
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Free Plan • Joined on $joinedDate",
                    fontSize = 12.sp,
                    fontFamily = MinecraftFontFamily,
                    color = Color(0xFF6B7280),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
}

@Composable
fun FullSettingsScreen(
    repository: AppRepository,
    onDismiss: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSelectGoal: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val userName by repository.userName.collectAsState()
    val userHandle by repository.userHandle.collectAsState()
    val userGoal by repository.userGoal.collectAsState()
    val studyMedium by repository.studyMedium.collectAsState()
    val reminderActive by repository.reminderActive.collectAsState()
    val reminderHour by repository.reminderHour.collectAsState()
    val reminderMinute by repository.reminderMinute.collectAsState()
    val joinedDate by repository.joinedDate.collectAsState()

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showNotificationsDialogInSettings by remember { mutableStateOf(false) }
    var showRemindersDialogInSettings by remember { mutableStateOf(false) }
    var showFeedbackDialogInSettings by remember { mutableStateOf(false) }
    var showRateDialogInSettings by remember { mutableStateOf(false) }
    var legalDialogTypeInSettings by remember { mutableStateOf<String?>(null) }

    // Sub-screens inside Settings (return to Settings on Back)
    var showQuickChipsSubScreen by remember { mutableStateOf(false) }
    var showBlockedAndDeletedSubScreen by remember { mutableStateOf(false) }

    val chatQuickChipsEnabled by repository.chatQuickChipsEnabled.collectAsState()
    val chatEnterToSend by repository.chatEnterToSend.collectAsState()
    val chatShowOnline by repository.chatShowOnlineStatus.collectAsState()
    val blockedUsers by repository.blockedUsersList.collectAsState()
    val deletedFriends by repository.deletedFriendsList.collectAsState()
    val customQuickChips by repository.chatCustomQuickChips.collectAsState()

    LaunchedEffect(Unit) {
        if (!com.example.data.LocalModeConfig.DISABLE_FIRESTORE_CATALOG_AND_AUTH_READS) {
            repository.startListeningToFirestoreUsers()
        }
    }

    Dialog(
        onDismissRequest = {
            when {
                showQuickChipsSubScreen -> showQuickChipsSubScreen = false
                showBlockedAndDeletedSubScreen -> showBlockedAndDeletedSubScreen = false
                else -> onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(enabled = showQuickChipsSubScreen || showBlockedAndDeletedSubScreen) {
            when {
                showQuickChipsSubScreen -> showQuickChipsSubScreen = false
                showBlockedAndDeletedSubScreen -> showBlockedAndDeletedSubScreen = false
            }
        }

        if (showQuickChipsSubScreen) {
            // ================= COMBINED QUICK SUGGESTION CHIPS SUB-SCREEN =================
            var newChipInput by remember { mutableStateOf("") }
            var editingChipIndex by remember { mutableStateOf<Int?>(null) }
            var editingChipText by remember { mutableStateOf("") }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFFF8FAFC)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Surface(
                        color = Color.White,
                        shadowElevation = 2.dp,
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                IconButton(onClick = { showQuickChipsSubScreen = false }) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBack,
                                        contentDescription = "Back to Settings",
                                        tint = Color(0xFF0F172A)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Quick Suggestion Chips",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1B3B36),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { repository.resetCustomQuickChips() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Reset Default",
                                    maxLines = 1,
                                    softWrap = false,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F4739),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Setting 1: Toggle Quick Suggestion Chips ON / OFF
                        SettingsSectionCard(title = "QUICK SUGGESTION BAR") {
                            SettingsToggleRow(
                                icon = Icons.Default.AutoAwesome,
                                title = "Quick Suggestion Chips",
                                subtitle = "Show quick study prompts above the message input bar in Chat",
                                checked = chatQuickChipsEnabled,
                                onCheckedChange = { repository.setChatQuickChipsEnabled(it) }
                            )
                        }

                        // Setting 2: Customize Quick Suggestion Chips
                        SettingsSectionCard(title = "CUSTOMIZE QUICK SUGGESTION CHIPS (${customQuickChips.size})") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Add, edit, or remove quick messages shown above the chat input box:",
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF64748B)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newChipInput,
                                        onValueChange = { newChipInput = it },
                                        placeholder = { Text("Add quick message...", fontSize = 13.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            if (newChipInput.isNotBlank()) {
                                                repository.addCustomQuickChip(newChipInput.trim())
                                                newChipInput = ""
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Add", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }

                                customQuickChips.forEachIndexed { idx, chipText ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (editingChipIndex == idx) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = editingChipText,
                                                    onValueChange = { editingChipText = it },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = {
                                                        if (editingChipText.isNotBlank()) {
                                                            repository.updateCustomQuickChip(idx, editingChipText.trim())
                                                        }
                                                        editingChipIndex = null
                                                    }
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = "Save", tint = Color(0xFF16A34A))
                                                }
                                                IconButton(onClick = { editingChipIndex = null }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color(0xFF64748B))
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = chipText,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF1E293B),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            editingChipIndex = idx
                                                            editingChipText = chipText
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Edit,
                                                            contentDescription = "Edit",
                                                            tint = Color(0xFF0F4739),
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { repository.removeCustomQuickChip(idx) },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.DeleteOutline,
                                                            contentDescription = "Delete",
                                                            tint = Color(0xFFDC2626),
                                                            modifier = Modifier.size(18.dp)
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
        } else if (showBlockedAndDeletedSubScreen) {
            // ================= BLOCKED STUDENTS & DELETED FRIENDS SUB-SCREEN (OPENS ON TAP) =================
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFFF8FAFC)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Surface(
                        color = Color.White,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showBlockedAndDeletedSubScreen = false }) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Back to Settings",
                                    tint = Color(0xFF0F172A)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Blocked & Deleted Friends",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1B3B36)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        // List 1: Blocked Students & Friends
                        SettingsSectionCard(title = "BLOCKED STUDENTS & FRIENDS (${blockedUsers.size})") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (blockedUsers.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No blocked students or friends.",
                                            fontSize = 13.sp,
                                            color = Color(0xFF64748B),
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                } else {
                                    blockedUsers.forEach { bUser ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFFFEF2F2),
                                            border = BorderStroke(1.dp, Color(0xFFFECACA)),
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
                                                    UserAvatarBox(
                                                        userCharId = bUser.userCharId,
                                                        userPoseIndex = bUser.userPoseIndex,
                                                        avatarBgColor = bUser.avatarBgColor,
                                                        photoUrl = bUser.photoUrl,
                                                        name = bUser.name,
                                                        bgThemeIndex = bUser.bgThemeIndex,
                                                        avatarCropMode = bUser.avatarCropMode,
                                                        modifier = Modifier.size(40.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = "${bUser.name} (${bUser.uidDisplay})",
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF0F172A),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${bUser.username} • ${bUser.targetExam}",
                                                            fontSize = 11.5.sp,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Button(
                                                    onClick = {
                                                        repository.unblockUser(bUser.id)
                                                        Toast.makeText(context, "${bUser.name} unblocked", Toast.LENGTH_SHORT).show()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Unblock", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // List 2: Deleted Friends
                        SettingsSectionCard(title = "DELETED FRIENDS (${deletedFriends.size})") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (deletedFriends.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No deleted friends.",
                                            fontSize = 13.sp,
                                            color = Color(0xFF64748B),
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                } else {
                                    deletedFriends.forEach { dUser ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFFF0FDF4),
                                            border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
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
                                                    UserAvatarBox(
                                                        userCharId = dUser.userCharId,
                                                        userPoseIndex = dUser.userPoseIndex,
                                                        avatarBgColor = dUser.avatarBgColor,
                                                        photoUrl = dUser.photoUrl,
                                                        name = dUser.name,
                                                        bgThemeIndex = dUser.bgThemeIndex,
                                                        avatarCropMode = dUser.avatarCropMode,
                                                        modifier = Modifier.size(40.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = "${dUser.name} (${dUser.uidDisplay})",
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF0F172A),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${dUser.username} • ${dUser.targetExam}",
                                                            fontSize = 11.5.sp,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Button(
                                                    onClick = {
                                                        repository.restoreDeletedFriend(dUser.id)
                                                        Toast.makeText(context, "${dUser.name} restored to Friends!", Toast.LENGTH_SHORT).show()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
        } else {
            // ================= MAIN SETTINGS SCREEN =================
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFFF8FAFC)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Top Bar with Back Button
                    Surface(
                        color = Color.White,
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color(0xFF0F172A)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Settings",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1B3B36)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Section 1: Account & Profile
                        com.example.ui.components.AceSettingsSectionCard(title = "ACCOUNT & PROFILE") {
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.Person,
                                iconBgTint = Color(0xFFDCFCE7),
                                iconTint = Color(0xFF15803D),
                                title = "Edit Profile",
                                subtitle = "$userName ($userHandle)",
                                onClick = onOpenEditProfile
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.AccountCircle,
                                iconBgTint = Color(0xFFE0F2FE),
                                iconTint = Color(0xFF0369A1),
                                title = "Public Profile",
                                subtitle = "Preview your student card",
                                onClick = { onNavigate("view_profile") }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_courses,
                                title = "Target Exam",
                                subtitle = userGoal,
                                onClick = onOpenSelectGoal
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.Translate,
                                iconBgTint = Color(0xFFFEF3C7),
                                iconTint = Color(0xFFB45309),
                                title = "Study Medium",
                                subtitle = studyMedium,
                                onClick = { showLanguageDialog = true }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.Refresh,
                                iconBgTint = Color(0xFFF3E8FF),
                                iconTint = Color(0xFF7E22CE),
                                title = "Restore Purchases",
                                subtitle = "Sync past passes & packs",
                                onClick = {
                                    Toast.makeText(context, "Checking Google Play purchases...", Toast.LENGTH_SHORT).show()
                                    PlayBillingManager.restorePurchases { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }

                        // Section 2: Study & Notifications
                        com.example.ui.components.AceSettingsSectionCard(title = "STUDY & NOTIFICATIONS") {
                            val timeFormatted = remember(reminderHour, reminderMinute) {
                                val amPm = if (reminderHour >= 12) "PM" else "AM"
                                val hr12 = when {
                                    reminderHour == 0 -> 12
                                    reminderHour > 12 -> reminderHour - 12
                                    else -> reminderHour
                                }
                                String.format("%02d:%02d %s", hr12, reminderMinute, amPm)
                            }
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_reminder_bell,
                                title = "Study Reminders",
                                subtitle = if (reminderActive) "On • $timeFormatted" else "Off",
                                onClick = { showRemindersDialogInSettings = true }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_notification,
                                title = "Notifications",
                                subtitle = "Alerts, sound & streaks",
                                onClick = { showNotificationsDialogInSettings = true }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_widget,
                                title = "Homescreen Widgets",
                                subtitle = "Streak & goal widgets",
                                onClick = { onNavigate("widgets") }
                            )
                        }

                        // Section 3: Chat Settings
                        com.example.ui.components.AceSettingsSectionCard(title = "CHAT SETTINGS") {
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.AutoAwesome,
                                iconBgTint = Color(0xFFFEF3C7),
                                iconTint = Color(0xFFD97706),
                                title = "Quick Suggestion Chips",
                                subtitle = if (chatQuickChipsEnabled) "On • ${customQuickChips.size} prompts" else "Off",
                                onClick = { showQuickChipsSubScreen = true }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsToggleRow(
                                fallbackIcon = Icons.Default.Send,
                                iconBgTint = Color(0xFFDCFCE7),
                                iconTint = Color(0xFF15803D),
                                title = "Enter Sends Message",
                                subtitle = "Send on keyboard Enter",
                                checked = chatEnterToSend,
                                onCheckedChange = { repository.setChatEnterToSend(it) }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsToggleRow(
                                fallbackIcon = Icons.Default.Visibility,
                                iconBgTint = Color(0xFFE0F2FE),
                                iconTint = Color(0xFF0284C7),
                                title = "Online Status",
                                subtitle = "Show active status in chat",
                                checked = chatShowOnline,
                                onCheckedChange = { repository.setChatShowOnlineStatus(it) }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.Block,
                                iconBgTint = Color(0xFFFEE2E2),
                                iconTint = Color(0xFFDC2626),
                                title = "Blocked & Deleted",
                                subtitle = "${blockedUsers.size} Blocked • ${deletedFriends.size} Removed",
                                onClick = { showBlockedAndDeletedSubScreen = true }
                            )
                        }

                        // Section 4: Help & Support
                        com.example.ui.components.AceSettingsSectionCard(title = "HELP & SUPPORT") {
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_faq,
                                title = "FAQs",
                                subtitle = "Common questions",
                                onClick = { onNavigate("faqs") }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_help,
                                title = "Help Center",
                                subtitle = "Support & issue reporting",
                                onClick = { onNavigate("support") }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_feedback,
                                title = "Share Feedback",
                                subtitle = "Suggest improvements",
                                onClick = { showFeedbackDialogInSettings = true }
                            )
                        }

                        // Section 5: Community & Legal
                        com.example.ui.components.AceSettingsSectionCard(title = "COMMUNITY & ABOUT") {
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_social,
                                title = "Social Media",
                                subtitle = "Telegram, YouTube & Instagram",
                                onClick = { onNavigate("follow_us") }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_rate,
                                title = "Rate AceYourExam",
                                subtitle = "Rate us on Play Store",
                                onClick = { showRateDialogInSettings = true }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                iconRes = R.drawable.ic_drawer_share,
                                title = "Share App",
                                subtitle = "Invite friends",
                                onClick = { onNavigate("share") }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.Description,
                                iconBgTint = Color(0xFFF1F5F9),
                                iconTint = Color(0xFF334155),
                                title = "Terms of Use",
                                subtitle = "Terms & conditions",
                                onClick = { legalDialogTypeInSettings = "terms" }
                            )
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            com.example.ui.components.AceSettingsActionRow(
                                fallbackIcon = Icons.Default.PrivacyTip,
                                iconBgTint = Color(0xFFF1F5F9),
                                iconTint = Color(0xFF334155),
                                title = "Privacy Policy",
                                subtitle = "Data safety & privacy",
                                onClick = { legalDialogTypeInSettings = "privacy" }
                            )
                        }

                        // Log Out Button
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFEE2E2),
                            border = BorderStroke(1.dp, Color(0xFFFECACA)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    com.example.util.GoogleAuthHelper.signOut(context, repository) {
                                        Toast.makeText(context, "Logged out successfully", Toast.LENGTH_SHORT).show()
                                        onNavigate("login")
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Logout,
                                    contentDescription = "Log Out",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Log Out",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }

                        Text(
                            text = "AceYourExam v${com.example.BuildConfig.VERSION_NAME} • Joined $joinedDate",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    if (showNotificationsDialogInSettings) {
        NotificationSettingsDialog(
            repository = repository,
            onDismiss = { showNotificationsDialogInSettings = false }
        )
    }

    if (showRemindersDialogInSettings) {
        LessonReminderDialog(
            repository = repository,
            onDismiss = { showRemindersDialogInSettings = false }
        )
    }

    if (showFeedbackDialogInSettings) {
        ShareFeedbackDialog(
            repository = repository,
            onDismiss = { showFeedbackDialogInSettings = false }
        )
    }

    if (showRateDialogInSettings) {
        RateAppDialog(
            onDismiss = { showRateDialogInSettings = false }
        )
    }

    if (legalDialogTypeInSettings != null) {
        LegalDocumentDialog(
            isPrivacyPolicy = legalDialogTypeInSettings == "privacy",
            onDismiss = { legalDialogTypeInSettings = null }
        )
    }

    if (showLanguageDialog) {
        val languages = listOf("English", "Hindi", "Punjabi", "Bilingual (Eng + Hin)", "Bilingual (Eng + Pun)")
        Dialog(onDismissRequest = { showLanguageDialog = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Select Study Medium",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1B3B36)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    languages.forEach { lang ->
                        val isSelected = studyMedium.equals(lang, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    repository.setStudyMedium(lang)
                                    showLanguageDialog = false
                                }
                        ) {
                            Text(
                                text = lang,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color(0xFF10B981) else Color(0xFF334155),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) = com.example.ui.components.AceSettingsSectionCard(title = title, content = content)

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) = com.example.ui.components.AceSettingsActionRow(
    title = title,
    subtitle = subtitle,
    fallbackIcon = icon,
    onClick = onClick
)

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) = com.example.ui.components.AceSettingsToggleRow(
    title = title,
    subtitle = subtitle,
    checked = checked,
    onCheckedChange = onCheckedChange,
    fallbackIcon = icon
)
