package com.aaqib.vaanisetu.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionService
import com.aaqib.vaanisetu.ui.UiLanguage

data class SpeechEngineOption(
    val id: String,
    val label: String
)

object SpeechEngineConfig {

    private const val PREFS_NAME = "vaanisetu_speech"
    private const val KEY_ENGINE_ID = "engine_id"
    private const val KEY_LANGUAGE_MODE = "language_mode"

    const val ENGINE_ON_DEVICE = "on_device"
    const val ENGINE_SYSTEM_DEFAULT = "system_default"
    const val ENGINE_TINYASR = "tinyasr_hindi"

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

    fun languageLabel(mode: String): String = when (mode) {
        LANG_BILINGUAL -> "Hindi + English (Bilingual)"
        LANG_ENGLISH -> "Hinglish / English (en-IN)"
        else -> "Hindi (hi-IN)"
    }

    fun languageLabel(context: Context, mode: String): String = when (mode) {
        LANG_BILINGUAL -> UiLanguage.t(context, "langBilingual")
        LANG_ENGLISH -> UiLanguage.t(context, "langEnglish")
        else -> UiLanguage.t(context, "langHindi")
    }

    fun listEngines(context: Context): List<SpeechEngineOption> {
        val options = ArrayList<SpeechEngineOption>()
        options.add(SpeechEngineOption(ENGINE_ON_DEVICE, UiLanguage.t(context, "engineOnDevice")))
        options.add(SpeechEngineOption(ENGINE_SYSTEM_DEFAULT, UiLanguage.t(context, "engineSystemDefault")))
        options.add(SpeechEngineOption(ENGINE_TINYASR, "TinyASR Hindi (offline, test)"))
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

    fun engineLabel(context: Context, engineId: String): String {
        when (engineId) {
            ENGINE_ON_DEVICE -> return UiLanguage.t(context, "engineOnDevice")
            ENGINE_SYSTEM_DEFAULT -> return UiLanguage.t(context, "engineSystemDefault")
            ENGINE_TINYASR -> return "TinyASR Hindi (offline, test)"
        }
        return listEngines(context).firstOrNull { it.id == engineId }?.label
            ?: engineId.removePrefix("component:").substringAfterLast("/")
    }
}
