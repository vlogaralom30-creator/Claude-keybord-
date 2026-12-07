package com.banglakeys.app

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

/**
 * Coordinates Android AudioFocus, Bluetooth/headset/speaker routing, echo-cancelled Voice Activity
 * Detection (VAD) for real-time Barge-In during TTS or task execution, and safe microphone cleanup.
 */
class JarvisAudioSessionManager(context: Context) {

    enum class AudioRoute {
        SPEAKER,
        EARPIECE,
        WIRED_HEADSET,
        BLUETOOTH
    }

    /**
     * Pure-Kotlin PCM energy & adaptive-noise-floor evaluator for deterministic unit testing and
     * real-time AudioRecord VAD frames.
     */
    class BargeInEnergyEvaluator(
        private val minSpeechRms: Float = 0.065f,
        private val requiredConsecutiveFrames: Int = 3,
        private val noiseFloorMargin: Float = 2.15f,
        private val echoGraceFrames: Int = 8
    ) {
        private var frameCount = 0
        private var noiseFloor = 0.018f
        private var consecutiveSpeechFrames = 0

        fun reset() {
            frameCount = 0
            noiseFloor = 0.018f
            consecutiveSpeechFrames = 0
        }

        /**
         * Processes a normalized 0..1 RMS sample and returns true once sustained human speech is
         * detected above the adaptive playback/ambient baseline.
         */
        fun onFrame(rmsNormalized: Float): Boolean {
            frameCount++
            val clamped = rmsNormalized.coerceIn(0f, 1f)
            if (frameCount <= echoGraceFrames) {
                // Calibrate initial baseline during early TTS output without triggering false barge-in
                noiseFloor = (noiseFloor * 0.65f) + (clamped * 0.35f)
                consecutiveSpeechFrames = 0
                return false
            }

            val dynamicThreshold = maxOf(minSpeechRms, noiseFloor * noiseFloorMargin)
            if (clamped >= dynamicThreshold) {
                consecutiveSpeechFrames++
                if (consecutiveSpeechFrames >= requiredConsecutiveFrames) {
                    return true
                }
            } else {
                consecutiveSpeechFrames = 0
                // Slowly adapt floor when quiet
                noiseFloor = (noiseFloor * 0.90f) + (clamped * 0.10f)
            }
            return false
        }

        fun currentThreshold(): Float = maxOf(minSpeechRms, noiseFloor * noiseFloorMargin)
    }

    interface Callbacks {
        fun onAudioFocusLost(isTransient: Boolean, canDuck: Boolean)
        fun onAudioFocusRegained()
        fun onRouteChanged(route: AudioRoute)
        fun onSpeechBargeInDetected()
    }

    private val appCtx = context.applicationContext
    private val audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _currentRoute = MutableStateFlow(AudioRoute.SPEAKER)
    val currentRoute: StateFlow<AudioRoute> = _currentRoute.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _bargeInMonitoring = MutableStateFlow(false)
    val bargeInMonitoring: StateFlow<Boolean> = _bargeInMonitoring.asStateFlow()

    private val _hasAudioFocus = MutableStateFlow(false)
    val hasAudioFocus: StateFlow<Boolean> = _hasAudioFocus.asStateFlow()

