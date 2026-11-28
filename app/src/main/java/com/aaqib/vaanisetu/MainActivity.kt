package com.aaqib.vaanisetu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.macro.Macro
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.voice.OfflinePackChecker
import com.aaqib.vaanisetu.voice.SpeechEngineConfig

class MainActivity : AppCompatActivity() {

    private lateinit var tvPackStatus: TextView
    private lateinit var btnDownloadModel: Button
    private lateinit var btnSpeechEngine: Button
    private lateinit var btnLanguageMode: Button
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnAccessibility: Button
    private lateinit var swContinuous: Switch
    private lateinit var btnListen: Button
    private lateinit var tvListeningState: TextView
    private lateinit var tvPartialResult: TextView
    private lateinit var tvFinalResult: TextView
    private lateinit var tvStepLog: TextView
    private lateinit var etMacroTrigger: EditText
    private lateinit var etMacroCommand: EditText
    private lateinit var btnAddMacro: Button
    private lateinit var llMacroList: LinearLayout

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
        setContentView(R.layout.activity_main)

        tvPackStatus = findViewById(R.id.tvPackStatus)
        btnDownloadModel = findViewById(R.id.btnDownloadModel)
        btnSpeechEngine = findViewById(R.id.btnSpeechEngine)
        btnLanguageMode = findViewById(R.id.btnLanguageMode)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        swContinuous = findViewById(R.id.swContinuous)
        btnListen = findViewById(R.id.btnListen)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvPartialResult = findViewById(R.id.tvPartialResult)
        tvFinalResult = findViewById(R.id.tvFinalResult)
        tvStepLog = findViewById(R.id.tvStepLog)
        etMacroTrigger = findViewById(R.id.etMacroTrigger)
        etMacroCommand = findViewById(R.id.etMacroCommand)
        btnAddMacro = findViewById(R.id.btnAddMacro)
        llMacroList = findViewById(R.id.llMacroList)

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

        btnAccessibility.setOnClickListener {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }

