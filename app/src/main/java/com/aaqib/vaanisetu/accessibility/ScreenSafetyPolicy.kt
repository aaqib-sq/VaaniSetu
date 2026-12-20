package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.VoiceCommand

data class ScreenSafetySnapshot(
    val packageName: String,
    val hasPasswordField: Boolean,
    val visibleTexts: List<String>,
    val visibleNodeCount: Int,
    val isLauncher: Boolean = false
)

enum class ButtonSafety {
    ALLOW_DIRECT,
    REQUIRES_CONFIRMATION,
    BLOCKED
}

object ScreenSafetyPolicy {

    private val financialPackages = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.sbi.lotusintouch",
        "com.sbi.SBIFreedomPlus",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.dreamplug.androidapp",
        "com.freecharge.android",
        "com.mobikwik_new",
        "com.naviapp",
        "indwin.c3.shareapp"
    )

    private val strongPinOtpKeywords = listOf(
        "upi pin", "enter pin", "mpin", "enter mpin", "enter otp",
        "one time password", "cvv", "atm pin",
        "पिन डालें", "यूपीआई पिन", "ओटीपी"
    )

    private val destructiveKeywords = listOf(
        "delete", "uninstall", "factory reset", "reset", "erase", "remove account",
        "डिलीट", "हटाएं", "हटा दो", "हटाओ", "अनइंस्टॉल", "रीसेट", "रिसेट", "मिटाएं"
    )

    private val financialButtonKeywords = listOf(
        "pay now", "pay ₹", "pay rs", "send money", "transfer money",
        "भुगतान", "पैसे भेजें", "पे करो"
    )

    private val messagingSendExact = setOf("send", "भेजें", "भेजो", "सेंड")

    // Audit fix (Claude, 20 Dec): financial/sensitive screen par ye aam
    // label bhi paisa aage badhate hain — ALLOW_DIRECT nahi, BLOCKED.
    private val financialConfirmKeywords = listOf(
        "submit", "proceed", "confirm", "continue", "transfer",
        "पुष्टि", "आगे बढ़ें", "जारी रखें"
    )

    fun isFinancialPackage(packageName: String): Boolean {
        val p = packageName.trim().lowercase()
        if (p.isEmpty()) return false
        return p in financialPackages ||
            p.contains(".upi") ||
            (p.contains("bank") && !p.contains("keyboard"))
    }

    fun isSensitiveScreen(snapshot: ScreenSafetySnapshot): Boolean {
        if (snapshot.hasPasswordField) return true
        val lowerTexts = snapshot.visibleTexts.map { it.lowercase() }
        if (lowerTexts.any { txt -> strongPinOtpKeywords.any { kw -> txt.contains(kw) } }) {
            return true
        }
        val hasCurrency = lowerTexts.any { it.contains("₹") || it.contains("rs.") || it.contains("inr") }
        val hasPayCue = lowerTexts.any { it.contains("pay") || it.contains("भुगतान") || it.contains("पैसे भेजें") }
        if (hasCurrency && hasPayCue && isFinancialPackage(snapshot.packageName)) {
            return true
        }
        // Empty node tree alone is NOT blocked (transitions/WebViews/games);
        // only treat empty tree as sensitive if package is financial (setAccessibilityDataSensitive backstop).
        if (!snapshot.isLauncher && snapshot.visibleNodeCount == 0 && isFinancialPackage(snapshot.packageName)) {
            return true
        }
        return false
    }

    /**
     * Audit fix: taala poori chain par hai, sirf pehle command par nahi.
     * Sensitive screen par ek bhi unsafe step ho to poori chain ruke.
     */
    fun chainAllowedOnSensitiveScreen(commands: List<VoiceCommand>): Boolean =
        commands.isNotEmpty() && commands.all { isSafeSystemCommand(it) }

    /** Harmless system/navigation commands remain allowed even on banking apps. */
    fun isSafeSystemCommand(cmd: VoiceCommand): Boolean = when (cmd) {
        VoiceCommand.NavigateBack,
        VoiceCommand.GoHome,
        VoiceCommand.CloseCurrentApp,
        VoiceCommand.StopListening,
        VoiceCommand.CancelAction,
        VoiceCommand.VolumeUp,
        VoiceCommand.VolumeDown,
        VoiceCommand.VolumeMute,
        VoiceCommand.VolumeUnmute,
        is VoiceCommand.SetVolume,
        VoiceCommand.OpenNotifications,
        VoiceCommand.OpenQuickSettings,
        VoiceCommand.OpenRecents -> true
        else -> false
    }

    /**
     * Post-scoring node guard (runs on the CHOSEN node's label & resourceId).
     * - Normal messaging Send ("send", "भेजें", "भेजो") is ALLOW_DIRECT (Aaqib's decision).
     * - Financial Pay/Transfer on sensitive/financial screens is BLOCKED.
     * - Destructive actions (Delete/Uninstall/Reset) are REQUIRES_CONFIRMATION.
     */
    fun classifyButtonNode(
        nodeLabel: String,
        viewIdResourceName: String,
        isSensitiveOrFinancialScreen: Boolean
    ): ButtonSafety {
        val label = nodeLabel.trim().lowercase()
        val resId = viewIdResourceName.trim().lowercase()
        val combined = "$label $resId"

        if (isSensitiveOrFinancialScreen) {
            if (financialButtonKeywords.any { combined.contains(it) } ||
                label == "pay" || resId.contains("btn_pay") || resId.contains("pay_button") ||
                financialConfirmKeywords.any { kw ->
                    Regex("(?<![\\p{L}\\p{M}0-9])${Regex.escape(kw)}(?![\\p{L}\\p{M}0-9])")
                        .containsMatchIn(combined)
                } ||
                label in messagingSendExact
            ) {
                return ButtonSafety.BLOCKED
            }
        }

        val hasDestructive = destructiveKeywords.any { kw ->
            Regex("(?<![\\p{L}\\p{M}0-9])${Regex.escape(kw)}(?![\\p{L}\\p{M}0-9])")
                .containsMatchIn(combined)
        }
        if (hasDestructive) {
            return ButtonSafety.REQUIRES_CONFIRMATION
        }

        if (label in messagingSendExact || resId.endsWith(":id/send") || resId.contains("send_button")) {
            return ButtonSafety.ALLOW_DIRECT
        }

        return ButtonSafety.ALLOW_DIRECT
    }
}
