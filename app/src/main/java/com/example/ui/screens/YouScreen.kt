package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppRepository
import com.example.ui.theme.*

data class DinoCharacterInfo(
    val id: Int,
    val name: String,
    val mainResId: Int,
    val poses: List<Int>
)

val dinoCharactersList = listOf(
    DinoCharacterInfo(
        id = 1,
        name = "Dino Explorer",
        mainResId = R.drawable.dino_char1_main,
        poses = listOf(
            R.drawable.dino_char1_pose1,
            R.drawable.dino_char1_pose2,
            R.drawable.dino_char1_pose3,
            R.drawable.dino_char1_pose4
        )
    ),
    DinoCharacterInfo(
        id = 2,
        name = "Dino Scholar",
        mainResId = R.drawable.dino_char2_main,
        poses = listOf(
            R.drawable.dino_char2_pose1,
            R.drawable.dino_char2_pose2,
            R.drawable.dino_char2_pose3,
            R.drawable.dino_char2_pose4
        )
    ),
    DinoCharacterInfo(
        id = 3,
        name = "Dino Hero",
        mainResId = R.drawable.dino_char3_main,
        poses = listOf(
            R.drawable.dino_char3_pose1,
            R.drawable.dino_char3_pose2,
            R.drawable.dino_char3_pose3,
            R.drawable.dino_char3_pose4
        )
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
        )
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
    onOpenTest: (String) -> Unit = {}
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

    // Dialog & Full Screen States
    var showFullEditProfile by remember { mutableStateOf(false) }
    var showFullSettingsScreen by remember { mutableStateOf(false) }
    var showCharacterPickerDialog by remember { mutableStateOf(false) }
    var showPosePickerDialog by remember { mutableStateOf(false) }
    var showBackgroundPickerDialog by remember { mutableStateOf(false) }
    var showEditHandleDialog by remember { mutableStateOf(false) }
    var showSelectExamDialog by remember { mutableStateOf(false) }

    val activeChar = dinoCharactersList.firstOrNull { it.id == userCharId } ?: dinoCharactersList[0]
    val activePoseRes = if (userPoseIndex == 0) activeChar.mainResId else activeChar.poses.getOrElse(userPoseIndex - 1) { activeChar.mainResId }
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
        // ================= 1. TOP HEADER: Username, Share Icon & Gear Settings Icon =================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (userHandle.isBlank()) "Username" else if (userHandle.startsWith("@")) userHandle.removePrefix("@") else userHandle,
                fontFamily = MinecraftFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B3B36)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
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

            if (userCharId == 0) {
                Image(
                    painter = painterResource(id = R.drawable.dino_bush_top_asset),
                    contentDescription = "Dino Bush Placeholder",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            } else {
                Image(
                    painter = painterResource(id = activePoseRes),
                    contentDescription = "Selected Character Pose",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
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

                    val activeCharRes = if (userCharId > 0) activePoseRes else R.drawable.dino_char1_main
                    when (userAvatarCropMode.lowercase()) {
                        "half" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Image(
                                    painter = painterResource(id = activeCharRes),
                                    contentDescription = "Character Avatar",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth(1.35f)
                                        .fillMaxHeight(1.35f)
                                        .offset(y = (-2).dp)
                                )
                            }
                        }
                        "face" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Image(
                                    painter = painterResource(id = activeCharRes),
                                    contentDescription = "Character Avatar",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth(1.9f)
                                        .fillMaxHeight(1.9f)
                                        .offset(y = (-4).dp)
                                )
                            }
                        }
                        else -> { // "full"
                            Image(
                                painter = painterResource(id = activeCharRes),
                                contentDescription = "Character Avatar",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .fillMaxSize()
                            )
                        }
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
                            if (userCharId == 0) {
                                repository.setDinoCharacterAndPose(1, 1)
                            }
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
                    text = "Free plan • Joined on $joinedDate",
                    fontSize = 12.sp,
                    fontFamily = MinecraftFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6B7280)
                )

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
                if (userCharId == 0) repository.setDinoCharacterAndPose(1, 1)
                showPosePickerDialog = true
            },
            onOpenBackgroundPicker = { showBackgroundPickerDialog = true }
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
                        Text(
                            text = "Choose Main Character",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color(0xFF1B3B36)
                        )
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
                        items(dinoCharactersList) { choice ->
                            val isSelected = choice.id == userCharId
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color(0xFF10B981) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // DIRECT MAIN CHARACTER DP SET
                                        repository.setDinoCharacterAndPose(choice.id, 0)
                                        showCharacterPickerDialog = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        painter = painterResource(id = choice.mainResId),
                                        contentDescription = choice.name,
                                        modifier = Modifier.size(80.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = choice.name,
                                        fontSize = 12.sp,
                                        fontFamily = MinecraftFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B3B36),
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Set as Main DP",
                                        fontSize = 10.sp,
                                        color = Color(0xFF10B981),
                                        textAlign = TextAlign.Center
                                    )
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

    // ================= POSE PICKER DIALOG (4 POSES FOR ACTIVE CHARACTER) =================
    if (showPosePickerDialog) {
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
                        Text(
                            text = "Select Pose for ${activeChar.name}",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF1B3B36)
                        )
                        IconButton(onClick = { showPosePickerDialog = false }) {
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
                        itemsIndexed(activeChar.poses) { index, poseResId ->
                            val poseNum = index + 1
                            val isSelected = poseNum == userPoseIndex
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color(0xFF10B981) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        repository.setDinoPoseIndex(poseNum)
                                        showPosePickerDialog = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        painter = painterResource(id = poseResId),
                                        contentDescription = "Pose $poseNum",
                                        modifier = Modifier.size(80.dp)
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
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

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
                        items(profileBgOptions) { bgOpt ->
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
                                        showBackgroundPickerDialog = false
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
                            Text(
                                text = "⚠️ ${errorMsg!!}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFDC2626)
                            )
                        }
                        isTakenLocal -> {
                            Text(
                                text = "⚠️ This username is already taken by another student. Please choose a different username.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFDC2626)
                            )
                        }
                        tempHandle.trim().length >= 3 -> {
                            Text(
                                text = "✅ @${tempHandle.trim()} is available",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF16A34A)
                            )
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
    if (showFullSettingsScreen) {
        FullSettingsScreen(
            repository = repository,
            onDismiss = { showFullSettingsScreen = false },
            onOpenEditProfile = {
                showFullSettingsScreen = false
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
        val exams = listOf("UPSC", "SSC CGL", "Banking", "Railway RRB", "Defence", "State PCS", "NEET / JEE")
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
    onOpenBackgroundPicker: () -> Unit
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

    var tempName by remember { mutableStateOf(userName) }
    var tempHandle by remember { mutableStateOf(userHandle.removePrefix("@")) }
    var tempGoal by remember { mutableStateOf(userGoal) }
    var tempBio by remember { mutableStateOf(userBio) }

    val activeChar = dinoCharactersList.firstOrNull { it.id == userCharId } ?: dinoCharactersList[0]
    val activePoseRes = if (userPoseIndex == 0) activeChar.mainResId else activeChar.poses.getOrElse(userPoseIndex - 1) { activeChar.mainResId }
    val activeBgColor = Color(userProfileBgColor)
    val activeBgTheme = profileBgOptions.firstOrNull { it.id == userBgThemeIndex } ?: profileBgOptions[0]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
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

                    val isGoalOverLimit = tempGoal.length > 15

                    Button(
                        onClick = {
                            if (tempName.trim().length < 2) {
                                Toast.makeText(context, "Please enter a valid Full Name!", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (isGoalOverLimit || tempGoal.isBlank()) {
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
                                    Toast.makeText(context, "Profile & Bio updated successfully!", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, err ?: "Username already taken!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSavingProfile && !isHandleTaken && !isGoalOverLimit && tempGoal.isNotBlank(),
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
                        .height(180.dp)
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

                    if (userCharId == 0) {
                        Image(
                            painter = painterResource(id = R.drawable.dino_bush_top_asset),
                            contentDescription = "Bush Placeholder",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    } else {
                        Image(
                            painter = painterResource(id = activePoseRes),
                            contentDescription = "Selected DP",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Action Pills to Change Picture/Pose/Background
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.clickable { onOpenCharacterPicker() }
                    ) {
                        Text("Character DP 🎨", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.clickable { onOpenPosePicker() }
                    ) {
                        Text("Pose 🦖", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A), modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.clickable { onOpenBackgroundPicker() }
                    ) {
                        Text("Background 🎨", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }

                // Character Crop / Framing Selection (Full, Half, Face)
                Spacer(modifier = Modifier.height(20.dp))
                Text("Character View Style (Profile Framing)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(8.dp))
                val cropOptions = listOf(
                    Triple("full", "Full Body 🧍", "Full character"),
                    Triple("half", "Half Body 🏃", "Waist up"),
                    Triple("face", "Face Zoom 👤", "Face close-up")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cropOptions.forEach { (modeKey, modeLabel, modeDesc) ->
                        val isSelected = userAvatarCropMode.equals(modeKey, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, if (isSelected) Color(0xFF10B981) else Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { repository.setUserAvatarCropMode(modeKey) }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = modeLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF166534) else Color(0xFF334155)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = modeDesc,
                                    fontSize = 9.5.sp,
                                    color = if (isSelected) Color(0xFF15803D) else Color(0xFF64748B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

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

                Spacer(modifier = Modifier.height(16.dp))

                val isUsernameTakenInForm = remember(tempHandle) {
                    tempHandle.trim().length >= 2 && repository.isUsernameTakenByAnotherUser(tempHandle)
                }

                Text("Username (Unique Handle)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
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
                    Text(
                        text = "⚠️ This username is already taken by another student. Please enter a different username.",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFDC2626)
                    )
                } else if (tempHandle.trim().length >= 3) {
                    Text(
                        text = "✅ @${tempHandle.trim()} is available",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF16A34A)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Target Goal / Exam", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
                Spacer(modifier = Modifier.height(8.dp))
                val exams = listOf("UPSC", "SSC CGL", "Banking", "Railway RRB", "Defence", "State PCS", "NEET / JEE")
                val isTempGoalOverLimit = tempGoal.length > 15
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
                                    color = if (tempGoal == exam) Color(0xFF10B981) else Color.Black,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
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
                                    color = if (tempGoal == exam) Color(0xFF10B981) else Color.Black,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Bio (Visible on your profile like Instagram)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1B3B36))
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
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
                    SettingsSectionCard(title = "ACCOUNT & PROFILE") {
                        SettingsActionRow(
                            icon = Icons.Default.Person,
                            title = "Edit Profile",
                            subtitle = "$userName ($userHandle)",
                            onClick = onOpenEditProfile
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.AccountCircle,
                            title = "View Public Profile",
                            subtitle = "See how other students view your profile",
                            onClick = { onNavigate("view_profile") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.EmojiEvents,
                            title = "Target Exam / Goal",
                            subtitle = userGoal,
                            onClick = onOpenSelectGoal
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Translate,
                            title = "Study Medium",
                            subtitle = studyMedium,
                            onClick = { showLanguageDialog = true }
                        )
                    }

                    // Section 2: Study & Notifications (Strictly 3 items)
                    SettingsSectionCard(title = "STUDY & NOTIFICATIONS") {
                        val timeFormatted = remember(reminderHour, reminderMinute) {
                            val amPm = if (reminderHour >= 12) "PM" else "AM"
                            val hr12 = when {
                                reminderHour == 0 -> 12
                                reminderHour > 12 -> reminderHour - 12
                                else -> reminderHour
                            }
                            String.format("%02d:%02d %s", hr12, reminderMinute, amPm)
                        }
                        SettingsActionRow(
                            icon = Icons.Default.Alarm,
                            title = "Daily Study Reminders",
                            subtitle = if (reminderActive) "Active • $timeFormatted" else "Off",
                            onClick = { onNavigate("reminders") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Notifications,
                            title = "Notification Preferences",
                            subtitle = "Manage exam alerts, test updates & friend requests",
                            onClick = { onNavigate("notifications") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Widgets,
                            title = "Homescreen Widgets",
                            subtitle = "Add streak & countdown widgets",
                            onClick = { onNavigate("widgets") }
                        )
                    }

                    // Section 3: Chat Settings
                    val chatNotifsEnabled by repository.chatNotificationsEnabled.collectAsState()
                    val chatSoundEnabled by repository.chatSoundVibrationEnabled.collectAsState()
                    val chatQuickChipsEnabled by repository.chatQuickChipsEnabled.collectAsState()
                    val chatEnterToSend by repository.chatEnterToSend.collectAsState()
                    val chatShowOnline by repository.chatShowOnlineStatus.collectAsState()

                    SettingsSectionCard(title = "CHAT SETTINGS") {
                        SettingsToggleRow(
                            icon = Icons.Default.NotificationsActive,
                            title = "Chat Message Alerts",
                            subtitle = "Receive notifications for new friend messages & requests",
                            checked = chatNotifsEnabled,
                            onCheckedChange = { repository.setChatNotificationsEnabled(it) }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsToggleRow(
                            icon = Icons.Default.VolumeUp,
                            title = "Chat Sound & Vibration",
                            subtitle = "Play alert sound and vibrate on incoming messages",
                            checked = chatSoundEnabled,
                            onCheckedChange = { repository.setChatSoundVibrationEnabled(it) }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsToggleRow(
                            icon = Icons.Default.AutoAwesome,
                            title = "Quick Suggestion Chips",
                            subtitle = "Show quick study prompts above the message input bar",
                            checked = chatQuickChipsEnabled,
                            onCheckedChange = { repository.setChatQuickChipsEnabled(it) }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsToggleRow(
                            icon = Icons.Default.Send,
                            title = "Enter Key Sends Message",
                            subtitle = "Press Enter on the keyboard to send message immediately",
                            checked = chatEnterToSend,
                            onCheckedChange = { repository.setChatEnterToSend(it) }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsToggleRow(
                            icon = Icons.Default.Visibility,
                            title = "Show Active Online Status",
                            subtitle = "Allow connected friends to see when you are online",
                            checked = chatShowOnline,
                            onCheckedChange = { repository.setChatShowOnlineStatus(it) }
                        )
                    }

                    // Section 3: Help & Support
                    SettingsSectionCard(title = "HELP & SUPPORT") {
                        SettingsActionRow(
                            icon = Icons.Default.HelpOutline,
                            title = "FAQs",
                            subtitle = "Frequently asked questions",
                            onClick = { onNavigate("faqs") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.SupportAgent,
                            title = "Help & Support Center",
                            subtitle = "Contact support or report an issue",
                            onClick = { onNavigate("support") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Feedback,
                            title = "Share Feedback",
                            subtitle = "Tell us how we can improve AceYourExam",
                            onClick = { onNavigate("feedback") }
                        )
                    }

                    // Section 4: Community & Legal
                    SettingsSectionCard(title = "COMMUNITY & ABOUT") {
                        SettingsActionRow(
                            icon = Icons.Default.Public,
                            title = "Follow Us on Social Media",
                            subtitle = "Join our Telegram, YouTube & Instagram channels",
                            onClick = { onNavigate("follow_us") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.StarRate,
                            title = "Rate AceYourExam",
                            subtitle = "Enjoying the app? Leave us a 5-star rating",
                            onClick = { onNavigate("rate") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Share,
                            title = "Share App with Friends",
                            subtitle = "Invite friends to prepare together",
                            onClick = { onNavigate("share") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.Description,
                            title = "Terms of Use",
                            subtitle = "Read our terms and conditions",
                            onClick = { onNavigate("terms") }
                        )
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        SettingsActionRow(
                            icon = Icons.Default.PrivacyTip,
                            title = "Privacy Policy",
                            subtitle = "How we protect your data",
                            onClick = { onNavigate("privacy") }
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
                        text = "AceYourExam v2.4.0 • Joined on $joinedDate",
                        fontSize = 12.sp,
                        fontFamily = MinecraftFontFamily,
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

    if (showLanguageDialog) {
        val languages = listOf("English", "Hindi", "Bilingual (Eng + Hin)", "Marathi", "Tamil", "Telugu", "Bengali")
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
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF0F4739),
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF0FDF4),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color(0xFF0F4739),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF0FDF4),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color(0xFF0F4739),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF10B981)
            )
        )
    }
}


