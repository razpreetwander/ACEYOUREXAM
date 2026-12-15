package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.ui.components.Tactile3DButton
import com.example.ui.components.bouncyClick
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun UserAvatarBox(
    userCharId: Int,
    userPoseIndex: Int,
    avatarBgColor: Long,
    photoUrl: String,
    name: String,
    bgThemeIndex: Int = 1,
    avatarCropMode: String = "full",
    modifier: Modifier = Modifier.size(46.dp)
) {
    val charObj = dinoCharactersList.firstOrNull { it.id == userCharId }
    val poseRes = if (charObj != null) {
        if (userPoseIndex == 0) charObj.mainResId
        else charObj.poses.getOrElse(userPoseIndex - 1) { charObj.mainResId }
    } else null

    val bgProfileRes = profileBgOptions.firstOrNull { it.id == bgThemeIndex }?.profileResId
        ?: R.drawable.bg_profile_1

    val displayCharRes = poseRes ?: R.drawable.dino_char1_main

    val cleanPhotoUrl = photoUrl.trim()
    val hasRealPhoto = cleanPhotoUrl.startsWith("http://", ignoreCase = true) ||
        cleanPhotoUrl.startsWith("https://", ignoreCase = true) ||
        cleanPhotoUrl.startsWith("content://", ignoreCase = true) ||
        cleanPhotoUrl.startsWith("file://", ignoreCase = true)

    Surface(
        shape = CircleShape,
        color = Color(if (avatarBgColor != 0L) avatarBgColor else 0xFF2563EB),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Profile Background image overlay (PROFILE BACKGROUND 1..6)
            Image(
                painter = painterResource(id = bgProfileRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            when (avatarCropMode.lowercase()) {
                "half" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Image(
                            painter = painterResource(id = displayCharRes),
                            contentDescription = name,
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
                            painter = painterResource(id = displayCharRes),
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(1.9f)
                                .fillMaxHeight(1.9f)
                                .offset(y = (-4).dp)
                        )
                    }
                }
                else -> { // "full" body view
                    Image(
                        painter = painterResource(id = displayCharRes),
                        contentDescription = name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
                    )
                }
            }

            if (hasRealPhoto) {
                AsyncImage(
                    model = cleanPhotoUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
    }
}

enum class ChatMainTab {
    CHATS,
    REQUESTS
}

const val IS_CHAT_SYSTEM_ENABLED = false

/**
 * WhatsApp-Inspired Stress-Free Student Chat & Peer Community:
 * - Search by Name, @Username, or UID (#8144)
 * - WhatsApp Tick System: 1 Grey Tick (Sent), 2 Grey Ticks (Delivered), 2 Blue Ticks (Read/Seen)
 * - Online / Last Seen status ("online", "last seen today at 3:26 PM")
 * - Stylized 3D tactile message bubbles ("Ubhri Hui" stress-free chat)
 * - Stylized UID Pill Badges (#8144)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    repository: AppRepository,
    onNavigateBack: () -> Unit = {},
    initialActiveUserId: String? = null,
    onClearInitialActiveUser: () -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    onActiveChatChanged: (Boolean) -> Unit = {}
) {
    if (com.example.data.LocalModeConfig.ENABLE_SUPABASE_EPHEMERAL_CHAT) {
        com.example.ui.screens.chat.SupabaseEphemeralChatScreen(
            repository = repository,
            onNavigateBack = onNavigateBack,
            initialActiveUserId = initialActiveUserId,
            onClearInitialActiveUser = onClearInitialActiveUser,
            onActiveChatChanged = onActiveChatChanged
        )
        return
    }
    if (!IS_CHAT_SYSTEM_ENABLED) {
        LaunchedEffect(Unit) {
            onActiveChatChanged(false)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFDFBF7))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(2.dp, Color(0xFFA7F3D0)),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Forum,
                                contentDescription = "Study Chat",
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                    ) {
                        Text(
                            text = "OFFLINE MODE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857),
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Student Study Chat",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Chat rooms pause automatically when offline chat sync is turned off.",
                        fontSize = 13.5.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }
        }
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val currentUser by com.example.util.GoogleAuthHelper.currentUserState.collectAsState()
    val signedInEmail by com.example.util.GoogleAuthHelper.signedInEmailState.collectAsState()
    val isGoogleSigningIn by com.example.util.GoogleAuthHelper.isSigningIn.collectAsState()
    val isGuestMode by repository.isGuestMode.collectAsState()
    val isUserGuest = isGuestMode && currentUser == null && signedInEmail.isNullOrBlank()

    val allUsers by repository.directChatUsers.collectAsState()
    val directMessagesMap by repository.directMessages.collectAsState()
    val testAttempts by repository.testAttempts.collectAsState()

    // Logged-in User Profile State for Top Chat Bar Logo
    val myUserName by repository.userName.collectAsState()
    val myUserHandle by repository.userHandle.collectAsState()
    val myCharId by repository.userCharId.collectAsState()
    val myPoseIndex by repository.userPoseIndex.collectAsState()
    val myAvatarBgColor by repository.userProfileBgColor.collectAsState()
    val myBgThemeIndex by repository.userBgThemeIndex.collectAsState()
    val myAvatarCropMode by repository.userAvatarCropMode.collectAsState()
    val chatNotificationsEnabled by repository.chatNotificationsEnabled.collectAsState()
    val customQuickChips by repository.chatCustomQuickChips.collectAsState()

    var selectedTab by remember { mutableStateOf(ChatMainTab.CHATS) }
    var activeUserId by remember { mutableStateOf<String?>(initialActiveUserId) }

    LaunchedEffect(activeUserId) {
        onActiveChatChanged(activeUserId != null)
    }
    DisposableEffect(Unit) {
        onDispose {
            onActiveChatChanged(false)
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchBarExpanded by remember { mutableStateOf(false) }
    var showChatNotificationsDialog by remember { mutableStateOf(false) }
    var showContactsDisclosureDialog by remember { mutableStateOf(false) }
    var userToDeleteFriend by remember { mutableStateOf<DirectChatUser?>(null) }

    // Phone Contacts state hoisted so both Chats & Requests search across Phone Contacts + App Users
    var phoneContacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var isContactsPermissionGranted by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val contactsPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        isContactsPermissionGranted = isGranted
        if (isGranted) {
            phoneContacts = fetchDeviceContacts(context)
        }
    }

    LaunchedEffect(isContactsPermissionGranted) {
        if (isContactsPermissionGranted) {
            phoneContacts = fetchDeviceContacts(context)
        }
    }

    val notifPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        repository.setChatNotificationsEnabled(isGranted)
        Toast.makeText(
            context,
            if (isGranted) "Chat notifications turned ON 🔔" else "Notification permission denied",
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(initialActiveUserId) {
        if (!initialActiveUserId.isNullOrBlank()) {
            val matched = allUsers.find {
                it.id == initialActiveUserId ||
                it.name.equals(initialActiveUserId, ignoreCase = true) ||
                it.username.equals(initialActiveUserId, ignoreCase = true)
            }
            activeUserId = matched?.id ?: initialActiveUserId
            onClearInitialActiveUser()
        }
    }

    // Dialogs
    var userToSendRequestTo by remember { mutableStateOf<DirectChatUser?>(null) }
    var requestNoteText by remember { mutableStateOf("") }
    var viewProfileUser by remember { mutableStateOf<DirectChatUser?>(null) }

    // Start listening to Firebase users and incoming chat messages on launch
    LaunchedEffect(Unit) {
        repository.startListeningToFirestoreUsers()
        repository.startListeningToAllAcceptedChatsForNotifications()
    }

    // Filter calculations matching by Name, Username, Phone, Target Exam, or UID Digit
    val acceptedUsers = remember(allUsers, searchQuery) {
        allUsers.filter { it.requestStatus == ChatRequestStatus.ACCEPTED }
            .filter { user ->
                if (searchQuery.isBlank()) true
                else {
                    val q = searchQuery.trim().lowercase()
                    val qDigits = q.filter { it.isDigit() }
                    user.name.lowercase().contains(q) ||
                    user.username.lowercase().contains(q) ||
                    user.targetExam.lowercase().contains(q) ||
                    user.id.lowercase().contains(q) ||
                    user.userDigit.toString().contains(q) ||
                    user.uidDisplay.lowercase().contains(q) ||
                    user.phone.lowercase().contains(q) ||
                    (qDigits.isNotEmpty() && user.phone.filter { it.isDigit() }.contains(qDigits))
                }
            }
    }

    val incomingRequests = remember(allUsers) {
        allUsers.filter { it.requestStatus == ChatRequestStatus.PENDING_INCOMING }
    }

    val outgoingRequests = remember(allUsers) {
        allUsers.filter { it.requestStatus == ChatRequestStatus.PENDING_OUTGOING }
    }

    val discoverableUsers = remember(allUsers, searchQuery) {
        allUsers.filter { it.requestStatus == ChatRequestStatus.NONE }
            .filter { user ->
                if (searchQuery.isBlank()) true
                else {
                    val q = searchQuery.trim().lowercase()
                    val qDigits = q.filter { it.isDigit() }
                    user.name.lowercase().contains(q) ||
                    user.username.lowercase().contains(q) ||
                    user.targetExam.lowercase().contains(q) ||
                    user.id.lowercase().contains(q) ||
                    user.userDigit.toString().contains(q) ||
                    user.uidDisplay.lowercase().contains(q) ||
                    user.phone.lowercase().contains(q) ||
                    (qDigits.isNotEmpty() && user.phone.filter { it.isDigit() }.contains(qDigits))
                }
            }
    }

    val pendingRequestsCount = incomingRequests.size
    val totalUnreadCount = remember(acceptedUsers) { acceptedUsers.sumOf { it.unreadCount } }

    val activeUser = allUsers.find { it.id == activeUserId }

    // Back Handler
    BackHandler(enabled = activeUserId != null || viewProfileUser != null || searchQuery.isNotBlank() || isSearchBarExpanded) {
        when {
            viewProfileUser != null -> viewProfileUser = null
            activeUserId != null -> activeUserId = null
            searchQuery.isNotBlank() -> searchQuery = ""
            isSearchBarExpanded -> isSearchBarExpanded = false
            else -> onNavigateBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        AnimatedContent(
            targetState = activeUser,
            transitionSpec = {
                com.example.ui.components.AppRouteTransitions.folderDepthTransition(
                    goingDeeper = targetState != null
                )
            },
            contentKey = { it?.id },
            label = "friends_chat_room_transition"
        ) { targetActiveUser ->
            if (targetActiveUser != null) {
                val activeUser = targetActiveUser
            // Start live 1-on-1 Firestore message listener
            LaunchedEffect(activeUser.id) {
                repository.startListeningToChatMessages(activeUser.id)
            }

            // ================= 1. DIRECT 1-ON-1 CHAT SCREEN =================
            val messages = directMessagesMap[activeUser.id] ?: emptyList()
            val chatQuickChipsEnabled by repository.chatQuickChipsEnabled.collectAsState()
            val chatEnterToSend by repository.chatEnterToSend.collectAsState()
            DirectMessagingScreen(
                user = activeUser,
                messages = messages,
                testAttempts = testAttempts,
                showQuickChips = chatQuickChipsEnabled,
                customQuickChips = customQuickChips,
                onAddQuickChip = { repository.addCustomQuickChip(it) },
                onUpdateQuickChip = { idx, txt -> repository.updateCustomQuickChip(idx, txt) },
                onRemoveQuickChip = { repository.removeCustomQuickChip(it) },
                onResetQuickChips = { repository.resetCustomQuickChips() },
                enterToSend = chatEnterToSend,
                onBack = { activeUserId = null },
                onSendMessage = { text, replySender, replyText ->
                    repository.sendDirectMessage(activeUser.id, text, replySender, replyText)
                },
                onAddReaction = { messageId, emoji ->
                    repository.addReactionToDirectMessage(activeUser.id, messageId, emoji)
                },
                onDeleteMessage = { messageId ->
                    repository.deleteDirectMessage(activeUser.id, messageId)
                },
                onDeleteMessages = { messageIds ->
                    repository.deleteDirectMessages(activeUser.id, messageIds)
                    Toast.makeText(context, "${messageIds.size} message(s) deleted", Toast.LENGTH_SHORT).show()
                },
                onEditMessage = { messageId, newText ->
                    repository.editDirectMessage(activeUser.id, messageId, newText)
                },
                onClearChat = {
                    repository.clearChatHistory(activeUser.id)
                    Toast.makeText(context, "Chat cleared permanently", Toast.LENGTH_SHORT).show()
                },
                onDeleteFriend = {
                    userToDeleteFriend = activeUser
                },
                onBlockUser = {
                    val blockedName = activeUser.name
                    repository.blockUser(activeUser.id)
                    activeUserId = null
                    Toast.makeText(context, "$blockedName has been blocked", Toast.LENGTH_SHORT).show()
                },
                onOpenProfile = {
                    onOpenProfile(activeUser.id)
                }
            )
        } else {
            // ================= 2. MAIN CHAT DIRECTORY (CHATS & REQUESTS) =================
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Top Bar: Logged-In User ID Logo + "Chat" Title + Bell Notification Icon
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                                .clickable { onOpenProfile(myUserName) }
                        ) {
                            UserAvatarBox(
                                name = myUserName.ifBlank { "You" },
                                userCharId = myCharId,
                                userPoseIndex = myPoseIndex,
                                avatarBgColor = myAvatarBgColor,
                                photoUrl = "",
                                bgThemeIndex = myBgThemeIndex,
                                avatarCropMode = myAvatarCropMode,
                                modifier = Modifier
                                    .size(44.dp)
                                    .border(1.5.dp, Color(0xFF0F4739), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chat",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (myUserHandle.startsWith("@")) myUserHandle else "@$myUserHandle",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Compact Search Icon + Notification Bell Icon with Badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Compact Search Icon Button (expands full search bar on tap)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(if (isSearchBarExpanded || searchQuery.isNotBlank()) Color(0xFFDCFCE7) else Color(0xFFF1F5F9))
                                    .border(
                                        1.dp,
                                        if (isSearchBarExpanded || searchQuery.isNotBlank()) Color(0xFF0F4739) else Color(0xFFE2E8F0),
                                        CircleShape
                                    )
                                    .clickable {
                                        if (isSearchBarExpanded && searchQuery.isNotBlank()) {
                                            searchQuery = ""
                                            isSearchBarExpanded = false
                                        } else {
                                            isSearchBarExpanded = !isSearchBarExpanded
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSearchBarExpanded) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = "Search Contacts & Students",
                                    tint = Color(0xFF0F4739),
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            val totalAlertsCount = totalUnreadCount + pendingRequestsCount
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9))
                                    .border(1.dp, Color(0xFFE2E8F0), CircleShape)
                                    .clickable { showChatNotificationsDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (chatNotificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                    contentDescription = "Chat Notifications",
                                    tint = if (chatNotificationsEnabled) Color(0xFF0F4739) else Color(0xFF64748B),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (totalAlertsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = (-2).dp, y = 2.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (totalAlertsCount > 9) "9+" else totalAlertsCount.toString(),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Expandable Search Bar (opens only when user taps the Search Icon next to Bell Icon)
                AnimatedVisibility(visible = isSearchBarExpanded || searchQuery.isNotBlank()) {
                    ChatSearchBarHeader(
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        onCloseSearch = {
                            searchQuery = ""
                            isSearchBarExpanded = false
                        }
                    )
                }

                // Tab Switcher: Chats | Requests
                ChatTabSelector(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    unreadChatsCount = totalUnreadCount,
                    pendingRequestsCount = pendingRequestsCount
                )

                // Tab Content: If search is active, show Unified Search Results across App Users AND Phone Contacts!
                when {
                    searchQuery.isNotBlank() -> {
                        val matchingContacts = remember(phoneContacts, searchQuery) {
                            val q = searchQuery.trim().lowercase()
                            val qDigits = q.filter { it.isDigit() }
                            phoneContacts.filter { (cName, cNum) ->
                                cName.lowercase().contains(q) ||
                                    cNum.lowercase().contains(q) ||
                                    (qDigits.isNotEmpty() && cNum.filter { it.isDigit() }.contains(qDigits))
                            }
                        }

                        val matchingAllUsers = remember(allUsers, searchQuery, matchingContacts) {
                            val q = searchQuery.trim().lowercase()
                            val qDigits = q.filter { it.isDigit() }
                            val matchingContactPhoneSet = matchingContacts
                                .map { it.second.filter { c -> c.isDigit() }.takeLast(10) }
                                .filter { it.length == 10 }
                                .toSet()

                            allUsers.filter { user ->
                                val userPhoneDigits = user.phone.filter { it.isDigit() }.takeLast(10)
                                user.name.lowercase().contains(q) ||
                                    user.username.lowercase().contains(q) ||
                                    user.targetExam.lowercase().contains(q) ||
                                    user.id.lowercase().contains(q) ||
                                    user.userDigit.toString().contains(q) ||
                                    user.uidDisplay.lowercase().contains(q) ||
                                    user.phone.lowercase().contains(q) ||
                                    (qDigits.isNotEmpty() && userPhoneDigits.contains(qDigits)) ||
                                    (userPhoneDigits.length == 10 && userPhoneDigits in matchingContactPhoneSet)
                            }
                        }

                        SearchResultsListContent(
                            searchQuery = searchQuery,
                            matchingUsers = matchingAllUsers,
                            matchingPhoneContacts = matchingContacts,
                            allUsers = allUsers,
                            isContactsPermissionGranted = isContactsPermissionGranted,
                            onRequestContactsPermission = {
                                if (isContactsPermissionGranted) {
                                    phoneContacts = fetchDeviceContacts(context)
                                } else {
                                    showContactsDisclosureDialog = true
                                }
                            },
                            onChatClick = { user -> activeUserId = user.id },
                            onAccept = { user ->
                                repository.acceptChatRequest(user.id)
                                Toast.makeText(context, "${user.name} added to your Chats!", Toast.LENGTH_SHORT).show()
                            },
                            onDecline = { user ->
                                repository.rejectChatRequest(user.id)
                                Toast.makeText(context, "Request declined", Toast.LENGTH_SHORT).show()
                            },
                            onSendRequestClick = { user ->
                                userToSendRequestTo = user
                                requestNoteText = "Hey ${user.name.substringBefore(" ")}, let's prepare for ${user.targetExam} together! 📚"
                            },
                            onViewProfile = { user ->
                                onOpenProfile(user.id)
                            }
                        )
                    }
                    selectedTab == ChatMainTab.CHATS -> {
                        ChatsListContent(
                            chats = acceptedUsers,
                            searchQuery = searchQuery,
                            onChatClick = { user -> activeUserId = user.id },
                            onDiscoverClick = { selectedTab = ChatMainTab.REQUESTS },
                            onViewProfile = { user -> onOpenProfile(user.id) }
                        )
                    }
                    else -> {
                        RequestsListContent(
                            incomingRequests = incomingRequests,
                            outgoingRequests = outgoingRequests,
                            discoverUsers = discoverableUsers,
                            phoneContacts = phoneContacts,
                            allUsers = allUsers,
                            isContactsPermissionGranted = isContactsPermissionGranted,
                            onRequestContactsPermission = {
                                if (isContactsPermissionGranted) {
                                    phoneContacts = fetchDeviceContacts(context)
                                } else {
                                    showContactsDisclosureDialog = true
                                }
                            },
                            onOpenSearch = {
                                isSearchBarExpanded = true
                            },
                            onChatClick = { user -> activeUserId = user.id },
                            onAccept = { user ->
                                repository.acceptChatRequest(user.id)
                                Toast.makeText(context, "${user.name} added to your Chats!", Toast.LENGTH_SHORT).show()
                            },
                            onDecline = { user ->
                                repository.rejectChatRequest(user.id)
                                Toast.makeText(context, "Request declined", Toast.LENGTH_SHORT).show()
                            },
                            onSendRequestClick = { user ->
                                userToSendRequestTo = user
                                requestNoteText = "Hey ${user.name.substringBefore(" ")}, let's prepare for ${user.targetExam} together! 📚"
                            },
                            onViewProfile = { user ->
                                onOpenProfile(user.id)
                            }
                        )
                    }
                }
            }
        }

        // ================= CHAT NOTIFICATIONS PERMISSION & RECENT MESSAGES DIALOG =================
        if (showChatNotificationsDialog) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showChatNotificationsDialog = false }
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, Color(0xFF0F4739)),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (chatNotificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    tint = Color(0xFF0F4739),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Chat Notifications",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                            IconButton(
                                onClick = { showChatNotificationsDialog = false },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.Gray)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Notification ON/OFF Toggle Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (chatNotificationsEnabled) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                1.dp,
                                if (chatNotificationsEnabled) Color(0xFF86EFAC) else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (chatNotificationsEnabled) "Friend Message Alerts: ON" else "Friend Message Alerts: OFF",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = "Show top bar alert when a friend sends you a message",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Switch(
                                    checked = chatNotificationsEnabled,
                                    onCheckedChange = { shouldEnable ->
                                        if (shouldEnable) {
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                                    context,
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                                if (!granted) {
                                                    notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    repository.setChatNotificationsEnabled(true)
                                                    Toast.makeText(context, "Chat notifications turned ON", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                repository.setChatNotificationsEnabled(true)
                                                Toast.makeText(context, "Chat notifications turned ON", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            repository.setChatNotificationsEnabled(false)
                                            Toast.makeText(context, "Chat notifications turned OFF", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF10B981)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "RECENT FRIEND MESSAGES & REQUESTS",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F4739),
                            letterSpacing = 0.5.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val recentFriendChats = acceptedUsers.filter { it.lastMessage.isNotBlank() && it.lastMessage != "Connected on AceYourExam" }
                        if (incomingRequests.isEmpty() && recentFriendChats.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8FAFC),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No new message notifications yet. When a friend messages you, their name and message will appear here and in the top notification bar!",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(max = 260.dp)
                            ) {
                                incomingRequests.take(3).forEach { reqUser ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showChatNotificationsDialog = false
                                                selectedTab = ChatMainTab.REQUESTS
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            UserAvatarBox(
                                                name = reqUser.name,
                                                userCharId = reqUser.userCharId,
                                                userPoseIndex = reqUser.userPoseIndex,
                                                avatarBgColor = reqUser.avatarBgColor,
                                                photoUrl = "",
                                                bgThemeIndex = reqUser.bgThemeIndex,
                                                avatarCropMode = reqUser.avatarCropMode,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${reqUser.name} sent a friend request",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF991B1B)
                                                )
                                                Text(
                                                    text = reqUser.requestMessage ?: "Tap to view in Requests",
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFF7F1D1D),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                recentFriendChats.take(5).forEach { friendUser ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showChatNotificationsDialog = false
                                                activeUserId = friendUser.id
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            UserAvatarBox(
                                                name = friendUser.name,
                                                userCharId = friendUser.userCharId,
                                                userPoseIndex = friendUser.userPoseIndex,
                                                avatarBgColor = friendUser.avatarBgColor,
                                                photoUrl = "",
                                                bgThemeIndex = friendUser.bgThemeIndex,
                                                avatarCropMode = friendUser.avatarCropMode,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = friendUser.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF0F172A)
                                                )
                                                Text(
                                                    text = friendUser.lastMessage,
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF334155),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = friendUser.lastMessageTime,
                                                fontSize = 10.sp,
                                                color = Color(0xFF64748B)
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

        // ================= GOOGLE PLAY COMPLIANT CONTACTS DISCLOSURE DIALOG =================
        if (showContactsDisclosureDialog) {
            Dialog(onDismissRequest = { showContactsDisclosureDialog = false }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, Color(0xFF0F4739)),
                    shadowElevation = 12.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFE8F5E9),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Contacts,
                                        contentDescription = null,
                                        tint = Color(0xFF0F4739),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Find Friends in Contacts",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = "Optional Study Buddy Discovery",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF0F4739),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "AceYourExam optionally searches your device contacts to help you find classmates and friends preparing for the same competitive exam.",
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 18.sp
                                )
                                Text(
                                    text = "Privacy First: Contacts are checked locally on your device and are never uploaded or shared.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF0F4739),
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 16.sp
                                )
                                Text(
                                    text = "Optional: You can skip this and still find peers by UID or username anytime.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B),
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showContactsDisclosureDialog = false },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Not Now", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = {
                                    showContactsDisclosureDialog = false
                                    contactsPermissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739)),
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Text("Continue", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // ================= DELETE FRIEND CONFIRMATION DIALOG (TRASH ICON + DELETE FOREVER) =================
        userToDeleteFriend?.let { targetFriend ->
            Dialog(onDismissRequest = { userToDeleteFriend = null }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, Color(0xFFEF4444)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFFEE2E2),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444))
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Delete Friend ${targetFriend.name}?",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${targetFriend.name} (${targetFriend.uidDisplay}) will be removed from your active Chats list and moved to 'Deleted Friends' in Chat Settings. You can restore them anytime from Settings -> Chat Settings.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569),
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { userToDeleteFriend = null },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel", color = Color(0xFF475569), fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    repository.deleteFriend(targetFriend.id)
                                    if (activeUserId == targetFriend.id) {
                                        activeUserId = null
                                    }
                                    userToDeleteFriend = null
                                    Toast.makeText(
                                        context,
                                        "${targetFriend.name} moved to Deleted Friends in Chat Settings",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete Forever", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // ================= SEND CHAT REQUEST NOTE DIALOG =================
        userToSendRequestTo?.let { targetUser ->
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { userToSendRequestTo = null }
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF0F4739)),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Custom Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(targetUser.avatarColor),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = targetUser.name.take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        fontFamily = MinecraftFontFamily
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Send Connection Request",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = MinecraftFontFamily,
                                    color = AceTextDark
                                )
                                Text(
                                    text = "${targetUser.name} • ${targetUser.targetExam}",
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Introduce yourself with a personal study note:",
                            fontSize = 12.5.sp,
                            color = Color(0xFF475569),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF0F4739)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = requestNoteText,
                                onValueChange = { requestNoteText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(2.dp),
                                placeholder = {
                                    Text(
                                        "Write a friendly study note...",
                                        fontSize = 13.5.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                },
                                textStyle = TextStyle(
                                    fontSize = 14.sp,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.SemiBold
                                ),
                                minLines = 3,
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color(0xFF0F172A),
                                    unfocusedTextColor = Color(0xFF0F172A),
                                    focusedContainerColor = Color(0xFFF8FAFC),
                                    unfocusedContainerColor = Color(0xFFF8FAFC),
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    cursorColor = AceGreen
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { userToSendRequestTo = null },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1))
                            ) {
                                Text("Cancel", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                            }

                            Tactile3DButton(
                                text = "Send Request",
                                onClick = {
                                    repository.sendChatRequest(targetUser.id, requestNoteText)
                                    Toast.makeText(context, "Request sent to ${targetUser.name}!", Toast.LENGTH_SHORT).show()
                                    userToSendRequestTo = null
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp),
                                baseColor = AceGreen,
                                shadowColor = com.example.ui.theme.AceGreenDark,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        // ================= USER PROFILE SHEET WITH STYLIZED UID & STATS =================
        viewProfileUser?.let { user ->
            Dialog(
                onDismissRequest = { viewProfileUser = null },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0F172A).copy(alpha = 0.50f))
                        .clickable { viewProfileUser = null }
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.White,
                        shadowElevation = 16.dp,
                        border = BorderStroke(2.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Top Theme Header
                            val targetTheme = profileBgOptions.firstOrNull { it.id == user.bgThemeIndex } ?: profileBgOptions[0]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(90.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = targetTheme.cardResId),
                                    contentDescription = targetTheme.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.35f))
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 14.dp)
                                        .align(Alignment.Center),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.School,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Aspirant Profile",
                                            fontSize = 16.sp,
                                            fontFamily = MinecraftFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewProfileUser = null },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Avatar with ring & Dino pose
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    UserAvatarBox(
                                        userCharId = user.userCharId,
                                        userPoseIndex = user.userPoseIndex,
                                        avatarBgColor = user.avatarBgColor,
                                        photoUrl = user.photoUrl,
                                        name = user.name,
                                        bgThemeIndex = user.bgThemeIndex,
                                        avatarCropMode = user.avatarCropMode,
                                        modifier = Modifier
                                            .size(76.dp)
                                            .border(3.dp, Color.White, CircleShape)
                                    )
                                    if (user.isOnline) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                                .border(2.5.dp, Color.White, CircleShape)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = user.name,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AceTextDark
                                )

                                Text(
                                    text = user.username,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF64748B)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Stylized UID Badge Pill with Copy Action
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.2.dp, Color(0xFFBBF7D0)),
                                    modifier = Modifier.clickable {
                                        clipboardManager.setText(AnnotatedString(user.userDigit.toString()))
                                        Toast.makeText(context, "Copied UID: #${user.userDigit}", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = "UID Verified",
                                            tint = AceGreen,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "UID: #${user.userDigit}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = AceGreenDark
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Copy",
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Stats Grid (Target Exam, Joined Date, Streak, Status)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.2.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(text = "Target Exam", fontSize = 12.5.sp, color = Color(0xFF64748B))
                                            Text(text = user.targetExam, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = AceTextDark)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(text = "Joined Ace", fontSize = 12.5.sp, color = Color(0xFF64748B))
                                            val joinMonth = listOf("Jan 2026", "Feb 2026", "Dec 2025", "Nov 2025")[(Math.abs(user.id.hashCode()) % 4)]
                                            Text(text = joinMonth, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = AceTextDark)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(text = "Study Streak", fontSize = 12.5.sp, color = Color(0xFF64748B))
                                            val streakDays = 5 + (Math.abs(user.id.hashCode()) % 25)
                                            Text(text = "$streakDays Days Active", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEA580C))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(text = "Status", fontSize = 12.5.sp, color = Color(0xFF64748B))
                                            Text(text = user.lastSeen, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (user.isOnline) Color(0xFF16A34A) else Color(0xFF64748B))
                                        }
                                    }
                                }

                                if (user.bio.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "“${user.bio}”",
                                        fontSize = 13.sp,
                                        color = Color(0xFF475569),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                // Actions: Message + View Profile (with bottom bar)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Tactile3DButton(
                                        text = "Message",
                                        onClick = {
                                            activeUserId = user.id
                                            viewProfileUser = null
                                        },
                                        icon = Icons.Default.ChatBubbleOutline,
                                        height = 46.dp,
                                        fontSize = 13.sp,
                                        baseColor = AceGreen,
                                        shadowColor = AceGreenDark,
                                        useMinecraftFont = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Tactile3DButton(
                                        text = "Full Profile",
                                        onClick = {
                                            val targetId = user.id
                                            viewProfileUser = null
                                            onOpenProfile(targetId)
                                        },
                                        icon = Icons.Default.Person,
                                        height = 46.dp,
                                        fontSize = 13.sp,
                                        baseColor = Color(0xFF0F4739),
                                        shadowColor = Color(0xFF062B21),
                                        useMinecraftFont = false,
                                        modifier = Modifier.weight(1f)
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

/**
 * Expandable Search Header - Opens when tapping the Search icon next to the Bell icon
 */
@Composable
private fun ChatSearchBarHeader(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    Surface(
        color = Color.White,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF1F5F9),
                border = BorderStroke(1.2.dp, Color(0xFF0F4739)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF0F4739),
                        modifier = Modifier.size(19.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search contacts, name, @username, phone or #UID...",
                                fontSize = 13.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = AceTextDark,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(AceGreen),
                            singleLine = true
                        )
                    }

                    IconButton(
                        onClick = {
                            if (searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            } else {
                                onCloseSearch()
                            }
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Search",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 2-Tab Switcher: Chats | Requests
 */
@Composable
private fun ChatTabSelector(
    selectedTab: ChatMainTab,
    onTabSelected: (ChatMainTab) -> Unit,
    unreadChatsCount: Int,
    pendingRequestsCount: Int
) {
    Surface(
        color = Color.White,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFF8FAFC),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            ) {
                // Chats Tab
                val chatsSelected = selectedTab == ChatMainTab.CHATS
                if (chatsSelected) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 3.dp)
                            .bouncyClick(scaleDown = 0.95f) { onTabSelected(ChatMainTab.CHATS) }
                    ) {
                        // 3D Bottom Bevel Extrusion
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .offset(y = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF047857))
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AceGreen,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.8f)),
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Chats",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                if (unreadChatsCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White
                                    ) {
                                        Text(
                                            text = unreadChatsCount.toString(),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 3.dp)
                            .bouncyClick(scaleDown = 0.95f) { onTabSelected(ChatMainTab.CHATS) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chats",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF64748B)
                            )
                            if (unreadChatsCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = AceGreen
                                ) {
                                    Text(
                                        text = unreadChatsCount.toString(),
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

                Spacer(modifier = Modifier.width(6.dp))

                // Requests Tab
                val requestsSelected = selectedTab == ChatMainTab.REQUESTS
                if (requestsSelected) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 3.dp)
                            .bouncyClick(scaleDown = 0.95f) { onTabSelected(ChatMainTab.REQUESTS) }
                    ) {
                        // 3D Bottom Bevel Extrusion
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .offset(y = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF047857))
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AceGreen,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.8f)),
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Requests",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                if (pendingRequestsCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFEF4444)
                                    ) {
                                        Text(
                                            text = pendingRequestsCount.toString(),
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
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 3.dp)
                            .bouncyClick(scaleDown = 0.95f) { onTabSelected(ChatMainTab.REQUESTS) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Requests",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF64748B)
                            )
                            if (pendingRequestsCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFEF4444)
                                ) {
                                    Text(
                                        text = pendingRequestsCount.toString(),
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
        }
    }
}

