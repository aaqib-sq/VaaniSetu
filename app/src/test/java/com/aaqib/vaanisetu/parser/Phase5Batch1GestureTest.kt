package com.aaqib.vaanisetu.parser

import com.aaqib.vaanisetu.accessibility.GestureKind
import com.aaqib.vaanisetu.accessibility.GesturePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5Batch1GestureTest {

    @Test
    fun gesturePolicyDirectionsAreAccurateForAllEightCases() {
        val w = 1080f
        val h = 2400f

        val scrollDown = GesturePolicy.computePoints(GestureKind.SCROLL, ScrollDirection.DOWN, w, h)!!
        assertTrue(scrollDown.startY > scrollDown.endY) // finger UP -> page down

        val scrollUp = GesturePolicy.computePoints(GestureKind.SCROLL, ScrollDirection.UP, w, h)!!
        assertTrue(scrollUp.startY < scrollUp.endY) // finger DOWN -> page up

        val scrollLeft = GesturePolicy.computePoints(GestureKind.SCROLL, ScrollDirection.LEFT, w, h)!!
        assertTrue(scrollLeft.startX < scrollLeft.endX) // finger RIGHT -> content left

        val scrollRight = GesturePolicy.computePoints(GestureKind.SCROLL, ScrollDirection.RIGHT, w, h)!!
        assertTrue(scrollRight.startX > scrollRight.endX) // finger LEFT -> content right

        val swipeDown = GesturePolicy.computePoints(GestureKind.SWIPE, ScrollDirection.DOWN, w, h)!!
        assertTrue(swipeDown.startY < swipeDown.endY) // finger DOWN

        val swipeUp = GesturePolicy.computePoints(GestureKind.SWIPE, ScrollDirection.UP, w, h)!!
        assertTrue(swipeUp.startY > swipeUp.endY) // finger UP

        val swipeLeft = GesturePolicy.computePoints(GestureKind.SWIPE, ScrollDirection.LEFT, w, h)!!
        assertTrue(swipeLeft.startX > swipeLeft.endX) // finger LEFT

        val swipeRight = GesturePolicy.computePoints(GestureKind.SWIPE, ScrollDirection.RIGHT, w, h)!!
        assertTrue(swipeRight.startX < swipeRight.endX) // finger RIGHT
    }

    @Test
    fun scrollVsSwipeAndAllLegacyPhrasesParseCorrectly() {
        // Explicit Swipe phrases
        assertEquals(VoiceCommand.Swipe(ScrollDirection.DOWN), HindiCommandParser.parseSingle("नीचे स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.DOWN), HindiCommandParser.parseSingle("स्वाइप डाउन"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.UP), HindiCommandParser.parseSingle("ऊपर स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.LEFT), HindiCommandParser.parseSingle("बाएं स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.RIGHT), HindiCommandParser.parseSingle("दाएं स्वाइप करो"))

        // Reels / content forward & backward stay Scroll
        assertEquals(VoiceCommand.Scroll(ScrollDirection.DOWN), HindiCommandParser.parseSingle("नीचे स्क्रॉल करो"))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.DOWN), HindiCommandParser.parseSingle("swipe forward"))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.DOWN), HindiCommandParser.parseSingle("आगे स्वाइप"))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.UP), HindiCommandParser.parseSingle("ऊपर स्क्रॉल करो"))

        // All 6 preserved LEFT/RIGHT phrases + new horizontal Scroll phrases
        for (phrase in listOf("बाएं जाओ", "बाएं खिसकाओ", "bayen jao", "बाएं स्क्रॉल करो")) {
            assertEquals(VoiceCommand.Scroll(ScrollDirection.LEFT), HindiCommandParser.parseSingle(phrase))
        }
        for (phrase in listOf("दाएं जाओ", "दाएं खिसकाओ", "dayen jao", "दाएं स्क्रॉल करो")) {
            assertEquals(VoiceCommand.Scroll(ScrollDirection.RIGHT), HindiCommandParser.parseSingle(phrase))
        }
    }

    @Test
    fun longSpeechGuardBoundaryAndClickVerbException() {
        // Fail-closed (CONTRACT §3, PR-2): bina click-verb ke button-naam
        // sirf 2-3 shabd ke chhote vakya mein chalta hai.
        // 3 cleanTokens -> allowed to match button token ("सेव" -> "save")
        assertEquals(
            VoiceCommand.ClickByText("save"),
            HindiCommandParser.parseSingle("सब कुछ सेव")
        )
        // 4 cleanTokens -> baatcheet samajhkar blocked -> Unknown
        // (pehle ye ClickByText("save") tha; 2026-12-09 log ke baad band)
        assertTrue(
            HindiCommandParser.parseSingle("ये सब कुछ सेव") is VoiceCommand.Unknown
        )
        // 5 cleanTokens -> blocked as conversational speech -> Unknown
        assertTrue(
            HindiCommandParser.parseSingle("ये सब कुछ अभी सेव") is VoiceCommand.Unknown
        )
        // 6-word sentence WITH explicit click verb ("दबाओ", Step 7 clickRoots) -> still clicks
        val withVerb = HindiCommandParser.parseSingle("ऊपर वाला छोटा सा क्रॉस दबाओ")
        assertTrue(withVerb is VoiceCommand.ClickByText)

        // Exact F54 20:28:24 conversational sentence ending with "नहीं" -> Unknown (not ClickByText("no"))
        val f54Sentence = "का कोई मकान नहीं आईएस अजमेर शरीफ का कोई खास मकाम इस्लाम में कोई खास नहीं कुछ है ही नहीं बालकी युग कहा जाएगा कुछ है ही नहीं"
        assertTrue(HindiCommandParser.parseSingle(f54Sentence) is VoiceCommand.Unknown)
    }
}
