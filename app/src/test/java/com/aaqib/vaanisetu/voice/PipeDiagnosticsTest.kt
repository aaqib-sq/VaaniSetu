package com.aaqib.vaanisetu.voice

import android.media.AudioManager
import com.aaqib.vaanisetu.debug.DebugLogStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PipeDiagnosticsTest {

    @Before
    fun setUp() {
        DebugLogStore.clear()
    }

    @Test
    fun negative_shortSilenceDoesNotTriggerMicMutedAlert() {
        val tracker = SilenceStreakTracker(thresholdBuffers = 5)
        val zeros = ByteArray(1024)
        for (i in 1..4) {
            assertFalse(tracker.onBuffer(zeros, zeros.size))
        }
        val nonZero = ByteArray(1024).apply { this[10] = 42 }
        assertFalse(tracker.onBuffer(nonZero, nonZero.size))
        for (i in 1..4) {
            assertFalse(tracker.onBuffer(zeros, zeros.size))
        }
    }

    @Test
    fun sustainedZeroPcm_triggersOncePerStreakAndResetsOnAudio() {
        val tracker = SilenceStreakTracker(thresholdBuffers = 3)
        val zeros = ByteArray(1024)
        assertFalse(tracker.onBuffer(zeros, zeros.size))
        assertFalse(tracker.onBuffer(zeros, zeros.size))
        assertTrue(tracker.onBuffer(zeros, zeros.size))
        assertFalse(tracker.onBuffer(zeros, zeros.size))
        val nonZero = ByteArray(1024).apply { this[0] = 7 }
        assertFalse(tracker.onBuffer(nonZero, nonZero.size))
        assertFalse(tracker.onBuffer(zeros, zeros.size))
        assertFalse(tracker.onBuffer(zeros, zeros.size))
        assertTrue(tracker.onBuffer(zeros, zeros.size))
    }

    @Test
    fun callStateHelper_detectsCallAndRingtoneButNotNormal() {
        assertFalse(CallStateHelper.isCallOrRingtoneMode(AudioManager.MODE_NORMAL))
        assertTrue(CallStateHelper.isCallOrRingtoneMode(AudioManager.MODE_RINGTONE))
        assertTrue(CallStateHelper.isCallOrRingtoneMode(AudioManager.MODE_IN_CALL))
        assertTrue(CallStateHelper.isCallOrRingtoneMode(AudioManager.MODE_IN_COMMUNICATION))
    }

    @Test
    fun debugLogStore_recordsMusicActiveFlagCleanly() {
        DebugLogStore.record(
            audioMode = "Pipe",
            rawTop = "यूट्यूब खोलो",
            nBest = listOf("यूट्यूब खोलो"),
            normalized = "यूट्यूब खोलो",
            parsedCommand = "OpenApp(youtube)",
            status = "SUCCESS",
            detail = "खुल गया ✓",
            musicActive = true
        )
        val display = DebugLogStore.formatForDisplay()
        val copied = DebugLogStore.formatForCopy()
        assertTrue(display.contains("MEDIA_ON"))
        assertTrue(copied.contains("music=true"))
    }
}
