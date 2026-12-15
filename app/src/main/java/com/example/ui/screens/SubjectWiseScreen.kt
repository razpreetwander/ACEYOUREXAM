package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import com.example.data.FolderStructureSyncService
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.components.AppRouteTransitions
import com.example.ui.components.EntranceStyle
import com.example.ui.components.FolderExplorerHeaderCard
import com.example.ui.components.StaggeredEntrance
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.data.TestAttemptRecord
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

// Design Colors
private val AceGreenPrimary = Color(0xFF0F4739)
private val AceGreenDark = Color(0xFF082D24)
private val AceGold = Color(0xFFD4AF37)
private val AceBgLight = Color(0xFFF8FAFC)
private val AceCardBorder = Color(0xFFE2E8F0)
private val AceTextDark = Color(0xFF1E293B)
private val AceTextMuted = Color(0xFF64748B)

data class SubjectWiseFolder(
    val id: String,
    val title: String,
    val hindiTitle: String = "",
    val category: String = "Subject Wise Study Matrix",
    val level: Int = 2,
    val parentId: String = "",
    val iconType: String = "book",
    val selectedContentTypes: List<String> = emptyList(),
    val subSeriesList: List<String> = emptyList(),
    val rawDoc: DocumentSnapshot? = null,
    val fullPath: String = "",
    val firestorePath: String = "",
    val parentPath: String = "",
    val parentName: String = "",
    val sectionType: String = "SUBJECT_WISE",
    val depth: Int = 2,
    val hasChildren: Boolean = false,
    val subfolderNames: List<String> = emptyList(),
    val order: Int = 0,
    val status: String = "ACTIVE",
    val isLocked: Boolean = false,
    val isPaid: Boolean = false,
    val price: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectWiseHierarchyScreen(
    initialSubjectName: String = "",
    repository: AppRepository? = null,
    onBack: () -> Unit,
    onAttemptTest: (String) -> Unit
) {
    val context = LocalContext.current
    val db = remember(repository) {
        repository?.db ?: run {
            try {
                val dbId = context.getString(com.example.R.string.firestore_database_id)
                if (dbId.isNotBlank() && dbId != "(default)") {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
            } catch (_: Exception) {
                FirebaseFirestore.getInstance()
            }
        }
    }

    // Live Folders derived from centralized AppRepository StateFlow (strictly filtered to SUBJECT_WISE)
    val systemNodes by repository?.fileSystemNodes?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val allFolders = remember(systemNodes) {
        systemNodes
            .filter { node ->
                node.sectionType.equals("SUBJECT_WISE", ignoreCase = true)
            }
            .map { node ->
                val resolvedDepth = if (node.depth > 0) node.depth else node.level
                val resolvedFull = FolderStructureSyncService.normalizeFullPath(
                    node.fullPath.ifBlank {
                        "Competitive / ${node.title}"
                    }
                )
                val resolvedParent = FolderStructureSyncService.normalizeFullPath(
                    node.parentPath.ifBlank {
                        resolvedFull.substringBeforeLast(" / ", "")
                    }
                )
                SubjectWiseFolder(
                    id = node.id.ifBlank { resolvedFull },
                    title = node.title,
                    hindiTitle = node.subtitle,
                    category = node.sectionTitle.ifBlank { "Subject Wise Study Matrix" },
                    level = resolvedDepth,
                    parentId = node.parentId,
                    iconType = if (node.iconType.isNotBlank()) node.iconType else "book",
                    selectedContentTypes = node.selectedContentTypes,
                    subSeriesList = emptyList(),
                    rawDoc = null,
                    fullPath = resolvedFull,
                    firestorePath = node.firestorePath.ifBlank {
                        FolderStructureSyncService.buildCandidateFirestorePaths(resolvedFull, "SUBJECT_WISE").firstOrNull().orEmpty()
                    },
                    parentPath = resolvedParent,
                    parentName = node.parentName,
                    sectionType = "SUBJECT_WISE",
                    depth = resolvedDepth,
                    hasChildren = node.hasChildren || node.subfolderNames.isNotEmpty(),
                    subfolderNames = node.subfolderNames,
                    order = node.sortOrder,
                    status = node.status,
                    isLocked = node.isLocked,
                    isPaid = node.isPaid,
                    price = node.price
                )
            }
            .sortedWith(compareBy<SubjectWiseFolder> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.title.lowercase(Locale.ROOT) })
    }
    val isLoadingFolders = systemNodes.isEmpty()

    // Folder traversal state using app_directory fullPath hierarchy
    var currentFolder by remember { mutableStateOf<SubjectWiseFolder?>(null) }
    val folderStack = remember { mutableStateListOf<SubjectWiseFolder>() }

    // Auto-select initialSubject if provided from home screen, and sync with loaded allFolders node
    LaunchedEffect(initialSubjectName, allFolders) {
        if (initialSubjectName.isNotBlank() &&
            !initialSubjectName.equals("All Subjects", ignoreCase = true) &&
            !initialSubjectName.equals("all_subjects", ignoreCase = true) &&
            folderStack.isEmpty()
        ) {
            val targetPath = "Competitive / ${initialSubjectName.trim()}"
            val matched = allFolders.firstOrNull { f ->
                f.depth == 2 && (
                    FolderStructureSyncService.pathsMatch(f.fullPath, targetPath) ||
                        f.title.equals(initialSubjectName.trim(), ignoreCase = true) ||
                        f.id.equals(initialSubjectName.trim(), ignoreCase = true) ||
                        cleanSubjectSlug(f.title) == cleanSubjectSlug(initialSubjectName)
                )
            }
            if (matched != null) {
                currentFolder = matched
            } else if (currentFolder == null) {
                currentFolder = SubjectWiseFolder(
                    id = cleanSubjectSlug(initialSubjectName),
                    title = initialSubjectName.trim(),
                    category = "Subject Wise Study Matrix",
                    level = 2,
                    fullPath = targetPath,
                    parentPath = "Competitive",
                    parentName = "Subject Wise Study Matrix",
                    sectionType = "SUBJECT_WISE",
                    depth = 2
                )
            }
        }
    }

    val handleBack = {
        if (folderStack.isNotEmpty()) {
            currentFolder = folderStack.removeAt(folderStack.size - 1)
        } else if (currentFolder != null) {
            if (initialSubjectName.isNotBlank() && !initialSubjectName.equals("All Subjects", true)) {
                onBack()
            } else {
                currentFolder = null
            }
        } else {
            onBack()
        }
    }

    // Back Navigation Handler
    BackHandler {
        handleBack()
    }

    // Direct child folders of currentFolder in app_directory (parentPath == currentFolder.fullPath)
    val childFolders = remember(currentFolder, allFolders) {
        val active = currentFolder ?: return@remember emptyList<SubjectWiseFolder>()
        val normActivePath = FolderStructureSyncService.normalizeFullPath(active.fullPath)

        val direct = allFolders.filter { f ->
            val fFull = FolderStructureSyncService.normalizeFullPath(f.fullPath)
            f.sectionType.equals("SUBJECT_WISE", ignoreCase = true) &&
                fFull.isNotBlank() &&
                !FolderStructureSyncService.pathsMatch(fFull, normActivePath) &&
                FolderStructureSyncService.pathsMatch(f.parentPath, normActivePath)
        }.toMutableList()

        active.subfolderNames.forEachIndexed { idx, subName ->
            val cleanSub = subName.trim()
            if (cleanSub.isNotBlank()) {
                val expectedChildPath = "$normActivePath / $cleanSub"
                if (direct.none {
                        FolderStructureSyncService.pathsMatch(it.fullPath, expectedChildPath) ||
                            it.title.equals(cleanSub, ignoreCase = true)
                    }) {
                    direct.add(
                        SubjectWiseFolder(
                            id = expectedChildPath.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_'),
                            title = cleanSub,
                            category = "Subject Wise Study Matrix",
                            level = active.depth + 1,
                            parentId = active.id,
                            iconType = "folder",
                            fullPath = expectedChildPath,
                            parentPath = normActivePath,
                            parentName = active.title,
                            sectionType = "SUBJECT_WISE",
                            depth = active.depth + 1,
                            order = 1000 + idx
                        )
                    )
                }
            }
        }

        direct
            .distinctBy { FolderStructureSyncService.canonicalizeFolderPath(it.fullPath) }
            .sortedWith(compareBy<SubjectWiseFolder> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.title.lowercase(Locale.ROOT) })
    }

    // Live approved tests for currentFolder.fullPath
    val activeFullPath = remember(currentFolder) {
        FolderStructureSyncService.normalizeFullPath(currentFolder?.fullPath)
    }
    val rootSubjectName = remember(currentFolder, folderStack) {
        folderStack.firstOrNull()?.title ?: currentFolder?.title ?: "Subject"
    }

    val activeFirestorePath = remember(currentFolder, activeFullPath) {
        currentFolder?.firestorePath?.takeIf { it.isNotBlank() }
            ?: FolderStructureSyncService.buildCandidateFirestorePaths(activeFullPath, "SUBJECT_WISE").firstOrNull().orEmpty()
    }
    val activeFolderId = remember(currentFolder) {
        currentFolder?.id.orEmpty()
    }

    val activeChildFolderNames = remember(childFolders) {
        childFolders.map { it.title }
    }

    var liveTests by remember(activeFullPath, activeFirestorePath, activeChildFolderNames, rootSubjectName) {
        val initial = if (activeFullPath.isNotBlank()) {
            FolderStructureSyncService.getApprovedTestsForFullPathImmediate(
                fullPath = activeFullPath,
                examName = rootSubjectName,
                subExamName = currentFolder?.title ?: rootSubjectName,
                firestorePath = activeFirestorePath,
                folderId = activeFolderId,
                sectionType = "SUBJECT_WISE",
                childFolderNames = activeChildFolderNames
            )
        } else emptyList()
        mutableStateOf(initial)
    }
    var isLoadingTests by remember(activeFullPath) {
        mutableStateOf(liveTests.isEmpty() && FolderStructureSyncService.cachedApprovedTestItems.value.isEmpty())
    }
    val savedAttempts by repository?.testAttempts?.collectAsState() ?: remember { mutableStateOf(emptyList()) }

    DisposableEffect(activeFullPath, activeFirestorePath, activeChildFolderNames) {
        if (activeFullPath.isNotBlank()) {
            val reg = FolderStructureSyncService.listenApprovedTestsForFullPath(
                db = db,
                fullPath = activeFullPath,
                examName = rootSubjectName,
                subExamName = currentFolder?.title ?: rootSubjectName,
                firestorePath = activeFirestorePath,
                folderId = activeFolderId,
                sectionType = "SUBJECT_WISE",
                childFolderNames = activeChildFolderNames,
                onResult = { tests ->
                    liveTests = tests
                    isLoadingTests = false
                }
            )
            onDispose { reg.remove() }
        } else {
            liveTests = emptyList()
            isLoadingTests = false
            onDispose { }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentFolder?.title ?: "Subject Wise Study Matrix",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentFolder != null) {
                            Text(
                                text = currentFolder?.fullPath ?: "Subject Wise Study Matrix",
                                fontSize = 11.sp,
                                color = AceGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { handleBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AceGreenPrimary
                )
            )
        },
        containerColor = AceBgLight
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Interactive Breadcrumb Header
            if (currentFolder != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White,
                    shadowElevation = 1.dp
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            Text(
                                text = "Subjects",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextMuted,
                                modifier = Modifier.clickable {
                                    folderStack.clear()
                                    currentFolder = null
                                }
                            )
                        }

                        items(
                            count = folderStack.size,
                            key = { idx -> "${folderStack[idx].id}_$idx" }
                        ) { idx ->
                            val itemFolder = folderStack[idx]
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = AceTextMuted
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AceGreenPrimary.copy(alpha = 0.1f),
                                modifier = Modifier.clickable {
                                    while (folderStack.size > idx + 1) {
                                        folderStack.removeAt(folderStack.size - 1)
                                    }
                                    currentFolder = folderStack.removeAt(idx)
                                }
                            ) {
                                Text(
                                    text = itemFolder.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceGreenPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        item {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = AceTextMuted
                            )
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AceGold.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = currentFolder?.title.orEmpty(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceGreenDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            val folderDepth = currentFolder?.let { folderStack.size + 1 } ?: 0
            var previousFolderDepth by remember { mutableIntStateOf(0) }
            val folderNavKey = currentFolder?.fullPath ?: "__root__"

            LaunchedEffect(folderDepth) {
                previousFolderDepth = folderDepth
            }

            AnimatedContent(
                targetState = folderNavKey,
                transitionSpec = {
                    AppRouteTransitions.folderDepthTransition(goingDeeper = folderDepth >= previousFolderDepth)
                },
                label = "subject_wise_folder_depth"
            ) { targetPath ->
                val active = if (targetPath == "__root__") null else currentFolder
                if (active == null) {
                    Step1SubjectsView(
                        allFolders = allFolders,
                        isLoading = isLoadingFolders,
                        onSelectSubject = { subject ->
                            folderStack.clear()
                            currentFolder = subject
                        }
                    )
                } else if (childFolders.isNotEmpty() && liveTests.isEmpty()) {
                    Step2LevelsView(
                        subject = active,
                        childFolders = childFolders,
                        onSelectLevel = { clickedChild ->
                            folderStack.add(active)
                            currentFolder = clickedChild
                        }
                    )
                } else if (childFolders.isNotEmpty() && liveTests.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            Step2LevelsView(
                                subject = active,
                                childFolders = childFolders,
                                onSelectLevel = { clickedChild ->
                                    folderStack.add(active)
                                    currentFolder = clickedChild
                                }
                            )
                        }
                        HorizontalDivider(color = AceCardBorder)
                        Box(modifier = Modifier.weight(1f)) {
                            SubjectTestsListView(
                                folder = active,
                                testItems = liveTests,
                                savedAttempts = savedAttempts,
                                isLoading = isLoadingTests,
                                repository = repository,
                                onAttemptTest = onAttemptTest
                            )
                        }
                    }
                } else {
                    SubjectTestsListView(
                        folder = active,
                        testItems = liveTests,
                        savedAttempts = savedAttempts,
                        isLoading = isLoadingTests,
                        repository = repository,
                        onAttemptTest = onAttemptTest
                    )
                }
            }
        }
    }
}

