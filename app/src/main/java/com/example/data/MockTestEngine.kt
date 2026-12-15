package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.util.LanguageUtils
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class MockTestConfig(
    val testId: String,
    val title: String,
    val durationSeconds: Int,
    val languages: List<String>,
    val questions: List<MockTestQuestion>,
    val marksPerCorrect: Double = 1.0,
    val negativeMarks: Double = 0.0,
    val hasNegativeMarking: Boolean = negativeMarks > 0.0,
    val totalMarks: Double = questions.size * marksPerCorrect,
    val totalQuestionsCount: Int = questions.size,
    val testType: String = "Mock Test",
    val subject: String = "General",
    val topic: String = "",
    val folderPath: String = "",
    val folderFirestorePath: String = "",
    val showCalculator: Boolean = false
) {
    val durationMinutes: Int get() = (durationSeconds / 60).coerceAtLeast(1)
    val timeLimitMinutes: Int get() = durationMinutes
    val positiveMarks: Double get() = marksPerCorrect
    val maximumMarks: Double get() = totalMarks
    val marksPerCorrectFormatted: String get() = if (marksPerCorrect % 1.0 == 0.0) marksPerCorrect.toInt().toString() else String.format(java.util.Locale.US, "%.2f", marksPerCorrect).trimEnd('0').trimEnd('.')
    val negativeMarksFormatted: String get() = if (negativeMarks % 1.0 == 0.0) negativeMarks.toInt().toString() else String.format(java.util.Locale.US, "%.2f", negativeMarks).trimEnd('0').trimEnd('.')
    val totalMarksFormatted: String get() = if (totalMarks % 1.0 == 0.0) totalMarks.toInt().toString() else String.format(java.util.Locale.US, "%.2f", totalMarks).trimEnd('0').trimEnd('.')

    /**
     * Dynamically filters questions strictly for the requested language.
     * Hides questions belonging to other languages ONLY when separate question arrays per language were used.
     */
    fun getQuestionsForLanguage(targetLang: String): List<MockTestQuestion> {
        val target = LanguageUtils.normalizeLanguage(targetLang)
        // Only filter out questions if the test uses separate per-language question arrays (where baseIds repeat across languages)
        val hasSeparateLanguageArrays = questions.size > 1 &&
            questions.any { it.specificLanguage != null } &&
            questions.map { it.baseId }.distinct().size < questions.size
        if (!hasSeparateLanguageArrays) {
            return questions
        }
        val filtered = questions.filter { it.isAvailableForLanguage(target) }
        return if (filtered.isNotEmpty()) filtered else questions
    }
}

data class MockTestQuestion(
    val id: String,
    val baseId: String = id,
    val subject: String = "General",
    val specificLanguage: String? = null, // null if bilingual/multilingual
    val textByLang: Map<String, String> = emptyMap(),
    val optionsByLang: Map<String, List<String>> = emptyMap(),
    val correctOptionIndex: Int = 0,
    val explanationByLang: Map<String, String> = emptyMap(),
    val imageUrl: String = "",
    val optionImages: List<String> = emptyList(),
    val explanationImageUrl: String = "",
    val questionNumber: Int = 0
) {
    /**
     * Strictly retrieves the question text for target language.
     * Strips and hides any conflicting language text to prevent overlapping or showing multiple languages at once.
     */
    fun getTextForLanguage(lang: String): String {
        val target = LanguageUtils.normalizeLanguage(lang)
        val matched = textByLang.entries.firstOrNull { LanguageUtils.matchesLanguage(it.key, target) }?.value
        val direct = textByLang[target]
        val fallback = textByLang.values.firstOrNull()

        val raw = matched ?: direct ?: fallback ?: ""
        return LanguageUtils.extractLanguageText(raw, target)
    }

    /**
     * Strictly retrieves options for target language.
     * Prevents overlapping or showing options in both languages.
     */
    fun getOptionsForLanguage(lang: String): List<String> {
        val target = LanguageUtils.normalizeLanguage(lang)
        val matched = optionsByLang.entries.firstOrNull { LanguageUtils.matchesLanguage(it.key, target) }?.value
        val direct = optionsByLang[target]
        val fallback = optionsByLang.values.firstOrNull()

        val rawOptions: List<String> = matched ?: direct ?: fallback ?: listOf("Option 1", "Option 2", "Option 3", "Option 4")
        return rawOptions.map { LanguageUtils.extractLanguageText(it, target) }
    }

    /**
     * Strictly retrieves explanation for target language.
     */
    fun getExplanationForLanguage(lang: String): String? {
        val target = LanguageUtils.normalizeLanguage(lang)
        val matched = explanationByLang.entries.firstOrNull { LanguageUtils.matchesLanguage(it.key, target) }?.value
        val direct = explanationByLang[target]
        val fallback = explanationByLang.values.firstOrNull()

        val raw = matched ?: direct ?: fallback
        return raw?.let { LanguageUtils.extractLanguageText(it, target) }
    }

    /**
     * Checks if this question belongs to or supports the target language.
     */
    fun isAvailableForLanguage(lang: String): Boolean {
        val target = LanguageUtils.normalizeLanguage(lang)
        if (specificLanguage != null) {
            return LanguageUtils.matchesLanguage(specificLanguage, target)
        }
        return true
    }

    /**
     * Strictly checks whether this question genuinely contains question text in [lang]
     * without falling back to another language's text or misinterpreting option units/numbers.
     */
    fun hasExplicitLanguage(lang: String): Boolean {
        val target = LanguageUtils.normalizeLanguage(lang)
        val matchingText = textByLang.entries
            .firstOrNull { LanguageUtils.matchesLanguage(it.key, target) }
            ?.value
            ?.trim()
            .orEmpty()
        if (matchingText.isNotEmpty() && !matchingText.matches(Regex("^Question \\d+$", RegexOption.IGNORE_CASE))) {
            if (LanguageUtils.doesTextHaveScriptForLanguage(matchingText, target)) {
                return true
            }
            // Allow purely numerical/symbolic math question only if no script of any language exists
            if (!LanguageUtils.hasLatin(matchingText) && !LanguageUtils.hasIndicScript(matchingText)) {
                return true
            }
        }
        return false
    }
}

enum class QuestionStatus {
    NOT_VISITED,
    UNANSWERED,
    ANSWERED,
    MARKED_FOR_REVIEW
}

data class TestState(
    val testId: String = "",
    val timeLeftSeconds: Int = 0,
    val currentQuestionIndex: Int = 0,
    val answers: Map<String, Int> = emptyMap(), // Keyed by Question ID or baseId
    val questionStatuses: Map<String, QuestionStatus> = emptyMap(),
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val currentLanguage: String = "English",
    val isViewingSavedResult: Boolean = false,
    val restoredTimeSpentSeconds: Int? = null,
    val isSuspectedCheat: Boolean = false
)

class MockTestEngine(private val context: Context, private val prefs: SharedPreferences) {

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeLoadSeq = java.util.concurrent.atomic.AtomicLong(0L)

    private val _testConfig = MutableStateFlow<MockTestConfig?>(null)
    val testConfig: StateFlow<MockTestConfig?> = _testConfig.asStateFlow()

    private val _testState = MutableStateFlow(TestState())
    val testState: StateFlow<TestState> = _testState.asStateFlow()

    // Dynamically filtered question list based strictly on user's currentLanguage
    private val _activeQuestions = MutableStateFlow<List<MockTestQuestion>>(emptyList())
    val activeQuestions: StateFlow<List<MockTestQuestion>> = _activeQuestions.asStateFlow()

    private val _pausedStateVersion = MutableStateFlow(0)
    val pausedStateVersion: StateFlow<Int> = _pausedStateVersion.asStateFlow()

    fun getPausedTestIdsSnapshot(): Set<String> {
        val paused = HashSet<String>()
        val currentSt = _testState.value
        if (currentSt.isPaused && !currentSt.isCompleted && currentSt.testId.isNotBlank()) {
            val clean = currentSt.testId.trim().removePrefix("firestore_")
            paused.add(currentSt.testId.trim())
            paused.add(clean)
            paused.add("firestore_$clean")
        }
        try {
            prefs.all.forEach { (k, v) ->
                if (k == "paused_test") {
                    val str = v as? String
                    if (!str.isNullOrBlank()) {
                        try {
                            val savedId = JSONObject(str).optString("testId", "").trim()
                            if (savedId.isNotBlank()) {
                                val clean = savedId.removePrefix("firestore_")
                                paused.add(savedId)
                                paused.add(clean)
                                paused.add("firestore_$clean")
                            }
                        } catch (_: Exception) {}
                    }
                } else if (k.startsWith("paused_test_") && (v as? String)?.isNotBlank() == true) {
                    val rawId = k.removePrefix("paused_test_").trim()
                    if (rawId.isNotBlank()) {
                        val clean = rawId.removePrefix("firestore_")
                        paused.add(rawId)
                        paused.add(clean)
                        paused.add("firestore_$clean")
                    }
                }
            }
        } catch (_: Exception) {}
        return paused
    }

    fun hasPausedSession(testId: String, alternateIds: List<String> = emptyList()): Boolean {
        val candidates = (listOf(testId) + alternateIds)
            .flatMap { raw ->
                val clean = raw.trim().removePrefix("firestore_")
                listOf(raw.trim(), clean, "firestore_$clean")
            }
            .filter { it.isNotBlank() }
            .distinct()

        val currentSt = _testState.value
        if (currentSt.isPaused && !currentSt.isCompleted && currentSt.testId.isNotBlank()) {
            val currentClean = currentSt.testId.removePrefix("firestore_")
            if (candidates.any { it.equals(currentSt.testId, ignoreCase = true) || it.equals(currentClean, ignoreCase = true) }) {
                return true
            }
        }

        for (cand in candidates) {
            val jsonStr = prefs.getString("paused_test_$cand", null)
            if (!jsonStr.isNullOrBlank()) return true
        }

        val globalPaused = prefs.getString("paused_test", null)
        if (!globalPaused.isNullOrBlank()) {
            try {
                val savedId = JSONObject(globalPaused).optString("testId", "")
                val savedClean = savedId.removePrefix("firestore_")
                if (savedId.isNotBlank() && candidates.any { it.equals(savedId, ignoreCase = true) || it.equals(savedClean, ignoreCase = true) }) {
                    return true
                }
            } catch (_: Exception) {}
        }
        return false
    }

    private val inMemoryLoadedConfigs = java.util.concurrent.ConcurrentHashMap<String, MockTestConfig>()

    private fun storeInMemoryConfig(config: MockTestConfig, vararg extraKeys: String) {
        if (config.questions.isEmpty()) return
        val keys = buildSet {
            if (config.testId.isNotBlank()) {
                add(config.testId.trim())
                add(config.testId.trim().lowercase())
                add(config.testId.trim().removePrefix("firestore_"))
                add(config.testId.trim().removePrefix("firestore_").lowercase())
            }
            if (config.title.isNotBlank()) {
                add(config.title.trim())
                add(config.title.trim().lowercase())
            }
            extraKeys.forEach { k ->
                val clean = k.trim()
                if (clean.isNotBlank()) {
                    add(clean)
                    add(clean.lowercase())
                }
            }
        }
        for (k in keys) {
            inMemoryLoadedConfigs[k] = config
        }
    }

