package com.aaqib.vaanisetu.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Duplicate rok (CONTRACT §5) — ek bola command, ek hi action. */
class Phase5DuplicateGuardTest {

    @Test
    fun sameTextWithinWindow_isDuplicate() {
        var now = 10_000L
        val guard = DuplicateGuard(clock = { now })
        assertTrue(guard.shouldDeliver("इंस्टाग्राम खोलो"))
        now += 300
        // onResults se wahi natija dobara — roko
        assertFalse(guard.shouldDeliver("इंस्टाग्राम खोलो"))
        now += 300
        assertFalse(guard.shouldDeliver("इंस्टाग्राम खोलो।"))
    }

    @Test
    fun sameTextAfterWindow_isNewCommand() {
        var now = 10_000L
        val guard = DuplicateGuard(clock = { now })
        assertTrue(guard.shouldDeliver("बैक"))
        now += 2500
        // Asli dohraav — bolkar phir bola gaya
        assertTrue(guard.shouldDeliver("बैक"))
    }

    @Test
    fun differentText_alwaysDelivered() {
        var now = 10_000L
        val guard = DuplicateGuard(clock = { now })
        assertTrue(guard.shouldDeliver("बैक"))
        now += 200
        assertTrue(guard.shouldDeliver("होम"))
        now += 200
        assertTrue(guard.shouldDeliver("बैक"))
    }

    @Test
    fun emptyText_neverDelivered() {
        val guard = DuplicateGuard(clock = { 0L })
        assertFalse(guard.shouldDeliver(""))
        assertFalse(guard.shouldDeliver("   "))
    }

    @Test
    fun reset_clearsMemory() {
        var now = 10_000L
        val guard = DuplicateGuard(clock = { now })
        assertTrue(guard.shouldDeliver("बैक"))
        guard.reset()
        now += 100
        assertTrue(guard.shouldDeliver("बैक"))
    }
}
