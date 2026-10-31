package com.example.util

import java.util.Locale

/**
 * Utility to validate student names and handles to ensure a safe, respectful educational environment.
 * Blocks names containing sexual content, explicit terms, intimate body parts, and offensive slangs
 * in English, Hindi, Hinglish, and Punjabi, including leetspeak and spaced-out variations.
 */
object NameSafetyValidator {

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String? = null
    )

    // Unambiguous sexual/explicit substrings that should be blocked even when embedded
    private val STRICT_SUBSTRINGS = listOf(
        // English sexual/explicit & private body parts
        "porn", "porno", "xxx", "nude", "naked", "erotic", "orgasm",
        "masturbat", "ejaculat", "penis", "vagina", "clitoris", "scrotum",
        "testicle", "dildo", "blowjob", "handjob", "creampie", "stripper",
        "incest", "pedophile", "boob", "boobs", "tits", "titties", "asshole",
        "dick", "cock", "pussy", "slut", "whore", "bitch", "fuck",

        // Hindi / Hinglish / Punjabi sexual terms & private anatomy
        "choot", "chut", "bhosdi", "bhosad", "bhosd", "chudai", "chudwa",
        "randi", "raand", "lund", "loda", "lauda", "laude", "lawda",
        "gaand", "gand", "gandu", "chuchi", "chuche", "fuddi", "fudi",
        "muthal", "mutth", "randibaaz", "chudakkad", "suhagraat"
    )

    // Sensitive body parts & sexual words matching whole tokens / word boundaries
    private val BLOCKED_TOKENS = setOf(
        // Sensitive / Intimate Body Parts (English)
        "ass", "butt", "dick", "cock", "pussy", "tits", "tit", "boob",
        "breast", "breasts", "anus", "vulva", "nipple", "nipples", "genital",
        "genitals", "pubic", "semen", "sperm",

        // Sexual terms & vulgarities (English)
        "sex", "sexy", "horny", "lust", "slut", "whore", "bitch", "fuck",
        "fucker", "fucking", "fucked", "fetish", "anal", "bdsm", "milf",

        // Sensitive / Intimate Body Parts (Hindi / Hinglish / Punjabi)
        "gand", "gaand", "gandu", "lund", "loda", "lauda", "laude", "lawda",
        "chut", "chota", "fudi", "lun", "tatte", "tatta", "yoni", "ling",
        "lingam", "stan", "choche", "boobe", "bube",

        // Sexual terms & slangs (Hindi / Hinglish / Punjabi)
        "chod", "choda", "chode", "chutiya", "chutiye", "chootiya",
        "muth", "mutth", "sambhog", "kamuk"
    )

    /**
     * Validates whether a student's name or handle is appropriate and respectful.
     * Returns a ValidationResult with an error message if invalid.
     */
    fun validate(input: String): ValidationResult {
        val trimmed = input.trim()

        if (trimmed.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Name cannot be empty."
            )
        }

        if (trimmed.length < 2) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Name must be at least 2 characters."
            )
        }

        if (trimmed.length > 35) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Name cannot exceed 35 characters."
            )
        }

        // 1. Direct lowercase checks
        val lower = trimmed.lowercase(Locale.ROOT)

        // Check strict substrings in raw text
        for (pattern in STRICT_SUBSTRINGS) {
            if (lower.contains(pattern)) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "This name contains prohibited sexual content or sensitive body parts. Please choose a respectful student name."
                )
            }
        }

        // 2. Tokenize by non-alphabetic separators (spaces, digits, punctuation)
        val tokens = lower.split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        for (token in tokens) {
            if (BLOCKED_TOKENS.contains(token)) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "Inappropriate name detected (contains sensitive body part or sexual reference). Please enter a proper student name."
                )
            }
        }

        // 3. Normalized leetspeak check (e.g. s3x, p0rn, b00bs, g@@nd, l0da)
        val normalizedLeet = lower
            .replace('0', 'o')
            .replace('1', 'i')
            .replace('3', 'e')
            .replace('@', 'a')
            .replace('$', 's')
            .replace('5', 's')
            .replace('7', 't')
            .replace('!', 'i')
            .replace('8', 'b')

        // Check strict substrings in leet normalized
        for (pattern in STRICT_SUBSTRINGS) {
            if (normalizedLeet.contains(pattern)) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "Prohibited content detected. Please choose a respectful student name."
                )
            }
        }

        // Check tokens in leet normalized
        val leetTokens = normalizedLeet.split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        for (token in leetTokens) {
            if (BLOCKED_TOKENS.contains(token)) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "Inappropriate name detected. Please choose a proper student name."
                )
            }
        }

        // 4. Compact string without any whitespace or symbols to catch "s e x", "l u n d", "g a n d"
        val compactString = normalizedLeet.filter { it.isLetter() }
        for (pattern in STRICT_SUBSTRINGS) {
            if (compactString.contains(pattern)) {
                return ValidationResult(
                    isValid = false,
                    errorMessage = "Prohibited content detected. Please choose a respectful student name."
                )
            }
        }

        // Check if full compact string matches any blocked token
        if (BLOCKED_TOKENS.contains(compactString)) {
            return ValidationResult(
                isValid = false,
                errorMessage = "Inappropriate name detected. Please choose a proper student name."
            )
        }

        return ValidationResult(isValid = true)
    }

    /**
     * Convenience boolean check.
     */
    fun isSafe(input: String): Boolean {
        return validate(input).isValid
    }
}
