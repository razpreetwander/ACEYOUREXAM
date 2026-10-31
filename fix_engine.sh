#!/bin/bash
cat << 'PATCH' > MockTestEngine.kt
package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.DocumentSnapshot
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class MockTestConfig(
    val testId: String,
    val title: String,
    val durationSeconds: Int,
    val languages: List<String>,
    val questions: List<MockTestQuestion>
)

data class MockTestQuestion(
    val id: String,
    val subject: String,
    val text: Map<String, String>,
    val options: Map<String, List<String>>,
    val correctOptionIndex: Int,
    val explanation: Map<String, String>
)

enum class QuestionStatus {
    NOT_VISITED,
    UNANSWERED, // Visited but no answer saved
    ANSWERED,
    MARKED_FOR_REVIEW // Marked for review (could be answered or unanswered)
}

data class TestState(
    val testId: String = "",
    val timeLeftSeconds: Int = 0,
    val currentQuestionIndex: Int = 0,
    val answers: Map<String, Int> = emptyMap(), // Question ID to selected option index
    val questionStatuses: Map<String, QuestionStatus> = emptyMap(), // Question ID to Status
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val currentLanguage: String = "English"
)

class MockTestEngine(private val context: Context, private val prefs: SharedPreferences) {

    private val _testConfig = MutableStateFlow<MockTestConfig?>(null)
    val testConfig: StateFlow<MockTestConfig?> = _testConfig.asStateFlow()

    private val _testState = MutableStateFlow(TestState())
    val testState: StateFlow<TestState> = _testState.asStateFlow()

    fun loadTestAndResumeOrStart(testId: String) {
        _testConfig.value = null

        val db = Firebase.firestore
        db.collection("tests").document(testId).get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    val config = parseFirestoreDoc(doc)
                    if (config != null) {
                        resumeOrStart(config)
                        return@addOnSuccessListener
                    }
                }
                
