package com.aaqib.vaanisetu.ui

import android.content.Context

/**
 * App UI Language — changes ALL visible UI labels, pill messages, and speech error messages.
 * NEVER alters speech recognition language or command parser. Default: English.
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

    fun t(context: Context, key: String): String {
        val lang = get(context)
        return STRINGS[key]?.get(lang) ?: STRINGS[key]?.get(ENGLISH) ?: key
    }

    private val STRINGS: Map<String, Map<String, String>> = mapOf(
        "engineOnDevice" to mapOf(
            ENGLISH to "On-Device (Offline)",
            HINGLISH to "On-Device (Offline)",
            HINDI to "On-Device (ऑफलाइन)"
        ),
        "engineSystemDefault" to mapOf(
            ENGLISH to "System Default",
            HINGLISH to "System Default",
            HINDI to "सिस्टम डिफ़ॉल्ट"
        ),
        "langBilingual" to mapOf(
            ENGLISH to "Hindi + English (Bilingual)",
            HINGLISH to "Hindi + English (Bilingual)",
            HINDI to "हिंदी + अंग्रेज़ी (Bilingual)"
        ),
        "langEnglish" to mapOf(
            ENGLISH to "Hinglish / English (en-IN)",
            HINGLISH to "Hinglish / English (en-IN)",
            HINDI to "हिंग्लिश / अंग्रेज़ी (en-IN)"
        ),
        "langHindi" to mapOf(
            ENGLISH to "Hindi (hi-IN)",
            HINGLISH to "Hindi (hi-IN)",
            HINDI to "हिंदी (hi-IN)"
        ),
        "settingsTitle" to mapOf(
            ENGLISH to "Settings",
            HINGLISH to "Settings",
            HINDI to "सेटिंग्स"
        ),
        "a11yCardTitle" to mapOf(
            ENGLISH to "Accessibility is off",
            HINGLISH to "Accessibility band hai",
            HINDI to "Accessibility बंद है"
        ),
        "a11yCardButton" to mapOf(
            ENGLISH to "Turn on",
            HINGLISH to "Chalu karo",
            HINDI to "चालू करें"
        ),
        "a11ySettingsButton" to mapOf(
            ENGLISH to "Accessibility settings",
            HINGLISH to "Accessibility settings",
            HINDI to "Accessibility सेटिंग्स"
        ),
        "a11yOn" to mapOf(
            ENGLISH to "On",
            HINGLISH to "Chalu",
            HINDI to "चालू"
        ),
        "a11yOff" to mapOf(
            ENGLISH to "Off",
            HINGLISH to "Band",
            HINDI to "बंद"
        ),
        "tapToSpeak" to mapOf(
            ENGLISH to "Tap to speak",
            HINGLISH to "Bolne ke liye tap karein",
            HINDI to "बोलने के लिए टैप करें"
        ),
        "listening" to mapOf(
            ENGLISH to "Listening...",
            HINGLISH to "Sun raha hai...",
            HINDI to "सुन रहा है..."
        ),
        "pillListening" to mapOf(
            ENGLISH to "Listening...",
            HINGLISH to "Sun raha hai...",
            HINDI to "सुन रहा है..."
        ),
        "pillStopped" to mapOf(
            ENGLISH to "VaaniSetu listening off",
            HINGLISH to "VaaniSetu sunna band",
            HINDI to "VaaniSetu सुनना बंद"
        ),
        "pillHeardPrefix" to mapOf(
            ENGLISH to "Heard: ",
            HINGLISH to "Suna: ",
            HINDI to "सुना: "
        ),
        "pillAllDone" to mapOf(
            ENGLISH to "Done ✓",
            HINGLISH to "Ho gaya ✓",
            HINDI to "सभी स्टेप पूरे ✓"
        ),
        "macrosTitle" to mapOf(
            ENGLISH to "Macros",
            HINGLISH to "Macros",
            HINDI to "मैक्रोज़"
        ),
        "macroEmpty" to mapOf(
            ENGLISH to "No macros yet. Tap + below to add one.",
            HINGLISH to "Abhi koi macro nahi hai. Neeche + dabakar jodein.",
            HINDI to "अभी कोई मैक्रो नहीं है। नीचे + दबाकर जोड़ें।"
        ),
        "macroDialogTitle" to mapOf(
            ENGLISH to "New Macro",
            HINGLISH to "Naya Macro",
            HINDI to "नया मैक्रो"
        ),
        "macroTriggerHint" to mapOf(
            ENGLISH to "Trigger phrase (e.g. Good Morning)",
            HINGLISH to "Trigger naam (jaise Good Morning)",
            HINDI to "ट्रिगर नाम (जैसे: गुड मॉर्निंग)"
        ),
        "macroCommandHint" to mapOf(
            ENGLISH to "Command chain (e.g. YouTube kholo fir search dabao)",
            HINGLISH to "Command chain (jaise YouTube kholo fir search dabao)",
            HINDI to "कमांड (जैसे: यूट्यूब खोलो फिर सर्च दबाओ)"
        ),
        "macroSave" to mapOf(
            ENGLISH to "Save",
            HINGLISH to "Save",
            HINDI to "सेव करें"
        ),
        "macroCancel" to mapOf(
            ENGLISH to "Cancel",
            HINGLISH to "Cancel",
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
        "helpTitle" to mapOf(
            ENGLISH to "Voice Command Guide",
            HINGLISH to "Kya Bol Sakte Hain?",
            HINDI to "वॉइस कमांड गाइड"
        ),
        "guideSub" to mapOf(
            ENGLISH to "Hindi & Hinglish examples",
            HINGLISH to "Hindi aur Hinglish examples",
            HINDI to "हिंदी और हिंग्लिश उदाहरण"
        ),
        "helpClose" to mapOf(
            ENGLISH to "Close",
            HINGLISH to "Band karein",
            HINDI to "बंद करें"
        ),
        "settingsLanguage" to mapOf(
            ENGLISH to "App Language",
            HINGLISH to "App ki Bhasha",
            HINDI to "ऐप की भाषा"
        ),
        "continuous" to mapOf(
            ENGLISH to "Continuous Listening",
            HINGLISH to "Lagatar Sunna",
            HINDI to "लगातार सुनना"
        ),
        "numberBadges" to mapOf(
            ENGLISH to "Number Badges",
            HINGLISH to "Number Badges",
            HINDI to "नंबर बैज"
        ),
        "pillSwitch" to mapOf(
            ENGLISH to "Feedback Pill",
            HINGLISH to "Feedback Pill",
            HINDI to "फीडबैक पिल"
        ),
        "packTitle" to mapOf(
            ENGLISH to "Offline Hindi Pack",
            HINGLISH to "Offline Hindi Pack",
            HINDI to "ऑफलाइन हिंदी पैक"
        ),
        "packInstalled" to mapOf(
            ENGLISH to "Installed (hi-IN ready)",
            HINGLISH to "Installed hai (hi-IN ready)",
            HINDI to "इंस्टॉल है (hi-IN तैयार)"
        ),
        "packNotInstalled" to mapOf(
            ENGLISH to "Not installed",
            HINGLISH to "Install nahi hai",
            HINDI to "इंस्टॉल नहीं है"
        ),
        "packCheck" to mapOf(
            ENGLISH to "Check",
            HINGLISH to "Check",
            HINDI to "जांचें"
        ),
        "packInstall" to mapOf(
            ENGLISH to "Install",
            HINGLISH to "Install",
            HINDI to "इंस्टॉल"
        ),
        "enginePrefix" to mapOf(
            ENGLISH to "Speech Engine",
            HINGLISH to "Speech Engine",
            HINDI to "स्पीच इंजन"
        ),
        "langPrefix" to mapOf(
            ENGLISH to "Voice Recognition",
            HINGLISH to "Voice Recognition",
            HINDI to "वॉइस पहचान भाषा"
        ),
        "enginePickerTitle" to mapOf(
            ENGLISH to "Choose speech engine",
            HINGLISH to "Speech engine chunein",
            HINDI to "स्पीच इंजन चुनें"
        ),
        "langPickerTitle" to mapOf(
            ENGLISH to "Choose voice language",
            HINGLISH to "Voice language chunein",
            HINDI to "वॉइस भाषा चुनें"
        ),
        "uiLangPickerTitle" to mapOf(
            ENGLISH to "Choose app language",
            HINGLISH to "App ki bhasha chunein",
            HINDI to "ऐप की भाषा चुनें"
        ),
        "cancelBtn" to mapOf(
            ENGLISH to "Cancel",
            HINGLISH to "Cancel",
            HINDI to "रद्द करें"
        ),
        "gateMicTitle" to mapOf(
            ENGLISH to "Allow microphone",
            HINGLISH to "Mic ki anumati dein",
            HINDI to "माइक की अनुमति दें"
        ),
        "gateMicMsg" to mapOf(
            ENGLISH to "VaaniSetu runs your phone by voice — it needs microphone access.",
            HINGLISH to "VaaniSetu bolkar phone chalata hai — iske liye mic ki anumati chahiye.",
            HINDI to "VaaniSetu बोलकर फोन चलाता है — इसके लिए माइक की अनुमति चाहिए।"
        ),
        "gateA11yTitle" to mapOf(
            ENGLISH to "Turn on VaaniSetu",
            HINGLISH to "VaaniSetu chalu karein",
            HINDI to "VaaniSetu चालू करें"
        ),
        "gateA11yMsg" to mapOf(
            ENGLISH to "Tap Allow to enable VaaniSetu in Accessibility settings.",
            HINGLISH to "Allow dabakar Accessibility settings mein VaaniSetu chalu karein.",
            HINDI to "Accessibility सेटिंग्स में VaaniSetu चालू करने के लिए अनुमति दें।"
        ),
        "okAllow" to mapOf(
            ENGLISH to "Allow",
            HINGLISH to "Allow",
            HINDI to "अनुमति दें"
        ),
        "a11yDialogTitle" to mapOf(
            ENGLISH to "Turn on VaaniSetu",
            HINGLISH to "VaaniSetu chalu karein",
            HINDI to "VaaniSetu चालू करें"
        ),
        "a11yDialogMsg" to mapOf(
            ENGLISH to "Voice commands need Accessibility permission. Tap OK to open settings.",
            HINGLISH to "Voice commands ke liye Accessibility chahiye. OK dabakar settings kholein.",
            HINDI to "वॉइस कमांड चलाने के लिए Accessibility अनुमति चाहिए। सेटिंग्स खोलने के लिए OK दबाएं।"
        ),
        "okBtn" to mapOf(
            ENGLISH to "OK",
            HINGLISH to "OK",
            HINDI to "OK"
        ),
        // Speech Engine localized errors
        "errNoRecognition" to mapOf(
            ENGLISH to "Speech recognition is not available on this device.",
            HINGLISH to "Is phone mein Speech Recognition uplabdh nahi hai.",
            HINDI to "फोन में Speech Recognition उपलब्ध नहीं है।"
        ),
        "errAudio" to mapOf(
            ENGLISH to "Audio recording error.",
            HINGLISH to "Audio record karne mein samasya aayi.",
            HINDI to "ऑडियो रिकॉर्ड करने में समस्या आई।"
        ),
        "errClient" to mapOf(
            ENGLISH to "Speech client error.",
            HINGLISH to "Speech client error aaya.",
            HINDI to "क्लाइंट स्तर पर त्रुटि हुई।"
        ),
        "errPermission" to mapOf(
            ENGLISH to "Microphone permission is required.",
            HINGLISH to "Mic ki anumati zaroori hai.",
            HINDI to "माइक की अनुमति आवश्यक है।"
        ),
        "errOffline" to mapOf(
            ENGLISH to "Offline pack missing or network error.",
            HINGLISH to "Offline pack nahi mila ya network error hai.",
            HINDI to "ऑफलाइन पैक नहीं मिला या नेटवर्क त्रुटि हुई।"
        ),
        "errNoMatch" to mapOf(
            ENGLISH to "Didn't catch that, please speak clearly.",
            HINGLISH to "Awaaz samajh nahi aayi, thoda saaf bolein.",
            HINDI to "कोई आवाज़ समझ नहीं आई, थोड़ा साफ और पास से बोलें।"
        ),
        "errBusy" to mapOf(
            ENGLISH to "Speech engine is busy, retrying...",
            HINGLISH to "Speech engine busy hai, dobara koshish kar raha hai...",
            HINDI to "स्पीच इंजन व्यस्त है, एक सेकंड बाद प्रयास करें।"
        ),
        "errServer" to mapOf(
            ENGLISH to "Speech service error.",
            HINGLISH to "Speech service error aaya.",
            HINDI to "स्पीच सर्विस से त्रुटि मिली।"
        ),
        "errTimeout" to mapOf(
            ENGLISH to "No speech heard.",
            HINGLISH to "Koi awaaz sunai nahi di.",
            HINDI to "कोई आवाज़ सुनाई नहीं दी।"
        ),
        "errDisconnected" to mapOf(
            ENGLISH to "Reconnecting speech service...",
            HINGLISH to "Speech service dobara connect ho rahi hai...",
            HINDI to "कनेक्शन टूट गया है, फिर से प्रयास कर रहा हूँ।"
        ),
        "errLangUnsupported" to mapOf(
            ENGLISH to "Hindi (hi-IN) is not supported on this engine.",
            HINGLISH to "Is engine mein Hindi (hi-IN) supported nahi hai.",
            HINDI to "इस इंजन में हिंदी (hi-IN) समर्थित नहीं है।"
        ),
        "errLangUnavailable" to mapOf(
            ENGLISH to "Offline Hindi pack not downloaded. Check Settings.",
            HINGLISH to "Offline Hindi pack download nahi hai. Settings check karein.",
            HINDI to "ऑन-डिवाइस हिंदी पैक डाउनलोड नहीं है। सेटिंग्स जांचें।"
        ),
        "errGeneric" to mapOf(
            ENGLISH to "Speech error (code %d)",
            HINGLISH to "Speech error (code %d)",
            HINDI to "अज्ञात त्रुटि (कोड: %d)"
        ),
        "debugLogTitle" to mapOf(
            ENGLISH to "Debug Log",
            HINGLISH to "Debug Log",
            HINDI to "डिबग लॉग"
        ),
        "debugLogSub" to mapOf(
            ENGLISH to "Inspect heard commands & results",
            HINGLISH to "Suna gaya text aur action dekhein",
            HINDI to "सुने गए कमांड और नतीजे देखें"
        ),
        "debugLogEmpty" to mapOf(
            ENGLISH to "No logs yet. Speak a command to record here.",
            HINGLISH to "Abhi koi log nahi hai. Koi command bolkar dekhein.",
            HINDI to "अभी कोई लॉग नहीं है। कोई कमांड बोलकर देखें।"
        ),
        "debugLogCopy" to mapOf(
            ENGLISH to "Copy",
            HINGLISH to "Copy",
            HINDI to "कॉपी करें"
        ),
        "debugLogCopied" to mapOf(
            ENGLISH to "Logs copied to clipboard",
            HINGLISH to "Logs clipboard par copy ho gaye",
            HINDI to "लॉग कॉपी हो गए"
        ),
        "debugLogClear" to mapOf(
            ENGLISH to "Clear",
            HINGLISH to "Saaf karein",
            HINDI to "साफ़ करें"
        ),
        "debugLogClose" to mapOf(
            ENGLISH to "Close",
            HINGLISH to "Band karein",
            HINDI to "बंद करें"
        ),
        "setupDoctorTitle" to mapOf(
            ENGLISH to "Setup Doctor",
            HINGLISH to "Setup Doctor",
            HINDI to "सेटअप डॉक्टर"
        ),
        "setupDoctorSub" to mapOf(
            ENGLISH to "Check mic, permissions & battery health",
            HINGLISH to "Mic, permissions aur battery ki haalat dekhein",
            HINDI to "माइक, परमिशन और बैटरी की हालत जांचें"
        ),
        "docPass" to mapOf(
            ENGLISH to "OK",
            HINGLISH to "Sahi",
            HINDI to "सही"
        ),
        "docFail" to mapOf(
            ENGLISH to "Action needed",
            HINGLISH to "Theek karein",
            HINDI to "ठीक करें"
        ),
        "docWarn" to mapOf(
            ENGLISH to "Check One UI",
            HINGLISH to "One UI check karein",
            HINDI to "One UI जांचें"
        ),
        "docItemMic" to mapOf(
            ENGLISH to "Microphone permission",
            HINGLISH to "Microphone permission",
            HINDI to "माइक परमिशन"
        ),
        "docItemA11y" to mapOf(
            ENGLISH to "Accessibility service",
            HINGLISH to "Accessibility service",
            HINDI to "Accessibility सेवा"
        ),
        "docItemNotif" to mapOf(
            ENGLISH to "Notifications & Stop button",
            HINGLISH to "Notifications aur Stop button",
            HINDI to "नोटिफिकेशन और Stop बटन"
        ),
        "docItemHindiPack" to mapOf(
            ENGLISH to "Offline Hindi speech pack",
            HINGLISH to "Offline Hindi speech pack",
            HINDI to "ऑफलाइन हिंदी स्पीच पैक"
        ),
        "docItemBattery" to mapOf(
            ENGLISH to "Battery unrestricted",
            HINGLISH to "Battery unrestricted",
            HINDI to "बैटरी बिना रोक-टोक"
        ),
        "docBatteryNote" to mapOf(
            ENGLISH to "In App Info: keep 'Pause app activity if unused' OFF & Battery Unrestricted.",
            HINGLISH to "App Info mein 'Pause app activity if unused' OFF aur Battery Unrestricted rakhein.",
            HINDI to "App Info में 'Pause app activity if unused' बंद और Battery Unrestricted रखें।"
        ),
        "docOpenAppInfo" to mapOf(
            ENGLISH to "App Info",
            HINGLISH to "App Info",
            HINDI to "App Info खोलें"
        ),
        "onlineSpeechSwitch" to mapOf(
            ENGLISH to "Online Voice (Better Hinglish)",
            HINGLISH to "Online Voice (Behtar Hinglish)",
            HINDI to "ऑनलाइन वॉइस (बेहतर हिंदी+इंग्लिश)"
        ),
        "onlineSpeechOverride" to mapOf(
            ENGLISH to "Online Cloud (Override)",
            HINGLISH to "Online Cloud (Override)",
            HINDI to "ऑनलाइन क्लाउड (सक्रिय)"
        )
    )
}
