package com.aaqib.vaanisetu.parser

/**
 * Chatter-रोक (CONTRACT §6) — लंबा वाक्य जिसमें कोई पहचानी क्रिया ही न हो,
 * चुपचाप अनदेखा: न action, न बार-बार "समझ नहीं आया" की pill.
 *
 * क्रिया frame की जगह (शुरू या आख़िर के 2 शब्द) में हो तभी command की
 * कोशिश मानी जाती है — "हिंदी में ही लिख रहा है..." के बीच का "लिख"
 * बातचीत है, command नहीं. छोटा Unknown (app-नाम की कोशिश) chatter
 * नहीं है — वहाँ pill और सुझाव मदद करते हैं.
 */
object ChatterPolicy {

    private val verbTokens = setOf(
        "खोल", "खोलो", "खोलें", "ओपन", "open", "khol", "kholo",
        "दबा", "दबाओ", "क्लिक", "टैप", "प्रेस", "click", "tap", "press",
        "लिख", "लिखो", "टाइप", "type", "likho",
        "बंद", "क्लोज", "close", "band", "लॉक", "lock",
        "स्क्रॉल", "स्वाइप", "scroll", "swipe", "सर्च", "search",
        "बैक", "back", "होम", "home", "टॉर्च", "torch",
        "आवाज़", "आवाज", "वॉल्यूम", "volume", "नंबर", "number",
        "चलाओ", "रोको", "भेजो", "कॉल", "call", "जाओ", "करो", "karo"
    )

    /**
     * True = बातचीत है, चुपचाप अनदेखा करो.
     * सिर्फ़ तब जब सारे command Unknown हों और वाक्य लंबा (5+ शब्द) हो.
     */
    fun isChatter(text: String, commands: List<VoiceCommand>): Boolean {
        if (commands.isEmpty() || commands.any { it !is VoiceCommand.Unknown }) {
            return false
        }
        val tokens = text.trim().lowercase()
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size < 5) return false
        val edgeTokens = tokens.take(2) + tokens.takeLast(2)
        return edgeTokens.none { it in verbTokens }
    }
}
