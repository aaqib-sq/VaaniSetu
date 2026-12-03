package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.TextNormalizer

data class DisambigCandidate<T>(
    val item: T,
    val score: Double,
    val width: Int,
    val height: Int,
    val top: Int,
    val left: Int
)

data class DisambiguationDecision<T>(
    val needsDisambiguation: Boolean,
    val shown: List<DisambigCandidate<T>>,
    val totalTiedCount: Int,
    val overflowed: Boolean
)

object DisambiguationPolicy {

    const val TIE_MARGIN = 5.0
    const val MAX_SHOWN = 9

    private val exactReplyMap: Map<String, Int> = mapOf(
        "1" to 0, "एक" to 0, "इक" to 0, "वन" to 0, "one" to 0, "पहला" to 0, "first" to 0,
        "2" to 1, "दो" to 1, "टू" to 1, "two" to 1, "दूसरा" to 1, "second" to 1,
        "3" to 2, "तीन" to 2, "थ्री" to 2, "three" to 2, "तीसरा" to 2, "third" to 2,
        "4" to 3, "चार" to 3, "फोर" to 3, "four" to 3, "चौथा" to 3, "fourth" to 3,
        "5" to 4, "पांच" to 4, "पाँच" to 4, "फाइव" to 4, "five" to 4, "पांचवां" to 4, "fifth" to 4,
        "6" to 5, "छह" to 5, "छः" to 5, "सिक्स" to 5, "six" to 5, "छठा" to 5, "sixth" to 5,
        "7" to 6, "सात" to 6, "सेवन" to 6, "seven" to 6, "सातवां" to 6, "seventh" to 6,
        "8" to 7, "आठ" to 7, "एट" to 7, "eight" to 7, "आठवां" to 7, "eighth" to 7,
        "9" to 8, "नौ" to 8, "नाइन" to 8, "nine" to 8, "नौवां" to 8, "ninth" to 8
    )

    /**
     * Filters zero-bounds BEFORE numbering, checks tie margin against top score,
     * and caps at MAX_SHOWN (9) while reporting overflow honestly.
     */
    fun <T> evaluate(sortedCandidates: List<DisambigCandidate<T>>): DisambiguationDecision<T> {
        val visible = sortedCandidates.filter { it.width > 0 && it.height > 0 }
        if (visible.size <= 1) {
            return DisambiguationDecision(false, visible, visible.size, false)
        }
        val topScore = visible.first().score
        val tied = visible.filter { (topScore - it.score) <= TIE_MARGIN }
        if (tied.size <= 1) {
            return DisambiguationDecision(false, listOf(visible.first()), 1, false)
        }
        val capped = tied.take(MAX_SHOWN)
        return DisambiguationDecision(
            needsDisambiguation = true,
            shown = capped,
            totalTiedCount = tied.size,
            overflowed = tied.size > MAX_SHOWN
        )
    }

    /**
     * Whole-utterance reply parser ONLY (never prefix-matches "एक मिनट रुको").
     * Returns 0-based index in [0, maxCount - 1], or null if not a valid reply.
     */
    fun parseReplyIndex(raw: String, maxCount: Int): Int? {
        if (maxCount <= 0) return null
        val norm = TextNormalizer.normalizeForMatch(raw)
            .lowercase()
            .removePrefix("नंबर ")
            .removePrefix("number ")
            .removeSuffix(" दबाओ")
            .removeSuffix(" dabao")
            .trim()
        if (norm.isEmpty()) return null
        if (norm in setOf("आखिरी", "आख़िरी", "last")) {
            return maxCount - 1
        }
        val idx = exactReplyMap[norm] ?: return null
        return if (idx in 0 until maxCount) idx else null
    }
}