                // Fallback: maybe testId is actually a title
                db.collection("tests").whereEqualTo("title", testId).get()
                    .addOnSuccessListener { res ->
                        val firstDoc = res.documents.firstOrNull()
                        if (firstDoc != null) {
                            val config = parseFirestoreDoc(firstDoc)
                            if (config != null) {
                                resumeOrStart(config)
                                return@addOnSuccessListener
                            }
                        }
                        // Fallback to local
                        loadFallbackLocalTest()
                    }.addOnFailureListener {
                        loadFallbackLocalTest()
                    }
            }.addOnFailureListener {
                loadFallbackLocalTest()
            }
    }

    private fun loadFallbackLocalTest() {
        val jsonString = context.assets.open("test_data.json").bufferedReader().use { it.readText() }
        val config = parseJson(jsonString)
        resumeOrStart(config)
    }

    private fun resumeOrStart(config: MockTestConfig) {
        val pausedJsonStr = prefs.getString("paused_test", null)
        var resumedState: TestState? = null
        
        if (pausedJsonStr != null) {
            try {
                val json = JSONObject(pausedJsonStr)
                if (json.getString("testId") == config.testId) {
                    val answersJson = json.getJSONObject("answers")
                    val answersMap = mutableMapOf<String, Int>()
                    answersJson.keys().forEach { key ->
                        answersMap[key] = answersJson.getInt(key)
                    }

                    val statusesJson = json.getJSONObject("statuses")
                    val statusesMap = mutableMapOf<String, QuestionStatus>()
                    statusesJson.keys().forEach { key ->
                        statusesMap[key] = QuestionStatus.valueOf(statusesJson.getString(key))
                    }

                    resumedState = TestState(
                        testId = config.testId,
                        timeLeftSeconds = json.getInt("timeLeftSeconds"),
                        currentQuestionIndex = json.getInt("currentIndex"),
                        answers = answersMap,
                        questionStatuses = statusesMap,
                        isPaused = false,
                        isCompleted = false,
                        currentLanguage = json.getString("language")
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (resumedState != null) {
            _testState.value = resumedState
        } else {
            // Fresh state
            val initialStatuses = config.questions.associate { it.id to QuestionStatus.NOT_VISITED }.toMutableMap()
            if (config.questions.isNotEmpty()) {
                initialStatuses[config.questions[0].id] = QuestionStatus.UNANSWERED
            }
            
            _testState.value = TestState(
                testId = config.testId,
                timeLeftSeconds = config.durationSeconds,
                currentQuestionIndex = 0,
                answers = emptyMap(),
                questionStatuses = initialStatuses,
                isPaused = false,
                isCompleted = false,
                currentLanguage = config.languages.firstOrNull() ?: "English"
            )
        }
        
        _testConfig.value = config
    }

    private fun parseFirestoreDoc(doc: com.google.firebase.firestore.DocumentSnapshot): MockTestConfig? {
        try {
            val testId = doc.id
            val title = doc.getString("title") ?: doc.getString("name") ?: "Unnamed Test"
            val durationStr = doc.getString("duration") ?: "60 mins"
            var durationSeconds = 3600
            try {
                val match = Regex("(\\d+)").find(durationStr)
                if (match != null) {
                    durationSeconds = match.groupValues[1].toInt() * 60
                }
            } catch (e: Exception) {}

            val qs = doc.get("questions") as? List<*> ?: emptyList<Any>()
            val parsedQuestions = mutableListOf<MockTestQuestion>()
            
            var langs = setOf<String>()

            for ((i, qObj) in qs.withIndex()) {
                if (qObj !is Map<*, *>) continue
                
                val qId = (qObj["id"] as? String) ?: "q$i"
                val subject = (qObj["subject"] as? String) ?: "General"
                
                // Parse text
                val textMap = mutableMapOf<String, String>()
                val textObj = qObj["text"] ?: qObj["question"]
                if (textObj is Map<*, *>) {
                    textObj.forEach { (k, v) -> textMap[k.toString()] = v.toString() }
                } else if (textObj is String) {
                    textMap["English"] = textObj
                } else {
                    textMap["English"] = "Question $i"
                }
                
                // Parse options
                val optionsMap = mutableMapOf<String, List<String>>()
                val optsObj = qObj["options"]
                if (optsObj is Map<*, *>) {
                    val isLanguageMap = optsObj.values.firstOrNull() is List<*>
                    if (isLanguageMap) {
                        optsObj.forEach { (k, v) ->
                            if (v is List<*>) {
                                optionsMap[k.toString()] = v.map { it.toString() }
                            }
                        }
                    } else {
                        optionsMap["English"] = optsObj.values.map { it.toString() }
                    }
                } else if (optsObj is List<*>) {
                    optionsMap["English"] = optsObj.map { it.toString() }
                } else {
                    optionsMap["English"] = listOf("Option 1", "Option 2", "Option 3", "Option 4")
                }
                
                langs = langs + textMap.keys
                
                val correctOptionIndex = (qObj["correctOptionIndex"] as? Number)?.toInt() 
                    ?: (qObj["correctOption"] as? Number)?.toInt()
                    ?: (qObj["answer"] as? Number)?.toInt()
                    ?: 0
                    
                val expMap = mutableMapOf<String, String>()
                val expObj = qObj["explanation"]
                if (expObj is Map<*, *>) {
                    expObj.forEach { (k, v) -> expMap[k.toString()] = v.toString() }
                } else if (expObj is String) {
                    expMap["English"] = expObj
                }

                parsedQuestions.add(
                    MockTestQuestion(
                        id = qId,
                        subject = subject,
                        text = textMap,
                        options = optionsMap,
                        correctOptionIndex = correctOptionIndex,
                        explanation = expMap
                    )
                )
            }
            
            val languages = if (langs.isEmpty()) listOf("English") else langs.toList()

            return MockTestConfig(
                testId = testId,
                title = title,
                durationSeconds = durationSeconds,
                languages = languages,
                questions = parsedQuestions
            )
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private fun parseJson(jsonString: String): MockTestConfig {
        val root = JSONObject(jsonString)
        val langsArray = root.getJSONArray("languages")
        val languages = List(langsArray.length()) { langsArray.getString(it) }

        val qArray = root.getJSONArray("questions")
        val questions = List(qArray.length()) { i ->
            val qJson = qArray.getJSONObject(i)
            
            val textJson = qJson.getJSONObject("text")
            val textMap = mutableMapOf<String, String>()
            textJson.keys().forEach { textMap[it] = textJson.getString(it) }

            val optsJson = qJson.getJSONObject("options")
            val optsMap = mutableMapOf<String, List<String>>()
            optsJson.keys().forEach { lang ->
                val arr = optsJson.getJSONArray(lang)
                optsMap[lang] = List(arr.length()) { arr.getString(it) }
            }
            
            val expJson = qJson.getJSONObject("explanation")
            val expMap = mutableMapOf<String, String>()
            expJson.keys().forEach { expMap[it] = expJson.getString(it) }

            MockTestQuestion(
                id = qJson.getString("id"),
                subject = qJson.getString("subject"),
                text = textMap,
                options = optsMap,
                correctOptionIndex = qJson.getInt("correctOptionIndex"),
                explanation = expMap
            )
        }

        return MockTestConfig(
            testId = root.getString("testId"),
            title = root.getString("title"),
            durationSeconds = root.getInt("durationSeconds"),
            languages = languages,
            questions = questions
        )
    }

    fun tickTimer() {
        val st = _testState.value
        if (!st.isCompleted && !st.isPaused && st.timeLeftSeconds > 0) {
            _testState.value = st.copy(timeLeftSeconds = st.timeLeftSeconds - 1)
            if (st.timeLeftSeconds - 1 <= 0) {
                submitTest()
            }
        }
    }

    fun pauseTest() {
        val st = _testState.value
        _testState.value = st.copy(isPaused = true)
        
        // Save to preferences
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

        prefs.edit().putString("paused_test", json.toString()).apply()
    }
    
    fun unpauseTest() {
        val st = _testState.value
        _testState.value = st.copy(isPaused = false)
        // Clear saved state so we don't accidentally resume if completed
        prefs.edit().remove("paused_test").apply()
    }

    fun setLanguage(lang: String) {
        _testState.value = _testState.value.copy(currentLanguage = lang)
    }

    fun selectOption(questionId: String, optionIndex: Int) {
        val st = _testState.value
        val newAnswers = st.answers.toMutableMap()
        newAnswers[questionId] = optionIndex
        _testState.value = st.copy(answers = newAnswers)
    }

    fun markAndNext() {
        val st = _testState.value
        val config = _testConfig.value ?: return
        val currentQ = config.questions[st.currentQuestionIndex]
        
        val newStatuses = st.questionStatuses.toMutableMap()
        newStatuses[currentQ.id] = QuestionStatus.MARKED_FOR_REVIEW
        
        val nextIdx = st.currentQuestionIndex + 1
        if (nextIdx < config.questions.size) {
            val nextQ = config.questions[nextIdx]
            if (newStatuses[nextQ.id] == QuestionStatus.NOT_VISITED) {
                newStatuses[nextQ.id] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = nextIdx, questionStatuses = newStatuses)
        } else {
            _testState.value = st.copy(questionStatuses = newStatuses)
        }
    }

    fun saveAndNext() {
        val st = _testState.value
        val config = _testConfig.value ?: return
        val currentQ = config.questions[st.currentQuestionIndex]
        
        val newStatuses = st.questionStatuses.toMutableMap()
        if (st.answers.containsKey(currentQ.id)) {
            newStatuses[currentQ.id] = QuestionStatus.ANSWERED
        } else {
            newStatuses[currentQ.id] = QuestionStatus.UNANSWERED
        }
        
        val nextIdx = st.currentQuestionIndex + 1
        if (nextIdx < config.questions.size) {
            val nextQ = config.questions[nextIdx]
            if (newStatuses[nextQ.id] == QuestionStatus.NOT_VISITED) {
                newStatuses[nextQ.id] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = nextIdx, questionStatuses = newStatuses)
        } else {
            _testState.value = st.copy(questionStatuses = newStatuses)
        }
    }

    fun previousQuestion() {
        val st = _testState.value
        val config = _testConfig.value ?: return
        if (st.currentQuestionIndex > 0) {
            val prevIdx = st.currentQuestionIndex - 1
            val prevQ = config.questions[prevIdx]
            
            val newStatuses = st.questionStatuses.toMutableMap()
            if (newStatuses[prevQ.id] == QuestionStatus.NOT_VISITED) {
                newStatuses[prevQ.id] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = prevIdx, questionStatuses = newStatuses)
        }
    }
    
    fun jumpToQuestion(index: Int) {
        val st = _testState.value
        val config = _testConfig.value ?: return
        if (index in config.questions.indices) {
            val q = config.questions[index]
            val newStatuses = st.questionStatuses.toMutableMap()
            if (newStatuses[q.id] == QuestionStatus.NOT_VISITED) {
                newStatuses[q.id] = QuestionStatus.UNANSWERED
            }
            _testState.value = st.copy(currentQuestionIndex = index, questionStatuses = newStatuses)
        }
    }

    fun submitTest() {
        _testState.value = _testState.value.copy(isCompleted = true, isPaused = false)
        prefs.edit().remove("paused_test").apply()
    }
    
    fun calculateScore(): Pair<Int, Int> {
        val st = _testState.value
        val config = _testConfig.value ?: return 0 to 0
        var correct = 0
        for (q in config.questions) {
            if (st.answers[q.id] == q.correctOptionIndex) {
                correct++
            }
        }
        return correct to config.questions.size
    }
}
PATCH
mv MockTestEngine.kt app/src/main/java/com/example/data/MockTestEngine.kt
