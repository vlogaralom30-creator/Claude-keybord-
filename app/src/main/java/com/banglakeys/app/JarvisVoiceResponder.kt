package com.banglakeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Natural spoken feedback engine for EMO Jarvis powered by Android [TextToSpeech].
 * Supports Bangla (`bn-BD`/`bn-IN`), Banglish (`en-IN` / natural cadence), and English (`en-US`),
 * safely coordinates with SpeechRecognizer to avoid microphone self-echo, and triggers
 * follow-up listening cleanly once speech completes.
 */
class JarvisVoiceResponder(context: Context) {

    private val appCtx = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready: Boolean = false
    @Volatile private var initFailed: Boolean = false
    @Volatile private var activeUtteranceId: String? = null

    private data class PendingSpeech(
        val text: String,
        val onStart: (() -> Unit)?,
        val onDone: (() -> Unit)?,
    )

    @Volatile private var pendingSpeech: PendingSpeech? = null
    @Volatile private var currentDoneCallback: (() -> Unit)? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        try {
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    initFailed = false
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                _isSpeaking.value = true
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                finishUtterance()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                finishUtterance()
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId == activeUtteranceId) {
                                finishUtterance()
                            }
                        }
                    })
                    val queued = pendingSpeech
                    pendingSpeech = null
                    if (queued != null) {
                        speakInternal(queued.text, queued.onStart, queued.onDone)
                    }
                } else {
                    ready = false
                    initFailed = true
                    val queued = pendingSpeech
                    pendingSpeech = null
                    queued?.onDone?.let { cb -> mainHandler.post { cb() } }
                }
            }
        } catch (_: Throwable) {
            ready = false
            initFailed = true
        }
    }

    fun speak(
        rawText: String,
        forceSpeak: Boolean = false,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        if (!forceSpeak && !AssistantPrefs.jarvisVoiceReplyEnabled(appCtx)) {
            onDone?.let { mainHandler.post { it() } }
            return
        }
        val cleaned = cleanForSpeech(rawText)
        if (cleaned.isBlank()) {
            onDone?.let { mainHandler.post { it() } }
            return
        }

        if (initFailed) {
            onDone?.let { mainHandler.post { it() } }
            return
        }

        if (!ready || tts == null) {
            pendingSpeech = PendingSpeech(cleaned, onStart, onDone)
            return
        }

        speakInternal(cleaned, onStart, onDone)
    }

    private fun speakInternal(
        cleaned: String,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
    ) {
        val engine = tts ?: run {
            onDone?.let { mainHandler.post { it() } }
            return
        }
        applyPreferredLocale(engine, cleaned)
        engine.setSpeechRate(AssistantPrefs.jarvisSpeechRate(appCtx))
        engine.setPitch(1.03f)

        val uttId = "jarvis_${UUID.randomUUID()}"
        activeUtteranceId = uttId
        currentDoneCallback = onDone
        _isSpeaking.value = true
        onStart?.let { mainHandler.post { it() } }

        val res = try {
            engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, uttId)
        } catch (_: Throwable) {
            TextToSpeech.ERROR
        }

        if (res == TextToSpeech.ERROR) {
            finishUtterance()
        } else {
            // Failsafe timeout in case TTS engine silently drops utterance callback
            mainHandler.postDelayed({
                if (activeUtteranceId == uttId) {
                    finishUtterance()
                }
            }, (cleaned.length * 95L + 3200L).coerceIn(3500L, 16_000L))
        }
    }

    private fun finishUtterance() {
        val cb = currentDoneCallback
        currentDoneCallback = null
        activeUtteranceId = null
        _isSpeaking.value = false
        if (cb != null) {
            mainHandler.post { cb() }
        }
    }

    private fun applyPreferredLocale(engine: TextToSpeech, text: String) {
        val hasBanglaScript = text.any { it in '\u0980'..'\u09FF' }
        val style = AssistantPrefs.jarvisVoiceStyle(appCtx)
        val candidates = when {
            hasBanglaScript || style == JarvisVoiceStyle.BANGLA_BOSS -> listOf(
                Locale.forLanguageTag("bn-BD"),
                Locale.forLanguageTag("bn-IN"),
                Locale.forLanguageTag("en-IN"),
                Locale.US,
            )
            style == JarvisVoiceStyle.BANGLISH_BOSS -> listOf(
                Locale.forLanguageTag("en-IN"),
                Locale.forLanguageTag("en-GB"),
                Locale.US,
            )
            else -> listOf(
                Locale.US,
                Locale.forLanguageTag("en-GB"),
                Locale.forLanguageTag("en-IN"),
            )
        }
        for (locale in candidates) {
            val availability = try {
                engine.isLanguageAvailable(locale)
            } catch (_: Throwable) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                try {
                    engine.language = locale
                } catch (_: Throwable) {
                }
                return
            }
        }
    }

    fun stop() {
        pendingSpeech = null
        currentDoneCallback = null
        activeUtteranceId = null
        _isSpeaking.value = false
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ready = false
    }

    fun testVoice() {
        val sample = when (AssistantPrefs.jarvisVoiceStyle(appCtx)) {
            JarvisVoiceStyle.BANGLISH_BOSS ->
                "Hello Boss! Ami EMO Jarvis, apnar mobile control ready. Ki korte hobe bolen!"
            JarvisVoiceStyle.BANGLA_BOSS ->
                "হ্যালো বস! আমি ইমো জার্ভিস, আপনার মোবাইল কন্ট্রোল করতে প্রস্তুত। কী করতে হবে বলুন!"
            JarvisVoiceStyle.ENGLISH_JARVIS ->
                "Hello Boss! EMO Jarvis is online and ready to control your mobile."
        }
        speak(sample, forceSpeak = true)
    }

    companion object {
        private val MARKDOWN_REGEX = Regex("""[*_`#~|>]+""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        /** Strips emojis & markdown tokens so Android TTS reads cleanly without awkward symbol names. */
        fun cleanForSpeech(raw: String): String {
            if (raw.isBlank()) return ""
            val sb = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val cp = raw.codePointAt(i)
                val charCount = Character.charCount(cp)
                val isEmojiOrPictograph =
                    (cp in 0x1F300..0x1FAFF) ||
                        (cp in 0x2600..0x27BF) ||
                        (cp == 0xFE0F) ||
                        (cp == 0x200D)
                if (!isEmojiOrPictograph) {
                    sb.appendCodePoint(cp)
                }
                i += charCount
            }
            return sb.toString()
                .replace(MARKDOWN_REGEX, "")
                .replace(" — ", ", ")
                .replace("—", ", ")
                .replace("→", " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }
}
