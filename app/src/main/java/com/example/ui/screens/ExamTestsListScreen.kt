package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import com.example.util.PlayBillingManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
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
    val durationSeconds: Int = durationMinutes * 60,
    val questions: Int = 100,
    val totalQuestions: Int = questions,
    val examName: String = "",
    val status: String = "APPROVED",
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
    val isFree: Boolean = false,
    val price: Int = 0,
    val diamondPrice: Int = 0,
    val seriesName: String = "",
    val isDemo: Boolean = false,
    val isFreeDemo: Boolean = false,
    val isBatchBundle: Boolean = false,
    val bundlePrice: Int = price,
    val bundleDiamondPrice: Int = diamondPrice,
    val bundleFolderId: String = folderId,
    val bundleFolderPath: String = folderPath,
    val bundleTestIds: List<String> = emptyList(),
    val demoTestIds: List<String> = emptyList(),
    val paymentMode: String = "",
    val allowCash: Boolean = true,
    val allowDiamonds: Boolean = true,
    val pdfUrl: String = "",
    val isPdf: Boolean = pdfUrl.isNotBlank() || type.equals("Study Notes", ignoreCase = true),
    val isDownloadable: Boolean = true
) {
    val marksPerCorrectFormatted: String
        get() = try { if (marksPerCorrect % 1.0 == 0.0) marksPerCorrect.toInt().toString() else String.format(Locale.US, "%.2f", marksPerCorrect).trimEnd('0').trimEnd('.') } catch (_: Exception) { "1" }

    val negativeMarksFormatted: String
        get() = try { if (negativeMarks % 1.0 == 0.0) negativeMarks.toInt().toString() else String.format(Locale.US, "%.2f", negativeMarks).trimEnd('0').trimEnd('.') } catch (_: Exception) { "0" }

    val totalMarksFormatted: String
        get() = try { if (totalMarks % 1.0 == 0.0) totalMarks.toInt().toString() else String.format(Locale.US, "%.2f", totalMarks).trimEnd('0').trimEnd('.') } catch (_: Exception) { "100" }

    val isFreeDemoTest: Boolean
        get() = isFree || isDemo || isFreeDemo || !isPaid || !isLocked || (price <= 0 && diamondPrice <= 0 && bundlePrice <= 0 && bundleDiamondPrice <= 0)

    val resolvedPaymentMode: String
        get() = resolvePaymentMode(
            rawPaymentMode = paymentMode,
            allowCash = allowCash,
            allowDiamonds = allowDiamonds,
            priceInr = if (bundlePrice > 0) bundlePrice else price,
            diamondPrice = if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice
        )

    val isCashAllowed: Boolean
        get() = resolvedPaymentMode != "DIAMOND_ONLY"

    val isDiamondsAllowed: Boolean
        get() = resolvedPaymentMode != "CASH_ONLY"

    val effectivePrice: Int
        get() = if (isFreeDemoTest || !isCashAllowed) 0 else if (bundlePrice > 0) bundlePrice else price

    val effectiveDiamondPrice: Int
        get() = if (isFreeDemoTest || !isDiamondsAllowed) 0 else if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice

    val priceFormatted: String
        get() = "₹$effectivePrice"

    val hasAnyLockPrice: Boolean
        get() = !isFreeDemoTest && isLocked && (effectivePrice > 0 || effectiveDiamondPrice > 0)

    val dualLockBadgeText: String
        get() = if (isFreeDemoTest) "FREE DEMO" else formatDualLockBadge(effectivePrice, effectiveDiamondPrice, resolvedPaymentMode)
}

/**
 * Dynamic Exam & Folder Hierarchy Screen driven by Firestore `app_directory`,
 * `admin_submissions`, and `tests`.
 */
