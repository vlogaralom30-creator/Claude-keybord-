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
 * EMO Bilingual Voice Companion Service:
 *  - CONTINUOUS: Silent mic listening (zero beep chime like ChatGPT/Claude/Gemini) + "Hey EMO" wake.
 *  - PUSH_TO_TALK: Quiet standby on the Floating EMO Buddy Button until tapped.
 *  - Live speech transcript + real-time matched command suggestions while speaking.
 *  - Multi-step task planner ("1. Youtube open 2. search 3. scroll 4. play highest views") executed 1-by-1.
 *  - Free-tier Gemini API fallback for both multi-step tasks and Voice Q&A answers.
 */
class AssistantListenerService : Service() {

    companion object {
        const val ACTION_STOP = "com.banglakeys.app.ASSISTANT_STOP"
        const val ACTION_TRIGGER_PTT = "com.banglakeys.app.ASSISTANT_TRIGGER_PTT"
        const val ACTION_REFRESH_CONFIG = "com.banglakeys.app.ASSISTANT_REFRESH_CONFIG"
        private const val CHANNEL_ID = "assistant_listen"
        private const val NOTIF_ID = 4201
        private const val EXTRA_SUPPORTED_LANGUAGES = "android.speech.extra.SUPPORTED_LANGUAGES"

        @Volatile
        var running: Boolean = false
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
                // DND policy prevents stream changes on some OS builds; safe no-op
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
    private lateinit var ttsResponder: JarvisVoiceResponder

    private var awakeUntil = 0L
    private var paused = false
    private var pttSessionActive = false
    private var geminiInFlight = false
    private var pendingCommand: Command? = null
    private var pendingSummary: String = ""
    private var pendingRemainingSteps: List<TaskPlanner.TaskStep>? = null
    private var activeFlowJob: Job? = null
    private var errorStreak = 0
    private var bilingualFlip = false

    private val restart = Runnable { listenOnce() }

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
            ttsResponder = JarvisVoiceResponder(applicationContext)
            overlay = CommandOverlayManager(
                ctx = applicationContext,
                onConfirmClick = { confirmPendingCommand() },
                onCancelClick = { cancelPendingCommand() },
                onStopFlowClick = { panicStopAll() },
                onPttTriggerClick = { beginPttListening() },
                onDismissOrSleepClick = { dismissActiveListening() },
                onSuggestionClick = { suggestion ->
                    awakeUntil = SystemClock.elapsedRealtime() + AssistantConfig.AWAKE_WINDOW_MS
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
                    ttsResponder.stop()
                    renderIdleOverlay()
                },
                onContinueListenClick = {
                    ttsResponder.stop()
                    beginPttListening()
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
            renderIdleOverlay()
            if (AssistantPrefs.listeningMode(this) == ListeningMode.CONTINUOUS) {
                listenOnce()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        GeminiCommandInterpreter.removeRotationListener(geminiRotationListener)
        silentAudio.restore()
        EmoBrainHub.onIdleStandby()
        handler.removeCallbacksAndMessages(null)
        activeFlowJob?.cancel()
        serviceScope.cancel()
        recognizer?.destroy()
        recognizer = null
        if (::ttsResponder.isInitialized) ttsResponder.shutdown()
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    // ------------------------------------------------------------ mode & overlay helpers

    private fun currentMode(): ListeningMode = AssistantPrefs.listeningMode(this)

    private fun currentLangMode(): VoiceLangMode = AssistantPrefs.voiceLangMode(this)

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
            scheduleNext(150)
        }
    }

    private fun idleOverlayState(): CommandOverlayManager.OverlayState {
        val now = SystemClock.elapsedRealtime()
        val uiBangla = AppLocale.isBangla(this)
        val langMode = currentLangMode()
        return when {
            pttSessionActive -> CommandOverlayManager.OverlayState.Listening("", null, isPtt = true, langMode = langMode)
            currentMode() == ListeningMode.PUSH_TO_TALK ->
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
            if (!pttSessionActive) {
                handler.removeCallbacks(restart)
                recognizer?.cancel()
                recognizer?.destroy()
                recognizer = null
            }
            renderIdleOverlay()
        } else {
            renderIdleOverlay()
            if (recognizer == null) scheduleNext(200)
        }
    }

    private fun beginPttListening() {
        if (!running) return
        if (::ttsResponder.isInitialized) ttsResponder.stop()
        AfkAutoChatAgent.onUserTouchOrTyping(applicationContext)
        paused = false
        pendingCommand = null
        pendingRemainingSteps = null
        pttSessionActive = true
        awakeUntil = SystemClock.elapsedRealtime() + AssistantConfig.AWAKE_WINDOW_MS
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
        if (::ttsResponder.isInitialized) ttsResponder.stop()
        awakeUntil = 0L
        pttSessionActive = false
        pendingCommand = null
        pendingRemainingSteps = null
        EmoBrainHub.onIdleStandby()
        if (currentMode() == ListeningMode.PUSH_TO_TALK) {
            handler.removeCallbacks(restart)
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
        }
        renderIdleOverlay()
    }

    // ------------------------------------------------------------ listening

    private fun scheduleNext(delayMs: Long) {
        handler.removeCallbacks(restart)
        if (!running || paused) return
        val shouldContinue =
            currentMode() == ListeningMode.CONTINUOUS || pttSessionActive || pendingCommand != null
        if (!shouldContinue) {
            renderIdleOverlay()
            return
        }
        handler.postDelayed(restart, delayMs)
    }

    private fun pauseInternal(p: Boolean) {
        paused = p
        if (p) {
            silentAudio.restore()
            handler.removeCallbacks(restart)
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            if (::overlay.isInitialized) overlay.hide()
        } else if (running) {
            renderIdleOverlay()
            if (currentMode() == ListeningMode.CONTINUOUS || pttSessionActive) {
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
                if (bilingualFlip) "en-US" else if (AssistantSetup.isBangla(this)) "bn-BD" else "bn-BD"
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
        }
    }

    private fun listenOnce() {
        val ttsSpeaking = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
        if (!running || paused || geminiInFlight || ttsSpeaking || activeFlowJob?.isActive == true) return
        if (currentMode() == ListeningMode.PUSH_TO_TALK && !pttSessionActive && pendingCommand == null) {
            renderIdleOverlay()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast(AppLocale.pick(this, "Speech recognizer unavailable on this device", "এই ফোনে speech recognizer নেই"))
            stopSelf()
            return
        }
        recognizer?.let {
            try { it.cancel() } catch (_: Exception) {}
            try { it.destroy() } catch (_: Exception) {}
        }
        recognizer = null
        val r = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (e: Exception) {
            AssistantLog.w("createSpeechRecognizer failed", e)
            null
        }
        if (r == null) {
            errorStreak = (errorStreak + 1).coerceAtMost(6)
            scheduleNext(1000L * errorStreak)
            return
        }
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Restore beep streams right after recognizer opens audio focus
                handler.postDelayed({ silentAudio.restore() }, 180L)
                if (pendingCommand == null && activeFlowJob?.isActive != true) {
                    renderIdleOverlay()
                }
            }

            override fun onBeginningOfSpeech() {
                silentAudio.restore()
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                silentAudio.muteBeepStreamsBriefly()
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                if (pendingCommand != null || activeFlowJob?.isActive == true) return
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                if (text.isEmpty()) return

                val now = SystemClock.elapsedRealtime()
                val alreadyAwake = pttSessionActive || now < awakeUntil
                val (woke, rest) = SmartCommandResolver.splitWakeSmart(text)
                if (alreadyAwake || woke) {
                    awakeUntil = maxOf(awakeUntil, now + AssistantConfig.AWAKE_WINDOW_MS)
                    val sec = if (now < awakeUntil) ((awakeUntil - now) / 1000L).toInt().coerceAtLeast(1) else null
                    val display = if (woke) {
                        rest.ifEmpty { AppLocale.pick(this@AssistantListenerService, "Listening…", "শুনছি…") }
                    } else text

                    val isBn = AppLocale.isBangla(this@AssistantListenerService)
                    val liveMatches = LiveCommandSuggester.suggest(display, isBn, maxResults = 3)
                    EmoBrainHub.onPartialHeard(display)
                    overlay.render(
                        CommandOverlayManager.OverlayState.Listening(
                            partialText = display,
                            awakeSec = sec,
                            isPtt = pttSessionActive,
                            suggestions = liveMatches,
                            langMode = currentLangMode()
                        )
                    )
                }
            }

            override fun onError(error: Int) {
                silentAudio.restore()
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    toast(AppLocale.pick(this@AssistantListenerService, "Grant Microphone permission", "মাইক্রোফোন permission দিন"))
                    stopSelf()
                    return
                }
                if (pttSessionActive) {
                    pttSessionActive = false
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        showFeedback(
                            null,
                            null,
                            AppLocale.pick(this@AssistantListenerService, "No speech heard", "কথা শোনা যায়নি"),
                            isSuccess = false,
                            canRetry = true
                        )
                    } else {
                        renderIdleOverlay()
                    }
                    return
                }

                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    errorStreak = 0
                    if (currentLangMode() == VoiceLangMode.AUTO_BILINGUAL) {
                        bilingualFlip = !bilingualFlip
                    }
                } else {
                    errorStreak = (errorStreak + 1).coerceAtMost(6)
                }
                val delay = when (error) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1500L
                    SpeechRecognizer.ERROR_CLIENT -> 700L * (errorStreak.coerceAtLeast(1))
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER -> 3000L
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 250L
                    else -> 500L * errorStreak.coerceAtLeast(1)
                }
                if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    recognizer?.destroy()
                    recognizer = null
                }
                scheduleNext(delay)
            }

            override fun onResults(results: Bundle?) {
                silentAudio.restore()
                errorStreak = 0
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val wasPtt = pttSessionActive
                pttSessionActive = false
                if (list.isEmpty() && wasPtt) {
                    showFeedback(
                        null,
                        null,
                        AppLocale.pick(this@AssistantListenerService, "No speech heard", "কথা শোনা যায়নি"),
                        isSuccess = false,
                        canRetry = true
                    )
                }
                handleResults(list, wasPtt)
                val speakingNow = ::ttsResponder.isInitialized && ttsResponder.isSpeaking.value
                if ((currentMode() == ListeningMode.CONTINUOUS || pendingCommand != null) &&
                    !geminiInFlight && !speakingNow && activeFlowJob?.isActive != true
                ) {
                    scheduleNext(260)
                }
            }
        })

        silentAudio.muteBeepStreamsBriefly()
        try {
            r.startListening(buildSpeechIntent())
        } catch (e: Exception) {
            silentAudio.restore()
            AssistantLog.w("startListening failed", e)
            errorStreak = (errorStreak + 1).coerceAtMost(6)
            scheduleNext(1000L * errorStreak)
        }
    }

    // ------------------------------------------------------------- commands, multi-step plans & Q&A

    private fun handleResults(candidates: List<String>, wasPtt: Boolean) {
        if (candidates.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val isBn = AppLocale.isBangla(this)

        // 1. Pending confirmation voice check
        if (pendingCommand != null) {
            if (handleConfirmationVoice(candidates)) return
            pendingCommand = null
            pendingRemainingSteps = null
        }

        val alreadyAwake = wasPtt || now < awakeUntil
        val fgPkg = AssistantAccessibilityService.instance?.foregroundPackage().orEmpty()
        AssistantMemory.shared.updateScreenContext(fgPkg)
        val activeAppKey = AssistantMemory.appKeyFromPackage(fgPkg)

        // 2. Check wake word across candidates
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

        // Just "Hey EMO" without follow-up words
        if (wokeAny && bestTextAfterWake.isBlank()) {
            awakeUntil = now + AssistantConfig.AWAKE_WINDOW_MS
            EmoBrainHub.onWakeDetected()
            overlay.render(
                CommandOverlayManager.OverlayState.Listening(
                    partialText = AppLocale.pick(this, "Speak…", "বলুন…"),
                    awakeSec = (AssistantConfig.AWAKE_WINDOW_MS / 1000L).toInt(),
                    isPtt = wasPtt,
                    langMode = currentLangMode()
                )
            )
            return
        }

        // 3. Urgent zero-latency hardware/safety controls always bypass AI roundtrip
        val urgentRes = SmartCommandResolver.resolveWithMemory(
            candidates = candidates,
            alreadyAwake = alreadyAwake,
            memory = AssistantMemory.shared,
            foregroundPackage = fgPkg
        )
        val urgentCmd = urgentRes.command
        if (urgentCmd != null && isUrgentLocalCommand(urgentCmd)) {
            awakeUntil = now + AssistantConfig.AWAKE_WINDOW_MS
            dispatchCommand(urgentCmd, urgentRes.heardText, urgentRes.summary)
            return
        }

        // 4. Conversational Jarvis AI Engine (screen-aware + multi-turn memory + TTS)
        val queryText = urgentRes.heardText.ifBlank { bestTextAfterWake }.ifBlank { candidates.first() }
        val liveSuggestions = LiveCommandSuggester.suggest(queryText, isBn, maxResults = 3)
        val screenSnapshot = JarvisScreenContextBuilder.captureFromService(
            AssistantAccessibilityService.instance,
            applicationContext
        )

        if (GeminiConfig.hasKey(applicationContext) && queryText.isNotBlank()) {
            geminiInFlight = true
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
                    langMode = currentLangMode()
                )
            )
            GeminiCommandInterpreter.interpretJarvisTurn(
                ctx = applicationContext,
                spokenText = queryText,
                screenContext = screenSnapshot,
                history = JarvisConversationMemory.snapshot()
            ) { outcome ->
                geminiInFlight = false
                EmoKeyboardCoachHub.clearThinking("jarvis")
                if (!running) return@interpretJarvisTurn
                when (outcome) {
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Tasks -> {
                        awakeUntil = SystemClock.elapsedRealtime() + AssistantConfig.AWAKE_WINDOW_MS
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
                            spokenReply = outcome.spokenReply,
                            keepListening = outcome.keepListening,
                            modelLabel = badge,
                            activeApp = screenSnapshot.appLabel
                        )
                    }
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Reply -> {
                        awakeUntil = SystemClock.elapsedRealtime() + AssistantConfig.AWAKE_WINDOW_MS
                        JarvisConversationMemory.recordTurn(
                            userText = queryText,
                            jarvisReply = outcome.spokenReply,
                            activeApp = screenSnapshot.appLabel
                        )
                        val badge = buildJarvisBadge(outcome.modelUsed, outcome.keyLabelUsed)
                        speakJarvisReply(
                            heardText = queryText,
                            reply = outcome.spokenReply,
                            keepListening = outcome.keepListening,
                            modelLabel = badge
                        )
                    }
                    is GeminiCommandInterpreter.JarvisTurnOutcome.Unavailable -> {
                        if (!runOfflineFallback(candidates, queryText, activeAppKey, urgentRes, liveSuggestions, screenSnapshot)) {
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
        for (c in candidates) {
            val steps = TaskPlanner.planLocal(c, activeAppKey)
            if (steps != null && steps.size >= 2) {
                awakeUntil = now + AssistantConfig.AWAKE_WINDOW_MS
                val reply = GeminiCommandInterpreter.defaultSpokenReply(
                    steps.map { GeminiCommandInterpreter.PlannedStep(it.command, it.labelEn, it.labelBn) },
                    AssistantPrefs.jarvisVoiceStyle(applicationContext)
                )
                executeJarvisTaskPlan(
                    steps = steps,
                    heardText = queryText,
                    spokenReply = reply,
                    keepListening = AssistantPrefs.jarvisFollowUpListenEnabled(applicationContext),
                    modelLabel = "EMO Offline",
                    activeApp = screenSnapshot.appLabel
                )
                return true
            }
        }

        val cmd = resolvedSingle.command ?: return false
        awakeUntil = now + AssistantConfig.AWAKE_WINDOW_MS
        if (cmd is Command.ReadScreen) {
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
            spokenReply = reply,
            keepListening = AssistantPrefs.jarvisFollowUpListenEnabled(applicationContext),
            modelLabel = "EMO Offline",
            activeApp = screenSnapshot.appLabel
        )
        return true
    }

    private fun executeJarvisTaskPlan(
        steps: List<TaskPlanner.TaskStep>,
        heardText: String,
        spokenReply: String,
        keepListening: Boolean,
        modelLabel: String,
        activeApp: String
    ) {
        val isBn = AppLocale.isBangla(this)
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
            if (::ttsResponder.isInitialized) {
                recognizer?.cancel()
                ttsResponder.speak(q) {
                    if (running && pendingCommand != null && !paused) {
                        scheduleNext(200)
                    }
                }
            }
            return
        }

        activeFlowJob?.cancel()
        val total = mutableSteps.size
        EmoBrainHub.onFlowRunning("Jarvis 1/$total")

        activeFlowJob = serviceScope.launch {
            var completedCount = 0
            var readScreenOutput: String? = null
            try {
                for (i in mutableSteps.indices) {
                    val step = mutableSteps[i]
                    mutableSteps[i] = step.copy(status = TaskPlanner.StepStatus.RUNNING)
                    val headerLabel = if (isBn) "Jarvis (${i + 1}/$total)" else "Jarvis (${i + 1}/$total)"
                    overlay.render(
                        CommandOverlayManager.OverlayState.RunningFlow(
                            appLabel = headerLabel,
                            stepStatus = step.label(isBn),
                            steps = mutableSteps.toList()
                        )
                    )
                    val stepResult = if (executor.isAsync(step.command)) {
                        executor.executeAsync(step.command) { prog ->
                            overlay.render(
                                CommandOverlayManager.OverlayState.RunningFlow(
                                    appLabel = headerLabel,
                                    stepStatus = prog,
                                    steps = mutableSteps.toList()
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
                    mutableSteps[i] = step.copy(
                        status = if (ok) TaskPlanner.StepStatus.COMPLETED else TaskPlanner.StepStatus.FAILED,
                        detail = stepResult
                    )
                    if (ok) completedCount++
                    if (i < mutableSteps.lastIndex) {
                        val settleMs = when (step.command) {
                            is Command.OpenApp -> 1300L
                            is Command.InAppSearch, is Command.YoutubeSearch -> 1700L
                            else -> 650L
                        }
                        delay(settleMs)
                    }
                }

                val finalSpoken = readScreenOutput?.takeIf { it.isNotBlank() } ?: if (completedCount == total) {
                    spokenReply
                } else {
                    if (isBn) "বস, সবটুকু করা যায়নি — ${mutableSteps.lastOrNull()?.detail.orEmpty()}"
                    else "Boss, couldn't complete everything — ${mutableSteps.lastOrNull()?.detail.orEmpty()}"
                }
                JarvisConversationMemory.recordTurn(
                    userText = heardText,
                    jarvisReply = finalSpoken,
                    activeApp = activeApp,
                    actionsSummary = mutableSteps.joinToString(", ") { it.label(false) }
                )
                speakJarvisReply(
                    heardText = heardText,
                    reply = finalSpoken,
                    keepListening = keepListening,
                    steps = mutableSteps.toList(),
                    modelLabel = modelLabel
                )
            } catch (_: CancellationException) {
                showFeedback(
                    heardText,
                    null,
                    if (isBn) "টাস্ক থামানো হয়েছে" else "Task plan stopped",
                    isSuccess = false,
                    canRetry = false
                )
            } catch (e: Exception) {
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

    private fun speakJarvisReply(
        heardText: String,
        reply: String,
        keepListening: Boolean,
        steps: List<TaskPlanner.TaskStep> = emptyList(),
        modelLabel: String = "EMO Jarvis"
    ) {
        EmoBrainHub.onCommandSuccess(reply)
        if (::overlay.isInitialized && overlay.isOverlayPermittedAndEnabled()) {
            overlay.renderJarvisWithAutoReset(
                CommandOverlayManager.OverlayState.JarvisSpeaking(
                    heardText = heardText,
                    spokenReply = reply,
                    keepListening = keepListening,
                    steps = steps,
                    modelLabel = modelLabel
                ),
                resetAfterMs = 11_000L
            ) {
                if (running && pendingCommand == null && activeFlowJob?.isActive != true) {
                    EmoBrainHub.onIdleStandby()
                    idleOverlayState()
                } else null
            }
        }

        val followUpEnabled = keepListening && AssistantPrefs.jarvisFollowUpListenEnabled(this)
        if (::ttsResponder.isInitialized) {
            recognizer?.cancel()
            ttsResponder.speak(reply) {
                if (!running || paused || geminiInFlight || activeFlowJob?.isActive == true || pendingCommand != null) {
                    return@speak
                }
                if (followUpEnabled) {
                    awakeUntil = SystemClock.elapsedRealtime() + AssistantConfig.AWAKE_WINDOW_MS
                    if (currentMode() == ListeningMode.PUSH_TO_TALK) {
                        pttSessionActive = true
                    }
                    scheduleNext(260)
                } else if (currentMode() == ListeningMode.CONTINUOUS) {
                    scheduleNext(350)
                }
            }
        } else if (followUpEnabled || currentMode() == ListeningMode.CONTINUOUS) {
            scheduleNext(350)
        }
    }

    // ------------------------------------------------------------- Multi-step sequential execution

    private fun executeTaskPlan(steps: List<TaskPlanner.TaskStep>, heardText: String) {
        val isBn = AppLocale.isBangla(this)
        activeFlowJob?.cancel()
        val mutableSteps = steps.toMutableList()

        // If any step requires confirmation (Call / Messenger send), gate before starting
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
                            steps = mutableSteps.toList()
                        )
                    )

                    val stepResult = if (executor.isAsync(step.command)) {
                        executor.executeAsync(step.command) { prog ->
                            overlay.render(
                                CommandOverlayManager.OverlayState.RunningFlow(
                                    appLabel = headerLabel,
                                    stepStatus = prog,
                                    steps = mutableSteps.toList()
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
                            steps = mutableSteps.toList()
                        )
                    )

                    // Give newly opened apps / searches time to settle before next step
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
                showFeedback(
                    heardText = heardText,
                    summary = mutableSteps.lastOrNull()?.label(isBn),
                    message = summaryMsg,
                    isSuccess = completedCount == total,
                    canRetry = completedCount < total,
                    resetAfterMs = 3600L
                )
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
                if (running && currentMode() == ListeningMode.CONTINUOUS && !paused) {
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

    private fun needsConfirmation(cmd: Command): String? =
        GeminiCommandInterpreter.requiresSafetyConfirmation(this, cmd)

    private fun dispatchCommand(cmd: Command, heardText: String?, summary: String?) {
        val isBn = AppLocale.isBangla(this)
        when (cmd) {
            Command.Sleep -> {
                awakeUntil = 0L
                pendingCommand = null
                pendingRemainingSteps = null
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
        if (::ttsResponder.isInitialized) ttsResponder.stop()
        pendingCommand = null
        pendingSummary = ""
        pendingRemainingSteps = null
        activeFlowJob?.cancel()
        activeFlowJob = null
        awakeUntil = 0L
        pttSessionActive = false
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
            result.contains("could not", ignoreCase = true)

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
            EmoBrainHub.onFlowRunning(label)
            overlay.render(
                CommandOverlayManager.OverlayState.RunningFlow(
                    label,
                    if (isBn) "শুরু হচ্ছে…" else "Starting…"
                )
            )
            activeFlowJob = serviceScope.launch {
                try {
                    val result = executor.executeAsync(cmd) { progress ->
                        overlay.render(CommandOverlayManager.OverlayState.RunningFlow(label, progress))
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
                    if (running && currentMode() == ListeningMode.CONTINUOUS && !paused) {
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
        resetAfterMs: Long = 2800L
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
                    suggestions = suggestions
                ),
                resetAfterMs = resetAfterMs,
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

    private fun startAsForeground(): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "EMO Robot", NotificationManager.IMPORTANCE_LOW)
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
        val contentText = if (isPtt) {
            if (isBn) "Quiet Push-to-Talk চালু — ভাসমান EMO বাটন বা 'বলুন' চাপুন"
            else "Quiet Push-to-Talk active — tap floating EMO or 'Speak'"
        } else {
            if (isBn) "Silent Mic (বাংলা + English) চালু — \"Hey EMO\" বলুন"
            else "Silent Mic (Bangla + English) active — say \"Hey EMO\""
        }

        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        @Suppress("DEPRECATION")
        val n = b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (isBn) "EMO রোবট চালু" else "EMO Robot Active")
            .setContentText(contentText)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_btn_speak_now, if (isBn) "বলুন" else "Speak", pttPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, if (isBn) "বন্ধ করুন" else "Stop", stopPi)
            .setOngoing(true)
            .build()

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
