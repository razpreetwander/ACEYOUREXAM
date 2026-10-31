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
