package com.example.util

import java.util.Locale

object LanguageUtils {
    private val MULTILINE_SPLIT_REGEX = Regex("(\\r?\\n)+")
    const val ENGLISH = "English"
    const val HINDI = "Hindi"
    const val PUNJABI = "Punjabi"
    const val MARATHI = "Marathi"
    const val BENGALI = "Bengali"
    const val GUJARATI = "Gujarati"
    const val TAMIL = "Tamil"
    const val TELUGU = "Telugu"
    const val KANNADA = "Kannada"
    const val MALAYALAM = "Malayalam"
    const val ODIA = "Odia"
    const val URDU = "Urdu"
    const val ASSAMESE = "Assamese"
    const val SANSKRIT = "Sanskrit"

    val ALL_SUPPORTED_LANGUAGES = listOf(
        ENGLISH,
        HINDI,
        PUNJABI,
        MARATHI,
        BENGALI,
        GUJARATI,
        TAMIL,
        TELUGU,
        KANNADA,
        MALAYALAM,
        ODIA,
        URDU,
        ASSAMESE,
        SANSKRIT
    )

    /**
     * Canonicalizes language strings or ISO codes to a standard display name.
     */
    fun normalizeLanguage(raw: String?): String {
        if (raw.isNullOrBlank()) return ENGLISH
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        return when {
            lower in listOf("en", "eng", "english", "angrezi") -> ENGLISH
            lower in listOf("hi", "hin", "hindi") || trimmed.contains("हिंदी") || trimmed.contains("हिन्दी") -> HINDI
            lower in listOf("pa", "pan", "pun", "punjabi", "gurmukhi") || trimmed.contains("ਪੰਜਾਬੀ") -> PUNJABI
            lower in listOf("mr", "mar", "marathi") || trimmed.contains("मराठी") -> MARATHI
            lower in listOf("bn", "ben", "bengali", "bangla") || trimmed.contains("বাংলা") -> BENGALI
            lower in listOf("gu", "guj", "gujarati") || trimmed.contains("ગુજરાતી") -> GUJARATI
            lower in listOf("ta", "tam", "tamil") || trimmed.contains("தமிழ்") -> TAMIL
            lower in listOf("te", "tel", "telugu") || trimmed.contains("తెలుగు") -> TELUGU
            lower in listOf("kn", "kan", "kannada") || trimmed.contains("ಕನ್ನಡ") -> KANNADA
            lower in listOf("ml", "mal", "malayalam") || trimmed.contains("മലയാളം") -> MALAYALAM
            lower in listOf("or", "od", "ori", "odia", "oriya") || trimmed.contains("ଓଡ଼ିଆ") -> ODIA
            lower in listOf("ur", "urd", "urdu") || trimmed.contains("اردو") -> URDU
            lower in listOf("as", "asm", "assamese") || trimmed.contains("অসমীয়া") -> ASSAMESE
            lower in listOf("sa", "san", "sanskrit") || trimmed.contains("संस्कृत") -> SANSKRIT
            else -> trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }
    }

    /**
     * Attempts to recognize a language suffix or key token (e.g. "en", "hi", "pa", "mr", "bn", "gu", "ta", "te", "kn", "ml", "or", "ur", "as", "sa").
     * Returns null if the token is not a known language identifier.
     */
    fun parseKnownLanguageToken(token: String?): String? {
        if (token.isNullOrBlank()) return null
        val lower = token.trim().lowercase(Locale.ROOT)
        return when (lower) {
            "en", "eng", "english" -> ENGLISH
            "hi", "hin", "hindi" -> HINDI
            "pa", "pan", "pun", "punjabi" -> PUNJABI
            "mr", "mar", "marathi" -> MARATHI
            "bn", "ben", "bengali", "bangla" -> BENGALI
            "gu", "guj", "gujarati" -> GUJARATI
            "ta", "tam", "tamil" -> TAMIL
            "te", "tel", "telugu" -> TELUGU
            "kn", "kan", "kannada" -> KANNADA
            "ml", "mal", "malayalam" -> MALAYALAM
            "or", "od", "ori", "odia", "oriya" -> ODIA
            "ur", "urd", "urdu" -> URDU
            "as", "asm", "assamese" -> ASSAMESE
            "sa", "san", "sanskrit" -> SANSKRIT
            else -> null
        }
    }

