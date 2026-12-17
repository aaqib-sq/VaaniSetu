package com.aaqib.vaanisetu.debug

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class DebugLogEntry(
    val timestampMs: Long,
    val audioMode: String,
    val rawTop: String,
    val nBest: List<String>,
    val normalized: String,
    val parsedCommand: String,
    val status: String,
    val detail: String,
    val isPasswordRedacted: Boolean = false,
    val musicActive: Boolean = false,
    val recognizerInfo: String = "",
    val timing: String = ""
)

/**
 * Thread-safe singleton ring-buffer (max 100 entries) for VaaniSetu command diagnostics.
 * - Survives process death when initialized with Context (bounded TSV file in filesDir).
 * - Works purely in-memory in JVM unit tests when init(context) is not called.
 * - Strictly redacts any utterance captured while a password field is focused.
 */
object DebugLogStore {

    const val MAX_ENTRIES = 100
    private const val FILE_NAME = "vaani_debug_log.tsv"
    private const val REDACTED_TEXT = "[REDACTED - PASSWORD FIELD]"

    private val entries = ArrayList<DebugLogEntry>()
    private var logFile: File? = null
    private val ioExecutor = Executors.newSingleThreadExecutor()

    @Synchronized
    fun init(context: Context) {
        if (logFile != null) return
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        logFile = file
        if (file.exists()) {
            loadFromFileLocked(file)
        }
    }

    @Synchronized
    fun record(
        audioMode: String,
        rawTop: String,
        nBest: List<String>,
        normalized: String,
        parsedCommand: String,
        status: String,
        detail: String,
        isPasswordFocused: Boolean = false,
        musicActive: Boolean = false,
        recognizerInfo: String = "",
        timing: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val safeRaw = if (isPasswordFocused) REDACTED_TEXT else rawTop
        val safeNBest = if (isPasswordFocused) listOf(REDACTED_TEXT) else nBest.take(3)
        val safeNorm = if (isPasswordFocused) REDACTED_TEXT else normalized
        val safeCmd = if (isPasswordFocused) REDACTED_TEXT else parsedCommand

        val entry = DebugLogEntry(
            timestampMs = timestampMs,
            audioMode = audioMode,
            rawTop = safeRaw,
            nBest = safeNBest,
            normalized = safeNorm,
            parsedCommand = safeCmd,
            status = status,
            detail = detail,
            isPasswordRedacted = isPasswordFocused,
            musicActive = musicActive,
            recognizerInfo = recognizerInfo,
            timing = timing
        )
        entries.add(entry)
        while (entries.size > MAX_ENTRIES) {
            entries.removeAt(0)
        }
        saveToFileLocked()
    }

    @Synchronized
    fun snapshot(): List<DebugLogEntry> = entries.toList()

    @Synchronized
    fun size(): Int = entries.size

    /**
     * Aakhri entry ki timing badlo — screen badalne ka samay action ke
     * BAAD pata chalta hai, isliye timing do hisso mein poori hoti hai:
     * pehle record() ke saath, phir yahan se screen wala hissa jodkar.
     */
    @Synchronized
    fun updateLastTiming(timing: String) {
        if (entries.isEmpty()) return
        val last = entries.last()
        entries[entries.size - 1] = last.copy(timing = timing)
        saveToFileLocked()
    }

