package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bug report 20 Dec — bare shabd galat app na kholein. */
class Phase5BareAppBugTest {

    private fun opensApp(text: String): Boolean =
        HindiCommandParser.parseChain(text).any { it is VoiceCommand.OpenApp }

    @Test
    fun commandWords_neverBareOpenApp() {
        for (w in listOf("बंद", "क्लोज", "स्टोरी", "रील", "रील्स", "कॉल लगाओ", "तेरी")) {
            assertFalse(w, opensApp(w))
        }
    }

    @Test
    fun realBareApps_stillOpen() {
        assertTrue(opensApp("इंस्टाग्राम"))
        assertTrue(opensApp("फेसबुक"))
        assertTrue(opensApp("यूट्यूब खोलो"))
    }

    @Test
    fun band_doesNotMatchBandLab() {
        val labels = listOf("BandLab", "Files", "YouTube")
        assertTrue(AppNameMatcher.bestMatch("बंद", labels) == null)
        assertTrue(AppNameMatcher.bestMatch("फाइल", labels) == "Files")
    }
}
