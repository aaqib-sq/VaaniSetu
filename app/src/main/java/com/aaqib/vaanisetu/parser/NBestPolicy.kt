package com.aaqib.vaanisetu.parser

/**
 * Pure-Kotlin safe nBest fallback selector (Phase 5 Batch 2).
 * Only activates when the top transcript yielded no valid command and checks
 * alternates 2..3 against a strict non-destructive allowlist.
 */
object NBestPolicy {

    private val unsafeClickTargets = setOf(
        "send", "भेजो", "भेजें", "सेंड",
        "delete", "डिलीट", "हटाओ", "मिटाओ",
        "uninstall", "अनइंस्टॉल",
        // Audit fix: n-best fallback se ye kabhi na dabein
        "pay", "install", "reset", "confirm", "submit", "proceed",
        "transfer", "भुगतान", "इंस्टॉल", "रीसेट", "रिसेट", "पुष्टि"
    )

    fun isCommandAllowed(cmd: VoiceCommand): Boolean = when (cmd) {
        is VoiceCommand.Scroll,
        is VoiceCommand.Swipe,
        is VoiceCommand.ScrollToEdge,
        VoiceCommand.NavigateBack,
        VoiceCommand.GoHome,
        VoiceCommand.OpenNotifications,
        VoiceCommand.OpenQuickSettings,
        VoiceCommand.OpenRecents,
        VoiceCommand.ShowNumbers,
        VoiceCommand.HideNumbers,
        VoiceCommand.VolumeUp,
        VoiceCommand.VolumeDown,
        VoiceCommand.VolumeMute,
        VoiceCommand.VolumeUnmute,
        is VoiceCommand.SetVolume,
        is VoiceCommand.ToggleTorch,
        VoiceCommand.RepeatLast -> true
        // App-naam setu: n-best ka doosra roop app khol sakta hai
        // ("प्लेट" ke saath "प्लेआईटी"). Khulna non-destructive hai;
        // app na mile to service kuch nahi dabati (fail-closed).
        is VoiceCommand.OpenApp -> true
        is VoiceCommand.ClickByText -> cmd.text.trim().lowercase() !in unsafeClickTargets
        else -> false
    }

    fun isFallbackAllowed(commands: List<VoiceCommand>): Boolean {
        if (commands.isEmpty()) return false
        if (commands.any { it is VoiceCommand.Unknown }) return false
        return commands.all { isCommandAllowed(it) }
    }

    fun selectFallback(
        nBest: List<String>,
        parseFn: (String) -> HindiCommandParser.ChainParseResult
    ): HindiCommandParser.ChainParseResult? {
        for (alt in nBest.drop(1).take(2)) {
            val trimmed = alt.trim()
            if (trimmed.isEmpty()) continue
            val res = parseFn(trimmed)
            if (isFallbackAllowed(res.commands)) {
                return res
            }
        }
        return null
    }
}
