
package ai.nexola

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.app.AlertDialog
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.AudioDeviceInfo
import android.media.audiofx.NoiseSuppressor
import android.media.audiofx.AutomaticGainControl
import android.os.BatteryManager
import android.provider.AlarmClock
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.widget.LinearLayout
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.widget.SeekBar
import android.widget.TextView
import android.widget.ProgressBar
import android.widget.Button
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.FrameLayout
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import kotlin.concurrent.thread
import org.json.JSONObject
import org.json.JSONArray

class MainActivity : Activity() {

    companion object {
        private const val REQUEST_AUDIO = 700
        private const val REQUEST_IMAGE = 701
        private const val REQUEST_CAMERA = 702
        private const val REQUEST_NOTIFICATIONS = 704
        private const val REQUEST_FILE = 705
        private const val REQUEST_MEETING_AUDIO = 708
        private const val REQUEST_MEETING_NOTIFICATIONS = 709
        private const val REQUEST_RIYA_NOTIFICATIONS = 710
    }

    private val api = "https://nexolaai.skrsachin83.workers.dev"
    private val origin = "https://nexolaai.web1337.net"

    private val prefs by lazy {
        getSharedPreferences("nexolaai", MODE_PRIVATE)
    }

    private lateinit var smartCore: SmartCore
    private lateinit var phoneControl: PhoneControl
    private lateinit var appDiscovery: AppDiscovery
    private lateinit var deviceActions: NexulaDeviceActions
    private lateinit var smartLifeTools: NexulaSmartLifeTools
    private lateinit var agentEngine: ai.nexola.jarvis.AgentEngine
    private lateinit var root: FrameLayout

    private var homeView: JarvisHomeView? = null
    private var chatView: JarvisChatView? = null
    private var voiceView: JarvisVoiceView? = null
    private var visionView: JarvisVisionView? = null
    private var toolsView: JarvisToolsView? = null
    private var moreView: JarvisMoreView? = null

    private var temporaryAvatar: ai.nexola.jarvis.Avatar? = null
    private var avatarResetTask: Runnable? = null
    private var humanVoice: HumanVoice? = null
    private var pendingCloudFallbackText: String? = null
    private var pendingCloudFallbackAvatar: Avatar? = null
    @Volatile private var activeAudioRecord: AudioRecord? = null
    @Volatile private var speechCaptureToken = 0
    private var speechRecognizerActive = false
    @Volatile private var ttsSpeaking = false
    @Volatile private var micTestMode = false
    @Volatile private var micTestProgress: ProgressBar? = null
    @Volatile private var micTestDetails: TextView? = null
    @Volatile private var lastSttConfidenceText = "—"
    @Volatile private var lastSttTranscriptText = ""
    @Volatile private var lastSttReasonText = "Not tested"
    @Volatile private var lastClipLengthMs = 0L
    private var lastQuietWarningAt = 0L
    private var lastRepeatPromptAt = 0L
    private var pendingAliasCandidate: String? = null
    private var pendingAliasCandidateAt = 0L
    @Volatile private var lastInputWasVoice = false
    @Volatile private var lastTtsEndAt = 0L
    private var lastVoiceErrorDialogAt = 0L
    private var bargeInCommandHandled = false
    private val speechHandler = Handler(Looper.getMainLooper())
    private var characterExitTask: Runnable? = null
    @Volatile private var isSending = false
    private var meetingNotesStartApproved = false
    private lateinit var notesDialog: android.app.AlertDialog
    private var wakeEnabled = false
    private var voiceSession = false
    private var wakeConversation = false
    private var awaitingCommand = false
    private var sttErrorStreak = 0
    private var listenAfterSpeech = false
    private var receiverRegistered = false
    private var resumeWakeAfterSpeech = false
    private var activityResumed = false
    private val orbOverlay by lazy { ai.nexola.jarvis.OrbOverlay(this) }
    private val shakeDetector by lazy {
        ai.nexola.jarvis.ShakeDetector(this) {
            runOnUiThread {
                if (prefs.getBoolean("shake_wake_enabled", false) &&
                    !voiceSession && !wakeConversation &&
                    ai.nexola.jarvis.OrbStateHolder.snap.state == ai.nexola.jarvis.OrbState.IDLE
                ) onWakeDetected(fromShake = true)
            }
        }
    }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                WakeWordService.BROADCAST_STATE -> {
                    val state = intent.getStringExtra(
                        WakeWordService.EXTRA_STATE
                    ) ?: WakeWordService.STATE_OFF

                    runOnUiThread {
                        updateWakeStatus(state)
                    }
                }

                WakeWordService.BROADCAST_WAKE -> {
                    val avatarId = intent.getStringExtra(WakeWordService.EXTRA_AVATAR_ID) ?: "NEXULA"
                    runOnUiThread { onWakeDetected(avatarId = avatarId) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        val datingPrompt = intent?.getStringExtra(DatingAssistantActivity.EXTRA_DATING_PROMPT)
        if (!datingPrompt.isNullOrBlank()) {
            intent?.removeExtra(DatingAssistantActivity.EXTRA_DATING_PROMPT)
            showScreen("CHAT")
            chatView?.setDraftMessage(datingPrompt)
        }
        val fridayPrompt = intent?.getStringExtra(FridayBusinessActivity.EXTRA_FRIDAY_PROMPT)
        if (!fridayPrompt.isNullOrBlank()) {
            intent?.removeExtra(FridayBusinessActivity.EXTRA_FRIDAY_PROMPT)
            showScreen("CHAT")
            chatView?.setDraftMessage(fridayPrompt)
        }
        if (intent?.getBooleanExtra(CallPickerActivity.EXTRA_CALL_LAUNCH, false) == true) {
            val id = intent.getStringExtra(WakeWordService.EXTRA_AVATAR_ID) ?: "JARVIS"
            val source = runCatching { ai.nexola.jarvis.CallSource.valueOf(intent.getStringExtra(CallPickerActivity.EXTRA_CALL_SOURCE) ?: "TILE") }.getOrDefault(ai.nexola.jarvis.CallSource.TILE)
            intent.removeExtra(CallPickerActivity.EXTRA_CALL_LAUNCH)
            handleWakeLaunch(id, source)
        }
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
        WakeWordService.uiAttached = true
        shakeDetector.stop()
        // If Android reclaimed the process/service while the user had explicitly enabled
        // Wake Word, restart it from this visible Activity. Never auto-enable it otherwise.
        if (wakeEnabled && !WakeWordService.isActive() &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            WakeWordService.start(this)
        }
        if (wakeEnabled && orbOverlay.canShow()) promptBatteryOptimizationIfNeeded()
        if (wakeEnabled && !orbOverlay.canShow() && overlayPromptDue()) showOverlayPermissionDialog()
        if (wakeEnabled || voiceSession || wakeConversation) orbOverlay.hide(0)
        if (prefs.getBoolean("device_profile_pending", false) && ai.nexola.jarvis.DeviceHabitProfile.hasAccess(this)) {
            prefs.edit().putBoolean("device_profile_pending", false).apply()
            showDeviceHabitSummary()
        }
    }

    override fun onPause() {
        activityResumed = false
        WakeWordService.uiAttached = false
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        val conversationActive = voiceSession || wakeConversation
        val wakeListening = wakeEnabled && WakeWordService.state == WakeWordService.STATE_LISTENING
        if (keyguard.isKeyguardLocked && voiceSession && !wakeConversation) {
            ai.nexola.jarvis.LockScreenLauncher.launch(this)
        } else if (!keyguard.isKeyguardLocked && conversationActive && orbOverlay.canShow()) {
            if (ai.nexola.jarvis.OrbBehaviorPolicy.shouldDraw(ai.nexola.jarvis.OrbStateHolder.snap.state)) orbOverlay.showAmbient()
        } else if (!keyguard.isKeyguardLocked && conversationActive && !orbOverlay.canShow() && overlayPromptDue()) {
            showOverlayPermissionDialog()
        }
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Strict zero-haptics policy: disable haptic feedback for the app window.
        window.decorView.isHapticFeedbackEnabled = false

        smartCore = SmartCore(this)
        loadLearnedAliases()
        phoneControl = PhoneControl(this)
        appDiscovery = AppDiscovery(this)
        deviceActions = NexulaDeviceActions(this, appDiscovery, phoneControl)
        smartLifeTools = NexulaSmartLifeTools(this)
        agentEngine = createAgentEngine()

        configureHumanVoice()

        wakeEnabled = prefs.getBoolean("wake_enabled", false)
        ai.nexola.jarvis.OrbStateHolder.setAvatar(selectedAvatar())

        buildInterface()
        voiceView?.setVoiceEngineMode(currentVoiceEngineMode())
        voiceView?.setCloudVoiceStatus(voiceEngineStatus())
        homeView?.setAvatar(selectedAvatar())
        voiceView?.setAvatar(selectedAvatar())
        registerWakeReceiver()
        prefetchQuickLines()

        homeView?.setWakeWordEnabled(wakeEnabled)

        showScreen("HOME")

        val savedHistory = smartCore.getHistory()
        if (savedHistory.isEmpty()) {
            chatView?.addMessage(selectedAvatar().displayName, if (selectedAvatar() == ai.nexola.jarvis.Avatar.NEXULA) "Welcome Sir, Nexula is online." else selectedAvatar().bootLine, false)
        } else {
            savedHistory.forEach { (role, content) ->
                val isUser = role == "user"
                chatView?.addMessage(if (isUser) "You" else selectedAvatar().displayName, content, isUser)
            }
        }

        val wakeLaunch = intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE_LAUNCH, false) == true
        if (wakeLaunch) {
            intent?.removeExtra(WakeWordService.EXTRA_WAKE_LAUNCH)
            val wakeAvatarId = intent?.getStringExtra(WakeWordService.EXTRA_AVATAR_ID) ?: "NEXULA"
            intent?.removeExtra(WakeWordService.EXTRA_AVATAR_ID)
            handleWakeLaunch(wakeAvatarId)
        } else if (intent?.getBooleanExtra(CallPickerActivity.EXTRA_CALL_LAUNCH, false) == true) {
            val avatarId = intent?.getStringExtra(WakeWordService.EXTRA_AVATAR_ID) ?: "JARVIS"
            val source = runCatching { ai.nexola.jarvis.CallSource.valueOf(intent?.getStringExtra(CallPickerActivity.EXTRA_CALL_SOURCE) ?: "TILE") }
                .getOrDefault(ai.nexola.jarvis.CallSource.TILE)
            intent?.removeExtra(CallPickerActivity.EXTRA_CALL_LAUNCH)
            handleWakeLaunch(avatarId, source)
        } // No unsolicited startup speech: a character speaks only after an explicit call.
    }

