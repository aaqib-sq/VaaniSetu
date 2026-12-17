package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Command frame-तालिका (CONTRACT §2) — corpus.
 * Har command: (भराव) + क्रिया-पर्याय + लक्ष्य, दोनों क्रम, बिना "करो" रूप भी।
 * Vaakya 2026-12-09 aur 2026-12-17 ke F54 log se liye gaye hain.
 * Ye test pehle current main par FAIL hue the (Rule R8), phir fix aaya.
 */
class Phase5FrameTableTest {

    // --- OPEN frame: "<app> ओपन करो" (9 Dec: pehle galat click, PR-2 mein
    // Unknown, ab sahi OpenApp) ---
    @Test
    fun openFrame_targetFirstWithKaro() {
        assertEquals(VoiceCommand.OpenApp("नाथ बुक"), HindiCommandParser.parseSingle("नाथ बुक ओपन करो"))
        assertEquals(VoiceCommand.OpenApp("न्यूज"), HindiCommandParser.parseSingle("न्यूज ओपन करो"))
        assertEquals(VoiceCommand.OpenApp("मैटर"), HindiCommandParser.parseSingle("मैटर ओपन करो"))
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("इंस्टाग्राम खोलो करो"))
    }

    @Test
    fun openFrame_bothOrders() {
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("ओपन इंस्टाग्राम"))
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("इंस्टाग्राम ओपन"))
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("खोलो इंस्टाग्राम"))
        assertEquals(VoiceCommand.OpenApp("इंस्टाग्राम"), HindiCommandParser.parseSingle("इंस्टाग्राम खोलो"))
    }

    // --- CLOSE frame: verb-first aur bina-"करो" (9 Dec) ---
    @Test
    fun closeFrame_verbFirst() {
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("क्लोज इंस्टाग्राम"))
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("बंद इंस्टाग्राम"))
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("क्लोज मैप"))
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("क्लोज करो इंस्टाग्राम"))
    }

    @Test
    fun closeFrame_targetFirstShortForm() {
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("फोन पे बंद"))
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("इंस्टाग्राम बंद"))
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("इंस्टाग्राम बंद करो"))
    }

    @Test
    fun closeFrame_unknownTarget_doesNothing() {
        // App na mile to band bhi nahi — fail-closed (CONTRACT §3)
        assertTrue(HindiCommandParser.parseSingle("क्लोज कुछअज्ञात") is VoiceCommand.Unknown)
        // Media noun app-close nahi hai
        assertTrue(HindiCommandParser.parseSingle("बंद गाना") !is VoiceCommand.CloseCurrentApp)
        // "फोन बंद" ambiguous hai (power?) — purana guard barkarar
        assertTrue(HindiCommandParser.parseSingle("फोन बंद") is VoiceCommand.Unknown)
    }

    // --- LOCK frame: bina "करो", दोनों क्रम (9 Dec) ---
    @Test
    fun lockFrame_shortForms() {
        assertEquals(VoiceCommand.LockScreen, HindiCommandParser.parseSingle("लॉक फोन"))
        assertEquals(VoiceCommand.LockScreen, HindiCommandParser.parseSingle("फोन लॉक"))
        assertEquals(VoiceCommand.LockScreen, HindiCommandParser.parseSingle("फोन लॉक करो"))
        assertEquals(VoiceCommand.LockScreen, HindiCommandParser.parseSingle("स्क्रीन लॉक"))
    }

    // --- LONG-PRESS frame: Devanagari verb-first (9 Dec) ---
    @Test
    fun longPressFrame_devanagariBothOrders() {
        assertEquals(
            VoiceCommand.LongPressText("पिंटरेस्ट"),
            HindiCommandParser.parseSingle("लॉन्ग प्रेस पिंटरेस्ट")
        )
        assertEquals(
            VoiceCommand.LongPressText("पिंटरेस्ट"),
            HindiCommandParser.parseSingle("पिंटरेस्ट लॉन्ग प्रेस")
        )
        assertEquals(
            VoiceCommand.LongPressText("पिंटरेस्ट"),
            HindiCommandParser.parseSingle("पिंटरेस्ट पर लॉन्ग प्रेस करो")
        )
        // Bina target ke kuch nahi
        assertTrue(HindiCommandParser.parseSingle("लॉन्ग प्रेस") is VoiceCommand.Unknown)
    }

    // --- 17 Dec log ke roop ---
    @Test
    fun recentsFrame_appsSpelling() {
        assertEquals(VoiceCommand.OpenRecents, HindiCommandParser.parseSingle("रिसेंट एप्स"))
        assertEquals(VoiceCommand.OpenRecents, HindiCommandParser.parseSingle("रीसेंट एप्स"))
        assertEquals(VoiceCommand.OpenRecents, HindiCommandParser.parseSingle("रिसेंट"))
    }

    @Test
    fun closeAllFrame() {
        assertEquals(VoiceCommand.ClickByText("close all"), HindiCommandParser.parseSingle("क्लोज ऑल"))
        assertEquals(VoiceCommand.ClickByText("close all"), HindiCommandParser.parseSingle("close all"))
    }

    @Test
    fun againDevanagari() {
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("अगेन"))
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("फिर से"))
    }

    @Test
    fun backFrame_trailingBackAndDoubleBack() {
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("मेंबर्स बैक"))
        // Double-back asli command hai — ~150ms antar par do BACK
        assertEquals(VoiceCommand.DoubleBack, HindiCommandParser.parseSingle("डबल बैक"))
        assertEquals(VoiceCommand.DoubleBack, HindiCommandParser.parseSingle("दो बार बैक"))
        assertEquals(
            listOf(VoiceCommand.DoubleBack),
            HindiCommandParser.parseChain("डबल बैक")
        )
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("बैक"))
    }

    @Test
    fun gboard_doesNotPressPin() {
        // 17 Dec: "जी बोर्ड" par pin dab gaya tha — dictionary mein बोर्ड->pin tha
        val cmd = HindiCommandParser.parseSingle("जी बोर्ड")
        assertTrue(cmd !is VoiceCommand.ClickByText || cmd.text != "pin")
    }
}