    fun getLanguageShortCode(lang: String?): String {
        return when (normalizeLanguage(lang)) {
            ENGLISH -> "ENG"
            HINDI -> "HIN"
            PUNJABI -> "PUN"
            MARATHI -> "MAR"
            BENGALI -> "BEN"
            GUJARATI -> "GUJ"
            TAMIL -> "TAM"
            TELUGU -> "TEL"
            KANNADA -> "KAN"
            MALAYALAM -> "MAL"
            ODIA -> "ODI"
            URDU -> "URD"
            ASSAMESE -> "ASM"
            SANSKRIT -> "SAN"
            else -> normalizeLanguage(lang).take(3).uppercase(Locale.ROOT)
        }
    }

    fun getLanguageDisplayName(lang: String?): String {
        return when (normalizeLanguage(lang)) {
            ENGLISH -> "English"
            HINDI -> "Hindi (हिंदी)"
            PUNJABI -> "Punjabi (ਪੰਜਾਬੀ)"
            MARATHI -> "Marathi (मराठी)"
            BENGALI -> "Bengali (বাংলা)"
            GUJARATI -> "Gujarati (ગુજરાતી)"
            TAMIL -> "Tamil (தமிழ்)"
            TELUGU -> "Telugu (తెలుగు)"
            KANNADA -> "Kannada (ಕನ್ನಡ)"
            MALAYALAM -> "Malayalam (മലയാളം)"
            ODIA -> "Odia (ଓଡ଼ିଆ)"
            URDU -> "Urdu (اردو)"
            ASSAMESE -> "Assamese (অসমীয়া)"
            SANSKRIT -> "Sanskrit (संस्कृतम्)"
            else -> normalizeLanguage(lang)
        }
    }

    /**
     * Checks if two language identifiers refer to the same language.
     */
    fun matchesLanguage(lang1: String?, lang2: String?): Boolean {
        if (lang1.isNullOrBlank() || lang2.isNullOrBlank()) return false
        return normalizeLanguage(lang1).equals(normalizeLanguage(lang2), ignoreCase = true)
    }

