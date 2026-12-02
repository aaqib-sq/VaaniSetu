package com.aaqib.vaanisetu.parser

import kotlin.math.max

/**
 * Offline Devanagari ↔ Roman phonetic bridge — pure Kotlin, koi library nahi.
 *
 * Dono script ko ek common phonetic key mein badalta hai, taaki
 * "यूट्यूब" ↔ "YouTube", "मॉर्निंग न्यूज़" ↔ "Morning News" aur
 * "कैलकुलेटर" ↔ "Calculator" match hon. Upar se Levenshtein
 * similarity — 1-2 akshar ya matra ki galti ("खोल" vs "खोलो",
 * "छुपा" vs "छिपा") ~72%+ par bhi sahi pakad mein aati hai.
 *
 * Key banane ke niyam (donon taraf ek jaise):
 * - Devanagari transliteration: matra/virama/anusvara sahi se, inherent 'a'
 *   sirf tab jab matra ya virama na ho; nukta wale akshar (ज़, फ़) alag se.
 * - Coarse conflation: ou/oo→u, ee→i, ea→a, ew→u, ph→f, kh→k, chh→ch,
 *   th→t, sh→s, ng→n, ck→k, c→k/s (pehle 'h'/'e'/'i' dekh kar), w→v,
 *   z→s, q→k; aakhiri 'y'→'e', beech wala 'y' hatao; aakhiri 'e'/'a' hatao.
 */
object PhoneticNormalizer {

    private const val SIMILARITY_THRESHOLD = 0.72

    /**
     * Call vs Open guard (Black Hat rule): "कॉल" aur "खोल" phonetic
     * roop se ek jaise lagte hain ("kol" vs "kol"), par matlab bilkul
     * alag hai — inhe phonetic match mein kabhi mix mat hone do.
     */
    private val guardedPairs: Set<Pair<String, String>> = setOf(
        "कॉल" to "खोल", "कॉल" to "खोलो", "कॉल" to "खोलें", "कॉल" to "खोलिए",
        "call" to "khol", "call" to "kholo", "call" to "खोल", "call" to "खोलो",
        "कॉल" to "khol", "कॉल" to "kholo",
        "लाइक" to "लिख", "लाइक" to "लिखो", "लाइक" to "लिखें", "लाइक" to "लिखिए",
        "लाइक" to "likh", "लाइक" to "likho", "like" to "लिख", "like" to "लिखो"
    )

    fun isGuardedPair(a: String, b: String): Boolean {
        val x = a.trim().lowercase()
        val y = b.trim().lowercase()
        return guardedPairs.contains(x to y) || guardedPairs.contains(y to x)
    }

    // ---- Devanagari maps ----

    private val consonants = mapOf(
        'क' to "k", 'ख' to "k", 'ग' to "g", 'घ' to "g", 'ङ' to "n",
        'च' to "ch", 'छ' to "ch", 'ज' to "j", 'झ' to "j", 'ञ' to "n",
        'ट' to "t", 'ठ' to "t", 'ड' to "d", 'ढ' to "d", 'ण' to "n",
        'त' to "t", 'थ' to "t", 'द' to "d", 'ध' to "d", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "b", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "s", 'ष' to "s", 'स' to "s", 'ह' to "h",
        '\u0958' to "k", '\u0959' to "k", '\u095A' to "g", '\u095B' to "z", '\u095E' to "f",
        '\u095C' to "r", '\u095D' to "r"
        // NOTE: 'क्ष'/'त्र'/'ज्ञ' yahan nahi — ye 3-akshar ke jod hain, Char nahi.
        // Virama logic se khud hi sahi bante hain: क्ष→"ksh", त्र→"tr", ज्ञ→"jn".
    )