fun FileSystemNode.toSubExamItem(fallbackParentName: String = ""): SubExamItem {
    val resolvedFull = FolderStructureSyncService.normalizeFullPath(
        fullPath.ifBlank {
            if (sectionType.contains("SUBJECT")) "Subject Wise Study / $title" else "Competitive / $title"
        }
    )
    val resolvedParent = FolderStructureSyncService.normalizeFullPath(
        parentPath.ifBlank {
            resolvedFull.substringBeforeLast(" / ", "")
        }
    )
    return SubExamItem(
        id = id.ifBlank { resolvedFull },
        name = title,
        hindiName = subtitle,
        iconType = if (iconType.isNotBlank()) iconType else "folder",
        description = if (subtitle.isNotBlank()) subtitle else parentName.ifBlank { fallbackParentName },
        fullPath = resolvedFull,
        firestorePath = firestorePath.ifBlank {
            FolderStructureSyncService.buildCandidateFirestorePaths(resolvedFull, sectionType).firstOrNull().orEmpty()
        },
        parentPath = resolvedParent,
        parentName = parentName.ifBlank { fallbackParentName },
        sectionType = sectionType.ifBlank { if (resolvedFull.contains("Subject", true)) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE" },
        depth = if (depth > 0) depth else level,
        pathSegments = pathSegments,
        hasChildren = hasChildren || subfolderNames.isNotEmpty(),
        subfolderNames = subfolderNames,
        order = sortOrder,
        status = status,
        isLocked = isLocked,
        isPaid = isPaid,
        isBatchBundle = isBatchBundle,
        hasDemoTests = hasDemoTests,
        allowFreeDemo = allowFreeDemo,
        demoTestIds = demoTestIds,
        bundleTestIds = bundleTestIds,
        price = price,
        bundlePrice = bundlePrice,
        diamondPrice = diamondPrice,
        bundleDiamondPrice = bundleDiamondPrice,
        testCount = testCount,
        paymentMode = paymentMode,
        allowCash = allowCash,
        allowDiamonds = allowDiamonds
    )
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val cleanInitialExam = if (examName.equals("All Subjects", ignoreCase = true) || examName.equals("all_subjects", ignoreCase = true)) "" else examName.trim()

    val isPaidCoursesOnlyMode = remember(cleanInitialExam) {
        cleanInitialExam.equals("Paid Courses", ignoreCase = true) ||
            cleanInitialExam.equals("Paid Tests & Courses", ignoreCase = true)
    }

    val isRootExplorer = remember(cleanInitialExam) {
        cleanInitialExam.isBlank() ||
            cleanInitialExam.equals("Competitive", ignoreCase = true) ||
            cleanInitialExam.equals("Courses", ignoreCase = true) ||
            cleanInitialExam.equals("Paid Courses", ignoreCase = true) ||
            cleanInitialExam.equals("Paid Tests & Courses", ignoreCase = true) ||
            cleanInitialExam.equals("All", ignoreCase = true) ||
            cleanInitialExam.equals("All Exams", ignoreCase = true) ||
            cleanInitialExam.equals("Root", ignoreCase = true) ||
            cleanInitialExam.equals("Tests", ignoreCase = true) ||
            cleanInitialExam.equals("Mock Tests", ignoreCase = true)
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
    val unlockedFolderIds by repository?.unlockedFolderIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val purchasedTestIds by repository?.purchasedTestIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val isAllUnlocked by repository?.unlockAllTests?.collectAsState() ?: remember { mutableStateOf(false) }
    val revokedTestIds by repository?.revokedTestIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val revokedFolderIds by repository?.revokedFolderIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val accessExpiryTimestamps by repository?.accessExpiryTimestamps?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val latestUserDocSnapshot by repository?.latestUserDocSnapshot?.collectAsState() ?: remember { mutableStateOf(null) }

    val rootExamNode = remember(cleanInitialExam, allNodes, isRootExplorer, isSubjectMode) {
        if (isRootExplorer) {
            null
        } else {
            val cleanCatSlug = cleanSlug(cleanInitialExam)
            val targetCompPath = "Competitive / $cleanInitialExam"
            val targetSubjPath = "Subject Wise Study / $cleanInitialExam"
            val candidates = allNodes.filter { node ->
                (node.depth <= 2) && (
                    FolderStructureSyncService.pathsMatch(node.fullPath, targetCompPath) ||
                    FolderStructureSyncService.pathsMatch(node.fullPath, targetSubjPath) ||
                    node.title.equals(cleanInitialExam, ignoreCase = true) ||
                    node.id.equals(cleanInitialExam, ignoreCase = true) ||
                    cleanSlug(node.title) == cleanCatSlug ||
                    cleanSlug(node.id) == cleanCatSlug
                )
            }
            if (isSubjectMode) {
                candidates.firstOrNull { it.sectionType.equals("SUBJECT_WISE", ignoreCase = true) }
                    ?: candidates.firstOrNull()
            } else {
                candidates.firstOrNull { it.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) }
                    ?: candidates.firstOrNull()
            }
        }
    }

    val rootExamFullPath = remember(cleanInitialExam, rootExamNode, isRootExplorer, isSubjectMode) {
        if (rootExamNode != null && rootExamNode.fullPath.isNotBlank()) {
            rootExamNode.fullPath
        } else if (!isRootExplorer && cleanInitialExam.isNotBlank()) {
            FolderStructureSyncService.normalizeFullPath(
                if (isSubjectMode || rootExamNode?.sectionType == "SUBJECT_WISE") {
                    "Subject Wise Study / $cleanInitialExam"
                } else {
                    "Competitive / $cleanInitialExam"
                }
            )
        } else {
            ""
        }
    }

    val subExams = remember(cleanInitialExam, allNodes, rootExamNode, rootExamFullPath, isSubjectMode) {
        val normRootPath = FolderStructureSyncService.normalizeFullPath(rootExamFullPath)
        if (normRootPath.isBlank() && cleanInitialExam.isBlank()) return@remember emptyList<SubExamItem>()

        val rootId = rootExamNode?.id.orEmpty()
        val rootSlug = cleanSlug(cleanInitialExam)
        val rootIdSlug = cleanSlug(rootId)
        val expectedChildDepth = (rootExamNode?.depth ?: 2) + 1
        val targetSecType = rootExamNode?.sectionType?.ifBlank {
            if (isSubjectMode) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
        } ?: if (isSubjectMode) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"

        val directChildren = allNodes.filter { node ->
            if (FolderStructureSyncService.isSectionContainerSegment(node.title)) return@filter false
            val nodeFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            val nodeParent = FolderStructureSyncService.normalizeFullPath(node.parentPath)
            val nodeParentIdSlug = cleanSlug(node.parentId)
            val nodeParentNameSlug = cleanSlug(node.parentName)
            val nodeTitleNormSlug = FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(node.title))
            val meaningfulSegs = FolderStructureSyncService.extractMeaningfulSegments(nodeFull)

            val secMatches = node.sectionType.isBlank() || node.sectionType.equals(targetSecType, ignoreCase = true)

            val sameRootExam = rootSlug.isBlank() ||
                (meaningfulSegs.isNotEmpty() && cleanSlug(meaningfulSegs.first()) == rootSlug)

            secMatches &&
                sameRootExam &&
                nodeFull.isNotBlank() &&
                node.depth >= 3 &&
                nodeFull != normRootPath &&
                node.id != rootId &&
                !node.title.equals(cleanInitialExam, ignoreCase = true) &&
                nodeTitleNormSlug != rootSlug &&
                (
                    (normRootPath.isNotBlank() && FolderStructureSyncService.pathsMatch(nodeParent, normRootPath)) ||
                    (meaningfulSegs.size == 2 && cleanSlug(meaningfulSegs[0]) == rootSlug) ||
                    (node.parentId.isNotBlank() && (
                        node.parentId.equals(rootId, ignoreCase = true) ||
                        node.parentId.equals(cleanInitialExam, ignoreCase = true) ||
                        (rootIdSlug.isNotBlank() && nodeParentIdSlug == rootIdSlug) ||
                        (rootSlug.isNotBlank() && nodeParentIdSlug == rootSlug)
                    ) && node.depth <= expectedChildDepth) ||
                    (node.parentName.isNotBlank() && (
                        node.parentName.equals(cleanInitialExam, ignoreCase = true) ||
                        (rootSlug.isNotBlank() && nodeParentNameSlug == rootSlug)
                    ) && node.depth <= expectedChildDepth)
                )
        }.map { it.toSubExamItem(cleanInitialExam) }

        val hasNonFormatSubExam = directChildren.any { !FolderStructureSyncService.isFormatBoxSlug(it.name) }
        val filteredChildren = if (hasNonFormatSubExam) {
            directChildren.filterNot {
                FolderStructureSyncService.isFormatBoxSlug(it.name) &&
                    !(rootId.isNotBlank() && it.parentName.equals(cleanInitialExam, ignoreCase = true))
            }
        } else {
            directChildren
        }

        val mergedByNormSlug = LinkedHashMap<String, SubExamItem>()
        for (item in filteredChildren) {
            val normKey = FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(item.name)).ifBlank {
                FolderStructureSyncService.canonicalizeFolderPath(item.fullPath)
            }
            val existing = mergedByNormSlug[normKey]
            if (existing == null) {
                mergedByNormSlug[normKey] = item
            } else {
                mergedByNormSlug[normKey] = existing.copy(
                    testCount = maxOf(existing.testCount, item.testCount),
                    isLocked = existing.isLocked || item.isLocked,
                    isPaid = existing.isPaid || item.isPaid,
                    price = maxOf(existing.price, item.price),
                    diamondPrice = maxOf(existing.diamondPrice, item.diamondPrice),
                    bundlePrice = maxOf(existing.bundlePrice, item.bundlePrice),
                    bundleDiamondPrice = maxOf(existing.bundleDiamondPrice, item.bundleDiamondPrice),
                    hasChildren = existing.hasChildren || item.hasChildren
                )
            }
        }

        mergedByNormSlug.values
            .sortedWith(compareBy<SubExamItem> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    var selectedSubExam by remember(cleanInitialExam, isSubjectMode) {
        mutableStateOf<SubExamItem?>(null)
    }

    val subjectStack = remember(cleanInitialExam) { mutableStateListOf<SubExamItem>() }

    // Direct child folders of the currently selected folder across all nesting depths (levels 3, 4, 5, 6+)
    val nestedSubjects = remember(selectedSubExam, allNodes) {
        val currentSub = selectedSubExam ?: return@remember emptyList<SubExamItem>()
        val normCurrentPath = FolderStructureSyncService.normalizeFullPath(currentSub.fullPath)
        val currentMeaningful = FolderStructureSyncService.extractMeaningfulSegments(normCurrentPath)
        val currentMeaningfulSlugs = currentMeaningful.map { cleanSlug(it) }
        val currentAncestorNormSlugs = currentMeaningfulSlugs.map { FolderStructureSyncService.normalizeLeafFolderSlug(it) }.toSet()
        val currentSubId = currentSub.id
        val currentSubSlug = cleanSlug(currentSub.name)
        val currentSubNormSlug = FolderStructureSyncService.normalizeLeafFolderSlug(currentSubSlug)
        val currentSubIdSlug = cleanSlug(currentSubId)
        val expectedChildDepth = currentSub.depth + 1

        val directChildren = allNodes.filter { node ->
            if (FolderStructureSyncService.isSectionContainerSegment(node.title)) return@filter false
            val nodeFull = FolderStructureSyncService.normalizeFullPath(node.fullPath)
            val nodeParent = FolderStructureSyncService.normalizeFullPath(node.parentPath)
            val nodeMeaningful = FolderStructureSyncService.extractMeaningfulSegments(nodeFull)
            val nodeMeaningfulSlugs = nodeMeaningful.map { cleanSlug(it) }
            val nodeTitleSlug = cleanSlug(node.title)
            val nodeTitleNormSlug = FolderStructureSyncService.normalizeLeafFolderSlug(nodeTitleSlug)
            val nodeParentIdSlug = cleanSlug(node.parentId)
            val nodeParentNameSlug = cleanSlug(node.parentName)

            // Never allow a folder with the same slug as the current folder or any ancestor (e.g. "Master Cadre" inside "Master Cadre")
            if (nodeTitleNormSlug.isBlank() ||
                nodeTitleNormSlug == currentSubNormSlug ||
                nodeTitleNormSlug in currentAncestorNormSlugs
            ) {
                return@filter false
            }

            // Strictly enforce that the child node belongs to the exact same root exam/subject (e.g. "ssc" vs "police" vs "psssb")
            if (currentMeaningfulSlugs.isEmpty() ||
                nodeMeaningfulSlugs.size < 2 ||
                nodeMeaningfulSlugs.first() != currentMeaningfulSlugs.first()
            ) {
                return@filter false
            }

            val isDirectSegmentChild = nodeMeaningfulSlugs.size == currentMeaningfulSlugs.size + 1 &&
                nodeMeaningfulSlugs.subList(0, currentMeaningfulSlugs.size).indices.all { idx ->
                    val a = nodeMeaningfulSlugs[idx]
                    val b = currentMeaningfulSlugs[idx]
                    a == b || FolderStructureSyncService.normalizeLeafFolderSlug(a) == FolderStructureSyncService.normalizeLeafFolderSlug(b)
                }

            val isFormatParent = FolderStructureSyncService.isFormatBoxSlug(currentSub.name)

            nodeFull.isNotBlank() &&
                nodeFull != normCurrentPath &&
                node.id != currentSubId &&
                (
                    isDirectSegmentChild ||
                    (node.depth > currentSub.depth && FolderStructureSyncService.pathsMatch(nodeParent, normCurrentPath)) ||
                    (!isFormatParent && isDirectSegmentChild && (
                        (node.parentId.isNotBlank() && (
                            node.parentId.equals(currentSubId, ignoreCase = true) ||
                            (currentSubIdSlug.isNotBlank() && nodeParentIdSlug == currentSubIdSlug)
                        ) && node.depth >= expectedChildDepth) ||
                        (node.parentName.isNotBlank() && (
                            node.parentName.equals(currentSub.name, ignoreCase = true) ||
                            (currentSubSlug.isNotBlank() && nodeParentNameSlug == currentSubSlug)
                        ) && node.depth >= expectedChildDepth)
                    ))
                )
        }.map { node ->
            val subItem = node.toSubExamItem(currentSub.name)
            if (normCurrentPath.isNotBlank() && !FolderStructureSyncService.isPathInsideOrEqualFolder(subItem.fullPath, normCurrentPath)) {
                val scopedFull = FolderStructureSyncService.normalizeFullPath("$normCurrentPath / ${subItem.name}")
                subItem.copy(
                    fullPath = scopedFull,
                    parentPath = normCurrentPath,
                    parentName = currentSub.name
                )
            } else {
                subItem
            }
        }

        val mergedByNormSlug = LinkedHashMap<String, SubExamItem>()
        for (item in directChildren) {
            val normKey = FolderStructureSyncService.normalizeLeafFolderSlug(cleanSlug(item.name)).ifBlank {
                FolderStructureSyncService.canonicalizeFolderPath(item.fullPath)
            }
            val stdDisplayName = when (normKey) {
                "mock_tests" -> "Mock Test"
                "practice_tests" -> "Short Practice Set"
                "pyq" -> "PYQ"
                "study_notes" -> "Notes"
                else -> item.name
            }
            val normalizedItem = if (stdDisplayName != item.name) item.copy(name = stdDisplayName) else item
            val existing = mergedByNormSlug[normKey]
            if (existing == null) {
                mergedByNormSlug[normKey] = normalizedItem
            } else {
                // Prefer the item whose fullPath includes the full ancestor chain
                val existingSegCount = FolderStructureSyncService.extractMeaningfulSegments(existing.fullPath).size
                val candidateSegCount = FolderStructureSyncService.extractMeaningfulSegments(normalizedItem.fullPath).size
                val base = if (candidateSegCount > existingSegCount) normalizedItem else existing
                mergedByNormSlug[normKey] = base.copy(
                    testCount = maxOf(existing.testCount, normalizedItem.testCount),
                    isLocked = existing.isLocked || normalizedItem.isLocked,
                    isPaid = existing.isPaid || normalizedItem.isPaid,
                    price = maxOf(existing.price, normalizedItem.price),
                    diamondPrice = maxOf(existing.diamondPrice, normalizedItem.diamondPrice),
                    bundlePrice = maxOf(existing.bundlePrice, normalizedItem.bundlePrice),
                    bundleDiamondPrice = maxOf(existing.bundleDiamondPrice, normalizedItem.bundleDiamondPrice),
                    hasChildren = existing.hasChildren || normalizedItem.hasChildren
                )
            }
        }

        mergedByNormSlug.values
            .sortedWith(compareBy<SubExamItem> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    // Active fullPath for fetching tests from admin_submissions & tests
    val activeFolderFullPath = remember(selectedSubExam, rootExamFullPath) {
        selectedSubExam?.fullPath?.takeIf { it.isNotBlank() } ?: rootExamFullPath
    }

    val activeFolderFirestorePath = remember(selectedSubExam, rootExamNode, activeFolderFullPath, isSubjectMode) {
        val defaultSec = if (isSubjectMode) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
        selectedSubExam?.firestorePath?.takeIf { it.isNotBlank() }
            ?: rootExamNode?.firestorePath?.takeIf { selectedSubExam == null && it.isNotBlank() }
            ?: FolderStructureSyncService.buildCandidateFirestorePaths(activeFolderFullPath, selectedSubExam?.sectionType ?: (rootExamNode?.sectionType ?: defaultSec)).firstOrNull().orEmpty()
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

    val defaultSectionForTests = if (isSubjectMode) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"

    val effectiveRootExamName = remember(rootExamNode, subjectStack.size, cleanInitialExam, selectedSubExam, activeFolderFullPath) {
        FolderStructureSyncService.extractMeaningfulSegments(activeFolderFullPath).firstOrNull()?.takeIf {
            it.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(it)
        }
            ?: rootExamNode?.title?.takeIf { it.isNotBlank() }
            ?: subjectStack.firstOrNull()?.name?.takeIf { it.isNotBlank() && !FolderStructureSyncService.isFormatBoxSlug(it) }
            ?: cleanInitialExam.ifBlank { selectedSubExam?.name.orEmpty() }
    }

    var rawLiveFolderTests by remember(activeFolderFullPath, activeFolderFirestorePath, activeChildFolderNames, isPaidCoursesOnlyMode, effectiveRootExamName) {
        val initialTests = if (!isPaidCoursesOnlyMode && activeFolderFullPath.isNotBlank()) {
            FolderStructureSyncService.getApprovedTestsForFullPathImmediate(
                fullPath = activeFolderFullPath,
                examName = effectiveRootExamName,
                subExamName = selectedSubExam?.name ?: effectiveRootExamName,
                firestorePath = activeFolderFirestorePath,
                folderId = activeFolderId,
                sectionType = selectedSubExam?.sectionType ?: (rootExamNode?.sectionType ?: defaultSectionForTests),
                childFolderNames = activeChildFolderNames
            )
        } else {
            emptyList()
        }
        mutableStateOf(initialTests)
    }
    var isLoadingFolderTests by remember(activeFolderFullPath, isPaidCoursesOnlyMode) {
        val alreadyLoaded = FolderStructureSyncService.inMemoryTestDocs.isNotEmpty() ||
            FolderStructureSyncService.cachedApprovedTestItems.value.isNotEmpty()
        mutableStateOf(!alreadyLoaded && rawLiveFolderTests.isEmpty())
    }

    DisposableEffect(activeFolderFullPath, activeFolderFirestorePath, activeChildFolderNames, isPaidCoursesOnlyMode, selectedSubExam, effectiveRootExamName) {
        if (isPaidCoursesOnlyMode && selectedSubExam == null) {
            val listener = FolderStructureSyncService.listenAllPaidTests(
                db = db,
                onResult = { tests ->
                    rawLiveFolderTests = tests
                    isLoadingFolderTests = false
                }
            )
            onDispose { listener.remove() }
        } else if (activeFolderFullPath.isNotBlank()) {
            val listener = FolderStructureSyncService.listenApprovedTestsForFullPath(
                db = db,
                fullPath = activeFolderFullPath,
                examName = effectiveRootExamName,
                subExamName = selectedSubExam?.name ?: effectiveRootExamName,
                firestorePath = activeFolderFirestorePath,
                folderId = activeFolderId,
                sectionType = selectedSubExam?.sectionType ?: (rootExamNode?.sectionType ?: defaultSectionForTests),
                childFolderNames = activeChildFolderNames,
                onResult = { tests ->
                    rawLiveFolderTests = if (isPaidCoursesOnlyMode) {
                        tests.filter { !it.isFreeDemoTest && it.hasAnyLockPrice }
                    } else {
                        tests
                    }
                    isLoadingFolderTests = false
                }
            )
            onDispose { listener.remove() }
        } else {
            isLoadingFolderTests = false
            onDispose { }
        }
    }

    // Propagate locked folder pricing (₹ / 💎) to tests inside the folder when a folder bundle price is set in AdminX
    val liveFolderTests = remember(rawLiveFolderTests, selectedSubExam, rootExamNode, isPaidCoursesOnlyMode) {
        val activeFolder = selectedSubExam
        val folderIsPaid = activeFolder != null && (activeFolder.isLocked || activeFolder.effectiveBundlePrice > 0 || activeFolder.effectiveBundleDiamondPrice > 0)
        val folderDemoIdsLower = activeFolder?.demoTestIds?.map { it.trim().lowercase(Locale.ROOT) }?.toSet() ?: emptySet()

        val enriched = if (!folderIsPaid || activeFolder == null) {
            rawLiveFolderTests
        } else {
            val fPrice = activeFolder.effectiveBundlePrice
            val fDiamonds = activeFolder.effectiveBundleDiamondPrice
            val fMode = activeFolder.resolvedPaymentMode
            val fAllowCash = activeFolder.isCashAllowed
            val fAllowDiamonds = activeFolder.isDiamondsAllowed
            val folderExplicitBundleIdsLower = activeFolder.bundleTestIds.map { it.trim().lowercase(Locale.ROOT) }.toSet()
            rawLiveFolderTests.map { t ->
                val isExplicitlyInFolderDemoList = (listOf(t.id) + t.alternateIds).any { it.trim().lowercase(Locale.ROOT) in folderDemoIdsLower }
                val isExplicitDemo = isExplicitlyInFolderDemoList || t.isDemo || t.isFreeDemo
                if (isExplicitDemo) {
                    t.copy(
                        isLocked = false,
                        isPaid = false,
                        isFree = true,
                        isDemo = true,
                        isFreeDemo = true,
                        price = 0,
                        diamondPrice = 0,
                        bundlePrice = 0,
                        bundleDiamondPrice = 0
                    )
                } else {
                    t.copy(
                        isLocked = true,
                        isPaid = true,
                        isFree = false,
                        isDemo = false,
                        isFreeDemo = false,
                        isBatchBundle = true,
                        price = if (t.price > 0) t.price else fPrice,
                        diamondPrice = if (t.diamondPrice > 0) t.diamondPrice else fDiamonds,
                        bundlePrice = fPrice,
                        bundleDiamondPrice = fDiamonds,
                        bundleFolderId = activeFolder.id.ifBlank { t.bundleFolderId },
                        bundleFolderPath = activeFolder.fullPath.ifBlank { t.bundleFolderPath },
                        paymentMode = fMode,
                        allowCash = fAllowCash,
                        allowDiamonds = fAllowDiamonds
                    )
                }
            }
        }

        if (isPaidCoursesOnlyMode) {
            enriched.filter { !it.isFreeDemoTest && it.hasAnyLockPrice }
        } else {
            enriched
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

    // Modal Dialogs for AdminX Locks, Dual Unlock (₹ UPI + 💎 Diamonds) & Live Diamond Store
    var lockedAlertMessage by remember { mutableStateOf<String?>(null) }
    var folderToUnlock by remember { mutableStateOf<SubExamItem?>(null) }
    var showDiamondStoreForFolder by remember { mutableStateOf(false) }

    if (lockedAlertMessage != null) {
        AlertDialog(
            onDismissRequest = { lockedAlertMessage = null },
            icon = {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(36.dp))
            },
            title = {
                Text("Access Restricted", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AceTextDark)
            },
            text = {
                Text(
                    lockedAlertMessage!!,
                    fontSize = 14.sp,
                    color = Color(0xFF475569),
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { lockedAlertMessage = null },
                    colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark)
                ) {
                    Text("Understood", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (folderToUnlock != null) {
        val f = folderToUnlock!!
        val userDiamonds by repository?.userDiamonds?.collectAsState() ?: remember { mutableStateOf(0) }
        val paymentConfig by repository?.paymentConfig?.collectAsState() ?: remember { mutableStateOf(PaymentConfig()) }
        val effectivePriceInr = f.effectiveBundlePrice
        val effectiveDiamondPrice = f.effectiveBundleDiamondPrice
        val folderIdsToGrant = remember(f) {
            buildList {
                add(f.id.ifBlank { f.fullPath })
                if (f.fullPath.isNotBlank()) add(f.fullPath)
                if (f.name.isNotBlank()) add(f.name)
                val fsDocId = f.firestorePath.substringAfterLast("/").trim()
                if (fsDocId.isNotBlank()) add(fsDocId)
            }.distinct()
        }
        val folderPathsToGrant = remember(f) {
            listOf(f.fullPath, f.firestorePath).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }
        val allBatchTestIds = remember(f, liveFolderTests) {
            (f.bundleTestIds + liveFolderTests.filter { !it.isFreeDemoTest }.flatMap { listOf(it.id) + it.alternateIds })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }

        DualUnlockItemDialog(
            itemTitle = f.name,
            itemSubtitle = "Includes all paid mock tests, PYQs & practice sets inside '${f.name}'.",
            isFolder = true,
            priceInr = effectivePriceInr,
            diamondPrice = effectiveDiamondPrice,
            studentDiamonds = userDiamonds,
            paymentConfig = paymentConfig,
            paymentMode = f.resolvedPaymentMode,
            allowCash = f.isCashAllowed,
            allowDiamonds = f.isDiamondsAllowed,
            isExpired = isItemExpired(f.id, accessExpiryTimestamps, latestUserDocSnapshot) || isItemExpired(f.fullPath, accessExpiryTimestamps, latestUserDocSnapshot),
            onDismiss = { folderToUnlock = null },
            onUnlockWithDiamonds = { expMillis, diamondCost ->
                val unlocked = repository?.unlockFolderWithDiamonds(
                    folderIdsToUnlock = folderIdsToGrant,
                    diamondPrice = diamondCost,
                    bundleFolderPaths = folderPathsToGrant,
                    bundleTestIds = allBatchTestIds,
                    expiryMillis = expMillis
                ) ?: false
                if (unlocked) {
                    folderToUnlock = null
                    selectedSubExam = f
                    android.widget.Toast.makeText(
                        context,
                        "${f.name} Full Batch unlocked!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onOpenDiamondStore = {
                showDiamondStoreForFolder = true
            },
            onPlayBillingSuccess = { expMillis, _ ->
                folderIdsToGrant.forEach { id ->
                    repository?.unlockFolderPurchase(
                        folderIdOrPath = id,
                        bundleFolderPath = f.fullPath,
                        bundleTestIds = allBatchTestIds,
                        expiryMillis = expMillis
                    )
                }
                folderToUnlock = null
                selectedSubExam = f
                android.widget.Toast.makeText(
                    context,
                    "Payment successful! ${f.name} Full Batch unlocked.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            },
            onBrowseFreeDemos = if (f.hasAnyDemoTests) {
                {
                    folderToUnlock = null
                    selectedSubExam = f
                }
            } else null
        )
    }

    if (showDiamondStoreForFolder) {
        val userDiamonds by repository?.userDiamonds?.collectAsState() ?: remember { mutableStateOf(0) }
        val paymentConfig by repository?.paymentConfig?.collectAsState() ?: remember { mutableStateOf(PaymentConfig()) }
        BuyDiamondsStoreDialog(
            studentDiamonds = userDiamonds,
            paymentConfig = paymentConfig,
            onDismiss = { showDiamondStoreForFolder = false },
            onPackagePurchased = { pack ->
                repository?.creditPurchasedDiamonds(pack.diamonds, pack.id, pack.priceInr)
                showDiamondStoreForFolder = false
                android.widget.Toast.makeText(
                    context,
                    "Payment successful! +${pack.diamonds} Diamonds added.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    val topBarTitle = when {
        selectedSubExam != null -> selectedSubExam?.name.orEmpty()
        isPaidCoursesOnlyMode -> "Paid Tests & Courses"
        isRootExplorer && isSubjectMode -> "Subject Wise Study Matrix"
        isRootExplorer -> "Courses & Test Series"
        else -> cleanInitialExam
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
                                text = topBarTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = AceTextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedSubExam != null) {
                                    selectedSubExam?.parentName?.ifBlank { cleanInitialExam.ifBlank { "Folder Explorer" } } ?: "Folder Explorer"
                                } else if (isSubjectMode) {
                                    "Subject Wise Study Matrix"
                                } else {
                                    "Government & Competitive Exams"
                                },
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

                // Breadcrumb Navigation Row (Auto-scrolling + Clickable)
                val breadcrumbScroll = rememberScrollState()
                LaunchedEffect(selectedSubExam?.id, subjectStack.size) {
                    breadcrumbScroll.animateScrollTo(breadcrumbScroll.maxValue)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8FAFC)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(breadcrumbScroll)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Home",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedSubExam == null && isRootExplorer) AceGreenDark else Color(0xFF64748B),
                            modifier = Modifier.clickable {
                                if (!isRootExplorer) {
                                    onBack()
                                } else {
                                    subjectStack.clear()
                                    selectedSubExam = null
                                }
                            }
                        )

                        if (isRootExplorer && isSubjectMode) {
                            Text(text = " › ", fontSize = 13.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                            Text(
                                text = "All Subjects",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedSubExam == null) AceGreenDark else Color(0xFF64748B),
                                modifier = Modifier.clickable {
                                    subjectStack.clear()
                                    selectedSubExam = null
                                }
                            )
                        } else if (!isRootExplorer && cleanInitialExam.isNotBlank()) {
                            Text(text = " › ", fontSize = 13.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                            Text(
                                text = rootExamNode?.title ?: cleanInitialExam,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedSubExam == null) AceGreenDark else Color(0xFF64748B),
                                modifier = Modifier.clickable {
                                    subjectStack.clear()
                                    selectedSubExam = null
                                }
                            )
                        }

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
            val isHomeCatalogReady = repository?.isHomeCatalogReady?.collectAsState()?.value ?: true
            val combinedFolderAndTestEntitlements = remember(unlockedFolderIds, purchasedTestIds) {
                unlockedFolderIds + purchasedTestIds
            }
            val navDepth = if (selectedSubExam == null) 0 else subjectStack.size + 1
            var previousNavDepth by remember { mutableIntStateOf(navDepth) }
            LaunchedEffect(navDepth) {
                previousNavDepth = navDepth
            }
            val folderNavStateKey = "${selectedSubExam?.id ?: "__ROOT__"}|${subjectStack.size}|$isPaidCoursesOnlyMode"

            AnimatedContent(
                targetState = folderNavStateKey,
                transitionSpec = {
                    AppRouteTransitions.folderDepthTransition(goingDeeper = navDepth >= previousNavDepth)
                },
                label = "exam_folder_explorer_depth"
            ) { _ ->
                if (!isHomeCatalogReady && allNodes.isEmpty()) {
                    YouTubeStyleFolderTestsSkeleton()
                } else if (isPaidCoursesOnlyMode && selectedSubExam == null) {
                    if (isLoadingFolderTests) {
                        YouTubeStyleFolderTestsSkeleton()
                    } else {
                        TestsListView(
                            title = "Paid Tests & Courses",
                            subtitle = if (liveFolderTests.isNotEmpty()) {
                                "${liveFolderTests.size} Paid Tests Available"
                            } else {
                                "Only paid & locked tests appear here"
                            },
                            tests = liveFolderTests,
                            savedAttempts = savedAttempts,
                            onAttemptTest = onAttemptTest,
                            repository = repository,
                            paidOnlyMode = true,
                            onLockedClick = { title ->
                                lockedAlertMessage = "Access to \"$title\" is currently restricted."
                            }
                        )
                    }
                } else if (selectedSubExam == null && isRootExplorer) {
                    RootFolderExplorerView(
                        allNodes = allNodes,
                        unlockedFolderIds = combinedFolderAndTestEntitlements,
                        isAllUnlocked = isAllUnlocked,
                        subjectOnlyMode = isSubjectMode,
                        onSelectFolder = { folder ->
                            selectedSubExam = folder
                        },
                        onLockedFolderClick = { folder ->
                            selectedSubExam = folder
                        },
                        onUnlockPaidFolder = { folder ->
                            selectedSubExam = folder
                        },
                        revokedFolderIds = revokedFolderIds,
                        accessExpiryTimestamps = accessExpiryTimestamps,
                        userDoc = latestUserDocSnapshot
                    )
                } else if (selectedSubExam == null) {
                    // Specific exam or subject root (e.g. GENERAL SCIENCE, SSC, CHANDIGARH POLICE)
                    if (subExams.isNotEmpty()) {
                        SubExamsListView(
                            examName = rootExamNode?.title ?: cleanInitialExam,
                            examIconType = rootExamNode?.iconType?.ifBlank { examIconType } ?: examIconType,
                            folderPath = activeFolderFullPath.ifBlank { rootExamNode?.fullPath ?: cleanInitialExam },
                            subExams = subExams,
                            unlockedFolderIds = combinedFolderAndTestEntitlements,
                            isAllUnlocked = isAllUnlocked,
                            onSelectSubExam = { subExam ->
                                selectedSubExam = subExam
                            },
                            onLockedFolderClick = { folder ->
                                selectedSubExam = folder
                            },
                            onUnlockPaidFolder = { folder ->
                                selectedSubExam = folder
                            },
                            revokedFolderIds = revokedFolderIds,
                            accessExpiryTimestamps = accessExpiryTimestamps,
                            userDoc = latestUserDocSnapshot
                        )
                    } else if (liveFolderTests.isNotEmpty()) {
                        TestsListView(
                            title = formatTestsHeaderTitle(cleanInitialExam),
                            subtitle = activeFolderFullPath,
                            tests = liveFolderTests,
                            savedAttempts = savedAttempts,
                            onAttemptTest = onAttemptTest,
                            repository = repository,
                            onLockedClick = { title ->
                                lockedAlertMessage = "Access to \"$title\" is currently restricted."
                            }
                        )
                    } else if (isLoadingFolderTests) {
                        YouTubeStyleFolderTestsSkeleton()
                    } else {
                        SubExamsListView(
                            examName = rootExamNode?.title ?: cleanInitialExam,
                            examIconType = rootExamNode?.iconType?.ifBlank { examIconType } ?: examIconType,
                            folderPath = activeFolderFullPath.ifBlank { rootExamNode?.fullPath ?: cleanInitialExam },
                            subExams = subExams,
                            unlockedFolderIds = combinedFolderAndTestEntitlements,
                            isAllUnlocked = isAllUnlocked,
                            onSelectSubExam = { subExam ->
                                selectedSubExam = subExam
                            },
                            onLockedFolderClick = { folder ->
                                selectedSubExam = folder
                            },
                            onUnlockPaidFolder = { folder ->
                                selectedSubExam = folder
                            },
                            revokedFolderIds = revokedFolderIds,
                            accessExpiryTimestamps = accessExpiryTimestamps,
                            userDoc = latestUserDocSnapshot
                        )
                    }
                } else {
                    val currentSubExam = selectedSubExam
                    if (nestedSubjects.isNotEmpty()) {
                        SubExamsListView(
                            examName = currentSubExam?.name ?: cleanInitialExam,
                            examIconType = currentSubExam?.iconType?.ifBlank { examIconType } ?: examIconType,
                            folderPath = activeFolderFullPath.ifBlank { currentSubExam?.fullPath.orEmpty() },
                            subExams = nestedSubjects,
                            unlockedFolderIds = combinedFolderAndTestEntitlements,
                            isAllUnlocked = isAllUnlocked,
                            onSelectSubExam = { childFolder ->
                                currentSubExam?.let { subjectStack.add(it) }
                                selectedSubExam = childFolder
                            },
                            onLockedFolderClick = { folder ->
                                currentSubExam?.let { subjectStack.add(it) }
                                selectedSubExam = folder
                            },
                            onUnlockPaidFolder = { folder ->
                                currentSubExam?.let { subjectStack.add(it) }
                                selectedSubExam = folder
                            },
                            revokedFolderIds = revokedFolderIds,
                            accessExpiryTimestamps = accessExpiryTimestamps,
                            userDoc = latestUserDocSnapshot
                        )
                    } else if (isLoadingFolderTests) {
                        YouTubeStyleFolderTestsSkeleton()
                    } else {
                        TestsListView(
                            title = formatTestsHeaderTitle(currentSubExam?.name ?: cleanInitialExam),
                            subtitle = if (liveFolderTests.isNotEmpty()) {
                                "${liveFolderTests.size} Tests • $activeFolderFullPath"
                            } else {
                                activeFolderFullPath
                            },
                            tests = liveFolderTests,
                            savedAttempts = savedAttempts,
                            onAttemptTest = onAttemptTest,
                            repository = repository,
                            onLockedClick = { title ->
                                lockedAlertMessage = "Access to \"$title\" is currently restricted."
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatTestsHeaderTitle(rawName: String): String {
    val clean = rawName.trim()
    return when {
        clean.isBlank() -> "Mock Tests"
        clean.endsWith("Tests", ignoreCase = true) || clean.endsWith("Test", ignoreCase = true) -> clean
        else -> "$clean Tests"
    }
}

@Composable
private fun YouTubeStyleFolderTestsSkeleton() {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "yt_folder_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1150,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "yt_folder_shimmer_x"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE2E8F0),
            Color(0xFFF8FAFC),
            Color(0xFFE2E8F0)
        ),
        start = androidx.compose.ui.geometry.Offset(translateAnim - 400f, translateAnim - 400f),
        end = androidx.compose.ui.geometry.Offset(translateAnim, translateAnim)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(4) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(shimmerBrush)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(shimmerBrush)
                    )
                }
            }
        }
    }
}

private fun isStrictRootNode(node: FileSystemNode): Boolean {
    if (node.title.isBlank()) return false
    if (FolderStructureSyncService.isSectionContainerSegment(node.title)) return false
    if (FolderStructureSyncService.isFormatBoxSlug(node.title)) return false
    if (FolderStructureSyncService.extractMeaningfulSegments(node.fullPath).size > 1) return false
    return true
}

/**
 * Root View showing Government & Competitive Exams and/or Subject Wise Study Matrix
 */
@Composable
fun RootFolderExplorerView(
    allNodes: List<FileSystemNode>,
    unlockedFolderIds: Set<String>,
    isAllUnlocked: Boolean,
    subjectOnlyMode: Boolean = false,
    onSelectFolder: (SubExamItem) -> Unit,
    onLockedFolderClick: (SubExamItem) -> Unit,
    onUnlockPaidFolder: (SubExamItem) -> Unit,
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null
) {
    val subjectFolders = remember(allNodes) {
        allNodes.filter {
            it.sectionType.equals("SUBJECT_WISE", ignoreCase = true) && isStrictRootNode(it)
        }.distinctBy { cleanSlug(it.title) }
        .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
        .map { it.toSubExamItem("Subject Wise Study") }
    }

    val subjectSlugs = remember(subjectFolders) {
        subjectFolders.map { cleanSlug(it.name) }.toSet()
    }

    val competitiveFolders = remember(allNodes, subjectSlugs) {
        allNodes.filter {
            it.sectionType.equals("GOVERNMENT_COMPETITIVE", ignoreCase = true) &&
                isStrictRootNode(it) &&
                cleanSlug(it.title) !in subjectSlugs
        }.distinctBy { cleanSlug(it.title) }
        .sortedWith(compareBy<FileSystemNode> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }.thenBy { it.title })
        .map { it.toSubExamItem("Competitive") }
    }

    var selectedRootTab by remember(subjectOnlyMode) { mutableStateOf(if (subjectOnlyMode) 2 else 0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Tab Pills Row for Quick Switch (only shown when not strictly in Subject-Only view)
        if (!subjectOnlyMode) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All", "Competitive", "Subject-Wise").forEachIndexed { index, label ->
                        val isSelected = selectedRootTab == index
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) AceGreenDark else Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) AceGreenDark else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedRootTab = index }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF334155),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        // SECTION 1: Government & Competitive Exams
        if (!subjectOnlyMode && (selectedRootTab == 0 || selectedRootTab == 1)) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFEF3C7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Government & Competitive Exams",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "${competitiveFolders.size} Exam Categories",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }

            itemsIndexed(
                items = competitiveFolders,
                key = { _, folder -> "comp_${folder.id}" },
                contentType = { _, _ -> "folder_card" }
            ) { idx, folder ->
                StaggeredEntrance(
                    index = idx,
                    style = EntranceStyle.SLIDE_START,
                    triggerKey = folder.id
                ) {
                    FolderCardItem(
                        folder = folder,
                        unlockedFolderIds = unlockedFolderIds,
                        isAllUnlocked = isAllUnlocked,
                        onSelect = { onSelectFolder(folder) },
                        onLockedClick = { onLockedFolderClick(folder) },
                        onUnlockPaid = { onUnlockPaidFolder(folder) },
                        revokedFolderIds = revokedFolderIds,
                        accessExpiryTimestamps = accessExpiryTimestamps,
                        userDoc = userDoc
                    )
                }
            }
        }

        // SECTION 2: Subject Wise Study Matrix
        if (subjectOnlyMode || selectedRootTab == 0 || selectedRootTab == 2) {
            item(contentType = "section_header") {
                Spacer(modifier = Modifier.height(if (subjectOnlyMode) 0.dp else 8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = if (subjectOnlyMode) 2.dp else 8.dp, bottom = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE0E7FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = Color(0xFF4338CA),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Subject Wise Study Matrix",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark
                        )
                        Text(
                            text = "${subjectFolders.size} Subjects available",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }

            itemsIndexed(
                items = subjectFolders,
                key = { _, folder -> "subj_${folder.id}" },
                contentType = { _, _ -> "folder_card" }
            ) { idx, folder ->
                StaggeredEntrance(
                    index = idx,
                    style = EntranceStyle.SLIDE_START,
                    triggerKey = folder.id
                ) {
                    FolderCardItem(
                        folder = folder,
                        unlockedFolderIds = unlockedFolderIds,
                        isAllUnlocked = isAllUnlocked,
                        onSelect = { onSelectFolder(folder) },
                        onLockedClick = { onLockedFolderClick(folder) },
                        onUnlockPaid = { onUnlockPaidFolder(folder) },
                        revokedFolderIds = revokedFolderIds,
                        accessExpiryTimestamps = accessExpiryTimestamps,
                        userDoc = userDoc
                    )
                }
            }
        }
    }
}

/**
 * Checks whether a Folder / Sub-Folder is unlocked for the current student via
 * `allTestsUnlocked == true`, `unlockedFolderIds`, or `purchasedTestIds` (including parent folder IDs
 * or all `bundleTestIds` in the batch).
 */
fun isItemExpired(
    key: String,
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null
): Boolean {
    if (key.isBlank()) return false
    val cleanKey = key.trim()
    val remoteExpiryMap = userDoc?.get("accessExpiryTimestamps") as? Map<*, *>
    val exp = when {
        remoteExpiryMap != null && remoteExpiryMap.containsKey(cleanKey) -> when (val v = remoteExpiryMap[cleanKey]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: 0L
            is com.google.firebase.Timestamp -> v.toDate().time
            else -> 0L
        }
        accessExpiryTimestamps.containsKey(cleanKey) -> accessExpiryTimestamps[cleanKey] ?: 0L
        else -> 0L
    }
    return exp > 0L && System.currentTimeMillis() >= exp
}

/**
 * Checks whether a Folder / Sub-Folder is unlocked for the current student via:
 * STEP 1: Revocation Check (Band/Blocked) - Highest Priority
 * STEP 2: VIP Master Pass Check
 * STEP 3: Active Validity & Folder Purchase Check
 */
fun isFolderEntitledForUser(
    folder: SubExamItem,
    unlockedFolderIds: Set<String>,
    purchasedTestIds: Set<String> = emptySet(),
    isAllUnlocked: Boolean = false,
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null
): Boolean {
    val now = System.currentTimeMillis()
    val remoteRevoked = buildList {
        listOf("revokedItemIds", "revokedItems", "revokedFolderIds", "revokedFolders", "revokedFolderPaths", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { field ->
            val raw = userDoc?.get(field)
            if (raw is List<*>) {
                raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            } else if (raw is Map<*, *>) {
                raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            }
        }
    }
    val allRevoked = (revokedFolderIds + remoteRevoked).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()

    val fsDocId = folder.firestorePath.substringAfterLast("/").trim()
    val folderKeys = listOf(folder.id, fsDocId, folder.name, folder.fullPath)
        .map { it.trim() }
        .filter { it.isNotBlank() }

    val remoteExpiryMaps = listOf(
        userDoc?.get("accessExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("planExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("batchExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("folderExpiryMap") as? Map<*, *>,
        userDoc?.get("testExpiryMap") as? Map<*, *>
    )

    fun getExpiry(key: String): Long {
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) return 0L
        for (m in remoteExpiryMaps) {
            if (m != null && m.containsKey(cleanKey)) {
                return when (val v = m[cleanKey]) {
                    is Number -> v.toLong()
                    is String -> v.toLongOrNull() ?: 0L
                    is com.google.firebase.Timestamp -> v.toDate().time
                    else -> 0L
                }
            }
        }
        return accessExpiryTimestamps[cleanKey] ?: 0L
    }

    // STEP 1: Revocation & Early Expiry Check (Highest Priority)
    val isAnyRevoked = folderKeys.any { it.lowercase(Locale.ROOT) in allRevoked || cleanSlug(it) in allRevoked.map { s -> cleanSlug(s) } }
    val isAnyExpired = folderKeys.any { k -> val exp = getExpiry(k); exp in 1L..now }
    if (isAnyRevoked || isAnyExpired) {
        return false
    }

    // STEP 2: VIP Master Pass Check
    val isVip = isAllUnlocked || userDoc?.getBoolean("unlockAllTests") == true || userDoc?.getBoolean("allTestsUnlocked") == true
    if (isVip) return true

    if (unlockedFolderIds.isEmpty() && purchasedTestIds.isEmpty()) return false

    // Check validity helper
    val remoteExpiryMap = userDoc?.get("accessExpiryTimestamps") as? Map<*, *>
    fun isItemValid(key: String): Boolean {
        if (key.isBlank()) return true
        val cleanKey = key.trim()
        val exp = when {
            remoteExpiryMap != null && remoteExpiryMap.containsKey(cleanKey) -> when (val v = remoteExpiryMap[cleanKey]) {
                is Number -> v.toLong()
                is String -> v.toLongOrNull() ?: 0L
                is com.google.firebase.Timestamp -> v.toDate().time
                else -> 0L
            }
            accessExpiryTimestamps.containsKey(cleanKey) -> accessExpiryTimestamps[cleanKey] ?: 0L
            else -> 0L // Grandfathered older purchase without expiry timestamp recorded
        }
        return exp == 0L || now < exp
    }

    val remoteUnlocked = (userDoc?.get("unlockedFolderIds") as? List<*>)?.mapNotNull { it?.toString()?.trim() } ?: emptyList()
    val remotePurchased = (userDoc?.get("purchasedTestIds") as? List<*>)?.mapNotNull { it?.toString()?.trim() } ?: emptyList()

    val combinedLower = (unlockedFolderIds + purchasedTestIds + remoteUnlocked + remotePurchased)
        .map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.isNotBlank() }
        .toSet()
    val combinedSlugs = combinedLower.map { cleanSlug(it) }.filter { it.isNotBlank() }.toSet()

    val candidateValues = folderKeys.filter {
        !FolderStructureSyncService.isSectionContainerSegment(it) &&
            !FolderStructureSyncService.isFormatBoxSlug(it)
    }

    val matchedCandidate = candidateValues.firstOrNull { it.lowercase(Locale.ROOT) in combinedLower || cleanSlug(it) in combinedSlugs }
    if (matchedCandidate != null) {
        return isItemValid(matchedCandidate)
    }

    // If all paid tests in this batch are in purchasedTestIds, the folder batch itself is unlocked
    val nonBlankBundleIds = folder.bundleTestIds.map { it.trim() }.filter { it.isNotBlank() }
    if (nonBlankBundleIds.isNotEmpty() && nonBlankBundleIds.all { it.lowercase(Locale.ROOT) in combinedLower }) {
        return nonBlankBundleIds.all { isItemValid(it) }
    }

    val meaningful = FolderStructureSyncService.extractMeaningfulSegments(folder.fullPath)
    for (i in meaningful.indices) {
        val seg = meaningful[i]
        val prefixSlug = cleanSlug(meaningful.subList(0, i + 1).joinToString("_"))
        val isRootExamSeg = i == 0 && !FolderStructureSyncService.isFormatBoxSlug(seg)
        if (prefixSlug in combinedSlugs || (isRootExamSeg && (seg.lowercase(Locale.ROOT) in combinedLower || cleanSlug(seg) in combinedSlugs))) {
            return isItemValid(seg)
        }
    }
    return false
}

/**
 * Checks whether an individual Mock Test is accessible for the current student in strict priority:
 * STEP 1: Revocation Check (Band/Blocked) - Highest Priority
 * STEP 2: Free Demo Test Check - !test.isPaid || test.isDemo || test.isFree || test.isFreeDemo
 * STEP 3: VIP Master Pass Check
 * STEP 4: Expiry & Active Validity Check (accessExpiryTimestamps)
 * STEP 5: Folder Level Purchase / Unlock Check
 * STEP 6: Individual Test Purchase / Unlock Check
 */
fun isTestUnlockedForStudent(
    test: TestItem,
    activeFolderFullPath: String = "",
    unlockedFolderIds: Set<String> = emptySet(),
    purchasedTestIds: Set<String> = emptySet(),
    isAllUnlocked: Boolean = false,
    revokedTestIds: Set<String> = emptySet(),
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null,
    parentFolder: SubExamItem? = null
): Boolean {
    val now = System.currentTimeMillis()
    val testId = test.id.trim()

    // STEP 1: Revocation & Early Expiry Check (Highest Priority)
    val remoteRevokedTests = buildList {
        listOf("revokedItemIds", "revokedItems", "revokedTestIds", "revokedTests", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { field ->
            val raw = userDoc?.get(field)
            if (raw is List<*>) {
                raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            } else if (raw is Map<*, *>) {
                raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            }
        }
    }.mapNotNull { it?.toString()?.trim() }.filter { it.isNotBlank() }
    val allRevokedTests = (revokedTestIds + remoteRevokedTests).map { it.lowercase(Locale.ROOT) }.toSet()

    val remoteRevokedFolders = buildList {
        listOf("revokedItemIds", "revokedItems", "revokedFolderIds", "revokedFolders", "revokedFolderPaths", "blockedBatchIds", "bannedFolderIds", "bannedTestIds").forEach { field ->
            val raw = userDoc?.get(field)
            if (raw is List<*>) {
                raw.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            } else if (raw is Map<*, *>) {
                raw.filter { it.value == true || it.value == "true" || it.value == 1 || it.value == 1L }.keys.forEach { it?.toString()?.trim()?.let { s -> if (s.isNotBlank()) add(s) } }
            }
        }
    }.mapNotNull { it?.toString()?.trim() }.filter { it.isNotBlank() }
    val allRevokedFolders = (revokedFolderIds + remoteRevokedFolders).map { it.lowercase(Locale.ROOT) }.toSet()

    val remoteExpiryMaps = listOf(
        userDoc?.get("accessExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("planExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("batchExpiryTimestamps") as? Map<*, *>,
        userDoc?.get("folderExpiryMap") as? Map<*, *>,
        userDoc?.get("testExpiryMap") as? Map<*, *>
    )

    fun testKeyExpiry(key: String): Long {
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) return 0L
        for (m in remoteExpiryMaps) {
            if (m != null && m.containsKey(cleanKey)) {
                return when (val v = m[cleanKey]) {
                    is Number -> v.toLong()
                    is String -> v.toLongOrNull() ?: 0L
                    is com.google.firebase.Timestamp -> v.toDate().time
                    else -> 0L
                }
            }
        }
        return accessExpiryTimestamps[cleanKey] ?: 0L
    }

    val isTestDirectlyRevoked = testId.lowercase(Locale.ROOT) in allRevokedTests || test.alternateIds.any { it.trim().lowercase(Locale.ROOT) in allRevokedTests }
    val isTestDirectlyExpired = (listOf(testId) + test.alternateIds).any { k -> val exp = testKeyExpiry(k); exp in 1L..now }
    if (isTestDirectlyRevoked || isTestDirectlyExpired) {
        return false
    }

    val folderCandidates = listOfNotNull(
        parentFolder?.id,
        parentFolder?.fullPath,
        parentFolder?.name,
        test.bundleFolderId.takeIf { it.isNotBlank() },
        test.bundleFolderPath.takeIf { it.isNotBlank() },
        test.folderId.takeIf { it.isNotBlank() },
        test.folderPath.takeIf { it.isNotBlank() }
    ).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }

    val isFolderRevoked = folderCandidates.any { it in allRevokedFolders || cleanSlug(it) in allRevokedFolders.map { s -> cleanSlug(s) } }
    val isFolderExpired = folderCandidates.any { k -> val exp = testKeyExpiry(k); exp in 1L..now }
    if (isFolderRevoked || isFolderExpired) {
        return false
    }

    // STEP 2: Free Demo Test Check
    // A test is free ONLY if explicitly marked demo/free or listed in the parent folder's demoTestIds
    val isDemoInParentFolder = parentFolder != null && (
        test.id in parentFolder.demoTestIds ||
        test.alternateIds.any { it in parentFolder.demoTestIds }
    )
    val isExplicitFreeDemo = test.isDemo || test.isFreeDemo || isDemoInParentFolder
    if (isExplicitFreeDemo) {
        return true
    }
    if (!test.isPaid && !test.isLocked && !test.hasAnyLockPrice) {
        return true
    }

    // STEP 3: VIP Master Pass Check
    val isVip = isAllUnlocked || userDoc?.getBoolean("unlockAllTests") == true || userDoc?.getBoolean("allTestsUnlocked") == true
    if (isVip) return true

    // STEP 4: Expiry & Active Validity Check Helper
    val remoteExpiryMap = userDoc?.get("accessExpiryTimestamps") as? Map<*, *>
    fun isItemValid(key: String): Boolean {
        if (key.isBlank()) return true
        val cleanKey = key.trim()
        val exp = when {
            remoteExpiryMap != null && remoteExpiryMap.containsKey(cleanKey) -> when (val v = remoteExpiryMap[cleanKey]) {
                is Number -> v.toLong()
                is String -> v.toLongOrNull() ?: 0L
                is com.google.firebase.Timestamp -> v.toDate().time
                else -> 0L
            }
            accessExpiryTimestamps.containsKey(cleanKey) -> accessExpiryTimestamps[cleanKey] ?: 0L
            else -> 0L // 0L means Lifetime / Grandfathered
        }
        return exp == 0L || now < exp
    }

    // STEP 5: Folder Level Purchase / Unlock Check
    val remoteUnlockedFolders = (userDoc?.get("unlockedFolderIds") as? List<*>)?.mapNotNull { it?.toString()?.trim() } ?: emptyList()
    val allUnlockedFolders = (unlockedFolderIds + remoteUnlockedFolders).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
    val allUnlockedFolderSlugs = allUnlockedFolders.map { cleanSlug(it) }.filter { it.isNotBlank() }.toSet()

    for (fCandidate in folderCandidates) {
        if (fCandidate in allUnlockedFolders || cleanSlug(fCandidate) in allUnlockedFolderSlugs) {
            if (isItemValid(fCandidate)) return true
        }
    }

    val pathsToInspect = listOf(test.bundleFolderPath, test.folderPath, activeFolderFullPath, parentFolder?.fullPath.orEmpty())
        .map { it.trim() }.filter { it.isNotBlank() }.distinct()
    for (pathCandidate in pathsToInspect) {
        val meaningful = FolderStructureSyncService.extractMeaningfulSegments(pathCandidate)
        for (i in meaningful.indices) {
            val seg = meaningful[i]
            val prefixSlug = cleanSlug(meaningful.subList(0, i + 1).joinToString("_"))
            val isRootExamSeg = i == 0 && !FolderStructureSyncService.isFormatBoxSlug(seg)
            if (prefixSlug in allUnlockedFolderSlugs || (isRootExamSeg && (seg.lowercase(Locale.ROOT) in allUnlockedFolders || cleanSlug(seg) in allUnlockedFolderSlugs))) {
                if (isItemValid(seg)) return true
            }
        }
    }

    // STEP 6: Individual Test Purchase / Unlock Check
    val remotePurchasedTests = (userDoc?.get("purchasedTestIds") as? List<*>)?.mapNotNull { it?.toString()?.trim() } ?: emptyList()
    val allPurchasedTests = (purchasedTestIds + remotePurchasedTests).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()

    if (testId.lowercase(Locale.ROOT) in allPurchasedTests && isItemValid(testId)) {
        return true
    }
    for (alt in test.alternateIds) {
        val cleanAlt = alt.trim().lowercase(Locale.ROOT)
        if (cleanAlt in allPurchasedTests && isItemValid(cleanAlt)) {
            return true
        }
    }
    for (bundleId in test.bundleTestIds) {
        val cleanBundleId = bundleId.trim().lowercase(Locale.ROOT)
        if (cleanBundleId in allPurchasedTests && isItemValid(cleanBundleId)) {
            return true
        }
    }

    return false // Locked
}

fun isTestEntitledForUser(
    test: TestItem,
    activeFolderFullPath: String,
    unlockedFolderIds: Set<String>,
    purchasedTestIds: Set<String>,
    isAllUnlocked: Boolean,
    revokedTestIds: Set<String> = emptySet(),
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null,
    parentFolder: SubExamItem? = null
): Boolean = isTestUnlockedForStudent(
    test = test,
    activeFolderFullPath = activeFolderFullPath,
    unlockedFolderIds = unlockedFolderIds,
    purchasedTestIds = purchasedTestIds,
    isAllUnlocked = isAllUnlocked,
    revokedTestIds = revokedTestIds,
    revokedFolderIds = revokedFolderIds,
    accessExpiryTimestamps = accessExpiryTimestamps,
    userDoc = userDoc,
    parentFolder = parentFolder
)

/**
 * Standard Folder Item Card supporting AdminX Real-Time Lock / Free Demo Status & Batch Pricing (₹ / 💎)
 */
@Composable
fun FolderCardItem(
    folder: SubExamItem,
    unlockedFolderIds: Set<String>,
    isAllUnlocked: Boolean,
    onSelect: () -> Unit,
    onLockedClick: () -> Unit,
    onUnlockPaid: () -> Unit,
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null
) {
    // Folders themselves are never locked; only individual tests inside are locked when starting a test.
    val isFolderLockedForUser = false

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .bouncyClick(scaleDown = 0.96f) {
                onSelect()
            }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 3.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AceGreenDark.copy(alpha = 0.85f))
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(
                1.2.dp,
                if (isFolderLockedForUser) Color(0xFFFDE68A) else Color(0xFFC8DCD3)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val resolvedSubIcon = resolveFolderIconType(folder.iconType, folder.name)
                    val (iconBg, iconBorder) = when {
                        resolvedSubIcon in setOf("atom", "physics", "science", "globe", "geo") -> Color(0xFFE0F2FE) to Color(0xFF38BDF8).copy(alpha = 0.4f)
                        resolvedSubIcon in setOf("trophy", "pyq", "calculate", "pi", "landmark") -> Color(0xFFFEF3C7) to Color(0xFFF59E0B).copy(alpha = 0.4f)
                        resolvedSubIcon in setOf("flask", "chem", "psychology", "brain", "book") -> Color(0xFFF3E8FF) to Color(0xFFA855F7).copy(alpha = 0.35f)
                        resolvedSubIcon in setOf("gavel", "polity", "helmet", "hist", "rocket") -> Color(0xFFFFEDD5) to Color(0xFFF97316).copy(alpha = 0.35f)
                        folder.sectionType.contains("SUBJECT") -> Color(0xFFEFF6FF) to Color(0xFF3B82F6).copy(alpha = 0.3f)
                        else -> Color(0xFFDCFCE7) to AceGreen.copy(alpha = 0.28f)
                    }
                    val folderLogoAsset = androidx.compose.runtime.remember(folder.id, folder.name) {
                        com.example.ui.components.BrandLogoResolver.resolveLogoAssetUri(
                            title = folder.name,
                            nodeId = folder.id
                        )
                    }
                    if (folderLogoAsset != null) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(percent = 20))
                        ) {
                            com.example.ui.components.BrandLogoImage(
                                assetUri = folderLogoAsset,
                                contentDescription = folder.name,
                                cornerPercent = 20
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(iconBg)
                                .border(1.dp, iconBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            AceCategoryVectorIcon(
                                iconType = resolvedSubIcon,
                                folderName = folder.name,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        if (folder.testCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(bottom = 2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFECFDF5),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA7F3D0))
                                ) {
                                    Text(
                                        text = if (folder.testCount == 1) "1 Test" else "${folder.testCount} Tests",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceGreenDark,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = folder.name,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = AceTextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (folder.hindiName.isNotBlank() && folder.hindiName != folder.name) {
                            Text(
                                text = folder.hindiName,
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Right side: clean arrow
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(AceCardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = "Open",
                            tint = AceGreenDark,
                            modifier = Modifier.size(11.dp)
                        )
                    }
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
    examIconType: String = "folder",
    folderPath: String = "",
    subExams: List<SubExamItem>,
    unlockedFolderIds: Set<String> = emptySet(),
    isAllUnlocked: Boolean = false,
    onSelectSubExam: (SubExamItem) -> Unit,
    onLockedFolderClick: ((SubExamItem) -> Unit)? = null,
    onUnlockPaidFolder: ((SubExamItem) -> Unit)? = null,
    revokedFolderIds: Set<String> = emptySet(),
    accessExpiryTimestamps: Map<String, Long> = emptyMap(),
    userDoc: com.google.firebase.firestore.DocumentSnapshot? = null
) {
    if (subExams.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No test folders available in Cloud for $examName yet.",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
        }
    } else {
        val totalTestsInSubfolders = remember(subExams) { subExams.sumOf { it.testCount.coerceAtLeast(0) } }
        val demoFoldersCount = remember(subExams) { subExams.count { !it.isLocked || it.hasAnyDemoTests } }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "subexam_hero_${examName}_$folderPath") {
                FolderExplorerHeaderCard(
                    title = examName,
                    subtitle = folderPath.ifBlank { "Explore organized folders & test series" },
                    iconType = resolveFolderIconType(examIconType, examName),
                    depthLabel = "EXPLORE FOLDERS",
                    accentColor = AceGreenDark,
                    subfolderCount = subExams.size,
                    testCount = totalTestsInSubfolders,
                    demoCount = demoFoldersCount
                )
            }

            itemsIndexed(
                items = subExams,
                key = { _, subExam -> subExam.id },
                contentType = { _, _ -> "sub_folder_card" }
            ) { idx, subExam ->
                StaggeredEntrance(
                    index = idx,
                    style = EntranceStyle.SLIDE_START,
                    triggerKey = subExam.id
                ) {
                    FolderCardItem(
                        folder = subExam,
                        unlockedFolderIds = unlockedFolderIds,
                        isAllUnlocked = isAllUnlocked,
                        onSelect = { onSelectSubExam(subExam) },
                        onLockedClick = { onLockedFolderClick?.invoke(subExam) ?: onSelectSubExam(subExam) },
                        onUnlockPaid = { onUnlockPaidFolder?.invoke(subExam) ?: onSelectSubExam(subExam) },
                        revokedFolderIds = revokedFolderIds,
                        accessExpiryTimestamps = accessExpiryTimestamps,
                        userDoc = userDoc
                    )
                }
            }
        }
    }
}

/**
 * Tests List with TestCard, Pull-to-Refresh, and Top Refresh Icon Button (Pillar 2)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestsListView(
    title: String,
    subtitle: String,
    tests: List<TestItem>,
    savedAttempts: List<TestAttemptRecord>,
    onAttemptTest: (String) -> Unit,
    repository: AppRepository?,
    paidOnlyMode: Boolean = false,
    onLockedClick: ((String) -> Unit)? = null
) {
    val purchasedTestIds by repository?.purchasedTestIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val unlockedFolderIds by repository?.unlockedFolderIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val isAllUnlocked by repository?.unlockAllTests?.collectAsState() ?: remember { mutableStateOf(false) }
    val revokedTestIds by repository?.revokedTestIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val revokedFolderIds by repository?.revokedFolderIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val accessExpiryTimestamps by repository?.accessExpiryTimestamps?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val latestUserDocSnapshot by repository?.latestUserDocSnapshot?.collectAsState() ?: remember { mutableStateOf(null) }
    val studentDiamonds by repository?.userDiamonds?.collectAsState() ?: remember { mutableStateOf(0) }
    val paymentConfig by repository?.paymentConfig?.collectAsState() ?: remember { mutableStateOf(PaymentConfig()) }
    var paidTestToUnlock by remember { mutableStateOf<TestItem?>(null) }
    var activePdfViewerTest by remember { mutableStateOf<TestItem?>(null) }
    var showDiamondStoreSheet by remember { mutableStateOf(false) }
    var selectedFilter by remember(paidOnlyMode) { mutableStateOf(if (paidOnlyMode) "Paid" else "All") } // "All", "Free", "Paid"
    var isRefreshing by remember { mutableStateOf(false) }

    val triggerManualRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            val cleanFolderTarget = subtitle.substringAfter("•").trim().ifBlank { subtitle.trim() }
            val cleanExamTitle = title.removeSuffix(" Tests").removeSuffix(" Direct Tests").trim()
            if (cleanFolderTarget.isNotBlank() && !cleanFolderTarget.startsWith("Only paid", ignoreCase = true)) {
                FolderStructureSyncService.refreshFolderTestsFromServer(
                    db = db,
                    fullPath = cleanFolderTarget,
                    examName = cleanExamTitle,
                    subExamName = cleanExamTitle,
                    onComplete = {
                        isRefreshing = false
                    }
                )
            }
            if (repository != null) {
                repository.forceSyncAllDataFromServer {
                    isRefreshing = false
                }
            } else {
                isRefreshing = false
            }
        }
    }

    val filteredTests = remember(tests, selectedFilter, paidOnlyMode) {
        if (paidOnlyMode) {
            tests.filter { !it.isFreeDemoTest && it.hasAnyLockPrice }
        } else {
            when (selectedFilter) {
                "Free" -> tests.filter { it.isFreeDemoTest }
                "Paid" -> tests.filter { !it.isFreeDemoTest && it.hasAnyLockPrice }
                else -> tests
            }
        }
    }

    // Lazy Pagination: Load first 25 tests initially, and load the next batch of 25 when the student scrolls near the bottom
    val pageSize = 25
    var visibleTestCount by remember(title, subtitle, selectedFilter, paidOnlyMode) {
        mutableIntStateOf(pageSize)
    }
    val paginatedTests = remember(filteredTests, visibleTestCount) {
        if (filteredTests.size <= visibleTestCount) filteredTests else filteredTests.take(visibleTestCount)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val shouldLoadNextPage by remember(filteredTests.size, visibleTestCount) {
        derivedStateOf {
            if (visibleTestCount >= filteredTests.size) {
                false
            } else {
                val layoutInfo = listState.layoutInfo
                val totalItems = layoutInfo.totalItemsCount
                val lastVisibleIdx = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                totalItems > 0 && lastVisibleIdx >= (totalItems - 4).coerceAtLeast(0)
            }
        }
    }
    LaunchedEffect(shouldLoadNextPage, filteredTests.size) {
        if (shouldLoadNextPage && visibleTestCount < filteredTests.size) {
            visibleTestCount = (visibleTestCount + pageSize).coerceAtMost(filteredTests.size)
        }
    }

    val lockedTestsForStudent = remember(tests, subtitle, unlockedFolderIds, purchasedTestIds, isAllUnlocked, revokedTestIds, revokedFolderIds, accessExpiryTimestamps, latestUserDocSnapshot) {
        tests.filter { t ->
            t.hasAnyLockPrice && !isTestEntitledForUser(
                test = t,
                activeFolderFullPath = subtitle,
                unlockedFolderIds = unlockedFolderIds,
                purchasedTestIds = purchasedTestIds,
                isAllUnlocked = isAllUnlocked,
                revokedTestIds = revokedTestIds,
                revokedFolderIds = revokedFolderIds,
                accessExpiryTimestamps = accessExpiryTimestamps,
                userDoc = latestUserDocSnapshot
            )
        }
    }

    val freeDemoCount = remember(tests) {
        tests.count { it.isFreeDemoTest }
    }

    if (paidTestToUnlock != null) {
        val test = paidTestToUnlock!!
        val context = androidx.compose.ui.platform.LocalContext.current
        val effectivePriceInr = test.effectivePrice
        val effectiveDiamondPrice = test.effectiveDiamondPrice
        val allBatchTestIds = remember(test, tests) {
            (test.bundleTestIds + tests.filter { !it.isFreeDemoTest }.flatMap { listOf(it.id) + it.alternateIds } + test.alternateIds + listOf(test.id))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }
        val batchFolderId = remember(test) {
            test.bundleFolderId.ifBlank { test.folderId }
        }
        val batchFolderPath = remember(test, subtitle) {
            test.bundleFolderPath.ifBlank { test.folderPath }.ifBlank { subtitle }
        }
        val isBatchUnlock = test.isBatchBundle || lockedTestsForStudent.size > 1 || allBatchTestIds.size > 1
        val dialogTitle = if (isBatchUnlock) {
            val cleanFolderLabel = test.folderName.takeIf { it.isNotBlank() && !it.equals("Pass", ignoreCase = true) }
                ?: title.removeSuffix(" Tests").removeSuffix(" Direct Tests").trim()
            "$cleanFolderLabel Full Batch (${lockedTestsForStudent.size.coerceAtLeast(1)} Paid Tests)"
        } else {
            test.title
        }
        val dialogSubtitle = if (isBatchUnlock) {
            "One-time payment unlocks ALL ${lockedTestsForStudent.size.coerceAtLeast(1)} locked tests in this batch together!"
        } else if (test.seriesName.isNotBlank()) {
            "Series: ${test.seriesName}"
        } else {
            "Full-length mock test with real exam timer & detailed solutions"
        }

        DualUnlockItemDialog(
            itemTitle = dialogTitle,
            itemSubtitle = dialogSubtitle,
            testId = test.id,
            bundleTestIds = allBatchTestIds,
            bundleFolderId = batchFolderId,
            bundleFolderPath = batchFolderPath,
            isFolder = isBatchUnlock,
            priceInr = effectivePriceInr,
            diamondPrice = effectiveDiamondPrice,
            studentDiamonds = studentDiamonds,
            paymentConfig = paymentConfig,
            paymentMode = test.resolvedPaymentMode,
            allowCash = test.isCashAllowed,
            allowDiamonds = test.isDiamondsAllowed,
            isExpired = (listOf(test.id) + test.alternateIds).any { isItemExpired(it, accessExpiryTimestamps, latestUserDocSnapshot) },
            onDismiss = { paidTestToUnlock = null },
            onUnlockWithDiamonds = { expMillis, diamondCost ->
                val unlocked = repository?.unlockTestWithDiamonds(
                    testId = test.id,
                    diamondPrice = diamondCost,
                    bundleTestIds = allBatchTestIds,
                    bundleFolderId = batchFolderId,
                    bundleFolderPath = batchFolderPath,
                    expiryMillis = expMillis
                ) ?: false
                if (unlocked) {
                    paidTestToUnlock = null
                    android.widget.Toast.makeText(
                        context,
                        if (isBatchUnlock) "Full Batch unlocked! All tests are ready." else "${test.title} unlocked!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onOpenDiamondStore = {
                showDiamondStoreSheet = true
            },
            onPlayBillingSuccess = { expMillis, pricePaid ->
                repository?.unlockTestPurchase(
                    testId = test.id,
                    price = pricePaid,
                    bundleTestIds = allBatchTestIds,
                    bundleFolderId = batchFolderId,
                    bundleFolderPath = batchFolderPath,
                    expiryMillis = expMillis
                )
                paidTestToUnlock = null
                android.widget.Toast.makeText(
                    context,
                    if (isBatchUnlock) "Payment successful! Full Batch unlocked." else "Payment successful! ${test.title} unlocked.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    if (showDiamondStoreSheet) {
        val context = androidx.compose.ui.platform.LocalContext.current
        BuyDiamondsStoreDialog(
            studentDiamonds = studentDiamonds,
            paymentConfig = paymentConfig,
            onDismiss = { showDiamondStoreSheet = false },
            onPackagePurchased = { pack ->
                repository?.creditPurchasedDiamonds(pack.diamonds, pack.id, pack.priceInr)
                showDiamondStoreSheet = false
                android.widget.Toast.makeText(
                    context,
                    "Payment successful! +${pack.diamonds} Diamonds added.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { triggerManualRefresh() },
        modifier = Modifier.fillMaxSize()
    ) {
        if (tests.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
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

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF1F5F9),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                modifier = Modifier.clickable(enabled = !isRefreshing) { triggerManualRefresh() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh Tests",
                                        tint = AceGreenDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isRefreshing) "Refreshing..." else "Refresh Folder",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AceGreenDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val pausedVersion = repository?.testEngine?.pausedStateVersion?.collectAsState()?.value ?: 0
            val completedTestsCount = remember(tests, savedAttempts) {
                tests.count { test ->
                    savedAttempts.any { att ->
                        att.testId.isNotBlank() && att.totalQuestions > 0 &&
                            (att.testId == test.id || att.testId in test.alternateIds)
                    }
                }
            }
            val totalDemoTestsCount = remember(tests) { tests.count { it.isFreeDemoTest } }
            val folderCleanPath = subtitle.substringAfter("•").trim().ifBlank { subtitle }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "tests_hero_card_${title}_$subtitle") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FolderExplorerHeaderCard(
                            title = title,
                            subtitle = folderCleanPath,
                            iconType = resolveFolderIconType("book", title),
                            depthLabel = if (paidOnlyMode) "PAID SERIES" else "TEST FOLDER",
                            accentColor = if (paidOnlyMode) Color(0xFFB45309) else AceGreenDark,
                            testCount = tests.size,
                            demoCount = totalDemoTestsCount,
                            completedCount = completedTestsCount
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${filteredTests.size} ${if (filteredTests.size == 1) "Test" else "Tests"} Shown",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AceTextDark
                                )
                            }

                            // Filter Pill Row (All / Free / Paid) - hidden when strictly in Paid Courses only mode
                            if (!paidOnlyMode && tests.any { it.hasAnyLockPrice }) {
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

                        // Prominent 1-Click Full Batch Unlock Banner when locked batch tests exist
                        if (lockedTestsForStudent.isNotEmpty()) {
                            val firstLocked = lockedTestsForStudent.first()
                            val batchPriceInr = lockedTestsForStudent.maxOfOrNull { it.effectivePrice } ?: firstLocked.effectivePrice
                            val batchDiamondCost = lockedTestsForStudent.maxOfOrNull { it.effectiveDiamondPrice } ?: firstLocked.effectiveDiamondPrice
                            val priceSummary = formatDualPriceText(
                                priceInr = batchPriceInr,
                                diamondPrice = batchDiamondCost,
                                separator = " • ",
                                paymentMode = firstLocked.resolvedPaymentMode
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFFFFBEB),
                                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFF59E0B)),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { paidTestToUnlock = firstLocked }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    ) {
                                        Text(
                                            text = "Unlock Full Batch (${lockedTestsForStudent.size} Tests) • $priceSummary",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF92400E)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = if (freeDemoCount > 0) {
                                                "$freeDemoCount Free Demo ${if (freeDemoCount == 1) "Test" else "Tests"} ready • Unlock all ${lockedTestsForStudent.size} tests"
                                            } else {
                                                "Unlock all ${lockedTestsForStudent.size} batch tests together"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFFB45309)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFD97706)
                                    ) {
                                        Text(
                                            text = "Unlock Batch",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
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
                    items = paginatedTests,
                    key = { _, test -> test.id },
                    contentType = { _, _ -> "test_card" }
                ) { idx, test ->
                    val attempt = remember(test.id, test.alternateIds, attemptsByTestId) {
                        attemptsByTestId[test.id]
                            ?: test.alternateIds.firstNotNullOfOrNull { alt -> attemptsByTestId[alt] }
                    }

                    val isStudentEntitled = remember(
                        test.id,
                        subtitle,
                        unlockedFolderIds,
                        purchasedTestIds,
                        isAllUnlocked,
                        revokedTestIds,
                        revokedFolderIds,
                        accessExpiryTimestamps,
                        latestUserDocSnapshot
                    ) {
                        isTestEntitledForUser(
                            test = test,
                            activeFolderFullPath = subtitle,
                            unlockedFolderIds = unlockedFolderIds,
                            purchasedTestIds = purchasedTestIds,
                            isAllUnlocked = isAllUnlocked,
                            revokedTestIds = revokedTestIds,
                            revokedFolderIds = revokedFolderIds,
                            accessExpiryTimestamps = accessExpiryTimestamps,
                            userDoc = latestUserDocSnapshot
                        )
                    }

                    // Effective Lock Formula for a Test:
                    // Any test where isDemo == true OR isFreeDemo == true OR isLocked == false is a Free Demo test and ALWAYS unlocked!
                    val isTestLockedForUser = !test.isFreeDemoTest && test.hasAnyLockPrice && !isStudentEntitled
                    val isTestUnlockedByStudent = !test.isFreeDemoTest && test.hasAnyLockPrice && isStudentEntitled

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

                    val isTestExpired = remember(test.id, test.alternateIds, isTestLockedForUser, accessExpiryTimestamps, latestUserDocSnapshot) {
                        isTestLockedForUser && (listOf(test.id) + test.alternateIds).any { tid ->
                            isItemExpired(tid, accessExpiryTimestamps, latestUserDocSnapshot)
                        }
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

                    StaggeredEntrance(
                        index = idx,
                        style = EntranceStyle.SLIDE_END,
                        triggerKey = test.id
                    ) {
                        TestCard(
                            test = item,
                            onClick = {
                                if (isTestLockedForUser) {
                                    paidTestToUnlock = test
                                } else if (isTestPaused) {
                                    onAttemptTest(test.id)
                                } else if (item.isAttempted) {
                                    onAttemptTest("${test.id}#view_result")
                                } else {
                                    onAttemptTest(test.id)
                                }
                            },
                            onViewResult = {
                                if (isTestLockedForUser) {
                                    paidTestToUnlock = test
                                } else {
                                    onAttemptTest("${test.id}#view_result")
                                }
                            },
                            onReattempt = {
                                if (isTestLockedForUser) {
                                    paidTestToUnlock = test
                                } else {
                                    onAttemptTest("${test.id}#reattempt")
                                }
                            },
                            onResumeTest = {
                                if (isTestLockedForUser) {
                                    paidTestToUnlock = test
                                } else {
                                    onAttemptTest(test.id)
                                }
                            },
                            onLanguageChanged = { lang -> repository?.setSelectedLanguage(lang) },
                            isPurchased = isTestUnlockedByStudent,
                            isLocked = isTestLockedForUser,
                            isPaused = isTestPaused,
                            isExpired = isTestExpired,
                            onLockedClick = { paidTestToUnlock = test },
                            onUnlockPaidTest = { paidTestToUnlock = test },
                            onOpenPdf = { activePdfViewerTest = it }
                        )
                    }
                }
            }
        }
    }

    if (activePdfViewerTest != null) {
        val activeNoteTest = activePdfViewerTest!!
        if (com.example.ui.screens.notes.LocalVaultNoteLoader.isJsonNoteItem(
                id = activeNoteTest.id,
                type = activeNoteTest.type,
                pdfUrl = activeNoteTest.pdfUrl
            )
        ) {
            com.example.ui.screens.notes.JsonNotesReaderDialog(
                noteId = activeNoteTest.id,
                noteTitle = activeNoteTest.title,
                pdfUrl = activeNoteTest.pdfUrl,
                onDismiss = { activePdfViewerTest = null }
            )
        } else {
            com.example.ui.screens.pdf.PdfViewerDialog(
                pdfUrl = activeNoteTest.pdfUrl,
                title = activeNoteTest.title,
                isDownloadable = activeNoteTest.isDownloadable,
                onDismiss = { activePdfViewerTest = null }
            )
        }
    }
}

/**
 * Standard TestCard with Subject/Topic Badges, Time, Questions, Marks, and Start / Resume / Result / Re-attempt buttons
 */
@Composable
fun TestCard(
    test: TestItem,
    onClick: () -> Unit,
    onViewResult: (() -> Unit)? = null,
    onReattempt: (() -> Unit)? = null,
    onResumeTest: (() -> Unit)? = null,
    onLanguageChanged: ((String) -> Unit)? = null,
    isPurchased: Boolean = true,
    isLocked: Boolean = false,
    isPaused: Boolean = false,
    isExpired: Boolean = false,
    onLockedClick: (() -> Unit)? = null,
    onUnlockPaidTest: (() -> Unit)? = null,
    onOpenPdf: ((TestItem) -> Unit)? = null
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

    val isFreeDemoTest = test.isFreeDemoTest

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isLocked) {
                    onUnlockPaidTest?.invoke() ?: onLockedClick?.invoke() ?: onClick()
                } else if ((test.isPdf || test.pdfUrl.isNotBlank()) && test.pdfUrl.isNotBlank()) {
                    if (onOpenPdf != null) {
                        onOpenPdf(test)
                    } else {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(test.pdfUrl)).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            onClick()
                        }
                    }
                } else if (isPaused) {
                    onResumeTest?.invoke() ?: onClick()
                } else {
                    onClick()
                }
            },
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 2.dp,
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            if (isLocked) Color(0xFFFDE68A) else if (isPaused) Color(0xFFF59E0B) else Color(0xFFC8DCD3)
        )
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
                val showStatusRow = isLocked || (isPurchased && test.hasAnyLockPrice) || (isPaused && !isLocked)
                if (showStatusRow) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        if (isLocked) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFFFBEB),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B))
                            ) {
                                Text(
                                    text = test.dualLockBadgeText,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        } else if (isPurchased && test.hasAnyLockPrice) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDCFCE7),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC))
                            ) {
                                Text(
                                    text = "Unlocked",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (isPaused && !isLocked) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B))
                            ) {
                                Text(
                                    text = "PAUSED",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (test.isAttempted && !test.scoreBadge.isNullOrBlank() && test.scoreBadge != "APPROVED") {
                    Spacer(modifier = Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AceCardBg
                    ) {
                        val badgeTextStr = test.scoreBadge.orEmpty()
                        val scoreBadgeLabel = if (badgeTextStr.contains("Score", ignoreCase = true)) badgeTextStr.removePrefix("✓ ").trim() else "Score: $badgeTextStr"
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

                val isPdfItem = test.isPdf || test.pdfUrl.isNotBlank()
                if (isPdfItem) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEE2E2)
                        ) {
                            Text(
                                text = "PDF Document",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB91C1C),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Study Material • Tap to Open",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF64748B)
                        )
                    }
                } else {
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
            }

            // RIGHT COLUMN: Action Buttons
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isLocked) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .clickable {
                                onUnlockPaidTest?.invoke() ?: onLockedClick?.invoke() ?: onClick()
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
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = test.dualLockBadgeText,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.5.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                } else if (isPaused) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .clickable {
                                onResumeTest?.invoke() ?: onClick()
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
                                        text = "Resume",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                    if (test.isAttempted) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF1F5F9),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .width(112.dp)
                                .height(30.dp)
                                .clickable { onViewResult?.invoke() ?: onClick() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = AceTextDark, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Result", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = AceTextDark, maxLines = 1)
                            }
                        }
                    }
                } else if (test.isAttempted) {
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
                } else if (test.isPdf || test.pdfUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 3.dp)
                            .clickable {
                                if (test.pdfUrl.isNotBlank()) {
                                    if (onOpenPdf != null) {
                                        onOpenPdf(test)
                                    } else {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(test.pdfUrl)).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            onClick()
                                        }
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
                                .background(Color(0xFF991B1B))
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFDC2626)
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
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Open PDF",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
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
                                onClick()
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

