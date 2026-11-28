package com.aaqib.vaanisetu.parser

/**
 * Hindi (Devanagari) + Roman Hinglish voice command parser — root-word wala.
 *
 * - "और / फिर / उसके बाद / aur / fir / phir / खोलकर" se multi-step chain todta hai.
 * - Root aur uske roop: "खोल/खोलो/खोलें/खोलिए/खोल दो", "दबा/दबाओ/क्लिक/टैप",
 *   "लिख/लिखो/टाइप" — exact ya phonetic ~72%+ par match.
 * - Number 1-15: Hindi shabd (एक..पंद्रह), English shabd (one..fifteen),
 *   aur ank (1..15, १..१५) — teeno samajhta hai.
 * - "सर्च करो X" / "X लिखकर सर्च करो" → TypeText(text, submitAfterType = true).
 * - Koi third-party library nahi, sirf Kotlin stdlib + regex.
 */
object HindiCommandParser {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    private val hindiNumberWords = mapOf(
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5,
        "पाँच" to 5, "छह" to 6, "छः" to 6, "सात" to 7, "आठ" to 8,
        "नौ" to 9, "दस" to 10, "ग्यारह" to 11, "बारह" to 12,
        "तेरह" to 13, "चौदह" to 14, "पंद्रह" to 15
    )

