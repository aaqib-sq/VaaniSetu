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

    private val numberWordMap: Map<String, Int> = mapOf(
        "1" to 1, "एक" to 1, "इक" to 1, "वन" to 1, "one" to 1, "ek" to 1, "पहला" to 1, "pehla" to 1, "first" to 1,
        "2" to 2, "दो" to 2, "टू" to 2, "two" to 2, "do" to 2, "दूसरा" to 2, "doosra" to 2, "dusra" to 2, "second" to 2,
        "3" to 3, "तीन" to 3, "थ्री" to 3, "three" to 3, "teen" to 3, "तीसरा" to 3, "teesra" to 3, "third" to 3,
        "4" to 4, "चार" to 4, "फोर" to 4, "four" to 4, "char" to 4, "चौथा" to 4, "chautha" to 4, "fourth" to 4,
        "5" to 5, "पांच" to 5, "पाँच" to 5, "फाइव" to 5, "five" to 5, "paanch" to 5, "panch" to 5, "पांचवां" to 5, "fifth" to 5,
        "6" to 6, "छह" to 6, "छः" to 6, "सिक्स" to 6, "six" to 6, "chhah" to 6, "छठा" to 6, "sixth" to 6,
        "7" to 7, "सात" to 7, "सेवन" to 7, "seven" to 7, "saat" to 7, "सातवां" to 7, "seventh" to 7,
        "8" to 8, "आठ" to 8, "एट" to 8, "eight" to 8, "aath" to 8, "आठवां" to 8, "eighth" to 8,
        "9" to 9, "नौ" to 9, "नाइन" to 9, "nine" to 9, "nau" to 9, "नौवां" to 9, "ninth" to 9,
        "10" to 10, "दस" to 10, "ten" to 10, "das" to 10
    )

    private val allowedFillerTokens: Set<String> = setOf(
        "नंबर", "number", "पर", "par", "को", "ko", "वाला", "wala", "वाली", "wali",
        "दबाओ", "दबाव", "दबा", "दबाएं", "दबाइए", "dabao", "daba", "click", "tap", "press",
        "चुनो", "chuno", "करो", "karo"
    )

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
     * Unified number/reply parser (returns 1-based number, or -1 for last).
     * Matches ONLY when every non-number token is in allowedFillerTokens
     * (handles "दो पर दबाव", "दो को दबाओ", "तीन वाला दबाओ", "ek", "char";
     * rejects "एक मिनट रुको" because "मिनट"/"रुको" are not allowed fillers).
     */
    fun parseNumberOrReply(raw: String): Int? {
        val norm = TextNormalizer.normalizeForMatch(raw).lowercase()
        if (norm.isEmpty()) return null
        val tokens = norm.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        var foundNumber: Int? = null
        for (t in tokens) {
            if (t in setOf("आखिरी", "आख़िरी", "last")) {
                if (foundNumber != null) return null
                foundNumber = -1
                continue
            }
            val numVal = numberWordMap[t] ?: t.toIntOrNull()?.takeIf { it in 1..40 }
            if (numVal != null) {
                if (foundNumber != null) return null
                foundNumber = numVal
                continue
            }
            if (t !in allowedFillerTokens) {
                return null
            }
        }
        return foundNumber
    }

    /** Returns 0-based index in [0, maxCount - 1], or null if not valid/out-of-range. */
    fun parseReplyIndex(raw: String, maxCount: Int): Int? {
        if (maxCount <= 0) return null
        val num = parseNumberOrReply(raw) ?: return null
        if (num == -1) return maxCount - 1
        val idx = num - 1
        return if (idx in 0 until maxCount) idx else null
    }
}
