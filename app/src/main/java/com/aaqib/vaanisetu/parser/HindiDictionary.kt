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
        // --- Core Social, Video & Messaging ---
        "youtube" to listOf("यूट्यूब", "यूटूब", "यू ट्यूब", "यु ट्यूब", "युटुब", "यूटुब", "yt", "u tube", "utube", "you tube", "यूट्यूब ऐप"),
        "whatsapp" to listOf("व्हाट्सएप", "वॉट्सऐप", "वाट्सऐप", "वाट्सअप", "व्हाट्सऐप", "वाट्सएप", "व्हाट्स अप", "watsapp", "whats app", "whatsup", "wa", "व्हाट्सएप ऐप"),
        "whatsapp business" to listOf("व्हाट्सएप बिजनेस", "बिजनेस व्हाट्सएप", "वाट्सऐप बिजनेस", "wa business", "whatsapp biz"),
        "instagram" to listOf("इंस्टाग्राम", "इन्स्टाग्राम", "इंस्टा", "इन्स्टा", "इंस्टाग्राम ऐप", "insta", "ig", "instgram"),
        "facebook" to listOf("फेसबुक", "फ़ेसबुक", "फेस बुक", "एफबी", "fb", "face book"),
        "facebook lite" to listOf("फेसबुक लाइट", "एफबी लाइट", "fb lite"),
        "messenger" to listOf("मैसेंजर", "मेसेंजर", "फेसबुक मैसेंजर", "fb messenger"),
        "telegram" to listOf("टेलीग्राम", "टेली ग्राम", "टेली", "tg", "tele gram"),
        "snapchat" to listOf("स्नैपचैट", "स्नेपचैट", "स्नैप चैट", "स्नैप", "snap", "snap chat"),
        "pinterest" to listOf("पिंटरेस्ट", "पिंटरेस्ट ऐप", "पिनटेरेस्ट", "पिन्टरेस्ट", "पिनट्रेस्ट", "pinterest app", "pintrest"),
        "threads" to listOf("थ्रेड्स", "थ्रेड", "इंस्टा थ्रेड्स"),
        "x" to listOf("ट्विटर", "एक्स", "twitter", "x app", "ट्वीटर"),
        "reddit" to listOf("रेडिट", "रेड्डिट", "redit"),
        "discord" to listOf("डिस्कॉर्ड", "डिसकॉर्ड", "डिस्कोर्ड"),
        "linkedin" to listOf("लिंक्डइन", "लिंकडिन", "लिंक्ड इन", "linked in"),
        "quora" to listOf("कोरा", "क्वोरा"),
        "sharechat" to listOf("शेयरचैट", "शेयर चैट", "share chat"),
        "moj" to listOf("मोज", "मौज", "moj app"),
        "josh" to listOf("जोश", "josh app"),
        "koo" to listOf("कू", "koo app"),
        "truecaller" to listOf("ट्रूकॉलर", "ट्रू कॉलर", "ट्रुकॉलर", "true caller"),

        // --- System, Samsung One UI & Daily Tools ---
        "camera" to listOf("कैमरा", "कैम", "फोटो कैमरा", "cam"),
        "gallery" to listOf("गैलरी", "गेलरी", "फोटो", "फोटोज़", "एल्बम", "photos", "albums"),
        "settings" to listOf("सेटिंग्स", "सेटिंग", "फ़ोन सेटिंग", "phone settings", "setting"),
        "phone" to listOf("फोन", "फ़ोन", "डायलर", "कॉल ऐप", "dialer", "keypad"),
        "contacts" to listOf("कॉन्टैक्ट", "कॉन्टैक्ट्स", "संपर्क", "सम्पर्क", "नंबर लिस्ट", "address book"),
        "messages" to listOf("मैसेज", "मेसेज", "मैसेजेस", "संदेश", "sms", "एसएमएस", "text messages"),
        "clock" to listOf("घड़ी", "अलार्म", "टाइमर", "स्टॉपवॉच", "alarm", "क्लॉक", "timer", "stopwatch"),
        "calendar" to listOf("कैलेंडर", "केलेंडर", "तारीख", "calender", "सीएलेंडर", "कैलेण्डर"),
        "calculator" to listOf("कैलकुलेटर", "केलकुलेटर", "कैल्सी", "हिसाब", "calc", "calci"),
        "notes" to listOf("नोट्स", "नोट", "सैमसंग नोट्स", "नोटपैड", "samsung notes", "notepad"),
        "reminder" to listOf("रिमाइंडर", "रिमाइंडर्स", "याद दिलाओ", "सैमसंग रिमाइंडर", "reminders"),
        "voice recorder" to listOf("वॉइस रिकॉर्डर", "आवाज़ रिकॉर्डर", "रिकॉर्डर", "साउंड रिकॉर्डर", "recorder", "sound recorder"),
        "file manager" to listOf("फाइल मैनेजर", "फाइल्स", "मेरी फाइलें", "माई फाइल्स", "सैमसंग फाइल्स", "files", "my files"),
        "weather" to listOf("मौसम", "वेदर", "तापमान", "weather app"),
        "compass" to listOf("कंपास", "दिशा सूचक"),
        "galaxy store" to listOf("गैलेक्सी स्टोर", "सैमसंग स्टोर", "galaxy shop"),
        "samsung health" to listOf("सैमसंग हेल्थ", "हेल्थ", "health"),
        "smart things" to listOf("स्मार्ट थिंग्स", "स्मार्टथिंग्स", "smartthings"),
        "samsung members" to listOf("सैमसंग मेंबर्स", "मेंबर्स"),
        "galaxy wearable" to listOf("गैलेक्सी वियरेबल", "वियरेबल", "wearable"),
        "secure folder" to listOf("सिक्योर फोल्डर", "गुप्त फोल्डर"),
        "device care" to listOf("डिवाइस केयर", "बैटरी सेटिंग"),

        // --- Google Suite & Browsers ---
        "chrome" to listOf("क्रोम", "गूगल क्रोम", "ब्राउज़र", "google chrome", "browser"),
        "google" to listOf("गूगल", "गूगल ऐप", "google app"),
        "gmail" to listOf("जीमेल", "जी मेल", "मेल", "ईमेल", "गूगल मेल", "mail", "email"),
        "maps" to listOf("मैप्स", "मैप", "नक्शा", "गूगल मैप", "गूगल मैप्स", "google maps", "map"),
        "play store" to listOf("प्ले स्टोर", "प्लेस्टोर", "गूगल प्ले", "playstore", "google play"),
        "drive" to listOf("ड्राइव", "गूगल ड्राइव", "google drive"),
        "photos" to listOf("गूगल फोटो", "गूगल फोटोज़", "google photos"),
        "docs" to listOf("डॉक्स", "गूगल डॉक्स", "google docs"),
        "sheets" to listOf("शीट्स", "गूगल शीट्स", "google sheets"),
        "slides" to listOf("स्लाइड्स", "गूगल स्लाइड्स", "google slides"),
        "keep" to listOf("कीप", "गूगल कीप", "कीप नोट्स", "google keep", "keep notes"),
        "translate" to listOf("ट्रांसलेट", "गूगल ट्रांसलेट", "अनुवाद", "google translate"),
        "lens" to listOf("लेंस", "गूगल लेंस", "google lens"),
        "meet" to listOf("गूगल मीट", "मीट", "google meet"),
        "files by google" to listOf("फाइल्स बाई गूगल", "गूगल फाइल्स", "google files"),
        "brave" to listOf("ब्रेव", "ब्रेव ब्राउज़र", "brave browser"),
        "opera" to listOf("ओपेरा", "ओपेरा मिनी", "opera mini"),
        "edge" to listOf("एज", "माइक्रोसॉफ्ट एज", "microsoft edge"),

        // --- UPI, Payments & Indian Banking ---
        "google pay" to listOf("गूगल पे", "जीपे", "जी पे", "तेज़", "gpay", "g pay"),
        "phonepe" to listOf("फोनपे", "फोन पे", "फ़ोनपे", "फ़ोन पे", "phone pe", "fonpe"),
        "paytm" to listOf("पेटीएम", "पे टी एम", "पेटीएम ऐप", "pay tm"),
        "bhim" to listOf("भीम", "भीम यूपीआई", "भीम ऐप", "bhim upi"),
        "amazon pay" to listOf("अमेज़न पे", "एमेजॉन पे"),
        "cred" to listOf("क्रेड", "cred app"),
        "navi" to listOf("नावी", "नवी", "navi app"),
        "super.money" to listOf("सुपर मनी", "सुपरमनी", "super money"),
        "slice" to listOf("स्लाइस", "slice app"),
        "mobikwik" to listOf("मोबिक्विक", "मोबीक्विक"),
        "freecharge" to listOf("फ्रीचार्ज", "फ्री चार्ज"),
        "yono sbi" to listOf("योनो", "योनो एसबीआई", "एसबीआई योनो", "yono", "sbi yono", "sbi"),
        "imobile" to listOf("आईमोबाइल", "आईसीआईसीआई", "imobile pay", "icici"),
        "hdfc bank" to listOf("एचडीएफसी", "एचडीएफसी बैंक", "hdfc"),
        "axis mobile" to listOf("एक्सिस बैंक", "एक्सिस मोबाइल", "axis bank"),
        "kotak" to listOf("कोटक", "कोटक बैंक", "kotak 811", "kotak bank"),
        "bob world" to listOf("बॉब वर्ल्ड", "बैंक ऑफ बड़ौदा", "bobworld"),
        "pnb one" to listOf("पीएनबी वन", "पीएनबी", "पंजाब नेशनल बैंक", "pnb"),
        "groww" to listOf("ग्रो", "ग्रो ऐप", "grow app"),
        "zerodha" to listOf("ज़ेरोधा", "जीरोधा", "काइट", "kite", "zerodha kite"),
        "upstox" to listOf("अपस्टॉक्स", "up stocks"),
        "angel one" to listOf("एंजेल वन", "एंजल वन", "angel broking"),

        // --- Shopping, Quick Commerce & Food Delivery ---
        "flipkart" to listOf("फ्लिपकार्ट", "फ्लिप कार्ट", "फ़्लिपकार्ट", "flip kart"),
        "amazon" to listOf("अमेज़न", "एमेज़ॉन", "एमेजॉन", "अमेजॉन", "amazon shopping"),
        "meesho" to listOf("मीशो", "मिशो", "मीशो ऐप", "mesho"),
        "myntra" to listOf("मिंत्रा", "मिन्त्रा", "mintra"),
        "ajio" to listOf("अजियो", "आजियो", "a jio"),
        "nykaa" to listOf("नायका", "नायकाा", "nyka"),
        "shopsy" to listOf("शॉप्सी", "शॉपसी"),
        "tata neu" to listOf("टाटा न्यू", "टाटा निउ", "tataneu"),
        "jiomart" to listOf("जियो मार्ट", "जियोमार्ट", "jio mart"),
        "zomato" to listOf("ज़ोमैटो", "जोमैटो", "ज़ोमाटो", "जोमाटो"),
        "swiggy" to listOf("स्विगी", "स्वीगी", "स्विग्गी", "swigy"),
        "blinkit" to listOf("ब्लिंकिट", "ब्लिंक इट", "ग्रोफर्स", "blink it"),
        "zepto" to listOf("ज़ेप्टो", "जेप्टो", "zepto app"),
        "bigbasket" to listOf("बिगबास्केट", "बिग बास्केट", "bb", "big basket"),
        "dominos" to listOf("डोमिनोज़", "डोमिनोज", "domino's"),

        // --- Travel, Trains, Cabs & Government ---
        "irctc" to listOf("आईआरसीटीसी", "रेल कनेक्ट", "रेल", "रेलवे", "railway", "irctc rail connect"),
        "where is my train" to listOf("व्हेयर इज़ माई ट्रेन", "मेरी ट्रेन कहाँ है", "ट्रेन ऐप", "where is my train"),
        "ixigo" to listOf("इक्सिगो", "इक्सीगो", "ixigo trains"),
        "confirmtkt" to listOf("कन्फर्म टिकट", "कन्फर्मटिकट", "confirm ticket"),
        "makemytrip" to listOf("मेक माई ट्रिप", "मेकमाईट्रिप", "mmt", "make my trip"),
        "goibibo" to listOf("गोइबिबो", "गो इबिबो"),
        "redbus" to listOf("रेडबस", "रेड बस", "red bus"),
        "ola" to listOf("ओला", "ओला कैब", "ola cabs"),
        "uber" to listOf("उबर", "ऊबर", "उबर कैब", "uber cab"),
        "rapido" to listOf("रैपिडो", "रेपिडो", "रैपिडो बाइक"),
        "inDrive" to listOf("इनड्राइव", "इन ड्राइव", "indrive"),
        "digilocker" to listOf("डिजिलॉकर", "डिजी लॉकर", "digi locker"),
        "umang" to listOf("उमंग", "उमंग ऐप"),
        "mparivahan" to listOf("एमपरिवहन", "एम परिवहन", "परिवहन", "m parivahan"),
        "aadhaar" to listOf("एमआधार", "आधार ऐप", "maadhaar"),
        "myjio" to listOf("माई जियो", "माईजियो", "जियो ऐप", "my jio"),
        "airtel" to listOf("एयरटेल", "एयरटेल थैंक्स", "airtel thanks"),
        "vi" to listOf("वीआई", "वोडाफोन", "vi app"),

        // --- Music, OTT, Video, AI & Study ---
        "youtube music" to listOf("यूट्यूब म्यूजिक", "वाईटी म्यूजिक", "यूट्यूब गाना", "yt music"),
        "spotify" to listOf("स्पॉटिफाई", "स्पोटिफाई", "स्पॉटिफ़ाई", "spotify music"),
        "jiosaavn" to listOf("जियोसावन", "जियो सावन", "सावन", "saavn", "jio saavn"),
        "gaana" to listOf("गाना", "गाना ऐप", "gaana app"),
        "wynk" to listOf("विंक", "विंक म्यूजिक", "wynk music"),
        "jiocinema" to listOf("जियो सिनेमा", "जियोसिनेमा", "jio cinema"),
        "hotstar" to listOf("हॉटस्टार", "डिज़्नी हॉटस्टार", "जियो हॉटस्टार", "disney hotstar", "jiohotstar"),
        "netflix" to listOf("नेटफ्लिक्स", "नेट फ्लिक्स", "net flix"),
        "prime video" to listOf("प्राइम वीडियो", "अमेज़न प्राइम", "एमेजॉन प्राइम", "amazon prime", "prime"),
        "sonyliv" to listOf("सोनी लिव", "सोनीलिव", "sony liv"),
        "zee5" to listOf("ज़ी5", "जी5", "ज़ी फाइव", "zee 5", "zee five"),
        "mx player" to listOf("एमएक्स प्लेयर", "एम एक्स प्लेयर", "mxplayer"),
        "vlc" to listOf("वीएलसी", "वीएलसी प्लेयर", "vlc player"),
        "chatgpt" to listOf("चैटजीपीटी", "चैट जीपीटी", "जीपीटी", "chat gpt", "gpt", "चाट गपीटी", "गपीटी"),
        "gemini" to listOf("जेमिनी", "गूगल जेमिनी", "google gemini"),
        "canva" to listOf("कैनवा", "केनवा"),
        "capcut" to listOf("कैपकट", "केपकट", "cap cut"),
        "inshot" to listOf("इनशॉट", "इन शॉट", "in shot"),
        "vn" to listOf("वीएन", "वीएन एडिटर", "vn editor"),
        "picsart" to listOf("पिक्सआर्ट", "पिक्स आर्ट"),
        "lightroom" to listOf("लाइटरूम", "लाइट रूम"),
        "snapseed" to listOf("स्नैपसीड", "स्नेपसीड"),
        "duolingo" to listOf("डुओलिंगो", "डुओ लिंगो"),
        "physics wallah" to listOf("फिजिक्स वाला", "पीडब्ल्यू", "pw"),
        "unacademy" to listOf("अनएकेडमी", "अनअकैडमी"),
        "zoom" to listOf("ज़ूम", "जूम", "zoom meeting"),
        "teams" to listOf("माइक्रोसॉफ्ट टीम्स", "टीम्स", "microsoft teams"),
        "dream11" to listOf("ड्रीम11", "ड्रीम इलेवन", "dream 11"),
        "ludo king" to listOf("लूडो किंग", "लूडो", "ludo"),
        "bgmi" to listOf("बीजीएमआई", "पबजी", "pubg", "battlegrounds"),
        // --- Aaqib ke roz ke apps (9 + 17 Dec F54 log ke galat-sune roop) ---
        "claude" to listOf("क्लाउड", "क्लॉड", "क्लाउड ऐप"),
        "files" to listOf("फाइल", "फाइल्स", "फाइल बाय गूगल", "files by google"),
        "music" to listOf("म्यूजिक", "म्युजिक"),
        "news" to listOf("न्यूज", "न्यूज़"),
        "killer" to listOf("किलर"),
        "github" to listOf("गीत हब", "गिटहब", "गिट हब"),
        "gboard" to listOf("जी बोर्ड", "जीबोर्ड", "जी बोर्ड ऐप", "बोर्ड"),
        "authenticator" to listOf("ऑथेंटिकएटर", "ऑथेंटिकेट"),
        "notebooklm" to listOf("नोटबुक एलएम", "नोट बुक एलएम"),
        "meta ai" to listOf("मेटा एआई", "मेटा ए आये", "मैटर"),
        "vidmate" to listOf("विडमेट", "विड मेट"),
        "naatbook" to listOf("नाथ बुक", "नात बुक", "नातबुक"),
        "vaanisetu" to listOf("वनी सीटू", "वाणी सेतु", "वानी सेतु"),
        "mt manager" to listOf("एमटी मैनेजर", "एम टी मैनेजर", "ईएमपीटी मैनेजर")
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
        // 3. Phonetic best match: bare utterance (allowContains=false) uses strict 0.88
        //    and skips short <=3-char aliases ("कैम"/"cam") so "कम"/"काम"/"कमरा" never open Camera.
        val minScore = if (allowContains) 0.72 else 0.88
        var best: Pair<String, String>? = null
        var bestScore = minScore
        for ((canonical, aliases) in appAliases) {
            for (candidate in aliases + canonical) {
                if (!allowContains && candidate.length <= 3) continue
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
        // --- Core Navigation & Search ---
        "search" to listOf("सर्च", "खोजो", "khojo", "ढूंढो", "dhoondho", "खोजें", "तलाश", "सर्च बटन", "search button"),
        "send" to listOf("भेजो", "भेजें", "भेज दो", "bhejo", "bhej do", "सेंड", "send message"),
        "settings" to listOf("सेटिंग्स", "सेटिंग", "विकल्प", "setting"),
        "back" to listOf("वापस", "पीछे", "peeche", "पीछे जाओ", "navigate up", "बैक"),
        "home" to listOf("होम", "होम स्क्रीन", "मुख्य स्क्रीन", "home tab"),
        "close" to listOf("बंद", "band", "क्लोज़", "क्लोज", "डिस्मिस", "dismiss"),
        "ok" to listOf("ओके", "ठीक है", "theek hai", "okay", "समझ गया", "got it"),
        "cancel" to listOf("रद्द", "कैंसिल", "रद्द करो", "रहने दो", "rehne do", "मत करो"),
        "done" to listOf("हो गया", "पूरा", "समाप्त", "डन", "फिनिश", "finish", "complete"),
        "more" to listOf("और दिखाओ", "ज़्यादा", "अधिक", "और विकल्प", "more options", "सी मोर", "see more", "show more", "view more"),
        "menu" to listOf("मेनू", "मेन्यु", "तीन डॉट", "तीन लाइन", "साइडबार", "options"),

        // --- Social Media, Reels, Shorts & Feeds (YouTube, Instagram, Pinterest, WhatsApp) ---
        "like" to listOf("लाइक", "पसंद", "pasand", "दिल", "हार्ट", "heart", "love", "पसंद करो", "like button"),
        "dislike" to listOf("डिसलाइक", "नापसंद", "napasand", "पसंद नहीं", "dislike button"),
        "comment" to listOf("कमेंट", "कमेंट्स", "टिप्पणी", "राय", "comments", "view comments", "कमेंट दिखाओ"),
        "share" to listOf("शेयर", "साझा करो", "शेयर करो", "share post", "send to"),
        "save" to listOf("सेव", "सहेजो", "सुरक्षित करो", "बुकमार्क", "bookmark", "save post", "पिन सेव", "save pin"),
        "subscribe" to listOf("सब्सक्राइब", "सदस्यता", "सदस्य बनो", "चैनल सब्सक्राइब"),
        "unsubscribe" to listOf("अनसब्सक्राइब", "सदस्यता हटाओ"),
        "follow" to listOf("फॉलो", "फॉलो करो", "जुड़ो"),
        "unfollow" to listOf("अनफॉलो", "अनफॉलो करो"),
        "bell" to listOf("बेल", "घंटी", "नोटिफिकेशन बेल", "bell icon", "ऑल नोटिफिकेशन"),
        "shorts" to listOf("शॉर्ट्स", "शॉर्ट", "यूट्यूब शॉर्ट्स", "short video"),
        "reel" to listOf("रील", "रील्स", "reels", "इंस्टा रील"),
        "story" to listOf("स्टोरी", "स्टोरीज", "stories", "योर स्टोरी", "your story", "स्टेटस", "status"),
        "post" to listOf("पोस्ट", "पोस्ट करो", "नई पोस्ट", "new post", "क्रिएट", "create"),
        "repost" to listOf("रीपोस्ट", "रीट्वीट", "retweet", "फिर से पोस्ट"),
        "pin" to listOf("पिन", "पिन करो"),
        "explore" to listOf("एक्सप्लोर", "डिस्कवर", "discover", "ट्रेंडिंग", "trending"),
        "subscriptions" to listOf("सब्सक्रिप्शन", "सब्सक्रिप्शन्स", "चैनल्स"),
        "library" to listOf("लाइब्रेरी", "मेरा संग्रह", "यू", "you"),
        "history" to listOf("हिस्ट्री", "इतिहास", "पुराना", "watch history"),
        "watch later" to listOf("वॉच लेटर", "बाद में देखें", "save to watch later"),

        // --- Media, Video Player, Camera & Audio Controls ---
        "play" to listOf("प्ले", "चलाओ", "चालू करो", "शुरू करो", "resume"),
        "pause" to listOf("पॉज़", "रोको", "रुको", "रुक जाओ", "ठहरो"),
        "stop" to listOf("स्टॉप", "रोक दो", "बंद कर"),
        "next" to listOf("अगला", "आगे", "aage", "नेक्स्ट", "अगला गाना", "अगला वीडियो", "next video", "next track"),
        "previous" to listOf("पिछला", "पीछे वाला", "peeche wala", "प्रीवियस", "पिछला गाना", "पिछला वीडियो", "previous video"),
        "skip" to listOf("स्किप", "छोड़ो", "chhodo", "छोड़ दो", "स्किप ऐड", "skip ad", "skip ads", "विज्ञापन छोड़ो"),
        "mute" to listOf("म्यूट", "आवाज़ बंद", "आवाज बंद", "चुप", "साइलेंट"),
        "unmute" to listOf("अनम्यूट", "आवाज़ चालू", "आवाज चालू", "साउंड ऑन"),
        "fullscreen" to listOf("फुल स्क्रीन", "फुलस्क्रीन", "बड़ा करो", "full screen", "पूरी स्क्रीन"),
        "captions" to listOf("कैप्शन", "सबटाइटल", "subtitles", "cc"),
        "quality" to listOf("क्वालिटी", "वीडियो क्वालिटी", "एचडी", "hd", "resolution"),
        "speed" to listOf("स्पीड", "रफ़्तार", "playback speed"),
        "repeat" to listOf("रिपीट", "दोहराओ", "लूप", "loop"),
        "shuffle" to listOf("शफल", "मिक्स चलाओ"),
        "take photo" to listOf(
            "फोटो खींचो", "photo khicho", "फोटो लो", "photo lo",
            "सेल्फी लो", "selfie lo", "कैप्चर करो", "capture karo",
            "शटर", "shutter", "कैप्चर", "capture", "फोटो क्लिक करो"
        ),
        "switch camera" to listOf("कैमरा बदलो", "फ्रंट कैमरा", "बैक कैमरा", "सेल्फी कैमरा", "flip camera", "पीछे का कैमरा", "आगे का कैमरा"),
        "flash" to listOf("फ्लैश", "फ़्लैश", "लाइट", "कैमरा लाइट"),
        "record" to listOf("रिकॉर्ड", "रिकॉर्ड करो", "रिकॉर्डिंग", "वीडियो रिकॉर्ड"),

        // --- Messaging, Calls & Attachment Actions ---
        "call" to listOf("कॉल", "फोन करो", "डायल", "ऑडियो कॉल", "voice call"),
        "video call" to listOf("वीडियो कॉल", "वीडियो फोन", "फेस कॉल"),
        "end call" to listOf("कॉल काटो", "फोन काटो", "कॉल बंद", "hang up", "disconnect"),
        "speaker" to listOf("स्पीकर", "लाउडस्पीकर", "speakerphone", "हैंड्सफ्री"),
        "message" to listOf("मैसेज", "संदेश", "इनबॉक्स", "inbox", "dm"),
        "reply" to listOf("जवाब", "जवाब दो", "उत्तर", "रिप्लाई"),
        "forward" to listOf("फॉरवर्ड", "आगे भेजो"),
        "attach" to listOf("अटैच", "जोड़ो", "फाइल जोड़ो", "पिन आइकन", "attachment"),
        "location" to listOf("लोकेशन", "जगह", "मेरी लोकेशन", "live location"),
        "voice" to listOf("आवाज़", "वॉइस", "वॉइस नोट", "voice message"),
        "mic" to listOf("माइक", "माइक्रोफ़ोन", "बोलकर लिखो"),
        "emoji" to listOf("इमोजी", "स्टीकर", "sticker", "जिफ़", "gif"),

        // --- Shopping, E-Commerce, UPI & Payments ---
        "add to cart" to listOf("कार्ट में डालो", "बैग में डालो", "ऐड टू कार्ट", "add to bag", "झोले में डालो"),
        "cart" to listOf("कार्ट", "बैग", "झोला", "my cart", "shopping bag", "टोकरी"),
        "buy now" to listOf("अभी खरीदो", "खरीदो", "बाय नाउ", "खरीद लो", "order now", "ऑर्डर करो"),
        "checkout" to listOf("चेकआउट", "पेमेंट पर जाओ", "proceed to buy", "आगे बढ़ो"),
        "wishlist" to listOf("विशलिस्ट", "पसंदीदा लिस्ट", "wishlist में डालो"),
        "orders" to listOf("मेरे ऑर्डर", "ऑर्डर्स", "my orders", "ऑर्डर हिस्ट्री"),
        "track" to listOf("ट्रैक", "ट्रैक ऑर्डर", "कहाँ पहुँचा", "track order"),
        "filter" to listOf("फिल्टर", "फ़िल्टर", "छांटो"),
        "sort" to listOf("सॉर्ट", "क्रम बदलो", "सस्ता पहले", "sort by"),
        "pay" to listOf("पे", "पे करो", "पैसे भेजो", "भुगतान", "पेमेंट", "pay now", "send money"),
        "scan" to listOf("स्कैन", "क्यूआर स्कैन", "स्कैनर", "scan qr", "qr code"),
        "balance" to listOf("बैलेंस", "बैंक बैलेंस", "पैसे चेक करो", "check balance"),

        // --- Files, Text, Account, Permissions & Dialogs ---
        "download" to listOf("डाउनलोड", "सेव फाइल", "उतारो"),
        "upload" to listOf("अपलोड", "चढ़ाओ"),
        "delete" to listOf("डिलीट", "हटाओ", "मिटाओ", "डिलीट करो", "remove", "trash", "बिन"),
        "edit" to listOf("एडिट", "बदलो", "सुधारो", "पेंसिल", "modify"),
        "copy" to listOf("कॉपी", "नकल"),
        "paste" to listOf("पेस्ट", "चिपकाओ"),
        "cut" to listOf("कट", "काटो"),
        "select all" to listOf("सब चुनो", "ऑल सिलेक्ट", "सारा चुनो"),
        "select" to listOf("सिलेक्ट", "चुनो", "चुनें"),
        "clear" to listOf("क्लियर", "साफ़", "साफ करो", "सब मिटाओ", "clear all"),
        "refresh" to listOf("रिफ्रेश", "ताज़ा करो", "फिर से लोड", "reload"),
        "retry" to listOf("रीट्राई", "फिर से कोशिश", "दोबारा", "try again"),
        "submit" to listOf("सबमिट", "जमा करो", "ओके करो"),
        "confirm" to listOf("कन्फर्म", "पुष्टि करो", "पक्का करो"),
        "apply" to listOf("अप्लाई", "लागू करो"),
        "allow" to listOf("अलाउ", "अनुमति", "अनुमति दो", "ijazat", "while using the app"),
        "deny" to listOf("मना", "इनकार", "अस्वीकार", "don't allow"),
        "yes" to listOf("हाँ", "हां", "जी हाँ"),
        "no" to listOf("नहीं", "नही", "ना"),
        "profile" to listOf("प्रोफाइल", "अकाउंट", "मेरा खाता", "account"),
        "login" to listOf("लॉगिन", "साइन इन", "sign in", "log in"),
        "logout" to listOf("लॉगआउट", "साइन आउट", "sign out", "log out"),
        "notifications" to listOf("नोटिफिकेशन", "सूचनाएं", "अलर्ट", "alerts"),
        "help" to listOf("मदद", "हेल्प", "सहायता", "सपोर्ट", "support"),
        "info" to listOf("जानकारी", "इन्फो", "details", "विवरण"),
        "zoom in" to listOf("ज़ूम इन", "जूम इन", "पास लाओ"),
        "zoom out" to listOf("ज़ूम आउट", "जूम आउट", "दूर करो"),
        "open" to listOf("खोलें", "ओपन"),
        "install" to listOf("इंस्टॉल", "इंस्टाल"),
        "update" to listOf("अपडेट", "नया वर्जन"),
        "uninstall" to listOf("अनइंस्टॉल", "ऐप हटाओ"),
        "watch" to listOf("देखें", "देखो"),
        "listen" to listOf("सुनें"),
        "read" to listOf("पढ़ो", "पढ़ें"),
        "write" to listOf("लिखो", "लिखें"),
        "type" to listOf("टाइप"),
        "chat" to listOf("चैट")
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

    // ---- Percent words (M30: "आवाज़ नब्बे परसेंट करो" → SetVolume(90)) ----
    // Sirf dahai + सौ — 1-35 ke shabd upar wale maps se aate hain.

    val hindiPercentWords: Map<String, Int> = mapOf(
        "दस" to 10, "बीस" to 20, "तीस" to 30, "चालीस" to 40, "पचास" to 50,
        "साठ" to 60, "सत्तर" to 70, "अस्सी" to 80, "नब्बे" to 90, "सौ" to 100
    )

    val englishPercentWords: Map<String, Int> = mapOf(
        "ten" to 10, "twenty" to 20, "thirty" to 30, "forty" to 40,
        "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80,
        "ninety" to 90, "hundred" to 100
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
