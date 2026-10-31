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
                    // Check if it's a list of maps (e.g. [{English:"Opt1", Hindi:"Opt1H"}, ...])
                    if (optsObj.firstOrNull() is Map<*, *>) {
                        val tempLangOpts = mutableMapOf<String, MutableList<String>>()
                        optsObj.forEach { optMap ->
                            if (optMap is Map<*, *>) {
                                optMap.forEach { (lang, text) ->
                                    val l = lang.toString()
                                    if (!tempLangOpts.containsKey(l)) tempLangOpts[l] = mutableListOf()
                                    tempLangOpts[l]!!.add(text.toString())
                                }
                            }
                        }
                        tempLangOpts.forEach { (k, v) -> optionsMap[k] = v }
                    } else {
                        optionsMap["English"] = optsObj.map { it.toString() }
                    }
                } else {
                    optionsMap["English"] = listOf("Option 1", "Option 2", "Option 3", "Option 4")
                }
