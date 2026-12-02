package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class HindiCommandParserStep1Test {

    // ---- Claude's 10 Mandatory Negative Tests (all MUST return Unknown) ----

    @Test
    fun neg01_noNoun_30PercentKaro() {
        assertEquals(
            VoiceCommand.Unknown("30% करो", UnknownReason.NO_NOUN),
            HindiCommandParser.parseSingle("30% करो")
        )
    }

    @Test
    fun neg02_noNoun_numberWord_teesPratishatKaro() {
        assertEquals(
            VoiceCommand.Unknown("तीस प्रतिशत करो", UnknownReason.NO_NOUN),
            HindiCommandParser.parseSingle("तीस प्रतिशत करो")
        )
    }

    @Test
    fun neg03_conflictingNouns_brightnessAurAwaaz() {
        assertEquals(
            VoiceCommand.Unknown("ब्राइटनेस और आवाज़ 30% करो", UnknownReason.CONFLICTING_NOUNS),
            HindiCommandParser.parseSingle("ब्राइटनेस और आवाज़ 30% करो")
        )
    }

    @Test
    fun neg04_readOnlyNoun_battery30Percent() {
        assertEquals(
            VoiceCommand.Unknown("बैटरी 30% करो", UnknownReason.READ_ONLY_NOUN),
            HindiCommandParser.parseSingle("बैटरी 30% करो")
        )
    }

    @Test
    fun neg05_aliasNotSlider_phone30Percent() {
        assertEquals(
            VoiceCommand.Unknown("फोन 30% करो", UnknownReason.NO_NOUN),
            HindiCommandParser.parseSingle("फोन 30% करो")
        )
    }

    @Test
    fun neg06_phoneBandKaro_notHomeOrCloseApp() {
        assertEquals(
            VoiceCommand.Unknown("फोन बंद करो", UnknownReason.AMBIGUOUS_DEVICE_POWER),
            HindiCommandParser.parseSingle("फोन बंद करो")
        )
        // Explicit "फोन ऐप बंद करो" still closes Dialer
        assertEquals(
            VoiceCommand.CloseCurrentApp,
            HindiCommandParser.parseSingle("फोन ऐप बंद करो")
        )
    }

    @Test
    fun neg07_nounInsideAppName_volumeBoosterApp30Percent() {
        assertEquals(
            VoiceCommand.Unknown("वॉल्यूम बूस्टर ऐप 30% करो", UnknownReason.APP_OR_ALIAS),
            HindiCommandParser.parseSingle("वॉल्यूम बूस्टर ऐप 30% करो")
        )
    }

    @Test
    fun neg08_ambiguousNoun_light30Percent() {
        assertEquals(
            VoiceCommand.Unknown("लाइट 30% करो", UnknownReason.AMBIGUOUS_NOUN),
            HindiCommandParser.parseSingle("लाइट 30% करो")
        )
    }

    @Test
    fun neg09_negation_awaazMatKaro30Percent() {
        assertEquals(
            VoiceCommand.Unknown("आवाज़ मत करो 30%", UnknownReason.NEGATED),
            HindiCommandParser.parseSingle("आवाज़ मत करो 30%")
        )
    }

    @Test
    fun neg10_outOfRange_awaaz300Percent_noSilentClamp() {
        assertEquals(
            VoiceCommand.Unknown("आवाज़ 300% करो", UnknownReason.OUT_OF_RANGE),
            HindiCommandParser.parseSingle("आवाज़ 300% करो")
        )
    }

    // ---- Extra Noun-Guard Traps ----

    @Test
    fun extraNeg_brightnessAndSplitBrightness_failClosed() {
        assertEquals(
            VoiceCommand.Unknown("ब्राइटनेस 30% करो", UnknownReason.UNSUPPORTED_SETTING),
            HindiCommandParser.parseSingle("ब्राइटनेस 30% करो")
        )
        assertEquals(
            VoiceCommand.Unknown("ब्राइट नेस 30% करो", UnknownReason.UNSUPPORTED_SETTING),
            HindiCommandParser.parseSingle("ब्राइट नेस 30% करो")
        )
    }

    @Test
    fun extraNeg_nonPercentUnit_awaaz30Minute() {
        assertEquals(
            VoiceCommand.Unknown("आवाज़ 30 मिनट", UnknownReason.NON_PERCENT_UNIT),
            HindiCommandParser.parseSingle("आवाज़ 30 मिनट")
        )
    }

    // ---- Positive Twins (Guard must NOT over-block valid commands) ----

    @Test
    fun pos01_awaazDevanagari30Percent_setsVolume() {
        assertEquals(VoiceCommand.SetVolume(30), HindiCommandParser.parseSingle("आवाज़ ३०% करो"))
    }

    @Test
    fun pos02_volumeEnglish30Percent_setsVolume() {
        assertEquals(VoiceCommand.SetVolume(30), HindiCommandParser.parseSingle("volume 30 percent kar do"))
    }

    @Test
    fun pos03_trailingSoftenerNa_awaaz30PercentKaroNa_setsVolume() {
        assertEquals(VoiceCommand.SetVolume(30), HindiCommandParser.parseSingle("आवाज़ 30% करो ना"))
    }

    @Test
    fun pos04_likhKarWithSpace_f54MacroBugFixed() {
        assertEquals(
            listOf(VoiceCommand.TypeText("naat", submitAfterType = true)),
            HindiCommandParser.parseChain("naat likh kar search karo")
        )
    }
}
