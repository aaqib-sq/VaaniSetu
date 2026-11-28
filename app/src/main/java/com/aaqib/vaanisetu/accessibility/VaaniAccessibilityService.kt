package com.aaqib.vaanisetu.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import com.aaqib.vaanisetu.macro.MacroStore
import com.aaqib.vaanisetu.parser.HindiCommandParser
import com.aaqib.vaanisetu.parser.PhoneticNormalizer
import com.aaqib.vaanisetu.parser.ScrollDirection
import com.aaqib.vaanisetu.parser.VoiceCommand
import com.aaqib.vaanisetu.voice.HindiSpeechEngine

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
 * - ClickByText: Hindi-English synonyms + phonetic fallback (cross-script).
 * - Multi-step chain: App ke baad ~800ms, click ke baad ~900ms.
 * - Floating mic bubble: tap par hi sunta hai, command milte hi band (battery bachao).
 * - Macro: pehle MacroStore mein trigger dhoondhta hai, phir parser chalata hai.
 * - Battery: number overlay band ho to onAccessibilityEvent mein turant return.
 * - Lifecycle: onUnbind/onDestroy par engine, overlay aur bubble poori tarah cleanup.
 */
class VaaniAccessibilityService : AccessibilityService() {

    private lateinit var mainHandler: Handler
    private lateinit var overlayManager: OverlayManager
    private var floatingMicManager: FloatingMicManager? = null
    private var speechEngine: HindiSpeechEngine? = null
    private var numberedNodes: List<AccessibilityNodeInfo> = emptyList()

    /** Aakhri suna hua text — mini status pill mein dikhane ke liye. */
    private var lastHeardText: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        mainHandler = Handler(Looper.getMainLooper())
        overlayManager = OverlayManager(this)
        floatingMicManager = FloatingMicManager(
            service = this,
            onMicTap = { startBubbleListening() },
            onCloseNumbersTap = { hideNumbers() }
        )
        instance = this
        if (isBubbleEnabled(this)) {
            floatingMicManager?.show()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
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

    /** Engine, overlay aur bubble — teeno ko poori tarah band karo. */
    private fun cleanup() {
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
        try {
            floatingMicManager?.hide()
        } catch (e: Exception) {
            // Ignore karo.
        }
        floatingMicManager = null
        numberedNodes = emptyList()
        if (instance == this) instance = null
    }

    // ---- Spoken text entry point (MainActivity + floating bubble, dono) ----

    private fun handleSpokenTextInternal(text: String, onStep: (String) -> Unit) {
        lastHeardText = text
        floatingMicManager?.showStatus("सुना: '$text'")
        val macro = MacroStore.findByTrigger(this, text)
        val commands = if (macro != null) {
            postStep(onStep, "मैक्रो चला: ${macro.triggerPhrase} ✓")
            HindiCommandParser.parseChain(macro.commandChain)
        } else {
            HindiCommandParser.parseChain(text)
        }
        if (commands.isEmpty()) {
            postStep(onStep, "कोई कमांड समझ नहीं आया।")
            return
        }
        executeChain(commands, onStep)
    }

    // ---- Floating mic bubble ----

    private fun ensureEngine(): HindiSpeechEngine {
        speechEngine?.let { return it }
        val engine = HindiSpeechEngine(
            context = this,
            onListeningChanged = { listening ->
                floatingMicManager?.setListening(listening)
            },
            onStatusText = { },
            onPartialText = { },
            onFinalResults = { results ->
                val text = results.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    handleSpokenTextInternal(text, onStepLog ?: {})
                }
            },
            onErrorText = { errorMsg ->
                if (::mainHandler.isInitialized) {
                    mainHandler.post {
                        onStepLog?.invoke("सुनने में त्रुटि: $errorMsg")
                        floatingMicManager?.showStatus("सुनने में त्रुटि: $errorMsg")
                    }
                }
            }
        )
        speechEngine = engine
        return engine
    }

    private fun startBubbleListening() {
        val engine = ensureEngine()
        if (engine.isCurrentlyListening()) {
            engine.stopListening()
            return
        }
        engine.startListening()
    }

