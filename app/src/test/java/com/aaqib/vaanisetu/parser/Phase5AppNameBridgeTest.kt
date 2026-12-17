package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * App-नाम सेतु (CONTRACT §4) — 9 + 17 Dec F54 log corpus.
 * बोला नाम installed labels से ध्वनि-रूप (skeleton) में मिले;
 * न मिले तो कुछ न खुले (fail-closed)।
 */
class Phase5AppNameBridgeTest {

    private val installed = listOf(
        "Claude", "Files", "Music", "News", "Killer", "GitHub", "Gboard",
        "ChatGPT", "Calendar", "Authenticator", "NotebookLM", "Meta AI",
        "VidMate", "NaatBook", "VaaniSetu", "MT Manager", "Calculator",
        "Instagram", "Pinterest", "DepthX", "Gaming Hub", "Indus", "Studio"
    )

    @Test
    fun skeleton_crossScript() {
        assertEquals(AppNameMatcher.skeleton("Claude"), AppNameMatcher.skeleton("क्लाउड"))
        assertEquals(AppNameMatcher.skeleton("GitHub"), AppNameMatcher.skeleton("गीत हब"))
        assertEquals(AppNameMatcher.skeleton("DepthX"), AppNameMatcher.skeleton("डेपथ एक्स"))
        assertEquals(AppNameMatcher.skeleton("NotebookLM"), AppNameMatcher.skeleton("नोटबुक एलएम"))
    }

    @Test
    fun bestMatch_logCorpus() {
        val cases = mapOf(
            "क्लाउड" to "Claude",
            "फाइल" to "Files",
            "म्यूजिक" to "Music",
            "न्यूज" to "News",
            "किलर" to "Killer",
            "गीत हब" to "GitHub",
            "चाट गपीटी" to "ChatGPT",
            "सीएलेंडर" to "Calendar",
            "ऑथेंटिकएटर" to "Authenticator",
            "नोटबुक एलएम" to "NotebookLM",
            "विडमेट" to "VidMate",
            "नाथ बुक" to "NaatBook",
            "वनी सीटू" to "VaaniSetu",
            "एमटी मैनेजर" to "MT Manager",
            "डेपथ एक्स" to "DepthX",
            "गेमिंग हब" to "Gaming Hub",
            "इंडस" to "Indus",
            "स्टूडियो" to "Studio",
            "मैनेजर" to "MT Manager"
        )
        for ((spoken, label) in cases) {
            assertEquals("$spoken -> $label", label, AppNameMatcher.bestMatch(spoken, installed))
        }
    }

    @Test
    fun bestMatch_chatter_doesNotOpen() {
        // Baatcheet ke shabd kisi app se nahi milne chahiye
        assertNull(AppNameMatcher.bestMatch("बटन", installed))
        assertNull(AppNameMatcher.bestMatch("रनिंग", installed))
        assertNull(AppNameMatcher.bestMatch("काम", listOf("Camera", "Calculator")))
        assertNull(AppNameMatcher.bestMatch("यह टाइम ले रहा है", installed))
    }

    @Test
    fun bareName_dictionaryResolves() {
        assertEquals(VoiceCommand.OpenApp("claude"), HindiCommandParser.parseSingle("क्लाउड"))
        assertEquals(VoiceCommand.OpenApp("files"), HindiCommandParser.parseSingle("फाइल"))
        assertEquals(VoiceCommand.OpenApp("music"), HindiCommandParser.parseSingle("म्यूजिक"))
        assertEquals(VoiceCommand.OpenApp("news"), HindiCommandParser.parseSingle("न्यूज"))
        assertEquals(VoiceCommand.OpenApp("github"), HindiCommandParser.parseSingle("गीत हब"))
        assertEquals(VoiceCommand.OpenApp("gboard"), HindiCommandParser.parseSingle("जी बोर्ड"))
    }

    @Test
    fun rememberAlias_parse() {
        assertEquals(
            VoiceCommand.RememberAppAlias("क्लाउड"),
            HindiCommandParser.parseSingle("याद रखो क्लाउड")
        )
        assertEquals(
            VoiceCommand.RememberAppAlias("मेरा ऐप"),
            HindiCommandParser.parseSingle("मेरा ऐप याद रखो")
        )
        assertEquals("क्लाउड", AppAliasStore.normalizeKey("  क्लाउड "))
    }

    @Test
    fun nBest_openAppAllowed() {
        assertTrue(NBestPolicy.isCommandAllowed(VoiceCommand.OpenApp("play store")))
        assertTrue(
            NBestPolicy.isFallbackAllowed(listOf(VoiceCommand.OpenApp("play store")))
        )
    }
}
