package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockTestScreen(
    repository: AppRepository,
    testId: String,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        val window = (context as? android.app.Activity)?.window
        val controller = if (window != null) androidx.core.view.WindowCompat.getInsetsController(window, view) else null
        val prevLight = controller?.isAppearanceLightStatusBars ?: true
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = prevLight
        }
    }
    val prefs = remember { context.getSharedPreferences("mock_tests", android.content.Context.MODE_PRIVATE) }
    val engine = remember { repository.testEngine }
    val formatTime: (Int) -> String = { "%02d:%02d".format(it / 60, it % 60) }

    val globalLang by repository.selectedLanguage.collectAsState()
    val config by engine.testConfig.collectAsState()
    val state by engine.testState.collectAsState()
    val activeQuestions by engine.activeQuestions.collectAsState()

    LaunchedEffect(testId) {
        engine.loadTestAndResumeOrStart(testId, repository.selectedLanguage.value, repository)
    }

    var testStarted by rememberSaveable(testId) { mutableStateOf(false) }
    var selectedPreLanguage by rememberSaveable(testId) { mutableStateOf<String?>(null) }
    var showGridSheet by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var hasLoggedTestTime by rememberSaveable { mutableStateOf(false) }
    var testSessionStartMs by rememberSaveable { mutableLongStateOf(0L) }

    val isTestEffectivelyStarted = testStarted || state.isPaused || state.answers.isNotEmpty() || (config?.let { state.timeLeftSeconds < it.durationSeconds && state.timeLeftSeconds > 0 } ?: false)

    // Automatically pause the active test and save progress whenever the app is minimized or sent to the background
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val latestEffectivelyStarted by rememberUpdatedState(isTestEffectivelyStarted)
    val latestCompleted by rememberUpdatedState(state.isCompleted)
    val latestViewingSaved by rememberUpdatedState(state.isViewingSavedResult)

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE ||
                event == androidx.lifecycle.Lifecycle.Event.ON_STOP
            ) {
                if (latestEffectivelyStarted && !latestCompleted && !latestViewingSaved) {
                    engine.pauseTest()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isTestEffectivelyStarted) {
        if (isTestEffectivelyStarted && testSessionStartMs == 0L) {
            testSessionStartMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted && !state.isViewingSavedResult && !hasLoggedTestTime) {
            hasLoggedTestTime = true
            val spentSecs = config?.let { (it.durationSeconds - state.timeLeftSeconds).coerceAtLeast(0) }
                ?: if (testSessionStartMs > 0L) ((System.currentTimeMillis() - testSessionStartMs) / 1000L).toInt() else 0
            val spentMinutes = if (spentSecs >= 10) maxOf(1, (spentSecs + 30) / 60) else 0
            if (spentMinutes > 0) {
                repository.logTestActivityMinutes(spentMinutes)
            }
        }
    }

    LaunchedEffect(state.isPaused, state.isCompleted, isTestEffectivelyStarted, state.timeLeftSeconds) {
        if (isTestEffectivelyStarted && !state.isCompleted && state.timeLeftSeconds <= 0) {
            engine.submitTest()
        }
        while (isTestEffectivelyStarted && !state.isPaused && !state.isCompleted) {
            delay(1000)
            engine.tickTimer()
            if (state.timeLeftSeconds <= 0) {
                engine.submitTest()
                break
            }
        }
    }

    BackHandler {
        when {
            showGridSheet -> showGridSheet = false
            showHistoryDialog -> showHistoryDialog = false
            else -> {
                if (!state.isCompleted && isTestEffectivelyStarted) {
                    engine.pauseTest()
                    if (!hasLoggedTestTime && testSessionStartMs > 0L) {
                        val elapsedSecs = ((System.currentTimeMillis() - testSessionStartMs) / 1000L).toInt()
                        if (elapsedSecs >= 20) {
                            hasLoggedTestTime = true
                            val elapsedMins = maxOf(1, (elapsedSecs + 30) / 60)
                            repository.logTestActivityMinutes(elapsedMins)
                        }
                    }
                }
                onClose()
            }
        }
    }

    // Force Simple, Standard, Clean Sans-Serif font across the entire Mock Test & Result experience
    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(
            fontFamily = FontFamily.Default,
            color = AceTextDark
        )
    ) {
        if (config == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AceBackground),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AceGreen)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Loading exam questions...",
                        fontFamily = FontFamily.Default,
                        fontSize = 15.sp,
                        color = AceTextMuted
                    )
                }
            }
            return@CompositionLocalProvider
        }

        val c = config ?: return@CompositionLocalProvider
        val s = state

        // Initialize pre-test language choice using global language preference, strictly within c.languages
        if ((selectedPreLanguage == null || c.languages.none { com.example.util.LanguageUtils.matchesLanguage(it, selectedPreLanguage) }) && c.languages.isNotEmpty()) {
            selectedPreLanguage = if (c.languages.any { com.example.util.LanguageUtils.matchesLanguage(it, globalLang) }) {
                c.languages.first { com.example.util.LanguageUtils.matchesLanguage(it, globalLang) }
            } else {
                c.languages.first()
            }
        }

        val allSavedAttempts by repository.testAttempts.collectAsState()
        val attemptsForThisTest = remember(allSavedAttempts, c.testId) {
            allSavedAttempts
                .filter { it.testId.isNotBlank() && it.testId == c.testId }
                .sortedBy { it.timestamp }
        }

        // When test completes from an active submission (NOT when viewing a previously saved result), record the attempt once
        LaunchedEffect(s.isCompleted, s.isViewingSavedResult) {
            if (s.isCompleted && !s.isViewingSavedResult) {
                val eval = engine.evaluateTest()
                val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                val nextAttemptNo = attemptsForThisTest.size + 1
                val record = TestAttemptRecord(
                    attemptId = "att_${c.testId}_${System.currentTimeMillis()}",
                    testId = c.testId,
                    testTitle = c.title,
                    timestamp = System.currentTimeMillis(),
                    dateFormatted = dateFormat.format(Date()),
                    score = eval.score,
                    totalQuestions = eval.totalQuestions,
                    correctCount = eval.correctCount,
                    incorrectCount = eval.incorrectCount,
                    unattemptedCount = eval.unattemptedCount,
                    accuracyPercentage = eval.accuracyPercentage,
                    timeSpentSeconds = eval.timeSpentSeconds,
                    language = s.currentLanguage,
                    userAnswers = s.answers,
                    maxMarks = eval.maxMarks,
                    marksPerCorrect = eval.marksPerCorrect,
                    negativeMarks = eval.negativeMarks,
                    subject = c.subject.takeIf { !it.equals("General", ignoreCase = true) && !it.equals("Pass", ignoreCase = true) }.orEmpty(),
                    topic = c.topic,
                    attemptNumber = nextAttemptNo,
                    percentage = eval.percentage,
                    positiveScore = eval.positiveMarksScored,
                    negativePenalty = eval.negativeMarksLost,
                    isSuspectedCheat = eval.isSuspectedCheat
                )
                repository.saveTestAttempt(record)
            }
        }

        // Question Grid Bottom Sheet
        var showGridSubmitConfirmDialog by remember { mutableStateOf(false) }
        if (showGridSubmitConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showGridSubmitConfirmDialog = false },
                containerColor = Color.White,
                title = { Text("Submit Test?", fontWeight = FontWeight.Bold, color = AceTextDark) },
                text = { Text("Are you sure you want to submit this test now?", color = AceTextMuted) },
                confirmButton = {
                    Button(
                        onClick = {
                            showGridSubmitConfirmDialog = false
                            engine.submitTest()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen)
                    ) {
                        Text("Yes, Submit", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showGridSubmitConfirmDialog = false }) {
                        Text("Cancel", color = AceTextMuted)
                    }
                }
            )
        }
        if (showGridSheet) {
            ModalBottomSheet(
                onDismissRequest = { showGridSheet = false },
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question Palette",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = AceTextDark
                        )
                        Text(
                            text = "${activeQuestions.size} Questions (${s.currentLanguage})",
                            fontFamily = FontFamily.Default,
                            fontSize = 13.sp,
                            color = AceTextMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 280.dp)
                    ) {
                        itemsIndexed(activeQuestions, key = { index, q -> "${index}_${q.id}" }) { index, q ->
                            val status = s.questionStatuses[q.id] ?: s.questionStatuses[q.baseId] ?: QuestionStatus.NOT_VISITED
                            val bgColor = when (status) {
                                QuestionStatus.ANSWERED -> AceGreen
                                QuestionStatus.MARKED_FOR_REVIEW -> Color(0xFFF59E0B)
                                QuestionStatus.UNANSWERED -> Color(0xFFEF4444)
                                QuestionStatus.NOT_VISITED -> Color(0xFFE2E8F0)
                            }
                            val isCurrent = s.currentQuestionIndex == index

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .border(
                                        width = if (isCurrent) 2.dp else 0.dp,
                                        color = if (isCurrent) Color.Black else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        engine.jumpToQuestion(index)
                                        showGridSheet = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (index + 1).toString(),
                                    fontFamily = FontFamily.Default,
                                    color = if (status == QuestionStatus.NOT_VISITED) AceTextDark else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        SimpleLegendItem(AceGreen, "Answered")
                        SimpleLegendItem(Color(0xFFEF4444), "Not Answered")
                        SimpleLegendItem(Color(0xFFF59E0B), "Marked")
                        SimpleLegendItem(Color(0xFFE2E8F0), "Not Visited")
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            showGridSheet = false
                            showGridSubmitConfirmDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Submit Test",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Test Attempts History Dialog
        if (showHistoryDialog) {
            val testAttempts = attemptsForThisTest.sortedByDescending { it.timestamp }

            AlertDialog(
                onDismissRequest = { showHistoryDialog = false },
                title = {
                    Text(
                        text = "Attempt History (${testAttempts.size})",
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                text = {
                    if (testAttempts.isEmpty()) {
                        Text(
                            text = "No previous saved attempts for this test yet.",
                            fontFamily = FontFamily.Default,
                            fontSize = 14.sp,
                            color = AceTextMuted
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            items(testAttempts, key = { it.attemptId }) { att ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp)
                                        ) {
                                            Text(
                                                text = "Attempt #${att.attemptNumber} • ${att.dateFormatted}",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AceTextDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Correct: ${att.correctCount} | Wrong: ${att.incorrectCount} | Skipped: ${att.unattemptedCount}",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 11.sp,
                                                color = AceTextMuted
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${att.scoreFormatted} / ${att.maxMarksFormatted}",
                                                fontFamily = FontFamily.Default,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = AceGreen,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Text(
                                                text = "${att.percentageFormatted}% • ${att.accuracyPercentage}% Acc",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 11.sp,
                                                color = AceGreenDark,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistoryDialog = false }) {
                        Text("Close", fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        val phaseKey = when {
            s.isCompleted -> "COMPLETED"
            !isTestEffectivelyStarted -> "PRE_TEST"
            s.isPaused -> "PAUSED"
            else -> "ACTIVE"
        }

        AnimatedContent(
            targetState = phaseKey,
            transitionSpec = { com.example.ui.components.AppRouteTransitions.mockTestPhaseTransition() },
            label = "mock_test_phase_transition"
        ) { phase ->
            when (phase) {
                "COMPLETED" -> {
                    TestResultReviewScreen(
                        repository = repository,
                        config = c,
                        state = s,
                        engine = engine,
                        attemptHistory = attemptsForThisTest,
                        onReattempt = {
                            engine.restartTest(s.currentLanguage)
                            testStarted = true
                        },
                        onViewHistory = { showHistoryDialog = true },
                        onClose = onClose
                    )
                }

                "PRE_TEST" -> {
                    PreTestLanguageSelectionScreen(
                        config = c,
                        selectedLanguage = selectedPreLanguage ?: globalLang,
                        onSelectLanguage = { lang ->
                            selectedPreLanguage = lang
                            repository.setSelectedLanguage(lang)
                            engine.setLanguage(lang)
                        },
                        onStartTest = { lang ->
                            repository.setSelectedLanguage(lang)
                            engine.setLanguage(lang)
                            engine.unpauseTest()
                            testStarted = true
                        },
                        onClose = onClose
                    )
                }

                "PAUSED" -> {
                    PausedTestResumeSummaryScreen(
                        config = c,
                        state = s,
                        questions = activeQuestions,
                        formatTime = formatTime,
                        onSelectLanguage = { lang ->
                            selectedPreLanguage = lang
                            repository.setSelectedLanguage(lang)
                            engine.setLanguage(lang)
                        },
                        onResumeTest = {
                            engine.unpauseTest()
                            testStarted = true
                        },
                        onRestartTest = {
                            engine.restartTest(s.currentLanguage)
                            testStarted = true
                        },
                        onClose = onClose
                    )
                }

                else -> {
                    ActiveMockTestQuestionScreen(
                        config = c,
                        state = s,
                        questions = activeQuestions,
                        engine = engine,
                        onLanguageChange = { lang ->
                            engine.setLanguage(lang)
                            repository.setSelectedLanguage(lang)
                        },
                        formatTime = formatTime,
                        onOpenGrid = { showGridSheet = true },
                        onClose = {
                            engine.pauseTest()
                            onClose()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Screen 2.5: Paused Test Overview & Resume Summary Screen (All in English)
 * Displayed whenever the user returns to a paused test or taps "Resume" on a test card.
 * Shows Time Remaining, Attempted Questions, and Remaining Questions before jumping into the active question screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PausedTestResumeSummaryScreen(
    config: MockTestConfig,
    state: TestState,
    questions: List<MockTestQuestion>,
    formatTime: (Int) -> String,
    onSelectLanguage: (String) -> Unit,
    onResumeTest: () -> Unit,
    onRestartTest: () -> Unit,
    onClose: () -> Unit
) {
    val totalQuestions = questions.size.coerceAtLeast(1)
    val attemptedCount = remember(questions, state.answers) {
        questions.count { q ->
            state.answers.containsKey(q.id) || state.answers.containsKey(q.baseId)
        }
    }
    val remainingCount = (questions.size - attemptedCount).coerceAtLeast(0)
    val markedForReviewCount = remember(questions, state.questionStatuses) {
        questions.count { q ->
            (state.questionStatuses[q.id] ?: state.questionStatuses[q.baseId]) == QuestionStatus.MARKED_FOR_REVIEW
        }
    }
    val totalDurationSecs = config.durationSeconds.coerceAtLeast(1)
    val timeRemainingSecs = state.timeLeftSeconds.coerceIn(0, totalDurationSecs)
    val timeProgress = (timeRemainingSecs.toFloat() / totalDurationSecs.toFloat()).coerceIn(0f, 1f)

    Scaffold(
        containerColor = AceBackground,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(Color.Black)
                )
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Resume Paused Test",
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = AceTextDark,
                                maxLines = 1
                            )
                            Text(
                                text = "Your progress and remaining time are safely saved",
                                fontFamily = FontFamily.Default,
                                fontSize = 12.sp,
                                color = AceTextMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PauseCircle,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "PAUSED",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color.White,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onResumeTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreen)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Resume Test (Question #${(state.currentQuestionIndex + 1).coerceIn(1, totalQuestions)})",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = onRestartTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = AceTextDark,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Restart Test from Beginning",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = AceTextDark
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Test Title & Time Remaining Hero Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFE8F5E9)
                        ) {
                            Text(
                                text = "MOCK TEST",
                                fontFamily = FontFamily.Default,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F4739),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (config.subject.isNotBlank() && !config.subject.equals("General", ignoreCase = true)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFE0E7FF)
                            ) {
                                Text(
                                    text = config.subject,
                                    fontFamily = FontFamily.Default,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF3730A3),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = config.title,
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        color = AceTextDark
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Time Remaining Highlight Box
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF0FDF4),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = AceGreenDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Time Remaining",
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = AceTextDark
                                    )
                                }
                                Text(
                                    text = "${formatTime(timeRemainingSecs)} Left",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = AceGreenDark
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LinearProgressIndicator(
                                progress = { timeProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AceGreen,
                                trackColor = Color(0xFFDCFCE7)
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Total Test Duration: ${formatTime(totalDurationSecs)}",
                                fontFamily = FontFamily.Default,
                                fontSize = 11.sp,
                                color = AceTextMuted
                            )
                        }
                    }
                }
            }

            // 2. Questions Progress Summary Card (Attempted vs Remaining)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Your Progress Overview",
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = AceTextDark
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Attempted Questions Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFECFDF5),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF059669),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "$attemptedCount",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = Color(0xFF047857)
                                )
                                Text(
                                    text = "Attempted",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF065F46)
                                )
                            }
                        }

                        // Remaining Questions Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFFBEB),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PendingActions,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "$remainingCount",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = Color(0xFFB45309)
                                )
                                Text(
                                    text = "Remaining",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }

                        // Total Questions Box
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF8FAFC),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Quiz,
                                    contentDescription = null,
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${questions.size}",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = AceTextDark
                                )
                                Text(
                                    text = "Total Qs",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }

                    if (markedForReviewCount > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF5F3FF))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$markedForReviewCount question(s) marked for review",
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = Color(0xFF6D28D9)
                            )
                        }
                    }
                }
            }

            // 3. Language Selection Card (if multiple languages available)
            if (config.languages.size > 1) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Question Language",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AceTextDark
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            config.languages.forEach { lang ->
                                val isSelected = com.example.util.LanguageUtils.matchesLanguage(lang, state.currentLanguage)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) AceGreen else Color(0xFFF1F5F9),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isSelected) AceGreen else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier.clickable { onSelectLanguage(lang) }
                                ) {
                                    Text(
                                        text = lang,
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (isSelected) Color.White else AceTextDark,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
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
 * Screen 1: Pre-Test Overview & Language Selection
 * Lets the student choose which language they want to take the test in before it opens!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreTestLanguageSelectionScreen(
    config: MockTestConfig,
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onStartTest: (String) -> Unit,
    onClose: () -> Unit
) {
    Scaffold(
        containerColor = AceBackground,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(Color.Black)
                )
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Text(
                            text = "Exam Instructions",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = AceTextDark
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AceTextDark)
                        }
                    },
                    actions = {
                        val shareCtx = androidx.compose.ui.platform.LocalContext.current
                        IconButton(onClick = {
                            com.example.util.DeepLinkHelper.shareTestLink(shareCtx, config.title, config.testId)
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Test", tint = AceTextDark)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                // Test Title Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEFF6FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Quiz,
                                    contentDescription = "Test",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = config.title,
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = AceTextDark,
                                    lineHeight = 24.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        Spacer(modifier = Modifier.height(14.dp))

                        // Quick info cards
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExamMetricItem(
                                icon = Icons.Default.Timer,
                                title = "Time Limit",
                                value = "${config.timeLimitMinutes} Mins",
                                modifier = Modifier.weight(1f)
                            )
                            ExamMetricItem(
                                icon = Icons.Default.HelpOutline,
                                title = "Questions",
                                value = "${config.questions.size} Qs",
                                modifier = Modifier.weight(1f)
                            )
                            ExamMetricItem(
                                icon = Icons.Default.Grade,
                                title = "Total Marks",
                                value = "${config.totalMarksFormatted} M",
                                modifier = Modifier.weight(1f)
                            )
                            val negLabel = if (config.hasNegativeMarking && config.negativeMarks > 0.0) {
                                "-${config.negativeMarksFormatted}"
                            } else {
                                "0"
                            }
                            ExamMetricItem(
                                icon = Icons.Default.CheckCircle,
                                title = "Marking",
                                value = "+${config.marksPerCorrectFormatted}/$negLabel",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Detailed Test Marking & Settings Card (Before Starting Test)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Test Marking & Settings:",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AceTextDark
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Correct Answer (Positive):",
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFECFDF5)) {
                                Text(
                                    text = "+${config.marksPerCorrectFormatted} Marks",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        val negEnabled = config.hasNegativeMarking && config.negativeMarks > 0.0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Wrong Answer (Negative):",
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (negEnabled) Color(0xFFFEF2F2) else Color(0xFFF1F5F9)
                            ) {
                                Text(
                                    text = if (negEnabled) "-${config.negativeMarksFormatted} Marks" else "No Negative (0)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (negEnabled) Color(0xFFDC2626) else Color(0xFF334155),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Maximum Marks:",
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = "${config.totalMarksFormatted} Marks",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Total Questions:",
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = "${config.questions.size} Questions",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Time Limit:",
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = "${config.timeLimitMinutes} Minutes",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Exam Guidelines
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF8FAFC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Guidelines:",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AceTextDark
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        InstructionBullet("Single language display: Test questions and options will render in your chosen language.")
                        InstructionBullet("In-test switcher: Tap the language chip in the top bar anytime to switch.")
                        InstructionBullet("Progress is saved: Your final score, accuracy, and time spent will be stored in your profile.")
                        InstructionBullet("Palette: Jump between questions anytime using the question grid icon.")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Sticky Bottom Panel: Supported Language Selection Buttons + Start Test CTA
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 4.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Choose Test Language:",
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = AceTextDark
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val supportedLanguages = if (config.languages.isNotEmpty()) config.languages else listOf("English")
                    val effectiveSelected = if (supportedLanguages.any { it.equals(selectedLanguage, ignoreCase = true) }) {
                        supportedLanguages.first { it.equals(selectedLanguage, ignoreCase = true) }
                    } else {
                        supportedLanguages.first()
                    }

                    val getDisplay = { lang: String ->
                        com.example.util.LanguageUtils.getLanguageDisplayName(lang)
                    }

                    if (supportedLanguages.size <= 3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            supportedLanguages.forEach { key ->
                                val isSelected = effectiveSelected.equals(key, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) AceGreen else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectLanguage(key) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { onSelectLanguage(key) },
                                            colors = RadioButtonDefaults.colors(selectedColor = AceGreen),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = getDisplay(key),
                                            fontFamily = FontFamily.Default,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = if (isSelected) Color(0xFF065F46) else Color(0xFF334155),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            supportedLanguages.chunked(2).forEach { rowLangs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowLangs.forEach { key ->
                                        val isSelected = effectiveSelected.equals(key, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                                            border = androidx.compose.foundation.BorderStroke(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) AceGreen else Color(0xFFCBD5E1)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onSelectLanguage(key) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(
                                                    selected = isSelected,
                                                    onClick = { onSelectLanguage(key) },
                                                    colors = RadioButtonDefaults.colors(selectedColor = AceGreen),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = getDisplay(key),
                                                    fontFamily = FontFamily.Default,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 13.sp,
                                                    color = if (isSelected) Color(0xFF065F46) else Color(0xFF334155),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Start Test CTA Button in Tactile 3D Sky Blue
                    val startBtnLangText = effectiveSelected
                    Tactile3DButton(
                        text = "Start Test in $startBtnLangText",
                        onClick = { onStartTest(effectiveSelected) },
                        icon = Icons.Default.PlayArrow,
                        height = 52.dp,
                        fontSize = 15.sp,
                        useMinecraftFont = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * Screen 2: Active Mock Test Question Screen
 * Clean, standard, simple font for high exam readability with instant language toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveMockTestQuestionScreen(
    config: MockTestConfig,
    state: TestState,
    questions: List<MockTestQuestion>,
    engine: MockTestEngine,
    onLanguageChange: (String) -> Unit,
    formatTime: (Int) -> String,
    onOpenGrid: () -> Unit,
    onClose: () -> Unit
) {
    var showSubmitConfirmPopup by remember { mutableStateOf(false) }
    val currentQ = questions.getOrNull(state.currentQuestionIndex) ?: questions.firstOrNull()
    val subjects = remember(questions) { questions.map { it.subject }.distinct() }
    val currentSubject = currentQ?.subject ?: "General"
    val selectedTabIndex = subjects.indexOf(currentSubject).coerceAtLeast(0)

    // Language resolution: Show ONLY the active single language strictly from config.languages
    val availableLanguages = remember(config.languages) {
        config.languages.map { com.example.util.LanguageUtils.normalizeLanguage(it) }.distinct().ifEmpty { listOf("English") }
    }
    val activeLang = remember(state.currentLanguage, availableLanguages) {
        availableLanguages.firstOrNull { com.example.util.LanguageUtils.matchesLanguage(it, state.currentLanguage) }
            ?: availableLanguages.first()
    }
    val questionText = currentQ?.getTextForLanguage(activeLang) ?: ""
    val optionsList = currentQ?.getOptionsForLanguage(activeLang) ?: emptyList()
    val selectedOptionIndex = currentQ?.let { state.answers[it.id] ?: state.answers[it.baseId] }

    var showPauseConfirmDialog by remember { mutableStateOf(false) }
    var showCalculatorDialog by remember { mutableStateOf(false) }
    var languageMenuExpanded by remember { mutableStateOf(false) }
    var zoomImageUrl by remember { mutableStateOf<String?>(null) }

    if (zoomImageUrl != null) {
        Dialog(onDismissRequest = { zoomImageUrl = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Diagram / Image View",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AceTextDark
                        )
                        IconButton(onClick = { zoomImageUrl = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = AceTextDark)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = zoomImageUrl,
                            contentDescription = "Zoomed Question or Option Image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 460.dp)
                        )
                    }
                }
            }
        }
    }

    if (showPauseConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPauseConfirmDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Pause, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Pause Test?", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AceTextDark)
                        Text("Time: ${formatTime(state.timeLeftSeconds)} remaining", fontSize = 12.sp, color = AceTextMuted)
                    }
                }
            },
            text = {
                Text(
                    text = "Your test progress and all selected answers will be safely paused. You can resume this test from where you left off anytime.",
                    fontSize = 13.sp,
                    color = AceTextDark,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseConfirmDialog = false
                        engine.pauseTest()
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pause & Exit", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showPauseConfirmDialog = false },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Continue", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Scaffold(
        containerColor = AceBackground,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(Color.Black)
                )
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Back, Real Test Title & Subject
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            IconButton(onClick = { showPauseConfirmDialog = true }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = AceTextDark)
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = config.title,
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = AceTextDark,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val cleanHeaderSubj = config.subject.trim().takeIf {
                                        it.isNotBlank() && !it.equals("General", ignoreCase = true) && !it.equals("Pass", ignoreCase = true)
                                    }
                                    if (cleanHeaderSubj != null) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFFE0E7FF),
                                            modifier = Modifier.weight(1f, fill = false)
                                        ) {
                                            Text(
                                                text = cleanHeaderSubj,
                                                fontFamily = FontFamily.Default,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF3730A3),
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.wrapContentWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Timer,
                                            contentDescription = null,
                                            tint = if (state.timeLeftSeconds < 300) Color(0xFFE53935) else AceGreenDark,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = formatTime(state.timeLeftSeconds),
                                            fontFamily = FontFamily.Default,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (state.timeLeftSeconds < 300) Color(0xFFE53935) else AceGreenDark
                                        )
                                    }
                                }
                            }
                        }

                        // Actions: Language Switcher & Grid
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                        // Instant Language Switcher Button (shows ONLY languages available in this test)
                        if (availableLanguages.isNotEmpty()) {
                            Surface(
                                onClick = { languageMenuExpanded = true },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF0FDF4),
                                border = androidx.compose.foundation.BorderStroke(1.5.dp, AceGreen),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Language,
                                        contentDescription = null,
                                        tint = AceGreenDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = com.example.util.LanguageUtils.getLanguageShortCode(activeLang),
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = AceGreenDark
                                    )
                                    if (availableLanguages.size > 1) {
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(
                                            Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = AceGreenDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (languageMenuExpanded) {
                                AlertDialog(
                                    onDismissRequest = { languageMenuExpanded = false },
                                    containerColor = Color.White,
                                    shape = RoundedCornerShape(20.dp),
                                    title = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFFECFDF5),
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Language,
                                                        contentDescription = null,
                                                        tint = AceGreenDark,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = "Change Language",
                                                    fontFamily = FontFamily.Default,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 18.sp,
                                                    color = Color(0xFF0F172A)
                                                )
                                                Text(
                                                    text = if (availableLanguages.size == 1) "1 language available in this test" else "Select preferred exam medium (${availableLanguages.size} available)",
                                                    fontFamily = FontFamily.Default,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF15803D)
                                                )
                                            }
                                        }
                                    },
                                    text = {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 360.dp)
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Tap a language to switch. Your answered questions are safely saved.",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 12.sp,
                                                color = Color(0xFF475569)
                                            )

                                            availableLanguages.forEach { lang ->
                                                val isSelected = com.example.util.LanguageUtils.matchesLanguage(activeLang, lang)
                                                val displayName = com.example.util.LanguageUtils.getLanguageDisplayName(lang)

                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (isSelected) Color(0xFFECFDF5) else Color(0xFFF8FAFC),
                                                    border = androidx.compose.foundation.BorderStroke(
                                                        width = if (isSelected) 2.dp else 1.5.dp,
                                                        color = if (isSelected) AceGreen else Color(0xFFCBD5E1)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            onLanguageChange(lang)
                                                            languageMenuExpanded = false
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                                    .background(if (isSelected) AceGreen else Color(0xFFE2E8F0)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                if (isSelected) {
                                                                    Icon(
                                                                        Icons.Default.Check,
                                                                        contentDescription = null,
                                                                        tint = Color.White,
                                                                        modifier = Modifier.size(15.dp)
                                                                    )
                                                                } else {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(8.dp)
                                                                            .clip(CircleShape)
                                                                            .background(Color(0xFF64748B))
                                                                    )
                                                                }
                                                            }

                                                            Spacer(modifier = Modifier.width(12.dp))

                                                            Column {
                                                                Text(
                                                                    text = displayName,
                                                                    fontFamily = FontFamily.Default,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 15.sp,
                                                                    color = if (isSelected) Color(0xFF14532D) else Color(0xFF0F172A)
                                                                )
                                                                Text(
                                                                    text = if (isSelected) "Active language" else "Tap to switch",
                                                                    fontFamily = FontFamily.Default,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = if (isSelected) Color(0xFF15803D) else Color(0xFF475569)
                                                                )
                                                            }
                                                        }

                                                        if (isSelected) {
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = AceGreen
                                                            ) {
                                                                Text(
                                                                    text = "SELECTED",
                                                                    fontFamily = FontFamily.Default,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 10.sp,
                                                                    color = Color.White,
                                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                                )
                                                            }
                                                        } else {
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = Color(0xFFF1F5F9),
                                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1))
                                                            ) {
                                                                Text(
                                                                    text = "SWITCH",
                                                                    fontFamily = FontFamily.Default,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 10.sp,
                                                                    color = Color(0xFF1E293B),
                                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        Button(
                                            onClick = { languageMenuExpanded = false },
                                            colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "Close",
                                                fontFamily = FontFamily.Default,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        // In-Test Calculator Button (Testbook-style, shown when enabled for this test or Remote Config)
                        val globalCalcOverride by com.example.data.RemoteConfigManager.globalCalculatorOverride.collectAsState()
                        if (config.showCalculator || globalCalcOverride) {
                            IconButton(onClick = { showCalculatorDialog = true }) {
                                Icon(Icons.Default.Calculate, contentDescription = "Calculator", tint = AceTextDark)
                            }
                        }

                        // Question Palette Grid Button
                        IconButton(onClick = onOpenGrid) {
                            Icon(Icons.Default.GridView, contentDescription = "Question Palette", tint = AceTextDark)
                        }
                    }
                }
            }
        }
    }
    ) { padding ->
        if (showCalculatorDialog) {
            com.example.ui.components.InTestCalculatorDialog(onDismiss = { showCalculatorDialog = false })
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Section Tabs at the top of the test screen whenever questions have section/subject labels
            val showSectionTabs = subjects.size > 1 ||
                (subjects.size == 1 && subjects.first().isNotBlank() && !subjects.first().equals("General", ignoreCase = true))
            if (showSectionTabs) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color.White,
                    contentColor = AceGreen,
                    edgePadding = 12.dp,
                    indicator = { tabPositions ->
                        if (selectedTabIndex < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                                color = AceGreen
                            )
                        }
                    }
                ) {
                    subjects.forEachIndexed { index, subj ->
                        val sectionQCount = questions.count { it.subject == subj }
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = {
                                val firstQIndex = questions.indexOfFirst { it.subject == subj }
                                if (firstQIndex != -1) engine.jumpToQuestion(firstQIndex)
                            },
                            text = {
                                Text(
                                    text = if (subjects.size > 1) "$subj ($sectionQCount)" else subj,
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
            }

            // Question & Options Area
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Question Header Tag Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question ${state.currentQuestionIndex + 1} of ${questions.size}",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AceGreenDark,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val status = currentQ?.let { state.questionStatuses[it.id] ?: state.questionStatuses[it.baseId] } ?: QuestionStatus.NOT_VISITED
                        val (statusText, statusColor) = when (status) {
                            QuestionStatus.ANSWERED -> "Answered" to AceGreen
                            QuestionStatus.MARKED_FOR_REVIEW -> "Marked for Review" to Color(0xFFF59E0B)
                            QuestionStatus.UNANSWERED -> "Not Answered" to Color(0xFFEF4444)
                            QuestionStatus.NOT_VISITED -> "Not Visited" to Color.Gray
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = statusText,
                                fontFamily = FontFamily.Default,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Question Text (Native Compose Text + automatic KaTeX Math Rendering when LaTeX is present)
                    com.example.ui.components.MathTextView(
                        text = questionText,
                        fontFamily = FontFamily.Default,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AceTextDark,
                        lineHeight = 26.sp
                    )

                    // Question Image (with tap-to-zoom support)
                    if (!currentQ?.imageUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        UniversalQuestionImage(
                            imageUrl = currentQ?.imageUrl,
                            contentDescription = "Question Image",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Options List (Single language)
                    optionsList.forEachIndexed { optIndex, optText ->
                        val isChosen = selectedOptionIndex == optIndex
                        val optionLabel = ('A'.code + optIndex).toChar().toString()
                        val optImg = currentQ?.optionImages?.getOrNull(optIndex)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { currentQ?.let { engine.selectOption(it.id, optIndex) } },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChosen) Color(0xFFF0FDF4) else Color.White,
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (isChosen) 2.dp else 1.dp,
                                color = if (isChosen) AceGreen else Color(0xFFE2E8F0)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(if (isChosen) AceGreen else Color(0xFFF1F5F9))
                                            .border(
                                                width = 1.dp,
                                                color = if (isChosen) AceGreen else Color(0xFFCBD5E1),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = optionLabel,
                                            fontFamily = FontFamily.Default,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (isChosen) Color.White else AceTextDark
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    if (optText.isNotBlank()) {
                                        Text(
                                            text = optText,
                                            fontFamily = FontFamily.Default,
                                            fontSize = 15.sp,
                                            fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isChosen) AceGreenDark else AceTextDark,
                                            lineHeight = 22.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = AceGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Option Image (if present)
                                if (!optImg.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    UniversalQuestionImage(
                                        imageUrl = optImg,
                                        contentDescription = "Option $optionLabel Image",
                                        modifier = Modifier.fillMaxWidth(),
                                        minHeight = 80.dp,
                                        maxHeight = 160.dp
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Navigation & Actions Bar
                Column {
                    HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Previous Button
                        TextButton(
                            onClick = { engine.previousQuestion() },
                            enabled = state.currentQuestionIndex > 0,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Previous",
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                color = if (state.currentQuestionIndex > 0) AceTextDark else Color.LightGray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Right-side actions: Mark, Clear, Save & Next
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Clear response button if question is answered
                            if (selectedOptionIndex != null) {
                                TextButton(
                                    onClick = {
                                        currentQ?.let { engine.clearResponse(it.id) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "Clear",
                                        fontFamily = FontFamily.Default,
                                        fontSize = 12.sp,
                                        color = AceTextMuted,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                            }

                            // Mark for review
                            OutlinedButton(
                                onClick = { engine.markAndNext() },
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Mark",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF59E0B),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            val isLast = state.currentQuestionIndex >= questions.size - 1

                            Button(
                                onClick = {
                                    if (isLast) {
                                        engine.saveAndNext()
                                        showSubmitConfirmPopup = true
                                    } else {
                                        engine.saveAndNext()
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (isLast) "Submit Test" else "Save & Next",
                                    fontFamily = FontFamily.Default,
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

        // Test Submission Confirmation Dialog
        if (showSubmitConfirmPopup) {
            AlertDialog(
                onDismissRequest = { showSubmitConfirmPopup = false },
                containerColor = Color.White,
                titleContentColor = AceTextDark,
                textContentColor = Color(0xFF475569),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, tint = AceGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Submit Test?",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = AceTextDark
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Review your attempt summary before submitting:",
                            fontFamily = FontFamily.Default,
                            fontSize = 13.sp,
                            color = Color(0xFF475569)
                        )

                        Surface(
                            color = Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Questions:", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text("${questions.size}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AceTextDark)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Answered:", fontSize = 12.sp, color = Color(0xFF16A34A))
                                    Text("${state.answers.size}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF16A34A))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Unanswered / Skipped:", fontSize = 12.sp, color = Color(0xFFEF4444))
                                    Text("${(questions.size - state.answers.size).coerceAtLeast(0)}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFEF4444))
                                }
                                val reviewCount = state.questionStatuses.count { it.value == QuestionStatus.MARKED_FOR_REVIEW }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Marked for Review:", fontSize = 12.sp, color = Color(0xFFF59E0B))
                                    Text("$reviewCount", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFF59E0B))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Time Remaining:", fontSize = 12.sp, color = Color(0xFF2563EB))
                                    Text(formatTime(state.timeLeftSeconds), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF2563EB))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Tactile3DButton(
                        text = "Yes, Submit",
                        onClick = {
                            showSubmitConfirmPopup = false
                            engine.submitTest()
                        },
                        height = 44.dp,
                        fontSize = 13.sp,
                        shapeRadius = 12.dp,
                        useMinecraftFont = false
                    )
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showSubmitConfirmPopup = false },
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Text("Review", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF475569))
                    }
                }
            )
        }
    }
}

/**
 * Screen 3: Comprehensive Result & Review Screen
 * Clean simple font, score breakdown, performance analytics, and question-by-question explanations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestResultReviewScreen(
    repository: AppRepository,
    config: MockTestConfig,
    state: TestState,
    engine: MockTestEngine,
    attemptHistory: List<TestAttemptRecord>,
    onReattempt: () -> Unit,
    onViewHistory: () -> Unit,
    onClose: () -> Unit
) {
    val evaluation = remember(state, config) { engine.evaluateTest() }
    var selectedSectionTab by remember { mutableIntStateOf(0) } // 0 = Performance Overview, 1 = Question Review & Solutions
    var reviewFilter by remember { mutableStateOf("All") } // "All", "Correct", "Wrong", "Unattempted"
    var solutionLanguage by remember { mutableStateOf(state.currentLanguage) }
    var zoomImageUrl by remember { mutableStateOf<String?>(null) }

    if (zoomImageUrl != null) {
        Dialog(onDismissRequest = { zoomImageUrl = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Diagram / Image View",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AceTextDark
                        )
                        IconButton(onClick = { zoomImageUrl = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = AceTextDark)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = zoomImageUrl,
                            contentDescription = "Zoomed Question or Option Image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 460.dp)
                        )
                    }
                }
            }
        }
    }

    val activeReviewQuestions = remember(solutionLanguage, config) {
        config.getQuestionsForLanguage(solutionLanguage)
    }

    val filteredQuestions = remember(reviewFilter, activeReviewQuestions, state.answers) {
        activeReviewQuestions.filterIndexed { idx, q ->
            val ans = state.answers[q.id]
                ?: state.answers[q.baseId]
                ?: state.answers["q${idx + 1}"]
                ?: state.answers[idx.toString()]
            when (reviewFilter) {
                "Correct" -> ans == q.correctOptionIndex
                "Wrong" -> ans != null && ans != q.correctOptionIndex
                "Unattempted" -> ans == null
                else -> true
            }
        }
    }

    val formatDuration: (Int) -> String = { totalSecs ->
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }

    Scaffold(
        containerColor = AceBackground,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(Color.Black)
                )
                Surface(
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = AceTextDark)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.title,
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = AceTextDark,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Result & Solution Analysis",
                                fontFamily = FontFamily.Default,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreenDark
                            )
                        }
                        TextButton(onClick = onViewHistory) {
                            Icon(Icons.Default.History, contentDescription = null, tint = AceGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("History", fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, color = AceGreen)
                        }
                    }
                }

                // Two-Tab Switcher: Scorecard | Solutions Review
                TabRow(
                    selectedTabIndex = selectedSectionTab,
                    containerColor = Color.White,
                    contentColor = AceGreen
                ) {
                    Tab(
                        selected = selectedSectionTab == 0,
                        onClick = { selectedSectionTab = 0 },
                        text = {
                            Text(
                                text = "Scorecard",
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    Tab(
                        selected = selectedSectionTab == 1,
                        onClick = { selectedSectionTab = 1 },
                        text = {
                            Text(
                                text = "Solutions (${activeReviewQuestions.size})",
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
            }
        }
    ) { padding ->
        val questionIndexById = remember(activeReviewQuestions) {
            activeReviewQuestions.withIndex().associate { (i, question) -> question.id to i }
        }
        val savedQuestionsList by com.example.data.SavedQuestionsManager.savedQuestions.collectAsState()
        val savedQuestionIdsSet = remember(savedQuestionsList) {
            savedQuestionsList.mapTo(HashSet(savedQuestionsList.size)) { it.id }
        }
        val reviewCtx = androidx.compose.ui.platform.LocalContext.current

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selectedSectionTab == 0) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))

                    // SECTION A: Clean Performance Scorecard Card
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val motivationalText = when {
                                evaluation.percentage >= 80.0 -> "Outstanding! You Aced It"
                                evaluation.percentage >= 50.0 -> "Good Job! Keep Practicing"
                                else -> "Keep Pushing! Review Solutions"
                            }

                            Text(
                                text = motivationalText,
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = AceGreenDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Final Score X / Total Marks
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = evaluation.scoreFormatted,
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 44.sp,
                                    color = AceGreen
                                )
                                Text(
                                    text = " / ${evaluation.maxMarksFormatted} Marks",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = AceTextMuted,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            // Percentage, Accuracy & Time Taken Pills
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFDCFCE7)) {
                                    Text(
                                        text = "${evaluation.percentageFormatted}%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF15803D),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFE0F2FE)) {
                                    Text(
                                        text = "Accuracy ${evaluation.accuracyPercentage}%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0369A1),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFF1F5F9)) {
                                    Text(
                                        text = formatDuration(evaluation.timeSpentSeconds),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF334155),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            val negEnabled = config.hasNegativeMarking && evaluation.negativeMarks > 0.0
                            val negSchemeStr = if (negEnabled) "-${config.negativeMarksFormatted}" else "No Negative (0)"

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF8FAFC),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Marking Scheme",
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B),
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "+${config.marksPerCorrectFormatted} Correct • $negSchemeStr",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceTextDark,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Positive Marks",
                                            fontSize = 12.sp,
                                            color = Color(0xFF16A34A),
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "+${evaluation.positiveMarksFormatted} (${evaluation.correctCount} × +${config.marksPerCorrectFormatted})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF16A34A),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Negative Deducted",
                                            fontSize = 12.sp,
                                            color = Color(0xFFDC2626),
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (negEnabled) "-${evaluation.negativeMarksFormatted} (${evaluation.incorrectCount} × -${config.negativeMarksFormatted})" else "0 (Off)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (negEnabled) Color(0xFFDC2626) else Color(0xFF64748B),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Final Score",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceTextDark,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${evaluation.scoreFormatted} / ${evaluation.maxMarksFormatted} (${evaluation.percentageFormatted}%)",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = AceGreenDark,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (!LocalModeConfig.OFFLINE_CATALOG_ONLY) {
                                Spacer(modifier = Modifier.height(12.dp))
                                com.example.ui.components.TestLeaderboardCard(
                                    repository = repository,
                                    testId = config.testId,
                                    currentUserScore = evaluation.score,
                                    currentUserMaxMarks = evaluation.maxMarks,
                                    currentUserAccuracy = evaluation.accuracyPercentage,
                                    currentUserTimeSeconds = evaluation.timeSpentSeconds
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                            Spacer(modifier = Modifier.height(14.dp))

                            // Equal-width Breakdown Tiles: Correct, Wrong, Skipped, Accuracy
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ResultStatBox(
                                    label = "Correct",
                                    value = "${evaluation.correctCount}",
                                    color = Color(0xFF16A34A),
                                    icon = Icons.Default.Check,
                                    modifier = Modifier.weight(1f)
                                )
                                ResultStatBox(
                                    label = "Wrong",
                                    value = "${evaluation.incorrectCount}",
                                    color = Color(0xFFEF4444),
                                    icon = Icons.Default.Close,
                                    modifier = Modifier.weight(1f)
                                )
                                ResultStatBox(
                                    label = "Skipped",
                                    value = "${evaluation.unattemptedCount}",
                                    color = Color(0xFF64748B),
                                    icon = Icons.Default.HelpOutline,
                                    modifier = Modifier.weight(1f)
                                )
                                ResultStatBox(
                                    label = "Accuracy",
                                    value = "${evaluation.accuracyPercentage}%",
                                    color = Color(0xFF0288D1),
                                    icon = Icons.Default.CheckCircle,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { selectedSectionTab = 1 },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AceGreen),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Solutions",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                OutlinedButton(
                                    onClick = onReattempt,
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.5.dp, AceGreen),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = AceGreen, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Re-attempt",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceGreen,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            if (evaluation.incorrectCount > 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        reviewFilter = "Wrong"
                                        selectedSectionTab = 1
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFDC2626)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Review Wrong Questions (${evaluation.incorrectCount})",
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFDC2626),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Attempt History & Progress Comparison Card
                if (attemptHistory.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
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
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = AceGreen, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Attempt History & Progress",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = AceTextDark,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Total Attempts: ${attemptHistory.size}",
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }

                                    if (attemptHistory.size >= 2) {
                                        val firstAtt = attemptHistory.first()
                                        val latestAtt = attemptHistory.last()
                                        val diff = latestAtt.score - firstAtt.score
                                        val diffLabel = if (diff >= 0.0) "+${String.format(Locale.US, "%.2f", diff).trimEnd('0').trimEnd('.')} Marks" else "${String.format(Locale.US, "%.2f", diff).trimEnd('0').trimEnd('.')} Marks"
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (diff >= 0.0) Color(0xFFDCFCE7) else Color(0xFFFEF2F2)
                                        ) {
                                            Text(
                                                text = diffLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (diff >= 0.0) Color(0xFF15803D) else Color(0xFFDC2626),
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                attemptHistory.reversed().take(5).forEachIndexed { idx, att ->
                                    val attemptNum = att.attemptNumber.takeIf { it > 0 } ?: (attemptHistory.size - idx)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (idx == 0) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (idx == 0) AceGreen.copy(alpha = 0.4f) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 10.dp)
                                            ) {
                                                Text(
                                                    text = "Attempt #$attemptNum" + if (idx == 0) " (Latest)" else "",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = AceTextDark,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${att.dateFormatted} • ${att.correctCount} Right • ${att.incorrectCount} Wrong • ${att.unattemptedCount} Left",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${att.scoreFormatted} / ${att.maxMarksFormatted}",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.5.sp,
                                                    color = AceGreenDark,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = "${att.percentageFormatted}% (${att.accuracyPercentage}% Acc)",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AceGreen,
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
                }
            }

            // SECTION B: Question-by-Question Review & Detailed Solutions (always shown on Tab 1, and also below Overview on Tab 0)
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val solutionLanguages = remember(config.languages) {
                        config.languages.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { listOf("English") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question-by-Question Review & Solutions",
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = AceTextDark,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )

                        // Language Toggle for Solutions
                        if (solutionLanguages.size > 1) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFE2E8F0))
                                    .padding(2.dp)
                            ) {
                                solutionLanguages.forEach { lang ->
                                    val isSelected = com.example.util.LanguageUtils.matchesLanguage(solutionLanguage, lang)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) AceGreen else Color.Transparent)
                                            .clickable { solutionLanguage = lang }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = com.example.util.LanguageUtils.getLanguageShortCode(lang),
                                            fontFamily = FontFamily.Default,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (isSelected) Color.White else Color(0xFF1E293B)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Filter chips: All Questions, Correct, Wrong, Unattempted
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "All" to "All Questions (${activeReviewQuestions.size})",
                            "Correct" to "Correct (${evaluation.correctCount})",
                            "Wrong" to "Wrong (${evaluation.incorrectCount})",
                            "Unattempted" to "Unattempted (${evaluation.unattemptedCount})"
                        ).forEach { (key, title) ->
                            val isSelected = reviewFilter == key
                            FilterChip(
                                selected = isSelected,
                                onClick = { reviewFilter = key },
                                label = {
                                    Text(
                                        text = title,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AceGreen.copy(alpha = 0.15f),
                                    selectedLabelColor = AceGreenDark
                                )
                            )
                        }
                    }
                }
            }

            // Questions List with Solutions & Explanations
            items(
                items = filteredQuestions,
                key = { q -> "${q.id}_${q.baseId}_${q.questionNumber}_${q.textByLang.hashCode()}" },
                contentType = { "review_question" }
            ) { q ->
                val qIndex = questionIndexById[q.id] ?: 0
                val userChoice = state.answers[q.id]
                    ?: state.answers[q.baseId]
                    ?: state.answers["q${qIndex + 1}"]
                    ?: state.answers[qIndex.toString()]
                val isCorrect = userChoice == q.correctOptionIndex
                val isSkipped = userChoice == null

                val qText = remember(q.id, solutionLanguage) { q.getTextForLanguage(solutionLanguage) }
                val qOpts = remember(q.id, solutionLanguage) { q.getOptionsForLanguage(solutionLanguage) }
                val qExp = remember(q.id, solutionLanguage) { q.getExplanationForLanguage(solutionLanguage) }
                val cleanQSubj = q.subject.takeIf { !it.equals("Pass", ignoreCase = true) } ?: "General"

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Question Header
                        val saveKey = "${config.testId}_${q.id}"
                        val isQuestionSaved = saveKey in savedQuestionIdsSet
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
                                    text = "Q${qIndex + 1}. [$cleanQSubj]",
                                    fontFamily = FontFamily.Default,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = AceGreenDark,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(
                                    onClick = {
                                        val nowSaved = com.example.data.SavedQuestionsManager.toggleSave(
                                            reviewCtx,
                                            com.example.data.SavedQuestionItem(
                                                id = saveKey,
                                                testId = config.testId,
                                                testTitle = config.title,
                                                questionText = qText,
                                                options = qOpts,
                                                correctOptionIndex = q.correctOptionIndex,
                                                explanation = qExp.orEmpty()
                                            )
                                        )
                                        android.widget.Toast.makeText(
                                            reviewCtx,
                                            if (nowSaved) "Question saved to Vault" else "Removed from Saved",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isQuestionSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "Save Question",
                                        tint = if (isQuestionSaved) AceGreen else Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            val badgeColor = when {
                                isSkipped -> Color(0xFF64748B)
                                isCorrect -> Color(0xFF16A34A)
                                else -> Color(0xFFEF4444)
                            }
                            val badgeLabel = when {
                                isSkipped -> "Skipped (0)"
                                isCorrect -> "Correct (+${config.marksPerCorrectFormatted})"
                                else -> if (config.hasNegativeMarking && config.negativeMarks > 0.0) {
                                    "Wrong (-${config.negativeMarksFormatted})"
                                } else {
                                    "Wrong (0)"
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    fontFamily = FontFamily.Default,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Question Text
                        Text(
                            text = qText,
                            fontFamily = FontFamily.Default,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = AceTextDark,
                            lineHeight = 22.sp
                        )

                        // Question Image (if present, with tap-to-zoom)
                        if (q.imageUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            UniversalQuestionImage(
                                imageUrl = q.imageUrl,
                                contentDescription = "Question Image",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // All 4 Options (A, B, C, D) with Green & Red Highlighting
                        qOpts.forEachIndexed { optIndex, optText ->
                            val isCorrectAnswer = optIndex == q.correctOptionIndex
                            val isUserSelected = userChoice == optIndex
                            val optImg = q.optionImages.getOrNull(optIndex)

                            val (optBg, optBorder, textColor) = when {
                                isCorrectAnswer -> Triple(Color(0xFFF0FDF4), Color(0xFF16A34A), Color(0xFF14532D))
                                isUserSelected && !isCorrect -> Triple(Color(0xFFFEF2F2), Color(0xFFEF4444), Color(0xFF991B1B))
                                else -> Triple(Color(0xFFF8FAFC), Color(0xFFE2E8F0), AceTextDark)
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = optBg,
                                border = androidx.compose.foundation.BorderStroke(
                                    if (isCorrectAnswer || isUserSelected) 1.5.dp else 1.dp,
                                    optBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val optLetter = ('A'.code + optIndex).toChar().toString()
                                        Text(
                                            text = "$optLetter.",
                                            fontFamily = FontFamily.Default,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = textColor
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (optText.isNotBlank()) {
                                            Text(
                                                text = optText,
                                                fontFamily = FontFamily.Default,
                                                fontSize = 14.sp,
                                                fontWeight = if (isCorrectAnswer || isUserSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = textColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                        if (isCorrectAnswer) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Correct",
                                                fontFamily = FontFamily.Default,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color(0xFF16A34A)
                                            )
                                        } else if (isUserSelected) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Your Answer",
                                                fontFamily = FontFamily.Default,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = Color(0xFFEF4444)
                                            )
                                        }
                                    }

                                    // Option Image (if present)
                                    if (!optImg.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        UniversalQuestionImage(
                                            imageUrl = optImg,
                                            contentDescription = "Option ${('A'.code + optIndex).toChar()} Image",
                                            modifier = Modifier.fillMaxWidth(),
                                            minHeight = 80.dp,
                                            maxHeight = 160.dp
                                        )
                                    }
                                }
                            }
                        }

                        // Dedicated Solution / Explanation Box
                        val correctLetter = ('A'.code + q.correctOptionIndex.coerceIn(0, 3)).toChar()
                        val correctOptText = qOpts.getOrNull(q.correctOptionIndex).orEmpty()
                        val explanationDisplay = if (!qExp.isNullOrBlank()) {
                            qExp
                        } else {
                            "Correct Option: ($correctLetter) $correctOptText"
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF0FDF4),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBF7D0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = AceGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Solution / Explanation:",
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = AceGreenDark
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = explanationDisplay,
                                    fontFamily = FontFamily.Default,
                                    fontSize = 13.sp,
                                    color = AceTextDark,
                                    lineHeight = 19.sp
                                )

                                // Solution Media / Clip (3D Cube Clip / Diagram)
                                val solMediaUrl = q.explanationImageUrl.ifBlank {
                                    if (isVideoMediaUrl(q.imageUrl)) q.imageUrl else ""
                                }
                                if (solMediaUrl.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val isSolVideo = isVideoMediaUrl(solMediaUrl)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (isSolVideo) Icons.Default.PlayArrow else Icons.Default.Image,
                                            contentDescription = null,
                                            tint = AceGreen,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isSolVideo) "Solution Video / 3D Clip (Tap to Play):" else "Solution Media (Tap to Zoom):",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = AceGreenDark
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    UniversalQuestionImage(
                                        imageUrl = solMediaUrl,
                                        contentDescription = "Solution Media",
                                        modifier = Modifier.fillMaxWidth(),
                                        minHeight = 140.dp,
                                        maxHeight = 260.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ResultStatBox(
    label: String,
    value: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = color,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = label,
                fontFamily = FontFamily.Default,
                fontSize = 10.sp,
                color = AceTextMuted,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ExamMetricItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = AceGreen, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            fontFamily = FontFamily.Default,
            fontSize = 11.sp,
            color = AceTextMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = AceTextDark,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InstructionBullet(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("• ", fontFamily = FontFamily.Default, color = AceGreen, fontWeight = FontWeight.Bold)
        Text(
            text = text,
            fontFamily = FontFamily.Default,
            fontSize = 12.sp,
            color = AceTextDark,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun SimpleLegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            fontFamily = FontFamily.Default,
            fontSize = 11.sp,
            color = AceTextDark
        )
    }
}

@Composable
private fun ComparativeBar(
    title: String,
    score: Double,
    max: Double,
    barColor: Color,
    badge: String
) {
    val fraction = (score / max).toFloat().coerceIn(0.05f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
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
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = barColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Text(
                text = "%.1f / %.0f".format(score, max),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = barColor,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Custom filled progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(Color(0xFFF1F5F9))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}
