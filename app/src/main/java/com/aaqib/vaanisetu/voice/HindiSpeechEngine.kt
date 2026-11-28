package com.aaqib.vaanisetu.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class HindiSpeechEngine(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onStatusText: (String) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalResults: (List<String>) -> Unit,
    private val onErrorText: (String) -> Unit,
    private val onErrorCode: ((Int) -> Unit)? = null,
    private val onShouldRecover: (() -> Boolean)? = null
) {

    private var recognizer: SpeechRecognizer? = null
    private var isListening = false
    private var usingOnDevice = false

    /** Ek hi error-episode mein kitni baar recover-retry ho chuka — adhiktam 2. */
    private var recoverRetryCount = 0

    fun isCurrentlyListening(): Boolean = isListening

    fun startListening() {
        val canUseOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        if (!canUseOnDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorText("फोन में Speech Recognition उपलब्ध नहीं है।")
            return
        }

        if (isListening) {
            stopListening()
            return
        }

        val engineId = SpeechEngineConfig.getEngineId(context)
        val languageMode = SpeechEngineConfig.getLanguageMode(context)
        ensureRecognizer(engineId)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            when (languageMode) {
                SpeechEngineConfig.LANG_ENGLISH -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                }
                SpeechEngineConfig.LANG_BILINGUAL -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        putExtra(
                            RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true
                        )
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                            arrayListOf("hi-IN", "en-IN")
                        )
                    }
                }
                else -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                }
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Voice Access jaisi tez response — bolna khatm hote hi
            // ~0.5 second mein result, 1.5 second ki deri khatm.
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 550L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 450L
            )
            if (!usingOnDevice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        isListening = true
        onListeningChanged(true)
        onStatusText(
            if (usingOnDevice) {
                "स्थिति: On-Device इंजन सुन रहा है... बोलें"
            } else {
                "स्थिति: ${SpeechEngineConfig.engineLabel(context, engineId)} सुन रहा है... बोलें"
            }
        )
        recognizer?.startListening(intent)
    }

    fun stopListening() {
        if (isListening) {
            isListening = false
            recoverRetryCount = 0
            onListeningChanged(false)
            onStatusText("स्थिति: प्रोसेस हो रहा है...")
            recognizer?.stopListening()
        }
    }

    fun destroy() {
        isListening = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun ensureRecognizer(engineId: String) {
        if (recognizer != null) return
        val canUseOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        recognizer = when {
            engineId == SpeechEngineConfig.ENGINE_ON_DEVICE && canUseOnDevice -> {
                usingOnDevice = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            }
            engineId.startsWith("component:") &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                usingOnDevice = false
                val component = ComponentName.unflattenFromString(
                    engineId.removePrefix("component:")
                )
                try {
                    if (component != null) {
                        SpeechRecognizer.createSpeechRecognizer(context, component)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }
                } catch (e: Exception) {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            }
            else -> {
                // "system_default" ya on-device na milne par fallback.
                usingOnDevice = false
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onStatusText("स्थिति: माइक तैयार है, बोलिए...")
                }

                override fun onBeginningOfSpeech() {
                    onStatusText("स्थिति: आवाज़ मिल रही है...")
                }

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isListening = false
                    onListeningChanged(false)
                    onStatusText("स्थिति: आवाज़ समाप्त, पहचान जारी...")
                }

                override fun onError(error: Int) {
                    isListening = false
                    onListeningChanged(false)
                    val message = mapErrorToHindi(error)
                    onStatusText("स्थिति: त्रुटि (कोड $error)")
                    onErrorCode?.invoke(error)
                    onErrorText(message)
                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    ) {
                        // Auto-recover: purana recognizer khatm karke naya
                        // banao, 350ms baad retry karo — adhiktam 2 baar.
                        if (recoverRetryCount < 2) {
                            recoverRetryCount++
                            recognizer?.destroy()
                            recognizer = null
                            Handler(Looper.getMainLooper()).postDelayed({
                                if (onShouldRecover?.invoke() == true) {
                                    startListening()
                                }
                            }, 350)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    recoverRetryCount = 0
                    onListeningChanged(false)
                    val matches = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    ) ?: arrayListOf()
                    if (matches.isEmpty()) {
                        onStatusText("स्थिति: कोई शब्द नहीं मिला")
                        onErrorText("कोई आवाज़ समझ नहीं आई, फिर से प्रयास करें।")
                    } else {
                        onStatusText("स्थिति: पूर्ण")
                        onFinalResults(matches)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun mapErrorToHindi(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "ऑडियो रिकॉर्ड करने में समस्या आई।"
            SpeechRecognizer.ERROR_CLIENT -> "क्लाइंट स्तर पर त्रुटि हुई।"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "माइक (RECORD_AUDIO) की अनुमति आवश्यक है।"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ऑफलाइन पैक नहीं मिला या नेटवर्क त्रुटि हुई।"
            SpeechRecognizer.ERROR_NO_MATCH -> "कोई आवाज़ समझ नहीं आई, थोड़ा साफ और पास से बोलें।"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "स्पीच इंजन व्यस्त है, एक सेकंड बाद प्रयास करें।"
            SpeechRecognizer.ERROR_SERVER -> "स्पीच सर्विस से त्रुटि मिली।"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ सुनाई नहीं दी।"
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "सर्वर से कनेक्शन टूट गया है, फिर से प्रयास कर रहा हूँ।"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "इस डिवाइस के On-Device इंजन में हिंदी (hi-IN) समर्थित नहीं है।"
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "ऑन-डिवाइस हिंदी पैक डाउनलोड नहीं है। ऊपर 'डाउनलोड / जांचें' बटन दबाएं।"
            else -> "अज्ञात त्रुटि (कोड: $error)"
        }
    }
}
