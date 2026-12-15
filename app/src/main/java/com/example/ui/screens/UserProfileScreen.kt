package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppRepository
import com.example.data.ChatRequestStatus
import com.example.data.DirectChatUser
import com.example.ui.components.CyanDiamondIcon
import com.example.ui.components.FlameCanvas
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    userId: String,
    repository: AppRepository,
    onBack: () -> Unit,
    onStartChat: (String) -> Unit = { onBack() }
) {
    androidx.activity.compose.BackHandler { onBack() }

    val allUsers by repository.directChatUsers.collectAsState()
    val leaderboardUsers by repository.leaderboardUsers.collectAsState()
    val userStreak by repository.userStreak.collectAsState()
    val currentUserName by repository.userName.collectAsState()
    val currentUserHandle by repository.userHandle.collectAsState()
    val currentTargetExam by repository.userGoal.collectAsState()
    val currentUserAvatarUrl by repository.userAvatarUrl.collectAsState()
    val subjectSecondsMap by repository.subjectSecondsMap.collectAsState()

    val streakProtectorCount by repository.streakProtectorCount.collectAsState()
    val userDiamonds by repository.userDiamonds.collectAsState()
    val userCharId by repository.userCharId.collectAsState()
    val userPoseIndex by repository.userPoseIndex.collectAsState()
    val userProfileBgColor by repository.userProfileBgColor.collectAsState()

    val userBgThemeIndex by repository.userBgThemeIndex.collectAsState()
    val userBio by repository.userBio.collectAsState()
    val joinedDate by repository.joinedDate.collectAsState()

    val effectiveUid = remember(repository) { repository.getEffectiveUserId() }
    val matchedLeaderboardUser = remember(userId, leaderboardUsers, currentUserName, effectiveUid) {
        leaderboardUsers.find {
            it.uid == userId ||
                "leaderboard_${it.rank}" == userId ||
                it.name.equals(userId, ignoreCase = true) ||
                ((userId.isBlank() || userId == effectiveUid || userId.equals(currentUserName, ignoreCase = true)) && it.isUser)
        }
    }

    val isOwnProfile = remember(userId, effectiveUid, currentUserName, currentUserHandle, matchedLeaderboardUser) {
        userId.isBlank() ||
            userId == effectiveUid ||
            userId.equals(currentUserName, ignoreCase = true) ||
            userId.equals(currentUserHandle, ignoreCase = true) ||
            (matchedLeaderboardUser?.isUser == true)
    }

    val user = remember(userId, allUsers, matchedLeaderboardUser, currentUserName, currentUserHandle, currentTargetExam, currentUserAvatarUrl, isOwnProfile, userCharId, userPoseIndex, userProfileBgColor, userBgThemeIndex, userBio, joinedDate) {
        allUsers.find { it.id == userId || it.name.equals(userId, ignoreCase = true) || it.username.equals(userId, ignoreCase = true) }
            ?.let { matched ->
                if (isOwnProfile && matched.photoUrl.isBlank() && !currentUserAvatarUrl.isNullOrBlank()) {
                    matched.copy(photoUrl = currentUserAvatarUrl.orEmpty())
                } else matched
            }
            ?: matchedLeaderboardUser?.let { lb ->
                DirectChatUser(
                    id = lb.uid.ifBlank { "leaderboard_${lb.rank}" },
                    name = lb.name,
                    username = lb.username.ifBlank { "@${lb.name.replace(" ", "").uppercase()}330654" },
                    targetExam = lb.targetExam.ifBlank { "UPSC" },
                    bio = "Rank #${lb.rank} • Accuracy ${lb.accuracy}%",
                    lastMessage = "Tap to start chatting",
                    lastMessageTime = lb.studyTime.ifBlank { "0m" },
                    requestStatus = ChatRequestStatus.ACCEPTED,
                    joinYear = lb.joinedDate.takeLast(4).ifBlank { "2023" },
                    streak = lb.streakDays,
                    coins = lb.points.toInt(),
                    userCharId = lb.userCharId,
                    userPoseIndex = lb.userPoseIndex,
                    avatarBgColor = lb.avatarBgColor,
                    photoUrl = lb.photoUrl.ifBlank { if (isOwnProfile) currentUserAvatarUrl.orEmpty() else "" },
                    bgThemeIndex = lb.bgThemeIndex,
                    avatarCropMode = lb.avatarCropMode
                )
            }
            ?: DirectChatUser(
                id = userId.ifBlank { effectiveUid.ifBlank { currentUserName } },
                name = if (isOwnProfile) currentUserName else userId,
                username = if (isOwnProfile) currentUserHandle.ifBlank { "@ASPIRANT" } else "@${userId.replace(" ", "").uppercase()}",
                targetExam = currentTargetExam.ifBlank { "UPSC" },
                bio = if (isOwnProfile) userBio else "",
                lastMessage = "",
                lastMessageTime = "0m",
                requestStatus = ChatRequestStatus.ACCEPTED,
                joinYear = joinedDate.takeLast(4).ifBlank { "2023" },
                streak = userStreak,
                coins = userDiamonds,
                userCharId = userCharId,
                userPoseIndex = userPoseIndex,
                avatarBgColor = userProfileBgColor,
                photoUrl = if (isOwnProfile) currentUserAvatarUrl.orEmpty() else "",
                bgThemeIndex = userBgThemeIndex
            )
    }

    val targetBgTheme = profileBgOptions.firstOrNull { it.id == user.bgThemeIndex } ?: profileBgOptions[0]

    val context = LocalContext.current
    var isFollowing by remember(user.id, user.requestStatus) {
        mutableStateOf(user.requestStatus == ChatRequestStatus.ACCEPTED || user.requestStatus == ChatRequestStatus.PENDING_OUTGOING)
    }

    var selectedChatColor by remember(user.id) { mutableStateOf(Color(user.chatColor ?: 0xFFFF0000)) }
    var selectedWallpaper by remember(user.id) { mutableStateOf(user.chatWallpaper ?: "Classic Doodle") }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }

    // Reaction states for Today's Activity
    var likedActivity by remember { mutableStateOf(false) }
    var starredActivity by remember { mutableStateOf(false) }
    var lovedActivity by remember { mutableStateOf(false) }

    val cleanHandle = user.username.removePrefix("@").ifBlank {
        "${user.name.replace(" ", "").uppercase()}330654"
    }.uppercase()
    val firstName = user.name.split(" ").firstOrNull()?.lowercase() ?: "aman"
    val joinYearDisplay = user.joinYear.ifBlank { "2023" }
    val goalShort = user.targetExam.split(" ").firstOrNull()?.uppercase() ?: "UPSC"

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedWallpaper = uri.toString()
            showWallpaperPicker = false
            Toast.makeText(context, "Custom gallery wallpaper applied.", Toast.LENGTH_SHORT).show()
        }
    }

    if (showWallpaperPicker) {
        AlertDialog(
            onDismissRequest = { showWallpaperPicker = false },
            containerColor = Color.White,
            title = { Text("Choose Profile Background", fontWeight = FontWeight.Bold, color = AceTextDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select a background theme or pick an image:", fontSize = 13.sp, color = Color(0xFF64748B))
                    Spacer(modifier = Modifier.height(4.dp))

                    // Gallery Option
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AceGreen.copy(alpha = 0.1f),
                        border = BorderStroke(1.5.dp, AceGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, tint = AceGreen)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Select from Device Gallery", fontWeight = FontWeight.Bold, color = Color(0xFF0F4739))
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    profileBgOptions.forEach { bgOpt ->
                        val isSelected = bgOpt.id == userBgThemeIndex
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.5.dp, if (isSelected) bgOpt.accentColor else Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedWallpaper = bgOpt.name
                                    repository.setUserBgThemeIndex(bgOpt.id)
                                    showWallpaperPicker = false
                                    Toast.makeText(context, "Background set to ${bgOpt.name}", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.size(width = 54.dp, height = 36.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = bgOpt.cardResId),
                                        contentDescription = bgOpt.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = bgOpt.name,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = bgOpt.accentColor, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWallpaperPicker = false }) {
                    Text("CLOSE", fontWeight = FontWeight.Bold, color = AceGreen)
                }
            }
        )
    }

    if (showColorPicker) {
        val colors = listOf(
            Color(0xFFFF0000) to "Red",
            Color(0xFF2563EB) to "Blue",
            Color(0xFF16A34A) to "Green",
            Color(0xFFEA580C) to "Orange",
            Color(0xFF9333EA) to "Purple",
            Color(0xFFDB2777) to "Pink"
        )
        AlertDialog(
            onDismissRequest = { showColorPicker = false },
            title = { Text("Chat colour", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Pick the colour of your name in this chat:", fontSize = 13.sp, color = Color(0xFF64748B))
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        colors.forEach { (colorObj, label) ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colorObj)
                                    .border(
                                        width = if (selectedChatColor == colorObj) 3.dp else 1.5.dp,
                                        color = if (selectedChatColor == colorObj) Color.Black else Color(0xFFCBD5E1),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        selectedChatColor = colorObj
                                        showColorPicker = false
                                        Toast.makeText(context, "Chat colour updated to $label", Toast.LENGTH_SHORT).show()
                                    }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showColorPicker = false }) {
                    Text("CLOSE", fontWeight = FontWeight.Bold, color = AceGreen)
                }
            }
        )
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            Surface(
                color = Color.White,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-2).dp)
                        .padding(start = 10.dp, end = 14.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back Navigation",
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(style = SpanStyle(color = Color.Black, fontWeight = FontWeight.ExtraBold)) {
                                    append("Ace")
                                }
                                withStyle(style = SpanStyle(color = Color.Black, fontWeight = FontWeight.Normal)) {
                                    append("Your")
                                }
                                withStyle(style = SpanStyle(color = Color(0xFF2E9B4E), fontWeight = FontWeight.ExtraBold)) {
                                    append("Exam")
                                }
                            },
                            fontFamily = MinecraftFontFamily,
                            fontSize = 23.sp,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
        ) {
            item(key = "user_profile_hero_${user.id}") {
                com.example.ui.components.ScreenEnterMotion(
                    style = com.example.ui.components.EntranceStyle.ZOOM_POP,
                    triggerKey = user.id
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))

                        // ================= 1. PROFILE HEADER ROW (Avatar Left + Handle & Stats Right) =================
                        Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val targetCharId = user.userCharId
                    val targetPoseIdx = user.userPoseIndex
                    val targetChar = dinoCharactersList.firstOrNull { it.id == targetCharId } ?: dinoCharactersList[0]
                    val targetPoseRes = if (targetCharId == 0) R.drawable.avatar_dino_profile else if (targetPoseIdx == 0) targetChar.mainResId else targetChar.poses.getOrElse(targetPoseIdx - 1) { targetChar.mainResId }
                    val targetBgColor = Color(user.avatarBgColor)
                    val targetBgTheme = profileBgOptions.firstOrNull { it.id == user.bgThemeIndex } ?: profileBgOptions[0]

                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(targetBgColor)
                            .border(2.dp, Color(0xFFCBD5E1), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        // Profile background theme image overlay (PROFILE BACKGROUND 1..6)
                        Image(
                            painter = painterResource(id = targetBgTheme.profileResId),
                            contentDescription = targetBgTheme.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        val activePoseRes = if (user.userCharId > 0) targetPoseRes else R.drawable.dino_bush_top_asset
                        if (user.userCharId <= 0) {
                            Image(
                                painter = painterResource(id = activePoseRes),
                                contentDescription = "Profile Avatar",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .fillMaxSize()
                            )
                        } else {
                            com.example.ui.components.MascotAvatarImage(
                                resId = activePoseRes,
                                cropMode = user.avatarCropMode,
                                contentDescription = "Profile Avatar",
                                isCircleAvatar = true,
                                fullPadding = 4.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }

                        val cleanProfilePhoto = user.photoUrl.trim()
                        val hasRealProfilePhoto = cleanProfilePhoto.startsWith("http://", ignoreCase = true) ||
                            cleanProfilePhoto.startsWith("https://", ignoreCase = true) ||
                            cleanProfilePhoto.startsWith("content://", ignoreCase = true) ||
                            cleanProfilePhoto.startsWith("file://", ignoreCase = true)
                        if (hasRealProfilePhoto) {
                            AsyncImage(
                                model = cleanProfilePhoto,
                                contentDescription = user.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(18.dp))

                    // Right Column: @HANDLE • 2023 में जुड़े + Goal / Streak / Coins
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "@$cleanHandle • Joined $joinYearDisplay",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF8E959E),
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Goal
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Goal",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = goalShort,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFF59E0B)
                                )
                            }

                            // Streak
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Streak",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (user.streak > 0) "${user.streak}" else "-",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B)
                                )
                            }

                            // Diamonds
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CyanDiamondIcon(modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Diamonds",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (user.coins > 0) "${user.coins}" else "-",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0284C7)
                                )
                            }
                        }
                    }
                }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ================= INSTAGRAM-STYLE NAME & BIO SECTION =================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = user.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (user.isOnline) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (user.isOnline) Color(0xFF86EFAC) else Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (user.isOnline) Color(0xFF16A34A) else Color(0xFF94A3B8))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (user.isOnline) "Online" else user.lastSeen.ifBlank { "Offline" },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (user.isOnline) Color(0xFF15803D) else Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    val displayBio = user.bio.trim()
                    if (displayBio.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = displayBio,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF334155),
                            lineHeight = 19.sp
                        )
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Preparing for ${user.targetExam.ifBlank { "Competitive Exams" }}",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ================= 2. CONNECTION & FRIEND REQUEST ACTION BUTTON =================
                var reqStatus by remember(user.id, user.requestStatus) { mutableStateOf(user.requestStatus) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                ) {
                    val (btnText, btnColor, btnIcon) = when (reqStatus) {
                        ChatRequestStatus.ACCEPTED -> Triple("CONNECTED / FOLLOWING", Color(0xFF16A34A), Icons.Default.Check)
                        ChatRequestStatus.PENDING_OUTGOING -> Triple("REQUEST SENT", Color(0xFFD97706), Icons.Default.HowToReg)
                        ChatRequestStatus.PENDING_INCOMING -> Triple("ACCEPT REQUEST", Color(0xFF2563EB), Icons.Default.PersonAdd)
                        else -> Triple("+ ADD FRIEND", AceGreen, Icons.Default.PersonAdd)
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.5.dp, btnColor),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .height(38.dp)
                            .clickable {
                                when (reqStatus) {
                                    ChatRequestStatus.NONE -> {
                                        repository.sendMessageRequest(user.id, "Hey ${user.name.substringBefore(" ")}, let's study together!")
                                        reqStatus = ChatRequestStatus.PENDING_OUTGOING
                                        Toast.makeText(context, "Friend request sent to ${user.name}!", Toast.LENGTH_SHORT).show()
                                    }
                                    ChatRequestStatus.PENDING_INCOMING -> {
                                        repository.acceptChatRequest(user.id)
                                        reqStatus = ChatRequestStatus.ACCEPTED
                                        Toast.makeText(context, "Accepted ${user.name}'s request!", Toast.LENGTH_SHORT).show()
                                    }
                                    ChatRequestStatus.PENDING_OUTGOING -> {
                                        Toast.makeText(context, "Friend request already sent!", Toast.LENGTH_SHORT).show()
                                    }
                                    ChatRequestStatus.ACCEPTED -> {
                                        Toast.makeText(context, "You are connected with ${user.name}!", Toast.LENGTH_SHORT).show()
                                    }
                                    else -> {}
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = btnIcon,
                                contentDescription = "Connection status",
                                tint = btnColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = btnText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = btnColor,
                                fontFamily = MinecraftFontFamily
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ================= 3. HERO BANNER (ACEYOUREXAM BRAND BANNER) =================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .aspectRatio(1500f / 960f)
                        .clip(RoundedCornerShape(24.dp))
                        .border(BorderStroke(1.dp, Color(0xFF1E293B)), RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = "file:///android_asset/vault_media/banners/profile_saath_banner.webp",
                        contentDescription = "AceYourExam Banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // ================= 4. "Our chat" SECTION =================
                Text(
                    text = "Our chat",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Wallpaper
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showWallpaperPicker = true }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = "Wallpaper",
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Wallpaper",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "You and $firstName will see the\nwallpaper",
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF64748B),
                                    lineHeight = 18.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)

                        // Row 2: Chat colour
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showColorPicker = true }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(selectedChatColor)
                                    .border(2.dp, Color(0xFFCBD5E1), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chat colour",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Pick the colour of your name\nin this chat",
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF64748B),
                                    lineHeight = 18.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                // ================= 5. "Today's activity" SECTION (REAL LIVE DATA) =================
                val otherDisplayActivityTime = remember(isOwnProfile, matchedLeaderboardUser, user.lastMessageTime) {
                    matchedLeaderboardUser?.studyTime?.takeIf { it.isNotBlank() }
                        ?: user.lastMessageTime.takeIf { it.isNotBlank() && it != "2h 2min" }
                        ?: "0m"
                }

                val activityRows: List<Pair<String, String>> = remember(isOwnProfile, subjectSecondsMap, matchedLeaderboardUser, user) {
                    if (isOwnProfile) {
                        val realSubjects = subjectSecondsMap.entries
                            .filter { it.value > 0 }
                            .sortedByDescending { it.value }
                            .map { (subject, secs) -> subject to repository.formatDurationExactSeconds(secs) }
                        if (realSubjects.isNotEmpty()) {
                            realSubjects
                        } else {
                            listOf("Study Timer" to "0s recorded today")
                        }
                    } else if (matchedLeaderboardUser != null) {
                        listOf(
                            "Leaderboard Rank" to "#${matchedLeaderboardUser.rank}",
                            "Accuracy" to "${matchedLeaderboardUser.accuracy}%",
                            "Tests Attempted" to "${matchedLeaderboardUser.totalTests}"
                        )
                    } else {
                        listOf(
                            "Target Exam" to user.targetExam.ifBlank { "Competitive" },
                            "Active Streak" to "${user.streak} days"
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        PixelCalendarIcon(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Today's activity",
                            fontFamily = MinecraftFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B7280)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val renderedActivityTime = if (isOwnProfile) {
                        val liveSecs by repository.todayStudySeconds.collectAsState()
                        repository.formatDurationExactSeconds(liveSecs)
                    } else {
                        otherDisplayActivityTime
                    }
                    Text(
                        text = renderedActivityTime,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6B7280)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Real Subject / User Metrics Table
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    activityRows.forEach { (subject, duration) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = subject,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF334155),
                                modifier = Modifier.weight(0.46f)
                            )
                            Text(
                                text = ":   $duration",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF334155),
                                modifier = Modifier.weight(0.54f)
                            )
                        }
                        HorizontalDivider(color = Color(0xFF94A3B8), thickness = 0.8.dp)
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 4 Blue Outlined Reaction Icons Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 42.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onStartChat(user.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Comment on activity",
                            tint = Color(0xFF2589F5),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = {
                        likedActivity = !likedActivity
                        Toast.makeText(context, "Liked ${user.name}'s activity", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbUp,
                            contentDescription = "Like activity",
                            tint = if (likedActivity) AceGreen else Color(0xFF2589F5),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = {
                        starredActivity = !starredActivity
                        Toast.makeText(context, "Starred ${user.name}'s activity", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.StarOutline,
                            contentDescription = "Star activity",
                            tint = if (starredActivity) Color(0xFFF59E0B) else Color(0xFF2589F5),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    IconButton(onClick = {
                        lovedActivity = !lovedActivity
                        Toast.makeText(context, "Sent support to ${user.name}", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = "Love activity",
                            tint = if (lovedActivity) Color(0xFFEF4444) else Color(0xFF2589F5),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                // ================= 6. "With love, from AceYourExam." QUOTE =================
                Text(
                    text = "With love,\nfrom AceYourExam.",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF8E959E),
                    lineHeight = 31.sp,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )

                Spacer(modifier = Modifier.height(90.dp))

                // ================= 7. BOTTOM CUTE BABY TRICERATOPS FOOTER =================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_baby_dino_footer),
                        contentDescription = "Cute Baby Dino",
                        modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (user.joinYear.isNotBlank()) "Joined since ${user.joinYear}." else "Joined AceYourExam.",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1E293B),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CyanDiamondIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topLeft = Offset(w * 0.22f, h * 0.15f)
        val topRight = Offset(w * 0.78f, h * 0.15f)
        val midLeft = Offset(w * 0.04f, h * 0.42f)
        val midRight = Offset(w * 0.96f, h * 0.42f)
        val bottom = Offset(w * 0.50f, h * 0.90f)

        val outerPath = Path().apply {
            moveTo(topLeft.x, topLeft.y)
            lineTo(topRight.x, topRight.y)
            lineTo(midRight.x, midRight.y)
            lineTo(bottom.x, bottom.y)
            lineTo(midLeft.x, midLeft.y)
            close()
        }
        drawPath(outerPath, color = Color(0xFF38BDF8))

        // Top center facet
        val topFacet = Path().apply {
            moveTo(topLeft.x, topLeft.y)
            lineTo(topRight.x, topRight.y)
            lineTo(w * 0.68f, h * 0.42f)
            lineTo(w * 0.32f, h * 0.42f)
            close()
        }
        drawPath(topFacet, color = Color(0xFF7DD3FC))

        // Bottom center facet
        val bottomFacet = Path().apply {
            moveTo(w * 0.32f, h * 0.42f)
            lineTo(w * 0.68f, h * 0.42f)
            lineTo(bottom.x, bottom.y)
            close()
        }
        drawPath(bottomFacet, color = Color(0xFF0284C7))

        // Right dark facet
        val rightFacet = Path().apply {
            moveTo(w * 0.68f, h * 0.42f)
            lineTo(midRight.x, midRight.y)
            lineTo(bottom.x, bottom.y)
            close()
        }
        drawPath(rightFacet, color = Color(0xFF0369A1))
    }
}

@Composable
private fun PixelCalendarIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.width / 8f
        val gray = Color(0xFF6B7280)
        // Top rings
        drawRect(gray, topLeft = Offset(u * 2f, 0f), size = Size(u, u * 1.5f))
        drawRect(gray, topLeft = Offset(u * 5f, 0f), size = Size(u, u * 1.5f))
        // Top bar
        drawRect(gray, topLeft = Offset(u, u), size = Size(u * 6f, u * 1.5f))
        // Left & Right borders
        drawRect(gray, topLeft = Offset(u, u), size = Size(u * 0.9f, u * 6f))
        drawRect(gray, topLeft = Offset(u * 6.1f, u), size = Size(u * 0.9f, u * 4.5f))
        // Bottom border with folded corner
        drawRect(gray, topLeft = Offset(u, u * 6.1f), size = Size(u * 4.2f, u * 0.9f))
        drawRect(gray, topLeft = Offset(u * 5.2f, u * 5.2f), size = Size(u * 0.9f, u * 0.9f))
    }
}