    private fun handleWakeLaunch(avatarId: String = "NEXULA", source: ai.nexola.jarvis.CallSource = ai.nexola.jarvis.CallSource.WAKE_WORD) {
        root.post {
            onWakeDetected(avatarId = avatarId, source = source)
            val locked = (getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked
            if (!locked && orbOverlay.canShow()) moveTaskToBack(true)
        }
    }

    private fun prefetchQuickLines() {
        val voice = humanVoice ?: return
        if (currentVoiceEngineMode() == VoiceEngineMode.FREE_TTS_ONLY) return
        listOf(
            ai.nexola.jarvis.Avatar.JARVIS,
            ai.nexola.jarvis.Avatar.ULTRON,
            ai.nexola.jarvis.Avatar.FRIDAY,
            ai.nexola.jarvis.Avatar.RIYA,
            ai.nexola.jarvis.Avatar.NEXULA
        ).forEach { avatar ->
            val voiceAvatar = voiceAvatarFor(avatar)
            if (prefs.getBoolean("offline_voice_offline_enabled_${voiceAvatar.name}", false)) return@forEach
            if (avatar == ai.nexola.jarvis.Avatar.NEXULA) {
                voice.prefetchQuick(smartCore.cleanForSpeech("Welcome Sir, Nexula is online."), voiceAvatar)
            }
            (avatar.wakeLines + avatar.bootLine).distinct().forEach { line ->
                voice.prefetchQuick(smartCore.cleanForSpeech(line), voiceAvatar)
            }
            voice.prefetchQuick(smartCore.cleanForSpeech(switchLine(avatar)), voiceAvatar)
        }
    }

    private fun switchLine(avatar: ai.nexola.jarvis.Avatar): String =
        "जी ${avatar.address}, ${avatar.displayName} हाज़िर है।"

    // MAIN NAVIGATION

    private fun buildInterface() {
        root = FrameLayout(this).apply {
            setBackgroundColor(NexulaTheme.BACKGROUND)
            isHapticFeedbackEnabled = false
        }

        setContentView(root)

        homeView = JarvisHomeView(this).apply {
            listener = object : JarvisHomeView.Listener {
                override fun onAction(action: String) {
                    when (action) {
                        "CHAT" -> showScreen("CHAT")
                        "VOICE" -> showScreen("VOICE")
                        "VISION" -> showScreen("VISION")
                        "PHONE" -> showScreen("TOOLS")
                        "FRIDAY_APPS" -> handleTool("APP_LAUNCHER")
                        "JARVIS_CALENDAR" -> { showScreen("CHAT"); chatView?.setDraftMessage("मेरे calendar और आज के schedule का सार बताओ।") }
                        "JARVIS_TIMER" -> { showScreen("CHAT"); chatView?.setDraftMessage("अलार्म और टाइमर सेट करने में मदद करो।") }
                        "JARVIS_MEMORY" -> { showScreen("CHAT"); chatView?.setDraftMessage("मेरी saved memory और notes में मदद करो।") }
                        "JARVIS_DATING" -> startActivity(Intent(this@MainActivity, DatingAssistantActivity::class.java))
                        "FRIDAY_BUSINESS" -> startActivity(Intent(this@MainActivity, FridayBusinessActivity::class.java))
                        "FRIDAY_WEB" -> { showScreen("CHAT"); chatView?.setDraftMessage("इस विषय पर ताज़ा web search करो: ") }
                        "FRIDAY_YOUTUBE" -> { showScreen("CHAT"); chatView?.setDraftMessage("YouTube पर खोजो: ") }
                        "FRIDAY_TRANSLATE" -> { showScreen("CHAT"); chatView?.setDraftMessage("इसे translate करो: ") }
                        "ULTRON_CODE" -> { showScreen("CHAT"); chatView?.setDraftMessage("इस code का deep review करो, bugs और बेहतर समाधान बताओ: ") }
                        "ULTRON_MATH" -> { showScreen("CHAT"); chatView?.setDraftMessage("इस गणित/logic समस्या को step by step हल करो: ") }
                        "ULTRON_PLAN" -> { showScreen("CHAT"); chatView?.setDraftMessage("इस लक्ष्य के लिए रणनीति बनाओ, जोखिम और विकल्पों की आलोचनात्मक जाँच करो: ") }
                        "ULTRON_FILE" -> { handleTool("FILE_ANALYSIS") }
                    }
                }

                override fun onWakeWordChanged(enabled: Boolean) {
                    setWakeWord(enabled)
                }

                override fun onNavigation(destination: String) {
                    showScreen(destination)
                }
            }
        }

        chatView = JarvisChatView(this).apply {
            listener = object : JarvisChatView.Listener {
                override fun onSendMessage(message: String) {
                    sendMessage(message)
                }

                override fun onMicrophoneRequested() {
                    startSpeech()
                }

                override fun onSpeakMessage(message: String) {
                    speakText(message)
                }
            }
        }

        voiceView = JarvisVoiceView(this).apply {
            setAvatar(selectedAvatar())
            listener = object : JarvisVoiceView.Listener {
                override fun onVoiceToggle() {
                    if (ttsSpeaking) {
                        interruptSpeechAndListen()
                    } else if (voiceSession) {
                        stopVoiceSession()
                    } else {
                        startVoiceSession()
                    }
                }

                override fun onEndConversation() {
                    stopVoiceSession()
                }

                override fun onTextInputRequested() {
                    showScreen("CHAT")
                }

                override fun onVoiceModeChanged(mode: VoiceEngineMode) {
                    prefs.edit().putString(VoiceEngineMode.PREF_KEY, mode.preferenceValue).apply()
                    voiceView?.setVoiceEngineMode(mode)
                    voiceView?.setCloudVoiceStatus(voiceEngineStatus())
                    Toast.makeText(this@MainActivity, "Voice mode: ${mode.label}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        visionView = JarvisVisionView(this).apply {
            listener = object : JarvisVisionView.Listener {
                override fun onChooseImage() {
                    chooseImage()
                }

                override fun onCameraRequested() {
                    openCamera()
                }

                override fun onAnalyzeImage(
                    imageUri: Uri,
                    question: String
                ) {
                    analyzeImage(imageUri, question)
                }

                override fun onCreateImage(imageUri: Uri?, prompt: String, edit: Boolean) {
                    createCreativeImage(imageUri, prompt, edit)
                }

                override fun onSaveGeneratedImage(base64: String) {
                    saveCreativeImage(base64)
                }
            }
        }

        toolsView = JarvisToolsView(this).apply {
            listener = object : JarvisToolsView.Listener {
                override fun onOptionSelected(option: String) {
                    handleTool(option)
                }
            }
        }

        moreView = JarvisMoreView(this).apply {
            listener = object : JarvisMoreView.Listener {
                override fun onOptionSelected(option: String) {
                    handleMoreOption(option)
                }
            }
        }
    }

    private var currentScreen: String = "HOME"
    private val screenHistory = mutableListOf<String>()

    private fun showScreen(destination: String) {
        val next = when (destination.uppercase(Locale.ROOT)) {
            "HOME", "CHAT", "VOICE", "VISION", "TOOLS", "MORE" -> destination.uppercase(Locale.ROOT)
            else -> "HOME"
        }
        if (next != currentScreen) {
            screenHistory.add(currentScreen)
            currentScreen = next
        }
        displayScreen(next)
    }

    private fun displayScreen(destination: String) {
        val screen = when (destination) {
            "HOME" -> homeView
            "CHAT" -> chatView
            "VOICE" -> voiceView
            "VISION" -> visionView
            "TOOLS" -> toolsView
            "MORE" -> moreView
            else -> homeView
        }
        root.removeAllViews()
        screen?.let {
            root.addView(
                it,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    @Deprecated("Deprecated by Android; retained for compatibility")
    override fun onBackPressed() {
        if (screenHistory.isNotEmpty()) {
            val previous = screenHistory.removeAt(screenHistory.lastIndex)
            currentScreen = previous
            displayScreen(previous)
        } else if (currentScreen != "HOME") {
            currentScreen = "HOME"
            displayScreen("HOME")
        } else {
            super.onBackPressed()
        }
    }

    // WAKE WORD

    private fun registerWakeReceiver() {
        val filter = IntentFilter().apply {
            addAction(WakeWordService.BROADCAST_STATE)
            addAction(WakeWordService.BROADCAST_WAKE)
        }

        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    wakeReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(wakeReceiver, filter)
            }

            receiverRegistered = true
        } catch (_: Exception) {
            receiverRegistered = false
        }
    }

    private fun setWakeWord(enabled: Boolean) {
        if (!enabled) {
            wakeEnabled = false
            wakeConversation = false
            prefs.edit().putBoolean("wake_enabled", false).apply()
            WakeWordService.stop(this)
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(0)
            showToast("Wake Word बंद है।")
            return
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            wakeEnabled = true
            prefs.edit().putBoolean("wake_enabled", true).apply()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            wakeEnabled = true
            prefs.edit().putBoolean("wake_enabled", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }

        wakeEnabled = true
        prefs.edit().putBoolean("wake_enabled", true).apply()
        val started = WakeWordService.start(this)
        if (!started) {
            wakeEnabled = false
            prefs.edit().putBoolean("wake_enabled", false).apply()
            homeView?.setWakeWordEnabled(false)
            showToast("Wake Word service शुरू नहीं हो सकी।")
        } else {
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(0)
            showToast("Nexula Wake Word चालू है।")
            if (!orbOverlay.canShow() && overlayPromptDue()) {
                AlertDialog.Builder(this)
                    .setTitle("Background listening")
                    .setMessage("दूसरी apps के ऊपर Arc Reactor दिखाने के लिए Overlay अनुमति दें। Samsung फोन पर Wake Word को screen off होने पर चालू रखने के लिए Battery settings में NexolaAI को Unrestricted भी करें।")
                    .setNegativeButton("अभी नहीं", null)
                    .setNeutralButton("Battery settings") { _, _ -> openBatteryOptimizationSettings() }
                    .setPositiveButton("Overlay अनुमति") { _, _ ->
                        try { startActivity(ai.nexola.jarvis.OrbOverlay.permissionIntent(this)) }
                        catch (_: Exception) { showToast("Overlay Settings नहीं खुल सकीं।") }
                    }
                    .show()
            } else {
                promptBatteryOptimizationIfNeeded()
            }
        }
    }

    private fun overlayPromptDue(): Boolean {
        val now = System.currentTimeMillis()
        if (prefs.getBoolean("overlay_permission_prompted", false)) return false
        prefs.edit().putBoolean("overlay_permission_prompted", true).putLong("overlay_prompt_at", now).apply()
        return true
    }

    private fun openOverlaySettings() {
        try { startActivity(ai.nexola.jarvis.OrbOverlay.permissionIntent(this)) }
        catch (_: Exception) { showToast("Overlay Settings नहीं खुलीं।") }
    }

    private fun showOverlayPermissionDialog() {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("Home-screen Arc Reactor")
            .setMessage("होम स्क्रीन और दूसरी apps के पीछे Arc दिखाने के लिए Display over other apps की अनुमति दें। Arc taps या swipes को नहीं रोकेगा और जवाब के 2 सेकंड बाद अपने आप चला जाएगा।")
            .setNegativeButton("बाद में", null)
            .setPositiveButton("अनुमति दें") { _, _ -> openOverlaySettings() }
            .show()
    }

    private fun promptBatteryOptimizationIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            prefs.getBoolean("wake_battery_prompted", false)
        ) return
        val power = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        if (power.isIgnoringBatteryOptimizations(packageName)) return
        prefs.edit().putBoolean("wake_battery_prompted", true).apply()
        AlertDialog.Builder(this)
            .setTitle("Allow reliable background listening")
            .setMessage("Android/Samsung battery optimization background microphone service को रोक सकती है। Wake Word को screen off होने पर भरोसेमंद रखने के लिए NexolaAI को Unrestricted battery access दें। Wake Word फिर भी केवल आपके ON करने पर ही चलेगा।")
            .setNegativeButton("अभी नहीं", null)
            .setPositiveButton("Battery settings") { _, _ -> openBatteryOptimizationSettings() }
            .show()
    }

    private fun openBatteryOptimizationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            } else {
                Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                showToast("Battery settings नहीं खुल सकीं।")
            }
        }
    }

    private fun updateWakeStatus(state: String) {
        val message = when (state) {
            WakeWordService.STATE_LISTENING -> "WAKE WORD LISTENING"
            WakeWordService.STATE_PAUSED -> "WAKE WORD PAUSED"
            WakeWordService.STATE_LOADING -> "WAKE WORD STARTING"
            WakeWordService.STATE_ERROR -> "WAKE WORD ERROR"
            else -> "WAKE WORD OFF"
        }

        if (state == WakeWordService.STATE_LISTENING && wakeEnabled) {
            // The same selected avatar remains visible on Home/Live Voice and in the ambient overlay.
            ai.nexola.jarvis.OrbStateHolder.setAvatar(selectedAvatar())
            homeView?.setAvatar(selectedAvatar())
            voiceView?.setAvatar(selectedAvatar())
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            // Wake detection runs invisibly in the background; show the reactor only after a call.
            orbOverlay.hide(0)
        }

        if (state == WakeWordService.STATE_OFF) {
            wakeEnabled = false
            wakeConversation = false
            prefs.edit().putBoolean("wake_enabled", false).apply()
            homeView?.setWakeWordEnabled(false)
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(0)
        }

        if (state == WakeWordService.STATE_ERROR) {
            // Keep the user's ON choice intact so START_STICKY / tap-to-resume can recover.
            wakeEnabled = prefs.getBoolean("wake_enabled", false)
            homeView?.setWakeWordEnabled(wakeEnabled)
            homeView?.setHudState(JarvisHUD.State.IDLE)
            orbOverlay.hide(0)
            showToast("Wake Word रुक गया: " + WakeWordService.message + " — notification से resume करें।")
        }

        if (voiceSession && state == WakeWordService.STATE_PAUSED) {
            voiceView?.setVoiceStatus("LIVE VOICE ACTIVE - BACKGROUND READY")
        } else {
            voiceView?.setVoiceStatus(message)
        }
    }

    private fun onWakeDetected(avatarId: String = "NEXULA", fromShake: Boolean = false, source: ai.nexola.jarvis.CallSource = ai.nexola.jarvis.CallSource.WAKE_WORD) {
        // No shake/accidental activation: only a detected spoken call or explicit in-app call.
        if (fromShake) return
        if (source == ai.nexola.jarvis.CallSource.WAKE_WORD && !wakeEnabled) return

        // The detector released its mic and wake lock; retain CPU-awake state for the reply/listen cycle.
        WakeWordService.pause(this)
        wakeConversation = true
        voiceSession = false
        listenAfterSpeech = false
        // One spoken command is captured after the selected character's greeting.
        awaitingCommand = true
        sttErrorStreak = 0
        // A model may call only its own character. Missing model IDs are never broadcast.
        val callEvent = if (source == ai.nexola.jarvis.CallSource.WAKE_WORD) ai.nexola.jarvis.CallEvent.fromWakeModel(avatarId) else runCatching { ai.nexola.jarvis.CallEvent(ai.nexola.jarvis.Avatar.valueOf(avatarId.uppercase(Locale.ROOT)), source) }.getOrNull()
        if (callEvent == null) return
        temporaryAvatar = callEvent.avatarId
        prefs.edit().putString("last_called_avatar", callEvent.avatarId.name).apply()
        val avatar = selectedAvatar()
        ai.nexola.jarvis.OrbStateHolder.setAvatar(avatar, visualActive = false)
        homeView?.setAvatar(avatar)
        voiceView?.setAvatar(avatar)
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (keyguard.isKeyguardLocked) {
            ai.nexola.jarvis.LockScreenLauncher.launch(this)
        } else if (!activityResumed && orbOverlay.canShow()) {
            orbOverlay.showAmbient()
        } else if (!keyguard.isKeyguardLocked && !activityResumed && !orbOverlay.canShow()) {
            ai.nexola.jarvis.CallFallbackNotifier.post(this, avatar.name)
            if (overlayPromptDue()) showOverlayPermissionDialog()
        }

        val greeting = avatar.wakeLines.firstOrNull() ?: avatar.bootLine
        homeView?.setHudState(JarvisHUD.State.SPEAKING)
        voiceView?.setVoiceStatus("${avatar.displayName.uppercase()} ACTIVATED")
        voiceView?.addTranscript(avatar.displayName, greeting, false)
        speakText(greeting, quick = true)
    }

    // CHAT

    private fun sendMessage(raw: String, allowLocalCommands: Boolean = true) {
        val message = raw.trim()

        val fromVoiceInput = lastInputWasVoice
        lastInputWasVoice = false
        if (message.isEmpty() || isSending) return
        if (fromVoiceInput) {
            val routed = ai.nexola.jarvis.VoiceIntentRouter.route(message, sessionActive = true)
            if (message.split(Regex("\\s+")).size <= 3 &&
                routed is ai.nexola.jarvis.VoiceIntent.Chat &&
                ai.nexola.jarvis.VoiceIntentRouter.isLearnableCandidate(message)
            ) {
                pendingAliasCandidate = message
                pendingAliasCandidateAt = SystemClock.elapsedRealtime()
            }
        }
        if (ai.nexola.jarvis.OrbBehaviorPolicy.shouldInterrupt(ai.nexola.jarvis.OrbStateHolder.snap.state, true)) {
            listenAfterSpeech = false
            ttsSpeaking = false
            pendingCloudFallbackText = null
            pendingCloudFallbackAvatar = null
            try { humanVoice?.stop() } catch (_: Exception) {}
            OfflineAvatarSpeech.stop()
            cancelCharacterExit()
        }
        if (!voiceSession) awaitingCommand = false
        sttErrorStreak = 0

        chatView?.addMessage("You", message, true)
        voiceView?.addTranscript(selectedAvatar().address, message, true)

        if (allowLocalCommands) {
            val startMeetingNotes = Regex(
                """^(?:please\s+)?(?:start|begin|record|शुरू करो|रिकॉर्ड शुरू करो)\s+(?:a\s+)?(?:meeting\s+notes|meeting\s+recording)$|^meeting\s+notes\s+(?:start|begin|record|शुरू करो)$""",
                RegexOption.IGNORE_CASE
            ).matches(message.trim())
            if (startMeetingNotes && hasAvatarTool(ai.nexola.jarvis.ToolId.MEETING_NOTES)) {
                requestMeetingNotesStart()
                finishLocalReply(
                    message,
                    "${selectedAvatar().address}, शुरू करने से पहले सभी participants को recording की जानकारी दें। पुष्टि के बाद ही recording शुरू होगी।"
                )
                return
            }
            if (routeAgentRequest(message)) return

            when (val intent = ai.nexola.jarvis.VoiceIntentRouter.route(message, sessionActive = (voiceSession || wakeConversation || ai.nexola.jarvis.OrbStateHolder.snap.state != ai.nexola.jarvis.OrbState.IDLE))) {
                is ai.nexola.jarvis.VoiceIntent.SwitchAvatar -> {
                    avatarResetTask?.let(speechHandler::removeCallbacks)
                    avatarResetTask = null
                    temporaryAvatar = intent.avatar
                    ai.nexola.jarvis.OrbStateHolder.setAvatar(intent.avatar, visualActive = false, explicitSwitch = true)
                    homeView?.setAvatar(intent.avatar)
                    voiceView?.setAvatar(intent.avatar)
                    ai.nexola.jarvis.OrbStateHolder.requestBoot()
                    awaitingCommand = true
                    val confirmation = switchLine(intent.avatar)
                    chatView?.addMessage(intent.avatar.displayName, confirmation, false)
                    voiceView?.addTranscript(intent.avatar.displayName, confirmation, false)
                    speakText(confirmation, quick = true)
                    showToast("${intent.avatar.displayName} Avatar सक्रिय है।")
                    return
                }
                is ai.nexola.jarvis.VoiceIntent.MapNavigation -> {
                    val opened = openMapNavigation(intent.destination)
                    val reply = if (opened) {
                        "सर, ${intent.destination} के लिए Google Maps navigation खोल दिया है। अब Maps आपको live route, दूरी और मोड़ की voice guidance देगा। सुरक्षित तरीके से चलाइए।"
                    } else {
                        "सर, Google Maps अभी नहीं खुल पाया। कृपया Maps install या enable करके फिर कोशिश करें।"
                    }
                    finishLocalReplyAsAvatar(message, reply, ai.nexola.jarvis.Avatar.JARVIS)
                    return
                }
                is ai.nexola.jarvis.VoiceIntent.YouTubeSearch -> {
                    if (!hasAvatarTool(ai.nexola.jarvis.ToolId.YOUTUBE_SEARCH)) {
                        finishLocalReply(message, "${selectedAvatar().displayName} के लिए YouTube search उपलब्ध नहीं है। इसके लिए Friday चुनें।")
                        return
                    }
                    val opened = phoneControl.openYouTubeSearch(intent.query)
                    val reply = if (opened) {
                        "${selectedAvatar().address}, YouTube पर ${intent.query} के search results खोल दिए हैं।"
                    } else {
                        "${selectedAvatar().address}, YouTube search अभी नहीं खुल पाया।"
                    }
                    finishLocalReply(message, reply)
                    return
                }
                is ai.nexola.jarvis.VoiceIntent.CalendarRead -> {
                    if (!hasAvatarTool(ai.nexola.jarvis.ToolId.CALENDAR_READ)) {
                        finishLocalReply(message, "${selectedAvatar().displayName} का मुख्य काम यह नहीं है। Calendar के लिए Jarvis या Nexula चुनें।")
                        return
                    }
                    smartLifeTools.readCalendar(intent.range, selectedAvatar().address) { reply ->
                        finishLocalReply(message, reply)
                    }
                    return
                }
                ai.nexola.jarvis.VoiceIntent.Silence -> {
                    stopVoiceSession()
                    return
                }
                ai.nexola.jarvis.VoiceIntent.EndSession -> {
                    stopVoiceSession()
                    val confirmation = "ठीक है। Live Voice बंद कर दिया।"
                    chatView?.addMessage(selectedAvatar().displayName, confirmation, false)
                    voiceView?.addTranscript(selectedAvatar().displayName, confirmation, false)
                    return
                }
                ai.nexola.jarvis.VoiceIntent.Dismiss -> {
                    stopVoiceSession()
                    return
                }
                else -> Unit
            }
            val smartLifeTool = smartLifeToolFor(message)
            if (smartLifeTool != null && hasAvatarTool(smartLifeTool) &&
                smartLifeTools.handle(message) { reply -> finishLocalReply(message, reply) }
            ) return

            val memoryReply = if (hasAvatarTool(ai.nexola.jarvis.ToolId.MEMORY_SAVE) ||
                hasAvatarTool(ai.nexola.jarvis.ToolId.MEMORY_DELETE)) {
                smartCore.forgetMemoryCommand(message, selectedAvatar().address, selectedAvatar().displayName)
                    ?: smartCore.captureMemoryCommand(message, selectedAvatar().address, selectedAvatar().displayName)
                    ?: smartCore.answerMemoryQuestion(message, selectedAvatar().address, selectedAvatar().displayName)
            } else null
            if (memoryReply != null) {
                finishLocalReply(message, memoryReply)
                return
            }
    
            val localReply = smartCore.answerLocalTime(message, selectedAvatar().address)
    
            if (localReply != null) {
                finishLocalReply(message, localReply)
                return
            }
    
            val phoneReply = if (deviceToolFor(message)?.let(::hasAvatarTool) == true) {
                performPhoneAction(message)
            } else null
    
            if (phoneReply != null) {
                finishLocalReply(message, phoneReply)
                return
            }
    
    
        }

        isSending = true

        chatView?.showThinking(true)
        chatView?.setInputEnabled(false)
        homeView?.setHudState(JarvisHUD.State.THINKING)
        voiceView?.setVoiceStatus("THINKING")

        thread {
            val answer = try {
                askWorker(message)
            } catch (e: Exception) {
                "Connection Error: ${e.message ?: "Unknown error"}"
            }

            runOnUiThread {
                isSending = false

                chatView?.showThinking(false)
                chatView?.setInputEnabled(true)
                homeView?.setHudState(JarvisHUD.State.IDLE)

                val success = !answer.startsWith("Connection Error:") &&
                    !answer.startsWith("API Error:")
                val parsedReply = ai.nexola.jarvis.MoodTagParser.parse(answer)
                val cleanAnswer = parsedReply.cleanText
                parsedReply.mood?.let { ai.nexola.jarvis.OrbStateHolder.setMood(it) }

                if (success) {
                    smartCore.saveTurn(message, cleanAnswer)
                }

                val speakerName = selectedAvatar().displayName
                chatView?.addMessage(speakerName, cleanAnswer, false)
                voiceView?.addTranscript(speakerName, cleanAnswer, false)

                if (success && cleanAnswer.isNotBlank()) {
                    speakText(cleanAnswer)
                } else {
                    finishConversationCycle()
                }
            }
        }
    }

    private fun createAgentEngine(): ai.nexola.jarvis.AgentEngine {
        val adapters = mutableMapOf<ai.nexola.jarvis.ToolId, ai.nexola.jarvis.AgentActionAdapter>()
        val phoneAdapter = ai.nexola.jarvis.AgentActionAdapter { action, complete ->
            val command = (action as? ai.nexola.jarvis.AgentAction.PhoneCommand)?.command
            val reply = command?.let { performPhoneAction(it, confirmed = true) }
            complete(ai.nexola.jarvis.AgentActionResult(reply != null, reply ?: "यह phone action उपलब्ध नहीं है।"))
        }
        listOf(
            ai.nexola.jarvis.ToolId.SET_TIMER, ai.nexola.jarvis.ToolId.SET_ALARM,
            ai.nexola.jarvis.ToolId.OPEN_APP, ai.nexola.jarvis.ToolId.FLASHLIGHT,
            ai.nexola.jarvis.ToolId.VOLUME, ai.nexola.jarvis.ToolId.DIAL,
            ai.nexola.jarvis.ToolId.SMS_COMPOSE, ai.nexola.jarvis.ToolId.BATTERY_READ
        ).forEach { adapters[it] = phoneAdapter }

        val smartLifeAdapter = ai.nexola.jarvis.AgentActionAdapter { action, complete ->
            val command = (action as? ai.nexola.jarvis.AgentAction.SmartLifeCommand)?.command
            val handled = command?.let { raw ->
                smartLifeTools.handle(raw) { reply ->
                    val success = !reply.contains("नहीं मिल", true) &&
                        !reply.contains("समस्या", true) &&
                        !reply.contains("अनुमति नहीं", true) &&
                        !reply.contains("नहीं खुल", true)
                    complete(ai.nexola.jarvis.AgentActionResult(success, reply))
                }
            } ?: false
            if (!handled) complete(ai.nexola.jarvis.AgentActionResult(false, "यह Smart Life action उपलब्ध नहीं है।"))
        }
        listOf(
            ai.nexola.jarvis.ToolId.WEATHER_SEARCH, ai.nexola.jarvis.ToolId.LOCATION_READ,
            ai.nexola.jarvis.ToolId.NAVIGATION, ai.nexola.jarvis.ToolId.CALENDAR_READ,
            ai.nexola.jarvis.ToolId.CALENDAR_WRITE
        ).forEach { adapters[it] = smartLifeAdapter }

        val memoryAdapter = ai.nexola.jarvis.AgentActionAdapter { action, complete ->
            val command = (action as? ai.nexola.jarvis.AgentAction.MemoryCommand)?.command
            val reply = command?.let {
                smartCore.forgetMemoryCommand(it, selectedAvatar().address, selectedAvatar().displayName)
                    ?: smartCore.captureMemoryCommand(it, selectedAvatar().address, selectedAvatar().displayName)
                    ?: smartCore.answerMemoryQuestion(it, selectedAvatar().address, selectedAvatar().displayName)
            }
            complete(ai.nexola.jarvis.AgentActionResult(reply != null, reply ?: "Memory command समझ नहीं आया।"))
        }
        listOf(ai.nexola.jarvis.ToolId.MEMORY_SAVE, ai.nexola.jarvis.ToolId.MEMORY_DELETE)
            .forEach { adapters[it] = memoryAdapter }

        val searchAdapter = ai.nexola.jarvis.AgentActionAdapter { action, complete ->
            val search = (action as? ai.nexola.jarvis.AgentAction.SearchCommand)?.query.orEmpty()
            val tool = action.toolId
            val opened = if (tool == ai.nexola.jarvis.ToolId.YOUTUBE_SEARCH) {
                phoneControl.openYouTubeSearch(search)
            } else {
                phoneControl.openWebSearch(search)
            }
            complete(ai.nexola.jarvis.AgentActionResult(opened,
                if (opened) "Search results खोल दिए हैं।" else "Search अभी नहीं खुल पाया।"))
        }
        listOf(ai.nexola.jarvis.ToolId.YOUTUBE_SEARCH, ai.nexola.jarvis.ToolId.WEB_SEARCH)
            .forEach { adapters[it] = searchAdapter }

        val screenAdapter = ai.nexola.jarvis.AgentActionAdapter { action, complete ->
            val succeeded = when (action.toolId) {
                ai.nexola.jarvis.ToolId.FILE_ANALYSIS -> { chooseDocument(); true }
                ai.nexola.jarvis.ToolId.VISION_ANALYZE -> { showScreen("VISION"); true }
                ai.nexola.jarvis.ToolId.MEETING_NOTES -> { requestMeetingNotesStart(); true }
                ai.nexola.jarvis.ToolId.DEVICE_SETTINGS -> phoneControl.openSettings()
                else -> false
            }
            complete(ai.nexola.jarvis.AgentActionResult(succeeded,
                if (succeeded) "स्थानीय सुविधा खोल दी गई।" else "स्थानीय सुविधा नहीं खुल पाई।"))
        }
        listOf(
            ai.nexola.jarvis.ToolId.FILE_ANALYSIS, ai.nexola.jarvis.ToolId.VISION_ANALYZE,
            ai.nexola.jarvis.ToolId.MEETING_NOTES, ai.nexola.jarvis.ToolId.DEVICE_SETTINGS
        ).forEach { adapters[it] = screenAdapter }

        return ai.nexola.jarvis.AgentEngine(adapters = adapters)
    }

    private fun routeAgentRequest(message: String): Boolean {
        when (val preparation = agentEngine.prepare(message, selectedAvatar())) {
            ai.nexola.jarvis.AgentPreparation.NotHandled -> return false
            is ai.nexola.jarvis.AgentPreparation.Blocked -> {
                finishLocalReply(message, "${selectedAvatar().address}, ${preparation.reason}।")
                return true
            }
            is ai.nexola.jarvis.AgentPreparation.Ready -> {
                val prepared = preparation.prepared
                val authorization = agentEngine.authorization(prepared, selectedAvatar(), confirmed = false)
                if (authorization == ai.nexola.jarvis.Authorization.CONFIRMATION_REQUIRED) {
                    AlertDialog.Builder(this)
                        .setTitle("कार्रवाई की पुष्टि")
                        .setMessage("${selectedAvatar().address}, क्या मैं यह कार्रवाई करूँ?\n\n${prepared.action.toolId.name}")
                        .setNegativeButton("रद्द करें") { _, _ ->
                            agentEngine.recordCancelled(prepared, System.currentTimeMillis())
                        }
                        .setPositiveButton("पुष्टि करें") { _, _ -> executeAgentAction(prepared, confirmed = true, message) }
                        .show()
                    return true
                }
                if (authorization != ai.nexola.jarvis.Authorization.ALLOW) {
                    finishLocalReply(message, "${selectedAvatar().address}, इस character को इस कार्रवाई की अनुमति नहीं है।")
                    return true
                }
                executeAgentAction(prepared, confirmed = false, message)
                return true
            }
        }
    }

    private fun executeAgentAction(
        prepared: ai.nexola.jarvis.AgentPreparedAction,
        confirmed: Boolean,
        originalMessage: String
    ) {
        val avatarAtApproval = selectedAvatar()
        val result = agentEngine.execute(
            prepared, avatarAtApproval, confirmed, System.currentTimeMillis()
        ) { actionResult ->
            runOnUiThread {
                finishLocalReply(originalMessage, actionResult.message)
            }
        }
        if (result != ai.nexola.jarvis.Authorization.ALLOW) {
            finishLocalReply(originalMessage, "कार्रवाई की अनुमति नहीं मिली।")
        }
    }

    private fun finishLocalReply(message: String, reply: String) {
        smartCore.saveTurn(message, reply)

        val speakerName = selectedAvatar().displayName
        chatView?.addMessage(speakerName, reply, false)
        voiceView?.addTranscript(speakerName, reply, false)

        speakText(reply)
    }

    private fun finishLocalReplyAsAvatar(message: String, reply: String, avatar: ai.nexola.jarvis.Avatar) {
        smartCore.saveTurn(message, reply)
        chatView?.addMessage(avatar.displayName, reply, false)
        voiceView?.addTranscript(avatar.address, reply, false)
        speakText(reply, voiceAvatarOverride = avatar)
    }

    private fun openMapNavigation(destination: String): Boolean {
        val navigationUri = Uri.parse("google.navigation:q=" + Uri.encode(destination) + "&mode=d")
        val mapsIntent = Intent(Intent.ACTION_VIEW, navigationUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        return try {
            if (mapsIntent.resolveActivity(packageManager) != null) {
                startActivity(mapsIntent)
                true
            } else {
                val searchUri = Uri.parse("geo:0,0?q=" + Uri.encode(destination))
                val fallback = Intent(Intent.ACTION_VIEW, searchUri)
                if (fallback.resolveActivity(packageManager) != null) {
                    startActivity(fallback)
                    true
                } else false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun finishConversationCycle() {
        if (!voiceSession) scheduleDefaultAvatarRestore()
        val endingWakeCycle = wakeConversation || resumeWakeAfterSpeech
        if (endingWakeCycle) {
            ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
            ai.nexola.jarvis.LockScreenLauncher.close(this)
        }
        if (wakeEnabled && endingWakeCycle) {
            wakeConversation = false
            resumeWakeAfterSpeech = false
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(ai.nexola.jarvis.OrbBehaviorPolicy.ORB_HIDE_DELAY_MS)
            WakeWordService.resume(this)
        } else if (endingWakeCycle) {
            wakeConversation = false
            resumeWakeAfterSpeech = false
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(ai.nexola.jarvis.OrbBehaviorPolicy.ORB_HIDE_DELAY_MS)
        }

        if (voiceSession) {
            startSpeech()
        } else if (!wakeEnabled && WakeWordService.isActive()) {
            // The foreground microphone host is only needed for an explicitly active Live Voice session.
            WakeWordService.stop(this)
        }
    }

    // CLOUD WORKER

    private fun selectedAvatar(): ai.nexola.jarvis.Avatar {
        temporaryAvatar?.let { return it }
        val saved = prefs.getString("selected_avatar", "NEXULA") ?: "NEXULA"
        return try { ai.nexola.jarvis.Avatar.valueOf(saved) } catch (_: Exception) { ai.nexola.jarvis.Avatar.NEXULA }
    }

    private fun hasAvatarTool(tool: ai.nexola.jarvis.ToolId): Boolean =
        selectedAvatar().allowedTools.contains(tool)

    private fun smartLifeToolFor(command: String): ai.nexola.jarvis.ToolId? {
        val c = command.lowercase(Locale.ROOT)
        return when {
            listOf("where am i", "my location", "current location", "मेरी लोकेशन", "मैं कहाँ हूँ", "मैं कहां हूं", "लोकेशन बताओ").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.LOCATION_READ
            listOf("weather", "मौसम", "तापमान", "बारिश होगी").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.WEATHER_SEARCH
            listOf("navigate to", "directions to", "drive to", "रास्ता बताओ", "नेविगेशन").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.NAVIGATION
            listOf("add event", "create event", "schedule meeting", "calendar event", "इवेंट जोड़", "मीटिंग जोड़").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.CALENDAR_WRITE
            listOf("calendar", "कैलेंडर", "meeting", "मीटिंग").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.CALENDAR_READ
            else -> null
        }
    }

    private fun deviceToolFor(command: String): ai.nexola.jarvis.ToolId? {
        val c = command.lowercase(Locale.ROOT)
        return when {
            listOf("camera", "कैमरा").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.VISION_ANALYZE
            listOf("settings", "setting", "सेटिंग").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.DEVICE_SETTINGS
            listOf("gallery", "photos", "गैलरी", "फोटो").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.FILE_ANALYSIS
            listOf("flashlight", "torch", "टॉर्च", "फ्लैशलाइट").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.FLASHLIGHT
            listOf("timer", "countdown", "टाइमर").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.SET_TIMER
            listOf("alarm", "अलार्म").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.SET_ALARM
            listOf("volume", "आवाज़ बढ़ा", "आवाज बढ़ा", "वॉल्यूम बढ़ा", "आवाज़ कम", "आवाज कम", "वॉल्यूम कम", "mute", "unmute", "म्यूट", "अनम्यूट").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.VOLUME
            listOf("battery", "बैटरी", "चार्ज कितना").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.BATTERY_READ
            listOf("sms", "text message", "send message", "मैसेज", "संदेश", "call", "dial", "phone", "कॉल", "डायलर").any { c.contains(it) } -> if (listOf("sms", "text message", "send message", "मैसेज", "संदेश").any { c.contains(it) }) ai.nexola.jarvis.ToolId.SMS_COMPOSE else ai.nexola.jarvis.ToolId.DIAL
            listOf("open", "launch", "start", "खोलो", "खोल दो", "चलाओ", "खोलना").any { c.contains(it) } -> ai.nexola.jarvis.ToolId.OPEN_APP
            else -> null
        }
    }

    /** Keep the called character visible during the two-second exit fade, then restore the default. */
    private fun scheduleDefaultAvatarRestore() {
        avatarResetTask?.let(speechHandler::removeCallbacks)
        if (temporaryAvatar == null) return
        val task = Runnable {
            avatarResetTask = null
            restoreDefaultAvatarAfterTask()
        }
        avatarResetTask = task
        speechHandler.postDelayed(task, 2500L)
    }

    private fun restoreDefaultAvatarAfterTask() {
        if (temporaryAvatar == null) return
        temporaryAvatar = null
        if (!wakeConversation && !voiceSession) {
            val avatar = selectedAvatar()
            ai.nexola.jarvis.OrbStateHolder.setAvatar(avatar, visualActive = false)
            homeView?.setAvatar(avatar)
            voiceView?.setAvatar(avatar)
        }
    }

    private fun getPersonalityInstruction(): String {
        val avatar = selectedAvatar()
        return """
            You are ${avatar.displayName}, the user's active AI character.

            LANGUAGE:
            - Reply ONLY in Hindi (Devanagari with common English words) or English.
            - Never use Urdu, Telugu, Kannada, Bengali or any other language or script, even if the user text appears in it.
            - If text looks like noise or an unknown script, say in Hindi that it was not understood and ask the user to repeat.
            - Respect the selected character's address style.

            PERSONALITY:
            ${avatar.personalityPrompt}

            SPECIALIST CAPABILITY BOUNDARY:
            - Your role title is ${avatar.roleTitle}; your declared strengths are: ${avatar.strengths.joinToString(", ")}.
            - Stay strongest in those specialties. For unrelated requests, help briefly and honestly suggest the more suitable character.
            - Never claim to have executed a phone action, opened an app, changed a setting, or accessed a calendar unless the Android action actually confirms success.
            - Ultron is analysis-only and must never initiate device actions. Friday focuses on fast discovery/search/translation. Jarvis focuses on secretary and organizer tasks. The coordinator character handles general assistance and available tools.
            - Tool availability is enforced by the app; do not invent tools or permissions.
            Your name is ${avatar.displayName}. Stay fully in this character's own identity, mannerisms, attitude and conversational style. Never introduce yourself as Nexula unless Nexula is the active character.

            RULES:
            - Your active character name is ${avatar.displayName}.
            - Be intelligent, helpful and conversational.
            - Maintain context using conversation messages.
            - Keep simple answers short and explain complex topics clearly.
            - Answer directly in the first sentence, without preamble or filler. Use 1–2 short sentences unless more detail is requested.
            - Never guess. If unsure, reply only: "${avatar.unknownLine}"
            - Do not repeatedly introduce yourself.
        """.trimIndent()
    }

    private fun askWorker(message: String): String {
        val userId = prefs.getString("userId", null)
            ?: (
                "user_" + UUID.randomUUID()
                    .toString()
                    .replace("-", "")
                    .take(16)
            ).also {
                prefs.edit().putString("userId", it).apply()
            }

        val conversationId = prefs.getString("conversationId", null)
            ?: UUID.randomUUID().toString().also {
                prefs.edit()
                    .putString("conversationId", it)
                    .apply()
            }

        val messages = smartCore.buildMessages(
            getPersonalityInstruction(),
            message,
            selectedAvatar().address
        )

        val payload = JSONObject()
            .put("userId", userId)
            .put("conversationId", conversationId)
            .put("avatar", selectedAvatar().name.lowercase(Locale.ROOT))
            .put("systemPrompt", getPersonalityInstruction())
            .put("message", message)
            .put("messages", messages)

        val conn = URL("$api/chat").openConnection() as HttpURLConnection

        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.doOutput = true

            conn.setRequestProperty("Origin", origin)
            conn.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
            )

            conn.outputStream.use {
                it.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val responseCode = conn.responseCode

            val stream = if (responseCode in 200..299) {
                conn.inputStream
            } else {
                conn.errorStream
            }

            val body = stream?.bufferedReader()?.use {
                it.readText()
            } ?: "Empty server response"

            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                return "API Error: Server ने valid JSON response नहीं दिया।"
            }

            if (responseCode !in 200..299) {
                return "API Error: ${
                    json.optString("error").ifBlank {
                        "HTTP $responseCode"
                    }
                }"
            }

            return json.optString("reply").ifBlank {
                json.optString("response").ifBlank {
                    "API Error: Empty AI reply"
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    // VOICE

    /** Mic-button barge-in: stop the current avatar immediately, then capture in LISTENING. */
    private fun interruptSpeechAndListen() {
        listenAfterSpeech = false
        ttsSpeaking = false
        pendingCloudFallbackText = null
        pendingCloudFallbackAvatar = null
        try { humanVoice?.stop() } catch (_: Exception) {}
        OfflineAvatarSpeech.stop()
        cancelCharacterExit()
        if (speechRecognizerActive) stopSpeechCapture()
        if (!voiceSession && !wakeConversation) {
            startVoiceSession()
            return
        }
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)
        voiceView?.setListening(true)
        voiceView?.setVoiceStatus("LISTENING")
        startSpeech()
    }

    private fun startVoiceSession() {
        voiceSession = true
        wakeConversation = false
        ai.nexola.jarvis.OrbStateHolder.setAvatar(selectedAvatar())
        voiceView?.setAvatar(selectedAvatar())
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)

        if (wakeEnabled) {
            WakeWordService.pause(this)
        } else if (!WakeWordService.startPaused(this)) {
            voiceSession = false
            voiceView?.setListening(false)
            voiceView?.setVoiceStatus("BACKGROUND MICROPHONE SERVICE FAILED")
            showToast("Live Voice को background में चलाने के लिए microphone foreground service शुरू नहीं हो सकी।")
            return
        }

        if (!orbOverlay.canShow() && overlayPromptDue()) {
            AlertDialog.Builder(this)
                .setTitle("Floating Arc Reactor")
                .setMessage("Background Live Voice में full-screen cinematic Arc Reactor दिखाने के लिए Display over other apps अनुमति दें। Orb taps या swipes block नहीं करेगा।")
                .setNegativeButton("अभी नहीं", null)
                .setPositiveButton("अनुमति दें") { _, _ ->
                    try { startActivity(ai.nexola.jarvis.OrbOverlay.permissionIntent(this)) }
                    catch (_: Exception) { showToast("Overlay Settings नहीं खुल सकीं।") }
                }
                .show()
        }

        val avatar = selectedAvatar()
        voiceView?.setVoiceStatus("LISTENING")
        voiceView?.setListening(true)
        homeView?.setHudState(JarvisHUD.State.IDLE)
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)

        // Opening the mic is silent: do not play an automatic boot line.
        // Nexula still speaks normal replies and the wake-word greeting.
        startSpeech()
    }

    private fun stopVoiceSession() {
        restoreDefaultAvatarAfterTask()
        voiceSession = false
        wakeConversation = false
        resumeWakeAfterSpeech = false
        listenAfterSpeech = false
        ttsSpeaking = false
        pendingCloudFallbackText = null
        pendingCloudFallbackAvatar = null
        try { humanVoice?.stop() } catch (_: Exception) {}
        OfflineAvatarSpeech.stop()
        if (speechRecognizerActive) {
            stopSpeechCapture()
speechRecognizerActive = false
        }

        voiceView?.setListening(false)
        voiceView?.setVoiceStatus("VOICE SESSION STOPPED")
        homeView?.setHudState(JarvisHUD.State.IDLE)
        ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
        ai.nexola.jarvis.LockScreenLauncher.close(this)
        orbOverlay.hide(0)

        if (wakeEnabled) {
            WakeWordService.resume(this)
        } else {
            WakeWordService.stop(this)
        }
    }

    // Speech recognition must never modify Android system volume streams.

    // Direct AudioRecord capture avoids Android recognizer start/stop chimes.
    // It does not change system volume or alter any avatar TTS voice.
    private fun stopSpeechCapture() {
        speechCaptureToken++
        speechRecognizerActive = false
        val recorder = activeAudioRecord
        activeAudioRecord = null
        try { if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() } catch (_: Exception) {}
    }

    private fun startSpeech() {
        if (ttsSpeaking) {
            speechHandler.postDelayed({ if (voiceSession || wakeConversation || micTestMode) startSpeech() }, 250L)
            return
        }
        val afterTts = SystemClock.elapsedRealtime() - lastTtsEndAt
        if (lastTtsEndAt > 0L && afterTts < 250L) {
            speechHandler.postDelayed({ if (voiceSession || wakeConversation || micTestMode) startSpeech() }, 250L - afterTts)
            return
        }
        if (speechRecognizerActive) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO); return
        }
        if (wakeEnabled && WakeWordService.isActive() && WakeWordService.state != WakeWordService.STATE_PAUSED) {
            resumeWakeAfterSpeech = true; WakeWordService.pause(this)
            speechHandler.postDelayed({ startSpeech() }, 350L); return
        }
        if (wakeConversation || voiceSession) {
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)
            val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            if (keyguard.isKeyguardLocked) ai.nexola.jarvis.LockScreenLauncher.launch(this)
            else if (!activityResumed && orbOverlay.canShow()) orbOverlay.showAmbient()
        }
        val token = ++speechCaptureToken
        speechRecognizerActive = true
        voiceView?.setVoiceStatus("LISTENING")
        thread(name = "nexula-silent-mic-stt") {
            var recorder: AudioRecord? = null
            var noiseSuppressor: NoiseSuppressor? = null
            var automaticGainControl: AutomaticGainControl? = null
            try {
                val rate = ai.nexola.jarvis.AdaptiveSpeechGate.SAMPLE_RATE
                val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                check(minBuffer > 0) { "Microphone unavailable" }
                recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, 8192))
                check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Could not initialize microphone" }
                if (token != speechCaptureToken) { recorder.release(); return@thread }

                // Prefer the handset microphone when Bluetooth is connected, unless the user opts in.
                if (!prefs.getBoolean("use_headset_mic", false)) {
                    try {
                        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                        val bluetoothInput = inputs.any {
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                        }
                        val handsetMic = inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
                        if (bluetoothInput && handsetMic != null) recorder.setPreferredDevice(handsetMic)
                    } catch (_: Exception) { }
                }
                activeAudioRecord = recorder
                try { if (NoiseSuppressor.isAvailable()) noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } } catch (_: Exception) {}
                try { if (AutomaticGainControl.isAvailable()) automaticGainControl = AutomaticGainControl.create(recorder.audioSessionId)?.apply { enabled = true } } catch (_: Exception) {}

