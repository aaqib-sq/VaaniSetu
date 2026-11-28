package com.aaqib.vaanisetu.parser

/**
 * Hindi (Devanagari) + Roman Hinglish voice command parser.
 *
 * - "और / फिर / उसके बाद / aur / fir / phir" se multi-step chain todta hai.
 * - Number 1-15: Hindi shabd (एक..पंद्रह), English shabd (one..fifteen),
 *   aur ank (1..15, १..१५) — teeno samajhta hai.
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

    /** Akele bole jaane par bhi app samjha jaane wala naam. */
    private val knownAppWords = setOf(
        "यूट्यूब", "youtube", "व्हाट्सएप", "whatsapp", "गूगल", "google",
        "क्रोम", "chrome", "सेटिंग्स", "settings", "कैमरा", "camera",
        "गैलरी", "gallery", "मैसेज", "messages", "फोन", "phone",
        "मैप्स", "maps", "जीमेल", "gmail", "प्ले स्टोर", "play store",
        "इंस्टाग्राम", "instagram", "फेसबुक", "facebook", "टेलीग्राम", "telegram"
    )

    /** Number chhipane wale shabd — "नंबर/number" ke saath aane par HideNumbers. */
    private val hideWords = listOf(
        "छुपाओ", "छिपाओ", "छुप आओ", "हटाओ", "हटा दो", "बंद", "ऑफ",
        "साफ", "क्लियर", "hide", "clear", "remove", "off"
    )

    /** Chain todne wala pattern — shabd ke beech mein hi mile to hi tode. */
    private val chainSeparator = Regex(
        "(?<![\\p{L}0-9])(?:उसके\\s+बाद|और|फिर|aur|phir|fir)(?![\\p{L}0-9])",
        RegexOption.IGNORE_CASE
    )

    /** Poori boli hui line ko step-by-step commands mein todo. */
    fun parseChain(raw: String): List<VoiceCommand> {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        return chainSeparator.split(cleaned)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { parseSingle(it) }
    }

    /** Ek step ko command mein badlo. */
    fun parseSingle(segment: String): VoiceCommand {
        val text = segment.trim().replace(Regex("\\s+"), " ")
        val lower = text.lowercase()

        // 1. Number overlay dikhao / chhipao
        if (Regex("(?i)(show\\s+numbers?|numbers?\\s+show|(नंबर|number)\\s+(दिखा|dikha))").containsMatchIn(text)) {
            return VoiceCommand.ShowNumbers
        }
        // Hide: "नंबर/number" ke saath inme se koi bhi shabd ho to chhipao
        // ("नंबर बंद", "नंबर छुपाओ", "number clear", "नंबर हटा दो" ...).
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

        // 4. App kholo — verb pehle ya baad mein, dono
        Regex("(?i)^(खोलो|open|चलाओ|chalao)\\s+(.+)$").find(text)?.let {
            return VoiceCommand.OpenApp(it.groupValues[2].trim())
        }
        Regex("(?i)^(.+?)\\s+(खोलो|khol[oau]|open|चलाओ|chalao)$").find(text)?.let {
            return VoiceCommand.OpenApp(it.groupValues[1].trim())
        }

        // 5. Type / likho
        Regex("(?i)^(लिखो|likho|टाइप\\s+करो|type\\s+करो|type)\\s+(.+)$").find(text)?.let {
            return VoiceCommand.TypeText(it.groupValues[2].trim())
        }

        // 6. Number dabao (1-15)
        if (Regex("(?i)(दबाओ|dabao|press|click)").containsMatchIn(text)) {
            extractNumber(text)?.let { number ->
                if (number in 1..15) return VoiceCommand.ClickNumber(number)
            }
        }

        // 7. Text dabao / par click karo
        Regex("(?i)^(.+?)\\s+(दबाओ|dabao|press|पर\\s+क्लिक\\s+करो|par\\s+click\\s+karo|क्लिक\\s+करो|click\\s+karo|पर\\s+टैप\\s+करो)$")
            .find(text)?.let {
                val target = it.groupValues[1].trim()
                if (target.isNotEmpty()) return VoiceCommand.ClickByText(target)
            }
        Regex("(?i)^(क्लिक\\s+करो|click\\s+karo|टैप\\s+करो|tap\\s+karo)\\s+(.+)$").find(text)?.let {
            return VoiceCommand.ClickByText(it.groupValues[2].trim())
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
