package com.aaqib.vaanisetu.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.debug.TimingTrace
import com.aaqib.vaanisetu.ui.UiLanguage
import java.util.concurrent.atomic.AtomicBoolean

/**
 * VaaniSetu Speech Engine — Voice Access style Continuous Audio Pipe (API 33+).
 *
 * On Android 13+ (API 33+), opens ONE continuous AudioRecord -> ParcelFileDescriptor
 * pipe (EXTRA_AUDIO_SOURCE + EXTRA_SEGMENTED_SESSION) so the mic opens ONCE and
 * stays open across pauses without repeated start/stop beeps. Commands arrive via
 * onSegmentResults() while the session stays active.
 *
 * Automatically falls back to standard single-shot SpeechRecognizer on older Android
 * or if a specific RecognitionService does not support segmented audio pipes.
 */
object SpeechErrorPolicy {
    fun shouldSuppressClientError(error: Int, stoppingIntentionally: Boolean): Boolean {
        return stoppingIntentionally && error == SpeechRecognizer.ERROR_CLIENT
    }
}

class HindiSpeechEngine(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onStatusText: (String) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalResults: (List<String>, TimingTrace?) -> Unit,
    private val onErrorText: (String) -> Unit,
    private val onErrorCode: ((Int) -> Unit)? = null,
    private val onShouldRecover: (() -> Boolean)? = null,
    private val onPipeReadError: ((Int) -> Unit)? = null,
    private val onZeroAudioStreak: (() -> Unit)? = null,
    private val onSegmentedSessionEnded: (() -> Unit)? = null
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tinyAsr: TinyAsrEngine? = null
    private var isListening = false
    private var usingOnDevice = false

    var tempOfflineFallback: Boolean = false
        private set

    private var currentResolvedMode: ResolvedSpeechMode = ResolvedSpeechMode.ON_DEVICE

    // Segmented continuous pipe state (API 33+)
    private var segmentedSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    private var segmentedSessionActive = false
    private var gotAnySegmentInSession = false
    private var gotAnySegmentEver = false
    private val pipeRunning = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    private var pipeReadFd: ParcelFileDescriptor? = null
    private var pipeWriteFd: ParcelFileDescriptor? = null

    private var recoverRetryCount = 0
    @Volatile private var stoppingIntentionally = false
    private var pendingRetryRunnable: Runnable? = null
    private val opRing = ArrayDeque<String>(6)

    // Timing log: bolna khatm (onEndOfSpeech) se final natije tak ka samay.
    // Final natije ke saath service ko de diya jata hai; error par saaf ho
    // jata hai taaki purana samay agle command mein na ghus jaye.
    private var pendingTrace: TimingTrace? = null

    // Duplicate rok (CONTRACT §5): onSegmentResults aur onResults se
    // wahi natija do baar aaye to doosra roko — ek command, ek action.
    private val duplicateGuard = DuplicateGuard()

    /** Final natija guard se guzarkar hi service ko jaye. */
    private fun deliverFinal(matches: List<String>) {
        val first = matches.firstOrNull().orEmpty()
        if (!duplicateGuard.shouldDeliver(first)) {
            traceOp("duplicate-dropped")
            pendingTrace = null
            return
        }
        onFinalResults(matches, traceForFinalResult())
    }

    private fun traceForFinalResult(): TimingTrace {
        val trace = pendingTrace ?: TimingTrace().also { pendingTrace = it }
        trace.mark(TimingTrace.Stage.FINAL_RESULT)
        pendingTrace = null
        return trace
    }

    private fun traceOp(op: String) {
        synchronized(opRing) {
            if (opRing.size >= 5) opRing.removeFirst()
            opRing.addLast("${System.currentTimeMillis() % 100000}:$op")
        }
    }

    fun recentOpsSummary(): String = synchronized(opRing) { opRing.joinToString(" -> ") }

    fun activateTempOfflineFallback() {
        tempOfflineFallback = true
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
    }

    fun resetTempOfflineFallback() {
        tempOfflineFallback = false
    }

    fun activeRecognizerSummary(): String {
        return try {
            val engineId = SpeechEngineConfig.getEngineId(context)
            if (engineId == SpeechEngineConfig.ENGINE_TINYASR) return "tinyasr-hindi|on_device"
            val base = if (engineId.startsWith("component:")) {
                val pkg = ComponentName.unflattenFromString(engineId.removePrefix("component:"))?.packageName ?: engineId
                val ver = try { context.packageManager.getPackageInfo(pkg, 0).versionName ?: "?" } catch (_: Exception) { "?" }
                "$pkg:$ver"
            } else engineId
            val modeTag = when {
                tempOfflineFallback -> "online->offline"
                currentResolvedMode == ResolvedSpeechMode.ONLINE_CLOUD -> "online"
                currentResolvedMode == ResolvedSpeechMode.ON_DEVICE -> "on_device"
                else -> "sys_offline"
            }
            "$base|$modeTag"
        } catch (_: Exception) {
            "unknown"
        }
    }

    var lastErrorWasSegmented: Boolean = false
        private set
    var lastErrorGotSegment: Boolean = false
        private set
    var lastErrorRetryCount: Int = 0
        private set

    fun isCurrentlyListening(): Boolean = isListening

    fun isUsingSegmentedPipe(): Boolean = segmentedSessionActive && tinyAsr == null

    fun isUsingTinyAsr(): Boolean =
        tinyAsr != null || SpeechEngineConfig.getEngineId(context) == SpeechEngineConfig.ENGINE_TINYASR

    fun startListening() {
        if (SpeechEngineConfig.getEngineId(context) == SpeechEngineConfig.ENGINE_TINYASR) {
            if (tinyAsr?.isRunning() == true) return
            segmentedSessionActive = false
            isListening = true
            val engine = TinyAsrEngine(
                context,
                onListeningChanged = { listening ->
                    isListening = listening
                    onListeningChanged(listening)
                },
                onPartialText = onPartialText,
                onFinalText = { text -> deliverFinal(listOf(text)) },
                onErrorText = { msg ->
                    lastErrorWasSegmented = false
                    lastErrorGotSegment = false
                    onErrorText(msg)
                }
            )
            tinyAsr = engine
            engine.start()
            return
        }
        val canUseOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        if (!canUseOnDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorText(UiLanguage.t(context, "errNoRecognition"))
            return
        }

        // If continuous segmented pipe is already open, do NOT restart or stop it
        // when scheduleContinuousRestart() fires after a command completes.
        if (isListening && segmentedSessionActive) {
            return
        }

        if (isListening) {
            stopListening()
            return
        }

        stoppingIntentionally = false
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
        val engineId = SpeechEngineConfig.getEngineId(context)
        val languageMode = SpeechEngineConfig.getLanguageMode(context)
        val onlineEnabled = VaaniAccessibilityService.isOnlineSpeechEnabled(context)
        val resolvedMode = SpeechModePolicy.resolveMode(onlineEnabled, tempOfflineFallback, canUseOnDevice)
        if (resolvedMode != currentResolvedMode) {
            try { recognizer?.destroy() } catch (_: Exception) {}
            recognizer = null
        }
        currentResolvedMode = resolvedMode
        ensureRecognizer(engineId, resolvedMode)

        val usePipe = segmentedSupported &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            hasMicPermission()

        var audioReadFd: ParcelFileDescriptor? = null
        if (usePipe) {
            audioReadFd = startAudioPipe()
            if (audioReadFd == null) {
                // AudioRecord unavailable — fall back cleanly to single-shot
                segmentedSupported = false
            }
        }

        segmentedSessionActive = audioReadFd != null
        gotAnySegmentInSession = false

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
                        putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                            arrayListOf("hi-IN", "en-IN")
                        )
                        if (resolvedMode == ResolvedSpeechMode.ONLINE_CLOUD) {
                            putExtra(
                                RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                                RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                                arrayListOf("hi-IN", "en-IN")
                            )
                        }
                    }
                }
                else -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                }
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

            if (audioReadFd != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, audioReadFd)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(
                    RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
                putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_AUDIO_SOURCE
                )
            } else {
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L
                )
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L
                )
            }

            if (resolvedMode != ResolvedSpeechMode.ONLINE_CLOUD) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        isListening = true
        onListeningChanged(true)
        onStatusText(UiLanguage.t(context, "listening"))
        traceOp("startListening(seg=$segmentedSessionActive)")
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            closeAudioPipe()
            segmentedSessionActive = false
            isListening = false
            onListeningChanged(false)
            onErrorText(UiLanguage.t(context, "errClient"))
        }
    }

    fun stopListening() {
        tinyAsr?.stop()
        tinyAsr = null
        stoppingIntentionally = true
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
        val wasListening = isListening || segmentedSessionActive
        isListening = false
        segmentedSessionActive = false
        recoverRetryCount = 0
        closeAudioPipe()
        traceOp("stopListening")
        if (wasListening) {
            onListeningChanged(false)
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {}
        }
    }

    fun destroy() {
        tinyAsr?.stop()
        tinyAsr = null
        stoppingIntentionally = true
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
        traceOp("destroy")
        isListening = false
        segmentedSessionActive = false
        closeAudioPipe()
        try {
            recognizer?.destroy()
        } catch (_: Exception) {}
        recognizer = null
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Opens ONE AudioRecord stream -> ParcelFileDescriptor pipe (16kHz 16-bit mono PCM).
     * Returns the read-end ParcelFileDescriptor to pass in EXTRA_AUDIO_SOURCE.
     */
    @SuppressLint("MissingPermission")
    private fun startAudioPipe(): ParcelFileDescriptor? {
        closeAudioPipe()
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null

        val bufSize = (minBuf * 2).coerceAtLeast(4096)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
        } catch (_: Exception) {
            null
        } ?: return null

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            try { recorder.release() } catch (_: Exception) {}
            return null
        }

        val pipe = try {
            ParcelFileDescriptor.createPipe()
        } catch (_: Exception) {
            try { recorder.release() } catch (_: Exception) {}
            return null
        }

        val readFd = pipe[0]
        val writeFd = pipe[1]
        audioRecord = recorder
        pipeReadFd = readFd
        pipeWriteFd = writeFd
        pipeRunning.set(true)

        try {
            recorder.startRecording()
        } catch (_: Exception) {
            closeAudioPipe()
            return null
        }

        val silenceTracker = SilenceStreakTracker()
        val thread = Thread({
            val buffer = ByteArray(1024)
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(writeFd).use { out ->
                    while (pipeRunning.get()) {
                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            if (silenceTracker.onBuffer(buffer, read)) {
                                mainHandler.post { onZeroAudioStreak?.invoke() }
                            }
                            out.write(buffer, 0, read)
                        } else if (read < 0) {
                            mainHandler.post { onPipeReadError?.invoke(read) }
                            break
                        }
                    }
                }
            } catch (_: Exception) {
                // Pipe closed normally when stopListening() is called
            }
        }, "VaaniAudioPipe").apply {
            isDaemon = true
            start()
        }
        audioThread = thread
        return readFd
    }

    private fun closeAudioPipe() {
        pipeRunning.set(false)
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        try { pipeWriteFd?.close() } catch (_: Exception) {}
        pipeWriteFd = null
        try { pipeReadFd?.close() } catch (_: Exception) {}
        pipeReadFd = null
        audioThread = null
    }

    private fun ensureRecognizer(engineId: String, mode: ResolvedSpeechMode) {
        if (recognizer != null) return
        recognizer = when {
            mode == ResolvedSpeechMode.ONLINE_CLOUD -> {
                usingOnDevice = false
                if (engineId.startsWith("component:") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val component = ComponentName.unflattenFromString(engineId.removePrefix("component:"))
                    try {
                        if (component != null) SpeechRecognizer.createSpeechRecognizer(context, component)
                        else SpeechRecognizer.createSpeechRecognizer(context)
                    } catch (_: Exception) {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            }
            mode == ResolvedSpeechMode.ON_DEVICE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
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
                } catch (_: Exception) {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            }
            else -> {
                usingOnDevice = false
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onStatusText(UiLanguage.t(context, "listening"))
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    // Timing: bolna khatm hua — yahin se deri naapna shuru.
                    if (pendingTrace == null) {
                        pendingTrace = TimingTrace().also {
                            it.mark(TimingTrace.Stage.SPEECH_END)
                        }
                    }
                    // In segmented pipe mode, session stays open for the next command.
                    if (!segmentedSessionActive) {
                        isListening = false
                        onListeningChanged(false)
                    }
                }

                override fun onError(error: Int) {
                    traceOp("onError($error)")
                    // Adhoora timing trace agle command mein na jaye.
                    pendingTrace = null
                    if (SpeechErrorPolicy.shouldSuppressClientError(error, stoppingIntentionally)) {
                        closeAudioPipe()
                        segmentedSessionActive = false
                        isListening = false
                        onListeningChanged(false)
                        return
                    }
                    val wasSegmented = segmentedSessionActive
                    lastErrorWasSegmented = wasSegmented
                    lastErrorGotSegment = gotAnySegmentInSession
                    lastErrorRetryCount = recoverRetryCount
                    closeAudioPipe()
                    segmentedSessionActive = false
                    isListening = false
                    onListeningChanged(false)

                    // If segmented pipe wasn't accepted by this engine before delivering
                    // any segment, fall back seamlessly to standard mode once.
                    // Bug fix (20 Dec): pipe pehle kabhi chala ho to ek
                    // error par hamesha ke liye SingleShot nahi — sirf
                    // tab downgrade jab pipe kabhi chala hi na ho.
                    if (wasSegmented && !gotAnySegmentInSession && !gotAnySegmentEver &&
                        (error == SpeechRecognizer.ERROR_AUDIO ||
                            error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_SERVER ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
                    ) {
                        segmentedSupported = false
                        try { recognizer?.destroy() } catch (_: Exception) {}
                        recognizer = null
                        mainHandler.postDelayed({
                            if (onShouldRecover?.invoke() == true) {
                                startListening()
                            }
                        }, 200)
                        return
                    }

                    val message = mapErrorToHindi(error)
                    onErrorCode?.invoke(error)
                    onErrorText(message)

                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    ) {
                        if (recoverRetryCount < 2) {
                            recoverRetryCount++
                            try { recognizer?.destroy() } catch (_: Exception) {}
                            recognizer = null
                            val r = Runnable {
                                if (!stoppingIntentionally && onShouldRecover?.invoke() == true) {
                                    startListening()
                                }
                            }
                            pendingRetryRunnable = r
                            mainHandler.postDelayed(r, 350)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    traceOp("onResults")
                    // Standard single-shot completion (or fallback if engine ignored segmented flag)
                    closeAudioPipe()
                    segmentedSessionActive = false
                    isListening = false
                    recoverRetryCount = 0
                    onListeningChanged(false)
                    val matches = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    ) ?: arrayListOf()
                    if (matches.isEmpty()) {
                        pendingTrace = null
                        onErrorText(UiLanguage.t(context, "errNoMatch"))
                    } else {
                        deliverFinal(matches)
                    }
                }

                override fun onSegmentResults(segmentResults: Bundle) {
                    traceOp("onSegment")
                    // Continuous pipe mode: deliver command while keeping mic pipe OPEN!
                    gotAnySegmentInSession = true
                    gotAnySegmentEver = true
                    recoverRetryCount = 0
                    val matches = segmentResults.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    ) ?: arrayListOf()
                    if (matches.isNotEmpty()) {
                        deliverFinal(matches)
                    }
                }

                override fun onEndOfSegmentedSession() {
                    closeAudioPipe()
                    segmentedSessionActive = false
                    isListening = false
                    onListeningChanged(false)
                    if (!stoppingIntentionally) {
                        onSegmentedSessionEnded?.invoke()
                    }
                }

                // Partial par kabhi action nahi (CONTRACT §5) — sirf
                // dikhawa aur taiyari (service app-list cache garam karti hai).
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

    companion object {
        private const val SAMPLE_RATE = 16000
    }
}
