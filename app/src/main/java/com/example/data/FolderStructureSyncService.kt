package com.example.data

import android.util.Log
import com.example.ui.screens.TestCategoryType
import com.example.ui.screens.TestItem
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Utility service for normalizing folder paths and querying approved tests
 * strictly for a specific folder from Firestore's `tests` collection.
 */
object FolderStructureSyncService {
    private const val TAG = "FolderSyncService"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val NON_ALPHANUM_REGEX = Regex("[^a-z0-9]+")
    private val MULTI_UNDERSCORE_REGEX = Regex("_+")

    @Volatile
    var livePricingControlMap: Map<String, DocumentSnapshot> = emptyMap()

    @Volatile
    var liveDeletedRegistryIds: Set<String> = emptySet()

    @Volatile
    var liveDeletedCanonPaths: Set<String> = emptySet()

    @Volatile
    var inMemoryTestDocs: List<DocumentSnapshot> = emptyList()

    private val folderQueryCache = java.util.concurrent.ConcurrentHashMap<String, List<TestItem>>()

    private val _cachedApprovedTestItems = kotlinx.coroutines.flow.MutableStateFlow<List<TestItem>>(emptyList())
    val cachedApprovedTestItems: kotlinx.coroutines.flow.StateFlow<List<TestItem>> = _cachedApprovedTestItems

    fun updateCachedTests(tests: List<TestItem>) {
        if (_cachedApprovedTestItems.value != tests) {
            folderQueryCache.clear()
            _cachedApprovedTestItems.value = tests
        }
    }

    /**
     * Queries a single approved test document strictly from the public `tests` collection,
     * trying Firestore's local disk cache (`Source.CACHE`) first for 0ms latency and falling
     * back to `Source.SERVER` if not yet cached locally.
     */
    fun fetchTestDocCacheFirst(
        db: FirebaseFirestore,
        testId: String,
        onResult: (DocumentSnapshot?) -> Unit
    ) {
        val cleanId = testId.trim()
        if (cleanId.isEmpty()) {
            onResult(null)
            return
        }
        val docRef = db.collection("tests").document(cleanId)
        docRef.get(com.google.firebase.firestore.Source.CACHE)
            .addOnSuccessListener { cacheDoc ->
                if (cacheDoc != null && cacheDoc.exists() && isDocApproved(cacheDoc)) {
                    onResult(cacheDoc)
                } else {
                    docRef.get(com.google.firebase.firestore.Source.SERVER)
                        .addOnSuccessListener { serverDoc ->
                            if (serverDoc != null && serverDoc.exists() && isDocApproved(serverDoc)) {
                                onResult(serverDoc)
                            } else {
                                onResult(null)
                            }
                        }
                        .addOnFailureListener {
                            onResult(null)
                        }
                }
            }
            .addOnFailureListener {
                docRef.get(com.google.firebase.firestore.Source.SERVER)
                    .addOnSuccessListener { serverDoc ->
                        if (serverDoc != null && serverDoc.exists() && isDocApproved(serverDoc)) {
                            onResult(serverDoc)
                        } else {
                            onResult(null)
                        }
                    }
                    .addOnFailureListener {
                        onResult(null)
                    }
            }
    }

    val KNOWN_COMPETITIVE_EXAM_SLUGS = setOf(
        "ssc", "ssc_cgl", "ssc_chsl", "ssc_mts", "ssc_gd", "ssc_cpo", "ssc_steno",
        "police", "punjab_police", "chandigarh_police", "delhi_police", "up_police", "haryana_police", "rajasthan_police", "bihar_police", "mp_police",
        "psssb", "hssc", "upsssc", "dsssb", "rsmssb", "rssb", "bssc", "jssc", "ossc",
        "railway", "railways", "rrb", "rrb_ntpc", "rrb_group_d", "rrb_alp", "rpf",
        "bank", "banking", "ibps", "ibps_po", "ibps_clerk", "sbi", "sbi_po", "sbi_clerk", "rbi", "nabard", "lic",
        "upsc", "ias", "ips", "civil_services",
        "pcs", "ppsc", "uppsc", "bpsc", "mppsc", "rpsc", "hpsc", "state_pcs",
        "defence", "defense", "nda", "cds", "afcat", "agniveer", "army", "navy", "airforce", "air_force", "bsf", "crpf", "cisf", "itbp", "ssb",
        "teaching", "tet", "ctet", "pstet", "htet", "reet", "uptet", "kvs", "nvs", "emrs", "master_cadre", "ugc_net",
        "cet", "punjab_cet", "haryana_cet", "group_c", "group_d",
        "patwari", "lekhpal", "vdo", "gram_sevak", "kanungo", "tehsildar", "excise", "taxation",
        "jail_warder", "high_court", "judiciary", "clat", "neet", "jee", "gate", "iti", "nursing", "aiims"
    )

    fun isKnownCompetitiveExamSlug(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val slug = cleanSlug(raw)
        if (slug in KNOWN_COMPETITIVE_EXAM_SLUGS) return true
        val tokens = slug.split("_").filter { it.isNotEmpty() }
        return tokens.any { it in setOf("ssc", "police", "psssb", "railway", "rrb", "ibps", "sbi", "upsc", "pcs", "nda", "cds", "agniveer", "ctet", "pstet", "htet", "patwari") }
    }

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
    private val SECTION_CONTAINER_SLUGS = setOf(
        "competitive",
        "competitive_exams",
        "government_competitive",
        "government_and_competitive",
        "government_and_competitive_exams",
        "competitive_government_and_competitive_exams",
        "competitive_government_competitive_exams",
        "competitive_govt_exams",
        "government_exams",
        "govt_exams",
        "gov_exams",
        "subject_wise",
        "subject_study",
        "subject_wise_study",
        "subject_wise_study_matrix",
        "competitive_subject_wise_study_matrix",
        "competitive_subject_wise_study",
        "competitive_subject_study",
        "competitive_subject_wise",
        "subject_wise_matrix",
        "subjects",
        "all_subjects",
        "all_exams",
        "root",
        "categories",
        "folder_structure",
        "master_tree",
        "manifest",
        "deleted_folders",
        "sub_exam",
        "sub_exams",
        "subexam",
        "subexams",
        "sub_folder",
        "sub_folders",
        "subfolder",
        "subfolders",
        "folder_type",
        "folder_types",
        "foldertype",
        "foldertypes",
        "sub_series",
        "subseries",
        "sub_category",
        "sub_categories",
        "subcategory",
        "subcategories",
        "exam",
        "exams",
        "folder",
        "folders",
        "level",
        "levels",
        "school",
        "school_education",
        "skills",
        "skill_tracks",
        "skill_development",
        "college",
        "university",
        "college_university",
        "college_and_university"
    )

    private val SECTION_CONTAINER_WORDS = setOf(
        "competitive", "government", "govt", "gov", "and", "exams", "exam",
        "subject", "subjects", "wise", "study", "matrix", "all", "root", "categories", "category"
    )

    /**
     * Checks whether a segment or path is a top-level section container
     * (`"Competitive"`, `"Government & Competitive Exams"` / `govt_exams`,
     * `"Subject Wise Study Matrix"` / `subject_study`, `"Sub Exam"` / `subExams`, etc.)
     * rather than an actual exam or subject folder.
     */
    fun isSectionContainerSegment(segment: String?): Boolean {
        if (segment.isNullOrBlank()) return true
        if (segment.contains("/") || segment.contains("\\") || segment.contains(">") || segment.contains("→")) {
            val parts = segment
                .replace("\\", "/")
                .replace(">", "/")
                .replace("→", "/")
                .split("/")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return parts.isEmpty() || parts.all { isSectionContainerSegment(it) }
        }
        val slug = segment.trim().lowercase(Locale.ROOT)
            .replace("&", "and")
            .replace(NON_ALPHANUM_REGEX, "_")
            .trim('_')
        if (slug.isEmpty() || slug in SECTION_CONTAINER_SLUGS) return true
        val tokens = slug.split("_").filter { it.isNotEmpty() }
        return tokens.isNotEmpty() && tokens.all { it in SECTION_CONTAINER_WORDS }
    }

