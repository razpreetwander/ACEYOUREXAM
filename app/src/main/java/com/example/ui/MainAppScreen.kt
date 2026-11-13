package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.*
import com.example.features.home.HomeScreenFeature
import com.example.features.focus.FocusScreenFeature
import com.example.features.world.WorldScreenFeature
import com.example.features.chat.ChatScreenFeature
import com.example.features.you.YouScreenFeature
import com.example.features.mocktest.MockTestScreenFeature
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.util.NotificationHelper

enum class ScreenRoute {
    SPLASH,
    SIGN_IN,
    ENTER_PASSKEY_LOGIN,
    ONBOARDING,
    MAIN,
    WIDGETS_HUB,
    MOCK_TEST,
    EXAM_TESTS_LIST,
    ATTEMPTED_TESTS,
    NOTICE_BOARD,
    VIDEO_SESSIONS,
    SUPPORT,
    FAQS,
    FOLLOW_US,
    ALL_SUBJECTS,
    SET_TARGET,
    USER_PROFILE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    repository: AppRepository,
    initialDestination: String? = null
) {
    val context = LocalContext.current
    remember(context) {
        com.example.util.GoogleAuthHelper.initSession(context)
        true
    }

    // Start at SPLASH screen (saved across backgrounding/recreation so minimizing never resets route)
    var currentRoute by rememberSaveable {
        mutableStateOf(ScreenRoute.SPLASH)
    }
    val routeBackStack = remember { mutableStateListOf<ScreenRoute>() }

    val isHomeCatalogReady by repository.isHomeCatalogReady.collectAsState()
    val accessControlState by repository.accessControlState.collectAsState()
    val onboardingCompleted by repository.onboardingCompleted.collectAsState()
    val isGuest by repository.isGuestMode.collectAsState()

    // Keep SplashScreen 100% isolated so heavy Main Screen state & composables are never composed underneath SplashScreen
    if (currentRoute == ScreenRoute.SPLASH) {
        SplashScreen(
            isCatalogReady = isHomeCatalogReady,
            onSplashFinished = {
                routeBackStack.clear()
                if (accessControlState.isBlockedFromApp()) {
                    com.example.util.GoogleAuthHelper.forceSignOutPreservingBlockState(context, repository)
                    currentRoute = ScreenRoute.SIGN_IN
                } else if (!onboardingCompleted && !com.example.util.GoogleAuthHelper.isLoggedIn) {
                    currentRoute = ScreenRoute.SIGN_IN
                } else if (!com.example.util.GoogleAuthHelper.isLoggedIn && isGuest) {
                    currentRoute = ScreenRoute.SIGN_IN
                } else {
                    currentRoute = ScreenRoute.MAIN
                }
            }
        )
        return
    }

    var isDrawerOpen by remember { mutableStateOf(false) }
    val currentUser by com.example.util.GoogleAuthHelper.currentUserState.collectAsState()
    val isPasskeyVerified by repository.isPasskeyVerified.collectAsState()
    val hasPasskey = repository.hasPasskey()

    val navigateTo: (ScreenRoute) -> Unit = { targetRoute ->
        if (targetRoute != currentRoute) {
            if (currentRoute != ScreenRoute.SPLASH &&
                currentRoute != ScreenRoute.SIGN_IN &&
                currentRoute != ScreenRoute.ENTER_PASSKEY_LOGIN
            ) {
                routeBackStack.add(currentRoute)
            }
            currentRoute = targetRoute
        }
    }

    val navigateBack: () -> Unit = {
        if (routeBackStack.isNotEmpty()) {
            currentRoute = routeBackStack.removeAt(routeBackStack.lastIndex)
        } else {
            currentRoute = ScreenRoute.MAIN
        }
    }

    // Only navigate to SIGN_IN when the user EXPLICITLY clicks "Logout" (never on network timeouts or route changes)
    val explicitLogoutCounter by com.example.util.GoogleAuthHelper.explicitLogoutCounter.collectAsState()
    var lastHandledLogoutCount by rememberSaveable { mutableStateOf(explicitLogoutCounter) }
    LaunchedEffect(explicitLogoutCounter) {
        if (explicitLogoutCounter > lastHandledLogoutCount) {
            lastHandledLogoutCount = explicitLogoutCounter
            isDrawerOpen = false
            routeBackStack.clear()
            currentRoute = ScreenRoute.SIGN_IN
        }
    }

    val signedInEmail by com.example.util.GoogleAuthHelper.signedInEmailState.collectAsState()

    var currentTab by rememberSaveable {
        mutableStateOf(
            if (initialDestination == "focus") AppTab.FOCUS else AppTab.HOME
        )
    }
    var activeTestId by rememberSaveable { mutableStateOf("UPSC Prelims Mock 2026") }
    var activeExamName by rememberSaveable { mutableStateOf("UPSC") }
    var activeExamIcon by rememberSaveable { mutableStateOf("upsc") }
    var activeProfileUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeChatUserIdFromProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var isDirectChatOpen by rememberSaveable { mutableStateOf(false) }
    var isSubjectModeActive by rememberSaveable { mutableStateOf(false) }
    var showStreakCalendarDialog by remember { mutableStateOf(false) }

    // Drawer item dialogs state
    var showLessonReminderDialog by remember { mutableStateOf(false) }
    var showRateAppDialog by remember { mutableStateOf(false) }
    var showShareFeedbackDialog by remember { mutableStateOf(false) }
    var showNotificationSettingsDialog by remember { mutableStateOf(false) }
    var showLegalDialogType by remember { mutableStateOf<String?>(null) }

    val userHandle by repository.userHandle.collectAsState()
    var showAdminBlockDialog by remember { mutableStateOf(false) }

    // Suppress all chat notifications while attempting a Mock Test
    LaunchedEffect(currentRoute) {
        repository.setIsTakingTest(currentRoute == ScreenRoute.MOCK_TEST)
    }

    // Pillar 1: Observe Lifecycle.Event.ON_RESUME to trigger a debounced, silent background metadata check (at most once every 60s)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                repository.triggerSilentMetadataCheckOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Periodic foreground online heartbeat every 60s ONLY while the app is actively in the foreground
    val isAppForeground by repository.isAppInForeground.collectAsState()
    LaunchedEffect(currentRoute, isGuest, isAppForeground) {
        if (isAppForeground && (currentRoute == ScreenRoute.MAIN || currentRoute == ScreenRoute.MOCK_TEST)) {
            repository.setUserOnlineStatus(true)
            while (repository.isAppInForeground.value) {
                kotlinx.coroutines.delay(60_000L)
                if (repository.isAppInForeground.value) {
                    repository.setUserOnlineStatus(true)
                }
            }
        }
    }

    // Start listening to access control in real-time ONLY when a user is actively logged in
    LaunchedEffect(signedInEmail, currentUser, isGuest) {
        val isActivelyLoggedIn = !isGuest || com.example.util.GoogleAuthHelper.isLoggedIn || currentUser != null
        if (isActivelyLoggedIn) {
            val email = signedInEmail ?: currentUser?.email ?: ""
            if (email.isNotBlank()) {
                repository.startUserAccessControlRealtimeListener(rawEmail = email, rawUid = "")
            } else if (!isGuest) {
                repository.startUserAccessControlRealtimeListener(
                    rawEmail = repository.resolveCurrentEmailKey(),
                    rawUid = repository.getEffectiveUserId()
                )
            }
        }
    }

    // Immediate real-time Auto-Logout ONLY when a verified Admin server response Deletes, Permanently Bans, or Temp-Blocks the user
    LaunchedEffect(
        accessControlState.isDeleted,
        accessControlState.isBanned,
        accessControlState.isTempBlocked,
        accessControlState.suspensionUntilMillis
    ) {
        if (accessControlState.isBlockedFromApp()) {
            showAdminBlockDialog = true
            isDrawerOpen = false
            routeBackStack.clear()
            com.example.util.GoogleAuthHelper.forceSignOutPreservingBlockState(context, repository)
            if (currentRoute != ScreenRoute.SIGN_IN && currentRoute != ScreenRoute.SPLASH) {
                currentRoute = ScreenRoute.SIGN_IN
            }
        } else {
            showAdminBlockDialog = false
        }
    }

    val userStreak by repository.userStreak.collectAsState()
    val streakProtectorCount by repository.streakProtectorCount.collectAsState()
    val userDiamonds by repository.userDiamonds.collectAsState()
    val reminderActive by repository.reminderActive.collectAsState()
    val reminderHour by repository.reminderHour.collectAsState()
    val reminderMinute by repository.reminderMinute.collectAsState()
    var setTargetInitialTab by remember { mutableStateOf(0) }

    val launchTestWithRewardAd: (String) -> Unit = { testTitle ->
        if (accessControlState.isRestricted || !accessControlState.canAttemptExams) {
            val reason = accessControlState.restrictedReason ?: "Policy restriction applied by Admin."
            android.widget.Toast.makeText(
                context,
                "Your account is restricted by Admin from attempting exams. ($reason)",
                android.widget.Toast.LENGTH_LONG
            ).show()
        } else if (testTitle.contains("#view_result")) {
            // Viewing already submitted result does not require a rewarded ad
            activeTestId = testTitle
            navigateTo(ScreenRoute.MOCK_TEST)
        } else {
            val activity = context as? android.app.Activity
            if (activity != null) {
                com.example.util.UnityAdManager.showRewardedAdToStartTest(activity) {
                    activeTestId = testTitle
                    navigateTo(ScreenRoute.MOCK_TEST)
                }
            } else {
                activeTestId = testTitle
                navigateTo(ScreenRoute.MOCK_TEST)
            }
        }
    }

    // Startup Permissions launcher (Notifications) — requested only after Splash & Auth complete
    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.POST_NOTIFICATIONS] == true) {
            NotificationHelper.sendNotification(
                context,
                "🎉 Notifications Activated!",
                "You'll receive daily study alerts and friend streak updates."
            )
        }
    }

    var hasCheckedPermissions by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(currentRoute) {
        if (currentRoute == ScreenRoute.MAIN && !hasCheckedPermissions) {
            hasCheckedPermissions = true
            NotificationHelper.initChannels(context)
            val permsNeeded = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permsNeeded.add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (permsNeeded.isNotEmpty()) {
                startupPermissionsLauncher.launch(permsNeeded.toTypedArray())
            }
        }
    }

    // Determine whether we are on an auth/onboarding screen so MAIN is only composed after login/onboarding
    val isAuthRoute = currentRoute == ScreenRoute.SIGN_IN ||
        currentRoute == ScreenRoute.ENTER_PASSKEY_LOGIN ||
        currentRoute == ScreenRoute.ONBOARDING

    if (isAuthRoute) {
        when (currentRoute) {
            ScreenRoute.ENTER_PASSKEY_LOGIN -> {
                PasskeyUnlockScreen(
                    repository = repository,
                    onUnlockSuccess = {
                        routeBackStack.clear()
                        currentRoute = ScreenRoute.MAIN
                    },
                    onSwitchAccount = {
                        routeBackStack.clear()
                        currentRoute = ScreenRoute.SIGN_IN
                    }
                )
            }

            ScreenRoute.SIGN_IN -> {
                SignInScreen(
                    repository = repository,
                    onSignInSuccess = {
                        routeBackStack.clear()
                        if (repository.onboardingCompleted.value) {
                            currentRoute = ScreenRoute.MAIN
                        } else {
                            currentRoute = ScreenRoute.ONBOARDING
                        }
                    },
                    onNavigateToOnboarding = {
                        navigateTo(ScreenRoute.ONBOARDING)
                    }
                )
            }

            ScreenRoute.ONBOARDING -> {
                OnboardingFlow(
                    repository = repository,
                    onOnboardingComplete = {
                        repository.setIsGuestMode(false)
                        repository.setOnboardingCompleted(true)
                        routeBackStack.clear()
                        currentRoute = ScreenRoute.MAIN
                    },
                    onContactSupport = {
                        navigateTo(ScreenRoute.SUPPORT)
                    },
                    onBackToSignIn = {
                        currentRoute = ScreenRoute.SIGN_IN
                    }
                )
            }

            else -> {}
        }
    } else {
        // Keep MAIN composed at the base layer so scroll state & tabs are preserved and zero re-mount lag occurs
        Box(modifier = Modifier.fillMaxSize()) {
            // Base layer: MAIN screen + custom slide-in/slide-out Three-Lines Drawer
            Box(modifier = Modifier.fillMaxSize()) {
                if (currentRoute == ScreenRoute.MAIN && currentTab != AppTab.HOME && !isDrawerOpen) {
                    BackHandler {
                        currentTab = AppTab.HOME
                    }
                }

                Scaffold(
                    topBar = {
                        if (currentTab != AppTab.CHAT && currentTab != AppTab.WORLD && currentTab != AppTab.YOU) {
                            TopAppBarHeader(
                                streakCount = userStreak,
                                protectorCount = streakProtectorCount,
                                diamondCount = userDiamonds,
                                isFriendsTab = false,
                                onStreakClick = {
                                    showStreakCalendarDialog = true
                                },
                                onMenuClick = {
                                    isDrawerOpen = true
                                },
                                onNotificationClick = {
                                    showNotificationSettingsDialog = true
                                },
                                onAddFriendClick = {
                                    currentTab = AppTab.CHAT
                                },
                                onTargetClick = {
                                    setTargetInitialTab = 0
                                    navigateTo(ScreenRoute.SET_TARGET)
                                }
                            )
                        }
                    },
                    bottomBar = {
                        if (currentTab != AppTab.CHAT || !isDirectChatOpen) {
                            BottomNavBar(
                                currentTab = currentTab,
                                onTabSelected = {
                                    currentTab = it
                                    isDirectChatOpen = false
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        when (currentTab) {
                            AppTab.HOME -> {
                                HomeScreenFeature(
                                    repository = repository,
                                    onExamClick = { exam ->
                                        activeExamName = exam.name
                                        activeExamIcon = exam.iconType
                                        isSubjectModeActive = false
                                        navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                    },
                                    onSubjectClick = { subject ->
                                        activeExamName = subject.name
                                        activeExamIcon = subject.iconType
                                        isSubjectModeActive = true
                                        navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                    },
                                    onFeatureClick = { feature ->
                                        if (feature.startsWith("http://") || feature.startsWith("https://")) {
                                            try {
                                                val intent = android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(feature)
                                                )
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                android.widget.Toast.makeText(context, "Opening link: $feature", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        when (feature) {
                                            "notice_board" -> navigateTo(ScreenRoute.NOTICE_BOARD)
                                            "focus" -> currentTab = AppTab.FOCUS
                                            "widgets" -> navigateTo(ScreenRoute.WIDGETS_HUB)
                                            "attempted_tests" -> navigateTo(ScreenRoute.ATTEMPTED_TESTS)
                                            "mock_tests", "tests" -> {
                                                activeExamName = "Mock Tests"
                                                activeExamIcon = "book"
                                                isSubjectModeActive = false
                                                navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                            }
                                            "courses" -> {
                                                activeExamName = "Paid Courses"
                                                activeExamIcon = "certificate"
                                                isSubjectModeActive = false
                                                navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                            }
                                            "videos", "video_sessions" -> {
                                                navigateTo(ScreenRoute.VIDEO_SESSIONS)
                                            }
                                            "all_subjects" -> navigateTo(ScreenRoute.ALL_SUBJECTS)
                                            "set_target" -> {
                                                setTargetInitialTab = 1
                                                navigateTo(ScreenRoute.SET_TARGET)
                                            }
                                            "buy_diamonds" -> {
                                                setTargetInitialTab = 0
                                                navigateTo(ScreenRoute.SET_TARGET)
                                            }
                                        }
                                    }
                                )
                            }

                            AppTab.FOCUS -> {
                                FocusScreenFeature(
                                    repository = repository,
                                    onNavigateToTests = {
                                        launchTestWithRewardAd("Speed Test Practice")
                                    }
                                )
                            }

                            AppTab.WORLD -> {
                                WorldScreenFeature(
                                    repository = repository,
                                    onBackClick = { currentTab = AppTab.HOME },
                                    onNavigateToChat = { userId ->
                                        activeChatUserIdFromProfile = userId
                                        currentTab = AppTab.CHAT
                                    },
                                    onOpenProfile = { userId ->
                                        activeProfileUserId = userId
                                        navigateTo(ScreenRoute.USER_PROFILE)
                                    }
                                )
                            }

                            AppTab.CHAT -> {
                                ChatScreenFeature(
                                    repository = repository,
                                    initialActiveUserId = activeChatUserIdFromProfile,
                                    onClearInitialActiveUser = { activeChatUserIdFromProfile = null },
                                    onOpenProfile = { userId ->
                                        activeProfileUserId = userId
                                        navigateTo(ScreenRoute.USER_PROFILE)
                                    },
                                    onActiveChatChanged = { isOpen ->
                                        isDirectChatOpen = isOpen
                                    }
                                )
                            }

                            AppTab.YOU -> {
                                YouScreenFeature(
                                    repository = repository,
                                    onNavigate = { dest ->
                                        when (dest) {
                                            "view_profile" -> {
                                                activeProfileUserId = repository.userName.value
                                                navigateTo(ScreenRoute.USER_PROFILE)
                                            }
                                            "support" -> navigateTo(ScreenRoute.SUPPORT)
                                            "faqs" -> navigateTo(ScreenRoute.FAQS)
                                            "feedback" -> showShareFeedbackDialog = true
                                            "follow_us" -> navigateTo(ScreenRoute.FOLLOW_US)
                                            "chat" -> currentTab = AppTab.CHAT
                                            "reminders", "lesson_reminders" -> showLessonReminderDialog = true
                                            "notifications" -> showNotificationSettingsDialog = true
                                            "rate" -> showRateAppDialog = true
                                            "share" -> shareAppIntent(context)
                                            "terms" -> showLegalDialogType = "terms"
                                            "privacy" -> showLegalDialogType = "privacy"
                                            "login" -> {
                                                routeBackStack.clear()
                                                currentRoute = ScreenRoute.SIGN_IN
                                            }
                                            "leaderboard", "world" -> currentTab = AppTab.WORLD
                                            "widgets" -> navigateTo(ScreenRoute.WIDGETS_HUB)
                                            "tests", "mock_tests" -> {
                                                activeExamName = "Mock Tests"
                                                activeExamIcon = "book"
                                                isSubjectModeActive = false
                                                navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                            }
                                            "courses" -> {
                                                activeExamName = "Competitive"
                                                activeExamIcon = "trophy"
                                                isSubjectModeActive = false
                                                navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                            }
                                            "buy_diamonds" -> {
                                                setTargetInitialTab = 0
                                                navigateTo(ScreenRoute.SET_TARGET)
                                            }
                                        }
                                    },
                                    onOpenTest = { testId ->
                                        launchTestWithRewardAd(testId)
                                    }
                                )
                            }
                        }
                    }
                }

                // Smooth Slide-In / Slide-Out Three-Lines Navigation Drawer Overlay
                if (isDrawerOpen && currentRoute == ScreenRoute.MAIN) {
                    BackHandler {
                        isDrawerOpen = false
                    }
                }

                AnimatedVisibility(
                    visible = isDrawerOpen,
                    enter = fadeIn(animationSpec = tween(220)),
                    exit = fadeOut(animationSpec = tween(200))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                isDrawerOpen = false
                            }
                    )
                }

                AnimatedVisibility(
                    visible = isDrawerOpen,
                    enter = slideInHorizontally(
                        initialOffsetX = { -it },
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                    ),
                    exit = slideOutHorizontally(
                        targetOffsetX = { -it },
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .shadow(16.dp)
                            .pointerInput(Unit) {
                                var totalDrag = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { totalDrag = 0f },
                                    onHorizontalDrag = { _, dragAmount ->
                                        totalDrag += dragAmount
                                        if (totalDrag < -60f) {
                                            isDrawerOpen = false
                                        }
                                    }
                                )
                            }
                    ) {
                        SideDrawerContent(
                            reminderActive = reminderActive,
                            reminderHour = reminderHour,
                            reminderMinute = reminderMinute,
                            onToggleReminder = { active ->
                                repository.toggleReminder(active)
                            },
                            onNavigate = { destination ->
                                isDrawerOpen = false
                                when (destination) {
                                    "courses", "mock_tests" -> {
                                        activeExamName = "Competitive"
                                        activeExamIcon = "trophy"
                                        isSubjectModeActive = false
                                        navigateTo(ScreenRoute.EXAM_TESTS_LIST)
                                    }
                                    "lesson_reminders" -> {
                                        showLessonReminderDialog = true
                                    }
                                    "widgets" -> {
                                        navigateTo(ScreenRoute.WIDGETS_HUB)
                                    }
                                    "feedback" -> {
                                        showShareFeedbackDialog = true
                                    }
                                    "rate" -> {
                                        showRateAppDialog = true
                                    }
                                    "faqs" -> {
                                        navigateTo(ScreenRoute.FAQS)
                                    }
                                    "support" -> {
                                        navigateTo(ScreenRoute.SUPPORT)
                                    }
                                    "notice_board" -> {
                                        navigateTo(ScreenRoute.NOTICE_BOARD)
                                    }
                                    "follow_us" -> {
                                        navigateTo(ScreenRoute.FOLLOW_US)
                                    }
                                    "notifications" -> {
                                        showNotificationSettingsDialog = true
                                    }
                                    "share" -> {
                                        shareAppIntent(context)
                                    }
                                    "terms" -> {
                                        showLegalDialogType = "terms"
                                    }
                                    "privacy" -> {
                                        showLegalDialogType = "privacy"
                                    }
                                    "onboarding" -> {
                                        navigateTo(ScreenRoute.ONBOARDING)
                                    }
                                    "login" -> {
                                        routeBackStack.clear()
                                        currentRoute = ScreenRoute.SIGN_IN
                                    }
                                }
                            },
                            onClose = {
                                isDrawerOpen = false
                            },
                            repository = repository
                        )
                    }
                }
            }

            // Keep EXAM_TESTS_LIST or ALL_SUBJECTS alive when viewing it OR when a MOCK_TEST was opened from it,
            // so pressing Back from a test/result screen returns to the exact folder/sub-exam without resetting!
            val showExamTestsListLayer = currentRoute == ScreenRoute.EXAM_TESTS_LIST ||
                (currentRoute == ScreenRoute.MOCK_TEST && routeBackStack.lastOrNull() == ScreenRoute.EXAM_TESTS_LIST)

            if (showExamTestsListLayer) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFBFBF9))) {
                    ExamTestsListScreen(
                        examName = activeExamName,
                        examIconType = activeExamIcon,
                        onBack = { navigateBack() },
                        onAttemptTest = { testTitle ->
                            launchTestWithRewardAd(testTitle)
                        },
                        repository = repository,
                        isSubjectMode = isSubjectModeActive
                    )
                }
            }

            val showAllSubjectsLayer = currentRoute == ScreenRoute.ALL_SUBJECTS ||
                (currentRoute == ScreenRoute.MOCK_TEST && routeBackStack.lastOrNull() == ScreenRoute.ALL_SUBJECTS)

            if (showAllSubjectsLayer) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFBFBF9))) {
                    ExamTestsListScreen(
                        examName = "All Subjects",
                        examIconType = "book",
                        onBack = { navigateBack() },
                        onAttemptTest = { testTitle ->
                            launchTestWithRewardAd(testTitle)
                        },
                        repository = repository,
                        isSubjectMode = true
                    )
                }
            }

            // Secondary full-screen routes
            when (currentRoute) {
                ScreenRoute.MOCK_TEST -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MockTestScreenFeature(
                            repository = repository,
                            testId = activeTestId,
                            onClose = {
                                val activity = context as? android.app.Activity
                                if (activity != null) {
                                    com.example.util.UnityAdManager.showInterstitialAd(activity) {
                                        navigateBack()
                                    }
                                } else {
                                    navigateBack()
                                }
                            }
                        )
                    }
                }

                ScreenRoute.SET_TARGET -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SetTargetScreen(
                            repository = repository,
                            onBack = { navigateBack() },
                            onGoToFocus = {
                                routeBackStack.clear()
                                currentRoute = ScreenRoute.MAIN
                                currentTab = AppTab.FOCUS
                            },
                            initialTab = setTargetInitialTab
                        )
                    }
                }

                ScreenRoute.ATTEMPTED_TESTS -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AttemptedTestsScreen(
                            repository = repository,
                            onBack = { navigateBack() },
                            onOpenTest = { testTitle ->
                                launchTestWithRewardAd(testTitle)
                            },
                            onNavigateToLeaderboard = {
                                routeBackStack.clear()
                                currentRoute = ScreenRoute.MAIN
                                currentTab = AppTab.WORLD
                            }
                        )
                    }
                }

                ScreenRoute.NOTICE_BOARD -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NoticeBoardScreen(
                            repository = repository,
                            onBack = { navigateBack() }
                        )
                    }
                }

                ScreenRoute.VIDEO_SESSIONS -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        VideoSessionsScreen(
                            repository = repository,
                            onBack = { navigateBack() }
                        )
                    }
                }

                ScreenRoute.SUPPORT -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HelpCenterScreen(
                            repository = repository,
                            onBack = { navigateBack() }
                        )
                    }
                }

                ScreenRoute.FOLLOW_US -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        SocialMediaScreen(
                            onBack = { navigateBack() },
                            onContactSupport = { navigateTo(ScreenRoute.SUPPORT) }
                        )
                    }
                }

                ScreenRoute.FAQS -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FaqScreen(
                            onBack = { navigateBack() }
                        )
                    }
                }

                ScreenRoute.WIDGETS_HUB -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        WidgetsHubScreen(
                            repository = repository,
                            onBack = { navigateBack() }
                        )
                    }
                }

                ScreenRoute.USER_PROFILE -> {
                    Scaffold(
                        bottomBar = {
                            BottomNavBar(
                                currentTab = currentTab,
                                onTabSelected = { tab ->
                                    currentTab = tab
                                    routeBackStack.clear()
                                    currentRoute = ScreenRoute.MAIN
                                }
                            )
                        }
                    ) { paddingValues ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(paddingValues)
                        ) {
                            UserProfileScreen(
                                userId = activeProfileUserId ?: "",
                                repository = repository,
                                onBack = { navigateBack() },
                                onStartChat = { targetId ->
                                    activeChatUserIdFromProfile = targetId
                                    currentTab = AppTab.CHAT
                                    routeBackStack.clear()
                                    currentRoute = ScreenRoute.MAIN
                                }
                            )
                        }
                    }
                }

                else -> {}
            }
        }
    }

    if (showStreakCalendarDialog) {
        DuolingoStreakModalDialog(
            repository = repository,
            onDismiss = { showStreakCalendarDialog = false }
        )
    }

    if (showLessonReminderDialog) {
        LessonReminderDialog(
            repository = repository,
            onDismiss = { showLessonReminderDialog = false }
        )
    }

    if (showRateAppDialog) {
        RateAppDialog(
            onDismiss = { showRateAppDialog = false }
        )
    }

    if (showShareFeedbackDialog) {
        ShareFeedbackDialog(
            repository = repository,
            onDismiss = { showShareFeedbackDialog = false }
        )
    }

    if (showNotificationSettingsDialog) {
        NotificationSettingsDialog(
            repository = repository,
            onDismiss = { showNotificationSettingsDialog = false }
        )
    }

    if (showLegalDialogType != null) {
        LegalDocumentDialog(
            isPrivacyPolicy = showLegalDialogType == "privacy",
            onDismiss = { showLegalDialogType = null }
        )
    }

    if (showAdminBlockDialog && accessControlState.isBlockedFromApp()) {
        val dialogTitle = accessControlState.formatTitle()
        val dialogMessage = accessControlState.formatBlockMessage()

        AlertDialog(
            onDismissRequest = { },
            icon = {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = null,
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = dialogTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color(0xFF991B1B)
                )
            },
            text = {
                Surface(
                    color = Color(0xFFFEF2F2),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = dialogMessage,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB91C1C),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdminBlockDialog = false
                        routeBackStack.clear()
                        com.example.util.GoogleAuthHelper.forceSignOutPreservingBlockState(context, repository)
                        currentRoute = ScreenRoute.SIGN_IN
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Go to Login", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = Color.White,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        )
    }

    // Global Real-Time Force Update & Version Gate Modal
    val versionControlState by repository.appVersionControlState.collectAsState()
    var dismissedVersionCode by rememberSaveable { mutableIntStateOf(-1) }

    // If installed version is at or above latest required version, app is up to date!
    val isUpToDate = versionControlState.currentVersionCode >= versionControlState.latestVersionCode &&
        !versionControlState.isCurrentVersionExplicitlyBlocked

    // Automatically delete downloaded APK from cache when app detects update is already installed
    LaunchedEffect(isUpToDate) {
        if (isUpToDate) {
            try {
                val apkFile = context.cacheDir.resolve("AceYourExam_update.apk")
                if (apkFile.exists()) {
                    apkFile.delete()
                }
                val tmpApkFile = context.cacheDir.resolve("AceYourExam_update.apk.tmp")
                if (tmpApkFile.exists()) {
                    tmpApkFile.delete()
                }
            } catch (_: Exception) {}
        }
    }

    // Ensure update popup dialog is shown only for outdated users
    val isMandatoryUpdate = !isUpToDate && versionControlState.isMandatoryForceUpdateRequired
    val showVersionUpdateModal = !isUpToDate && (isMandatoryUpdate ||
        (versionControlState.isAnyUpdateAvailable && dismissedVersionCode != versionControlState.latestVersionCode))

    if (showVersionUpdateModal) {
        ForceAppUpdateDialog(
            state = versionControlState,
            isMandatory = isMandatoryUpdate,
            repository = repository,
            onDismissOptional = {
                dismissedVersionCode = versionControlState.latestVersionCode
            }
        )
    }
}

