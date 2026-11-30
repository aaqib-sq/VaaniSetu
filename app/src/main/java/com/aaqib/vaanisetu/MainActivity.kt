package com.aaqib.vaanisetu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.macro.Macro
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.ui.DottedOrbView
import com.aaqib.vaanisetu.ui.UiLanguage
import com.aaqib.vaanisetu.voice.OfflinePackChecker
import com.aaqib.vaanisetu.voice.SpeechEngineConfig

/**
 * Stage C Minimal AMOLED UI — 3 tabs (Mic | Macros | Settings) + slim
 * floating bottom nav pill. Header: "VaaniSetu" + "?" (sample commands).
 * Mic tab: DottedOrbView (tap = bolna), Accessibility card sirf jab
 * service band ho. Macros: One UI cards + gradient "+" dialog form.
 * Settings: Service & Speech / Behavior / App Language groups.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var btnHelp: ImageButton
    private lateinit var tabMic: ScrollView
    private lateinit var tabMacros: ScrollView
    private lateinit var tabSettings: ScrollView
    private lateinit var cardAccessibility: LinearLayout
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnAccessibility: Button
    private lateinit var orbView: DottedOrbView
    private lateinit var tvListeningState: TextView
    private lateinit var tvLiveLabel: TextView
    private lateinit var tvFinalLabel: TextView
    private lateinit var tvLogLabel: TextView
    private lateinit var tvPartialResult: TextView
    private lateinit var tvFinalResult: TextView
    private lateinit var tvStepLog: TextView
    private lateinit var tvMacrosTitle: TextView
    private lateinit var llMacroList: LinearLayout
    private lateinit var btnAddMacro: Button
    private lateinit var tvSettingsServiceTitle: TextView
    private lateinit var tvSettingsBehaviorTitle: TextView
    private lateinit var tvSettingsLanguageTitle: TextView
    private lateinit var btnAccessibilitySettings: Button
    private lateinit var btnSpeechEngine: Button
    private lateinit var btnLanguageMode: Button
    private lateinit var btnUiLanguage: Button
    private lateinit var tvPackStatus: TextView
    private lateinit var btnDownloadModel: Button
    private lateinit var swContinuous: Switch
    private lateinit var swNumberBadges: Switch
    private lateinit var swFeedbackPill: Switch
    private lateinit var btnNavMic: ImageButton
    private lateinit var btnNavMacros: ImageButton
    private lateinit var btnNavSettings: ImageButton

    private var currentTab = 0

    /** Dialog se Settings kholi ho to wapas aate hi mic auto-start karo. */
    private var autoStartAfterSettings = false

    /** Permission-First Gate ka popup — ek waqt mein ek hi dikhe. */
    private var permissionGateDialog: AlertDialog? = null

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (VaaniAccessibilityService.isEnabled(this)) {
                VaaniAccessibilityService.toggleListeningFromExternal()
            }
        } else {
            tvListeningState.text = "स्थिति: माइक की अनुमति नहीं दी गई"
        }
        // Mic mila to Accessibility gate, na mila to mic gate phir se.
        checkPermissionGate()
    }

    /** Android 13+ notification अनुमति — na mile to bhi app waise hi chalegi. */
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Koi action nahi — notification sirf shortcut ke liye hai */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Stage C AMOLED — kaale bars, halke (light) icons nahi.
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = false
        setContentView(R.layout.activity_main)

        btnHelp = findViewById(R.id.btnHelp)
        tabMic = findViewById(R.id.tabMic)
        tabMacros = findViewById(R.id.tabMacros)
        tabSettings = findViewById(R.id.tabSettings)
        cardAccessibility = findViewById(R.id.cardAccessibility)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        orbView = findViewById(R.id.orbView)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvLiveLabel = findViewById(R.id.tvLiveLabel)
        tvFinalLabel = findViewById(R.id.tvFinalLabel)
        tvLogLabel = findViewById(R.id.tvLogLabel)
        tvPartialResult = findViewById(R.id.tvPartialResult)
        tvFinalResult = findViewById(R.id.tvFinalResult)
        tvStepLog = findViewById(R.id.tvStepLog)
        tvMacrosTitle = findViewById(R.id.tvMacrosTitle)
        llMacroList = findViewById(R.id.llMacroList)
        btnAddMacro = findViewById(R.id.btnAddMacro)
        tvSettingsServiceTitle = findViewById(R.id.tvSettingsServiceTitle)
        tvSettingsBehaviorTitle = findViewById(R.id.tvSettingsBehaviorTitle)
        tvSettingsLanguageTitle = findViewById(R.id.tvSettingsLanguageTitle)
        btnAccessibilitySettings = findViewById(R.id.btnAccessibilitySettings)
        btnSpeechEngine = findViewById(R.id.btnSpeechEngine)
        btnLanguageMode = findViewById(R.id.btnLanguageMode)
        btnUiLanguage = findViewById(R.id.btnUiLanguage)
        tvPackStatus = findViewById(R.id.tvPackStatus)
        btnDownloadModel = findViewById(R.id.btnDownloadModel)
        swContinuous = findViewById(R.id.swContinuous)
        swNumberBadges = findViewById(R.id.swNumberBadges)
        swFeedbackPill = findViewById(R.id.swFeedbackPill)
        btnNavMic = findViewById(R.id.btnNavMic)
        btnNavMacros = findViewById(R.id.btnNavMacros)
        btnNavSettings = findViewById(R.id.btnNavSettings)

        btnHelp.setOnClickListener {
            showHelpDialog()
        }

        btnNavMic.setOnClickListener { showTab(0) }
        btnNavMacros.setOnClickListener { showTab(1) }
        btnNavSettings.setOnClickListener { showTab(2) }

        orbView.setOnClickListener {
            handleListenClick()
        }

        btnDownloadModel.setOnClickListener {
            val msg = OfflinePackChecker.triggerHindiDownloadOrOpenSettings(this)
            tvListeningState.text = msg
            refreshPackStatus()
        }

        btnSpeechEngine.setOnClickListener {
            showEnginePickerDialog()
        }

        btnLanguageMode.setOnClickListener {
            showLanguagePickerDialog()
        }

        btnUiLanguage.setOnClickListener {
            showUiLanguageDialog()
        }

        btnAccessibility.setOnClickListener {
            openAccessibilitySettings()
        }

        btnAccessibilitySettings.setOnClickListener {
            openAccessibilitySettings()
        }

        swContinuous.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setContinuousEnabled(this, checked)
            appendStepLog(
                if (checked) "लगातार सुनना चालू ✓ — हर कमांड के बाद सुनता रहेगा।"
                else "लगातार सुनना बंद — एक कमांड के बाद माइक बंद हो जाएगा।"
            )
        }

        swNumberBadges.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setNumberBadgesEnabled(this, checked)
            if (!checked) {
                VaaniAccessibilityService.hideNumberOverlay()
            }
            appendStepLog(
                if (checked) "नंबर बैज चालू ✓ — \"नंबर दिखाओ\" पर नंबर दिखेंगे।"
                else "नंबर बैज बंद — नंबर अब नहीं दिखेंगे।"
            )
        }

        swFeedbackPill.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setFeedbackPillEnabled(this, checked)
            appendStepLog(
                if (checked) "फीडबैक पिल चालू ✓"
                else "फीडबैक पिल बंद — ऊपर की पिल अब नहीं दिखेगी।"
            )
        }

        btnAddMacro.setOnClickListener {
            showAddMacroDialog()
        }

        applyUiLanguage()
        showTab(0)
        refreshPackStatus()
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
        refreshNumberBadgesSwitch()
        refreshPillSwitch()
        refreshMacroList()
        refreshSpeechButtons()
        requestNotificationPermissionIfNeeded()
        // Tile/Shortcut se aaye ho to OK popup onResume ke gate se dikhega.
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        orbView.setActive(true)
        VaaniAccessibilityService.onStepLog = { step ->
            runOnUiThread { appendStepLog(step) }
        }
        VaaniAccessibilityService.onServiceListeningChanged = { listening ->
            runOnUiThread { syncListeningUi(listening) }
        }
        VaaniAccessibilityService.onServicePartialText = { partial ->
            runOnUiThread { tvPartialResult.text = partial }
        }
        VaaniAccessibilityService.onServiceFinalText = { text ->
            runOnUiThread { tvFinalResult.text = text }
        }
        // Pack check sirf onCreate mein — har onResume par chalane se
        // sakriya speech connection toot sakta hai.
        applyUiLanguage()
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
        refreshNumberBadgesSwitch()
        refreshPillSwitch()
        refreshMacroList()
        refreshSpeechButtons()
        syncListeningUi(VaaniAccessibilityService.isListening())
        // Settings se parmission dekar laute ho to mic apne aap shuru karo.
        if (autoStartAfterSettings) {
            autoStartAfterSettings = false
            if (VaaniAccessibilityService.isEnabled(this) &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                VaaniAccessibilityService.toggleListeningFromExternal()
                appendStepLog("Accessibility चालू हो गई — सुनना शुरू ✓")
            }
        }
        // Permission-First Gate — har baar khulne par check karo.
        checkPermissionGate()
    }

    override fun onDestroy() {
        permissionGateDialog?.dismiss()
        permissionGateDialog = null
        super.onDestroy()
    }

    /**
     * Permission-First Gate — Mic ya Accessibility mein se koi bhi अनुमति
     * na mile to main screen ke upar non-cancelable dark popup dikhao.
     * Pehle mic ki अनुमति, phir Accessibility. Dono milte hi popup khud
     * hat jata hai. "बंद करें" se user popup hata sakta hai (agla onResume
     * phir check karega) — user kabhi atakega nahi.
     */
    private fun checkPermissionGate() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val a11yEnabled = VaaniAccessibilityService.isEnabled(this)
        // Dono अनुमतियां mil gayi — popup khud hat jaye, app khul jaye.
        if (hasMic && a11yEnabled) {
            permissionGateDialog?.dismiss()
            permissionGateDialog = null
            return
        }
        // Popup pehle se dikh raha ho to dobara mat banao.
        if (permissionGateDialog?.isShowing == true) return
        // Dark dialog theme — system light/dark se farq nahi padta.
        val builder = AlertDialog.Builder(
            this, android.R.style.Theme_Material_Dialog_Alert
        ).setCancelable(false)
        if (!hasMic) {
            builder.setTitle(UiLanguage.t(this, "gateMicTitle"))
                .setMessage(UiLanguage.t(this, "gateMicMsg"))
                .setPositiveButton(UiLanguage.t(this, "okAllow")) { _, _ ->
                    permissionGateDialog = null
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
        } else {
            builder.setTitle(UiLanguage.t(this, "gateA11yTitle"))
                .setMessage(UiLanguage.t(this, "gateA11yMsg"))
                .setPositiveButton(UiLanguage.t(this, "okAllow")) { _, _ ->
                    permissionGateDialog = null
                    autoStartAfterSettings = true
                    openAccessibilitySettings()
                }
        }
        builder.setNegativeButton(UiLanguage.t(this, "helpClose")) { _, _ ->
            permissionGateDialog = null
        }
        permissionGateDialog = builder.show()
    }

    override fun onPause() {
        orbView.setActive(false)
        VaaniAccessibilityService.onStepLog = null
        VaaniAccessibilityService.onServiceListeningChanged = null
        VaaniAccessibilityService.onServicePartialText = null
        VaaniAccessibilityService.onServiceFinalText = null
        super.onPause()
    }

    // ---- Tabs + bottom nav ----

    private fun showTab(index: Int) {
        currentTab = index
        tabMic.visibility = if (index == 0) View.VISIBLE else View.GONE
        tabMacros.visibility = if (index == 1) View.VISIBLE else View.GONE
        tabSettings.visibility = if (index == 2) View.VISIBLE else View.GONE
        val selected = Color.parseColor("#8FA8FF")
        val muted = Color.parseColor("#8C95AD")
        btnNavMic.setColorFilter(if (index == 0) selected else muted)
        btnNavMacros.setColorFilter(if (index == 1) selected else muted)
        btnNavSettings.setColorFilter(if (index == 2) selected else muted)
    }

    /** "?" — sample voice commands wala dark dialog. */
    private fun showHelpDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(UiLanguage.t(this, "helpTitle"))
            .setMessage(
                "यूट्यूब खोलो\nनंबर दिखाओ\nनीचे जाओ\n" +
                    "नोटिफिकेशन दिखाओ\nरीसेंट ऐप्स\n" +
                    "यूट्यूब बंद करो\nसुनना बंद करो"
            )
            .setPositiveButton(UiLanguage.t(this, "helpClose"), null)
            .show()
    }

    // ---- UI language ----

    private fun applyUiLanguage() {
        tvLiveLabel.text = UiLanguage.t(this, "liveLabel")
        tvFinalLabel.text = UiLanguage.t(this, "finalLabel")
        tvLogLabel.text = UiLanguage.t(this, "logLabel")
        tvMacrosTitle.text = UiLanguage.t(this, "macrosTitle")
        tvSettingsServiceTitle.text = UiLanguage.t(this, "settingsService")
        tvSettingsBehaviorTitle.text = UiLanguage.t(this, "settingsBehavior")
        tvSettingsLanguageTitle.text = UiLanguage.t(this, "settingsLanguage")
        swContinuous.text = UiLanguage.t(this, "continuous")
        swNumberBadges.text = UiLanguage.t(this, "numberBadges")
        swFeedbackPill.text = UiLanguage.t(this, "pillSwitch")
        btnAccessibilitySettings.text =
            UiLanguage.t(this, "a11ySettingsButton")
        btnUiLanguage.text = UiLanguage.t(this, "uiLangPrefix") +
            UiLanguage.label(UiLanguage.get(this))
        refreshSpeechButtons()
        syncListeningUi(VaaniAccessibilityService.isListening())
    }

    private fun showUiLanguageDialog() {
        val modes = listOf(
            UiLanguage.ENGLISH,
            UiLanguage.HINGLISH,
            UiLanguage.HINDI
        )
        val labels = modes.map { UiLanguage.label(it) }.toTypedArray()
        val checked = modes.indexOf(UiLanguage.get(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(UiLanguage.t(this, "uiLangPickerTitle"))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                UiLanguage.set(this, modes[which])
                applyUiLanguage()
                refreshPackStatus()
                dialog.dismiss()
            }
            .setNegativeButton(UiLanguage.t(this, "cancelBtn"), null)
            .show()
    }

    // ---- Listening UI (orb + status) ----

    private fun syncListeningUi(listening: Boolean) {
        orbView.setListening(listening)
        tvListeningState.text = if (listening) {
            UiLanguage.t(this, "listening")
        } else {
            UiLanguage.t(this, "tapToSpeak")
        }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun refreshPackStatus() {
        OfflinePackChecker.check(this) { status ->
            runOnUiThread {
                tvPackStatus.text = status.summaryHindi
                if (status.isHindiInstalled) {
                    btnDownloadModel.isEnabled = false
                    btnDownloadModel.text = UiLanguage.t(this, "packReady")
                } else {
                    btnDownloadModel.isEnabled = true
                    btnDownloadModel.text = UiLanguage.t(this, "packDownload")
                }
            }
        }
    }

    private fun refreshAccessibilityStatus() {
        val enabled = VaaniAccessibilityService.isEnabled(this)
        // Setup card sirf jab service band ho — chalu ho to chhupa rahe.
        cardAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE
        tvAccessibilityStatus.text = UiLanguage.t(this, "a11yCardTitle")
        btnAccessibility.text = UiLanguage.t(this, "a11yCardButton")
    }

    // ---- Speech engine + language picker ----

    private fun refreshSpeechButtons() {
        btnSpeechEngine.text = UiLanguage.t(this, "enginePrefix") +
            SpeechEngineConfig.engineLabel(this, SpeechEngineConfig.getEngineId(this))
        btnLanguageMode.text = UiLanguage.t(this, "langPrefix") +
            SpeechEngineConfig.languageLabel(SpeechEngineConfig.getLanguageMode(this))
    }

    private fun showEnginePickerDialog() {
        val options = SpeechEngineConfig.listEngines(this)
        val labels = options.map { it.label }.toTypedArray()
        val current = SpeechEngineConfig.getEngineId(this)
        val checked = options.indexOfFirst { it.id == current }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(UiLanguage.t(this, "enginePickerTitle"))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setEngineId(this, options[which].id)
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
                appendStepLog("स्पीच इंजन बदला: ${options[which].label} ✓")
                dialog.dismiss()
            }
            .setNegativeButton(UiLanguage.t(this, "cancelBtn"), null)
            .show()
    }

    private fun showLanguagePickerDialog() {
        val modes = listOf(
            SpeechEngineConfig.LANG_HINDI,
            SpeechEngineConfig.LANG_BILINGUAL,
            SpeechEngineConfig.LANG_ENGLISH
        )
        val labels = modes.map { SpeechEngineConfig.languageLabel(it) }.toTypedArray()
        val checked = modes.indexOf(SpeechEngineConfig.getLanguageMode(this))
            .coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(UiLanguage.t(this, "langPickerTitle"))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setLanguageMode(this, modes[which])
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
                appendStepLog("भाषा मोड बदला: ${labels[which]} ✓")
                dialog.dismiss()
            }
            .setNegativeButton(UiLanguage.t(this, "cancelBtn"), null)
            .show()
    }

    // ---- Behavior switches ----

    private fun refreshContinuousSwitch() {
        val enabled = VaaniAccessibilityService.isContinuousEnabled(this)
        if (swContinuous.isChecked != enabled) {
            swContinuous.isChecked = enabled
        }
    }

    private fun refreshNumberBadgesSwitch() {
        val enabled = VaaniAccessibilityService.isNumberBadgesEnabled(this)
        if (swNumberBadges.isChecked != enabled) {
            swNumberBadges.isChecked = enabled
        }
    }

    private fun refreshPillSwitch() {
        val enabled = VaaniAccessibilityService.isFeedbackPillEnabled(this)
        if (swFeedbackPill.isChecked != enabled) {
            swFeedbackPill.isChecked = enabled
        }
    }

    // ---- Voice command (poore app mein ek hi mic engine — service wala) ----

    private fun appendStepLog(line: String) {
        tvStepLog.append("$line\n")
    }

    // ---- Custom macros ----

    /** "+" gradient button — dark dialog form (Trigger + Command + Save). */
    private fun showAddMacroDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        val etTrigger = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroTriggerHint")
            setTextColor(Color.parseColor("#F4F6FC"))
            setHintTextColor(Color.parseColor("#8C95AD"))
        }
        val etChain = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroCommandHint")
            setTextColor(Color.parseColor("#F4F6FC"))
            setHintTextColor(Color.parseColor("#8C95AD"))
            setPadding(0, dp(12), 0, 0)
        }
        container.addView(etTrigger)
        container.addView(etChain)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(UiLanguage.t(this, "macroDialogTitle"))
            .setView(container)
            .setPositiveButton(UiLanguage.t(this, "macroSave")) { _, _ ->
                val trigger = etTrigger.text.toString().trim()
                val chain = etChain.text.toString().trim()
                if (trigger.isEmpty() || chain.isEmpty()) {
                    appendStepLog("मैक्रो जोड़ने के लिए नाम और कमांड दोनों लिखें।")
                    return@setPositiveButton
                }
                MacroStore.save(this, trigger, chain)
                refreshMacroList()
                appendStepLog("मैक्रो जुड़ गया ✓ — \"$trigger\" बोलते ही चलेगा।")
            }
            .setNegativeButton(UiLanguage.t(this, "macroCancel"), null)
            .show()
    }

    private fun refreshMacroList() {
        llMacroList.removeAllViews()
        val macros = MacroStore.loadAll(this)
        if (macros.isEmpty()) {
            val empty = TextView(this).apply {
                text = UiLanguage.t(this@MainActivity, "macroEmpty")
                textSize = 13f
                setTextColor(Color.parseColor("#8C95AD"))
            }
            llMacroList.addView(empty)
            return
        }
        for (macro in macros) {
            llMacroList.addView(macroRow(macro))
        }
    }

    private fun macroRow(macro: Macro): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_macro_card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val label = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            text = "\"${macro.triggerPhrase}\"\n${macro.commandChain}"
            textSize = 14f
            setTextColor(Color.parseColor("#F4F6FC"))
        }
        val btnTest = Button(this).apply {
            text = UiLanguage.t(this@MainActivity, "testBtn")
            backgroundTintList =
                ColorStateList.valueOf(Color.parseColor("#141824"))
            setTextColor(Color.parseColor("#8FA8FF"))
            setOnClickListener { testMacro(macro) }
        }
        val btnDelete = Button(this).apply {
            text = "×"
            textSize = 18f
            backgroundTintList =
                ColorStateList.valueOf(Color.parseColor("#141824"))
            setTextColor(Color.parseColor("#8C95AD"))
            setOnClickListener { showDeleteMacroDialog(macro) }
        }
        row.addView(label)
        row.addView(btnTest)
        row.addView(btnDelete)
        return row
    }

    /** "×" — pehle confirmation, tabhi MacroStore.delete(...). */
    private fun showDeleteMacroDialog(macro: Macro) {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(UiLanguage.t(this, "macroDeleteTitle"))
            .setMessage(
                String.format(
                    UiLanguage.t(this, "macroDeleteMsg"), macro.triggerPhrase
                )
            )
            .setPositiveButton(UiLanguage.t(this, "macroDeleteYes")) { _, _ ->
                MacroStore.delete(this, macro.id)
                refreshMacroList()
                appendStepLog("मैक्रो हट गया: \"${macro.triggerPhrase}\"")
            }
            .setNegativeButton(UiLanguage.t(this, "macroCancel"), null)
            .show()
    }

    private fun testMacro(macro: Macro) {
        tvStepLog.text = ""
        appendStepLog("मैक्रो टेस्ट: \"${macro.triggerPhrase}\"")
        val commands = HindiCommandParser.parseChain(macro.commandChain)
        VaaniAccessibilityService.runChain(commands) { step ->
            runOnUiThread { appendStepLog(step) }
        }
    }

    private fun handleListenClick() {
        if (!VaaniAccessibilityService.isEnabled(this)) {
            showAccessibilityPromptDialog()
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        tvPartialResult.text = "—"
        VaaniAccessibilityService.toggleListeningFromExternal()
    }

    /** Accessibility band ho to Voice Access jaisa saaf dialog dikhao. */
    private fun showAccessibilityPromptDialog() {
        AlertDialog.Builder(this)
            .setTitle(UiLanguage.t(this, "a11yDialogTitle"))
            .setMessage(UiLanguage.t(this, "a11yDialogMsg"))
            .setPositiveButton(UiLanguage.t(this, "okBtn")) { _, _ ->
                autoStartAfterSettings = true
                openAccessibilitySettings()
            }
            .setNegativeButton(UiLanguage.t(this, "cancelBtn"), null)
            .show()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
