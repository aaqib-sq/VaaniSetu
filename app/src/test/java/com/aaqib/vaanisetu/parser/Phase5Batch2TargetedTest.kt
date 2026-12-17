package com.aaqib.vaanisetu.parser

import com.aaqib.vaanisetu.accessibility.GesturePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5Batch2TargetedTest {

    @Test
    fun nBestFallbackRecoversMisheardCommandsSafely() {
        // F54 log: "ओ पद जाओ" -> 2nd alternate "ऊपर जाओ"
        val fbUp = NBestPolicy.selectFallback(listOf("ओ पद जाओ", "ऊपर जाओ")) {
            HindiCommandParser.parseChainWithNorm(it)
        }
        assertNotNull(fbUp)
        assertEquals(listOf(VoiceCommand.Scroll(ScrollDirection.UP)), fbUp!!.commands)

        // F54 log: "अगली रेल" -> 2nd alternate "अगली रील"
        val fbReel = NBestPolicy.selectFallback(listOf("अगली रेल", "अगली रील")) {
            HindiCommandParser.parseChainWithNorm(it)
        }
        assertNotNull(fbReel)
        assertEquals(listOf(VoiceCommand.Scroll(ScrollDirection.DOWN)), fbReel!!.commands)

        // Negative: all Unknown -> null
        assertNull(
            NBestPolicy.selectFallback(listOf("कुछ भी", "अजीब बात")) {
                HindiCommandParser.parseChainWithNorm(it)
            }
        )

        // Safety scope: destructive/excluded commands are rejected from fallback
        assertFalse(NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.DeleteLastWord)))
        assertFalse(NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.ClearText)))
        // PR-4 (CONTRACT §4): OpenApp n-best fallback mein allowed hai —
        // app khulna non-destructive hai, na mile to kuch nahi dabta.
        assertTrue(NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.OpenApp("YouTube"))))
        assertFalse(NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.ClickByText("send"))))
        assertTrue(NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.ClickByText("like"))))
    }

    @Test
    fun spokenDirectionVariantsAndScrollToEdgeParseCorrectly() {
        assertEquals(VoiceCommand.Swipe(ScrollDirection.LEFT), HindiCommandParser.parseSingle("लेफ्ट स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.LEFT), HindiCommandParser.parseSingle("बाईं तरफ स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.RIGHT), HindiCommandParser.parseSingle("राइट स्वाइप करो"))
        assertEquals(VoiceCommand.Swipe(ScrollDirection.RIGHT), HindiCommandParser.parseSingle("दाहिनी तरफ स्वाइप करो"))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.LEFT), HindiCommandParser.parseSingle("बाईं तरफ जाओ"))
        assertEquals(VoiceCommand.Scroll(ScrollDirection.RIGHT), HindiCommandParser.parseSingle("दाहिनी तरफ जाओ"))

        assertEquals(VoiceCommand.ScrollToEdge(true), HindiCommandParser.parseSingle("सबसे ऊपर जाओ"))
        assertEquals(VoiceCommand.ScrollToEdge(false), HindiCommandParser.parseSingle("सबसे नीचे जाओ"))
        assertEquals(VoiceCommand.ScrollToEdge(true), HindiCommandParser.parseSingle("scroll to top"))
        assertEquals(VoiceCommand.ScrollToEdge(false), HindiCommandParser.parseSingle("scroll to bottom"))
    }

    @Test
    fun targetedSwipeAndLongPressDoNotCollideWithStep7Press() {
        // Must NOT be hijacked by Step 7 clickRoots ("press")
        assertEquals(VoiceCommand.LongPressNumber(3), HindiCommandParser.parseSingle("long press 3"))
        assertEquals(VoiceCommand.LongPressText("राहुल"), HindiCommandParser.parseSingle("long press राहुल"))
        assertEquals(VoiceCommand.LongPressNumber(2), HindiCommandParser.parseSingle("2 को दबाए रखो"))
        assertEquals(VoiceCommand.LongPressText("मैसेज"), HindiCommandParser.parseSingle("मैसेज पर लॉन्ग प्रेस करो"))

        assertEquals(
            VoiceCommand.SwipeOnNumber(5, ScrollDirection.RIGHT),
            HindiCommandParser.parseSingle("5 पर दाएं स्वाइप करो")
        )
        assertEquals(
            VoiceCommand.SwipeOnText("राहुल", ScrollDirection.LEFT),
            HindiCommandParser.parseSingle("राहुल पर बाएं तरफ स्वाइप करो")
        )
        assertEquals(
            VoiceCommand.SwipeOnNumber(4, ScrollDirection.RIGHT),
            HindiCommandParser.parseSingle("swipe right on 4")
        )
        assertEquals(
            VoiceCommand.SwipeOnText("राहुल", ScrollDirection.RIGHT),
            HindiCommandParser.parseSingle("swipe right on राहुल")
        )
        assertEquals(
            VoiceCommand.ToggleTorch(true),
            HindiCommandParser.parseSingle("torch on")
        )
        assertEquals(
            VoiceCommand.SwipeOnNumber(4, ScrollDirection.LEFT),
            HindiCommandParser.parseSingle("swipe 4 left")
        )
        // Out-of-range (>35) must not become SwipeOnText
        assertTrue(HindiCommandParser.parseSingle("99 पर दाएं स्वाइप करो") is VoiceCommand.Unknown)
    }

    @Test
    fun itemSwipePointsUseSymmetric15PercentPadding() {
        val right = GesturePolicy.computeItemSwipePoints(100, 200, 900, 300, ScrollDirection.RIGHT)!!
        assertEquals(220f, right.startX, 0.1f) // 100 + 800*0.15
        assertEquals(780f, right.endX, 0.1f)   // 900 - 800*0.15
        assertEquals(250f, right.startY, 0.1f)
        assertEquals(250f, right.endY, 0.1f)

        val left = GesturePolicy.computeItemSwipePoints(100, 200, 900, 300, ScrollDirection.LEFT)!!
        assertTrue(left.startX > left.endX)

        assertNull(GesturePolicy.computeItemSwipePoints(0, 0, 10, 50, ScrollDirection.LEFT))
    }
}
