package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit fix 1 (Claude, 20 Dec) — sensitive taala poori chain par. */
class Phase5SensitiveLockTest {

    @Test
    fun chainWithUnsafeSecondStep_blocked() {
        // "आवाज़ बढ़ाओ और लिखो 1" — pehla safe, doosra nahi
        assertFalse(
            ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(
                listOf(VoiceCommand.VolumeUp, VoiceCommand.TypeText("1"))
            )
        )
        assertFalse(
            ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(
                listOf(VoiceCommand.OpenApp("bank"), VoiceCommand.ClickByText("pay"))
            )
        )
        assertFalse(ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(emptyList()))
    }

    @Test
    fun allSafeChain_allowed() {
        assertTrue(
            ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(
                listOf(VoiceCommand.VolumeUp, VoiceCommand.NavigateBack)
            )
        )
    }

    @Test
    fun financialConfirmButtons_blocked() {
        for (label in listOf("Submit", "Proceed", "Confirm", "Continue", "Send", "Pay Now")) {
            assertEquals(
                label,
                ButtonSafety.BLOCKED,
                ScreenSafetyPolicy.classifyButtonNode(label, "", true)
            )
        }
        // Aam messaging send ab bhi seedha chale (Aaqib ka faisla)
        assertEquals(
            ButtonSafety.ALLOW_DIRECT,
            ScreenSafetyPolicy.classifyButtonNode("Send", "", false)
        )
        // Destructive par confirmation
        assertEquals(
            ButtonSafety.REQUIRES_CONFIRMATION,
            ScreenSafetyPolicy.classifyButtonNode("Delete", "", false)
        )
    }
}
