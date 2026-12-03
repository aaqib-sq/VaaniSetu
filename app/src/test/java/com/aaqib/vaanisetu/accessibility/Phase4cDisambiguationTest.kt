package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4cDisambiguationTest {

    @Test
    fun fail4_zeroBoundsFilteredBeforeNumbering() {
        val candidates = listOf(
            DisambigCandidate("btnA", 100.0, 100, 50, 10, 10),
            DisambigCandidate("ghostZero", 100.0, 0, 0, 20, 10),
            DisambigCandidate("btnB", 100.0, 100, 50, 30, 10)
        )
        val dec = DisambiguationPolicy.evaluate(candidates)
        assertTrue(dec.needsDisambiguation)
        assertEquals(2, dec.shown.size)
        assertEquals(listOf("btnA", "btnB"), dec.shown.map { it.item })
        assertFalse(dec.overflowed)
    }

    @Test
    fun fail3_scoreCalibration_100vs100Ties_100vs80AutoPicks() {
        val tied = listOf(
            DisambigCandidate("first", 100.0, 80, 40, 10, 10),
            DisambigCandidate("second", 100.0, 80, 40, 60, 10)
        )
        assertTrue(DisambiguationPolicy.evaluate(tied).needsDisambiguation)

        val clearWinner = listOf(
            DisambigCandidate("exact", 100.0, 80, 40, 10, 10),
            DisambigCandidate("partial", 80.0, 80, 40, 60, 10)
        )
        val dec = DisambiguationPolicy.evaluate(clearWinner)
        assertFalse(dec.needsDisambiguation)
        assertEquals("exact", dec.shown.single().item)
    }

    @Test
    fun fail3_overflowAbove9_capsAt9AndFlagsOverflow() {
        val twelve = (1..12).map { DisambigCandidate("btn$it", 100.0, 50, 50, it * 10, 10) }
        val dec = DisambiguationPolicy.evaluate(twelve)
        assertTrue(dec.needsDisambiguation)
        assertEquals(9, dec.shown.size)
        assertEquals(12, dec.totalTiedCount)
        assertTrue(dec.overflowed)
    }

    @Test
    fun replyParsing_wholeUtteranceOnly_rejectsPrefixesAndOutOfRange() {
        assertEquals(0, DisambiguationPolicy.parseReplyIndex("एक", 3))
        assertEquals(0, DisambiguationPolicy.parseReplyIndex("वन", 3))
        assertEquals(0, DisambiguationPolicy.parseReplyIndex("1", 3))
        assertEquals(0, DisambiguationPolicy.parseReplyIndex("पहला", 3))
        assertEquals(1, DisambiguationPolicy.parseReplyIndex("दूसरा", 3))
        // Prefix like "एक मिनट रुको" MUST NOT hijack disambiguation
        assertNull(DisambiguationPolicy.parseReplyIndex("एक मिनट रुको", 3))
        // Out of range rejected
        assertNull(DisambiguationPolicy.parseReplyIndex("पाँच", 2))
    }

    @Test
    fun fail5_7cCloseRefinement_allowsCloseFillers_blocksUnknownPrefix() {
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("बंद कर दो"))
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("कृपया बंद करो"))
        assertTrue(HindiCommandParser.parseSingle("फलाना बंद करो") is VoiceCommand.Unknown)
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("सुन्ना बंद करो"))
    }
}
