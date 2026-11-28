package com.aaqib.vaanisetu.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionService

/** Ek speech engine option — id prefs mein save hoti hai. */
data class SpeechEngineOption(
    val id: String,
    val label: String
)

/**
 * Speech engine + bhasha ki pasand — SharedPreferences mein save hoti hai.
 *
 * Engine: "On-Device (ऑफलाइन)" / "सिस्टम डिफ़ॉल्ट" / phone mein maujood
 * koi khaas RecognitionService (Samsung / Google).
 * Bhasha: "हिंदी (hi-IN)" / "हिंदी + अंग्रेज़ी (Bilingual)" /
 * "हिंग्लिश / अंग्रेज़ी (en-IN)".
 *
 * Service list ke liye manifest mein <queries> mein RecognitionService
 * ka intent hona lazmi hai (Android 11+ package visibility).
 */
object SpeechEngineConfig {

    private const val PREFS_NAME = "vaanisetu_speech"
    private const val KEY_ENGINE_ID = "engine_id"
    private const val KEY_LANGUAGE_MODE = "language_mode"

    const val ENGINE_ON_DEVICE = "on_device"
    const val ENGINE_SYSTEM_DEFAULT = "system_default"

    const val LANG_HINDI = "hi-IN"
    const val LANG_BILINGUAL = "bilingual"
    const val LANG_ENGLISH = "en-IN"

    fun getEngineId(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ENGINE_ID, ENGINE_ON_DEVICE) ?: ENGINE_ON_DEVICE

    fun setEngineId(context: Context, id: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENGINE_ID, id).apply()
    }

    fun getLanguageMode(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_MODE, LANG_HINDI) ?: LANG_HINDI

    fun setLanguageMode(context: Context, mode: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE_MODE, mode).apply()
    }

    /** Bhasha mode ka dikhane wala naam. */
    fun languageLabel(mode: String): String = when (mode) {
        LANG_BILINGUAL -> "हिंदी + अंग्रेज़ी (Bilingual)"
        LANG_ENGLISH -> "हिंग्लिश / अंग्रेज़ी (en-IN)"
        else -> "हिंदी (hi-IN)"
    }

    /** Phone mein maujood saare speech engine — pehle built-in, phir services. */
    fun listEngines(context: Context): List<SpeechEngineOption> {
        val options = ArrayList<SpeechEngineOption>()
        options.add(SpeechEngineOption(ENGINE_ON_DEVICE, "On-Device (ऑफलाइन)"))
        options.add(SpeechEngineOption(ENGINE_SYSTEM_DEFAULT, "सिस्टम डिफ़ॉल्ट"))
        val intent = Intent(RecognitionService.SERVICE_INTERFACE)
        val services = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentServices(
                    intent, PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentServices(intent, 0)
            }
        } catch (e: Exception) {
            emptyList()
        }
        for (info in services) {
            val serviceInfo = info.serviceInfo ?: continue
            val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
            val label = info.loadLabel(context.packageManager)?.toString()
                ?.takeIf { it.isNotBlank() } ?: serviceInfo.packageName
            options.add(
                SpeechEngineOption("component:${component.flattenToString()}", label)
            )
        }
        return options
    }

    /** Chune hue engine ka dikhane wala naam (button ke liye). */
    fun engineLabel(context: Context, engineId: String): String {
        when (engineId) {
            ENGINE_ON_DEVICE -> return "On-Device (ऑफलाइन)"
            ENGINE_SYSTEM_DEFAULT -> return "सिस्टम डिफ़ॉल्ट"
        }
        return listEngines(context).firstOrNull { it.id == engineId }?.label
            ?: engineId.removePrefix("component:").substringAfterLast("/")
    }
}
