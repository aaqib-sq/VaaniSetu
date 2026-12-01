package com.aaqib.vaanisetu.parser

/**
 * VaaniSetu ki Hindi/Hinglish dictionary — insaani star ki bolchaal.
 *
 * - Filler / Noise Cleaner: "ज़रा यूट्यूब खोल दो भाई" → "यूट्यूब खोल दो".
 * - Top Indian Apps Aliases (55+): shuddh Hindi, Hinglish aur galat
 *   sune jaane wale roop — "यूट्यूब", "वाट्सऐप", "जीपे", "पेटीएम".
 * - UI Button Synonyms (55+): "खोजो", "भेजो", "छोड़ो", "अनुमति",
 *   "फोटो खींचो" → take photo, "सब्सक्राइब", "म्यूट" aadi.
 * - Numbers + Ordinals (1–35): ank, Hindi/English shabd, "पहला",
 *   "दूसरा", "आखिरी" (last).
 *
 * Pure Kotlin, koi third-party library nahi. Devanagari yahan sirf
 * String literal mein hai — Char literal mein nukta/jod wale akshar
 * kabhi mat likhna (run 9/10 wala compile fail wapas aa jayega).
 */
object HindiDictionary {

    // ---- Filler / Noise Cleaner ----

    /**
     * Akele shabd ke roop mein hatane wale filler (lowercase compare).
     * SAKHT LIST — "सुनो", "देखो", "ना", "तो", "अभी", "वाला", "मेरा",
     * "मेरी", "मुझे", "सुनना", "बंद", "और", "फिर" yahan KABHI nahi aane
     * chahiye, warna "सुनो बंद करो", "फोटो देखो", "मेरा मैक्रो" kat jayenge.
     */
    private val fillerWords: Set<String> = setOf(
        "ज़रा", "जरा", "प्लीज़", "प्लीज", "कृपया", "भाई", "भैया",
        "यार", "बॉस", "अरे", "चलो", "अच्छा", "जी", "थोड़ा", "थोडा",
        "please", "zara", "bhai", "bhaiya", "yaar", "arre",
        "kindly", "thoda", "ji", "achha"
    )

    /** Multi-word filler phrases — pehle ye hatate hain (sakht list). */
    private val fillerPhrases: List<String> = listOf(
        "एक काम करो", "थोड़ा सा", "थोडा सा", "जरा सा", "ज़रा सा",
        "कृपया करके", "एक सेकंड"
    )

    /** Command se bolchaal ke faltu shabd saaf karo. */
    fun cleanFillers(text: String): String {
        var result = text
        for (phrase in fillerPhrases) {
            result = result.replace(
                Regex("(?i)(?<![\\p{L}0-9])${Regex.escape(phrase)}(?![\\p{L}0-9])"), " "
            )
        }
        return result.split(" ")
            .filter { it.isNotEmpty() }
            .filter { it.lowercase() !in fillerWords }
            .joinToString(" ")
    }

    // ---- Top Indian Apps Aliases (55+) ----

