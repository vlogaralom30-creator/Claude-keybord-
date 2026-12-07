package com.banglakeys.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import com.banglakeys.app.robot.EmoBrainHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * EMO JARVIS Bilingual Voice Companion Service:
 * - Natural continuous conversation with smooth pause handling and session memory.
 * - Real-time Barge-In interruption (hardware AEC/NS VAD + touch triggers) during TTS or tasks.
 * - AudioFocus, phone call protection, and Bluetooth/headset route awareness via [JarvisAudioSessionManager].
 * - Multi-step Android automation with prepare-before-confirm safety & post-action verification.
 */
class AssistantListenerService : Service() {

    enum class JarvisSessionState {
        IDLE,
        LISTENING,
        PROCESSING,
        THINKING,
        SPEAKING,
        EXECUTING_TASK,
        INTERRUPTED,
        ERROR
    }

    companion object {
        const val ACTION_STOP = "com.banglakeys.app.ASSISTANT_STOP"
        const val ACTION_TRIGGER_PTT = "com.banglakeys.app.ASSISTANT_TRIGGER_PTT"
        const val ACTION_REFRESH_CONFIG = "com.banglakeys.app.ASSISTANT_REFRESH_CONFIG"
        private const val CHANNEL_ID = "assistant_listen"
        private const val NOTIF_ID = 4201
        private const val EXTRA_SUPPORTED_LANGUAGES = "android.speech.extra.SUPPORTED_LANGUAGES"
        private const val CONVERSATION_AWAKE_WINDOW_MS = 35_000L

        @Volatile
        var running: Boolean = false
            private set

        @Volatile
        var currentSessionState: JarvisSessionState = JarvisSessionState.IDLE
            private set

        private var instance: AssistantListenerService? = null

        fun start(ctx: Context) {
            if (!AssistantSetup.hasMic(ctx)) {
                Toast.makeText(
                    ctx,
                    AppLocale.pick(ctx, "Grant Microphone permission", "মাইক্রোফোন permission দিন"),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            val i = Intent(ctx, AssistantListenerService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, AssistantListenerService::class.java))
        }

        fun triggerPtt(ctx: Context) {
            if (!AssistantSetup.hasMic(ctx)) {
                Toast.makeText(
                    ctx,
                    AppLocale.pick(ctx, "Grant Microphone permission", "মাইক্রোফোন permission দিন"),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            val i = Intent(ctx, AssistantListenerService::class.java).setAction(ACTION_TRIGGER_PTT)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun notifyConfigChanged(ctx: Context) {
            if (!running) return
            val i = Intent(ctx, AssistantListenerService::class.java).setAction(ACTION_REFRESH_CONFIG)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun setPaused(paused: Boolean) {
            instance?.pauseInternal(paused)
        }
    }

    /**
     * Pure, unit-testable voice loop policy that prevents 1-second mic flicker on silence
     * timeouts and recycles the SpeechRecognizer only on fatal hardware/binder errors.
     */
    internal object VoiceLoopPolicy {
        const val MAX_SILENT_FOLLOWUP_MISSES = 2
        const val CONTINUOUS_SILENCE_BASE_DELAY_MS = 950L
        const val CONTINUOUS_SILENCE_STEP_MS = 450L
        const val CONTINUOUS_SILENCE_MAX_DELAY_MS = 2300L
        const val FOLLOWUP_SILENCE_DELAY_MS = 1100L
        private const val ERROR_SERVER_DISCONNECTED_COMPAT = 11

        data class ErrorDecision(
            val shouldRetry: Boolean,
            val retryDelayMs: Long,
            val shouldDestroyRecognizer: Boolean,
            val exitToIdle: Boolean,
            val showErrorCard: Boolean,
            val nextSilentTimeoutStreak: Int,
            val nextErrorStreak: Int
        )

        fun isSilenceTimeout(error: Int): Boolean =
            error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

        fun isFatalRecognizerError(error: Int): Boolean =
            error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_AUDIO ||
                error == ERROR_SERVER_DISCONNECTED_COMPAT ||
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS

        fun evaluateError(
            error: Int,
            isContinuousMode: Boolean,
            wasPttSession: Boolean,
            inAwakeWindow: Boolean,
            currentSilentStreak: Int,
            currentErrorStreak: Int
        ): ErrorDecision {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                return ErrorDecision(
                    shouldRetry = false,
                    retryDelayMs = 0L,
                    shouldDestroyRecognizer = true,
                    exitToIdle = true,
                    showErrorCard = false,
                    nextSilentTimeoutStreak = 0,
                    nextErrorStreak = currentErrorStreak + 1
                )
            }

            if (isSilenceTimeout(error)) {
                val nextSilent = currentSilentStreak + 1
                if (!isContinuousMode) {
                    val stayOpen = inAwakeWindow && nextSilent < MAX_SILENT_FOLLOWUP_MISSES
                    return ErrorDecision(
                        shouldRetry = stayOpen,
                        retryDelayMs = if (stayOpen) FOLLOWUP_SILENCE_DELAY_MS else 0L,
                        shouldDestroyRecognizer = false,
                        exitToIdle = !stayOpen,
                        showErrorCard = false,
                        nextSilentTimeoutStreak = if (stayOpen) nextSilent else 0,
                        nextErrorStreak = 0
                    )
                }
                val extra = ((nextSilent - 1).coerceIn(0, 3)) * CONTINUOUS_SILENCE_STEP_MS
                val delay = (CONTINUOUS_SILENCE_BASE_DELAY_MS + extra)
                    .coerceAtMost(CONTINUOUS_SILENCE_MAX_DELAY_MS)
                return ErrorDecision(
                    shouldRetry = true,
                    retryDelayMs = delay,
                    shouldDestroyRecognizer = false,
                    exitToIdle = false,
                    showErrorCard = false,
                    nextSilentTimeoutStreak = nextSilent,
                    nextErrorStreak = 0
                )
            }

            val nextErrors = (currentErrorStreak + 1).coerceAtMost(6)
            val fatal = isFatalRecognizerError(error)

            if (wasPttSession && !isContinuousMode && nextErrors > 1) {
                return ErrorDecision(
                    shouldRetry = false,
                    retryDelayMs = 0L,
                    shouldDestroyRecognizer = fatal,
                    exitToIdle = true,
                    showErrorCard = true,
                    nextSilentTimeoutStreak = 0,
                    nextErrorStreak = nextErrors
                )
            }

            val delay = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1100L * nextErrors.coerceAtMost(3)
                SpeechRecognizer.ERROR_AUDIO -> 950L * nextErrors.coerceAtMost(3)
                SpeechRecognizer.ERROR_CLIENT -> 850L * nextErrors.coerceAtMost(3)
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> 2400L
                else -> 800L * nextErrors.coerceAtMost(3)
            }
            return ErrorDecision(
                shouldRetry = true,
                retryDelayMs = delay,
                shouldDestroyRecognizer = fatal,
                exitToIdle = false,
                showErrorCard = false,
                nextSilentTimeoutStreak = currentSilentStreak,
                nextErrorStreak = nextErrors
            )
        }
    }

    /**
     * Suppresses Android's SpeechRecognizer start/stop chime silently without touching STREAM_MUSIC.
     */
    private inner class SilentAudioSuppressor {
        private val audioManager by lazy {
            getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }
        private var suppressed = false
        private var savedNotifVol = -1
        private var savedSystemVol = -1
        private val autoRestore = Runnable { restore() }

        fun muteBeepStreamsBriefly() {
            val am = audioManager ?: return
            if (suppressed) return
            suppressed = true
            try {
                savedNotifVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
                savedSystemVol = am.getStreamVolume(AudioManager.STREAM_SYSTEM)
                if (savedNotifVol > 0) {
                    am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
                }
                if (savedSystemVol > 0) {
                    am.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
            handler.removeCallbacks(autoRestore)
            handler.postDelayed(autoRestore, 1100L)
        }

        fun restore() {
            handler.removeCallbacks(autoRestore)
            if (!suppressed) return
            suppressed = false
            val am = audioManager ?: return
            try {
                if (savedNotifVol >= 0) {
                    am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, savedNotifVol, 0)
                }
                if (savedSystemVol >= 0) {
                    am.setStreamVolume(AudioManager.STREAM_SYSTEM, savedSystemVol, 0)
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            } finally {
                savedNotifVol = -1
                savedSystemVol = -1
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val silentAudio by lazy { SilentAudioSuppressor() }

    private var recognizer: SpeechRecognizer? = null
    private lateinit var executor: CommandExecutor
    private lateinit var overlay: CommandOverlayManager
    private lateinit var audioSession: JarvisAudioSessionManager
    private lateinit var ttsResponder: JarvisVoiceResponder

    private var awakeUntil = 0L
    private var paused = false
    private var pausedByFocusLoss = false
    private var pttSessionActive = false
    private var geminiInFlight = false
    private var pendingCommand: Command? = null
    private var pendingSummary: String = ""
    private var pendingRemainingSteps: List<TaskPlanner.TaskStep>? = null
    private var activeFlowJob: Job? = null
    private var errorStreak = 0
    private var silentTimeoutStreak = 0
    private var recognizerListening = false
    private var bargeInStopPending = false
    private var bilingualFlip = false
    private var lastRmsRenderMs = 0L
    private var currentHeardSnippet: String = ""

    private val restart = Runnable { listenOnce() }

    private val audioCallbacks = object : JarvisAudioSessionManager.Callbacks {
        override fun onAudioFocusLost(isTransient: Boolean, canDuck: Boolean) {
            if (!running) return
            if (!canDuck) {
                if (::ttsResponder.isInitialized && ttsResponder.isSpeaking.value) {
                    val interrupted = ttsResponder.bargeInStop()
                    if (interrupted.spokenPortion.isNotBlank()) {
                        JarvisConversationMemory.markLastTurnInterrupted(interrupted.spokenPortion)
                    }
                }
                audioSession.stopBargeInMonitor()
                if (isTransient) {
                    pausedByFocusLoss = true
                    handler.removeCallbacks(restart)
                    destroyRecognizer()
                    setSessionState(JarvisSessionState.IDLE)
                }
            }
        }

        override fun onAudioFocusRegained() {
            if (!running) return
            if (pausedByFocusLoss && !paused) {
                pausedByFocusLoss = false
                if (currentMode() == ListeningMode.CONTINUOUS || pttSessionActive || SystemClock.elapsedRealtime() < awakeUntil) {
                    scheduleNext(450)
                }
            }
        }

        override fun onRouteChanged(route: JarvisAudioSessionManager.AudioRoute) {
            AssistantLog.d("Jarvis audio route -> $route")
        }

        override fun onSpeechBargeInDetected() {
            triggerRealTimeBargeIn()
        }
    }

    private val geminiRotationListener: (GeminiCommandInterpreter.KeyRotationEvent) -> Unit = { event ->
        if (running) {
            val isBn = AppLocale.isBangla(applicationContext)
            val msg = if (isBn) {
                "⚡ ${event.fromLabel} লিমিট শেষ → ${event.toLabel}-এ সুইচ হয়েছে"
            } else {
                "⚡ ${event.fromLabel} quota hit → Switched to ${event.toLabel}"
            }
            toast(msg)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLocale.refresh(this)
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_CONFIG -> {
                if (running) {
                    startAsForeground()
                    applyModeChange()
                } else {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }

        if (!AssistantSetup.hasMic(this) || !startAsForeground()) {
            toast(AppLocale.pick(this, "Grant Microphone permission", "মাইক্রোফোন permission দিন"))
            stopSelf()
            return START_NOT_STICKY
        }

        val firstStart = !running
        if (firstStart) {
            executor = CommandExecutor(applicationContext)
            audioSession = JarvisAudioSessionManager(applicationContext).also {
                it.attach(audioCallbacks)
            }
            ttsResponder = JarvisVoiceResponder(applicationContext, audioSession)
            overlay = CommandOverlayManager(
                ctx = applicationContext,
                onConfirmClick = { confirmPendingCommand() },
                onCancelClick = { cancelPendingCommand() },
                onStopFlowClick = { panicStopAll() },
                onPttTriggerClick = { beginPttListening() },
                onDismissOrSleepClick = { dismissActiveListening() },
                onSuggestionClick = { suggestion ->
                    awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
                    pttSessionActive = false
                    dispatchCommand(
                        suggestion.command,
                        suggestion.sayPhrase,
                        suggestion.label(AppLocale.isBangla(this))
                    )
                },
                onCycleLangClick = { cycleVoiceLanguageMode() },
                onAfkToggleClick = {
                    AfkAutoChatAgent.toggle(applicationContext)
                    renderIdleOverlay()
                },
                onAfkPresetClick = { preset ->
                    AfkAutoChatAgent.selectPreset(applicationContext, preset)
                    if (!geminiInFlight && activeFlowJob?.isActive != true) {
                        renderIdleOverlay()
                    }
                },
                onAfkStopClick = {
                    AfkAutoChatAgent.disarm(applicationContext, showToast = true)
                    renderIdleOverlay()
                },
                onAfkToneCycleClick = {
                    val tones = AfkAutoChatAgent.AfkTone.values()
                    val curIdx = tones.indexOf(AfkAutoChatAgent.state.value.tone).coerceAtLeast(0)
                    AfkAutoChatAgent.selectTone(applicationContext, tones[(curIdx + 1) % tones.size])
                    renderIdleOverlay()
                },
                onAfkMoodCycleClick = {
                    val moods = AutoReplyIntelligence.MoodPreference.values()
                    val curIdx = moods.indexOf(AfkAutoChatAgent.state.value.moodPreference).coerceAtLeast(0)
                    AfkAutoChatAgent.selectMoodPreference(applicationContext, moods[(curIdx + 1) % moods.size])
                    renderIdleOverlay()
                },
                onStopSpeechClick = {
                    if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                    ttsResponder.bargeInStop()
                    setSessionState(JarvisSessionState.IDLE)
                    renderIdleOverlay()
                },
                onContinueListenClick = {
                    triggerRealTimeBargeIn()
                },
                onOpenAccessibilityClick = {
                    openAccessibilitySettings()
                }
            )
            running = true
            instance = this
            AfkAutoChatAgent.loadSavedConfig(applicationContext)
            GeminiCommandInterpreter.addRotationListener(geminiRotationListener)
            serviceScope.launch {
                AfkAutoChatAgent.state.collect {
                    if (running && pendingCommand == null && activeFlowJob?.isActive != true && !geminiInFlight) {
                        val cur = overlay.currentOverlayState()
                        if (cur == null || cur is CommandOverlayManager.OverlayState.Dormant ||
                            (cur is CommandOverlayManager.OverlayState.Listening && cur.partialText.isBlank())
                        ) {
                            renderIdleOverlay()
                        }
                    }
                }
            }
        }

        if (intent?.action == ACTION_TRIGGER_PTT) {
            beginPttListening()
        } else if (firstStart) {
            setSessionState(if (currentMode() == ListeningMode.CONTINUOUS) JarvisSessionState.LISTENING else JarvisSessionState.IDLE)
            renderIdleOverlay()
            if (currentMode() == ListeningMode.CONTINUOUS) {
                listenOnce()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        setSessionState(JarvisSessionState.IDLE)
        GeminiCommandInterpreter.cancelActiveJarvisTurn()
        GeminiCommandInterpreter.removeRotationListener(geminiRotationListener)
        silentAudio.restore()
        EmoBrainHub.onIdleStandby()
        handler.removeCallbacksAndMessages(null)
        activeFlowJob?.cancel()
        serviceScope.cancel()
        destroyRecognizer()
        if (::audioSession.isInitialized) audioSession.detach()
        if (::ttsResponder.isInitialized) ttsResponder.shutdown()
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    private fun destroyRecognizer() {
        recognizerListening = false
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }

    private fun setSessionState(state: JarvisSessionState) {
        if (currentSessionState != state) {
            currentSessionState = state
            if (running) {
                refreshNotificationText()
            }
        }
    }

    private fun needsAccessibilityGuide(message: String): Boolean {
        if (AssistantAccessibilityService.instance != null) return false
        return message.contains("Accessibility", ignoreCase = true) ||
            message.contains("অ্যাক্সেসিবিলিটি") ||
            message.contains("background pop-up", ignoreCase = true) ||
            message.contains("Background Launch", ignoreCase = true)
    }

    private fun openAccessibilitySettings() {
        val i = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(i) }.onFailure {
            toast(
                AppLocale.pick(
                    this,
                    "Open Android Settings → Accessibility → EMO Assistant",
                    "Android Settings → Accessibility → EMO Assistant চালু করুন"
                )
            )
        }
    }

    // ------------------------------------------------------------ real-time barge-in & mode helpers

    /**
     * Real-time interruption entry point: stops TTS & VAD immediately, cancels stale Gemini HTTP
     * calls, records truncated speech progress, preserves active task context, and switches
     * to live microphone listening only after AudioRecord releases hardware cleanly.
     */
    private fun triggerRealTimeBargeIn() {
        if (!running || paused) return
        handler.removeCallbacks(restart)

        val wasTtsSpeaking = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
        val interrupted = if (::ttsResponder.isInitialized) {
            ttsResponder.bargeInStop()
        } else {
            JarvisVoiceResponder.InterruptedSpeechSummary(false, "", "")
        }

        if (geminiInFlight) {
            GeminiCommandInterpreter.cancelActiveJarvisTurn()
            geminiInFlight = false
            EmoKeyboardCoachHub.clearThinking("jarvis")
        }

        if (wasTtsSpeaking) {
            JarvisConversationMemory.markLastTurnInterrupted(interrupted.spokenPortion)
        }

        // Preserve pending confirmation or active background task context so follow-ups know what was happening
        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
        pttSessionActive = true
        silentTimeoutStreak = 0
        errorStreak = 0
        setSessionState(JarvisSessionState.INTERRUPTED)

        if (::overlay.isInitialized && overlay.isOverlayPermittedAndEnabled()) {
            overlay.render(
                CommandOverlayManager.OverlayState.Interrupted(
                    previousReplySnippet = interrupted.spokenPortion.ifBlank { currentHeardSnippet },
                    langMode = currentLangMode()
                )
            )
        }

        EmoBrainHub.onListeningStarted(isPtt = true)
        if (::audioSession.isInitialized) {
            bargeInStopPending = true
            audioSession.stopBargeInMonitorAndThen(timeoutMs = 450L) {
                bargeInStopPending = false
                handler.postDelayed({
                    if (running && !paused) {
                        listenOnce()
                    }
                }, 140L)
            }
        } else {
            handler.postDelayed({
                if (running && !paused) {
                    listenOnce()
                }
            }, 120L)
        }
    }

    private fun currentMode(): ListeningMode = AssistantPrefs.listeningMode(this)

    private fun currentLangMode(): VoiceLangMode = AssistantPrefs.voiceLangMode(this)

    private fun isVoiceSessionActive(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return pttSessionActive || now < awakeUntil || currentMode() == ListeningMode.CONTINUOUS
    }

    private fun cycleVoiceLanguageMode() {
        val next = when (currentLangMode()) {
            VoiceLangMode.AUTO_BILINGUAL -> VoiceLangMode.BANGLA
            VoiceLangMode.BANGLA -> VoiceLangMode.ENGLISH
            VoiceLangMode.ENGLISH -> VoiceLangMode.AUTO_BILINGUAL
        }
        AssistantPrefs.setVoiceLangMode(this, next)
        if (next == VoiceLangMode.BANGLA) AssistantSetup.setBangla(this, true)
        if (next == VoiceLangMode.ENGLISH) AssistantSetup.setBangla(this, false)
        renderIdleOverlay()
        if (currentMode() == ListeningMode.CONTINUOUS || pttSessionActive) {
            destroyRecognizer()
            scheduleNext(180)
        }
    }

    private fun idleOverlayState(): CommandOverlayManager.OverlayState {
        val now = SystemClock.elapsedRealtime()
        val uiBangla = AppLocale.isBangla(this)
        val langMode = currentLangMode()
        return when {
            pttSessionActive -> CommandOverlayManager.OverlayState.Listening("", null, isPtt = true, langMode = langMode)
            currentMode() == ListeningMode.PUSH_TO_TALK && now >= awakeUntil ->
                CommandOverlayManager.OverlayState.Dormant(isBangla = uiBangla)
            now < awakeUntil -> {
                val sec = ((awakeUntil - now) / 1000L).toInt().coerceAtLeast(1)
                CommandOverlayManager.OverlayState.Listening("", sec, isPtt = false, langMode = langMode)
            }
            else -> CommandOverlayManager.OverlayState.Listening("", null, isPtt = false, langMode = langMode)
        }
    }

    private fun renderIdleOverlay() {
        if (!::overlay.isInitialized) return
        overlay.render(idleOverlayState())
    }

    private fun applyModeChange() {
        overlay.refreshPosition()
        if (paused) return
        if (currentMode() == ListeningMode.PUSH_TO_TALK) {
            if (!pttSessionActive && SystemClock.elapsedRealtime() >= awakeUntil) {
                handler.removeCallbacks(restart)
                if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                destroyRecognizer()
                setSessionState(JarvisSessionState.IDLE)
            }
            renderIdleOverlay()
        } else {
            setSessionState(JarvisSessionState.LISTENING)
            renderIdleOverlay()
            if (recognizer == null) scheduleNext(200)
        }
    }

    private fun beginPttListening() {
        if (!running) return
        if (::ttsResponder.isInitialized && ttsResponder.isSpeaking.value) {
            val interrupted = ttsResponder.bargeInStop()
            if (interrupted.spokenPortion.isNotBlank()) {
                JarvisConversationMemory.markLastTurnInterrupted(interrupted.spokenPortion)
            }
        }
        if (geminiInFlight) {
            GeminiCommandInterpreter.cancelActiveJarvisTurn()
            geminiInFlight = false
            EmoKeyboardCoachHub.clearThinking("jarvis")
        }
        AfkAutoChatAgent.onUserTouchOrTyping(applicationContext)
        paused = false
        pausedByFocusLoss = false
        pendingCommand = null
        pendingRemainingSteps = null
        pttSessionActive = true
        silentTimeoutStreak = 0
        errorStreak = 0
        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
        setSessionState(JarvisSessionState.LISTENING)
        EmoBrainHub.onListeningStarted(isPtt = true)
        overlay.render(
            CommandOverlayManager.OverlayState.Listening(
                partialText = "",
                awakeSec = null,
                isPtt = true,
                langMode = currentLangMode()
            )
        )
        handler.removeCallbacks(restart)
        listenOnce()
    }

    private fun dismissActiveListening() {
        if (::audioSession.isInitialized) {
            audioSession.stopBargeInMonitor()
            audioSession.abandonAudioFocus()
        }
        if (::ttsResponder.isInitialized) ttsResponder.stop()
        if (geminiInFlight) {
            GeminiCommandInterpreter.cancelActiveJarvisTurn()
            geminiInFlight = false
            EmoKeyboardCoachHub.clearThinking("jarvis")
        }
        awakeUntil = 0L
        pttSessionActive = false
        pendingCommand = null
        pendingRemainingSteps = null
        EmoBrainHub.onIdleStandby()
        if (currentMode() == ListeningMode.PUSH_TO_TALK) {
            handler.removeCallbacks(restart)
            destroyRecognizer()
            setSessionState(JarvisSessionState.IDLE)
        } else {
            setSessionState(JarvisSessionState.LISTENING)
        }
        renderIdleOverlay()
    }

    // ------------------------------------------------------------ listening

    private fun scheduleNext(delayMs: Long) {
        handler.removeCallbacks(restart)
        if (!running || paused || pausedByFocusLoss) return
        val keepConversationAlive = SystemClock.elapsedRealtime() < awakeUntil
        val shouldContinue =
            currentMode() == ListeningMode.CONTINUOUS ||
                pttSessionActive ||
                pendingCommand != null ||
                keepConversationAlive
        if (!shouldContinue) {
            setSessionState(JarvisSessionState.IDLE)
            renderIdleOverlay()
            return
        }
        handler.postDelayed(restart, delayMs)
    }

    private fun pauseInternal(p: Boolean) {
        paused = p
        if (p) {
            silentAudio.restore()
            if (::audioSession.isInitialized) {
                audioSession.stopBargeInMonitor()
                audioSession.abandonAudioFocus()
            }
            if (::ttsResponder.isInitialized) ttsResponder.stop()
            handler.removeCallbacks(restart)
            destroyRecognizer()
            setSessionState(JarvisSessionState.IDLE)
            if (::overlay.isInitialized) overlay.hide()
        } else if (running) {
            pausedByFocusLoss = false
            renderIdleOverlay()
            if (currentMode() == ListeningMode.CONTINUOUS || pttSessionActive || SystemClock.elapsedRealtime() < awakeUntil) {
                scheduleNext(400)
            }
        }
    }

    private fun buildSpeechIntent(): Intent {
        val langMode = currentLangMode()
        val primaryLang = when (langMode) {
            VoiceLangMode.BANGLA -> "bn-BD"
            VoiceLangMode.ENGLISH -> "en-US"
            VoiceLangMode.AUTO_BILINGUAL -> {
                if (bilingualFlip) "en-US" else "bn-BD"
            }
        }
        val secondaryLang = if (primaryLang == "bn-BD") "en-US" else "bn-BD"

        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLang)
            if (langMode == VoiceLangMode.AUTO_BILINGUAL) {
                putStringArrayListExtra(EXTRA_SUPPORTED_LANGUAGES, arrayListOf(primaryLang, secondaryLang))
            }
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            // Natural pause tolerance without breaking Android SpeechRecognizer bounds
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2800L)
        }
    }

    private fun listenOnce() {
        val ttsSpeaking = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
        if (!running || paused || pausedByFocusLoss || geminiInFlight || ttsSpeaking) return
        if (recognizerListening || bargeInStopPending) return
        if (::audioSession.isInitialized && audioSession.isPhoneCallActive()) {
            scheduleNext(2000L)
            return
        }
        val hasAwakeConversation = SystemClock.elapsedRealtime() < awakeUntil
        if (currentMode() == ListeningMode.PUSH_TO_TALK && !pttSessionActive && pendingCommand == null && !hasAwakeConversation) {
            setSessionState(JarvisSessionState.IDLE)
            renderIdleOverlay()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setSessionState(JarvisSessionState.ERROR)
            toast(AppLocale.pick(this, "Speech recognizer unavailable on this device", "এই ফোনে speech recognizer নেই"))
            stopSelf()
            return
        }

        // Wait synchronously (off main thread) for AudioRecord barge-in VAD to release hardware before binding SpeechRecognizer
        if (::audioSession.isInitialized && audioSession.bargeInMonitoring.value) {
            bargeInStopPending = true
            audioSession.stopBargeInMonitorAndThen(timeoutMs = 450L) {
                bargeInStopPending = false
                handler.postDelayed({ startSpeechRecognizerListeningNow() }, 160L)
            }
            return
        }
        startSpeechRecognizerListeningNow()
    }

    private fun startSpeechRecognizerListeningNow() {
        val ttsSpeaking = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
        if (!running || paused || pausedByFocusLoss || geminiInFlight || ttsSpeaking || recognizerListening) return
        val hasAwakeConversation = SystemClock.elapsedRealtime() < awakeUntil
        if (currentMode() == ListeningMode.PUSH_TO_TALK && !pttSessionActive && pendingCommand == null && !hasAwakeConversation) {
            setSessionState(JarvisSessionState.IDLE)
            renderIdleOverlay()
            return
        }

        val r = recognizer ?: try {
            SpeechRecognizer.createSpeechRecognizer(this).also { created ->
                created.setRecognitionListener(createRecognitionListener())
                recognizer = created
            }
        } catch (e: Exception) {
            AssistantLog.w("createSpeechRecognizer failed", e)
            null
        }
        if (r == null) {
            setSessionState(JarvisSessionState.ERROR)
            errorStreak = (errorStreak + 1).coerceAtMost(6)
            scheduleNext(1000L * errorStreak)
            return
        }

        setSessionState(JarvisSessionState.LISTENING)
        recognizerListening = true
        silentAudio.muteBeepStreamsBriefly()
        try {
            r.startListening(buildSpeechIntent())
        } catch (e: Exception) {
            recognizerListening = false
            silentAudio.restore()
            AssistantLog.w("startListening failed", e)
            destroyRecognizer()
            errorStreak = (errorStreak + 1).coerceAtMost(6)
            scheduleNext(950L * errorStreak)
        }
    }

    private fun createRecognitionListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            handler.postDelayed({ silentAudio.restore() }, 180L)
            if (pendingCommand == null && activeFlowJob?.isActive != true) {
                renderIdleOverlay()
            }
        }

        override fun onBeginningOfSpeech() {
            silentTimeoutStreak = 0
            silentAudio.restore()
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!running || !::audioSession.isInitialized) return
            audioSession.updateLiveRmsDb(rmsdB)
            val now = SystemClock.elapsedRealtime()
            val cur = overlay.currentOverlayState()
            if (cur is CommandOverlayManager.OverlayState.Listening &&
                (cur.isPtt || cur.awakeSec != null) &&
                !cur.isThinking &&
                now - lastRmsRenderMs >= 160L
            ) {
                lastRmsRenderMs = now
                overlay.render(cur.copy(audioLevel = audioSession.audioLevel.value))
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            silentAudio.muteBeepStreamsBriefly()
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            if (pendingCommand != null) return
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (text.isEmpty()) return
            silentTimeoutStreak = 0

            val now = SystemClock.elapsedRealtime()
            val alreadyAwake = pttSessionActive || now < awakeUntil
            val (woke, rest) = SmartCommandResolver.splitWakeSmart(text)
            if (alreadyAwake || woke) {
                awakeUntil = maxOf(awakeUntil, now + CONVERSATION_AWAKE_WINDOW_MS)
                val sec = if (now < awakeUntil) ((awakeUntil - now) / 1000L).toInt().coerceAtLeast(1) else null
                val display = if (woke) {
                    rest.ifEmpty { AppLocale.pick(this@AssistantListenerService, "Listening…", "শুনছি…") }
                } else text
                currentHeardSnippet = display

                val isBn = AppLocale.isBangla(this@AssistantListenerService)
                val liveMatches = LiveCommandSuggester.suggest(display, isBn, maxResults = 3)
                EmoBrainHub.onPartialHeard(display)
                overlay.render(
                    CommandOverlayManager.OverlayState.Listening(
                        partialText = display,
                        awakeSec = sec,
                        isPtt = pttSessionActive,
                        suggestions = liveMatches,
                        langMode = currentLangMode(),
                        audioLevel = if (::audioSession.isInitialized) audioSession.audioLevel.value else 0.35f
                    )
                )
            }
        }

        override fun onError(error: Int) {
            recognizerListening = false
            silentAudio.restore()
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                destroyRecognizer()
                setSessionState(JarvisSessionState.ERROR)
                toast(AppLocale.pick(this@AssistantListenerService, "Grant Microphone permission", "মাইক্রোফোন permission দিন"))
                stopSelf()
                return
            }

            val isContinuous = currentMode() == ListeningMode.CONTINUOUS
            val wasPtt = pttSessionActive
            val inAwakeWindow = SystemClock.elapsedRealtime() < awakeUntil
            val decision = VoiceLoopPolicy.evaluateError(
                error = error,
                isContinuousMode = isContinuous,
                wasPttSession = wasPtt,
                inAwakeWindow = inAwakeWindow,
                currentSilentStreak = silentTimeoutStreak,
                currentErrorStreak = errorStreak
            )
            silentTimeoutStreak = decision.nextSilentTimeoutStreak
            errorStreak = decision.nextErrorStreak

            if (decision.shouldDestroyRecognizer) {
                destroyRecognizer()
            }

            if (VoiceLoopPolicy.isSilenceTimeout(error) &&
                currentLangMode() == VoiceLangMode.AUTO_BILINGUAL &&
                decision.shouldRetry
            ) {
                bilingualFlip = !bilingualFlip
            }

            if (decision.exitToIdle) {
                pttSessionActive = false
                awakeUntil = 0L
                if (decision.showErrorCard) {
                    setSessionState(JarvisSessionState.ERROR)
                    showFeedback(
                        null,
                        null,
                        AppLocale.pick(this@AssistantListenerService, "Mic busy — tap to retry", "মাইক ব্যস্ত — আবার চেষ্টা করুন"),
                        isSuccess = false,
                        canRetry = true
                    )
                } else {
                    setSessionState(JarvisSessionState.IDLE)
                    renderIdleOverlay()
                }
                return
            }

            if (decision.shouldRetry) {
                scheduleNext(decision.retryDelayMs)
            }
        }

        override fun onResults(results: Bundle?) {
            recognizerListening = false
            silentAudio.restore()
            errorStreak = 0
            silentTimeoutStreak = 0
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val wasPtt = pttSessionActive
            pttSessionActive = false
            if (list.isEmpty()) {
                if (wasPtt && currentMode() != ListeningMode.CONTINUOUS) {
                    awakeUntil = 0L
                    setSessionState(JarvisSessionState.IDLE)
                    renderIdleOverlay()
                } else if (currentMode() == ListeningMode.CONTINUOUS || SystemClock.elapsedRealtime() < awakeUntil) {
                    scheduleNext(VoiceLoopPolicy.CONTINUOUS_SILENCE_BASE_DELAY_MS)
                }
                return
            }
            handleResults(list, wasPtt)
            val speakingNow = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
            val inAwake = SystemClock.elapsedRealtime() < awakeUntil
            if ((currentMode() == ListeningMode.CONTINUOUS || pendingCommand != null || inAwake) &&
                !geminiInFlight && !speakingNow && activeFlowJob?.isActive != true
            ) {
                scheduleNext(450L)
            }
        }
    }

    // ------------------------------------------------------------- commands, multi-step plans & Q&A

    private fun handleResults(candidates: List<String>, wasPtt: Boolean) {
        if (candidates.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val isBn = AppLocale.isBangla(this)

        // 1. Pending confirmation voice check (e.g. "Yes, send" / "Cancel")
        if (pendingCommand != null) {
            if (handleConfirmationVoice(candidates)) return
            // User spoke something unrelated while a confirmation was pending — fall through so they can modify/redirect cleanly
            pendingCommand = null
            pendingRemainingSteps = null
            JarvisConversationMemory.updateActiveTask(pendingConfirmationQuestion = "")
        }

        val alreadyAwake = wasPtt || now < awakeUntil
        val fgPkg = AssistantAccessibilityService.instance?.foregroundPackage().orEmpty()
        AssistantMemory.shared.updateScreenContext(fgPkg)
        val activeAppKey = AssistantMemory.appKeyFromPackage(fgPkg)

        // 2. Wake word check
        var wokeAny = false
        var bestTextAfterWake = candidates.first()
        for (c in candidates) {
            val (woke, rest) = SmartCommandResolver.splitWakeSmart(c)
            if (woke) {
                wokeAny = true
                bestTextAfterWake = rest
                break
            }
        }
        if (!wokeAny && !alreadyAwake) return

        // Bare wake word -> prompt warmly
        if (wokeAny && bestTextAfterWake.isBlank()) {
            awakeUntil = now + CONVERSATION_AWAKE_WINDOW_MS
            EmoBrainHub.onWakeDetected()
            overlay.render(
                CommandOverlayManager.OverlayState.Listening(
                    partialText = AppLocale.pick(this, "Yes Boss, listening…", "হ্যাঁ বস, শুনছি…"),
                    awakeSec = (CONVERSATION_AWAKE_WINDOW_MS / 1000L).toInt(),
                    isPtt = wasPtt,
                    langMode = currentLangMode()
                )
            )
            return
        }

        setSessionState(JarvisSessionState.PROCESSING)

        // 3. Urgent zero-latency hardware/safety controls bypass AI roundtrip
        val urgentRes = SmartCommandResolver.resolveWithMemory(
            candidates = candidates,
            alreadyAwake = alreadyAwake,
            memory = AssistantMemory.shared,
            foregroundPackage = fgPkg
        )
        val urgentCmd = urgentRes.command
        if (urgentCmd != null && isUrgentLocalCommand(urgentCmd)) {
            awakeUntil = now + CONVERSATION_AWAKE_WINDOW_MS
            dispatchCommand(urgentCmd, urgentRes.heardText, urgentRes.summary)
            return
        }

        // 4. Conversational Jarvis AI Engine (screen-aware + rolling memory + SSE streaming + TTS)
        val queryText = urgentRes.heardText.ifBlank { bestTextAfterWake }.ifBlank { candidates.first() }
        currentHeardSnippet = queryText
        val liveSuggestions = LiveCommandSuggester.suggest(queryText, isBn, maxResults = 3)
        val screenSnapshot = JarvisScreenContextBuilder.captureFromService(
            AssistantAccessibilityService.instance,
            applicationContext
        )

        if (GeminiConfig.hasKey(applicationContext) && queryText.isNotBlank()) {
            geminiInFlight = true
            setSessionState(JarvisSessionState.THINKING)
            EmoKeyboardCoachHub.reportAiThinking(
                sourceTag = "jarvis",
                boardTitle = "JARVIS...",
                subtitleBanglish = "Jarvis vabteche: \"${queryText.take(28)}\"",
                subtitleBangla = "Jarvis ভাবছে: \"${queryText.take(28)}\"",
            )
            overlay.render(
                CommandOverlayManager.OverlayState.Listening(
                    partialText = AppLocale.pick(this, "Jarvis thinking…", "Jarvis বুঝছে…"),
                    awakeSec = null,
                    isPtt = false,
                    suggestions = liveSuggestions,
                    langMode = currentLangMode(),
                    isThinking = true
                )
            )
            GeminiCommandInterpreter.interpretJarvisTurn(
                ctx = applicationContext,
                spokenText = queryText,
                screenContext = screenSnapshot,
                history = JarvisConversationMemory.snapshot(),
                onPartialSpokenText = { partialStream ->
                    if (running && geminiInFlight) {
                        overlay.render(
                            CommandOverlayManager.OverlayState.Listening(
                                partialText = partialStream,
                                awakeSec = null,
                                isPtt = false,
                                langMode = currentLangMode(),
                                isThinking = true
                            )
                        )
                    }
                }
            ) { outcome ->
                geminiInFlight = false
                EmoKeyboardCoachHub.clearThinking("jarvis")
                if (!running) return@interpretJarvisTurn
                when (outcome) {
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Tasks -> {
                        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
                        val taskSteps = outcome.steps.mapIndexed { idx, s ->
                            TaskPlanner.TaskStep(
                                index = idx,
                                labelEn = s.labelEn,
                                labelBn = s.labelBn,
                                command = s.command
                            )
                        }
                        val badge = buildJarvisBadge(outcome.modelUsed, outcome.keyLabelUsed)
                        executeJarvisTaskPlan(
                            steps = taskSteps,
                            heardText = queryText,
                            preSpeech = outcome.preSpeech,
                            spokenReply = outcome.spokenReply,
                            keepListening = outcome.keepListening,
                            modelLabel = badge,
                            activeApp = screenSnapshot.appLabel
                        )
                    }
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Reply -> {
                        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
                        // If Gemini returned "reply" instead of "tasks", check whether a real local
                        // command or multi-step plan matches so EMO executes instead of falsely replying.
                        if (!outcome.needsClarification) {
                            val localMultiSteps = (candidates + queryText).distinct()
                                .firstNotNullOfOrNull { TaskPlanner.planLocal(it, activeAppKey) }
                            if (localMultiSteps != null && localMultiSteps.isNotEmpty()) {
                                val badge = buildJarvisBadge(outcome.modelUsed, outcome.keyLabelUsed)
                                executeJarvisTaskPlan(
                                    steps = localMultiSteps,
                                    heardText = queryText,
                                    preSpeech = "",
                                    spokenReply = GeminiCommandInterpreter.defaultSpokenReply(
                                        localMultiSteps.map {
                                            GeminiCommandInterpreter.PlannedStep(it.command, it.labelEn, it.labelBn)
                                        },
                                        AssistantPrefs.jarvisVoiceStyle(applicationContext)
                                    ),
                                    keepListening = outcome.keepListening,
                                    modelLabel = badge,
                                    activeApp = screenSnapshot.appLabel
                                )
                                return@interpretJarvisTurn
                            }
                            val resolvedCmd = urgentRes.command ?: SmartCommandResolver.resolveWithMemory(
                                candidates = listOf(queryText),
                                alreadyAwake = true,
                                memory = AssistantMemory.shared,
                                foregroundPackage = fgPkg
                            ).command
                            if (resolvedCmd != null) {
                                if (resolvedCmd is Command.ReadScreen && AssistantAccessibilityService.instance == null) {
                                    val promptA11y = if (isBn) {
                                        "বস, স্ক্রিন পড়ার জন্য EMO Accessibility চালু করুন — নিচের বাটনে ট্যাপ করুন।"
                                    } else {
                                        "Boss, turn on EMO Accessibility below so I can read the screen."
                                    }
                                    speakJarvisReply(
                                        heardText = queryText,
                                        reply = promptA11y,
                                        keepListening = true,
                                        modelLabel = "EMO Jarvis",
                                        showAccessibilityButton = true
                                    )
                                    return@interpretJarvisTurn
                                }
                                val badge = buildJarvisBadge(outcome.modelUsed, outcome.keyLabelUsed)
                                val step = TaskPlanner.TaskStep(
                                    index = 0,
                                    labelEn = SmartCommandResolver.describe(resolvedCmd, isBangla = false),
                                    labelBn = SmartCommandResolver.describe(resolvedCmd, isBangla = true),
                                    command = resolvedCmd
                                )
                                executeJarvisTaskPlan(
                                    steps = listOf(step),
                                    heardText = queryText,
                                    preSpeech = "",
                                    spokenReply = GeminiCommandInterpreter.defaultSpokenReply(
                                        listOf(GeminiCommandInterpreter.PlannedStep(resolvedCmd, step.labelEn, step.labelBn)),
                                        AssistantPrefs.jarvisVoiceStyle(applicationContext)
                                    ),
                                    keepListening = outcome.keepListening,
                                    modelLabel = badge,
                                    activeApp = screenSnapshot.appLabel
                                )
                                return@interpretJarvisTurn
                            }
                        }

                        val rawReply = outcome.spokenReply
                        val unexecutedClaim = !outcome.needsClarification &&
                            GeminiCommandInterpreter.looksLikeUnexecutedCompletionClaim(rawReply)
                        val safeReply = if (unexecutedClaim) {
                            if (isBn) {
                                "বস, কাজটা এখনো শুরু হয়নি — কোন অ্যাপে কী করতে হবে একটু পরিষ্কার করে বলুন?"
                            } else {
                                "Boss, I couldn't run that action yet — tell me clearly which app or action you want."
                            }
                        } else {
                            rawReply
                        }
                        val needsClarify = outcome.needsClarification || unexecutedClaim

                        if (needsClarify) {
                            JarvisConversationMemory.updateActiveTask(
                                activeApp = screenSnapshot.appLabel,
                                awaitingClarification = safeReply
                            )
                        } else {
                            JarvisConversationMemory.updateActiveTask(awaitingClarification = "")
                        }
                        JarvisConversationMemory.recordTurn(
                            userText = queryText,
                            jarvisReply = safeReply,
                            activeApp = screenSnapshot.appLabel
                        )
                        val badge = buildJarvisBadge(outcome.modelUsed, outcome.keyLabelUsed)
                        speakJarvisReply(
                            heardText = queryText,
                            reply = safeReply,
                            keepListening = outcome.keepListening || needsClarify,
                            modelLabel = badge
                        )
                    }
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Unavailable -> {
                        if (!runOfflineFallback(candidates, queryText, activeAppKey, urgentRes, liveSuggestions, screenSnapshot)) {
                            setSessionState(JarvisSessionState.ERROR)
                            showFeedback(
                                queryText,
                                null,
                                outcome.errorMessage.take(90),
                                isSuccess = false,
                                canRetry = true,
                                suggestions = liveSuggestions,
                                resetAfterMs = 5200L
                            )
                            if (currentMode() == ListeningMode.CONTINUOUS && activeFlowJob?.isActive != true) {
                                scheduleNext(350)
                            }
                        }
                    }
                }
            }
            return
        }

        // 5. Offline smart fallback (multi-step local TaskPlanner or SmartCommandResolver + TTS)
        if (!runOfflineFallback(candidates, queryText, activeAppKey, urgentRes, liveSuggestions, screenSnapshot)) {
            if (queryText.isNotBlank()) {
                showFeedback(
                    queryText,
                    null,
                    AppLocale.pick(this, "Tap a match or repeat clearly", "নিচের কমান্ড চাপুন বা আবার বলুন"),
                    isSuccess = false,
                    canRetry = true,
                    suggestions = liveSuggestions,
                    resetAfterMs = 5000L
                )
            }
        }
    }

    private fun isUrgentLocalCommand(cmd: Command): Boolean = when (cmd) {
        Command.PanicStop,
        Command.StopAssistant,
        Command.Sleep,
        Command.Lock,
        Command.Mute,
        Command.Unmute,
        is Command.VolumeUp,
        is Command.VolumeDown,
        Command.Screenshot,
        Command.Back,
        Command.Home,
        Command.Recents -> true
        else -> false
    }

    private fun buildJarvisBadge(modelUsed: String, keyLabel: String?): String = buildString {
        append(modelUsed.ifBlank { "EMO Jarvis" })
        if (!keyLabel.isNullOrBlank()) {
            append(" · ").append(keyLabel)
        }
    }

    private fun runOfflineFallback(
        candidates: List<String>,
        queryText: String,
        activeAppKey: String?,
        resolvedSingle: SmartCommandResolver.Resolution,
        liveSuggestions: List<LiveCommandSuggester.CommandSuggestion>,
        screenSnapshot: JarvisScreenContextBuilder.ScreenSnapshot
    ): Boolean {
        val now = SystemClock.elapsedRealtime()
        for (c in (candidates + queryText).distinct()) {
            val steps = TaskPlanner.planLocal(c, activeAppKey)
            if (steps != null && steps.size >= 2) {
                awakeUntil = now + CONVERSATION_AWAKE_WINDOW_MS
                val reply = GeminiCommandInterpreter.defaultSpokenReply(
                    steps.map { GeminiCommandInterpreter.PlannedStep(it.command, it.labelEn, it.labelBn) },
                    AssistantPrefs.jarvisVoiceStyle(applicationContext)
                )
                executeJarvisTaskPlan(
                    steps = steps,
                    heardText = queryText,
                    preSpeech = "",
                    spokenReply = reply,
                    keepListening = AssistantPrefs.jarvisFollowUpListenEnabled(applicationContext),
                    modelLabel = "EMO Offline",
                    activeApp = screenSnapshot.appLabel
                )
                return true
            }
        }

        val cmd = resolvedSingle.command ?: return false
        awakeUntil = now + CONVERSATION_AWAKE_WINDOW_MS
        if (cmd is Command.ReadScreen) {
            if (AssistantAccessibilityService.instance == null) {
                val promptA11y = AppLocale.pick(
                    this,
                    "Boss, turn on EMO Accessibility below so I can read the screen.",
                    "বস, স্ক্রিন পড়ার জন্য নিচের বাটন থেকে EMO Accessibility চালু করুন।"
                )
                speakJarvisReply(
                    heardText = queryText,
                    reply = promptA11y,
                    keepListening = true,
                    modelLabel = "EMO Screen Reader",
                    showAccessibilityButton = true
                )
                return true
            }
            val summary = screenSnapshot.toReadAloudSummary(AssistantPrefs.jarvisVoiceStyle(applicationContext))
            JarvisConversationMemory.recordTurn(queryText, summary, screenSnapshot.appLabel, "read_screen")
            speakJarvisReply(queryText, summary, keepListening = true, modelLabel = "EMO Screen Reader")
            return true
        }
        val reply = GeminiCommandInterpreter.defaultSpokenReply(
            listOf(GeminiCommandInterpreter.PlannedStep(cmd, resolvedSingle.summary ?: "", resolvedSingle.summary ?: "")),
            AssistantPrefs.jarvisVoiceStyle(applicationContext)
        )
        val step = TaskPlanner.TaskStep(
            index = 0,
            labelEn = SmartCommandResolver.describe(cmd, isBangla = false),
            labelBn = SmartCommandResolver.describe(cmd, isBangla = true),
            command = cmd
        )
        executeJarvisTaskPlan(
            steps = listOf(step),
            heardText = resolvedSingle.heardText.ifBlank { queryText },
            preSpeech = "",
            spokenReply = reply,
            keepListening = AssistantPrefs.jarvisFollowUpListenEnabled(applicationContext),
            modelLabel = "EMO Offline",
            activeApp = screenSnapshot.appLabel
        )
        return true
    }

    /**
     * Executes JARVIS tasks cleanly with:
     * - Prepare-before-confirm split for human messages (e.g. Open WhatsApp -> Find Rahim -> Draft text -> Ask confirmation -> Send & verify!).
     * - Pre-execution speech narration when provided, with active Barge-In monitoring.
     * - Strict post-execution result verification before speaking success.
     */
    private fun executeJarvisTaskPlan(
        steps: List<TaskPlanner.TaskStep>,
        heardText: String,
        preSpeech: String,
        spokenReply: String,
        keepListening: Boolean,
        modelLabel: String,
        activeApp: String
    ) {
        val isBn = AppLocale.isBangla(this)
        val preparedSteps = expandPrepareBeforeConfirmSteps(steps, isBn).toMutableList()
        val firstRiskyIdx = preparedSteps.indexOfFirst { needsConfirmation(it.command) != null }

        // If step 0 itself requires confirmation (e.g. Call / CloseAllApps / Lock), gate upfront
        if (firstRiskyIdx == 0) {
            val riskyStep = preparedSteps[0]
            val q = needsConfirmation(riskyStep.command)!!
            enterConfirmationGate(
                heardText = heardText,
                riskyStep = riskyStep,
                remainingSteps = preparedSteps,
                question = q,
                activeApp = activeApp
            )
            return
        }

        // Update active task memory before running
        val firstAppMsg = steps.firstOrNull()?.command as? Command.AppMessage
        JarvisConversationMemory.updateActiveTask(
            activeApp = firstAppMsg?.appName ?: activeApp,
            goalSummary = heardText,
            targetContact = firstAppMsg?.contact.orEmpty(),
            draftText = firstAppMsg?.text.orEmpty(),
            currentStepLabel = preparedSteps.firstOrNull()?.label(isBn).orEmpty(),
            pendingConfirmationQuestion = "",
            awaitingClarification = "",
            isExecuting = true
        )

        activeFlowJob?.cancel()
        val total = preparedSteps.size
        setSessionState(JarvisSessionState.EXECUTING_TASK)
        EmoBrainHub.onFlowRunning("Jarvis 1/$total")

        // Speak optional brief pre-speech while task begins, allowing barge-in interruption
        if (preSpeech.isNotBlank() && ::ttsResponder.isInitialized) {
            destroyRecognizer()
            ttsResponder.speak(preSpeech, onStart = {
                if (::audioSession.isInitialized) audioSession.startBargeInMonitor(isVoiceSessionActive())
            }, onDone = {
                // Keep VAD running if flow is still executing
            })
        } else if (::audioSession.isInitialized && isVoiceSessionActive() && !recognizerListening) {
            destroyRecognizer()
            audioSession.startBargeInMonitor(isVoiceSessionActive = true)
        }

        activeFlowJob = serviceScope.launch {
            var completedCount = 0
            var readScreenOutput: String? = null
            var pausedForConfirmation = false
            try {
                for (i in preparedSteps.indices) {
                    val step = preparedSteps[i]

                    // Pause cleanly right BEFORE any sensitive action (e.g., tapping Send after drafting!)
                    val confirmQ = needsConfirmation(step.command)
                    if (confirmQ != null) {
                        val remaining = preparedSteps.subList(i, preparedSteps.size).toList()
                        pausedForConfirmation = true
                        JarvisConversationMemory.updateActiveTask(isExecuting = false, pendingConfirmationQuestion = confirmQ)
                        enterConfirmationGate(
                            heardText = heardText,
                            riskyStep = step,
                            remainingSteps = remaining,
                            question = confirmQ,
                            activeApp = activeApp
                        )
                        return@launch
                    }

                    preparedSteps[i] = step.copy(status = TaskPlanner.StepStatus.RUNNING)
                    val headerLabel = "Jarvis (${i + 1}/$total)"
                    JarvisConversationMemory.updateActiveTask(currentStepLabel = step.label(isBn), isExecuting = true)
                    overlay.render(
                        CommandOverlayManager.OverlayState.RunningFlow(
                            appLabel = headerLabel,
                            stepStatus = step.label(isBn),
                            steps = preparedSteps.toList(),
                            canBargeIn = isVoiceSessionActive()
                        )
                    )
                    val stepResult = if (executor.isAsync(step.command)) {
                        executor.executeAsync(step.command) { prog ->
                            overlay.render(
                                CommandOverlayManager.OverlayState.RunningFlow(
                                    appLabel = headerLabel,
                                    stepStatus = prog,
                                    steps = preparedSteps.toList(),
                                    canBargeIn = isVoiceSessionActive()
                                )
                            )
                        }
                    } else {
                        executor.execute(step.command)
                    }
                    if (step.command is Command.ReadScreen && !isFailureMessage(stepResult)) {
                        readScreenOutput = stepResult
                    }
                    val ok = !isFailureMessage(stepResult)
                    preparedSteps[i] = step.copy(
                        status = if (ok) TaskPlanner.StepStatus.COMPLETED else TaskPlanner.StepStatus.FAILED,
                        detail = stepResult
                    )
                    if (ok) {
                        completedCount++
                    } else {
                        // Stop remaining dependent steps if preparation step failed
                        break
                    }
                    if (i < preparedSteps.lastIndex) {
                        val settleMs = when (step.command) {
                            is Command.OpenApp -> 1150L
                            is Command.InAppSearch, is Command.YoutubeSearch -> 1500L
                            else -> 550L
                        }
                        delay(settleMs)
                    }
                }

                if (pausedForConfirmation) return@launch

                if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                JarvisConversationMemory.clearActiveTask(preserveApp = true)

                val allSucceeded = completedCount == total
                val failedStep = preparedSteps.firstOrNull { it.status == TaskPlanner.StepStatus.FAILED }
                val lastDetail = failedStep?.detail ?: preparedSteps.lastOrNull()?.detail.orEmpty()
                val showA11yGuide = !allSucceeded && (
                    needsAccessibilityGuide(lastDetail) ||
                        (AssistantAccessibilityService.instance == null && failedStep != null)
                    )

                val verifiedSpoken = readScreenOutput?.takeIf { it.isNotBlank() } ?: if (allSucceeded) {
                    spokenReply
                } else if (showA11yGuide) {
                    if (isBn) {
                        "বস, কাজটা চালানোর জন্য EMO Accessibility চালু নেই — নিচের বাটনে ট্যাপ করে অনুমতি দিন।"
                    } else {
                        "Boss, EMO Accessibility permission is off — tap 'Enable Accessibility' below so I can control apps."
                    }
                } else {
                    if (isBn) "বস, কাজটা পুরোপুরি সম্পন্ন হয়নি — ${lastDetail.ifBlank { "আবার চেষ্টা করতে বলুন" }}"
                    else "Boss, I couldn't complete that — ${lastDetail.ifBlank { "please check the screen" }}"
                }
                JarvisConversationMemory.recordTurn(
                    userText = heardText,
                    jarvisReply = verifiedSpoken,
                    activeApp = activeApp,
                    actionsSummary = preparedSteps.joinToString(", ") { "${it.label(false)}(${it.status.name})" }
                )
                speakJarvisReply(
                    heardText = heardText,
                    reply = verifiedSpoken,
                    keepListening = keepListening,
                    steps = preparedSteps.toList(),
                    modelLabel = modelLabel,
                    showAccessibilityButton = showA11yGuide,
                    isSuccess = allSucceeded
                )
            } catch (_: CancellationException) {
                if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                JarvisConversationMemory.updateActiveTask(isExecuting = false)
                showFeedback(
                    heardText,
                    null,
                    if (isBn) "টাস্ক থামানো হয়েছে" else "Task plan stopped",
                    isSuccess = false,
                    canRetry = false
                )
            } catch (e: Exception) {
                if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                JarvisConversationMemory.updateActiveTask(isExecuting = false)
                AssistantLog.w("Jarvis task execution failed", e)
                showFeedback(
                    heardText,
                    null,
                    if (isBn) "টাস্ক সম্পন্ন হয়নি" else "Task plan failed",
                    isSuccess = false,
                    canRetry = true
                )
            }
        }
    }

    /**
     * Splits an `AppMessage(..., send = true)` step into a safe draft-preparation step
     * (`AppMessage(..., send = false)`) followed by a `SubmitActiveInput` send step when human
     * send confirmation is enabled — so WhatsApp/Messenger opens, finds the contact, and drafts the
     * message first, then confirms right before sending!
     */
    private fun expandPrepareBeforeConfirmSteps(
        steps: List<TaskPlanner.TaskStep>,
        isBn: Boolean
    ): List<TaskPlanner.TaskStep> {
        if (!AssistantPrefs.confirmBeforeHumanSend(this)) return steps
        val out = mutableListOf<TaskPlanner.TaskStep>()
        for (s in steps) {
            val cmd = s.command
            if (cmd is Command.AppMessage && cmd.send) {
                out.add(
                    TaskPlanner.TaskStep(
                        index = out.size,
                        labelEn = "Open ${cmd.appName}, find ${cmd.contact} & draft",
                        labelBn = "${cmd.appName}-এ ${cmd.contact}-কে খুঁজে মেসেজ লিখুন",
                        command = cmd.copy(send = false)
                    )
                )
                out.add(
                    TaskPlanner.TaskStep(
                        index = out.size,
                        labelEn = "Send message to ${cmd.contact}",
                        labelBn = "${cmd.contact}-কে মেসেজ পাঠান",
                        command = Command.SubmitActiveInput
                    )
                )
            } else {
                out.add(s.copy(index = out.size))
            }
        }
        return out
    }

    private fun enterConfirmationGate(
        heardText: String,
        riskyStep: TaskPlanner.TaskStep,
        remainingSteps: List<TaskPlanner.TaskStep>,
        question: String,
        activeApp: String
    ) {
        val isBn = AppLocale.isBangla(this)
        if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
        pendingCommand = riskyStep.command
        pendingSummary = riskyStep.label(isBn)
        pendingRemainingSteps = remainingSteps
        JarvisConversationMemory.updateActiveTask(
            activeApp = activeApp,
            pendingConfirmationQuestion = question,
            isExecuting = false
        )
        EmoBrainHub.onAwaitingConfirm()
        overlay.render(
            CommandOverlayManager.OverlayState.AwaitingConfirm(
                heardText = heardText,
                actionSummary = remainingSteps.joinToString(" → ") { it.label(isBn) },
                question = question
            )
        )
        if (::ttsResponder.isInitialized) {
            destroyRecognizer()
            setSessionState(JarvisSessionState.SPEAKING)
            ttsResponder.speak(
                question,
                onStart = {
                    if (::audioSession.isInitialized) audioSession.startBargeInMonitor(isVoiceSessionActive())
                },
                onDone = {
                    if (running && pendingCommand != null && !paused) {
                        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
                        if (::audioSession.isInitialized) {
                            audioSession.stopBargeInMonitorAndThen(450L) {
                                if (running && pendingCommand != null && !paused) {
                                    scheduleNext(240L)
                                }
                            }
                        } else {
                            scheduleNext(240L)
                        }
                    } else if (::audioSession.isInitialized) {
                        audioSession.stopBargeInMonitor()
                    }
                }
            )
        }
    }

    private fun speakJarvisReply(
        heardText: String,
        reply: String,
        keepListening: Boolean,
        steps: List<TaskPlanner.TaskStep> = emptyList(),
        modelLabel: String = "EMO Jarvis",
        showAccessibilityButton: Boolean = false,
        isSuccess: Boolean = !showAccessibilityButton
    ) {
        setSessionState(JarvisSessionState.SPEAKING)
        if (isSuccess) {
            EmoBrainHub.onCommandSuccess(reply)
        } else {
            EmoBrainHub.onCommandFailure(reply)
        }
        if (::overlay.isInitialized && overlay.isOverlayPermittedAndEnabled()) {
            overlay.renderJarvisWithAutoReset(
                CommandOverlayManager.OverlayState.JarvisSpeaking(
                    heardText = heardText,
                    spokenReply = reply,
                    keepListening = keepListening,
                    steps = steps,
                    modelLabel = modelLabel,
                    showAccessibilityButton = showAccessibilityButton
                ),
                resetAfterMs = if (showAccessibilityButton) 14_000L else 11_000L
            ) {
                if (running && pendingCommand == null && activeFlowJob?.isActive != true) {
                    EmoBrainHub.onIdleStandby()
                    idleOverlayState()
                } else null
            }
        }

        val followUpEnabled = keepListening && AssistantPrefs.jarvisFollowUpListenEnabled(this)
        if (::ttsResponder.isInitialized) {
            destroyRecognizer()
            ttsResponder.speak(
                reply,
                onStart = {
                    if (::audioSession.isInitialized) {
                        audioSession.startBargeInMonitor(isVoiceSessionActive())
                    }
                },
                onDone = {
                    if (!running || paused || pausedByFocusLoss || geminiInFlight || pendingCommand != null) {
                        if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                        return@speak
                    }
                    silentTimeoutStreak = 0
                    if (followUpEnabled) {
                        awakeUntil = SystemClock.elapsedRealtime() + CONVERSATION_AWAKE_WINDOW_MS
                        if (currentMode() == ListeningMode.PUSH_TO_TALK) {
                            pttSessionActive = true
                        }
                        if (::audioSession.isInitialized) {
                            audioSession.stopBargeInMonitorAndThen(450L) {
                                if (running && !paused && !pausedByFocusLoss && !geminiInFlight && pendingCommand == null) {
                                    scheduleNext(260L)
                                }
                            }
                        } else {
                            scheduleNext(260L)
                        }
                    } else if (currentMode() == ListeningMode.CONTINUOUS) {
                        if (::audioSession.isInitialized) {
                            audioSession.stopBargeInMonitorAndThen(450L) {
                                if (running && !paused && !pausedByFocusLoss && !geminiInFlight && pendingCommand == null) {
                                    scheduleNext(350L)
                                }
                            }
                        } else {
                            scheduleNext(350L)
                        }
                    } else {
                        if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                        awakeUntil = 0L
                        pttSessionActive = false
                        setSessionState(JarvisSessionState.IDLE)
                        renderIdleOverlay()
                    }
                }
            )
        } else if (followUpEnabled || currentMode() == ListeningMode.CONTINUOUS) {
            scheduleNext(350L)
        } else {
            awakeUntil = 0L
            pttSessionActive = false
            setSessionState(JarvisSessionState.IDLE)
            renderIdleOverlay()
        }
    }

    // ------------------------------------------------------------- Multi-step sequential execution

    private fun executeTaskPlan(steps: List<TaskPlanner.TaskStep>, heardText: String) {
        val isBn = AppLocale.isBangla(this)
        activeFlowJob?.cancel()
        val mutableSteps = steps.toMutableList()

        val riskyStep = mutableSteps.firstOrNull { needsConfirmation(it.command) != null }
        if (riskyStep != null) {
            val q = needsConfirmation(riskyStep.command)!!
            pendingCommand = riskyStep.command
            pendingSummary = riskyStep.label(isBn)
            pendingRemainingSteps = mutableSteps
            EmoBrainHub.onAwaitingConfirm()
            overlay.render(
                CommandOverlayManager.OverlayState.AwaitingConfirm(
                    heardText = heardText,
                    actionSummary = mutableSteps.joinToString(" → ") { it.label(isBn) },
                    question = q
                )
            )
            return
        }

        runStepsCoroutine(mutableSteps, heardText)
    }

    private fun runStepsCoroutine(mutableSteps: MutableList<TaskPlanner.TaskStep>, heardText: String) {
        val isBn = AppLocale.isBangla(this)
        val total = mutableSteps.size
        setSessionState(JarvisSessionState.EXECUTING_TASK)
        EmoBrainHub.onFlowRunning("Task 1/$total")

        activeFlowJob = serviceScope.launch {
            var completedCount = 0
            var lastMsg = ""
            try {
                for (i in mutableSteps.indices) {
                    val step = mutableSteps[i]
                    mutableSteps[i] = step.copy(status = TaskPlanner.StepStatus.RUNNING)
                    val headerLabel = if (isBn) "টাস্ক (${i + 1}/$total)" else "Tasks (${i + 1}/$total)"
                    overlay.render(
                        CommandOverlayManager.OverlayState.RunningFlow(
                            appLabel = headerLabel,
                            stepStatus = step.label(isBn),
                            steps = mutableSteps.toList(),
                            canBargeIn = isVoiceSessionActive()
                        )
                    )

                    val stepResult = if (executor.isAsync(step.command)) {
                        executor.executeAsync(step.command) { prog ->
                            overlay.render(
                                CommandOverlayManager.OverlayState.RunningFlow(
                                    appLabel = headerLabel,
                                    stepStatus = prog,
                                    steps = mutableSteps.toList(),
                                    canBargeIn = isVoiceSessionActive()
                                )
                            )
                        }
                    } else {
                        executor.execute(step.command)
                    }
                    lastMsg = stepResult

                    val ok = !isFailureMessage(stepResult)
                    mutableSteps[i] = step.copy(
                        status = if (ok) TaskPlanner.StepStatus.COMPLETED else TaskPlanner.StepStatus.FAILED,
                        detail = stepResult
                    )
                    if (ok) completedCount++

                    overlay.render(
                        CommandOverlayManager.OverlayState.RunningFlow(
                            appLabel = headerLabel,
                            stepStatus = stepResult.ifBlank { step.label(isBn) },
                            steps = mutableSteps.toList(),
                            canBargeIn = isVoiceSessionActive()
                        )
                    )

                    if (i < mutableSteps.lastIndex) {
                        val settleMs = when (step.command) {
                            is Command.OpenApp -> 1300L
                            is Command.InAppSearch, is Command.YoutubeSearch -> 1700L
                            else -> 650L
                        }
                        delay(settleMs)
                    }
                }

                val summaryMsg = if (completedCount == total) {
                    lastMsg.ifBlank {
                        if (isBn) "✅ সব ${total}টি ধাপ সম্পন্ন!" else "✅ Completed all $total steps!"
                    }
                } else {
                    if (isBn) "⚠️ $completedCount/$total ধাপ সম্পন্ন হয়েছে" else "⚠️ Completed $completedCount/$total steps"
                }
                JarvisConversationMemory.clearActiveTask(preserveApp = true)
                if (AssistantPrefs.jarvisVoiceReplyEnabled(this@AssistantListenerService)) {
                    val replyText = if (completedCount == total) {
                        if (isBn) "বস, কাজটি সফলভাবে সম্পন্ন হয়েছে।" else "Your task has been completed successfully."
                    } else {
                        if (isBn) "বস, পুরো কাজটা শেষ করা যায়নি।" else "Boss, I couldn't complete every step."
                    }
                    speakJarvisReply(
                        heardText = heardText,
                        reply = replyText,
                        keepListening = AssistantPrefs.jarvisFollowUpListenEnabled(this@AssistantListenerService),
                        steps = mutableSteps.toList(),
                        modelLabel = "EMO Jarvis"
                    )
                } else {
                    showFeedback(
                        heardText = heardText,
                        summary = mutableSteps.lastOrNull()?.label(isBn),
                        message = summaryMsg,
                        isSuccess = completedCount == total,
                        canRetry = completedCount < total,
                        resetAfterMs = 3600L
                    )
                }
            } catch (_: CancellationException) {
                showFeedback(
                    heardText,
                    null,
                    if (isBn) "টাস্ক থামানো হয়েছে" else "Task plan stopped",
                    isSuccess = false,
                    canRetry = false
                )
            } catch (e: Exception) {
                AssistantLog.w("Task plan failed", e)
                showFeedback(
                    heardText,
                    null,
                    if (isBn) "টাস্ক সম্পন্ন হয়নি" else "Task plan failed",
                    isSuccess = false,
                    canRetry = true
                )
            } finally {
                if (running && (currentMode() == ListeningMode.CONTINUOUS || SystemClock.elapsedRealtime() < awakeUntil) &&
                    !paused && !pausedByFocusLoss &&
                    !(::ttsResponder.isInitialized && ttsResponder.isSpeaking.value)
                ) {
                    scheduleNext(450)
                }
            }
        }
    }

    private fun handleConfirmationVoice(candidates: List<String>): Boolean {
        for (raw in candidates) {
            val low = " " + raw.lowercase().trim() + " "
            if (CommandParser.CONFIRM_YES_WORDS.any { low.contains(" $it ") }) {
                confirmPendingCommand()
                return true
            }
            if (CommandParser.CONFIRM_NO_WORDS.any { low.contains(" $it ") }) {
                cancelPendingCommand()
                return true
            }
        }
        return false
    }

    private fun needsConfirmation(cmd: Command): String? {
        if (cmd is Command.SubmitActiveInput) {
            val task = JarvisConversationMemory.activeTaskSnapshot()
            if (task.targetContact.isNotBlank() && AssistantPrefs.confirmBeforeHumanSend(this)) {
                return when (AssistantPrefs.jarvisVoiceStyle(this)) {
                    JarvisVoiceStyle.BANGLA_BOSS -> "বস, ${task.targetContact}-কে মেসেজটি এখন পাঠিয়ে দেবো?"
                    JarvisVoiceStyle.BANGLISH_BOSS -> "Boss, ${task.targetContact}-ke message ready — send kore debo?"
                    JarvisVoiceStyle.ENGLISH_JARVIS -> "Boss, message is ready for ${task.targetContact} — should I send it now?"
                }
            }
        }
        return GeminiCommandInterpreter.requiresSafetyConfirmation(this, cmd)
    }

    private fun dispatchCommand(cmd: Command, heardText: String?, summary: String?) {
        val isBn = AppLocale.isBangla(this)
        when (cmd) {
            Command.Sleep -> {
                awakeUntil = 0L
                pendingCommand = null
                pendingRemainingSteps = null
                if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
                if (::ttsResponder.isInitialized) ttsResponder.stop()
                EmoBrainHub.onSleep()
                showFeedback(
                    heardText,
                    summary,
                    if (isBn) "ঘুমালাম — \"Hey EMO\" বললে জাগবো" else "Sleeping — say \"Hey EMO\" to wake",
                    isSuccess = true,
                    canRetry = false
                )
                return
            }
            Command.StopAssistant -> {
                pendingCommand = null
                pendingRemainingSteps = null
                EmoBrainHub.onSleep()
                toast(if (isBn) "🤖 EMO বন্ধ" else "🤖 EMO stopped")
                stopSelf()
                return
            }
            Command.PanicStop -> {
                panicStopAll()
                return
            }
            else -> {}
        }

        val question = needsConfirmation(cmd)
        if (question != null) {
            pendingCommand = cmd
            pendingSummary = summary ?: SmartCommandResolver.describe(cmd, isBn)
            pendingRemainingSteps = null
            EmoBrainHub.onAwaitingConfirm()
            overlay.render(
                CommandOverlayManager.OverlayState.AwaitingConfirm(
                    heardText = heardText.orEmpty(),
                    actionSummary = pendingSummary,
                    question = question
                )
            )
            return
        }

        executeNow(cmd, heardText, summary ?: SmartCommandResolver.describe(cmd, isBn))
    }

    private fun confirmPendingCommand() {
        val queuedSteps = pendingRemainingSteps
        val cmd = pendingCommand ?: return
        val sum = pendingSummary
        pendingCommand = null
        pendingSummary = ""
        pendingRemainingSteps = null
        JarvisConversationMemory.updateActiveTask(pendingConfirmationQuestion = "")
        if (queuedSteps != null && queuedSteps.isNotEmpty()) {
            runStepsCoroutine(queuedSteps.toMutableList(), sum)
        } else {
            executeNow(cmd, null, sum)
        }
    }

    private fun cancelPendingCommand() {
        pendingCommand = null
        pendingSummary = ""
        pendingRemainingSteps = null
        JarvisConversationMemory.clearActiveTask(preserveApp = true)
        showFeedback(
            null,
            null,
            AppLocale.pick(this, "Canceled", "বাতিল করা হয়েছে"),
            isSuccess = false,
            canRetry = false
        )
    }

    private fun panicStopAll() {
        val isBn = AppLocale.isBangla(this)
        if (::audioSession.isInitialized) audioSession.stopBargeInMonitor()
        if (::ttsResponder.isInitialized) ttsResponder.bargeInStop()
        GeminiCommandInterpreter.cancelActiveJarvisTurn()
        geminiInFlight = false
        pendingCommand = null
        pendingSummary = ""
        pendingRemainingSteps = null
        JarvisConversationMemory.clearActiveTask(preserveApp = false)
        activeFlowJob?.cancel()
        activeFlowJob = null
        awakeUntil = 0L
        pttSessionActive = false
        setSessionState(JarvisSessionState.IDLE)
        showFeedback(
            null,
            if (isBn) "সব কাজ বন্ধ" else "All actions stopped",
            if (isBn) "থামানো হয়েছে" else "Stopped",
            isSuccess = true,
            canRetry = false
        )
    }

    private fun isFailureMessage(result: String): Boolean =
        result.startsWith("⚠️") || result.startsWith("❌") || result.startsWith("⏱") ||
            result.contains("পাইনি") || result.contains("পারলাম না") ||
            result.contains("not found", ignoreCase = true) ||
            result.contains("could not", ignoreCase = true) ||
            result.contains("এখনো রয়ে গেছে") ||
            result.contains("still sits", ignoreCase = true)

    private fun executeNow(cmd: Command, heardText: String?, summary: String) {
        val isBn = AppLocale.isBangla(this)
        if (executor.isAsync(cmd)) {
            activeFlowJob?.cancel()
            val label = when (cmd) {
                is Command.AppChat -> cmd.appName ?: "Chat"
                is Command.AppCall -> cmd.appName
                is Command.AppMessage -> cmd.appName
                is Command.ChromeNavigate -> "Chrome"
                is Command.InAppSearch -> cmd.appKey ?: "Search"
                is Command.AppAction -> cmd.appKey ?: "Action"
                is Command.ScrollAndInspect -> "Feed"
                Command.PlayMostViewedOnScreen -> "YouTube"
                else -> "EMO"
            }
            setSessionState(JarvisSessionState.EXECUTING_TASK)
            EmoBrainHub.onFlowRunning(label)
            overlay.render(
                CommandOverlayManager.OverlayState.RunningFlow(
                    label,
                    if (isBn) "শুরু হচ্ছে…" else "Starting…",
                    canBargeIn = isVoiceSessionActive()
                )
            )
            activeFlowJob = serviceScope.launch {
                try {
                    val result = executor.executeAsync(cmd) { progress ->
                        overlay.render(
                            CommandOverlayManager.OverlayState.RunningFlow(
                                label,
                                progress,
                                canBargeIn = isVoiceSessionActive()
                            )
                        )
                    }
                    val ok = !isFailureMessage(result)
                    showFeedback(heardText, summary, result, isSuccess = ok, canRetry = !ok)
                } catch (_: CancellationException) {
                    showFeedback(
                        heardText,
                        summary,
                        if (isBn) "থামানো হয়েছে" else "Stopped",
                        isSuccess = false,
                        canRetry = false
                    )
                } catch (e: Exception) {
                    AssistantLog.w("Async command failed", e)
                    showFeedback(
                        heardText,
                        summary,
                        if (isBn) "কাজটি সম্পন্ন হয়নি" else "Action could not be completed",
                        isSuccess = false,
                        canRetry = true
                    )
                } finally {
                    if (running && (currentMode() == ListeningMode.CONTINUOUS || SystemClock.elapsedRealtime() < awakeUntil) &&
                        !paused && !pausedByFocusLoss
                    ) {
                        scheduleNext(350)
                    }
                }
            }
        } else {
            val result = executor.execute(cmd)
            if (result.isNotBlank()) {
                val ok = !isFailureMessage(result)
                showFeedback(heardText, summary, result, isSuccess = ok, canRetry = !ok)
            } else {
                EmoBrainHub.onCommandSuccess(summary)
                renderIdleOverlay()
            }
        }
    }

    private fun showFeedback(
        heardText: String?,
        summary: String?,
        message: String,
        isSuccess: Boolean,
        canRetry: Boolean,
        suggestions: List<LiveCommandSuggester.CommandSuggestion> = emptyList(),
        resetAfterMs: Long = 2800L,
        showAccessibilityButton: Boolean = !isSuccess && needsAccessibilityGuide(message)
    ) {
        if (isSuccess) {
            EmoBrainHub.onCommandSuccess(summary ?: message)
        } else {
            EmoBrainHub.onCommandFailure(message)
        }
        if (::overlay.isInitialized && overlay.isOverlayPermittedAndEnabled()) {
            overlay.renderResultWithAutoReset(
                CommandOverlayManager.OverlayState.ResultFeedback(
                    heardText = heardText,
                    commandSummary = summary,
                    message = message,
                    isSuccess = isSuccess,
                    canRetry = canRetry,
                    suggestions = suggestions,
                    showAccessibilityButton = showAccessibilityButton
                ),
                resetAfterMs = if (showAccessibilityButton) maxOf(resetAfterMs, 6500L) else resetAfterMs,
                nextStateSupplier = {
                    if (running && pendingCommand == null && activeFlowJob?.isActive != true) {
                        EmoBrainHub.onIdleStandby()
                        idleOverlayState()
                    } else null
                }
            )
        } else {
            toast(message)
        }
    }

    private fun toast(msg: String) {
        if (msg.isBlank()) return
        Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
    }

    // --------------------------------------------------------- notification

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "EMO Jarvis", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopPi = PendingIntent.getService(
            this, 0,
            Intent(this, AssistantListenerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pttPi = PendingIntent.getService(
            this, 2,
            Intent(this, AssistantListenerService::class.java).setAction(ACTION_TRIGGER_PTT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openPi = PendingIntent.getActivity(
            this, 1, Intent(this, AssistantActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val isBn = AppLocale.isBangla(this)
        val isPtt = currentMode() == ListeningMode.PUSH_TO_TALK
        val stateLabel = when (currentSessionState) {
            JarvisSessionState.LISTENING -> if (isBn) "মাইক শুনছে" else "Mic Listening"
            JarvisSessionState.PROCESSING,
            JarvisSessionState.THINKING -> if (isBn) "Jarvis ভাবছে…" else "Jarvis Thinking…"
            JarvisSessionState.SPEAKING -> if (isBn) "কথা বলছে (Barge-In চালু)" else "Speaking (Speak to interrupt)"
            JarvisSessionState.EXECUTING_TASK -> if (isBn) "কাজ চলছে (Barge-In চালু)" else "Executing Task (Speak to interrupt)"
            JarvisSessionState.INTERRUPTED -> if (isBn) "ইন্টারাপ্ট — শুনছে" else "Interrupted — Listening"
            JarvisSessionState.ERROR -> if (isBn) "সাময়িক ত্রুটি" else "Temporary error"
            JarvisSessionState.IDLE -> if (isPtt) {
                if (isBn) "Push-to-Talk অপেক্ষায়" else "Quiet Push-to-Talk standby"
            } else {
                if (isBn) "Continuous Jarvis সচল" else "Continuous Jarvis ready"
            }
        }

        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        @Suppress("DEPRECATION")
        return b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (isBn) "EMO Jarvis সক্রিয়" else "EMO Jarvis Active")
            .setContentText(stateLabel)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_btn_speak_now, if (isBn) "বলুন" else "Speak", pttPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, if (isBn) "বন্ধ করুন" else "Stop", stopPi)
            .setOngoing(true)
            .build()
    }

    private fun refreshNotificationText() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification())
        }
    }

    private fun startAsForeground(): Boolean {
        val n = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIF_ID, n)
            }
            true
        } catch (e: Exception) {
            AssistantLog.w("startForeground failed", e)
            false
        }
    }
}
