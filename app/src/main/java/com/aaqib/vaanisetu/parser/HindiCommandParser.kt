package com.aaqib.vaanisetu.parser

import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService

/**
 * Hindi (Devanagari) + Roman Hinglish voice command parser — root-word wala.
 *
 * - "और / फिर / उसके बाद / aur / fir / phir / -कर" se multi-step chain todta hai.
 * - Root aur uske roop: "खोल/खोलो/खोलें/खोलिए/खोल दो", "दबा/दबाओ/क्लिक/टैप",
 *   "लिख/लिखो/टाइप" — exact ya phonetic ~72%+ par match.
 * - Number 1-35 + Ordinals: ank, Hindi/English shabd, "पहला", "आखिरी" (last).
 * - "सर्च करो X" / "X लिखकर सर्च करो" → TypeText(text, submitAfterType = true).
 * - Filler cleaner: "ज़रा यूट्यूब खोल दो भाई" → "यूट्यूब खोल दो".
 * - Safety: "बंद"/"कर"/"खोल" sirf poore shabd par trigger hon ("बंदर",
 *   "नमस्कार" mein nahi); "कॉल" vs "खोल" kabhi mix nahi hote (guard
 *   PhoneticNormalizer mein hai).
 * - Camera: "फोटो खींचो / सेल्फी लो / कैप्चर करो" → ClickByText("take photo").
 * - Koi third-party library nahi, sirf Kotlin stdlib + regex.
 */
object HindiCommandParser {

    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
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

    /** Camera shutter phrases — screen par shutter button dabao. */
    private val photoPhrases = setOf(
        "फोटो खींचो", "फोटो लो", "सेल्फी लो", "कैप्चर करो",
        "photo khicho", "photo lo", "selfie lo", "capture karo",
        "फोटो क्लिक करो", "photo click karo"
    )

    /** Media play phrases. */
    private val mediaPlayPhrases = setOf(
        "वीडियो चलाओ", "video chalao", "मीडिया प्ले", "media play",
        "वीडियो प्ले", "video play"
    )

    /** Media pause phrases. */
    private val mediaPausePhrases = setOf(
        "वीडियो रोको", "video roko", "मीडिया पॉज़", "media pause",
        "वीडियो पॉज़", "video pause", "मीडिया रोको", "media roko"
    )

    /**
     * Chain todne wala pattern — shabd ke beech mein hi mile to hi tode.
     * Bade vakyansh PEHLE (warna "और फिर" se "और" pehle toot jata).
     * Akele "के" par KABHI mat todna — "अम्मी के नंबर" toot jayega.
     */
    private val chainSeparator = Regex(
        "(?<![\\p{L}0-9])(?:और\\s+फिर|aur\\s+phir|aur\\s+fir|उसके\\s+बाद|uske\\s+baad|और|फिर|aur|phir|fir|खोल\\s*कर|खोल\\s+के|khol\\s*kar|khol\\s+ke|दबा\\s*कर|दबा\\s+के|daba\\s*kar|daba\\s+ke|जा\\s*कर|जा\\s+के|ja\\s*kar|ja\\s+ke|लिख\\s*कर|लिख\\s+के|likh\\s*kar|likh\\s+ke)(?![\\p{L}0-9])",
        RegexOption.IGNORE_CASE
    )

    /** Poori boli hui line ko step-by-step commands mein todo. */
    fun parseChain(raw: String): List<VoiceCommand> {
        var cleaned = raw.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        // "खो लो" (do alag shabd, word-boundary) → "खोलो".
        cleaned = cleaned.replace(
            Regex("(?i)(?<![\\p{L}0-9])खो\\s+लो(?![\\p{L}0-9])"), "खोलो"
        )
        return splitChain(cleaned).map { parseSingle(it) }
    }