    @Synchronized
    fun clear() {
        entries.clear()
        val file = logFile ?: return
        ioExecutor.execute {
            try {
                if (file.exists()) file.writeText("", Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
    }

    @Synchronized
    fun formatForDisplay(): String {
        if (entries.isEmpty()) return ""
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        // Show newest first for quick phone reading
        for (e in entries.asReversed()) {
            val timeStr = fmt.format(Date(e.timestampMs))
            val musicTag = if (e.musicActive) " | MEDIA_ON" else ""
            sb.append("[").append(timeStr).append(" | ").append(e.audioMode).append(musicTag).append("] ")
                .append(e.status).append("\n")
            sb.append("  Heard: ").append(e.rawTop).append("\n")
            if (e.nBest.size > 1) {
                sb.append("  n-best: ").append(e.nBest.joinToString(" | ")).append("\n")
            }
            if (e.normalized.isNotBlank() && e.normalized != e.rawTop) {
                sb.append("  Norm: ").append(e.normalized).append("\n")
            }
            sb.append("  Cmd: ").append(e.parsedCommand).append("\n")
            if (e.detail.isNotBlank()) {
                sb.append("  Result: ").append(e.detail).append("\n")
            }
            if (e.timing.isNotBlank()) {
                sb.append("  Timing: ").append(e.timing).append("\n")
            }
            sb.append("\n")
        }
        return sb.toString().trimEnd()
    }

    @Synchronized
    fun formatForCopy(): String {
        if (entries.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        for (e in entries) {
            val timeStr = fmt.format(Date(e.timestampMs))
            sb.append(timeStr)
                .append(" | mode=").append(e.audioMode)
                .append(" | status=").append(e.status)
                .append(" | heard=").append(e.rawTop)
                .append(" | nBest=").append(e.nBest.joinToString(" / "))
                .append(" | norm=").append(e.normalized)
                .append(" | cmd=").append(e.parsedCommand)
                .append(" | music=").append(e.musicActive)
                .append(if (e.recognizerInfo.isNotBlank()) " | rec=" + e.recognizerInfo else "")
                .append(if (e.timing.isNotBlank()) " | timing=" + e.timing else "")
                .append(" | detail=").append(e.detail)
                .append("\n")
        }
        return sb.toString().trimEnd()
    }

    private fun escapeField(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\t", " ")
            .replace("\n", " ")
            .replace("\r", " ")

    private fun saveToFileLocked() {
        val file = logFile ?: return
        val snap = entries.toList()
        ioExecutor.execute {
            try {
                val sb = StringBuilder()
                for (e in snap) {
                    sb.append(e.timestampMs).append('\t')
                        .append(escapeField(e.audioMode)).append('\t')
                        .append(escapeField(e.rawTop)).append('\t')
                        .append(escapeField(e.nBest.joinToString("||"))).append('\t')
                        .append(escapeField(e.normalized)).append('\t')
                        .append(escapeField(e.parsedCommand)).append('\t')
                        .append(escapeField(e.status)).append('\t')
                        .append(escapeField(e.detail)).append('\t')
                        .append(if (e.isPasswordRedacted) "1" else "0").append('\t')
                        .append(if (e.musicActive) "1" else "0").append('\t')
                        .append(escapeField(e.recognizerInfo)).append('\t')
                        .append(escapeField(e.timing))
                        .append('\n')
                }
                file.writeText(sb.toString(), Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
    }

    private fun loadFromFileLocked(file: File) {
        val loaded = ArrayList<DebugLogEntry>()
        try {
            val lines = file.readLines(Charsets.UTF_8)
            for (line in lines.takeLast(MAX_ENTRIES)) {
                val cols = line.split('\t')
                if (cols.size < 9) continue
                val ts = cols[0].toLongOrNull() ?: continue
                loaded.add(
                    DebugLogEntry(
                        timestampMs = ts,
                        audioMode = cols[1],
                        rawTop = cols[2],
                        nBest = if (cols[3].isEmpty()) emptyList() else cols[3].split("||"),
                        normalized = cols[4],
                        parsedCommand = cols[5],
                        status = cols[6],
                        detail = cols[7],
                        isPasswordRedacted = cols[8] == "1",
                        musicActive = cols.getOrNull(9) == "1",
                        recognizerInfo = cols.getOrNull(10) ?: "",
                        timing = cols.getOrNull(11) ?: ""
                    )
                )
            }
            entries.addAll(loaded.takeLast(MAX_ENTRIES))
        } catch (_: Exception) {
        }
    }
}
