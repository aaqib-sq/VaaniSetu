package com.aaqib.vaanisetu

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.aaqib.vaanisetu.voice.HindiSpeechEngine
import com.aaqib.vaanisetu.voice.OfflinePackChecker

class MainActivity : AppCompatActivity() {

    private lateinit var tvPackStatus: TextView
    private lateinit var btnDownloadModel: Button
    private lateinit var btnListen: Button
    private lateinit var tvListeningState: TextView
    private lateinit var tvPartialResult: TextView
    private lateinit var tvFinalResult: TextView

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
        btnListen = findViewById(R.id.btnListen)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvPartialResult = findViewById(R.id.tvPartialResult)
        tvFinalResult = findViewById(R.id.tvFinalResult)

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

        btnListen.setOnClickListener {
            handleListenClick()
        }

        refreshPackStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshPackStatus()
    }

    override fun onDestroy() {
        speechEngine.destroy()
        super.onDestroy()
    }

    private fun refreshPackStatus() {
        OfflinePackChecker.check(this) { status ->
            runOnUiThread {
                tvPackStatus.text = status.summaryHindi
            }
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
