package com.aaqib.vaanisetu

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
 * floating bottom nav pill + custom AMOLED Permission Gate & dialogs.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: LinearLayout
    private lateinit var btnHelp: ImageButton
    private lateinit var tabMic: ScrollView
    private lateinit var tabMacros: FrameLayout
    private lateinit var tabSettings: ScrollView
    private lateinit var cardAccessibility: LinearLayout
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnAccessibility: TextView
    private lateinit var orbView: DottedOrbView
    private lateinit var tvListeningState: TextView
    private lateinit var tvLastStatusLine: TextView
    private lateinit var tvMacrosTitle: TextView
    private lateinit var llMacroList: LinearLayout
    private lateinit var btnAddMacro: ImageButton
    private lateinit var tvSettingsServiceTitle: TextView
    private lateinit var tvSettingsBehaviorTitle: TextView
    private lateinit var tvSettingsLanguageTitle: TextView
    private lateinit var rowAccessibilitySettings: LinearLayout
    private lateinit var tvRowAccessibilityTitle: TextView
    private lateinit var tvRowAccessibilityValue: TextView
    private lateinit var rowSpeechEngine: LinearLayout
    private lateinit var tvRowEngineTitle: TextView
    private lateinit var tvRowEngineValue: TextView
    private lateinit var rowLanguageMode: LinearLayout
    private lateinit var tvRowLangTitle: TextView
    private lateinit var tvRowLangValue: TextView
    private lateinit var rowPackStatus: LinearLayout
    private lateinit var tvPackTitle: TextView
    private lateinit var tvPackValue: TextView
    private lateinit var rowUiLanguage: LinearLayout
    private lateinit var tvRowUiLangTitle: TextView
    private lateinit var tvRowUiLangValue: TextView
    private lateinit var swContinuous: Switch
    private lateinit var swNumberBadges: Switch
    private lateinit var swFeedbackPill: Switch
    private lateinit var btnNavMic: ImageButton
    private lateinit var btnNavMacros: ImageButton
    private lateinit var btnNavSettings: ImageButton

    private var currentTab = 0
    private var autoStartAfterSettings = false
    private var permissionGateDialog: Dialog? = null
    private var lastCommandText: String = ""

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (VaaniAccessibilityService.isEnabled(this)) {
                VaaniAccessibilityService.toggleListeningFromExternal()
            }
        } else {
            tvListeningState.text = UiLanguage.t(this, "tapToSpeak")
        }
        checkPermissionGate()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional shortcut notification */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContentView(R.layout.activity_main)

        rootLayout = findViewById(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            windowInsets
        }

        btnHelp = findViewById(R.id.btnHelp)
        tabMic = findViewById(R.id.tabMic)
        tabMacros = findViewById(R.id.tabMacros)
        tabSettings = findViewById(R.id.tabSettings)
        cardAccessibility = findViewById(R.id.cardAccessibility)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        orbView = findViewById(R.id.orbView)
        tvListeningState = findViewById(R.id.tvListeningState)
        tvLastStatusLine = findViewById(R.id.tvLastStatusLine)
        tvMacrosTitle = findViewById(R.id.tvMacrosTitle)
        llMacroList = findViewById(R.id.llMacroList)
        btnAddMacro = findViewById(R.id.btnAddMacro)
        tvSettingsServiceTitle = findViewById(R.id.tvSettingsServiceTitle)
        tvSettingsBehaviorTitle = findViewById(R.id.tvSettingsBehaviorTitle)
        tvSettingsLanguageTitle = findViewById(R.id.tvSettingsLanguageTitle)
        rowAccessibilitySettings = findViewById(R.id.rowAccessibilitySettings)
        tvRowAccessibilityTitle = findViewById(R.id.tvRowAccessibilityTitle)
        tvRowAccessibilityValue = findViewById(R.id.tvRowAccessibilityValue)
        rowSpeechEngine = findViewById(R.id.rowSpeechEngine)
        tvRowEngineTitle = findViewById(R.id.tvRowEngineTitle)
        tvRowEngineValue = findViewById(R.id.tvRowEngineValue)
        rowLanguageMode = findViewById(R.id.rowLanguageMode)
        tvRowLangTitle = findViewById(R.id.tvRowLangTitle)
        tvRowLangValue = findViewById(R.id.tvRowLangValue)
        rowPackStatus = findViewById(R.id.rowPackStatus)
        tvPackTitle = findViewById(R.id.tvPackTitle)
        tvPackValue = findViewById(R.id.tvPackValue)
        rowUiLanguage = findViewById(R.id.rowUiLanguage)
        tvRowUiLangTitle = findViewById(R.id.tvRowUiLangTitle)
        tvRowUiLangValue = findViewById(R.id.tvRowUiLangValue)
        swContinuous = findViewById(R.id.swContinuous)
        swNumberBadges = findViewById(R.id.swNumberBadges)
        swFeedbackPill = findViewById(R.id.swFeedbackPill)
        btnNavMic = findViewById(R.id.btnNavMic)
        btnNavMacros = findViewById(R.id.btnNavMacros)
        btnNavSettings = findViewById(R.id.btnNavSettings)

        btnHelp.setOnClickListener { showHelpDialog() }
        btnNavMic.setOnClickListener { showTab(0) }
        btnNavMacros.setOnClickListener { showTab(1) }
        btnNavSettings.setOnClickListener { showTab(2) }
        orbView.setOnClickListener { handleListenClick() }

        rowPackStatus.setOnClickListener {
            OfflinePackChecker.triggerHindiDownloadOrOpenSettings(this)
            refreshPackStatus()
        }
        rowSpeechEngine.setOnClickListener { showEnginePickerDialog() }
        rowLanguageMode.setOnClickListener { showLanguagePickerDialog() }
        rowUiLanguage.setOnClickListener { showUiLanguageDialog() }
        btnAccessibility.setOnClickListener { openAccessibilitySettings() }
        rowAccessibilitySettings.setOnClickListener { openAccessibilitySettings() }

        swContinuous.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setContinuousEnabled(this, checked)
        }
        swNumberBadges.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setNumberBadgesEnabled(this, checked)
            if (!checked) VaaniAccessibilityService.hideNumberOverlay()
        }
        swFeedbackPill.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setFeedbackPillEnabled(this, checked)
        }
        btnAddMacro.setOnClickListener { showAddMacroDialog() }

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
            runOnUiThread { updateCompactStatus(step) }
        }
        VaaniAccessibilityService.onServiceListeningChanged = { listening ->
            runOnUiThread { syncListeningUi(listening) }
        }
        VaaniAccessibilityService.onServicePartialText = { partial ->
            runOnUiThread {
                if (partial.isNotBlank() && partial != "—") {
                    updateCompactStatus(partial)
                }
            }
        }
        VaaniAccessibilityService.onServiceFinalText = { text ->
            runOnUiThread {
                if (text.isNotBlank() && text != "—") {
                    updateCompactStatus(text)
                }
            }
        }

        applyUiLanguage()
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
        refreshNumberBadgesSwitch()
        refreshPillSwitch()
        refreshMacroList()
        refreshSpeechButtons()
        syncListeningUi(VaaniAccessibilityService.isListening())

        if (autoStartAfterSettings) {
            autoStartAfterSettings = false
            if (VaaniAccessibilityService.isEnabled(this) &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                VaaniAccessibilityService.toggleListeningFromExternal()
            }
        }
        checkPermissionGate()
    }

    override fun onPause() {
        orbView.setActive(false)
        VaaniAccessibilityService.onStepLog = null
        VaaniAccessibilityService.onServiceListeningChanged = null
        VaaniAccessibilityService.onServicePartialText = null
        VaaniAccessibilityService.onServiceFinalText = null
        super.onPause()
    }

    override fun onDestroy() {
        permissionGateDialog?.dismiss()
        permissionGateDialog = null
        super.onDestroy()
    }

    private fun updateCompactStatus(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || clean == "—") return
        lastCommandText = clean
        tvLastStatusLine.text = clean
        tvLastStatusLine.visibility = View.VISIBLE
    }

    // ---- Custom AMOLED Dialog Builder (replaces old Android system popups) ----

    private fun showAmoledActionDialog(
        title: String,
        message: String,
        primaryLabel: String,
        secondaryLabel: String?,
        cancelable: Boolean = true,
        showLogo: Boolean = false,
        onPrimary: (() -> Unit)? = null,
        onSecondary: (() -> Unit)? = null
    ): Dialog {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_amoled)
            setPadding(dp(24), dp(24), dp(24), dp(20))
        }

        if (showLogo) {
            val icon = ImageView(this).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(12)
                }
            }
            card.addView(icon)
        }

        val tvTitle = TextView(this).apply {
            text = title
            textSize = 18f
            setTextColor(Color.parseColor("#F4F6FC"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = if (showLogo) Gravity.CENTER else Gravity.START
        }
        card.addView(tvTitle)

        val tvMsg = TextView(this).apply {
            text = message
            textSize = 14f
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(Color.parseColor("#9AA3BA"))
            gravity = if (showLogo) Gravity.CENTER else Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(20)
            }
        }
        card.addView(tvMsg)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        if (secondaryLabel != null) {
            val btnSec = TextView(this).apply {
                text = secondaryLabel
                textSize = 14f
                setTextColor(Color.parseColor("#9AA3BA"))
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_btn_secondary)
                setPadding(dp(18), dp(11), dp(18), dp(11))
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = dp(10) }
                setOnClickListener {
                    dialog.dismiss()
                    onSecondary?.invoke()
                }
            }
            btnRow.addView(btnSec)
        }

        val btnPrim = TextView(this).apply {
            text = primaryLabel
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_cobalt_gradient)
            setPadding(dp(18), dp(11), dp(18), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                if (secondaryLabel != null) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                if (secondaryLabel != null) 1f else 0f
            )
            setOnClickListener {
                dialog.dismiss()
                onPrimary?.invoke()
            }
        }
        btnRow.addView(btnPrim)
        card.addView(btnRow)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(20), 0, dp(20), 0)
            addView(card)
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
        return dialog
    }

    /** Permission-First Gate — sleek AMOLED card for Mic & Accessibility. */
    private fun checkPermissionGate() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val a11yEnabled = VaaniAccessibilityService.isEnabled(this)

        if (hasMic && a11yEnabled) {
            permissionGateDialog?.dismiss()
            permissionGateDialog = null
            return
        }
        if (permissionGateDialog?.isShowing == true) return

        permissionGateDialog = if (!hasMic) {
            showAmoledActionDialog(
                title = UiLanguage.t(this, "gateMicTitle"),
                message = UiLanguage.t(this, "gateMicMsg"),
                primaryLabel = UiLanguage.t(this, "okAllow"),
                secondaryLabel = UiLanguage.t(this, "helpClose"),
                cancelable = false,
                showLogo = true,
                onPrimary = {
                    permissionGateDialog = null
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onSecondary = {
                    permissionGateDialog = null
                }
            )
        } else {
            showAmoledActionDialog(
                title = UiLanguage.t(this, "gateA11yTitle"),
                message = UiLanguage.t(this, "gateA11yMsg"),
                primaryLabel = UiLanguage.t(this, "okAllow"),
                secondaryLabel = UiLanguage.t(this, "helpClose"),
                cancelable = false,
                showLogo = true,
                onPrimary = {
                    permissionGateDialog = null
                    autoStartAfterSettings = true
                    openAccessibilitySettings()
                },
                onSecondary = {
                    permissionGateDialog = null
                }
            )
        }
    }

    // ---- Tabs + slim floating bottom nav ----

    private fun showTab(index: Int) {
        currentTab = index
        tabMic.visibility = if (index == 0) View.VISIBLE else View.GONE
        tabMacros.visibility = if (index == 1) View.VISIBLE else View.GONE
        tabSettings.visibility = if (index == 2) View.VISIBLE else View.GONE

        val activeTint = Color.parseColor("#F4F6FC")
        val mutedTint = Color.parseColor("#6C758F")

        btnNavMic.setColorFilter(if (index == 0) activeTint else mutedTint)
        btnNavMacros.setColorFilter(if (index == 1) activeTint else mutedTint)
        btnNavSettings.setColorFilter(if (index == 2) activeTint else mutedTint)

        btnNavMic.setBackgroundResource(if (index == 0) R.drawable.bg_nav_active else 0)
        btnNavMacros.setBackgroundResource(if (index == 1) R.drawable.bg_nav_active else 0)
        btnNavSettings.setBackgroundResource(if (index == 2) R.drawable.bg_nav_active else 0)
    }

    private fun showHelpDialog() {
        showAmoledActionDialog(
            title = UiLanguage.t(this, "helpTitle"),
            message = """• यूट्यूब खोलो
• नंबर दिखाओ
• नीचे जाओ
• नोटिफिकेशन दिखाओ
• रीसेंट ऐप्स
• यूट्यूब बंद करो
• सुनना बंद करो""",
            primaryLabel = UiLanguage.t(this, "helpClose"),
            secondaryLabel = null,
            cancelable = true,
            showLogo = false
        )
    }

    // ---- UI Language ----

    private fun applyUiLanguage() {
        tvMacrosTitle.text = UiLanguage.t(this, "macrosTitle")
        tvSettingsServiceTitle.text = UiLanguage.t(this, "settingsService")
        tvSettingsBehaviorTitle.text = UiLanguage.t(this, "settingsBehavior")
        tvSettingsLanguageTitle.text = UiLanguage.t(this, "settingsLanguage")

        swContinuous.text = UiLanguage.t(this, "continuous")
        swNumberBadges.text = UiLanguage.t(this, "numberBadges")
        swFeedbackPill.text = UiLanguage.t(this, "pillSwitch")

        tvRowAccessibilityTitle.text = UiLanguage.t(this, "a11ySettingsButton")
        tvRowEngineTitle.text = UiLanguage.t(this, "enginePrefix").trim().removeSuffix(":")
        tvRowLangTitle.text = UiLanguage.t(this, "langPrefix").trim().removeSuffix(":")
        tvRowUiLangTitle.text = UiLanguage.t(this, "settingsLanguage")
        tvRowUiLangValue.text = UiLanguage.label(UiLanguage.get(this))

        refreshSpeechButtons()
        refreshAccessibilityStatus()
        syncListeningUi(VaaniAccessibilityService.isListening())
    }

    private fun showUiLanguageDialog() {
        val modes = listOf(UiLanguage.ENGLISH, UiLanguage.HINGLISH, UiLanguage.HINDI)
        val labels = modes.map { UiLanguage.label(it) }.toTypedArray()
        val checked = modes.indexOf(UiLanguage.get(this)).coerceAtLeast(0)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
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

    // ---- Listening UI ----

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
                tvPackTitle.text = "Hindi Offline Pack"
                if (status.isHindiInstalled) {
                    tvPackValue.text = "Ready ✓"
                    tvPackValue.setTextColor(Color.parseColor("#8FA8FF"))
                } else {
                    tvPackValue.text = "Download"
                    tvPackValue.setTextColor(Color.parseColor("#7B61FF"))
                }
            }
        }
    }

    private fun refreshAccessibilityStatus() {
        val enabled = VaaniAccessibilityService.isEnabled(this)
        cardAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE
        tvAccessibilityStatus.text = UiLanguage.t(this, "a11yCardTitle")
        btnAccessibility.text = UiLanguage.t(this, "a11yCardButton")
        tvRowAccessibilityValue.text = if (enabled) "On" else "Off"
        tvRowAccessibilityValue.setTextColor(
            Color.parseColor(if (enabled) "#8FA8FF" else "#8C95AD")
        )
    }

    // ---- Speech engine + language mode ----

    private fun refreshSpeechButtons() {
        tvRowEngineValue.text = SpeechEngineConfig.engineLabel(
            this, SpeechEngineConfig.getEngineId(this)
        )
        tvRowLangValue.text = SpeechEngineConfig.languageLabel(
            SpeechEngineConfig.getLanguageMode(this)
        )
    }

    private fun showEnginePickerDialog() {
        val options = SpeechEngineConfig.listEngines(this)
        val labels = options.map { it.label }.toTypedArray()
        val current = SpeechEngineConfig.getEngineId(this)
        val checked = options.indexOfFirst { it.id == current }.coerceAtLeast(0)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(UiLanguage.t(this, "enginePickerTitle"))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setEngineId(this, options[which].id)
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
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
        val checked = modes.indexOf(SpeechEngineConfig.getLanguageMode(this)).coerceAtLeast(0)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(UiLanguage.t(this, "langPickerTitle"))
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                SpeechEngineConfig.setLanguageMode(this, modes[which])
                refreshSpeechButtons()
                VaaniAccessibilityService.reloadSpeechEngine()
                dialog.dismiss()
            }
            .setNegativeButton(UiLanguage.t(this, "cancelBtn"), null)
            .show()
    }

    // ---- Behavior switches ----

    private fun refreshContinuousSwitch() {
        val enabled = VaaniAccessibilityService.isContinuousEnabled(this)
        if (swContinuous.isChecked != enabled) swContinuous.isChecked = enabled
    }

    private fun refreshNumberBadgesSwitch() {
        val enabled = VaaniAccessibilityService.isNumberBadgesEnabled(this)
        if (swNumberBadges.isChecked != enabled) swNumberBadges.isChecked = enabled
    }

    private fun refreshPillSwitch() {
        val enabled = VaaniAccessibilityService.isFeedbackPillEnabled(this)
        if (swFeedbackPill.isChecked != enabled) swFeedbackPill.isChecked = enabled
    }

    // ---- Custom macros ----

    private fun showAddMacroDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog_amoled)
            setPadding(dp(22), dp(22), dp(22), dp(18))
        }

        val tvTitle = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroDialogTitle")
            textSize = 18f
            setTextColor(Color.parseColor("#F4F6FC"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        card.addView(tvTitle)

        val etTrigger = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroTriggerHint")
            setTextColor(Color.parseColor("#F4F6FC"))
            setHintTextColor(Color.parseColor("#6C758F"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7B61FF"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        val etChain = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroCommandHint")
            setTextColor(Color.parseColor("#F4F6FC"))
            setHintTextColor(Color.parseColor("#6C758F"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7B61FF"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(20)
            }
        }
        card.addView(etTrigger)
        card.addView(etChain)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnCancel = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroCancel")
            textSize = 14f
            setTextColor(Color.parseColor("#9AA3BA"))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_secondary)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = dp(10) }
            setOnClickListener { dialog.dismiss() }
        }
        val btnSave = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroSave")
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_cobalt_gradient)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val trigger = etTrigger.text.toString().trim()
                val chain = etChain.text.toString().trim()
                if (trigger.isNotEmpty() && chain.isNotEmpty()) {
                    MacroStore.save(this@MainActivity, trigger, chain)
                    refreshMacroList()
                    dialog.dismiss()
                }
            }
        }
        btnRow.addView(btnCancel)
        btnRow.addView(btnSave)
        card.addView(btnRow)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(20), 0, dp(20), 0)
            addView(card)
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun refreshMacroList() {
        llMacroList.removeAllViews()
        val macros = MacroStore.loadAll(this)
        if (macros.isEmpty()) {
            val empty = TextView(this).apply {
                text = UiLanguage.t(this@MainActivity, "macroEmpty")
                textSize = 13.5f
                setTextColor(Color.parseColor("#8C95AD"))
                setPadding(dp(4), dp(8), dp(4), dp(8))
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
            setBackgroundResource(R.drawable.bg_card_oneui)
            setPadding(dp(16), dp(14), dp(12), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvTrig = TextView(this).apply {
            text = macro.triggerPhrase
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#F4F6FC"))
        }
        val tvCmd = TextView(this).apply {
            text = macro.commandChain
            textSize = 13f
            setTextColor(Color.parseColor("#8C95AD"))
            setPadding(0, dp(3), 0, 0)
        }
        textCol.addView(tvTrig)
        textCol.addView(tvCmd)

        val btnTest = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "testBtn")
            textSize = 12.5f
            setTextColor(Color.parseColor("#8FA8FF"))
            setBackgroundResource(R.drawable.bg_btn_secondary)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            setOnClickListener { testMacro(macro) }
        }
        val btnDelete = TextView(this).apply {
            text = "×"
            textSize = 20f
            setTextColor(Color.parseColor("#8C95AD"))
            setPadding(dp(14), dp(4), dp(8), dp(4))
            setOnClickListener { showDeleteMacroDialog(macro) }
        }
        row.addView(textCol)
        row.addView(btnTest)
        row.addView(btnDelete)
        return row
    }

    private fun showDeleteMacroDialog(macro: Macro) {
        showAmoledActionDialog(
            title = UiLanguage.t(this, "macroDeleteTitle"),
            message = String.format(UiLanguage.t(this, "macroDeleteMsg"), macro.triggerPhrase),
            primaryLabel = UiLanguage.t(this, "macroDeleteYes"),
            secondaryLabel = UiLanguage.t(this, "macroCancel"),
            cancelable = true,
            showLogo = false,
            onPrimary = {
                MacroStore.delete(this, macro.id)
                refreshMacroList()
            }
        )
    }

    private fun testMacro(macro: Macro) {
        val commands = HindiCommandParser.parseChain(macro.commandChain)
        VaaniAccessibilityService.runChain(commands) { step ->
            runOnUiThread { updateCompactStatus(step) }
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
        VaaniAccessibilityService.toggleListeningFromExternal()
    }

    private fun showAccessibilityPromptDialog() {
        showAmoledActionDialog(
            title = UiLanguage.t(this, "a11yDialogTitle"),
            message = UiLanguage.t(this, "a11yDialogMsg"),
            primaryLabel = UiLanguage.t(this, "okBtn"),
            secondaryLabel = UiLanguage.t(this, "cancelBtn"),
            cancelable = true,
            showLogo = true,
            onPrimary = {
                autoStartAfterSettings = true
                openAccessibilitySettings()
            }
        )
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
