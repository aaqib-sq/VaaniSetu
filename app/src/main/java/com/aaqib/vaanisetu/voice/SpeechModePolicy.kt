package com.aaqib.vaanisetu.voice

enum class ResolvedSpeechMode {
    ONLINE_CLOUD,
    ON_DEVICE,
    SYSTEM_OFFLINE
}

/**
 * Pure-Kotlin speech mode & network fallback policy (Phase 5 Batch 4).
 */
object SpeechModePolicy {

    // Android SpeechRecognizer error codes that warrant falling back to offline mode:
    // 1 = ERROR_NETWORK_TIMEOUT, 2 = ERROR_NETWORK, 4 = ERROR_SERVER,
    // 12 = ERROR_LANGUAGE_NOT_SUPPORTED, 13 = ERROR_LANGUAGE_UNAVAILABLE
    private val fallbackErrorCodes = setOf(1, 2, 4, 12, 13)

    fun resolveMode(
        onlineEnabled: Boolean,
        tempOfflineFallback: Boolean,
        canUseOnDevice: Boolean
    ): ResolvedSpeechMode {
        if (onlineEnabled && !tempOfflineFallback) {
            return ResolvedSpeechMode.ONLINE_CLOUD
        }
        return if (canUseOnDevice) {
            ResolvedSpeechMode.ON_DEVICE
        } else {
            ResolvedSpeechMode.SYSTEM_OFFLINE
        }
    }

    fun shouldFallbackToOffline(
        errorCode: Int,
        onlineEnabled: Boolean,
        tempOfflineFallback: Boolean
    ): Boolean {
        if (!onlineEnabled || tempOfflineFallback) return false
        return errorCode in fallbackErrorCodes
    }
}