    /**
     * Unicode script checkers across major Indian scripts & Latin
     */
    fun hasDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }
    fun hasGurmukhi(text: String): Boolean = text.any { it in '\u0A00'..'\u0A7F' }
    fun hasBengali(text: String): Boolean = text.any { it in '\u0980'..'\u09FF' }
    fun hasGujarati(text: String): Boolean = text.any { it in '\u0A80'..'\u0AFF' }
    fun hasOdia(text: String): Boolean = text.any { it in '\u0B00'..'\u0B7F' }
    fun hasTamil(text: String): Boolean = text.any { it in '\u0B80'..'\u0BFF' }
    fun hasTelugu(text: String): Boolean = text.any { it in '\u0C00'..'\u0C7F' }
    fun hasKannada(text: String): Boolean = text.any { it in '\u0C80'..'\u0CFF' }
    fun hasMalayalam(text: String): Boolean = text.any { it in '\u0D00'..'\u0D7F' }
    fun hasUrdu(text: String): Boolean = text.any {
        (it in '\u0600'..'\u06FF') || (it in '\u0750'..'\u077F') || (it in '\uFB50'..'\uFDFF') || (it in '\uFE70'..'\uFEFF')
    }
    fun hasLatin(text: String): Boolean = text.any { (it in 'a'..'z') || (it in 'A'..'Z') }

    fun hasIndicScript(text: String): Boolean =
        hasDevanagari(text) || hasGurmukhi(text) || hasBengali(text) || hasGujarati(text) ||
            hasOdia(text) || hasTamil(text) || hasTelugu(text) || hasKannada(text) ||
            hasMalayalam(text) || hasUrdu(text)

    private fun countLatinLetters(text: String): Int =
        text.count { (it in 'a'..'z') || (it in 'A'..'Z') }

    private fun countEnglishWords(text: String): Int =
        Regex("[a-zA-Z]{2,}").findAll(text).count()

    private fun isPlaceholderText(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return true
        if (lower in setOf("null", "undefined", "n/a", "na", "none", "-", "--", "empty")) return true
        if (lower.matches(Regex("^question\\s*\\d+$"))) return true
        if (lower.matches(Regex("^option\\s*[a-d1-4]$"))) return true
        return false
    }

    /**
     * Determines whether a question text string contains genuine English question text
     * (and NOT merely a short English term, acronym, unit, or parenthetical word like "(Cost Price)"
     * inside a Punjabi, Hindi, or other Indic sentence).
     */
    fun hasGenuineEnglishText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val trimmed = text.trim()
        if (isPlaceholderText(trimmed)) return false
        if (!hasLatin(trimmed)) return false

        // If there is NO Indic/Urdu script at all, any meaningful Latin text is English
        if (!hasIndicScript(trimmed)) {
            return countLatinLetters(trimmed) >= 2
        }

        // When Indic script IS present in the same string, only treat it as containing an English
        // translation if there is a separate pure-Latin line or delimiter-separated clause with
        // a full English phrase (>= 3 English words or >= 15 Latin letters).
        val lines = trimmed.split(MULTILINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size > 1 && lines.any { !hasIndicScript(it) && (countEnglishWords(it) >= 3 || countLatinLetters(it) >= 15) }) {
            return true
        }

        val delimiters = listOf(" // ", " / ", " || ", " | ", " --- ")
        for (delim in delimiters) {
            if (trimmed.contains(delim)) {
                val parts = trimmed.split(delim).map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.any { !hasIndicScript(it) && (countEnglishWords(it) >= 3 || countLatinLetters(it) >= 15) }) {
                    return true
                }
            }
        }

        return false
    }

    /**
     * Strictly verifies that [text] genuinely contains the Unicode script corresponding to [language].
     * Prevents empty, placeholder, or mislabeled fields (e.g. Punjabi text in `question_hi` or
     * English option units like "15% Loss") from falsely claiming another language is available.
     */
    fun doesTextHaveScriptForLanguage(text: String?, language: String): Boolean {
        if (text.isNullOrBlank()) return false
        val trimmed = text.trim()
        if (isPlaceholderText(trimmed)) return false
        return when (normalizeLanguage(language)) {
            ENGLISH -> hasGenuineEnglishText(trimmed)
            HINDI, MARATHI, SANSKRIT -> hasDevanagari(trimmed)
            PUNJABI -> hasGurmukhi(trimmed)
            BENGALI, ASSAMESE -> hasBengali(trimmed)
            GUJARATI -> hasGujarati(trimmed)
            ODIA -> hasOdia(trimmed)
            TAMIL -> hasTamil(trimmed)
            TELUGU -> hasTelugu(trimmed)
            KANNADA -> hasKannada(trimmed)
            MALAYALAM -> hasMalayalam(trimmed)
            URDU -> hasUrdu(trimmed)
            else -> trimmed.isNotEmpty()
        }
    }

    /**
     * Detects all languages genuinely present in a raw string based on Unicode scripts.
     * Uses [hintedLang] to disambiguate languages that share a script (e.g. Hindi vs Marathi/Sanskrit, Bengali vs Assamese).
     */
    fun detectScriptsInText(text: String?, hintedLang: String? = null): Set<String> {
        if (text.isNullOrBlank()) return emptySet()
        val trimmed = text.trim()
        if (isPlaceholderText(trimmed)) return emptySet()
        val normalizedHint = hintedLang?.let { normalizeLanguage(it) }
        val detected = LinkedHashSet<String>()

        if (hasGenuineEnglishText(trimmed)) detected.add(ENGLISH)
        if (hasDevanagari(trimmed)) {
            when (normalizedHint) {
                MARATHI -> detected.add(MARATHI)
                SANSKRIT -> detected.add(SANSKRIT)
                else -> detected.add(HINDI)
            }
        }
        if (hasGurmukhi(trimmed)) detected.add(PUNJABI)
        if (hasBengali(trimmed)) {
            if (normalizedHint == ASSAMESE) detected.add(ASSAMESE) else detected.add(BENGALI)
        }
        if (hasGujarati(trimmed)) detected.add(GUJARATI)
        if (hasOdia(trimmed)) detected.add(ODIA)
        if (hasTamil(trimmed)) detected.add(TAMIL)
        if (hasTelugu(trimmed)) detected.add(TELUGU)
        if (hasKannada(trimmed)) detected.add(KANNADA)
        if (hasMalayalam(trimmed)) detected.add(MALAYALAM)
        if (hasUrdu(trimmed)) detected.add(URDU)

        return detected
    }

    private fun lineMatchesTargetScript(line: String, target: String): Boolean {
        return when (target) {
            HINDI, MARATHI, SANSKRIT -> hasDevanagari(line)
            PUNJABI -> hasGurmukhi(line)
            BENGALI, ASSAMESE -> hasBengali(line)
            GUJARATI -> hasGujarati(line)
            ODIA -> hasOdia(line)
            TAMIL -> hasTamil(line)
            TELUGU -> hasTelugu(line)
            KANNADA -> hasKannada(line)
            MALAYALAM -> hasMalayalam(line)
            URDU -> hasUrdu(line)
            ENGLISH -> hasLatin(line) && !hasIndicScript(line)
            else -> true
        }
    }

    /**
     * Extracts ONLY the relevant language text from a string that may contain mixed or bilingual content.
     * Prevents overlapping and showing all languages at once.
     */
    fun extractLanguageText(rawText: String?, targetLanguage: String): String {
        if (rawText.isNullOrBlank()) return ""
        val target = normalizeLanguage(targetLanguage)
        val trimmed = rawText.trim()

        // Count how many distinct script families exist in the string
        var scriptCount = 0
        if (hasGenuineEnglishText(trimmed)) scriptCount++
        if (hasDevanagari(trimmed)) scriptCount++
        if (hasGurmukhi(trimmed)) scriptCount++
        if (hasBengali(trimmed)) scriptCount++
        if (hasGujarati(trimmed)) scriptCount++
        if (hasOdia(trimmed)) scriptCount++
        if (hasTamil(trimmed)) scriptCount++
        if (hasTelugu(trimmed)) scriptCount++
        if (hasKannada(trimmed)) scriptCount++
        if (hasMalayalam(trimmed)) scriptCount++
        if (hasUrdu(trimmed)) scriptCount++

        if (scriptCount <= 1) {
            return trimmed
        }

        // Case 1: Multiple lines (split by newlines)
        val lines = trimmed.split(MULTILINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size > 1) {
            val matchingLines = lines.filter { line -> lineMatchesTargetScript(line, target) }
            if (matchingLines.isNotEmpty()) {
                return matchingLines.joinToString("\n")
            }
        }

        // Case 2: Inline delimiters: " / ", " // ", " || ", " | ", " --- "
        val delimiters = listOf(" // ", " / ", " || ", " | ", " --- ")
        for (delim in delimiters) {
            if (trimmed.contains(delim)) {
                val parts = trimmed.split(delim).map { it.trim() }.filter { it.isNotEmpty() }
                val match = parts.firstOrNull { part -> lineMatchesTargetScript(part, target) }
                if (match != null && match.isNotBlank()) {
                    return match
                }
            }
        }

        // Case 3: Strip lines belonging to other scripts
        val cleaned = trimmed.lines()
            .filter { line -> lineMatchesTargetScript(line, target) }
            .joinToString("\n")
            .trim()
        if (cleaned.isNotBlank()) return cleaned

        return trimmed
    }
}

