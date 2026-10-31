                // Parse text
                val textMap = mutableMapOf<String, String>()
                val textObj = qObj["text"] ?: qObj["question"] ?: qObj["questionText"] ?: qObj["question_text"] ?: qObj["title"]
                if (textObj is Map<*, *>) {
                    textObj.forEach { (k, v) -> textMap[k.toString()] = v.toString() }
                } else if (textObj is String) {
                    textMap["English"] = textObj
                } else {
                    val anyString = qObj.values.firstOrNull { it is String && (it.contains("?") || it.length > 20) } as? String
                    textMap["English"] = anyString ?: "Question ${i + 1}"
                }
                
                if (textMap.isEmpty()) {
                    textMap["English"] = "Question ${i + 1}"
                }
