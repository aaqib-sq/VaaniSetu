package com.aaqib.vaanisetu.parser

/** Ek boli hui command — parser ka output, service ka input. */
sealed class VoiceCommand {

    data class OpenApp(val appName: String) : VoiceCommand()

    /** ClickNumber — isLast = true ho to aakhri (last) number dabao. */
    data class ClickNumber(val number: Int, val isLast: Boolean = false) : VoiceCommand()

    data class ClickByText(val text: String) : VoiceCommand()

    /**
     * TypeText — submitAfterType = true ho to likhne ke baad IME Enter
     * se submit bhi karo (jaise "सर्च करो X" mein).
     */
    data class TypeText(val text: String, val submitAfterType: Boolean = false) : VoiceCommand()

    data class Scroll(val direction: ScrollDirection) : VoiceCommand()
    data class Swipe(val direction: ScrollDirection) : VoiceCommand()
    data class ScrollToEdge(val toTop: Boolean) : VoiceCommand()
    data class SwipeOnNumber(val number: Int, val direction: ScrollDirection) : VoiceCommand()
    data class SwipeOnText(val target: String, val direction: ScrollDirection) : VoiceCommand()
    data class LongPressNumber(val number: Int) : VoiceCommand()
    data class LongPressText(val target: String) : VoiceCommand()

    object ShowNumbers : VoiceCommand()

    object HideNumbers : VoiceCommand()

    object NavigateBack : VoiceCommand()

    /** "डबल बैक" — ~150ms ke antar par do baar BACK (bahar nikalne wale apps ke liye). */
    object DoubleBack : VoiceCommand()

    object GoHome : VoiceCommand()

    /** StopListening — "सुनना बंद करो" / "माइक बंद करो" / "stop listening". */
    object StopListening : VoiceCommand()

    /** CancelAction — highest-priority abort for pending confirmation or running macro. */
    object CancelAction : VoiceCommand()

    /** ConfirmAction — explicit confirmation ("पक्का करो" / "कन्फर्म करो") when pending. */
    object ConfirmAction : VoiceCommand()

    /** System action — notification panel kholo (Notes app nahi). */
    object OpenNotifications : VoiceCommand()

    /** System action — Quick Settings panel kholo. */
    object OpenQuickSettings : VoiceCommand()

    /** System action — recents (pichle apps) dikhao. */
    object OpenRecents : VoiceCommand()

    /**
     * CloseCurrentApp — "बंद करो" / "ऐप बंद करो" / "बाहर आओ".
     * GLOBAL_ACTION_HOME se app se bahar aana sabse saaf aur surakshit tareeka hai.
     */
    object CloseCurrentApp : VoiceCommand()

    // ---- Stage B Batch 3: System & Text-Editing Commands ----

    object VolumeUp : VoiceCommand()

    object VolumeDown : VoiceCommand()

    object VolumeMute : VoiceCommand()

    object VolumeUnmute : VoiceCommand()

    object TakeScreenshot : VoiceCommand()

    object LockScreen : VoiceCommand()

    data class ToggleTorch(val enable: Boolean) : VoiceCommand()

    object ClearText : VoiceCommand()

    object DeleteLastWord : VoiceCommand()

    object CopyText : VoiceCommand()

    object PasteText : VoiceCommand()

    object SelectAllText : VoiceCommand()

    // ---- M30: Repeat last action + absolute volume ----

    /** "फिर से / दोबारा / again" — pichla kaamyaab action ek baar dobara. */
    object RepeatLast : VoiceCommand()

    /** "फिर से पूरा / again whole thing" — pichli POORI chain dobara (B11, M31). */
    object RepeatChain : VoiceCommand()

    /** Volume percent mein set karo (0-100) — "आवाज़ नब्बे परसेंट करो". */
    data class SetVolume(val percent: Int) : VoiceCommand()

    /** Tab-bar node par click — "मैसेज टैब खोलो" (tab ko tarjeeh). */
    data class ClickTab(val text: String) : VoiceCommand()

    /** "याद रखो <naam>" — saamne khule app ko is naam se yaad rakho (CONTRACT §4). */
    data class RememberAppAlias(val name: String) : VoiceCommand()

    data class Unknown(val raw: String, val reason: String = "") : VoiceCommand()

