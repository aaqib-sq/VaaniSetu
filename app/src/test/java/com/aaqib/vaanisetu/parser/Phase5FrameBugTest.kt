package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertTrue
import org.junit.Test

/** Bug report 20 Dec — baaki frames. */
class Phase5FrameBugTest {

    @Test
    fun bluetooth_notCloseOrOpen() {
        for (w in listOf("ब्लूटूथ बंद करो", "ब्लूटूथ चालु करो", "मोबाइल डाटा बंद करो")) {
            val cmds = HindiCommandParser.parseChain(w)
            assertTrue(w, cmds.all { it is VoiceCommand.Unknown })
        }
    }

    @Test
    fun bluetoothKholo_notOpenApp() {
        for (w in listOf("ब्लूटूथ खोलो", "वाईफाई खोलो", "हॉटस्पॉट खोलो")) {
            val cmds = HindiCommandParser.parseChain(w)
            assertTrue(w, cmds.all { it is VoiceCommand.Unknown })
        }
    }

    @Test
    fun sabhiCloseAndMinimize() {
        assertTrue(
            HindiCommandParser.parseChain("सभी क्लोज करो")
                .any { it is VoiceCommand.ClickByText }
        )
        assertTrue(
            HindiCommandParser.parseChain("मिनीमाइज")
                .any { it is VoiceCommand.GoHome || it is VoiceCommand.CloseCurrentApp }
        )
        assertTrue(
            HindiCommandParser.parseChain("मिनिमाइज करो")
                .any { it is VoiceCommand.GoHome || it is VoiceCommand.CloseCurrentApp }
        )
    }
}
