package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4dOverlapsTest {

    @Test
    fun fail1_kamKaamKamra_neverOpenCamera_whileKamKaroAndCameraKholoWork() {
        assertTrue(HindiCommandParser.parseSingle("कम") is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseSingle("काम") is VoiceCommand.Unknown)
        assertTrue(HindiCommandParser.parseSingle("कमरा") is VoiceCommand.Unknown)
        assertEquals(VoiceCommand.VolumeDown, HindiCommandParser.parseSingle("कम करो"))
        assertEquals(VoiceCommand.OpenApp("कैमरा"), HindiCommandParser.parseSingle("कैमरा खोलो"))
        assertEquals(VoiceCommand.OpenApp("youtube"), HindiCommandParser.parseSingle("yt"))
    }

    @Test
    fun fail5_dohraoVsRepeatButton_cleanlySeparated() {
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("दोहराओ"))
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("दोहरा"))
        assertEquals(VoiceCommand.ClickByText("repeat"), HindiCommandParser.parseSingle("लूप करो"))
        assertEquals(VoiceCommand.ClickByText("repeat"), HindiCommandParser.parseSingle("रिपीट करो"))
    }

    @Test
    fun bandKaro_keepsClickClose_whileExplicitStopStopsMic() {
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("बंद करो"))
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("सुनना बंद करो"))
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("सुन्ना बंद करो"))
    }
}