    /**
     * Chain ko segments mein todo — lekin "लिखकर / लिख के सर्च करो" par
     * split mat karo: wahan TypeText(text, submitAfterType = true) banta
     * hai, do alag step nahi.
     */
    private fun splitChain(text: String): List<String> {
        val segments = ArrayList<String>()
        var start = 0
        for (match in chainSeparator.findAll(text)) {
            val sep = match.value.replace(Regex("\\s+"), "").lowercase()
            if (sep == "लिखकर" || sep == "likhkar" ||
                sep == "लिखके" || sep == "likhke"
            ) {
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

    /**
     * Word-boundary safety: "बंद" sirf poora shabd ho to hi mile —
     * "बंदर" ya "नमस्कार" ke beech mein kabhi trigger na ho.
     */
    private fun containsWord(text: String, word: String): Boolean {
        return Regex("(?<![\\p{L}0-9])${Regex.escape(word)}(?![\\p{L}0-9])")
            .containsMatchIn(text)
    }

    /** "खोल दो" / "दबा दो" / "लिख दो" / "बंद कर दो" ko unke root roop mein lao. */
    private fun normalizeDoSuffix(text: String): String {
        var result = text
        result = result.replace(
            Regex("(?<![\\p{L}])(खोल|दबा|लिख)\\s+दो(?![\\p{L}])"), "$1"
        )
        result = result.replace(
            Regex("(?i)(?<![\\p{L}])(khol|daba|likh)\\s+do(?![\\p{L}])"), "$1"
        )
        result = result.replace(
            Regex("(?<![\\p{L}])बंद\\s+कर\\s+दो(?![\\p{L}])"), "बंद करो"
        )
        result = result.replace(
            Regex("(?i)(?<![\\p{L}])band\\s+kar\\s+do(?![\\p{L}])"), "band karo"
        )
        return result
    }

    /** Ek step ko command mein badlo. */
    fun parseSingle(segment: String): VoiceCommand {
        var text = segment.trim().replace(Regex("\\s+"), " ")
        // 0a. "थोड़ा नीचे/ऊपर" — cleanFillers SE PEHLE: "थोड़ा" khud
        // filler hai, warna katkar "नीचे"/"ऊपर" reh jata aur scroll
        // set mein nahi milta.
        val trimmedLower = text.lowercase()
        if (trimmedLower == "थोड़ा नीचे" || trimmedLower == "थोडा नीचे") {
            return VoiceCommand.Scroll(ScrollDirection.DOWN)
        }
        if (trimmedLower == "थोड़ा ऊपर" || trimmedLower == "थोडा ऊपर") {
            return VoiceCommand.Scroll(ScrollDirection.UP)
        }
        // 0. Sunna band karo — cleanFillers SE PEHLE: "सुनो" khud filler hai,
        // warna "सुनो बंद करो" se "सुनो" katkar "बंद करो" ban jata aur
        // galti se Home chala jata. "सोना" = "सुनना" ka galat-suna roop.
        val rawLower = text.lowercase()
        val hasListenWord = listOf(
            "सुनना", "सुना", "सुनो", "सोना", "माइक", "लिसनिंग", "listening"
        ).any { rawLower.contains(it) }
        val hasStopWord = listOf("बंद", "रोको", "स्टॉप", "stop")
            .any { rawLower.contains(it) }
        if (hasListenWord && hasStopWord) {
            return VoiceCommand.StopListening
        }
        text = HindiDictionary.cleanFillers(text)
        if (text.isEmpty()) return VoiceCommand.Unknown(segment)
        text = normalizeDoSuffix(text)
        val lower = text.lowercase()

        // 1. Number overlay dikhao / chhipao (word-boundary safe)
        if (Regex("(?i)(show\\s+numbers?|numbers?\\s+show|(नंबर|number)\\s+(दिखा|dikha))").containsMatchIn(text)) {
            return VoiceCommand.ShowNumbers
        }
        val hasNumberWord = containsWord(lower, "नंबर") || containsWord(lower, "number")
        if (hasNumberWord && hideWords.any { containsWord(lower, it) }) {
            return VoiceCommand.HideNumbers
        }

        // 2. Wapas / Home
        if (lower in setOf("वापस", "वापस जाओ", "back", "go back", "पीछे जाओ", "wapas jao", "peeche jao")) {
            return VoiceCommand.NavigateBack
        }
        if (lower in setOf("होम", "home", "होम स्क्रीन", "home screen", "होम पर जाओ", "go home")) {
            return VoiceCommand.GoHome
        }

        // 2b. App band karo — Home par jao (force-kill nahi, safe tareeka).
        // Akela "बंद करो" / "band karo" kabhi Home nahi — bolchaal mein
        // galti se koi app band na ho. Home sirf in saaf wakyansh se:
        if (lower in setOf(
                "ऐप बंद करो", "एप बंद करो", "इसे बंद करो", "इसको बंद करो",
                "यह ऐप बंद करो", "इस ऐप को बंद करो", "बाहर आओ", "बाहर निकलो",
                "होम जाओ", "close app", "close this app", "exit", "exit app",
                "go home", "app band karo", "ise band karo", "isko band karo"
            )
        ) {
            return VoiceCommand.CloseCurrentApp
        }

        // 2b2. "<ऐप> बंद करो / बंद कर दो / close" — dictionary YA phone mein
        // installed kisi bhi launcher app (jaise Pinterest) ka naam mile to
        // seedha Home (CloseCurrentApp), "close" button dabana nahi.
        val closeSuffixes = listOf(
            "बंद करो", "बंद कर दो", "को बंद करो", "को बंद कर दो",
            "band karo", "band kar do", "ko band karo", "ko band kar do",
            "close karo", "close kar do", "close"
        )
        val matchedSuffix = closeSuffixes.firstOrNull { lower.endsWith(it) }
        if (matchedSuffix != null) {
            val before = lower.removeSuffix(matchedSuffix)
                .removeSuffix(" को")
                .removeSuffix(" ko")
                .removeSuffix(" ऐप")
                .removeSuffix(" एप")
                .removeSuffix(" app")
                .trim()
            if (before.isNotEmpty()) {
                val inDict = HindiDictionary.resolveAppName(before, allowContains = true) != null
                val inInstalled = VaaniAccessibilityService.isInstalledApp(before)
                if (inDict || inInstalled) {
                    return VoiceCommand.CloseCurrentApp
                }
            }
        }

        // 2c. System commands — OpenApp SE PEHLE (warna "नोटिफिकेशन"
        // galti se Notes app khol deta).
        if (lower in setOf(
                "नोटिफिकेशन खोलो", "नोटिफिकेशन दिखाओ", "नोटिफिकेशन पैनल",
                "show notifications", "open notifications"
            )
        ) {
            return VoiceCommand.OpenNotifications
        }
        if (lower in setOf(
                "रीसेंट ऐप्स", "रीसेंट ऐप", "रिसेंट ऐप्स", "रिसेंट ऐप",
                "रीसेंट", "रिसेंट", "पिछला ऐप", "पिछले ऐप्स",
                "रीसेंट दिखाओ", "recent app", "recent apps", "show recents"
            )
        ) {
            return VoiceCommand.OpenRecents
        }

        // 3. Scroll up / down — bolchaal ke roop (sakht set).
        if (lower in setOf(
                "नीचे जाओ", "नीचे स्क्रॉल", "नीचे खिसकाओ", "थोड़ा नीचे",
                "स्क्रॉल डाउन", "scroll down", "neeche jao", "neeche khiskao"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.DOWN)
        }
        if (lower in setOf(
                "ऊपर जाओ", "ऊपर स्क्रॉल", "ऊपर खिसकाओ", "थोड़ा ऊपर",
                "स्क्रॉल अप", "scroll up", "upar jao", "upar khiskao"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.UP)
        }

        // 4. Search-submit: "X लिखकर / लिख के सर्च करो" / "सर्च करो X"
        Regex("(?i)^(.+?)\\s+(लिखकर|likhkar|लिख\\s+के|likh\\s+ke|टाइप\\s+करके|type\\s+karke)\\s+(सर्च|search)(\\s+(करो|karo))?$")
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

        // 4b. Camera shutter: "फोटो खींचो / सेल्फी लो / कैप्चर करो / फोटो क्लिक करो"
        // ("क्लिक करो" akela yahan nahi — wo button ka naam nahi, shutter ka kaam nahi)
        if (lower in photoPhrases) {
            return VoiceCommand.ClickByText("take photo")
        }

        // 4c. Media play / pause: "वीडियो चलाओ / रोको", "मीडिया प्ले / पॉज़"
        if (lower in mediaPlayPhrases) {
            return VoiceCommand.ClickByText("play")
        }
        if (lower in mediaPausePhrases) {
            return VoiceCommand.ClickByText("pause")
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
            extractOrdinal(text)?.let { ordinal ->
                if (ordinal == -1) return VoiceCommand.ClickNumber(0, isLast = true)
                if (ordinal in 1..35) return VoiceCommand.ClickNumber(ordinal)
            }
            extractNumber(text)?.let { number ->
                if (number in 1..35) return VoiceCommand.ClickNumber(number)
            }
            val target = tokens
                .filter { !matchesRoot(it, clickRoots) && it.lowercase() !in clickFillers }
                .joinToString(" ")
                .trim()
            if (target.isNotEmpty()) return VoiceCommand.ClickByText(target)
        }

        // 7b. Akele bola gaya app naam (dictionary — exact + phonetic)
        HindiDictionary.resolveAppName(text, allowContains = false)?.let {
            return VoiceCommand.OpenApp(it)
        }

        // 7c. Akele bola gaya button naam ("कॉल करो", "सर्च", "मैसेज भेजो")
        val withoutFillers = tokens
            .filter { it.lowercase() !in clickFillers }
            .joinToString(" ")
        HindiDictionary.buttonCanonical(withoutFillers)?.let {
            return VoiceCommand.ClickByText(it)
        }
        // Ulte kram mein — action wala shabd (jaise "भेजो") pehle mile.
        for (token in tokens.asReversed()) {
            HindiDictionary.buttonCanonical(token)?.let {
                return VoiceCommand.ClickByText(it)
            }
        }

        return VoiceCommand.Unknown(text)
    }

    /** Text mein se pehla number (1-35) nikalo — ank ya shabd, Hindi ya English. */
    fun extractNumber(text: String): Int? {
        // Pehle Devanagari ank ko Latin mein badlo, phir digit dhoondo.
        val latinised = text.map { devanagariDigits[it] ?: it }.joinToString("")
        Regex("\\d+").find(latinised)?.let { match ->
            return match.value.toIntOrNull()
        }
        // Phir shabd dhoondo (shabd ke beech mein hi).
        val lower = text.lowercase()
        for ((word, value) in HindiDictionary.hindiNumberWords + HindiDictionary.englishNumberWords) {
            if (containsWord(lower, word)) {
                return value
            }
        }
        return null
    }

    /**
     * Text mein se pehla ordinal nikalo — "पहला"→1 ... "पैंतीसवां"→35,
     * "आखिरी"/"last"→-1.
     */
    fun extractOrdinal(text: String): Int? {
        val lower = text.lowercase()
        for ((word, value) in HindiDictionary.hindiOrdinalWords + HindiDictionary.englishOrdinalWords) {
            if (containsWord(lower, word)) {
                return value
            }
        }
        return null
    }
}
