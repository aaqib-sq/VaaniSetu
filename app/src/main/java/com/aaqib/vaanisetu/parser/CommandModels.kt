package com.aaqib.vaanisetu.parser

/** Ek boli hui command — parser ka output, service ka input. */
sealed class VoiceCommand {

    data class OpenApp(val appName: String) : VoiceCommand()

    data class ClickNumber(val number: Int) : VoiceCommand()

    data class ClickByText(val text: String) : VoiceCommand()

    data class TypeText(val text: String) : VoiceCommand()

    data class Scroll(val direction: ScrollDirection) : VoiceCommand()

    object ShowNumbers : VoiceCommand()

    object HideNumbers : VoiceCommand()

    object NavigateBack : VoiceCommand()

    object GoHome : VoiceCommand()

    data class Unknown(val raw: String) : VoiceCommand()

    /** Log aur UI mein dikhane ke liye Hindi mein bayaan. */
    fun describeHindi(): String = when (this) {
        is OpenApp -> "ऐप खोलो: $appName"
        is ClickNumber -> "नंबर $number दबाओ"
        is ClickByText -> "\"$text\" दबाओ"
        is TypeText -> "लिखो: $text"
        is Scroll -> if (direction == ScrollDirection.DOWN) {
            "नीचे स्क्रॉल करो"
        } else {
            "ऊपर स्क्रॉल करो"
        }
        ShowNumbers -> "नंबर दिखाओ"
        HideNumbers -> "नंबर छिपाओ"
        NavigateBack -> "वापस जाओ"
        GoHome -> "होम पर जाओ"
        is Unknown -> "समझ नहीं आया: $raw"
    }
}

enum class ScrollDirection {
    UP,
    DOWN
}
