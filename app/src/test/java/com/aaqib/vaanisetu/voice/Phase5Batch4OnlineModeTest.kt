package com.aaqib.vaanisetu.voice

import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5Batch4OnlineModeTest {

    @Test
    fun resolveModeCoversOnlineOnDeviceAndSystemOffline() {
        assertEquals(
            ResolvedSpeechMode.ON_DEVICE,
            SpeechModePolicy.resolveMode(onlineEnabled = false, tempOfflineFallback = false, canUseOnDevice = true)
        )
        assertEquals(
            ResolvedSpeechMode.SYSTEM_OFFLINE,
            SpeechModePolicy.resolveMode(onlineEnabled = false, tempOfflineFallback = false, canUseOnDevice = false)
        )
        assertEquals(
            ResolvedSpeechMode.ONLINE_CLOUD,
            SpeechModePolicy.resolveMode(onlineEnabled = true, tempOfflineFallback = false, canUseOnDevice = true)
        )
        assertEquals(
            ResolvedSpeechMode.ON_DEVICE,
            SpeechModePolicy.resolveMode(onlineEnabled = true, tempOfflineFallback = true, canUseOnDevice = true)
        )
        assertEquals(
            ResolvedSpeechMode.SYSTEM_OFFLINE,
            SpeechModePolicy.resolveMode(onlineEnabled = true, tempOfflineFallback = true, canUseOnDevice = false)
        )
    }

    @Test
    fun networkAndLanguageSwitchErrorsTriggerFallbackOnlyWhenAppropriate() {
        for (code in listOf(1, 2, 4, 12, 13)) {
            assertTrue(SpeechModePolicy.shouldFallbackToOffline(code, onlineEnabled = true, tempOfflineFallback = false))
            assertFalse(SpeechModePolicy.shouldFallbackToOffline(code, onlineEnabled = true, tempOfflineFallback = true))
            assertFalse(SpeechModePolicy.shouldFallbackToOffline(code, onlineEnabled = false, tempOfflineFallback = false))
        }
        assertFalse(SpeechModePolicy.shouldFallbackToOffline(6, onlineEnabled = true, tempOfflineFallback = false))
        assertFalse(SpeechModePolicy.shouldFallbackToOffline(7, onlineEnabled = true, tempOfflineFallback = false))
    }

    @Test
    fun mixedHinglishTargetFirstLongPressAndTorchParseCorrectly() {
        assertEquals(VoiceCommand.ToggleTorch(true), HindiCommandParser.parseSingle("torch on karo"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("चार को long press करो"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("चार पर long press करो"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("चार long press करो"))
        assertEquals(VoiceCommand.LongPressNumber(5), HindiCommandParser.parseSingle("पाँच को long press करो"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("long press 4"))
        assertEquals(VoiceCommand.LongPressNumber(4), HindiCommandParser.parseSingle("long press चार"))
        assertEquals(VoiceCommand.LongPressText("राहुल"), HindiCommandParser.parseSingle("राहुल को long press करो"))
    }
}
