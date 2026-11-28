package com.aaqib.vaanisetu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.voice.HindiSpeechEngine
import com.aaqib.vaanisetu.voice.OfflinePackChecker

class MainActivity : AppCompatActivity() {

    private lateinit var tvPackStatus: TextView
    private lateinit var btnDownloadModel: Button
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnAccessibility: Button
    private lateinit var btnListen: Button
    private lateinit var tvListeningState: TextView
    private lateinit var tvPartialResult: TextView
    private lateinit var tvFinalResult: TextView
    private lateinit var tvStepLog: TextView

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvPackStatus = findViewById(R.id.tvPackStatus)
        btnDownloadModel = findViewById(R.id.btnDownloadModel)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        btnListen = findViewById(R.id.btnListen)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvPartialResult = findViewById(R.id.tvPartialResult)
        tvFinalResult = findViewById(R.id.tvFinalResult)
        tvStepLog = findViewById(R.id.tvStepLog)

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

        btnListen.setOnClickListener {
            handleListenClick()
        }

        refreshPackStatus()
        refreshAccessibilityStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshPackStatus()
        refreshAccessibilityStatus()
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

    /** Suna hua text → parser → AccessibilityService, step-by-step log ke saath. */
    private fun runVoiceCommand(spokenText: String) {
        tvStepLog.text = ""
        if (spokenText.isBlank()) {
            appendStepLog("कोई कमांड सुनाई नहीं दिया।")
            return
        }
        val commands = HindiCommandParser.parseChain(spokenText)
        if (commands.isEmpty()) {
            appendStepLog("कोई कमांड समझ नहीं आया।")
            return
        }
        appendStepLog("सुना: $spokenText")
        commands.forEach { cmd ->
            appendStepLog("• ${cmd.describeHindi()}")
        }
        VaaniAccessibilityService.runChain(commands) { step ->
            runOnUiThread { appendStepLog(step) }
        }
    }

    private fun appendStepLog(line: String) {
        tvStepLog.append("$line\n")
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