    /**
     * Strictly checks if a Firestore folder document is deleted:
     * only returns true if `!doc.exists()`, `isDeleted == true`, or `status == "DELETED"`.
     */
    fun isFolderDocDeleted(doc: DocumentSnapshot): Boolean {
        if (!doc.exists()) return true
        val isDeleted = doc.getSafeBoolean("isDeleted", "deleted") ?: false
        val status = (doc.getString("status") ?: "ACTIVE")
            .trim()
            .uppercase(Locale.ROOT)
        if (isDeleted || status == "DELETED") return true

        val docId = doc.id.trim().lowercase(Locale.ROOT)
        if (docId.isNotBlank() && !isGenericLeafOrFormatSlug(docId) && docId in liveDeletedRegistryIds) {
            return true
        }
        val rawPath = (doc.getString("fullPath") ?: doc.getString("displayPath") ?: doc.getString("folderPath") ?: doc.getString("name") ?: "").trim()
        if (rawPath.isNotBlank()) {
            val canon = canonicalizeFolderPath(rawPath)
            if (canon.isNotBlank()) {
                val segs = canon.split("/").map { cleanSlug(it) }.filter { it.isNotBlank() }
                for (s in segs) {
                    if (!isGenericLeafOrFormatSlug(s) && (s in liveDeletedRegistryIds || s.lowercase(Locale.ROOT) in liveDeletedRegistryIds)) {
                        return true
                    }
                }
                for (del in liveDeletedCanonPaths) {
                    if (del.isNotBlank() && (canon == del || canon.startsWith("$del/"))) {
                        return true
                    }
                }
            }
        }
        val name = (doc.getString("name") ?: doc.getString("title") ?: "").trim()
        if (name.isNotBlank()) {
            val nameSlug = cleanSlug(name)
            if (nameSlug.isNotBlank() && !isGenericLeafOrFormatSlug(nameSlug) &&
                (nameSlug in liveDeletedRegistryIds || nameSlug.lowercase(Locale.ROOT) in liveDeletedRegistryIds)
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Checks if a raw Map node inside `master_tree` or `makerx_folder_registry` is marked deleted:
     * only returns true if `isDeleted == true` or `status == "DELETED"`.
     */
    fun isFolderMapDeleted(map: Map<*, *>): Boolean {
        val isDeletedRaw = map["isDeleted"] ?: map["deleted"]
        val isDeleted = isDeletedRaw == true || isDeletedRaw?.toString()?.trim()?.equals("true", ignoreCase = true) == true
        val status = (map["status"] ?: "ACTIVE").toString().trim().uppercase(Locale.ROOT)
        return isDeleted || status == "DELETED"
    }

    fun cleanSlug(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().lowercase(Locale.ROOT)
            .replace("&", "and")
            .replace(NON_ALPHANUM_REGEX, "_")
            .replace(MULTI_UNDERSCORE_REGEX, "_")
            .trim('_')
    }

    fun slugify(raw: String?): String = cleanSlug(raw)

    fun normalizeFormatSlug(raw: String?): String = normalizeLeafFolderSlug(raw.orEmpty())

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

    val GENERIC_LEAF_OR_FORMAT_SLUGS = setOf(
        "mock_test", "mock_tests", "mocks", "full_mock", "full_mock_test", "full_mock_tests",
        "mock", "test_series", "full_test", "full_tests", "live_mock", "live_test",
        "pyq", "pyqs", "previous_year", "previous_year_paper", "previous_year_papers",
        "previous_year_question", "previous_year_questions", "previous_years",
        "old_paper", "old_papers", "solved_paper", "solved_papers", "pyq_set", "pyq_sets",
        "practice_test", "practice_tests", "short_practice_set", "short_practice_sets",
        "practice_sets", "practice_set", "practice", "short_test", "short_tests",
        "study_note", "study_notes", "notes", "study_material",
        "math", "mathematics", "english", "hindi", "reasoning", "gk_gs", "gk", "gs",
        "general_science", "general_knowledge", "ca", "current_affairs", "punjabi", "computer"
    )

    fun isGenericLeafOrFormatSlug(slug: String?): Boolean {
        if (slug.isNullOrBlank()) return false
        val clean = cleanSlug(slug)
        return clean in GENERIC_LEAF_OR_FORMAT_SLUGS || isFormatBoxSlug(clean)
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
     * Strips section/container segments (`Competitive`, `Government & Competitive Exams`,
     * `Subject Wise Study Matrix`, `Sub Exam`, etc.) regardless of order and returns
     * the clean deduplicated list of meaningful folder segments. Returns `emptyList()` if the path
     * consists solely of section container segments.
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
            .filterNot { isSectionContainerSegment(it) }

        val deduplicated = ArrayList<String>(rawSegments.size)
        val seenNormSlugs = HashSet<String>()
        for (seg in rawSegments) {
            val norm = normalizeLeafFolderSlug(cleanSlug(seg))
            if (norm.isNotEmpty() && seenNormSlugs.add(norm)) {
                deduplicated.add(seg)
            }
        }
        return deduplicated
    }

    /**
     * Canonicalizes a folder path so that:
     * - "Competitive / Government & Competitive Exams / SSC / CGL"
     * - "Government & Competitive Exams / Competitive / SSC / CGL"
     * - "Government & Competitive Exams / SSC / CGL"
     * - "SSC / CGL"
     * produce the exact same canonical key, while preserving every meaningful folder depth level.
     */
    fun canonicalizeFolderPath(rawPath: String?): String {
        val meaningful = extractMeaningfulSegments(rawPath)
        if (meaningful.isEmpty()) return ""
        return meaningful.mapIndexed { idx, seg ->
            val s = cleanSlug(seg)
            if (idx >= 1) {
                normalizeLeafFolderSlug(s)
            } else {
                s
            }
        }.filter { it.isNotEmpty() }.joinToString("/")
    }

    /**
     * Strict folder path match: returns true ONLY if both paths refer to the exact same folder
     * at the exact same depth (comparing normalized segments after the root section name).
     */
    fun pathsMatch(pathA: String?, pathB: String?): Boolean {
        if (pathA.isNullOrBlank() || pathB.isNullOrBlank()) return false
        val segsA = extractMeaningfulSegments(pathA).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        val segsB = extractMeaningfulSegments(pathB).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        if (segsA.isEmpty() || segsB.isEmpty() || segsA.size != segsB.size) return false

        for (i in segsA.indices) {
            val a = if (i >= 1) normalizeLeafFolderSlug(segsA[i]) else segsA[i]
            val b = if (i >= 1) normalizeLeafFolderSlug(segsB[i]) else segsB[i]
            if (a != b) return false
        }
        return true
    }

    /**
     * Checks whether `testPath` is inside `folderPath` (either exact match or a descendant subfolder)
     * by comparing normalized meaningful segments after the root section name.
     */
    fun isPathInsideOrEqualFolder(testPath: String?, folderPath: String?): Boolean {
        if (testPath.isNullOrBlank() || folderPath.isNullOrBlank()) return false
        val testSegs = extractMeaningfulSegments(testPath).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        val folderSegs = extractMeaningfulSegments(folderPath).map { cleanSlug(it) }.filter { it.isNotEmpty() }
        if (testSegs.isEmpty() || folderSegs.isEmpty() || testSegs.size < folderSegs.size) return false

        for (i in folderSegs.indices) {
            val a = if (i >= 1) normalizeLeafFolderSlug(testSegs[i]) else testSegs[i]
            val b = if (i >= 1) normalizeLeafFolderSlug(folderSegs[i]) else folderSegs[i]
            if (a != b) return false
        }
        return true
    }

    /**
     * Extracts `(sectionType, displayMeaningfulSegments)` from an approved test document so that
     * Source D can reconstruct any missing ancestor or leaf folders in the UI folder tree.
     */
    fun extractDisplayFolderSegmentsFromTestDoc(doc: DocumentSnapshot): Pair<String, List<String>> {
        val textPathFields = listOf(
            doc.getString("fullFolderPath"),
            doc.getString("displayPath"),
            doc.getString("folderPath"),
            doc.getString("cleanFolderPath"),
            doc.getString("shortFolderPath"),
            doc.getString("targetFolderPath"),
            doc.getString("fullPath"),
            doc.getString("targetPath"),
            doc.getString("path"),
            doc.getString("targetFolder")
        )

        val candidateDisplayLists = mutableListOf<List<String>>()
        for (raw in textPathFields) {
            val segs = extractMeaningfulSegments(raw)
            if (segs.isNotEmpty()) candidateDisplayLists.add(segs)
        }

        val pathSegsList = (doc.get("pathSegments") as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.let { extractMeaningfulSegments(it.joinToString("/")) }
            .orEmpty()
        if (pathSegsList.isNotEmpty()) candidateDisplayLists.add(pathSegsList)

        val fsPathFields = listOf(
            doc.getString("folderFirestorePath"),
            doc.getString("firestorePath"),
            doc.getString("categoryFirestorePath")
        )
        for (fp in fsPathFields) {
            val fsSlugs = extractHierarchySlugsFromFirestorePath(fp)
            if (fsSlugs.isNotEmpty()) {
                val displayFromFs = fsSlugs.map { slug ->
                    when (normalizeLeafFolderSlug(slug)) {
                        "mock_tests" -> "Mock Test"
                        "practice_tests" -> "Short Practice Set"
                        "pyq" -> "PYQ"
                        "study_notes" -> "Study Notes"
                        else -> slug.replace("_", " ").uppercase(Locale.ROOT)
                    }
                }
                candidateDisplayLists.add(displayFromFs)
            }
        }

        val examField = (
            doc.getString("examName")
                ?: doc.getString("exam")
                ?: doc.getString("mainExam")
                ?: doc.getString("rootExam")
                ?: doc.getString("category")?.takeIf { !isSectionContainerSegment(it) && !isFormatBoxSlug(it) }
                ?: doc.getString("subjectName")
                ?: doc.getString("subject")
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
        val subSeriesField = (
            doc.getString("subSeries")
                ?: ""
            ).trim()

        val comboDisplay = mutableListOf<String>()
        val comboSeenSlugs = HashSet<String>()
        fun addUniqueSegment(seg: String) {
            val trimmed = seg.trim()
            if (trimmed.isBlank() || isSectionContainerSegment(trimmed)) return
            val norm = normalizeLeafFolderSlug(cleanSlug(trimmed))
            if (norm.isNotEmpty() && comboSeenSlugs.add(norm)) {
                comboDisplay.add(trimmed)
            }
        }
        addUniqueSegment(examField)
        addUniqueSegment(subExamField)
        addUniqueSegment(folderTypeField)
        addUniqueSegment(subSeriesField)

        if (comboDisplay.isNotEmpty()) {
            candidateDisplayLists.add(comboDisplay)
        }

        val bestSegments = (candidateDisplayLists.maxByOrNull { list ->
            val hasNonFormatRoot = list.isNotEmpty() && normalizeLeafFolderSlug(cleanSlug(list.first())) !in FORMAT_SLUGS
            val hasFormatAny = list.any { normalizeLeafFolderSlug(cleanSlug(it)) in FORMAT_SLUGS }
            list.size * 10 + (if (hasNonFormatRoot) 15 else 0) + (if (hasFormatAny) 5 else 0)
        } ?: emptyList()).toMutableList()

        // If the chosen path starts with a format folder (e.g. "Short Practice Set / GK_GS"), prepend the root exam!
        if (bestSegments.isNotEmpty() &&
            normalizeLeafFolderSlug(cleanSlug(bestSegments.first())) in FORMAT_SLUGS &&
            examField.isNotBlank() &&
            !isSectionContainerSegment(examField) &&
            !isFormatBoxSlug(examField)
        ) {
            bestSegments.add(0, examField)
        }

        // Ensure a format subfolder (Mock Test, PYQ, Short Practice Set, Study Notes) is present ONLY if none exists anywhere in the path
        if (bestSegments.isNotEmpty() && bestSegments.none { normalizeLeafFolderSlug(cleanSlug(it)) in FORMAT_SLUGS }) {
            val resolvedFormat = resolveTestFormatSlug(doc, includeTitleAndTypeFallback = true) ?: "mock_tests"
            val formatLabel = when (resolvedFormat) {
                "pyq" -> "PYQ"
                "practice_tests" -> "Short Practice Set"
                "study_notes" -> "Study Notes"
                else -> "Mock Test"
            }
            bestSegments.add(formatLabel)
        }

        val rootExamSlug = bestSegments.firstOrNull()?.let { cleanSlug(it) }.orEmpty()
        if (isKnownCompetitiveExamSlug(rootExamSlug)) {
            return "GOVERNMENT_COMPETITIVE" to bestSegments
        }

        // Note: Do NOT read doc.getString("section") here because "section" on a test document
        // often stores question section names like "All Subjects" or "General Subjects".
        val sectionHints = listOf(
            doc.getString("sectionType"),
            doc.getString("categoryId"),
            doc.getString("category_id"),
            doc.getString("category"),
            doc.getString("rootCategory"),
            doc.getString("fullFolderPath"),
            doc.getString("displayPath"),
            doc.getString("folderPath"),
            doc.getString("folderFirestorePath"),
            doc.getString("firestorePath")
        )
        val isExplicitCompetitive = sectionHints.any { h ->
            !h.isNullOrBlank() && (
                h.contains("govt_exams", ignoreCase = true) ||
                h.contains("government_competitive", ignoreCase = true) ||
                h.contains("government & competitive", ignoreCase = true)
            )
        }
        val isSubject = !isExplicitCompetitive && sectionHints.any { h ->
            !h.isNullOrBlank() && (
                h.contains("subject_study", ignoreCase = true) ||
                h.contains("subject_wise", ignoreCase = true) ||
                h.equals("SUBJECT_WISE", ignoreCase = true) ||
                h.contains("Subject Wise Study", ignoreCase = true)
            )
        }
        val secType = if (isSubject) "SUBJECT_WISE" else "GOVERNMENT_COMPETITIVE"
        return secType to bestSegments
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
                            candidates.add("$prefix/$s0/subExams/$s1/folderTypes/${slugs[2]}/subSeries/$leaf")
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
            "exams", "exam", "subjects", "subject", "subexams", "sub_exams", "subexam", "sub_exam",
            "foldertypes", "folder_types", "foldertype", "folder_type",
            "subseries", "sub_series", "folders", "folder", "subfolders", "sub_folders", "subfolder", "sub_folder",
            "levels", "level", "topics", "app_directory"
        )
        val extracted = mutableListOf<String>()
        val seenNorm = HashSet<String>()
        for (part in parts) {
            val slug = cleanSlug(part)
            val norm = normalizeLeafFolderSlug(slug)
            if (slug.isNotEmpty() && slug !in containerKeywords && !isSectionContainerSegment(slug) && seenNorm.add(norm)) {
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
            doc.getString("displayPath"),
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
     * 1) `fullFolderPath`, `displayPath`, `shortFolderPath`, `cleanFolderPath`, `folderPath`, `targetFolderPath`
     * 2) `folderFirestorePath`, `firestorePath`
     * 3) `categoryId` + `examName` + `subExam` + `folderType` + `subSeries`
     */
    fun buildEffectiveTestHierarchySlugs(
        doc: DocumentSnapshot,
        attachFormatWhenAvailable: Boolean = true,
        knownSubfolderSlugs: Set<String> = emptySet()
    ): List<String> {
        val candidateLists = mutableListOf<List<String>>()

        val textPathFields = listOf(
            doc.getString("fullFolderPath"),
            doc.getString("displayPath"),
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
            ?.let { extractMeaningfulSegments(it.joinToString("/")) }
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

        // Also check parentPath / parentFolderPath + targetFolderName / folderName
        val rawParentPath = (
            doc.getString("parentPath")
                ?: doc.getString("parentFolderPath")
                ?: doc.getString("parentDisplayPath")
                ?: doc.getString("parentFolder")
                ?: ""
            ).trim()
        val rawLeafFolderName = (
            doc.getString("targetFolderName")
                ?: doc.getString("folderName")
                ?: doc.getString("folderType")
                ?: ""
            ).trim()
        if (rawParentPath.isNotBlank()) {
            val parentSegs = extractMeaningfulSegments(rawParentPath).map { cleanSlug(it) }.filter { it.isNotEmpty() }.toMutableList()
            val leafSlug = cleanSlug(rawLeafFolderName)
            if (leafSlug.isNotEmpty() && !isSectionContainerSegment(leafSlug)) {
                val normLeaf = normalizeLeafFolderSlug(leafSlug)
                val alreadyInParent = parentSegs.any { it == leafSlug || normalizeLeafFolderSlug(it) == normLeaf }
                if (!alreadyInParent) {
                    parentSegs.add(normLeaf)
                }
            }
            if (parentSegs.isNotEmpty()) {
                candidateLists.add(parentSegs)
            }
        }

        // Also build candidate from categoryId + examName + subExam + folderType + subSeries
        val examField = (
            doc.getString("examName")
                ?: doc.getString("exam")
                ?: doc.getString("mainExam")
                ?: doc.getString("rootExam")
                ?: doc.getString("category")?.takeIf { !isSectionContainerSegment(it) && !isFormatBoxSlug(it) }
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
        val subSeriesField = (
            doc.getString("subSeries")
                ?: ""
            ).trim()

        val comboSlugs = mutableListOf<String>()
        val comboSeen = HashSet<String>()
        val examSlug = cleanSlug(examField)
        if (examSlug.isNotEmpty() && !isSectionContainerSegment(examSlug)) {
            comboSeen.add(normalizeLeafFolderSlug(examSlug))
            comboSlugs.add(examSlug)
        }
        val subExamSlug = cleanSlug(subExamField)
        if (subExamSlug.isNotEmpty() &&
            !isSectionContainerSegment(subExamSlug) &&
            comboSeen.add(normalizeLeafFolderSlug(subExamSlug))
        ) {
            comboSlugs.add(subExamSlug)
        }
        val folderTypeSlug = cleanSlug(folderTypeField)
        if (folderTypeSlug.isNotEmpty() &&
            !isSectionContainerSegment(folderTypeSlug) &&
            comboSeen.add(normalizeLeafFolderSlug(folderTypeSlug))
        ) {
            comboSlugs.add(normalizeLeafFolderSlug(folderTypeSlug))
        }
        val subSeriesSlug = cleanSlug(subSeriesField)
        if (subSeriesSlug.isNotEmpty() &&
            !isSectionContainerSegment(subSeriesSlug) &&
            comboSeen.add(normalizeLeafFolderSlug(subSeriesSlug))
        ) {
            comboSlugs.add(subSeriesSlug)
        }
        if (comboSlugs.isNotEmpty()) {
            candidateLists.add(comboSlugs)
        }

        // Choose the deepest (most specific) path segment list, strongly preferring paths that include a non-format root exam
        val result = candidateLists.maxByOrNull { list ->
            val hasNonFormatRoot = list.isNotEmpty() && normalizeLeafFolderSlug(list.first()) !in FORMAT_SLUGS
            val hasFormatAny = list.any { normalizeLeafFolderSlug(it) in FORMAT_SLUGS }
            list.size * 10 + (if (hasNonFormatRoot) 15 else 0) + (if (hasFormatAny) 5 else 0)
        }?.toMutableList() ?: mutableListOf()

        // If no path field was found or if the path starts with a format slug (e.g. ["short_practice_set", "gk_gs"]), prepend the exam/subject name
        val fallbackExamOrSubj = examSlug.ifEmpty {
            cleanSlug(doc.getString("subject"))
        }

        if (result.isEmpty() && fallbackExamOrSubj.isNotEmpty() && !isSectionContainerSegment(fallbackExamOrSubj) && !isFormatBoxSlug(fallbackExamOrSubj)) {
            result.add(fallbackExamOrSubj)
        } else if (result.isNotEmpty() &&
            normalizeLeafFolderSlug(result[0]) in FORMAT_SLUGS &&
            fallbackExamOrSubj.isNotEmpty() &&
            !isSectionContainerSegment(fallbackExamOrSubj) &&
            !isFormatBoxSlug(fallbackExamOrSubj)
        ) {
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

        // Normalize all segments after the root exam segment
        for (i in 1 until result.size) {
            result[i] = normalizeLeafFolderSlug(result[i])
        }
        if (result.size == 1) {
            result[0] = normalizeLeafFolderSlug(result[0])
        }

        // Attach format slug when available ONLY if no format slug is already present anywhere in the hierarchy
        if (attachFormatWhenAvailable && result.none { normalizeLeafFolderSlug(it) in FORMAT_SLUGS }) {
            val formatSlug = resolveTestFormatSlug(doc, includeTitleAndTypeFallback = true) ?: "mock_tests"
            result.add(formatSlug)
        }

        return result
    }

    /**
     * Strictly determines whether an approved test document belongs to the
     * currently opened folder using:
     * 1) `folderId` or `folderFirestorePath`
     * 2) Normalized `folderPath` / `fullFolderPath` / `cleanFolderPath` / `displayPath` / `shortFolderPath`
     * 3) Reconstructed hierarchy slugs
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
        for (i in 1 until targetSegments.size) {
            targetSegments[i] = normalizeLeafFolderSlug(targetSegments[i])
        }

        val targetRootSlug = targetSegments.first()
        val targetIsFormatBox = targetSegments.last() in FORMAT_SLUGS
        val normalizedChildSlugs = childFolderNames
            .map { normalizeLeafFolderSlug(cleanSlug(it)) }
            .filter { it.isNotEmpty() }
            .toSet()
        val knownSubfolders = (normalizedChildSlugs + targetSegments).toSet()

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

        // Strictly verify that the root exam/subject (segment 0, e.g. "police" vs "ssc" vs "psssb") matches!
        val testRootSlug = slugsWithFormat.firstOrNull() ?: slugsWithoutFormat.firstOrNull() ?: ""
        if (testRootSlug.isEmpty() || testRootSlug in FORMAT_SLUGS || testRootSlug != targetRootSlug) {
            return false
        }

        // Helper: checks if the test actually belongs to a deeper child folder that exists under this folder
        fun belongsToExistingChildFolder(): Boolean {
            if (normalizedChildSlugs.isEmpty()) return false
            if (slugsWithoutFormat.size > targetSegments.size &&
                slugsWithoutFormat.subList(0, targetSegments.size) == targetSegments
            ) {
                val nextChild = normalizeLeafFolderSlug(slugsWithoutFormat[targetSegments.size])
                if (nextChild in normalizedChildSlugs) return true
            }
            if (slugsWithFormat.size > targetSegments.size &&
                slugsWithFormat.subList(0, targetSegments.size) == targetSegments
            ) {
                val nextChild = normalizeLeafFolderSlug(slugsWithFormat[targetSegments.size])
                if (nextChild in normalizedChildSlugs) return true
            }
            return false
        }

        // Direct check 1: `folderFirestorePath` / `firestorePath` (always contains the full exam/subject hierarchy)
        val docFsPath = normalizeFirestorePath(
            doc.getString("folderFirestorePath") ?: doc.getString("firestorePath")
        ).lowercase(Locale.ROOT)
        if (docFsPath.isNotBlank() && candidateFirestorePaths.any { it.lowercase(Locale.ROOT) == docFsPath }) {
            if (!belongsToExistingChildFolder()) {
                return true
            }
        }

        // Direct check 2: Check all full path strings on the document directly via `pathsMatch`
        val rawDocPaths = listOfNotNull(
            doc.getString("folderPath"),
            doc.getString("fullFolderPath"),
            doc.getString("cleanFolderPath"),
            doc.getString("displayPath"),
            doc.getString("shortFolderPath"),
            doc.getString("targetFolderPath"),
            doc.getString("fullPath"),
            doc.getString("path")
        )
        for (rawDocPath in rawDocPaths) {
            val docMeaningful = extractMeaningfulSegments(rawDocPath)
            if (docMeaningful.size == targetSegments.size && pathsMatch(rawDocPath, targetFullPath)) {
                if (!belongsToExistingChildFolder()) {
                    return true
                }
            }
        }

        // Direct check 3: Compound exam-scoped `folderId` match (must start with targetRootSlug)
        val docFolderId = (doc.getString("folderId") ?: doc.getString("targetFolderId") ?: "").trim()
        if (docFolderId.isNotBlank()) {
            val cleanDocFolderId = cleanSlug(docFolderId)
            val isBareFormatId = isFormatBoxSlug(cleanDocFolderId)
            val isExamScopedId = cleanDocFolderId.startsWith("${targetRootSlug}_")
            if (!isBareFormatId && isExamScopedId) {
                if (targetFolderId.isNotBlank() && docFolderId.equals(targetFolderId, ignoreCase = true)) {
                    if (!belongsToExistingChildFolder()) {
                        return true
                    }
                }
                val targetCanonSlug = canonicalizeFolderPath(targetFullPath).replace("/", "_")
                if (targetCanonSlug.isNotBlank() && cleanDocFolderId == targetCanonSlug) {
                    if (!belongsToExistingChildFolder()) {
                        return true
                    }
                }
            }
        }

        if (belongsToExistingChildFolder()) {
            return false
        }

        // Case 1: The user is inside one of the 4 Format Boxes (e.g. "Competitive / SSC / Short Practice Set" or "Competitive / Police / Mock Test")
        if (targetIsFormatBox) {
            if (slugsWithFormat == targetSegments || slugsWithoutFormat == targetSegments) {
                return true
            }
            if (targetSegments.size >= 3 &&
                slugsWithFormat.size == 2 &&
                slugsWithFormat.first() == targetSegments.first() &&
                normalizeLeafFolderSlug(slugsWithFormat.last()) == targetSegments.last()
            ) {
                return true
            }
            return false
        }

        // Case 2: The user is viewing a parent or nested subject folder (e.g. "Competitive / SSC / Short Practice Set / GK_GS")
        if (slugsWithFormat.size > targetSegments.size &&
            slugsWithFormat.subList(0, targetSegments.size) == targetSegments
        ) {
            val nextChildSlug = normalizeLeafFolderSlug(slugsWithFormat[targetSegments.size])
            if (nextChildSlug in normalizedChildSlugs) {
                return false
            }
        }

        val matchesWithoutFormat = slugsWithoutFormat == targetSegments ||
            slugsWithFormat == targetSegments ||
            (slugsWithoutFormat.size == targetSegments.size + 1 &&
                slugsWithoutFormat.subList(0, targetSegments.size) == targetSegments &&
                normalizeLeafFolderSlug(slugsWithoutFormat.last()) in FORMAT_SLUGS &&
                normalizeLeafFolderSlug(slugsWithoutFormat.last()) !in normalizedChildSlugs)

        return matchesWithoutFormat
    }

    /**
     * Deduplicates tests STRICTLY by unique document ID (`id` and cross-referenced `alternateIds`
     * like `documentId` / `submissionId` / `testId`), NEVER by `folderPath`, `examName`, `subExam`, or `title`.
     * This ensures all 10–50 distinct uploaded tests in the same folder are displayed together.
     */
    fun deduplicateTests(tests: List<TestItem>, fallbackFolderPath: String = ""): List<TestItem> {
        if (tests.isEmpty()) return tests
        val indexById = HashMap<String, Int>()
        val result = ArrayList<TestItem>(tests.size)

        // First collect all explicit demoTestIds across all test docs in this folder
        val folderDemoTestIdsLower = tests.flatMap { it.demoTestIds }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .toSet()

        for (test in tests) {
            val primaryId = test.id.trim().lowercase(Locale.ROOT)
            val existingIdx = if (primaryId.isNotEmpty()) indexById[primaryId] else null
            if (existingIdx != null) {
                val existing = result[existingIdx]
                val isMarkedDemo = test.isDemo || test.isFreeDemo || existing.isDemo || existing.isFreeDemo ||
                    (primaryId in folderDemoTestIdsLower) ||
                    test.alternateIds.any { it.trim().lowercase(Locale.ROOT) in folderDemoTestIdsLower } ||
                    existing.alternateIds.any { it.trim().lowercase(Locale.ROOT) in folderDemoTestIdsLower }

                val rawMergedPaymentMode = test.paymentMode.ifBlank { existing.paymentMode }
                val rawMergedPrice = if (isMarkedDemo) 0 else if (test.price > 0) test.price else existing.price
                val rawMergedDiamondPrice = if (isMarkedDemo) 0 else if (test.diamondPrice > 0) test.diamondPrice else existing.diamondPrice
                val rawMergedBundlePrice = if (isMarkedDemo) 0 else if (test.bundlePrice > 0) test.bundlePrice else if (existing.bundlePrice > 0) existing.bundlePrice else rawMergedPrice
                val rawMergedBundleDiamondPrice = if (isMarkedDemo) 0 else if (test.bundleDiamondPrice > 0) test.bundleDiamondPrice else if (existing.bundleDiamondPrice > 0) existing.bundleDiamondPrice else rawMergedDiamondPrice

                val mergedMode = resolvePaymentMode(
                    rawPaymentMode = rawMergedPaymentMode,
                    allowCash = if (test.paymentMode.isNotBlank()) test.allowCash else existing.allowCash,
                    allowDiamonds = if (test.paymentMode.isNotBlank()) test.allowDiamonds else existing.allowDiamonds,
                    priceInr = rawMergedBundlePrice,
                    diamondPrice = rawMergedBundleDiamondPrice
                )
                val mergedAllowCash = mergedMode != "DIAMOND_ONLY"
                val mergedAllowDiamonds = mergedMode != "CASH_ONLY"

                val mergedPrice = if (!mergedAllowCash) 0 else rawMergedPrice
                val mergedDiamondPrice = if (!mergedAllowDiamonds) 0 else rawMergedDiamondPrice
                val mergedBundlePrice = if (!mergedAllowCash) 0 else rawMergedBundlePrice
                val mergedBundleDiamondPrice = if (!mergedAllowDiamonds) 0 else rawMergedBundleDiamondPrice
                val mergedLocked = if (isMarkedDemo) false else (existing.isLocked || test.isLocked)
                val mergedPaid = if (isMarkedDemo) false else (existing.isPaid || test.isPaid)
                val mergedBundleIds = (existing.bundleTestIds + test.bundleTestIds).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                val mergedDemoIds = (existing.demoTestIds + test.demoTestIds).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                val mergedAltIds = (existing.alternateIds + test.alternateIds).map { it.trim() }.filter { it.isNotBlank() }.distinct()

                result[existingIdx] = existing.copy(
                    isLocked = mergedLocked,
                    isPaid = mergedPaid,
                    price = mergedPrice,
                    diamondPrice = mergedDiamondPrice,
                    isDemo = isMarkedDemo,
                    isFreeDemo = isMarkedDemo,
                    isBatchBundle = existing.isBatchBundle || test.isBatchBundle,
                    bundlePrice = mergedBundlePrice,
                    bundleDiamondPrice = mergedBundleDiamondPrice,
                    bundleFolderId = existing.bundleFolderId.ifBlank { test.bundleFolderId },
                    bundleFolderPath = existing.bundleFolderPath.ifBlank { test.bundleFolderPath }.ifBlank { fallbackFolderPath },
                    bundleTestIds = mergedBundleIds,
                    demoTestIds = mergedDemoIds,
                    alternateIds = mergedAltIds,
                    paymentMode = if (isMarkedDemo) "" else mergedMode,
                    allowCash = mergedAllowCash,
                    allowDiamonds = mergedAllowDiamonds
                )
                continue
            }
            if (primaryId.isNotEmpty()) {
                indexById[primaryId] = result.size
            }
            result.add(test)
        }

        // Propagate folder-wide bundleTestIds and demoTestIds across all tests in the same folder batch
        // so that buying ANY locked test in the batch unlocks ALL locked tests in the batch together!
        val allLockedIdsInFolder = result.filter { it.isLocked && !it.isDemo && !it.isFreeDemo }
            .flatMap { listOf(it.id) + it.alternateIds }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val allExplicitBundleIds = result.flatMap { it.bundleTestIds }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val combinedBatchIds = (allExplicitBundleIds + allLockedIdsInFolder).distinct()
        val allDemoIds = (result.flatMap { it.demoTestIds } + result.filter { it.isDemo || it.isFreeDemo || !it.isLocked }.map { it.id })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val allDemoIdsLower = allDemoIds.map { it.lowercase(Locale.ROOT) }.toSet()

        val sharedBatchPrice = result.firstOrNull { it.bundlePrice > 0 }?.bundlePrice
            ?: result.firstOrNull { it.price > 0 }?.price
            ?: 0
        val sharedBatchDiamondPrice = result.firstOrNull { it.bundleDiamondPrice > 0 }?.bundleDiamondPrice
            ?: result.firstOrNull { it.diamondPrice > 0 }?.diamondPrice
            ?: 0
        val sharedPaymentMode = result.firstOrNull { !it.isDemo && !it.isFreeDemo && it.paymentMode.isNotBlank() }?.paymentMode.orEmpty()
        val sharedBundleFolderId = result.firstOrNull { it.bundleFolderId.isNotBlank() }?.bundleFolderId
            ?: result.firstOrNull { it.folderId.isNotBlank() }?.folderId
            ?: ""
        val sharedBundleFolderPath = result.firstOrNull { it.bundleFolderPath.isNotBlank() }?.bundleFolderPath
            ?: fallbackFolderPath

        return result.map { item ->
            val isExplicitlyInDemoList = item.id.trim().lowercase(Locale.ROOT) in allDemoIdsLower ||
                item.alternateIds.any { it.trim().lowercase(Locale.ROOT) in allDemoIdsLower }
            if (item.isDemo || item.isFreeDemo || !item.isLocked || isExplicitlyInDemoList) {
                item.copy(
                    isLocked = false,
                    isPaid = false,
                    isDemo = true,
                    isFreeDemo = true,
                    price = 0,
                    diamondPrice = 0,
                    demoTestIds = allDemoIds,
                    bundleTestIds = combinedBatchIds,
                    bundleFolderId = item.bundleFolderId.ifBlank { sharedBundleFolderId },
                    bundleFolderPath = item.bundleFolderPath.ifBlank { sharedBundleFolderPath }
                )
            } else {
                val rawEffPrice = if (item.price > 0) item.price else sharedBatchPrice
                val rawEffDiamondPrice = if (item.diamondPrice > 0) item.diamondPrice else sharedBatchDiamondPrice
                val effMode = resolvePaymentMode(
                    rawPaymentMode = item.paymentMode.ifBlank { sharedPaymentMode },
                    allowCash = item.allowCash,
                    allowDiamonds = item.allowDiamonds,
                    priceInr = rawEffPrice,
                    diamondPrice = rawEffDiamondPrice
                )
                val effAllowCash = effMode != "DIAMOND_ONLY"
                val effAllowDiamonds = effMode != "CASH_ONLY"
                val effPrice = if (!effAllowCash) 0 else rawEffPrice
                val effDiamondPrice = if (!effAllowDiamonds) 0 else rawEffDiamondPrice
                val effBundlePrice = if (!effAllowCash) 0 else if (item.bundlePrice > 0) item.bundlePrice else effPrice
                val effBundleDiamondPrice = if (!effAllowDiamonds) 0 else if (item.bundleDiamondPrice > 0) item.bundleDiamondPrice else effDiamondPrice
                item.copy(
                    isBatchBundle = item.isBatchBundle || combinedBatchIds.size > 1 || allDemoIds.isNotEmpty(),
                    price = effPrice,
                    diamondPrice = effDiamondPrice,
                    bundlePrice = effBundlePrice,
                    bundleDiamondPrice = effBundleDiamondPrice,
                    bundleFolderId = item.bundleFolderId.ifBlank { sharedBundleFolderId },
                    bundleFolderPath = item.bundleFolderPath.ifBlank { sharedBundleFolderPath },
                    bundleTestIds = (item.bundleTestIds + combinedBatchIds).distinct(),
                    demoTestIds = allDemoIds,
                    paymentMode = effMode,
                    allowCash = effAllowCash,
                    allowDiamonds = effAllowDiamonds
                )
            }
        }
    }

    /**
     * Retrieves approved tests that belong to the specified folder strictly from the
     * local memory/encrypted cache. Consumes 0 Firestore reads!
     */
    /**
     * Synchronously computes the approved tests for [fullPath] from in-memory documents / cached items
     * so the UI can display tests on the very first frame without any loading flicker.
     */
    fun getApprovedTestsForFullPathImmediate(
        fullPath: String,
        examName: String,
        subExamName: String,
        firestorePath: String = "",
        folderId: String = "",
        sectionType: String = "",
        childFolderNames: Collection<String> = emptyList()
    ): List<TestItem> {
        val normTargetPath = normalizeFullPath(fullPath)
        if (normTargetPath.isBlank()) return emptyList()

        val cacheKey = buildString(128) {
            append(normTargetPath).append('|')
            append(firestorePath.trim()).append('|')
            append(folderId.trim()).append('|')
            append(sectionType.trim()).append('|')
            append(childFolderNames.joinToString(",")).append('|')
            append(liveDeletedRegistryIds.size).append('|')
            append(liveDeletedCanonPaths.size)
        }
        val currentItems = _cachedApprovedTestItems.value
        val currentDocs = inMemoryTestDocs
        if (currentItems.isNotEmpty() || currentDocs.isEmpty()) {
            folderQueryCache[cacheKey]?.let { return it }
        }

        val candidateFirestorePaths = buildCandidateFirestorePaths(
            fullPath = normTargetPath,
            sectionType = sectionType,
            explicitFirestorePath = firestorePath
        )

        val matchingTests = mutableListOf<TestItem>()

        if (currentItems.isNotEmpty()) {
            for (item in currentItems) {
                val tid = item.id.trim()
                if (tid.isNotBlank() && (tid in liveDeletedRegistryIds || tid.lowercase(Locale.ROOT) in liveDeletedRegistryIds)) continue
                val fPath = item.folderPath.trim()
                if (fPath.isNotBlank()) {
                    val c = canonicalizeFolderPath(fPath)
                    if (c.isNotBlank() && liveDeletedCanonPaths.any { c == it || c.startsWith("$it/") }) continue
                }
                if (doesCachedTestBelongToFolder(
                        item = item,
                        targetFullPath = normTargetPath,
                        candidateFirestorePaths = candidateFirestorePaths,
                        targetFolderId = folderId,
                        childFolderNames = childFolderNames
                    )
                ) {
                    matchingTests.add(item)
                }
            }
        } else if (currentDocs.isNotEmpty()) {
            for (doc in currentDocs) {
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
        }

        val deduplicated = deduplicateTests(matchingTests, normTargetPath)
        val sortedResult = deduplicated.sortedWith { a, b ->
            if (a.testNumber > 0 && b.testNumber > 0 && a.testNumber != b.testNumber) {
                a.testNumber.compareTo(b.testNumber)
            } else if (a.createdAtMillis != b.createdAtMillis) {
                b.createdAtMillis.compareTo(a.createdAtMillis)
            } else {
                a.title.lowercase(Locale.ROOT).compareTo(b.title.lowercase(Locale.ROOT))
            }
        }
        if (currentItems.isNotEmpty() || currentDocs.isEmpty()) {
            folderQueryCache[cacheKey] = sortedResult
        }
        return sortedResult
    }

    /**
     * Performs a targeted on-demand background query against Firestore `Source.SERVER` for the
     * specified folder path / exam name / category, merges newly discovered approved tests into
     * `inMemoryTestDocs` and `_cachedApprovedTestItems`, and returns the updated folder test list.
     */
    fun refreshFolderTestsFromServer(
        db: FirebaseFirestore,
        fullPath: String,
        examName: String,
        subExamName: String,
        firestorePath: String = "",
        folderId: String = "",
        sectionType: String = "",
        childFolderNames: Collection<String> = emptyList(),
        onComplete: (List<TestItem>) -> Unit = {}
    ) {
        val normTargetPath = normalizeFullPath(fullPath)
        if (normTargetPath.isBlank()) {
            onComplete(emptyList())
            return
        }
        if (LocalModeConfig.OFFLINE_CATALOG_ONLY) {
            return
        }
        serviceScope.launch(Dispatchers.IO) {
            try {
                val tasks = mutableListOf<com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot>>()
                val testsCol = db.collection("tests")
                tasks.add(
                    testsCol.whereEqualTo("folderPath", normTargetPath)
                        .whereEqualTo("status", "APPROVED")
                        .get(com.google.firebase.firestore.Source.SERVER)
                )
                if (fullPath.trim().isNotEmpty() && fullPath.trim() != normTargetPath) {
                    tasks.add(
                        testsCol.whereEqualTo("folderPath", fullPath.trim())
                            .whereEqualTo("status", "APPROVED")
                            .get(com.google.firebase.firestore.Source.SERVER)
                    )
                }
                val cleanExam = examName.trim()
                if (cleanExam.isNotEmpty()) {
                    tasks.add(
                        testsCol.whereEqualTo("examName", cleanExam)
                            .whereEqualTo("status", "APPROVED")
                            .get(com.google.firebase.firestore.Source.SERVER)
                    )
                    tasks.add(
                        testsCol.whereEqualTo("category", cleanExam)
                            .whereEqualTo("status", "APPROVED")
                            .get(com.google.firebase.firestore.Source.SERVER)
                    )
                }
                val cleanSubExam = subExamName.trim()
                if (cleanSubExam.isNotEmpty() && !cleanSubExam.equals(cleanExam, ignoreCase = true)) {
                    tasks.add(
                        testsCol.whereEqualTo("subCategory", cleanSubExam)
                            .whereEqualTo("status", "APPROVED")
                            .get(com.google.firebase.firestore.Source.SERVER)
                    )
                }

                com.google.android.gms.tasks.Tasks.whenAllComplete(tasks)
                    .addOnCompleteListener {
                        serviceScope.launch(Dispatchers.Default) {
                            try {
                                val fetchedDocsById = LinkedHashMap<String, DocumentSnapshot>()
                                for (t in tasks) {
                                    if (t.isSuccessful) {
                                        val snap = t.result
                                        if (snap != null) {
                                            for (doc in snap.documents) {
                                                if (isDocApproved(doc)) {
                                                    fetchedDocsById[doc.id] = doc
                                                }
                                            }
                                        }
                                    }
                                }

                                if (fetchedDocsById.isNotEmpty()) {
                                    val mergedDocsMap = LinkedHashMap<String, DocumentSnapshot>()
                                    inMemoryTestDocs.forEach { existing ->
                                        if (isDocApproved(existing)) {
                                            mergedDocsMap[existing.id] = existing
                                        }
                                    }
                                    fetchedDocsById.forEach { (id, doc) ->
                                        mergedDocsMap[id] = doc
                                    }
                                    inMemoryTestDocs = mergedDocsMap.values.toList()

                                    val newlyParsed = fetchedDocsById.values.mapNotNull { doc ->
                                        parseFirestoreTestItem(
                                            doc = doc,
                                            fallbackExamName = cleanExam.ifBlank { "General" },
                                            fallbackSubExamName = cleanSubExam.ifBlank { cleanExam }
                                        )
                                    }
                                    if (newlyParsed.isNotEmpty()) {
                                        val mergedItemsMap = LinkedHashMap<String, TestItem>()
                                        _cachedApprovedTestItems.value.forEach { item ->
                                            mergedItemsMap[item.id] = item
                                        }
                                        newlyParsed.forEach { item ->
                                            mergedItemsMap[item.id] = item
                                        }
                                        updateCachedTests(mergedItemsMap.values.toList())
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed merging targeted folder tests: ${e.message}")
                            }

                            val latestForFolder = getApprovedTestsForFullPathImmediate(
                                fullPath = normTargetPath,
                                examName = examName,
                                subExamName = subExamName,
                                firestorePath = firestorePath,
                                folderId = folderId,
                                sectionType = sectionType,
                                childFolderNames = childFolderNames
                            )
                            withContext(Dispatchers.Main) {
                                onComplete(latestForFolder)
                            }
                        }
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Targeted folder query error: ${e.message}")
                val fallback = getApprovedTestsForFullPathImmediate(
                    fullPath = normTargetPath,
                    examName = examName,
                    subExamName = subExamName,
                    firestorePath = firestorePath,
                    folderId = folderId,
                    sectionType = sectionType,
                    childFolderNames = childFolderNames
                )
                withContext(Dispatchers.Main) {
                    onComplete(fallback)
                }
            }
        }
    }

    /**
     * Retrieves approved tests that belong to the specified folder from the
     * local memory/encrypted cache immediately (0ms) and also performs a targeted
     * background `Source.SERVER` query for the folder so any newly published tests appear seamlessly.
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

        // 1. Emit synchronously if already available in memory/cache (O(1) on repeat visit)
        val immediate = getApprovedTestsForFullPathImmediate(
            fullPath = normTargetPath,
            examName = examName,
            subExamName = subExamName,
            firestorePath = firestorePath,
            folderId = folderId,
            sectionType = sectionType,
            childFolderNames = childFolderNames
        )
        onResult(immediate)

        // 2. Targeted on-demand background folder query ONLY when remote catalog is active
        if (!LocalModeConfig.OFFLINE_CATALOG_ONLY) {
            refreshFolderTestsFromServer(
                db = db,
                fullPath = normTargetPath,
                examName = examName,
                subExamName = subExamName,
                firestorePath = firestorePath,
                folderId = folderId,
                sectionType = sectionType,
                childFolderNames = childFolderNames,
                onComplete = { updatedFromServer ->
                    onResult(updatedFromServer)
                }
            )
        }

        // 3. Observe subsequent in-memory cache updates (skip initial redundant emission)
        val job = serviceScope.launch(Dispatchers.Default) {
            var isFirstEmission = true
            _cachedApprovedTestItems.collect {
                if (isFirstEmission) {
                    isFirstEmission = false
                    return@collect
                }
                val updated = getApprovedTestsForFullPathImmediate(
                    fullPath = normTargetPath,
                    examName = examName,
                    subExamName = subExamName,
                    firestorePath = firestorePath,
                    folderId = folderId,
                    sectionType = sectionType,
                    childFolderNames = childFolderNames
                )
                withContext(Dispatchers.Main) {
                    onResult(updated)
                }
            }
        }

        return ListenerRegistration {
            job.cancel()
        }
    }

    /**
     * Checks if a cached TestItem belongs to the requested folder path/id in memory.
     */
    fun doesCachedTestBelongToFolder(
        item: TestItem,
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
        for (i in 1 until targetSegments.size) {
            targetSegments[i] = normalizeLeafFolderSlug(targetSegments[i])
        }
        val targetRootSlug = targetSegments.first()

        val itemSegments = extractMeaningfulSegments(item.folderPath)
            .map { cleanSlug(it) }
            .filter { it.isNotEmpty() }
            .toMutableList()
        val itemExamSlug = cleanSlug(item.examName)
        if (itemSegments.isNotEmpty() &&
            normalizeLeafFolderSlug(itemSegments.first()) in FORMAT_SLUGS &&
            itemExamSlug.isNotEmpty() &&
            !isSectionContainerSegment(itemExamSlug) &&
            !isFormatBoxSlug(itemExamSlug)
        ) {
            itemSegments.add(0, itemExamSlug)
        }
        for (i in 1 until itemSegments.size) {
            itemSegments[i] = normalizeLeafFolderSlug(itemSegments[i])
        }

        val effectiveItemRootSlug = itemSegments.firstOrNull()?.takeIf { normalizeLeafFolderSlug(it) !in FORMAT_SLUGS }
            ?: itemExamSlug.takeIf { it.isNotEmpty() && !isSectionContainerSegment(it) && !isFormatBoxSlug(it) }
            ?: ""

        // Strict root exam isolation: never allow a test from SSC to match inside Police or PSSSB
        if (effectiveItemRootSlug.isEmpty() || effectiveItemRootSlug != targetRootSlug) {
            return false
        }

        val childSlugs = childFolderNames.map { normalizeLeafFolderSlug(cleanSlug(it)) }.filter { it.isNotEmpty() }.toSet()
        if (itemSegments.size > targetSegments.size && itemSegments.take(targetSegments.size) == targetSegments) {
            val nextChild = normalizeLeafFolderSlug(itemSegments[targetSegments.size])
            if (nextChild.isNotBlank() && nextChild in childSlugs) return false
        }

        val targetCanon = canonicalizeFolderPath(targetFullPath)
        val itemFolderCanon = itemSegments.joinToString("/")
        if (targetCanon.isNotBlank() && itemFolderCanon.isNotBlank() && targetCanon == itemFolderCanon) return true

        if (targetFolderId.isNotBlank() && item.folderId.isNotBlank()) {
            val cleanItemFolderId = cleanSlug(item.folderId)
            if (!isFormatBoxSlug(cleanItemFolderId) &&
                cleanItemFolderId.startsWith("${targetRootSlug}_") &&
                item.folderId.equals(targetFolderId, ignoreCase = true)
            ) {
                return true
            }
        }

        if (item.folderFirestorePath.isNotBlank() && candidateFirestorePaths.any { it.equals(item.folderFirestorePath, ignoreCase = true) }) {
            return true
        }

        if (itemSegments.isNotEmpty()) {
            if (targetSegments == itemSegments) return true
            if (targetSegments.last() in FORMAT_SLUGS &&
                targetSegments.size >= 3 &&
                itemSegments.size == 2 &&
                itemSegments.first() == targetSegments.first() &&
                itemSegments.last() == targetSegments.last()
            ) {
                return true
            }
            if (itemSegments.size > targetSegments.size && itemSegments.take(targetSegments.size) == targetSegments) {
                val nextChild = normalizeLeafFolderSlug(itemSegments[targetSegments.size])
                if (nextChild.isNotBlank() && nextChild in childSlugs) return false
                return true
            }
        }
        return false
    }

    /**
     * Listens in real time to all PAID / LOCKED tests strictly from the local memory/encrypted cache
     * for the "Paid Tests & Courses" section (zero free tests, 0 network reads).
     */
    fun listenAllPaidTests(
        db: FirebaseFirestore,
        onResult: (List<TestItem>) -> Unit
    ): ListenerRegistration {
        fun emitPaidTests(items: List<TestItem>) {
            val paidTests = mutableListOf<TestItem>()
            for (t in items) {
                val tid = t.id.trim()
                if (tid.isNotBlank() && (tid in liveDeletedRegistryIds || tid.lowercase(Locale.ROOT) in liveDeletedRegistryIds)) continue
                if (!t.isFreeDemoTest && t.hasAnyLockPrice) {
                    paidTests.add(t)
                }
            }

            val seenIds = HashSet<String>()
            val deduplicated = ArrayList<TestItem>(paidTests.size)
            val prioritized = paidTests.sortedWith(
                compareByDescending<TestItem> { it.effectivePrice }
                    .thenByDescending { it.effectiveDiamondPrice }
                    .thenByDescending { it.createdAtMillis }
            )
            for (t in prioritized) {
                val keys = (listOf(t.id) + t.alternateIds).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
                if (keys.isEmpty() || keys.any { it in seenIds }) continue
                seenIds.addAll(keys)
                deduplicated.add(t)
            }

            val sorted = deduplicated.sortedWith { a, b ->
                if (a.createdAtMillis != b.createdAtMillis) {
                    b.createdAtMillis.compareTo(a.createdAtMillis)
                } else {
                    a.title.lowercase(Locale.ROOT).compareTo(b.title.lowercase(Locale.ROOT))
                }
            }
            serviceScope.launch(Dispatchers.Main) {
                onResult(sorted)
            }
        }

        // 1. Immediately emit from local encrypted/memory cache with 0 network reads
        emitPaidTests(_cachedApprovedTestItems.value)

        // 2. React to in-memory updates
        val job = serviceScope.launch {
            _cachedApprovedTestItems.collect { updatedList ->
                emitPaidTests(updatedList)
            }
        }

        return ListenerRegistration {
            job.cancel()
        }
    }

    /**
     * Strictly checks whether a test document in `'admin_submissions'` or `'tests'` is APPROVED and NOT deleted:
     * - `isDeleted != true` (and `isActive != false`)
     * - not present in `liveDeletedRegistryIds`
     * - `status` / `approvalStatus` is NEVER `"rejected"`, `"pending"`, or `"DELETED"`
     * - ONLY APPROVED tests pass.
     */
    fun isDocApproved(doc: DocumentSnapshot): Boolean {
        if (!doc.exists()) return false
        val docId = doc.id.trim()
        if (docId.isNotBlank()) {
            if (docId in liveDeletedRegistryIds || docId.lowercase(Locale.ROOT) in liveDeletedRegistryIds) return false
        }
        val altId = (doc.getString("testId") ?: doc.getString("originalDocId") ?: doc.getString("id") ?: "").trim()
        if (altId.isNotBlank()) {
            if (altId in liveDeletedRegistryIds || altId.lowercase(Locale.ROOT) in liveDeletedRegistryIds) return false
        }

        // Check if the test's folder path or any parent folder is deleted
        val rawFolderPath = (doc.getString("folderPath") ?: doc.getString("displayPath") ?: doc.getString("fullPath") ?: "").trim()
        if (rawFolderPath.isNotBlank()) {
            val testCanon = canonicalizeFolderPath(rawFolderPath)
            if (testCanon.isNotBlank()) {
                val segs = testCanon.split("/").map { cleanSlug(it) }.filter { it.isNotBlank() }
                for (s in segs) {
                    if (!isGenericLeafOrFormatSlug(s) && (s in liveDeletedRegistryIds || s.lowercase(Locale.ROOT) in liveDeletedRegistryIds)) {
                        return false
                    }
                }
                for (del in liveDeletedCanonPaths) {
                    if (del.isNotBlank() && (testCanon == del || testCanon.startsWith("$del/"))) {
                        return false
                    }
                }
            }
        }
        val examName = (doc.getString("examName") ?: doc.getString("subExam") ?: doc.getString("category") ?: "").trim()
        if (examName.isNotBlank()) {
            val examSlug = cleanSlug(examName)
            if (examSlug.isNotBlank() && !isGenericLeafOrFormatSlug(examSlug) &&
                (examSlug in liveDeletedRegistryIds || examSlug.lowercase(Locale.ROOT) in liveDeletedRegistryIds)
            ) {
                return false
            }
        }

        val isDeleted = doc.getBoolean("isDeleted") == true ||
            doc.getBoolean("deleted") == true ||
            doc.getSafeBoolean("isDeleted", "deleted", "isRemoved", "removed") == true
        if (isDeleted) return false

        val status = (doc.getString("status") ?: "").trim().uppercase(Locale.ROOT)
        val approvalStatus = (doc.getString("approvalStatus") ?: "").trim().uppercase(Locale.ROOT)
        val testStatus = (doc.getString("testStatus") ?: doc.getString("state") ?: "").trim().uppercase(Locale.ROOT)
        val stage = (doc.getString("stage") ?: "").trim().uppercase(Locale.ROOT)

        val isRejectedOrDeleted = status in listOf("DELETED", "REJECTED", "ARCHIVED", "TRASH", "REMOVED") ||
            approvalStatus in listOf("DELETED", "REJECTED", "ARCHIVED", "TRASH", "REMOVED") ||
            testStatus in listOf("DELETED", "REJECTED", "ARCHIVED", "TRASH", "REMOVED")
        if (isRejectedOrDeleted) return false

        val isApproved = status in listOf("APPROVED", "PUBLISHED") ||
            approvalStatus in listOf("APPROVED", "PUBLISHED") ||
            testStatus in listOf("APPROVED", "PUBLISHED") ||
            doc.getBoolean("isApproved") == true ||
            doc.getBoolean("approved") == true ||
            doc.getBoolean("isPublished") == true ||
            doc.getBoolean("published") == true ||
            doc.getSafeBoolean("isApproved", "approved", "isPublished", "published") == true ||
            stage == "REVIEWED_BY_ADMINX"

        return isApproved
    }

    private fun DocumentSnapshot.getSafeLong(vararg keys: String): Long? {
        for (key in keys) {
            val raw = get(key) ?: continue
            when (raw) {
                is Number -> return raw.toLong()
                is String -> raw.replace(Regex("[^0-9.-]"), "").trim().toDoubleOrNull()?.toLong()?.let { return it }
            }
        }
        return null
    }

    private fun DocumentSnapshot.getSafePositiveLong(vararg keys: String): Long? {
        var sawZero = false
        for (key in keys) {
            val raw = get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toLong()
                is String -> raw.replace(Regex("[^0-9.-]"), "").trim().toDoubleOrNull()?.toLong()
                else -> null
            } ?: continue
            if (parsed > 0L) return parsed
            if (parsed == 0L) sawZero = true
        }
        return if (sawZero) 0L else null
    }

    private fun DocumentSnapshot.getSafeDouble(vararg keys: String): Double? {
        for (key in keys) {
            val raw = get(key) ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.replace(Regex("[^0-9.-]"), "").trim().toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun DocumentSnapshot.getSafePositiveDouble(vararg keys: String): Double? {
        var sawZero = false
        for (key in keys) {
            val raw = get(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.replace(Regex("[^0-9.-]"), "").trim().toDoubleOrNull()
                else -> null
            } ?: continue
            if (parsed > 0.0) return parsed
            if (parsed == 0.0) sawZero = true
        }
        return if (sawZero) 0.0 else null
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

    private val fastQuestionCountCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /**
     * Fast, non-blocking helper to determine question count for a document from lightweight metadata
     * without parsing full question arrays during catalog browsing.
     */
    fun extractQuestionsCountFast(doc: DocumentSnapshot): Int {
        val qCountFromField = doc.getSafePositiveLong("totalQuestions", "questionCount", "questionsCount", "numQuestions")?.toInt()
        if (qCountFromField != null && qCountFromField > 0) return qCountFromField

        val rawList = doc.get("questions") as? List<*>
            ?: doc.get("questionList") as? List<*>
            ?: doc.get("items") as? List<*>
        if (!rawList.isNullOrEmpty()) return rawList.size

        return 100
    }

    /**
     * Helper to extract the list of question maps from `questions`, `questionList`, `items`, or `questionsJson`
     * strictly when an active test is opened on demand in MockTestEngine.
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

        // Only inspect qArray if explicitly passed in by on-demand test loading (never parse questions arrays during catalog browsing)
        if (!qArray.isNullOrEmpty()) {
            val questionSubjects = qArray.mapNotNull { qItem ->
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

        // Only inspect qArray if explicitly passed in by on-demand test loading (never parse questions arrays during catalog browsing)
        if (!qArray.isNullOrEmpty()) {
            for (qItem in qArray) {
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
     * Parses ONLY lightweight Test Catalog Metadata from `tests` into a `TestItem`:
     * `(id, title, examName, totalQuestions, totalMarks, durationSeconds, positiveMarks, negativeMarks, isFreeDemo, price, status)`.
     * Never loads or parses full question arrays while browsing folders or categories.
     */
    fun parseFirestoreTestItem(
        doc: DocumentSnapshot,
        fallbackExamName: String,
        fallbackSubExamName: String
    ): TestItem? {
        val qCountFromField = doc.getSafePositiveLong("totalQuestions", "questionCount", "questionsCount", "numQuestions")?.toInt()
        val fastRawQuestionsList = doc.get("questions") as? List<*>
        val qCount = when {
            qCountFromField != null && qCountFromField > 0 -> qCountFromField
            fastRawQuestionsList != null && fastRawQuestionsList.isNotEmpty() -> fastRawQuestionsList.size
            else -> 100
        }

        val testNumber = (doc.getSafeLong("testNumber", "setNumber", "paperNumber", "order", "sortOrder") ?: 0L).toInt()
        val cleanSubject = extractSubjectFromDoc(doc, null, fallbackExamName, fallbackSubExamName)
        val cleanTopic = extractTopicFromDoc(doc, null, cleanSubject, fallbackExamName, fallbackSubExamName)
        val title = resolveProperTestTitle(
            doc = doc,
            cleanSubject = cleanSubject,
            cleanTopic = cleanTopic,
            testNumber = testNumber,
            fallbackExamName = fallbackExamName,
            fallbackSubExamName = fallbackSubExamName
        )
        if (title.isBlank()) return null

        val durationFormattedRaw = (doc.getString("durationFormatted") ?: "").trim()
        val explicitDurationSecs = doc.getSafePositiveLong("durationSeconds")?.toInt()
        val timeLimitMinsFromNum = doc.getSafeLong("timeLimitMinutes", "durationMinutes", "duration", "timeLimit", "time")?.toInt()
        val timeLimitMins = if (timeLimitMinsFromNum != null && timeLimitMinsFromNum > 0) {
            timeLimitMinsFromNum
        } else if (explicitDurationSecs != null && explicitDurationSecs > 0) {
            (explicitDurationSecs / 60).coerceAtLeast(1)
        } else if (durationFormattedRaw.isNotEmpty()) {
            Regex("(\\d+)").find(durationFormattedRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 60
        } else {
            60
        }
        val durationSecs = explicitDurationSecs?.takeIf { it > 0 } ?: (timeLimitMins * 60)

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

        val resolvedExamName = (
            doc.getString("examName")
                ?: doc.getString("exam")
                ?: doc.getString("category")
                ?: folderName.ifBlank { fallbackExamName }
            ).trim().takeIf { !it.equals("Pass", ignoreCase = true) }.orEmpty()

        val resolvedStatus = (
            doc.getString("status")
                ?: doc.getString("approvalStatus")
                ?: "APPROVED"
            ).trim().uppercase(Locale.ROOT).ifBlank { "APPROVED" }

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
                ?: doc.getSafeLong("createdAt", "timestamp", "createdAtMillis", "approvedAt")
                ?: 0L
        } catch (_: Exception) {
            0L
        }

        val alternateIds = buildList {
            if (doc.id.isNotBlank()) add(doc.id.trim())
            listOf("id", "testId", "documentId", "submissionId", "originalDocId").forEach { key ->
                doc.getString(key)?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }.distinct()

        val primaryId = (doc.getString("id") ?: doc.getString("testId") ?: doc.id).trim().ifBlank {
            doc.id.trim().ifBlank { alternateIds.firstOrNull().orEmpty() }
        }

        val rawDocFolderPath = (
            doc.getString("fullFolderPath")
                ?: doc.getString("displayPath")
                ?: doc.getString("shortFolderPath")
                ?: doc.getString("cleanFolderPath")
                ?: doc.getString("targetFolderPath")
                ?: doc.getString("folderPath")
                ?: doc.getString("targetPath")
                ?: doc.getString("path")
                ?: ""
            ).trim()
        val (_, displaySegments) = extractDisplayFolderSegmentsFromTestDoc(doc)
        val reconstructedDisplayPath = displaySegments.joinToString(" / ")
        val effectiveFolderPath = if (reconstructedDisplayPath.isNotBlank() &&
            extractMeaningfulSegments(rawDocFolderPath).size < displaySegments.size
        ) {
            reconstructedDisplayPath
        } else {
            rawDocFolderPath.ifBlank { reconstructedDisplayPath }
        }

        val bundleTestIds = try {
            (doc.get("bundleTestIds") as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.distinct()
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val demoTestIds = try {
            (doc.get("demoTestIds") as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.distinct()
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val demoIdsLower = demoTestIds.map { it.lowercase(Locale.ROOT) }.toSet()
        val isIdInDemoList = primaryId.lowercase(Locale.ROOT) in demoIdsLower ||
            alternateIds.any { it.lowercase(Locale.ROOT) in demoIdsLower }

        // Dedicated Real-Time Pricing Lookup from test_pricing_control
        val rawFolderId = (doc.getString("folderId") ?: doc.getString("bundleFolderId") ?: "").trim()
        val testSpecificPricingDoc = livePricingControlMap[primaryId]
            ?: alternateIds.firstNotNullOfOrNull { livePricingControlMap[it] }
            ?: livePricingControlMap[primaryId.lowercase(Locale.ROOT)]
            ?: livePricingControlMap["test_$primaryId"]

        val folderPricingDoc = (if (rawFolderId.isNotBlank()) livePricingControlMap[rawFolderId] else null)
            ?: (if (rawFolderId.isNotBlank()) livePricingControlMap[rawFolderId.lowercase(Locale.ROOT)] else null)
            ?: (if (rawFolderId.isNotBlank()) livePricingControlMap["folder_${rawFolderId.lowercase(Locale.ROOT)}"] else null)

        val docExplicitFreeFlag = doc.getSafeBoolean("isFree", "free", "isDemo", "isFreeDemo", "freeDemo", "demo") == true ||
            doc.getSafeBoolean("isLocked", "locked", "isPaid", "paid") == false ||
            doc.getString("paymentMode")?.trim()?.equals("FREE", ignoreCase = true) == true ||
            doc.getString("accessType")?.trim()?.equals("FREE", ignoreCase = true) == true ||
            doc.getString("pricingType")?.trim()?.equals("FREE", ignoreCase = true) == true ||
            isIdInDemoList

        val testPricingExplicitFreeFlag = testSpecificPricingDoc?.let { pDoc ->
            pDoc.getSafeBoolean("isFree", "free", "isDemo", "isFreeDemo", "freeDemo", "demo") == true ||
                pDoc.getSafeBoolean("isLocked", "locked", "isPaid", "paid") == false ||
                pDoc.getString("paymentMode")?.trim()?.equals("FREE", ignoreCase = true) == true
        } ?: false

        val pricingDoc = testSpecificPricingDoc ?: if (docExplicitFreeFlag) null else folderPricingDoc

        val pricingPriceVal = pricingDoc?.getSafePositiveDouble(
            "price", "bundlePrice", "rupeePrice", "priceInRupees", "folderPrice", "cost", "fee", "amount"
        )
        val docPriceVal = doc.getSafePositiveDouble(
            "price", "bundlePrice", "rupeePrice", "priceInRupees", "folderPrice", "cost", "fee", "amount"
        )
        val rawPrice = (pricingPriceVal ?: docPriceVal ?: 0.0).toInt().coerceAtLeast(0)

        val pricingDiamondsVal = pricingDoc?.getSafePositiveLong(
            "diamondPrice", "bundleDiamondPrice", "diamondRate", "diamondsRequired", "diamondCost", "diamonds"
        )
        val docDiamondsVal = doc.getSafePositiveLong(
            "diamondPrice", "bundleDiamondPrice", "diamondRate", "diamondsRequired", "diamondCost", "diamonds"
        )
        val rawDiamonds = (pricingDiamondsVal ?: docDiamondsVal ?: 0L).toInt().coerceAtLeast(0)

        val explicitIsLocked = testSpecificPricingDoc?.getSafeBoolean("isLocked", "locked", "isPaid", "paid")
            ?: (if (docExplicitFreeFlag) false else doc.getSafeBoolean("isLocked", "locked", "isPaid", "paid"))
            ?: pricingDoc?.getSafeBoolean("isLocked", "locked", "isPaid", "paid")
        val isLocked = if (docExplicitFreeFlag && testSpecificPricingDoc == null) {
            false
        } else if (testPricingExplicitFreeFlag) {
            false
        } else {
            explicitIsLocked ?: (rawPrice > 0 || rawDiamonds > 0)
        }

        val rawPaymentMode = (
            pricingDoc?.getString("paymentMode")
                ?: doc.getString("paymentMode")
                ?: if (isLocked) "BOTH" else "FREE"
            ).trim().uppercase(Locale.ROOT)
        val paymentMode = if (!isLocked || rawPaymentMode.isBlank()) (if (isLocked) "BOTH" else "FREE") else rawPaymentMode

        val finalPrice = if (!isLocked || paymentMode == "DIAMOND_ONLY" || paymentMode == "FREE") 0 else rawPrice
        val finalDiamonds = if (!isLocked || paymentMode == "CASH_ONLY" || paymentMode == "FREE") 0 else rawDiamonds
        val isPaidForStudent = isLocked && paymentMode != "FREE" && (finalPrice > 0 || finalDiamonds > 0)
        val explicitIsDemo = testSpecificPricingDoc?.getSafeBoolean("isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free")
            ?: doc.getSafeBoolean("isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free")
            ?: pricingDoc?.getSafeBoolean("isDemo", "isFreeDemo", "freeDemo", "demo", "isFree", "free")
        val isFreeDemo = !isPaidForStudent || explicitIsDemo == true || docExplicitFreeFlag || testPricingExplicitFreeFlag || isIdInDemoList

        val isBatchBundle = !isFreeDemo && (doc.getSafeBoolean("isBatchBundle", "isBundle", "batchBundle") == true || bundleTestIds.isNotEmpty())
        val rawBundlePrice = (
            pricingDoc?.getSafePositiveDouble("bundlePrice", "price", "rupeePrice", "priceInRupees")
                ?: doc.getSafePositiveDouble("bundlePrice", "price", "rupeePrice", "priceInRupees")
                ?: rawPrice.toDouble()
            ).toInt().coerceAtLeast(0)
        val rawBundleDiamondPrice = (
            pricingDoc?.getSafePositiveLong("bundleDiamondPrice", "diamondPrice", "diamondRate", "diamondsRequired", "diamonds")?.toInt()
                ?: doc.getSafePositiveLong("bundleDiamondPrice", "diamondPrice", "diamondRate", "diamondsRequired", "diamonds")?.toInt()
                ?: rawDiamonds
            ).coerceAtLeast(0)
        val finalBundlePrice = if (isFreeDemo || !isLocked || paymentMode == "DIAMOND_ONLY") 0 else if (rawBundlePrice > 0) rawBundlePrice else finalPrice
        val finalBundleDiamondPrice = if (isFreeDemo || !isLocked || paymentMode == "CASH_ONLY") 0 else if (rawBundleDiamondPrice > 0) rawBundleDiamondPrice else finalDiamonds

        val allowCashResolved = paymentMode != "DIAMOND_ONLY"
        val allowDiamondsResolved = paymentMode != "CASH_ONLY"

        val effectivePrice = if (isFreeDemo) 0 else finalPrice
        val effectiveDiamondPrice = if (isFreeDemo) 0 else finalDiamonds
        val resolvedIsPaid = isPaidForStudent && !isFreeDemo
        val resolvedIsLocked = isPaidForStudent && !isFreeDemo
        val finalIsDemo = isFreeDemo

        val seriesName = (
            doc.getString("seriesName")
                ?: doc.getString("seriesTitle")
                ?: doc.getString("testSeries")
                ?: doc.getString("series")
                ?: ""
            ).trim()

        val bundleFolderId = (doc.getString("bundleFolderId") ?: rawFolderId).trim()
        val bundleFolderPath = (doc.getString("bundleFolderPath") ?: effectiveFolderPath).trim()
        val rawPdfUrl = (doc.getString("pdfUrl") ?: doc.getString("pdf") ?: doc.getString("url") ?: "").trim()
        val isPdfExplicit = (doc.getSafeBoolean("isPdf", "isDocument") ?: false) ||
            rawPdfUrl.endsWith(".pdf", ignoreCase = true) ||
            typeStr.equals("Study Notes", ignoreCase = true)

        return TestItem(
            id = primaryId,
            title = title,
            examName = resolvedExamName,
            status = resolvedStatus,
            duration = durationDisplay,
            durationMinutes = timeLimitMins,
            timeLimitMinutes = timeLimitMins,
            durationSeconds = durationSecs,
            questions = qCount,
            totalQuestions = qCount,
            isAttempted = false,
            isLocked = resolvedIsLocked,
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
            folderId = rawFolderId,
            createdAtMillis = createdAtMillis,
            testNumber = testNumber,
            alternateIds = alternateIds,
            isPaid = resolvedIsPaid,
            isFree = finalIsDemo,
            price = effectivePrice,
            diamondPrice = effectiveDiamondPrice,
            seriesName = seriesName,
            isDemo = finalIsDemo,
            isFreeDemo = finalIsDemo,
            isBatchBundle = isBatchBundle,
            bundlePrice = finalBundlePrice,
            bundleDiamondPrice = finalBundleDiamondPrice,
            bundleFolderId = bundleFolderId,
            bundleFolderPath = bundleFolderPath,
            bundleTestIds = bundleTestIds,
            demoTestIds = demoTestIds,
            paymentMode = if (finalIsDemo) "" else paymentMode,
            allowCash = allowCashResolved,
            allowDiamonds = allowDiamondsResolved,
            pdfUrl = rawPdfUrl,
            isPdf = isPdfExplicit,
            isDownloadable = doc.getBoolean("isDownloadable") ?: true
        )
    }
}

