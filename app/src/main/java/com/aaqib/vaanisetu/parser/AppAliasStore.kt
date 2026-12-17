package com.aaqib.vaanisetu.parser

import android.content.Context

/**
 * निजी उपनाम (CONTRACT §4) — "याद रखो <naam>" bolne par woh naam
 * saamne khule app ke package se jud jata hai. Agli baar wahi naam
 * bolne par wahi app khulta hai, dictionary mein ho ya na ho.
 * Sirf phone par rehta hai (SharedPreferences), kahin bheja nahi jata.
 */
object AppAliasStore {

    private const val PREFS = "app_aliases"

    /** Naam ko ek roop mein lao — chhote akshar, faltu space hatao. */
    fun normalizeKey(name: String): String =
        name.trim().lowercase().replace(Regex("\\s+"), " ")

    fun put(context: Context, spokenName: String, packageName: String) {
        val key = normalizeKey(spokenName)
        if (key.isEmpty() || packageName.isEmpty()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(key, packageName).apply()
    }

    fun get(context: Context, spokenName: String): String? {
        val key = normalizeKey(spokenName)
        if (key.isEmpty()) return null
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key, null)
    }
}