    private val vowelsIndependent = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i",
        'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
    )

    private val matras = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ॉ' to "o",
        'ो' to "o", 'ौ' to "au", 'ॅ' to "e"
    )

    /** Base akshar + nukta (ज + ़ = ज़) wale combos. */
    private val nuktaBases = mapOf(
        'ज' to "z", 'फ' to "f", 'क' to "k", 'ख' to "k",
        'ग' to "g", 'ड' to "r", 'ढ' to "r", 'अ' to "a"
    )

    private const val VIRAMA = '्'
    private const val NUKTA = '़'
    private const val ANUSVARA = 'ं'
    private const val CHANDRABINDU = 'ँ'
    private const val VISARGA = 'ः'

    fun containsDevanagari(text: String): Boolean =
        text.any { it in '\u0900'..'\u097F' }

    /** Devanagari (ya mixed) text ko Roman skeleton mein badlo. */
    fun transliterate(text: String): String {
        val out = StringBuilder()
        val chars = text.toCharArray()
        var i = 0
        while (i < chars.size) {
            val ch = chars[i]
            when {
                consonants.containsKey(ch) -> {
                    val base = consonants[ch]!!
                    val next = chars.getOrNull(i + 1)
                    when {
                        next != null && matras.containsKey(next) -> {
                            out.append(base).append(matras[next])
                            i += 2
                        }
                        next == VIRAMA -> {
                            out.append(base)
                            i += 2
                        }
                        next == NUKTA -> {
                            val nuktaBase = nuktaBases[ch] ?: base
                            val afterNukta = chars.getOrNull(i + 2)
                            if (afterNukta != null && matras.containsKey(afterNukta)) {
                                out.append(nuktaBase).append(matras[afterNukta])
                                i += 3
                            } else {
                                out.append(nuktaBase).append("a")
                                i += 2
                            }
                        }
                        else -> {
                            out.append(base).append("a")
                            i += 1
                        }
                    }
                }
                vowelsIndependent.containsKey(ch) -> {
                    out.append(vowelsIndependent[ch])
                    i += 1
                }
                matras.containsKey(ch) -> {
                    out.append(matras[ch])
                    i += 1
                }
                ch == ANUSVARA || ch == CHANDRABINDU -> {
                    out.append("n")
                    i += 1
                }
                ch == VISARGA -> {
                    out.append("h")
                    i += 1
                }
                ch == VIRAMA || ch == NUKTA -> {
                    i += 1
                }
                ch in '०'..'९' -> {
                    out.append('0' + (ch - '०'))
                    i += 1
                }
                else -> {
                    out.append(ch)
                    i += 1
                }
            }
        }
        return out.toString()
    }

    /** Ek shabd ko coarse phonetic skeleton mein badlo. */
    private fun simplifyWord(raw: String): String {
        var w = raw
        w = w.replace("ou", "u").replace("oo", "u").replace("ee", "i")
            .replace("ea", "a").replace("ew", "u")
        w = w.replace("ph", "f").replace("kh", "k").replace("gh", "g")
            .replace("chh", "ch").replace("th", "t").replace("dh", "d")
            .replace("jh", "j").replace("bh", "b").replace("sh", "s")
            .replace("ng", "n").replace("ck", "k")
        w = w.replace("ce", "se").replace("ci", "si").replace("cy", "sy")
        val sb = StringBuilder()
        for (idx in w.indices) {
            val c = w[idx]
            if (c == 'c' && (idx + 1 >= w.length || w[idx + 1] !in "eiyh")) {
                sb.append('k')
            } else {
                sb.append(c)
            }
        }
        w = sb.toString()
        w = w.replace("w", "v").replace("z", "s").replace("q", "k")
        var yFinal = false
        if (w.length > 1 && w.endsWith("y")) {
            w = w.dropLast(1) + "e"
            yFinal = true
        }
        if (w.length > 1) {
            w = w[0] + w.substring(1).replace("y", "")
        }
        if (!yFinal && w.length > 1 && (w.endsWith("e") || w.endsWith("a"))) {
            w = w.dropLast(1)
        }
        return w
    }

    /** Poori line ki phonetic key — shabd-dar-shabd, space se judi hui. */
    fun phoneticKey(text: String): String {
        val lowered = text.lowercase().trim()
        if (lowered.isEmpty()) return ""
        val base = if (containsDevanagari(lowered)) transliterate(lowered) else lowered
        return base.split(Regex("\\s+"))
            .map { word -> simplifyWord(word.filter { it.isLetterOrDigit() }) }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    // ---- Levenshtein ----

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    /** 0.0..1.0 — 1.0 matlab ek jaise. Phonetic key par nikalti hai. */
    fun similarity(a: String, b: String): Double {
        // Guarded pair (जैसे कॉल vs खोल) — similarity hamesha 0.
        if (isGuardedPair(a, b)) return 0.0
        val keyA = phoneticKey(a)
        val keyB = phoneticKey(b)
        if (keyA == keyB) return 1.0
        val maxLen = max(keyA.length, keyB.length)
        if (maxLen == 0) return 1.0
        return 1.0 - levenshtein(keyA, keyB).toDouble() / maxLen
    }

    /** Default threshold (0.72) par match hai ya nahi. */
    fun isMatch(a: String, b: String, threshold: Double = SIMILARITY_THRESHOLD): Boolean =
        similarity(a, b) >= threshold

    /** Candidates mein se sabse achha match — threshold se neeche ho to null. */
    fun bestMatch(
        query: String,
        candidates: Collection<String>,
        threshold: Double = SIMILARITY_THRESHOLD
    ): Pair<String, Double>? {
        var best: String? = null
        var bestScore = threshold
        for (candidate in candidates) {
            val score = similarity(query, candidate)
            if (score >= bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best?.let { it to bestScore }
    }
}
