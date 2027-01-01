package com.aaqib.vaanisetu.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.speech.SpeechRecognizer
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.ServiceCompat
import com.aaqib.vaanisetu.R
import com.aaqib.vaanisetu.debug.DebugLogStore
import com.aaqib.vaanisetu.debug.TimingTrace
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.AppAliasStore
import com.aaqib.vaanisetu.parser.ChatterPolicy
import com.aaqib.vaanisetu.parser.AppNameMatcher
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.NBestPolicy
import com.aaqib.vaanisetu.parser.HindiDictionary
import com.aaqib.vaanisetu.parser.PhoneticNormalizer
import com.aaqib.vaanisetu.parser.ScrollDirection
import com.aaqib.vaanisetu.parser.VoiceCommand
import com.aaqib.vaanisetu.voice.CallStateHelper
import com.aaqib.vaanisetu.voice.HindiSpeechEngine
import com.aaqib.vaanisetu.voice.ThrottlePolicy
import com.aaqib.vaanisetu.voice.SpeechModePolicy

/**
 * VaaniSetu ka AccessibilityService — voice command ko screen action mein badalta hai.
 *
 * - OpenApp: launcher apps mein Hindi/English naam se dhoondh kar kholta hai
 *   (exact na mile to phonetic fallback: "कैलकुलेटर" ↔ "Calculator").
 * - ShowNumbers: clickable nodes par number badge dikhata hai (password field kabhi nahi).
 * - ClickByText / TypeText: Smart Wait — target na mile to har 250ms par
 *   max 4500ms tak retry, milte hi turant action (fixed delay ke bharose nahi).
 *   Bhaari app (YouTube) ke cold-start par bhi kaam kare, isliye 4.5s tak.
 * - Mini diagnostic pill: bubble se command chale to bubble ke paas 3s ke
 *   liye "सुना: '...' → स्टेप 1/2..." ya error ki wajah dikhti hai.
 * - Rock-solid TypeText: focus + click → ACTION_SET_TEXT → Clipboard + paste
 *   fallback; submitAfterType ho to SDK 30+ par IME Enter se search submit.
 * - ClickByText: HindiDictionary ke 55+ button synonyms + phonetic fallback
 *   (cross-script). Ek hi naam ke kai button milen to sabse saaf/shirsh
 *   match par click karo — bina poochhe number overlay kabhi mat dikhao.
 *   Number overlay sirf tabhi dikhe jab user khud "नंबर दिखाओ" bole.
 * - Camera/Media: "फोटो खींचो" → shutter button; "वीडियो चलाओ / रोको" →
 *   screen par play/pause button click. (System media key-event ka
 *   AccessibilityService mein koi public API nahi hai — isliye click hi
 *   ekmatra rasta hai; key-event fallback hataya gaya.)
 * - Unknown command par ek chhota sahi Hindi example sujhao.
 * - Lock screen / AOD: screen off hote hi bubble + number overlay chhupao;
 *   unlock par pehle on raha bubble wapas dikhao.
 * - Notification + Quick Settings Tile: bubble ke bina kisi bhi app se
 *   mic chalao (ShortcutTriggerActivity se).
 * - Multi-step chain: App ke baad ~800ms, click ke baad ~900ms.
 * - Sunna: notification / Quick Settings tile / Accessibility Shortcut se
 *   toggle hota hai. Continuous mode on ho to har command ke baad phir
 *   sunta hai; "सुनना बंद करो" ya 3 baar sannata ya screen off par khud band.
 * - Macro: pehle MacroStore mein trigger dhoondhta hai, phir parser chalata hai.
 * - Battery: number overlay band ho to onAccessibilityEvent mein turant return.
 * - Lifecycle: onUnbind/onDestroy par engine, overlay, receiver poori tarah cleanup.
 * - Koi custom floating bubble nahi — number overlay (OverlayManager) hi bacha hai.
 */
class VaaniAccessibilityService : AccessibilityService() {

    private lateinit var mainHandler: Handler
    private lateinit var overlayManager: OverlayManager
    private var feedbackPillManager: FeedbackPillManager? = null
    private var speechEngine: HindiSpeechEngine? = null
    private var numberedNodes: List<AccessibilityNodeInfo> = emptyList()
    private var numberedLabels: List<String> = emptyList()
    private var numberedPackage: String = ""
    private enum class DisambigAction {
        CLICK, SWIPE_LEFT, SWIPE_RIGHT, SWIPE_UP, SWIPE_DOWN, LONG_PRESS
    }

    private enum class CandidateMode {
        CLICKABLE, LONG_CLICKABLE, SWIPEABLE
    }

    private var gestureTrailOverlay: GestureTrailOverlay? = null
    private var disambiguationNodes: List<AccessibilityNodeInfo> = emptyList()
    private var pendingDisambigAction: DisambigAction = DisambigAction.CLICK
    private var pendingDisambigPackage: String = ""
    private var pendingDisambigExpiresAtMs: Long = 0L
    private val pendingDisambigTimeoutRunnable = Runnable {
        if (disambiguationNodes.isNotEmpty()) {
            clearDisambiguationState()
            feedbackPillManager?.showMessage("समय खत्म हो गया — रद्द किया")
        }
    }
    private var suppressNextErrorPill: Boolean = false

    /** Continuous session chal rahi hai ya nahi (toggle se band hone tak). */
    private var listeningSessionActive = false

    /** 30-second Auto-Sleep Inactivity Watchdog (Voice Access style). */
    private val continuousRestartRunnable = Runnable {
        if (!listeningSessionActive) return@Runnable
        if (!isContinuousEnabled(this)) {
            stopListeningSession()
            return@Runnable
        }
        try {
            ensureEngine().startListening()
        } catch (_: Exception) {
            stopListeningSession()
        }
    }

    private val inactivityStopRunnable = Runnable {
        if (listeningSessionActive) {
            stopListeningSession()
        }
    }

    private fun resetInactivityTimer() {
        if (!::mainHandler.isInitialized) return
        mainHandler.removeCallbacks(inactivityStopRunnable)
        if (listeningSessionActive) {
            mainHandler.postDelayed(inactivityStopRunnable, INACTIVITY_TIMEOUT_MS)
        }
    }

    private fun cancelInactivityTimer() {
        if (!::mainHandler.isInitialized) return
        mainHandler.removeCallbacks(inactivityStopRunnable)
    }

    /** Lagatar kitni baar sannata (NO_MATCH / SPEECH_TIMEOUT) aaya — 3 par auto-stop. */
    private var consecutiveNoMatchCount = 0

    /** Lagatar kitni baar BUSY/CLIENT error aaya — 2 par auto-stop. */
    private var consecutiveRecoverErrors = 0
    private val throttlePolicy = ThrottlePolicy()

    /** Aakhri error recoverable tha (BUSY/CLIENT) — engine khud retry karega. */
    private var lastErrorWasRecoverable = false

    /** Aakhri step ka result — pill par dikhane ke liye. */
    private var lastStepResult = ""

    /**
     * Aakhri kaamyaab atomic command — "फिर से / again" isi ko dohrata hai.
     * Sirf ✓ wala step yaad rehta hai; StopListening / RepeatLast / Unknown
     * kabhi record nahi hote (rule 13: destructive kabhi auto-repeat nahi).
     * B11 (M31): saath mein package + time bhi yaad rakho — doosre app mein
     * jaakar "फिर से" bolo to purana action dobara nahi chalna chahiye.
     */
    private var lastExecutedCommand: VoiceCommand? = null
    private var lastExecutedPackage: String? = null
    private var lastExecutedAt: Long = 0L

    /** Aakhri poori chain — "फिर से पूरा / again whole thing" isi ko dohrata hai. */
    private var lastExecutedChain: List<VoiceCommand>? = null
    private var lastChainPackage: String? = null
    private var lastChainAt: Long = 0L

    /** Abhi foreground mein kaunsa app hai (package) — repeat staleness ke liye. */
    private fun currentForegroundPackage(): String? {
        return try {
            rootInActiveWindow?.packageName?.toString()
        } catch (e: Exception) {
            null
        }
    }

    private fun isSafeRepeatableCommand(cmd: VoiceCommand, wasDirectClick: Boolean = true): Boolean = when (cmd) {
        is VoiceCommand.Scroll,
        is VoiceCommand.Swipe,
        VoiceCommand.VolumeUp,
        VoiceCommand.VolumeDown,
        VoiceCommand.VolumeMute,
        VoiceCommand.VolumeUnmute,
        is VoiceCommand.SetVolume,
        VoiceCommand.NavigateBack,
        is VoiceCommand.ToggleTorch,
        VoiceCommand.OpenNotifications,
        VoiceCommand.OpenQuickSettings -> true
        is VoiceCommand.ClickByText -> wasDirectClick &&
            cmd.text.trim().lowercase() !in setOf("send", "भेजें", "भेजो", "सेंड")
        else -> false
    }

    /** Atomic repeat stale hai ya nahi — package badla ho ya 60s beet gaye hon to stale. */
    private fun isAtomicRepeatStale(): Boolean {
        if (lastExecutedAt > 0L && (SystemClock.uptimeMillis() - lastExecutedAt) > 60_000L) return true
        // Bug fix (20 Dec): "पीछे जाओ" ke baad "फिर से" — back se
        // package badal jata hai, isliye stale mana gaya tha. Back
        // dohrana hi iraada hai, package jaanch is par nahi.
        if (lastExecutedCommand is VoiceCommand.NavigateBack) return false
        val stored = lastExecutedPackage ?: return false
        val current = currentForegroundPackage() ?: return false
        return stored != current
    }

    /** Chain repeat stale hai ya nahi — package badla ho ya 60s beet gaye hon to stale. */
    private fun isChainRepeatStale(): Boolean {
        if (lastChainAt > 0L && (SystemClock.uptimeMillis() - lastChainAt) > 60_000L) return true
        val stored = lastChainPackage ?: return false
        val current = currentForegroundPackage() ?: return false
        return stored != current
    }

    /** Naya session / band — pichla action bhool jao (stale repeat se bacho). */
    private fun clearRepeatMemory() {
        lastExecutedCommand = null
        lastExecutedPackage = null
        lastExecutedAt = 0L
        lastExecutedChain = null
        lastChainPackage = null
        lastChainAt = 0L
    }

    private var accessibilityButtonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null
    private var screenReceiverRegistered = false
    private var modeChangedListener: AudioManager.OnModeChangedListener? = null

    private data class PendingConfirmation(
        val node: AccessibilityNodeInfo,
        val label: String,
        val packageName: String,
        val expiresAtMs: Long
    )

    private var pendingConfirmation: PendingConfirmation? = null
    private var chainCancelled = false
    private var chainRunning = false
    private var suppressPartialPillUntilMs = 0L
    private var queuedChain: (() -> Unit)? = null

