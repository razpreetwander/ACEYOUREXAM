package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.AdMobManager
import java.util.Locale

enum class TestCategoryType {
    MOCK_TEST,
    PRACTICE_TEST,
    PYQ,
    CUSTOM_FOLDER
}

data class TestItem(
    val id: String,
    val title: String,
    val duration: String,
    val durationMinutes: Int = 60,
    val timeLimitMinutes: Int = durationMinutes,
    val questions: Int = 100,
    val totalQuestions: Int = questions,
    val isAttempted: Boolean = false,
    val isLocked: Boolean = false,
    val type: String = "Mock Test",
    val subject: String = "",
    val topic: String = "",
    val year: String = "",
    val scoreBadge: String? = null,
    val positiveMarks: Double = 1.0,
    val marksPerCorrect: Double = positiveMarks,
    val negativeMarks: Double = 0.0,
    val hasNegativeMarking: Boolean = negativeMarks > 0.0,
    val totalMarks: Double = 100.0,
    val maximumMarks: Double = totalMarks,
    val categoryType: TestCategoryType = TestCategoryType.MOCK_TEST,
    val folderName: String = "",
    val folderFirestorePath: String = "",
    val folderPath: String = "",
    val folderId: String = "",
    val batch: String = "",
    val pyqBadge: String? = null,
    val createdAtMillis: Long = 0L,
    val testNumber: Int = 0,
    val alternateIds: List<String> = emptyList(),
    val isPaid: Boolean = false,
    val price: Int = 0,
    val seriesName: String = ""
) {
    val marksPerCorrectFormatted: String
        get() = try { if (marksPerCorrect % 1.0 == 0.0) marksPerCorrect.toInt().toString() else String.format(Locale.US, "%.2f", marksPerCorrect).trimEnd('0').trimEnd('.') } catch (_: Exception) { "1" }

    val negativeMarksFormatted: String
        get() = try { if (negativeMarks % 1.0 == 0.0) negativeMarks.toInt().toString() else String.format(Locale.US, "%.2f", negativeMarks).trimEnd('0').trimEnd('.') } catch (_: Exception) { "0" }

    val totalMarksFormatted: String
        get() = try { if (totalMarks % 1.0 == 0.0) totalMarks.toInt().toString() else String.format(Locale.US, "%.2f", totalMarks).trimEnd('0').trimEnd('.') } catch (_: Exception) { "100" }

    val priceFormatted: String
        get() = "₹$price"
}

