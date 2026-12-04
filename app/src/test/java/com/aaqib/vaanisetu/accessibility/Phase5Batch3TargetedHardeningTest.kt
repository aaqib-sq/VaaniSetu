package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.ScrollDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5Batch3TargetedHardeningTest {

    @Test
    fun numberActionPolicyHandlesTwoStepReplyExpiryAndOutOfRange() {
        val action = PendingNumberAction.Swipe(ScrollDirection.RIGHT)
        val now = 5_000L
        val expires = now + NumberActionPolicy.EXPIRY_MS

        // Valid reply ("4") -> Execute index 3
        val exec = NumberActionPolicy.evaluateReply(action, expires, now + 1000L, "4", 8)
        assertTrue(exec is NumberActionReply.Execute)
        assertEquals(3, (exec as NumberActionReply.Execute).index)
        assertEquals(action, exec.action)

        // Last ("आखिरी") -> Execute last index
        val execLast = NumberActionPolicy.evaluateReply(PendingNumberAction.LongPress, expires, now + 1000L, "आखिरी", 5)
        assertTrue(execLast is NumberActionReply.Execute)
        assertEquals(4, (execLast as NumberActionReply.Execute).index)

        // Out of range ("12" when max is 5)
        val oor = NumberActionPolicy.evaluateReply(action, expires, now + 1000L, "12", 5)
        assertTrue(oor is NumberActionReply.OutOfRange)
        assertEquals(5, (oor as NumberActionReply.OutOfRange).maxIndex)

        // Expired
        val exp = NumberActionPolicy.evaluateReply(action, expires, expires + 1L, "2", 5)
        assertEquals(NumberActionReply.Expired, exp)

        // Non-number command ("नीचे जाओ") -> NotAReply
        val notReply = NumberActionPolicy.evaluateReply(action, expires, now + 1000L, "नीचे जाओ", 5)
        assertEquals(NumberActionReply.NotAReply, notReply)
    }
}
