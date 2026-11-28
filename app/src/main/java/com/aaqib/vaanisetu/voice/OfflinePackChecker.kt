package com.aaqib.vaanisetu.voice

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

data class OfflinePackStatus(
    val isRecognitionAvailable: Boolean,
    val isOnDeviceApiAvailable: Boolean,
    val isHindiListed: Boolean,
    val supportedLanguagesCount: Int,
    val summaryHindi: String
)

object OfflinePackChecker {

    fun check(context: Context, onResult: (OfflinePackStatus) -> Unit) {
        val recognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            false
        }

        if (!recognitionAvailable) {
            onResult(
                OfflinePackStatus(
                    isRecognitionAvailable = false,
                    isOnDeviceApiAvailable = onDeviceAvailable,
                    isHindiListed = false,
                    supportedLanguagesCount = 0,
                    summaryHindi = "इस फोन में Speech Recognition सेवा उपलब्ध नहीं मिली।"
                )
            )
            return
        }

        val detailsIntent = Intent(RecognizerIntent.ACTION_GET_LANGUAGE_DETAILS)
        context.sendOrderedBroadcast(
            detailsIntent,
            null,
            object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val extras = getResultExtras(true)
                    val languages = extras?.getStringArrayList(
                        RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES
                    ) ?: arrayListOf()

                    val hasHindi = languages.any { lang ->
                        lang.equals("hi-IN", ignoreCase = true) ||
                            lang.equals("hi", ignoreCase = true)
                    }

                    val summary = buildString {
                        append("स्पीच सर्विस: उपलब्ध\n")
                        append(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "ऑन-डिवाइस (Offline) API: ${if (onDeviceAvailable) "सक्षम" else "उपलब्ध नहीं"}\n"
                            } else {
                                "ऑन-डिवाइस API: Android 12 से पहले का वर्ज़न (Prefer Offline लागू)\n"
                            }
                        )
                        if (languages.isEmpty()) {
                            append("हिंदी पैक (hi-IN): सिस्टम लिस्ट नहीं मिली — नीचे सेटिंग्स से 'Hindi (India)' ऑफलाइन पैक जांच लें।")
                        } else if (hasHindi) {
                            append("हिंदी पैक (hi-IN): समर्थित (${languages.size} भाषाएं मिलीं)")
                        } else {
                            append("हिंदी पैक (hi-IN): लिस्ट में नहीं मिला — नीचे सेटिंग्स से डाउनलोड करें।")
                        }
                    }

                    onResult(
                        OfflinePackStatus(
                            isRecognitionAvailable = true,
                            isOnDeviceApiAvailable = onDeviceAvailable,
                            isHindiListed = hasHindi,
                            supportedLanguagesCount = languages.size,
                            summaryHindi = summary
                        )
                    )
                }
            },
            null,
            Activity.RESULT_OK,
            null,
            null
        )
    }

    fun openOfflineVoiceSettings(context: Context) {
        val candidates = listOf(
            Intent("com.google.android.voicesearch.INSTALL_OFFLINE_SPEECH_RECOGNITION_LANGUAGES"),
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                return
            }
        }
    }
}