/**
 * Dynamic Exam & Folder Hierarchy Screen driven by Firestore `app_directory`,
 * `admin_submissions`, and `tests`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamTestsListScreen(
    examName: String,
    examIconType: String,
    onBack: () -> Unit,
    onAttemptTest: (String) -> Unit,
    repository: AppRepository? = null,
    isSubjectMode: Boolean = false
) {
    if (isSubjectMode) {
        val initialSubject = if (examName.equals("All Subjects", ignoreCase = true) || examName.equals("all_subjects", ignoreCase = true)) "" else examName
        SubjectWiseHierarchyScreen(
            initialSubjectName = initialSubject,
            repository = repository,
            onBack = onBack,
            onAttemptTest = onAttemptTest
        )
        return
    }

    val db = remember(repository) {
        repository?.db ?: run {
            try {
                val dbId = com.google.firebase.FirebaseApp.getInstance().applicationContext.getString(com.example.R.string.firestore_database_id)
                if (dbId.isNotBlank() && dbId != "(default)") {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
                } else {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                }
            } catch (_: Exception) {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
            }
        }
    }
    val savedAttempts by repository?.testAttempts?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val allNodes by repository?.fileSystemNodes?.collectAsState() ?: remember { mutableStateOf(emptyList()) }

    val rootExamNode = remember(examName, allNodes) {
        val cleanCatSlug = cleanSlug(examName)
        val targetExamPath = "Competitive / ${examName.trim()}"
        allNodes.firstOrNull { node ->
            node.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                node.depth == 2 && (
                    FolderStructureSyncService.pathsMatch(node.fullPath, targetExamPath) ||
                    node.title.equals(examName.trim(), ignoreCase = true) ||
                    node.id.equals(examName.trim(), ignoreCase = true) ||
                    cleanSlug(node.title) == cleanCatSlug ||
                    cleanSlug(node.id) == cleanCatSlug
                )
        }
    }

    val rootExamFullPath = remember(examName, rootExamNode) {
        rootExamNode?.fullPath?.takeIf { it.isNotBlank() }
            ?: FolderStructureSyncService.normalizeFullPath("Competitive / ${examName.trim()}")
    }

    val subExams = remember(examName, allNodes, rootExamNode, rootExamFullPath) {
        val normRootPath = FolderStructureSyncService.normalizeFullPath(rootExamFullPath)

        // Direct children where parentPath == rootExamFullPath in app_directory
        val directChildren = allNodes.filter { node ->
            val nodeFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            node.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                nodeFull.isNotBlank() &&
                !FolderStructureSyncService.pathsMatch(nodeFull, normRootPath) &&
                FolderStructureSyncService.pathsMatch(node.parentPath, normRootPath)
        }.map { node ->
            val resolvedFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            SubExamItem(
                id = node.id.ifBlank { resolvedFull },
                name = node.title,
                hindiName = node.subtitle,
                iconType = if (node.iconType.isNotBlank()) node.iconType else "folder",
                description = if (node.subtitle.isNotBlank()) node.subtitle else node.parentName.ifBlank { examName },
                fullPath = resolvedFull,
                firestorePath = node.firestorePath.ifBlank {
                    FolderStructureSyncService.buildCandidateFirestorePaths(resolvedFull, "GOVERNMENT_COMPETITIVE").firstOrNull().orEmpty()
                },
                parentPath = FolderStructureSyncService.normalizeFullPath(node.parentPath).ifBlank { normRootPath },
                parentName = node.parentName.ifBlank { examName },
                sectionType = "GOVERNMENT_COMPETITIVE",
                depth = if (node.depth > 0) node.depth else 3,
                hasChildren = node.hasChildren || node.subfolderNames.isNotEmpty(),
                subfolderNames = node.subfolderNames,
                order = node.sortOrder,
                status = node.status
            )
        }.toMutableList()

        // Also include any subfolderNames declared on the root exam node
        rootExamNode?.subfolderNames?.forEachIndexed { idx, subTitle ->
            val cleanSub = subTitle.trim()
            if (cleanSub.isNotBlank()) {
                val expectedPath = "$normRootPath / $cleanSub"
                if (directChildren.none {
                        FolderStructureSyncService.pathsMatch(it.fullPath, expectedPath) ||
                            it.name.equals(cleanSub, ignoreCase = true)
                    }) {
                    directChildren.add(
                        SubExamItem(
                            id = expectedPath.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_'),
                            name = cleanSub,
                            hindiName = "",
                            iconType = "folder",
                            description = examName,
                            fullPath = expectedPath,
                            parentPath = normRootPath,
                            parentName = examName,
                            sectionType = "GOVERNMENT_COMPETITIVE",
                            depth = 3,
                            order = 1000 + idx
                        )
                    )
                }
            }
        }

        directChildren
            .distinctBy { FolderStructureSyncService.canonicalizeFolderPath(it.fullPath) }
            .sortedWith(compareBy<SubExamItem> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    var selectedSubExam by remember(examName, isSubjectMode) {
        mutableStateOf<SubExamItem?>(null)
    }

    val subjectStack = remember(examName) { mutableStateListOf<SubExamItem>() }

    // Direct child folders of the currently selected folder in app_directory (parentPath == selectedFolder.fullPath)
    val nestedSubjects = remember(selectedSubExam, allNodes, rootExamFullPath) {
        val currentSub = selectedSubExam ?: return@remember emptyList<SubExamItem>()
        val normCurrentPath = FolderStructureSyncService.normalizeFullPath(
            currentSub.fullPath.ifBlank { "$rootExamFullPath / ${currentSub.name}" }
        )

        val children = allNodes.filter { node ->
            val nodeFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            node.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                nodeFull.isNotBlank() &&
                !FolderStructureSyncService.pathsMatch(nodeFull, normCurrentPath) &&
                FolderStructureSyncService.pathsMatch(node.parentPath, normCurrentPath)
        }.map { node ->
            val resolvedFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            SubExamItem(
                id = node.id.ifBlank { resolvedFull },
                name = node.title,
                hindiName = node.subtitle,
                iconType = if (node.iconType.isNotBlank()) node.iconType else "folder",
                description = if (node.subtitle.isNotBlank()) node.subtitle else node.parentName.ifBlank { currentSub.name },
                fullPath = resolvedFull,
                firestorePath = node.firestorePath.ifBlank {
                    FolderStructureSyncService.buildCandidateFirestorePaths(resolvedFull, "GOVERNMENT_COMPETITIVE").firstOrNull().orEmpty()
                },
                parentPath = normCurrentPath,
                parentName = currentSub.name,
                sectionType = "GOVERNMENT_COMPETITIVE",
                depth = if (node.depth > 0) node.depth else (currentSub.depth + 1),
                hasChildren = node.hasChildren || node.subfolderNames.isNotEmpty(),
                subfolderNames = node.subfolderNames,
                order = node.sortOrder,
                status = node.status
            )
        }.toMutableList()

        // Also check if currentSub or its matching node in allNodes has subfolderNames
        val currentNodeInAll = allNodes.firstOrNull {
            it.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                FolderStructureSyncService.pathsMatch(it.fullPath, normCurrentPath)
        }
        val extraSubNames = (currentSub.subfolderNames + (currentNodeInAll?.subfolderNames ?: emptyList())).distinct()
        extraSubNames.forEachIndexed { idx, subName ->
            val cleanSub = subName.trim()
            if (cleanSub.isNotBlank()) {
                val expectedPath = "$normCurrentPath / $cleanSub"
                if (children.none {
                        FolderStructureSyncService.pathsMatch(it.fullPath, expectedPath) ||
                            it.name.equals(cleanSub, ignoreCase = true)
                    }) {
                    children.add(
                        SubExamItem(
                            id = expectedPath.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_'),
                            name = cleanSub,
                            hindiName = "",
                            iconType = "folder",
                            description = currentSub.name,
                            fullPath = expectedPath,
                            parentPath = normCurrentPath,
                            parentName = currentSub.name,
                            sectionType = "GOVERNMENT_COMPETITIVE",
                            depth = currentSub.depth + 1,
                            order = 1000 + idx
                        )
                    )
                }
            }
        }

        children
            .distinctBy { FolderStructureSyncService.canonicalizeFolderPath(it.fullPath) }
            .sortedWith(compareBy<SubExamItem> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    // Active fullPath for fetching tests from admin_submissions & tests
    val activeFolderFullPath = remember(selectedSubExam, rootExamFullPath) {
        val currentSub = selectedSubExam
        if (currentSub != null) {
            FolderStructureSyncService.normalizeFullPath(
                currentSub.fullPath.ifBlank { "$rootExamFullPath / ${currentSub.name}" }
            )
        } else {
            FolderStructureSyncService.normalizeFullPath(rootExamFullPath)
        }
    }

    val activeFolderFirestorePath = remember(selectedSubExam, rootExamNode, activeFolderFullPath) {
        selectedSubExam?.firestorePath?.takeIf { it.isNotBlank() }
            ?: rootExamNode?.firestorePath?.takeIf { selectedSubExam == null && it.isNotBlank() }
            ?: FolderStructureSyncService.buildCandidateFirestorePaths(activeFolderFullPath, "GOVERNMENT_COMPETITIVE").firstOrNull().orEmpty()
    }

    val activeFolderId = remember(selectedSubExam, rootExamNode) {
        selectedSubExam?.id ?: rootExamNode?.id.orEmpty()
    }

    val activeChildFolderNames = remember(selectedSubExam, subExams, nestedSubjects) {
        if (selectedSubExam == null) {
            subExams.map { it.name }
        } else {
            nestedSubjects.map { it.name }
        }
    }

    var liveFolderTests by remember(activeFolderFullPath) { mutableStateOf<List<TestItem>>(emptyList()) }
    var isLoadingFolderTests by remember(activeFolderFullPath) { mutableStateOf(true) }

    DisposableEffect(activeFolderFullPath, activeFolderFirestorePath, activeChildFolderNames) {
        if (activeFolderFullPath.isNotBlank()) {
            isLoadingFolderTests = true
            val listener = FolderStructureSyncService.listenApprovedTestsForFullPath(
                db = db,
                fullPath = activeFolderFullPath,
                examName = examName,
                subExamName = selectedSubExam?.name ?: examName,
                firestorePath = activeFolderFirestorePath,
                folderId = activeFolderId,
                sectionType = "GOVERNMENT_COMPETITIVE",
                childFolderNames = activeChildFolderNames,
                onResult = { tests ->
                    liveFolderTests = FolderStructureSyncService.deduplicateTests(tests, activeFolderFullPath)
                    isLoadingFolderTests = false
                }
            )
            onDispose { listener.remove() }
        } else {
            isLoadingFolderTests = false
            onDispose { }
        }
    }

    val handleBackNavigation = {
        if (selectedSubExam != null) {
            if (subjectStack.isNotEmpty()) {
                selectedSubExam = subjectStack.removeAt(subjectStack.size - 1)
            } else {
                selectedSubExam = null
            }
        } else {
            onBack()
        }
    }

    BackHandler {
        handleBackNavigation()
    }

    Scaffold(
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
                CenterAlignedTopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = selectedSubExam?.name ?: examName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = AceTextDark,
                                maxLines = 2,
                                softWrap = true
                            )
                            Text(
                                text = if (selectedSubExam != null) examName else "AceYourExam Test Series",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreenDark
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { handleBackNavigation() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AceTextDark
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    )
                )

                // Breadcrumb Navigation Row (Clickable)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8FAFC)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = examName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedSubExam == null) AceGreenDark else Color(0xFF64748B),
                            modifier = Modifier.clickable {
                                subjectStack.clear()
                                selectedSubExam = null
                            }
                        )

                        if (selectedSubExam != null) {
                            subjectStack.forEach { stackItem ->
                                Text(text = " › ", fontSize = 13.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                                Text(
                                    text = stackItem.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.clickable {
                                        while (subjectStack.isNotEmpty() && subjectStack.last() != stackItem) {
                                            subjectStack.removeAt(subjectStack.size - 1)
                                        }
                                        if (subjectStack.isNotEmpty()) {
                                            selectedSubExam = subjectStack.removeAt(subjectStack.size - 1)
                                        }
                                    }
                                )
                            }

                            Text(text = " › ", fontSize = 13.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                            Text(
                                text = selectedSubExam?.name.orEmpty(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceGreenDark
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
            }
        },
        containerColor = AceBackground
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (selectedSubExam == null) {
                if (subExams.isNotEmpty() && liveFolderTests.isEmpty()) {
                    SubExamsListView(
                        examName = examName,
                        subExams = subExams,
                        onSelectSubExam = { subExam ->
                            selectedSubExam = subExam
                        }
                    )
                } else if (subExams.isNotEmpty() && liveFolderTests.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            SubExamsListView(
                                examName = examName,
                                subExams = subExams,
                                onSelectSubExam = { subExam ->
                                    selectedSubExam = subExam
                                }
                            )
                        }
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Box(modifier = Modifier.weight(1f)) {
                            TestsListView(
                                title = "$examName Direct Tests",
                                subtitle = activeFolderFullPath,
                                tests = liveFolderTests,
                                savedAttempts = savedAttempts,
                                onAttemptTest = onAttemptTest,
                                repository = repository
                            )
                        }
                    }
                } else if (liveFolderTests.isNotEmpty()) {
                    TestsListView(
                        title = "$examName Tests",
                        subtitle = activeFolderFullPath,
                        tests = liveFolderTests,
                        savedAttempts = savedAttempts,
                        onAttemptTest = onAttemptTest,
                        repository = repository
                    )
                } else {
                    SubExamsListView(
                        examName = examName,
                        subExams = subExams,
                        onSelectSubExam = { subExam ->
                            selectedSubExam = subExam
                        }
                    )
                }
            } else {
                val currentSubExam = selectedSubExam
                if (nestedSubjects.isNotEmpty() && liveFolderTests.isEmpty()) {
                    SubExamsListView(
                        examName = currentSubExam?.name ?: examName,
                        subExams = nestedSubjects,
                        onSelectSubExam = { childFolder ->
                            currentSubExam?.let { subjectStack.add(it) }
                            selectedSubExam = childFolder
                        }
                    )
                } else if (nestedSubjects.isNotEmpty() && liveFolderTests.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            SubExamsListView(
                                examName = currentSubExam?.name ?: examName,
                                subExams = nestedSubjects,
                                onSelectSubExam = { childFolder ->
                                    currentSubExam?.let { subjectStack.add(it) }
                                    selectedSubExam = childFolder
                                }
                            )
                        }
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Box(modifier = Modifier.weight(1f)) {
                            TestsListView(
                                title = "${currentSubExam?.name ?: examName} Tests",
                                subtitle = activeFolderFullPath,
                                tests = liveFolderTests,
                                savedAttempts = savedAttempts,
                                onAttemptTest = onAttemptTest,
                                repository = repository
                            )
                        }
                    }
                } else if (isLoadingFolderTests) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AceGreen)
                    }
                } else {
                    TestsListView(
                        title = "${currentSubExam?.name ?: examName} Tests",
                        subtitle = if (liveFolderTests.isNotEmpty()) {
                            "${liveFolderTests.size} Approved Tests • $activeFolderFullPath"
                        } else {
                            "No approved tests in $activeFolderFullPath yet"
                        },
                        tests = liveFolderTests,
                        savedAttempts = savedAttempts,
                        onAttemptTest = onAttemptTest,
                        repository = repository
                    )
                }
            }
        }
    }
}

/**
 * Folder / Sub-Exam Cards List
 */
