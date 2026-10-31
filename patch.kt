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
                    optsObj.forEach { (k, v) ->
                        if (v is List<*>) {
                            optionsMap[k.toString()] = v.map { it.toString() }
                        }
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
