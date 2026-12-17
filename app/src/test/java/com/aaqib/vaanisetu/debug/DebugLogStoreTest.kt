package com.aaqib.vaanisetu.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DebugLogStoreTest {

    @Before
    fun setUp() {
        DebugLogStore.clear()
    }

    @Test
    fun ringBuffer_capsAt100Entries_keepingLatest() {
        for (i in 1..120) {
            DebugLogStore.record(
                audioMode = "Pipe",
                rawTop = "cmd $i",
                nBest = listOf("cmd $i"),
                normalized = "cmd $i",
                parsedCommand = "OpenApp($i)",
                status = "SUCCESS",
                detail = "खुल गया ✓",
                timestampMs = 1000L + i
            )
        }
        assertEquals(100, DebugLogStore.size())
        val snap = DebugLogStore.snapshot()
        assertEquals("cmd 21", snap.first().rawTop)
        assertEquals("cmd 120", snap.last().rawTop)
    }

    @Test
    fun negative_passwordFieldInput_mustBeRedactedInStoreAndCopy() {
        DebugLogStore.record(
            audioMode = "Pipe",
            rawTop = "mySecretPass123",
            nBest = listOf("mySecretPass123", "my secret pass"),
            normalized = "mySecretPass123",
            parsedCommand = "TypeText(mySecretPass123)",
            status = "IGNORED",
            detail = "पासवर्ड फील्ड में टाइप नहीं करता",
            isPasswordFocused = true
        )
        val entry = DebugLogStore.snapshot().single()
        assertTrue(entry.isPasswordRedacted)
        assertFalse(entry.rawTop.contains("mySecretPass123"))
        val copied = DebugLogStore.formatForCopy()
        assertFalse(copied.contains("mySecretPass123"))
        assertTrue(copied.contains("REDACTED"))
    }

    @Test
    fun negative_emptyLog_copyAndClearDoNotCrash() {
        assertEquals(0, DebugLogStore.size())
        assertEquals("", DebugLogStore.formatForDisplay())
        assertEquals("", DebugLogStore.formatForCopy())
        DebugLogStore.clear()
        assertEquals(0, DebugLogStore.size())
    }

    @Test
    fun negative_torchFailureLogsCleanlyWithoutCrash() {
        DebugLogStore.record(
            audioMode = "Pipe",
            rawTop = "टॉर्च जलाओ",
            nBest = listOf("टॉर्च जलाओ"),
            normalized = "टॉर्च चालू करो",
            parsedCommand = "ToggleTorch(enable=true)",
            status = "FAILED",
            detail = "टॉर्च उपलब्ध नहीं है (SecurityException)"
        )
        assertEquals(1, DebugLogStore.size())
        assertEquals("FAILED", DebugLogStore.snapshot().single().status)
    }

    @Test
    fun timing_isStoredAndShownInCopyFormat() {
        DebugLogStore.record(
            audioMode = "Pipe",
            rawTop = "ओपन युटुब",
            nBest = listOf("ओपन युटुब"),
            normalized = "ओपन युटुब",
            parsedCommand = "OpenApp(appName=युटुब)",
            status = "SUCCESS",
            detail = "खुल गया ✓",
            timing = "eos>final=420ms final>parse=3ms parse>action=5ms action=120ms action>screen=- total=548ms"
        )
        val entry = DebugLogStore.snapshot().single()
        assertTrue(entry.timing.contains("eos>final=420ms"))
        assertTrue(DebugLogStore.formatForCopy().contains("timing=eos>final=420ms"))
        assertTrue(DebugLogStore.formatForDisplay().contains("Timing: eos>final=420ms"))
    }

    @Test
    fun updateLastTiming_replacesOnlyLastEntryTiming() {
        DebugLogStore.record(
            audioMode = "Pipe", rawTop = "पहला", nBest = listOf("पहला"),
            normalized = "पहला", parsedCommand = "Unknown", status = "IGNORED",
            detail = "समझ नहीं आया", timing = "total=10ms"
        )
        DebugLogStore.record(
            audioMode = "Pipe", rawTop = "दूसरा", nBest = listOf("दूसरा"),
            normalized = "दूसरा", parsedCommand = "OpenApp(appName=युटुब)",
            status = "SUCCESS", detail = "खुल गया ✓",
            timing = "action>screen=- total=548ms"
        )
        DebugLogStore.updateLastTiming("action>screen=300ms total=848ms")
        val snap = DebugLogStore.snapshot()
        assertEquals("total=10ms", snap[0].timing)
        assertEquals("action>screen=300ms total=848ms", snap[1].timing)
    }

    @Test
    fun negative_updateLastTimingOnEmptyStore_doesNotCrash() {
        DebugLogStore.updateLastTiming("total=1ms")
        assertEquals(0, DebugLogStore.size())
    }

    @Test
    fun nBestHypotheses_arePreservedInCopyFormat() {
        DebugLogStore.record(
            audioMode = "Pipe",
            rawTop = "ब्राइटनेस 30% करो",
            nBest = listOf("ब्राइटनेस 30% करो", "ब्राइट नेस 30% करो", "ब्राइटनेस 30 परसेंट"),
            normalized = "ब्राइटनेस 30% करो",
            parsedCommand = "Unknown",
            status = "IGNORED",
            detail = "समझ नहीं आया"
        )
        val copied = DebugLogStore.formatForCopy()
        assertTrue(copied.contains("ब्राइट नेस 30% करो"))
        assertTrue(copied.contains("ब्राइटनेस 30 परसेंट"))
    }
}
