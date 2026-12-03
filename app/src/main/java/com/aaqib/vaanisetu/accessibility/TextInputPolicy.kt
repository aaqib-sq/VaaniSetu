package com.aaqib.vaanisetu.accessibility

data class TextFieldSnapshot(
    val text: String?,
    val hintText: String?,
    val contentDescription: String? = null,
    val isShowingHintText: Boolean = false,
    val selectionStart: Int = -1,
    val isPassword: Boolean = false,
    val packageName: String = ""
)

object TextInputPolicy {

    /**
     * Resolves real user-entered text in an input field, filtering out placeholder hints:
     * 1. Authoritative API 26+ flag: isShowingHintText == true -> "".
     * 2. Dual check (Compose/Flutter/WebView): text == hintText AND selectionStart <= 0 -> "".
     *    (If selectionStart > 0, user actually typed text matching hint — preserve it!)
     * 3. Third leg: text == contentDescription AND selectionStart <= 0 -> "".
     */
    fun resolveExistingText(snapshot: TextFieldSnapshot): String {
        if (snapshot.isShowingHintText) return ""
        val raw = snapshot.text ?: return ""
        if (raw.isEmpty()) return ""
        if (!snapshot.hintText.isNullOrEmpty() && raw == snapshot.hintText && snapshot.selectionStart <= 0) {
            return ""
        }
        if (!snapshot.contentDescription.isNullOrEmpty() && raw == snapshot.contentDescription && snapshot.selectionStart <= 0) {
            return ""
        }
        // F54-proven WhatsApp custom chat box: hintText=null, isShowingHintText=false, sel=-1, txt="Message".
        // Accepted edge: an unfocused draft literally equal to "Message" inside WhatsApp is treated as placeholder.
        val pkg = snapshot.packageName.lowercase()
        if ((pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b") &&
            snapshot.hintText.isNullOrEmpty() &&
            snapshot.selectionStart == -1 &&
            raw.trim().equals("message", ignoreCase = true)
        ) {
            return ""
        }
        return raw
    }

    /**
     * Computes combined text with cursor-append (selectionStart < 0 appends at end).
     */
    fun computeCombinedText(existing: String, insertion: String, selectionStart: Int): String {
        if (existing.isEmpty()) return insertion
        val insertAt = if (selectionStart >= 0) selectionStart.coerceIn(0, existing.length) else existing.length
        return StringBuilder(existing).insert(insertAt, insertion).toString()
    }

    /**
     * Safe retry text computation: if fresh re-read returned empty even though initialExisting
     * was non-empty, never wipe initialExisting.
     */
    fun computeRetryText(
        initialExisting: String,
        freshResolvedAfter: String,
        insertion: String,
        freshSelectionStart: Int
    ): String {
        val base = if (freshResolvedAfter.isEmpty() && initialExisting.isNotEmpty()) {
            initialExisting
        } else {
            freshResolvedAfter
        }
        return computeCombinedText(base, insertion, freshSelectionStart)
    }

    /**
     * Case-insensitive, whitespace-trimmed check for auto-capitalization / trailing-space tolerance.
     */
    fun didTextLand(afterText: String, expectedInserted: String): Boolean {
        val expected = expectedInserted.trim()
        if (expected.isEmpty()) return true
        return afterText.trim().contains(expected, ignoreCase = true)
    }
}
