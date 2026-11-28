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

    object ShowNumbers : VoiceCommand()

    object HideNumbers : VoiceCommand()

    object NavigateBack : VoiceCommand()

    object GoHome : VoiceCommand()

    /** StopListening — "सुनना बंद करो" / "माइक बंद करो" / "stop listening". */
    object StopListening : VoiceCommand()

    /** System action — notification panel kholo (Notes app nahi). */
    object OpenNotifications : VoiceCommand()

    /** System action — recents (pichle apps) dikhao. */
    object OpenRecents : VoiceCommand()

    /**
     * CloseCurrentApp — "बंद करो" / "ऐप बंद करो" / "बाहर आओ".
     * Android suraksha ke kaaran bina root third-party app force-kill
     * nahi hoti, isliye GLOBAL_ACTION_HOME se app se bahar aana
     * sabse saaf aur surakshit tareeka hai.
     */
    object CloseCurrentApp : VoiceCommand()

    data class Unknown(val raw: String) : VoiceCommand()

    /** Log aur UI mein dikhane ke liye Hindi mein bayaan. */
    fun describeHindi(): String = when (this) {
        is OpenApp -> "ऐप खोलो: $appName"
        is ClickNumber -> if (isLast) "आखिरी नंबर दबाओ" else "नंबर $number दबाओ"
        is ClickByText -> "\"$text\" दबाओ"
        is TypeText -> if (submitAfterType) "लिखकर सर्च करो: $text" else "लिखो: $text"
        is Scroll -> if (direction == ScrollDirection.DOWN) {
            "नीचे स्क्रॉल करो"
        } else {
            "ऊपर स्क्रॉल करो"
        }
        ShowNumbers -> "नंबर दिखाओ"
        HideNumbers -> "नंबर छिपाओ"
        NavigateBack -> "वापस जाओ"
        GoHome -> "होम पर जाओ"
        StopListening -> "सुनना बंद करो"
        OpenNotifications -> "नोटिफिकेशन पैनल खोलो"
        OpenRecents -> "रीसेंट ऐप्स दिखाओ"
        CloseCurrentApp -> "ऐप बंद करो (होम पर जाओ)"
        is Unknown -> "समझ नहीं आया: $raw"
    }
}

enum class ScrollDirection {
    UP,
    DOWN
}
