package com.aaqib.vaanisetu.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

/** Audit fix 3 (Claude, 20 Dec) — hint asli text nahi bane. */
class Phase5HintEditTest {

    @Test
    fun hintText_resolvesEmpty() {
        // YouTube khaali search box: hint dikh raha hai
        val snap = TextFieldSnapshot(
            text = "Search YouTube",
            hintText = "Search YouTube",
            isShowingHintText = true,
            selectionStart = 0
        )
        assertEquals("", TextInputPolicy.resolveExistingText(snap))
        // Flag na mile tab bhi text == hint + cursor shuru = khaali
        assertEquals(
            "",
            TextInputPolicy.resolveExistingText(snap.copy(isShowingHintText = false))
        )
    }

    @Test
    fun realText_kept() {
        val snap = TextFieldSnapshot(
            text = "नमस्ते दुनिया",
            hintText = "Search",
            isShowingHintText = false,
            selectionStart = 5
        )
        assertEquals("नमस्ते दुनिया", TextInputPolicy.resolveExistingText(snap))
    }
}