    private fun cacheLoadedConfig(config: MockTestConfig, vararg extraKeys: String) {
        if (config.questions.isEmpty()) return
        storeInMemoryConfig(config, *extraKeys)
        val extraCopy = extraKeys.toList()
        engineScope.launch {
            try {
                LocalEncryptedCacheManager.saveCachedMockTestConfig(config.testId, config)
                extraCopy.forEach { altKey ->
                    val cleanAlt = altKey.trim()
                    if (cleanAlt.isNotBlank() && cleanAlt != config.testId) {
                        LocalEncryptedCacheManager.saveCachedMockTestConfig(cleanAlt, config)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun loadTestAndResumeOrStart(testId: String, initialLanguage: String? = null, repository: AppRepository? = null) {
        val isReattemptRequested = testId.contains("#reattempt")
        val isViewResultRequested = testId.contains("#view_result")
        val cleanRawKey = testId.replace("#reattempt", "").replace("#view_result", "").trim()
        val cleanKey = cleanRawKey.removePrefix("firestore_")

        val currentConfig = _testConfig.value
        // If this test is already loaded and active/completed as requested, keep state
        if (!isReattemptRequested && !isViewResultRequested && currentConfig != null &&
            (currentConfig.testId == cleanRawKey || currentConfig.testId == cleanKey || currentConfig.testId == "firestore_$cleanKey") &&
            !_testState.value.isCompleted
        ) {
            if (initialLanguage != null && currentConfig.languages.any { LanguageUtils.matchesLanguage(it, initialLanguage) }) {
                setLanguage(initialLanguage)
            } else if (currentConfig.languages.isNotEmpty() && currentConfig.languages.none { LanguageUtils.matchesLanguage(it, _testState.value.currentLanguage) }) {
                setLanguage(currentConfig.languages.first())
            }
            return
        }

        fun applyPostLoadMode(resolvedTestId: String) {
            if (isReattemptRequested) {
                restartTest(initialLanguage)
            } else if (isViewResultRequested && repository != null) {
                val latestAttempt = repository.getLatestAttempt(cleanRawKey)
                    ?: repository.getLatestAttempt(resolvedTestId)
                    ?: repository.getLatestAttempt(cleanKey)
                if (latestAttempt != null) {
                    val questions = _activeQuestions.value
                    val restoredAnswers = mutableMapOf<String, Int>()
                    latestAttempt.userAnswers.forEach { (k, v) ->
                        restoredAnswers[k] = v
                    }
                    questions.forEachIndexed { idx, q ->
                        val ans = restoredAnswers[q.id]
                            ?: restoredAnswers[q.baseId]
                            ?: restoredAnswers["q${idx + 1}"]
                            ?: restoredAnswers[idx.toString()]
                        if (ans != null) {
                            restoredAnswers[q.id] = ans
                            restoredAnswers[q.baseId] = ans
                        }
                    }
                    val restoredStatuses = mutableMapOf<String, QuestionStatus>()
                    questions.forEach { q ->
                        val ans = restoredAnswers[q.id] ?: restoredAnswers[q.baseId]
                        restoredStatuses[q.id] = if (ans != null) QuestionStatus.ANSWERED else QuestionStatus.NOT_VISITED
                        restoredStatuses[q.baseId] = restoredStatuses[q.id] ?: QuestionStatus.NOT_VISITED
                    }
                    _testState.value = TestState(
                        testId = resolvedTestId,
                        timeLeftSeconds = 0,
                        currentQuestionIndex = 0,
                        answers = restoredAnswers,
                        questionStatuses = restoredStatuses,
                        isPaused = false,
                        isCompleted = true,
                        currentLanguage = latestAttempt.language.ifEmpty { initialLanguage ?: "English" },
                        isViewingSavedResult = true,
                        restoredTimeSpentSeconds = latestAttempt.timeSpentSeconds
                    )
                }
            }
        }

        // 0a. Instant RAM Cache Check: once a test is loaded in memory, start in 0ms!
        val ramCachedConfig = inMemoryLoadedConfigs[cleanKey]
            ?: inMemoryLoadedConfigs[cleanKey.lowercase()]
            ?: inMemoryLoadedConfigs[cleanRawKey]
            ?: inMemoryLoadedConfigs[cleanRawKey.lowercase()]
        if (ramCachedConfig != null && ramCachedConfig.questions.isNotEmpty()) {
            activeLoadSeq.incrementAndGet()
            resumeOrStart(ramCachedConfig, initialLanguage)
            applyPostLoadMode(ramCachedConfig.testId)
            return
        }

        // Clear stale active test immediately so UI renders loading frame cleanly instead of stalling Main thread
        _testConfig.value = null
        val reqSeq = activeLoadSeq.incrementAndGet()

        engineScope.launch {
            // 0b. Local Encrypted Disk Cache Check (AES decrypt off Main thread, zero redundant rewrite)
            val diskCachedConfig = LocalEncryptedCacheManager.getCachedMockTestConfig(cleanKey)
                ?: LocalEncryptedCacheManager.getCachedMockTestConfig(cleanRawKey)
            if (diskCachedConfig != null && diskCachedConfig.questions.isNotEmpty()) {
                val verifiedLangs = resolveSupportedLanguages(diskCachedConfig.questions, null)
                val verifiedConfig = if (verifiedLangs.isNotEmpty() && verifiedLangs != diskCachedConfig.languages) {
                    diskCachedConfig.copy(languages = verifiedLangs)
                } else {
                    diskCachedConfig
                }
                storeInMemoryConfig(verifiedConfig, cleanKey, cleanRawKey)
                withContext(Dispatchers.Main) {
                    if (activeLoadSeq.get() == reqSeq) {
                        resumeOrStart(verifiedConfig, initialLanguage)
                        applyPostLoadMode(verifiedConfig.testId)
                    }
                }
                return@launch
            }

            val cachedQs = LocalEncryptedCacheManager.getCachedMockQuestions(cleanKey)
                ?: LocalEncryptedCacheManager.getCachedMockQuestions(cleanRawKey)
            if (cachedQs != null && cachedQs.isNotEmpty()) {
                val cachedMeta = FolderStructureSyncService.cachedApprovedTestItems.value.firstOrNull {
                    it.id.equals(cleanKey, ignoreCase = true) ||
                        it.id.equals(cleanRawKey, ignoreCase = true) ||
                        it.alternateIds.any { alt -> alt.equals(cleanKey, ignoreCase = true) }
                }
                val detectedLangs = resolveSupportedLanguages(cachedQs, null)
                val posMarks = cachedMeta?.positiveMarks?.takeIf { it > 0.0 } ?: 2.0
                val negMarks = cachedMeta?.negativeMarks ?: 0.5
                val durationSecs = cachedMeta?.durationSeconds?.takeIf { it > 0 }
                    ?: ((cachedMeta?.timeLimitMinutes?.takeIf { it > 0 } ?: 60) * 60)
                val cachedConfig = MockTestConfig(
                    testId = cleanKey,
                    title = cachedMeta?.title?.ifBlank { null } ?: cleanRawKey.ifBlank { cleanKey },
                    durationSeconds = durationSecs,
                    languages = detectedLangs,
                    marksPerCorrect = posMarks,
                    totalMarks = cachedMeta?.totalMarks?.takeIf { it > 0.0 } ?: (cachedQs.size * posMarks),
                    negativeMarks = negMarks,
                    hasNegativeMarking = cachedMeta?.hasNegativeMarking ?: (negMarks > 0.0),
                    questions = cachedQs,
                    totalQuestionsCount = cachedMeta?.totalQuestions?.takeIf { it > 0 } ?: cachedQs.size,
                    subject = cachedMeta?.subject?.ifBlank { "General" } ?: "General",
                    topic = cachedMeta?.topic.orEmpty(),
                    folderPath = cachedMeta?.folderPath.orEmpty(),
                    folderFirestorePath = cachedMeta?.folderFirestorePath.orEmpty()
                )
                cacheLoadedConfig(cachedConfig, cleanKey, cleanRawKey)
                withContext(Dispatchers.Main) {
                    if (activeLoadSeq.get() == reqSeq) {
                        resumeOrStart(cachedConfig, initialLanguage)
                        applyPostLoadMode(cleanKey)
                    }
                }
                return@launch
            }

            // 0c. Encrypted APK Vault Check (lazy per-test AES-GCM decrypt + GZIP + JSON on IO thread)
            val vaultPayload = LocalVaultTestLoader.loadTestPayload(context, cleanKey)
                ?: LocalVaultTestLoader.loadTestPayload(context, cleanRawKey)
            if (vaultPayload != null && vaultPayload.questionMaps.isNotEmpty()) {
                val cachedMeta = FolderStructureSyncService.cachedApprovedTestItems.value.firstOrNull {
                    it.id.equals(cleanKey, ignoreCase = true) ||
                        it.id.equals(cleanRawKey, ignoreCase = true) ||
                        it.id.equals(vaultPayload.testId, ignoreCase = true)
                }
                val parsedQs = vaultPayload.questionMaps.mapIndexed { idx, qMap ->
                    parseSingleQuestionMap(qMap, idx)
                }.let { list ->
                    if (list.any { it.questionNumber > 0 }) {
                        list.sortedWith(compareBy { if (it.questionNumber > 0) it.questionNumber else Int.MAX_VALUE })
                    } else list
                }
                val verifiedLangs = resolveSupportedLanguages(parsedQs, null).ifEmpty {
                    vaultPayload.declaredLanguages.ifEmpty { listOf(LanguageUtils.ENGLISH) }
                }
                val vaultConfig = MockTestConfig(
                    testId = vaultPayload.testId.ifBlank { cleanKey },
                    title = vaultPayload.title.ifBlank { cachedMeta?.title ?: cleanRawKey.ifBlank { cleanKey } },
                    durationSeconds = cachedMeta?.durationSeconds?.takeIf { it > 0 } ?: vaultPayload.durationSeconds,
                    languages = verifiedLangs,
                    questions = parsedQs,
                    marksPerCorrect = vaultPayload.marksPerCorrect,
                    negativeMarks = vaultPayload.negativeMarks,
                    hasNegativeMarking = vaultPayload.negativeMarks > 0.0,
                    totalMarks = vaultPayload.totalMarks.takeIf { it > 0.0 } ?: (parsedQs.size * vaultPayload.marksPerCorrect),
                    totalQuestionsCount = parsedQs.size,
                    testType = vaultPayload.testType,
                    subject = vaultPayload.subject,
                    topic = vaultPayload.topic,
                    folderPath = vaultPayload.folderPath,
                    folderFirestorePath = cachedMeta?.folderFirestorePath.orEmpty(),
                    showCalculator = vaultPayload.showCalculator
                )
                cacheLoadedConfig(vaultConfig, vaultConfig.testId, cleanKey, cleanRawKey)
                withContext(Dispatchers.Main) {
                    if (activeLoadSeq.get() == reqSeq) {
                        resumeOrStart(vaultConfig, initialLanguage)
                        applyPostLoadMode(vaultConfig.testId)
                    }
                }
                return@launch
            }

            if (LocalModeConfig.OFFLINE_CATALOG_ONLY) {
                val fallbackQs = generateSampleQuestions(cleanRawKey.ifBlank { cleanKey }, "General")
                val offlineConfig = MockTestConfig(
                    testId = cleanKey,
                    title = cleanRawKey.ifBlank { cleanKey },
                    durationSeconds = 60 * 60,
                    languages = listOf(LanguageUtils.ENGLISH),
                    questions = fallbackQs
                )
                withContext(Dispatchers.Main) {
                    if (activeLoadSeq.get() == reqSeq) {
                        resumeOrStart(offlineConfig, initialLanguage)
                        applyPostLoadMode(cleanKey)
                    }
                }
                return@launch
            }

            val inMemDoc = FolderStructureSyncService.inMemoryTestDocs.firstOrNull { d ->
                (d.id.equals(cleanKey, ignoreCase = true) ||
                    d.id.equals(cleanRawKey, ignoreCase = true) ||
                    d.getString("id").equals(cleanKey, ignoreCase = true) ||
                    d.getString("testId").equals(cleanKey, ignoreCase = true) ||
                    d.getString("documentId").equals(cleanKey, ignoreCase = true) ||
                    d.getString("title").equals(cleanRawKey, ignoreCase = true)) &&
                    FolderStructureSyncService.isDocApproved(d)
            }

            withContext(Dispatchers.Main) {
                if (activeLoadSeq.get() != reqSeq) return@withContext
                val db = try {
                    val dbId = context.applicationContext.getString(com.example.R.string.firestore_database_id)
                    if (dbId.isNotBlank() && dbId != "(default)") {
                        com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
                    } else {
                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    }
                } catch (_: Exception) {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                }

                fun processDoc(doc: DocumentSnapshot) {
                    if (activeLoadSeq.get() == reqSeq) {
                        handleFetchedTestDoc(doc, initialLanguage, cleanKey, cleanRawKey) { resolvedId ->
                            applyPostLoadMode(resolvedId)
                        }
                    }
                }

                if (inMemDoc != null) {
                    processDoc(inMemDoc)
                    return@withContext
                }

                FolderStructureSyncService.fetchTestDocCacheFirst(db, cleanKey) { doc ->
                    if (doc != null) {
                        processDoc(doc)
                    } else {
                        queryApprovedTestById(db, cleanKey, cleanRawKey, ::processDoc)
                    }
                }
            }
        }
    }

    private fun queryApprovedTestById(
        db: com.google.firebase.firestore.FirebaseFirestore,
        cleanKey: String,
        rawKey: String,
        onFoundDoc: (DocumentSnapshot) -> Unit
    ) {
        val candidateFields = listOf("id", "testId", "documentId", "title", "testTitle")
        fun tryNextField(index: Int) {
            if (index >= candidateFields.size) {
                val fallbackQs = generateSampleQuestions(rawKey, "General")
                val emptyConfig = MockTestConfig(
                    testId = rawKey,
                    title = rawKey,
                    durationSeconds = 60 * 60,
                    languages = listOf(LanguageUtils.ENGLISH),
                    questions = fallbackQs
                )
                resumeOrStart(emptyConfig, null)
                return
            }

            val field = candidateFields[index]
            val lookupVal = if (field in listOf("id", "testId", "documentId")) cleanKey else rawKey
            val query = db.collection("tests").whereEqualTo(field, lookupVal)
            query.get(com.google.firebase.firestore.Source.CACHE)
                .addOnSuccessListener { cacheSnap ->
                    val cachedApproved = cacheSnap?.documents?.firstOrNull { FolderStructureSyncService.isDocApproved(it) }
                    if (cachedApproved != null) {
                        onFoundDoc(cachedApproved)
                    } else {
                        query.get(com.google.firebase.firestore.Source.SERVER)
                            .addOnSuccessListener { serverSnap ->
                                val serverApproved = serverSnap?.documents?.firstOrNull { FolderStructureSyncService.isDocApproved(it) }
                                if (serverApproved != null) {
                                    onFoundDoc(serverApproved)
                                } else {
                                    tryNextField(index + 1)
                                }
                            }
                            .addOnFailureListener {
                                tryNextField(index + 1)
                            }
                    }
                }
                .addOnFailureListener {
                    query.get(com.google.firebase.firestore.Source.SERVER)
                        .addOnSuccessListener { serverSnap ->
                            val serverApproved = serverSnap?.documents?.firstOrNull { FolderStructureSyncService.isDocApproved(it) }
                            if (serverApproved != null) {
                                onFoundDoc(serverApproved)
                            } else {
                                tryNextField(index + 1)
                            }
                        }
                        .addOnFailureListener {
                            tryNextField(index + 1)
                        }
                }
        }

        tryNextField(0)
    }

    private fun jsonValueToKotlin(value: Any?): Any? {
        return when (value) {
            null, org.json.JSONObject.NULL -> null
            is org.json.JSONObject -> {
                val map = LinkedHashMap<String, Any?>()
                val keys = value.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = jsonValueToKotlin(value.opt(k))
                }
                map
            }
            is org.json.JSONArray -> {
                val list = ArrayList<Any?>(value.length())
                for (i in 0 until value.length()) {
                    list.add(jsonValueToKotlin(value.opt(i)))
                }
                list
            }
            else -> value
        }
    }

    /**
     * Pre-parses and caches Firestore test questions into local encrypted vault on demand
     * so tapping any test loads in 0 ms without waiting.
     */
    fun preCacheTestDocQuestions(doc: DocumentSnapshot) {
        try {
            val config = parseFirestoreDoc(doc)
            if (config != null && config.questions.isNotEmpty()) {
                val explicitId = doc.getString("id") ?: doc.getString("testId") ?: doc.getString("documentId") ?: ""
                cacheLoadedConfig(config, doc.id, explicitId)
            }
        } catch (e: Exception) {
            android.util.Log.e("MockTestEngine", "Error pre-caching test doc ${doc.id}: ${e.message}")
        }
    }

    private fun handleFetchedTestDoc(
        doc: DocumentSnapshot,
        initialLanguage: String?,
        cleanKey: String = "",
        cleanRawKey: String = "",
        onPostLoad: (String) -> Unit = {}
    ) {
        val config = try {
            parseFirestoreDoc(doc)
        } catch (e: Exception) {
            android.util.Log.e("MockTestEngine", "Error parsing Firestore test doc: ${e.message}", e)
            null
        }

        if (config != null) {
            val expectedTotal = config.totalQuestionsCount
            val hasFullInlineQuestions = config.questions.isNotEmpty() && config.questions.size >= expectedTotal
            if (hasFullInlineQuestions) {
                // Legacy format: root document contains full inline questions array
                cacheLoadedConfig(config, doc.id, cleanKey, cleanRawKey)
                resumeOrStart(config, initialLanguage)
                onPostLoad(doc.id)
            } else {
                // Dual-Storage Structure Support (Backward Compatibility):
                // If root `questions` is empty or incomplete, fetch `tests/{testId}/content/data` first,
                // then fall back to `tests/{testId}/questions` subcollection or alternate `tests` document ID.
                fun checkAlternateTestsDocOrFinish(bestSoFar: MockTestConfig) {
                    val altDocId = (doc.getString("originalDocId") ?: doc.getString("testId") ?: doc.getString("id") ?: "").trim()
                    val db = doc.reference.firestore
                    if (altDocId.isNotEmpty() && altDocId != doc.id) {
                        FolderStructureSyncService.fetchTestDocCacheFirst(db, altDocId) { altDoc ->
                            val altConfig = if (altDoc != null) parseFirestoreDoc(altDoc) else null
                            if (altDoc != null && altConfig != null && altConfig.questions.size > bestSoFar.questions.size) {
                                cacheLoadedConfig(altConfig, doc.id, altDoc.id, cleanKey, cleanRawKey)
                                resumeOrStart(altConfig, initialLanguage)
                                onPostLoad(altDoc.id)
                            } else if (bestSoFar.questions.isNotEmpty()) {
                                cacheLoadedConfig(bestSoFar, doc.id, cleanKey, cleanRawKey)
                                resumeOrStart(bestSoFar, initialLanguage)
                                onPostLoad(doc.id)
                            } else {
                                val fallbackQs = generateSampleQuestions(bestSoFar.title, bestSoFar.subject)
                                resumeOrStart(bestSoFar.copy(questions = fallbackQs), initialLanguage)
                                onPostLoad(doc.id)
                            }
                        }
                    } else if (bestSoFar.questions.isNotEmpty()) {
                        cacheLoadedConfig(bestSoFar, doc.id, cleanKey, cleanRawKey)
                        resumeOrStart(bestSoFar, initialLanguage)
                        onPostLoad(doc.id)
                    } else {
                        val fallbackQs = generateSampleQuestions(bestSoFar.title, bestSoFar.subject)
                        resumeOrStart(bestSoFar.copy(questions = fallbackQs), initialLanguage)
                        onPostLoad(doc.id)
                    }
                }

                fun queryQuestionsSubcollection(baseConfig: MockTestConfig) {
                    fun handleQuestionsSubSnap(subSnap: com.google.firebase.firestore.QuerySnapshot?) {
                        if (subSnap != null && subSnap.size() > baseConfig.questions.size) {
                            val subQuestions = subSnap.documents.mapIndexed { idx, qDoc ->
                                parseSingleQuestionMap(qDoc.data ?: emptyMap<String, Any>(), idx)
                            }.let { list ->
                                if (list.any { it.questionNumber > 0 }) {
                                    list.sortedWith(compareBy { if (it.questionNumber > 0) it.questionNumber else Int.MAX_VALUE })
                                } else list
                            }
                            val subLanguages = resolveSupportedLanguages(subQuestions, doc)
                            val updatedConfig = baseConfig.copy(
                                questions = subQuestions,
                                languages = subLanguages,
                                totalQuestionsCount = maxOf(expectedTotal, subQuestions.size)
                            )
                            if (subQuestions.size >= expectedTotal) {
                                cacheLoadedConfig(updatedConfig, doc.id, cleanKey, cleanRawKey)
                                resumeOrStart(updatedConfig, initialLanguage)
                                onPostLoad(doc.id)
                            } else {
                                checkAlternateTestsDocOrFinish(updatedConfig)
                            }
                        } else {
                            checkAlternateTestsDocOrFinish(baseConfig)
                        }
                    }

                    val questionsCol = doc.reference.collection("questions")
                    questionsCol.get(com.google.firebase.firestore.Source.CACHE)
                        .addOnSuccessListener { cacheSnap ->
                            if (cacheSnap != null && cacheSnap.size() >= expectedTotal && cacheSnap.size() > baseConfig.questions.size) {
                                handleQuestionsSubSnap(cacheSnap)
                            } else {
                                questionsCol.get(com.google.firebase.firestore.Source.SERVER)
                                    .addOnSuccessListener { serverSnap ->
                                        handleQuestionsSubSnap(serverSnap ?: cacheSnap)
                                    }
                                    .addOnFailureListener {
                                        handleQuestionsSubSnap(cacheSnap)
                                    }
                            }
                        }
                        .addOnFailureListener {
                            questionsCol.get(com.google.firebase.firestore.Source.SERVER)
                                .addOnSuccessListener { serverSnap ->
                                    handleQuestionsSubSnap(serverSnap)
                                }
                                .addOnFailureListener {
                                    checkAlternateTestsDocOrFinish(baseConfig)
                                }
                        }
                }

                fun applyContentDataDocAndContinue(contentDoc: DocumentSnapshot?) {
                    if (contentDoc != null && contentDoc.exists()) {
                        val (contentQs, discoveredLangs) = extractQuestionsFromSnapshot(contentDoc, config.subject)
                        if (contentQs.size > config.questions.size) {
                            val resolvedLangs = resolveSupportedLanguages(contentQs, doc, discoveredLangs)
                            val mergedConfig = config.copy(
                                questions = contentQs,
                                languages = resolvedLangs,
                                totalQuestionsCount = maxOf(expectedTotal, contentQs.size)
                            )
                            if (contentQs.size >= expectedTotal || contentQs.isNotEmpty()) {
                                cacheLoadedConfig(mergedConfig, doc.id, cleanKey, cleanRawKey)
                                resumeOrStart(mergedConfig, initialLanguage)
                                onPostLoad(doc.id)
                                return
                            }
                            queryQuestionsSubcollection(mergedConfig)
                            return
                        }
                    }
                    queryQuestionsSubcollection(config)
                }

                // Step 1 of Dual-Storage: Check `tests/{testId}/content/data` (Source.CACHE first, then Source.SERVER)
                val contentDataRef = doc.reference.collection("content").document("data")
                contentDataRef.get(com.google.firebase.firestore.Source.CACHE)
                    .addOnSuccessListener { cacheContentDoc ->
                        if (cacheContentDoc != null && cacheContentDoc.exists()) {
                            val (cachedContentQs, _) = extractQuestionsFromSnapshot(cacheContentDoc, config.subject)
                            if (cachedContentQs.isNotEmpty() && cachedContentQs.size >= expectedTotal) {
                                applyContentDataDocAndContinue(cacheContentDoc)
                            } else {
                                contentDataRef.get(com.google.firebase.firestore.Source.SERVER)
                                    .addOnSuccessListener { serverContentDoc ->
                                        applyContentDataDocAndContinue(
                                            if (serverContentDoc != null && serverContentDoc.exists()) serverContentDoc else cacheContentDoc
                                        )
                                    }
                                    .addOnFailureListener {
                                        applyContentDataDocAndContinue(cacheContentDoc)
                                    }
                            }
                        } else {
                            contentDataRef.get(com.google.firebase.firestore.Source.SERVER)
                                .addOnSuccessListener { serverContentDoc ->
                                    applyContentDataDocAndContinue(serverContentDoc)
                                }
                                .addOnFailureListener {
                                    applyContentDataDocAndContinue(null)
                                }
                        }
                    }
                    .addOnFailureListener {
                        contentDataRef.get(com.google.firebase.firestore.Source.SERVER)
                            .addOnSuccessListener { serverContentDoc ->
                                applyContentDataDocAndContinue(serverContentDoc)
                            }
                            .addOnFailureListener {
                                applyContentDataDocAndContinue(null)
                            }
                    }
            }
        } else {
            val title = doc.getString("title") ?: doc.getString("testTitle") ?: doc.getString("paperName") ?: doc.getString("name") ?: doc.id
            val subject = doc.getString("subject") ?: "General"
            val fallbackQs = generateSampleQuestions(title, subject)
            val fallbackConfig = MockTestConfig(
                testId = doc.id,
                title = title,
                durationSeconds = 60 * 60,
                languages = listOf(LanguageUtils.ENGLISH),
                questions = fallbackQs,
                subject = subject
            )
            resumeOrStart(fallbackConfig, initialLanguage)
        }
    }

    private fun generateSampleQuestions(testTitle: String, subject: String): List<MockTestQuestion> {
        return listOf(
            MockTestQuestion(
                id = "q1",
                baseId = "q1",
                subject = subject,
                textByLang = mapOf(
                    LanguageUtils.ENGLISH to "Which Article of the Indian Constitution provides for the Right to Constitutional Remedies?",
                    LanguageUtils.HINDI to "भारतीय संविधान का कौन सा अनुच्छेद संवैधानिक उपचारों का अधिकार प्रदान करता है?"
                ),
                optionsByLang = mapOf(
                    LanguageUtils.ENGLISH to listOf("Article 19", "Article 21", "Article 32", "Article 44"),
                    LanguageUtils.HINDI to listOf("अनुच्छेद 19", "अनुच्छेद 21", "अनुच्छेद 32", "अनुच्छेद 44")
                ),
                correctOptionIndex = 2,
                explanationByLang = mapOf(
                    LanguageUtils.ENGLISH to "Article 32 is termed the 'Heart and Soul of the Constitution' by Dr. B.R. Ambedkar.",
                    LanguageUtils.HINDI to "अनुच्छेद 32 को डॉ. बी.आर. अंबेडकर द्वारा 'संविधान का हृदय और आत्मा' कहा गया है।"
                )
            ),
            MockTestQuestion(
                id = "q2",
                baseId = "q2",
                subject = subject,
                textByLang = mapOf(
                    LanguageUtils.ENGLISH to "Who founded the Maurya Empire in ancient India?",
                    LanguageUtils.HINDI to "प्राचीन भारत में मौर्य साम्राज्य की स्थापना किसने की?"
                ),
                optionsByLang = mapOf(
                    LanguageUtils.ENGLISH to listOf("Ashoka", "Chandragupta Maurya", "Bindusara", "Harsha"),
                    LanguageUtils.HINDI to listOf("अशोक", "चंद्रगुप्त मौर्य", "बिंदुसार", "हर्ष")
                ),
                correctOptionIndex = 1,
                explanationByLang = mapOf(
                    LanguageUtils.ENGLISH to "Chandragupta Maurya founded the Maurya Empire in 322 BCE with the guidance of Chanakya.",
                    LanguageUtils.HINDI to "चंद्रगुप्त मौर्य ने 322 ईसा पूर्व में चाणक्य के मार्गदर्शन में मौर्य साम्राज्य की स्थापना की।"
                )
            ),
            MockTestQuestion(
                id = "q3",
                baseId = "q3",
                subject = subject,
                textByLang = mapOf(
                    LanguageUtils.ENGLISH to "Which is the longest river in peninsular India?",
                    LanguageUtils.HINDI to "प्रायद्वीपीय भारत की सबसे लंबी नदी कौन सी है?"
                ),
                optionsByLang = mapOf(
                    LanguageUtils.ENGLISH to listOf("Krishna", "Godavari", "Mahanadi", "Cauvery"),
                    LanguageUtils.HINDI to listOf("कृष्णा", "गोदावरी", "महानदी", "कावेरी")
                ),
                correctOptionIndex = 1,
                explanationByLang = mapOf(
                    LanguageUtils.ENGLISH to "Godavari is the largest peninsular river and is often referred to as Dakshin Ganga.",
                    LanguageUtils.HINDI to "गोदावरी सबसे बड़ी प्रायद्वीपीय नदी है और इसे अक्सर दक्षिण गंगा कहा जाता है।"
                )
            ),
            MockTestQuestion(
                id = "q4",
                baseId = "q4",
                subject = subject,
                textByLang = mapOf(
                    LanguageUtils.ENGLISH to "What does 'Repo Rate' stand for?",
                    LanguageUtils.HINDI to "'रेपो रेट' का क्या अर्थ है?"
                ),
                optionsByLang = mapOf(
                    LanguageUtils.ENGLISH to listOf(
                        "Rate at which RBI lends short-term money to commercial banks",
                        "Rate at which commercial banks deposit funds with RBI",
                        "Long-term borrowing rate of central government",
                        "Exchange rate between Rupee and US Dollar"
                    ),
                    LanguageUtils.HINDI to listOf(
                        "वह दर जिस पर RBI वाणिज्यिक बैंकों को अल्पकालिक धन उधार देता है",
                        "वह दर जिस पर वाणिज्यिक बैंक RBI के पास धन जमा करते हैं",
                        "केंद्र सरकार की दीर्घकालिक उधारी दर",
                        "रुपये और अमेरिकी डॉलर के बीच विनिमय दर"
                    )
                ),
                correctOptionIndex = 0,
                explanationByLang = mapOf(
                    LanguageUtils.ENGLISH to "Repo Rate is the rate at which the central bank (RBI) lends money to commercial banks against securities.",
                    LanguageUtils.HINDI to "रेपो दर वह दर है जिस पर केंद्रीय बैंक (RBI) वाणिज्यिक बैंकों को प्रतिभूतियों के बदले पैसा उधार देता है।"
                )
            ),
            MockTestQuestion(
                id = "q5",
                baseId = "q5",
                subject = subject,
                textByLang = mapOf(
                    LanguageUtils.ENGLISH to "If EXAM is coded as 5-24-1-13, what is the code for ACE?",
                    LanguageUtils.HINDI to "यदि EXAM को 5-24-1-13 के रूप में कोडित किया गया है, तो ACE के लिए कोड क्या है?"
                ),
                optionsByLang = mapOf(
                    LanguageUtils.ENGLISH to listOf("1-3-5", "1-2-3", "2-4-6", "3-5-7"),
                    LanguageUtils.HINDI to listOf("1-3-5", "1-2-3", "2-4-6", "3-5-7")
                ),
                correctOptionIndex = 0,
                explanationByLang = mapOf(
                    LanguageUtils.ENGLISH to "Each letter is represented by its English alphabetical position: A=1, C=3, E=5.",
                    LanguageUtils.HINDI to "प्रत्येक अक्षर को उसके अंग्रेजी वर्णमाला स्थान द्वारा दर्शाया जाता है: A=1, C=3, E=5."
                )
            )
        )
    }

    private fun resumeOrStart(config: MockTestConfig, initialLanguage: String? = null) {
        _testConfig.value = config

        // Determine language: initialLanguage, stored preference, or test default
        val prefLang = prefs.getString("global_selected_language", null)
        val candidate = initialLanguage ?: prefLang ?: config.languages.firstOrNull() ?: "English"
        val chosenLang = if (config.languages.any { LanguageUtils.matchesLanguage(it, candidate) }) {
            config.languages.first { LanguageUtils.matchesLanguage(it, candidate) }
        } else {
            config.languages.firstOrNull() ?: "English"
        }

        val filtered = config.getQuestionsForLanguage(chosenLang)
        _activeQuestions.value = filtered

        val cleanConfigId = config.testId.removePrefix("firestore_")
        val pausedJsonStr = prefs.getString("paused_test_${config.testId}", null)
            ?: prefs.getString("paused_test_$cleanConfigId", null)
            ?: prefs.getString("paused_test_firestore_$cleanConfigId", null)
            ?: prefs.getString("paused_test", null)
        var resumedState: TestState? = null

        if (pausedJsonStr != null) {
            try {
                val json = JSONObject(pausedJsonStr)
                val savedTestId = json.optString("testId", "")
                if (savedTestId == config.testId || config.testId.contains(savedTestId) || savedTestId.contains(config.testId)) {
                    val answersJson = json.optJSONObject("answers") ?: JSONObject()
                    val answersMap = mutableMapOf<String, Int>()
                    answersJson.keys().forEach { key ->
                        answersMap[key] = answersJson.getInt(key)
                    }

                    val statusesJson = json.optJSONObject("statuses") ?: JSONObject()
                    val statusesMap = mutableMapOf<String, QuestionStatus>()
                    statusesJson.keys().forEach { key ->
                        try {
                            statusesMap[key] = QuestionStatus.valueOf(statusesJson.getString(key))
                        } catch (_: Exception) {}
                    }

                    val rawSavedLang = json.optString("language", chosenLang)
                    val validSavedLang = if (config.languages.any { LanguageUtils.matchesLanguage(it, rawSavedLang) }) {
                        config.languages.first { LanguageUtils.matchesLanguage(it, rawSavedLang) }
                    } else {
                        chosenLang
                    }
                    resumedState = TestState(
                        testId = config.testId,
                        timeLeftSeconds = json.optInt("timeLeftSeconds", config.durationSeconds),
                        currentQuestionIndex = json.optInt("currentIndex", 0).coerceIn(0, (filtered.size - 1).coerceAtLeast(0)),
                        answers = answersMap,
                        questionStatuses = statusesMap,
                        isPaused = true,
                        isCompleted = false,
                        currentLanguage = validSavedLang
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (resumedState != null) {
            _testState.value = resumedState
            _activeQuestions.value = config.getQuestionsForLanguage(resumedState.currentLanguage)
        } else {
            val initialStatuses = mutableMapOf<String, QuestionStatus>()
            filtered.forEach { q ->
                initialStatuses[q.id] = QuestionStatus.NOT_VISITED
                initialStatuses[q.baseId] = QuestionStatus.NOT_VISITED
            }
            if (filtered.isNotEmpty()) {
                initialStatuses[filtered[0].id] = QuestionStatus.UNANSWERED
                initialStatuses[filtered[0].baseId] = QuestionStatus.UNANSWERED
            }

            _testState.value = TestState(
                testId = config.testId,
                timeLeftSeconds = config.durationSeconds,
                currentQuestionIndex = 0,
                answers = emptyMap(),
                questionStatuses = initialStatuses,
                isPaused = false,
                isCompleted = false,
                currentLanguage = chosenLang
            )
        }
    }

    /**
     * Extracts and orders questions from any Firestore DocumentSnapshot (either the legacy root `tests/{testId}`
     * document or the dedicated `tests/{testId}/content/data` subcollection document).
     */
    private fun extractQuestionsFromSnapshot(
        sourceDoc: DocumentSnapshot,
        fallbackSubject: String = ""
    ): Pair<List<MockTestQuestion>, Set<String>> {
        val parsedQuestions = mutableListOf<MockTestQuestion>()
        val discoveredLanguages = mutableSetOf<String>()

        val rootKeys = listOf(
            "questions_en" to LanguageUtils.ENGLISH,
            "questions_english" to LanguageUtils.ENGLISH,
            "questionsEn" to LanguageUtils.ENGLISH,
            "questions_hi" to LanguageUtils.HINDI,
            "questions_hindi" to LanguageUtils.HINDI,
            "questionsHi" to LanguageUtils.HINDI,
            "questions_pa" to LanguageUtils.PUNJABI,
            "questions_punjabi" to LanguageUtils.PUNJABI,
            "questionsPa" to LanguageUtils.PUNJABI,
            "questions_mr" to LanguageUtils.MARATHI,
            "questions_marathi" to LanguageUtils.MARATHI,
            "questionsMr" to LanguageUtils.MARATHI,
            "questions_bn" to LanguageUtils.BENGALI,
            "questions_bengali" to LanguageUtils.BENGALI,
            "questionsBn" to LanguageUtils.BENGALI,
            "questions_gu" to LanguageUtils.GUJARATI,
            "questions_gujarati" to LanguageUtils.GUJARATI,
            "questionsGu" to LanguageUtils.GUJARATI,
            "questions_ta" to LanguageUtils.TAMIL,
            "questions_tamil" to LanguageUtils.TAMIL,
            "questionsTa" to LanguageUtils.TAMIL,
            "questions_te" to LanguageUtils.TELUGU,
            "questions_telugu" to LanguageUtils.TELUGU,
            "questionsTe" to LanguageUtils.TELUGU,
            "questions_kn" to LanguageUtils.KANNADA,
            "questions_kannada" to LanguageUtils.KANNADA,
            "questionsKn" to LanguageUtils.KANNADA,
            "questions_ml" to LanguageUtils.MALAYALAM,
            "questions_malayalam" to LanguageUtils.MALAYALAM,
            "questionsMl" to LanguageUtils.MALAYALAM,
            "questions_or" to LanguageUtils.ODIA,
            "questions_od" to LanguageUtils.ODIA,
            "questions_odia" to LanguageUtils.ODIA,
            "questionsOr" to LanguageUtils.ODIA,
            "questions_ur" to LanguageUtils.URDU,
            "questions_urdu" to LanguageUtils.URDU,
            "questionsUr" to LanguageUtils.URDU,
            "questions_as" to LanguageUtils.ASSAMESE,
            "questions_assamese" to LanguageUtils.ASSAMESE,
            "questionsAs" to LanguageUtils.ASSAMESE,
            "questions_sa" to LanguageUtils.SANSKRIT,
            "questions_sanskrit" to LanguageUtils.SANSKRIT,
            "questionsSa" to LanguageUtils.SANSKRIT
        )

        val candidateLists = mutableListOf<List<MockTestQuestion>>()

        val rootLanguageQuestions = mutableListOf<MockTestQuestion>()
        for ((key, langName) in rootKeys) {
            val list = sourceDoc.get(key) as? List<*>
            if (!list.isNullOrEmpty()) {
                list.forEachIndexed { idx, qObj ->
                    if (qObj is Map<*, *>) {
                        val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                        rootLanguageQuestions.add(parsed)
                        discoveredLanguages.addAll(parsed.textByLang.keys)
                    }
                }
            }
        }
        if (rootLanguageQuestions.isNotEmpty()) {
            candidateLists.add(rootLanguageQuestions)
        }

        val questionsRawTop = sourceDoc.get("questions")
        if (questionsRawTop is Map<*, *>) {
            val mapLanguageQuestions = mutableListOf<MockTestQuestion>()
            questionsRawTop.forEach { (langKey, listObj) ->
                val langName = LanguageUtils.normalizeLanguage(langKey?.toString())
                discoveredLanguages.add(langName)
                if (listObj is List<*>) {
                    listObj.forEachIndexed { idx, qObj ->
                        if (qObj is Map<*, *>) {
                            val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                            mapLanguageQuestions.add(parsed)
                            discoveredLanguages.addAll(parsed.textByLang.keys)
                        }
                    }
                }
            }
            if (mapLanguageQuestions.isNotEmpty()) {
                candidateLists.add(mapLanguageQuestions)
            }
        }

        val questionFieldKeys = listOf(
            "questions", "questionsJson", "questions_json",
            "questionList", "testQuestions", "questionsList", "mcqs", "data", "items"
        )

        for (fieldKey in questionFieldKeys) {
            val questionsRaw = sourceDoc.get(fieldKey)
            if (questionsRaw is List<*> && questionsRaw.isNotEmpty()) {
                val listQuestions = mutableListOf<MockTestQuestion>()
                questionsRaw.forEachIndexed { idx, qObj ->
                    if (qObj is Map<*, *>) {
                        val parsed = parseSingleQuestionMap(qObj, idx, specificLang = null)
                        listQuestions.add(parsed)
                        discoveredLanguages.addAll(parsed.textByLang.keys)
                    }
                }
                if (listQuestions.isNotEmpty()) {
                    candidateLists.add(listQuestions)
                }
            } else if (questionsRaw is String && questionsRaw.trim().startsWith("[")) {
                try {
                    val jsonArr = org.json.JSONArray(questionsRaw.trim())
                    val jsonQuestions = mutableListOf<MockTestQuestion>()
                    for (i in 0 until jsonArr.length()) {
                        val obj = jsonArr.optJSONObject(i) ?: continue
                        @Suppress("UNCHECKED_CAST")
                        val map = (jsonValueToKotlin(obj) as? Map<String, Any?>) ?: continue
                        val parsed = parseSingleQuestionMap(map, i, specificLang = null)
                        jsonQuestions.add(parsed)
                        discoveredLanguages.addAll(parsed.textByLang.keys)
                    }
                    if (jsonQuestions.isNotEmpty()) {
                        candidateLists.add(jsonQuestions)
                    }
                } catch (_: Exception) {}
            }
        }

        val bestQuestions = candidateLists.maxByOrNull { list ->
            val uniqueCount = list.map { it.baseId }.distinct().size
            uniqueCount * 10000 + list.size
        }.orEmpty()
        parsedQuestions.addAll(bestQuestions)

        val defaultFallbackSection = fallbackSubject.split(",").firstOrNull()?.trim().orEmpty().ifBlank { fallbackSubject }
        val sanitizedQuestions = if (defaultFallbackSection.isNotBlank()) {
            parsedQuestions.map { q ->
                if (q.subject.isBlank() || q.subject.equals("General", ignoreCase = true) || q.subject.equals("Pass", ignoreCase = true)) {
                    q.copy(subject = defaultFallbackSection)
                } else q
            }
        } else {
            parsedQuestions
        }

        val orderedQuestions = if (sanitizedQuestions.any { it.questionNumber > 0 }) {
            sanitizedQuestions.sortedWith(
                compareBy<MockTestQuestion> { if (it.questionNumber > 0) it.questionNumber else Int.MAX_VALUE }
            )
        } else {
            sanitizedQuestions
        }

        return Pair(orderedQuestions, discoveredLanguages)
    }

    /**
     * Parses Firestore `tests` document supporting:
     * 1) Root questions arrays by language (questions_en, questions_hi, questionsEn, etc.)
     * 2) Root questions Map ({ "en": [...], "hi": [...] })
     * 3) `questions` array of objects (`questionNumber`, `questionText`, `options`, `correctAnswer`, `explanation`, `section`)
     * 4) `questionsJson` (JSON string of array of question objects)
     */
    private fun parseFirestoreDoc(doc: DocumentSnapshot): MockTestConfig? {
        try {
            val testId = doc.id
            val title = doc.getString("title")
                ?: doc.getString("testTitle")
                ?: doc.getString("paperName")
                ?: doc.getString("name")
                ?: "Unnamed Test"

            val parsedQuestions = mutableListOf<MockTestQuestion>()
            val discoveredLanguages = mutableSetOf<String>()

            // 1. Check for language-specific question arrays at root across all 14+ supported languages
            val rootKeys = listOf(
                "questions_en" to LanguageUtils.ENGLISH,
                "questions_english" to LanguageUtils.ENGLISH,
                "questionsEn" to LanguageUtils.ENGLISH,
                "questions_hi" to LanguageUtils.HINDI,
                "questions_hindi" to LanguageUtils.HINDI,
                "questionsHi" to LanguageUtils.HINDI,
                "questions_pa" to LanguageUtils.PUNJABI,
                "questions_punjabi" to LanguageUtils.PUNJABI,
                "questionsPa" to LanguageUtils.PUNJABI,
                "questions_mr" to LanguageUtils.MARATHI,
                "questions_marathi" to LanguageUtils.MARATHI,
                "questionsMr" to LanguageUtils.MARATHI,
                "questions_bn" to LanguageUtils.BENGALI,
                "questions_bengali" to LanguageUtils.BENGALI,
                "questionsBn" to LanguageUtils.BENGALI,
                "questions_gu" to LanguageUtils.GUJARATI,
                "questions_gujarati" to LanguageUtils.GUJARATI,
                "questionsGu" to LanguageUtils.GUJARATI,
                "questions_ta" to LanguageUtils.TAMIL,
                "questions_tamil" to LanguageUtils.TAMIL,
                "questionsTa" to LanguageUtils.TAMIL,
                "questions_te" to LanguageUtils.TELUGU,
                "questions_telugu" to LanguageUtils.TELUGU,
                "questionsTe" to LanguageUtils.TELUGU,
                "questions_kn" to LanguageUtils.KANNADA,
                "questions_kannada" to LanguageUtils.KANNADA,
                "questionsKn" to LanguageUtils.KANNADA,
                "questions_ml" to LanguageUtils.MALAYALAM,
                "questions_malayalam" to LanguageUtils.MALAYALAM,
                "questionsMl" to LanguageUtils.MALAYALAM,
                "questions_or" to LanguageUtils.ODIA,
                "questions_od" to LanguageUtils.ODIA,
                "questions_odia" to LanguageUtils.ODIA,
                "questionsOr" to LanguageUtils.ODIA,
                "questions_ur" to LanguageUtils.URDU,
                "questions_urdu" to LanguageUtils.URDU,
                "questionsUr" to LanguageUtils.URDU,
                "questions_as" to LanguageUtils.ASSAMESE,
                "questions_assamese" to LanguageUtils.ASSAMESE,
                "questionsAs" to LanguageUtils.ASSAMESE,
                "questions_sa" to LanguageUtils.SANSKRIT,
                "questions_sanskrit" to LanguageUtils.SANSKRIT,
                "questionsSa" to LanguageUtils.SANSKRIT
            )

            val candidateLists = mutableListOf<List<MockTestQuestion>>()

            // 1. Check for language-specific question arrays at root across all 14+ supported languages
            val rootLanguageQuestions = mutableListOf<MockTestQuestion>()
            for ((key, langName) in rootKeys) {
                val list = doc.get(key) as? List<*>
                if (!list.isNullOrEmpty()) {
                    list.forEachIndexed { idx, qObj ->
                        if (qObj is Map<*, *>) {
                            val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                            rootLanguageQuestions.add(parsed)
                            discoveredLanguages.addAll(parsed.textByLang.keys)
                        }
                    }
                }
            }
            if (rootLanguageQuestions.isNotEmpty()) {
                candidateLists.add(rootLanguageQuestions)
            }

            // 2. Check if 'questions' field is a Map with language keys: { "en": [...], "hi": [...] }
            val questionsRawTop = doc.get("questions")
            if (questionsRawTop is Map<*, *>) {
                val mapLanguageQuestions = mutableListOf<MockTestQuestion>()
                questionsRawTop.forEach { (langKey, listObj) ->
                    val langName = LanguageUtils.normalizeLanguage(langKey?.toString())
                    discoveredLanguages.add(langName)
                    if (listObj is List<*>) {
                        listObj.forEachIndexed { idx, qObj ->
                            if (qObj is Map<*, *>) {
                                val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                                mapLanguageQuestions.add(parsed)
                                discoveredLanguages.addAll(parsed.textByLang.keys)
                            }
                        }
                    }
                }
                if (mapLanguageQuestions.isNotEmpty()) {
                    candidateLists.add(mapLanguageQuestions)
                }
            }

            // 3. Check for questions array or JSON string in `questions`, `questionsJson`, etc.
            val questionFieldKeys = listOf(
                "questions", "questionsJson", "questions_json",
                "questionList", "testQuestions", "questionsList", "mcqs", "data", "items"
            )

            for (fieldKey in questionFieldKeys) {
                val questionsRaw = doc.get(fieldKey)
                if (questionsRaw is List<*> && questionsRaw.isNotEmpty()) {
                    val listQuestions = mutableListOf<MockTestQuestion>()
                    questionsRaw.forEachIndexed { idx, qObj ->
                        if (qObj is Map<*, *>) {
                            val parsed = parseSingleQuestionMap(qObj, idx, specificLang = null)
                            listQuestions.add(parsed)
                            discoveredLanguages.addAll(parsed.textByLang.keys)
                        }
                    }
                    if (listQuestions.isNotEmpty()) {
                        candidateLists.add(listQuestions)
                    }
                } else if (questionsRaw is String && questionsRaw.trim().startsWith("[")) {
                    // JSON string (e.g. `questionsJson`)
                    try {
                        val jsonArr = org.json.JSONArray(questionsRaw.trim())
                        val jsonQuestions = mutableListOf<MockTestQuestion>()
                        for (i in 0 until jsonArr.length()) {
                            val obj = jsonArr.optJSONObject(i) ?: continue
                            @Suppress("UNCHECKED_CAST")
                            val map = (jsonValueToKotlin(obj) as? Map<String, Any?>) ?: continue
                            val parsed = parseSingleQuestionMap(map, i, specificLang = null)
                            jsonQuestions.add(parsed)
                            discoveredLanguages.addAll(parsed.textByLang.keys)
                        }
                        if (jsonQuestions.isNotEmpty()) {
                            candidateLists.add(jsonQuestions)
                        }
                    } catch (_: Exception) {}
                }
            }

            val bestQuestions = candidateLists.maxByOrNull { list ->
                val uniqueCount = list.map { it.baseId }.distinct().size
                uniqueCount * 10000 + list.size
            }.orEmpty()
            parsedQuestions.addAll(bestQuestions)

            val finalLanguages = resolveSupportedLanguages(parsedQuestions, doc, discoveredLanguages)

            val durationMinutesDoc = doc.getSafeLong("timeLimitMinutes", "durationMinutes", "duration", "timeLimit", "time")
            val durationSeconds = if (durationMinutesDoc != null && durationMinutesDoc > 0) {
                durationMinutesDoc.toInt() * 60
            } else {
                val durationStr = (doc.getString("durationFormatted") ?: doc.getString("duration") ?: "60 mins").trim()
                var sec = 3600
                try {
                    val match = Regex("(\\d+)").find(durationStr)
                    if (match != null) {
                        sec = match.groupValues[1].toInt().coerceAtLeast(1) * 60
                    }
                } catch (_: Exception) {}
                sec
            }

            val marksPerCorrect = (
                doc.getSafeDouble("positiveMarks", "marksPerQuestion", "marksPerCorrect", "correctMarks", "marks")
                    ?: 1.0
                ).coerceAtLeast(0.1)

            val rawNegativeMarks = kotlin.math.abs(
                doc.getSafeDouble("negativeMarks", "negativeMarking", "penalty", "penaltyPerWrong", "marksPerIncorrect", "wrongMarks")
                    ?: 0.0
            )
            val explicitHasNeg = try {
                doc.getBoolean("hasNegativeMarking")
                    ?: doc.getBoolean("isNegativeMarking")
                    ?: doc.getBoolean("enableNegativeMarking")
            } catch (_: Exception) {
                null
            }
            val hasNegativeMarking = explicitHasNeg ?: (rawNegativeMarks > 0.0)
            val negativeMarks = if (hasNegativeMarking) rawNegativeMarks else 0.0

            val totalQuestionsFromField = doc.getSafeLong("totalQuestions", "questionCount", "questionsCount", "numQuestions")?.toInt()
            val effectiveQuestionCount = maxOf(parsedQuestions.size, totalQuestionsFromField ?: 0).coerceAtLeast(1)

            val totalMarks = (
                doc.getSafeDouble("totalMarks", "maximumMarks", "maxMarks")
                    ?: (effectiveQuestionCount * marksPerCorrect)
                ).coerceAtLeast(1.0)

            val testType = (doc.getString("folderType") ?: doc.getString("testFormat") ?: doc.getString("testType") ?: doc.getString("type") ?: "Mock Test")
                .trim()
                .takeIf { !it.equals("Pass", ignoreCase = true) }
                ?: "Mock Test"

            val qArrayRaw = FolderStructureSyncService.extractQuestionsListFromDoc(doc)
            val examFallback = (doc.getString("examName") ?: doc.getString("exam") ?: "").trim()
            val subExamFallback = (doc.getString("subExamName") ?: doc.getString("subExam") ?: doc.getString("folderName") ?: "").trim()
            val testNumber = (doc.getSafeLong("testNumber", "setNumber", "paperNumber", "order", "sortOrder") ?: 0L).toInt()

            val cleanSubject = FolderStructureSyncService.extractSubjectFromDoc(doc, qArrayRaw, examFallback, subExamFallback)
            val cleanTopic = FolderStructureSyncService.extractTopicFromDoc(doc, qArrayRaw, cleanSubject, examFallback, subExamFallback)
            val resolvedTitle = FolderStructureSyncService.resolveProperTestTitle(
                doc = doc,
                cleanSubject = cleanSubject,
                cleanTopic = cleanTopic,
                testNumber = testNumber,
                fallbackExamName = examFallback,
                fallbackSubExamName = subExamFallback
            ).ifBlank { title }

            // Preserve individual question `section` if present; only fallback to cleanSubject if question has no section/subject
            val defaultFallbackSection = cleanSubject.split(",").firstOrNull()?.trim().orEmpty().ifBlank { cleanSubject }
            val sanitizedQuestions = if (defaultFallbackSection.isNotBlank()) {
                parsedQuestions.map { q ->
                    if (q.subject.isBlank() || q.subject.equals("General", ignoreCase = true) || q.subject.equals("Pass", ignoreCase = true)) {
                        q.copy(subject = defaultFallbackSection)
                    } else q
                }
            } else {
                parsedQuestions
            }

            // Strict sequential question order: NEVER shuffle questions.
            // Sort by questionNumber ascending if present, otherwise preserve exact array index sequence.
            val orderedQuestions = if (sanitizedQuestions.any { it.questionNumber > 0 }) {
                sanitizedQuestions.sortedWith(
                    compareBy<MockTestQuestion> { if (it.questionNumber > 0) it.questionNumber else Int.MAX_VALUE }
                )
            } else {
                sanitizedQuestions
            }

            val folderPath = (
                doc.getString("fullFolderPath")
                    ?: doc.getString("shortFolderPath")
                    ?: doc.getString("cleanFolderPath")
                    ?: doc.getString("folderPath")
                    ?: doc.getString("fullPath")
                    ?: ""
                ).trim()
            val folderFirestorePath = (doc.getString("folderFirestorePath") ?: doc.getString("firestorePath") ?: "").trim()

            return MockTestConfig(
                testId = testId,
                title = resolvedTitle,
                durationSeconds = durationSeconds,
                languages = finalLanguages,
                questions = orderedQuestions,
                marksPerCorrect = marksPerCorrect,
                negativeMarks = negativeMarks,
                hasNegativeMarking = hasNegativeMarking,
                totalMarks = totalMarks,
                totalQuestionsCount = effectiveQuestionCount,
                testType = testType,
                subject = cleanSubject.ifBlank { "General" },
                topic = cleanTopic,
                folderPath = folderPath,
                folderFirestorePath = folderFirestorePath,
                showCalculator = (doc.getBoolean("showCalculator") ?: doc.getBoolean("hasCalculator") ?: doc.getBoolean("enableCalculator") ?: false)
            )
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Resolves the exact list of languages supported by a test strictly from the languages
     * genuinely present in its question texts (supporting 1 to 14+ languages dynamically).
     */
    private fun resolveSupportedLanguages(
        questions: List<MockTestQuestion>,
        doc: DocumentSnapshot? = null,
        discoveredLanguages: Set<String> = emptySet()
    ): List<String> {
        val standardOrder = LanguageUtils.ALL_SUPPORTED_LANGUAGES

        val rawDocLanguages = buildList {
            if (doc != null) {
                (doc.get("languages") as? List<*>)?.forEach { item ->
                    item?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        add(LanguageUtils.normalizeLanguage(it))
                    }
                }
                listOf("language", "medium", "testLanguage", "defaultLanguage", "lang").forEach { key ->
                    doc.getString(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.split(",", "/", "|", "&").map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
                            add(LanguageUtils.normalizeLanguage(part))
                        }
                    }
                }
            }
        }.distinct()

        if (questions.isNotEmpty()) {
            val allCandidateLangs = (
                standardOrder +
                questions.flatMap { it.textByLang.keys } +
                discoveredLanguages +
                rawDocLanguages
            ).map { LanguageUtils.normalizeLanguage(it) }.distinct()

            // A language is genuinely supported by the test if either:
            // - the test has separate per-language question arrays for that language, OR
            // - at least 20% of questions (or at least 3 questions, or all questions if total <= 3) contain genuine script in that language
            val minThreshold = when {
                questions.size <= 3 -> 1
                questions.size <= 10 -> 2
                else -> maxOf(3, (questions.size * 0.15).toInt())
            }
            val verifiedFromQuestions = allCandidateLangs.filter { lang ->
                val count = questions.count { q -> q.hasExplicitLanguage(lang) }
                count >= minThreshold || (count > 0 && rawDocLanguages.any { LanguageUtils.matchesLanguage(it, lang) })
            }

            if (verifiedFromQuestions.isNotEmpty()) {
                return verifiedFromQuestions
            }

            val anyVerified = allCandidateLangs.filter { lang ->
                questions.any { q -> q.hasExplicitLanguage(lang) }
            }
            if (anyVerified.isNotEmpty()) {
                return anyVerified
            }
        }

        if (rawDocLanguages.isNotEmpty()) {
            return rawDocLanguages
        }

        return listOf(LanguageUtils.ENGLISH)
    }

    private fun extractFieldLanguageSuffix(fieldKey: String, prefixes: List<String>): String? {
        val trimmed = fieldKey.trim()
        val lower = trimmed.lowercase( java.util.Locale.ROOT )
        for (prefix in prefixes) {
            val pLower = prefix.lowercase(java.util.Locale.ROOT)
            if (lower.startsWith("${pLower}_")) {
                val token = lower.removePrefix("${pLower}_")
                LanguageUtils.parseKnownLanguageToken(token)?.let { return it }
            } else if (lower.startsWith(pLower) && lower.length > pLower.length) {
                val remainder = trimmed.substring(prefix.length)
                if (remainder.first().isUpperCase()) {
                    LanguageUtils.parseKnownLanguageToken(remainder)?.let { return it }
                }
            } else if (lower.endsWith("_$pLower")) {
                val token = lower.removeSuffix("_$pLower")
                LanguageUtils.parseKnownLanguageToken(token)?.let { return it }
            } else if (lower.endsWith(pLower) && lower.length > pLower.length) {
                val token = lower.removeSuffix(pLower)
                LanguageUtils.parseKnownLanguageToken(token)?.let { return it }
            }
        }
        return null
    }

    private val suffixLangRegex = Regex(
        "(_en|_hi|_pa|_mr|_bn|_gu|_ta|_te|_kn|_ml|_or|_od|_ur|_as|_sa|_english|_hindi|_punjabi|_marathi|_bengali|_gujarati|_tamil|_telugu|_kannada|_malayalam|_odia|_urdu|_assamese|_sanskrit)$",
        RegexOption.IGNORE_CASE
    )

    private fun parseSingleQuestionMap(
        qObj: Map<*, *>,
        index: Int,
        specificLang: String? = null
    ): MockTestQuestion {
        val rawId = (qObj["id"] ?: qObj["questionId"] ?: qObj["questionNumber"] ?: "q${index + 1}").toString()
        val baseId = rawId.replace(suffixLangRegex, "")
        // Prioritize `section` / `sectionName` first so section tabs in active test screen reflect the exact question section
        val rawSubj = (
            qObj["section"]
                ?: qObj["sectionName"]
                ?: qObj["subject"]
                ?: qObj["subjectName"]
                ?: qObj["category"]
                ?: "General"
            ).toString().trim()
        val subject = if (rawSubj.isBlank() || rawSubj.equals("Pass", ignoreCase = true) || rawSubj.equals("Approved", ignoreCase = true)) "General" else rawSubj

        // Check if question explicitly defines its language
        val itemLang = specificLang
            ?: qObj["language"]?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: qObj["lang"]?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: qObj["locale"]?.toString()?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

        val rawSpecificLanguage = itemLang?.let { LanguageUtils.normalizeLanguage(it) }

        // Parse Question Text & Options & Explanations across 14+ languages dynamically
        val textMap = LinkedHashMap<String, String>()
        val optionsMap = LinkedHashMap<String, List<String>>()
        val expMap = LinkedHashMap<String, String>()

        fun addDetectedText(rawText: String, hintedLang: String? = null) {
            val clean = rawText.trim()
            if (clean.isEmpty() || clean.equals("null", ignoreCase = true) || clean.equals("undefined", ignoreCase = true)) return
            val detected = LanguageUtils.detectScriptsInText(clean, hintedLang)
            if (detected.isNotEmpty()) {
                for (lang in detected) {
                    val extracted = LanguageUtils.extractLanguageText(clean, lang).trim()
                    if (extracted.isNotEmpty() && LanguageUtils.doesTextHaveScriptForLanguage(extracted, lang)) {
                        textMap[lang] = extracted
                    }
                }
            } else if (!LanguageUtils.hasLatin(clean) && !LanguageUtils.hasIndicScript(clean)) {
                // Purely numerical/symbolic math expression with no letters of any script
                if (textMap.isEmpty()) {
                    val targetLang = hintedLang ?: rawSpecificLanguage ?: LanguageUtils.ENGLISH
                    textMap[targetLang] = clean
                }
            }
        }

        val textObj = qObj["textByLang"] ?: qObj["text"] ?: qObj["question"] ?: qObj["questionText"] ?: qObj["question_text"] ?: qObj["title"]
        if (textObj is Map<*, *>) {
            textObj.forEach { (k, v) ->
                val l = LanguageUtils.normalizeLanguage(k.toString())
                if (v is Map<*, *>) {
                    val nestedQ = (v["question"] ?: v["text"] ?: v["questionText"])?.toString()?.trim().orEmpty()
                    if (nestedQ.isNotEmpty()) addDetectedText(nestedQ, hintedLang = l)
                } else {
                    val str = v?.toString()?.trim().orEmpty()
                    if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) {
                        addDetectedText(str, hintedLang = l)
                    }
                }
            }
        } else if (textObj is String) {
            addDetectedText(textObj, hintedLang = rawSpecificLanguage)
        }

        // Also check nested translations / languages / multiLang map if present on qObj
        listOf("translations", "languages", "multiLang", "languageData", "i18n").forEach { transKey ->
            val transObj = qObj[transKey]
            if (transObj is Map<*, *>) {
                transObj.forEach { (langKey, langVal) ->
                    val l = LanguageUtils.parseKnownLanguageToken(langKey?.toString())
                        ?: LanguageUtils.normalizeLanguage(langKey?.toString())
                    if (langVal is Map<*, *>) {
                        val qStr = (langVal["question"] ?: langVal["questionText"] ?: langVal["text"])?.toString()?.trim().orEmpty()
                        if (qStr.isNotEmpty()) addDetectedText(qStr, hintedLang = l)
                    } else if (langVal is String && langVal.isNotBlank()) {
                        addDetectedText(langVal, hintedLang = l)
                    }
                }
            }
        }

        // Scan all keys of qObj for language-specific question text fields (e.g. question_en, question_hi, question_pa, question_mr, question_bn, etc.)
        val questionPrefixes = listOf("questionText", "question_text", "question", "text", "q")
        for ((kObj, vObj) in qObj) {
            val kStr = kObj?.toString()?.trim().orEmpty()
            if (kStr.isEmpty() || vObj == null) continue
            val matchedLang = extractFieldLanguageSuffix(kStr, questionPrefixes)
            if (matchedLang != null && vObj is String) {
                val s = vObj.trim()
                if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) {
                    addDetectedText(s, hintedLang = matchedLang)
                }
            }
        }

        // Determine effective specificLanguage: only set if single language
        val itemSpecificLanguage = when {
            textMap.size == 1 -> textMap.keys.first()
            textMap.size > 1 -> null
            else -> rawSpecificLanguage
        }

        if (textMap.isEmpty()) {
            val fallbackLang = itemSpecificLanguage ?: LanguageUtils.ENGLISH
            textMap[fallbackLang] = "Question ${index + 1}"
        }

        // Parse Options
        val optsObj = qObj["optionsByLang"] ?: qObj["options"] ?: qObj["choices"] ?: qObj["answers"] ?: qObj["optionsList"]

        fun assignOptionListByDetectedScripts(rawList: List<String>, hintedLang: String? = null) {
            val cleanList = rawList.map { it.trim() }
            if (cleanList.all { it.isEmpty() || it.equals("null", ignoreCase = true) }) return
            val joined = cleanList.joinToString("\n")
            val detected = LanguageUtils.detectScriptsInText(joined, hintedLang)
            if (detected.isNotEmpty()) {
                for (lang in detected) {
                    // Only add a language from options if the question text ALSO supports that language
                    // (or if textMap is empty). This prevents English units/words in options like "15% Loss"
                    // from adding English to a Punjabi/Hindi question!
                    if (textMap.isNotEmpty() && !textMap.containsKey(lang)) {
                        continue
                    }
                    optionsMap[lang] = cleanList.map { LanguageUtils.extractLanguageText(it, lang) }
                }
            }
            if (hintedLang != null && textMap.containsKey(hintedLang) && !optionsMap.containsKey(hintedLang)) {
                optionsMap[hintedLang] = cleanList.map { LanguageUtils.extractLanguageText(it, hintedLang) }
            }
            // Ensure every language in textMap gets options if options are script-neutral or shared (e.g. numbers, "15% Loss")
            if (optionsMap.isEmpty() && textMap.isNotEmpty()) {
                for (qLang in textMap.keys) {
                    optionsMap[qLang] = cleanList
                }
            }
        }

        if (optsObj is Map<*, *>) {
            val isOptionKeyMap = optsObj.keys.any { it.toString().uppercase() in listOf("A", "B", "C", "D", "1", "2", "3", "4", "OPTIONA", "OPTIONB") }
            if (isOptionKeyMap) {
                val optList = mutableListOf<String>()
                listOf("A", "B", "C", "D", "1", "2", "3", "4").forEach { k ->
                    val v = optsObj[k] ?: optsObj[k.lowercase()] ?: optsObj["Option $k"] ?: optsObj["option$k"]
                    if (v != null && optList.size < 4) optList.add(v.toString())
                }
                if (optList.isNotEmpty()) {
                    assignOptionListByDetectedScripts(optList, hintedLang = itemSpecificLanguage)
                }
            } else {
                optsObj.forEach { (k, v) ->
                    val l = LanguageUtils.normalizeLanguage(k.toString())
                    if (v is List<*>) {
                        val list = v.mapNotNull { it?.toString()?.trim() }.filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        if (list.isNotEmpty()) {
                            assignOptionListByDetectedScripts(list, hintedLang = l)
                        }
                    }
                }
            }
        } else if (optsObj is List<*>) {
            if (optsObj.firstOrNull() is Map<*, *>) {
                val tempLangOpts = LinkedHashMap<String, MutableList<String>>()
                optsObj.forEach { optMap ->
                    if (optMap is Map<*, *>) {
                        optMap.forEach { (lang, text) ->
                            val str = text?.toString()?.trim().orEmpty()
                            if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) {
                                val l = LanguageUtils.normalizeLanguage(lang.toString())
                                tempLangOpts.getOrPut(l) { mutableListOf() }.add(str)
                            }
                        }
                    }
                }
                tempLangOpts.forEach { (k, v) ->
                    if (v.isNotEmpty()) assignOptionListByDetectedScripts(v, hintedLang = k)
                }
            } else {
                val strList = optsObj.map { it?.toString()?.trim().orEmpty() }.filter { it.isNotEmpty() }
                if (strList.isNotEmpty()) {
                    assignOptionListByDetectedScripts(strList, hintedLang = itemSpecificLanguage)
                }
            }
        }

        // Check nested translations map for options & explanations
        listOf("translations", "languages", "multiLang", "languageData", "i18n").forEach { transKey ->
            val transObj = qObj[transKey]
            if (transObj is Map<*, *>) {
                transObj.forEach { (langKey, langVal) ->
                    val l = LanguageUtils.parseKnownLanguageToken(langKey?.toString())
                        ?: LanguageUtils.normalizeLanguage(langKey?.toString())
                    if (langVal is Map<*, *>) {
                        val oRaw = langVal["options"] ?: langVal["choices"]
                        if (oRaw is List<*>) {
                            val list = oRaw.mapNotNull { it?.toString()?.trim() }.filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                            if (list.isNotEmpty()) assignOptionListByDetectedScripts(list, hintedLang = l)
                        }
                        val eStr = (langVal["explanation"] ?: langVal["solution"])?.toString()?.trim().orEmpty()
                        if (eStr.isNotEmpty() && !eStr.equals("null", ignoreCase = true)) expMap[l] = eStr
                    }
                }
            }
        }

        // Check if options are individual keys: optionA, optionB, optionC, optionD
        if (optionsMap.isEmpty()) {
            val optA = qObj["optionA"] ?: qObj["option_a"] ?: qObj["option1"] ?: qObj["optA"] ?: qObj["opt1"] ?: qObj["a"] ?: qObj["A"]
            val optB = qObj["optionB"] ?: qObj["option_b"] ?: qObj["option2"] ?: qObj["optB"] ?: qObj["opt2"] ?: qObj["b"] ?: qObj["B"]
            val optC = qObj["optionC"] ?: qObj["option_c"] ?: qObj["option3"] ?: qObj["optC"] ?: qObj["opt3"] ?: qObj["c"] ?: qObj["C"]
            val optD = qObj["optionD"] ?: qObj["option_d"] ?: qObj["option4"] ?: qObj["optD"] ?: qObj["opt4"] ?: qObj["d"] ?: qObj["D"]
            if (optA != null && optB != null) {
                val list = listOfNotNull(optA.toString(), optB.toString(), optC?.toString(), optD?.toString())
                assignOptionListByDetectedScripts(list, hintedLang = itemSpecificLanguage)
            }
        }

        // Dynamically scan all keys of qObj for language-specific option lists (e.g. options_en, options_hi, options_pa, options_mr, etc.)
        val optionPrefixes = listOf("options", "choices", "answers")
        for ((kObj, vObj) in qObj) {
            val kStr = kObj?.toString()?.trim().orEmpty()
            if (kStr.isEmpty() || vObj == null) continue
            val matchedLang = extractFieldLanguageSuffix(kStr, optionPrefixes)
            if (matchedLang != null && vObj is List<*>) {
                val list = vObj.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() && !s.equals("null", true) } }
                if (list.isNotEmpty()) {
                    assignOptionListByDetectedScripts(list, hintedLang = matchedLang)
                }
            }
        }

        // Individual language-specific option keys (optionA_<lang>..optionD_<lang>)
        val langSuffixTokens = listOf("en", "english", "hi", "hindi", "pa", "pun", "punjabi", "mr", "marathi", "bn", "bengali", "gu", "gujarati", "ta", "tamil", "te", "telugu", "kn", "kannada", "ml", "malayalam", "or", "od", "odia", "ur", "urdu", "as", "assamese", "sa", "sanskrit")
        for (tok in langSuffixTokens) {
            val normLang = LanguageUtils.normalizeLanguage(tok)
            if (!textMap.containsKey(normLang)) continue
            val capTok = tok.replaceFirstChar { it.uppercase() }
            val oA = qObj["optionA_$tok"] ?: qObj["optionA$capTok"] ?: qObj["option_a_$tok"]
            val oB = qObj["optionB_$tok"] ?: qObj["optionB$capTok"] ?: qObj["option_b_$tok"]
            if (oA != null && oB != null) {
                val oC = qObj["optionC_$tok"] ?: qObj["optionC$capTok"] ?: qObj["option_c_$tok"]
                val oD = qObj["optionD_$tok"] ?: qObj["optionD$capTok"] ?: qObj["option_d_$tok"]
                val list = listOfNotNull(oA.toString(), oB.toString(), oC?.toString(), oD?.toString())
                assignOptionListByDetectedScripts(list, hintedLang = normLang)
            }
        }

        if (optionsMap.isEmpty()) {
            val defaultLangs = if (textMap.isNotEmpty()) textMap.keys else setOf(itemSpecificLanguage ?: LanguageUtils.ENGLISH)
            for (l in defaultLangs) {
                optionsMap[l] = listOf("Option A", "Option B", "Option C", "Option D")
            }
        } else {
            // Ensure every language in textMap also has options mapped if only one option list was provided
            val firstOptList = optionsMap.values.first()
            for (qLang in textMap.keys) {
                if (!optionsMap.containsKey(qLang)) {
                    optionsMap[qLang] = firstOptList.map { LanguageUtils.extractLanguageText(it, qLang) }
                }
            }
        }

        // Parse Correct Option Index
        val rawCorrect = qObj["correctAnswerIndex"]
            ?: qObj["correctAnswerLetter"]
            ?: qObj["correctOptionIndex"]
            ?: qObj["correctOption"]
            ?: qObj["correct_option"]
            ?: qObj["correctAnswer"]
            ?: qObj["correct_answer"]
            ?: qObj["answer"]
            ?: qObj["correct"]
            ?: qObj["ans"]

        val correctOptionIndex = when (rawCorrect) {
            is Number -> {
                val num = rawCorrect.toInt()
                if (num in 0..3) num else (num - 1).coerceIn(0, 3)
            }
            is String -> {
                val rawTrim = rawCorrect.trim()
                val upper = rawTrim.uppercase()
                val currentOpts = optionsMap.values.firstOrNull() ?: emptyList()
                val exactOptionIdx = currentOpts.indexOfFirst { it.trim().equals(rawTrim, ignoreCase = true) }
                if (exactOptionIdx >= 0 && upper !in listOf("A", "B", "C", "D", "OPTION A", "OPTION B", "OPTION C", "OPTION D")) {
                    exactOptionIdx
                } else {
                    when (upper) {
                        "A", "OPTION A", "OPTIONA", "(A)", "OPTION 1", "0" -> 0
                        "B", "OPTION B", "OPTIONB", "(B)", "OPTION 2" -> 1
                        "C", "OPTION C", "OPTIONC", "(C)", "OPTION 3" -> 2
                        "D", "OPTION D", "OPTIOND", "(D)", "OPTION 4" -> 3
                        "1" -> if (exactOptionIdx >= 0) exactOptionIdx else 0
                        "2" -> if (exactOptionIdx >= 0) exactOptionIdx else 1
                        "3" -> if (exactOptionIdx >= 0) exactOptionIdx else 2
                        "4" -> if (exactOptionIdx >= 0) exactOptionIdx else 3
                        else -> if (exactOptionIdx >= 0) exactOptionIdx else 0
                    }
                }
            }
            else -> 0
        }

        // Parse Explanation / Solution
        val expObj = qObj["explanationByLang"]
            ?: qObj["explanation"]
            ?: qObj["solution"]
            ?: qObj["answerExplanation"]
            ?: qObj["detailedSolution"]
            ?: qObj["explanationText"]
            ?: qObj["hint"]
            ?: qObj["rationale"]
        if (expObj is Map<*, *>) {
            expObj.forEach { (k, v) ->
                val l = LanguageUtils.normalizeLanguage(k.toString())
                val str = v?.toString()?.trim().orEmpty()
                if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) expMap[l] = str
            }
        } else if (expObj is String) {
            val expStr = expObj.trim()
            if (expStr.isNotEmpty() && !expStr.equals("null", ignoreCase = true)) {
                val expScripts = LanguageUtils.detectScriptsInText(expStr)
                if (expScripts.isNotEmpty()) {
                    for (lang in expScripts) {
                        expMap[lang] = LanguageUtils.extractLanguageText(expStr, lang)
                    }
                } else if (itemSpecificLanguage != null) {
                    expMap[itemSpecificLanguage] = expStr
                } else {
                    for (qLang in textMap.keys) {
                        expMap[qLang] = expStr
                    }
                }
            }
        }
        val expPrefixes = listOf("explanation", "solution", "rationale", "hint")
        for ((kObj, vObj) in qObj) {
            val kStr = kObj?.toString()?.trim().orEmpty()
            if (kStr.isEmpty() || vObj == null) continue
            val matchedLang = extractFieldLanguageSuffix(kStr, expPrefixes)
            if (matchedLang != null && vObj is String) {
                val s = vObj.trim()
                if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) {
                    expMap[matchedLang] = s
                }
            }
        }

        // Parse Question Image URL: imageUrl, fallback to questionImageUrl or image
        val imageUrl = (
            qObj["imageUrl"]
                ?: qObj["questionImageUrl"]
                ?: qObj["image"]
                ?: qObj["questionImage"]
                ?: qObj["videoUrl"]
                ?: qObj["questionVideoUrl"]
                ?: qObj["questionVideo"]
                ?: qObj["clipUrl"]
                ?: qObj["img"]
                ?: qObj["pic"]
                ?: qObj["photo"]
            )?.toString()?.trim().orEmpty()

        // Parse Option Images (List of 4 strings for Options A, B, C, D)
        val parsedOptionImages = mutableListOf<String>()
        val rawOptionImages = qObj["optionImages"] ?: qObj["optionImageUrls"] ?: qObj["choiceImages"]
        if (rawOptionImages is List<*>) {
            rawOptionImages.forEach { img ->
                parsedOptionImages.add(img?.toString()?.trim().orEmpty())
            }
        } else if (rawOptionImages is Map<*, *>) {
            listOf("A", "B", "C", "D").forEach { k ->
                val v = rawOptionImages[k] ?: rawOptionImages[k.lowercase()] ?: rawOptionImages["option$k"] ?: rawOptionImages["option_$k"]
                parsedOptionImages.add(v?.toString()?.trim().orEmpty())
            }
        }

        if (parsedOptionImages.isEmpty()) {
            val optAImg = (qObj["optionA_image"] ?: qObj["optionAImageUrl"] ?: qObj["optionAImage"] ?: qObj["option1_image"] ?: qObj["optAImage"] ?: qObj["option_a_image"])?.toString()?.trim().orEmpty()
            val optBImg = (qObj["optionB_image"] ?: qObj["optionBImageUrl"] ?: qObj["optionBImage"] ?: qObj["option2_image"] ?: qObj["optBImage"] ?: qObj["option_b_image"])?.toString()?.trim().orEmpty()
            val optCImg = (qObj["optionC_image"] ?: qObj["optionCImageUrl"] ?: qObj["optionCImage"] ?: qObj["option3_image"] ?: qObj["optCImage"] ?: qObj["option_c_image"])?.toString()?.trim().orEmpty()
            val optDImg = (qObj["optionD_image"] ?: qObj["optionDImageUrl"] ?: qObj["optionDImage"] ?: qObj["option4_image"] ?: qObj["optDImage"] ?: qObj["option_d_image"])?.toString()?.trim().orEmpty()
            if (optAImg.isNotBlank() || optBImg.isNotBlank() || optCImg.isNotBlank() || optDImg.isNotBlank()) {
                parsedOptionImages.add(optAImg)
                parsedOptionImages.add(optBImg)
                parsedOptionImages.add(optCImg)
                parsedOptionImages.add(optDImg)
            }
        }

        val questionNumber = (qObj["questionNumber"] as? Number)?.toInt()
            ?: (qObj["qNumber"] as? Number)?.toInt()
            ?: (qObj["number"] as? Number)?.toInt()
            ?: (qObj["order"] as? Number)?.toInt()
            ?: (index + 1)

        val explanationImageUrl = (
            qObj["explanationImageUrl"]
                ?: qObj["solutionImageUrl"]
                ?: qObj["explanationVideoUrl"]
                ?: qObj["solutionVideoUrl"]
                ?: qObj["videoUrl"]
                ?: qObj["solutionVideo"]
                ?: qObj["explanationVideo"]
                ?: qObj["video"]
                ?: qObj["clipUrl"]
                ?: qObj["solutionClipUrl"]
                ?: qObj["explanationClipUrl"]
                ?: qObj["animationUrl"]
                ?: qObj["solutionAnimationUrl"]
                ?: qObj["mediaUrl"]
                ?: qObj["solutionMediaUrl"]
                ?: qObj["explanationMediaUrl"]
                ?: qObj["explanationImage"]
                ?: qObj["solutionImage"]
                ?: qObj["expImage"]
                ?: qObj["solImage"]
            )?.toString()?.trim().orEmpty()

        return MockTestQuestion(
            id = rawId,
            baseId = baseId,
            subject = subject,
            specificLanguage = itemSpecificLanguage,
            textByLang = textMap,
            optionsByLang = optionsMap,
            correctOptionIndex = correctOptionIndex,
            explanationByLang = expMap,
            imageUrl = imageUrl,
            optionImages = parsedOptionImages,
            explanationImageUrl = explanationImageUrl,
            questionNumber = questionNumber
        )
    }

    private fun parseJson(jsonString: String): MockTestConfig {
        val root = JSONObject(jsonString)
        val langsArray = root.getJSONArray("languages")
        val languages = List(langsArray.length()) { LanguageUtils.normalizeLanguage(langsArray.getString(it)) }

        val qArray = root.getJSONArray("questions")
        val questions = List(qArray.length()) { i ->
            val qJson = qArray.getJSONObject(i)

            val textJson = qJson.optJSONObject("text") ?: JSONObject()
            val textMap = mutableMapOf<String, String>()
            textJson.keys().forEach { k ->
                textMap[LanguageUtils.normalizeLanguage(k)] = textJson.getString(k)
            }

            val optsJson = qJson.optJSONObject("options") ?: JSONObject()
            val optsMap = mutableMapOf<String, List<String>>()
            optsJson.keys().forEach { lang ->
                val arr = optsJson.getJSONArray(lang)
                optsMap[LanguageUtils.normalizeLanguage(lang)] = List(arr.length()) { arr.getString(it) }
            }

            val expJson = qJson.optJSONObject("explanation") ?: JSONObject()
            val expMap = mutableMapOf<String, String>()
            expJson.keys().forEach { k ->
                expMap[LanguageUtils.normalizeLanguage(k)] = expJson.getString(k)
            }

            val qId = qJson.optString("id", "q${i + 1}")
            val qImg = qJson.optString("imageUrl",
                qJson.optString("questionImageUrl",
                    qJson.optString("image",
                        qJson.optString("videoUrl",
                            qJson.optString("questionVideoUrl",
                                qJson.optString("clipUrl", "")
                            )
                        )
                    )
                )
            )
            val expImg = qJson.optString("explanationImageUrl",
                qJson.optString("solutionImageUrl",
                    qJson.optString("explanationVideoUrl",
                        qJson.optString("solutionVideoUrl",
                            qJson.optString("videoUrl",
                                qJson.optString("solutionVideo",
                                    qJson.optString("explanationVideo",
                                        qJson.optString("video",
                                            qJson.optString("clipUrl",
                                                qJson.optString("solutionClipUrl",
                                                    qJson.optString("explanationClipUrl",
                                                        qJson.optString("mediaUrl",
                                                            qJson.optString("solutionMediaUrl",
                                                                qJson.optString("explanationMediaUrl",
                                                                    qJson.optString("explanationImage",
                                                                        qJson.optString("solutionImage", "")
                                                                    )
                                                                )
                                                            )
                                                        )
                                                    )
                                                )
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
            val optImgArr = qJson.optJSONArray("optionImages") ?: qJson.optJSONArray("optionImageUrls")
            val optImgs = mutableListOf<String>()
            if (optImgArr != null) {
                for (j in 0 until optImgArr.length()) optImgs.add(optImgArr.optString(j, ""))
            }
            val qNum = qJson.optInt("questionNumber", i + 1)

            MockTestQuestion(
                id = qId,
                baseId = qId,
                subject = qJson.optString("subject", "General"),
                specificLanguage = null,
                textByLang = textMap,
                optionsByLang = optsMap,
                correctOptionIndex = when {
                    qJson.has("correctAnswerIndex") -> qJson.optInt("correctAnswerIndex", 0)
                    qJson.has("correctAnswerLetter") -> {
                        when (qJson.optString("correctAnswerLetter").trim().uppercase()) {
                            "A", "1" -> 0
                            "B", "2" -> 1
                            "C", "3" -> 2
                            "D", "4" -> 3
                            else -> 0
                        }
                    }
                    qJson.has("correctOptionIndex") -> qJson.optInt("correctOptionIndex", 0)
                    qJson.has("correctAnswer") -> {
                        val s = qJson.optString("correctAnswer").trim().uppercase()
                        when (s) {
                            "A", "1" -> 0
                            "B", "2" -> 1
                            "C", "3" -> 2
                            "D", "4" -> 3
                            else -> qJson.optInt("correctAnswer", 0)
                        }
                    }
                    else -> 0
                },
                explanationByLang = expMap,
                imageUrl = qImg,
                optionImages = optImgs,
                explanationImageUrl = expImg,
                questionNumber = qNum
            )
        }

        val orderedQuestions = if (questions.any { it.questionNumber > 0 }) {
            questions.sortedWith(
                compareBy<MockTestQuestion> { if (it.questionNumber > 0) it.questionNumber else Int.MAX_VALUE }
            )
        } else {
            questions
        }

        val marksPerQ = root.optDouble("marksPerCorrect", root.optDouble("marksPerQuestion", 1.0))
        val negMarks = root.optDouble("negativeMarks", root.optDouble("negativeMarking", 0.0))
        val totalMarks = root.optDouble("totalMarks", orderedQuestions.size * marksPerQ)
        val testType = root.optString("testType", root.optString("type", "Mock Test"))
        val subject = root.optString("subject", "General")

        return MockTestConfig(
            testId = root.getString("testId"),
            title = root.getString("title"),
            durationSeconds = root.getInt("durationSeconds"),
            languages = languages,
            questions = orderedQuestions,
            marksPerCorrect = marksPerQ,
            negativeMarks = negMarks,
            totalMarks = totalMarks,
            testType = testType,
            subject = subject
        )
    }

    /**
     * Changes language dynamically:
     * - Validates against config.languages so unavailable languages can never become active
     * - Re-filters questions strictly for the chosen language
     * - Preserves student's answers seamlessly across languages
     */
    fun setLanguage(lang: String) {
        val rawCanonical = LanguageUtils.normalizeLanguage(lang)
        val config = _testConfig.value
        val canonical = if (config != null && config.languages.isNotEmpty()) {
            config.languages.firstOrNull { LanguageUtils.matchesLanguage(it, rawCanonical) }
                ?: config.languages.first()
        } else {
            rawCanonical
        }
        if (config != null) {
            val currentQ = _activeQuestions.value.getOrNull(_testState.value.currentQuestionIndex)
            val filtered = config.getQuestionsForLanguage(canonical)
            _activeQuestions.value = filtered

            // Find the matching question in the new language to stay on the exact same question
            val newIndex = if (currentQ != null) {
                val idx = filtered.indexOfFirst { it.baseId == currentQ.baseId || it.id == currentQ.id }
                if (idx >= 0) idx else _testState.value.currentQuestionIndex
            } else {
                _testState.value.currentQuestionIndex
            }
            val safeIndex = newIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
            _testState.value = _testState.value.copy(
                currentLanguage = canonical,
                currentQuestionIndex = safeIndex
            )
        } else {
            _testState.value = _testState.value.copy(currentLanguage = canonical)
        }
        prefs.edit().putString("global_selected_language", canonical).apply()
    }

    fun tickTimer() {
        val st = _testState.value
        if (!st.isCompleted && !st.isPaused && st.timeLeftSeconds > 0) {
            val remaining = st.timeLeftSeconds - 1
            _testState.value = st.copy(timeLeftSeconds = remaining)
            if (remaining <= 0) {
                submitTest()
            }
        }
    }

    fun pauseTest() {
        val st = _testState.value
        if (st.testId.isBlank() || st.isCompleted) return
        _testState.value = st.copy(isPaused = true)

        val json = JSONObject()
        json.put("testId", st.testId)
        json.put("timeLeftSeconds", st.timeLeftSeconds)
        json.put("currentIndex", st.currentQuestionIndex)
        json.put("language", st.currentLanguage)

        val answersJson = JSONObject()
        st.answers.forEach { (k, v) -> answersJson.put(k, v) }
        json.put("answers", answersJson)

        val statusesJson = JSONObject()
        st.questionStatuses.forEach { (k, v) -> statusesJson.put(k, v.name) }
        json.put("statuses", statusesJson)

        val jsonStr = json.toString()
        val cleanId = st.testId.removePrefix("firestore_")
        prefs.edit()
            .putString("paused_test", jsonStr)
            .putString("paused_test_${st.testId}", jsonStr)
            .putString("paused_test_$cleanId", jsonStr)
            .putString("paused_test_firestore_$cleanId", jsonStr)
            .apply()
        _pausedStateVersion.value += 1
    }

    fun unpauseTest() {
        val st = _testState.value
        val cleanId = st.testId.removePrefix("firestore_")
        _testState.value = st.copy(isPaused = false)
        prefs.edit()
            .remove("paused_test")
            .remove("paused_test_${st.testId}")
            .remove("paused_test_$cleanId")
            .remove("paused_test_firestore_$cleanId")
            .apply()
        _pausedStateVersion.value += 1
    }

    fun selectOption(questionId: String, optionIndex: Int) {
        val st = _testState.value
        val questions = _activeQuestions.value
        val q = questions.firstOrNull { it.id == questionId || it.baseId == questionId }

        val newAnswers = st.answers.toMutableMap()
        newAnswers[questionId] = optionIndex
        q?.let {
            newAnswers[it.id] = optionIndex
            newAnswers[it.baseId] = optionIndex
        }

        val newStatuses = st.questionStatuses.toMutableMap()
        newStatuses[questionId] = QuestionStatus.ANSWERED
        q?.let {
            newStatuses[it.id] = QuestionStatus.ANSWERED
            newStatuses[it.baseId] = QuestionStatus.ANSWERED
        }

        _testState.value = st.copy(answers = newAnswers, questionStatuses = newStatuses)
        saveActiveProgressCheckpointLocally()
    }

    /**
     * Continuously checkpoints active test state locally in SharedPreferences without marking isPaused = true,
     * ensuring 100% offline resiliency even if network fluctuates or the process is killed mid-test.
     */
    private fun saveActiveProgressCheckpointLocally() {
        val st = _testState.value
        if (st.testId.isBlank() || st.isCompleted || st.isViewingSavedResult) return
        try {
            val json = JSONObject()
            json.put("testId", st.testId)
            json.put("timeLeftSeconds", st.timeLeftSeconds)
            json.put("currentIndex", st.currentQuestionIndex)
            json.put("language", st.currentLanguage)

            val answersJson = JSONObject()
            st.answers.forEach { (k, v) -> answersJson.put(k, v) }
            json.put("answers", answersJson)

            val statusesJson = JSONObject()
            st.questionStatuses.forEach { (k, v) -> statusesJson.put(k, v.name) }
            json.put("statuses", statusesJson)

            val jsonStr = json.toString()
            val cleanId = st.testId.removePrefix("firestore_")
            prefs.edit()
                .putString("paused_test_${st.testId}", jsonStr)
                .putString("paused_test_$cleanId", jsonStr)
                .putString("paused_test_firestore_$cleanId", jsonStr)
                .apply()
        } catch (_: Exception) {}
    }

    fun clearResponse(questionId: String) {
        val st = _testState.value
        val questions = _activeQuestions.value
        val q = questions.firstOrNull { it.id == questionId || it.baseId == questionId }

        val newAnswers = st.answers.toMutableMap()
        newAnswers.remove(questionId)
        q?.let {
            newAnswers.remove(it.id)
            newAnswers.remove(it.baseId)
        }

        val newStatuses = st.questionStatuses.toMutableMap()
        newStatuses[questionId] = QuestionStatus.UNANSWERED
        q?.let {
            newStatuses[it.id] = QuestionStatus.UNANSWERED
            newStatuses[it.baseId] = QuestionStatus.UNANSWERED
        }

        _testState.value = st.copy(answers = newAnswers, questionStatuses = newStatuses)
    }

    fun markAndNext() {
        val st = _testState.value
        val questions = _activeQuestions.value
        if (questions.isEmpty()) return
        val currentQ = questions[st.currentQuestionIndex.coerceIn(0, questions.size - 1)]

        val newStatuses = st.questionStatuses.toMutableMap()
        newStatuses[currentQ.id] = QuestionStatus.MARKED_FOR_REVIEW
        newStatuses[currentQ.baseId] = QuestionStatus.MARKED_FOR_REVIEW

        val nextIdx = st.currentQuestionIndex + 1
        if (nextIdx < questions.size) {
            val nextQ = questions[nextIdx]
            val existing = newStatuses[nextQ.id] ?: newStatuses[nextQ.baseId] ?: QuestionStatus.NOT_VISITED
            if (existing == QuestionStatus.NOT_VISITED) {
                newStatuses[nextQ.id] = QuestionStatus.UNANSWERED
                newStatuses[nextQ.baseId] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = nextIdx, questionStatuses = newStatuses)
        } else {
            _testState.value = st.copy(questionStatuses = newStatuses)
        }
    }

    fun saveAndNext() {
        val st = _testState.value
        val questions = _activeQuestions.value
        if (questions.isEmpty()) return
        val currentQ = questions[st.currentQuestionIndex.coerceIn(0, questions.size - 1)]

        val newStatuses = st.questionStatuses.toMutableMap()
        val isAnswered = st.answers.containsKey(currentQ.id) || st.answers.containsKey(currentQ.baseId)
        val status = if (isAnswered) QuestionStatus.ANSWERED else QuestionStatus.UNANSWERED
        newStatuses[currentQ.id] = status
        newStatuses[currentQ.baseId] = status

        val nextIdx = st.currentQuestionIndex + 1
        if (nextIdx < questions.size) {
            val nextQ = questions[nextIdx]
            val existing = newStatuses[nextQ.id] ?: newStatuses[nextQ.baseId] ?: QuestionStatus.NOT_VISITED
            if (existing == QuestionStatus.NOT_VISITED) {
                newStatuses[nextQ.id] = QuestionStatus.UNANSWERED
                newStatuses[nextQ.baseId] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = nextIdx, questionStatuses = newStatuses)
        } else {
            _testState.value = st.copy(questionStatuses = newStatuses)
        }
    }

    fun previousQuestion() {
        val st = _testState.value
        val questions = _activeQuestions.value
        if (questions.isEmpty()) return

        if (st.currentQuestionIndex > 0) {
            val prevIdx = st.currentQuestionIndex - 1
            val prevQ = questions[prevIdx]

            val newStatuses = st.questionStatuses.toMutableMap()
            val existing = newStatuses[prevQ.id] ?: newStatuses[prevQ.baseId] ?: QuestionStatus.NOT_VISITED
            if (existing == QuestionStatus.NOT_VISITED) {
                newStatuses[prevQ.id] = QuestionStatus.UNANSWERED
                newStatuses[prevQ.baseId] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = prevIdx, questionStatuses = newStatuses)
        }
    }

    fun jumpToQuestion(index: Int) {
        val st = _testState.value
        val questions = _activeQuestions.value
        if (index in questions.indices) {
            val q = questions[index]
            val newStatuses = st.questionStatuses.toMutableMap()
            val existing = newStatuses[q.id] ?: newStatuses[q.baseId] ?: QuestionStatus.NOT_VISITED
            if (existing == QuestionStatus.NOT_VISITED) {
                newStatuses[q.id] = QuestionStatus.UNANSWERED
                newStatuses[q.baseId] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = index, questionStatuses = newStatuses)
        }
    }

    fun submitTest() {
        val eval = evaluateTest()
        val totalQuestionsCount = eval.totalQuestions
        val elapsedSeconds = eval.timeSpentSeconds
        val percentageScore = eval.percentage
        val minRealisticSeconds = (totalQuestionsCount * 2).coerceAtLeast(15)
        val isSuspectedCheat = elapsedSeconds < minRealisticSeconds && percentageScore > 85.0

        _testState.value = _testState.value.copy(
            isCompleted = true,
            isPaused = false,
            isViewingSavedResult = false,
            restoredTimeSpentSeconds = null,
            isSuspectedCheat = isSuspectedCheat
        )
        val cleanId = _testState.value.testId.removePrefix("firestore_")
        prefs.edit()
            .remove("paused_test")
            .remove("paused_test_${_testState.value.testId}")
            .remove("paused_test_$cleanId")
            .remove("paused_test_firestore_$cleanId")
            .apply()
        _pausedStateVersion.value += 1
    }

    fun restartTest(selectedLanguage: String? = null) {
        val config = _testConfig.value ?: return
        val rawChosen = selectedLanguage ?: _testState.value.currentLanguage.ifEmpty { config.languages.firstOrNull() ?: "English" }
        val rawCanonical = LanguageUtils.normalizeLanguage(rawChosen)
        val canonical = if (config.languages.isNotEmpty()) {
            config.languages.firstOrNull { LanguageUtils.matchesLanguage(it, rawCanonical) }
                ?: config.languages.first()
        } else {
            rawCanonical
        }

        val filtered = config.getQuestionsForLanguage(canonical)
        _activeQuestions.value = filtered

        val initialStatuses = mutableMapOf<String, QuestionStatus>()
        filtered.forEach {
            initialStatuses[it.id] = QuestionStatus.NOT_VISITED
            initialStatuses[it.baseId] = QuestionStatus.NOT_VISITED
        }
        if (filtered.isNotEmpty()) {
            initialStatuses[filtered[0].id] = QuestionStatus.UNANSWERED
            initialStatuses[filtered[0].baseId] = QuestionStatus.UNANSWERED
        }

        _testState.value = TestState(
            testId = config.testId,
            timeLeftSeconds = config.durationSeconds,
            currentQuestionIndex = 0,
            answers = emptyMap(),
            questionStatuses = initialStatuses,
            isPaused = false,
            isCompleted = false,
            currentLanguage = canonical,
            isViewingSavedResult = false,
            restoredTimeSpentSeconds = null,
            isSuspectedCheat = false
        )
        val cleanId = config.testId.removePrefix("firestore_")
        prefs.edit()
            .remove("paused_test")
            .remove("paused_test_${config.testId}")
            .remove("paused_test_$cleanId")
            .remove("paused_test_firestore_$cleanId")
            .apply()
        _pausedStateVersion.value += 1
    }

    data class TestEvaluation(
        val correctCount: Int,
        val incorrectCount: Int,
        val unattemptedCount: Int,
        val totalQuestions: Int,
        val score: Double,
        val maxMarks: Double,
        val percentage: Double,
        val accuracyPercentage: Int,
        val timeSpentSeconds: Int,
        val marksPerCorrect: Double,
        val negativeMarks: Double,
        val positiveMarksScored: Double,
        val negativeMarksLost: Double,
        val isSuspectedCheat: Boolean = false
    ) {
        val scoreInt: Int get() = score.toInt()
        val scoreFormatted: String get() = if (score % 1.0 == 0.0) score.toInt().toString() else String.format(java.util.Locale.US, "%.2f", score).trimEnd('0').trimEnd('.')
        val maxMarksFormatted: String get() = if (maxMarks % 1.0 == 0.0) maxMarks.toInt().toString() else String.format(java.util.Locale.US, "%.2f", maxMarks).trimEnd('0').trimEnd('.')
        val percentageFormatted: String get() = if (percentage % 1.0 == 0.0) percentage.toInt().toString() else String.format(java.util.Locale.US, "%.1f", percentage).trimEnd('0').trimEnd('.')
        val positiveMarksFormatted: String get() = if (positiveMarksScored % 1.0 == 0.0) positiveMarksScored.toInt().toString() else String.format(java.util.Locale.US, "%.2f", positiveMarksScored).trimEnd('0').trimEnd('.')
        val negativeMarksFormatted: String get() = if (negativeMarksLost % 1.0 == 0.0) negativeMarksLost.toInt().toString() else String.format(java.util.Locale.US, "%.2f", negativeMarksLost).trimEnd('0').trimEnd('.')
    }

    fun evaluateTest(): TestEvaluation {
        val st = _testState.value
        val questions = _activeQuestions.value
        val config = _testConfig.value
        val marksPerQ = config?.marksPerCorrect ?: 1.0
        val negMarks = if (config?.hasNegativeMarking == true) config.negativeMarks else 0.0
        val maxMarks = config?.totalMarks ?: (questions.size * marksPerQ)

        if (questions.isEmpty()) return TestEvaluation(0, 0, 0, 0, 0.0, maxMarks, 0.0, 0, 0, marksPerQ, negMarks, 0.0, 0.0, false)

        var correct = 0
        var incorrect = 0
        var unattempted = 0

        questions.forEachIndexed { idx, q ->
            val userAns = st.answers[q.id]
                ?: st.answers[q.baseId]
                ?: st.answers["q${idx + 1}"]
                ?: st.answers[idx.toString()]
            if (userAns == null) {
                unattempted++
            } else if (userAns == q.correctOptionIndex) {
                correct++
            } else {
                incorrect++
            }
        }

        val attempted = correct + incorrect
        val accuracy = if (attempted > 0) kotlin.math.round((correct.toDouble() / attempted) * 100.0).toInt() else 0
        val duration = config?.durationSeconds ?: 3600
        val timeSpent = st.restoredTimeSpentSeconds ?: (duration - st.timeLeftSeconds).coerceAtLeast(0)

        val positiveScored = correct * marksPerQ
        val negativeLost = incorrect * negMarks
        val rawScore = positiveScored - negativeLost
        val finalScore = rawScore.coerceAtLeast(0.0)
        val percentage = if (maxMarks > 0.0) ((finalScore / maxMarks) * 100.0).coerceIn(0.0, 100.0) else 0.0

        val totalQuestionsCount = questions.size
        val elapsedSeconds = timeSpent
        val percentageScore = percentage
        val minRealisticSeconds = (totalQuestionsCount * 2).coerceAtLeast(15)
        val isSuspectedCheat = elapsedSeconds < minRealisticSeconds && percentageScore > 85.0

        return TestEvaluation(
            correctCount = correct,
            incorrectCount = incorrect,
            unattemptedCount = unattempted,
            totalQuestions = questions.size,
            score = finalScore,
            maxMarks = maxMarks,
            percentage = percentage,
            accuracyPercentage = accuracy,
            timeSpentSeconds = timeSpent,
            marksPerCorrect = marksPerQ,
            negativeMarks = negMarks,
            positiveMarksScored = positiveScored,
            negativeMarksLost = negativeLost,
            isSuspectedCheat = isSuspectedCheat
        )
    }
}
