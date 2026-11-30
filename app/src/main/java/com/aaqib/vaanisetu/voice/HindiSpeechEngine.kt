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
import com.aaqib.vaanisetu.ui.UiLanguage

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
            onErrorText(UiLanguage.t(context, "errNoRecognition"))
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
                        onErrorText(UiLanguage.t(context, "errNoMatch"))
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
            SpeechRecognizer.ERROR_AUDIO -> UiLanguage.t(context, "errAudio")
            SpeechRecognizer.ERROR_CLIENT -> UiLanguage.t(context, "errClient")
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> UiLanguage.t(context, "errPermission")
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> UiLanguage.t(context, "errOffline")
            SpeechRecognizer.ERROR_NO_MATCH -> UiLanguage.t(context, "errNoMatch")
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> UiLanguage.t(context, "errBusy")
            SpeechRecognizer.ERROR_SERVER -> UiLanguage.t(context, "errServer")
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> UiLanguage.t(context, "errTimeout")
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> UiLanguage.t(context, "errDisconnected")
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> UiLanguage.t(context, "errLangUnsupported")
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> UiLanguage.t(context, "errLangUnavailable")
            else -> String.format(UiLanguage.t(context, "errGeneric"), error)
        }
    }
}
