package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fail-closed (CONTRACT §3) — 2026-12-09 F54 log ke asal fail vaakya.
 * Shak ho to kuch mat dabao: galat action se Unknown behtar hai.
 * Ye test pehle current main par FAIL hue the (Rule R8), phir fix aaya.
 */
class Phase5FailClosedTest {

    // "<app> ओपन करो" — pehle beech ka "ओपन" uthkar ClickByText("open") dabta tha.
    // Frame-table PR tak ye Unknown rahega, galat click kabhi nahi.
    @Test
    fun openKaro_doesNotClickOpenButton() {
        assertTrue(HindiCommandParser.parseSingle("नाथ बुक ओपन करो") is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseSingle("न्यूज ओपन करो") is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseSingle("मैटर ओपन करो") is VoiceCommand.Unknown)
    }

    // "क्लोज मैप" — "मैप" phonetic se "टाइप" jaisa lagkar TypeText ban jata tha.
    @Test
    fun closeMap_doesNotType() {
        assertTrue(HindiCommandParser.parseSingle("क्लोज मैप") is VoiceCommand.Unknown)
    }

    // "फोन पे बंद" — beech ka "पे" uthkar ClickByText("pay") dabta tha.
    @Test
    fun phonePeBand_doesNotClickPay() {
        assertTrue(HindiCommandParser.parseSingle("फोन पे बंद") is VoiceCommand.Unknown)
    }

    // Baatcheet — "टाइम" phonetic se "टैप" jaisa lagkar click ban jata tha.
    @Test
    fun chatter_timeSentence_doesNothing() {
        assertTrue(HindiCommandParser.parseSingle("यह टाइम ले रहा है") is VoiceCommand.Unknown)
    }

    // Baatcheet — "लिख" phonetic se "क्लिक" jaisa lagta tha aur "दूसरा"
    // ordinal uthkar ClickNumber(2) ban jata tha.
    @Test
    fun chatter_longSentence_doesNothing() {
        val cmds = HindiCommandParser.parseChain(
            "हिंदी में ही लिख रहा है और दूसरा यह स्लो है ऑफलाइन से"
        )
        assertTrue(cmds.all { it is VoiceCommand.Unknown })
    }

    // "लॉन्ग प्रेस <naam>" — long-press frame abhi nahi hai, lekin ye
    // aam click par girkar galat jagah nahi dabayega.
    @Test
    fun longPressName_doesNotDegradeToClick() {
        assertTrue(HindiCommandParser.parseSingle("लॉन्ग प्रेस पिंटरेस्ट") is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseSingle("लॉन्ग प्रेस") is VoiceCommand.Unknown)
    }

    // --- Regression: sahi command ab bhi chalein ---

    @Test
    fun bareButtonVerb_stillClicks() {
        assertEquals(VoiceCommand.ClickByText("send"), HindiCommandParser.parseSingle("मैसेज भेजो"))
        assertEquals(VoiceCommand.ClickByText("like"), HindiCommandParser.parseSingle("लाइक करो"))
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("कृपया बंद करो"))
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("बंद कर दो"))
    }

    @Test
    fun openApp_bothOrders_stillWork() {
        assertEquals(VoiceCommand.OpenApp("युटुब"), HindiCommandParser.parseSingle("ओपन युटुब"))
        assertEquals(VoiceCommand.OpenApp("युटुब"), HindiCommandParser.parseSingle("युटुब ओपन"))
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("इंस्टाग्राम खोलो"))
    }

    @Test
    fun explicitClickVerb_stillClicks() {
        assertEquals(VoiceCommand.ClickByText("सेव"), HindiCommandParser.parseSingle("सेव दबाओ"))
        // Galat-suna roop "दबावो" bhi click verb hai (phonetic 0.83)
        assertEquals(VoiceCommand.ClickByText("सेव"), HindiCommandParser.parseSingle("सेव दबावो"))
    }
}
