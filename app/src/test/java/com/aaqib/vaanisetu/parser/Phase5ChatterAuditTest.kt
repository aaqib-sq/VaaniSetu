package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit fix 5 (Claude, 20 Dec) — chatter/n-best/percent chhed. */
class Phase5ChatterAuditTest {

    @Test
    fun percentChatter_notSetVolume() {
        val cmds = HindiCommandParser.parseChain("आवाज़ सौ प्रतिशत साफ़ है")
        assertTrue(cmds.all { it is VoiceCommand.Unknown })
        // Asli command ab bhi chale
        assertTrue(
            HindiCommandParser.parseChain("आवाज़ 50 प्रतिशत")
                .any { it is VoiceCommand.SetVolume }
        )
        assertTrue(
            HindiCommandParser.parseChain("आवाज़ पचास प्रतिशत करो")
                .any { it is VoiceCommand.SetVolume }
        )
    }

    @Test
    fun nbestUnsafeTargets_blocked() {
        for (t in listOf("pay", "install", "reset", "confirm", "submit", "proceed", "transfer")) {
            assertFalse(t, NBestPolicy.isCommandAllowed(VoiceCommand.ClickByText(t)))
        }
        assertTrue(NBestPolicy.isCommandAllowed(VoiceCommand.ClickByText("next")))
    }
}
