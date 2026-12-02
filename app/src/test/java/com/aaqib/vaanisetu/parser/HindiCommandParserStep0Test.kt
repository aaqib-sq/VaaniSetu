package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HindiCommandParserStep0Test {

    @Test
    fun torchObservedFailure_tarachBandKaro_resolvesToTorchOff() {
        val cmds = HindiCommandParser.parseChain("टरच बंद करो")
        assertEquals(listOf(VoiceCommand.ToggleTorch(false)), cmds)
    }

    @Test
    fun torchOnVariants_resolveToTorchOn() {
        assertEquals(listOf(VoiceCommand.ToggleTorch(true)), HindiCommandParser.parseChain("टरच जलाओ"))
        assertEquals(listOf(VoiceCommand.ToggleTorch(true)), HindiCommandParser.parseChain("लाइट जलाओ"))
    }

    @Test
    fun thodaNeeche_and_thodaUpar_resolveToScroll() {
        assertEquals(listOf(VoiceCommand.Scroll(ScrollDirection.DOWN)), HindiCommandParser.parseChain("थोडा नीचे"))
        assertEquals(listOf(VoiceCommand.Scroll(ScrollDirection.UP)), HindiCommandParser.parseChain("थोड़ा ऊपर"))
    }

    @Test
    fun m31Invariant_guardedChainSeparator_splitsValidSidesAndKeepsPayload() {
        val chain = HindiCommandParser.parseChain("यूट्यूब खोलो और फिर नात लिख के सर्च करो")
        assertEquals(
            listOf(
                VoiceCommand.OpenApp("यूट्यूब"),
                VoiceCommand.TypeText("नात", submitAfterType = true)
            ),
            chain
        )
        val searchWithAur = HindiCommandParser.parseChain("टॉम और जैरी सर्च करो")
        assertEquals(
            listOf(VoiceCommand.TypeText("टॉम और जैरी", submitAfterType = true)),
            searchWithAur
        )
    }

    @Test
    fun m31Invariant_viramaBoundary_microsoftTeamsDoesNotStopListening() {
        val cmds = HindiCommandParser.parseChain("माइक्रोसॉफ्ट टीम्स बंद करो")
        assertEquals(listOf(VoiceCommand.CloseCurrentApp), cmds)
    }

    @Test
    fun m31Invariant_b9MediaNounExclusion_gaanaBandKaroPausesMedia() {
        val cmds = HindiCommandParser.parseChain("गाना बंद करो")
        assertEquals(listOf(VoiceCommand.ClickByText("pause")), cmds)
    }

    @Test
    fun m31Invariant_repeatLastGuard() {
        assertEquals(listOf(VoiceCommand.RepeatLast), HindiCommandParser.parseChain("फिर से दबाओ"))
        assertEquals(listOf(VoiceCommand.RepeatChain), HindiCommandParser.parseChain("फिर से पूरा"))
    }

    @Test
    fun devanagariDigitsVolume_stillWorks() {
        assertEquals(listOf(VoiceCommand.SetVolume(30)), HindiCommandParser.parseChain("आवाज़ ३०% करो"))
    }

    @Test
    fun negative_payloadPreservesNuktaAndUnsplitWords() {
        val typed = HindiCommandParser.parseChain("लिखो ज़िंदगी")
        assertEquals(listOf(VoiceCommand.TypeText("ज़िंदगी")), typed)

        val searchPayload = HindiCommandParser.parseChain("फ्लैश लाइट सर्च करो")
        assertEquals(listOf(VoiceCommand.TypeText("फ्लैश लाइट", submitAfterType = true)), searchPayload)
    }

    @Test
    fun negative_wordBoundaryAndEmptyInputSafety() {
        assertTrue(HindiCommandParser.parseChain("बंदर").single() is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseChain("नमस्कार").single() is VoiceCommand.Unknown)
        assertEquals(emptyList<VoiceCommand>(), HindiCommandParser.parseChain(""))
        assertEquals(emptyList<VoiceCommand>(), HindiCommandParser.parseChain("   \u200D\u200C  "))
    }
}