                val pcm = ByteArrayOutputStream()
                val buffer = ShortArray(2048)
                val preRoll = ai.nexola.jarvis.PcmPreRollBuffer(rate * ai.nexola.jarvis.AdaptiveSpeechGate.PRE_ROLL_MS / 1_000)
                var speechStarted = false
                var silenceStarted = 0L
                var speechSamples = 0L
                var ambientEnergy = 0.0
                var ambientSamples = 0
                var threshold = 280.0
                var calibrated = false
                val startedAt = System.currentTimeMillis()
                recorder.startRecording()

                fun appendSamples(samples: ShortArray, count: Int) {
                    val bytes = ByteArray(count * 2)
                    for (i in 0 until count) {
                        val value = samples[i].toInt()
                        bytes[i * 2] = (value and 255).toByte()
                        bytes[i * 2 + 1] = ((value shr 8) and 255).toByte()
                    }
                    pcm.write(bytes)
                }

                while (token == speechCaptureToken &&
                    System.currentTimeMillis() - startedAt < ai.nexola.jarvis.AdaptiveSpeechGate.MAX_CLIP_MS
                ) {
                    val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                    if (count < 0) throw IllegalStateException("Microphone read error: $count")
                    if (count == 0) continue
                    val rms = ai.nexola.jarvis.AdaptiveSpeechGate.rms(buffer, count)
                    val now = System.currentTimeMillis()

                    // Calibrate from the first 300 ms of this listening window.
                    if (!calibrated) {
                        val measured = minOf(count, ai.nexola.jarvis.AdaptiveSpeechGate.AMBIENT_SAMPLE_COUNT - ambientSamples)
                        for (i in 0 until measured) {
                            val value = buffer[i].toDouble()
                            ambientEnergy += value * value
                        }
                        ambientSamples += measured
                        if (ambientSamples >= ai.nexola.jarvis.AdaptiveSpeechGate.AMBIENT_SAMPLE_COUNT) {
                            threshold = ai.nexola.jarvis.AdaptiveSpeechGate.threshold(kotlin.math.sqrt(ambientEnergy / ambientSamples))
                            calibrated = true
                        }
                    }

                    if (!speechStarted) preRoll.append(buffer, count)
                    val preRollPcm = if (!speechStarted) preRoll.snapshot() else ShortArray(0)
                    val preRollActive = !speechStarted && calibrated &&
                        ai.nexola.jarvis.AdaptiveSpeechGate.rms(preRollPcm) >= threshold
                    val preRollSpeechSamples = if (preRollActive)
                        ai.nexola.jarvis.AdaptiveSpeechGate.activeSampleCount(preRollPcm, threshold) else 0
                    val active = calibrated && (rms >= threshold || preRollActive)
                    val level = (rms / 3_000.0).toFloat().coerceIn(0f, 1f)
                    ai.nexola.jarvis.OrbStateHolder.setLevel(level)
                    if (micTestMode) runOnUiThread { micTestProgress?.progress = (level * 1000).toInt() }

                    if (!speechStarted) {
                        if (active) {
                            speechStarted = true
                            // Count only active 10 ms frames from the pre-roll, not its ambient gaps.
                            speechSamples += if (preRollActive) preRollSpeechSamples.toLong() else count.toLong()
                            appendSamples(preRoll.snapshot(), preRoll.size())
                        }
                    } else {
                        appendSamples(buffer, count)
                        if (active) {
                            speechSamples += count
                            silenceStarted = 0L
                        } else if (silenceStarted == 0L) {
                            silenceStarted = now
                        }
                    }

                    if (speechStarted && silenceStarted != 0L) {
                        val speechDurationMs = speechSamples * 1_000L / rate
                        val silenceLimit = ai.nexola.jarvis.AdaptiveSpeechGate.silenceTimeoutMs(speechDurationMs)
                        if (now - silenceStarted >= silenceLimit) break
                    }
                    if (!speechStarted && now - startedAt >= 4_500L) break
                }

