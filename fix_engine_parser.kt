                // Parse text
                val textMap = mutableMapOf<String, String>()
                val textObj = qObj["text"] ?: qObj["question"] ?: qObj["questionText"] ?: qObj["question_text"]
                if (textObj is Map<*, *>) {
                    textObj.forEach { (k, v) -> textMap[k.toString()] = v.toString() }
                } else if (textObj is String) {
                    textMap["English"] = textObj
                } else {
                    // Try iterating to find something that looks like a question
                    val anyString = qObj.values.firstOrNull { it is String && (it.contains("?") || it.length > 15) } as? String
                    textMap["English"] = anyString ?: "Question ${i + 1}"
                }
                
                if (textMap.isEmpty()) {
                    textMap["English"] = "Question ${i + 1}"
                }
