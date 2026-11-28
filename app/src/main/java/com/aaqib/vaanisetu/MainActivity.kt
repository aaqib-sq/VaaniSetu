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
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.macro.Macro
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.voice.HindiSpeechEngine
import com.aaqib.vaanisetu.voice.OfflinePackChecker

class MainActivity : AppCompatActivity() {

    private lateinit var tvPackStatus: TextView
    private lateinit var btnDownloadModel: Button
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnAccessibility: Button
    private lateinit var btnBubbleToggle: Button
    private lateinit var btnListen: Button
    private lateinit var tvListeningState: TextView
    private lateinit var tvPartialResult: TextView
    private lateinit var tvFinalResult: TextView
    private lateinit var tvStepLog: TextView
    private lateinit var etMacroTrigger: EditText
    private lateinit var etMacroCommand: EditText
    private lateinit var btnAddMacro: Button
    private lateinit var llMacroList: LinearLayout

    private lateinit var speechEngine: HindiSpeechEngine

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechEngine.startListening()
        } else {
            tvListeningState.text = "स्थिति: माइक की अनुमति नहीं दी गई"
        }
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
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        btnBubbleToggle = findViewById(R.id.btnBubbleToggle)
        btnListen = findViewById(R.id.btnListen)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvPartialResult = findViewById(R.id.tvPartialResult)
        tvFinalResult = findViewById(R.id.tvFinalResult)
        tvStepLog = findViewById(R.id.tvStepLog)
        etMacroTrigger = findViewById(R.id.etMacroTrigger)
        etMacroCommand = findViewById(R.id.etMacroCommand)
        btnAddMacro = findViewById(R.id.btnAddMacro)
        llMacroList = findViewById(R.id.llMacroList)

        speechEngine = HindiSpeechEngine(
            context = this,
            onListeningChanged = { listening ->
                btnListen.text = if (listening) {
                    "सुन रहा है... (रोकने के लिए दबाएं)"
                } else {
                    "माइक दबाकर बोलें (Tap-to-Listen)"
                }
            },
            onStatusText = { status ->
                tvListeningState.text = status
            },
            onPartialText = { partial ->
                tvPartialResult.text = partial
            },
            onFinalResults = { results ->
                val primary = results.firstOrNull().orEmpty()
                val alternatives = if (results.size > 1) {
                    "\n\nअन्य विकल्प:\n" + results.drop(1).joinToString("\n") { "• $it" }
                } else {
                    ""
                }
                tvFinalResult.text = primary + alternatives
                runVoiceCommand(primary)
            },
            onErrorText = { errorMsg ->
                tvFinalResult.text = errorMsg
            }
        )

        btnDownloadModel.setOnClickListener {
            val msg = OfflinePackChecker.triggerHindiDownloadOrOpenSettings(this)
            tvListeningState.text = msg
            refreshPackStatus()
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnBubbleToggle.setOnClickListener {
            toggleBubble()
        }

        btnAddMacro.setOnClickListener {
            addMacroFromInputs()
        }

        btnListen.setOnClickListener {
            handleListenClick()
        }

        refreshPackStatus()
        refreshAccessibilityStatus()
        refreshBubbleToggle()
        refreshMacroList()
        requestNotificationPermissionIfNeeded()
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
        refreshPackStatus()
        refreshAccessibilityStatus()
        refreshBubbleToggle()
        refreshMacroList()
    }

    override fun onPause() {
        VaaniAccessibilityService.onStepLog = null
        super.onPause()
    }

    override fun onDestroy() {
        speechEngine.destroy()
        super.onDestroy()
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

    // ---- Floating mic bubble toggle ----

    private fun refreshBubbleToggle() {
        val enabled = VaaniAccessibilityService.isBubbleEnabled(this)
        btnBubbleToggle.text = if (enabled) {
            "फ्लोटिंग माइक: चालू ✓ (बंद करने के लिए दबाएं)"
        } else {
            "फ्लोटिंग माइक: बंद (चालू करने के लिए दबाएं)"
        }
    }

    private fun toggleBubble() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val accessibilityOn = VaaniAccessibilityService.isEnabled(this)
        if (!hasMic || !accessibilityOn) {
            appendStepLog("फ्लोटिंग माइक के लिए पहले माइक की अनुमति और Accessibility चालू करें।")
            if (!hasMic) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            return
        }
        val newState = !VaaniAccessibilityService.isBubbleEnabled(this)
        VaaniAccessibilityService.setBubbleEnabled(this, newState)
        refreshBubbleToggle()
        appendStepLog(
            if (newState) "फ्लोटिंग माइक बबल चालू हो गया ✓" else "फ्लोटिंग माइक बबल बंद हो गया।"
        )
    }

    // ---- Voice command (MainActivity mic ya bubble, dono yahin aate hain) ----

    /** Suna hua text → pehle macro, phir parser → AccessibilityService, log ke saath. */
    private fun runVoiceCommand(spokenText: String) {
        tvStepLog.text = ""
        if (spokenText.isBlank()) {
            appendStepLog("कोई कमांड सुनाई नहीं दिया।")
            return
        }
        appendStepLog("सुना: $spokenText")
        VaaniAccessibilityService.handleSpokenText(spokenText) { step ->
            runOnUiThread { appendStepLog(step) }
        }
    }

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
        if (speechEngine.isCurrentlyListening()) {
            speechEngine.stopListening()
            return
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            tvPartialResult.text = "—"
            speechEngine.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
