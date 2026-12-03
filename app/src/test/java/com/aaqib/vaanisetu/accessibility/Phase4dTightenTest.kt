package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.ScrollDirection
import com.aaqib.vaanisetu.parser.TextNormalizer
import com.aaqib.vaanisetu.parser.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4dTightenTest {

    @Test
    fun shortWordsDoNotCollideInPhoneticFallback() {
        assertNull(TextMatchPolicy.phoneticScoreOrNull("Bad", "band"))
        assertNull(TextMatchPolicy.phoneticScoreOrNull("and", "band"))
        assertNull(TextMatchPolicy.phoneticScoreOrNull("live", "like"))
        assertNull(TextMatchPolicy.phoneticScoreOrNull("sale", "save"))
    }

    @Test
    fun longerNearExactWordsStillMatchInPhoneticFallback() {
        val score = TextMatchPolicy.phoneticScoreOrNull("settings", "setting")
        assertNotNull(score)
        assertTrue(score!! >= 80.0)
    }

    @Test
    fun f54AsrFixesNormalizeAndParseCleanly() {
        assertEquals("नीचे स्क्रॉल करो", TextNormalizer.normalizeForMatch("नीचे एससीरोल करो"))
        assertEquals(
            VoiceCommand.Scroll(ScrollDirection.DOWN),
            HindiCommandParser.parseSingle("नीचे एससीरोल करो")
        )
        assertEquals("दोहराओ", TextNormalizer.normalizeForMatch("दोहराव"))
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("दोहराव"))
    }
}
