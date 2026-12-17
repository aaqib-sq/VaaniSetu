package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chatter-रोक (CONTRACT §6) — 9 Dec F54 log की बातचीत. */
class Phase5ChatterPolicyTest {

    private fun chatter(text: String): Boolean =
        ChatterPolicy.isChatter(text, HindiCommandParser.parseChain(text))

    @Test
    fun logChatter_isIgnored() {
        assertTrue(chatter("हिंदी में ही लिख रहा है और दूसरा यह स्लो है ऑफलाइन से"))
        assertTrue(chatter("यह टाइम ले रहा है"))
        assertTrue(chatter("हो तो गया फिक्स लेकिन"))
        assertTrue(chatter("जिस काम के लिए किया था यह वह को ही नहीं रहा"))
        assertTrue(chatter("इंग्लिश नहीं डिटेक्ट कर रहा"))
    }

    @Test
    fun attemptedCommand_isNotChatter() {
        // क्रिया frame की जगह पर है — कोशिश है, pill मदद करेगा
        assertFalse(chatter("कुछ अज्ञात ऐप खोलो करो ज़रा"))
        assertFalse(chatter("ओपन करो कुछ अज्ञात ऐप ज़रा"))
        // छोटा Unknown — app-नाम की कोशिश
        assertFalse(chatter("क्लाउड"))
        assertFalse(chatter("कुछ अज्ञात नाम"))
    }

    @Test
    fun realCommand_isNotChatter() {
        assertFalse(chatter("इंस्टाग्राम खोलो"))
        assertFalse(chatter("नाथ बुक ओपन करो"))
    }
}