    @Volatile private var callbacks: Callbacks? = null
    @Volatile private var focusRequest: AudioFocusRequest? = null
    @Volatile private var monitorThread: Thread? = null
    @Volatile private var monitorReleaseLatch: java.util.concurrent.CountDownLatch? = null
    @Volatile private var monitorStopRequested = false
    @Volatile private var deviceCallbackRegistered = false
    @Volatile private var noisyReceiverRegistered = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                _hasAudioFocus.value = false
                stopBargeInMonitor()
                mainHandler.post { callbacks?.onAudioFocusLost(isTransient = false, canDuck = false) }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                _hasAudioFocus.value = false
                stopBargeInMonitor()
                mainHandler.post { callbacks?.onAudioFocusLost(isTransient = true, canDuck = false) }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                mainHandler.post { callbacks?.onAudioFocusLost(isTransient = true, canDuck = true) }
            }
            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                _hasAudioFocus.value = true
                mainHandler.post { callbacks?.onAudioFocusRegained() }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRoute()
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    refreshAudioRoute()
                    // Pause active speech output smoothly when headphones/Bluetooth disconnect
                    mainHandler.post { callbacks?.onAudioFocusLost(isTransient = true, canDuck = false) }
                }
                AudioManager.ACTION_HEADSET_PLUG -> {
                    refreshAudioRoute()
                }
            }
        }
    }

    fun attach(callbacks: Callbacks) {
        this.callbacks = callbacks
        registerRouteObservers()
        refreshAudioRoute()
    }

    fun detach() {
        stopBargeInMonitor()
        abandonAudioFocus()
        unregisterRouteObservers()
        callbacks = null
    }

    fun requestVoiceFocus(): Boolean {
        val am = audioManager ?: return true
        val granted = if (Build.VERSION.SDK_INT >= 26) {
            val existing = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(existing) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        _hasAudioFocus.value = granted
        return granted
    }

    fun abandonAudioFocus() {
        val am = audioManager
        if (am != null) {
            if (Build.VERSION.SDK_INT >= 26) {
                focusRequest?.let { req ->
                    runCatching { am.abandonAudioFocusRequest(req) }
                }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        }
        _hasAudioFocus.value = false
    }

    fun isPhoneCallActive(): Boolean {
        val am = audioManager ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_RINGTONE
    }

    fun setSpeakerphone(enabled: Boolean): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val devices = am.availableCommunicationDevices
                val target = if (enabled) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                }
                val ok = if (target != null) am.setCommunicationDevice(target) else false
                refreshAudioRoute()
                ok
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = enabled
                refreshAudioRoute()
                true
            }
        }.getOrDefault(false)
    }

    fun refreshAudioRoute(): AudioRoute {
        val am = audioManager
        val route = if (am == null) {
            AudioRoute.SPEAKER
        } else if (Build.VERSION.SDK_INT >= 23) {
            val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
            when {
                outputs.any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                } -> AudioRoute.BLUETOOTH
                outputs.any {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                } -> AudioRoute.WIRED_HEADSET
                @Suppress("DEPRECATION")
                !am.isSpeakerphoneOn && am.mode == AudioManager.MODE_IN_COMMUNICATION -> AudioRoute.EARPIECE
                else -> AudioRoute.SPEAKER
            }
        } else {
            @Suppress("DEPRECATION")
            when {
                am.isBluetoothA2dpOn || am.isBluetoothScoOn -> AudioRoute.BLUETOOTH
                am.isWiredHeadsetOn -> AudioRoute.WIRED_HEADSET
                else -> AudioRoute.SPEAKER
            }
        }
        val prev = _currentRoute.value
        _currentRoute.value = route
        if (prev != route) {
            mainHandler.post { callbacks?.onRouteChanged(route) }
        }
        return route
    }

    /**
     * Starts an echo-cancelled low-footprint PCM monitor ONLY while Jarvis is speaking or executing
     * a task during an active voice session so the user can interrupt by speaking naturally.
     */
    @SuppressLint("MissingPermission")
    fun startBargeInMonitor(isVoiceSessionActive: Boolean) {
        if (!isVoiceSessionActive || !AssistantSetup.hasMic(appCtx) || isPhoneCallActive()) return
        if (!AssistantPrefs.jarvisBargeInEnabled(appCtx)) return
        if (monitorThread?.isAlive == true) return

        monitorStopRequested = false
        val releaseLatch = java.util.concurrent.CountDownLatch(1)
        monitorReleaseLatch = releaseLatch
        val thread = Thread {
            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                _bargeInMonitoring.value = false
                releaseLatch.countDown()
                return@Thread
            }
            val frameSamples = 320 // 20ms @ 16kHz
            val bufferSize = maxOf(minBuf, frameSamples * 4)
            var record: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            var ns: NoiseSuppressor? = null

            try {
                // VOICE_COMMUNICATION enables platform hardware AEC + AGC + NS when available
                record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    record = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSize
                    )
                }
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    _bargeInMonitoring.value = false
                    return@Thread
                }

                val sessionId = record.audioSessionId
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = runCatching { AcousticEchoCanceler.create(sessionId)?.apply { enabled = true } }.getOrNull()
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = runCatching { NoiseSuppressor.create(sessionId)?.apply { enabled = true } }.getOrNull()
                }

                // Slightly higher threshold over speakerphone to avoid TTS bleed, tighter with headset
                val route = _currentRoute.value
                val threshold = when (route) {
                    AudioRoute.BLUETOOTH, AudioRoute.WIRED_HEADSET -> 0.048f
                    else -> 0.085f
                }
                val evaluator = BargeInEnergyEvaluator(
                    minSpeechRms = threshold,
                    requiredConsecutiveFrames = 3,
                    noiseFloorMargin = 2.2f,
                    echoGraceFrames = 9
                )

                val pcm = ShortArray(frameSamples)
                record.startRecording()
                _bargeInMonitoring.value = true

                while (!monitorStopRequested && !Thread.currentThread().isInterrupted) {
                    val read = record.read(pcm, 0, pcm.size)
                    if (read <= 0) continue
                    val rms = computeNormalizedRms(pcm, read)
                    _audioLevel.value = rms
                    if (evaluator.onFrame(rms)) {
                        monitorStopRequested = true
                        _audioLevel.value = 0f
                        _bargeInMonitoring.value = false
                        mainHandler.post { callbacks?.onSpeechBargeInDetected() }
                        break
                    }
                }
            } catch (_: Throwable) {
                // Hardware AudioRecord contention or focus preemption: fail silently without crashing
            } finally {
                _audioLevel.value = 0f
                _bargeInMonitoring.value = false
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                runCatching {
                    if (record?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                }
                runCatching { record?.release() }
                releaseLatch.countDown()
            }
        }.apply {
            name = "JarvisBargeInVad"
            isDaemon = true
        }
        monitorThread = thread
        thread.start()
    }

    fun stopBargeInMonitor(waitForRelease: Boolean = false, timeoutMs: Long = 320L) {
        monitorStopRequested = true
        val t = monitorThread
        val latch = monitorReleaseLatch
        t?.interrupt()
        if (waitForRelease && t != null && t.isAlive && latch != null) {
            runCatching { latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
        monitorThread = null
        if (latch?.count == 0L) {
            monitorReleaseLatch = null
        }
        _bargeInMonitoring.value = false
        _audioLevel.value = 0f
    }

    /**
     * Stops the barge-in VAD monitor and invokes [onReleased] on the main looper only AFTER
     * [AudioRecord] has finished stopping and releasing hardware mic resources.
     */
    fun stopBargeInMonitorAndThen(timeoutMs: Long = 400L, onReleased: () -> Unit) {
        monitorStopRequested = true
        val t = monitorThread
        val latch = monitorReleaseLatch
        t?.interrupt()
        monitorThread = null
        _bargeInMonitoring.value = false
        _audioLevel.value = 0f
        if (t == null || !t.isAlive || latch == null || latch.count == 0L) {
            monitorReleaseLatch = null
            onReleased()
            return
        }
        Thread {
            runCatching { latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
            mainHandler.post {
                if (monitorReleaseLatch === latch && latch.count == 0L) {
                    monitorReleaseLatch = null
                }
                onReleased()
            }
        }.apply {
            name = "JarvisVadJoin"
            isDaemon = true
            start()
        }
    }

    fun updateLiveRmsDb(rmsdB: Float) {
        // Map SpeechRecognizer's [-2..10] dB range cleanly into 0..1 UI meter
        _audioLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
    }

    private fun registerRouteObservers() {
        val am = audioManager
        if (am != null && Build.VERSION.SDK_INT >= 23 && !deviceCallbackRegistered) {
            runCatching {
                am.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
                deviceCallbackRegistered = true
            }
        }
        if (!noisyReceiverRegistered) {
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                    addAction(AudioManager.ACTION_HEADSET_PLUG)
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    appCtx.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    appCtx.registerReceiver(noisyReceiver, filter)
                }
                noisyReceiverRegistered = true
            }
        }
    }

    private fun unregisterRouteObservers() {
        val am = audioManager
        if (am != null && Build.VERSION.SDK_INT >= 23 && deviceCallbackRegistered) {
            runCatching { am.unregisterAudioDeviceCallback(audioDeviceCallback) }
            deviceCallbackRegistered = false
        }
        if (noisyReceiverRegistered) {
            runCatching { appCtx.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
    }

    companion object {
        fun computeNormalizedRms(samples: ShortArray, length: Int = samples.size): Float {
            if (length <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until length) {
                val v = samples[i].toDouble() / Short.MAX_VALUE.toDouble()
                sumSq += v * v
            }
            return sqrt(sumSq / length).toFloat().coerceIn(0f, 1f)
        }
    }
}