    /** Canonical English naam → Hindi/Hinglish/galat-sune roop. */
    val appAliases: Map<String, List<String>> = mapOf(
        "youtube" to listOf("यूट्यूब", "यूटूब", "यू ट्यूब", "यु ट्यूब", "yt", "u tube", "यूट्यूब ऐप"),
        "whatsapp" to listOf("व्हाट्सएप", "वॉट्सऐप", "वाट्सऐप", "वाट्सअप", "watsapp", "whats app", "व्हाट्सएप ऐप"),
        "instagram" to listOf("इंस्टाग्राम", "इन्स्टाग्राम", "इंस्टा", "insta"),
        "chrome" to listOf("क्रोम", "गूगल क्रोम", "google chrome"),
        "camera" to listOf("कैमरा", "कैम"),
        "gallery" to listOf("गैलरी", "फोटो", "photos"),
        "settings" to listOf("सेटिंग्स", "सेटिंग"),
        "phone" to listOf("फोन", "डायलर", "dialer"),
        "messages" to listOf("मैसेज", "मेसेज", "sms", "एसएमएस"),
        "maps" to listOf("मैप्स", "मैप", "गूगल मैप", "google maps"),
        "gmail" to listOf("जीमेल", "मेल", "mail", "गूगल मेल"),
        "telegram" to listOf("टेलीग्राम", "टेली"),
        "google pay" to listOf("गूगल पे", "gpay", "जीपे", "जी पे"),
        "phonepe" to listOf("फोनपे", "फोन पे"),
        "paytm" to listOf("पेटीएम", "पे टी एम"),
        "flipkart" to listOf("फ्लिपकार्ट", "फ्लिप कार्ट"),
        "amazon" to listOf("अमेज़न", "एमेज़ॉन", "एमेजॉन"),
        "zomato" to listOf("ज़ोमैटो", "जोमैटो"),
        "swiggy" to listOf("स्विगी", "स्वीगी"),
        "jiocinema" to listOf("जियो सिनेमा", "जियोसिनेमा"),
        "hotstar" to listOf("हॉटस्टार", "डिज़्नी हॉटस्टार", "disney hotstar"),
        "calculator" to listOf("कैलकुलेटर", "कैल्सी"),
        "clock" to listOf("घड़ी", "अलार्म", "alarm", "क्लॉक"),
        "facebook" to listOf("फेसबुक", "एफबी", "fb"),
        "snapchat" to listOf("स्नैपचैट", "स्नैप"),
        "spotify" to listOf("स्पॉटिफाई", "स्पोटिफाई"),
        "mx player" to listOf("एमएक्स प्लेयर", "mxplayer"),
        "vlc" to listOf("वीएलसी"),
        "file manager" to listOf("फाइल मैनेजर", "फाइल्स", "files", "मेरी फाइलें", "my files"),
        "contacts" to listOf("कॉन्टैक्ट", "संपर्क", "सम्पर्क"),
        "calendar" to listOf("कैलेंडर"),
        "notes" to listOf("नोट्स", "नोट", "notepad"),
        "weather" to listOf("मौसम", "वेदर"),
        "play store" to listOf("प्ले स्टोर", "प्लेस्टोर"),
        "youtube music" to listOf("यूट्यूब म्यूजिक", "वाईटी म्यूजिक", "yt music"),
        "gaana" to listOf("गाना"),
        "jiosaavn" to listOf("जियोसावन", "सावन", "saavn"),
        "irctc" to listOf("आईआरसीटीसी", "रेल", "रेलवे", "railway"),
        "ola" to listOf("ओला"),
        "uber" to listOf("उबर", "ऊबर"),
        "rapido" to listOf("रैपिडो"),
        "meesho" to listOf("मीशो"),
        "myntra" to listOf("मिंत्रा"),
        "ajio" to listOf("अजियो"),
        "dream11" to listOf("ड्रीम11", "ड्रीम इलेवन"),
        "truecaller" to listOf("ट्रूकॉलर", "ट्रू कॉलर"),
        "sharechat" to listOf("शेयरचैट", "शेयर चैट"),
        "moj" to listOf("मोज"),
        "josh" to listOf("जोश"),
        "bhim" to listOf("भीम", "भीम यूपीआई"),
        "whatsapp business" to listOf("व्हाट्सएप बिजनेस", "बिजनेस व्हाट्सएप"),
        "drive" to listOf("ड्राइव", "गूगल ड्राइव", "google drive"),
        "docs" to listOf("डॉक्स", "गूगल डॉक्स", "google docs"),
        "keep" to listOf("कीप", "गूगल कीप", "google keep"),
        "translate" to listOf("ट्रांसलेट", "गूगल ट्रांसलेट", "google translate"),
        "lens" to listOf("लेंस", "गूगल लेंस", "google lens"),
        "wynk" to listOf("विंक"),
        "koo" to listOf("कू"),
        "sheets" to listOf("शीट्स", "गूगल शीट्स"),
        "photos" to listOf("गूगल फोटो", "google photos"),
        "pinterest" to listOf("पिंटरेस्ट", "पिंटरेस्ट ऐप", "पिनटेरेस्ट", "पिन्टरेस्ट", "pinterest app")
    )

