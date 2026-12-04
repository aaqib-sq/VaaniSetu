package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5Batch3FixTest {

    @Test
    fun f54LongPressAndChaarBugAreFixed() {
        // "चार" must NEVER fuzzy-match "चला" (OpenApp)
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("चार को दबाएं रखें"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("चार को डाबाई रखें"))
        assertEquals(
            VoiceCommand.SwipeOnNumber(4, ScrollDirection.LEFT),
            HindiCommandParser.parseSingle("चार पर लेफ्ट स्वाइप करो")
        )

        // Spoken Hindi long-press variants ("लोंग", "डाबाई रखें", "दबाएं रखें", "पर/को")
        assertEquals(VoiceCommand.LongPressNumber(2), HindiCommandParser.parseSingle("दो पर लोंग प्रेस करो"))
        assertEquals(VoiceCommand.LongPressNumber(3), HindiCommandParser.parseSingle("तीन पर लोंग प्रेस करो"))
        assertEquals(VoiceCommand.LongPressNumber(2), HindiCommandParser.parseSingle("दो को डाबाई रखें"))
        assertEquals(VoiceCommand.LongPressNumber(1), HindiCommandParser.parseSingle("एक को डाबाई रखें"))
        assertEquals(VoiceCommand.LongPressNumber(5), HindiCommandParser.parseSingle("पंच को डाबाई रखें"))

        assertEquals(VoiceCommand.LongPressText("मैसेज"), HindiCommandParser.parseSingle("मैसेज को डाबाई रखो"))
        assertEquals(VoiceCommand.LongPressText("पीइंटरेस्ट"), HindiCommandParser.parseSingle("पीइंटरेस्ट पर डाबाई रखो"))

        // True OpenApp with "चला" still works
        assertTrue(HindiCommandParser.parseSingle("यूट्यूब चलाओ") is VoiceCommand.OpenApp)
    }
}
