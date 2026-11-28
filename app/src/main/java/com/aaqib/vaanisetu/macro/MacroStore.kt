package com.aaqib.vaanisetu.macro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Ek custom Hindi macro — trigger bolte hi poori command chain chalti hai. */
data class Macro(
    val id: String,
    val triggerPhrase: String,
    val commandChain: String
)

/**
 * Offline macro store — SharedPreferences + org.json.JSONArray.
 * Koi server, koi account, koi third-party library nahi.
 */
object MacroStore {

    private const val PREFS_NAME = "vaanisetu_macros"
    private const val KEY_MACROS = "macros_json"

    fun loadAll(context: Context): List<Macro> {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MACROS, null) ?: return emptyList()
        val result = ArrayList<Macro>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                result.add(
                    Macro(
                        id = obj.optString("id"),
                        triggerPhrase = obj.optString("triggerPhrase"),
                        commandChain = obj.optString("commandChain")
                    )
                )
            }
        } catch (e: Exception) {
            // Toota hua JSON ho to khaali list — app nahi girni chahiye.
        }
        return result.filter { it.id.isNotEmpty() && it.triggerPhrase.isNotEmpty() }
    }

    /** Naya macro jodo — id apne aap banta hai. */
    fun save(context: Context, triggerPhrase: String, commandChain: String): Macro {
        val macro = Macro(
            id = System.currentTimeMillis().toString(),
            triggerPhrase = triggerPhrase.trim(),
            commandChain = commandChain.trim()
        )
        persist(context, loadAll(context) + macro)
        return macro
    }

    fun delete(context: Context, id: String) {
        persist(context, loadAll(context).filter { it.id != id })
    }

    /** Boli hui line mein trigger phrase mile to macro wapas do. */
    fun findByTrigger(context: Context, spoken: String): Macro? {
        val normalizedSpoken = spoken.trim().lowercase()
        if (normalizedSpoken.isEmpty()) return null
        for (macro in loadAll(context)) {
            val trigger = macro.triggerPhrase.trim().lowercase()
            if (trigger.isEmpty()) continue
            if (normalizedSpoken == trigger || normalizedSpoken.contains(trigger)) {
                return macro
            }
        }
        return null
    }

    private fun persist(context: Context, macros: List<Macro>) {
        val array = JSONArray()
        for (macro in macros) {
            array.put(
                JSONObject().apply {
                    put("id", macro.id)
                    put("triggerPhrase", macro.triggerPhrase)
                    put("commandChain", macro.commandChain)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MACROS, array.toString())
            .apply()
    }
}
