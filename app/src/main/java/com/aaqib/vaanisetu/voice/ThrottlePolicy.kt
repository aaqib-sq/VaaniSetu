package com.aaqib.vaanisetu.voice

/**
 * Recognizer throttling (error 10, ERROR_TOO_MANY_REQUESTS) — Google ka
 * speech service zyada tez requests par kuch der ke liye rok laga deta
 * hai. Turant dobara start karne se rok aur lambi hoti hai, isliye
 * cooldown: pehli baar 30s, lagatar doosri baar 60s, teesri baar 120s.
 * Safal natije par gintee saaf.
 */
class ThrottlePolicy(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var consecutiveThrottles = 0
    private var cooldownUntilMs: Long = 0L

    /** Error 10 aaya — cooldown lagao, kitne second rukna hai wo lautao. */
    fun onThrottled(): Long {
        consecutiveThrottles++
        val waitMs = when (consecutiveThrottles) {
            1 -> 30_000L
            2 -> 60_000L
            else -> 120_000L
        }
        cooldownUntilMs = clock() + waitMs
        return waitMs / 1000
    }

    /** Abhi cooldown chal raha hai to bache hue second, warna 0. */
    fun remainingSeconds(): Long {
        val remaining = cooldownUntilMs - clock()
        return if (remaining > 0) (remaining + 999) / 1000 else 0L
    }

    fun isCoolingDown(): Boolean = remainingSeconds() > 0

    /** Safal natija mila — gintee aur cooldown saaf. */
    fun onSuccess() {
        consecutiveThrottles = 0
        cooldownUntilMs = 0L
    }
}
