package com.aaqib.vaanisetu.ui

import android.content.Context

/**
 * App UI Language — sirf UI labels badalti hai, speech recognition /
 * parser ko kabhi nahi chhooti. Default English (Stage C spec).
 * Pasand `vaanisetu_prefs` mein save hoti hai.
 */
object UiLanguage {

    const val ENGLISH = "en"
    const val HINGLISH = "hinglish"
    const val HINDI = "hi"

    private const val PREFS_NAME = "vaanisetu_prefs"
    private const val KEY_UI_LANGUAGE = "ui_language"

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_UI_LANGUAGE, ENGLISH) ?: ENGLISH

    fun set(context: Context, lang: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_UI_LANGUAGE, lang).apply()
    }

    fun label(lang: String): String = when (lang) {
        HINGLISH -> "Hinglish"
        HINDI -> "हिंदी"
        else -> "English"
    }

    /** Key ka label, maujooda UI bhasha mein. */
    fun t(context: Context, key: String): String {
        val lang = get(context)
        return STRINGS[key]?.get(lang) ?: STRINGS[key]?.get(ENGLISH) ?: key
    }

    private val STRINGS: Map<String, Map<String, String>> = mapOf(
        "subHeader" to mapOf(
            ENGLISH to "Offline Hindi voice engine",
            HINGLISH to "Offline Hindi voice engine",
            HINDI to "ऑफलाइन हिंदी वॉइस इंजन"
        ),
        "a11yCardTitle" to mapOf(
            ENGLISH to "Accessibility is off",
            HINGLISH to "Accessibility band hai",
            HINDI to "Accessibility बंद है"
        ),
        "a11yCardText" to mapOf(
            ENGLISH to "Turn on Accessibility to use voice commands.",
            HINGLISH to "Voice command chalane ke liye Accessibility chalu karo.",
            HINDI to "वॉइस कमांड चलाने के लिए Accessibility चालू करें।"
        ),
        "a11yCardButton" to mapOf(
            ENGLISH to "Turn on Accessibility",
            HINGLISH to "Accessibility chalu karo",
            HINDI to "Accessibility चालू करें"
        ),
        "a11ySettingsButton" to mapOf(
            ENGLISH to "Accessibility settings",
            HINGLISH to "Accessibility settings",
            HINDI to "Accessibility सेटिंग्स"
        ),
        "tapToSpeak" to mapOf(
            ENGLISH to "Tap to speak",
            HINGLISH to "Bolne ke liye tap karo",
            HINDI to "बोलने के लिए टैप करें"
        ),
        "listening" to mapOf(
            ENGLISH to "Listening...",
            HINGLISH to "Sun raha hai...",
            HINDI to "सुन रहा है..."
        ),
        "liveLabel" to mapOf(
            ENGLISH to "Heard live:",
            HINGLISH to "Live suna:",
            HINDI to "लाइव सुना जा रहा टेक्स्ट:"
        ),
        "finalLabel" to mapOf(
            ENGLISH to "Last command:",
            HINGLISH to "Aakhri command:",
            HINDI to "अंतिम पहचाना गया कमांड:"
        ),
        "logLabel" to mapOf(
            ENGLISH to "Command log:",
            HINGLISH to "Command log:",
            HINDI to "कमांड लॉग (स्टेप-बाई-स्टेप):"
        ),
        "macrosTitle" to mapOf(
            ENGLISH to "Macros",
            HINGLISH to "Macros",
            HINDI to "मैक्रो"
        ),
        "macroEmpty" to mapOf(
            ENGLISH to "No macros yet. Tap + to add one.",
            HINGLISH to "Abhi koi macro nahi hai. + dabakar jodo.",
            HINDI to "अभी कोई मैक्रो नहीं है। + दबाकर जोड़ें।"
        ),
        "macroDialogTitle" to mapOf(
            ENGLISH to "New macro",
            HINGLISH to "Naya macro",
            HINDI to "नया मैक्रो"
        ),
        "macroTriggerHint" to mapOf(
            ENGLISH to "Macro name, e.g. Morning news",
            HINGLISH to "Macro naam, jaise Morning news",
            HINDI to "मैक्रो नाम, जैसे: मॉर्निंग न्यूज़"
        ),
        "macroCommandHint" to mapOf(
            ENGLISH to "Command, e.g. open YouTube then press search",
            HINGLISH to "Command, jaise YouTube kholo phir search dabao",
            HINDI to "कमांड, जैसे: यूट्यूब खोलो फिर सर्च दबाओ"
        ),
        "macroSave" to mapOf(
            ENGLISH to "Save",
            HINGLISH to "Save karo",
            HINDI to "सेव करें"
        ),
        "macroCancel" to mapOf(
            ENGLISH to "Cancel",
            HINGLISH to "Radd karo",
            HINDI to "रद्द करें"
        ),
        "macroDeleteTitle" to mapOf(
            ENGLISH to "Delete macro?",
            HINGLISH to "Macro hatayein?",
            HINDI to "मैक्रो हटाएं?"
        ),
        "macroDeleteMsg" to mapOf(
            ENGLISH to "Delete \"%s\"?",
            HINGLISH to "\"%s\" hatayein?",
            HINDI to "\"%s\" हटाएं?"
        ),
        "macroDeleteYes" to mapOf(
            ENGLISH to "Delete",
            HINGLISH to "Hatayein",
            HINDI to "हटाएं"
        ),
        "testBtn" to mapOf(
            ENGLISH to "Test",
            HINGLISH to "Test",
            HINDI to "टेस्ट"
        ),
        "helpTitle" to mapOf(
            ENGLISH to "Sample commands",
            HINGLISH to "Sample commands",
            HINDI to "नमूना कमांड"
        ),
        "helpClose" to mapOf(
            ENGLISH to "Close",
            HINGLISH to "Band karo",
            HINDI to "बंद करें"
        ),
        "settingsService" to mapOf(
            ENGLISH to "Service & Speech",
            HINGLISH to "Service aur Speech",
            HINDI to "सेवा और स्पीच"
        ),
        "settingsBehavior" to mapOf(
            ENGLISH to "Behavior",
            HINGLISH to "Behavior",
            HINDI to "व्यवहार"
        ),
        "settingsLanguage" to mapOf(
            ENGLISH to "App Language",
            HINGLISH to "App bhasha",
            HINDI to "ऐप की भाषा"
        ),
        "continuous" to mapOf(
            ENGLISH to "Continuous Listening",
            HINGLISH to "Lagatar sunna",
            HINDI to "लगातार सुनना"
        ),
        "numberBadges" to mapOf(
            ENGLISH to "Number Badges",
            HINGLISH to "Number badges",
            HINDI to "नंबर बैज"
        ),
        "pillSwitch" to mapOf(
            ENGLISH to "Feedback Pill",
            HINGLISH to "Feedback pill",
            HINDI to "फीडबैक पिल"
        ),
        "packReady" to mapOf(
            ENGLISH to "On-device Hindi pack ready ✓",
            HINGLISH to "On-device Hindi pack taiyaar hai ✓",
            HINDI to "ऑन-डिवाइस हिंदी पैक तैयार है ✓"
        ),
        "packDownload" to mapOf(
            ENGLISH to "Download / check Hindi pack",
            HINGLISH to "Hindi pack download / check karo",
            HINDI to "ऑन-डिवाइस हिंदी पैक डाउनलोड / जांचें"
        ),
        "enginePrefix" to mapOf(
            ENGLISH to "Speech Engine: ",
            HINGLISH to "Speech Engine: ",
            HINDI to "स्पीच इंजन: "
        ),
        "langPrefix" to mapOf(
            ENGLISH to "Language Mode: ",
            HINGLISH to "Bhasha Mode: ",
            HINDI to "भाषा मोड: "
        ),
        "uiLangPrefix" to mapOf(
            ENGLISH to "App Language: ",
            HINGLISH to "App bhasha: ",
            HINDI to "ऐप की भाषा: "
        ),
        "enginePickerTitle" to mapOf(
            ENGLISH to "Choose speech engine",
            HINGLISH to "Speech engine chuno",
            HINDI to "स्पीच इंजन चुनें"
        ),
        "langPickerTitle" to mapOf(
            ENGLISH to "Choose language mode",
            HINGLISH to "Bhasha mode chuno",
            HINDI to "भाषा मोड चुनें"
        ),
        "uiLangPickerTitle" to mapOf(
            ENGLISH to "Choose app language",
            HINGLISH to "App bhasha chuno",
            HINDI to "ऐप की भाषा चुनें"
        ),
        "cancelBtn" to mapOf(
            ENGLISH to "Cancel",
            HINGLISH to "Radd karo",
            HINDI to "रद्द करें"
        ),
        "gateMicTitle" to mapOf(
            ENGLISH to "Allow microphone",
            HINGLISH to "Mic ki anumati dein",
            HINDI to "माइक की अनुमति दें"
        ),
        "gateMicMsg" to mapOf(
            ENGLISH to "VaaniSetu runs your phone by voice — it needs the microphone.",
            HINGLISH to "VaaniSetu bolkar phone chalata hai — iske liye mic ki anumati chahiye.",
            HINDI to "वाणीसेतु बोलकर फोन चलाता है — इसके लिए माइक की अनुमति चाहिए।"
        ),
        "gateA11yTitle" to mapOf(
            ENGLISH to "Turn on VaaniSetu",
            HINGLISH to "VaaniSetu chalu karo",
            HINDI to "वाणीसेतु चालू करें"
        ),
        "gateA11yMsg" to mapOf(
            ENGLISH to "Turn on VaaniSetu — tap OK to allow it in Accessibility.",
            HINGLISH to "VaaniSetu chalu karo — OK dabakar Accessibility mein anumati dein.",
            HINDI to "वाणीसेतु चालू करें — OK दबाकर Accessibility में अनुमति दें"
        ),
        "okAllow" to mapOf(
            ENGLISH to "OK (Allow)",
            HINGLISH to "OK (Anumati dein)",
            HINDI to "OK (अनुमति दें)"
        ),
        "a11yDialogTitle" to mapOf(
            ENGLISH to "Turn on VaaniSetu",
            HINGLISH to "VaaniSetu chalu karo",
            HINDI to "वाणीसेतु चालू करें"
        ),
        "a11yDialogMsg" to mapOf(
            ENGLISH to "Voice commands need Accessibility. Tap OK to allow it.",
            HINGLISH to "Voice command ke liye Accessibility chahiye. OK dabakar anumati dein.",
            HINDI to "वॉइस कमांड चलाने के लिए Accessibility चालू करना होगा। OK दबाकर Accessibility में अनुमति दें।"
        ),
        "okBtn" to mapOf(
            ENGLISH to "OK",
            HINGLISH to "OK",
            HINDI to "OK"
        )
    )
}
