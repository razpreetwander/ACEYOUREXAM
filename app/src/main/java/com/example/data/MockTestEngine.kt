package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.util.LanguageUtils
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val folderFirestorePath: String = ""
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
     * Hides questions belonging to other languages.
     */
    fun getQuestionsForLanguage(targetLang: String): List<MockTestQuestion> {
        val target = LanguageUtils.normalizeLanguage(targetLang)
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
    val explanationByLang: Map<String, String> = emptyMap()
) {
    /**
     * Strictly retrieves the question text for target language.
     * Strips and hides any conflicting language text to prevent overlapping or showing multiple languages at once.
     */
    fun getTextForLanguage(lang: String): String {
        val target = LanguageUtils.normalizeLanguage(lang)
        val matched = textByLang.entries.firstOrNull { LanguageUtils.matchesLanguage(it.key, target) }?.value
        val direct = textByLang[target]
        val fallback = if (specificLanguage == null || LanguageUtils.matchesLanguage(specificLanguage, target)) {
            textByLang.values.firstOrNull()
        } else {
            null
        }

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
        val fallback = if (specificLanguage == null || LanguageUtils.matchesLanguage(specificLanguage, target)) {
            optionsByLang.values.firstOrNull()
        } else {
            null
        }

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
        val fallback = if (specificLanguage == null || LanguageUtils.matchesLanguage(specificLanguage, target)) {
            explanationByLang.values.firstOrNull()
        } else {
            null
        }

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
        // If question has language-specific keys, verify if target is supported
        if (textByLang.keys.any { LanguageUtils.matchesLanguage(it, target) }) {
            return true
        }
        // If it's a general question without language tags, keep it available
        return true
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
    val restoredTimeSpentSeconds: Int? = null
)

class MockTestEngine(private val context: Context, private val prefs: SharedPreferences) {

    private val _testConfig = MutableStateFlow<MockTestConfig?>(null)
    val testConfig: StateFlow<MockTestConfig?> = _testConfig.asStateFlow()

    private val _testState = MutableStateFlow(TestState())
    val testState: StateFlow<TestState> = _testState.asStateFlow()

    // Dynamically filtered question list based strictly on user's currentLanguage
    private val _activeQuestions = MutableStateFlow<List<MockTestQuestion>>(emptyList())
    val activeQuestions: StateFlow<List<MockTestQuestion>> = _activeQuestions.asStateFlow()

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
            if (initialLanguage != null) {
                setLanguage(initialLanguage)
            }
            return
        }

        _testConfig.value = null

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
            handleFetchedTestDoc(doc, initialLanguage)
            if (isReattemptRequested) {
                restartTest(initialLanguage)
            } else if (isViewResultRequested && repository != null) {
                val latestAttempt = repository.getLatestAttempt(cleanRawKey)
                    ?: repository.getLatestAttempt(doc.id)
                    ?: repository.getLatestAttempt(cleanKey)
                if (latestAttempt != null) {
                    val questions = _activeQuestions.value
                    val restoredAnswers = mutableMapOf<String, Int>()
                    latestAttempt.userAnswers.forEach { (k, v) ->
                        restoredAnswers[k] = v
                    }
                    // Also map by index if keys were stored as "q1", "0", etc.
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
                        testId = doc.id,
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

        // 1. Primary: Fetch strictly from 'admin_submissions' collection by document ID first
        db.collection("admin_submissions").document(cleanKey).get()
            .addOnSuccessListener { doc ->
                if (doc.exists() && FolderStructureSyncService.isDocApproved(doc)) {
                    processDoc(doc)
                } else {
                    queryApprovedAdminSubmission(db, cleanKey, cleanRawKey, ::processDoc)
                }
            }
            .addOnFailureListener {
                queryApprovedAdminSubmission(db, cleanKey, cleanRawKey, ::processDoc)
            }
    }

    private fun queryApprovedAdminSubmission(
        db: com.google.firebase.firestore.FirebaseFirestore,
        cleanKey: String,
        rawKey: String,
        onFoundDoc: (DocumentSnapshot) -> Unit
    ) {
        val candidateFields = listOf("id", "documentId", "submissionId", "testId", "title", "testTitle", "paperName")
        fun tryNextField(index: Int) {
            if (index >= candidateFields.size) {
                // Final scan of admin_submissions for matching ID/title among approved docs
                db.collection("admin_submissions").get()
                    .addOnSuccessListener { snap ->
                        val matched = snap.documents.firstOrNull { d ->
                            FolderStructureSyncService.isDocApproved(d) && (
                                d.id.equals(cleanKey, ignoreCase = true) ||
                                d.id.equals(rawKey, ignoreCase = true) ||
                                d.getString("id").equals(cleanKey, ignoreCase = true) ||
                                d.getString("documentId").equals(cleanKey, ignoreCase = true) ||
                                d.getString("title").equals(rawKey, ignoreCase = true) ||
                                d.getString("testTitle").equals(rawKey, ignoreCase = true) ||
                                d.getString("paperName").equals(rawKey, ignoreCase = true)
                            )
                        }
                        if (matched != null) {
                            onFoundDoc(matched)
                        } else {
                            val fallbackQs = generateSampleQuestions(rawKey, "General")
                            val emptyConfig = MockTestConfig(
                                testId = rawKey,
                                title = rawKey,
                                durationSeconds = 60 * 60,
                                languages = listOf("English", "Hindi"),
                                questions = fallbackQs
                            )
                            resumeOrStart(emptyConfig, null)
                        }
                    }
                    .addOnFailureListener {
                        val fallbackQs = generateSampleQuestions(rawKey, "General")
                        val emptyConfig = MockTestConfig(
                            testId = rawKey,
                            title = rawKey,
                            durationSeconds = 60 * 60,
                            languages = listOf("English", "Hindi"),
                            questions = fallbackQs
                        )
                        resumeOrStart(emptyConfig, null)
                    }
                return
            }

            val field = candidateFields[index]
            val lookupVal = if (field in listOf("id", "documentId", "submissionId", "testId")) cleanKey else rawKey
            db.collection("admin_submissions").whereEqualTo(field, lookupVal).get()
                .addOnSuccessListener { snap ->
                    val approvedDoc = snap.documents.firstOrNull { FolderStructureSyncService.isDocApproved(it) }
                    if (approvedDoc != null) {
                        onFoundDoc(approvedDoc)
                    } else {
                        tryNextField(index + 1)
                    }
                }
                .addOnFailureListener {
                    tryNextField(index + 1)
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

    private fun handleFetchedTestDoc(doc: DocumentSnapshot, initialLanguage: String?) {
        val config = try {
            parseFirestoreDoc(doc)
        } catch (e: Exception) {
            android.util.Log.e("MockTestEngine", "Error parsing Firestore test doc: ${e.message}", e)
            null
        }

        if (config != null) {
            if (config.questions.isNotEmpty()) {
                resumeOrStart(config, initialLanguage)
            } else {
                // Check if questions are inside subcollection "questions"
                doc.reference.collection("questions").get()
                    .addOnSuccessListener { subSnap ->
                        if (subSnap != null && !subSnap.isEmpty) {
                            val subQuestions = subSnap.documents.mapIndexed { idx, qDoc ->
                                parseSingleQuestionMap(qDoc.data ?: emptyMap<String, Any>(), idx)
                            }
                            val updatedConfig = config.copy(questions = subQuestions)
                            resumeOrStart(updatedConfig, initialLanguage)
                        } else {
                            val fallbackQs = generateSampleQuestions(config.title, config.subject)
                            val updatedConfig = config.copy(questions = fallbackQs)
                            resumeOrStart(updatedConfig, initialLanguage)
                        }
                    }
                    .addOnFailureListener {
                        val fallbackQs = generateSampleQuestions(config.title, config.subject)
                        val updatedConfig = config.copy(questions = fallbackQs)
                        resumeOrStart(updatedConfig, initialLanguage)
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
                languages = listOf("English", "Hindi"),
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

        val pausedJsonStr = prefs.getString("paused_test_${config.testId}", null) 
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

                    val savedLang = json.optString("language", chosenLang)
                    resumedState = TestState(
                        testId = config.testId,
                        timeLeftSeconds = json.optInt("timeLeftSeconds", config.durationSeconds),
                        currentQuestionIndex = json.optInt("currentIndex", 0).coerceIn(0, (filtered.size - 1).coerceAtLeast(0)),
                        answers = answersMap,
                        questionStatuses = statusesMap,
                        isPaused = false,
                        isCompleted = false,
                        currentLanguage = savedLang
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
     * Parses Firestore `admin_submissions` document supporting:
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

            // 1. Check for language-specific question arrays at root: e.g. questions_en, questions_hi, questions_pa
            val rootKeys = listOf(
                "questions_en" to "English",
                "questions_english" to "English",
                "questionsEn" to "English",
                "questions_hi" to "Hindi",
                "questions_hindi" to "Hindi",
                "questionsHi" to "Hindi",
                "questions_pa" to "Punjabi",
                "questions_punjabi" to "Punjabi"
            )

            var foundRootLanguageArrays = false
            for ((key, langName) in rootKeys) {
                val list = doc.get(key) as? List<*>
                if (!list.isNullOrEmpty()) {
                    foundRootLanguageArrays = true
                    discoveredLanguages.add(langName)
                    list.forEachIndexed { idx, qObj ->
                        if (qObj is Map<*, *>) {
                            val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                            parsedQuestions.add(parsed)
                        }
                    }
                }
            }

            // 2. Check if 'questions' field is a Map with language keys: { "en": [...], "hi": [...] }
            val questionsRawTop = doc.get("questions")
            if (questionsRawTop is Map<*, *>) {
                foundRootLanguageArrays = true
                questionsRawTop.forEach { (langKey, listObj) ->
                    val langName = LanguageUtils.normalizeLanguage(langKey?.toString())
                    discoveredLanguages.add(langName)
                    if (listObj is List<*>) {
                        listObj.forEachIndexed { idx, qObj ->
                            if (qObj is Map<*, *>) {
                                val parsed = parseSingleQuestionMap(qObj, idx, specificLang = langName)
                                parsedQuestions.add(parsed)
                            }
                        }
                    }
                }
            }

            // 3. Check for questions array or JSON string in `questions`, `questionsJson`, etc.
            val questionFieldKeys = listOf(
                "questions", "questionsJson", "questions_json",
                "questionList", "testQuestions", "questionsList", "mcqs", "data", "items"
            )

            if (!foundRootLanguageArrays) {
                for (fieldKey in questionFieldKeys) {
                    val questionsRaw = doc.get(fieldKey)
                    if (questionsRaw is List<*> && questionsRaw.isNotEmpty()) {
                        questionsRaw.forEachIndexed { idx, qObj ->
                            if (qObj is Map<*, *>) {
                                val parsed = parseSingleQuestionMap(qObj, idx, specificLang = null)
                                parsedQuestions.add(parsed)
                                parsed.specificLanguage?.let { discoveredLanguages.add(it) }
                                discoveredLanguages.addAll(parsed.textByLang.keys)
                                discoveredLanguages.addAll(parsed.optionsByLang.keys)
                            }
                        }
                        if (parsedQuestions.isNotEmpty()) break
                    } else if (questionsRaw is String && questionsRaw.trim().startsWith("[")) {
                        // JSON string (e.g. `questionsJson`)
                        try {
                            val jsonArr = org.json.JSONArray(questionsRaw.trim())
                            for (i in 0 until jsonArr.length()) {
                                val obj = jsonArr.optJSONObject(i) ?: continue
                                @Suppress("UNCHECKED_CAST")
                                val map = (jsonValueToKotlin(obj) as? Map<String, Any?>) ?: continue
                                val parsed = parseSingleQuestionMap(map, i, specificLang = null)
                                parsedQuestions.add(parsed)
                                parsed.specificLanguage?.let { discoveredLanguages.add(it) }
                                discoveredLanguages.addAll(parsed.textByLang.keys)
                                discoveredLanguages.addAll(parsed.optionsByLang.keys)
                            }
                            if (parsedQuestions.isNotEmpty()) break
                        } catch (_: Exception) {}
                    }
                }
            }

            // Determine test languages list
            val docLanguages = (doc.get("languages") as? List<*>)
                ?.mapNotNull { LanguageUtils.normalizeLanguage(it?.toString()) }
                ?: emptyList()

            val combined = (docLanguages + discoveredLanguages)
                .map { LanguageUtils.normalizeLanguage(it) }
                .distinct()

            val verifiedLanguages = combined.filter { lang ->
                parsedQuestions.any { q -> q.getTextForLanguage(lang).isNotBlank() }
            }

            val finalLanguages = if (verifiedLanguages.isNotEmpty()) {
                verifiedLanguages
            } else if (parsedQuestions.any { LanguageUtils.hasDevanagari(it.getTextForLanguage("Hindi")) }) {
                listOf(LanguageUtils.ENGLISH, LanguageUtils.HINDI)
            } else {
                listOf(LanguageUtils.ENGLISH)
            }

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
            val effectiveQuestionCount = if (parsedQuestions.isNotEmpty()) {
                parsedQuestions.size
            } else {
                (totalQuestionsFromField ?: 1).coerceAtLeast(1)
            }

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
                questions = sanitizedQuestions,
                marksPerCorrect = marksPerCorrect,
                negativeMarks = negativeMarks,
                hasNegativeMarking = hasNegativeMarking,
                totalMarks = totalMarks,
                totalQuestionsCount = effectiveQuestionCount,
                testType = testType,
                subject = cleanSubject.ifBlank { "General" },
                topic = cleanTopic,
                folderPath = folderPath,
                folderFirestorePath = folderFirestorePath
            )
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private fun parseSingleQuestionMap(
        qObj: Map<*, *>,
        index: Int,
        specificLang: String? = null
    ): MockTestQuestion {
        val rawId = (qObj["id"] ?: qObj["questionId"] ?: qObj["questionNumber"] ?: "q${index + 1}").toString()
        val baseId = rawId.replace(Regex("(_en|_hi|_english|_hindi|_pa)$", RegexOption.IGNORE_CASE), "")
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
            ?: qObj["language"]?.toString()
            ?: qObj["lang"]?.toString()
            ?: qObj["locale"]?.toString()

        val itemSpecificLanguage = itemLang?.let { LanguageUtils.normalizeLanguage(it) }

        // Parse Question Text
        val textMap = mutableMapOf<String, String>()
        val textObj = qObj["text"] ?: qObj["question"] ?: qObj["questionText"] ?: qObj["question_text"] ?: qObj["title"]

        if (textObj is Map<*, *>) {
            textObj.forEach { (k, v) ->
                val l = LanguageUtils.normalizeLanguage(k.toString())
                textMap[l] = v.toString()
            }
        } else if (textObj is String) {
            val s = textObj.trim()
            if (itemSpecificLanguage != null) {
                textMap[itemSpecificLanguage] = s
            } else {
                textMap[LanguageUtils.ENGLISH] = LanguageUtils.extractLanguageText(s, LanguageUtils.ENGLISH)
                if (LanguageUtils.hasDevanagari(s)) {
                    textMap[LanguageUtils.HINDI] = LanguageUtils.extractLanguageText(s, LanguageUtils.HINDI)
                }
                if (LanguageUtils.hasGurmukhi(s)) {
                    textMap[LanguageUtils.PUNJABI] = LanguageUtils.extractLanguageText(s, LanguageUtils.PUNJABI)
                }
            }
        }

        // Check separate fields like question_en, question_hi
        qObj["question_en"]?.let { textMap[LanguageUtils.ENGLISH] = it.toString() }
        qObj["question_english"]?.let { textMap[LanguageUtils.ENGLISH] = it.toString() }
        qObj["questionEn"]?.let { textMap[LanguageUtils.ENGLISH] = it.toString() }
        qObj["question_hi"]?.let { textMap[LanguageUtils.HINDI] = it.toString() }
        qObj["question_hindi"]?.let { textMap[LanguageUtils.HINDI] = it.toString() }
        qObj["questionHi"]?.let { textMap[LanguageUtils.HINDI] = it.toString() }
        qObj["question_pa"]?.let { textMap[LanguageUtils.PUNJABI] = it.toString() }

        if (textMap.isEmpty()) {
            textMap[LanguageUtils.ENGLISH] = "Question ${index + 1}"
        }

        // Parse Options
        val optionsMap = mutableMapOf<String, List<String>>()
        val optsObj = qObj["options"] ?: qObj["choices"] ?: qObj["answers"] ?: qObj["optionsList"]

        if (optsObj is Map<*, *>) {
            val isOptionKeyMap = optsObj.keys.any { it.toString().uppercase() in listOf("A", "B", "C", "D", "1", "2", "3", "4", "OPTIONA", "OPTIONB") }
            if (isOptionKeyMap) {
                val optList = mutableListOf<String>()
                listOf("A", "B", "C", "D", "1", "2", "3", "4").forEach { k ->
                    val v = optsObj[k] ?: optsObj[k.lowercase()] ?: optsObj["Option $k"] ?: optsObj["option$k"]
                    if (v != null && optList.size < 4) optList.add(v.toString())
                }
                if (optList.isNotEmpty()) {
                    if (itemSpecificLanguage != null) {
                        optionsMap[itemSpecificLanguage] = optList
                    } else {
                        optionsMap[LanguageUtils.ENGLISH] = optList.map { LanguageUtils.extractLanguageText(it, LanguageUtils.ENGLISH) }
                        if (optList.any { LanguageUtils.hasDevanagari(it) }) {
                            optionsMap[LanguageUtils.HINDI] = optList.map { LanguageUtils.extractLanguageText(it, LanguageUtils.HINDI) }
                        }
                    }
                }
            } else {
                optsObj.forEach { (k, v) ->
                    val l = LanguageUtils.normalizeLanguage(k.toString())
                    if (v is List<*>) {
                        optionsMap[l] = v.map { it.toString() }
                    }
                }
            }
        } else if (optsObj is List<*>) {
            if (optsObj.firstOrNull() is Map<*, *>) {
                val tempLangOpts = mutableMapOf<String, MutableList<String>>()
                optsObj.forEach { optMap ->
                    if (optMap is Map<*, *>) {
                        optMap.forEach { (lang, text) ->
                            val l = LanguageUtils.normalizeLanguage(lang.toString())
                            tempLangOpts.getOrPut(l) { mutableListOf() }.add(text.toString())
                        }
                    }
                }
                tempLangOpts.forEach { (k, v) -> optionsMap[k] = v }
            } else {
                val strList = optsObj.map { it.toString() }
                if (itemSpecificLanguage != null) {
                    optionsMap[itemSpecificLanguage] = strList
                } else {
                    optionsMap[LanguageUtils.ENGLISH] = strList.map { LanguageUtils.extractLanguageText(it, LanguageUtils.ENGLISH) }
                    if (strList.any { LanguageUtils.hasDevanagari(it) }) {
                        optionsMap[LanguageUtils.HINDI] = strList.map { LanguageUtils.extractLanguageText(it, LanguageUtils.HINDI) }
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
                if (itemSpecificLanguage != null) {
                    optionsMap[itemSpecificLanguage] = list
                } else {
                    optionsMap[LanguageUtils.ENGLISH] = list
                }
            }
        }

        // Check options_en, options_hi, options_pa
        (qObj["options_en"] as? List<*>)?.let { list -> optionsMap[LanguageUtils.ENGLISH] = list.map { it.toString() } }
        (qObj["options_hi"] as? List<*>)?.let { list -> optionsMap[LanguageUtils.HINDI] = list.map { it.toString() } }
        (qObj["options_pa"] as? List<*>)?.let { list -> optionsMap[LanguageUtils.PUNJABI] = list.map { it.toString() } }

        if (optionsMap.isEmpty()) {
            optionsMap[LanguageUtils.ENGLISH] = listOf("Option A", "Option B", "Option C", "Option D")
        }

        // Parse Correct Option Index
        val rawCorrect = qObj["correctOptionIndex"]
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
        val expMap = mutableMapOf<String, String>()
        val expObj = qObj["explanation"]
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
                if (str.isNotEmpty()) expMap[l] = str
            }
        } else if (expObj is String) {
            val expStr = expObj.trim()
            if (expStr.isNotEmpty()) {
                if (itemSpecificLanguage != null) {
                    expMap[itemSpecificLanguage] = expStr
                } else {
                    expMap[LanguageUtils.ENGLISH] = LanguageUtils.extractLanguageText(expStr, LanguageUtils.ENGLISH)
                    if (LanguageUtils.hasDevanagari(expStr)) {
                        expMap[LanguageUtils.HINDI] = LanguageUtils.extractLanguageText(expStr, LanguageUtils.HINDI)
                    }
                }
            }
        }
        (qObj["explanation_en"] ?: qObj["solution_en"] ?: qObj["explanationEn"])?.let {
            val s = it.toString().trim()
            if (s.isNotEmpty()) expMap[LanguageUtils.ENGLISH] = s
        }
        (qObj["explanation_hi"] ?: qObj["solution_hi"] ?: qObj["explanationHi"])?.let {
            val s = it.toString().trim()
            if (s.isNotEmpty()) expMap[LanguageUtils.HINDI] = s
        }

        return MockTestQuestion(
            id = rawId,
            baseId = baseId,
            subject = subject,
            specificLanguage = itemSpecificLanguage,
            textByLang = textMap,
            optionsByLang = optionsMap,
            correctOptionIndex = correctOptionIndex,
            explanationByLang = expMap
        )
    }

    private fun parseJson(jsonString: String): MockTestConfig {
        val root = JSONObject(jsonString)
        val langsArray = root.getJSONArray("languages")
        val languages = List(langsArray.length()) { LanguageUtils.normalizeLanguage(langsArray.getString(it)) }

        val qArray = root.getJSONArray("questions")
        val questions = List(qArray.length()) { i ->
            val qJson = qArray.getJSONObject(i)

            val textJson = qJson.getJSONObject("text")
            val textMap = mutableMapOf<String, String>()
            textJson.keys().forEach { k ->
                textMap[LanguageUtils.normalizeLanguage(k)] = textJson.getString(k)
            }

            val optsJson = qJson.getJSONObject("options")
            val optsMap = mutableMapOf<String, List<String>>()
            optsJson.keys().forEach { lang ->
                val arr = optsJson.getJSONArray(lang)
                optsMap[LanguageUtils.normalizeLanguage(lang)] = List(arr.length()) { arr.getString(it) }
            }

            val expJson = qJson.getJSONObject("explanation")
            val expMap = mutableMapOf<String, String>()
            expJson.keys().forEach { k ->
                expMap[LanguageUtils.normalizeLanguage(k)] = expJson.getString(k)
            }

            val qId = qJson.getString("id")
            MockTestQuestion(
                id = qId,
                baseId = qId,
                subject = qJson.getString("subject"),
                specificLanguage = null,
                textByLang = textMap,
                optionsByLang = optsMap,
                correctOptionIndex = qJson.getInt("correctOptionIndex"),
                explanationByLang = expMap
            )
        }

        val marksPerQ = root.optDouble("marksPerCorrect", root.optDouble("marksPerQuestion", 1.0))
        val negMarks = root.optDouble("negativeMarks", root.optDouble("negativeMarking", 0.0))
        val totalMarks = root.optDouble("totalMarks", questions.size * marksPerQ)
        val testType = root.optString("testType", root.optString("type", "Mock Test"))
        val subject = root.optString("subject", "General")

        return MockTestConfig(
            testId = root.getString("testId"),
            title = root.getString("title"),
            durationSeconds = root.getInt("durationSeconds"),
            languages = languages,
            questions = questions,
            marksPerCorrect = marksPerQ,
            negativeMarks = negMarks,
            totalMarks = totalMarks,
            testType = testType,
            subject = subject
        )
    }

    /**
     * Changes language dynamically:
     * - Re-filters questions strictly for the chosen language
     * - Preserves student's answers seamlessly across languages
     */
    fun setLanguage(lang: String) {
        val canonical = LanguageUtils.normalizeLanguage(lang)
        val config = _testConfig.value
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
        if (st.testId.isBlank()) return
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
        prefs.edit()
            .putString("paused_test", jsonStr)
            .putString("paused_test_${st.testId}", jsonStr)
            .apply()
    }

    fun unpauseTest() {
        _testState.value = _testState.value.copy(isPaused = false)
        prefs.edit().remove("paused_test").apply()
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
        _testState.value = _testState.value.copy(
            isCompleted = true,
            isPaused = false,
            isViewingSavedResult = false,
            restoredTimeSpentSeconds = null
        )
        prefs.edit().remove("paused_test").remove("paused_test_${_testState.value.testId}").apply()
    }

    fun restartTest(selectedLanguage: String? = null) {
        val config = _testConfig.value ?: return
        val chosenLang = selectedLanguage ?: _testState.value.currentLanguage.ifEmpty { config.languages.firstOrNull() ?: "English" }
        val canonical = LanguageUtils.normalizeLanguage(chosenLang)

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
            restoredTimeSpentSeconds = null
        )
        prefs.edit().remove("paused_test").remove("paused_test_${config.testId}").apply()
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
        val negativeMarksLost: Double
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

        if (questions.isEmpty()) return TestEvaluation(0, 0, 0, 0, 0.0, maxMarks, 0.0, 0, 0, marksPerQ, negMarks, 0.0, 0.0)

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
            negativeMarksLost = negativeLost
        )
    }
}