    // ---- Chain execution (smart delay + smart wait) ----

    private fun executeChain(commands: List<VoiceCommand>, onStep: (String) -> Unit) {
        var index = 0
        fun runNext() {
            if (index >= commands.size) {
                postStep(onStep, "सभी स्टेप पूरे ✓")
                floatingMicManager?.showStatus("सुना: '$lastHeardText' → सभी स्टेप पूरे ✓")
                return
            }
            val cmd = commands[index]
            index++
            executeOneAsync(cmd) { result ->
                postStep(onStep, "स्टेप $index: ${cmd.describeHindi()} — $result")
                floatingMicManager?.showStatus(
                    "सुना: '$lastHeardText' → स्टेप $index/${commands.size}: $result"
                )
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

    private fun postStep(onStep: (String) -> Unit, text: String) {
        if (::mainHandler.isInitialized) {
            mainHandler.post { onStep(text) }
        } else {
            onStep(text)
        }
    }

    /** ClickByText/TypeText Smart Wait se, baaki sync. */
    private fun executeOneAsync(cmd: VoiceCommand, done: (String) -> Unit) {
        when (cmd) {
            is VoiceCommand.ClickByText -> smartWaitForNode(
                finder = { findClickableTextNode(cmd.text) }
            ) { node ->
                done(
                    if (node != null && clickNode(node)) "\"${cmd.text}\" दबा दिया ✓"
                    else "\"${cmd.text}\" नहीं मिला"
                )
            }
            is VoiceCommand.TypeText -> smartWaitForNode(
                finder = { findEditableNode() }
            ) { node ->
                done(typeInto(node, cmd))
            }
            else -> done(executeOneSync(cmd))
        }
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
        is VoiceCommand.OpenApp -> if (openApp(cmd.appName)) "खुल गया ✓" else "ऐप नहीं मिला: ${cmd.appName}"
        is VoiceCommand.ClickNumber -> if (clickNumber(cmd.number)) "नंबर ${cmd.number} दबा दिया ✓" else "नंबर ${cmd.number} नहीं मिला"
        is VoiceCommand.ClickByText -> {
            val node = findClickableTextNode(cmd.text)
            if (node != null && clickNode(node)) "\"${cmd.text}\" दबा दिया ✓" else "\"${cmd.text}\" नहीं मिला"
        }
        is VoiceCommand.TypeText -> typeInto(findEditableNode(), cmd)
        is VoiceCommand.Scroll -> if (scroll(cmd.direction)) "स्क्रॉल हो गया ✓" else "स्क्रॉल नहीं हो पाया"
        VoiceCommand.ShowNumbers -> if (showNumbersInternal()) "नंबर दिख रहे हैं ✓" else "स्क्रीन पर क्लिक करने लायक कुछ नहीं मिला"
        VoiceCommand.HideNumbers -> {
            hideNumbers()
            "नंबर छिपा दिए ✓"
        }
        VoiceCommand.NavigateBack -> {
            performGlobalAction(GLOBAL_ACTION_BACK)
            "वापस गए ✓"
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
        is VoiceCommand.Unknown -> "समझ नहीं आया"
    }

    // ---- OpenApp (exact + phonetic fallback) ----

    private val hindiAppNames = mapOf(
        "यूट्यूब" to "youtube", "व्हाट्सएप" to "whatsapp", "वॉट्सऐप" to "whatsapp",
        "गूगल" to "google", "क्रोम" to "chrome", "सेटिंग्स" to "settings",
        "कैमरा" to "camera", "गैलरी" to "gallery", "मैसेज" to "messages",
        "फोन" to "phone", "मैप्स" to "maps", "जीमेल" to "gmail",
        "प्ले स्टोर" to "play store", "इंस्टाग्राम" to "instagram",
        "फेसबुक" to "facebook", "टेलीग्राम" to "telegram", "म्यूजिक" to "music"
    )

    private fun openApp(rawName: String): Boolean {
        val spoken = rawName.trim().lowercase()
        val query = hindiAppNames[spoken]
            ?: hindiAppNames.entries.firstOrNull { spoken.contains(it.key) }?.value
            ?: spoken
        val compactQuery = query.replace(" ", "")

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent, PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        var bestPackage: String? = null
        var bestScore = -1
        for (info in apps) {
            val label = info.loadLabel(packageManager).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            val score = when {
                label == query -> 100
                label.contains(query) -> 80
                query.contains(label) && label.length >= 3 -> 70
                pkg.contains(compactQuery) -> 60
                else -> -1
            }
            if (score > bestScore) {
                bestScore = score
                bestPackage = info.activityInfo.packageName
            }
        }
        if (bestPackage == null) {
            // Phonetic fallback — cross-script: "कैलकुलेटर" ↔ "Calculator"
            var bestSim = 0.72
            for (info in apps) {
                val label = info.loadLabel(packageManager).toString()
                val sim = PhoneticNormalizer.similarity(query, label)
                if (sim >= bestSim) {
                    bestSim = sim
                    bestPackage = info.activityInfo.packageName
                }
            }
        }
        val pkg = bestPackage ?: return false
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
        return found.take(40)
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
        overlayManager.showNumbers(nodes)
        refreshCloseButton()
        return true
    }

    private fun hideNumbers() {
        if (::overlayManager.isInitialized) overlayManager.hideNumbers()
        numberedNodes = emptyList()
        refreshCloseButton()
    }

    /** Bubble ke paas "✕" tabhi dikhao jab number overlay dikh raha ho. */
    private fun refreshCloseButton() {
        floatingMicManager?.setNumbersVisible(
            ::overlayManager.isInitialized && overlayManager.isShowing()
        )
    }

    private fun clickNumber(number: Int): Boolean {
        if (!overlayManager.isShowing() || numberedNodes.isEmpty()) {
            if (!showNumbersInternal()) return false
        }
        val node = numberedNodes.getOrNull(number - 1) ?: return false
        val clicked = clickNode(node)
        hideNumbers()
        return clicked
    }

    // ---- Click by text (synonyms + phonetic fallback) ----

    private val textSynonyms = mapOf(
        "सर्च" to listOf("search"), "search" to listOf("सर्च"),
        "भेजो" to listOf("send"), "send" to listOf("भेजो"),
        "सेटिंग्स" to listOf("settings"), "settings" to listOf("सेटिंग्स"),
        "वापस" to listOf("back"), "back" to listOf("वापस"),
        "होम" to listOf("home"), "home" to listOf("होम"),
        "प्ले" to listOf("play"), "play" to listOf("प्ले"),
        "पॉज़" to listOf("pause"), "pause" to listOf("पॉज़"),
        "सेव" to listOf("save"), "save" to listOf("सेव"),
        "डिलीट" to listOf("delete"), "delete" to listOf("डिलीट"),
        "शेयर" to listOf("share"), "share" to listOf("शेयर"),
        "कॉल" to listOf("call"), "call" to listOf("कॉल"),
        "मैसेज" to listOf("message"), "message" to listOf("मैसेज"),
        "प्रोफाइल" to listOf("profile"), "profile" to listOf("प्रोफाइल"),
        "लॉगिन" to listOf("login", "sign in"), "login" to listOf("लॉगिन"),
        "ओके" to listOf("ok"), "ok" to listOf("ओके"),
        "रद्द" to listOf("cancel"), "cancel" to listOf("रद्द"),
        "अगला" to listOf("next"), "next" to listOf("अगला"),
        "पिछला" to listOf("previous"), "previous" to listOf("पिछला"),
        "डाउनलोड" to listOf("download"), "download" to listOf("डाउनलोड"),
        "एडिट" to listOf("edit"), "edit" to listOf("एडिट"),
        "बंद" to listOf("close"), "close" to listOf("बंद")
    )

    /**
     * Text wala clickable node dhoondo — pehle exact + synonyms,
     * phir phonetic fallback (cross-script, matra-tolerant).
     * Password field kabhi target nahi banta.
     */
    private fun findClickableTextNode(rawText: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val query = rawText.trim().lowercase()
        val candidates = LinkedHashSet<String>()
        candidates.add(query)
        textSynonyms[query]?.let { candidates.addAll(it) }
        for ((key, values) in textSynonyms) {
            if (values.any { it.equals(query, ignoreCase = true) }) candidates.add(key)
        }

        // 1. Exact text search
        for (candidate in candidates) {
            val matches = try {
                root.findAccessibilityNodeInfosByText(candidate)
            } catch (e: Exception) {
                emptyList()
            }
            for (node in matches) {
                if (node.isPassword) continue
                val label = ((node.text?.toString() ?: "") + " " +
                    (node.contentDescription?.toString() ?: "")).lowercase()
                if (label.contains(candidate.lowercase())) {
                    clickableAncestor(node)?.let { return it }
                }
            }
        }

        // 2. Full-tree exact contains — ek baar tree ghumo, list banao.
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
            val label = ((node.text?.toString() ?: "") + " " +
                (node.contentDescription?.toString() ?: "")).lowercase()
            if (candidates.any { label.contains(it.lowercase()) }) {
                clickableAncestor(node)?.let { return it }
            }
        }

        // 3. Phonetic fallback — node ke har shabd aur poore label se compare.
        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = 0.72
        for (node in allNodes) {
            val label = ((node.text?.toString() ?: "") + " " +
                (node.contentDescription?.toString() ?: "")).trim()
            if (label.isEmpty()) continue
            val words = label.split(Regex("\\s+"))
            for (word in words + label) {
                for (candidate in candidates) {
                    val score = PhoneticNormalizer.similarity(word, candidate)
                    if (score >= bestScore) {
                        val clickable = clickableAncestor(node)
                        if (clickable != null) {
                            bestScore = score
                            bestNode = clickable
                        }
                    }
                }
            }
        }
        return bestNode
    }

    // ---- Rock-solid TypeText ----

    private fun findEditableNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let {
            if (!it.isPassword) return it
        }
        return findFirstEditableVisible(root)
    }

    private fun findFirstEditableVisible(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findFirstEditableVisible(child)?.let { return it }
        }
        return null
    }

    private fun typeInto(node: AccessibilityNodeInfo?, cmd: VoiceCommand.TypeText): String {
        if (node == null) return "लिखने की जगह नहीं मिली"
        if (node.isPassword) return "पासवर्ड फील्ड में टाइप नहीं करता"
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        val args = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cmd.text
            )
        }
        var ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            // Clipboard + paste fallback
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("vaanisetu", cmd.text))
            ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        if (!ok) return "लिख नहीं पाया"
        if (cmd.submitAfterType && Build.VERSION.SDK_INT >= 30) {
            node.performAction(
                AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
            )
            return "लिखकर सर्च सबमिट किया ✓"
        }
        return "लिख दिया ✓"
    }

    // ---- Scroll ----

    private fun scroll(direction: ScrollDirection): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findFirstScrollable(root) ?: return false
        val action = if (direction == ScrollDirection.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return target.performAction(action)
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findFirstScrollable(child)?.let { return it }
        }
        return null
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

        /** MainActivity step log ke liye — onResume mein set, onPause mein null. */
        var onStepLog: ((String) -> Unit)? = null

        private const val SERVICE_ID =
            "com.aaqib.vaanisetu/.accessibility.VaaniAccessibilityService"
        private const val PREFS_NAME = "vaanisetu_prefs"
        private const val KEY_BUBBLE_ENABLED = "bubble_enabled"

        /** Service system mein enabled hai ya nahi (Settings wala sach). */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                as? AccessibilityManager ?: return false
            return manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_GENERIC
            ).any { it.id == SERVICE_ID }
        }

        /** Floating bubble on/off — choice save hoti hai, service restart par bhi. */
        fun isBubbleEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_BUBBLE_ENABLED, false)
        }

        fun setBubbleEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BUBBLE_ENABLED, enabled)
                .apply()
            val service = instance
            if (service != null) {
                if (enabled) service.floatingMicManager?.show()
                else service.floatingMicManager?.hide()
            }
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