// ================= STEP 1: SUBJECTS VIEW =================
@Composable
private fun Step1SubjectsView(
    allFolders: List<SubjectWiseFolder>,
    isLoading: Boolean,
    onSelectSubject: (SubjectWiseFolder) -> Unit
) {
    val subjectFolders = remember(allFolders) {
        allFolders.filter { f ->
            f.sectionType.equals("SUBJECT_WISE", ignoreCase = true) && f.depth == 2
        }
            .distinctBy { FolderStructureSyncService.canonicalizeFolderPath(it.fullPath) }
            .sortedWith(compareBy<SubjectWiseFolder> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.title.lowercase(Locale.ROOT) })
    }

    if (isLoading && subjectFolders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AceGreenPrimary)
        }
        return
    }

    if (subjectFolders.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No subject folders available in app_directory yet.",
                fontSize = 14.sp,
                color = AceTextMuted,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Select a Subject",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AceTextDark
        )
        Text(
            text = "Choose your subject to view levels and study material",
            fontSize = 13.sp,
            color = AceTextMuted,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(subjectFolders, key = { _, folder -> folder.id }) { idx, folder ->
                StaggeredEntrance(
                    index = idx,
                    style = EntranceStyle.SLIDE_START,
                    triggerKey = folder.id
                ) {
                    SubjectCard(folder = folder, onClick = { onSelectSubject(folder) })
                }
            }
        }
    }
}

