package com.aaqib.vaanisetu.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.concurrent.Executors

data class OfflinePackStatus(
    val isOnDeviceAvailable: Boolean,
    val isHindiInstalled: Boolean,
    val isHindiSupported: Boolean,
    val isHindiPending: Boolean,
    val summaryHindi: String
)

object OfflinePackChecker {

    private fun buildHindiIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        }
    }

    fun check(context: Context, onResult: (OfflinePackStatus) -> Unit) {
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && onDeviceAvailable) {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer.checkRecognitionSupport(
                buildHindiIntent(),
                Executors.newSingleThreadExecutor(),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        val installed = recognitionSupport.installedOnDeviceLanguages
                        val pending = recognitionSupport.pendingOnDeviceLanguages
                        val supported = recognitionSupport.supportedOnDeviceLanguages

                        val isInstalled = installed.any {
                            it.equals("hi-IN", ignoreCase = true) || it.equals("hi", ignoreCase = true)
                        }
                        val isPending = pending.any {
                            it.equals("hi-IN", ignoreCase = true) || it.equals("hi", ignoreCase = true)
                        }
                        val isSupported = supported.any {
                            it.equals("hi-IN", ignoreCase = true) || it.equals("hi", ignoreCase = true)
                        }

                        val summary = buildString {
                            append("ऑन-डिवाइस इंजन: सक्षम\n")
                            append("हिंदी (hi-IN) स्थिति: ")
                            when {
                                isInstalled -> append("इंस्टॉल है (ऑफलाइन तैयार)")
                                isPending -> append("डाउनलोड हो रहा है...")
                                isSupported -> append("सपोर्टेड है, पर इंस्टॉल नहीं है (नीचे बटन से डाउनलोड करें)")
                                else -> append("ऑन-डिवाइस लिस्ट में hi-IN नहीं मिला")
                            }
                            append("\nइंस्टॉल्ड भाषाएं: ${if (installed.isEmpty()) "कोई नहीं" else installed.joinToString(", ")}")
                            append("\nसपोर्टेड भाषाएं: ${if (supported.isEmpty()) "कोई नहीं" else supported.take(8).joinToString(", ")}")
                        }

                        // destroy() hamesha Main Thread par — callback
                        // background executor par chal raha hai.
                        Handler(Looper.getMainLooper()).post { recognizer.destroy() }
                        onResult(
                            OfflinePackStatus(
                                isOnDeviceAvailable = true,
                                isHindiInstalled = isInstalled,
                                isHindiSupported = isSupported,
                                isHindiPending = isPending,
                                summaryHindi = summary
                            )
                        )
                    }

                    override fun onError(error: Int) {
                        Handler(Looper.getMainLooper()).post { recognizer.destroy() }
                        onResult(
                            OfflinePackStatus(
                                isOnDeviceAvailable = true,
                                isHindiInstalled = false,
                                isHindiSupported = false,
                                isHindiPending = false,
                                summaryHindi = "ऑन-डिवाइस इंजन सक्षम है, लेकिन सपोर्ट जांच में कोड $error मिला।"
                            )
                        )
                    }
                }
            )
            return
        }

        val recognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        onResult(
            OfflinePackStatus(
                isOnDeviceAvailable = onDeviceAvailable,
                isHindiInstalled = false,
                isHindiSupported = recognitionAvailable,
                isHindiPending = false,
                summaryHindi = if (recognitionAvailable) {
                    "स्टैंडर्ड स्पीच सर्विस उपलब्ध (Android 13 से पहले या On-Device API अनुपलब्ध)"
                } else {
                    "इस फोन में Speech Recognition सेवा उपलब्ध नहीं मिली।"
                }
            )
        )
    }

    fun triggerHindiDownloadOrOpenSettings(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer.triggerModelDownload(buildHindiIntent())
            return "ऑन-डिवाइस हिंदी मॉडल डाउनलोड शुरू किया गया है (इंटरनेट चालू रखें और कुछ सेकंड बाद जांचें)।"
        }

        val fallback = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (fallback.resolveActivity(context.packageManager) != null) {
            context.startActivity(fallback)
        }
        return "वॉइस सेटिंग्स खोली गई हैं।"
    }
}