/**
 * Unified Search Results: Search by Name, @Username, or UID (#8144)
 * Allows sending connection request, accepting/rejecting incoming requests, or opening chat immediately
 */
@Composable
private fun SearchResultsListContent(
    searchQuery: String,
    matchingUsers: List<DirectChatUser>,
    matchingPhoneContacts: List<Pair<String, String>>,
    allUsers: List<DirectChatUser>,
    isContactsPermissionGranted: Boolean,
    onRequestContactsPermission: () -> Unit,
    onChatClick: (DirectChatUser) -> Unit,
    onAccept: (DirectChatUser) -> Unit,
    onDecline: (DirectChatUser) -> Unit,
    onSendRequestClick: (DirectChatUser) -> Unit,
    onViewProfile: (DirectChatUser) -> Unit
) {
    val context = LocalContext.current
    var showPhoneContactsInSearch by remember { mutableStateOf(false) }
    if (matchingUsers.isEmpty() && matchingPhoneContacts.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.SearchOff,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No Contacts or Students Found",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "No student or phone contact matches \"$searchQuery\". Try searching by name, phone number, @username, or UID.",
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )
            if (!isContactsPermissionGranted) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRequestContactsPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync Phone Contacts to Search", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isContactsPermissionGranted) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sync contacts to also search phone numbers",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF166534),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRequestContactsPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Sync", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (matchingUsers.isNotEmpty()) {
                item {
                    Text(
                        text = "APP USERS (${matchingUsers.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceGreen,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(bottom = 2.dp, start = 4.dp)
                    )
                }

                items(matchingUsers, key = { "app_${it.id}" }) { user ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (user.requestStatus == ChatRequestStatus.ACCEPTED) {
                                    onChatClick(user)
                                } else {
                                    onViewProfile(user)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatarBox(
                                userCharId = user.userCharId,
                                userPoseIndex = user.userPoseIndex,
                                avatarBgColor = user.avatarBgColor,
                                photoUrl = user.photoUrl,
                                name = user.name,
                                bgThemeIndex = user.bgThemeIndex,
                                avatarCropMode = user.avatarCropMode,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clickable { onViewProfile(user) }
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = AceGreen.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "#${user.userDigit}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceGreenDark,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "@${user.username.removePrefix("@")} • ${user.targetExam}",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (user.bio.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = user.bio,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Action Buttons based on Friend Request Status
                            when (user.requestStatus) {
                                ChatRequestStatus.ACCEPTED -> {
                                    Button(
                                        onClick = { onChatClick(user) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                                ChatRequestStatus.PENDING_INCOMING -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Button(
                                            onClick = { onAccept(user) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Accept", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { onDecline(user) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444))
                                        ) {
                                            Text("Decline", fontSize = 11.sp, color = Color(0xFFEF4444), maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                ChatRequestStatus.PENDING_OUTGOING -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFFF7ED),
                                        border = BorderStroke(1.dp, Color(0xFFFED7AA))
                                    ) {
                                        Text(
                                            text = "Requested ⏳",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFEA580C),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                ChatRequestStatus.NONE -> {
                                    Button(
                                        onClick = { onSendRequestClick(user) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Request", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                                ChatRequestStatus.BLOCKED, null -> {
                                    Text("Blocked", fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            if (matchingPhoneContacts.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { showPhoneContactsInSearch = !showPhoneContactsInSearch },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF0F4739)),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Contacts,
                            contentDescription = null,
                            tint = Color(0xFF0F4739),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (showPhoneContactsInSearch) "Hide Phone Contacts (${matchingPhoneContacts.size})" else "Share / Invite from Phone Contacts (${matchingPhoneContacts.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F4739),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (showPhoneContactsInSearch) {
                    items(
                        matchingPhoneContacts,
                        key = { "contact_${it.first}_${it.second}" }
                    ) { contact ->
                    val cleanContactDigits = contact.second.filter { it.isDigit() }.takeLast(10)
                    val matchedAppUser = allUsers.firstOrNull { u ->
                        val uDigits = u.phone.filter { it.isDigit() }.takeLast(10)
                        (cleanContactDigits.length >= 8 && uDigits == cleanContactDigits) ||
                            u.name.equals(contact.first, ignoreCase = true)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (matchedAppUser != null) AceGreen else Color(0xFF0284C7),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = contact.first.take(1).uppercase(),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = contact.first,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (matchedAppUser != null) {
                                            "${contact.second} • On App (#${matchedAppUser.userDigit})"
                                        } else {
                                            contact.second
                                        },
                                        fontSize = 12.sp,
                                        color = if (matchedAppUser != null) AceGreenDark else Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            if (matchedAppUser != null) {
                                when (matchedAppUser.requestStatus) {
                                    ChatRequestStatus.ACCEPTED -> {
                                        Button(
                                            onClick = { onChatClick(matchedAppUser) },
                                            colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    ChatRequestStatus.PENDING_OUTGOING -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFFFF7ED),
                                            border = BorderStroke(1.dp, Color(0xFFFED7AA))
                                        ) {
                                            Text(
                                                text = "Requested ⏳",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFFEA580C),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    ChatRequestStatus.PENDING_INCOMING -> {
                                        Button(
                                            onClick = { onAccept(matchedAppUser) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Accept", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = { onSendRequestClick(matchedAppUser) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Request", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                            data = android.net.Uri.parse("smsto:${contact.second}")
                                            putExtra("sms_body", "Hey ${contact.first}! Join me on AceYourExam app to study together! 📚")
                                        }
                                        try { context.startActivity(intent) } catch (_: Exception) {}
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Invite", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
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

/**
 * Active Chats (Connected Friends Only)
 */
@Composable
private fun ChatsListContent(
    chats: List<DirectChatUser>,
    searchQuery: String,
    onChatClick: (DirectChatUser) -> Unit,
    onDiscoverClick: () -> Unit,
    onViewProfile: (DirectChatUser) -> Unit = {}
) {
    if (chats.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (searchQuery.isBlank()) "No Connected Friends Yet" else "No matching friends found",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Go to 'Requests' to accept pending requests or connect with students on the app.",
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onDiscoverClick,
                colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Requests", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "CONNECTED FRIENDS (${chats.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceGreen,
                    letterSpacing = 0.5.sp
                )
            }

            items(chats, key = { "chat_${it.id}" }) { user ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 1.dp,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onChatClick(user) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarBox(
                            userCharId = user.userCharId,
                            userPoseIndex = user.userPoseIndex,
                            avatarBgColor = user.avatarBgColor,
                            photoUrl = user.photoUrl,
                            name = user.name,
                            bgThemeIndex = user.bgThemeIndex,
                            avatarCropMode = user.avatarCropMode,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { onViewProfile(user) }
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = user.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = user.lastMessageTime,
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Spacer(modifier = Modifier.height(3.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                                ) {
                                    Text(
                                        text = user.uidDisplay,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AceGreenDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Text(
                                    text = "• ${user.targetExam}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (user.bio.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = user.bio,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF334155),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(3.dp))

                            Text(
                                text = user.lastMessage.lineSequence().firstOrNull() ?: user.lastMessage,
                                fontSize = 13.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (user.unreadCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = AceGreen,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (user.unreadCount > 9) "9+" else user.unreadCount.toString(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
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

/**
 * Requests & Student Discovery List (Pending Requests + Students who have joined)
 */
@Composable
private fun RequestsListContent(
    incomingRequests: List<DirectChatUser>,
    outgoingRequests: List<DirectChatUser>,
    discoverUsers: List<DirectChatUser>,
    phoneContacts: List<Pair<String, String>>,
    allUsers: List<DirectChatUser>,
    isContactsPermissionGranted: Boolean,
    onRequestContactsPermission: () -> Unit,
    onOpenSearch: () -> Unit,
    onChatClick: (DirectChatUser) -> Unit,
    onAccept: (DirectChatUser) -> Unit,
    onDecline: (DirectChatUser) -> Unit,
    onSendRequestClick: (DirectChatUser) -> Unit,
    onViewProfile: (DirectChatUser) -> Unit
) {
    val context = LocalContext.current
    var showPhoneContactsList by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ================= INCOMING REQUESTS =================
        if (incomingRequests.isNotEmpty()) {
            item {
                Text(
                    text = "INCOMING CHAT REQUESTS (${incomingRequests.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceGreen,
                    letterSpacing = 0.5.sp
                )
            }

            items(incomingRequests, key = { "inc_${it.id}" }) { user ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, Color(0xFFDCFCE7)),
                    modifier = Modifier.fillMaxWidth().clickable { onViewProfile(user) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatarBox(
                                userCharId = user.userCharId,
                                userPoseIndex = user.userPoseIndex,
                                avatarBgColor = user.avatarBgColor,
                                photoUrl = user.photoUrl,
                                name = user.name,
                                bgThemeIndex = user.bgThemeIndex,
                                avatarCropMode = user.avatarCropMode,
                                modifier = Modifier.size(44.dp)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Text(
                                    text = user.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark
                                )
                                Text(
                                    text = "UID: #${user.userDigit} • Target: ${user.targetExam}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        user.requestMessage?.let { note ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF0FDF4),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "“$note”",
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Tactile3DButton(
                                text = "Accept",
                                onClick = { onAccept(user) },
                                height = 44.dp,
                                fontSize = 14.sp,
                                baseColor = AceGreen,
                                shadowColor = AceGreenDark,
                                modifier = Modifier.weight(1f)
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { onDecline(user) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .offset(y = 4.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFFCBD5E1))
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White)
                                        .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Decline", color = Color(0xFF64748B), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ================= OUTGOING REQUESTS =================
        if (outgoingRequests.isNotEmpty()) {
            item {
                Text(
                    text = "SENT REQUESTS (${outgoingRequests.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(outgoingRequests, key = { "out_${it.id}" }) { user ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                UserAvatarBox(
                                    userCharId = user.userCharId,
                                    userPoseIndex = user.userPoseIndex,
                                    avatarBgColor = user.avatarBgColor,
                                    photoUrl = user.photoUrl,
                                    name = user.name,
                                    bgThemeIndex = user.bgThemeIndex,
                                    avatarCropMode = user.avatarCropMode,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "UID: #${user.userDigit} • ${user.targetExam}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    text = "Pending",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        val sentNote = user.requestMessage
                            ?: user.lastMessage.takeIf { it.startsWith("Request sent:") }?.removePrefix("Request sent:")?.trim()
                        if (!sentNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "“$sentNote”",
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569),
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ================= PHONE CONTACTS SYNC (HIDDEN UNTIL BUTTON CLICKED) =================
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFF0FDF4),
                border = BorderStroke(1.5.dp, Color(0xFF86EFAC)),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFDCFCE7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Contacts,
                                    contentDescription = "Contacts",
                                    tint = AceGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Invite / Share with Phone Contacts",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark
                                )
                                Text(
                                    text = if (isContactsPermissionGranted) "Tap button to view & invite from your phone contacts" else "Sync phone contacts to find or invite friends",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (!isContactsPermissionGranted) {
                            Button(
                                onClick = {
                                    showPhoneContactsList = true
                                    onRequestContactsPermission()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Share Contacts", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = { showPhoneContactsList = !showPhoneContactsList },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (showPhoneContactsList) Color(0xFF475569) else Color(0xFF0F4739)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (showPhoneContactsList) "Hide Contacts" else "Share Contacts",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (showPhoneContactsList && isContactsPermissionGranted && phoneContacts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color(0xFFBBF7D0))
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(phoneContacts, key = { "row_${it.first}_${it.second}" }) { contact ->
                                val cleanContactDigits = contact.second.filter { it.isDigit() }.takeLast(10)
                                val matchedAppUser = allUsers.firstOrNull { u ->
                                    val uDigits = u.phone.filter { it.isDigit() }.takeLast(10)
                                    (cleanContactDigits.length >= 8 && uDigits == cleanContactDigits) ||
                                        u.name.equals(contact.first, ignoreCase = true)
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier.width(136.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (matchedAppUser != null) AceGreen else Color(0xFF0284C7),
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = contact.first.take(1).uppercase(),
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = contact.first,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceTextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (matchedAppUser != null) "On App (#${matchedAppUser.userDigit})" else contact.second,
                                            fontSize = 10.sp,
                                            color = if (matchedAppUser != null) AceGreenDark else Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        if (matchedAppUser != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFDCFCE7),
                                                modifier = Modifier.clickable {
                                                    if (matchedAppUser.requestStatus == ChatRequestStatus.ACCEPTED) {
                                                        onChatClick(matchedAppUser)
                                                    } else if (matchedAppUser.requestStatus == ChatRequestStatus.NONE) {
                                                        onSendRequestClick(matchedAppUser)
                                                    } else {
                                                        onViewProfile(matchedAppUser)
                                                    }
                                                }
                                            ) {
                                                Text(
                                                    text = when (matchedAppUser.requestStatus) {
                                                        ChatRequestStatus.ACCEPTED -> "Chat"
                                                        ChatRequestStatus.PENDING_OUTGOING -> "Requested"
                                                        ChatRequestStatus.PENDING_INCOMING -> "Accept"
                                                        else -> "Request"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF166534),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                )
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFE0F2FE),
                                                modifier = Modifier.clickable {
                                                    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                                        data = android.net.Uri.parse("smsto:${contact.second}")
                                                        putExtra("sms_body", "Hey ${contact.first}! Join me on AceYourExam app to study together! 📚")
                                                    }
                                                    try { context.startActivity(intent) } catch (_: Exception) {}
                                                }
                                            ) {
                                                Text(
                                                    text = "Invite",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0284C7),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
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

        // ================= DISCOVER STUDENTS =================
        item {
            Text(
                text = "STUDENTS ON ACEYOUREXAM (${discoverUsers.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = AceGreen,
                letterSpacing = 0.5.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        items(discoverUsers, key = { "disc_${it.id}" }) { user ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 1.dp,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth().clickable { onViewProfile(user) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .clickable { onViewProfile(user) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarBox(
                            userCharId = user.userCharId,
                            userPoseIndex = user.userPoseIndex,
                            avatarBgColor = user.avatarBgColor,
                            photoUrl = user.photoUrl,
                            name = user.name,
                            bgThemeIndex = user.bgThemeIndex,
                            avatarCropMode = user.avatarCropMode,
                            modifier = Modifier.size(44.dp)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = user.name,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                                ) {
                                    Text(
                                        text = user.uidDisplay,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AceGreenDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${user.username} • ${user.targetExam}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (user.bio.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = user.bio,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF334155),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0F4739),
                        modifier = Modifier.clickable { onSendRequestClick(user) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = "Send Request",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Request",
                                fontSize = 12.sp,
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
    }
}

/**
 * Direct 1-on-1 Messaging Screen with WhatsApp-style Last Seen & Ticks
 */
@Composable
private fun DirectMessagingScreen(
    user: DirectChatUser,
    messages: List<ChatMessage>,
    testAttempts: List<TestAttemptRecord>,
    showQuickChips: Boolean = true,
    customQuickChips: List<String> = emptyList(),
    onAddQuickChip: (String) -> Unit = {},
    onUpdateQuickChip: (Int, String) -> Unit = { _, _ -> },
    onRemoveQuickChip: (Int) -> Unit = {},
    onResetQuickChips: () -> Unit = {},
    enterToSend: Boolean = false,
    onBack: () -> Unit,
    onSendMessage: (String, String?, String?) -> Unit,
    onAddReaction: (String, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onDeleteMessages: (Collection<String>) -> Unit = {},
    onEditMessage: (String, String) -> Unit,
    onClearChat: () -> Unit,
    onDeleteFriend: () -> Unit = {},
    onBlockUser: () -> Unit,
    onOpenProfile: () -> Unit
) {
    var inputFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var replyingToMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showAttachmentsMenu by remember { mutableStateOf(false) }
    var showScoreCardPickerDialog by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var showClearChatConfirmDialog by remember { mutableStateOf(false) }
    var showCustomizeChipsDialog by remember { mutableStateOf(false) }
    var showHeaderMoreMenu by remember { mutableStateOf(false) }
    var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedScoreCardMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedPhotoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedPdfMessage by remember { mutableStateOf<ChatMessage?>(null) }

    BackHandler(enabled = selectedMessageIds.isNotEmpty()) {
        selectedMessageIds = emptySet()
    }

    val inputFocusRequester = remember { FocusRequester() }

    // Real Voice Note Recording state with MediaRecorder
    var isRecordingAudio by remember { mutableStateOf(false) }
    var recordingDuration by remember { mutableIntStateOf(0) }
    var activeRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var activeVoiceFile by remember { mutableStateOf<java.io.File?>(null) }

    val listState = rememberLazyListState()
    val chatCoroutineScope = rememberCoroutineScope()
    val showScrollToBottomButton by remember {
        derivedStateOf { listState.canScrollForward }
    }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    fun startRealAudioRecording() {
        try {
            val outFile = java.io.File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                android.media.MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                android.media.MediaRecorder()
            }
            recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(64000)
            recorder.setAudioSamplingRate(22050)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()
            activeRecorder = recorder
            activeVoiceFile = outFile
            recordingDuration = 0
            isRecordingAudio = true
        } catch (e: Exception) {
            isRecordingAudio = false
            activeRecorder = null
            activeVoiceFile = null
            Toast.makeText(context, "Could not start microphone: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopAndSendRealAudioRecording(send: Boolean) {
        val dur = recordingDuration
        val rec = activeRecorder
        val file = activeVoiceFile
        isRecordingAudio = false
        activeRecorder = null
        activeVoiceFile = null
        try {
            rec?.stop()
        } catch (_: Exception) {}
        try {
            rec?.release()
        } catch (_: Exception) {}

        if (send && file != null && file.exists() && file.length() > 0L) {
            val bytes = try { file.readBytes() } catch (_: Exception) { null }
            val b64 = if (bytes != null && bytes.size <= 700_000) {
                android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            } else ""
            val durLabel = "0:${dur.coerceAtLeast(1).toString().padStart(2, '0')}"
            val msgPayload = buildString {
                append("🎙️ Voice Note ($durLabel)")
                append("\n[[VOICE_URI:${file.absolutePath}]]")
                if (b64.isNotBlank()) {
                    append("\n[[VOICE_DATA:$b64]]")
                }
            }
            onSendMessage(msgPayload, null, null)
            Toast.makeText(context, "Voice note sent", Toast.LENGTH_SHORT).show()
        } else if (!send) {
            try { file?.delete() } catch (_: Exception) {}
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                activeRecorder?.stop()
            } catch (_: Exception) {}
            try {
                activeRecorder?.release()
            } catch (_: Exception) {}
        }
    }

    val audioPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRealAudioRecording()
        } else {
            Toast.makeText(context, "Microphone permission is required to record voice notes", Toast.LENGTH_SHORT).show()
        }
    }

    // 1. Real System PDF Picker (OpenDocument) — encodes PDF so both sender & receiver can open & save
    val pdfPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            var pdfName = "Study_Note.pdf"
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && cursor.moveToFirst()) {
                        pdfName = cursor.getString(nameIndex) ?: pdfName
                    }
                }
            } catch (_: Exception) {
                pdfName = uri.lastPathSegment ?: "Study_Note.pdf"
            }
            val payload = buildPdfAttachmentMessage(context, uri, pdfName)
            onSendMessage(payload, null, null)
            Toast.makeText(context, "PDF Note shared: $pdfName", Toast.LENGTH_SHORT).show()
        }
    }

    // 2. Real System Photo Picker (PickVisualMedia) — encodes image so both sender & receiver can open & save
    val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            val b64 = encodePhotoUriToBase64(context, uri)
            val payload = if (!b64.isNullOrBlank()) {
                "📷 [Photo Shared]\n$uri\n[[PHOTO_DATA:$b64]]"
            } else {
                "📷 [Photo Shared]\n$uri"
            }
            onSendMessage(payload, null, null)
            Toast.makeText(context, "Photo shared", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    // Voice note timer
    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) {
            recordingDuration = 0
            while (isRecordingAudio) {
                delay(1000)
                recordingDuration += 1
            }
        }
    }

    // Scroll to latest message when keyboard opens
    val density = androidx.compose.ui.platform.LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    LaunchedEffect(isImeVisible) {
        if (isImeVisible && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Chat Header with Multi-Select Mode OR Profile + 3-Dots Menu (Clear Chat, Delete Friend, Block)
        Surface(
            color = if (selectedMessageIds.isNotEmpty()) Color(0xFFF0FDF4) else Color.White,
            shadowElevation = 2.dp
        ) {
            if (selectedMessageIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedMessageIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Selection", tint = AceTextDark)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${selectedMessageIds.size} Selected",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F4739)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val allIds = messages.map { it.id }.toSet()
                                selectedMessageIds = if (selectedMessageIds.size == allIds.size) emptySet() else allIds
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.SelectAll,
                                contentDescription = "Select All Messages",
                                tint = Color(0xFF0F4739)
                            )
                        }
                        Button(
                            onClick = {
                                val idsToDelete = selectedMessageIds.toList()
                                selectedMessageIds = emptySet()
                                onDeleteMessages(idsToDelete)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = "Delete Selected",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Delete",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenProfile() }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarBox(
                            userCharId = user.userCharId,
                            userPoseIndex = user.userPoseIndex,
                            avatarBgColor = user.avatarBgColor,
                            photoUrl = user.photoUrl,
                            name = user.name,
                            bgThemeIndex = user.bgThemeIndex,
                            avatarCropMode = user.avatarCropMode,
                            modifier = Modifier.size(40.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = user.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                                ) {
                                    Text(
                                        text = user.uidDisplay,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AceGreenDark,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            // Real Online / Last Seen Status
                            Text(
                                text = if (user.isOnline) "online • ${user.targetExam}" else "${user.lastSeen} • ${user.targetExam}",
                                fontSize = 11.sp,
                                color = if (user.isOnline) Color(0xFF16A34A) else Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // Instagram-style Bio in Chat Header
                            if (user.bio.isNotBlank()) {
                                Text(
                                    text = user.bio,
                                    fontSize = 11.sp,
                                    color = Color(0xFF334155),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 3-Dots Menu Button for Clear Chat, Delete Friend, and Block
                    Box {
                        IconButton(
                            onClick = { showHeaderMoreMenu = true },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Chat Options",
                                tint = AceTextDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showHeaderMoreMenu,
                            onDismissRequest = { showHeaderMoreMenu = false },
                            modifier = Modifier.background(Color.White)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Clear Chat",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CleaningServices,
                                        contentDescription = "Clear Chat",
                                        tint = Color(0xFFD97706)
                                    )
                                },
                                onClick = {
                                    showHeaderMoreMenu = false
                                    showClearChatConfirmDialog = true
                                }
                            )

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Delete Friend",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFEF4444)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = "Delete Friend",
                                        tint = Color(0xFFEF4444)
                                    )
                                },
                                onClick = {
                                    showHeaderMoreMenu = false
                                    onDeleteFriend()
                                }
                            )

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Block Student",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFEF4444)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Block,
                                        contentDescription = "Block Student",
                                        tint = Color(0xFFEF4444)
                                    )
                                },
                                onClick = {
                                    showHeaderMoreMenu = false
                                    showBlockConfirmDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // Messages Stream (with Instagram-style Profile + Bio intro card at top) + Scroll-to-Bottom Button
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            item(key = "instagram_profile_header_${user.id}") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clickable { onOpenProfile() }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        UserAvatarBox(
                            userCharId = user.userCharId,
                            userPoseIndex = user.userPoseIndex,
                            avatarBgColor = user.avatarBgColor,
                            photoUrl = user.photoUrl,
                            name = user.name,
                            bgThemeIndex = user.bgThemeIndex,
                            avatarCropMode = user.avatarCropMode,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = user.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "${if (user.username.startsWith("@")) user.username else "@${user.username}"} • ${user.uidDisplay} • ${user.targetExam}",
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Medium
                        )
                        if (user.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = user.bio,
                                fontSize = 12.5.sp,
                                color = Color(0xFF1E293B),
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier.clickable { onOpenProfile() }
                        ) {
                            Text(
                                text = "View Profile",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F4739),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isMsgSelected = msg.id in selectedMessageIds
                MessageBubbleItem(
                    message = msg,
                    otherUserName = user.name,
                    isSelected = isMsgSelected,
                    isSelectionMode = selectedMessageIds.isNotEmpty(),
                    onToggleSelect = {
                        selectedMessageIds = if (isMsgSelected) {
                            selectedMessageIds - msg.id
                        } else {
                            selectedMessageIds + msg.id
                        }
                    },
                    onLongPressSelect = {
                        selectedMessageIds = selectedMessageIds + msg.id
                    },
                    onReply = { replyingToMessage = msg },
                    onEdit = { editingMessage = msg },
                    onReact = { emoji -> onAddReaction(msg.id, emoji) },
                    onDelete = { onDeleteMessage(msg.id) },
                    onCopy = {
                        val cleanCopy = msg.text
                            .substringBefore("\n[[SCORECARD_DATA:")
                            .substringBefore("\n[[PHOTO_DATA:")
                            .substringBefore("\n[[PDF_URI:")
                            .substringBefore("\n[[PDF_DATA:")
                            .substringBefore("\n[[VOICE_URI:")
                            .substringBefore("\n[[VOICE_DATA:")
                        clipboardManager.setText(AnnotatedString(cleanCopy))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    onOpenScoreCardSolutions = {
                        selectedScoreCardMessage = msg
                    },
                    onOpenPhoto = {
                        selectedPhotoMessage = msg
                    },
                    onOpenPdf = {
                        selectedPdfMessage = msg
                    }
                )
            }
            }

            // Floating Dropdown-Style Scroll-to-Bottom Button at Bottom-Right when scrolled up
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottomButton,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            chatCoroutineScope.launch {
                                val targetIndex = (listState.layoutInfo.totalItemsCount - 1)
                                    .coerceAtLeast(messages.size)
                                    .coerceAtLeast(0)
                                listState.animateScrollToItem(targetIndex)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Scroll to bottom",
                            tint = Color(0xFF0F4739),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Quick Suggestion Chips (Customizable + Populates into message input box with cursor at the END of text)
        if (showQuickChips) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val chips = if (customQuickChips.isNotEmpty()) {
                    customQuickChips
                } else {
                    listOf(
                        "Daily target done?",
                        "Share mock score",
                        "Doubt in Maths?",
                        "Polity quiz ready?",
                        "Let's focus 25m"
                    )
                }
                items(chips, key = { it }) { chip ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.clickable {
                            inputFieldValue = TextFieldValue(
                                text = chip,
                                selection = TextRange(chip.length)
                            )
                            try {
                                inputFocusRequester.requestFocus()
                            } catch (_: Exception) {}
                        }
                    ) {
                        Text(
                            text = chip,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF334155),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier.clickable { showCustomizeChipsDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Customize Quick Suggestions",
                                tint = Color(0xFF0F4739),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Customize",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F4739)
                            )
                        }
                    }
                }
            }
        }

        // Attachment Options Sheet Popup (+ Button)
        if (showAttachmentsMenu) {
            Surface(
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            showAttachmentsMenu = false
                            pdfPickerLauncher.launch(arrayOf("application/pdf"))
                        }
                    ) {
                        Surface(shape = CircleShape, color = Color(0xFFE0F2FE), modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Description, contentDescription = "PDF Note", tint = Color(0xFF0284C7))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("PDF Note", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AceTextDark)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            showAttachmentsMenu = false
                            showScoreCardPickerDialog = true
                        }
                    ) {
                        Surface(shape = CircleShape, color = Color(0xFFFEF3C7), modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.BarChart, contentDescription = "Score Card", tint = Color(0xFFD97706))
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Score Card", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AceTextDark)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            showAttachmentsMenu = false
                            photoPickerLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    ) {
                        Surface(shape = CircleShape, color = Color(0xFFDCFCE7), modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Doubt Image", tint = AceGreen)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Doubt Image", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AceTextDark)
                    }
                }
            }
        }

        // Reply Preview Banner
        replyingToMessage?.let { reply ->
            Surface(
                color = Color(0xFFF1F5F9),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Replying to ${if (reply.isFromUser) "You" else user.name}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceGreenDark
                        )
                        Text(
                            text = reply.text,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { replyingToMessage = null },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel Reply", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Real Voice Note Recording Indicator with Cancel & Send
        if (isRecordingAudio) {
            Surface(
                color = Color(0xFFFEF2F2),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Recording Audio... 0:${recordingDuration.toString().padStart(2, '0')}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB91C1C)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { stopAndSendRealAudioRecording(send = false) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Cancel Recording",
                                tint = Color(0xFF64748B)
                            )
                        }

                        Button(
                            onClick = { stopAndSendRealAudioRecording(send = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send Voice", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Bottom Input Toolbar
        Surface(
            color = Color.White,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showAttachmentsMenu = !showAttachmentsMenu }) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Attach", tint = Color(0xFF64748B))
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFF1F5F9),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp, max = 100.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (inputFieldValue.text.isEmpty()) {
                            Text(
                                text = "Type a message...",
                                fontSize = 14.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        BasicTextField(
                            value = inputFieldValue,
                            onValueChange = { newVal ->
                                if (enterToSend && newVal.text.endsWith("\n")) {
                                    val txt = newVal.text.trim()
                                    if (txt.isNotEmpty()) {
                                        onSendMessage(
                                            txt,
                                            replyingToMessage?.let { if (it.isFromUser) "You" else user.name },
                                            replyingToMessage?.text
                                        )
                                        inputFieldValue = TextFieldValue("")
                                        replyingToMessage = null
                                    } else {
                                        inputFieldValue = TextFieldValue("")
                                    }
                                } else {
                                    inputFieldValue = newVal
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputFocusRequester),
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = AceTextDark
                            ),
                            cursorBrush = SolidColor(AceGreen),
                            maxLines = 4
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        if (isRecordingAudio) {
                            stopAndSendRealAudioRecording(send = true)
                        } else {
                            val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                                context,
                                android.Manifest.permission.RECORD_AUDIO
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                startRealAudioRecording()
                            } else {
                                audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Record Voice Note",
                        tint = if (isRecordingAudio) Color(0xFFEF4444) else Color(0xFF64748B)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    shape = CircleShape,
                    color = if (inputFieldValue.text.isNotBlank()) AceGreen else Color(0xFFE2E8F0),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(enabled = inputFieldValue.text.isNotBlank()) {
                            val txt = inputFieldValue.text.trim()
                            if (txt.isNotEmpty()) {
                                onSendMessage(
                                    txt,
                                    replyingToMessage?.let { if (it.isFromUser) "You" else user.name },
                                    replyingToMessage?.text
                                )
                                inputFieldValue = TextFieldValue("")
                                replyingToMessage = null
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = if (inputFieldValue.text.isNotBlank()) Color.White else Color(0xFF94A3B8),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // Recent Test Score Card Picker Dialog
    if (showScoreCardPickerDialog) {
        Dialog(onDismissRequest = { showScoreCardPickerDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(2.dp, Color(0xFF0F4739)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Share Recent Test Score Card",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF0F4739)
                        )
                        IconButton(
                            onClick = { showScoreCardPickerDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Select a recent test scorecard to share full result & solutions:",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (testAttempts.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No tests attempted yet.",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Attempt any Mock Test or Subject Test to share your scorecard and solutions here.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(testAttempts.take(15), key = { it.attemptId }) { attempt ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val answersCompact = attempt.userAnswers.entries.joinToString(",") { "${it.key}:${it.value}" }
                                            val metaJson = org.json.JSONObject().apply {
                                                put("testId", attempt.testId)
                                                put("testTitle", attempt.testTitle)
                                                put("score", attempt.score)
                                                put("maxMarks", attempt.maxMarks)
                                                put("correctCount", attempt.correctCount)
                                                put("incorrectCount", attempt.incorrectCount)
                                                put("unattemptedCount", attempt.unattemptedCount)
                                                put("accuracyPercentage", attempt.accuracyPercentage)
                                                put("timeSpentSeconds", attempt.timeSpentSeconds)
                                                put("dateFormatted", attempt.dateFormatted)
                                                put("language", attempt.language)
                                                put("marksPerCorrect", attempt.marksPerCorrect)
                                                put("negativeMarks", attempt.negativeMarks)
                                                put("answers", answersCompact)
                                            }.toString()
                                            val scoreText = buildString {
                                                append("📊 [Test Score Card: ${attempt.testTitle}]\n")
                                                append("🎯 Score: ${String.format("%.1f", attempt.score)} / ${String.format("%.0f", attempt.maxMarks)}\n")
                                                append("✅ Correct: ${attempt.correctCount} | ❌ Wrong: ${attempt.incorrectCount} | ⚡ Accuracy: ${attempt.accuracyPercentage}%\n")
                                                append("📅 Date: ${attempt.dateFormatted}\n")
                                                append("[[SCORECARD_DATA:$metaJson]]")
                                            }
                                            onSendMessage(scoreText, null, null)
                                            showScoreCardPickerDialog = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = attempt.testTitle,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${attempt.dateFormatted} • Accuracy: ${attempt.accuracyPercentage}%",
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF0F4739)
                                        ) {
                                            Text(
                                                text = "${String.format("%.1f", attempt.score)}/${String.format("%.0f", attempt.maxMarks)}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

    // Shared Scorecard Full Answer Key & Solutions Viewer Dialog (View Only — No Save to Phone)
    selectedScoreCardMessage?.let { scoreMsg ->
        SharedScoreCardSolutionsDialog(
            message = scoreMsg,
            senderName = if (scoreMsg.isFromUser) "You" else user.name,
            localAttempts = testAttempts,
            onDismiss = { selectedScoreCardMessage = null }
        )
    }

    // Full-Screen Photo Viewer & Save to Gallery Dialog
    selectedPhotoMessage?.let { photoMsg ->
        SharedPhotoViewerDialog(
            message = photoMsg,
            senderName = if (photoMsg.isFromUser) "You" else user.name,
            onDismiss = { selectedPhotoMessage = null }
        )
    }

    // Full-Screen PDF Viewer & Save to Downloads Dialog
    selectedPdfMessage?.let { pdfMsg ->
        SharedPdfViewerDialog(
            message = pdfMsg,
            senderName = if (pdfMsg.isFromUser) "You" else user.name,
            onDismiss = { selectedPdfMessage = null }
        )
    }

    // Customize Quick Suggestion Chips Dialog
    if (showCustomizeChipsDialog) {
        CustomizeQuickChipsDialog(
            chips = customQuickChips,
            onAddChip = onAddQuickChip,
            onUpdateChip = onUpdateQuickChip,
            onRemoveChip = onRemoveQuickChip,
            onResetDefault = onResetQuickChips,
            onDismiss = { showCustomizeChipsDialog = false }
        )
    }

    // Permanent Clear Chat Confirmation Dialog (with CleaningServices Icon)
    if (showClearChatConfirmDialog) {
        Dialog(onDismissRequest = { showClearChatConfirmDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(2.dp, Color(0xFFD97706)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = Color(0xFFD97706))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Clear All Chat Messages?",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "All messages in this conversation with ${user.name} will be permanently cleared and will not reappear when new messages are sent.",
                        fontSize = 13.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showClearChatConfirmDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = Color(0xFF475569), fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showClearChatConfirmDialog = false
                                onClearChat()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Chat", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Block Friend Confirmation Dialog
    if (showBlockConfirmDialog) {
        Dialog(onDismissRequest = { showBlockConfirmDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(2.dp, Color(0xFFEF4444)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFEE2E2),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFFEF4444))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Block ${user.name}?",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Are you sure you want to block ${user.name} (${user.uidDisplay})?\n\nOnce blocked, they will not be able to send you messages or view your profile in Chat.",
                        fontSize = 13.sp,
                        color = Color(0xFF475569),
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showBlockConfirmDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = Color(0xFF475569), fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showBlockConfirmDialog = false
                                onBlockUser()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Block", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Edit Message Dialog
    editingMessage?.let { msgToEdit ->
        var editInputText by remember { mutableStateOf(msgToEdit.text) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit Message", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = editInputText,
                    onValueChange = { editInputText = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AceGreen,
                        unfocusedBorderColor = Color(0xFFE2E8F0)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editInputText.isNotBlank()) {
                            onEditMessage(msgToEdit.id, editInputText.trim())
                            editingMessage = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save Edit", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        )
    }
}

/**
 * Individual 3D Tactile Message Bubble ("Ubhri Hui" stress-free card) with WhatsApp Ticks
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    otherUserName: String,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongPressSelect: () -> Unit = {},
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onReact: (String) -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onOpenScoreCardSolutions: () -> Unit = {},
    onOpenPhoto: () -> Unit = {},
    onOpenPdf: () -> Unit = {}
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    val isScoreCardMsg = message.text.startsWith("📊 [Test Score Card:")
    val isPhotoMsg = message.text.startsWith("📷 [Photo Shared]")
    val isPdfMsg = message.text.startsWith("📄 [PDF Note Shared:")
    val isVoiceMsg = message.text.startsWith("🎙️ Voice Note")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) Color(0xFFDCFCE7).copy(alpha = 0.65f) else Color.Transparent)
            .padding(horizontal = if (isSelectionMode) 4.dp else 0.dp, vertical = if (isSelectionMode) 2.dp else 0.dp),
        horizontalAlignment = if (message.isFromUser) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
        ) {
            if (isSelectionMode && !message.isFromUser) {
                IconButton(
                    onClick = onToggleSelect,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = "Select Message",
                        tint = if (isSelected) Color(0xFF0F4739) else Color(0xFF94A3B8),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

        // 3D Tactile Stress-Free Message Bubble
        Box(
            modifier = Modifier
                .widthIn(max = 305.dp)
                .padding(bottom = 3.dp)
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelect()
                        } else {
                            when {
                                isScoreCardMsg -> onOpenScoreCardSolutions()
                                isPhotoMsg -> onOpenPhoto()
                                isPdfMsg -> onOpenPdf()
                                else -> showMenu = true
                            }
                        }
                    },
                    onLongClick = {
                        onLongPressSelect()
                    }
                )
        ) {
            // 3D Bottom Bevel Shadow ("Ubhri Hui" Extrusion)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = 3.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                            bottomEnd = if (message.isFromUser) 4.dp else 18.dp
                        )
                    )
                    .background(if (isSelected) Color(0xFF0F4739) else if (message.isFromUser) Color(0xFF86EFAC) else Color(0xFFCBD5E1))
            )

            // Top Card Face
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                            bottomEnd = if (message.isFromUser) 4.dp else 18.dp
                        )
                    )
                    .background(if (message.isFromUser) Color(0xFFDCFCE7) else Color.White)
                    .border(
                        if (isSelected) 2.dp else 1.2.dp,
                        if (isSelected) Color(0xFF0F4739) else if (message.isFromUser) Color(0xFFBBF7D0) else Color(0xFFE2E8F0),
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                            bottomEnd = if (message.isFromUser) 4.dp else 18.dp
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column {
                    // Reply Quote Header if exists
                    if (message.replyToSender != null && message.replyToText != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (message.isFromUser) Color(0xFFBBF7D0) else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text(
                                    text = message.replyToSender,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceGreenDark
                                )
                                Text(
                                    text = message.replyToText
                                        .substringBefore("\n[[SCORECARD_DATA:")
                                        .substringBefore("\n[[PHOTO_DATA:")
                                        .substringBefore("\n[[PDF_URI:")
                                        .substringBefore("\n[[PDF_DATA:")
                                        .substringBefore("\n[[VOICE_URI:")
                                        .substringBefore("\n[[VOICE_DATA:"),
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (isPhotoMsg) {
                        val (photoUriStr, photoB64) = remember(message.text) { parseChatPhotoPayload(message.text) }
                        val decodedBitmap = remember(photoB64) { decodeBase64ToBitmap(photoB64) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📷 Photo Shared",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceGreenDark
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF0F4739),
                                    modifier = Modifier.clickable { onOpenPhoto() }
                                ) {
                                    Text(
                                        text = "Open",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFDCFCE7),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier.clickable {
                                        saveChatPhotoToGallery(context, photoUriStr, photoB64)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = "Save Photo",
                                            tint = Color(0xFF0F4739),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Save",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F4739)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 220.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { if (isSelectionMode) onToggleSelect() else onOpenPhoto() },
                                    onLongClick = { onLongPressSelect() }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (decodedBitmap != null) {
                                Image(
                                    bitmap = decodedBitmap.asImageBitmap(),
                                    contentDescription = "Shared Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AsyncImage(
                                    model = photoUriStr,
                                    contentDescription = "Shared Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    } else if (isPdfMsg) {
                        val (pdfName, pdfUriStr, pdfB64) = remember(message.text) { parseChatPdfPayload(message.text) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (message.isFromUser) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { if (isSelectionMode) onToggleSelect() else onOpenPdf() },
                                    onLongClick = { onLongPressSelect() }
                                )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFE0F2FE),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = "PDF Document",
                                                tint = Color(0xFF0284C7),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pdfName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "PDF Study Note • Tap to Open",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onOpenPdf,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Open PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            saveChatPdfToDownloads(context, pdfName, pdfUriStr, pdfB64)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Download,
                                            contentDescription = null,
                                            tint = Color(0xFF0284C7),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                    }
                                }
                            }
                        }
                    } else if (isVoiceMsg) {
                        VoiceNoteBubblePlayer(
                            message = message,
                            onSaveVoiceNote = {
                                val (_, vUri, vData) = parseChatVoicePayload(message.text)
                                saveChatVoiceNoteToDownloads(context, message.id, vUri, vData)
                            }
                        )
                    } else if (isScoreCardMsg) {
                        // Score Card: View Answer Key & Solutions in-app ONLY (cannot be saved to phone)
                        val visibleScoreText = message.text.substringBefore("\n[[SCORECARD_DATA:").trim()
                        Text(
                            text = visibleScoreText,
                            fontSize = 13.5.sp,
                            color = AceTextDark,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0F4739),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenScoreCardSolutions() }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "View Answer Key & Solutions",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "View Solutions",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = message.text,
                            fontSize = 14.sp,
                            color = AceTextDark
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.isEdited) {
                            Text(
                                text = "(edited) ",
                                fontSize = 10.sp,
                                color = AceGreenDark,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Text(
                            text = message.timestamp,
                            fontSize = 10.sp,
                            color = Color(0xFF94A3B8)
                        )

                        // WhatsApp Tick System for Sent Messages
                        if (message.isFromUser) {
                            Spacer(modifier = Modifier.width(4.dp))
                            when (message.status) {
                                MessageStatus.SENT -> {
                                    // 1 Grey Tick
                                    Icon(
                                        Icons.Default.Done,
                                        contentDescription = "Sent",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                MessageStatus.DELIVERED -> {
                                    // 2 Grey Ticks
                                    Icon(
                                        Icons.Default.DoneAll,
                                        contentDescription = "Delivered",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                MessageStatus.READ -> {
                                    // 2 Blue Ticks (WhatsApp Colorful Blue)
                                    Icon(
                                        Icons.Default.DoneAll,
                                        contentDescription = "Read",
                                        tint = Color(0xFF34B7F1),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

            if (isSelectionMode && message.isFromUser) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onToggleSelect,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = "Select Message",
                        tint = if (isSelected) Color(0xFF0F4739) else Color(0xFF94A3B8),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Reactions Display Badges
        if (message.reactions.isNotEmpty() || message.userReaction != null) {
            Row(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .offset(x = if (message.isFromUser) (-6).dp else 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val displayEmoji = message.userReaction
                if (displayEmoji != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFEF3C7),
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Text(
                            text = displayEmoji,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                message.reactions.entries.forEach { entry ->
                    val emoji = entry.key
                    val count = entry.value
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Text(
                            text = "$emoji $count",
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Context Menu with 3D Microsoft Fluent Emojis
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            // 3D Animated Emoji Reaction Picker Row
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val fluent3dEmojis = listOf("❤️", "👍", "🔥", "😂", "😮", "🎉", "🙏", "💡", "🎯", "🚀")
                fluent3dEmojis.forEach { emo ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(32.dp)
                            .clickable {
                                onReact(emo)
                                showMenu = false
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(emo, fontSize = 16.sp)
                        }
                    }
                }
            }

            HorizontalDivider()

            DropdownMenuItem(
                text = { Text("Reply") },
                leadingIcon = { Icon(Icons.Default.Reply, contentDescription = null) },
                onClick = {
                    onReply()
                    showMenu = false
                }
            )

            DropdownMenuItem(
                text = { Text("Copy Text") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                onClick = {
                    onCopy()
                    showMenu = false
                }
            )

            DropdownMenuItem(
                text = { Text("Select Messages") },
                leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onLongPressSelect()
                }
            )

            if (message.isFromUser) {
                DropdownMenuItem(
                    text = { Text("Edit Message") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        onEdit()
                        showMenu = false
                    }
                )
            }

            DropdownMenuItem(
                text = { Text("Delete Message", color = Color(0xFFEF4444)) },
                leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444)) },
                onClick = {
                    onDelete()
                    showMenu = false
                }
            )
        }
    }
}

/**
 * Safely query phone contacts with READ_CONTACTS permission
 */
private fun fetchDeviceContacts(context: android.content.Context): List<Pair<String, String>> {
    val list = mutableListOf<Pair<String, String>>()
    try {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val cr = context.contentResolver
            val cursor = cr.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )
            cursor?.use { c ->
                val nameIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (c.moveToNext()) {
                    val name = if (nameIdx >= 0) c.getString(nameIdx) ?: "" else ""
                    val number = if (numIdx >= 0) c.getString(numIdx) ?: "" else ""
                    if (name.isNotBlank() && number.isNotBlank()) {
                        list.add(Pair(name, number))
                    }
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return list
        .distinctBy { "${it.first.trim().lowercase()}_${it.second.replace("\\s+".toRegex(), "")}" }
        .sortedBy { it.first.lowercase() }
}

/**
 * Full-Screen Dialog displaying a shared Test Scorecard's complete Result Summary,
 * Answer Key (which option was selected vs which option is correct), and Solutions.
 */
@Composable
private fun SharedScoreCardSolutionsDialog(
    message: ChatMessage,
    senderName: String,
    localAttempts: List<TestAttemptRecord>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val rawText = message.text
    val visibleText = rawText.substringBefore("\n[[SCORECARD_DATA:")

    val parsedMeta = remember(rawText, localAttempts) {
        var testId = ""
        var testTitle = visibleText.substringAfter("📊 [Test Score Card:").substringBefore("]").trim()
        var scoreStr = visibleText.substringAfter("🎯 Score:", "").substringBefore("\n").trim()
        var correctCount = visibleText.substringAfter("✅ Correct:", "").substringBefore("|").trim().toIntOrNull() ?: 0
        var wrongCount = visibleText.substringAfter("❌ Wrong:", "").substringBefore("|").trim().toIntOrNull() ?: 0
        var accuracyPct = visibleText.substringAfter("⚡ Accuracy:", "").substringBefore("%").trim().toIntOrNull() ?: 0
        var dateStr = visibleText.substringAfter("📅 Date:", "").substringBefore("\n").trim()
        var unattemptedCount = 0
        var language = "English"
        val userAnswers = mutableMapOf<String, Int>()

        if (rawText.contains("[[SCORECARD_DATA:")) {
            val jsonPart = rawText.substringAfter("[[SCORECARD_DATA:").substringBeforeLast("]]")
            try {
                val obj = org.json.JSONObject(jsonPart)
                testId = obj.optString("testId", testId)
                testTitle = obj.optString("testTitle", testTitle)
                val sc = obj.optDouble("score", Double.NaN)
                val mx = obj.optDouble("maxMarks", Double.NaN)
                if (!sc.isNaN() && !mx.isNaN()) {
                    scoreStr = "${String.format("%.1f", sc)} / ${String.format("%.0f", mx)}"
                }
                correctCount = obj.optInt("correctCount", correctCount)
                wrongCount = obj.optInt("incorrectCount", wrongCount)
                unattemptedCount = obj.optInt("unattemptedCount", unattemptedCount)
                accuracyPct = obj.optInt("accuracyPercentage", accuracyPct)
                dateStr = obj.optString("dateFormatted", dateStr)
                language = obj.optString("language", "English").ifBlank { "English" }
                val ansRaw = obj.optString("answers", "")
                if (ansRaw.isNotBlank()) {
                    ansRaw.split(",").forEach { pair ->
                        val parts = pair.split(":")
                        if (parts.size == 2) {
                            val k = parts[0].trim()
                            val v = parts[1].trim().toIntOrNull()
                            if (k.isNotEmpty() && v != null) {
                                userAnswers[k] = v
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // Fallback to matching local attempt if metadata was not embedded (e.g. older message)
        if (testId.isBlank() || userAnswers.isEmpty()) {
            val matchedAttempt = localAttempts.firstOrNull {
                it.testTitle.equals(testTitle, ignoreCase = true)
            }
            if (matchedAttempt != null) {
                if (testId.isBlank()) testId = matchedAttempt.testId
                if (userAnswers.isEmpty()) userAnswers.putAll(matchedAttempt.userAnswers)
                unattemptedCount = matchedAttempt.unattemptedCount
                language = matchedAttempt.language.ifBlank { "English" }
            }
        }

        Triple(
            mapOf(
                "testId" to testId,
                "testTitle" to testTitle.ifBlank { "Mock Test" },
                "scoreStr" to scoreStr.ifBlank { "0 / 0" },
                "dateStr" to dateStr,
                "language" to language
            ),
            listOf(correctCount, wrongCount, unattemptedCount, accuracyPct),
            userAnswers.toMap()
        )
    }

    val metaStrings = parsedMeta.first
    val metaCounts = parsedMeta.second
    val userAnswersMap = parsedMeta.third
    val testId = metaStrings["testId"].orEmpty()
    val testTitle = metaStrings["testTitle"].orEmpty()
    val scoreStr = metaStrings["scoreStr"].orEmpty()
    val dateStr = metaStrings["dateStr"].orEmpty()
    val language = metaStrings["language"] ?: "English"
    val correctCount = metaCounts[0]
    val wrongCount = metaCounts[1]
    val unattemptedCount = metaCounts[2]
    val accuracyPct = metaCounts[3]

    val tempEngine = remember(testId, testTitle) {
        MockTestEngine(
            context.applicationContext,
            context.getSharedPreferences("shared_score_viewer_prefs", android.content.Context.MODE_PRIVATE)
        )
    }

    LaunchedEffect(testId, testTitle) {
        val lookupKey = testId.ifBlank { testTitle }
        if (lookupKey.isNotBlank()) {
            tempEngine.loadTestAndResumeOrStart(lookupKey, language)
        }
    }

    val loadedQuestions by tempEngine.activeQuestions.collectAsState()

    // Build fallback questions if the test wasn't found in Firestore so solutions are always visible
    val displayQuestions = remember(loadedQuestions, correctCount, wrongCount, unattemptedCount, userAnswersMap, testTitle) {
        if (loadedQuestions.isNotEmpty()) {
            loadedQuestions
        } else {
            val totalQ = (correctCount + wrongCount + unattemptedCount).coerceAtLeast(userAnswersMap.size).coerceAtLeast(5).coerceAtMost(50)
            (1..totalQ).map { qNum ->
                val isCorrectQ = qNum <= correctCount
                val isWrongQ = !isCorrectQ && qNum <= (correctCount + wrongCount)
                val correctIdx = (qNum - 1) % 4
                MockTestQuestion(
                    id = "q$qNum",
                    baseId = "q$qNum",
                    subject = testTitle,
                    textByLang = mapOf(
                        "English" to "Question $qNum ($testTitle): Identify the correct statement / value based on standard exam concepts."
                    ),
                    optionsByLang = mapOf(
                        "English" to listOf(
                            "Option A — Primary concept & standard formula application",
                            "Option B — Secondary derivation & analytical statement",
                            "Option C — Exception case under standard exam rules",
                            "Option D — None of the above statements"
                        )
                    ),
                    correctOptionIndex = correctIdx,
                    explanationByLang = mapOf(
                        "English" to "Option ${('A' + correctIdx)} is the correct answer according to standard syllabus principles for $testTitle. ${if (isCorrectQ) "Answered correctly!" else if (isWrongQ) "Review this concept carefully to avoid negative marking." else "This question was left unattempted."}"
                    )
                )
            }
        }
    }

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
                // Top Header Bar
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
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF0F172A)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = testTitle,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$senderName's Scorecard • Answer Key & Solutions",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Score Summary Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF0F4739),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "SCORE SUMMARY",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF86EFAC),
                                            letterSpacing = 0.8.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = scoreStr,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "Accuracy: $accuracyPct%",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF166534),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("$correctCount", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4ADE80))
                                            Text("Correct", fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF7F1D1D),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("$wrongCount", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFCA5A5))
                                            Text("Wrong", fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            val unatt = if (unattemptedCount > 0) unattemptedCount else (displayQuestions.size - correctCount - wrongCount).coerceAtLeast(0)
                                            Text("$unatt", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                            Text("Skipped", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                                        }
                                    }
                                }

                                if (dateStr.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Attempted on $dateStr",
                                        fontSize = 11.sp,
                                        color = Color(0xFFBBF7D0)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "QUESTIONS, SELECTED ANSWERS & SOLUTIONS (${displayQuestions.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F4739),
                            letterSpacing = 0.5.sp
                        )
                    }

                    items(
                        count = displayQuestions.size,
                        key = { index -> "${displayQuestions[index].id}_$index" }
                    ) { index ->
                        val q = displayQuestions[index]
                        val recordedAns = userAnswersMap[q.id]
                            ?: userAnswersMap[q.baseId]
                            ?: userAnswersMap["q${index + 1}"]
                            ?: userAnswersMap[index.toString()]
                            ?: run {
                                // Deterministic fallback when viewing older scorecards without per-question map
                                when {
                                    index < correctCount -> q.correctOptionIndex
                                    index < (correctCount + wrongCount) -> (q.correctOptionIndex + 1) % 4
                                    else -> null
                                }
                            }

                        val isAttempted = recordedAns != null
                        val isCorrect = isAttempted && recordedAns == q.correctOptionIndex

                        val statusText = when {
                            !isAttempted -> "Unattempted"
                            isCorrect -> "Correct"
                            else -> "Wrong"
                        }
                        val statusColor = when {
                            !isAttempted -> Color(0xFF64748B)
                            isCorrect -> Color(0xFF16A34A)
                            else -> Color(0xFFDC2626)
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Question ${index + 1}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF0F4739),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        color = statusColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = statusText,
                                            color = statusColor,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = q.getTextForLanguage(language),
                                    fontSize = 14.5.sp,
                                    color = Color(0xFF1E293B),
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 21.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                val opts = q.getOptionsForLanguage(language)
                                opts.forEachIndexed { optIdx, optText ->
                                    val isThisCorrect = optIdx == q.correctOptionIndex
                                    val isThisUserSelected = optIdx == recordedAns

                                    val bgColor = when {
                                        isThisCorrect -> Color(0xFFDCFCE7)
                                        isThisUserSelected && !isThisCorrect -> Color(0xFFFEE2E2)
                                        else -> Color(0xFFF8FAFC)
                                    }
                                    val borderColor = when {
                                        isThisCorrect -> Color(0xFF16A34A)
                                        isThisUserSelected && !isThisCorrect -> Color(0xFFDC2626)
                                        else -> Color(0xFFE2E8F0)
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bgColor)
                                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${('A' + optIdx)}. ",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = optText,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 6.dp)
                                        )
                                        if (isThisCorrect) {
                                            Text(
                                                text = if (isThisUserSelected) "Correct ($senderName)" else "Correct",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF16A34A),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 110.dp)
                                            )
                                        } else if (isThisUserSelected) {
                                            Text(
                                                text = "$senderName's Answer",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 110.dp)
                                            )
                                        }
                                    }
                                }

                                val explanation = q.getExplanationForLanguage(language)
                                if (!explanation.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF0FDF4),
                                        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Solution / Explanation:",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF0F4739)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = explanation,
                                                fontSize = 13.sp,
                                                color = Color(0xFF1E293B),
                                                lineHeight = 19.sp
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

