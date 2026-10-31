package com.example.util

object LanguageUtils {
    const val ENGLISH = "English"
    const val HINDI = "Hindi"
    const val PUNJABI = "Punjabi"
    const val MARATHI = "Marathi"
    const val BENGALI = "Bengali"
    const val GUJARATI = "Gujarati"
    const val TAMIL = "Tamil"
    const val TELUGU = "Telugu"
    const val URDU = "Urdu"

    /**
     * Canonicalizes language strings to a standard display name.
     */
    fun normalizeLanguage(raw: String?): String {
        if (raw.isNullOrBlank()) return ENGLISH
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()

        return when {
            lower in listOf("en", "eng", "english", "angrezi") -> ENGLISH
            lower in listOf("hi", "hin", "hindi") || trimmed.contains("हिंदी") -> HINDI
            lower in listOf("pa", "pan", "pun", "punjabi") || trimmed.contains("ਪੰਜਾਬੀ") -> PUNJABI
            lower in listOf("mr", "mar", "marathi") || trimmed.contains("मराठी") -> MARATHI
            lower in listOf("bn", "ben", "bengali") || trimmed.contains("বাংলা") -> BENGALI
            lower in listOf("gu", "guj", "gujarati") || trimmed.contains("ગુજરાતી") -> GUJARATI
            lower in listOf("ta", "tam", "tamil") || trimmed.contains("தமிழ்") -> TAMIL
            lower in listOf("te", "tel", "telugu") || trimmed.contains("తెలుగు") -> TELUGU
            lower in listOf("ur", "urd", "urdu") || trimmed.contains("اردو") -> URDU
            else -> trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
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
     * Unicode script checkers
     */
    fun hasDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }
    fun hasGurmukhi(text: String): Boolean = text.any { it in '\u0A00'..'\u0A7F' }
    fun hasBengali(text: String): Boolean = text.any { it in '\u0980'..'\u09FF' }
    fun hasGujarati(text: String): Boolean = text.any { it in '\u0A80'..'\u0AFF' }
    fun hasTamil(text: String): Boolean = text.any { it in '\u0B80'..'\u0BFF' }
    fun hasTelugu(text: String): Boolean = text.any { it in '\u0C00'..'\u0C7F' }
    fun hasLatin(text: String): Boolean = text.any { (it in 'a'..'z') || (it in 'A'..'Z') }

    fun hasIndicScript(text: String): Boolean =
        hasDevanagari(text) || hasGurmukhi(text) || hasBengali(text) || hasGujarati(text) || hasTamil(text) || hasTelugu(text)

    /**
     * Extracts ONLY the relevant language text from a string that may contain mixed or bilingual content.
     * Prevents overlapping and showing all languages at once.
     */
    fun extractLanguageText(rawText: String?, targetLanguage: String): String {
        if (rawText.isNullOrBlank()) return ""
        val target = normalizeLanguage(targetLanguage)
        val trimmed = rawText.trim()

        val containsLatin = hasLatin(trimmed)
        val containsDevanagari = hasDevanagari(trimmed)
        val containsGurmukhi = hasGurmukhi(trimmed)

        // If only a single script is present, return as is
        val isMultilingual = (containsLatin && (containsDevanagari || containsGurmukhi)) ||
                (containsDevanagari && containsGurmukhi)

        if (!isMultilingual) {
            return trimmed
        }

        // Case 1: Multiple lines (split by newlines)
        val lines = trimmed.split(Regex("(\r?\n)+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size > 1) {
            val matchingLines = lines.filter { line ->
                when (target) {
                    HINDI -> hasDevanagari(line)
                    PUNJABI -> hasGurmukhi(line)
                    ENGLISH -> hasLatin(line) && !hasIndicScript(line)
                    else -> true
                }
            }
            if (matchingLines.isNotEmpty()) {
                return matchingLines.joinToString("\n")
            }
        }

        // Case 2: Inline delimiters: " / ", " // ", " || ", " | ", " - "
        val delimiters = listOf(" // ", " / ", " || ", " | ", " --- ")
        for (delim in delimiters) {
            if (trimmed.contains(delim)) {
                val parts = trimmed.split(delim).map { it.trim() }.filter { it.isNotEmpty() }
                val match = parts.firstOrNull { part ->
                    when (target) {
                        HINDI -> hasDevanagari(part)
                        PUNJABI -> hasGurmukhi(part)
                        ENGLISH -> hasLatin(part) && !hasIndicScript(part)
                        else -> true
                    }
                }
                if (match != null && match.isNotBlank()) {
                    return match
                }
            }
        }

        // Case 3: Parenthetical translations: e.g. "Chandragupta Maurya (चंद्रगुप्त मौर्य)"
        val parenRegex = Regex("(.*?)\\((.*?)\\)(.*)")
        val parenMatch = parenRegex.find(trimmed)
        if (parenMatch != null) {
            val outside = (parenMatch.groupValues[1] + parenMatch.groupValues[3]).trim()
            val inside = parenMatch.groupValues[2].trim()

            if (target == HINDI) {
                if (hasDevanagari(inside)) return inside
                if (hasDevanagari(outside)) return outside
            } else if (target == PUNJABI) {
                if (hasGurmukhi(inside)) return inside
                if (hasGurmukhi(outside)) return outside
            } else if (target == ENGLISH) {
                if (hasLatin(outside) && !hasIndicScript(outside)) return outside
                if (hasLatin(inside) && !hasIndicScript(inside)) return inside
            }
        }

        // Fallback: If English is requested, strip lines/clauses with Indic scripts
        if (target == ENGLISH && containsLatin) {
            val cleaned = trimmed.lines()
                .filter { line -> !hasIndicScript(line) }
                .joinToString("\n")
                .trim()
            if (cleaned.isNotBlank()) return cleaned
        } else if (target == HINDI && containsDevanagari) {
            val cleaned = trimmed.lines()
                .filter { line -> hasDevanagari(line) }
                .joinToString("\n")
                .trim()
            if (cleaned.isNotBlank()) return cleaned
        }

        return trimmed
    }
}
