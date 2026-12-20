package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Audit fix 2 (Claude, 20 Dec) — galat app na khule. */
class Phase5AppNameAuditTest {

    private val labels = listOf(
        "Meta AI", "Files", "GitHub", "MT Manager", "File Manager",
        "Samsung Notes", "Samsung Internet", "YouTube", "Calculator"
    )

    @Test
    fun meeting_doesNotOpenMetaAi() {
        assertNull(AppNameMatcher.bestMatch("मीटिंग", labels))
        assertNull(AppNameMatcher.bestMatch("स्टेडियम", labels))
    }

    @Test
    fun tie_returnsNull() {
        // "मैनेजर" do manager par barabar — chupchaap ek nahi
        assertNull(AppNameMatcher.bestMatch("मैनेजर", labels))
        assertNull(AppNameMatcher.bestMatch("सैमसंग", labels))
    }

    @Test
    fun clearNames_stillMatch() {
        // "फाइल" File Manager se bhi milta hai (token File) —
        // dictionary canonical "files" service mein pehle jeet-ta hai
        assertEquals("Files", AppNameMatcher.bestMatch("फाइल", labels - "File Manager"))
        assertEquals("GitHub", AppNameMatcher.bestMatch("गीत हब", labels))
        assertEquals("YouTube", AppNameMatcher.bestMatch("यूट्यूब", labels))
        assertEquals("Meta AI", AppNameMatcher.bestMatch("मेटा एआई", labels))
    }
}
