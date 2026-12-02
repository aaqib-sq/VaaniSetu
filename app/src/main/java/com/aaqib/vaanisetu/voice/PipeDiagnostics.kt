package com.aaqib.vaanisetu.voice

import android.media.AudioManager

/**
 * Tracks consecutive all-zero PCM buffers from AudioRecord.
 * Triggers once per sustained zero-streak (e.g. Android 12+ system Mic Toggle OFF)
 * and resets as soon as any non-zero audio sample arrives.
 */
class SilenceStreakTracker(private val thresholdBuffers: Int = DEFAULT_THRESHOLD_BUFFERS) {

    private var zeroBuffers = 0
    private var alertedThisStreak = false

    fun onBuffer(buffer: ByteArray, length: Int): Boolean {
        if (length <= 0) return false
        var allZero = true
        for (i in 0 until length) {
            if (buffer[i].toInt() != 0) {
                allZero = false
                break
            }
        }
        if (!allZero) {
            zeroBuffers = 0
            alertedThisStreak = false
            return false
        }
        zeroBuffers++
        if (zeroBuffers >= thresholdBuffers && !alertedThisStreak) {
            alertedThisStreak = true
            return true
        }
        return false
    }

    fun reset() {
        zeroBuffers = 0
        alertedThisStreak = false
    }

    companion object {
        // 1024 bytes @ 16kHz 16-bit mono = 32ms/buffer -> 95 buffers ≈ 3.0s
        const val DEFAULT_THRESHOLD_BUFFERS = 95
    }
}

object CallStateHelper {
    fun isCallOrRingtoneMode(mode: Int): Boolean {
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }
}
