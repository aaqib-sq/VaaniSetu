package com.aaqib.vaanisetu.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** JNI pul — tinyasr C API (Telegram, Apache-2.0). Sirf arm64. */
object TinyAsrNative {
    init {
        System.loadLibrary("vaanisetu_tinyasr")
    }

    external fun loadModel(asrPath: String, vadPath: String): Long
    external fun lastError(): String
    external fun sessionNew(models: Long, lang: String): Long
    external fun sessionPush(session: Long, pcm: FloatArray): String
    external fun sessionFinish(session: Long): String
    external fun sessionFree(session: Long)
    external fun freeModel(models: Long)
}

/**
 * TinyASR Hindi engine (experiment branch).
 *
 * AudioRecord 16kHz mono -> tinyasr session (lang "hi"). Partial pill par,
 * eou (end-of-turn) par final text parser ko, phir naya session — lagataar
 * sunna, bilkul Pipe ki tarah. Model APK assets se filesDir mein copy hota
 * hai (koi download nahi, INTERNET permission nahi).
 */
class TinyAsrEngine(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onErrorText: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null
    @Volatile private var audioRecord: AudioRecord? = null

    fun isRunning(): Boolean = running.get()

    fun start() {
        if (running.get()) return
        running.set(true)
        thread = Thread({ runLoop() }, "tinyasr-engine").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running.set(false)
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
    }

    private fun post(block: () -> Unit) = mainHandler.post(block)

    private fun modelFile(assetName: String): File {
        // Assets mein .gz rakha hai (APK chhota), pehli baar kholkar filesDir mein.
        val out = File(context.filesDir, assetName)
        if (!out.exists() || out.length() == 0L) {
            val tmp = File(context.filesDir, "$assetName.tmp")
            context.assets.open("$assetName.gzdata").use { raw ->
                java.util.zip.GZIPInputStream(raw).use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                }
            }
            tmp.renameTo(out)
        }
        return out
    }

    @SuppressLint("MissingPermission")
    private fun runLoop() {
        var models = 0L
        var session = 0L
        try {
            val asr = modelFile("hi-mr-ur.tzf")
            val vad = modelFile("silero_vad.onnx")
            models = TinyAsrNative.loadModel(asr.absolutePath, vad.absolutePath)
            if (models == 0L) {
                post { onErrorText("TinyASR model load fail: " + TinyAsrNative.lastError()) }
                return
            }
            session = TinyAsrNative.sessionNew(models, "hi")
            if (session == 0L) {
                post { onErrorText("TinyASR session fail: " + TinyAsrNative.lastError()) }
                return
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, CHUNK_SAMPLES * 2 * 4)
            )
            audioRecord = record
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                post { onErrorText("TinyASR: mic shuru nahi hua") }
                return
            }
            record.startRecording()
            post { onListeningChanged(true) }

            val committed = StringBuilder()
            val shorts = ShortArray(CHUNK_SAMPLES)
            while (running.get()) {
                val read = record.read(shorts, 0, shorts.size)
                if (read <= 0) {
                    if (!running.get()) break
                    continue
                }
                val floats = FloatArray(read) { shorts[it] / 32768f }
                val json = TinyAsrNative.sessionPush(session, floats)
                val (partial, finalText, endOfTurn) = parseEvents(json, committed)
                if (partial != null) post { onPartialText(partial) }
                if (endOfTurn) {
                    val finishJson = TinyAsrNative.sessionFinish(session)
                    val (_, finishFinal, _) = parseEvents(finishJson, committed)
                    val text = (finishFinal ?: finalText ?: committed.toString()).trim()
                    committed.setLength(0)
                    TinyAsrNative.sessionFree(session)
                    session = TinyAsrNative.sessionNew(models, "hi")
                    if (session == 0L) {
                        post { onErrorText("TinyASR session fail: " + TinyAsrNative.lastError()) }
                        return
                    }
                    if (text.isNotEmpty()) post { onFinalText(text) }
                }
            }
            try {
                record.stop()
            } catch (_: Exception) {
            }
            record.release()
        } catch (e: Exception) {
            post { onErrorText("TinyASR galti: ${e.message}") }
        } finally {
            if (session != 0L) TinyAsrNative.sessionFree(session)
            if (models != 0L) TinyAsrNative.freeModel(models)
            audioRecord = null
            running.set(false)
            post { onListeningChanged(false) }
        }
    }

    /**
     * Events JSON: commit (final shabd), partial (open+tail), eou.
     * Returns (partialText?, finalText?, endOfTurn).
     */
    private fun parseEvents(
        json: String,
        committed: StringBuilder
    ): Triple<String?, String?, Boolean> {
        var partial: String? = null
        var endOfTurn = false
        try {
            val events = JSONArray(json)
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                when (ev.optString("type")) {
                    "commit" -> {
                        val words = ev.optJSONArray("words")
                        if (words != null) {
                            for (w in 0 until words.length()) {
                                val t = words.optJSONObject(w)?.optString("text").orEmpty()
                                if (t.isNotEmpty()) {
                                    if (committed.isNotEmpty() &&
                                        !committed.endsWith(" ") && !committed.endsWith("\n")
                                    ) committed.append(' ')
                                    committed.append(t)
                                }
                            }
                        }
                    }
                    "partial" -> {
                        val sb = StringBuilder(committed)
                        for (key in listOf("open", "tail")) {
                            val words = ev.optJSONArray(key) ?: continue
                            for (w in 0 until words.length()) {
                                val t = words.optJSONObject(w)?.optString("text").orEmpty()
                                if (t.isNotEmpty()) {
                                    if (sb.isNotEmpty() && !sb.endsWith(" ")) sb.append(' ')
                                    sb.append(t)
                                }
                            }
                        }
                        partial = sb.toString().trim()
                    }
                    "eou" -> {
                        if (ev.optDouble("p", 0.0) > 0.5) endOfTurn = true
                    }
                }
            }
        } catch (_: Exception) {
            // kharab JSON par chup — agla chunk sahi aayega
        }
        val finalText = committed.toString().trim().ifEmpty { null }
        return Triple(partial, finalText, endOfTurn)
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SAMPLES = 5120 // 320ms
    }
}