    // Timing log: action ke baad screen badalne ka intezaar. Pehla
    // doosri app ka window-change 3 second ke andar aaye to wahi
    // "screen badli" ka samay hai; na aaye to timing mein "-" rehta hai.
    private var awaitingScreenTrace: TimingTrace? = null
    private var awaitingScreenSinceMs: Long = 0L
    private var lastClickWasDirect = false
    private val pendingTimeoutRunnable = Runnable {
        if (pendingConfirmation != null) {
            pendingConfirmation = null
            feedbackPillManager?.showMessage("समय खत्म हो गया — रद्द किया")
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        mainHandler = Handler(Looper.getMainLooper())
        DebugLogStore.init(this)
        overlayManager = OverlayManager(this)
        feedbackPillManager = FeedbackPillManager(this)
        gestureTrailOverlay = GestureTrailOverlay(this)
        instance = this
        registerAccessibilityButtonCallback()
        registerScreenReceiver()
        registerAudioModeListener()
        showReadyNotification()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Timing log: screen badli kya? Ye check overlay wale early-return
        // se PEHLE hai, warna number band hone par kabhi chalega hi nahi.
        val pendingTrace = awaitingScreenTrace
        if (pendingTrace != null) {
            if (SystemClock.uptimeMillis() - awaitingScreenSinceMs > 3000L) {
                awaitingScreenTrace = null
            } else if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                event.packageName != null && event.packageName != packageName
            ) {
                pendingTrace.mark(TimingTrace.Stage.SCREEN_CHANGED)
                // Sirf tabhi update karo jab aakhri entry wahi command ho
                // jiski screen-timing abhi khaali hai.
                val lastTiming = DebugLogStore.snapshot().lastOrNull()?.timing.orEmpty()
                if (lastTiming.contains("action>screen=-")) {
                    DebugLogStore.updateLastTiming(pendingTrace.summary())
                }
                awaitingScreenTrace = null
            }
        }
        // Disambiguation ("Which one?") badges active hon to unhe 40-badge se kabhi overwrite mat karo.
        if (disambiguationNodes.isNotEmpty()) return
        // Number overlay band ho to koi processing nahi — battery bachao.
        if (!::overlayManager.isInitialized || !overlayManager.isShowing()) return
        // Screen badle aur number dikh rahe hon to badge naye screen par refresh karo.
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            try {
                showNumbersInternal()
            } catch (e: Exception) {
                // Refresh fail ho to purane badge hi rehne do.
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    /** Engine, overlay, receiver — sab kuch poori tarah band karo. */
    private fun cleanup() {
        unregisterAccessibilityButtonCallback()
        unregisterAudioModeListener()
        unregisterScreenReceiver()
        hideReadyNotification()
        hideNumbers()
        clearDisambiguationState()
        try {
            gestureTrailOverlay?.hide()
        } catch (_: Exception) {}
        try {
            feedbackPillManager?.hide()
        } catch (e: Exception) {
            // Ignore karo.
        }
        feedbackPillManager = null
        listeningSessionActive = false
        pendingConfirmation = null
        chainCancelled = true
        clearDisambiguationState()
        hideNumbers()
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacksAndMessages(null)
        }
        try {
            speechEngine?.destroy()
        } catch (e: Exception) {
            // Destroy mein bhi kuch bigde to app nahi girni chahiye.
        }
        speechEngine = null
        if (::overlayManager.isInitialized) {
            try {
                overlayManager.hideNumbers()
            } catch (e: Exception) {
                // Ignore karo.
            }
        }
        numberedNodes = emptyList()
        disambiguationNodes = emptyList()
        pendingDisambigPackage = ""
        pendingDisambigExpiresAtMs = 0L
        clearRepeatMemory()
        if (instance == this) instance = null
    }

    // ---- Accessibility Shortcut button (system-native) ----

    private fun registerAccessibilityButtonCallback() {
        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                toggleListening()
            }

            override fun onAvailabilityChanged(
                controller: AccessibilityButtonController,
                available: Boolean
            ) {
                // Shortcut available ho ya na ho — kuch nahi karna.
            }
        }
        accessibilityButtonCallback = callback
        try {
            accessibilityButtonController.registerAccessibilityButtonCallback(callback)
        } catch (e: Exception) {
            // Bina button wale device par ignore karo.
        }
    }

    private fun unregisterAccessibilityButtonCallback() {
        accessibilityButtonCallback?.let {
            try {
                accessibilityButtonController.unregisterAccessibilityButtonCallback(it)
            } catch (e: Exception) {
                // Ignore karo.
            }
            accessibilityButtonCallback = null
        }
    }

    // ---- Lock screen / AOD: screen off par overlay chhupao + sunna band karo ----

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    hideNumbers()
                    stopListeningSession()
                    // stopListeningSession "सुनना बंद" pill dikhata hai —
                    // lock screen par use turant hata do.
                    feedbackPillManager?.hide()
                }
                Intent.ACTION_USER_PRESENT -> {
                    // Bubble hat gaya — unlock par kuch wapas nahi lana.
                }
                ACTION_TOGGLE_LISTENING -> {
                    // Notification dabai — shade band karo, phir mic toggle karo.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                    }
                    mainHandler.postDelayed({ toggleListening() }, 300)
                }
                ACTION_STOP_LISTENING -> {
                    if (listeningSessionActive || speechEngine?.isCurrentlyListening() == true) {
                        stopListeningSession()
                    }
                }
            }
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(ACTION_TOGGLE_LISTENING)
            addAction(ACTION_STOP_LISTENING)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenOffReceiver, filter)
            }
            screenReceiverRegistered = true
        } catch (e: Exception) {
            screenReceiverRegistered = false
        }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (e: Exception) {
            // Pehle se unregister ho to ignore karo.
        }
        screenReceiverRegistered = false
    }

    // ---- Smart Toggle Notification: live halat ke hisaab se text ----

    private fun showReadyNotification() {
        updateReadyNotification(false)
    }

    private fun isAudioMusicActive(): Boolean {
        return try {
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isCallInProgress(): Boolean {
        return try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            CallStateHelper.isCallOrRingtoneMode(am.mode)
        } catch (_: Exception) {
            false
        }
    }

    private fun registerAudioModeListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || modeChangedListener != null) return
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val listener = AudioManager.OnModeChangedListener { mode ->
            if (CallStateHelper.isCallOrRingtoneMode(mode) && listeningSessionActive) {
                DebugLogStore.record(
                    audioMode = currentAudioModeLabel(),
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "CallGuard",
                    status = "IGNORED",
                    detail = "Call/Ringtone detected (mode=$mode) — stopped listening",
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                )
                stopListeningSession()
            }
        }
        modeChangedListener = listener
        try {
            am.addOnModeChangedListener(mainExecutor, listener)
        } catch (_: Exception) {
            modeChangedListener = null
        }
    }

    private fun unregisterAudioModeListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val listener = modeChangedListener ?: return
        modeChangedListener = null
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.removeOnModeChangedListener(listener)
        } catch (_: Exception) {
        }
    }

    private fun buildServiceNotification(listening: Boolean): Notification? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return null
            }
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID, "VaaniSetu", NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            manager.createNotificationChannel(channel)
        }
        val toggleIntent = Intent(ACTION_TOGGLE_LISTENING).setPackage(packageName)
        val pendingToggle = PendingIntent.getBroadcast(
            this, 0, toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val (title, text) = if (listening) {
            "VaaniSetu is listening" to "रोकने के लिए टैप करें"
        } else {
            "VaaniSetu is ready" to "शुरू करने के लिए टैप करें"
        }
        builder
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_vaani)
            .setContentIntent(pendingToggle)
            .setOngoing(true)

        if (listening) {
            val stopIntent = Intent(ACTION_STOP_LISTENING).setPackage(packageName)
            val pendingStop = PendingIntent.getBroadcast(
                this, 1, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                Notification.Action.Builder(null, "Stop", pendingStop).build()
            )
        }
        return builder.build()
    }

    private fun promoteToMicForeground() {
        val notification = buildServiceNotification(true) ?: return
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (e: Exception) {
            // Android 14+ background start restriction fallback: log cleanly and continue
            DebugLogStore.record(
                audioMode = "System",
                rawTop = "",
                nBest = emptyList(),
                normalized = "",
                parsedCommand = "FGS_Start",
                status = "WARN",
                detail = "startForeground fallback: ${e.javaClass.simpleName}: ${e.message}",
                musicActive = isAudioMusicActive()
            )
        }
    }

    private fun detachMicForeground() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        } catch (_: Exception) {
        }
    }

    private fun updateReadyNotification(listening: Boolean) {
        val notification = buildServiceNotification(listening) ?: return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, notification)
    }

    /** Tile ki halat taaza karne ko kaho (QS panel khula ho to turant dikhe). */
    private fun requestTileRefresh() {
        try {
            TileService.requestListeningState(
                this,
                ComponentName(this, VaaniQuickTileService::class.java)
            )
        } catch (e: Exception) {
            // Tile add na hua ho to ignore karo.
        }
    }

    private fun hideReadyNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID)
    }

    // ---- Spoken text entry point (MainActivity + floating bubble, dono) ----

    private fun captureScreenSnapshot(): ScreenSafetySnapshot {
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        val pkg = root?.packageName?.toString().orEmpty()
        if (root == null) {
            return ScreenSafetySnapshot(pkg, isPasswordInputFocused(), emptyList(), 0, false)
        }
        var hasPwd = isPasswordInputFocused()
        var visibleCount = 0
        val texts = ArrayList<String>(40)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
            if (n.isVisibleToUser) {
                visibleCount++
                if (n.isPassword) hasPwd = true
                if (texts.size < 60) {
                    val lbl = nodeLabel(n)
                    if (lbl.isNotEmpty()) texts.add(lbl)
                }
            }
        }
        val isLauncher = pkg.contains("launcher", ignoreCase = true)
        return ScreenSafetySnapshot(pkg, hasPwd, texts, visibleCount, isLauncher)
    }

    private fun handleCancelNow(onStep: (String) -> Unit, rawText: String, nBest: List<String>, audioMode: String) {
        chainCancelled = true
        pendingConfirmation = null
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingTimeoutRunnable)
        }
        clearDisambiguationState()
        DebugLogStore.record(
            audioMode = audioMode,
            rawTop = rawText,
            nBest = nBest,
            normalized = "रद्द करो",
            parsedCommand = "CancelAction",
            status = "SUCCESS",
            detail = "रद्द किया ✓",
            musicActive = isAudioMusicActive(),
            recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
        )
        postStep(onStep, "रद्द किया ✓")
        feedbackPillManager?.showMessage("रद्द किया ✓")
        scheduleContinuousRestart()
    }

    private fun handleDisambiguationReply(
        idx: Int,
        rawText: String,
        nBest: List<String>,
        audioMode: String,
        onStep: (String) -> Unit
    ) {
        val nodes = disambiguationNodes
        val action = pendingDisambigAction
        val storedPkg = pendingDisambigPackage
        val expiresAt = pendingDisambigExpiresAtMs
        clearDisambiguationState()

        if (idx !in nodes.indices || SystemClock.uptimeMillis() > expiresAt) {
            postStep(onStep, "समय खत्म हो गया — रद्द किया")
            feedbackPillManager?.showMessage("समय खत्म हो गया — रद्द किया")
            scheduleContinuousRestart()
            return
        }
        val curPkg = currentForegroundPackage().orEmpty()
        if (storedPkg.isNotEmpty() && curPkg != storedPkg) {
            postStep(onStep, "स्क्रीन बदल गई — रद्द किया")
            feedbackPillManager?.showMessage("स्क्रीन बदल गई — रद्द किया")
            scheduleContinuousRestart()
            return
        }
        val chosen = nodes[idx]
        try { chosen.refresh() } catch (_: Exception) {}
        val res = executeDisambigAction("विकल्प ${idx + 1}", chosen, action)
        DebugLogStore.record(
            audioMode = audioMode,
            rawTop = rawText,
            nBest = nBest,
            normalized = "विकल्प ${idx + 1}",
            parsedCommand = "DisambigSelect(${idx + 1})",
            status = if (res.contains("✓")) "SUCCESS" else "FAILED",
            detail = res,
            musicActive = isAudioMusicActive(),
            recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
        )
        postStep(onStep, res)
        feedbackPillManager?.showMessage(res)
        scheduleContinuousRestart()
    }

    private fun handleConfirmNow(onStep: (String) -> Unit, rawText: String, nBest: List<String>, audioMode: String) {
        val pending = pendingConfirmation
        pendingConfirmation = null
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingTimeoutRunnable)
        }
        if (pending == null || SystemClock.uptimeMillis() > pending.expiresAtMs) {
            postStep(onStep, "पुष्टि का समय खत्म हो गया — रद्द किया")
            feedbackPillManager?.showMessage("समय खत्म हो गया — रद्द किया")
            scheduleContinuousRestart()
            return
        }
        val curPkg = currentForegroundPackage().orEmpty()
        if (pending.packageName.isNotEmpty() && curPkg != pending.packageName) {
            postStep(onStep, "स्क्रीन बदल गई — रद्द किया")
            feedbackPillManager?.showMessage("स्क्रीन बदल गई — रद्द किया")
            scheduleContinuousRestart()
            return
        }
        // Audit fix: pushti wala node bhi taaza jaancho — 10 second
        // purana node sirf package dekhkar nahi dabega.
        val freshOk = try { pending.node.refresh() } catch (_: Exception) { false }
        if (!freshOk || !pending.node.isVisibleToUser ||
            nodeLabel(pending.node) != pending.label
        ) {
            postStep(onStep, "स्क्रीन बदल गई — रद्द किया")
            feedbackPillManager?.showMessage("स्क्रीन बदल गई — रद्द किया")
            scheduleContinuousRestart()
            return
        }
        val ok = clickNode(pending.node)
        val msg = if (ok) "\"${pending.label}\" दबा दिया ✓" else "\"${pending.label}\" नहीं मिला"
        DebugLogStore.record(
            audioMode = audioMode,
            rawTop = rawText,
            nBest = nBest,
            normalized = "पक्का करो",
            parsedCommand = "ConfirmAction(${pending.label})",
            status = if (ok) "SUCCESS" else "FAILED",
            detail = msg,
            musicActive = isAudioMusicActive(),
            recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
        )
        postStep(onStep, msg)
        feedbackPillManager?.showMessage(msg)
        scheduleContinuousRestart()
    }

    private fun isPasswordInputFocused(): Boolean {
        return try {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isPassword == true
        } catch (_: Exception) {
            false
        }
    }

    private fun currentAudioModeLabel(): String = when {
        speechEngine?.isUsingTinyAsr() == true -> "TinyASR"
        speechEngine?.isUsingSegmentedPipe() == true -> "Pipe"
        else -> "SingleShot"
    }

    private fun handleSpokenTextInternal(
        text: String,
        onStep: (String) -> Unit,
        nBest: List<String> = listOf(text),
        trace: TimingTrace? = null
    ) {
        val pwdFocused = isPasswordInputFocused()
        val audioMode = currentAudioModeLabel()
        // Pill dikh rahi thi (session chal raha hai) aur user ne sirf
        // "बंद करो" / "रोको" bola — matlab sunna band karo, Home nahi.
        val trimmed = text.trim().lowercase()
        if (listeningSessionActive && trimmed in setOf(
                "रोको", "stop", "स्टॉप"
            )
        ) {
            DebugLogStore.record(
                audioMode = audioMode,
                rawTop = text,
                nBest = nBest,
                normalized = trimmed,
                parsedCommand = "StopListening",
                status = "SUCCESS",
                detail = "सुनना बंद कर दिया ✓",
                isPasswordFocused = pwdFocused,
                musicActive = isAudioMusicActive()
            )
            postStep(onStep, "सुनना बंद कर दिया ✓")
            stopListeningSession()
            return
        }
        // B10 (M31): StopListening macro se PEHLE — system phrase hamesha jeete.
        // Sirf tab jab chain ka PEHLA step hi stop ho ("यूट्यूब खोलो और सुनना
        // बंद करो" mein pehla step YouTube chalna chahiye, isliye firstOrNull).
        val hasPending = pendingConfirmation != null &&
            SystemClock.uptimeMillis() <= (pendingConfirmation?.expiresAtMs ?: 0L)
        val parseRes = HindiCommandParser.parseChainWithNorm(text, hasPendingConfirmation = hasPending)
        trace?.mark(TimingTrace.Stage.PARSED)
        val parsed = parseRes.commands
        val normLine = parseRes.normalizedText
        if (parsed.firstOrNull() is VoiceCommand.CancelAction) {
            handleCancelNow(onStep, text, nBest, audioMode)
            return
        }
        // Precedence: if pendingDisambiguation is active, check whole-utterance reply FIRST;
        // if user speaks any other command instead, cancel disambiguation and run the new command.
        val activeDisambig = disambiguationNodes.isNotEmpty() &&
            SystemClock.uptimeMillis() <= pendingDisambigExpiresAtMs
        if (activeDisambig) {
            val anyNum = DisambiguationPolicy.parseNumberOrReply(text)
            if (anyNum != null) {
                val replyIdx = if (anyNum == -1) disambiguationNodes.size - 1 else anyNum - 1
                if (replyIdx in disambiguationNodes.indices) {
                    handleDisambiguationReply(replyIdx, text, nBest, audioMode, onStep)
                } else {
                    val msg = "सिर्फ़ 1 से ${disambiguationNodes.size} बोलें (या 'रद्द करो')"
                    postStep(onStep, msg)
                    feedbackPillManager?.showMessage(msg)
                    scheduleContinuousRestart()
                }
                return
            } else {
                clearDisambiguationState()
            }
        }
        if (parsed.firstOrNull() is VoiceCommand.ConfirmAction) {
            handleConfirmNow(onStep, text, nBest, audioMode)
            return
        }
        val snap = captureScreenSnapshot()
        if (ScreenSafetyPolicy.isSensitiveScreen(snap)) {
            // Audit fix: taala poori chain par — pehla step safe ho aur
            // doosra TypeText ho to bhi poori chain rukegi.
            if (!ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(parsed)) {
                DebugLogStore.record(
                    audioMode = audioMode,
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "SensitiveScreenBlock",
                    status = "IGNORED",
                    detail = "सुरक्षा के लिए संवेदनशील स्क्रीन पर कमांड बंद हैं",
                    isPasswordFocused = true,
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                )
                postStep(onStep, "सुरक्षा के लिए संवेदनशील स्क्रीन पर कमांड बंद हैं")
                feedbackPillManager?.showMessage("संवेदनशील स्क्रीन — कमांड बंद")
                scheduleContinuousRestart()
                return
            }
        }
        if (parsed.firstOrNull() is VoiceCommand.StopListening) {
            DebugLogStore.record(
                audioMode = audioMode,
                rawTop = text,
                nBest = nBest,
                normalized = trimmed,
                parsedCommand = "StopListening",
                status = "SUCCESS",
                detail = "सुनना बंद कर दिया ✓",
                isPasswordFocused = pwdFocused,
                musicActive = isAudioMusicActive()
            )
            postStep(onStep, "सुनना बंद कर दिया ✓")
            stopListeningSession()
            return
        }
        val macro = MacroStore.findByTrigger(this, text)
        var effectiveNormLine = normLine
        val commands = if (macro != null) {
            postStep(onStep, "मैक्रो चला: ${macro.triggerPhrase} ✓")
            HindiCommandParser.parseChain(macro.commandChain)
        } else if ((parsed.isEmpty() || parsed.all { it is VoiceCommand.Unknown }) &&
            !ChatterPolicy.isChatter(text, parsed)
        ) {
            // Audit fix: baatcheet par n-best fallback nahi chalega —
            // fallback se bana click chatter-rok se nikal jata tha.
            val fb = NBestPolicy.selectFallback(nBest) { alt ->
                HindiCommandParser.parseChainWithNorm(alt, hasPendingConfirmation = pendingConfirmation != null)
            }
            if (fb != null) {
                effectiveNormLine = "nBestFallback: ${fb.normalizedText}"
                fb.commands
            } else {
                parsed
            }
        } else {
            parsed
        }
        // Chatter-रोक (CONTRACT §6): लंबी बातचीत चुपचाप अनदेखा —
        // न action, न "समझ नहीं आया" pill. Log mein nishan rehta hai.
        if (macro == null && ChatterPolicy.isChatter(text, commands)) {
            DebugLogStore.record(
                audioMode = audioMode,
                rawTop = text,
                nBest = nBest,
                normalized = normLine.ifEmpty { trimmed },
                parsedCommand = "Chatter",
                status = "IGNORED",
                detail = "बातचीत — अनदेखा",
                isPasswordFocused = pwdFocused,
                musicActive = isAudioMusicActive()
            )
            feedbackPillManager?.hide()
            suppressPartialPillUntilMs = SystemClock.uptimeMillis() + 6_000L
            scheduleContinuousRestart()
            return
        }
        if (commands.isEmpty()) {
            DebugLogStore.record(
                audioMode = audioMode,
                rawTop = text,
                nBest = nBest,
                normalized = normLine.ifEmpty { trimmed },
                parsedCommand = "Empty",
                status = "IGNORED",
                detail = "कोई कमांड समझ नहीं आया।",
                isPasswordFocused = pwdFocused,
                musicActive = isAudioMusicActive()
            )
            postStep(onStep, "कोई कमांड समझ नहीं आया।")
            scheduleContinuousRestart()
            return
        }
        // Macro/nBest se bani chain bhi taale se guzre (audit fix).
        if (ScreenSafetyPolicy.isSensitiveScreen(captureScreenSnapshot()) &&
            !ScreenSafetyPolicy.chainAllowedOnSensitiveScreen(commands)
        ) {
            postStep(onStep, "सुरक्षा के लिए संवेदनशील स्क्रीन पर कमांड बंद हैं")
            feedbackPillManager?.showMessage("संवेदनशील स्क्रीन — कमांड बंद")
            scheduleContinuousRestart()
            return
        }
        // Poori chain khatm hone ke 400ms baad hi mic phir suno —
        // beech mein restart chain se takra jata hai.
        executeChain(commands, onStep, rawTop = text, nBest = nBest, normLine = effectiveNormLine, audioMode = audioMode, pwdFocused = pwdFocused, trace = trace) {
            scheduleContinuousRestart()
        }
    }

    // ---- Floating mic bubble ----

    private fun ensureEngine(): HindiSpeechEngine {
        speechEngine?.let { return it }
        val engine = HindiSpeechEngine(
            context = this,
            onListeningChanged = { listening ->
                onServiceListeningChanged?.invoke(listening || listeningSessionActive)
                // Continuous session ke beech ka chhota gap (end-of-speech)
                // UI ko mat hilao — sirf session start/stop par update karo.
                if (listening) {
                    updateReadyNotification(true)
                    requestTileRefresh()
                } else if (!listeningSessionActive) {
                    updateReadyNotification(false)
                    requestTileRefresh()
                }
            },
            onStatusText = { },
            onPartialText = { partial ->
                resetInactivityTimer()
                // Taiyari (CONTRACT §5): bolte waqt hi app-list cache
                // garam kar lo, taaki final par PackageManager query
                // action ko dheema na kare. Partial par action kabhi nahi.
                refreshLauncherCacheIfStale()
                // Bug fix: reel/baatcheet ke partial pill ko loop mein
                // na rakhein — chatter ke baad kuch der partial pill band.
                if (SystemClock.uptimeMillis() >= suppressPartialPillUntilMs) {
                    feedbackPillManager?.showListening(partial)
                }
                onServicePartialText?.invoke(partial)
            },
            onFinalResults = { results, trace ->
                val text = results.firstOrNull().orEmpty()
                consecutiveRecoverErrors = 0
                throttlePolicy.onSuccess()
                onServiceFinalText?.invoke(text)
                if (text.isBlank()) {
                    // Khaali result — koi chain nahi, mic seedha phir suno.
                    scheduleContinuousRestart()
                } else {
                    consecutiveNoMatchCount = 0
                    resetInactivityTimer()
                    feedbackPillManager?.showMessage("सुना: '$text'")
                    handleSpokenTextInternal(text, onStepLog ?: {}, nBest = results, trace = trace)
                }
            },
            onErrorText = { errorMsg ->
                if (::mainHandler.isInitialized) {
                    mainHandler.post {
                        onStepLog?.invoke("सुनने में त्रुटि: $errorMsg")
                    }
                }
                val eng = speechEngine
                val errMode = when {
                    eng?.isUsingTinyAsr() == true -> "TinyASR"
                    eng?.lastErrorWasSegmented == true -> "Pipe"
                    else -> "SingleShot"
                }
                val diagDetail = "$errorMsg (seg=${eng?.lastErrorWasSegmented}, gotSeg=${eng?.lastErrorGotSegment}, retry=${eng?.lastErrorRetryCount}, ops=[${eng?.recentOpsSummary()}])"
                DebugLogStore.record(
                    audioMode = errMode,
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "SpeechError",
                    status = "FAILED",
                    detail = diagDetail,
                    isPasswordFocused = isPasswordInputFocused(),
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = eng?.activeRecognizerSummary().orEmpty()
                )
                if (suppressNextErrorPill) {
                    suppressNextErrorPill = false
                } else {
                    feedbackPillManager?.showMessage(errorMsg)
                }
                scheduleContinuousRestart()
            },
            onErrorCode = { code ->
                when (code) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        lastErrorWasRecoverable = false
                        consecutiveNoMatchCount++
                        if (consecutiveNoMatchCount >= 6) {
                            stopListeningSession()
                        } else {
                            suppressNextErrorPill = true
                        }
                    }
                    SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> {
                        // Recognizer ne rok lagayi hai (18 Dec log) — turant
                        // dobara start karne se rok lambi hoti hai. Cooldown
                        // lagao, session band karo, wajah saaf batao.
                        lastErrorWasRecoverable = false
                        suppressNextErrorPill = true
                        val waitSec = throttlePolicy.onThrottled()
                        stopListeningSession()
                        feedbackPillManager?.showMessage(
                            "आवाज़ सेवा ने रोक लगाई है — $waitSec सेकंड बाद फिर चालू करो"
                        )
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                        // Engine 350ms baad khud retry karega — pehli baar
                        // mauka do, lagatar doosri baar aaye to session band karo.
                        lastErrorWasRecoverable = true
                        consecutiveRecoverErrors++
                        if (consecutiveRecoverErrors >= 2) {
                            stopListeningSession()
                        }
                    }
                    else -> {
                        if (SpeechModePolicy.shouldFallbackToOffline(
                                code,
                                isOnlineSpeechEnabled(this),
                                speechEngine?.tempOfflineFallback == true
                            )
                        ) {
                            lastErrorWasRecoverable = true
                            suppressNextErrorPill = true
                            speechEngine?.activateTempOfflineFallback()
                            DebugLogStore.record(
                                audioMode = "System",
                                rawTop = "",
                                nBest = emptyList(),
                                normalized = "",
                                parsedCommand = "OnlineFallback",
                                status = "WARN",
                                detail = "error=$code -> switched to offline",
                                musicActive = isAudioMusicActive(),
                                recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                            )
                            feedbackPillManager?.showMessage("इंटरनेट नहीं — ऑफ़लाइन मोड चालू ✓")
                            mainHandler.postDelayed({
                                if (listeningSessionActive) ensureEngine().startListening()
                            }, 350L)
                            return@HindiSpeechEngine
                        }
                        // Baaki error (network/server) — baar-baar retry
                        // karke battery mat khao, session band karo.
                        lastErrorWasRecoverable = false
                        stopListeningSession()
                    }
                }
            },
            onShouldRecover = { listeningSessionActive },
            onPipeReadError = { readCode ->
                DebugLogStore.record(
                    audioMode = "Pipe",
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "AudioRecord",
                    status = "FAILED",
                    detail = "AudioRecord.read() returned $readCode",
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                )
            },
            onZeroAudioStreak = {
                DebugLogStore.record(
                    audioMode = "Pipe",
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "MicCheck",
                    status = "WARN",
                    detail = "Sustained zero-PCM audio (~3s) — check system Mic toggle",
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                )
                feedbackPillManager?.showMessage("माइक से आवाज़ नहीं आ रही (Mic चेक करें)")
            },
            onSegmentedSessionEnded = {
                if (listeningSessionActive) {
                    if (isContinuousEnabled(this)) {
                        scheduleContinuousRestart()
                    } else {
                        stopListeningSession()
                    }
                }
            }
        )
        speechEngine = engine
        return engine
    }

    /** Sun raha ho to band karo, band ho to shuru karo (toggle). */
    fun toggleListening() {
        val engine = ensureEngine()
        if (engine.isCurrentlyListening() || listeningSessionActive) {
            stopListeningSession()
        } else {
            if (isCallInProgress()) {
                DebugLogStore.record(
                    audioMode = "System",
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = "CallGuard",
                    status = "IGNORED",
                    detail = "Skipped listening — phone call/ringtone active",
                    musicActive = isAudioMusicActive(),
                    recognizerInfo = speechEngine?.activeRecognizerSummary().orEmpty()
                )
                feedbackPillManager?.showMessage("कॉल चालू है — अभी नहीं सुन रहा")
                return
            }
            if (throttlePolicy.isCoolingDown()) {
                feedbackPillManager?.showMessage(
                    "आवाज़ सेवा ने रोक लगाई है — ${throttlePolicy.remainingSeconds()} सेकंड बाद फिर चालू करो"
                )
                return
            }
            engine.resetTempOfflineFallback()
            suppressNextErrorPill = false
            listeningSessionActive = true
            consecutiveNoMatchCount = 0
            consecutiveRecoverErrors = 0
            lastErrorWasRecoverable = false
            clearRepeatMemory()
            resetInactivityTimer()
            promoteToMicForeground()
            engine.startListening()
            feedbackPillManager?.showListening()
        }
    }

    /**
     * Engine ya bhasha badli — purana SpeechRecognizer Main Thread par
     * destroy() karke naya engine turant lagao. Session chal rahi ho to
     * naye engine se turant phir suno; warna agli baar apne aap banega.
     */
    private fun applyNewSpeechEngine() {
        if (!::mainHandler.isInitialized) return
        mainHandler.post {
            speechEngine?.resetTempOfflineFallback()
            suppressNextErrorPill = false
            try {
                speechEngine?.destroy()
            } catch (e: Exception) {
                // Ignore karo.
            }
            speechEngine = null
            if (listeningSessionActive) {
                try {
                    ensureEngine().startListening()
                } catch (e: Exception) {
                    // Ignore karo.
                }
            }
        }
    }

    /** Continuous session poori tarah band karo — dobara restart mat karo. */
    private fun stopListeningSession() {
        listeningSessionActive = false
        pendingConfirmation = null
        chainCancelled = true
        cancelInactivityTimer()
        consecutiveNoMatchCount = 0
        consecutiveRecoverErrors = 0
        clearRepeatMemory()
        try {
            speechEngine?.stopListening()
        } catch (e: Exception) {
            // Ignore karo.
        }
        feedbackPillManager?.showStopped()
        detachMicForeground()
        updateReadyNotification(false)
        requestTileRefresh()
    }

    /** Ek command ke baad, continuous mode on ho to thoda ruk kar phir suno. */
    private fun scheduleContinuousRestart() {
        if (lastErrorWasRecoverable) {
            // BUSY/CLIENT — engine khud 350ms baad retry karega, yahan se mat karo.
            lastErrorWasRecoverable = false
            return
        }
        if (!listeningSessionActive) return
        if (!isContinuousEnabled(this)) return
        if (consecutiveNoMatchCount >= 6) return
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(continuousRestartRunnable)
            mainHandler.postDelayed(continuousRestartRunnable, 400)
        }
    }

    // ---- Chain execution (smart delay + smart wait) ----

    private fun executeChain(
        commands: List<VoiceCommand>,
        onStep: (String) -> Unit,
        rawTop: String = "",
        nBest: List<String> = emptyList(),
        normLine: String = "",
        audioMode: String = "System",
        pwdFocused: Boolean = false,
        trace: TimingTrace? = null,
        onComplete: () -> Unit = {}
    ) {
        // Audit fix: ek samay ek hi chain — doosri aaye to kataar mein
        // (sirf ek), samaantar nahi. Pipe mein mic khula rehta hai.
        if (chainRunning) {
            queuedChain = {
                executeChain(commands, onStep, rawTop, nBest, normLine, audioMode, pwdFocused, trace, onComplete)
            }
            return
        }
        chainRunning = true
        chainCancelled = false
        trace?.mark(TimingTrace.Stage.ACTION_START)
        var index = 0
        fun runNext() {
            if (chainCancelled) {
                finishChain(onComplete)
                return
            }
            if (index >= commands.size) {
                // "फिर से पूरा" ke liye — sirf asal steps yaad rakho
                // (StopListening / Repeat / Unknown dobara nahi chalte).
                val allStepsSafe = commands.isNotEmpty() && commands.all { isSafeRepeatableCommand(it, wasDirectClick = true) }
                if (allStepsSafe) {
                    lastExecutedChain = commands
                    lastChainPackage = currentForegroundPackage()
                    lastChainAt = SystemClock.uptimeMillis()
                } else {
                    lastExecutedChain = null
                }
                postStep(onStep, "सभी स्टेप पूरे ✓")
                feedbackPillManager?.showMessage(
                    lastStepResult.ifBlank { "सभी स्टेप पूरे ✓" }
                )
                finishChain(onComplete)
                return
            }
            val cmd = commands[index]
            // Audit fix: har step se pehle taala dobara — chain ke beech
            // sensitive screen khul jaye to aage ke unsafe step ruk jayein.
            if (!ScreenSafetyPolicy.isSafeSystemCommand(cmd) &&
                ScreenSafetyPolicy.isSensitiveScreen(captureScreenSnapshot())
            ) {
                postStep(onStep, "संवेदनशील स्क्रीन — बाकी स्टेप बंद")
                feedbackPillManager?.showMessage("संवेदनशील स्क्रीन — कमांड बंद")
                finishChain(onComplete)
                return
            }
            index++
            executeOneAsync(cmd) { result ->
                lastStepResult = result
                // "फिर से" ke liye — sirf kaamyaab step yaad rakho; fail hua
                // step dobara nahi hota, StopListening kabhi dobara nahi hota.
                // B11 (M31): package + time bhi yaad rakho (stale repeat se bacho).
                if (result.contains("✓") && isSafeRepeatableCommand(cmd, lastClickWasDirect)) {
                    lastExecutedCommand = cmd
                    lastExecutedPackage = currentForegroundPackage()
                    lastExecutedAt = SystemClock.uptimeMillis()
                }
                val stepStatus = when {
                    cmd is VoiceCommand.Unknown -> "IGNORED"
                    result.contains("✓") -> "SUCCESS"
                    else -> "FAILED"
                }
                // Timing sirf aakhri step ki entry mein — poori chain ka
                // samay ek jagah, har step par dohraav nahi.
                val isLastStep = index == commands.size
                if (isLastStep) {
                    trace?.mark(TimingTrace.Stage.ACTION_DONE)
                }
                DebugLogStore.record(
                    audioMode = audioMode,
                    rawTop = rawTop.ifEmpty { cmd.describeHindi() },
                    nBest = nBest,
                    normalized = normLine.ifEmpty { cmd.describeHindi() },
                    parsedCommand = cmd.toString(),
                    status = stepStatus,
                    detail = result,
                    isPasswordFocused = pwdFocused,
                    timing = if (isLastStep) trace?.summary().orEmpty() else ""
                )
                if (isLastStep && trace != null) {
                    // Screen badalne ka samay baad mein accessibility event
                    // se poora hoga (onAccessibilityEvent dekho).
                    awaitingScreenTrace = trace
                    awaitingScreenSinceMs = SystemClock.uptimeMillis()
                }
                postStep(onStep, "स्टेप $index: ${cmd.describeHindi()} — $result")
                val delay = when (cmd) {
                    is VoiceCommand.OpenApp -> 800L
                    is VoiceCommand.ClickNumber, is VoiceCommand.ClickByText -> 900L
                    else -> 600L
                }
                mainHandler.postDelayed({ runNext() }, delay)
            }
        }
        runNext()
    }

    private fun finishChain(onComplete: () -> Unit) {
        chainRunning = false
        onComplete()
        val next = queuedChain
        queuedChain = null
        next?.invoke()
    }

    private fun postStep(onStep: (String) -> Unit, text: String) {
        if (::mainHandler.isInitialized) {
            mainHandler.post { onStep(text) }
        } else {
            onStep(text)
        }
    }

    /** ClickByText/TypeText/ClickTab Smart Wait se, baaki sync. */
    private fun executeOneAsync(cmd: VoiceCommand, done: (String) -> Unit) {
        when (cmd) {
            is VoiceCommand.RepeatLast -> {
                // B11 (M31): async raste se — Smart Wait (4.5s) ke saath,
                // taaki screen badli ho to bhi node dobara dhoondha jaye.
                val last = lastExecutedCommand
                if (last == null || isAtomicRepeatStale()) {
                    done("दोहराने के लिए कुछ नहीं है")
                } else {
                    // Khud ko dobara record mat karo — "फिर से" hamesha usi
                    // asal action ko dohrata hai, apne aap ko nahi.
                    executeOneAsync(last, done)
                }
            }
            is VoiceCommand.RepeatChain -> {
                // B11 (M31): poori chain dobara — done tabhi jab replay poora ho.
                val chain = lastExecutedChain
                if (chain.isNullOrEmpty() || isChainRepeatStale()) {
                    done("दोहराने के लिए कोई चेन नहीं है")
                } else {
                    executeChain(chain, onStep = {}) {
                        done("पूरी चेन दोहराई ✓")
                    }
                }
            }
            is VoiceCommand.ClickByText -> smartWaitForTextCandidates(cmd.text) { candidates ->
                done(clickResultForCandidates(cmd.text, candidates))
            }
            is VoiceCommand.ClickTab -> smartWaitForNode(
                finder = { findTabNode(cmd.text) }
            ) { node ->
                done(
                    if (node != null && clickNode(node)) "\"${cmd.text}\" टैब खोला ✓"
                    else "\"${cmd.text}\" टैब नहीं मिला"
                )
            }
            is VoiceCommand.TypeText -> smartWaitForNode(
                finder = { findEditableNode() }
            ) { node ->
                typeIntoAsync(node, cmd, done)
            }
            is VoiceCommand.ScrollToEdge -> performScrollToEdgeAsync(cmd.toTop, done)
            is VoiceCommand.SwipeOnText -> smartWaitForTextCandidates(cmd.target, CandidateMode.SWIPEABLE) { candidates ->
                done(resolveTargetedTextCandidates(cmd.target, candidates, disambigActionForSwipe(cmd.direction)))
            }
            is VoiceCommand.LongPressText -> smartWaitForTextCandidates(cmd.target, CandidateMode.LONG_CLICKABLE) { candidates ->
                done(resolveTargetedTextCandidates(cmd.target, candidates, DisambigAction.LONG_PRESS))
            }
            else -> done(executeOneSync(cmd))
        }
    }

    /** ClickByText ke liye Smart Wait — sorted candidates list ke saath. */
    private fun smartWaitForTextCandidates(
        text: String,
        mode: CandidateMode = CandidateMode.CLICKABLE,
        done: (List<ScoredNode>) -> Unit
    ) {
        val start = SystemClock.uptimeMillis()
        fun poll() {
            val list = try {
                findActionableTextCandidates(text, mode)
            } catch (e: Exception) {
                emptyList()
            }
            if (list.isNotEmpty()) {
                done(list)
                return
            }
            if (SystemClock.uptimeMillis() - start >= 4500) {
                done(emptyList())
                return
            }
            mainHandler.postDelayed({ poll() }, 250)
        }
        poll()
    }

    /**
     * ClickByText ka aakhri faisla — click ya "nahi mila". Bina poochhe
     * number overlay kabhi mat dikhao; number sirf "नंबर दिखाओ" par dikhte hain.
     * Async aur sync dono raste yahi use karte hain.
     */
    private fun evaluateAndClickNode(displayLabel: String, node: AccessibilityNodeInfo): String {
        val snap = captureScreenSnapshot()
        val sensitiveOrFin = ScreenSafetyPolicy.isSensitiveScreen(snap) ||
            ScreenSafetyPolicy.isFinancialPackage(snap.packageName)
        val label = nodeLabel(node).ifEmpty { displayLabel }
        val resId = node.viewIdResourceName?.toString().orEmpty()
        lastClickWasDirect = false
        return when (ScreenSafetyPolicy.classifyButtonNode(label, resId, sensitiveOrFin)) {
            ButtonSafety.BLOCKED -> "सुरक्षा के लिए पैसे/पासवर्ड स्क्रीन पर यह काम बंद है"
            ButtonSafety.REQUIRES_CONFIRMATION -> {
                pendingConfirmation = PendingConfirmation(
                    node = node,
                    label = label,
                    packageName = snap.packageName,
                    expiresAtMs = SystemClock.uptimeMillis() + 10_000L
                )
                if (::mainHandler.isInitialized) {
                    mainHandler.removeCallbacks(pendingTimeoutRunnable)
                    mainHandler.postDelayed(pendingTimeoutRunnable, 10_000L)
                }
                feedbackPillManager?.showMessage("\"$label\" दबाएं? 'पक्का करो' या 'रद्द करो' बोलें")
                "\"$label\" के लिए पुष्टि चाहिए ('पक्का करो' / 'रद्द करो')"
            }
            ButtonSafety.ALLOW_DIRECT -> {
                if (clickNode(node)) {
                    lastClickWasDirect = true
                    "\"$displayLabel\" दबा दिया ✓"
                } else {
                    "\"$displayLabel\" नहीं मिला"
                }
            }
        }
    }

    private fun clickResultFor(text: String, match: TextMatch): String {
        val node = match.node ?: return "\"$text\" नहीं मिला"
        return evaluateAndClickNode(text, node)
    }

    private fun clickResultForCandidates(text: String, candidates: List<ScoredNode>): String {
        if (candidates.isEmpty()) return "\"$text\" नहीं मिला"
        val mapped = candidates.map { s ->
            val r = Rect()
            s.node.getBoundsInScreen(r)
            DisambigCandidate(s.node, s.score, r.width(), r.height(), s.top, s.left)
        }
        val decision = DisambiguationPolicy.evaluate(mapped)
        if (!decision.needsDisambiguation) {
            val top = decision.shown.firstOrNull()?.item ?: return "\"$text\" नहीं मिला"
            return evaluateAndClickNode(text, top)
        }
        val shownNodes = decision.shown.map { it.item }
        pendingDisambigAction = DisambigAction.CLICK
        disambiguationNodes = shownNodes
        pendingDisambigPackage = currentForegroundPackage().orEmpty()
        pendingDisambigExpiresAtMs = SystemClock.uptimeMillis() + 10_000L
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingDisambigTimeoutRunnable)
            mainHandler.postDelayed(pendingDisambigTimeoutRunnable, 10_000L)
        }
        if (::overlayManager.isInitialized) {
            overlayManager.showNumbers(shownNodes)
        }
        val prompt = if (decision.overflowed) {
            "कौन-सा? 1 से ${shownNodes.size} बोलें (${shownNodes.size}/${decision.totalTiedCount} दिख रहे)"
        } else {
            "कौन-सा? 1 से ${shownNodes.size} बोलें (या 'रद्द करो')"
        }
        feedbackPillManager?.showMessage(prompt)
        return prompt
    }

    /** Har 250ms par dhoondo, max 4500ms; milte hi turant aage badho. */
    private fun smartWaitForNode(
        finder: () -> AccessibilityNodeInfo?,
        done: (AccessibilityNodeInfo?) -> Unit
    ) {
        val start = SystemClock.uptimeMillis()
        fun poll() {
            val node = try {
                finder()
            } catch (e: Exception) {
                null
            }
            if (node != null) {
                done(node)
                return
            }
            if (SystemClock.uptimeMillis() - start >= 4500) {
                done(null)
                return
            }
            mainHandler.postDelayed({ poll() }, 250)
        }
        poll()
    }

    private fun executeOneSync(cmd: VoiceCommand): String = when (cmd) {
        is VoiceCommand.OpenApp -> if (openApp(cmd.appName)) "खुल गया ✓"
            else "ऐप नहीं मिला: ${cmd.appName} — ऐप खोलकर 'याद रखो ${cmd.appName}' बोलें"
        is VoiceCommand.RememberAppAlias -> rememberAppAlias(cmd.name)
        is VoiceCommand.ClickNumber -> clickNumber(cmd)
        is VoiceCommand.ClickByText -> clickResultFor(cmd.text, findClickableTextNode(cmd.text))
        is VoiceCommand.ClickTab -> {
            val node = findTabNode(cmd.text)
            if (node != null && clickNode(node)) "\"${cmd.text}\" टैब खोला ✓"
            else "\"${cmd.text}\" टैब नहीं मिला"
        }
        is VoiceCommand.TypeText -> typeInto(findEditableNode(), cmd)
        VoiceCommand.RepeatLast -> {
            val last = lastExecutedCommand
            if (last == null || isAtomicRepeatStale()) {
                "दोहराने के लिए कुछ नहीं है"
            } else {
                // Khud ko dobara record mat karo — "फिर से" hamesha usi
                // asal action ko dohrata hai, apne aap ko nahi.
                // (Aam rasta executeOneAsync hai — Smart Wait ke saath;
                // ye sync branch sirf fallback hai.)
                executeOneSync(last)
            }
        }
        is VoiceCommand.RepeatChain -> {
            // Sync fallback (aam rasta executeOneAsync hai) — steps ek-ek
            // karke sync chalao; fail hote hi ruko.
            val chain = lastExecutedChain
            if (chain.isNullOrEmpty() || isChainRepeatStale()) {
                "दोहराने के लिए कोई चेन नहीं है"
            } else {
                var failed: String? = null
                for (step in chain) {
                    val r = executeOneSync(step)
                    if (!r.contains("✓")) {
                        failed = r
                        break
                    }
                }
                failed ?: "पूरी चेन दोहराई ✓"
            }
        }
        is VoiceCommand.SetVolume -> setVolumePercent(cmd.percent)
        is VoiceCommand.Scroll -> {
            hideNumbers()
            if (scroll(cmd.direction)) "स्क्रॉल हो गया ✓" else "स्क्रॉल नहीं हो पाया"
        }
        is VoiceCommand.Swipe -> {
            hideNumbers()
            if (swipe(cmd.direction)) "स्वाइप हो गया ✓" else "स्वाइप नहीं हो पाया"
        }
        is VoiceCommand.SwipeOnNumber -> swipeOnNumber(cmd.number, cmd.direction)
        is VoiceCommand.LongPressNumber -> longPressNumber(cmd.number)
        is VoiceCommand.ScrollToEdge -> performScrollToEdgeSync(cmd.toTop)
        is VoiceCommand.SwipeOnText -> {
            val candidates = findActionableTextCandidates(cmd.target, CandidateMode.SWIPEABLE)
            resolveTargetedTextCandidates(cmd.target, candidates, disambigActionForSwipe(cmd.direction))
        }
        is VoiceCommand.LongPressText -> {
            val candidates = findActionableTextCandidates(cmd.target, CandidateMode.LONG_CLICKABLE)
            resolveTargetedTextCandidates(cmd.target, candidates, DisambigAction.LONG_PRESS)
        }
        VoiceCommand.ShowNumbers -> when {
            !isNumberBadgesEnabled(this) ->
                "नंबर बैज बंद हैं — Settings में चालू करें"
            showNumbersInternal() -> "नंबर दिख रहे हैं ✓"
            else -> "स्क्रीन पर क्लिक करने लायक कुछ नहीं मिला"
        }
        VoiceCommand.HideNumbers -> {
            hideNumbers()
            "नंबर छिपा दिए ✓"
        }
        VoiceCommand.NavigateBack -> {
            performGlobalAction(GLOBAL_ACTION_BACK)
            "वापस गए ✓"
        }
        VoiceCommand.DoubleBack -> {
            // Do BACK ~150ms ke antar par — jin apps mein bahar nikalne ke
            // liye jaldi do baar back dabana padta hai, wahan awaaz se do
            // baar bolne mein samay nikal jata tha.
            performGlobalAction(GLOBAL_ACTION_BACK)
            mainHandler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
            }, 150L)
            "दो बार वापस गए ✓"
        }
        VoiceCommand.GoHome -> {
            performGlobalAction(GLOBAL_ACTION_HOME)
            "होम पर गए ✓"
        }
        VoiceCommand.CloseCurrentApp -> {
            // Bina root third-party app force-kill nahi hoti — Home se
            // bahar aana hi saaf aur surakshit tareeka hai.
            performGlobalAction(GLOBAL_ACTION_HOME)
            "ऐप से बाहर आ गए ✓ (Home)"
        }
        VoiceCommand.CancelAction -> {
            chainCancelled = true
            pendingConfirmation = null
            "रद्द किया ✓"
        }
        VoiceCommand.ConfirmAction -> "पुष्टि के लिए कोई काम बाकी नहीं"
        VoiceCommand.StopListening -> {
            stopListeningSession()
            "सुनना बंद कर दिया ✓"
        }
        VoiceCommand.OpenNotifications -> {
            performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            "नोटिफिकेशन पैनल खोला ✓"
        }
        VoiceCommand.OpenQuickSettings -> {
            performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            "क्विक सेटिंग्स खोली ✓"
        }
        VoiceCommand.OpenRecents -> {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
            "रीसेंट ऐप्स दिखाए ✓"
        }
        VoiceCommand.VolumeUp -> adjustVolume(AudioManager.ADJUST_RAISE)
        VoiceCommand.VolumeDown -> adjustVolume(AudioManager.ADJUST_LOWER)
        VoiceCommand.VolumeMute -> adjustVolume(AudioManager.ADJUST_MUTE)
        VoiceCommand.VolumeUnmute -> adjustVolume(AudioManager.ADJUST_UNMUTE)
        VoiceCommand.TakeScreenshot -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                "स्क्रीनशॉट लिया ✓"
            } else {
                "इस Android वर्जन पर स्क्रीनशॉट उपलब्ध नहीं है"
            }
        }
        VoiceCommand.LockScreen -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                "स्क्रीन लॉक की ✓"
            } else {
                "इस Android वर्जन पर स्क्रीन लॉक उपलब्ध नहीं है"
            }
        }
        is VoiceCommand.ToggleTorch -> toggleTorch(cmd.enable)
        VoiceCommand.ClearText -> editFocusedText(clearAll = true)
        VoiceCommand.DeleteLastWord -> deleteLastWordOrClickDelete()
        VoiceCommand.CopyText -> performFocusedClipboardAction(
            AccessibilityNodeInfo.ACTION_COPY, "कॉपी किया ✓", "copy"
        )
        VoiceCommand.PasteText -> performFocusedClipboardAction(
            AccessibilityNodeInfo.ACTION_PASTE, "पेस्ट किया ✓", "paste"
        )
        VoiceCommand.SelectAllText -> performFocusedClipboardAction(
            AccessibilityNodeInfo.ACTION_SELECT, "सब चुना ✓", "select all"
        )
        is VoiceCommand.Unknown -> {
            val alias = HindiDictionary.matchedAppAlias(cmd.raw)
            if (alias != null) "समझ नहीं आया — कोशिश करें: '$alias खोलो'"
            else "समझ नहीं आया — कोशिश करें: 'यूट्यूब खोलो'"
        }
    }

    // ---- OpenApp + Installed App Lookup (dictionary + exact + phonetic fallback) ----

    // Installed launcher apps ka cache (label to package) — PackageManager
    // query har command par mehngi padti thi (timing log: parse>action
    // 680ms tak). Partial results par garam hota hai, 60s tak taaza.
    private var launcherCache: List<Pair<String, String>> = emptyList()
    private var launcherCacheAtMs: Long = 0L

    private fun refreshLauncherCacheIfStale() {
        val now = SystemClock.uptimeMillis()
        if (launcherCache.isNotEmpty() && now - launcherCacheAtMs < 60_000L) return
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    launcherIntent, PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(launcherIntent, 0)
            }
        } catch (e: Exception) {
            emptyList()
        }
        if (apps.isNotEmpty()) {
            launcherCache = apps.map {
                it.loadLabel(packageManager).toString() to it.activityInfo.packageName
            }
            launcherCacheAtMs = now
        }
    }

    private fun findInstalledAppPackage(rawName: String): String? {
        val spoken = rawName.trim().lowercase()
        if (spoken.isEmpty()) return null
        // Audit fix: app-naam chhota hota hai — lamba vaakya OpenApp
        // payload ban jaye to usmein chhupa label app na khol de.
        if (spoken.split(Regex("\\s+")).size > 4 || spoken.length > 40) return null
        // निजी उपनाम sabse pehle (CONTRACT §4) — "याद रखो" se seekha naam.
        AppAliasStore.get(this, spoken)?.let { pkg ->
            if (packageManager.getLaunchIntentForPackage(pkg) != null) return pkg
        }
        val query = HindiDictionary.resolveAppName(spoken) ?: spoken
        val compactQuery = query.replace(" ", "")
        if (compactQuery.length < 2) return null

        refreshLauncherCacheIfStale()
        val apps = launcherCache

        var bestPackage: String? = null
        var bestScore = -1
        var tie = false
        for ((rawLabel, packageName) in apps) {
            val label = rawLabel.lowercase()
            // Audit fix: package-naam substring milaan hata diya —
            // "app/android/samsung" bolne se pehla milta app khul
            // sakta tha. query.contains(label) bhi sirf tab jab query
            // label se zyada lambi na ho.
            val score = when {
                label == query -> 100
                label.contains(query) && query.length >= 3 -> 80
                query.contains(label) && label.length >= 4 &&
                    query.length <= label.length + 4 -> 70
                else -> -1
            }
            if (score > bestScore) {
                bestScore = score
                bestPackage = packageName
                tie = false
            } else if (score == bestScore && score > 0 &&
                bestPackage != null && packageName != bestPackage
            ) {
                tie = true
            }
        }
        // Barabar score par chupchaap ek nahi — ambiguous, null.
        if (tie) bestPackage = null
        if (bestPackage == null) {
            // App-naam setu (CONTRACT §4): dhvani-roop (skeleton) + similarity,
            // sirf installed labels mein. "फाइल"~Files, "गीत हब"~GitHub jaise
            // case sirf similarity se nahi milte the (17 Dec log).
            val labels = apps.map { it.first }
            val matched = AppNameMatcher.bestMatch(spoken, labels)
                ?: AppNameMatcher.bestMatch(query, labels)
            if (matched != null) {
                bestPackage = apps[labels.indexOf(matched)].second
            }
        }
        return bestPackage
    }

    /** "याद रखो <naam>" — saamne khule app ko is naam se jodo. */
    private fun rememberAppAlias(spokenName: String): String {
        val pkg = rootInActiveWindow?.packageName?.toString()
        if (pkg.isNullOrEmpty() || pkg == packageName) {
            return "पहले वह ऐप खोलें, फिर 'याद रखो $spokenName' बोलें"
        }
        AppAliasStore.put(this, spokenName, pkg)
        return "याद रख लिया ✓ — अब '$spokenName' बोलने से यही ऐप खुलेगा"
    }

    private fun openApp(rawName: String): Boolean {
        val pkg = findInstalledAppPackage(rawName) ?: return false
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(launchIntent)
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---- Numbers overlay (password field kabhi nahi) ----

    private fun collectClickableNodes(): List<AccessibilityNodeInfo> {
        val root = rootInActiveWindow ?: return emptyList()
        val found = ArrayList<AccessibilityNodeInfo>()
        val seenBounds = HashSet<Rect>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
            if (node.isClickable && node.isVisibleToUser && !node.isPassword) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0 && seenBounds.add(bounds)) {
                    found.add(node)
                }
            }
        }
        found.sortWith(compareBy({ it.boundsTop() }, { it.boundsLeft() }))
        return found.take(35)
    }

    private fun AccessibilityNodeInfo.boundsTop(): Int {
        val r = Rect()
        getBoundsInScreen(r)
        return r.top
    }

    private fun AccessibilityNodeInfo.boundsLeft(): Int {
        val r = Rect()
        getBoundsInScreen(r)
        return r.left
    }

    private fun showNumbersInternal(): Boolean {
        val nodes = collectClickableNodes()
        if (nodes.isEmpty()) return false
        numberedNodes = nodes
        numberedLabels = nodes.map { nodeLabel(it) }
        numberedPackage = currentForegroundPackage().orEmpty()
        overlayManager.showNumbers(nodes)
        return true
    }

    private fun clearDisambiguationState() {
        disambiguationNodes = emptyList()
        pendingDisambigAction = DisambigAction.CLICK
        pendingDisambigPackage = ""
        pendingDisambigExpiresAtMs = 0L
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingDisambigTimeoutRunnable)
        }
        if (::overlayManager.isInitialized) overlayManager.hideNumbers()
    }

    private fun hideNumbers() {
        if (::overlayManager.isInitialized) overlayManager.hideNumbers()
        numberedNodes = emptyList()
        numberedLabels = emptyList()
        numberedPackage = ""
        disambiguationNodes = emptyList()
        pendingDisambigPackage = ""
        pendingDisambigExpiresAtMs = 0L
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingDisambigTimeoutRunnable)
        }
    }

    private fun clickNumber(cmd: VoiceCommand.ClickNumber): String {
        if (!overlayManager.isShowing() || numberedNodes.isEmpty()) {
            return "स्क्रीन पर नंबर नहीं दिख रहे — पहले 'नंबर दिखाओ' बोलें"
        }
        val node = if (cmd.isLast) {
            numberedNodes.lastOrNull()
        } else {
            numberedNodes.getOrNull(cmd.number - 1)
        } ?: return if (cmd.isLast) "आखिरी नंबर नहीं मिला" else "नंबर ${cmd.number} नहीं मिला"
        val display = if (cmd.isLast) "आखिरी नंबर" else "नंबर ${cmd.number}"
        // Audit fix: purana node andaze se nahi — refresh karke label
        // aur package milao; screen badli ho (scroll) to ruko.
        val idx = if (cmd.isLast) numberedNodes.lastIndex else cmd.number - 1
        val expectedLabel = numberedLabels.getOrNull(idx).orEmpty()
        val freshOk = try { node.refresh() } catch (_: Exception) { false }
        if (!freshOk || !node.isVisibleToUser ||
            (numberedPackage.isNotEmpty() &&
                currentForegroundPackage().orEmpty() != numberedPackage) ||
            (expectedLabel.isNotEmpty() && nodeLabel(node) != expectedLabel)
        ) {
            hideNumbers()
            return "स्क्रीन बदल गई — फिर 'नंबर दिखाओ' बोलें"
        }
        val res = evaluateAndClickNode(display, node)
        hideNumbers()
        return res
    }

    // ---- Click by text (dictionary + scoring + disambiguation) ----

    /** Text search ka nateeja — best node + kul alag matches. */
    private data class TextMatch(val node: AccessibilityNodeInfo?, val count: Int)

    private data class ScoredNode(
        val node: AccessibilityNodeInfo,
        val score: Double,
        val top: Int,
        val left: Int
    )

    /**
     * Word-boundary safety: "बंद" sirf poora shabd ho to hi mile —
     * "बंदर" jaise label ke beech mein kabhi trigger na ho.
     */
    private fun labelHasWord(label: String, word: String): Boolean {
        return Regex("(?<![\\p{L}0-9])${Regex.escape(word)}(?![\\p{L}0-9])")
            .containsMatchIn(label)
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String {
        return ((node.text?.toString() ?: "") + " " +
            (node.contentDescription?.toString() ?: "")).trim()
    }

    /**
     * Text wala clickable node dhoondo — dictionary synonyms (55+ buttons),
     * phir phonetic fallback (cross-script, matra-tolerant).
     * Score: exact label 100, shuru mein 80, beech mein 60, phonetic 72–100.
     * Barabar score par bhi sabse upar wala (shirsh) match chuno — andaze se
     * mat ruko, number overlay bhi mat dikhao. Password field kabhi target
     * nahi banta.
     */
    private fun findClickableTextNode(rawText: String): TextMatch {
        val sorted = findActionableTextCandidates(rawText, CandidateMode.CLICKABLE)
        return TextMatch(sorted.firstOrNull()?.node, sorted.size)
    }

    private fun findActionableTextCandidates(
        rawText: String,
        mode: CandidateMode = CandidateMode.CLICKABLE
    ): List<ScoredNode> {
        val root = rootInActiveWindow ?: return emptyList()
        val query = rawText.trim().lowercase()
        val candidates = HindiDictionary.buttonCandidates(query)

        val scored = LinkedHashMap<String, ScoredNode>()
        fun consider(node: AccessibilityNodeInfo, score: Double) {
            if (node.isPassword) return
            val clickable = when (mode) {
                CandidateMode.CLICKABLE -> clickableAncestor(node) ?: return
                CandidateMode.LONG_CLICKABLE -> actionableAncestor(node, includeLongClickable = true) ?: return
                CandidateMode.SWIPEABLE -> clickableAncestor(node)
                    ?: actionableAncestor(node, includeLongClickable = true)
                    ?: resolveSwipeRowAncestor(node)
                    ?: run {
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        if (node.isVisibleToUser && b.width() >= 20 && b.height() >= 20) node else return
                    }
            }
            val bounds = Rect()
            clickable.getBoundsInScreen(bounds)
            // Dedupe clickable target se — ek hi button kai baar na gine.
            val key = bounds.toString()
            val existing = scored[key]
            if (existing == null || score > existing.score) {
                scored[key] = ScoredNode(clickable, score, bounds.top, bounds.left)
            }
        }

        // 1. Exact text search (system API) + word-boundary filter.
        for (candidate in candidates) {
            val matches = try {
                root.findAccessibilityNodeInfosByText(candidate)
            } catch (e: Exception) {
                emptyList()
            }
            for (node in matches) {
                if (node.isPassword) continue
                val label = nodeLabel(node).lowercase()
                val score = when {
                    label == candidate.lowercase() -> 100.0
                    labelHasWord(label, candidate.lowercase()) &&
                        label.startsWith(candidate.lowercase()) -> 80.0
                    labelHasWord(label, candidate.lowercase()) -> 60.0
                    else -> continue
                }
                consider(node, score)
            }
        }

        // 2. Full-tree word-boundary pass — ek baar tree ghumo, list banao.
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        val allNodes = ArrayList<AccessibilityNodeInfo>()
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
            if (!node.isPassword) allNodes.add(node)
        }
        for (node in allNodes) {
            val label = nodeLabel(node).lowercase()
            if (label.isEmpty()) continue
            for (candidate in candidates) {
                val candidateLower = candidate.lowercase()
                val score = when {
                    label == candidateLower -> 100.0
                    labelHasWord(label, candidateLower) &&
                        label.startsWith(candidateLower) -> 80.0
                    labelHasWord(label, candidateLower) -> 60.0
                    else -> continue
                }
                consider(node, score)
            }
        }

        // 3. Phonetic fallback — sirf tab jab Pass 1+2 mein kuch na mila ho.
        // Har command par Levenshtein loop chalana battery aur lag dono khata hai.
        if (scored.isEmpty()) {
            for (node in allNodes) {
                val label = nodeLabel(node)
                if (label.isEmpty()) continue
                val words = label.split(Regex("\\s+"))
                for (word in words + label) {
                    for (candidate in candidates) {
                        val score = TextMatchPolicy.phoneticScoreOrNull(word, candidate)
                        if (score != null) {
                            consider(node, score)
                        }
                    }
                }
            }
        }

        if (scored.isEmpty()) return emptyList()
        return scored.values.sortedWith(
            compareByDescending<ScoredNode> { it.score }
                .thenBy { it.top }
                .thenBy { it.left }
        )
    }

    /**
     * Tab-bar node dhoondo (M30 finding 5, rule 15) — "मैसेज टैब खोलो" par
     * screen ke andar wala "Message" button nahi, neeche wala Messages TAB
     * chahiye. Tab-bar node (neeche ke 20% mein ya TabLayout /
     * BottomNavigation ke andar) ko +50 bonus — tab hamesha button se upar.
     * Koi tab-bar node na mile to aam click wala best node hi lo.
     */
    private fun findTabNode(rawText: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val query = rawText.trim().lowercase()
        val candidates = HindiDictionary.buttonCandidates(query)
        val screenH = resources.displayMetrics.heightPixels.toFloat()
        var best: AccessibilityNodeInfo? = null
        var bestScore = -1.0
        var bestTop = Int.MAX_VALUE
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
            if (node.isPassword) continue
            val label = nodeLabel(node).lowercase()
            if (label.isEmpty()) continue
            var base = -1.0
            for (candidate in candidates) {
                val c = candidate.lowercase()
                base = maxOf(base, when {
                    label == c -> 100.0
                    labelHasWord(label, c) && label.startsWith(c) -> 80.0
                    labelHasWord(label, c) -> 60.0
                    else -> -1.0
                })
            }
            if (base < 0) continue
            val clickable = clickableAncestor(node) ?: continue
            val bounds = Rect()
            clickable.getBoundsInScreen(bounds)
            if (bounds.width() <= 0 || bounds.height() <= 0) continue
            val score = base + if (isInTabBar(clickable, screenH)) 50.0 else 0.0
            if (score > bestScore || (score == bestScore && bounds.top < bestTop)) {
                bestScore = score
                best = clickable
                bestTop = bounds.top
            }
        }
        return best
    }

    /** Node tab-bar mein hai ya nahi — neeche ke 20% mein, ya tab wale class ke andar. */
    private fun isInTabBar(node: AccessibilityNodeInfo, screenH: Float): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.top >= screenH * 0.8f) return true
        var cur: AccessibilityNodeInfo? = node
        while (cur != null) {
            val cls = cur.className?.toString().orEmpty()
            if (cls.contains("TabLayout", ignoreCase = true) ||
                cls.contains("BottomNavigation", ignoreCase = true) ||
                cls.contains("NavigationBarView", ignoreCase = true)
            ) return true
            cur = cur.parent
        }
        return false
    }

    // ---- Rock-solid TypeText ----

    private fun findEditableNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let {
            if (it.isEditable && !it.isPassword) return it
            // Cursor password field mein hai — kahin aur type nahi hoga.
            if (it.isPassword) return null
        }
        // Audit fix: cursor na ho to pehla box andaze se nahi. Sirf ek
        // hi dikhta editable ho (aam search box) to wahi; do ya zyada
        // hon to null — galat box mein likhna/mitaana band.
        val editables = ArrayList<AccessibilityNodeInfo>()
        collectEditableVisible(root, editables)
        return if (editables.size == 1) editables[0] else null
    }

    private fun collectEditableVisible(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        if (out.size >= 2) return
        if (node.isEditable && node.isVisibleToUser && !node.isPassword) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectEditableVisible(child, out)
            if (out.size >= 2) return
        }
    }

    /**
     * TypeText — B12 phase 1 (M31): cursor-append, replace-all nahi.
     * Field mein "सीता" likha ho aur user bole "लिखो राम" to field
     * "सीताराम" hota hai, sirf "राम" nahi. Existing text padhkar naya text
     * cursor par jodo; existing text padh na paye (custom view) to
     * ACTION_SET_TEXT se replace karna data-loss ho sakta hai — us haal mein
     * clipboard+paste se cursor par insert karo (safe).
     */
    private fun snapshotForNode(node: AccessibilityNodeInfo): TextFieldSnapshot {
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()
        } else null
        val isHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.isShowingHintText
        } else false
        return TextFieldSnapshot(
            text = node.text?.toString(),
            hintText = hint,
            contentDescription = node.contentDescription?.toString(),
            isShowingHintText = isHint,
            selectionStart = node.textSelectionStart,
            isPassword = node.isPassword,
            packageName = node.packageName?.toString() ?: currentForegroundPackage().orEmpty()
        )
    }

    private fun performWriteToNode(node: AccessibilityNodeInfo, fullText: String, insertionOnly: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, fullText)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val previousClip = try { clipboard?.primaryClip } catch (_: Exception) { null }
        return try {
            clipboard?.setPrimaryClip(ClipData.newPlainText("vaanisetu", insertionOnly))
            val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            if (previousClip != null && ::mainHandler.isInitialized) {
                mainHandler.postDelayed({
                    try { clipboard?.setPrimaryClip(previousClip) } catch (_: Exception) {}
                }, 250)
            }
            pasted
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Phase 4b async TypeText:
     * 1. Dual hint check via TextInputPolicy (fixes YouTube/WhatsApp/Gemini hint concatenation).
     * 2. Re-reads a FRESH node (findEditableNode + refresh) after 220ms before any retry.
     * 3. Never double-types if didTextLand() is true; at most ONE retry; never submits unverified text.
     */
    private fun typeIntoAsync(
        node: AccessibilityNodeInfo?,
        cmd: VoiceCommand.TypeText,
        done: (String) -> Unit
    ) {
        if (node == null) {
            done("लिखने की जगह नहीं मिली")
            return
        }
        if (node.isPassword) {
            done("पासवर्ड फील्ड में टाइप नहीं करता")
            return
        }
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        // Readiness poll (up to 4x100ms) for animating fields like YouTube cold search
        fun attemptWrite(attempt: Int) {
            val readyNode = findEditableNode()?.also { try { it.refresh() } catch (_: Exception) {} } ?: node
            val initializing = !readyNode.isEnabled || !readyNode.isVisibleToUser ||
                (readyNode.text == null && !readyNode.isFocused)
            if (initializing && attempt < 4) {
                mainHandler.postDelayed({ attemptWrite(attempt + 1) }, 100)
                return
            }
            val initialSnap = snapshotForNode(readyNode)
            val initialExisting = TextInputPolicy.resolveExistingText(initialSnap)
            DebugLogStore.record(
                audioMode = "System",
                rawTop = cmd.text,
                nBest = emptyList(),
                normalized = "hint=${initialSnap.hintText}|isHint=${initialSnap.isShowingHintText}|sel=${initialSnap.selectionStart}|txt=${initialSnap.text}",
                parsedCommand = "TextFieldDiag",
                status = "WARN",
                detail = "pkg=${currentForegroundPackage().orEmpty()}"
            )
            val combined = TextInputPolicy.computeCombinedText(initialExisting, cmd.text, initialSnap.selectionStart)
            performWriteToNode(readyNode, combined, cmd.text)

            mainHandler.postDelayed({
            val fresh1 = findEditableNode()?.also { try { it.refresh() } catch (_: Exception) {} }
            val after1 = if (fresh1 != null) TextInputPolicy.resolveExistingText(snapshotForNode(fresh1)) else ""
            if (fresh1 != null && TextInputPolicy.didTextLand(after1, cmd.text)) {
                done(submitAfterType(fresh1, cmd))
                return@postDelayed
            }
            val retryTarget = fresh1 ?: node
            val freshSnap = snapshotForNode(retryTarget)
            val retryText = TextInputPolicy.computeRetryText(
                initialExisting = initialExisting,
                freshResolvedAfter = after1,
                insertion = cmd.text,
                freshSelectionStart = freshSnap.selectionStart
            )
            performWriteToNode(retryTarget, retryText, cmd.text)

            mainHandler.postDelayed({
                val fresh2 = findEditableNode()?.also { try { it.refresh() } catch (_: Exception) {} }
                val after2 = if (fresh2 != null) TextInputPolicy.resolveExistingText(snapshotForNode(fresh2)) else ""
                if (fresh2 != null && TextInputPolicy.didTextLand(after2, cmd.text)) {
                    done(submitAfterType(fresh2, cmd))
                } else {
                    done("लिख नहीं पाया")
                }
            }, 220)
        }, 220)
        }
        attemptWrite(0)
    }

    private fun typeInto(node: AccessibilityNodeInfo?, cmd: VoiceCommand.TypeText): String {
        if (node == null) return "लिखने की जगह नहीं मिली"
        if (node.isPassword) return "पासवर्ड फील्ड में टाइप नहीं करता"
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        val existing = node.text?.toString()
        if (existing == null) {
            // Text padh nahi paye — paste-insert (replace nahi).
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("vaanisetu", cmd.text))
            if (!node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                return "लिख नहीं पाया"
            }
            return submitAfterType(node, cmd)
        }
        // Cursor-append — purana text bachta hai, naya text cursor par judta hai.
        val insertAt = node.textSelectionStart
            .takeIf { it >= 0 }?.coerceIn(0, existing.length) ?: existing.length
        val combined = StringBuilder(existing).insert(insertAt, cmd.text).toString()
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, combined
            )
        }
        var ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            // Clipboard + paste fallback — sirf naya text
            // (existing field mein hai, dobara mat jodo).
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("vaanisetu", cmd.text))
            ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        if (!ok) return "लिख नहीं पाया"
        return submitAfterType(node, cmd)
    }

    /**
     * Submit ka sachha sandesh — IME Enter sirf SDK 30+ par hota hai;
     * usse neeche submit hota hi nahi, to "सबमिट किया ✓" kehna galat hai.
     */
    private fun submitAfterType(node: AccessibilityNodeInfo, cmd: VoiceCommand.TypeText): String {
        if (!cmd.submitAfterType) return "लिख दिया ✓"
        if (Build.VERSION.SDK_INT >= 30) {
            node.performAction(
                AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
            )
            return "लिखकर सर्च सबमिट किया ✓"
        }
        return "लिख दिया ✓ — सबमिट इस Android पर नहीं हुआ"
    }

    // ---- Stage B Batch 3: Hardware & Direct Text-Editing Helpers ----

    private fun adjustVolume(direction: Int): String {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "ऑडियो सर्विस उपलब्ध नहीं है"
        return try {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            when (direction) {
                AudioManager.ADJUST_RAISE -> "आवाज़ बढ़ाई ✓"
                AudioManager.ADJUST_LOWER -> "आवाज़ कम की ✓"
                AudioManager.ADJUST_MUTE -> "आवाज़ म्यूट की ✓"
                else -> "आवाज़ चालू की ✓"
            }
        } catch (e: Exception) {
            "आवाज़ बदल नहीं पाया"
        }
    }

    /** Volume percent mein set karo (rule 14) — round(N/100 × max), 0-100. */
    private fun setVolumePercent(percent: Int): String {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "ऑडियो सर्विस उपलब्ध नहीं है"
        return try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val pct = percent.coerceIn(0, 100)
            val level = ((pct * max + 50) / 100).coerceIn(0, max)
            am.setStreamVolume(
                AudioManager.STREAM_MUSIC, level, AudioManager.FLAG_SHOW_UI
            )
            "आवाज़ $pct% की ✓"
        } catch (e: Exception) {
            "आवाज़ बदल नहीं पाया"
        }
    }

    private fun toggleTorch(enable: Boolean): String {
        val cm = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return "कैमरा/टॉर्च उपलब्ध नहीं है"
        return try {
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: cm.cameraIdList.firstOrNull() ?: return "टॉर्च नहीं मिली"
            cm.setTorchMode(cameraId, enable)
            if (enable) "टॉर्च चालू ✓" else "टॉर्च बंद ✓"
        } catch (e: SecurityException) {
            "टॉर्च उपलब्ध नहीं है (${e.javaClass.simpleName})"
        } catch (e: Exception) {
            "टॉर्च बदल नहीं पाया"
        }
    }

    /**
     * "डिलीट करो" (B12, M31) — field focus mein ho to aakhri shabd mitao (2d);
     * field na ho to screen par Delete button dabao (purana vyavhaar).
     */
    private fun deleteLastWordOrClickDelete(): String {
        val node = findEditableNode()
        if (node != null && !node.isPassword) return editFocusedText(clearAll = false)
        val match = findClickableTextNode("delete")
        if (match.node != null) return evaluateAndClickNode("delete", match.node)
        return "लिखने की जगह नहीं मिली"
    }

    private fun editFocusedText(clearAll: Boolean): String {
        val node = findEditableNode() ?: return "लिखने की जगह नहीं मिली"
        if (node.isPassword) return "पासवर्ड फील्ड में बदलाव नहीं करता"
        // Audit fix: hint ko asli text mat samjho — khaali box mein
        // "मिटाओ" hint ka aadha shabd asli text bana deta tha.
        val current = TextInputPolicy.resolveExistingText(snapshotForNode(node))
        val updated = if (clearAll || current.isEmpty()) {
            ""
        } else {
            val trimmed = current.trimEnd()
            val lastSpace = trimmed.lastIndexOf(' ')
            if (lastSpace >= 0) trimmed.substring(0, lastSpace) else ""
        }
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated
            )
        }
        return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            if (clearAll) "टेक्स्ट साफ किया ✓" else "शब्द मिटाया ✓"
        } else {
            "मिटा नहीं पाया"
        }
    }

    private fun performFocusedClipboardAction(
        action: Int,
        successMsg: String,
        fallbackButton: String
    ): String {
        val node = findEditableNode()
        if (node != null && !node.isPassword) {
            if (action == AccessibilityNodeInfo.ACTION_SELECT) {
                val len = node.text?.length ?: 0
                if (len > 0) {
                    val args = Bundle().apply {
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len)
                    }
                    if (node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)) {
                        return successMsg
                    }
                }
            }
            if (node.performAction(action)) return successMsg
        }
        val match = findClickableTextNode(fallbackButton)
        if (match.node != null && clickNode(match.node)) return successMsg
        return "एक्शन नहीं हो पाया"
    }

    // ---- Scroll (node scroll + gesture swipe fallback for Reels/Shorts/Horizontal) ----

    private fun scroll(direction: ScrollDirection): Boolean {
        if (dispatchDirectionalGesture(GestureKind.SCROLL, direction, allowScrollFallback = true)) {
            return true
        }
        return performScrollActionFallback(direction)
    }

    private fun swipe(direction: ScrollDirection): Boolean {
        return dispatchDirectionalGesture(GestureKind.SWIPE, direction, allowScrollFallback = false)
    }

    private fun dispatchDirectionalGesture(
        kind: GestureKind,
        direction: ScrollDirection,
        allowScrollFallback: Boolean
    ): Boolean {
        val dm = resources.displayMetrics
        val pts = GesturePolicy.computePoints(
            kind, direction, dm.widthPixels.toFloat(), dm.heightPixels.toFloat()
        ) ?: return false
        val path = Path().apply {
            moveTo(pts.startX, pts.startY)
            lineTo(pts.endX, pts.endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, GesturePolicy.GESTURE_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                mainHandler.post {
                    gestureTrailOverlay?.showLine(pts.startX, pts.startY, pts.endX, pts.endY, 280L)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                val cmdName = if (kind == GestureKind.SCROLL) "Scroll" else "Swipe"
                DebugLogStore.record(
                    audioMode = "System",
                    rawTop = "",
                    nBest = emptyList(),
                    normalized = "",
                    parsedCommand = cmdName,
                    status = "WARN",
                    detail = "gesture cancelled ($direction)"
                )
                if (allowScrollFallback) {
                    performScrollActionFallback(direction)
                }
            }
        }
        return dispatchGesture(gesture, callback, null)
    }

    private fun performScrollActionFallback(direction: ScrollDirection): Boolean {
        val root = rootInActiveWindow ?: return false
        return when (direction) {
            ScrollDirection.DOWN, ScrollDirection.UP -> {
                val target = findVerticalScrollable(root) ?: return false
                val action = if (direction == ScrollDirection.DOWN) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                }
                target.performAction(action)
            }
            ScrollDirection.LEFT, ScrollDirection.RIGHT -> {
                val target = findHorizontalScrollable(root) ?: return false
                val action = if (direction == ScrollDirection.RIGHT) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                }
                target.performAction(action)
            }
        }
    }


    private fun disambigActionForSwipe(direction: ScrollDirection): DisambigAction = when (direction) {
        ScrollDirection.LEFT -> DisambigAction.SWIPE_LEFT
        ScrollDirection.RIGHT -> DisambigAction.SWIPE_RIGHT
        ScrollDirection.UP -> DisambigAction.SWIPE_UP
        ScrollDirection.DOWN -> DisambigAction.SWIPE_DOWN
    }

    private fun executeDisambigAction(label: String, node: AccessibilityNodeInfo, action: DisambigAction): String = when (action) {
        DisambigAction.CLICK -> evaluateAndClickNode(label, node)
        DisambigAction.SWIPE_LEFT -> if (swipeOnNode(node, ScrollDirection.LEFT)) "$label पर स्वाइप हो गया ✓" else "$label पर स्वाइप नहीं हो पाया"
        DisambigAction.SWIPE_RIGHT -> if (swipeOnNode(node, ScrollDirection.RIGHT)) "$label पर स्वाइप हो गया ✓" else "$label पर स्वाइप नहीं हो पाया"
        DisambigAction.SWIPE_UP -> if (swipeOnNode(node, ScrollDirection.UP)) "$label पर स्वाइप हो गया ✓" else "$label पर स्वाइप नहीं हो पाया"
        DisambigAction.SWIPE_DOWN -> if (swipeOnNode(node, ScrollDirection.DOWN)) "$label पर स्वाइप हो गया ✓" else "$label पर स्वाइप नहीं हो पाया"
        DisambigAction.LONG_PRESS -> if (performLongPressOnNode(node)) "$label को दबाए रखा ✓" else "$label पर लॉन्ग प्रेस नहीं हो पाया"
    }

    private fun resolveTargetedTextCandidates(
        target: String,
        candidates: List<ScoredNode>,
        action: DisambigAction
    ): String {
        if (candidates.isEmpty()) return "\"$target\" नहीं मिला"
        val mapped = candidates.map { s ->
            val r = Rect()
            s.node.getBoundsInScreen(r)
            DisambigCandidate(s.node, s.score, r.width(), r.height(), s.top, s.left)
        }
        val decision = DisambiguationPolicy.evaluate(mapped)
        if (!decision.needsDisambiguation) {
            val top = decision.shown.firstOrNull()?.item ?: return "\"$target\" नहीं मिला"
            return executeDisambigAction("\"$target\"", top, action)
        }
        val shownNodes = decision.shown.map { it.item }
        pendingDisambigAction = action
        disambiguationNodes = shownNodes
        pendingDisambigPackage = currentForegroundPackage().orEmpty()
        pendingDisambigExpiresAtMs = SystemClock.uptimeMillis() + 10_000L
        if (::mainHandler.isInitialized) {
            mainHandler.removeCallbacks(pendingDisambigTimeoutRunnable)
            mainHandler.postDelayed(pendingDisambigTimeoutRunnable, 10_000L)
        }
        overlayManager.showNumbers(shownNodes)
        val count = shownNodes.size
        val prompt = "कौन-सा? 1 से $count बोलें (या 'रद्द करो')"
        feedbackPillManager?.showMessage(prompt)
        return prompt
    }

    private fun swipeOnNumber(number: Int, direction: ScrollDirection): String {
        if (!overlayManager.isShowing() || numberedNodes.isEmpty()) {
            return "स्क्रीन पर नंबर नहीं दिख रहे — पहले 'नंबर दिखाओ' बोलें"
        }
        val node = numberedNodes.getOrNull(number - 1) ?: return "नंबर $number नहीं मिला"
        return if (swipeOnNode(node, direction)) "नंबर $number पर स्वाइप हो गया ✓" else "नंबर $number पर स्वाइप नहीं हो पाया"
    }

    private fun longPressNumber(number: Int): String {
        if (!overlayManager.isShowing() || numberedNodes.isEmpty()) {
            return "स्क्रीन पर नंबर नहीं दिख रहे — पहले 'नंबर दिखाओ' बोलें"
        }
        val node = numberedNodes.getOrNull(number - 1) ?: return "नंबर $number नहीं मिला"
        return if (performLongPressOnNode(node)) "नंबर $number को दबाए रखा ✓" else "नंबर $number पर लॉन्ग प्रेस नहीं हो पाया"
    }

    private fun actionableAncestor(node: AccessibilityNodeInfo, includeLongClickable: Boolean): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable || (includeLongClickable && current.isLongClickable)) return current
            current = current.parent
        }
        return null
    }

    private fun resolveSwipeRowAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val dm = resources.displayMetrics
        val sw = dm.widthPixels
        val sh = dm.heightPixels
        if (sw <= 0 || sh <= 0) return null
        var curr: AccessibilityNodeInfo? = node
        while (curr != null) {
            val r = Rect()
            curr.getBoundsInScreen(r)
            if (r.width() >= sw * 0.5f && r.height() in 20..(sh * 0.45f).toInt()) {
                return curr
            }
            curr = curr.parent
        }
        return null
    }

    private fun resolveSwipeBounds(node: AccessibilityNodeInfo): Rect {
        val row = resolveSwipeRowAncestor(node)
        val out = Rect()
        (row ?: node).getBoundsInScreen(out)
        return out
    }

    private fun swipeOnNode(node: AccessibilityNodeInfo, direction: ScrollDirection): Boolean {
        val b = resolveSwipeBounds(node)
        val pts = GesturePolicy.computeItemSwipePoints(b.left, b.top, b.right, b.bottom, direction)
            ?: return false
        val path = Path().apply {
            moveTo(pts.startX, pts.startY)
            lineTo(pts.endX, pts.endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, GesturePolicy.GESTURE_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val cb = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                mainHandler.post {
                    gestureTrailOverlay?.showLine(pts.startX, pts.startY, pts.endX, pts.endY, 280L)
                }
            }
        }
        return dispatchGesture(gesture, cb, null)
    }

    private fun performLongPressOnNode(node: AccessibilityNodeInfo): Boolean {
        val target = actionableAncestor(node, includeLongClickable = true) ?: node
        val b = Rect()
        target.getBoundsInScreen(b)
        if (target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
            if (b.width() > 0 && b.height() > 0) {
                mainHandler.post {
                    gestureTrailOverlay?.showRing(b.centerX().toFloat(), b.centerY().toFloat(), 400L)
                }
            }
            return true
        }
        if (b.width() <= 0 || b.height() <= 0) return false
        val cx = b.centerX().toFloat()
        val cy = b.centerY().toFloat()
        val holdMs = ViewConfiguration.getLongPressTimeout().toLong() + GesturePolicy.LONG_PRESS_HOLD_MARGIN_MS
        val path = Path().apply {
            moveTo(cx, cy)
            lineTo(cx, cy)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, holdMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val cb = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                mainHandler.post {
                    gestureTrailOverlay?.showRing(cx, cy, 400L)
                }
            }
        }
        return dispatchGesture(gesture, cb, null)
    }


    private fun captureScrollFingerprint(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 4 || sb.length > 240) return
            val t = n.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) sb.append(t).append('|')
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
            }
        }
        walk(node, 0)
        return sb.toString()
    }

    private fun performScrollToEdgeSync(toTop: Boolean): String {
        val successMsg = if (toTop) "सबसे ऊपर पहुँच गए ✓" else "सबसे नीचे पहुँच गए ✓"
        val limitMsg = if (toTop) "काफ़ी ऊपर आ गए — और जाने के लिए दोबारा बोलें" else "काफ़ी नीचे आ गए — और जाने के लिए दोबारा बोलें"
        val root = rootInActiveWindow ?: return "स्क्रॉल नहीं हो पाया"
        val target = findVerticalScrollable(root)
        if (target != null) {
            val action = if (toTop) {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            }
            for (i in 0 until 40) {
                if (!target.performAction(action)) return successMsg
            }
            return limitMsg
        }
        val dir = if (toTop) ScrollDirection.UP else ScrollDirection.DOWN
        return if (dispatchDirectionalGesture(GestureKind.SCROLL, dir, allowScrollFallback = false)) {
            limitMsg
        } else {
            "स्क्रॉल नहीं हो पाया"
        }
    }

    private fun performScrollToEdgeAsync(toTop: Boolean, done: (String) -> Unit) {
        val successMsg = if (toTop) "सबसे ऊपर पहुँच गए ✓" else "सबसे नीचे पहुँच गए ✓"
        val limitMsg = if (toTop) "काफ़ी ऊपर आ गए — और जाने के लिए दोबारा बोलें" else "काफ़ी नीचे आ गए — और जाने के लिए दोबारा बोलें"
        val maxNodeSteps = 40
        val maxGestureSteps = 15

        fun step(iter: Int, prevFp: String, unchangedCount: Int, gestureMode: Boolean) {
            if (chainCancelled) {
                done("रद्द किया ✓")
                return
            }
            val root = rootInActiveWindow
            val target = if (!gestureMode && root != null) findVerticalScrollable(root) else null
            if (target != null) {
                if (iter >= maxNodeSteps) {
                    done(limitMsg)
                    return
                }
                val fp = captureScrollFingerprint(target)
                val nextUnchanged = if (iter > 0 && fp == prevFp) unchangedCount + 1 else 0
                if (nextUnchanged >= 2) {
                    done(successMsg)
                    return
                }
                val action = if (toTop) {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                }
                if (!target.performAction(action)) {
                    done(successMsg)
                    return
                }
                mainHandler.postDelayed({ step(iter + 1, fp, nextUnchanged, false) }, 60L)
            } else {
                if (iter >= maxGestureSteps) {
                    done(limitMsg)
                    return
                }
                val dir = if (toTop) ScrollDirection.UP else ScrollDirection.DOWN
                val ok = dispatchDirectionalGesture(GestureKind.SCROLL, dir, allowScrollFallback = false)
                if (!ok) {
                    done(if (iter > 0) successMsg else "स्क्रॉल नहीं हो पाया")
                    return
                }
                mainHandler.postDelayed({ step(iter + 1, "", 0, true) }, 280L)
            }
        }
        step(0, "", 0, false)
    }

    private fun findHorizontalScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable && node.isVisibleToUser && isHorizontalContainer(node)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findHorizontalScrollable(child)?.let { return it }
        }
        return null
    }

    /**
     * UP/DOWN ke liye VERTICAL scrollable dhoondo (M30 finding 6) —
     * horizontal ViewPager / HorizontalScrollView ko chhodo. Instagram mein
     * pehla scrollable node horizontal tab ViewPager hota hai; us par
     * ACTION_SCROLL_FORWARD "नीचे जाओ" ko LEFT swipe bana deta tha (tab palat
     * jate the). Gesture (swipeScreen) ke coordinates pehle se sahi hain.
     */
    private fun findVerticalScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable && node.isVisibleToUser && !isHorizontalContainer(node)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findVerticalScrollable(child)?.let { return it }
        }
        return null
    }

    private fun isHorizontalContainer(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString().orEmpty()
        return cls.contains("ViewPager", ignoreCase = true) ||
            cls.contains("HorizontalScrollView", ignoreCase = true)
    }

    // ---- Click helpers ----

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        val clickable = clickableAncestor(node) ?: return false
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val bounds = Rect()
        clickable.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        return tapAt(bounds.centerX().toFloat(), bounds.centerY().toFloat())
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) return current
            current = current.parent
        }
        return null
    }

    private fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        private var instance: VaaniAccessibilityService? = null

        private const val NOTIFICATION_ID = 1001
        private const val INACTIVITY_TIMEOUT_MS = 30_000L
        private const val NOTIFICATION_CHANNEL_ID = "vaanisetu_ready"

        /** Notification tap se mic toggle — broadcast action (koi Activity nahi khulti). */
        const val ACTION_TOGGLE_LISTENING =
            "com.aaqib.vaanisetu.ACTION_TOGGLE_LISTENING"
        const val ACTION_STOP_LISTENING =
            "com.aaqib.vaanisetu.ACTION_STOP_LISTENING"

        /** MainActivity step log ke liye — onResume mein set, onPause mein null. */
        var onStepLog: ((String) -> Unit)? = null

        /** MainActivity ke UI ke liye — onResume mein set, onPause mein null. */
        var onServiceListeningChanged: ((Boolean) -> Unit)? = null
        var onServicePartialText: ((String) -> Unit)? = null
        var onServiceFinalText: ((String) -> Unit)? = null

        private const val SERVICE_ID =
            "com.aaqib.vaanisetu/.accessibility.VaaniAccessibilityService"
        private const val PREFS_NAME = "vaanisetu_prefs"
        private const val KEY_CONTINUOUS_ENABLED = "continuous_enabled"
        private const val KEY_NUMBER_BADGES_ENABLED = "number_badges_enabled"
        private const val KEY_ONLINE_SPEECH_ENABLED = "online_speech_enabled"
        private const val KEY_FEEDBACK_PILL_ENABLED = "feedback_pill_enabled"

        /** Service system mein enabled hai ya nahi (Settings wala sach). */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                as? AccessibilityManager ?: return false
            return manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_GENERIC
            ).any { it.id == SERVICE_ID }
        }

        /** Bahar se (notification / tile / shortcut) mic toggle karo. */
        fun toggleListeningFromExternal() {
            instance?.toggleListening()
        }

        /** Engine ya bhasha badli — purana recognizer khatm karke naya lagao. */
        fun reloadSpeechEngine() {
            instance?.applyNewSpeechEngine()
        }

        /** Sun raha hai ya nahi — Quick Settings tile ke liye. */
        fun isListening(): Boolean {
            val service = instance ?: return false
            return service.listeningSessionActive ||
                service.speechEngine?.isCurrentlyListening() == true
        }

        /** Continuous mode on hai ya nahi (default ON). */
        fun isOnlineSpeechEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ONLINE_SPEECH_ENABLED, false)
        }

        fun setOnlineSpeechEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ONLINE_SPEECH_ENABLED, enabled)
                .apply()
        }

        fun isContinuousEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_CONTINUOUS_ENABLED, true)
        }

        fun setContinuousEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_CONTINUOUS_ENABLED, enabled)
                .apply()
        }

        /** Number badges on hain ya nahi (default ON). */
        fun isNumberBadgesEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_NUMBER_BADGES_ENABLED, true)
        }

        fun setNumberBadgesEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_NUMBER_BADGES_ENABLED, enabled)
                .apply()
        }

        /** Feedback pill on hai ya nahi (default ON). */
        fun isFeedbackPillEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_FEEDBACK_PILL_ENABLED, true)
        }

        fun setFeedbackPillEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FEEDBACK_PILL_ENABLED, enabled)
                .apply()
        }

        /** Number overlay turant chhupao (switch band karne par). */
        fun hideNumberOverlay() {
            instance?.hideNumbers()
        }

        /** Boli hui line chalao — pehle macro, phir parser. */
        fun handleSpokenText(text: String, onStep: (String) -> Unit) {
            val service = instance
            if (service == null) {
                onStep("Accessibility सेवा चालू नहीं है — पहले नीचे बटन से चालू करें।")
                return
            }
            service.handleSpokenTextInternal(text, onStep)
        }

        /**
         * Check if spoken name matches any installed launcher app on the phone
         * (exact, substring, package name, or cross-script phonetic >= 0.72).
         * Used by HindiCommandParser for "<app> बंद करो / बंद कर दो".
         */
        fun isInstalledApp(rawName: String): Boolean {
            val service = instance ?: return false
            return service.findInstalledAppPackage(rawName) != null
        }

        /** Pehle se parse ki hui chain chalao (jaise macro test). */
        fun runChain(commands: List<VoiceCommand>, onStep: (String) -> Unit) {
            val service = instance
            if (service == null) {
                onStep("Accessibility सेवा चालू नहीं है — पहले नीचे बटन से चालू करें।")
                return
            }
            service.executeChain(commands, onStep)
        }
    }
}
