package com.example.data

import android.util.Log
import com.example.ui.screens.TestCategoryType
import com.example.ui.screens.TestItem
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

/**
 * Utility service for normalizing folder paths and querying approved tests
 * strictly for a specific folder from Firestore's `tests` collection.
 */
object FolderStructureSyncService {
    private const val TAG = "FolderSyncService"

    fun normalizeFullPath(rawPath: String?): String {
        if (rawPath.isNullOrBlank()) return ""
        return rawPath
            .replace("\\", "/")
            .replace(">", "/")
            .replace("→", "/")
            .split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" / ")
    }

    fun normalizeFirestorePath(rawPath: String?): String {
        if (rawPath.isNullOrBlank()) return ""
        return rawPath
            .trim()
            .replace("\\", "/")
            .split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("/")
    }

    /**
     * Checks whether a segment is a top-level section container rather than an actual exam or subject.
     */
    fun isSectionContainerSegment(segment: String?): Boolean {
        if (segment.isNullOrBlank()) return true
        val slug = segment.trim().lowercase(Locale.ROOT)
            .replace("&", "and")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return slug in setOf(
            "competitive",
            "competitive_exams",
            "government_competitive",
            "government_and_competitive",
            "government_and_competitive_exams",
            "government_exams",
            "govt_exams",
            "gov_exams",
            "subject_wise",
            "subject_study",
            "subject_wise_study",
            "subject_wise_study_matrix",
            "subject_wise_matrix",
            "subjects",
            "all_subjects",
            "all_exams",
            "root",
            "categories"
        )
    }

    private val DELETED_FOLDER_STATUSES = setOf(
        "DELETED", "INACTIVE", "ARCHIVED", "DRAFT", "TRASH", "REMOVED", "REJECTED", "DISABLED"
    )

    /**
     * Strictly checks if a Firestore folder document is deleted or inactive:
     * returns true if `!doc.exists()`, `isDeleted == true`, `isActive == false`, or `status == "DELETED"`.
     */
    fun isFolderDocDeleted(doc: DocumentSnapshot): Boolean {
        if (!doc.exists()) return true
        if (doc.getSafeBoolean("isDeleted", "deleted", "isRemoved", "removed") == true) return true
        if (doc.getSafeBoolean("isActive", "active", "isEnabled", "enabled") == false) return true
        val status = (doc.getString("status") ?: doc.getString("folderStatus") ?: doc.getString("state") ?: "ACTIVE")
            .trim()
            .uppercase(Locale.ROOT)
        return status in DELETED_FOLDER_STATUSES
    }

    /**
     * Checks if a raw Map node inside `master_tree` or JSON is marked deleted/inactive.
     */
    fun isFolderMapDeleted(map: Map<*, *>): Boolean {
        val isDeletedRaw = map["isDeleted"] ?: map["deleted"]
        if (isDeletedRaw == true || isDeletedRaw?.toString()?.trim()?.equals("true", ignoreCase = true) == true) {
            return true
        }
        val isActiveRaw = map["isActive"] ?: map["active"]
        if (isActiveRaw == false || isActiveRaw?.toString()?.trim()?.equals("false", ignoreCase = true) == true) {
            return true
        }
        val status = (map["status"] ?: map["folderStatus"] ?: "ACTIVE").toString().trim().uppercase(Locale.ROOT)
        return status in DELETED_FOLDER_STATUSES
    }

    private fun cleanSlug(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().lowercase(Locale.ROOT)
            .replace("&", "and")
            .replace(Regex("[^a-z0-9]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
    }

    private val FORMAT_SLUGS = setOf("mock_tests", "pyq", "practice_tests", "study_notes")

    fun normalizeLeafFolderSlug(slug: String): String {
        val clean = cleanSlug(slug)
        return when (clean) {
            "mock_test", "mock_tests", "mocks", "full_mock", "full_mock_test", "full_mock_tests",
            "mock", "test_series", "full_test", "full_tests", "live_mock", "live_test" -> "mock_tests"

            "pyq", "pyqs", "previous_year", "previous_year_paper", "previous_year_papers",
            "previous_year_question", "previous_year_questions", "previous_years",
            "old_paper", "old_papers", "solved_paper", "solved_papers", "pyq_set", "pyq_sets" -> "pyq"

            "short_practice_set", "short_practice_sets", "short_practice",
            "practice_test", "practice_tests", "practice_set", "practice_sets", "practice",
            "short_test", "short_tests", "mini_mock", "mini_mocks",
            "sectional_test", "sectional_tests", "topic_test", "topic_tests",
            "chapter_test", "chapter_tests", "daily_practice", "quick_practice" -> "practice_tests"

            "study_notes", "study_note", "notes", "note", "pdf_notes",
            "revision_notes", "handwritten_notes", "study_material", "study_materials",
            "short_notes", "class_notes" -> "study_notes"

            else -> clean
        }
    }

    fun isFormatBoxSlug(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return normalizeLeafFolderSlug(raw) in FORMAT_SLUGS
    }

    /**
     * Infers one of the 4 canonical format slugs ("mock_tests", "pyq", "practice_tests", "study_notes")
     * from any free-text field or path segment if it matches a format keyword.
     */
    private fun extractFormatSlugFromText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val slug = normalizeLeafFolderSlug(raw)
        if (slug in FORMAT_SLUGS) return slug

        // Also check individual slash-separated segments if raw is a path
        if (raw.contains("/") || raw.contains("\\") || raw.contains(">") || raw.contains("→")) {
            val segs = extractMeaningfulSegments(raw)
            for (seg in segs.asReversed()) {
                val segNorm = normalizeLeafFolderSlug(seg)
                if (segNorm in FORMAT_SLUGS) return segNorm
            }
        }

        val lower = raw.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("pyq") || lower.contains("previous year") || lower.contains("old paper") || lower.contains("solved paper") -> "pyq"
            lower.contains("short practice") || lower.contains("practice set") || lower.contains("practice test") || lower.contains("mini mock") || lower.contains("short test") -> "practice_tests"
            lower.contains("study note") || lower.contains("pdf note") || lower.contains("revision note") || lower == "notes" -> "study_notes"
            lower.contains("mock test") || lower.contains("full mock") || lower.contains("test series") -> "mock_tests"
            else -> null
        }
    }

    /**
     * Strips leading section/container segments (`Competitive`, `Government & Competitive Exams`,
     * `Subject Wise Study Matrix`, `Subject Wise`, etc.) and returns the clean list of meaningful folder segments.
     */
    fun extractMeaningfulSegments(rawPath: String?): List<String> {
        if (rawPath.isNullOrBlank()) return emptyList()
        val rawSegments = rawPath
            .replace("\\", "/")
            .replace(">", "/")
            .replace("→", "/")
            .split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        // Filter out any container segments at the beginning (even if multiple, e.g. "Competitive / Government & Competitive Exams / SSC")
        val stripped = rawSegments.dropWhile { isSectionContainerSegment(it) }
        return if (stripped.isNotEmpty()) stripped else rawSegments
    }

    /**
     * Canonicalizes a folder path so that:
     * "Competitive / Government & Competitive Exams / SSC / Short Practice Set"
     * and "Competitive / SSC / Short Practice Set"
     * and "SSC / Short Practice Set"
     * produce the exact same canonical key, while preserving every meaningful folder depth level.
     */
    fun canonicalizeFolderPath(rawPath: String?): String {
        val meaningful = extractMeaningfulSegments(rawPath)
        if (meaningful.isEmpty()) return ""
        return meaningful.mapIndexed { idx, seg ->
            val s = cleanSlug(seg)
            if (idx == meaningful.lastIndex && meaningful.size >= 2) {
                normalizeLeafFolderSlug(s)
            } else {
                s
            }
        }.filter { it.isNotEmpty() }.joinToString("/")
    }

    /**
     * Strict folder path match: returns true ONLY if both paths refer to the exact same folder
     * at the exact same depth (never matches parent or child folders).
     */
    fun pathsMatch(pathA: String?, pathB: String?): Boolean {
        if (pathA.isNullOrBlank() || pathB.isNullOrBlank()) return false
        val segsA = extractMeaningfulSegments(pathA).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        val segsB = extractMeaningfulSegments(pathB).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        if (segsA.isEmpty() || segsB.isEmpty() || segsA.size != segsB.size) return false

        for (i in segsA.indices) {
            val a = if (i == segsA.lastIndex) normalizeLeafFolderSlug(segsA[i]) else segsA[i]
            val b = if (i == segsB.lastIndex) normalizeLeafFolderSlug(segsB[i]) else segsB[i]
            if (a != b) return false
        }
        return true
    }

    /**
     * Builds all candidate `folderFirestorePath` values for a given folder (including `subfolders` up to 5 levels,
     * `categories/govt_exams/exams/...` and `categories/subject_study/exams/...`) so that tests saved with
     * `folderFirestorePath` match accurately.
     */
    fun buildCandidateFirestorePaths(
        fullPath: String?,
        sectionType: String = "",
        explicitFirestorePath: String = ""
    ): List<String> {
        val candidates = LinkedHashSet<String>()
        val normExplicit = normalizeFirestorePath(explicitFirestorePath)
        if (normExplicit.isNotBlank()) {
            candidates.add(normExplicit)
            candidates.add(normExplicit.lowercase(Locale.ROOT))
        }

        val segments = extractMeaningfulSegments(fullPath)
        val slugs = segments.map { cleanSlug(it) }.filter { it.isNotEmpty() }
        if (slugs.isEmpty()) return candidates.toList()

        val isSubjectWise = sectionType.contains("SUBJECT", ignoreCase = true) ||
            (fullPath?.contains("Subject", ignoreCase = true) == true)

        val leafVariants = if (slugs.size >= 2) {
            val rawLeaf = slugs.last()
            val normLeaf = normalizeLeafFolderSlug(rawLeaf)
            val formatAliases = when (normLeaf) {
                "mock_tests" -> listOf("mock_tests", "mock_test", "mocks", "full_mock_test")
                "pyq" -> listOf("pyq", "pyqs", "previous_year_questions", "previous_year_papers")
                "practice_tests" -> listOf("short_practice_set", "short_practice_sets", "practice_tests", "practice_test", "practice_set", "practice_sets", "short_tests", "short_test")
                "study_notes" -> listOf("study_notes", "study_note", "notes", "study_material")
                else -> listOf(rawLeaf, normLeaf, normLeaf.removeSuffix("s"))
            }
            (listOf(rawLeaf, normLeaf) + formatAliases).distinct().filter { it.isNotBlank() }
        } else {
            listOf(slugs.last())
        }

        val categoryPrefixes = listOf(
            "categories/govt_exams/exams",
            "categories/subject_study/exams",
            "categories/subject_wise/exams",
            "categories/subject_wise/subjects"
        )

        when (slugs.size) {
            1 -> {
                val s0 = slugs[0]
                for (prefix in categoryPrefixes) {
                    candidates.add("$prefix/$s0")
                }
            }
            2 -> {
                val s0 = slugs[0]
                for (leaf in leafVariants) {
                    for (prefix in categoryPrefixes) {
                        candidates.add("$prefix/$s0/subfolders/$leaf")
                        candidates.add("$prefix/$s0/subExams/$leaf")
                        candidates.add("$prefix/$s0/folderTypes/$leaf")
                        candidates.add("$prefix/$s0/levels/$leaf")
                    }
                }
            }
            else -> {
                val s0 = slugs[0]
                val middleSlugs = slugs.subList(1, slugs.lastIndex)
                val subfoldersChain = middleSlugs.joinToString("/subfolders/")
                for (leaf in leafVariants) {
                    for (prefix in categoryPrefixes) {
                        candidates.add("$prefix/$s0/subfolders/$subfoldersChain/subfolders/$leaf")
                        if (slugs.size == 3) {
                            val s1 = slugs[1]
                            candidates.add("$prefix/$s0/subExams/$s1/folderTypes/$leaf")
                            candidates.add("$prefix/$s0/subExams/$s1/subfolders/$leaf")
                            candidates.add("$prefix/$s0/subfolders/$s1/folderTypes/$leaf")
                            candidates.add("$prefix/$s0/levels/$s1/folderTypes/$leaf")
                        } else {
                            val s1 = slugs[1]
                            val restMiddle = slugs.subList(2, slugs.lastIndex).joinToString("/")
                            candidates.add("$prefix/$s0/subExams/$s1/folderTypes/$restMiddle/$leaf")
                        }
                    }
                }
            }
        }

        if (isSubjectWise) {
            return candidates.sortedByDescending {
                it.contains("subject_study") || it.contains("subject_wise") || it == normExplicit
            }
        }
        return candidates.toList()
    }

    /**
     * Extracts meaningful hierarchy slugs from a Firestore path like:
     * `"categories/govt_exams/exams/ssc/subfolders/short_practice_set"`
     * or `"categories/subject_study/exams/mathematics/subfolders/percentage/subfolders/mock_test"`
     * -> `["ssc", "short_practice_set"]` or `["mathematics", "percentage", "mock_test"]`
     */
    fun extractHierarchySlugsFromFirestorePath(firestorePath: String?): List<String> {
        if (firestorePath.isNullOrBlank()) return emptyList()
        val parts = normalizeFirestorePath(firestorePath).split("/").filter { it.isNotBlank() }
        val containerKeywords = setOf(
            "categories", "govt_exams", "government_exams", "competitive", "competitive_exams",
            "subject_study", "subject_wise", "subject_wise_study", "subject_wise_study_matrix",
            "exams", "subjects", "subexams", "sub_exams",
            "foldertypes", "folder_types", "folders", "subfolders", "sub_folders", "levels",
            "topics", "app_directory"
        )
        val extracted = mutableListOf<String>()
        for (part in parts) {
            val slug = cleanSlug(part)
            if (slug.isNotEmpty() && slug !in containerKeywords) {
                extracted.add(slug)
            }
        }
        return extracted
    }

    /**
     * Resolves the explicit format box slug ("mock_tests", "pyq", "practice_tests", "study_notes")
     * from a Firestore test document across all format/path/subfolder fields.
     */
    fun resolveTestFormatSlug(doc: DocumentSnapshot, includeTitleAndTypeFallback: Boolean = true): String? {
        // 1. Check all path fields first (deepest leaf or any format segment)
        val pathFields = listOf(
            doc.getString("fullFolderPath"),
            doc.getString("shortFolderPath"),
            doc.getString("cleanFolderPath"),
            doc.getString("targetFolderPath"),
            doc.getString("folderPath"),
            doc.getString("fullPath"),
            doc.getString("targetPath"),
            doc.getString("path"),
            doc.getString("targetFolder")
        )
        for (p in pathFields) {
            extractFormatSlugFromText(p)?.let { return it }
        }

        val fsPaths = listOf(
            doc.getString("folderFirestorePath"),
            doc.getString("firestorePath"),
            doc.getString("categoryFirestorePath")
        )
        for (fp in fsPaths) {
            val slugs = extractHierarchySlugsFromFirestorePath(fp)
            for (s in slugs.asReversed()) {
                val norm = normalizeLeafFolderSlug(s)
                if (norm in FORMAT_SLUGS) return norm
            }
        }

        // 2. Check explicit format & subfolder fields
        val formatAndSubFields = listOf(
            doc.getString("folderType"),
            doc.getString("testFormat"),
            doc.getString("format"),
            doc.getString("targetFolderName"),
            doc.getString("subExam"),
            doc.getString("subExamName"),
            doc.getString("folderName"),
            doc.getString("subCategory")
        )
        for (f in formatAndSubFields) {
            extractFormatSlugFromText(f)?.let { return it }
        }

        if (!includeTitleAndTypeFallback) return null

        // 3. Check title / testTitle / paperName for explicit format indicators
        val title = (
            doc.getString("title")
                ?: doc.getString("testTitle")
                ?: doc.getString("paperName")
                ?: doc.getString("testName")
                ?: doc.getString("name")
                ?: ""
            ).trim()
        extractFormatSlugFromText(title)?.let { return it }

        // 4. Check testType / type
        val typeFields = listOf(
            doc.getString("testType"),
            doc.getString("type")
        )
        for (tf in typeFields) {
            extractFormatSlugFromText(tf)?.let { return it }
        }

        return null
    }

    /**
     * Builds the normalized hierarchy slugs for a test document, combining:
     * 1) `fullFolderPath`, `shortFolderPath`, `cleanFolderPath`, `folderPath`, `targetFolderPath`
     * 2) `folderFirestorePath`, `firestorePath`
     * 3) `categoryId` + `examName` + `subExam` + `folderType`
     */
    fun buildEffectiveTestHierarchySlugs(
        doc: DocumentSnapshot,
        attachFormatWhenAvailable: Boolean = true,
        knownSubfolderSlugs: Set<String> = emptySet()
    ): List<String> {
        val candidateLists = mutableListOf<List<String>>()

        val textPathFields = listOf(
            doc.getString("fullFolderPath"),
            doc.getString("shortFolderPath"),
            doc.getString("cleanFolderPath"),
            doc.getString("targetFolderPath"),
            doc.getString("folderPath"),
            doc.getString("fullPath"),
            doc.getString("targetPath"),
            doc.getString("path"),
            doc.getString("targetFolder")
        )
        for (raw in textPathFields) {
            val segs = extractMeaningfulSegments(raw).map { cleanSlug(it) }.filter { it.isNotEmpty() }
            if (segs.isNotEmpty()) candidateLists.add(segs)
        }

        val pathSegsList = (doc.get("pathSegments") as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.dropWhile { isSectionContainerSegment(it) }
            ?.map { cleanSlug(it) }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        if (pathSegsList.isNotEmpty()) candidateLists.add(pathSegsList)

        val fsPathFields = listOf(
            doc.getString("folderFirestorePath"),
            doc.getString("firestorePath"),
            doc.getString("categoryFirestorePath")
        )
        for (fp in fsPathFields) {
            val fsSlugs = extractHierarchySlugsFromFirestorePath(fp)
            if (fsSlugs.isNotEmpty()) candidateLists.add(fsSlugs)
        }

        // Also build candidate from categoryId + examName + subExam + folderType
        val examField = (
            doc.getString("examName")
                ?: doc.getString("exam")
                ?: doc.getString("mainExam")
                ?: doc.getString("subjectName")
                ?: ""
            ).trim()
        val subExamField = (
            doc.getString("subExam")
                ?: doc.getString("subExamName")
                ?: doc.getString("subCategory")
                ?: ""
            ).trim()
        val folderTypeField = (
            doc.getString("folderType")
                ?: doc.getString("testFormat")
                ?: doc.getString("format")
                ?: ""
            ).trim()

        val comboSlugs = mutableListOf<String>()
        val examSlug = cleanSlug(examField)
        if (examSlug.isNotEmpty() && !isSectionContainerSegment(examSlug)) {
            comboSlugs.add(examSlug)
        }
        val subExamSlug = cleanSlug(subExamField)
        if (subExamSlug.isNotEmpty() &&
            !isSectionContainerSegment(subExamSlug) &&
            subExamSlug != examSlug &&
            normalizeLeafFolderSlug(subExamSlug) != normalizeLeafFolderSlug(examSlug)
        ) {
            comboSlugs.add(subExamSlug)
        }
        val folderTypeSlug = cleanSlug(folderTypeField)
        if (folderTypeSlug.isNotEmpty() &&
            !isSectionContainerSegment(folderTypeSlug) &&
            normalizeLeafFolderSlug(folderTypeSlug) != normalizeLeafFolderSlug(comboSlugs.lastOrNull().orEmpty())
        ) {
            comboSlugs.add(normalizeLeafFolderSlug(folderTypeSlug))
        }
        if (comboSlugs.isNotEmpty()) {
            candidateLists.add(comboSlugs)
        }

        // Choose the deepest (most specific) path segment list
        val result = candidateLists.maxByOrNull { list ->
            val hasFormatLeaf = normalizeLeafFolderSlug(list.last()) in FORMAT_SLUGS
            list.size * 10 + (if (hasFormatLeaf) 5 else 0)
        }?.toMutableList() ?: mutableListOf()

        // If no path field was found or if the path only had a format slug, prepend the exam/subject name
        val fallbackExamOrSubj = examSlug.ifEmpty {
            cleanSlug(doc.getString("subject"))
        }

        if (result.isEmpty() && fallbackExamOrSubj.isNotEmpty() && !isSectionContainerSegment(fallbackExamOrSubj)) {
            result.add(fallbackExamOrSubj)
        } else if (result.size == 1 && normalizeLeafFolderSlug(result[0]) in FORMAT_SLUGS && fallbackExamOrSubj.isNotEmpty() && !isSectionContainerSegment(fallbackExamOrSubj)) {
            result.add(0, fallbackExamOrSubj)
        }

        if (result.isEmpty()) return emptyList()

        // Check if a non-format subExam / targetFolderName is specified and matches a known subfolder in the hierarchy
        if (knownSubfolderSlugs.isNotEmpty()) {
            val subExamCandidates = listOf(
                doc.getString("subExam"),
                doc.getString("subExamName"),
                doc.getString("targetFolderName"),
                doc.getString("folderName")
            )
            for (subRaw in subExamCandidates) {
                val subSlug = cleanSlug(subRaw)
                val normSub = normalizeLeafFolderSlug(subSlug)
                if (subSlug.isNotEmpty() &&
                    !isSectionContainerSegment(subSlug) &&
                    normSub !in FORMAT_SLUGS &&
                    (subSlug in knownSubfolderSlugs || normSub in knownSubfolderSlugs) &&
                    result.none { it == subSlug || normalizeLeafFolderSlug(it) == normSub }
                ) {
                    if (normalizeLeafFolderSlug(result.last()) in FORMAT_SLUGS) {
                        result.add(result.lastIndex, subSlug)
                    } else {
                        result.add(subSlug)
                    }
                    break
                }
            }
        }

        // Normalize the current last segment
        result[result.lastIndex] = normalizeLeafFolderSlug(result.last())

        // If the path does not yet end with a format box slug, attach the resolved format slug when requested
        if (attachFormatWhenAvailable && result.last() !in FORMAT_SLUGS) {
            val formatSlug = resolveTestFormatSlug(doc, includeTitleAndTypeFallback = true)
            if (formatSlug != null) {
                result.add(formatSlug)
            }
        }

        return result
    }

    /**
     * Strictly determines whether an approved test document from `admin_submissions` belongs to the
     * currently opened folder using:
     * 1) `folderId` or `folderFirestorePath`
     * 2) `shortFolderPath` or `cleanFolderPath`
     * 3) `folderPath` or `fullFolderPath`
     * 4) `categoryId` ("govt_exams" / "subject_study") + `examName` + `subExam` + `folderType`
     */
    fun doesTestBelongToFolder(
        doc: DocumentSnapshot,
        targetFullPath: String,
        candidateFirestorePaths: Collection<String>,
        targetFolderId: String = "",
        childFolderNames: Collection<String> = emptyList()
    ): Boolean {
        val targetSegments = extractMeaningfulSegments(targetFullPath)
            .map { cleanSlug(it) }
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (targetSegments.isEmpty()) return false
        targetSegments[targetSegments.lastIndex] = normalizeLeafFolderSlug(targetSegments.last())

        val targetIsFormatBox = targetSegments.last() in FORMAT_SLUGS
        val normalizedChildSlugs = childFolderNames
            .map { normalizeLeafFolderSlug(cleanSlug(it)) }
            .filter { it.isNotEmpty() }
            .toSet()
        val knownSubfolders = (normalizedChildSlugs + targetSegments).toSet()
        val currentFolderHasFormatBoxes = normalizedChildSlugs.any { it in FORMAT_SLUGS }

        // Check categoryId consistency if explicitly specified on the test and targetFullPath has a section prefix
        val docCategoryId = cleanSlug(doc.getString("categoryId") ?: doc.getString("category_id"))
        val targetHasSubjectPrefix = targetFullPath.contains("Subject", ignoreCase = true)
        val targetHasCompetitivePrefix = targetFullPath.contains("Competitive", ignoreCase = true) ||
            targetFullPath.contains("Government", ignoreCase = true)
        if (docCategoryId.isNotEmpty()) {
            val docIsSubject = docCategoryId.contains("subject")
            val docIsGovt = docCategoryId.contains("govt") || docCategoryId.contains("competitive")
            if (docIsSubject && targetHasCompetitivePrefix && !targetHasSubjectPrefix) return false
            if (docIsGovt && targetHasSubjectPrefix && !targetHasCompetitivePrefix) return false
        }

        // Compute the test's hierarchy with and without automatic format attachment
        val slugsWithFormat = buildEffectiveTestHierarchySlugs(
            doc = doc,
            attachFormatWhenAvailable = true,
            knownSubfolderSlugs = knownSubfolders
        )
        val slugsWithoutFormat = buildEffectiveTestHierarchySlugs(
            doc = doc,
            attachFormatWhenAvailable = false,
            knownSubfolderSlugs = knownSubfolders
        )

        // Direct check 1: `folderFirestorePath` / `firestorePath`
        val docFsPath = normalizeFirestorePath(
            doc.getString("folderFirestorePath") ?: doc.getString("firestorePath")
        ).lowercase(Locale.ROOT)
        if (docFsPath.isNotBlank() && candidateFirestorePaths.any { it.lowercase(Locale.ROOT) == docFsPath }) {
            // Ensure that if user is in a parent folder, we don't prematurely show a test meant for a format child box
            if (!targetIsFormatBox && slugsWithFormat.size > targetSegments.size &&
                (currentFolderHasFormatBoxes || normalizeLeafFolderSlug(slugsWithFormat.last()) in FORMAT_SLUGS)
            ) {
                return false
            }
            return true
        }

        // Direct check 2: `folderId` / `targetFolderId`
        val docFolderId = (doc.getString("folderId") ?: doc.getString("targetFolderId") ?: "").trim()
        if (docFolderId.isNotBlank() && targetFolderId.isNotBlank()) {
            val cleanDocFolderId = cleanSlug(docFolderId)
            val cleanTargetId = cleanSlug(targetFolderId)
            val targetCanonSlug = canonicalizeFolderPath(targetFullPath).replace("/", "_")
            if (cleanDocFolderId.isNotEmpty() && (cleanDocFolderId == cleanTargetId || cleanDocFolderId == targetCanonSlug)) {
                if (!targetIsFormatBox && slugsWithFormat.size > targetSegments.size &&
                    (currentFolderHasFormatBoxes || normalizeLeafFolderSlug(slugsWithFormat.last()) in FORMAT_SLUGS)
                ) {
                    return false
                }
                return true
            }
        }

        if (slugsWithoutFormat.isEmpty() && slugsWithFormat.isEmpty()) {
            return false
        }

        // Direct check 3: Check all path strings on the document directly via `pathsMatch`
        val rawDocPaths = listOfNotNull(
            doc.getString("shortFolderPath"),
            doc.getString("cleanFolderPath"),
            doc.getString("folderPath"),
            doc.getString("fullFolderPath"),
            doc.getString("targetFolderPath")
        )
        for (rawDocPath in rawDocPaths) {
            if (pathsMatch(rawDocPath, targetFullPath)) {
                if (targetIsFormatBox) return true
                // If user is on a parent folder, only match if the test doesn't belong to a deeper format box
                if (slugsWithFormat.size <= targetSegments.size || !currentFolderHasFormatBoxes) {
                    return true
                }
            }
        }

        // Case 1: The user is inside one of the 4 Format Boxes (e.g. "Competitive / SSC / PYQ" or "Competitive / SSC / Short Practice Set")
        if (targetIsFormatBox) {
            return slugsWithFormat == targetSegments || slugsWithoutFormat == targetSegments
        }

        // Case 2: The user is viewing a parent folder (e.g. "Competitive / SSC")
        // If this test belongs to a child subfolder or one of the 4 format boxes present in this folder,
        // route it into that child box — do NOT show it in "<Folder> Direct Tests"!
        if (slugsWithFormat.size > targetSegments.size &&
            slugsWithFormat.subList(0, targetSegments.size) == targetSegments
        ) {
            val nextChildSlug = normalizeLeafFolderSlug(slugsWithFormat[targetSegments.size])
            if (slugsWithoutFormat.size > targetSegments.size ||
                nextChildSlug in normalizedChildSlugs ||
                currentFolderHasFormatBoxes ||
                nextChildSlug in FORMAT_SLUGS
            ) {
                return false
            }
        }

        return slugsWithoutFormat == targetSegments
    }

    /**
     * Deduplicates tests STRICTLY by unique document ID (`id` and cross-referenced `alternateIds`
     * like `documentId` / `submissionId` / `testId`), NEVER by `folderPath`, `examName`, `subExam`, or `title`.
     * This ensures all 10–50 distinct uploaded tests in the same folder are displayed together.
     */
    fun deduplicateTests(tests: List<TestItem>, fallbackFolderPath: String = ""): List<TestItem> {
        if (tests.size <= 1) return tests
        val seenIds = HashSet<String>()
        val result = ArrayList<TestItem>(tests.size)

        for (test in tests) {
            val primaryId = test.id.trim().lowercase(Locale.ROOT)
            if (primaryId.isNotEmpty() && primaryId in seenIds) {
                continue
            }
            if (primaryId.isNotEmpty()) {
                seenIds.add(primaryId)
            }
            result.add(test)
        }
        return result
    }

    /**
     * Listens in real time STRICTLY to Firestore's `'admin_submissions'` collection for approved tests
     * that belong to the specified folder. Never reads from `'tests'`, `'created_tests'`, or `'pending_tests'`.
     */
    fun listenApprovedTestsForFullPath(
        db: FirebaseFirestore,
        fullPath: String,
        examName: String,
        subExamName: String,
        firestorePath: String = "",
        folderId: String = "",
        sectionType: String = "",
        childFolderNames: Collection<String> = emptyList(),
        onResult: (List<TestItem>) -> Unit
    ): ListenerRegistration {
        val normTargetPath = normalizeFullPath(fullPath)
        if (normTargetPath.isBlank()) {
            onResult(emptyList())
            return ListenerRegistration { }
        }

        val candidateFirestorePaths = buildCandidateFirestorePaths(
            fullPath = normTargetPath,
            sectionType = sectionType,
            explicitFirestorePath = firestorePath
        )

        return db.collection("admin_submissions")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "admin_submissions listener error: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap != null) {
                    val matchingTests = mutableListOf<TestItem>()
                    for (doc in snap.documents) {
                        if (!isDocApproved(doc)) continue
                        if (doesTestBelongToFolder(
                                doc = doc,
                                targetFullPath = normTargetPath,
                                candidateFirestorePaths = candidateFirestorePaths,
                                targetFolderId = folderId,
                                childFolderNames = childFolderNames
                            )
                        ) {
                            parseFirestoreTestItem(doc, examName, subExamName)?.let {
                                matchingTests.add(it)
                            }
                        }
                    }

                    val deduplicated = deduplicateTests(matchingTests, normTargetPath)
                    val sorted = deduplicated.sortedWith { a, b ->
                        if (a.testNumber > 0 && b.testNumber > 0 && a.testNumber != b.testNumber) {
                            a.testNumber.compareTo(b.testNumber)
                        } else if (a.createdAtMillis != b.createdAtMillis) {
                            b.createdAtMillis.compareTo(a.createdAtMillis)
                        } else {
                            a.title.lowercase(Locale.ROOT).compareTo(b.title.lowercase(Locale.ROOT))
                        }
                    }
                    onResult(sorted)
                }
            }
    }

    /**
     * Strictly checks whether a test document in `'admin_submissions'` is APPROVED and NOT deleted:
     * - `isDeleted != true` (and `isActive != false`)
     * - `status` is `"approved"` (case-insensitive) OR `approvalStatus == "APPROVED"` OR `isApproved == true`
     * - `status` / `approvalStatus` is NEVER `"rejected"`, `"pending"`, or `"DELETED"`.
     */
    fun isDocApproved(doc: DocumentSnapshot): Boolean {
        if (!doc.exists()) return false
        if (doc.getSafeBoolean("isDeleted", "deleted", "isRemoved", "removed") == true) return false
        if (doc.getSafeBoolean("isActive", "active") == false) return false

        val status = (doc.getString("status") ?: "").trim().uppercase(Locale.ROOT)
        val approvalStatus = (doc.getString("approvalStatus") ?: "").trim().uppercase(Locale.ROOT)
        val testStatus = (doc.getString("testStatus") ?: doc.getString("state") ?: "").trim().uppercase(Locale.ROOT)

        val blockedStatuses = setOf(
            "DELETED", "INACTIVE", "ARCHIVED", "DRAFT", "TRASH", "REMOVED", "REJECTED", "PENDING", "UNDER_REVIEW", "UNAPPROVED"
        )
        if (status in blockedStatuses || approvalStatus in blockedStatuses || testStatus in blockedStatuses) {
            return false
        }

        val isApprovedBool = doc.getSafeBoolean("isApproved", "approved")
        if (isApprovedBool == false) return false

        if (status == "APPROVED" || approvalStatus == "APPROVED" || isApprovedBool == true) {
            return true
        }
        return false
    }

    private fun DocumentSnapshot.getSafeLong(vararg keys: String): Long? {
        for (key in keys) {
            val raw = get(key) ?: continue
            when (raw) {
                is Number -> return raw.toLong()
                is String -> raw.trim().toDoubleOrNull()?.toLong()?.let { return it }
            }
        }
        return null
    }

    private fun DocumentSnapshot.getSafeDouble(vararg keys: String): Double? {
        for (key in keys) {
            val raw = get(key) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun DocumentSnapshot.getSafeBoolean(vararg keys: String): Boolean? {
        for (key in keys) {
            val raw = get(key) ?: continue
            when (raw) {
                is Boolean -> return raw
                is String -> {
                    val lower = raw.trim().lowercase(Locale.ROOT)
                    if (lower == "true" || lower == "yes" || lower == "1") return true
                    if (lower == "false" || lower == "no" || lower == "0") return false
                }
                is Number -> return raw.toInt() != 0
            }
        }
        return null
    }

    private val INVALID_LABELS = setOf(
        "pass", "approved", "active", "live", "published", "none", "null", "n/a",
        "general", "all subjects", "all", "default", "test", "ssc test", "mock test",
        "short practice set", "practice set", "pyq", "study notes"
    )

    fun isMeaninglessLabel(value: String, examName: String = "", subExamName: String = ""): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) return true
        val lower = clean.lowercase(Locale.ROOT)
        if (lower in INVALID_LABELS) return true
        if (examName.isNotBlank() && (lower == examName.trim().lowercase(Locale.ROOT) || lower == "${examName.trim().lowercase(Locale.ROOT)} test")) return true
        if (subExamName.isNotBlank() && (lower == subExamName.trim().lowercase(Locale.ROOT) || lower == "${subExamName.trim().lowercase(Locale.ROOT)} test")) return true
        return false
    }

    fun isGenericTestTitle(candidate: String, examName: String = "", subExamName: String = ""): Boolean {
        val clean = candidate.trim()
        if (clean.isEmpty()) return true
        val lower = clean.lowercase(Locale.ROOT)
        if (lower in INVALID_LABELS) return true
        if (examName.isNotBlank() && lower == "${examName.trim().lowercase(Locale.ROOT)} test") return true
        if (subExamName.isNotBlank() && lower == "${subExamName.trim().lowercase(Locale.ROOT)} test") return true
        // Matches generic patterns like "SSC TEST", "UPSC TEST", "BANKING TEST", "COMPETITIVE TEST"
        if (clean.uppercase(Locale.ROOT).matches(Regex("^[A-Z0-9_\\s]{2,15}\\s+TEST$"))) return true
        return false
    }

    /**
     * Helper to extract the list of question maps from `questions`, `questionList`, `items`, or `questionsJson`.
     */
    fun extractQuestionsListFromDoc(doc: DocumentSnapshot): List<Map<*, *>> {
        val rawList = doc.get("questions") as? List<*>
            ?: doc.get("questionList") as? List<*>
            ?: doc.get("items") as? List<*>
        if (!rawList.isNullOrEmpty()) {
            return rawList.mapNotNull { it as? Map<*, *> }
        }
        val jsonCandidates = listOfNotNull(
            doc.getString("questionsJson"),
            doc.getString("questions_json"),
            doc.get("questions") as? String
        )
        for (jsonStr in jsonCandidates) {
            val trimmed = jsonStr.trim()
            if (trimmed.startsWith("[")) {
                try {
                    val arr = org.json.JSONArray(trimmed)
                    val parsed = ArrayList<Map<String, Any?>>(arr.length())
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val map = HashMap<String, Any?>()
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            map[k] = obj.opt(k)
                        }
                        parsed.add(map)
                    }
                    if (parsed.isNotEmpty()) return parsed
                } catch (_: Exception) {}
            }
        }
        return emptyList()
    }

    fun extractSubjectFromDoc(
        doc: DocumentSnapshot,
        qArray: List<*>?,
        fallbackExamName: String,
        fallbackSubExamName: String
    ): String {
        val directCandidates = mutableListOf<String>()
        listOf("subject", "subjectName", "section", "sectionName", "categorySubject").forEach { key ->
            doc.getString(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { directCandidates.add(it) }
        }
        listOf("sections", "subjects").forEach { listKey ->
            when (val raw = doc.get(listKey)) {
                is List<*> -> {
                    val joined = raw.mapNotNull { item ->
                        when (item) {
                            is String -> item.trim().takeIf { !isMeaninglessLabel(it, fallbackExamName, fallbackSubExamName) }
                            is Map<*, *> -> (item["name"] as? String ?: item["subject"] as? String ?: item["section"] as? String ?: item["title"] as? String)
                                ?.trim()?.takeIf { !isMeaninglessLabel(it, fallbackExamName, fallbackSubExamName) }
                            else -> null
                        }
                    }.distinct().joinToString(", ")
                    if (joined.isNotBlank()) directCandidates.add(joined)
                }
                is String -> if (raw.isNotBlank()) directCandidates.add(raw.trim())
            }
        }

        for (cand in directCandidates) {
            if (!isMeaninglessLabel(cand, fallbackExamName, fallbackSubExamName)) {
                return cand
            }
        }

        // Fallback: inspect questions array for subject/section
        val effectiveQList = if (!qArray.isNullOrEmpty()) qArray else extractQuestionsListFromDoc(doc)
        if (effectiveQList.isNotEmpty()) {
            val questionSubjects = effectiveQList.mapNotNull { qItem ->
                val map = qItem as? Map<*, *> ?: return@mapNotNull null
                val s = (map["section"] as? String ?: map["sectionName"] as? String ?: map["subject"] as? String ?: map["subjectName"] as? String)?.trim().orEmpty()
                s.takeIf { !isMeaninglessLabel(it, fallbackExamName, fallbackSubExamName) }
            }.distinct()
            if (questionSubjects.isNotEmpty()) {
                return questionSubjects.take(3).joinToString(", ")
            }
        }

        return ""
    }

    fun extractTopicFromDoc(
        doc: DocumentSnapshot,
        qArray: List<*>?,
        cleanSubject: String,
        fallbackExamName: String,
        fallbackSubExamName: String
    ): String {
        val topicKeys = listOf("topic", "topicName", "chapter", "chapterName", "subTopic", "unit", "lesson")
        for (key in topicKeys) {
            val v = doc.getString(key)?.trim().orEmpty()
            if (v.isNotEmpty() &&
                !isMeaninglessLabel(v, fallbackExamName, fallbackSubExamName) &&
                !v.equals(cleanSubject, ignoreCase = true)
            ) {
                return v
            }
        }

        val effectiveQList = if (!qArray.isNullOrEmpty()) qArray else extractQuestionsListFromDoc(doc)
        if (effectiveQList.isNotEmpty()) {
            for (qItem in effectiveQList) {
                val map = qItem as? Map<*, *> ?: continue
                val t = (map["topic"] as? String ?: map["topicName"] as? String ?: map["chapter"] as? String)?.trim().orEmpty()
                if (t.isNotEmpty() &&
                    !isMeaninglessLabel(t, fallbackExamName, fallbackSubExamName) &&
                    !t.equals(cleanSubject, ignoreCase = true)
                ) {
                    return t
                }
            }
        }
        return ""
    }

    fun resolveProperTestTitle(
        doc: DocumentSnapshot,
        cleanSubject: String,
        cleanTopic: String,
        testNumber: Int,
        fallbackExamName: String,
        fallbackSubExamName: String
    ): String {
        // Priority order: title -> testTitle -> paperName -> quizTitle -> testName -> name
        val titleKeys = listOf("title", "testTitle", "paperName", "quizTitle", "testName", "name")
        val rawTitles = titleKeys.mapNotNull { key ->
            doc.getString(key)?.trim()
                ?.replace(Regex("(?i)\\s*[-–|•]\\s*pass$"), "")
                ?.replace(Regex("(?i)\\s*\\(pass\\)$"), "")
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Pass", ignoreCase = true) }
        }

        // 1. First pick any specific (non-generic) title in priority order
        val specificTitle = rawTitles.firstOrNull { !isGenericTestTitle(it, fallbackExamName, fallbackSubExamName) }
        if (specificTitle != null) {
            return specificTitle
        }

        // 2. If the title in Firestore is generic (e.g. "SSC TEST"), build a clear title using subject + topic
        if (cleanSubject.isNotBlank() && cleanTopic.isNotBlank()) {
            return "$cleanSubject - $cleanTopic"
        }
        if (cleanSubject.isNotBlank()) {
            return when {
                testNumber > 0 -> "$cleanSubject - Practice Set #$testNumber"
                fallbackSubExamName.isNotBlank() && !fallbackSubExamName.equals(cleanSubject, ignoreCase = true) ->
                    "$cleanSubject - $fallbackSubExamName"
                else -> "$cleanSubject Practice Set"
            }
        }
        if (cleanTopic.isNotBlank()) {
            return cleanTopic
        }

        // 3. Fallback to raw title or subExamName
        val firstRaw = rawTitles.firstOrNull().orEmpty()
        if (firstRaw.isNotBlank()) {
            return if (testNumber > 0 && !firstRaw.contains("#")) "$firstRaw #$testNumber" else firstRaw
        }
        return ""
    }

    /**
     * Parses a Firestore test document from `admin_submissions` into a `TestItem` including
     * `title` (`testTitle` / `paperName`), `subject` / `sections`, `totalQuestions` / `questionCount`,
     * `durationFormatted` / `timeLimitMinutes`, `positiveMarks` and `negativeMarks`.
     */
    fun parseFirestoreTestItem(
        doc: DocumentSnapshot,
        fallbackExamName: String,
        fallbackSubExamName: String
    ): TestItem? {
        val extractedQuestions = extractQuestionsListFromDoc(doc)
        val qCountFromField = doc.getSafeLong("totalQuestions", "questionCount", "questionsCount", "numQuestions")?.toInt()
        val qCount = if (extractedQuestions.isNotEmpty()) {
            extractedQuestions.size
        } else {
            (qCountFromField ?: 0).coerceAtLeast(1)
        }

        val testNumber = (doc.getSafeLong("testNumber", "setNumber", "paperNumber", "order", "sortOrder") ?: 0L).toInt()
        val cleanSubject = extractSubjectFromDoc(doc, extractedQuestions, fallbackExamName, fallbackSubExamName)
        val cleanTopic = extractTopicFromDoc(doc, extractedQuestions, cleanSubject, fallbackExamName, fallbackSubExamName)
        val title = resolveProperTestTitle(
            doc = doc,
            cleanSubject = cleanSubject,
            cleanTopic = cleanTopic,
            testNumber = testNumber,
            fallbackExamName = fallbackExamName,
            fallbackSubExamName = fallbackSubExamName
        )
        if (title.isBlank()) return null

        // Ignore/hide dummy sample test "PASTE TEXT PRACTICE SET" that has only 2 sample questions
        if (title.contains("PASTE TEXT PRACTICE SET", ignoreCase = true) && qCount <= 2) {
            return null
        }

        val durationFormattedRaw = (doc.getString("durationFormatted") ?: "").trim()
        val timeLimitMinsFromNum = doc.getSafeLong("timeLimitMinutes", "durationMinutes", "duration", "timeLimit", "time")?.toInt()
        val timeLimitMins = if (timeLimitMinsFromNum != null && timeLimitMinsFromNum > 0) {
            timeLimitMinsFromNum
        } else if (durationFormattedRaw.isNotEmpty()) {
            Regex("(\\d+)").find(durationFormattedRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 60
        } else {
            60
        }

        val durationDisplay = if (durationFormattedRaw.isNotEmpty()) {
            durationFormattedRaw
        } else {
            "$timeLimitMins Mins"
        }

        val positiveMarks = (
            doc.getSafeDouble("positiveMarks", "marksPerQuestion", "marksPerCorrect", "correctMarks")
                ?: 1.0
            ).coerceAtLeast(0.1)

        val rawNegativeMarks = kotlin.math.abs(
            doc.getSafeDouble("negativeMarks", "negativeMarking", "wrongMarks", "penaltyMarks")
                ?: 0.0
        )

        val explicitHasNeg = doc.getSafeBoolean("hasNegativeMarking", "isNegativeMarking", "enableNegativeMarking")
        val hasNegativeMarking = explicitHasNeg ?: (rawNegativeMarks > 0.0)
        val effectiveNegativeMarks = if (hasNegativeMarking) rawNegativeMarks else 0.0

        val totalMarks = (
            doc.getSafeDouble("totalMarks", "maximumMarks", "maxMarks")
                ?: (qCount * positiveMarks)
            ).coerceAtLeast(1.0)

        val folderName = (
            doc.getString("folderName")
                ?: doc.getString("subExamName")
                ?: doc.getString("subExam")
                ?: doc.getString("subCategory")
                ?: fallbackSubExamName
            ).trim().takeIf { !it.equals("Pass", ignoreCase = true) }.orEmpty()

        val resolvedFormat = resolveTestFormatSlug(doc, includeTitleAndTypeFallback = true)
        val typeStr = (doc.getString("folderType") ?: doc.getString("testFormat") ?: doc.getString("testType") ?: doc.getString("type") ?: folderName)
            .trim()
            .takeIf { !it.equals("Pass", ignoreCase = true) }
            .orEmpty()
        val catType = when {
            resolvedFormat == "pyq" || typeStr.contains("PYQ", true) || typeStr.contains("Previous", true) || title.contains("PYQ", true) -> TestCategoryType.PYQ
            resolvedFormat == "practice_tests" || typeStr.contains("Practice", true) || typeStr.contains("Chapter", true) || typeStr.contains("Topic", true) -> TestCategoryType.PRACTICE_TEST
            resolvedFormat == "mock_tests" || typeStr.contains("Mock", true) -> TestCategoryType.MOCK_TEST
            else -> TestCategoryType.CUSTOM_FOLDER
        }

        val createdAtMillis = try {
            doc.getTimestamp("createdAt")?.toDate()?.time
                ?: doc.getTimestamp("updatedAt")?.toDate()?.time
                ?: doc.getTimestamp("submittedAt")?.toDate()?.time
                ?: doc.getSafeLong("createdAt", "timestamp", "createdAtMillis")
                ?: 0L
        } catch (_: Exception) {
            0L
        }

        val alternateIds = buildList {
            if (doc.id.isNotBlank()) add(doc.id.trim())
            listOf("documentId", "testId", "submissionId", "originalDocId", "id").forEach { key ->
                doc.getString(key)?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }.distinct()

        val primaryId = doc.id.trim().ifBlank { alternateIds.firstOrNull().orEmpty() }

        val effectiveFolderPath = (
            doc.getString("fullFolderPath")
                ?: doc.getString("shortFolderPath")
                ?: doc.getString("cleanFolderPath")
                ?: doc.getString("targetFolderPath")
                ?: doc.getString("folderPath")
                ?: ""
            ).trim()

        val rawPrice = (doc.getSafeDouble("price", "priceInRupees", "cost", "fee", "amount") ?: 0.0).toInt()
        val isExplicitPaid = doc.getSafeBoolean("isPaid", "is_paid", "paid")
        val pricingTypeStr = (doc.getString("pricingType") ?: doc.getString("accessType") ?: doc.getString("tier") ?: "").trim()
        val isPaid = isExplicitPaid == true ||
            pricingTypeStr.equals("PAID", ignoreCase = true) ||
            rawPrice > 0 ||
            typeStr.contains("Paid", true) ||
            folderName.contains("Paid", true)

        val seriesName = (
            doc.getString("seriesName")
                ?: doc.getString("seriesTitle")
                ?: doc.getString("testSeries")
                ?: doc.getString("series")
                ?: ""
            ).trim()

        return TestItem(
            id = primaryId,
            title = title,
            duration = durationDisplay,
            durationMinutes = timeLimitMins,
            timeLimitMinutes = timeLimitMins,
            questions = qCount,
            totalQuestions = qCount,
            isAttempted = false,
            isLocked = false,
            type = typeStr.ifBlank { "Mock Test" },
            subject = cleanSubject,
            topic = cleanTopic,
            year = (doc.getString("year") ?: "").trim(),
            scoreBadge = null,
            positiveMarks = positiveMarks,
            marksPerCorrect = positiveMarks,
            negativeMarks = effectiveNegativeMarks,
            hasNegativeMarking = hasNegativeMarking,
            totalMarks = totalMarks,
            maximumMarks = totalMarks,
            categoryType = catType,
            folderName = folderName.ifBlank { fallbackExamName },
            folderFirestorePath = (doc.getString("folderFirestorePath") ?: "").trim(),
            folderPath = effectiveFolderPath,
            folderId = (doc.getString("folderId") ?: "").trim(),
            createdAtMillis = createdAtMillis,
            testNumber = testNumber,
            alternateIds = alternateIds,
            isPaid = isPaid,
            price = rawPrice,
            seriesName = seriesName
        )
    }
}