    private fun containsWord(text: String, word: String): Boolean {
        return Regex("(?<![\\p{L}0-9])${Regex.escape(word)}(?![\\p{L}0-9])")
            .containsMatchIn(text)
    }

    /** Boli hui line mein koi app alias mile to (canonical, alias) do. */
    fun matchApp(spoken: String, allowContains: Boolean = true): Pair<String, String>? {
        val lower = spoken.trim().lowercase()
        if (lower.isEmpty()) return null
        // 1. Exact
        for ((canonical, aliases) in appAliases) {
            if (lower == canonical) return canonical to canonical
            for (alias in aliases) {
                if (lower == alias) return canonical to alias
            }
        }
        // 2. Word-boundary contains
        if (allowContains) {
            for ((canonical, aliases) in appAliases) {
                for (alias in aliases) {
                    if (containsWord(lower, alias)) return canonical to alias
                }
                if (containsWord(lower, canonical)) return canonical to canonical
            }
        }
        // 3. Phonetic best match (~72%+)
        var best: Pair<String, String>? = null
        var bestScore = 0.72
        for ((canonical, aliases) in appAliases) {
            for (candidate in aliases + canonical) {
                val score = PhoneticNormalizer.similarity(lower, candidate)
                if (score >= bestScore) {
                    bestScore = score
                    best = canonical to candidate
                }
            }
        }
        return best
    }

    /** Boli hui line se app ka canonical naam nikalo, na mile to null. */
    fun resolveAppName(spoken: String, allowContains: Boolean = true): String? =
        matchApp(spoken, allowContains)?.first

    /** Boli hui line mein mila alias wapas do (Unknown suggestion ke liye). */
    fun matchedAppAlias(spoken: String): String? =
        matchApp(spoken, allowContains = true)?.second

    // ---- UI Button Synonyms (55+) ----