@Composable
fun ForceAppUpdateDialog(
    state: AppVersionControlState,
    isMandatory: Boolean,
    repository: AppRepository? = null,
    onDismissOptional: () -> Unit
) {
    val context = LocalContext.current

    val installedBuildCode = remember {
        try { com.example.BuildConfig.VERSION_CODE } catch (_: Exception) { 1 }
    }

    val cachedApkFile = remember {
        val baseDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
            ?: context.externalCacheDir
            ?: context.cacheDir
        baseDir.resolve("AceYourExam_update.apk")
    }

    // Safely clean up downloaded APK ONLY when real installed version is up to date
    LaunchedEffect(installedBuildCode >= state.latestVersionCode && !state.isCurrentVersionExplicitlyBlocked) {
        if (installedBuildCode >= state.latestVersionCode && !state.isCurrentVersionExplicitlyBlocked) {
            try {
                if (cachedApkFile.exists()) cachedApkFile.delete()
                val legacyInternalApk = context.cacheDir.resolve("AceYourExam_update.apk")
                if (legacyInternalApk.exists()) legacyInternalApk.delete()
                val tmpFile = cachedApkFile.parentFile?.resolve("AceYourExam_update.apk.tmp")
                if (tmpFile != null && tmpFile.exists()) tmpFile.delete()
                val legacyTmp = context.cacheDir.resolve("AceYourExam_update.apk.tmp")
                if (legacyTmp.exists()) legacyTmp.delete()
            } catch (_: Exception) {}
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val effectiveMandatory = isMandatory || state.forceUpdate || state.isCurrentVersionExplicitlyBlocked || (state.currentVersionCode < state.minRequiredVersionCode)

    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) } // 0.0f to 1.0f
    var downloadedBytesText by remember { mutableStateOf("") }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var remoteApkSizeText by remember(state.apkDirectUrl, state.updateUrl) { mutableStateOf<String?>(null) }
    var expectedContentLength by remember(state.apkDirectUrl, state.updateUrl) { mutableLongStateOf(-1L) }
    var isApkDownloaded by remember {
        mutableStateOf(cachedApkFile.exists() && cachedApkFile.length() > 10L * 1024L * 1024L)
    }

    val resolvedDirectApkUrl = remember(state.apkDirectUrl, state.updateUrl) {
        val rawDirect = state.apkDirectUrl.trim()
        val rawFallback = state.updateUrl.trim()
        val fallbackDefault = "https://github.com/Hammu605/aceyourexam-releases/releases/download/latest/AceYourExam.apk"
        val chosen = when {
            rawDirect.isNotBlank() -> rawDirect
            rawFallback.isNotBlank() && rawFallback.endsWith(".apk", ignoreCase = true) -> rawFallback
            rawFallback.isNotBlank() && !rawFallback.contains("play.google.com", ignoreCase = true) -> rawFallback
            else -> fallbackDefault
        }
        if (chosen.isNotBlank() && !chosen.startsWith("http://", true) && !chosen.startsWith("https://", true)) {
            "https://$chosen"
        } else {
            chosen
        }
    }

    // Check cached APK & fetch file size via HTTP HEAD request asynchronously when dialog opens
    LaunchedEffect(state.apkDirectUrl, resolvedDirectApkUrl) {
        if (cachedApkFile.exists() && cachedApkFile.length() > 10L * 1024L * 1024L) {
            isApkDownloaded = true
        }
        val headTargetUrl = state.apkDirectUrl.trim().takeIf { it.isNotBlank() }?.let {
            if (!it.startsWith("http://", true) && !it.startsWith("https://", true)) "https://$it" else it
        } ?: resolvedDirectApkUrl.takeIf {
            it.isNotBlank() && !it.contains("play.google.com/store", ignoreCase = true)
        }
        if (!headTargetUrl.isNullOrBlank()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val url = java.net.URL(headTargetUrl)
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        instanceFollowRedirects = true
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("Accept-Encoding", "identity")
                    }
                    conn.connect()
                    val contentLength = conn.contentLengthLong
                    if (contentLength > 0L) {
                        val sizeMb = contentLength.toDouble() / (1024.0 * 1024.0)
                        val formattedMb = java.lang.String.format(java.util.Locale.US, "Download Size: ~%.1f MB", sizeMb)
                        val fileAlreadyValid = cachedApkFile.exists() &&
                            (cachedApkFile.length() == contentLength || cachedApkFile.length() > 10L * 1024L * 1024L)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            expectedContentLength = contentLength
                            remoteApkSizeText = formattedMb
                            if (fileAlreadyValid) {
                                isApkDownloaded = true
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                }
            }
        }
    }

    fun triggerNativeApkInstaller(apkFile: java.io.File) {
        try {
            downloadError = null
            if (!apkFile.exists() || apkFile.length() < 1024L) {
                downloadError = "APK file is missing or corrupted. Please tap to download again."
                isApkDownloaded = false
                return
            }

            apkFile.setReadable(true, false)

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    android.widget.Toast.makeText(
                        context,
                        "Please allow 'Install unknown apps' permission to update AceYourExam",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    val manageIntent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(manageIntent)
                    return
                }
            }

            val apkUri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(installIntent)
        } catch (e: Exception) {
            downloadError = "Unable to launch package installer: ${e.localizedMessage ?: "Permission or file error"}"
        }
    }

    fun startInAppApkDownload(forceRedownload: Boolean = false) {
        if (isDownloading) return

        // Fast-path: If APK is already downloaded and user didn't explicitly ask to re-download, install immediately!
        if (!forceRedownload && cachedApkFile.exists() &&
            (cachedApkFile.length() > 10L * 1024L * 1024L ||
                (expectedContentLength > 0L && cachedApkFile.length() == expectedContentLength))
        ) {
            isApkDownloaded = true
            triggerNativeApkInstaller(cachedApkFile)
            return
        }

        val targetUrl = resolvedDirectApkUrl
        if (targetUrl.isBlank()) {
            downloadError = "Update download URL is not configured yet. Please try again shortly."
            return
        }

        if (forceRedownload && cachedApkFile.exists()) {
            try { cachedApkFile.delete() } catch (_: Exception) {}
        }

        isApkDownloaded = false
        isDownloading = true
        downloadProgress = 0f
        downloadedBytesText = "Starting high-speed download..."
        downloadError = null

        coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var connection: java.net.HttpURLConnection? = null
            try {
                var currentUrlStr = targetUrl
                var redirects = 0
                while (redirects < 6) {
                    val url = java.net.URL(currentUrlStr)
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("Accept-Encoding", "identity")
                        setRequestProperty("User-Agent", "AceYourExam-Android-Updater/1.0")
                    }
                    conn.connect()
                    val code = conn.responseCode
                    if (code in 301..308) {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (!location.isNullOrBlank()) {
                            currentUrlStr = java.net.URL(url, location).toString()
                            redirects++
                            continue
                        }
                    }
                    connection = conn
                    break
                }

                val activeConn = connection ?: throw java.io.IOException("Failed to connect to update server.")
                val responseCode = activeConn.responseCode
                if (responseCode !in 200..299) {
                    throw java.io.IOException("Server returned HTTP $responseCode")
                }

                val totalBytes = activeConn.contentLengthLong
                if (totalBytes > 0L) {
                    val totalMb = totalBytes.toDouble() / (1024.0 * 1024.0)
                    val sizeLabel = java.lang.String.format(java.util.Locale.US, "Download Size: ~%.1f MB", totalMb)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        expectedContentLength = totalBytes
                        if (remoteApkSizeText == null) {
                            remoteApkSizeText = sizeLabel
                        }
                    }
                }

                val apkFile = cachedApkFile
                val tempFile = apkFile.parentFile?.resolve("AceYourExam_update.apk.tmp")
                    ?: context.cacheDir.resolve("AceYourExam_update.apk.tmp")
                if (tempFile.exists()) tempFile.delete()

                var bytesReadTotal = 0L
                var lastUiUpdateMs = 0L
                val bufferSize = 128 * 1024 // 128 KB high-speed stream buffer

                activeConn.inputStream.buffered(bufferSize).use { input ->
                    java.io.FileOutputStream(tempFile).buffered(bufferSize).use { output ->
                        val buffer = ByteArray(bufferSize)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            val nowMs = android.os.SystemClock.elapsedRealtime()
                            if (nowMs - lastUiUpdateMs >= 200L) { // Throttle UI updates to at most once every 200ms
                                lastUiUpdateMs = nowMs
                                val readMb = bytesReadTotal.toDouble() / (1024.0 * 1024.0)
                                val prog: Float
                                val statusText: String
                                if (totalBytes > 0L) {
                                    prog = (bytesReadTotal.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                                    val totalMb = totalBytes.toDouble() / (1024.0 * 1024.0)
                                    val pct = (prog * 100f).toInt().coerceIn(0, 100)
                                    statusText = java.lang.String.format(
                                        java.util.Locale.US,
                                        "%.1f MB / %.1f MB (%d%%)",
                                        readMb,
                                        totalMb,
                                        pct
                                    )
                                } else {
                                    prog = ((bytesReadTotal.toDouble() / (50.0 * 1024.0 * 1024.0)).toFloat()).coerceIn(0.05f, 0.95f)
                                    statusText = java.lang.String.format(
                                        java.util.Locale.US,
                                        "%.1f MB downloaded...",
                                        readMb
                                    )
                                }
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    downloadProgress = prog
                                    downloadedBytesText = statusText
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (bytesReadTotal <= 0L) {
                    throw java.io.IOException("Downloaded APK file is empty.")
                }

                if (apkFile.exists()) apkFile.delete()
                if (!tempFile.renameTo(apkFile)) {
                    tempFile.copyTo(apkFile, overwrite = true)
                    tempFile.delete()
                }
                apkFile.setReadable(true, false)

                val finalMb = bytesReadTotal.toDouble() / (1024.0 * 1024.0)
                val finalStatusText = java.lang.String.format(
                    java.util.Locale.US,
                    "%.1f MB / %.1f MB (100%%)",
                    finalMb,
                    finalMb
                )

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    downloadProgress = 1f
                    downloadedBytesText = finalStatusText
                    isDownloading = false
                    isApkDownloaded = true
                    triggerNativeApkInstaller(apkFile)
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isDownloading = false
                    downloadError = e.localizedMessage ?: "Download failed. Please check your internet connection and retry."
                }
            } finally {
                try { connection?.disconnect() } catch (_: Exception) {}
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = {
            if (!effectiveMandatory && !isDownloading) {
                onDismissOptional()
            }
        },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = !effectiveMandatory && !isDownloading,
            dismissOnClickOutside = !effectiveMandatory && !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC06221A))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            // 3D Outer Card Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .padding(bottom = 6.dp)
            ) {
                // 3D Deep Emerald Bottom Bevel Shadow
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 6.dp)
                        .background(
                            color = Color(0xFF063326),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                        )
                )

                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(2.5.dp, Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        // ================= TOP EMERALD & GOLD HERO BANNER =================
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF0F4739),
                                            Color(0xFF14532D)
                                        )
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                // Top Status Pill
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                                    color = if (effectiveMandatory) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (effectiveMandatory) Color(0xFFF59E0B) else Color(0xFF4ADE80)
                                    )
                                ) {
                                    Text(
                                        text = if (effectiveMandatory) "⚡ MANDATORY UPDATE REQUIRED" else "✨ NEW VERSION AVAILABLE",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (effectiveMandatory) Color(0xFFB45309) else Color(0xFF166534),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // 3D Icon Circle
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .background(
                                            color = Color(0x26FFFFFF),
                                            shape = androidx.compose.foundation.shape.CircleShape
                                        )
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = androidx.compose.foundation.shape.CircleShape,
                                        color = Color(0xFF22C55E),
                                        border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "🚀",
                                                fontSize = 28.sp
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = state.updateTitle.ifBlank { "New Update Available! 🚀" },
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Version Comparison Pill (Old vs New)
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    color = Color(0x33000000),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x4D86EFAC))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Old: v${state.currentVersionName} (#${state.currentVersionCode})",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFFCA5A5)
                                        )
                                        Text(
                                            text = "➔",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFFFDE047)
                                        )
                                        Text(
                                            text = "New: v${state.latestVersionName} (#${state.latestVersionCode})",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF86EFAC)
                                        )
                                    }
                                }

                                if (!remoteApkSizeText.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = remoteApkSizeText!!,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFDCFCE7)
                                    )
                                }
                            }
                        }

                        // ================= BODY CONTENT =================
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            // Update Message
                            Text(
                                text = state.updateMessage,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF334155),
                                lineHeight = 20.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (state.whatsNew.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))

                                // What's New Card
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFBBF7D0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "WHAT'S NEW IN VERSION ${state.latestVersionName.uppercase()}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF166534)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        state.whatsNew.forEach { item ->
                                            Row(
                                                modifier = Modifier.padding(vertical = 3.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = "•",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color(0xFF16A34A),
                                                    modifier = Modifier.padding(end = 6.dp)
                                                )
                                                Text(
                                                    text = item,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(0xFF1E293B),
                                                    lineHeight = 18.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Live In-Dialog Download Progress UI
                            if (isDownloading) {
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Downloading Update...",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF14532D)
                                            )
                                            Text(
                                                text = "${(downloadProgress * 100).toInt().coerceIn(0, 100)}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFF16A34A)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LinearProgressIndicator(
                                            progress = { downloadProgress.coerceIn(0f, 1f) },
                                            color = Color(0xFF16A34A),
                                            trackColor = Color(0xFFDCFCE7),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = downloadedBytesText,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF166534),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            // Download Error + Retry UI
                            if (downloadError != null && !isDownloading) {
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "⚠️ $downloadError",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFB91C1C),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { startInAppApkDownload(forceRedownload = true) },
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFB91C1C))
                                        ) {
                                            Text(
                                                text = "🔄 Retry Download",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFB91C1C)
                                            )
                                        }
                                    }
                                }
                            }

                            // Primary 3D Tactile Button ("⚡ Install Now (Ready)" or "🚀 Download & Install Update")
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                                    .then(
                                        if (!isDownloading) {
                                            Modifier.bouncyClick {
                                                if (isApkDownloaded && cachedApkFile.exists() && cachedApkFile.length() > 10L * 1024L * 1024L) {
                                                    triggerNativeApkInstaller(cachedApkFile)
                                                } else {
                                                    startInAppApkDownload(forceRedownload = false)
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .offset(y = 4.dp)
                                        .background(
                                            color = if (isDownloading) Color(0xFF64748B) else Color(0xFF14532D),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                                        )
                                )
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                    color = if (isDownloading) Color(0xFF94A3B8) else Color(0xFF16A34A),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.5.dp,
                                        if (isDownloading) Color(0xFFCBD5E1) else Color(0xFF86EFAC)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 14.dp, horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when {
                                                isDownloading -> "⏳ Downloading Update (${(downloadProgress * 100).toInt().coerceIn(0, 100)}%)..."
                                                isApkDownloaded -> "⚡ Install Now (Ready)"
                                                downloadError != null -> "🔄 Retry Download & Install Update"
                                                else -> "🚀 Download & Install Update"
                                            },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // "✅ Already Updated? Continue to App" button so user is never locked out
                            TextButton(
                                onClick = {
                                    repository?.markUpdateInstalled(state.latestVersionCode)
                                    onDismissOptional()
                                },
                                enabled = !isDownloading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                Text(
                                    text = "✅ Already Updated? Continue to App",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF16A34A)
                                )
                            }

                            // Subtle "🔄 Re-download APK" button when APK is already cached & ready
                            if (isApkDownloaded && !isDownloading) {
                                TextButton(
                                    onClick = { startInAppApkDownload(forceRedownload = true) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "🔄 Re-download APK",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (effectiveMandatory) {
                                // Informative Banner
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "🔒 Naye features aur security updates ke liye latest version chalana zaroori hai.",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB91C1C),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        lineHeight = 16.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = onDismissOptional,
                                    enabled = !isDownloading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Remind Me Later",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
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