@Composable
private fun SubjectCard(
    folder: SubjectWiseFolder,
    onClick: () -> Unit
) {
    val gradientColors = getSubjectGradient(folder.title)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() },
        color = Color.White,
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, AceCardBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            gradientColors.first.copy(alpha = 0.08f),
                            Color.White
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    val subjectLogoAsset = androidx.compose.runtime.remember(folder.id, folder.title) {
                        com.example.ui.components.BrandLogoResolver.resolveLogoAssetUri(
                            title = folder.title,
                            nodeId = folder.id
                        )
                    }
                    if (subjectLogoAsset != null) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(percent = 20))
                        ) {
                            com.example.ui.components.BrandLogoImage(
                                assetUri = subjectLogoAsset,
                                contentDescription = folder.title,
                                cornerPercent = 20
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(gradientColors.first),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = getSubjectIcon(folder.iconType, folder.title),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = AceTextMuted.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column {
                    Text(
                        text = folder.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (folder.hindiTitle.isNotBlank()) {
                        Text(
                            text = folder.hindiTitle,
                            fontSize = 11.sp,
                            color = AceTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ================= STEP 2+: SUBFOLDERS VIEW =================
@Composable
private fun Step2LevelsView(
    subject: SubjectWiseFolder?,
    childFolders: List<SubjectWiseFolder>,
    onSelectLevel: (SubjectWiseFolder) -> Unit
) {
    val subjectTitle = subject?.title ?: "Subject"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        FolderExplorerHeaderCard(
            title = subjectTitle,
            subtitle = subject?.fullPath ?: "Choose a folder below",
            iconType = "book",
            depthLabel = "SUBJECT FOLDER",
            accentColor = AceGreenPrimary,
            subfolderCount = childFolders.size
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(childFolders, key = { _, folder -> folder.id }) { idx, levelFolder ->
                StaggeredEntrance(
                    index = idx,
                    style = EntranceStyle.SLIDE_START,
                    triggerKey = levelFolder.id
                ) {
                    LevelCard(levelFolder = levelFolder, onClick = { onSelectLevel(levelFolder) })
                }
            }
        }
    }
}

@Composable
private fun LevelCard(
    levelFolder: SubjectWiseFolder,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        color = Color.White,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, AceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(AceGreenPrimary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = getLevelIcon(levelFolder.title),
                        contentDescription = null,
                        tint = AceGreenPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = levelFolder.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    if (levelFolder.hindiTitle.isNotBlank()) {
                        Text(
                            text = levelFolder.hindiTitle,
                            fontSize = 12.sp,
                            color = AceTextMuted
                        )
                    } else {
                        Text(
                            text = levelFolder.fullPath,
                            fontSize = 11.sp,
                            color = AceTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = AceGreenPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ================= TESTS LIST VIEW FOR SELECTED FOLDER =================
@Composable
private fun SubjectTestsListView(
    folder: SubjectWiseFolder,
    testItems: List<TestItem>,
    savedAttempts: List<TestAttemptRecord>,
    isLoading: Boolean,
    repository: AppRepository? = null,
    onAttemptTest: (String) -> Unit
) {
    val pausedVersion = repository?.testEngine?.pausedStateVersion?.collectAsState()?.value ?: 0
    if (isLoading && testItems.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AceGreenPrimary)
        }
        return
    }

    if (testItems.isEmpty()) {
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = AceGreenPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = folder.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Text(
                        text = "No approved tests found in Cloud for:\n${folder.fullPath}",
                        fontSize = 13.sp,
                        color = AceTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "subject_folder_hero_${folder.id}") {
            val completedCount = testItems.count { test ->
                savedAttempts.any { att ->
                    att.testId.isNotBlank() && att.totalQuestions > 0 &&
                        (att.testId == test.id || att.testId in test.alternateIds)
                }
            }
            val demoCount = testItems.count { !it.hasAnyLockPrice }
            FolderExplorerHeaderCard(
                title = folder.title,
                subtitle = folder.fullPath,
                iconType = "book",
                depthLabel = "TESTS FOLDER",
                accentColor = AceGreenPrimary,
                testCount = testItems.size,
                demoCount = demoCount,
                completedCount = completedCount
            )
        }

        val attemptsByTestId = remember(savedAttempts) {
            val map = HashMap<String, TestAttemptRecord>(savedAttempts.size * 2)
            for (att in savedAttempts) {
                if (att.testId.isNotBlank() && att.totalQuestions > 0) {
                    map.putIfAbsent(att.testId, att)
                }
            }
            map
        }
        val pausedIdsSet = remember(pausedVersion, repository) {
            repository?.testEngine?.getPausedTestIdsSnapshot().orEmpty()
        }

        itemsIndexed(
            items = testItems,
            key = { _, test -> test.id },
            contentType = { _, _ -> "subject_test" }
        ) { idx, test ->
            val attempt = remember(test.id, test.alternateIds, attemptsByTestId) {
                attemptsByTestId[test.id]
                    ?: test.alternateIds.firstNotNullOfOrNull { alt -> attemptsByTestId[alt] }
            }
            val isTestPaused = remember(test.id, test.alternateIds, pausedIdsSet) {
                if (pausedIdsSet.isEmpty()) false
                else {
                    val cleanMain = test.id.trim().removePrefix("firestore_")
                    test.id in pausedIdsSet ||
                        cleanMain in pausedIdsSet ||
                        "firestore_$cleanMain" in pausedIdsSet ||
                        test.alternateIds.any { alt ->
                            val cAlt = alt.trim().removePrefix("firestore_")
                            alt in pausedIdsSet || cAlt in pausedIdsSet
                        }
                }
            }
            val item = remember(test, attempt) {
                if (attempt != null) {
                    test.copy(
                        isAttempted = true,
                        scoreBadge = "Score: ${attempt.scoreFormatted} / ${attempt.maxMarksFormatted} (${attempt.percentageFormatted}%)"
                    )
                } else {
                    test.copy(
                        isAttempted = false,
                        scoreBadge = null
                    )
                }
            }
            StaggeredEntrance(
                index = idx,
                style = EntranceStyle.SLIDE_END,
                triggerKey = test.id
            ) {
                TestCard(
                    test = item,
                    onClick = {
                        if (isTestPaused) {
                            onAttemptTest(test.id)
                        } else if (item.isAttempted) {
                            onAttemptTest("${test.id}#view_result")
                        } else {
                            onAttemptTest(test.id)
                        }
                    },
                    onViewResult = { onAttemptTest("${test.id}#view_result") },
                    onReattempt = { onAttemptTest("${test.id}#reattempt") },
                    onResumeTest = { onAttemptTest(test.id) },
                    isPaused = isTestPaused
                )
            }
        }
    }
}

// ================= HELPER FUNCTIONS =================
private val CLEAN_SUBJECT_SLUG_REGEX = Regex("[^a-z0-9]")

private fun cleanSubjectSlug(input: String): String {
    return input.trim().lowercase(Locale.ROOT).replace(CLEAN_SUBJECT_SLUG_REGEX, "")
}

private fun getSubjectGradient(title: String): Pair<Color, Color> {
    return when {
        title.contains("History", true) -> Pair(Color(0xFF8B5CF6), Color(0xFFC084FC))
        title.contains("Math", true) -> Pair(Color(0xFF3B82F6), Color(0xFF60A5FA))
        title.contains("Reasoning", true) -> Pair(Color(0xFFF59E0B), Color(0xFFFBBF24))
        title.contains("English", true) -> Pair(Color(0xFF10B981), Color(0xFF34D399))
        title.contains("Science", true) -> Pair(Color(0xFFEC4899), Color(0xFFF472B6))
        else -> Pair(AceGreenPrimary, Color(0xFF10B981))
    }
}

private fun getSubjectIcon(iconType: String, title: String): ImageVector {
    return when {
        title.contains("Math", true) -> Icons.Default.Calculate
        title.contains("Reasoning", true) -> Icons.Default.Psychology
        title.contains("English", true) -> Icons.Default.Translate
        title.contains("Science", true) -> Icons.Default.Science
        title.contains("GK", true) || title.contains("General", true) -> Icons.Default.Public
        else -> Icons.Default.Book
    }
}

private fun getLevelIcon(title: String): ImageVector {
    return when {
        title.contains("10", true) -> Icons.Default.School
        title.contains("12", true) || title.contains("+2", true) -> Icons.Default.MenuBook
        title.contains("Grad", true) -> Icons.Default.WorkspacePremium
        else -> Icons.Default.AutoAwesome
    }
}

private fun getContentTypeStyling(contentType: String): Triple<ImageVector, Color, Color> {
    return when {
        contentType.contains("Mock", true) -> Triple(Icons.Default.Quiz, Color(0xFF3B82F6), Color(0xFF2563EB))
        contentType.contains("PYQ", true) -> Triple(Icons.Default.HistoryEdu, Color(0xFF8B5CF6), Color(0xFF7C3AED))
        contentType.contains("Short", true) -> Triple(Icons.Default.Timer, Color(0xFFF59E0B), Color(0xFFD97706))
        else -> Triple(Icons.Default.Description, Color(0xFF10B981), Color(0xFF059669))
    }
}
