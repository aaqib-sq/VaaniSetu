package com.aaqib.vaanisetu.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimingTraceTest {

    @Test
    fun summary_allStages_showsEachDeltaAndTotal() {
        var now = 1_000L
        val trace = TimingTrace { now }
        trace.mark(TimingTrace.Stage.SPEECH_END)
        now = 1_420L
        trace.mark(TimingTrace.Stage.FINAL_RESULT)
        now = 1_423L
        trace.mark(TimingTrace.Stage.PARSED)
        now = 1_428L
        trace.mark(TimingTrace.Stage.ACTION_START)
        now = 1_548L
        trace.mark(TimingTrace.Stage.ACTION_DONE)
        now = 1_848L
        trace.mark(TimingTrace.Stage.SCREEN_CHANGED)

        assertEquals(
            "eos>final=420ms final>parse=3ms parse>action=5ms " +
                "action=120ms action>screen=300ms total=848ms",
            trace.summary()
        )
    }

    @Test
    fun summary_missingStages_showsDashNeverFakeNumber() {
        var now = 500L
        val trace = TimingTrace { now }
        trace.mark(TimingTrace.Stage.FINAL_RESULT)
        now = 510L
        trace.mark(TimingTrace.Stage.PARSED)
        now = 515L
        trace.mark(TimingTrace.Stage.ACTION_START)
        now = 600L
        trace.mark(TimingTrace.Stage.ACTION_DONE)

        val s = trace.summary()
        assertTrue(s.contains("eos>final=-"))
        assertTrue(s.contains("action>screen=-"))
        // total final>action-done se banta hai jab speech-end nahi mila
        assertTrue(s.contains("total=100ms"))
    }

    @Test
    fun mark_firstMarkWins_duplicateDoesNotOverwrite() {
        var now = 100L
        val trace = TimingTrace { now }
        trace.mark(TimingTrace.Stage.FINAL_RESULT)
        now = 900L
        trace.mark(TimingTrace.Stage.FINAL_RESULT)
        now = 950L
        trace.mark(TimingTrace.Stage.PARSED)

        assertEquals(850L, trace.deltaMs(
            TimingTrace.Stage.FINAL_RESULT, TimingTrace.Stage.PARSED))
    }

    @Test
    fun negative_emptyTrace_summaryIsAllDashes() {
        val trace = TimingTrace { 0L }
        assertFalse(trace.has(TimingTrace.Stage.SPEECH_END))
        assertEquals(
            "eos>final=- final>parse=- parse>action=- action=- action>screen=- total=-",
            trace.summary()
        )
    }
}
