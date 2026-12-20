package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks M25-M31 parser & dictionary invariants (Claude #2 & Zeeni regression list).
 */
class M25ToM31RegressionTest {

    @Test
    fun m25_closeAndStopInvariants() {
        assertEquals(VoiceCommand.CloseCurrentApp, HindiCommandParser.parseSingle("Pinterest band karo"))
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("Sunna band karo"))
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("Band karo"))
    }

    @Test
    fun m26_appAliases_countsAndZeroDuplicates() {
        // PR-4: Aaqib ke 14 app aur jude (9+17 Dec log; calendar/chatgpt pehle se the)
        assertEquals(160, HindiDictionary.appAliases.size)
        val allAliases = HindiDictionary.appAliases.values.flatten()
        assertEquals(596, allAliases.size)
        assertEquals(VoiceCommand.OpenApp("WhatsApp Business"), HindiCommandParser.parseSingle("WhatsApp Business kholo"))
        assertEquals(VoiceCommand.OpenApp("PhonePe"), HindiCommandParser.parseSingle("PhonePe kholo"))
    }

    @Test
    fun m27_buttonSynonyms_countsAndZeroDuplicates() {
        assertEquals(111, HindiDictionary.buttonSynonyms.size)
        val all = HindiDictionary.buttonSynonyms.values.flatten()
        // PR-3: बोर्ड/board pin-alias se hate (17 Dec log: "जी बोर्ड" par pin daba tha)
        assertEquals(479, all.size)
        assertEquals(VoiceCommand.ClickByText("like"), HindiCommandParser.parseSingle("लाइक करो"))
        assertEquals(VoiceCommand.ClickByText("share"), HindiCommandParser.parseSingle("शेयर करो"))
        assertEquals(VoiceCommand.ClickByText("add to cart"), HindiCommandParser.parseSingle("कार्ट में डालो"))
        assertEquals(VoiceCommand.ClickByText("buy now"), HindiCommandParser.parseSingle("अभी खरीदो"))
        assertEquals(VoiceCommand.ClickByText("scan"), HindiCommandParser.parseSingle("क्यूआर स्कैन"))
    }

    @Test
    fun m28_systemAndTextEditing() {
        assertEquals(VoiceCommand.VolumeUp, HindiCommandParser.parseSingle("आवाज़ बढ़ाओ"))
        assertEquals(VoiceCommand.VolumeDown, HindiCommandParser.parseSingle("आवाज़ कम करो"))
        assertEquals(VoiceCommand.VolumeMute, HindiCommandParser.parseSingle("म्यूट करो"))
        assertEquals(VoiceCommand.VolumeUnmute, HindiCommandParser.parseSingle("अनम्यूट करो"))
        assertEquals(VoiceCommand.TakeScreenshot, HindiCommandParser.parseSingle("स्क्रीनशॉट लो"))
        assertEquals(VoiceCommand.LockScreen, HindiCommandParser.parseSingle("स्क्रीन लॉक करो"))
        assertEquals(VoiceCommand.OpenQuickSettings, HindiCommandParser.parseSingle("क्विक सेटिंग्स खोलो"))
        assertEquals(VoiceCommand.ClearText, HindiCommandParser.parseSingle("सब मिटाओ"))
        assertEquals(VoiceCommand.DeleteLastWord, HindiCommandParser.parseSingle("मिटाओ"))
        assertEquals(VoiceCommand.CopyText, HindiCommandParser.parseSingle("कॉपी करो"))
        assertEquals(VoiceCommand.PasteText, HindiCommandParser.parseSingle("पेस्ट करो"))
        assertEquals(VoiceCommand.SelectAllText, HindiCommandParser.parseSingle("सब चुनो"))
    }

    @Test
    fun m30_backRepeatVolumeTab() {
        assertEquals(VoiceCommand.NavigateBack, HindiCommandParser.parseSingle("बैक जाओ"))
        assertEquals(VoiceCommand.RepeatLast, HindiCommandParser.parseSingle("फिर से"))
        assertEquals(VoiceCommand.SetVolume(90), HindiCommandParser.parseSingle("आवाज़ नब्बे परसेंट करो"))
        assertEquals(VoiceCommand.ClickTab("मैसेज"), HindiCommandParser.parseSingle("मैसेज टैब खोलो"))
    }

    @Test
    fun m31_chainSafety_b6_b9_b10_b11_b12() {
        assertEquals(
            listOf(VoiceCommand.TypeText("टॉम और जैरी", submitAfterType = true)),
            HindiCommandParser.parseChain("टॉम और जैरी सर्च करो")
        )
        assertEquals(listOf(VoiceCommand.ClickByText("pause")), HindiCommandParser.parseChain("गाना बंद करो"))
        assertEquals(listOf(VoiceCommand.ClickByText("pause")), HindiCommandParser.parseChain("वीडियो बंद करो"))
        assertEquals(listOf(VoiceCommand.CloseCurrentApp), HindiCommandParser.parseChain("माइक्रोसॉफ्ट टीम्स बंद करो"))
        assertTrue(HindiCommandParser.parseSingle("सुनामी बंद करो") !is VoiceCommand.StopListening)
        assertEquals(listOf(VoiceCommand.RepeatLast), HindiCommandParser.parseChain("फिर से दबाओ"))
        assertEquals(listOf(VoiceCommand.RepeatChain), HindiCommandParser.parseChain("फिर से पूरा"))
        assertEquals(listOf(VoiceCommand.DeleteLastWord), HindiCommandParser.parseChain("डिलीट करो"))
    }
}
