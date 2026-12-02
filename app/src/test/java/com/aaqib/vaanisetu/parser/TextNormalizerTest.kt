package com.aaqib.vaanisetu.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun devanagariDigits_convertedToLatin() {
        assertEquals("आवाज़ 30 % करो", TextNormalizer.normalizeForMatch("आवाज़ ३०% करो"))
    }

    @Test
    fun asrSplitWords_rejoinedOnWordBoundaries() {
        assertEquals("ब्राइटनेस 30 % करो", TextNormalizer.normalizeForMatch("ब्राइट नेस 30% करो"))
        assertEquals("फ्लैशलाइट बंद करो", TextNormalizer.normalizeForMatch("फ्लैश लाइट बंद करो"))
        assertEquals("टॉर्च बंद करो", TextNormalizer.normalizeForMatch("टरच बंद करो"))
        assertEquals("थोड़ा नीचे", TextNormalizer.normalizeForMatch("थोडा नीचे"))
    }

    @Test
    fun zwjAndZwnj_strippedCleanly() {
        assertEquals("यूट्यूब खोलो", TextNormalizer.normalizeForMatch("यूट्यूब\u200D खोलो\u200C"))
    }

    @Test
    fun foldNukta_foldsPrecomposedAndDecomposedNukta() {
        assertEquals("आवाज जरा", TextNormalizer.foldNukta("आवाज़ ज़रा"))
        assertEquals("जरा", TextNormalizer.foldNukta("ज\u093Cरा"))
    }

    @Test
    fun normalizeForMatch_preservesNuktaForPhoneticNormalizer() {
        assertEquals("ज़रा यूट्यूब खोलो", TextNormalizer.normalizeForMatch("ज़रा यूट्यूब खोलो"))
    }
}
