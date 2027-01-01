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
        "चला", "चलाओ", "ओपन", "khol", "kholo", "open", "launch"
    )
    private val clickRoots = setOf(
        "दबा", "दबाओ", "दबाएं", "दबाइए", "दबा दो",
        "क्लिक", "टैप", "प्रेस", "daba", "dabao", "click", "tap", "press"
    )
    private val typeRoots = setOf(
        "लिख", "लिखो", "लिखें", "लिखिए", "लिख दो",
        "टाइप", "likh", "likho", "type", "write"
    )

    /** Click target se hatane wale filler shabd. */
    private val clickFillers = setOf(
        "करो", "karo", "पर", "par", "को", "ko",
        "कर", "दो", "दीजिए", "कृपया", "प्लीज़", "प्लीज", "ज़रा", "जरा", "please"
    )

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
        "वीडियो पॉज़", "video pause", "मीडिया रोको", "media roko",
        // B9 (M31): media noun + "बंद करो" = media rokna, app band karna nahi.
        // 2b2 mein ye nouns exclude hain, isliye yahan ClickByText("pause") banta hai.
        "गाना बंद करो", "gaana band karo", "वीडियो बंद करो", "video band karo",
        "फोटो बंद करो", "photo band karo", "गीत बंद करो", "geet band karo",
        "संगीत बंद करो", "sangeet band karo", "म्यूजिक बंद करो", "music band karo",
        "मीडिया बंद करो", "media band karo"
    )

    /**
     * Media noun — gaana/video/photo/geet/sangeet/music/media. 2b2 (app-close)
     * se exclude karne ke liye: inke saath "बंद करो" media-pause hai, app-close nahi.
     */
    private fun isMediaNoun(word: String): Boolean {
        val w = word.trim().lowercase()
        return w in setOf(
            "गाना", "gaana", "गीत", "geet", "संगीत", "sangeet",
            "म्यूजिक", "music", "वीडियो", "video", "फोटो", "photo",
            "मीडिया", "media"
        )
    }

    /**
     * Chain todne wala pattern — shabd ke beech mein hi mile to hi tode.
     * Bade vakyansh PEHLE (warna "और फिर" se "और" pehle toot jata).
     * Akele "के" par KABHI mat todna — "अम्मी के नंबर" toot jayega.
     */
    private val chainSeparator = Regex(
        "(?<![\\p{L}0-9])(?:और\\s+फिर|aur\\s+phir|aur\\s+fir|उसके\\s+बाद|uske\\s+baad|और|फिर|aur|phir|fir|खोल\\s*कर|खोल\\s+के|khol\\s*kar|khol\\s+ke|दबा\\s*कर|दबा\\s+के|daba\\s*kar|daba\\s+ke|जा\\s*कर|जा\\s+के|ja\\s*kar|ja\\s+ke|लिख\\s*कर|लिख\\s+के|likh\\s*kar|likh\\s+ke)(?![\\p{L}0-9])",
        RegexOption.IGNORE_CASE
    )

    data class ChainParseResult(
        val normalizedText: String,
        val commands: List<VoiceCommand>
    )

    /** Poori boli hui line ko step-by-step commands mein todo. */
    fun parseChain(raw: String, hasPendingConfirmation: Boolean = false): List<VoiceCommand> =
        parseChainWithNorm(raw, hasPendingConfirmation).commands

    /**
     * Single source of truth for both execution and DebugLogStore:
     * returns the exact normalized string matched on alongside parsed commands,
     * while preserving raw segment text for TypeText / search payloads.
     */
    fun parseChainWithNorm(raw: String, hasPendingConfirmation: Boolean = false): ChainParseResult {
        val rawCollapsed = raw.trim().replace(Regex("\\s+"), " ")
        if (rawCollapsed.isEmpty()) return ChainParseResult("", emptyList())
        val normFull = TextNormalizer.normalizeForMatch(rawCollapsed)
        if (normFull.isEmpty()) return ChainParseResult("", emptyList())
        // Split rawCollapsed; rejoin "खो लो" in raw copy ONLY for chain-boundary detection
        val rawForSplit = rawCollapsed.replace(
            Regex("(?i)(?<![\\p{L}\\p{M}0-9])खो\\s+लो(?![\\p{L}\\p{M}0-9])"), "खोलो"
        )
        val segments = splitChain(rawForSplit)
        val commands = segments.map { parseSingle(it, hasPendingConfirmation) }
        return ChainParseResult(normFull, commands)
    }

    /**
     * Chain ko segments mein todo — lekin separator sirf tabhi boundary hai
     * jab uske DONO taraf ke spans alag-alag valid commands hon (B6, rule 9).
     * Type/Search payload ke andar "और"/"फिर" aaye ("टॉम और जैरी सर्च करो",
     * "राम फिर श्याम लिखो") to split mat karo — poora payload ek command
     * mein rehta hai, "टॉम और" chup-chaap nahi kho jata.
     * "लिखकर / लिख के सर्च करो" aur "फिर से" wale purane guards bhi rehte hain.
     * Do baarikiyan (M31 self-check ne pakdi):
     *  - Guarded separator (jaise "लिख के" + सर्च) right span ko kaat nahi
     *    sakta — right span agle NON-guarded separator tak (ya aakhir tak)
     *    jaata hai, warna "यूट्यूब खोलो और फिर नात लिख के सर्च करो" toot
     *    nahi pata ("नात" akela Unknown ban jata).
     *  - Compound "और फिर" ke baad "से" aaye ("...और फिर से दबाओ") to
     *    "फिर से" RepeatLast ka hissa hai — match ko "और" tak chhota karo,
     *    taaki tail "फिर से दबाओ" bane, "से दबाओ" nahi.
     *  - Aas-paas ke do separators ("और उसके बाद") ek hi boundary hain.
     */
    private fun splitChain(text: String): List<String> {
        val rawMatches = chainSeparator.findAll(text).toList()
        if (rawMatches.isEmpty()) return listOf(text).filter { it.isNotEmpty() }
        // (start, end) — compound "और फिर" + "से" ko "और" tak chhota karo.
        val matches = rawMatches.map { m ->
            val sep = m.value.replace(Regex("\\s+"), "").lowercase()
            val after = text.substring(m.range.last + 1).trimStart()
            if (sep in setOf("औरफिर", "aurphir", "aurfir") &&
                (after == "से" || after.startsWith("से ") ||
                    after.lowercase() == "se" || after.lowercase().startsWith("se "))
            ) {
                val firstWordEnd = m.value.indexOfFirst { it.isWhitespace() }
                    .takeIf { it > 0 } ?: m.value.length
                m.range.first to (m.range.first + firstWordEnd)
            } else {
                m.range.first to (m.range.last + 1)
            }
        }
        fun isGuarded(start: Int, end: Int): Boolean {
            val sep = text.substring(start, end)
                .replace(Regex("\\s+"), "").lowercase()
            val after = text.substring(end).trimStart()
            // "लिखकर / लिख के सर्च करो" — TypeText, split nahi.
            if (sep in setOf("लिखकर", "likhkar", "लिखके", "likhke") &&
                (after.startsWith("सर्च") || after.lowercase().startsWith("search"))
            ) {
                return true
            }
            // "फिर से" — "फिर" yahan dobara ka nishan hai, separator nahi.
            // "से" poora shabd ho to hi roko ("सेल्फी" par nahi).
            if (sep in setOf("फिर", "phir", "fir") &&
                (after.isEmpty() || after == "से" || after.startsWith("से ") ||
                    after.lowercase() == "se" || after.lowercase().startsWith("se "))
            ) {
                return true
            }
            return false
        }
        val segments = ArrayList<String>()
        var start = 0
        var i = 0
        while (i < matches.size) {
            val (mStart, mEnd) = matches[i]
            if (mStart < start || isGuarded(mStart, mEnd)) {
                i++
                continue
            }
            // Right span: guarded matches ko paar karo; aas-paas ke
            // non-guarded separators isi boundary ka hissa hain.
            var consumeEnd = mEnd
            var rightEnd = text.length
            var j = i + 1
            while (j < matches.size) {
                val (s2, e2) = matches[j]
                if (isGuarded(s2, e2)) {
                    j++
                    continue
                }
                if (text.substring(consumeEnd, s2).isBlank()) {
                    consumeEnd = e2
                    j++
                    continue
                }
                rightEnd = s2
                break
            }
            val left = text.substring(start, mStart).trim()
            val right = text.substring(consumeEnd, rightEnd).trim()
            val leftOk = left.isNotEmpty() && parseSingle(left) !is VoiceCommand.Unknown
            val rightOk = right.isNotEmpty() && parseSingle(right) !is VoiceCommand.Unknown
            if (leftOk && rightOk) {
                segments.add(left)
                start = consumeEnd
            }
            // Warna separator payload ka hissa hai — todna mat.
            i++
        }
        segments.add(text.substring(start).trim())
        return segments.filter { it.isNotEmpty() }
    }

    /**
     * Ek token root-set se milta hai ya nahi (exact ya phonetic ~80%+).
     * Threshold 0.72 se 0.80 kiya (fail-closed, 2026-12-09 F54 log):
     * "मैप"~"टाइप", "टाइम"~"टैप", "लिख"~"क्लिक" teeno 0.75 par galat
     * action banate the. Asli galat-sune roop ("दबावो"~"दबाओ" 0.83)
     * ab bhi milte hain; "ओपन"/"प्रेस" exact alias set mein hain.
     */
    private fun matchesRoot(token: String, roots: Set<String>): Boolean {
        val t = token.lowercase()
        if (t in roots) return true
        if (HindiDictionary.hindiNumberWords.containsKey(t) || Regex("^\\d+$").matches(t)) {
            return false
        }
        return roots.any { PhoneticNormalizer.similarity(t, it) >= 0.80 }
    }

    /**
     * Word-boundary safety: "बंद" sirf poora shabd ho to hi mile —
     * "बंदर" ya "नमस्कार" ke beech mein kabhi trigger na ho.
     */
    private fun containsWord(text: String, word: String): Boolean {
        return Regex("(?<![\\p{L}0-9])${Regex.escape(word)}(?![\\p{L}0-9])")
            .containsMatchIn(text)
    }

    /** Torch jaisa shabd — exact ya phonetic ~72%+ ("टॉच" ≈ "टॉर्च"). */
    private val torchWords = listOf(
        "टॉर्च", "torch", "फ्लैशलाइट", "flashlight", "लाइट", "light"
    )
    private val torchOnWords = listOf("जलाओ", "चालू", "ऑन", "on", "जला", "जलाना")
    private val torchOffWords = listOf("बंद", "बुझाओ", "ऑफ", "off", "बुझा", "बुझा दो")

    /**
     * Torch phonetic fallback — kisi token ka torch-words se aur kisi token
     * ka on/off-words se match (exact ya phonetic) mile to true.
     * "आवाज़ बंद करो" yahan nahi aata: "आवाज़" torch-words se nahi milta.
     */
    private val torchDirectionExclusions = setOf(
        "right", "left", "up", "down", "राइट", "लेफ्ट"
    )

    private fun matchesTorchPhrase(lower: String, stateWords: List<String>): Boolean {
        val tokens = lower.split(" ").filter { it.isNotEmpty() }
        val hasTorchWord = tokens.any { token ->
            if (token in torchDirectionExclusions) return@any false
            torchWords.any { w ->
                token == w || PhoneticNormalizer.similarity(token, w) >= 0.72
            }
        }
        if (!hasTorchWord) return false
        return tokens.any { token ->
            stateWords.any { w ->
                token == w || PhoneticNormalizer.similarity(token, w) >= 0.72
            }
        }
    }

    /**
     * StopListening phrase check (B10, M31) — word-boundary + nazdeeki.
     * Listen-word aur stop-word DONO poore shabd hon aur aas-paas hon
     * (beech mein zyada se zyada 2 shabd): "सुनना बंद करो" ✓,
     * "माइक्रोसॉफ्ट टीम्स बंद करो" ✗ ("माइक" poora shabd nahi),
     * "माइक चालू करके वीडियो बंद करो" ✗ (beech mein 3 shabd).
     */
    private fun isStopListeningPhrase(rawLower: String): Boolean {
        val listenWords = listOf(
            "सुनना", "सुना", "सुनो", "सोना", "माइक", "लिसनिंग", "listening",
            "sunna", "suno", "mic"
        )
        val stopWords = listOf("बंद", "रोको", "स्टॉप", "stop", "band", "roko")
        fun positions(words: List<String>): List<IntRange> {
            val out = ArrayList<IntRange>()
            for (w in words) {
                // Boundary mein \p{M} (marks: virama, matra, nukta) bhi —
                // bina iske "माइक" "माइक्रोसॉफ्ट" ke andar match ho jata hai
                // (virama \p{L} nahi hai), aur Rule 0 galat stop kar deta hai.
                val re = Regex("(?<![\\p{L}\\p{M}0-9])${Regex.escape(w)}(?![\\p{L}\\p{M}0-9])")
                re.findAll(rawLower).forEach { out.add(it.range) }
            }
            return out
        }
        val listenPos = positions(listenWords)
        val stopPos = positions(stopWords)
        if (listenPos.isEmpty() || stopPos.isEmpty()) return false
        for (lp in listenPos) {
            for (sp in stopPos) {
                val between = if (lp.last < sp.first) {
                    rawLower.substring(lp.last + 1, sp.first)
                } else {
                    rawLower.substring(sp.last + 1, lp.first)
                }
                val betweenWords = between.trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (betweenWords.size <= 2) return true
            }
        }
        return false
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

    /** Ek step ko command mein badlo (raw payload surakshit, match normalized). */
    fun parseSingle(segment: String, hasPendingConfirmation: Boolean = false): VoiceCommand {
        val rawTrimmed = segment.trim().replace(Regex("\\s+"), " ")
        if (rawTrimmed.isEmpty()) return VoiceCommand.Unknown(segment)
        var text = TextNormalizer.normalizeForMatch(rawTrimmed)
        if (text.isEmpty()) return VoiceCommand.Unknown(rawTrimmed)
        // 0a. "थोड़ा नीचे/ऊपर" — normalizeForMatch ke BAAD aur cleanFillers SE PEHLE.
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
        // B10 (M31): substring nahi — word-boundary + nazdeeki: "माइक्रोसॉफ्ट
        // टीम्स बंद करो" mein "माइक" poora shabd nahi hai (stop nahi), aur
        // "माइक चालू करके वीडियो बंद करो" mein listen/stop door-door hain.
        val rawLower = text.lowercase()
        if (isStopListeningPhrase(rawLower)) {
            return VoiceCommand.StopListening
        }
        // 0-cancel. Highest-priority Cancel ("रद्द करो" / "रुको" / "कैंसिल" / "cancel")
        val rawNormTrim = TextNormalizer.normalizeForMatch(rawTrimmed).lowercase()
        if (rawNormTrim in setOf(
                "रद्द करो", "रद्द कर दो", "रद्द", "कैंसिल करो", "कैंसिल",
                "रुको", "रुक जाओ", "cancel", "cancel karo", "stop action",
                "radd karo", "ruko", "मत करो"
            )
        ) {
            return VoiceCommand.CancelAction
        }
        // 0-confirm. Only matches when service actually has a pending confirmation!
        // NEVER matches bare "हाँ" / "हां" / "yes" (TV/background bleed risk).
        if (hasPendingConfirmation && rawNormTrim in setOf(
                "पक्का करो", "पक्का", "कन्फर्म करो", "कन्फर्म", "confirm", "pakka karo"
            )
        ) {
            return VoiceCommand.ConfirmAction
        }
        text = HindiDictionary.cleanFillers(text)
        if (text.isEmpty()) return VoiceCommand.Unknown(segment)
        text = normalizeDoSuffix(text)
        val lower = text.lowercase()

        // 0b. "फिर से / दोबारा / again" — pichla kaam dobara (Voice Access "Again").
        // Alag utterance mein aata hai — chain-splitter "फिर" ko yahan nahi todta.
        // B11 (M31): "फिर से दबाओ / दोबारा दबाओ" bhi RepeatLast hain.
        if (lower in setOf(
                "फिर से", "दोबारा", "फिर से करो", "एक बार फिर", "वही फिर से",
                "फिर से वही करो", "again", "repeat", "do it again",
                "phir se", "phir se karo", "dobara", "ek baar phir", "vahi phir se",
                "फिर से दबाओ", "दोबारा दबाओ", "फिर से दबा", "दोबारा दबा",
                "phir se dabao", "dobara dabao",
                "दोहराओ", "दोहरा", "dohrao", "अगेन"
            )
        ) {
            return VoiceCommand.RepeatLast
        }

        // 0c. "फिर से पूरा / again whole thing" — pichli POORI chain dobara
        // (B11, M31; Turn 012 rule 13 ka doosra scope). Atomic RepeatLast se alag.
        if (lower in setOf(
                "फिर से पूरा", "पूरा फिर से", "फिर से पूरा करो", "पूरा दोहराओ",
                "again whole thing", "repeat whole thing", "whole thing again",
                "phir se poora", "phir se poora karo"
            )
        ) {
            return VoiceCommand.RepeatChain
        }

        // 0d. "याद रखो <naam>" / "<naam> याद रखो" — saamne khule app ko
        // is naam se yaad rakho (CONTRACT §4, निजी उपनाम).
        Regex("^याद रखो\\s+(.+)$").find(lower)?.let {
            return VoiceCommand.RememberAppAlias(it.groupValues[1].trim())
        }
        Regex("^(.+?)\\s+याद रखो$").find(lower)?.let {
            return VoiceCommand.RememberAppAlias(it.groupValues[1].trim())
        }

        // 1. Number overlay dikhao / chhipao (word-boundary safe)
        if (Regex("(?i)(show\\s+numbers?|numbers?\\s+show|(नंबर|number)\\s+(दिखा|dikha))").containsMatchIn(text)) {
            return VoiceCommand.ShowNumbers
        }
        val hasNumberWord = containsWord(lower, "नंबर") || containsWord(lower, "number")
        if (hasNumberWord && hideWords.any { containsWord(lower, it) }) {
            return VoiceCommand.HideNumbers
        }

        // 2. Wapas / Home — "बैक जाओ / बैक करो / बैक / पीछे" bhi yahin
        // (M30 finding 1: pehle ye ClickByText("back") ban jate the aur
        // Pinterest jaise app mein back button na milne par fail hote the).
        if (lower in setOf(
                "वापस", "वापस जाओ", "back", "go back", "पीछे जाओ", "wapas jao",
                "peeche jao", "बैक जाओ", "बैक करो", "बैक", "back jao",
                "back karo", "पीछे", "पीछे करो"
            )
        ) {
            return VoiceCommand.NavigateBack
        }
        // Double-back asli command hai (chain ke do step nahi) — do BACK
        // ~150ms ke antar par dabte hain, taaki "फिर से बैक दबाओ" wale
        // apps se awaaz se bahar nikla ja sake.
        if (lower in setOf(
                "डबल बैक", "double back", "दो बार बैक", "दो बार वापस",
                "डबल वापस", "back back", "बैक बैक"
            )
        ) {
            return VoiceCommand.DoubleBack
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

        // 2c. System & Hardware Commands — 2b2 (app-close) SE PEHLE (B9, M31):
        // "टॉर्च बंद करो" par Torch app installed ho to bhi torch hi
        // band ho, CloseCurrentApp nahi. OpenApp aur ClickByText se bhi pehle.
        if (lower in setOf(
                "नोटिफिकेशन खोलो", "नोटिफिकेशन दिखाओ", "नोटिफिकेशन पैनल",
                "नोटिफिकेशन", "सूचना दिखाओ", "show notifications", "open notifications"
            )
        ) {
            return VoiceCommand.OpenNotifications
        }
        if (lower in setOf(
                "क्विक सेटिंग्स", "क्विक सेटिंग्स खोलो", "कंट्रोल सेंटर",
                "quick settings", "open quick settings"
            )
        ) {
            return VoiceCommand.OpenQuickSettings
        }
        if (lower in setOf(
                "रीसेंट ऐप्स", "रीसेंट ऐप", "रिसेंट ऐप्स", "रिसेंट ऐप",
                "रिसेंट एप्स", "रीसेंट एप्स", "रिसेंट एप", "रीसेंट एप",
                "रीसेंट", "रिसेंट", "पिछला ऐप", "पिछले ऐप्स",
                "रीसेंट दिखाओ", "recent app", "recent apps", "show recents"
            )
        ) {
            return VoiceCommand.OpenRecents
        }
        // Close-all (recents screen ka button) — 17 Dec log mein pehle
        // Unknown tha, doosri baar nBest fallback se daba. Ab seedha frame.
        if (lower in setOf(
                "क्लोज ऑल", "ऑल क्लोज", "close all", "all close",
                "सभी क्लोज करो", "सभी क्लोज", "सब क्लोज करो", "सभी बंद करो"
            )
        ) {
            return VoiceCommand.ClickByText("close all")
        }
        // Bug fix (20 Dec): minimize = Home, ignore nahi.
        if (lower in setOf(
                "मिनीमाइज", "मिनिमाइज", "मिनीमाइज करो", "मिनिमाइज करो",
                "मिनीमीजे", "minimize", "minimise"
            )
        ) {
            return VoiceCommand.GoHome
        }
        // Bug fix: setting-cheez (bluetooth/data/wifi) app nahi —
        // "ब्लूटूथ बंद करो" Home gaya tha, "चालु करो" app khola tha.
        // Ye kaam abhi app karta nahi, saaf Unknown (fail-closed).
        val settingNouns = setOf(
            "ब्लूटूथ", "bluetooth", "वाईफाई", "वाई-फाई", "wifi",
            "मोबाइल डाटा", "मोबाइल डेटा", "डाटा", "डेटा",
            "हॉटस्पॉट", "hotspot", "एयरप्लेन", "लोकेशन", "जीपीएस", "gps"
        )
        if (settingNouns.any { lower.startsWith(it) } &&
            listOf("बंद", "चालु", "चालू", "ओं", "ऑन", "ऑफ", "on", "off", "खोलो", "खोल", "open")
                .any { lower.contains(it) }
        ) {
            return VoiceCommand.Unknown(text)
        }
        if (lower in setOf(
                "स्क्रीनशॉट लो", "स्क्रीनशॉट खींचो", "स्क्रीनशॉट", "स्क्रीन कैप्चर",
                "screenshot lo", "screenshot", "take screenshot"
            )
        ) {
            return VoiceCommand.TakeScreenshot
        }
        if (lower in setOf(
                "स्क्रीन लॉक करो", "फोन लॉक करो", "लॉक स्क्रीन", "स्क्रीन बंद करो",
                "लॉक फोन", "फोन लॉक", "स्क्रीन लॉक", "लॉक करो",
                "lock screen", "lock phone", "screen lock karo"
            )
        ) {
            return VoiceCommand.LockScreen
        }
        if (lower in setOf(
                "टॉर्च जलाओ", "टॉर्च चालू करो", "टॉर्च ऑन करो", "टॉर्च ऑन",
                "फ्लैशलाइट जलाओ", "फ्लैशलाइट चालू करो", "लाइट जलाओ",
                "torch jalao", "torch chalu karo", "torch on", "flashlight on", "turn on flashlight",
                // M30 finding 7 — "टॉर्च" ke galat-sune roop + "लाइट" ke roop:
                "टॉच जलाओ", "टोर्च जलाओ", "टार्च जलाओ",
                "टॉच ऑन करो", "टोर्च ऑन करो", "टार्च ऑन करो",
                "टॉच ऑन", "टोर्च ऑन", "टार्च ऑन",
                "लाइट ऑन करो", "लाइट ऑन", "लाइट चालू करो",
                "light jalao", "light on"
            )
        ) {
            return VoiceCommand.ToggleTorch(true)
        }
        if (lower in setOf(
                "टॉर्च बंद करो", "टॉर्च बुझाओ", "टॉर्च ऑफ करो", "टॉर्च ऑफ",
                "फ्लैशलाइट बंद करो", "फ्लैशलाइट ऑफ",
                "torch band karo", "torch off", "flashlight off", "turn off flashlight",
                // M30 finding 7/8 — galat-sune roop + "लाइट" ke missing roop:
                "टॉच बंद करो", "टोर्च बंद करो", "टार्च बंद करो",
                "टॉच बुझाओ", "टोर्च बुझाओ", "टार्च बुझाओ",
                "टॉच ऑफ करो", "टोर्च ऑफ करो", "टार्च ऑफ",
                "लाइट बंद करो", "लाइट बुझाओ", "लाइट ऑफ करो", "लाइट ऑफ",
                "light band karo", "light bujhao", "light off"
            )
        ) {
            return VoiceCommand.ToggleTorch(false)
        }
        // Torch phonetic fallback (M30 finding 7/8, rule 17) — set mein na ho
        // to bhi: torch jaisa shabd + on/off wala shabd mile to torch hi samjho.
        // Jaise "टॉच जला दो" (set mein nahi) → ToggleTorch(true).
        if (matchesTorchPhrase(lower, torchOnWords)) {
            return VoiceCommand.ToggleTorch(true)
        }
        if (matchesTorchPhrase(lower, torchOffWords)) {
            return VoiceCommand.ToggleTorch(false)
        }
        if (lower in setOf(
                "आवाज़ बढ़ाओ", "आवाज बढ़ाओ", "वॉल्यूम बढ़ाओ", "आवाज़ तेज़ करो",
                "आवाज तेज करो", "वॉल्यूम अप", "awaz badhao", "awaaz badhao",
                "volume badhao", "volume up", "louder",
                // M30 finding 3 — nange roop ("और बढ़ाओ" chain-split ke baad "बढ़ाओ" banta hai):
                "बढ़ाओ", "और बढ़ाओ", "badhao", "aur badhao"
            )
        ) {
            return VoiceCommand.VolumeUp
        }
        if (lower in setOf(
                "आवाज़ कम करो", "आवाज कम करो", "वॉल्यूम कम करो", "आवाज़ धीमी करो",
                "आवाज धीरे करो", "वॉल्यूम डाउन", "awaz kam karo", "awaaz kam karo",
                "volume kam karo", "volume down",
                // M30 finding 3 — nange roop:
                "कम करो", "और कम करो", "kam karo", "aur kam karo"
            )
        ) {
            return VoiceCommand.VolumeDown
        }
        if (lower in setOf(
                "आवाज़ बंद करो", "आवाज बंद करो", "म्यूट करो", "साइलेंट करो",
                "फोन म्यूट करो", "awaz band karo", "mute karo", "volume mute"
            )
        ) {
            return VoiceCommand.VolumeMute
        }
        if (lower in setOf(
                "आवाज़ चालू करो", "आवाज चालू करो", "अनम्यूट करो", "आवाज़ खोलो",
                "awaz chalu karo", "unmute karo", "volume unmute"
            )
        ) {
            return VoiceCommand.VolumeUnmute
        }
        // Strict Noun-First Guard (Phase 3 / Step 1): never infer slider from number alone.
        parsePercentOrValueCommand(rawTrimmed, lower)?.let { return it }

        // 2b2. "<ऐप> बंद करो / बंद कर दो / close" — dictionary YA phone mein
        // installed kisi bhi launcher app (jaise Pinterest) ka naam mile to
        // seedha Home (CloseCurrentApp), "close" button dabana nahi.
        // B9 (M31): media noun (गाना/वीडियो/फोटो...) yahan se EXCLUDE —
        // "गाना बंद करो" ka matlab gaana rokna hai, Gaana app band karna nahi;
        // ye aage 4c media-pause par girta hai (ClickByText("pause")).
        val closeSuffixes = listOf(
            "बंद करो", "बंद कर दो", "को बंद करो", "को बंद कर दो",
            "band karo", "band kar do", "ko band karo", "ko band kar do",
            "close karo", "close kar do", "को बंद", "ko band",
            "close", "बंद", "band"
        )
        val matchedSuffix = closeSuffixes.firstOrNull { lower.endsWith(it) }
        if (matchedSuffix != null) {
            val afterSuffix = lower.removeSuffix(matchedSuffix)
                .removeSuffix(" को")
                .removeSuffix(" ko")
                .trim()
            val hadExplicitAppWord = afterSuffix.endsWith(" ऐप") ||
                afterSuffix.endsWith(" एप") ||
                afterSuffix.endsWith(" app")
            val before = afterSuffix
                .removeSuffix(" ऐप")
                .removeSuffix(" एप")
                .removeSuffix(" app")
                .trim()
            val foldedBefore = TextNormalizer.foldNukta(before)
            if (foldedBefore in setOf("फोन", "phone") && !hadExplicitAppWord) {
                return VoiceCommand.Unknown(rawTrimmed, UnknownReason.AMBIGUOUS_DEVICE_POWER)
            }
            if (before.isNotEmpty() && !isMediaNoun(before)) {
                val inDict = HindiDictionary.resolveAppName(before, allowContains = true) != null
                val inInstalled = VaaniAccessibilityService.isInstalledApp(before)
                if (inDict || inInstalled) {
                    return VoiceCommand.CloseCurrentApp
                }
            }
        }

        // 2b3. Close frame verb-first — "क्लोज इंस्टाग्राम" / "बंद इंस्टाग्राम"
        // / "क्लोज मैप" (9 Dec log: pehle Unknown). Target dictionary ya
        // installed app ho tabhi CloseCurrentApp; warna fail-closed Unknown.
        // Media noun ("बंद गाना") yahan bhi exclude hai.
        run {
            val closeTokens = lower.split(" ").filter { it.isNotEmpty() }
            if (closeTokens.size >= 2 &&
                closeTokens.first() in setOf("क्लोज", "बंद", "close", "band")
            ) {
                val rest = closeTokens.drop(1)
                    .dropWhile { it in setOf("करो", "karo") }
                    .joinToString(" ")
                    .removeSuffix(" ऐप").removeSuffix(" एप").removeSuffix(" app")
                    .trim()
                if (rest.isNotEmpty() && !isMediaNoun(rest) &&
                    (HindiDictionary.resolveAppName(rest, allowContains = true) != null ||
                        VaaniAccessibilityService.isInstalledApp(rest))
                ) {
                    return VoiceCommand.CloseCurrentApp
                }
            }
        }

        // 2d. Direct Text-Editing Commands (focused input field actions)
        if (lower in setOf(
                "सब मिटाओ", "सारा मिटाओ", "पूरा मिटाओ", "टेक्स्ट साफ करो",
                "सब साफ करो", "sab mitao", "sara mitao", "clear text", "clear all text"
            )
        ) {
            return VoiceCommand.ClearText
        }
        if (lower in setOf(
                "मिटाओ", "एक शब्द मिटाओ", "पीछे मिटाओ", "बैकस्पेस",
                "mitao", "backspace", "delete word", "delete last word",
                // B12 (M31): "डिलीट करो" bhi text-action hai (button click nahi) —
                // field focus mein ho to aakhri shabd mitao; field na ho to
                // service Delete button par girti hai (deleteLastWordOrClickDelete).
                "डिलीट करो", "delete karo", "डिलीट", "delete"
            )
        ) {
            return VoiceCommand.DeleteLastWord
        }
        if (lower in setOf(
                "कॉपी करो", "टेक्स्ट कॉपी करो", "नकल करो", "copy karo", "copy text"
            )
        ) {
            return VoiceCommand.CopyText
        }
        if (lower in setOf(
                "पेस्ट करो", "चिपकाओ", "यहाँ पेस्ट करो", "paste karo", "paste text", "chipkao"
            )
        ) {
            return VoiceCommand.PasteText
        }
        if (lower in setOf(
                "सब चुनो", "सारा चुनो", "ऑल सिलेक्ट करो", "sab chuno", "select all", "select all text"
            )
        ) {
            return VoiceCommand.SelectAllText
        }

        // 3. Scroll vs Swipe (Phase 5 Batch 1):
        // - Swipe = finger direction ("नीचे स्वाइप करो" -> finger DOWN)
        // - Scroll = content/viewport direction ("नीचे स्क्रॉल करो" -> finger UP)
        // - Reels/Shorts forward/backward ("अगली रील", "आगे स्वाइप", "swipe forward") -> Scroll(DOWN/UP)
        if (lower in setOf("नीचे स्वाइप करो", "स्वाइप डाउन", "swipe down")) {
            return VoiceCommand.Swipe(ScrollDirection.DOWN)
        }
        if (lower in setOf("ऊपर स्वाइप करो", "स्वाइप अप", "swipe up")) {
            return VoiceCommand.Swipe(ScrollDirection.UP)
        }
        if (lower in setOf(
                "बाएं स्वाइप करो", "लेफ्ट स्वाइप", "लेफ्ट स्वाइप करो", "swipe left", "left swipe", "स्वाइप लेफ्ट",
                "बाईं तरफ स्वाइप करो", "बाई तरफ स्वाइप करो", "बाएं तरफ स्वाइप करो"
            )
        ) {
            return VoiceCommand.Swipe(ScrollDirection.LEFT)
        }
        if (lower in setOf(
                "दाएं स्वाइप करो", "राइट स्वाइप", "राइट स्वाइप करो", "swipe right", "right swipe", "स्वाइप राइट",
                "दाहिनी स्वाइप करो", "दाहिनी तरफ स्वाइप करो", "दाईं तरफ स्वाइप करो", "दाई तरफ स्वाइप करो", "दाएं तरफ स्वाइप करो"
            )
        ) {
            return VoiceCommand.Swipe(ScrollDirection.RIGHT)
        }
        if (lower in setOf(
                "नीचे जाओ", "नीचे स्क्रॉल", "नीचे स्क्रॉल करो", "नीचे खिसकाओ", "थोड़ा नीचे",
                "स्क्रॉल डाउन", "अगली रील", "अगला शॉर्ट", "आगे स्वाइप करो",
                "scroll down", "neeche jao", "neeche khiskao", "next reel", "next short",
                "swipe forward", "swipe forwards", "आगे स्वाइप"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.DOWN)
        }
        if (lower in setOf(
                "ऊपर जाओ", "ऊपर स्क्रॉल", "ऊपर स्क्रॉल करो", "ऊपर खिसकाओ", "थोड़ा ऊपर",
                "स्क्रॉल अप", "पिछली रील", "पिछला शॉर्ट",
                "scroll up", "upar jao", "upar khiskao", "previous reel", "previous short",
                "swipe backward", "swipe backwards", "पीछे स्वाइप"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.UP)
        }
        if (lower in setOf(
                "बाएं जाओ", "बाएं खिसकाओ", "bayen jao",
                "बाएं स्क्रॉल", "बाएं स्क्रॉल करो", "स्क्रॉल लेफ्ट", "scroll left",
                "बाईं तरफ जाओ", "बाई तरफ जाओ", "बाएं तरफ जाओ"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.LEFT)
        }
        if (lower in setOf(
                "दाएं जाओ", "दाएं खिसकाओ", "dayen jao",
                "दाएं स्क्रॉल", "दाएं स्क्रॉल करो", "स्क्रॉल राइट", "scroll right",
                "दाहिनी तरफ जाओ", "दाईं तरफ जाओ", "दाई तरफ जाओ", "दाएं तरफ जाओ"
            )
        ) {
            return VoiceCommand.Scroll(ScrollDirection.RIGHT)
        }


        // 3b. Scroll to top / bottom (Phase 5 Batch 2)
        if (lower in setOf(
                "सबसे ऊपर जाओ", "सबसे ऊपर स्क्रॉल करो", "टॉप पर जाओ", "scroll to top", "go to top"
            )
        ) {
            return VoiceCommand.ScrollToEdge(toTop = true)
        }
        if (lower in setOf(
                "सबसे नीचे जाओ", "सबसे नीचे स्क्रॉल करो", "बॉटम पर जाओ", "नीचे अंत तक जाओ",
                "scroll to bottom", "go to bottom"
            )
        ) {
            return VoiceCommand.ScrollToEdge(toTop = false)
        }

        // 3c. Targeted Item Gestures — Step 7 (clickRoots) SE PEHLE (taaki "long press 3" hijack na ho)
        parseTargetedLongPress(rawTrimmed, lower)?.let { return it }
        parseTargetedSwipe(rawTrimmed, lower)?.let { return it }

        // 4. Search-submit (rawClean se payload nikalo taaki nukta/digits/ASR-split surakshit rahen)
        // TinyASR ka aakhri "." search-frame ke $ anchor ko todta tha —
        // match ke liye aakhri punctuation hatao, beech ka payload waisa hi.
        val rawClean = HindiDictionary.cleanFillers(rawTrimmed)
        val rawCleanSearch = rawClean.trimEnd('.', '!', '?', '।', ',', ';', ':').trim()
        Regex("(?i)^(.+?)\\s+(लिखकर|likhkar|लिख\\s+कर|likh\\s+kar|लिख\\s+के|likh\\s+ke|टाइप\\s+करके|type\\s+karke)\\s+(सर्च|search)(\\s+(करो|karo))?$")
            .find(rawCleanSearch)?.let {
                val query = it.groupValues[1].trim()
                if (query.isNotEmpty()) {
                    return VoiceCommand.TypeText(query, submitAfterType = true)
                }
            }
        Regex("(?i)^(सर्च|search)\\s+(करो|karo)\\s+(.+)$").find(rawCleanSearch)?.let {
            return VoiceCommand.TypeText(it.groupValues[3].trim(), submitAfterType = true)
        }
        Regex("(?i)^(.+?)\\s+(सर्च|search)\\s+(करो|karo)$").find(rawCleanSearch)?.let {
            val query = it.groupValues[1].trim()
            if (query.isNotEmpty()) {
                return VoiceCommand.TypeText(query, submitAfterType = true)
            }
        }
        if (lower == "सर्च करो" || lower == "search karo") {
            return VoiceCommand.ClickByText("सर्च")
        }
        Regex("(?i)^(सर्च|search)\\s+(.+)$").find(rawCleanSearch)?.let {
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

        // 4d. Tab — "मैसेज टैब खोलो" / "होम टैब": tab-bar node ko tarjeeh
        // (rule 15: navigation ke liye tab, button se upar). OpenApp se
        // PEHLE — warna "मैसेज टैब खोलो" OpenApp("मैसेज टैब") ban jata.
        extractTabTarget(lower)?.let { return VoiceCommand.ClickTab(it) }

        val tokens = text.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return VoiceCommand.Unknown(text)

        // 5. Open frame (CONTRACT §2) — verb pehle ya aakhir mein,
        // "करो" wala roop bhi: "नाथ बुक ओपन करो" -> OpenApp("नाथ बुक").
        // Frame ke liye standalone "करो/कर दो" hata do; app-naam mein
        // ye shabd nahi hote. Type payload (step 6) asli tokens use karta hai.
        val frameTokens = tokens.filter {
            it.lowercase() !in setOf("करो", "karo", "कर", "दो", "दीजिए")
        }
        if (frameTokens.size > 1 && matchesRoot(frameTokens.first(), openRoots)) {
            return VoiceCommand.OpenApp(frameTokens.drop(1).joinToString(" "))
        }
        if (frameTokens.size > 1 && matchesRoot(frameTokens.last(), openRoots)) {
            return VoiceCommand.OpenApp(frameTokens.dropLast(1).joinToString(" "))
        }

        // 6. Type — root match norm tokens par, payload rawTokens se (nukta/digits surakshit)
        val rawTokens = normalizeDoSuffix(rawClean).split(" ").filter { it.isNotEmpty() }
        if (matchesRoot(tokens.first(), typeRoots) && tokens.size > 1) {
            val payload = if (rawTokens.size > 1) rawTokens.drop(1).joinToString(" ") else tokens.drop(1).joinToString(" ")
            return VoiceCommand.TypeText(payload)
        }
        if (tokens.size > 1 && matchesRoot(tokens.last(), typeRoots)) {
            val payload = if (rawTokens.size > 1) rawTokens.dropLast(1).joinToString(" ") else tokens.dropLast(1).joinToString(" ")
            return VoiceCommand.TypeText(payload)
        }

        // 7. Click — kahin bhi click root mile
        if (tokens.any { matchesRoot(it, clickRoots) }) {
            // Fail-closed: "लॉन्ग प्रेस <naam>" long-press hai, aam click nahi.
            // Verb-first long-press frame abhi nahi hai (frame-table PR mein
            // aayega) — tab tak galat jagah dabane se Unknown behtar hai.
            if (tokens.any { it.lowercase() in setOf("लॉन्ग", "लोंग", "long") }) {
                return VoiceCommand.Unknown(text)
            }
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

        // 7a. Back frame — chhote vakya ke aakhir mein "बैक/back" ho to
        // NavigateBack ("मेंबर्स बैक", 17 Dec log; pehle ClickByText("back")
        // bankar 4.7s Smart Wait mein fail hota tha).
        if (tokens.size in 2..3 && tokens.last().lowercase() in setOf("बैक", "back")) {
            return VoiceCommand.NavigateBack
        }

        // Bug fix (20 Dec log): kriya/screen shabd bare app nahi.
        // "बंद" BandLab, "क्लोज" koi app, "स्टोरी/रील" Instagram ke
        // andar doosra app khol rahe the.
        when (text.lowercase()) {
            "बंद", "बंध", "band" -> return VoiceCommand.Unknown(text)
            "क्लोज", "close" -> return VoiceCommand.CloseCurrentApp
            "स्टोरी", "story", "स्टोरीस" -> return VoiceCommand.ClickByText("story")
            "रील", "रील्स", "reel", "reels" -> return VoiceCommand.ClickByText("reels")
            "कॉल लगाओ", "call lagao" -> return VoiceCommand.Unknown(text)
            "तेरी", "हम तेरी" -> return VoiceCommand.Unknown(text)
        }

        // 7b. Akele bola gaya app naam (dictionary — exact + phonetic)
        HindiDictionary.resolveAppName(text, allowContains = false)?.let {
            return VoiceCommand.OpenApp(it)
        }
        // 7b2. App-naam setu (CONTRACT §4): dictionary mein na ho to bhi
        // installed list se dhvani-roop milan — "क्लाउड", "फाइल", "म्यूजिक"
        // akele bolne par khulein (17 Dec log). Chhota vakya hi, taaki
        // baatcheet app na khol de.
        val bareVerbTokens = setOf("लगाओ", "चालु", "चालू", "बंद", "क्लोज", "खोलो", "करो")
        if (tokens.size in 1..3 && text.length >= 3 &&
            tokens.none { it.lowercase() in bareVerbTokens } &&
            VaaniAccessibilityService.isInstalledApp(text)
        ) {
            return VoiceCommand.OpenApp(text)
        }

        // 7c. Akele bola gaya button naam ("कॉल करो", "सर्च", "मैसेज भेजो")
        // Fail-closed (CONTRACT §3): bina click-verb ke ClickByText sirf tab,
        // jab poora vakya hi button ka naam ho, ya aakhri shabd button-verb ho
        // aur vakya chhota (2-3 shabd) ho. Beech ka shabd uthakar click kabhi
        // nahi — "नाथ बुक ओपन करो" mein "open" aur "फोन पे बंद" mein "pay"
        // isi purane token-scan se dabta tha (2026-12-09 F54 log).
        val withoutFillers = tokens
            .filter { it.lowercase() !in clickFillers }
            .joinToString(" ")
        HindiDictionary.buttonCanonical(withoutFillers)?.let {
            return VoiceCommand.ClickByText(it)
        }
        val cleanTokens = withoutFillers.split(" ").filter { it.isNotEmpty() }
        if (cleanTokens.size in 2..3) {
            val canonical = HindiDictionary.buttonCanonical(cleanTokens.last().lowercase())
            if (canonical != null) {
                // "open"/"close" app-frame ke verb hain, button nahi — pehle
                // content ho to ye frame hai, click nahi (purane R9 guard ka
                // vistaar; frame-table PR inhe sahi command banayega).
                if (canonical !in setOf("open", "close")) {
                    return VoiceCommand.ClickByText(canonical)
                }
            }
        }

        return VoiceCommand.Unknown(text)
    }


    private fun parseDirectionWord(tokenLower: String): ScrollDirection? = when (tokenLower.trim()) {
        "बाएं", "बाएँ", "बाएं तरफ", "बाएँ तरफ", "बाईं तरफ", "बाई तरफ", "लेफ्ट", "left" -> ScrollDirection.LEFT
        "दाएं", "दाएँ", "दाएं तरफ", "दाएँ तरफ", "दाहिनी", "दाहिनी तरफ", "दाईं तरफ", "दाई तरफ", "राइट", "right" -> ScrollDirection.RIGHT
        "ऊपर", "ऊपर की तरफ", "अप", "up" -> ScrollDirection.UP
        "नीचे", "नीचे की तरफ", "डाउन", "down" -> ScrollDirection.DOWN
        else -> null
    }

    private fun parseTargetedTarget(rawTarget: String, direction: ScrollDirection): VoiceCommand {
        val clean = rawTarget.trim()
        if (clean.isEmpty()) return VoiceCommand.Unknown(rawTarget)
        val digitOnly = clean.map { devanagariDigits[it] ?: it }.joinToString("")
        if (Regex("^\\d+$").matches(digitOnly)) {
            val num = digitOnly.toIntOrNull()
            return if (num != null && num in 1..35) {
                VoiceCommand.SwipeOnNumber(num, direction)
            } else {
                VoiceCommand.Unknown(rawTarget, UnknownReason.OUT_OF_RANGE)
            }
        }
        extractNumber(clean)?.let { n ->
            if (HindiDictionary.hindiNumberWords.containsKey(clean.lowercase()) ||
                Regex("^(एक|दो|तीन|चार|पांच|पाँच|छह|छः|सात|आठ|नौ|दस)$").matches(clean.lowercase())
            ) {
                return VoiceCommand.SwipeOnNumber(n, direction)
            }
        }
        return VoiceCommand.SwipeOnText(clean, direction)
    }

    private fun parseTargetedSwipe(rawTrimmed: String, lower: String): VoiceCommand? {
        val dirGroup = "बाएं|बाएँ|बाएं तरफ|बाएँ तरफ|बाईं तरफ|बाई तरफ|लेफ्ट|दाएं|दाएँ|दाएं तरफ|दाएँ तरफ|दाहिनी तरफ|दाहिनी|दाईं तरफ|दाई तरफ|राइट|ऊपर की तरफ|ऊपर|अप|नीचे की तरफ|नीचे|डाउन|left|right|up|down"
        val hiRx = Regex("^(.+?)\\s+(?:पर|को)\\s+($dirGroup)\\s+स्वाइप(?:\\s+करो)?$")
        hiRx.find(lower)?.let { m ->
            val target = m.groupValues[1].trim()
            val dir = parseDirectionWord(m.groupValues[2].lowercase()) ?: return null
            if (target.isNotEmpty()) return parseTargetedTarget(target, dir)
        }
        val enRx1 = Regex("^swipe\\s+(left|right|up|down)\\s+(?:on\\s+)?(.+?)$", RegexOption.IGNORE_CASE)
        enRx1.find(lower)?.let { m ->
            val dir = parseDirectionWord(m.groupValues[1].lowercase()) ?: return null
            val target = m.groupValues[2].trim()
            if (target.isNotEmpty()) return parseTargetedTarget(target, dir)
        }
        val enRx2 = Regex("^swipe\\s+(\\d+)\\s+(left|right|up|down)$", RegexOption.IGNORE_CASE)
        enRx2.find(lower)?.let { m ->
            val dir = parseDirectionWord(m.groupValues[2].lowercase()) ?: return null
            return parseTargetedTarget(m.groupValues[1], dir)
        }
        return null
    }

    private fun parseTargetedLongPress(rawTrimmed: String, lower: String): VoiceCommand? {
        val hiRx = Regex("^(.+?)\\s+(?:को|पर)\\s+(?:दबाए\\s+रखो|लॉन्ग\\s+प्रेस(?:\\s+करो)?)$")
        // Frame-table (9 Dec log): Devanagari verb-first "लॉन्ग प्रेस पिंटरेस्ट"
        // aur bina को/पर suffix "पिंटरेस्ट लॉन्ग प्रेस" bhi long-press hain.
        val hiVerbFirstRx = Regex("^(?:लॉन्ग|लोंग)\\s+प्रेस\\s+(?:करो\\s+)?(.+?)$")
        val hiSuffixRx = Regex("^(.+?)\\s+(?:लॉन्ग|लोंग)\\s+प्रेस(?:\\s+करो)?$")
        val enRx = Regex("^long\\s+press\\s+(?:on\\s+)?(.+?)$", RegexOption.IGNORE_CASE)
        val enSuffixRx = Regex("^(.+?)\\s+(?:(?:को|पर)\\s+)?long\\s+press(?:\\s+(?:करो|कर\\s+दो|karo))?$", RegexOption.IGNORE_CASE)
        val rawTarget = hiRx.find(lower)?.groupValues?.get(1)?.trim()
            ?: hiVerbFirstRx.find(lower)?.groupValues?.get(1)?.trim()
            ?: hiSuffixRx.find(lower)?.groupValues?.get(1)?.trim()
            ?: enRx.find(lower)?.groupValues?.get(1)?.trim()
            ?: enSuffixRx.find(lower)?.groupValues?.get(1)?.trim()
            ?: return null
        if (rawTarget.isEmpty()) return null
        val digitOnly = rawTarget.map { devanagariDigits[it] ?: it }.joinToString("")
        if (Regex("^\\d+$").matches(digitOnly)) {
            val num = digitOnly.toIntOrNull()
            return if (num != null && num in 1..35) {
                VoiceCommand.LongPressNumber(num)
            } else {
                VoiceCommand.Unknown(rawTrimmed, UnknownReason.OUT_OF_RANGE)
            }
        }
        if (HindiDictionary.hindiNumberWords.containsKey(rawTarget.lowercase())) {
            extractNumber(rawTarget)?.let { return VoiceCommand.LongPressNumber(it) }
        }
        return VoiceCommand.LongPressText(rawTarget)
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
     * "नब्बे परसेंट" / "90%" / "पचास परसेंट" se 0-100 number nikalo.
     * Pehle ank (Devanagari bhi), phir dahai wale shabd, phir 1-35 wale.
     */
    fun extractPercent(text: String): Int? {
        // Pehle Devanagari ank ko Latin mein badlo, phir digit dhoondo.
        val latinised = text.map { devanagariDigits[it] ?: it }.joinToString("")
        Regex("\\d+").find(latinised)?.let { match ->
            return match.value.toIntOrNull()
        }
        // Phir shabd dhoondo (shabd ke beech mein hi).
        val lower = text.lowercase()
        for ((word, value) in HindiDictionary.hindiPercentWords + HindiDictionary.englishPercentWords) {
            if (containsWord(lower, word)) {
                return value
            }
        }
        for ((word, value) in HindiDictionary.hindiNumberWords + HindiDictionary.englishNumberWords) {
            if (containsWord(lower, word)) {
                return value
            }
        }
        return null
    }

    /**
     * "मैसेज टैब खोलो" / "होम टैब" / "messages tab" se tab ka naam nikalo.
     * Naam kuch bhi ho sakta hai — service tab-bar node ko tarjeeh dekar
     * dhoondhti hai, na mile to aam click par girti hai.
     */
    private fun extractTabTarget(lower: String): String? {
        val suffixes = listOf(
            " टैब खोलो", " टैब दिखाओ", " टैब पर जाओ", " टैब", " tab"
        )
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val name = lower.removeSuffix(suffix).trim()
                if (name.isNotEmpty()) return name
                return null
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

    // ---- Phase 3 (Step 1): Strict Noun-First Guard ----

    private val percentMarkerWords = setOf("परसेंट", "percent", "प्रतिशत", "फीसदी")
    private val volumeNouns = setOf(
        "आवाज", "वॉल्यूम", "वाल्यूम", "साउंड", "awaaz", "awaz", "volume", "sound"
    )
    private val brightnessNouns = setOf("ब्राइटनेस", "brightness")
    private val ambiguousSettingNouns = setOf("लाइट", "रोशनी", "light", "स्क्रीन", "screen")
    private val readOnlyNouns = setOf("बैटरी", "battery", "चार्ज", "चार्जिंग", "charging", "स्टोरेज")
    private val nonPercentUnits = setOf(
        "मिनट", "सेकंड", "घंटा", "घंटे", "बजे", "minute", "minutes", "min", "second", "seconds", "hour", "hours"
    )
    private val appTrapWords = setOf("ऐप", "एप", "app", "बूस्टर", "booster")
    private val negationWords = setOf("मत", "mat", "नहीं", "नही", "nahi", "nahin", "don't", "dont")

    private fun parsePercentOrValueCommand(rawOriginal: String, lowerNorm: String): VoiceCommand? {
        val rawTokens = lowerNorm.split(" ").filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return null
        val foldedTokens = rawTokens.map { TextNormalizer.foldNukta(it) }

        val hasPercent = lowerNorm.contains("%") || foldedTokens.any { it in percentMarkerWords }
        val hasUnitWord = foldedTokens.any { it in nonPercentUnits }
        val hasAnySettingNoun = foldedTokens.any {
            it in volumeNouns || it in brightnessNouns || it in ambiguousSettingNouns || it in readOnlyNouns
        }
        val numVal = extractPercent(lowerNorm)

        // Trigger only on explicit percent marker, OR setting noun + number + non-percent unit
        if (!hasPercent && !(hasAnySettingNoun && hasUnitWord && numVal != null)) {
            return null
        }

        // 1. Negation check (trailing "ना"/"na" is a polite Hindi softener, NOT negation)
        val hasNegation = foldedTokens.any { it in negationWords } ||
            foldedTokens.dropLast(1).any { it == "ना" || it == "na" }
        if (hasNegation) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.NEGATED)
        }

        // 2. Non-percent unit check ("आवाज़ 30 मिनट")
        if (hasUnitWord) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.NON_PERCENT_UNIT)
        }

        // 3. App/alias trap check ("वॉल्यूम बूस्टर ऐप 30% करो")
        if (foldedTokens.any { it in appTrapWords }) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.APP_OR_ALIAS)
        }

        // 4. Token-level noun classification
        val hasVol = foldedTokens.any { it in volumeNouns }
        val hasBright = foldedTokens.any { it in brightnessNouns }
        val hasAmbiguous = foldedTokens.any { it in ambiguousSettingNouns }
        val hasReadOnly = foldedTokens.any { it in readOnlyNouns }

        if (hasReadOnly && !hasVol && !hasBright) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.READ_ONLY_NOUN)
        }
        if (hasAmbiguous && !hasVol && !hasBright) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.AMBIGUOUS_NOUN)
        }
        if ((hasVol && hasBright) || ((hasVol || hasBright) && (hasAmbiguous || hasReadOnly))) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.CONFLICTING_NOUNS)
        }
        if (hasBright) {
            // Brightness setter not implemented yet — fail closed, never touch Volume
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.UNSUPPORTED_SETTING)
        }
        if (!hasVol) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.NO_NOUN)
        }

        // Audit fix: lamba vaakya bina kriya ke SetVolume na bane —
        // "आवाज़ सौ प्रतिशत साफ़ है" baatcheet hai, command nahi.
        // Chhota frame ("आवाज़ 50 प्रतिशत") ya kriya ("करो/रखो/set")
        // ho tabhi aage.
        val setVerbs = setOf("करो", "कर", "रखो", "रख", "दो", "set", "karo", "kar", "rakho", "do")
        if (rawTokens.size > 4 && foldedTokens.none { it in setVerbs }) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.NO_NOUN)
        }

        // 5. Unambiguous Volume + Range check (0..100, never silent clamp)
        val pct = numVal ?: return VoiceCommand.Unknown(rawOriginal, UnknownReason.NO_NOUN)
        if (pct !in 0..100) {
            return VoiceCommand.Unknown(rawOriginal, UnknownReason.OUT_OF_RANGE)
        }
        return VoiceCommand.SetVolume(pct)
    }
}