@Composable
private fun SubExamsListView(
    examName: String,
    subExams: List<SubExamItem>,
    onSelectSubExam: (SubExamItem) -> Unit
) {
    if (subExams.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No test folders available in Firebase for $examName yet.",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(subExams) { subExam ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .bouncyClick(scaleDown = 0.95f) { onSelectSubExam(subExam) }
                ) {
                    // 3D Bottom Bevel Shadow Extrusion
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(y = 4.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AceGreenDark.copy(alpha = 0.85f))
                    )

                    // Top Card Face
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .border(1.5.dp, Color(0xFFC8DCD3), RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                val resolvedSubIcon = resolveFolderIconType(subExam.iconType, subExam.name)
                                val iconBg = when (resolvedSubIcon) {
                                    "school", "10th", "10th_level", "shield", "building", "leaf" -> Color(0xFFDCFCE7)
                                    "+2", "12th", "history_edu", "workspace_premium", "columns" -> Color(0xFFE0E7FF)
                                    "calculate", "swords", "trophy", "certificate", "book" -> Color(0xFFFEF3C7)
                                    "psychology", "gavel", "rocket" -> Color(0xFFF3E8FF)
                                    "police", "clipboard", "mock_test", "railway", "computer" -> Color(0xFFE0F2FE)
                                    "medical" -> Color(0xFFFCE7F3)
                                    else -> Color(0xFFE8F5E9)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(iconBg)
                                        .border(1.dp, AceGreen.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AceCategoryVectorIcon(
                                        iconType = resolvedSubIcon,
                                        folderName = subExam.name,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    val badgeLabel = when {
                                        subExam.name.contains("10th", true) -> "MATRICULATION LEVEL"
                                        subExam.name.contains("+2", true) || subExam.name.contains("12th", true) -> "INTERMEDIATE (+2) LEVEL"
                                        else -> null
                                    }
                                    if (badgeLabel != null) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (badgeLabel.contains("MATRIC")) Color(0xFFECFDF5) else Color(0xFFEEF2FF),
                                            modifier = Modifier.padding(bottom = 3.dp)
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (badgeLabel.contains("MATRIC")) Color(0xFF047857) else Color(0xFF4338CA),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = subExam.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceTextDark,
                                        softWrap = true
                                    )
                                    if (subExam.hindiName.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = subExam.hindiName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = Color(0xFF64748B),
                                            softWrap = true
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(AceCardBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = "Open",
                                    tint = AceGreenDark,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tests List with TestCard
 */
@Composable
private fun TestsListView(
    title: String,
    subtitle: String,
    tests: List<TestItem>,
    savedAttempts: List<TestAttemptRecord>,
    onAttemptTest: (String) -> Unit,
    repository: AppRepository?
) {
    val purchasedTestIds by repository?.purchasedTestIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    var paidTestToUnlock by remember { mutableStateOf<TestItem?>(null) }
    var selectedFilter by remember { mutableStateOf("All") } // "All", "Free", "Paid"

    val filteredTests = remember(tests, selectedFilter) {
        when (selectedFilter) {
            "Free" -> tests.filter { !it.isPaid }
            "Paid" -> tests.filter { it.isPaid }
            else -> tests
        }
    }

    if (paidTestToUnlock != null) {
        val test = paidTestToUnlock!!
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { paidTestToUnlock = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = Color(0xFFB45309),
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Unlock Paid Test Series",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AceTextDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = test.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = AceTextDark
                    )
                    if (test.seriesName.isNotBlank()) {
                        Text(
                            text = "Series: ${test.seriesName}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color(0xFFB45309)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF3C7)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("One-Time Price:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF92400E))
                            Text(test.priceFormatted, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color(0xFF92400E))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Full-length mock test with real exam timer", fontSize = 12.sp, color = Color(0xFF334155))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Detailed solutions & smart performance scorecards", fontSize = 12.sp, color = Color(0xFF334155))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unlimited re-attempts with score persistence", fontSize = 12.sp, color = Color(0xFF334155))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        repository?.unlockTestPurchase(test.id, test.price)
                        paidTestToUnlock = null
                        android.widget.Toast.makeText(context, "🎉 Test Series Unlocked! Full access granted.", android.widget.Toast.LENGTH_LONG).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Buy Now • ${test.priceFormatted}", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { paidTestToUnlock = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        )
    }

    if (tests.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFC8DCD3)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF1F5F9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Quiz,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "No tests are available in this folder yet.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AceTextDark,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Approved tests added from the cloud will automatically appear here.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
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

                        // Filter Pill Row (All / Free / Paid)
                        if (tests.any { it.isPaid }) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("All", "Free", "Paid").forEach { filterType ->
                                    val isSelected = selectedFilter == filterType
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) AceGreenDark else Color(0xFFF1F5F9),
                                        modifier = Modifier.clickable { selectedFilter = filterType }
                                    ) {
                                        Text(
                                            text = filterType,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else Color(0xFF475569),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(filteredTests, key = { it.id }) { test ->
                val attempt = savedAttempts.firstOrNull { att ->
                    att.testId.isNotBlank() &&
                        att.totalQuestions > 0 &&
                        (att.testId == test.id || att.testId in test.alternateIds)
                }
                val isPurchased = !test.isPaid || (test.id in purchasedTestIds) || test.alternateIds.any { it in purchasedTestIds }
                val item = if (attempt != null) {
                    test.copy(
                        isAttempted = true,
                        scoreBadge = "✓ Score: ${attempt.scoreFormatted} / ${attempt.maxMarksFormatted} (${attempt.percentageFormatted}%)"
                    )
                } else {
                    test.copy(
                        isAttempted = false,
                        scoreBadge = null
                    )
                }

                TestCard(
                    test = item,
                    onClick = {
                        if (!isPurchased) {
                            paidTestToUnlock = test
                        } else if (item.isAttempted) {
                            onAttemptTest("${test.id}#view_result")
                        } else {
                            onAttemptTest(test.id)
                        }
                    },
                    onReattempt = {
                        if (!isPurchased) {
                            paidTestToUnlock = test
                        } else {
                            onAttemptTest("${test.id}#reattempt")
                        }
                    },
                    onLanguageChanged = { lang -> repository?.setSelectedLanguage(lang) },
                    isPurchased = isPurchased,
                    onUnlockPaidTest = { paidTestToUnlock = test }
                )
            }
        }
    }
}

/**
 * Standard TestCard with Subject/Topic Badges, Time, Questions, Marks, and Start / Result / Re-attempt buttons
 */
@Composable
fun TestCard(
    test: TestItem,
    onClick: () -> Unit,
    onReattempt: (() -> Unit)? = null,
    onLanguageChanged: ((String) -> Unit)? = null,
    isPurchased: Boolean = true,
    onUnlockPaidTest: (() -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    var isUnlockingWithAd by remember { mutableStateOf(false) }

    val cleanSubject = test.subject.trim().takeIf {
        it.isNotBlank() &&
            !it.equals("Pass", ignoreCase = true) &&
            !it.equals("Approved", ignoreCase = true) &&
            !it.equals("All Subjects", ignoreCase = true) &&
            !it.equals("General", ignoreCase = true) &&
            !it.equals(test.folderName, ignoreCase = true)
    }.orEmpty()

    val cleanTopic = test.topic.trim().takeIf {
        it.isNotBlank() &&
            !it.equals("Pass", ignoreCase = true) &&
            !it.equals("Approved", ignoreCase = true) &&
            !it.equals(cleanSubject, ignoreCase = true)
    }.orEmpty()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFC8DCD3))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // LEFT COLUMN: Badges, Title, Details
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    val (badgeBg, badgeText, badgeLabel) = when (test.categoryType) {
                        TestCategoryType.MOCK_TEST -> Triple(Color(0xFFE8F5E9), Color(0xFF0F4739), "MOCK TEST")
                        TestCategoryType.PRACTICE_TEST -> Triple(Color(0xFFEFF6FF), Color(0xFF1E40AF), "PRACTICE SET")
                        TestCategoryType.PYQ -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), if (!test.pyqBadge.isNullOrBlank()) test.pyqBadge else if (test.year.isNotBlank() && test.year != "Previous Years") "PYQ ${test.year}" else "PYQ")
                        TestCategoryType.CUSTOM_FOLDER -> Triple(
                            Color(0xFFF3E8FF),
                            Color(0xFF7E22CE),
                            test.folderName.takeIf { it.isNotBlank() && !it.equals("Pass", ignoreCase = true) }?.uppercase() ?: "TEST"
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = badgeLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (test.isPaid) {
                        if (isPurchased) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = "✓ UNLOCKED",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    text = "PAID SERIES",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFFFBEB),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A))
                            ) {
                                Text(
                                    text = test.priceFormatted,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (cleanSubject.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFE0E7FF)
                        ) {
                            Text(
                                text = cleanSubject,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF3730A3),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (cleanTopic.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = cleanTopic,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (test.isAttempted && !test.scoreBadge.isNullOrBlank() && test.scoreBadge != "APPROVED") {
                    Spacer(modifier = Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AceCardBg
                    ) {
                        val badgeTextStr = test.scoreBadge.orEmpty()
                        val scoreBadgeLabel = if (badgeTextStr.contains("Score", ignoreCase = true)) badgeTextStr else "✓ Score: $badgeTextStr"
                        Text(
                            text = scoreBadgeLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceGreenDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = test.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = AceTextDark,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Time, Questions, Marks
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = test.duration,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${test.questions} Qs",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Grade,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${test.totalMarksFormatted} Marks",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Positive & Negative Marking Pill Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFECFDF5)
                    ) {
                        Text(
                            text = "+${test.marksPerCorrectFormatted} Correct",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    val negActive = test.hasNegativeMarking && test.negativeMarks > 0.0
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (negActive) Color(0xFFFEF2F2) else Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = if (negActive) "-${test.negativeMarksFormatted} Wrong" else "No Negative Marking",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (negActive) Color(0xFFDC2626) else Color(0xFF475569),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // RIGHT COLUMN: Action Buttons
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (test.isAttempted) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF1F5F9),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .width(112.dp)
                            .height(34.dp)
                            .clickable { onClick() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = AceTextDark, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Result", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AceTextDark, maxLines = 1)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AceGreen,
                        modifier = Modifier
                            .width(112.dp)
                            .height(34.dp)
                            .clickable {
                                if (onReattempt != null) onReattempt() else onClick()
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Re-attempt", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                        }
                    }
                } else if (test.isPaid && !isPurchased) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .clickable {
                                if (onUnlockPaidTest != null) onUnlockPaidTest() else onClick()
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .offset(y = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF78350F))
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFD97706)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Unlock ${test.priceFormatted}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .clickable {
                                if (activity != null) {
                                    isUnlockingWithAd = true
                                    AdMobManager.showRewardedAd(activity) {
                                        isUnlockingWithAd = false
                                        onClick()
                                    }
                                } else {
                                    onClick()
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .offset(y = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF10392D))
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0F4739)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Start Test",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color.White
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

private fun cleanSlug(raw: String): String {
    return raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]"), "_").replace(Regex("_+"), "_").trim('_')
}