    /** Log aur UI mein dikhane ke liye Hindi mein bayaan. */
    fun describeHindi(): String = when (this) {
        is OpenApp -> "ऐप खोलो: $appName"
        is ClickNumber -> if (isLast) "आखिरी नंबर दबाओ" else "नंबर $number दबाओ"
        is ClickByText -> "\"$text\" दबाओ"
        is TypeText -> if (submitAfterType) "लिखकर सर्च करो: $text" else "लिखो: $text"
        is Scroll -> when (direction) {
            ScrollDirection.DOWN -> "नीचे स्क्रॉल करो"
            ScrollDirection.UP -> "ऊपर स्क्रॉल करो"
            ScrollDirection.LEFT -> "बाएं स्क्रॉल करो"
            ScrollDirection.RIGHT -> "दाएं स्क्रॉल करो"
        }
        is Swipe -> when (direction) {
            ScrollDirection.DOWN -> "नीचे स्वाइप करो"
            ScrollDirection.UP -> "ऊपर स्वाइप करो"
            ScrollDirection.LEFT -> "बाएं स्वाइप करो"
            ScrollDirection.RIGHT -> "दाएं स्वाइप करो"
        }
        is ScrollToEdge -> if (toTop) "सबसे ऊपर जाओ" else "सबसे नीचे जाओ"
        is SwipeOnNumber -> "$number पर स्वाइप करो"
        is SwipeOnText -> "\"$target\" पर स्वाइप करो"
        is LongPressNumber -> "$number को दबाए रखो"
        is LongPressText -> "\"$target\" को दबाए रखो"
        ShowNumbers -> "नंबर दिखाओ"
        HideNumbers -> "नंबर छिपाओ"
        NavigateBack -> "वापस जाओ"
        DoubleBack -> "दो बार वापस जाओ"
        GoHome -> "होम पर जाओ"
        StopListening -> "सुनना बंद करो"
        CancelAction -> "रद्द करो"
        ConfirmAction -> "पक्का करो"
        OpenNotifications -> "नोटिफिकेशन पैनल खोलो"
        OpenQuickSettings -> "क्विक सेटिंग्स खोलो"
        OpenRecents -> "रीसेंट ऐप्स दिखाओ"
        CloseCurrentApp -> "ऐप बंद करो (होम पर जाओ)"
        VolumeUp -> "आवाज़ बढ़ाओ"
        VolumeDown -> "आवाज़ कम करो"
        VolumeMute -> "आवाज़ म्यूट करो"
        VolumeUnmute -> "आवाज़ चालू करो"
        TakeScreenshot -> "स्क्रीनशॉट लो"
        LockScreen -> "स्क्रीन लॉक करो"
        is ToggleTorch -> if (enable) "टॉर्च जलाओ" else "टॉर्च बंद करो"
        ClearText -> "सब मिटाओ"
        DeleteLastWord -> "मिटाओ (Backspace)"
        CopyText -> "कॉपी करो"
        PasteText -> "पेस्ट करो"
        SelectAllText -> "सब चुनो"
        RepeatLast -> "फिर से करो (पिछला काम)"
        RepeatChain -> "पूरी चेन फिर से दोहराओ"
        is SetVolume -> "आवाज़ $percent% करो"
        is ClickTab -> "\"$text\" टैब खोलो"
        is RememberAppAlias -> "ऐप को '$name' नाम से याद रखो"
        is Unknown -> "समझ नहीं आया: $raw"
    }
}

object UnknownReason {
    const val NO_NOUN = "NO_NOUN"
    const val AMBIGUOUS_NOUN = "AMBIGUOUS_NOUN"
    const val CONFLICTING_NOUNS = "CONFLICTING_NOUNS"
    const val READ_ONLY_NOUN = "READ_ONLY_NOUN"
    const val UNSUPPORTED_SETTING = "UNSUPPORTED_SETTING"
    const val NEGATED = "NEGATED"
    const val APP_OR_ALIAS = "APP_OR_ALIAS"
    const val NON_PERCENT_UNIT = "NON_PERCENT_UNIT"
    const val OUT_OF_RANGE = "OUT_OF_RANGE"
    const val AMBIGUOUS_DEVICE_POWER = "AMBIGUOUS_DEVICE_POWER"
}

enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}
