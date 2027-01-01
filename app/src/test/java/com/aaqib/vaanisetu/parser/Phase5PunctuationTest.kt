package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TinyASR vakya-punctuation (2027-01-01 device log) — command match
 *  punctuation se na toote, dictation payload surakshit rahe. */
class Phase5PunctuationTest {

    @Test fun hindiBackWithPeriod() {
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("पीछे जाओ."))
    }

    @Test fun englishBackWithPeriod() {
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("Back."))
    }

    @Test fun scrollDownUpWithPeriod() {
        assertEquals(VoiceCommand.Scroll(ScrollDirection.DOWN), HindiCommandParser.parseSingle("Scroll down."))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.UP), HindiCommandParser.parseSingle("Scroll up."))
    }

    @Test fun openAppWithPeriodStillWorks() {
        val cmd = HindiCommandParser.parseSingle("YouTube खोलो.")
        assertTrue(cmd is VoiceCommand.OpenApp)
        assertEquals("YouTube", (cmd as VoiceCommand.OpenApp).appName)
    }

    @Test fun dandaAndQuestionStrippedForMatch() {
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("पीछे जाओ।"))
        assertEquals("पीछे जाओ", TextNormalizer.normalizeForMatch("पीछे जाओ?"))
    }

    @Test fun chainWithPunctuation() {
        val cmds = HindiCommandParser.parseChain("YouTube खोलो, फिर पीछे जाओ.")
        assertEquals(2, cmds.size)
        assertTrue(cmds[0] is VoiceCommand.OpenApp)
        assertEquals(VoiceCommand.NavigateBack, cmds[1])
    }

    @Test fun dictationPayloadKeepsPunctuation() {
        val cmd = HindiCommandParser.parseSingle("लिखो hello world.")
        assertTrue(cmd is VoiceCommand.TypeText)
        assertEquals("hello world.", (cmd as VoiceCommand.TypeText).text)
    }

    @Test fun searchFrameWithPeriod() {
        val cmd = HindiCommandParser.parseSingle("naat search karo.")
        assertTrue(cmd is VoiceCommand.TypeText)
        assertEquals("naat", (cmd as VoiceCommand.TypeText).text)
    }

    @Test fun decimalSurvivesNormalization() {
        assertEquals("3.5", TextNormalizer.normalizeForMatch("3.5"))
    }
}
