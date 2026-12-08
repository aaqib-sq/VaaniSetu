package com.aaqib.vaanisetu

import android.Manifest
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs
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
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aaqib.vaanisetu.accessibility.VaaniAccessibilityService
import com.aaqib.vaanisetu.debug.DebugLogStore
import com.aaqib.vaanisetu.macro.Macro
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.ui.DottedOrbView
import com.aaqib.vaanisetu.ui.UiLanguage
import com.aaqib.vaanisetu.voice.OfflinePackChecker
import com.aaqib.vaanisetu.voice.SpeechEngineConfig

/**
 * VaaniSetu Stage C Minimal AMOLED UI — Exact 1:1 match with v8 HTML design.
 * Keeps all backend/speech/macro/service hooks intact.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: FrameLayout
    private lateinit var tvHeader: TextView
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
    private lateinit var tvMacroHeroCount: TextView
    private lateinit var llMacroList: LinearLayout
    private lateinit var navIndicator: View
    private lateinit var btnAddMacro: ImageButton
    private lateinit var rowSpeechEngine: LinearLayout
    private lateinit var tvRowEngineTitle: TextView
    private lateinit var tvRowEngineValue: TextView
    private lateinit var rowLanguageMode: LinearLayout
    private lateinit var tvRowLangTitle: TextView
    private lateinit var tvRowLangValue: TextView
    private lateinit var rowUiLanguage: LinearLayout
    private lateinit var tvRowUiLangTitle: TextView
    private lateinit var tvRowUiLangValue: TextView
    private lateinit var rowPackStatus: LinearLayout
    private lateinit var tvPackTitle: TextView
    private lateinit var tvPackValue: TextView
    private lateinit var tvPackAction: TextView
    private lateinit var rowAccessibilitySettings: LinearLayout
    private lateinit var tvRowAccessibilityTitle: TextView
    private lateinit var tvRowAccessibilityValue: TextView
    private lateinit var rowGuide: LinearLayout
    private lateinit var tvRowGuideTitle: TextView
    private lateinit var tvRowGuideSub: TextView
    private lateinit var rowSetupDoctor: LinearLayout
    private lateinit var tvRowSetupDoctorTitle: TextView
    private lateinit var tvRowSetupDoctorSub: TextView
    private lateinit var rowDebugLog: LinearLayout
    private lateinit var tvRowDebugLogTitle: TextView
    private lateinit var tvRowDebugLogSub: TextView
    private lateinit var swContinuous: Switch
    private lateinit var swNumberBadges: Switch
    private lateinit var swFeedbackPill: Switch
    private lateinit var swOnlineSpeech: Switch
    private lateinit var btnNavMic: ImageButton
    private lateinit var btnNavMacros: ImageButton
    private lateinit var btnNavSettings: ImageButton

    private var currentTab = 0
    private val tabBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (currentTab != 0) {
                showTab(0, animateSlide = false)
            }
        }
    }
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var swipeDragging = false
    private var touchSlop = 24
    private var autoStartAfterSettings = false
    private var permissionGateDialog: Dialog? = null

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
    ) { /* Optional notification permission */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        DebugLogStore.init(this)
        setContentView(R.layout.activity_main)

        rootLayout = findViewById(R.id.rootLayout)
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            windowInsets
        }

        tvHeader = findViewById(R.id.tvHeader)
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
        tvMacroHeroCount = findViewById(R.id.tvMacroHeroCount)
        llMacroList = findViewById(R.id.llMacroList)
        navIndicator = findViewById(R.id.navIndicator)
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        btnAddMacro = findViewById(R.id.btnAddMacro)
        rowSpeechEngine = findViewById(R.id.rowSpeechEngine)
        tvRowEngineTitle = findViewById(R.id.tvRowEngineTitle)
        tvRowEngineValue = findViewById(R.id.tvRowEngineValue)
        rowLanguageMode = findViewById(R.id.rowLanguageMode)
        tvRowLangTitle = findViewById(R.id.tvRowLangTitle)
        tvRowLangValue = findViewById(R.id.tvRowLangValue)
        rowUiLanguage = findViewById(R.id.rowUiLanguage)
        tvRowUiLangTitle = findViewById(R.id.tvRowUiLangTitle)
        tvRowUiLangValue = findViewById(R.id.tvRowUiLangValue)
        rowPackStatus = findViewById(R.id.rowPackStatus)
        tvPackTitle = findViewById(R.id.tvPackTitle)
        tvPackValue = findViewById(R.id.tvPackValue)
        tvPackAction = findViewById(R.id.tvPackAction)
        rowAccessibilitySettings = findViewById(R.id.rowAccessibilitySettings)
        tvRowAccessibilityTitle = findViewById(R.id.tvRowAccessibilityTitle)
        tvRowAccessibilityValue = findViewById(R.id.tvRowAccessibilityValue)
        rowGuide = findViewById(R.id.rowGuide)
        tvRowGuideTitle = findViewById(R.id.tvRowGuideTitle)
        tvRowGuideSub = findViewById(R.id.tvRowGuideSub)
        rowSetupDoctor = findViewById(R.id.rowSetupDoctor)
        tvRowSetupDoctorTitle = findViewById(R.id.tvRowSetupDoctorTitle)
        tvRowSetupDoctorSub = findViewById(R.id.tvRowSetupDoctorSub)
        rowDebugLog = findViewById(R.id.rowDebugLog)
        tvRowDebugLogTitle = findViewById(R.id.tvRowDebugLogTitle)
        tvRowDebugLogSub = findViewById(R.id.tvRowDebugLogSub)
        swContinuous = findViewById(R.id.swContinuous)
        swNumberBadges = findViewById(R.id.swNumberBadges)
        swFeedbackPill = findViewById(R.id.swFeedbackPill)
        swOnlineSpeech = findViewById(R.id.swOnlineSpeech)
        btnNavMic = findViewById(R.id.btnNavMic)
        btnNavMacros = findViewById(R.id.btnNavMacros)
        btnNavSettings = findViewById(R.id.btnNavSettings)

        btnHelp.setOnClickListener { showHelpDialog() }
        rowGuide.setOnClickListener { showHelpDialog() }
        rowSetupDoctor.setOnClickListener { showSetupDoctorDialog() }
        rowDebugLog.setOnClickListener { showDebugLogDialog() }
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
        swOnlineSpeech.setOnCheckedChangeListener { _, checked ->
            VaaniAccessibilityService.setOnlineSpeechEnabled(this, checked)
            refreshSpeechButtons()
            VaaniAccessibilityService.reloadSpeechEngine()
        }
        btnAddMacro.setOnClickListener { showAddMacroDialog() }

        onBackPressedDispatcher.addCallback(this, tabBackCallback)
        applyUiLanguage()
        showTab(0)
        refreshPackStatus()
        refreshAccessibilityStatus()
        refreshContinuousSwitch()
        refreshNumberBadgesSwitch()
        refreshPillSwitch()
        refreshOnlineSpeechSwitch()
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
                return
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
        refreshOnlineSpeechSwitch()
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
        val display = clean.removePrefix("सुनने में त्रुटि:").trim()
        if (display.startsWith("स्टेप ") || display == "सभी स्टेप पूरे ✓") {
            if (display == "सभी स्टेप पूरे ✓") tvLastStatusLine.text = UiLanguage.t(this, "pillAllDone")
            return
        }
        tvLastStatusLine.text = display
    }

    // ---- Custom v8 AMOLED Modal (#14141E, 26dp radius, calm pill buttons) ----

    private fun showAmoledActionDialog(
        title: String,
        message: String,
        primaryLabel: String,
        secondaryLabel: String?,
        cancelable: Boolean = true,
        showLogo: Boolean = false,
        dangerPrimary: Boolean = false,
        onPrimary: (() -> Unit)? = null,
        onSecondary: (() -> Unit)? = null
    ): Dialog {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_modal_v8)
            setPadding(dp(22), dp(22), dp(22), dp(20))
        }

        if (showLogo) {
            val icon = ImageView(this).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(10)
                }
            }
            card.addView(icon)
        }

        val tvTitle = TextView(this).apply {
            text = title
            textSize = 15.5f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = if (showLogo) Gravity.CENTER else Gravity.START
        }
        card.addView(tvTitle)

        val tvMsg = TextView(this).apply {
            text = message
            textSize = 13f
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextColor(Color.parseColor("#8A94A6"))
            gravity = if (showLogo) Gravity.CENTER else Gravity.START
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val msgScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(tvMsg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(18)
            }
        }
        card.addView(msgScroll)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        if (secondaryLabel != null) {
            val btnSec = TextView(this).apply {
                text = secondaryLabel
                textSize = 12.5f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_btn_ghost_calm)
                setPadding(dp(18), dp(9), dp(18), dp(9))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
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
            textSize = 12.5f
            setTextColor(Color.parseColor(if (dangerPrimary) "#FDA4AF" else "#E2E8FF"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(if (dangerPrimary) R.drawable.bg_btn_danger_calm else R.drawable.bg_btn_primary_calm)
            setPadding(dp(20), dp(9), dp(20), dp(9))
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
        card.alpha = 0f
        card.scaleX = 0.94f
        card.scaleY = 0.94f
        dialog.show()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        return dialog
    }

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

    // ---- Tabs + compact centered bottom pill nav ----

    private fun tabViewFor(index: Int): View = when (index) {
        1 -> tabMacros
        2 -> tabSettings
        else -> tabMic
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeDownX = ev.rawX
                swipeDownY = ev.rawY
                swipeDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - swipeDownX
                val dy = ev.rawY - swipeDownY
                if (!swipeDragging && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.4f) {
                    swipeDragging = true
                }
                if (swipeDragging) {
                    val activeView = tabViewFor(currentTab)
                    val atEdge = (currentTab == 0 && dx > 0f) || (currentTab == 2 && dx < 0f)
                    val damp = if (atEdge) 0.22f else 0.72f
                    activeView.translationX = dx * damp

                    // Live subtle glide of bottom pill capsule with finger
                    val slotPx = dp(58).toFloat()
                    val dragFrac = (-dx / (resources.displayMetrics.widthPixels * 0.65f)).coerceIn(-0.45f, 0.45f)
                    val targetSlot = (currentTab + dragFrac).coerceIn(0f, 2f)
                    navIndicator.translationX = targetSlot * slotPx
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swipeDragging) {
                    val dx = ev.rawX - swipeDownX
                    val threshold = dp(64).toFloat()
                    swipeDragging = false
                    if (dx < -threshold && currentTab < 2) {
                        showTab(currentTab + 1, animateSlide = true, fromRight = true)
                    } else if (dx > threshold && currentTab > 0) {
                        showTab(currentTab - 1, animateSlide = true, fromRight = false)
                    } else {
                        // Spring back smoothly
                        tabViewFor(currentTab).animate()
                            .translationX(0f)
                            .setDuration(180)
                            .setInterpolator(android.view.animation.DecelerateInterpolator())
                            .start()
                        navIndicator.animate()
                            .translationX(currentTab * dp(58).toFloat())
                            .setDuration(180)
                            .setInterpolator(android.view.animation.DecelerateInterpolator())
                            .start()
                    }
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun showTab(index: Int, animateSlide: Boolean = true, fromRight: Boolean = index > currentTab) {
        val prevIndex = currentTab
        currentTab = index
        tabBackCallback.isEnabled = (index != 0)
        val target = tabViewFor(index)

        tabMic.visibility = if (index == 0) View.VISIBLE else View.GONE
        tabMacros.visibility = if (index == 1) View.VISIBLE else View.GONE
        tabSettings.visibility = if (index == 2) View.VISIBLE else View.GONE

        target.animate().cancel()
        if (animateSlide && prevIndex != index) {
            val shift = dp(44).toFloat() * (if (fromRight) 1f else -1f)
            target.translationX = shift
            target.alpha = 0f
            target.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f))
                .start()
        } else {
            target.translationX = 0f
            target.alpha = 1f
        }

        val activeTint = Color.WHITE
        val mutedTint = Color.parseColor("#8A90A0")
        btnNavMic.setColorFilter(if (index == 0) activeTint else mutedTint)
        btnNavMacros.setColorFilter(if (index == 1) activeTint else mutedTint)
        btnNavSettings.setColorFilter(if (index == 2) activeTint else mutedTint)

        val targetX = index * dp(58).toFloat()
        navIndicator.animate().cancel()
        navIndicator.animate()
            .translationX(targetX)
            .setDuration(240)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
            .start()

        updateHeaderTitle()
    }

    private fun updateHeaderTitle() {
        tvHeader.text = when (currentTab) {
            1 -> UiLanguage.t(this, "macrosTitle")
            2 -> UiLanguage.t(this, "settingsTitle")
            else -> "VaaniSetu"
        }
    }

    private fun showHelpDialog() {
        val msg = "1. Apps & Navigation (146+ Apps)\n" +
            "• \"यूट्यूब खोलो\" / \"Pinterest खोलो\"\n" +
            "• \"यूट्यूब बंद करो\" / \"इसे बंद करो\"\n" +
            "• \"वापस जाओ\" / \"होम पर जाओ\" / \"रीसेंट ऐप्स\"\n\n" +
            "2. Screen, Reels & Tap Numbers\n" +
            "• \"नंबर दिखाओ\" -> \"नंबर 3 दबाओ\" / \"पहला दबाओ\"\n" +
            "• \"नीचे जाओ\" / \"ऊपर जाओ\" / \"बाएं स्वाइप करो\"\n" +
            "• \"अगली रील\" / \"अगला शॉर्ट\" / \"पिछली रील\"\n\n" +
            "3. App Buttons & Social\n" +
            "• \"लाइक करो\" / \"शेयर करो\" / \"सेव करो\" / \"कमेंट दिखाओ\"\n" +
            "• \"स्किप ऐड\" / \"फुल स्क्रीन\" / \"फोटो खींचो\"\n" +
            "• \"कार्ट में डालो\" / \"अभी खरीदो\" / \"क्यूआर स्कैन\"\n\n" +
            "4. Typing & Text Editing\n" +
            "• \"सर्च करो नात शरीफ\" / \"लिखो सलाम\"\n" +
            "• \"मिटाओ\" (1 word) / \"सब मिटाओ\" (clear all)\n" +
            "• \"सब चुनो\" / \"कॉपी करो\" / \"पेस्ट करो\"\n\n" +
            "5. System & Hardware Controls\n" +
            "• \"आवाज़ बढ़ाओ\" / \"आवाज़ कम करो\" / \"म्यूट करो\"\n" +
            "• \"टॉर्च जलाओ\" / \"टॉर्च बंद करो\"\n" +
            "• \"स्क्रीनशॉट लो\" / \"स्क्रीन लॉक करो\"\n" +
            "• \"नोटिफिकेशन दिखाओ\" / \"क्विक सेटिंग्स खोलो\"\n" +
            "• \"सुनना बंद करो\" (or auto-sleeps after 30s silence)"
        showAmoledActionDialog(
            title = UiLanguage.t(this, "helpTitle"),
            message = msg,
            primaryLabel = UiLanguage.t(this, "helpClose"),
            secondaryLabel = null,
            cancelable = true,
            showLogo = false
        )
    }

    private fun showSetupDoctorDialog() {
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val a11yOn = VaaniAccessibilityService.isEnabled(this)
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryFree = pm?.isIgnoringBatteryOptimizations(packageName) == true

        fun badge(ok: Boolean): String = if (ok) "● " + UiLanguage.t(this, "docPass") else "● " + UiLanguage.t(this, "docFail")

        OfflinePackChecker.check(this) { packStatus ->
            runOnUiThread {
                val packOk = packStatus.isHindiInstalled
                val report = buildString {
                    append(UiLanguage.t(this@MainActivity, "docItemMic")).append(": ").append(badge(hasMic)).append("\n")
                    append(UiLanguage.t(this@MainActivity, "docItemA11y")).append(": ").append(badge(a11yOn)).append("\n")
                    append(UiLanguage.t(this@MainActivity, "docItemNotif")).append(": ").append(badge(hasNotif)).append("\n")
                    append(UiLanguage.t(this@MainActivity, "docItemHindiPack")).append(": ").append(badge(packOk)).append("\n")
                    append(UiLanguage.t(this@MainActivity, "docItemBattery")).append(": ")
                    append(if (batteryFree) "● " + UiLanguage.t(this@MainActivity, "docPass") + " (" + UiLanguage.t(this@MainActivity, "docWarn") + ")" else badge(false))
                    append("\n\n").append(UiLanguage.t(this@MainActivity, "docBatteryNote"))
                }
                showAmoledActionDialog(
                    title = UiLanguage.t(this@MainActivity, "setupDoctorTitle"),
                    message = report,
                    primaryLabel = UiLanguage.t(this@MainActivity, "docOpenAppInfo"),
                    secondaryLabel = UiLanguage.t(this@MainActivity, "helpClose"),
                    cancelable = true,
                    onPrimary = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                )
            }
        }
    }

    private fun showDebugLogDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_modal_v8)
            setPadding(dp(20), dp(22), dp(20), dp(18))
        }

        val tvTitle = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "debugLogTitle")
            textSize = 15.5f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        card.addView(tvTitle)

        val logText = DebugLogStore.formatForDisplay()
        val tvMsg = TextView(this).apply {
            text = if (logText.isEmpty()) UiLanguage.t(this@MainActivity, "debugLogEmpty") else logText
            textSize = 11.5f
            typeface = android.graphics.Typeface.MONOSPACE
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val msgScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(tvMsg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(320)
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(16)
            }
        }
        card.addView(msgScroll)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val btnClear = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "debugLogClear")
            textSize = 12.5f
            setTextColor(Color.parseColor("#FDA4AF"))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_danger_calm)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                DebugLogStore.clear()
                tvMsg.text = UiLanguage.t(this@MainActivity, "debugLogEmpty")
            }
        }
        val btnCopy = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "debugLogCopy")
            textSize = 12.5f
            setTextColor(Color.parseColor("#E2E8FF"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_primary_calm)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                val copyText = DebugLogStore.formatForCopy()
                if (copyText.isNotEmpty()) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("vaanisetu_debug_log", copyText))
                    Toast.makeText(
                        this@MainActivity,
                        UiLanguage.t(this@MainActivity, "debugLogCopied"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        val btnClose = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "debugLogClose")
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_ghost_calm)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { dialog.dismiss() }
        }
        btnRow.addView(btnClear)
        btnRow.addView(btnCopy)
        btnRow.addView(btnClose)
        card.addView(btnRow)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(18), 0, dp(18), 0)
            addView(card)
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
    }

    // ---- UI Language ----

    private fun applyUiLanguage() {
        updateHeaderTitle()
        swContinuous.text = UiLanguage.t(this, "continuous")
        swNumberBadges.text = UiLanguage.t(this, "numberBadges")
        swFeedbackPill.text = UiLanguage.t(this, "pillSwitch")
        swOnlineSpeech.text = UiLanguage.t(this, "onlineSpeechSwitch")

        tvRowAccessibilityTitle.text = UiLanguage.t(this, "a11ySettingsButton")
        tvRowEngineTitle.text = UiLanguage.t(this, "enginePrefix").trim().removeSuffix(":")
        tvRowLangTitle.text = UiLanguage.t(this, "langPrefix").trim().removeSuffix(":")
        tvRowUiLangTitle.text = UiLanguage.t(this, "settingsLanguage")
        tvRowUiLangValue.text = UiLanguage.label(UiLanguage.get(this))
        tvRowGuideTitle.text = UiLanguage.t(this, "helpTitle")
        tvRowGuideSub.text = UiLanguage.t(this, "guideSub")
        tvRowSetupDoctorTitle.text = UiLanguage.t(this, "setupDoctorTitle")
        tvRowSetupDoctorSub.text = UiLanguage.t(this, "setupDoctorSub")
        tvRowDebugLogTitle.text = UiLanguage.t(this, "debugLogTitle")
        tvRowDebugLogSub.text = UiLanguage.t(this, "debugLogSub")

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
                tvPackTitle.text = UiLanguage.t(this, "packTitle")
                if (status.isHindiInstalled) {
                    tvPackValue.text = UiLanguage.t(this, "packInstalled")
                    tvPackAction.text = UiLanguage.t(this, "packCheck")
                } else {
                    tvPackValue.text = UiLanguage.t(this, "packNotInstalled")
                    tvPackAction.text = UiLanguage.t(this, "packInstall")
                }
            }
        }
    }

    private fun refreshAccessibilityStatus() {
        val enabled = VaaniAccessibilityService.isEnabled(this)
        cardAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE
        tvAccessibilityStatus.text = UiLanguage.t(this, "a11yCardTitle")
        btnAccessibility.text = UiLanguage.t(this, "a11yCardButton")
        tvRowAccessibilityValue.text = UiLanguage.t(this, if (enabled) "a11yOn" else "a11yOff")
        tvRowAccessibilityValue.setTextColor(
            Color.parseColor(if (enabled) "#8FA8FF" else "#8A94A6")
        )
    }

    private fun refreshSpeechButtons() {
        val online = VaaniAccessibilityService.isOnlineSpeechEnabled(this)
        if (online) {
            rowSpeechEngine.isEnabled = false
            rowSpeechEngine.alpha = 0.55f
            tvRowEngineValue.text = UiLanguage.t(this, "onlineSpeechOverride")
        } else {
            rowSpeechEngine.isEnabled = true
            rowSpeechEngine.alpha = 1.0f
            tvRowEngineValue.text = SpeechEngineConfig.engineLabel(
                this, SpeechEngineConfig.getEngineId(this)
            )
        }
        tvRowLangValue.text = SpeechEngineConfig.languageLabel(
            this, SpeechEngineConfig.getLanguageMode(this)
        )
    }

    private fun refreshOnlineSpeechSwitch() {
        val enabled = VaaniAccessibilityService.isOnlineSpeechEnabled(this)
        if (swOnlineSpeech.isChecked != enabled) swOnlineSpeech.isChecked = enabled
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
        val labels = modes.map { SpeechEngineConfig.languageLabel(this, it) }.toTypedArray()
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

    // ---- Macros ----

    private fun showAddMacroDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_modal_v8)
            setPadding(dp(20), dp(22), dp(20), dp(20))
        }

        val tvTitle = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroDialogTitle")
            textSize = 15f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        card.addView(tvTitle)

        val etTrigger = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroTriggerHint")
            textSize = 13.5f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            setBackgroundResource(R.drawable.bg_oneui_input)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        val etChain = EditText(this).apply {
            hint = UiLanguage.t(this@MainActivity, "macroCommandHint")
            textSize = 13.5f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            setBackgroundResource(R.drawable.bg_oneui_input)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(18)
            }
        }
        card.addView(etTrigger)
        card.addView(etChain)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val btnCancel = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroCancel")
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_ghost_calm)
            setPadding(dp(18), dp(9), dp(18), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
            setOnClickListener { dialog.dismiss() }
        }
        val btnSave = TextView(this).apply {
            text = UiLanguage.t(this@MainActivity, "macroSave")
            textSize = 12.5f
            setTextColor(Color.parseColor("#E2E8FF"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn_primary_calm)
            setPadding(dp(22), dp(9), dp(22), dp(9))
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
            setPadding(dp(16), 0, dp(16), 0)
            addView(card)
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun refreshMacroList() {
        llMacroList.removeAllViews()
        val macros = MacroStore.loadAll(this)
        tvMacroHeroCount.text = when {
            macros.isEmpty() -> UiLanguage.t(this, "macrosTitle")
            macros.size == 1 -> "1 voice macro"
            else -> "${macros.size} voice macros"
        }
        if (macros.isEmpty()) {
            val empty = TextView(this).apply {
                text = UiLanguage.t(this@MainActivity, "macroEmpty")
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#8A94A6"))
                setPadding(dp(16), dp(36), dp(16), dp(36))
            }
            llMacroList.addView(empty)
            return
        }
        macros.forEachIndexed { idx, macro ->
            llMacroList.addView(macroRow(macro))
            if (idx < macros.size - 1) {
                val divider = View(this).apply {
                    setBackgroundColor(Color.parseColor("#12FFFFFF"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
                    ).apply {
                        marginStart = dp(18)
                        marginEnd = dp(18)
                    }
                }
                llMacroList.addView(divider)
            }
        }
    }

    private fun macroRow(macro: Macro): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val rippleAttr = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, rippleAttr, true)
            setBackgroundResource(rippleAttr.resourceId)
            setPadding(dp(18), dp(17), dp(14), dp(17))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Left circular lightning badge (matches v8 card)
        val iconWrap = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_macro_icon_circle)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(14)
            }
        }
        val bolt = ImageView(this).apply {
            setImageResource(R.drawable.ic_nav_macros)
            setColorFilter(Color.parseColor("#8FA8FF"))
            layoutParams = FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER)
        }
        iconWrap.addView(bolt)

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { testMacro(macro) }
        }
        val tvTrig = TextView(this).apply {
            text = macro.triggerPhrase
            textSize = 15.5f
            setTextColor(Color.WHITE)
        }
        val tvCmd = TextView(this).apply {
            text = macro.commandChain
            textSize = 12.5f
            setTextColor(Color.parseColor("#8A94A6"))
            setPadding(0, dp(4), 0, 0)
        }
        textCol.addView(tvTrig)
        textCol.addView(tvCmd)

        val btnDelete = TextView(this).apply {
            text = "×"
            textSize = 19f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(dp(12), dp(4), dp(4), dp(4))
            setOnClickListener { showDeleteMacroDialog(macro) }
        }
        row.addView(iconWrap)
        row.addView(textCol)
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
            dangerPrimary = true,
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
