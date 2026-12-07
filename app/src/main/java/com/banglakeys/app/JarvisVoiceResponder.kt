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
 * Supports:
 * - Bilingual Bangla (`bn-BD`/`bn-IN`), Banglish (`en-IN` / natural cadence), and English (`en-US`).
 * - Sentence-chunked queuing (`QUEUE_FLUSH` first chunk, `QUEUE_ADD` rest) for low first-byte latency.
 * - Instant `bargeInStop()` truncation returning the spoken vs remaining chunks so conversation memory
 *   stays accurate when interrupted mid-sentence.
 */
class JarvisVoiceResponder(
    context: Context,
    private val audioSessionManager: JarvisAudioSessionManager? = null
) {

    data class InterruptedSpeechSummary(
        val wasSpeaking: Boolean,
        val spokenPortion: String,
        val remainingPortion: String
    )

    private val appCtx = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready: Boolean = false
    @Volatile private var initFailed: Boolean = false
    @Volatile private var activeTurnPrefix: String? = null
    @Volatile private var activeChunks: List<String> = emptyList()
    @Volatile private var currentChunkIndex: Int = 0
    @Volatile private var activeTimeoutRunnable: Runnable? = null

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
                            val idx = parseChunkIndex(utteranceId)
                            if (idx >= 0) {
                                currentChunkIndex = idx
                                _isSpeaking.value = true
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            val prefix = activeTurnPrefix ?: return
                            if (utteranceId == null || !utteranceId.startsWith(prefix)) return
                            val idx = parseChunkIndex(utteranceId)
                            if (idx >= activeChunks.lastIndex) {
                                finishUtterance()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            val prefix = activeTurnPrefix ?: return
                            if (utteranceId != null && utteranceId.startsWith(prefix)) {
                                finishUtterance()
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            val prefix = activeTurnPrefix ?: return
                            if (utteranceId != null && utteranceId.startsWith(prefix)) {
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

    private fun parseChunkIndex(utteranceId: String?): Int {
        val prefix = activeTurnPrefix ?: return -1
        if (utteranceId == null || !utteranceId.startsWith(prefix)) return -1
        return utteranceId.removePrefix("${prefix}_").toIntOrNull() ?: -1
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
        cancelPendingTimeout()
        audioSessionManager?.requestVoiceFocus()
        applyPreferredLocale(engine, cleaned)
        engine.setSpeechRate(AssistantPrefs.jarvisSpeechRate(appCtx))
        engine.setPitch(1.03f)

        val chunks = splitIntoSpeakableChunks(cleaned)
        val turnPrefix = "jarvis_${UUID.randomUUID().toString().take(12)}"
        activeTurnPrefix = turnPrefix
        activeChunks = chunks
        currentChunkIndex = 0
        currentDoneCallback = onDone
        _isSpeaking.value = true
        onStart?.let { mainHandler.post { it() } }

        var anyFailed = false
        for ((index, chunk) in chunks.withIndex()) {
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val uttId = "${turnPrefix}_$index"
            val res = try {
                engine.speak(chunk, mode, null, uttId)
            } catch (_: Throwable) {
                TextToSpeech.ERROR
            }
            if (res == TextToSpeech.ERROR && index == 0) {
                anyFailed = true
                break
            }
        }

        if (anyFailed) {
            finishUtterance()
        } else {
            val failsafe = Runnable {
                if (activeTurnPrefix == turnPrefix) {
                    finishUtterance()
                }
            }
            activeTimeoutRunnable = failsafe
            mainHandler.postDelayed(
                failsafe,
                (cleaned.length * 95L + 3600L).coerceIn(3800L, 22_000L)
            )
        }
    }

    private fun cancelPendingTimeout() {
        activeTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        activeTimeoutRunnable = null
    }

    private fun finishUtterance() {
        cancelPendingTimeout()
        val cb = currentDoneCallback
        currentDoneCallback = null
        activeTurnPrefix = null
        activeChunks = emptyList()
        currentChunkIndex = 0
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

    /**
     * Immediately halts current TTS synthesis & queued sentences due to user barge-in or cancel,
     * suppresses stale `onDone` completion callbacks, and returns what was spoken vs truncated.
     */
    fun bargeInStop(): InterruptedSpeechSummary {
        val wasSpeaking = _isSpeaking.value || pendingSpeech != null
        val chunks = activeChunks
        val idx = currentChunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
        val spoken = if (chunks.isNotEmpty()) {
            chunks.subList(0, (idx + 1).coerceAtMost(chunks.size)).joinToString(" ").trim()
        } else {
            ""
        }
        val remaining = if (chunks.isNotEmpty() && idx + 1 < chunks.size) {
            chunks.subList(idx + 1, chunks.size).joinToString(" ").trim()
        } else {
            ""
        }
        stop()
        return InterruptedSpeechSummary(
            wasSpeaking = wasSpeaking,
            spokenPortion = spoken,
            remainingPortion = remaining
        )
    }

    fun stop() {
        cancelPendingTimeout()
        pendingSpeech = null
        currentDoneCallback = null
        activeTurnPrefix = null
        activeChunks = emptyList()
        currentChunkIndex = 0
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
        private val SENTENCE_SPLIT_REGEX = Regex("""(?<=[.!?।])\s+""")

        /**
         * Splits speech into natural sentence chunks so TTS starts immediately on the first clause
         * and supports clean mid-reply truncation if the user interrupts.
         */
        fun splitIntoSpeakableChunks(cleanedText: String, maxChunkChars: Int = 110): List<String> {
            val trimmed = cleanedText.trim()
            if (trimmed.isEmpty()) return emptyList()
            val rawSentences = trimmed.split(SENTENCE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
            if (rawSentences.isEmpty()) return listOf(trimmed)
            val result = mutableListOf<String>()
            for (s in rawSentences) {
                if (s.length <= maxChunkChars) {
                    result.add(s)
                } else {
                    // Further split long clauses on commas/semicolons
                    val parts = s.split(Regex("""(?<=[,;—])\s+"""))
                    val buf = StringBuilder()
                    for (p in parts) {
                        if (buf.isNotEmpty() && buf.length + p.length + 1 > maxChunkChars) {
                            result.add(buf.toString().trim())
                            buf.clear()
                        }
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(p)
                    }
                    if (buf.isNotEmpty()) result.add(buf.toString().trim())
                }
            }
            return result
        }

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
