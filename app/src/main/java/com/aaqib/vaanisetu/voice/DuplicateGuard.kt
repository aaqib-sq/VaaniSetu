package com.aaqib.vaanisetu.voice

/**
 * Duplicate rok (CONTRACT §5) — ek bola command, ek hi action.
 *
 * Segmented/Pipe mode mein wahi natija do baar aa sakta hai:
 * onSegmentResults se, phir session ke aakhir mein onResults se.
 * Wahi text chhoti khidki (1200ms) ke andar dobara aaye to duplicate
 * samajhkar rok do. Asli dohraav (bolkar phir bolna) isse dheema
 * hota hai — recognizer ka chakkar hi ~0.5s se zyada leta hai.
 * "डबल बैक" ab ek command hai, isliye tez dohraav ki zaroorat bhi nahi.
 */
class DuplicateGuard(
    private val windowMs: Long = 1200L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var lastText: String = ""
    private var lastAtMs: Long = Long.MIN_VALUE

    /** Text ko tulna ke ek roop mein lao. */
    fun normalize(text: String): String =
        text.trim().lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('.', '।', '!', '?', ',')

    /**
     * True = ye natija chalao; false = duplicate hai, roko.
     * Chalane par yaad taaza ho jati hai.
     */
    fun shouldDeliver(text: String): Boolean {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return false
        val now = clock()
        val isDuplicate = normalized == lastText && now - lastAtMs < windowMs
        if (!isDuplicate) {
            lastText = normalized
            lastAtMs = now
        }
        return !isDuplicate
    }

    /** Session band hone par yaad saaf karo. */
    fun reset() {
        lastText = ""
        lastAtMs = Long.MIN_VALUE
    }
}
