package com.aaqib.vaanisetu.parser

/**
 * App-नाम का सेतु (CONTRACT §4) — बोला हुआ नाम और installed app का label,
 * दोनों को एक ही ध्वनि-रूप (consonant skeleton) में बदलकर मिलाओ।
 *
 * सिर्फ़ similarity काफ़ी नहीं थी (17 Dec F54 log): "फाइल"~Files 0.40,
 * "गीत हब"~GitHub 0.57, "डेपथ एक्स"~DepthX 0.44 — पर skeleton बराबर है
 * (fl/fls, gthb/gthb, dpthks/dpthks). Score = max(similarity, skeleton).
 * मिलान सिर्फ़ दी गई installed list में होता है, बाहर के नामों से नहीं।
 */
object AppNameMatcher {

    /** Bare नाम के लिए न्यूनतम score — इससे नीचे कुछ नहीं खुलेगा। */
    const val MIN_SCORE = 0.62

    /**
     * Consonant skeleton: Devanagari transliterate, phir swar hatao,
     * milte-julte akshar ek karo (c/k, z/s, w/v, ph/f), dohre akshar ek.
     * "क्लाउड" -> kld, "Claude" -> kld; "गीत हब" -> gthb, "GitHub" -> gthb.
     */
    fun skeleton(name: String): String {
        var s = if (PhoneticNormalizer.containsDevanagari(name)) {
            PhoneticNormalizer.transliterate(name)
        } else {
            name
        }
        s = s.lowercase()
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("ng", "n")
            .replace('z', 's')
            .replace('w', 'v')
            .replace('q', 'k')
            .replace("x", "ks")
        // c -> k (a/o/u/consonant se pehle) ya s (e/i/y se pehle)
        val cFixed = StringBuilder()
        for (i in s.indices) {
            val ch = s[i]
            if (ch == 'c') {
                val next = s.getOrNull(i + 1)
                cFixed.append(if (next == 'e' || next == 'i' || next == 'y') 's' else 'k')
            } else {
                cFixed.append(ch)
            }
        }
        s = cFixed.toString()
        // Sirf akshar/ank rakho, swar hatao (pehla akshar swar ho to rakho),
        // dohre akshar ek karo.
        val out = StringBuilder()
        for (ch in s) {
            if (!ch.isLetterOrDigit()) continue
            if (ch in "aeiou" && out.isNotEmpty()) continue
            // Aspirate 'h' hatao: Devanagari त+ह aur Latin "th" ek jaise hon
            // ("गीत हब" gthb -> gtb, "GitHub" gthb -> gtb).
            if (ch == 'h' && out.isNotEmpty() && out.last() !in "aeiou") continue
            if (out.isNotEmpty() && out.last() == ch) continue
            out.append(ch)
        }
        return out.toString()
    }

    private fun levenshtein(a: String, b: String): Int {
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
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }

    private fun skeletonScore(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 0.95
        val shorter = minOf(a.length, b.length)
        // Chhota skeleton (2 akshar) sirf barabar ho tabhi mile —
        // "काम" (km) Camera (kmr) na khol de.
        if (shorter < 3) return 0.0
        // Bug fix: prefix sirf ek akshar ke antar par — "बंद" (bnd)
        // BandLab (bndlb) na khole, "फाइल" (fl) Files (fls) khule.
        if ((a.startsWith(b) || b.startsWith(a)) &&
            kotlin.math.abs(a.length - b.length) <= 1
        ) return 0.85
        val dist = levenshtein(a, b)
        return 1.0 - dist.toDouble() / maxOf(a.length, b.length)
    }

    /** बोले नाम और एक label का score 0..1. */
    fun score(spoken: String, label: String): Double {
        val sim = PhoneticNormalizer.similarity(spoken, label)
        val spokenSkel = skeleton(spoken)
        var best = skeletonScore(spokenSkel, skeleton(label))
        // Lamba bola naam (4+ akshar) chhote skeleton prefix par bhi mile:
        // "फाइल" (fl) ~ Files (fls). "काम" (3 akshar) isse bahar hai.
        val labelSkel = skeleton(label)
        // Audit fix: label ka skeleton 2 akshar ka ho (Meta AI = mt) to
        // prefix par 0.85 nahi — "मीटिंग" Meta AI na khol de. Sirf
        // barabar skeleton milega (skeletonScore se).
        if (spoken.trim().length >= 4 && spokenSkel.length >= 2 &&
            labelSkel.length >= 3 &&
            kotlin.math.abs(labelSkel.length - spokenSkel.length) <= 1 &&
            (labelSkel.startsWith(spokenSkel) || spokenSkel.startsWith(labelSkel))
        ) {
            best = maxOf(best, 0.85)
        }
        // Label ke alag-alag shabd se bhi milao ("मैनेजर" ~ "MT Manager")
        for (token in label.split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }) {
            val tokenScore = skeletonScore(spokenSkel, skeleton(token))
            if (tokenScore > best) best = tokenScore
        }
        return maxOf(sim, best)
    }

    /**
     * Installed labels mein sabse achha match, threshold se neeche null.
     * Audit fix: barabar score par do alag label hon to null — chupchaap
     * pehla/aakhri chunna galat app kholta tha, ab "app nahi mila"
     * aayega aur poora naam bolna padega.
     */
    fun bestMatch(spoken: String, labels: List<String>, minScore: Double = MIN_SCORE): String? {
        var bestLabel: String? = null
        var bestScore = minScore
        var tie = false
        for (label in labels) {
            val s = score(spoken, label)
            if (s > bestScore) {
                bestScore = s
                bestLabel = label
                tie = false
            } else if (s == bestScore && bestLabel != null && label != bestLabel) {
                tie = true
            }
        }
        return if (tie) null else bestLabel
    }
}