    /** Canonical English button naam → Hindi/Hinglish/English roop. */
    val buttonSynonyms: Map<String, List<String>> = mapOf(
        "search" to listOf("सर्च", "खोजो", "khojo", "ढूंढो", "dhoondho", "खोजें"),
        "send" to listOf("भेजो", "भेजें", "भेज दो"),
        "settings" to listOf("सेटिंग्स", "सेटिंग"),
        "back" to listOf("वापस", "पीछे", "peeche", "पीछे जाओ"),
        "home" to listOf("होम", "होम स्क्रीन"),
        "play" to listOf("प्ले", "चलाओ", "चालू करो", "शुरू करो"),
        "pause" to listOf("पॉज़", "रोको", "रुको", "रुक जाओ", "ठहरो"),
        "save" to listOf("सेव", "सहेजो", "सुरक्षित करो"),
        "delete" to listOf("डिलीट", "हटाओ", "मिटाओ", "डिलीट करो"),
        "share" to listOf("शेयर", "साझा करो"),
        "call" to listOf("कॉल", "फोन करो", "डायल"),
        "message" to listOf("मैसेज", "संदेश"),
        "profile" to listOf("प्रोफाइल"),
        "login" to listOf("लॉगिन", "साइन इन", "sign in"),
        "ok" to listOf("ओके", "ठीक है", "theek hai"),
        "cancel" to listOf("रद्द", "कैंसिल", "रद्द करो"),
        "next" to listOf("अगला", "आगे", "aage"),
        "previous" to listOf("पिछला", "पीछे वाला", "peeche wala"),
        "download" to listOf("डाउनलोड"),
        "edit" to listOf("एडिट", "बदलो", "सुधारो"),
        "close" to listOf("बंद"),
        "skip" to listOf("स्किप", "छोड़ो", "chhodo", "छोड़ दो"),
        "allow" to listOf("अलाउ", "अनुमति", "अनुमति दो", "ijazat"),
        "deny" to listOf("मना", "इनकार", "अस्वीकार"),
        "reply" to listOf("जवाब", "जवाब दो", "उत्तर"),
        "like" to listOf("लाइक", "पसंद", "pasand"),
        "subscribe" to listOf("सब्सक्राइब", "सदस्यता", "सदस्य बनो"),
        "mute" to listOf("म्यूट", "आवाज़ बंद", "आवाज बंद", "चुप"),
        "unmute" to listOf("अनम्यूट", "आवाज़ चालू", "आवाज चालू"),
        "take photo" to listOf(
            "फोटो खींचो", "photo khicho", "फोटो लो", "photo lo",
            "सेल्फी लो", "selfie lo", "कैप्चर करो", "capture karo",
            "शटर", "shutter", "कैप्चर", "capture", "फोटो क्लिक करो"
        ),
        "record" to listOf("रिकॉर्ड", "रिकॉर्ड करो", "रिकॉर्डिंग"),
        "stop" to listOf("स्टॉप", "रोक दो"),
        "forward" to listOf("फॉरवर्ड", "आगे भेजो"),
        "refresh" to listOf("रिफ्रेश", "ताज़ा करो", "फिर से लोड"),
        "retry" to listOf("रीट्राई", "फिर से कोशिश", "दोबारा"),
        "submit" to listOf("सबमिट", "जमा करो", "ओके करो"),
        "confirm" to listOf("कन्फर्म", "पुष्टि करो", "हाँ"),
        "yes" to listOf("हाँ", "हां", "जी हाँ"),
        "no" to listOf("नहीं", "नही", "ना"),
        "more" to listOf("और दिखाओ", "ज़्यादा", "अधिक"),
        "menu" to listOf("मेनू", "मेन्यु"),
        "clear" to listOf("क्लियर", "साफ़", "साफ करो"),
        "select" to listOf("सिलेक्ट", "चुनो", "चुनें"),
        "done" to listOf("हो गया", "पूरा", "समाप्त"),
        "apply" to listOf("अप्लाई", "लागू करो"),
        "follow" to listOf("फॉलो", "फॉलो करो"),
        "comment" to listOf("कमेंट", "टिप्पणी"),
        "post" to listOf("पोस्ट", "पोस्ट करो"),
        "story" to listOf("स्टोरी"),
        "reel" to listOf("रील"),
        "watch" to listOf("देखें"),
        "listen" to listOf("सुनें"),
        "read" to listOf("पढ़ो", "पढ़ें"),
        "write" to listOf("लिखो", "लिखें"),
        "type" to listOf("टाइप"),
        "chat" to listOf("चैट"),
        "voice" to listOf("आवाज़", "वॉइस"),
        "mic" to listOf("माइक", "माइक्रोफ़ोन"),
        "logout" to listOf("लॉगआउट", "साइन आउट", "sign out"),
        "upload" to listOf("अपलोड", "चढ़ाओ"),
        "copy" to listOf("कॉपी", "नकल"),
        "paste" to listOf("पेस्ट", "चिपकाओ")
    )

    /** Query ke liye saare candidate naam — khud + uske group ke saare roop. */
    fun buttonCandidates(query: String): LinkedHashSet<String> {
        val lower = query.trim().lowercase()
        val out = LinkedHashSet<String>()
        out.add(lower)
        for ((canonical, aliases) in buttonSynonyms) {
            if (lower == canonical || lower in aliases) {
                out.add(canonical)
                out.addAll(aliases)
            }
        }
        return out
    }

    /** Query kisi button group ka ho to uska canonical naam do. */
    fun buttonCanonical(query: String): String? {
        val lower = query.trim().lowercase()
        for ((canonical, aliases) in buttonSynonyms) {
            if (lower == canonical || lower in aliases) return canonical
        }
        return null
    }

    // ---- Numbers + Ordinals (1–35) ----

    val hindiNumberWords: Map<String, Int> = mapOf(
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5,
        "पाँच" to 5, "छह" to 6, "छः" to 6, "सात" to 7, "आठ" to 8,
        "नौ" to 9, "दस" to 10, "ग्यारह" to 11, "बारह" to 12,
        "तेरह" to 13, "चौदह" to 14, "पंद्रह" to 15,
        "सोलह" to 16, "सत्रह" to 17, "अठारह" to 18, "उन्नीस" to 19,
        "बीस" to 20, "इक्कीस" to 21, "बाईस" to 22, "तेईस" to 23,
        "चौबीस" to 24, "पच्चीस" to 25, "छब्बीस" to 26, "सत्ताईस" to 27,
        "अट्ठाईस" to 28, "उनतीस" to 29, "तीस" to 30,
        "इकतीस" to 31, "बत्तीस" to 32, "तैंतीस" to 33,
        "चौंतीस" to 34, "पैंतीस" to 35
    )

