package com.aaqib.vaanisetu.macro

import android.content.Context
import com.aaqib.vaanisetu.parser.PhoneticNormalizer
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

    /**
     * Boli hui line mein trigger phrase mile to macro wapas do.
     * Pehle exact, phir exact-contains, phir phonetic key contains,
     * phir cross-script + matra-tolerant similarity (~72%+).
     * Isse Devanagari mein save macro Hinglish bolne par (ya ulta) bhi milta hai.
     */
    fun findByTrigger(context: Context, spoken: String): Macro? {
        val normalizedSpoken = com.aaqib.vaanisetu.parser.TextNormalizer.normalizeForMatch(spoken).lowercase()
        if (normalizedSpoken.isEmpty()) return null
        val macros = loadAll(context)
        // 1. Exact match
        for (macro in macros) {
            val trigger = com.aaqib.vaanisetu.parser.TextNormalizer.normalizeForMatch(macro.triggerPhrase).lowercase()
            if (trigger.isNotEmpty() && normalizedSpoken == trigger) return macro
        }
        // 2. Exact contains — word-boundary safe (chhota trigger bade
        // shabd ke beech mein na mile, jaise "न्यूज़" in "न्यूज़ीलैंड")
        for (macro in macros) {
            val trigger = com.aaqib.vaanisetu.parser.TextNormalizer.normalizeForMatch(macro.triggerPhrase).lowercase()
            if (trigger.isNotEmpty() && containsWord(normalizedSpoken, trigger)) return macro
        }
        // 3. Phonetic key contains (cross-script: "मॉर्निंग न्यूज़" ↔ "morning news")
        // — word-boundary safe; phonetic key space se jude shabd hoti hai.
        val spokenKey = PhoneticNormalizer.phoneticKey(normalizedSpoken)
        for (macro in macros) {
            val triggerKey = PhoneticNormalizer.phoneticKey(macro.triggerPhrase)
            if (triggerKey.isNotEmpty() && containsWord(spokenKey, triggerKey)) return macro
        }
        // 4. Best phonetic similarity — matra/akshar ki chhoti galti bhi chalegi
        var best: Macro? = null
        var bestScore = 0.72
        for (macro in macros) {
            val score = PhoneticNormalizer.similarity(normalizedSpoken, macro.triggerPhrase)
            if (score >= bestScore) {
                bestScore = score
                best = macro
            }
        }
        return best
    }

    /** Word-boundary safe contains — phrase ke aas-paas akshar na ho. */
    private fun containsWord(text: String, phrase: String): Boolean {
        if (phrase.isEmpty()) return false
        val pattern = Regex(
            "(?<![\\p{L}\\p{N}])" + Regex.escape(phrase) + "(?![\\p{L}\\p{N}])"
        )
        return pattern.containsMatchIn(text)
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