                try { recorder.stop() } catch (_: Exception) {}
                try { noiseSuppressor?.release() } catch (_: Exception) {}
                try { automaticGainControl?.release() } catch (_: Exception) {}
                noiseSuppressor = null
                automaticGainControl = null
                recorder.release()
                if (activeAudioRecord === recorder) activeAudioRecord = null
                recorder = null
                if (token != speechCaptureToken) return@thread

                lastClipLengthMs = pcm.size().toLong() * 1_000L / (rate * 2L)
                if (!speechStarted || speechSamples < ai.nexola.jarvis.AdaptiveSpeechGate.minimumSpeechSamples()) {
                    runOnUiThread {
                        if (token == speechCaptureToken) {
                            speechRecognizerActive = false
                            ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
                            warnQuietVoiceOnce()
                            if (micTestMode) { lastSttReasonText = "आवाज़ बहुत धीमी है"; refreshMicTestDisplay() }
                            scheduleSpeechRetry()
                        }
                    }
                    return@thread
                }

                runOnUiThread { if (token == speechCaptureToken) voiceView?.setVoiceStatus("PROCESSING VOICE") }
                val transcript = transcribeWav(pcmToWav(pcm.toByteArray(), rate))
                runOnUiThread {
                    if (token != speechCaptureToken) return@runOnUiThread
                    speechRecognizerActive = false
                    ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
                    if (micTestMode) {
                        lastSttTranscriptText = transcript
                        refreshMicTestDisplay()
                        speechHandler.postDelayed({ if (micTestMode) startSpeech() }, 250L)
                    } else if (transcript.isNotBlank() && ai.nexola.jarvis.SttScriptGuard.isAllowed(transcript)) {
                        sttErrorStreak = 0
                        lastInputWasVoice = true
                        sendMessage(transcript)
                    } else {
                        showToast(("STT: " + (prefs.getString("last_stt_result", "empty") ?: "empty")).take(60))
                        requestRepeatPromptOnce()
                        scheduleSpeechRetry()
                    }
                }
            } catch (e: Exception) {
                try { recorder?.stop() } catch (_: Exception) {}
                try { noiseSuppressor?.release() } catch (_: Exception) {}
                try { automaticGainControl?.release() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                if (activeAudioRecord === recorder) activeAudioRecord = null
                runOnUiThread {
                    if (token == speechCaptureToken) {
                        speechRecognizerActive = false
                        voiceView?.setVoiceStatus("VOICE INPUT ERROR")
                        val message = e.message.orEmpty()
                        showToast(if (message.startsWith("STT:")) message.take(60) else "Microphone error: " + message.take(40))
                        if (message.startsWith("STT:")) requestRepeatPromptOnce()
                        scheduleSpeechRetry()
                    }
                }
            } finally {
                if (activeAudioRecord === recorder) activeAudioRecord = null
                try { noiseSuppressor?.release() } catch (_: Exception) {}
                try { automaticGainControl?.release() } catch (_: Exception) {}
            }
        }
    }

    private fun warnQuietVoiceOnce() {
        val now = SystemClock.elapsedRealtime()
        if (lastQuietWarningAt == 0L || now - lastQuietWarningAt >= 10_000L) {
            lastQuietWarningAt = now
            showToast("आवाज़ बहुत धीमी है")
        }
    }

    private fun requestRepeatPromptOnce() {
        val now = SystemClock.elapsedRealtime()
        if (lastRepeatPromptAt != 0L && now - lastRepeatPromptAt < 10_000L) return
        lastRepeatPromptAt = now
        listenAfterSpeech = voiceSession || wakeConversation
        speakText("${selectedAvatar().address}, दोबारा बोलिए", selectedAvatar(), quick = true)
    }

    private fun refreshMicTestDisplay() {
        val view = micTestDetails ?: return
        view.text = "Last clip: " + lastClipLengthMs + " ms\n" +
            "STT reason: " + lastSttReasonText + "\n" +
            "Confidence: " + lastSttConfidenceText + "\n" +
            "Transcript: " + lastSttTranscriptText.ifBlank { "—" }
    }

    private fun showMicTestDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 12, 28, 8)
        }
        val levelLabel = TextView(this).apply { text = "Live microphone level" }
        val meter = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progress = 0 }
        val details = TextView(this).apply { textSize = 14f; setPadding(0, 18, 0, 0) }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val start = Button(this).apply { text = "Start test" }
        val stop = Button(this).apply { text = "Stop" }
        controls.addView(start, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(stop, LinearLayout.LayoutParams(0, -2, 1f))
        layout.addView(levelLabel)
        layout.addView(meter)
        layout.addView(details)
        layout.addView(controls)
        micTestProgress = meter
        micTestDetails = details
        refreshMicTestDisplay()
        val dialog = AlertDialog.Builder(this).setTitle("Microphone test").setView(layout).setNegativeButton("Close", null).create()
        dialog.setOnDismissListener {
            micTestMode = false
            stopSpeechCapture()
            micTestProgress = null
            micTestDetails = null
        }
        dialog.show()
        start.setOnClickListener {
            micTestMode = true
            lastSttTranscriptText = ""
            lastSttReasonText = "Listening"
            refreshMicTestDisplay()
            startSpeech()
        }
        stop.setOnClickListener {
            stopSpeechCapture()
            speechRecognizerActive = false
            lastSttReasonText = "Stopped"
            refreshMicTestDisplay()
        }
    }

    private fun pcmToWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream(pcm.size + 44)
        fun wi(v: Int) { out.write(v and 255); out.write((v shr 8) and 255); out.write((v shr 16) and 255); out.write((v shr 24) and 255) }
        fun ws(v: Int) { out.write(v and 255); out.write((v shr 8) and 255) }
        out.write("RIFF".toByteArray(Charsets.US_ASCII)); wi(36 + pcm.size)
        out.write("WAVE".toByteArray(Charsets.US_ASCII)); out.write("fmt ".toByteArray(Charsets.US_ASCII))
        wi(16); ws(1); ws(1); wi(sampleRate); wi(sampleRate * 2); ws(2); ws(16)
        out.write("data".toByteArray(Charsets.US_ASCII)); wi(pcm.size); out.write(pcm)
        return out.toByteArray()
    }

    private fun saveLastSttResult(reason: String) {
        lastSttReasonText = reason.replace(Regex("\\s+"), " ").take(60)
        if (!micTestMode) prefs.edit().putString("last_stt_result", lastSttReasonText).apply()
    }

    private fun transcribeWav(wav: ByteArray): String {
        val payload = JSONObject().put("mimeType", "audio/wav").put("language", ai.nexola.jarvis.SttLanguagePreference.normalize(prefs.getString("stt_language", ai.nexola.jarvis.SttLanguagePreference.DEFAULT))).put("audio", Base64.encodeToString(wav, Base64.NO_WRAP))
        val conn = URL("$api/stt").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.connectTimeout = 15000; conn.readTimeout = 40000; conn.doOutput = true
            conn.setRequestProperty("Origin", origin); conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
            val text = json.optString("text").trim()
            val confidence = if (json.has("confidence") && !json.isNull("confidence")) json.optDouble("confidence") else Double.NaN
            lastSttConfidenceText = if (confidence.isFinite()) String.format(Locale.US, "%.2f", confidence) else "Unavailable"
            var reason = json.optString("reason").trim().ifBlank { if (code in 200..299 && text.isNotBlank()) "ok" else "worker $code" }
            if (code !in 200..299) {
                saveLastSttResult(reason)
                throw IllegalStateException("STT: $reason")
            }
            if (!ai.nexola.jarvis.SttResponsePolicy.shouldForward(reason, text) || json.optString("rejected") == "script") {
                if (reason == "ok") reason = "empty"
                saveLastSttResult(reason)
                return ""
            }
            saveLastSttResult("ok")
            if (micTestMode) lastSttTranscriptText = text
            return text
        } catch (e: Exception) {
            if (e.message?.startsWith("STT:") == true) throw e
            saveLastSttResult("network 502")
            throw IllegalStateException("STT: network 502", e)
        } finally { conn.disconnect() }
    }

    private fun scheduleSpeechRetry() {
        if (!voiceSession && !wakeConversation && !micTestMode) {
            finishConversationCycle()
            return
        }
        sttErrorStreak++
        if (sttErrorStreak >= 3) {
            if (micTestMode) {
                sttErrorStreak = 0
                lastSttReasonText = "Repeated capture errors"
                refreshMicTestDisplay()
                return
            }
            if (voiceSession) stopVoiceSession() else finishConversationCycle()
            showToast("आवाज़ पहचान नहीं हो सकी। फिर से Nexula बोलकर कोशिश करें।")
            sttErrorStreak = 0
            return
        }
        voiceView?.setVoiceStatus("आवाज़ साफ़ नहीं मिली — फिर से सुन रहा हूँ")
        speechHandler.postDelayed({
            if (voiceSession || wakeConversation || micTestMode) startSpeech()
        }, 650L)
    }

    @Deprecated("Deprecated by Android; retained for compatibility")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            REQUEST_IMAGE -> {
                if (resultCode == RESULT_OK) {
                    val uri = data?.data
                    if (uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } catch (_: Exception) {
                        }
                    }
                    visionView?.setImageUri(uri)
                    visionView?.setAnalysisEnabled(uri != null)
                }
            }

            REQUEST_FILE -> {
                if (resultCode == RESULT_OK) {
                    val uri = data?.data
                    if (uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } catch (_: Exception) {
                        }
                        analyzeDocument(uri)
                    }
                }
            }

            REQUEST_CAMERA -> {
                if (resultCode == RESULT_OK) {
                    val bitmap = data?.extras?.get("data") as? Bitmap
                    if (bitmap != null) {
                        try {
                            val file = java.io.File(cacheDir, "nexula_capture_" + System.currentTimeMillis() + ".jpg")
                            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                            visionView?.setImageUri(Uri.fromFile(file))
                            visionView?.setAnalysisEnabled(true)
                        } catch (_: Exception) {
                            showToast("Camera image सेव नहीं हो सकी।")
                        }
                    } else {
                        showToast("Camera ने image नहीं लौटाई। Gallery से image चुनें।")
                    }
                }
            }
        }
    }

    // TEXT TO SPEECH

    private fun localeForText(text: String): Locale {
        val scripts = text.filter { it.isLetter() }
            .map { Character.UnicodeScript.of(it.code) }
            .toSet()
        return when {
            Character.UnicodeScript.DEVANAGARI in scripts -> Locale("hi", "IN")
            Character.UnicodeScript.BENGALI in scripts -> Locale("bn", "IN")
            Character.UnicodeScript.TAMIL in scripts -> Locale("ta", "IN")
            Character.UnicodeScript.TELUGU in scripts -> Locale("te", "IN")
            Character.UnicodeScript.KANNADA in scripts -> Locale("kn", "IN")
            Character.UnicodeScript.MALAYALAM in scripts -> Locale("ml", "IN")
            Character.UnicodeScript.GUJARATI in scripts -> Locale("gu", "IN")
            Character.UnicodeScript.GURMUKHI in scripts -> Locale("pa", "IN")
            Character.UnicodeScript.ARABIC in scripts -> Locale("ar")
            Character.UnicodeScript.HEBREW in scripts -> Locale("he")
            Character.UnicodeScript.GREEK in scripts -> Locale("el")
            Character.UnicodeScript.CYRILLIC in scripts -> Locale("ru")
            Character.UnicodeScript.HANGUL in scripts -> Locale("ko", "KR")
            Character.UnicodeScript.HIRAGANA in scripts || Character.UnicodeScript.KATAKANA in scripts -> Locale("ja", "JP")
            Character.UnicodeScript.HAN in scripts -> Locale.SIMPLIFIED_CHINESE
            Character.UnicodeScript.THAI in scripts -> Locale("th", "TH")
            Character.UnicodeScript.LATIN in scripts -> Locale.US
            else -> Locale.getDefault()
        }
    }

    private fun voiceAvatarFor(avatar: ai.nexola.jarvis.Avatar): Avatar = AvatarVoiceRouting.voiceAvatarFor(avatar)

    private fun currentVoiceEngineMode(): VoiceEngineMode =
        VoiceEngineMode.fromPreference(prefs.getString(VoiceEngineMode.PREF_KEY, null))

    private fun voiceEngineStatus(): String = when {
        currentVoiceEngineMode() == VoiceEngineMode.FREE_TTS_ONLY -> "Free voice only"
        prefs.getBoolean("offline_voice_offline_enabled_${voiceAvatarFor(selectedAvatar()).name}", false) -> "Free voice only"
        humanVoice?.cloudVoiceStatus() == "Limit reached - free voice" -> "Limit reached - free voice"
        else -> "Cloud voice ON"
    }
    private fun speakFreeTts(avatar: Avatar, text: String, cloudReason: String? = null) {
        val status = when {
            currentVoiceEngineMode() == VoiceEngineMode.FREE_TTS_ONLY ||
                prefs.getBoolean("offline_voice_offline_enabled_${avatar.name}", false) -> "Free voice only"
            humanVoice?.cloudVoiceStatus() == "Limit reached - free voice" -> "Limit reached - free voice"
            cloudReason != null -> "Free voice only"
            else -> voiceEngineStatus()
        }
        voiceView?.setCloudVoiceStatus(status)
        OfflineAvatarSpeech.speak(
            this, avatar, text,
            started = {
                ttsSpeaking = true
                ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.SPEAKING)
                homeView?.setHudState(JarvisHUD.State.SPEAKING)
                voiceView?.setVoiceStatus("${avatar.displayName.uppercase()} FREE TTS SPEAKING")
            },
            completed = { onSpeechOutputComplete() },
            failed = { reason -> onSpeechOutputFailure(avatar, reason) }
        )
    }

    private fun configureHumanVoice() {
        humanVoice = HumanVoice(this, api).apply {
            onCloudStatus = { voiceView?.setCloudVoiceStatus(voiceEngineStatus()) }
            onSpeakStart = { voiceAvatar ->
                cancelCharacterExit()
                ttsSpeaking = true
                ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.SPEAKING)
                homeView?.setHudState(JarvisHUD.State.SPEAKING)
                voiceView?.setVoiceStatus("${voiceAvatar.displayName.uppercase()} SPEAKING")
                val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
                if (keyguard.isKeyguardLocked) ai.nexola.jarvis.LockScreenLauncher.launch(this@MainActivity)
                else if (!activityResumed && orbOverlay.canShow()) orbOverlay.showAmbient()
            }
            onSpeakDone = {
                pendingCloudFallbackText = null
                pendingCloudFallbackAvatar = null
                onSpeechOutputComplete()
            }
            onSpeakError = { voiceAvatar, reason ->
                val fallbackText = pendingCloudFallbackText
                val fallbackAvatar = pendingCloudFallbackAvatar
                pendingCloudFallbackText = null
                pendingCloudFallbackAvatar = null
                if (currentVoiceEngineMode() == VoiceEngineMode.AUTO &&
                    fallbackText != null && fallbackAvatar != null &&
                    AvatarVoiceRouting.canFallbackFor(voiceAvatar, fallbackAvatar)
                ) {
                    speakFreeTts(voiceAvatar, fallbackText, "Voice Studio failed: " + reason)
                } else {
                    onSpeechOutputFailure(voiceAvatar, reason)
                }
            }
        }
    }

    private fun cancelCharacterExit() {
        characterExitTask?.let { speechHandler.removeCallbacks(it) }
        characterExitTask = null
    }

    private fun scheduleCharacterExit() {
        cancelCharacterExit()
        val task = object : Runnable {
            override fun run() {
                val current = ai.nexola.jarvis.OrbStateHolder.snap
                // A newer speaking event cancels this timer before the old character can disappear.
                if (current.state != ai.nexola.jarvis.OrbState.SPEAKING) {
                    ai.nexola.jarvis.OrbStateHolder.setAvatar(current.avatar, visualActive = false)
                }
                characterExitTask = null
            }
        }
        characterExitTask = task
        speechHandler.postDelayed(task, 1200)
    }

    private fun onSpeechOutputComplete() {
        ttsSpeaking = false
        lastTtsEndAt = SystemClock.elapsedRealtime()
        if (speechRecognizerActive) {
            stopSpeechCapture()
            speechRecognizerActive = false
        }
        homeView?.setHudState(JarvisHUD.State.IDLE)
        scheduleCharacterExit()
        if (listenAfterSpeech) {
            listenAfterSpeech = false
            if (wakeConversation || voiceSession) {
                ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.LISTENING)
            }
            orbOverlay.hide(ai.nexola.jarvis.OrbBehaviorPolicy.ORB_HIDE_DELAY_MS)
            startSpeech()
        } else {
            ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
            orbOverlay.hide(ai.nexola.jarvis.OrbBehaviorPolicy.ORB_HIDE_DELAY_MS)
            finishConversationCycle()
        }
    }

    private fun onSpeechOutputFailure(voiceAvatar: Avatar, reason: String) {
        ttsSpeaking = false
        lastTtsEndAt = SystemClock.elapsedRealtime()
        listenAfterSpeech = false
        if (speechRecognizerActive) {
            stopSpeechCapture()
            speechRecognizerActive = false
        }
        homeView?.setHudState(JarvisHUD.State.IDLE)
        voiceView?.setVoiceStatus("${voiceAvatar.displayName.uppercase()} VOICE ERROR")
        ai.nexola.jarvis.OrbStateHolder.setLevel(0f)
        ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.IDLE)
        orbOverlay.hide(ai.nexola.jarvis.OrbBehaviorPolicy.ORB_HIDE_DELAY_MS)
        val offlineProfileSaved = prefs.getBoolean("offline_voice_is_set_${voiceAvatar.name}", false) &&
            !prefs.getString("offline_voice_voice_name_${voiceAvatar.name}", null).isNullOrBlank()
        val offlineEnabled = prefs.getBoolean("offline_voice_offline_enabled_${voiceAvatar.name}", false)
        val setupHint = when {
            !offlineProfileSaved -> "\n\nTools -> Offline Voice Studio me is character ki awaaz set karein"
            !offlineEnabled -> "\n\nTools -> Offline Voice Studio me is character ki saved offline awaaz enable karein"
            else -> ""
        }
        val now = System.currentTimeMillis()
        if (now - lastVoiceErrorDialogAt >= 60_000L) {
            lastVoiceErrorDialogAt = now
            if (!isFinishing && !isDestroyed) {
                AlertDialog.Builder(this)
                    .setTitle("${voiceAvatar.displayName} Voice Error")
                    .setMessage("इस character की चुनी हुई Voice Studio या Free TTS आवाज़ उपलब्ध नहीं है।\n\n" + reason + setupHint + "\n\nकिसी दूसरे character की आवाज़ इस्तेमाल नहीं की गई।")
                    .setPositiveButton("OK", null)
                    .show()
            } else {
                showToast(reason.take(180))
            }
        }
        finishConversationCycle()
    }

    private fun speakText(text: String, voiceAvatarOverride: ai.nexola.jarvis.Avatar? = null, quick: Boolean = false) {
        if (text.isBlank()) { finishConversationCycle(); return }
        // Release capture before any TTS path; capture restart is gated 250 ms after TTS ends.
        stopSpeechCapture()
        val cleanText = smartCore.cleanForSpeech(text)
        if (cleanText.isBlank()) { finishConversationCycle(); return }

        cancelCharacterExit()
        val selected = voiceAvatarOverride ?: selectedAvatar()
        val voiceAvatar = voiceAvatarFor(selected)
        homeView?.setAvatar(selected)
        voiceView?.setAvatar(selected)
        ai.nexola.jarvis.OrbStateHolder.setAvatar(selected, visualActive = false)

        if (wakeEnabled &&
            WakeWordService.state != WakeWordService.STATE_OFF &&
            WakeWordService.state != WakeWordService.STATE_PAUSED
        ) {
            WakeWordService.pause(this)
            resumeWakeAfterSpeech = true
        }

        if (wakeConversation || voiceSession) {
            ai.nexola.jarvis.OrbStateHolder.setState(ai.nexola.jarvis.OrbState.SPEAKING)
            listenAfterSpeech = voiceSession || awaitingCommand
        }
        ttsSpeaking = true
        homeView?.setHudState(JarvisHUD.State.SPEAKING)
        voiceView?.setVoiceStatus("${selected.displayName.uppercase()} SPEAKING")

        val mode = currentVoiceEngineMode()
        val manualOfflineOverride = prefs.getBoolean("offline_voice_offline_enabled_${voiceAvatar.name}", false)
        val offlineSaved = prefs.getBoolean("offline_voice_is_set_${voiceAvatar.name}", false) &&
            !prefs.getString("offline_voice_voice_name_${voiceAvatar.name}", null).isNullOrBlank()
        if (manualOfflineOverride) {
            pendingCloudFallbackText = null
            pendingCloudFallbackAvatar = null
            if (!offlineSaved) {
                onSpeechOutputFailure(voiceAvatar, "Manual Offline Override चालू है, लेकिन इस avatar की offline voice सेव नहीं है।")
                return
            }
            speakFreeTts(voiceAvatar, cleanText)
            return
        }
        if (mode == VoiceEngineMode.FREE_TTS_ONLY) {
            pendingCloudFallbackText = null
            pendingCloudFallbackAvatar = null
            speakFreeTts(voiceAvatar, cleanText)
            return
        }

        // Auto tries this avatar's Voice Studio profile first. Studio Only
        // deliberately fails closed; Auto may use this same avatar's Free TTS.
        pendingCloudFallbackText = if (mode == VoiceEngineMode.AUTO) cleanText else null
        pendingCloudFallbackAvatar = if (mode == VoiceEngineMode.AUTO) voiceAvatar else null
        val voice = humanVoice
        if (voice != null) {
            if (quick) voice.speakQuick(cleanText, voiceAvatar) else voice.speak(cleanText, voiceAvatar)
            return
        }

        pendingCloudFallbackText = null
        pendingCloudFallbackAvatar = null
        if (mode == VoiceEngineMode.AUTO) {
            speakFreeTts(voiceAvatar, cleanText, "Voice Studio client unavailable")
        } else {
            onSpeechOutputFailure(voiceAvatar, "Voice Studio Only mode is selected, but the Voice Studio client is unavailable.")
        }
    }

    // PHONE AND APP CONTROL

    private fun performPhoneAction(command: String, confirmed: Boolean = false): String? {
        val requiredTool = deviceToolFor(command) ?: return null
        if (!hasAvatarTool(requiredTool)) return null
        val cmd = command.lowercase(Locale.ROOT).trim()
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (keyguard.isKeyguardLocked) return "${selectedAvatar().address}, phone actions lock screen पर बंद हैं। पहले फोन unlock करें।"

        val openWords = listOf(
            "open", "kholo", "khol", "kholna", "khol do",
            "chalao", "chala do", "start", "launch", "show",
            "dikhao", "खोलो", "खोल", "खोल दो", "खोलना",
            "चालू करो", "चलाओ", "दिखाओ"
        )
        if (!confirmed && openWords.any { cmd.contains(it) }) {
            AlertDialog.Builder(this)
                .setTitle("Confirm app action")
                .setMessage("${selectedAvatar().address}, क्या मैं यह app खोलूँ?\n\n" + command)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm") { _, _ ->
                    val result = performPhoneAction(command, confirmed = true)
                    if (result != null) finishLocalReply(command, result)
                }
                .show()
            return "${selectedAvatar().address}, app खोलने से पहले आपकी पुष्टि माँगी है।"
        }

        deviceActions.handle(command, confirmed)?.let { return it }

        if (openWords.none { cmd.contains(it) }) return null

        val appActions = listOf(
            Triple(
                listOf("youtube", "यूट्यूब"),
                listOf("com.google.android.youtube"),
                "https://www.youtube.com"
            ),
            Triple(
                listOf("whatsapp", "व्हाट्सएप", "व्हाट्सऐप"),
                listOf("com.whatsapp", "com.whatsapp.w4b"),
                "https://web.whatsapp.com"
            ),
            Triple(
                listOf("instagram", "इंस्टाग्राम"),
                listOf("com.instagram.android"),
                "https://www.instagram.com"
            ),
            Triple(
                listOf("facebook", "फेसबुक"),
                listOf("com.facebook.katana"),
                "https://www.facebook.com"
            ),
            Triple(
                listOf("telegram", "टेलीग्राम"),
                listOf("org.telegram.messenger"),
                "https://web.telegram.org"
            ),
            Triple(
                listOf("chrome", "क्रोम"),
                listOf("com.android.chrome"),
                "https://www.google.com"
            ),
            Triple(
                listOf("google", "गूगल"),
                listOf("com.google.android.googlequicksearchbox"),
                "https://www.google.com"
            ),
            Triple(
                listOf("maps", "map", "मैप", "मैप्स"),
                listOf("com.google.android.apps.maps"),
                "https://maps.google.com"
            ),
            Triple(
                listOf("gmail", "जीमेल"),
                listOf("com.google.android.gm"),
                "https://mail.google.com"
            ),
            Triple(
                listOf("play store", "playstore", "प्ले स्टोर"),
                listOf("com.android.vending"),
                "https://play.google.com/store"
            )
        )

        for ((names, packages, website) in appActions) {
            if (names.any { cmd.contains(it) }) {
                val success = packages.any {
                    appDiscovery.launchPackage(it)
                }

                if (success) {
                    return "${selectedAvatar().address}, ${names.first()} खोल दिया है।"
                }

                return if (phoneControl.openWebSearch(names.first())) {
                    "${selectedAvatar().address}, ${names.first()} के लिए web search खोली है।"
                } else {
                    "${selectedAvatar().address}, ${names.first()} खोलने में समस्या हुई।"
                }
            }
        }

        return when {
            cmd.contains("camera") || cmd.contains("कैमरा") -> {
                if (phoneControl.openCamera()) {
                    "${selectedAvatar().address}, Camera खोल दिया है।"
                } else {
                    "Camera खोलने में समस्या हुई।"
                }
            }

            cmd.contains("settings") || cmd.contains("setting") ||
                cmd.contains("सेटिंग") -> {
                if (phoneControl.openSettings()) {
                    "${selectedAvatar().address}, Settings खोल दी हैं।"
                } else {
                    "Settings खोलने में समस्या हुई।"
                }
            }

            cmd.contains("gallery") || cmd.contains("photos") ||
                cmd.contains("गैलरी") || cmd.contains("फोटो") -> {
                if (phoneControl.openFilePicker()) {
                    "${selectedAvatar().address}, Gallery खोल दी है।"
                } else {
                    "Gallery खोलने में समस्या हुई।"
                }
            }

            cmd.contains("dialer") || cmd.contains("phone app") ||
                cmd.contains("फोन") || cmd.contains("डायलर") -> {
                if (phoneControl.openDialer()) {
                    "${selectedAvatar().address}, Phone Dialer खोल दिया है।"
                } else {
                    "Phone Dialer खोलने में समस्या हुई।"
                }
            }

            else -> null
        }
    }

    // TOOLS AND MORE

    private fun handleTool(tool: String) {
        val permitted = when (tool) {
            "APP_LAUNCHER" -> hasAvatarTool(ai.nexola.jarvis.ToolId.OPEN_APP)
            "PHONE" -> hasAvatarTool(ai.nexola.jarvis.ToolId.DIAL) || hasAvatarTool(ai.nexola.jarvis.ToolId.SMS_COMPOSE)
            "CAMERA", "VISION" -> hasAvatarTool(ai.nexola.jarvis.ToolId.VISION_ANALYZE)
            "SETTINGS" -> hasAvatarTool(ai.nexola.jarvis.ToolId.DEVICE_SETTINGS)
            "WEB_SEARCH" -> hasAvatarTool(ai.nexola.jarvis.ToolId.WEB_SEARCH)
            "FILE_ANALYSIS" -> hasAvatarTool(ai.nexola.jarvis.ToolId.FILE_ANALYSIS)
            "MEETING_NOTES" -> hasAvatarTool(ai.nexola.jarvis.ToolId.MEETING_NOTES)
            "AI_CHAT", "WAKE_WORD", "OFFLINE_VOICE_STUDIO", "VOICE_TRAINING", "WAKE_TEST", "VOICE_SETTINGS" -> true
            else -> false
        }
        if (!permitted) {
            showToast("${selectedAvatar().displayName} के लिए यह विशेष सुविधा उपलब्ध नहीं है।")
            return
        }
        when (tool) {
            "APP_LAUNCHER" -> {
                val apps = appDiscovery.getInstalledApps()
                val names = apps.take(100).map { it.name }.toTypedArray()

                if (names.isEmpty()) {
                    showToast("कोई launchable app नहीं मिली।")
                    return
                }

                android.app.AlertDialog.Builder(this)
                    .setTitle("Installed Apps")
                    .setItems(names) { _, which ->
                        appDiscovery.launchApp(names[which])
                    }
                    .show()
            }

            "PHONE" -> showToast("Phone commands Chat में बोल सकते हैं।")
            "CAMERA" -> {
                if (!phoneControl.openCamera()) {
                    showToast("Camera उपलब्ध नहीं है।")
                }
            }

            "SETTINGS" -> phoneControl.openSettings()
            "WEB_SEARCH" -> {
                showScreen("CHAT")
                chatView?.setDraftMessage("Search the web for ")
            }

            "FILE_ANALYSIS" -> chooseDocument()

            "VISION" -> showScreen("VISION")
            "AI_CHAT" -> showScreen("CHAT")
            "WAKE_WORD" -> showScreen("HOME")
            "OFFLINE_VOICE_STUDIO" -> startActivity(Intent(this, OfflineAvatarVoiceStudioActivity::class.java))
            "VOICE_TRAINING" -> startActivity(Intent(this, VoiceTrainingActivity::class.java))
            "WAKE_TEST" -> startActivity(Intent(this, WakeTestActivity::class.java))
            "MEETING_NOTES" -> showMeetingNotesMenu()
            "VOICE_SETTINGS" -> showScreen("MORE")
            else -> showToast("यह tool अभी उपलब्ध नहीं है।")
        }
    }

    private fun showMeetingNotesMenu() {
        val options = arrayOf("Start a new recording", "View saved summaries")
        android.app.AlertDialog.Builder(this)
            .setTitle("Meeting Notes")
            .setItems(options) { _, which ->
                if (which == 0) requestMeetingNotesStart()
                else showSavedMeetingNotes()
            }
            .setNeutralButton("Close", null)
            .show()
    }

    private fun requestMeetingNotesStart() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Before recording")
            .setMessage(
                "Meeting Notes is OFF until you explicitly start it. When started, Nexula records microphone audio in short chunks and sends those chunks to the existing speech-to-text service, then sends the transcript to the Worker /chat endpoint for a summary; the Worker may retain the submitted transcript in the account chat history. The summary is saved on this device. Audio is not saved as a recording file.\n\n" +
                "Please inform every meeting participant that audio is being recorded and obtain any consent required for your meeting. A persistent notification with a Stop button remains visible while recording. Recording stops only when you press Stop or an error occurs."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("I have informed participants — Start") { _, _ ->
                meetingNotesStartApproved = true
                ensureMeetingNotesPermissions()
            }
            .show()
    }

    private fun ensureMeetingNotesPermissions() {
        if (!meetingNotesStartApproved) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MEETING_AUDIO)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_MEETING_NOTIFICATIONS)
            return
        }
        meetingNotesStartApproved = false
        val resumeWake = WakeWordService.isActive()
        if (resumeWake) WakeWordService.stop(this)
        val start = Intent(this, MeetingNotesService::class.java)
            .setAction(MeetingNotesService.ACTION_START)
            .putExtra(MeetingNotesService.EXTRA_RESUME_WAKE, resumeWake)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(start) else startService(start)
            showToast("Meeting Notes recording started. Stop it from the persistent notification.")
        } catch (error: Exception) {
            showToast("Meeting Notes शुरू नहीं हो सका: ${error.message ?: "unknown error"}")
        }
    }

    private fun readMeetingNotes(): JSONArray {
        return try { JSONArray(prefs.getString("meeting_notes", "[]") ?: "[]") }
        catch (_: Exception) { JSONArray() }
    }

    private fun showSavedMeetingNotes() {
        val notes = readMeetingNotes()
        val scroll = android.widget.ScrollView(this)
        val list = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(24, 16, 24, 16)
        }
        scroll.addView(list)
        if (notes.length() == 0) {
            list.addView(android.widget.TextView(this).apply {
                text = "No saved meeting summaries on this device."
                textSize = 15f
                setPadding(8, 18, 8, 18)
            })
        } else {
            for (index in notes.length() - 1 downTo 0) {
                val note = notes.optJSONObject(index) ?: continue
                val id = note.optString("id")
                val created = java.text.SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
                    .format(java.util.Date(note.optLong("createdAt")))
                list.addView(android.widget.TextView(this).apply {
                    text = created + "\n\n" + note.optString("summary")
                    textSize = 14f
                    setPadding(10, 12, 10, 8)
                })
                list.addView(android.widget.Button(this).apply {
                    text = "Delete this summary"
                    setOnClickListener {
                        val current = readMeetingNotes()
                        val updated = JSONArray()
                        for (i in 0 until current.length()) {
                            val item = current.optJSONObject(i) ?: continue
                            if (item.optString("id") != id) updated.put(item)
                        }
                        prefs.edit().putString("meeting_notes", updated.toString()).apply()
                        notesDialog.dismiss()
                        showSavedMeetingNotes()
                    }
                })
                list.addView(android.view.View(this).apply {
                    setBackgroundColor(0x3344AADD)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 1
                    ).apply { topMargin = 12; bottomMargin = 12 }
                })
            }
        }
        notesDialog = android.app.AlertDialog.Builder(this)
            .setTitle("Saved Meeting Summaries")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create()
        notesDialog.show()
    }

    private fun handleMoreOption(option: String) {
        when (option) {
            "WAKE_WORD" -> showScreen("HOME")
            "WAKE_WORD_SETTINGS" -> startActivity(Intent(this, WakeWordSettingsActivity::class.java))
            "HOME_ARC" -> {
                if (orbOverlay.canShow()) showToast("Home-screen Arc चालू है। Nexula बोलते ही आर्क आएगा।")
                else showOverlayPermissionDialog()
            }

            "VOICE_SETTINGS" -> showVoiceSettings()
            "VOICE_TRAINING" -> startActivity(Intent(this, VoiceTrainingActivity::class.java))
            "AVATAR_SETTINGS" -> showAvatarSettings()
            "SOUND_SETTINGS" -> {
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
                } catch (_: Exception) {
                    showToast("Android Sound Settings उपलब्ध नहीं हैं।")
                }
            }

            "PROVIDER_STATUS" -> {
                showToast("Provider status के लिए Nexola Worker का /status endpoint उपलब्ध है।")
                openProviderStatus()
            }

            "RIYA_CHECK_INS" -> showRiyaCheckInSettings()
            "HELP_SUPPORT" -> {
                showScreen("CHAT")
                chatView?.setDraftMessage(
                    "Nexula, mujhe Help & Support chahiye. Meri pehle se available conversation, saved memory aur project context ko pehle dekho. Jo naam ya details pehle se pata hain, unhe dobara mat poochho. Seedha meri problem samjho, mere liye sahi agla step batao, aur sirf tab ek chhota sawal poochho jab koi zaroori detail sach mein missing ho."
                )
            }
            "LISTEN_MANUAL" -> speakText(
                "Nexula user manual. Home par aapko assistant ka main dashboard milta hai. Chat mein aap type karke sawal pooch sakte hain. Voice screen par microphone se live baat kar sakte hain. Wake Word settings mein background listening ko apni marzi se on ya off karein; Wake Word default se off rehta hai. Vision se image ka analysis aur image creation ke tools khol sakte hain. Tools aur More mein phone tools, voice settings, memory, privacy aur permissions milte hain. Business option se Friday Business Manager khulta hai, jahan SANDAR COLLECTION ke products aur orders dekhe ja sakte hain. Business ke live data ke liye secure Worker setup aur owner login zaroori hai. Help and Support mein apni dikkat batayein. Nexula ko pehle se available context ka use karna chahiye aur wahi naam ya jaankari baar baar nahi poochhni chahiye. Agar koi zaroori jaankari nahi hai, to sirf ek seedha sawal poochha jayega. Dhanyavaad, Sir."
            )
            "CHAT_HISTORY" -> showChatHistory()
            "MEMORY_SETTINGS" -> showMemorySettings()

            "APP_PERMISSIONS" -> {
                phoneControl.openAppSettings()
            }

            "PRIVACY" -> {
                showToast("Wake Word OFF रखने पर background microphone listening बंद रहती है।")
            }

            "ABOUT" -> {
                android.app.AlertDialog.Builder(this)
                    .setTitle("NEXULA")
                    .setMessage(
                        "Nexula Personal AI Assistant\n" +
                        "JARVIS-inspired Android assistant."
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }

            else -> showToast("यह विकल्प अभी उपलब्ध नहीं है।")
        }
    }

    private fun showRiyaCheckInSettings() {
        val enabled = RiyaCheckInScheduler.isEnabled(this)
        AlertDialog.Builder(this)
            .setTitle("RIYA gentle check-ins")
            .setMessage(
                if (enabled) "RIYA के daily check-in notifications चालू हैं। इन्हें बंद करना चाहते हैं?"
                else "RIYA कभी-कभी एक शांत notification भेजकर आपका हाल पूछेगी। यह केवल notification है—microphone, orb या background AI नहीं चलेगा।"
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton(if (enabled) "बंद करें" else "अनुमति दें") { _, _ ->
                if (enabled) {
                    RiyaCheckInScheduler.disable(this)
                    showToast("RIYA check-ins बंद कर दिए गए।")
                } else if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_RIYA_NOTIFICATIONS)
                } else {
                    RiyaCheckInScheduler.enable(this)
                    showToast("RIYA check-ins चालू हैं।")
                }
            }
            .show()
    }

    private fun showChatHistory() {
        val history = smartCore.getHistory()
        val body = if (history.isEmpty()) {
            "अभी कोई saved conversation नहीं है।"
        } else {
            history.takeLast(30).joinToString("\n\n") { (role, content) ->
                (if (role == "user") selectedAvatar().address else selectedAvatar().displayName) + ": " + content
            }
        }
        AlertDialog.Builder(this)
            .setTitle("Chat History")
            .setMessage(body)
            .setNeutralButton("Clear history") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Clear chat history?")
                    .setMessage("यह इस फोन में सेव की गई बातचीत मिटा देगा।")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        smartCore.clearHistory()
                        chatView?.clearMessages()
                        chatView?.addMessage(selectedAvatar().displayName, if (selectedAvatar() == ai.nexola.jarvis.Avatar.NEXULA) "Welcome Sir, Nexula is online." else selectedAvatar().bootLine, false)
                        showToast("Chat history साफ कर दी गई।")
                    }
                    .show()
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showMemorySettings() {
        val memories = smartCore.getMemories()
        val body = if (memories.isEmpty()) {
            "अभी कोई saved memory नहीं है। Chat में 'याद रखना कि ...' कहकर कोई बात सेव करें।"
        } else {
            memories.mapIndexed { index, value -> "${index + 1}. $value" }.joinToString("\n")
        }
        AlertDialog.Builder(this)
            .setTitle("Nexula Local Memory")
            .setMessage(body)
            .setNeutralButton("Clear memory") { _, _ ->
                AlertDialog.Builder(this)
                    .setMessage("क्या आप इस डिवाइस की सभी saved memories मिटाना चाहते हैं?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        smartCore.clearMemories()
                        showToast("Saved memory साफ कर दी गई।")
                    }
                    .show()
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showDeviceHabitSummary() {
        val summary = ai.nexola.jarvis.DeviceHabitProfile.buildLocalSummary(this)
        AlertDialog.Builder(this)
            .setTitle("Device Avatar — पिछले 7 दिन")
            .setMessage(summary)
            .setPositiveButton("ठीक है", null)
            .show()
    }

    private fun showAvatarSettings() {
        // Keep all five speaking characters selectable; DEVICE remains a utility profile.
        val avatars = ai.nexola.jarvis.Avatar.values()
        val labels = avatars.map { avatar ->
            val label = when (avatar) {
                ai.nexola.jarvis.Avatar.JARVIS -> "JARVIS — शांत, प्रोफेशनल, नीला"
                ai.nexola.jarvis.Avatar.NEXULA -> "NEXULA — मुख्य AI, नीला-बैंगनी"
                ai.nexola.jarvis.Avatar.FRIDAY -> "FRIDAY — खुशमिज़ाज, तेज़, नारंगी"
                ai.nexola.jarvis.Avatar.ULTRON -> "ULTRON — गंभीर, व्यंग्यात्मक, लाल"
                ai.nexola.jarvis.Avatar.DEVICE -> "DEVICE — फोन की आदतों के अनुसार सीखने वाला"
                ai.nexola.jarvis.Avatar.RIYA -> "RIYA — स्नेही, गर्मजोशी वाला साथी"
            }
            SpannableString("$label\n${avatar.roleTitle}").apply {
                setSpan(RelativeSizeSpan(0.78f), label.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }.toTypedArray()
        val current = avatars.indexOf(selectedAvatar()).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("अपना Avatar चुनें")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                val selected = avatars[which]
                learnPendingAliasForAvatar(selected)
                prefs.edit().putString("selected_avatar", selected.name).apply()
                ai.nexola.jarvis.OrbStateHolder.setAvatar(selected)
                dialog.dismiss()
                if (selected == ai.nexola.jarvis.Avatar.DEVICE &&
                    !ai.nexola.jarvis.DeviceHabitProfile.hasAccess(this)
                ) {
                    AlertDialog.Builder(this)
                        .setTitle("Device Avatar — Usage Access")
                        .setMessage("फोन के पिछले 7 दिनों के app-usage समय से एक स्थानीय Device Profile बनाएं? केवल ऐप का नाम और उपयोग का समय पढ़ा जाएगा। Messages, calls, typing और screen content नहीं पढ़े जाएंगे। कोई usage report AI server पर नहीं भेजी जाएगी। अनुमति वैकल्पिक है।")
                        .setNegativeButton("अभी नहीं", null)
                        .setPositiveButton("Settings खोलें") { _, _ ->
                            prefs.edit().putBoolean("device_profile_pending", true).apply()
                            try { startActivity(ai.nexola.jarvis.DeviceHabitProfile.accessSettingsIntent()) }
                            catch (_: Exception) { showToast("Usage Access settings नहीं खुल सकीं।") }
                        }
                        .show()
                } else {
                    showToast("${selected.displayName} Avatar सक्रिय है।")
                    if (selected == ai.nexola.jarvis.Avatar.DEVICE) showDeviceHabitSummary()
                }
            }
            .setNegativeButton("बंद करें", null)
            .show()
    }

    private fun loadLearnedAliases() {
        val saved = prefs.getString("learned_voice_aliases", null) ?: return
        try {
            val root = JSONObject(saved)
            val values = linkedMapOf<ai.nexola.jarvis.Avatar, List<String>>()
            val iterator = root.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                val avatar = runCatching { ai.nexola.jarvis.Avatar.valueOf(key) }.getOrNull() ?: continue
                val array = root.optJSONArray(key) ?: continue
                values[avatar] = (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
            }
            ai.nexola.jarvis.VoiceIntentRouter.setLearnedAliases(values)
        } catch (_: Exception) {
            ai.nexola.jarvis.VoiceIntentRouter.setLearnedAliases(emptyMap())
        }
    }

    private fun saveLearnedAliases() {
        val root = JSONObject()
        ai.nexola.jarvis.VoiceIntentRouter.learnedAliases().forEach { (avatar, aliases) ->
            root.put(avatar.name, JSONArray(aliases))
        }
        prefs.edit().putString("learned_voice_aliases", root.toString()).apply()
    }

    private fun learnPendingAliasForAvatar(avatar: ai.nexola.jarvis.Avatar) {
        val candidate = pendingAliasCandidate ?: return
        val age = SystemClock.elapsedRealtime() - pendingAliasCandidateAt
        pendingAliasCandidate = null
        if (age !in 0..10_000L || avatar == ai.nexola.jarvis.Avatar.DEVICE) return
        if (ai.nexola.jarvis.VoiceIntentRouter.addLearnedAlias(avatar, candidate)) {
            saveLearnedAliases()
            showToast("सीखा हुआ नाम " + candidate + " → " + avatar.displayName)
        }
    }

    private fun showLearnedNames() {
        val entries = ai.nexola.jarvis.VoiceIntentRouter.learnedAliases()
            .filterKeys { it != ai.nexola.jarvis.Avatar.DEVICE }
            .flatMap { (avatar, aliases) -> aliases.map { Triple(avatar, it, avatar.displayName + ": " + it) } }
        if (entries.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Learned names")
                .setMessage("अभी कोई नाम नहीं सीखा गया है। तीन शब्दों तक का छोटा voice utterance बोलें और 10 सेकंड के भीतर character चुनें।")
                .setPositiveButton("Close", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Learned names — हटाने के लिए चुनें")
            .setItems(entries.map { it.third }.toTypedArray()) { _, index ->
                val (avatar, alias) = entries[index]
                AlertDialog.Builder(this).setMessage("क्या '" + alias + "' को हटाना है?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete") { _, _ ->
                        ai.nexola.jarvis.VoiceIntentRouter.removeLearnedAlias(avatar, alias)
                        saveLearnedAliases()
                        showLearnedNames()
                    }.show()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showVoiceSettings() {
        val selected = selectedAvatar()
        val voiceName = "Voice Studio saved assignment"
        val assignments = listOf(
            "JARVIS  →  Voice Studio assignment",
            "FRIDAY  →  Voice Studio assignment",
            "ULTRON  →  Voice Studio assignment",
            "NEXULA  →  Voice Studio assignment",
            "RIYA  →  Voice Studio assignment",
            "DEVICE  →  NEXULA / same Voice Studio assignment"
        ).joinToString("\n")

        val options = arrayOf(
            "Speech language",
            "Microphone test",
            "Use headset mic: " + if (prefs.getBoolean("use_headset_mic", false)) "ON" else "OFF",
            "Learned names"
        )
        AlertDialog.Builder(this)
            .setTitle("Voice Settings — Locked Avatar Voices")
            .setMessage(
                "Active avatar: " + selected.displayName + "\n" +
                    "Assigned voice: " + voiceName + "\n\n" +
                    "Every avatar uses only its own saved Voice Studio voice ID.\n" +
                    "DEVICE uses the NEXULA assignment.\n" +
                    "No stock/prebuilt voice, random voice, pitch/speed substitution, or Android system TTS fallback is allowed.\n\n" +
                    "Voice assignments:\n" + assignments + "\n\n" +
                    "Last STT result: " + (prefs.getString("last_stt_result", "Not yet tested") ?: "Not yet tested") + "\n\n" +
                    "Speaking style remains controlled by each avatar's existing persona profile."
            )
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showSpeechLanguageSetting()
                    1 -> showMicTestDialog()
                    2 -> {
                        val enabled = !prefs.getBoolean("use_headset_mic", false)
                        prefs.edit().putBoolean("use_headset_mic", enabled).apply()
                        showToast(if (enabled) "Headset mic enabled" else "Phone microphone preferred")
                    }
                    3 -> showLearnedNames()
                }
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showSpeechLanguageSetting() {
        val options = arrayOf("Hindi + English", "English only")
        val current = if (ai.nexola.jarvis.SttLanguagePreference.normalize(prefs.getString("stt_language", ai.nexola.jarvis.SttLanguagePreference.DEFAULT)) == "en") 1 else 0
        AlertDialog.Builder(this)
            .setTitle("Speech recognition language")
            .setSingleChoiceItems(options, current) { dialog, which ->
                prefs.edit().putString("stt_language", if (which == 1) "en" else "hi").apply()
                dialog.dismiss()
                showToast(if (which == 1) "English only चुना गया" else "Hindi + English चुना गया")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openProviderStatus() {
        thread {
            val result = try {
                val conn = URL("$api/status")
                    .openConnection() as HttpURLConnection

                try {
                    conn.connectTimeout = 10000
                    conn.readTimeout = 15000
                    conn.inputStream.bufferedReader().use {
                        it.readText()
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                "Status unavailable: ${e.message}"
            }

            runOnUiThread {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Nexula Provider Status")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    // VISION / IMAGE PICKER

    private fun chooseDocument() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, REQUEST_FILE)
        } catch (_: Exception) {
            showToast("File picker उपलब्ध नहीं है।")
        }
    }

    private fun analyzeDocument(uri: Uri) {
        thread {
            try {
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else "document"
                } ?: "document"
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("File पढ़ी नहीं जा सकी।")
                val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val textFile = mime.startsWith("text/") ||
                    extension in setOf("txt", "md", "csv", "json", "xml", "log", "html")
                if (textFile) {
                    if (bytes.size > 1_000_000) throw IllegalStateException("Text file 1 MB से बड़ी है। छोटी file चुनें।")
                    val content = String(bytes, Charsets.UTF_8).take(60000)
                    runOnUiThread {
                        sendMessage("${selectedAvatar().address}, इस document का विश्लेषण करें: $name\n\nDOCUMENT CONTENT:\n$content", allowLocalCommands = false)
                    }
                } else if (mime == "application/pdf" || extension == "pdf") {
                    if (bytes.size > 5_000_000) throw IllegalStateException("PDF 5 MB से बड़ी है। छोटी PDF चुनें।")
                    uploadPdfForAnalysis(name, bytes)
                } else {
                    throw IllegalArgumentException("अभी PDF और text/CSV/JSON/Markdown files supported हैं। DOCX/XLSX के लिए document parser जोड़ना बाकी है।")
                }
            } catch (error: Exception) {
                runOnUiThread { showToast("File analysis: " + (error.message ?: "Unknown error")) }
            }
        }
    }

    private fun uploadPdfForAnalysis(fileName: String, bytes: ByteArray) {
        if (isSending) {
            runOnUiThread { showToast("Nexula अभी एक request पूरी कर रही है।") }
            return
        }
        isSending = true
        runOnUiThread {
            chatView?.addMessage("You", "Analyze attached PDF: $fileName", true)
            chatView?.showThinking(true)
            chatView?.setInputEnabled(false)
            homeView?.setHudState(JarvisHUD.State.THINKING)
        }
        val answer = try {
            val payload = JSONObject()
                .put("fileBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                .put("mimeType", "application/pdf")
                .put("fileName", fileName)
                .put("question", "Summarize this PDF, identify its main points, important facts, dates, and action items. Answer in the user's language.")
            val conn = URL("$api/document").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 90000
                conn.doOutput = true
                conn.setRequestProperty("Origin", origin)
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: "Empty response"
                val json = try { JSONObject(body) } catch (_: Exception) { null }
                if (code !in 200..299) {
                    if (code == 404) "PDF analysis backend अभी Worker पर उपलब्ध नहीं है। Cloudflare Worker में /document route जोड़ना आवश्यक है।"
                    else "PDF analysis API error (HTTP $code): " + (json?.optString("error") ?: body.take(300))
                } else {
                    json?.optString("reply")?.takeIf { it.isNotBlank() }
                        ?: json?.optString("response")?.takeIf { it.isNotBlank() }
                        ?: "Document service ने खाली जवाब दिया।"
                }
            } finally {
                conn.disconnect()
            }
        } catch (error: Exception) {
            "PDF analysis असफल: " + (error.message ?: "Unknown error")
        }
        runOnUiThread {
            isSending = false
            chatView?.showThinking(false)
            chatView?.setInputEnabled(true)
            homeView?.setHudState(JarvisHUD.State.IDLE)
            chatView?.addMessage(selectedAvatar().displayName, answer, false)
            smartCore.saveTurn("Analyze attached PDF: $fileName", answer)
            speakText(answer)
        }
    }

    private fun chooseImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, REQUEST_IMAGE)
        } catch (_: Exception) {
            showToast("Image picker उपलब्ध नहीं है।")
        }
    }

    private fun openCamera() {
        try {
            startActivityForResult(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                REQUEST_CAMERA
            )
        } catch (_: Exception) {
            showToast("Camera उपलब्ध नहीं है।")
        }
    }

    private fun analyzeImage(imageUri: Uri, question: String) {
        visionView?.setAnalysisEnabled(false)
        visionView?.setAnalysisResult("${selectedAvatar().address}, image को सुरक्षित रूप से तैयार करके AI Vision को भेज रहा हूँ...")
        thread {
            val answer = try {
                val source = contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Image file पढ़ी नहीं जा सकी।")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) sample *= 2
                val bitmap = BitmapFactory.decodeByteArray(source, 0, source.size,
                    BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: throw IllegalStateException("Image decode नहीं हो सकी।")
                val resized = if (bitmap.width > 1400 || bitmap.height > 1400) {
                    val scale = minOf(1400f / bitmap.width, 1400f / bitmap.height)
                    Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
                } else bitmap
                val output = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, 82, output)
                if (resized !== bitmap) resized.recycle()
                bitmap.recycle()
                val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                val payload = JSONObject()
                    .put("imageBase64", encoded)
                    .put("mimeType", "image/jpeg")
                    .put("question", question.ifBlank { "Describe this image in detail. Read visible text and identify important objects." })
                val conn = URL("$api/vision").openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 20000
                    conn.readTimeout = 90000
                    conn.doOutput = true
                    conn.setRequestProperty("Origin", origin)
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() } ?: "Empty response"
                    val json = try { JSONObject(body) } catch (_: Exception) { null }
                    if (code !in 200..299) {
                        if (code == 404) "Vision backend अभी Worker पर उपलब्ध नहीं है। Cloudflare Worker में /vision route जोड़ना आवश्यक है।"
                        else "Vision API error (HTTP $code): " + (json?.optString("error") ?: body.take(300))
                    } else {
                        json?.optString("reply")?.takeIf { it.isNotBlank() }
                            ?: json?.optString("response")?.takeIf { it.isNotBlank() }
                            ?: "Vision service ने खाली जवाब दिया।"
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                "Image analysis असफल: " + (e.message ?: "Unknown error")
            }
            runOnUiThread {
                visionView?.setAnalysisResult(answer)
                visionView?.setAnalysisEnabled(true)
            }
        }
    }

    private fun createCreativeImage(imageUri: Uri?, prompt: String, edit: Boolean) {
        if (isSending) {
            showToast("Nexula अभी एक request पूरी कर रही है।")
            return
        }
        isSending = true
        visionView?.setCreativeEnabled(false)
        visionView?.setAnalysisResult(if (edit) "फोटो edit हो रही है..." else "नई AI तस्वीर बनाई जा रही है...")
        thread {
            val response = try {
                var encodedImage: String? = null
                if (edit) {
                    val uri = imageUri ?: throw IllegalArgumentException("Edit के लिए फोटो चुनना जरूरी है।")
                    val source = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Selected photo पढ़ी नहीं जा सकी।")
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("यह valid image नहीं है।")
                    var sample = 1
                    while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) sample *= 2
                    val bitmap = BitmapFactory.decodeByteArray(source, 0, source.size,
                        BitmapFactory.Options().apply { inSampleSize = sample })
                        ?: throw IllegalStateException("Photo decode नहीं हो सकी।")
                    val output = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)
                    bitmap.recycle()
                    encodedImage = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                }
                val payload = JSONObject()
                    .put("mode", if (edit) "edit" else "generate")
                    .put("prompt", prompt.take(2000))
                if (encodedImage != null) {
                    payload.put("imageBase64", encodedImage)
                    payload.put("mimeType", "image/jpeg")
                }
                val conn = URL("$api/creative").openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 20000
                    conn.readTimeout = 120000
                    conn.doOutput = true
                    conn.setRequestProperty("Origin", origin)
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() } ?: "Empty response"
                    val json = try { JSONObject(body) } catch (_: Exception) { null }
                    if (code !in 200..299) {
                        val error = json?.optString("error")?.takeIf { it.isNotBlank() } ?: body.take(260)
                        throw IllegalStateException("Creative API HTTP $code: $error")
                    }
                    val artifact = json?.optJSONArray("artifacts")?.optJSONObject(0)
                    val image = json?.optString("imageBase64")?.takeIf { it.isNotBlank() }
                        ?: artifact?.optString("base64")?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("NVIDIA ने कोई image वापस नहीं की।")
                    val model = json?.optString("model")?.takeIf { it.isNotBlank() } ?: "NVIDIA Image"
                    Pair(image, model)
                } finally {
                    conn.disconnect()
                }
            } catch (error: Exception) {
                null to (error.message ?: "Unknown creative error")
            }
            runOnUiThread {
                isSending = false
                visionView?.setCreativeEnabled(true)
                val image = response.first
                if (image != null) {
                    visionView?.setGeneratedImage(image)
                    visionView?.setAnalysisResult("तस्वीर तैयार है। Model: ${response.second}")
                } else {
                    visionView?.setAnalysisResult("Creative Studio error: ${response.second}")
                }
            }
        }
    }

    private fun saveCreativeImage(base64: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            showToast("Gallery में सुरक्षित save के लिए Android 10 या नया version चाहिए।")
            return
        }
        thread {
            val result = try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Nexula_Creative_${System.currentTimeMillis()}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NexulaAI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gallery destination नहीं बना।")
                try {
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Image save नहीं हो सकी।")
                    val complete = android.content.ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    contentResolver.update(uri, complete, null, null)
                    "फोटो Gallery → Pictures/NexulaAI में save हो गई।"
                } catch (error: Exception) {
                    contentResolver.delete(uri, null, null)
                    throw error
                }
            } catch (error: Exception) {
                "Gallery save असफल: ${error.message ?: "Unknown error"}"
            }
            runOnUiThread { showToast(result) }
        }
    }

    // PERMISSIONS

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == REQUEST_NOTIFICATIONS) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                setWakeWord(true)
            } else {
                wakeEnabled = false
                prefs.edit().putBoolean("wake_enabled", false).apply()
                homeView?.setWakeWordEnabled(false)
                showToast("Wake Word के लिए persistent notification permission आवश्यक है।")
            }
            return
        }

        if (requestCode == REQUEST_RIYA_NOTIFICATIONS) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                RiyaCheckInScheduler.enable(this)
                showToast("RIYA check-ins चालू हैं।")
            } else {
                showToast("Notification अनुमति नहीं मिली; RIYA check-ins चालू नहीं हुए।")
            }
            return
        }

        if (requestCode == REQUEST_MEETING_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) ensureMeetingNotesPermissions()
            else {
                meetingNotesStartApproved = false
                showToast("Microphone permission नहीं मिली; Meeting Notes शुरू नहीं हुई।")
            }
            return
        }
        if (requestCode == REQUEST_MEETING_NOTIFICATIONS) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) ensureMeetingNotesPermissions()
            else {
                meetingNotesStartApproved = false
                showToast("Recording notification permission जरूरी है; Meeting Notes शुरू नहीं हुई।")
            }
            return
        }

        if (smartLifeTools.onPermissionResult(requestCode, grantResults)) return

        if (requestCode == 703) {
            deviceActions.onCameraPermissionResult(
                grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            )
            return
        }

        if (requestCode == REQUEST_AUDIO) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED

            if (granted) {
                if (wakeEnabled) {
                    setWakeWord(true)
                } else {
                    startSpeech()
                }
            } else {
                wakeEnabled = false
                prefs.edit().putBoolean("wake_enabled", false).apply()
                homeView?.setWakeWordEnabled(false)
                showToast("Microphone permission जरूरी है।")
            }
        }
    }

    // UTILITIES AND CLEANUP

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        shakeDetector.stop()
        WakeWordService.uiAttached = false
        voiceSession = false
        listenAfterSpeech = false

        if (receiverRegistered) {
            try {
                unregisterReceiver(wakeReceiver)
            } catch (_: Exception) {
            }
        }

        humanVoice?.shutdown()
        humanVoice = null
        speechHandler.removeCallbacksAndMessages(null)
        stopSpeechCapture()

        if (wakeEnabled) {
            wakeConversation = false
            resumeWakeAfterSpeech = false
            WakeWordService.resume(this)
        }

        super.onDestroy()
    }
}