        swContinuous.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setContinuousEnabled(this, checked)
            appendStepLog(
                if (checked) "लगातार सुनना चालू ✓ — हर कमांड के बाद सुनता रहेगा।"
                else "लगातार सुनना बंद — एक कमांड के बाद माइक बंद हो जाएगा।"
            )
        }

        btnAddMacro.setOnClickListener {
            addMacroFromInputs()
        }

        btnListen.setOnClickListener {
            handleListenClick()
        }

        refreshPackStatus()
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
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
        VaaniAccessibilityService.onStepLog = { step ->
            runOnUiThread { appendStepLog(step) }
        }
        VaaniAccessibilityService.onServiceListeningChanged = { listening ->
            runOnUiThread {
                btnListen.text = if (listening) {
                    "सुन रहा है... (रोकने के लिए दबाएं)"
                } else {
                    "माइक दबाकर बोलें (Tap-to-Listen)"
                }
                tvListeningState.text = if (listening) {
                    "स्थिति: सुन रहा है..."
                } else {
                    "स्थिति: तैयार"
                }
            }
        }
        VaaniAccessibilityService.onServicePartialText = { partial ->
            runOnUiThread { tvPartialResult.text = partial }
        }
        VaaniAccessibilityService.onServiceFinalText = { text ->
            runOnUiThread { tvFinalResult.text = text }
        }
        // Pack check sirf onCreate mein — har onResume par chalane se
        // sakriya speech connection toot sakta hai.
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
        refreshMacroList()
        refreshSpeechButtons()
        btnListen.text = if (VaaniAccessibilityService.isListening()) {
            "सुन रहा है... (रोकने के लिए दबाएं)"
        } else {
            "माइक दबाकर बोलें (Tap-to-Listen)"
        }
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
            builder.setTitle("माइक की अनुमति दें")
                .setMessage(
                    "वाणीसेतु बोलकर फोन चलाता है — इसके लिए माइक की अनुमति चाहिए।"
                )
                .setPositiveButton("OK (अनुमति दें)") { _, _ ->
                    permissionGateDialog = null
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
        } else {
            builder.setTitle("वाणीसेतु चालू करें")
                .setMessage("वाणीसेतु चालू करें — OK दबाकर Accessibility में अनुमति दें")
                .setPositiveButton("OK (अनुमति दें)") { _, _ ->
                    permissionGateDialog = null
                    autoStartAfterSettings = true
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                }
        }
        builder.setNegativeButton("बंद करें") { _, _ ->
            permissionGateDialog = null
        }
        permissionGateDialog = builder.show()
    }

    override fun onPause() {
        VaaniAccessibilityService.onStepLog = null
        VaaniAccessibilityService.onServiceListeningChanged = null
        VaaniAccessibilityService.onServicePartialText = null
        VaaniAccessibilityService.onServiceFinalText = null
        super.onPause()
    }

    private fun refreshPackStatus() {
        OfflinePackChecker.check(this) { status ->
            runOnUiThread {
                tvPackStatus.text = status.summaryHindi
                if (status.isHindiInstalled) {
                    btnDownloadModel.isEnabled = false
                    btnDownloadModel.text = "ऑन-डिवाइस हिंदी पैक तैयार है ✓"
                } else {
                    btnDownloadModel.isEnabled = true
                    btnDownloadModel.text = "ऑन-डिवाइस हिंदी पैक डाउनलोड / जांचें"
                }
            }
        }
    }

    private fun refreshAccessibilityStatus() {
        val enabled = VaaniAccessibilityService.isEnabled(this)
        tvAccessibilityStatus.text = if (enabled) {
            "Accessibility सेवा: चालू ✓ — वॉइस कमांड से फोन चलेगा"
        } else {
            "Accessibility सेवा: बंद है — वॉइस कमांड चलाने के लिए चालू करें"
        }
        btnAccessibility.text = if (enabled) {
            "Accessibility सेटिंग्स खोलें"
        } else {
            "Accessibility चालू करें"
        }
    }

    // ---- Speech engine + language picker ----

    private fun refreshSpeechButtons() {
        btnSpeechEngine.text =
            "स्पीच इंजन: ${SpeechEngineConfig.engineLabel(this, SpeechEngineConfig.getEngineId(this))}"
        btnLanguageMode.text =
            "भाषा मोड: ${SpeechEngineConfig.languageLabel(SpeechEngineConfig.getLanguageMode(this))}"
    }

    private fun showEnginePickerDialog() {
        val options = SpeechEngineConfig.listEngines(this)
        val labels = options.map { it.label }.toTypedArray()
        val current = SpeechEngineConfig.getEngineId(this)
        val checked = options.indexOfFirst { it.id == current }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("स्पीच इंजन चुनें")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setEngineId(this, options[which].id)
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
                appendStepLog("स्पीच इंजन बदला: ${options[which].label} ✓")
                dialog.dismiss()
            }
            .setNegativeButton("रद्द करें", null)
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
            .setTitle("भाषा मोड चुनें")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setLanguageMode(this, modes[which])
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
                appendStepLog("भाषा मोड बदला: ${labels[which]} ✓")
                dialog.dismiss()
            }
            .setNegativeButton("रद्द करें", null)
            .show()
    }

    // ---- Continuous listening switch ----

    private fun refreshContinuousSwitch() {
        val enabled = VaaniAccessibilityService.isContinuousEnabled(this)
        if (swContinuous.isChecked != enabled) {
            swContinuous.isChecked = enabled
        }
    }

    // ---- Voice command (poore app mein ek hi mic engine — service wala) ----

    private fun appendStepLog(line: String) {
        tvStepLog.append("$line\n")
    }

    // ---- Custom macros ----

    private fun addMacroFromInputs() {
        val trigger = etMacroTrigger.text.toString().trim()
        val chain = etMacroCommand.text.toString().trim()
        if (trigger.isEmpty() || chain.isEmpty()) {
            appendStepLog("मैक्रो जोड़ने के लिए नाम और कमांड दोनों लिखें।")
            return
        }
        MacroStore.save(this, trigger, chain)
        etMacroTrigger.text.clear()
        etMacroCommand.text.clear()
        refreshMacroList()
        appendStepLog("मैक्रो जुड़ गया ✓ — \"$trigger\" बोलते ही चलेगा।")
    }

    private fun refreshMacroList() {
        llMacroList.removeAllViews()
        val macros = MacroStore.loadAll(this)
        if (macros.isEmpty()) {
            val empty = TextView(this).apply {
                text = "अभी कोई मैक्रो नहीं है। ऊपर से जोड़ें।"
                textSize = 13f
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
            setPadding(0, 8, 0, 8)
        }
        val label = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            text = "\"${macro.triggerPhrase}\"\n${macro.commandChain}"
            textSize = 14f
        }
        val btnTest = Button(this).apply {
            text = "टेस्ट"
            setOnClickListener { testMacro(macro) }
        }
        val btnDelete = Button(this).apply {
            text = "हटाएं"
            setOnClickListener {
                MacroStore.delete(this@MainActivity, macro.id)
                refreshMacroList()
                appendStepLog("मैक्रो हट गया: \"${macro.triggerPhrase}\"")
            }
        }
        row.addView(label)
        row.addView(btnTest)
        row.addView(btnDelete)
        return row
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
            .setTitle("वाणीसेतु चालू करें")
            .setMessage(
                "वॉइस कमांड चलाने के लिए Accessibility चालू करना होगा। " +
                    "OK दबाकर Accessibility में अनुमति दें।"
            )
            .setPositiveButton("OK") { _, _ ->
                autoStartAfterSettings = true
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
            .setNegativeButton("रद्द करें", null)
            .show()
    }
}