    val englishNumberWords: Map<String, Int> = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "twenty-one" to 21, "twenty one" to 21,
        "twenty-two" to 22, "twenty two" to 22,
        "twenty-three" to 23, "twenty three" to 23,
        "twenty-four" to 24, "twenty four" to 24,
        "twenty-five" to 25, "twenty five" to 25,
        "twenty-six" to 26, "twenty six" to 26,
        "twenty-seven" to 27, "twenty seven" to 27,
        "twenty-eight" to 28, "twenty eight" to 28,
        "twenty-nine" to 29, "twenty nine" to 29,
        "thirty" to 30, "thirty-one" to 31, "thirty one" to 31,
        "thirty-two" to 32, "thirty two" to 32,
        "thirty-three" to 33, "thirty three" to 33,
        "thirty-four" to 34, "thirty four" to 34,
        "thirty-five" to 35, "thirty five" to 35
    )

    /** Ordinals — value -1 matlab "आखिरी" (last). */
    val hindiOrdinalWords: Map<String, Int> = mapOf(
        "पहला" to 1, "दूसरा" to 2, "तीसरा" to 3, "चौथा" to 4,
        "पांचवां" to 5, "पाँचवां" to 5, "छठा" to 6, "सातवां" to 7,
        "आठवां" to 8, "नौवां" to 9, "दसवां" to 10, "ग्यारहवां" to 11,
        "बारहवां" to 12, "तेरहवां" to 13, "चौदहवां" to 14, "पंद्रहवां" to 15,
        "सोलहवां" to 16, "सत्रहवां" to 17, "अठारहवां" to 18, "उन्नीसवां" to 19,
        "बीसवां" to 20, "इक्कीसवां" to 21, "बाईसवां" to 22, "तेईसवां" to 23,
        "चौबीसवां" to 24, "पच्चीसवां" to 25, "छब्बीसवां" to 26,
        "सत्ताईसवां" to 27, "अट्ठाईसवां" to 28, "उनतीसवां" to 29,
        "तीसवां" to 30, "इकतीसवां" to 31, "बत्तीसवां" to 32,
        "तैंतीसवां" to 33, "चौंतीसवां" to 34, "पैंतीसवां" to 35,
        "आखिरी" to -1, "आख़िरी" to -1
    )

    val englishOrdinalWords: Map<String, Int> = mapOf(
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4,
        "fifth" to 5, "sixth" to 6, "seventh" to 7, "eighth" to 8,
        "ninth" to 9, "tenth" to 10, "eleventh" to 11, "twelfth" to 12,
        "thirteenth" to 13, "fourteenth" to 14, "fifteenth" to 15,
        "sixteenth" to 16, "seventeenth" to 17, "eighteenth" to 18,
        "nineteenth" to 19, "twentieth" to 20,
        "twenty-first" to 21, "twenty first" to 21,
        "twenty-second" to 22, "twenty second" to 22,
        "twenty-third" to 23, "twenty third" to 23,
        "twenty-fourth" to 24, "twenty fourth" to 24,
        "twenty-fifth" to 25, "twenty fifth" to 25,
        "twenty-sixth" to 26, "twenty sixth" to 26,
        "twenty-seventh" to 27, "twenty seventh" to 27,
        "twenty-eighth" to 28, "twenty eighth" to 28,
        "twenty-ninth" to 29, "twenty ninth" to 29,
        "thirtieth" to 30, "thirty-first" to 31, "thirty first" to 31,
        "thirty-second" to 32, "thirty second" to 32,
        "thirty-third" to 33, "thirty third" to 33,
        "thirty-fourth" to 34, "thirty fourth" to 34,
        "thirty-fifth" to 35, "thirty fifth" to 35,
        "last" to -1
    )
}
