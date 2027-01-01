package com.aaqib.vaanisetu.parser

import java.text.Normalizer

/**
 * Deterministic normalization layer (Phase 2 / Step 0).
 *
 * Design rules:
 * 1. Never corrupt TypeText / search payloads — parser keeps raw text for payloads
 *    and uses normalizeForMatch() strictly for command/intent/noun matching.
 * 2. Preserves Devanagari nukta in normalizeForMatch() so PhoneticNormalizer's
 *    nukta-distinct 0.72 similarity tuning stays intact. Use foldNukta() only
 *    for exact-set / noun-guard comparisons.
 * 3. All ASR rejoins use strict \p{L}\p{M}0-9 word boundaries.
 */
object TextNormalizer {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    private val nuktaFoldMap = mapOf(
        '\u0958' to 'क', '\u0959' to 'ख', '\u095A' to 'ग', '\u095B' to 'ज',
        '\u095C' to 'ड', '\u095D' to 'ढ', '\u095E' to 'फ'
    )

    private data class RejoinRule(val regex: Regex, val replacement: String)

    // Strict word-boundary ASR rejoins & observed mishearing fixes
    private val matchRejoinRules: List<RejoinRule> = listOf(
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])खो\\s+लो(?![\\p{L}\\p{M}0-9])"), "खोलो"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])ब्राइट\\s+नेस(?![\\p{L}\\p{M}0-9])"), "ब्राइटनेस"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])फ्लैश\\s+लाइट(?![\\p{L}\\p{M}0-9])"), "फ्लैशलाइट"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])टरच(?![\\p{L}\\p{M}0-9])"), "टॉर्च"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])थोडा(?![\\p{L}\\p{M}0-9])"), "थोड़ा"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])(सुन्ना|सुंना|सूनना|सुन\\s+ना)(?![\\p{L}\\p{M}0-9])"), "सुनना"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])(रदद|रद)(?![\\p{L}\\p{M}0-9])"), "रद्द"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])एससीरोल(?![\\p{L}\\p{M}0-9])"), "स्क्रॉल"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])दोहराव(?![\\p{L}\\p{M}0-9])"), "दोहराओ"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])लोंग(?![\\p{L}\\p{M}0-9])"), "लॉन्ग"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])(डाबाई|दबाएं|दबाए)\\s+(रखें|रखो|रखे)(?![\\p{L}\\p{M}0-9])"), "दबाए रखो"),
        RejoinRule(Regex("(?i)(?<![\\p{L}\\p{M}0-9])पंच(?![\\p{L}\\p{M}0-9])"), "पाँच")
    )

    private val zwjRegex = Regex("[\\u200C\\u200D\\uFEFF]")
    private val multiSpaceRegex = Regex("\\s+")
    private val percentAttachedRegex = Regex("(\\d)%")
    // TinyASR vakya ke aakhir mein "." lagata hai ("पीछे जाओ.") — match
    // ke liye shabd se chipka sentence-punctuation hatao. Decimal (3.5)
    // surakshit: aage space/aakhir ho tabhi katega. Raw payload nahi chhoota.
    private val sentencePunctRegex = Regex("(?<=[\\p{L}\\p{M}0-9])[.!?।,;:]+(?=\\s|$)")

    fun normalizeForMatch(raw: String): String {
        if (raw.isBlank()) return ""
        var s = Normalizer.normalize(raw, Normalizer.Form.NFC)
        s = zwjRegex.replace(s, "")
        s = s.trim().replace(multiSpaceRegex, " ")
        if (s.isEmpty()) return ""
        s = s.map { devanagariDigits[it] ?: it }.joinToString("")
        s = percentAttachedRegex.replace(s, "$1 %")
        s = sentencePunctRegex.replace(s, "")
        for (rule in matchRejoinRules) {
            s = rule.regex.replace(s, rule.replacement)
        }
        return s.trim().replace(multiSpaceRegex, " ")
    }

    /**
     * Folds nukta characters for exact-match sets (never fed into PhoneticNormalizer).
     * Handles both precomposed (ज़ = \u095B) and decomposed (ज + \u093C) forms.
     */
    fun foldNukta(text: String): String {
        if (text.isEmpty()) return ""
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        val sb = StringBuilder(nfc.length)
        for (ch in nfc) {
            if (ch == '\u093C') continue
            sb.append(nuktaFoldMap[ch] ?: ch)
        }
        return sb.toString()
    }
}
