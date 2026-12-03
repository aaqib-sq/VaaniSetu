package com.aaqib.vaanisetu.accessibility

import android.speech.SpeechRecognizer
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.VoiceCommand
import com.aaqib.vaanisetu.voice.SpeechErrorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4bTypingTest {

    @Test
    fun fail4_youtubeHintWithFlag_resolvesToEmpty_noConcatenation() {
        val snap = TextFieldSnapshot(
            text = "Search YouTube",
            hintText = "Search YouTube",
            isShowingHintText = true,
            selectionStart = 0
        )
        val existing = TextInputPolicy.resolveExistingText(snap)
        assertEquals("", existing)
        assertEquals("naat", TextInputPolicy.computeCombinedText(existing, "naat", snap.selectionStart))
    }

    @Test
    fun fail4_whatsappAndGeminiHints_withoutFlag_dualCheckResolvesToEmpty() {
        val whatsapp = TextFieldSnapshot(
            text = "Message",
            hintText = "Message",
            isShowingHintText = false,
            selectionStart = 0
        )
        assertEquals("नाथ", TextInputPolicy.computeCombinedText(TextInputPolicy.resolveExistingText(whatsapp), "नाथ", whatsapp.selectionStart))

        val gemini = TextFieldSnapshot(
            text = "What's next?",
            hintText = "What's next?",
            isShowingHintText = false,
            selectionStart = -1
        )
        assertEquals("जिंदगी", TextInputPolicy.computeCombinedText(TextInputPolicy.resolveExistingText(gemini), "जिंदगी", gemini.selectionStart))
    }

    @Test
    fun fail4_userLiterallyTypedWordMatchingHint_cursorAtEnd_preservesText() {
        val snap = TextFieldSnapshot(
            text = "Search",
            hintText = "Search",
            isShowingHintText = false,
            selectionStart = 6
        )
        assertEquals("Search", TextInputPolicy.resolveExistingText(snap))
        assertEquals("Search naat", TextInputPolicy.computeCombinedText("Search", " naat", 6))
    }

    @Test
    fun fail2_staleEmptyReread_doesNotWipeInitialExistingText() {
        val retry = TextInputPolicy.computeRetryText(
            initialExisting = "सीता",
            freshResolvedAfter = "",
            insertion = "राम",
            freshSelectionStart = -1
        )
        assertEquals("सीताराम", retry)
    }

    @Test
    fun fail3_didTextLand_toleratesAutoCapitalizationAndTrailingSpace() {
        assertTrue(TextInputPolicy.didTextLand("Ram ", "ram"))
        assertFalse(TextInputPolicy.didTextLand("hello", "naat"))
    }

    @Test
    fun fail1_intentionalStop_suppressesErrorClient() {
        assertTrue(SpeechErrorPolicy.shouldSuppressClientError(SpeechRecognizer.ERROR_CLIENT, stoppingIntentionally = true))
        assertFalse(SpeechErrorPolicy.shouldSuppressClientError(SpeechRecognizer.ERROR_CLIENT, stoppingIntentionally = false))
        assertFalse(SpeechErrorPolicy.shouldSuppressClientError(SpeechRecognizer.ERROR_AUDIO, stoppingIntentionally = true))
    }

    @Test
    fun fail5_asrVariants_sunnaAndRadad_andNoCloseFallthrough() {
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("सुन्ना बंद करो"))
        assertEquals(VoiceCommand.StopListening, HindiCommandParser.parseSingle("सुंना बंद करो"))
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("रदद करो"))
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("रद करो"))
        assertEquals(VoiceCommand.CancelAction, HindiCommandParser.parseSingle("रदद कर दो"))
        // Unknown multi-word "<noise> बंद करो" must NOT fall through to ClickByText("close")
        assertTrue(HindiCommandParser.parseSingle("फलाना बंद करो") is VoiceCommand.Unknown)
        // Bare "बंद करो" still works
        assertEquals(VoiceCommand.ClickByText("close"), HindiCommandParser.parseSingle("बंद करो"))
    }
}