private val CLEAN_SLUG_NON_ALNUM = Regex("[^a-z0-9_]")
private val CLEAN_SLUG_MULTI_UNDER = Regex("_+")

private fun cleanSlug(raw: String): String {
    return raw.trim().lowercase(Locale.ROOT).replace(CLEAN_SLUG_NON_ALNUM, "_").replace(CLEAN_SLUG_MULTI_UNDER, "_").trim('_')
}

/**
 * Dual Unlock Dialog for both Locked Mock Tests and Locked Folders:
 * - Option A: Unlock Now with 💎 <diamondPrice> Diamonds (for students using cosmetic/reward diamonds)
 * - Option B: Buy Now • Pay ₹<price> in Rupees via Google Play In-App Billing (100% Play Store Compliant)
 */
@Composable
fun DualUnlockItemDialog(
    itemTitle: String,
    itemSubtitle: String,
    testId: String = "",
    bundleTestIds: List<String> = emptyList(),
    bundleFolderId: String = "",
    bundleFolderPath: String = "",
    isFolder: Boolean,
    priceInr: Int,
    diamondPrice: Int,
    studentDiamonds: Int,
    paymentConfig: PaymentConfig,
    paymentMode: String = "",
    allowCash: Boolean = true,
    allowDiamonds: Boolean = true,
    isExpired: Boolean = false,
    onDismiss: () -> Unit,
    onUnlockWithDiamonds: (expiryMillis: Long, diamondCost: Int) -> Unit = { _, _ -> },
    onOpenDiamondStore: () -> Unit,
    onPlayBillingSuccess: (expiryMillis: Long, pricePaid: Int) -> Unit = { _, _ -> },
    onUpiPaymentSuccess: ((expiryMillis: Long, pricePaid: Int) -> Unit)? = null,
    onBrowseFreeDemos: (() -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val handleBillingSuccess: (Long, Int) -> Unit = { exp, paid ->
        onPlayBillingSuccess(exp, paid)
        onUpiPaymentSuccess?.invoke(exp, paid)
    }
    val resolvedMode = resolvePaymentMode(
        rawPaymentMode = paymentMode,
        allowCash = allowCash,
        allowDiamonds = allowDiamonds,
        priceInr = priceInr,
        diamondPrice = diamondPrice
    )
    val showCashOption = resolvedMode != "DIAMOND_ONLY" && (priceInr > 0 || resolvedMode == "CASH_ONLY" || resolvedMode == "BOTH")
    val showDiamondOption = resolvedMode != "CASH_ONLY" && (diamondPrice > 0 || resolvedMode == "DIAMOND_ONLY" || resolvedMode == "BOTH")

    val baseRupees = if (!showCashOption) {
        0
    } else if (priceInr > 0) {
        priceInr
    } else {
        paymentConfig.baseRupees
    }
    val baseDiamonds = if (!showDiamondOption) {
        0
    } else if (diamondPrice > 0) {
        diamondPrice
    } else if (priceInr > 0 && paymentConfig.baseRupees > 0 && paymentConfig.baseDiamonds > 0) {
        ((priceInr.toDouble() / paymentConfig.baseRupees.toDouble()) * paymentConfig.baseDiamonds.toDouble())
            .toInt()
            .coerceAtLeast(1)
    } else {
        paymentConfig.baseDiamonds
    }

    val isBatchSeries = isFolder || bundleTestIds.isNotEmpty() || bundleFolderId.isNotBlank()
    var selectedPlan by remember { mutableStateOf(ValidityPlan.TWELVE_MONTHS) }

    val planRupees = if (!showCashOption) 0 else selectedPlan.calculatePrice(baseRupees)
    val planDiamonds = if (!showDiamondOption) 0 else selectedPlan.calculateDiamondPrice(baseDiamonds)
    val planExpiryMillis = selectedPlan.calculateExpiryMillis()

    val hasEnoughDiamonds = studentDiamonds >= planDiamonds
    val diamondsShortfall = (planDiamonds - studentDiamonds).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.WorkspacePremium,
                contentDescription = null,
                tint = if (isExpired) Color(0xFFDC2626) else Color(0xFFD97706),
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = if (isExpired) "Renew Expired Access" else if (isFolder || isBatchSeries) "Unlock Full Test Series" else "Unlock Mock Test",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = AceTextDark
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isExpired) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF2F2),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5))
                    ) {
                        Text(
                            text = "Your previous validity plan expired. Choose a plan to renew.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFDC2626),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Text(
                    text = itemTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AceTextDark
                )
                if (itemSubtitle.isNotBlank()) {
                    Text(
                        text = itemSubtitle,
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569)
                    )
                }

                // Validity Plan Selection Row
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Validity Plan:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val plans = listOf(
                            ValidityPlan.ONE_MONTH,
                            ValidityPlan.THREE_MONTHS,
                            ValidityPlan.SIX_MONTHS,
                            ValidityPlan.TWELVE_MONTHS,
                            ValidityPlan.LIFETIME
                        )
                        plans.forEach { plan ->
                            val isSelected = selectedPlan == plan
                            val chipLabel = when (plan) {
                                ValidityPlan.ONE_MONTH -> "1M"
                                ValidityPlan.THREE_MONTHS -> "3M"
                                ValidityPlan.SIX_MONTHS -> "6M"
                                ValidityPlan.TWELVE_MONTHS -> "1 Yr"
                                ValidityPlan.LIFETIME -> "Life"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) AceGreenDark else Color(0xFFF1F5F9),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) AceGreenDark else Color(0xFFCBD5E1)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedPlan = plan }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = chipLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color.White else Color(0xFF334155),
                                        maxLines = 1
                                    )
                                    val chipPrice = if (showCashOption) "₹${plan.calculatePrice(baseRupees)}" else "${plan.calculateDiamondPrice(baseDiamonds)} D"
                                    Text(
                                        text = chipPrice,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color(0xFFD1FAE5) else Color(0xFF64748B),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Price Summary Card reflecting selected validity plan
                val summaryPriceLabel = when {
                    showCashOption && showDiamondOption -> "₹$planRupees • $planDiamonds D (${selectedPlan.label})"
                    showCashOption -> "₹$planRupees (${selectedPlan.label})"
                    showDiamondOption -> "$planDiamonds Diamonds (${selectedPlan.label})"
                    else -> "₹$planRupees (${selectedPlan.label})"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBEB),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Price",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                text = if (isBatchSeries) "${selectedPlan.label} • Full Series" else selectedPlan.label,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFB45309)
                            )
                        }
                        Text(
                            text = summaryPriceLabel,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = Color(0xFFB45309)
                        )
                    }
                }

                // Student's Diamond Wallet Balance Card
                if (showDiamondOption) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasEnoughDiamonds) Color(0xFFECFDF5) else Color(0xFFEFF6FF),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (hasEnoughDiamonds) Color(0xFFA7F3D0) else Color(0xFFBFDBFE)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Diamond Balance",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasEnoughDiamonds) Color(0xFF065F46) else Color(0xFF1E40AF)
                                )
                                Text(
                                    text = "$studentDiamonds Diamonds",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasEnoughDiamonds) Color(0xFF047857) else Color(0xFF1D4ED8)
                                )
                            }
                            if (!hasEnoughDiamonds) {
                                Text(
                                    text = "Need $diamondsShortfall more Diamonds. Tap below to add.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showCashOption && showDiamondOption) {
                    Button(
                        onClick = {
                            val act = context as? Activity
                            if (act != null) {
                                PlayBillingManager.launchSeriesPurchase(
                                    activity = act,
                                    plan = selectedPlan,
                                    testId = testId,
                                    priceInr = planRupees,
                                    bundleTestIds = bundleTestIds,
                                    bundleFolderId = bundleFolderId,
                                    bundleFolderPath = bundleFolderPath
                                ) { success, msg ->
                                    if (success) {
                                        handleBillingSuccess(planExpiryMillis, planRupees)
                                    } else {
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Pay ₹$planRupees (${selectedPlan.label})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            if (hasEnoughDiamonds) {
                                onUnlockWithDiamonds(planExpiryMillis, planDiamonds)
                            } else {
                                onOpenDiamondStore()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Unlock with $planDiamonds Diamonds",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (showCashOption) {
                    Button(
                        onClick = {
                            val act = context as? Activity
                            if (act != null) {
                                PlayBillingManager.launchSeriesPurchase(
                                    activity = act,
                                    plan = selectedPlan,
                                    testId = testId,
                                    priceInr = planRupees,
                                    bundleTestIds = bundleTestIds,
                                    bundleFolderId = bundleFolderId,
                                    bundleFolderPath = bundleFolderPath
                                ) { success, msg ->
                                    if (success) {
                                        handleBillingSuccess(planExpiryMillis, planRupees)
                                    } else {
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Pay ₹$planRupees (${selectedPlan.label})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (showDiamondOption) {
                    Button(
                        onClick = {
                            if (hasEnoughDiamonds) {
                                onUnlockWithDiamonds(planExpiryMillis, planDiamonds)
                            } else {
                                onOpenDiamondStore()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Unlock with $planDiamonds Diamonds (${selectedPlan.label})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isFolder && onBrowseFreeDemos != null) {
                    OutlinedButton(
                        onClick = onBrowseFreeDemos,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AceGreenDark.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Try Free Demo Tests",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = AceGreenDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFF64748B))
            }
        }
    )
}

@Composable
fun BuyDiamondsStoreDialog(
    studentDiamonds: Int,
    paymentConfig: PaymentConfig,
    onDismiss: () -> Unit,
    onPackagePurchased: (DiamondPackage) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val packages = remember(paymentConfig.diamondPackages) {
        paymentConfig.diamondPackages.ifEmpty { PaymentConfig.defaultDiamondPackages() }
    }
    var selectedPackId by remember(packages) {
        mutableStateOf(packages.getOrNull(1)?.id ?: packages.first().id)
    }
    val selectedPack = packages.firstOrNull { it.id == selectedPackId } ?: packages.first()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                com.example.ui.components.CyanDiamondIcon(modifier = Modifier.size(24.dp))
                Column {
                    Text(
                        text = "Buy Diamonds",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = AceTextDark
                    )
                    Text(
                        text = "Balance: $studentDiamonds Diamonds",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2563EB)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = "Choose a pack:",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )

                packages.forEach { pack ->
                    val isSelected = pack.id == selectedPack.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) Color(0xFF2563EB) else Color(0xFFCBD5E1)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPackId = pack.id }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = pack.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF64748B)
                                )
                                Text(
                                    text = "${pack.diamonds} Diamonds",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AceTextDark
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFF2563EB) else AceGreenDark
                            ) {
                                Text(
                                    text = "₹${pack.priceInr}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val act = context as? Activity
                    if (act != null) {
                        PlayBillingManager.launchDiamondPurchase(act, selectedPack) { success, msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                            if (success) {
                                onPackagePurchased(selectedPack)
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AceGreenDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Buy Now • Pay ₹${selectedPack.priceInr} (Google Play)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
            }
        }
    )
}


