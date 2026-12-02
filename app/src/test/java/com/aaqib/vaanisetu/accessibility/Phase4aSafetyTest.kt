package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4aSafetyTest {

    @Test
    fun sensitiveScreen_passwordPinOtp_blocksScreenActions() {
        val pwdScreen = ScreenSafetySnapshot("com.whatsapp", true, listOf("Enter password"), 5)
        assertTrue(ScreenSafetyPolicy.isSensitiveScreen(pwdScreen))

        val otpScreen = ScreenSafetySnapshot("com.example.app", false, listOf("Enter OTP sent to"), 4)
        assertTrue(ScreenSafetyPolicy.isSensitiveScreen(otpScreen))

        val pinScreen = ScreenSafetySnapshot("com.phonepe.app", false, listOf("Enter UPI PIN"), 6)
        assertTrue(ScreenSafetyPolicy.isSensitiveScreen(pinScreen))
    }

    @Test
    fun emptyTreeAlone_onNormalApp_doesNotFalseBlock() {
        val normalTransition = ScreenSafetySnapshot("com.google.android.youtube", false, emptyList(), 0)
        assertFalse(ScreenSafetyPolicy.isSensitiveScreen(normalTransition))

        val bankHiddenTree = ScreenSafetySnapshot("com.google.android.apps.nbu.paisa.user", false, emptyList(), 0)
        assertTrue(ScreenSafetyPolicy.isSensitiveScreen(bankHiddenTree))
    }

    @Test
    fun harmlessNavigation_insideBankingApp_staysAllowed() {
        assertTrue(ScreenSafetyPolicy.isSafeSystemCommand(VoiceCommand.NavigateBack))
        assertTrue(ScreenSafetyPolicy.isSafeSystemCommand(VoiceCommand.GoHome))
        assertTrue(ScreenSafetyPolicy.isSafeSystemCommand(VoiceCommand.VolumeUp))
        assertFalse(ScreenSafetyPolicy.isSafeSystemCommand(VoiceCommand.ClickByText("pay")))
    }

    @Test
    fun buttonGuard_messagingSendDirect_destructiveRequiresConfirm_financialBlocked() {
        assertEquals(
            ButtonSafety.ALLOW_DIRECT,
            ScreenSafetyPolicy.classifyButtonNode("Send", "com.whatsapp:id/send", false)
        )
        assertEquals(
            ButtonSafety.ALLOW_DIRECT,
            ScreenSafetyPolicy.classifyButtonNode("भेजें", "", false)
        )
        assertEquals(
            ButtonSafety.REQUIRES_CONFIRMATION,
            ScreenSafetyPolicy.classifyButtonNode("Uninstall", "", false)
        )
        assertEquals(
            ButtonSafety.REQUIRES_CONFIRMATION,
            ScreenSafetyPolicy.classifyButtonNode("हटा दो", "", false)
        )
        assertEquals(
            ButtonSafety.BLOCKED,
            ScreenSafetyPolicy.classifyButtonNode("Pay ₹500", "com.phonepe:id/btn_pay", true)
        )
        // "Preset" must NOT false-trigger "reset"
        assertEquals(
            ButtonSafety.ALLOW_DIRECT,
            ScreenSafetyPolicy.classifyButtonNode("Preset", "com.example:id/preset_btn", false)
        )
    }

    @Test
    fun confirmation_rejectsBareHaan_acceptsPakkaKaroOnlyWhenPending() {
        assertFalse(HindiCommandParser.parseSingle("पक्का करो", hasPendingConfirmation = false) is VoiceCommand.ConfirmAction)
        assertFalse(HindiCommandParser.parseSingle("हाँ", hasPendingConfirmation = true) is VoiceCommand.ConfirmAction)
        assertFalse(HindiCommandParser.parseSingle("yes", hasPendingConfirmation = true) is VoiceCommand.ConfirmAction)
        assertEquals(
            VoiceCommand.ConfirmAction,
            HindiCommandParser.parseSingle("पक्का करो", hasPendingConfirmation = true)
        )
    }

    @Test
    fun cancelPriority_alwaysReturnsCancelAction() {
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("रद्द करो"))
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("रुको"))
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("cancel"))
    }
}