    private val englishNumberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15
    )

    /** Root-word sets — roop alag ho to bhi root se pehchan. */
    private val openRoots = setOf(
        "खोल", "खोलो", "खोलें", "खोलिए", "खोल दो",
        "चला", "चलाओ", "khol", "kholo", "open", "launch"
    )
    private val clickRoots = setOf(
        "दबा", "दबाओ", "दबाएं", "दबाइए", "दबा दो",
        "क्लिक", "टैप", "daba", "dabao", "click", "tap", "press"
    )
    private val typeRoots = setOf(
        "लिख", "लिखो", "लिखें", "लिखिए", "लिख दो",
        "टाइप", "likh", "likho", "type", "write"
    )

    /** Click target se hatane wale filler shabd. */
    private val clickFillers = setOf("करो", "karo", "पर", "par", "को", "ko")

    /** Number chhipane wale shabd — "नंबर/number" ke saath aane par HideNumbers. */
    private val hideWords = listOf(
        "छुपाओ", "छिपाओ", "छुप आओ", "हटाओ", "हटा दो", "बंद", "ऑफ",
        "साफ", "क्लियर", "hide", "clear", "remove", "off"
    )

    /** Akele bole jaane par bhi app samjha jaane wala naam. */
    private val knownAppWords = setOf(
        "यूट्यूब", "youtube", "व्हाट्सएप", "whatsapp", "गूगल", "google",
        "क्रोम", "chrome", "सेटिंग्स", "settings", "कैमरा", "camera",
        "गैलरी", "gallery", "मैसेज", "messages", "फोन", "phone",
        "मैप्स", "maps", "जीमेल", "gmail", "प्ले स्टोर", "play store",
        "इंस्टाग्राम", "instagram", "फेसबुक", "facebook", "टेलीग्राम", "telegram"
    )

    /** Chain todne wala pattern — shabd ke beech mein hi mile to hi tode. */
    private val chainSeparator = Regex(
        "(?<![\\p{L}0-9])(?:उसके\\s+बाद|और|फिर|aur|phir|fir|खोल\\s*कर|khol\\s*kar|दबा\\s*कर|daba\\s*kar|जा\\s*कर|ja\\s*kar|लिख\\s*कर|likh\\s*kar)(?![\\p{L}0-9])",
        RegexOption.IGNORE_CASE
    )

    /** Poori boli hui line ko step-by-step commands mein todo. */
    fun parseChain(raw: String): List<VoiceCommand> {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        return splitChain(cleaned).map { parseSingle(it) }
    }

    /**
     * Chain ko segments mein todo — lekin "लिखकर सर्च करो" par split
     * mat karo: wahan TypeText(text, submitAfterType = true) banta hai,
     * do alag step nahi.
     */
    private fun splitChain(text: String): List<String> {
        val segments = ArrayList<String>()
        var start = 0
        for (match in chainSeparator.findAll(text)) {
            val sep = match.value.replace(Regex("\\s+"), "").lowercase()
            if (sep == "लिखकर" || sep == "likhkar") {
                val after = text.substring(match.range.last + 1).trimStart()
                if (after.startsWith("सर्च") || after.lowercase().startsWith("search")) {
                    continue
                }
            }
            segments.add(text.substring(start, match.range.first).trim())
            start = match.range.last + 1
        }
        segments.add(text.substring(start).trim())
        return segments.filter { it.isNotEmpty() }
    }

    /** Ek token root-set se milta hai ya nahi (exact ya phonetic ~72%+). */
    private fun matchesRoot(token: String, roots: Set<String>): Boolean {
        val t = token.lowercase()
        if (t in roots) return true
        return roots.any { PhoneticNormalizer.similarity(t, it) >= 0.72 }
    }

    /** "खोल दो" / "दबा दो" / "लिख दो" ko unke root roop mein lao. */
    private fun normalizeDoSuffix(text: String): String {
        var result = text
        result = result.replace(
            Regex("(?<![\\p{L}])(खोल|दबा|लिख)\\s+दो(?![\\p{L}])"), "$1"
        )
        result = result.replace(
            Regex("(?i)(?<![\\p{L}])(khol|daba|likh)\\s+do(?![\\p{L}])"), "$1"
        )
        return result
    }

    /** Ek step ko command mein badlo. */
    fun parseSingle(segment: String): VoiceCommand {
        var text = segment.trim().replace(Regex("\\s+"), " ")
        text = normalizeDoSuffix(text)
        val lower = text.lowercase()

        // 1. Number overlay dikhao / chhipao
        if (Regex("(?i)(show\\s+numbers?|numbers?\\s+show|(नंबर|number)\\s+(दिखा|dikha))").containsMatchIn(text)) {
            return VoiceCommand.ShowNumbers
        }
        val hasNumberWord = lower.contains("नंबर") || lower.contains("number")
        if (hasNumberWord && hideWords.any { lower.contains(it) }) {
            return VoiceCommand.HideNumbers
        }

        // 2. Wapas / Home
        if (lower in setOf("वापस", "वापस जाओ", "back", "go back", "पीछे जाओ", "wapas jao", "peeche jao")) {
            return VoiceCommand.NavigateBack
        }
        if (lower in setOf("होम", "home", "होम स्क्रीन", "home screen", "होम पर जाओ", "go home")) {
            return VoiceCommand.GoHome
        }

        // 2b. App band karo — Home par jao (force-kill nahi, safe tareeka)
        if (lower in setOf(
                "बंद करो", "ऐप बंद करो", "एप बंद करो", "बाहर आओ",
                "band karo", "close app", "exit"
            ) || lower.endsWith("बंद करो") || lower.endsWith("band karo")
        ) {
            return VoiceCommand.CloseCurrentApp
        }

        // 3. Scroll up / down
        if (Regex("(?i)(नीचे|neeche|scroll\\s+down)").containsMatchIn(text) &&
            Regex("(?i)(जाओ|jao|स्क्रॉल|scroll)").containsMatchIn(text)
        ) {
            return VoiceCommand.Scroll(ScrollDirection.DOWN)
        }
        if (Regex("(?i)(ऊपर|upar|scroll\\s+up)").containsMatchIn(text) &&
            Regex("(?i)(जाओ|jao|स्क्रॉल|scroll)").containsMatchIn(text)
        ) {
            return VoiceCommand.Scroll(ScrollDirection.UP)
        }

        // 4. Search-submit: "X लिखकर सर्च करो" / "सर्च करो X"
        Regex("(?i)^(.+?)\\s+(लिखकर|likhkar|टाइप\\s+करके|type\\s+karke)\\s+(सर्च|search)(\\s+(करो|karo))?$")
            .find(text)?.let {
                val query = it.groupValues[1].trim()
                if (query.isNotEmpty()) {
                    return VoiceCommand.TypeText(query, submitAfterType = true)
                }
            }
        Regex("(?i)^(सर्च|search)\\s+(करो|karo)\\s+(.+)$").find(text)?.let {
            return VoiceCommand.TypeText(it.groupValues[3].trim(), submitAfterType = true)
        }
        if (lower == "सर्च करो" || lower == "search karo") {
            return VoiceCommand.ClickByText("सर्च")
        }
        Regex("(?i)^(सर्च|search)\\s+(.+)$").find(text)?.let {
            val rest = it.groupValues[2].trim()
            val restTokens = rest.split(" ")
            if (restTokens.none { token -> matchesRoot(token, clickRoots) }) {
                return VoiceCommand.TypeText(rest, submitAfterType = true)
            }
        }

        val tokens = text.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return VoiceCommand.Unknown(text)

        // 5. Open — root pehle ya aakhir mein
        if (matchesRoot(tokens.first(), openRoots) && tokens.size > 1) {
            return VoiceCommand.OpenApp(tokens.drop(1).joinToString(" "))
        }
        if (tokens.size > 1 && matchesRoot(tokens.last(), openRoots)) {
            return VoiceCommand.OpenApp(tokens.dropLast(1).joinToString(" "))
        }

        // 6. Type — root pehle ya aakhir mein
        if (matchesRoot(tokens.first(), typeRoots) && tokens.size > 1) {
            return VoiceCommand.TypeText(tokens.drop(1).joinToString(" "))
        }
        if (tokens.size > 1 && matchesRoot(tokens.last(), typeRoots)) {
            return VoiceCommand.TypeText(tokens.dropLast(1).joinToString(" "))
        }

        // 7. Click — kahin bhi click root mile
        if (tokens.any { matchesRoot(it, clickRoots) }) {
            extractNumber(text)?.let { number ->
                if (number in 1..15) return VoiceCommand.ClickNumber(number)
            }
            val target = tokens
                .filter { !matchesRoot(it, clickRoots) && it.lowercase() !in clickFillers }
                .joinToString(" ")
                .trim()
            if (target.isNotEmpty()) return VoiceCommand.ClickByText(target)
        }

        // 8. Akele bola gaya mashhoor app naam
        if (lower in knownAppWords) {
            return VoiceCommand.OpenApp(text)
        }

        return VoiceCommand.Unknown(text)
    }

    /** Text mein se pehla number (1-15) nikalo — ank ya shabd, Hindi ya English. */
    fun extractNumber(text: String): Int? {
        // Pehle Devanagari ank ko Latin mein badlo, phir digit dhoondo.
        val latinised = text.map { devanagariDigits[it] ?: it }.joinToString("")
        Regex("\\d+").find(latinised)?.let { match ->
            return match.value.toIntOrNull()
        }
        // Phir shabd dhoondo (shabd ke beech mein hi).
        val lower = text.lowercase()
        for ((word, value) in hindiNumberWords) {
            if (Regex("(?<![\\p{L}])${Regex.escape(word)}(?![\\p{L}])").containsMatchIn(lower)) {
                return value
            }
        }
        for ((word, value) in englishNumberWords) {
            if (Regex("(?<![\\p{L}])$word(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
                return value
            }
        }
        return null
    }
}
