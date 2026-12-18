package com.aaqib.vaanisetu.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Error-10 throttling cooldown — 18 Dec F54 log. */
class Phase5ThrottlePolicyTest {

    @Test
    fun cooldownGrowsAndExpires() {
        var now = 100_000L
        val policy = ThrottlePolicy(clock = { now })
        assertFalse(policy.isCoolingDown())
        assertEquals(30L, policy.onThrottled())
        assertTrue(policy.isCoolingDown())
        now += 10_000
        assertEquals(20L, policy.remainingSeconds())
        now += 20_000
        assertFalse(policy.isCoolingDown())
        // Lagatar doosri baar — lamba cooldown
        assertEquals(60L, policy.onThrottled())
        now += 60_000
        assertEquals(120L, policy.onThrottled())
    }

    @Test
    fun successResets() {
        var now = 100_000L
        val policy = ThrottlePolicy(clock = { now })
        policy.onThrottled()
        policy.onSuccess()
        assertFalse(policy.isCoolingDown())
        assertEquals(30L, policy.onThrottled())
    }
}
