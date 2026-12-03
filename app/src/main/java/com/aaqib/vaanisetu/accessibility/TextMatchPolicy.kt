package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.PhoneticNormalizer

/**
 * Pure-Kotlin phonetic matching guard for ClickByText Pass 3 fallback.
 * Prevents 3-4 char words/aliases (e.g. "Bad"/"and" vs "band") from colliding
 * at 75% similarity and clicking unrelated buttons like Dislike or File Picker.
 */
object TextMatchPolicy {
    const val MIN_PHONETIC_WORD_LENGTH = 5
    const val MIN_PHONETIC_SCORE = 80.0

    fun phoneticScoreOrNull(word: String, candidate: String): Double? {
        val w = word.trim()
        val c = candidate.trim()
        if (w.length < MIN_PHONETIC_WORD_LENGTH || c.length < MIN_PHONETIC_WORD_LENGTH) {
            return null
        }
        val score = PhoneticNormalizer.similarity(w, c) * 100.0
        return if (score >= MIN_PHONETIC_SCORE) score else null
    }
}
