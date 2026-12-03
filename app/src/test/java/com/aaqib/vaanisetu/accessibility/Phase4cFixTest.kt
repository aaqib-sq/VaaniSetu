package com.aaqib.vaanisetu.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Phase4cFixTest {

    @Test
    fun fail1_whatsappProvenPlaceholder_clearedWhenUnfocused_draftPreserved() {
        val waPlaceholder = TextFieldSnapshot(
            text = "Message",
            hintText = null,
            isShowingHintText = false,
            selectionStart = -1,
            packageName = "com.whatsapp"
        )
        assertEquals("", TextInputPolicy.resolveExistingText(waPlaceholder))

        val waRealDraft = TextFieldSnapshot(
            text = "Message me later",
            hintText = null,
            isShowingHintText = false,
            selectionStart = -1,
            packageName = "com.whatsapp"
        )
        assertEquals("Message me later", TextInputPolicy.resolveExistingText(waRealDraft))

        // Unrelated app with "Message" draft is NOT touched
        val otherAppDraft = TextFieldSnapshot(
            text = "Message",
            hintText = null,
            isShowingHintText = false,
            selectionStart = -1,
            packageName = "com.samsung.android.app.notes"
        )
        assertEquals("Message", TextInputPolicy.resolveExistingText(otherAppDraft))
    }

    @Test
    fun fail3_fail4_unifiedReplyParser_handlesNaturalSuffixesAndRomanAndOutOfRange() {
        assertEquals(1, DisambiguationPolicy.parseReplyIndex("दो पर दबाव", 2))
        assertEquals(1, DisambiguationPolicy.parseReplyIndex("दो को दबाओ", 2))
        assertEquals(3, DisambiguationPolicy.parseNumberOrReply("तीन वाला दबाओ"))
        assertEquals(0, DisambiguationPolicy.parseReplyIndex("ek", 2))
        assertEquals(1, DisambiguationPolicy.parseReplyIndex("do", 2))
        assertEquals(3, DisambiguationPolicy.parseReplyIndex("char", 4))

        // Out-of-range: parseNumberOrReply returns 3 so service keeps 2 badges & warns, NOT 40 badges!
        assertEquals(3, DisambiguationPolicy.parseNumberOrReply("तीन दबाव"))
        assertNull(DisambiguationPolicy.parseReplyIndex("तीन दबाव", 2))

        // Non-reply phrase still rejected
        assertNull(DisambiguationPolicy.parseNumberOrReply("एक मिनट रुको"))
    }
}
