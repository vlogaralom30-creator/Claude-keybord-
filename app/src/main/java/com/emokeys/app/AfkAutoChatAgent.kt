package com.emokeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.FaceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Smart Human-Like AFK Auto-Chat Agent (Universal Chat App Support):
 *  - Works across 18+ known messengers + any smart-detected chat app UI.
 *  - Scrolls up & down cleanly on new chats or topic gaps via [ThreadContextReader] to understand
 *    earlier + new messages chronologically.
 *  - Adapts to situational mood (Fun, Serious, Sad, Motivation, Casual) with natural occasional emojis.
 *  - Defaults to authentic Bangla/Banglish for Bengali users while matching any partner language.
 *  - Anti-loop fingerprinting + instant Auto-Stop on user touch/typing.
 */
object AfkAutoChatAgent {

    enum class AwayReasonPreset(
        val id: String,
        val labelEn: String,
        val labelBn: String,
        val promptContext: String
    ) {
        WASHROOM(
            id = "washroom",
            labelEn = "Washroom",
            labelBn = "ওয়াশরুমে",
            promptContext = "went to the washroom for a couple minutes"
        ),
        EATING(
            id = "eating",
            labelEn = "Eating",
            labelBn = "খাচ্ছি",
            promptContext = "is having food / meal right now"
        ),
        BUSY(
            id = "busy",
            labelEn = "Busy 5m",
            labelBn = "ব্যস্ত ৫মি",
            promptContext = "stepped away briefly / busy for 5 minutes"
        ),
        DRIVING(
            id = "driving",
            labelEn = "Outside",
            labelBn = "বাইরে",
            promptContext = "is outside / commuting for a few minutes"
        )
    }

    enum class AfkTone(
        val labelEn: String,
        val labelBn: String,
        val promptHint: String
    ) {
        MATCH_CHAT(
            labelEn = "Banglish / Match",
            labelBn = "চ্যাট অনুযায়ী",
            promptHint = "Match the other person's exact language (Banglish, Bangla, English, Hindi, etc.); default to natural Bangladeshi Banglish or Bangla if mixed or short."
        ),
        BANGLISH(
            labelEn = "Banglish",
            labelBn = "বাংলিশ",
            promptHint = "Reply in natural casual Romanized Bangladeshi Banglish like 'hum achi ektu w8 koro'"
        ),
        BANGLA(
            labelEn = "বাংলা",
            labelBn = "বাংলা",
            promptHint = "Reply in warm, everyday spoken Bengali script (never formal AI Bangla)"
        ),
        ENGLISH(
            labelEn = "English",
            labelBn = "English",
            promptHint = "Reply in friendly, brief casual English"
        ),
        HINDI_URDU(
            labelEn = "Hindi / Urdu",
            labelBn = "হিন্দি / উর্দু",
            promptHint = "Reply in natural casual Hindi/Hinglish or Urdu matching the partner"
        ),
        MULTI_LANG(
            labelEn = "Multi-Lang Auto",
            labelBn = "সকল ভাষা অটো",
            promptHint = "Detect any global language in the thread and reply in natural casual texting tone in that same language"
        )
    }

    enum class AfkPhase {
        IDLE,
        WATCHING,
        READING_HISTORY,
        WAITING_DELAY,
        THINKING_GEMINI,
        SENDING
    }

    data class AfkState(
        val enabled: Boolean = false,
        val preset: AwayReasonPreset = AwayReasonPreset.WASHROOM,
        val customNote: String = "",
        val tone: AfkTone = AfkTone.MATCH_CHAT,
        val moodPreference: AutoReplyIntelligence.MoodPreference = AutoReplyIntelligence.MoodPreference.AUTO_ADAPTIVE,
        val detectedMood: AutoReplyIntelligence.ConversationMood = AutoReplyIntelligence.ConversationMood.CASUAL_WARM,
        val detectedLanguage: AutoReplyIntelligence.DetectedLanguage = AutoReplyIntelligence.DetectedLanguage.BANGLISH,
        val allChatAppsEnabled: Boolean = true,
        val scrollHistoryEnabled: Boolean = true,
        val isUniversalApp: Boolean = false,
        val historyMessagesRead: Int = 0,
        val phase: AfkPhase = AfkPhase.IDLE,
        val activeAppLabel: String = "",
        val partnerName: String = "",
        val countdownSec: Int = 0,
        val lastIncoming: String = "",
        val lastReplySent: String = "",
        val repliesSentCount: Int = 0,
        val maxRepliesPerSession: Int = 15,
        val lastError: String = "",
        val lastErrorStep: String = "",
        val retryCount: Int = 0
    ) {
        fun reasonDisplay(isBn: Boolean): String {
            val custom = customNote.trim()
            return if (custom.isNotEmpty()) custom else if (isBn) preset.labelBn else preset.labelEn
        }

        fun reasonPrompt(): String =
            customNote.trim().takeIf { it.isNotEmpty() } ?: preset.promptContext

        fun statusPillLabel(isBn: Boolean): String {
            if (lastError.isNotBlank()) {
                return if (isBn) "! AFK·রিট্রাই" else "! AFK·Retry"
            }
            if (!enabled) return "AFK"
            return when (phase) {
                AfkPhase.READING_HISTORY -> if (isBn) "●পড়ছে" else "●Reading"
                AfkPhase.WAITING_DELAY -> "●${countdownSec.coerceAtLeast(1)}s"
                AfkPhase.THINKING_GEMINI -> if (isBn) "●ভাবছে" else "●Typing"
                AfkPhase.SENDING -> if (isBn) "●পাঠাচ্ছে" else "●Sending"
                else -> "●${reasonDisplay(isBn).take(8)}"
            }
        }
    }

    private const val PREFS_NAME = "bk_afk_agent"
    private const val KEY_PRESET = "away_preset"
    private const val KEY_CUSTOM = "away_custom"
    private const val KEY_TONE = "away_tone"
    private const val KEY_MOOD_PREF = "away_mood_pref"
    private const val KEY_ALL_CHAT = "away_all_chat"
    private const val KEY_SCROLL_HIST = "away_scroll_history"

    private const val MIN_DELAY_SHORT_MS = 2200L
    private const val MAX_DELAY_SHORT_MS = 3400L
    private const val MIN_DELAY_THOUGHTFUL_MS = 3200L
    private const val MAX_DELAY_THOUGHTFUL_MS = 4800L
    private const val FAST_MIN_DELAY_SHORT_MS = 850L
    private const val FAST_MAX_DELAY_SHORT_MS = 1400L
    private const val FAST_MIN_DELAY_THOUGHTFUL_MS = 1300L
    private const val FAST_MAX_DELAY_THOUGHTFUL_MS = 2050L

    private val handler = Handler(Looper.getMainLooper())
    private val sessionSeq = AtomicLong(1L)

    private val _state = MutableStateFlow(AfkState())
    val state: StateFlow<AfkState> = _state.asStateFlow()

    private val sentFingerprints = LinkedHashSet<String>()
    private val handledIncomingKeys = LinkedHashSet<String>()
    private val recentSentReplies = ArrayList<String>()
    private val threadCache = HashMap<String, ThreadContextReader.ThreadDigest>()
    private var pendingIncomingKey: String? = null
    private val failedAttempts = HashMap<String, Int>()
    private val failedCooldownUntil = HashMap<String, Long>()

    private var delayTickRunnable: Runnable? = null
    private var deferredInspectRunnable: Runnable? = null
    private var lastInspectedAtMs = 0L

    fun isEnabled(): Boolean = _state.value.enabled

    fun loadSavedConfig(ctx: Context): AfkState {
        val p = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val presetId = p.getString(KEY_PRESET, AwayReasonPreset.WASHROOM.id)
        val preset = AwayReasonPreset.values().firstOrNull { it.id == presetId } ?: AwayReasonPreset.WASHROOM
        val custom = p.getString(KEY_CUSTOM, "") ?: ""
        val toneName = p.getString(KEY_TONE, AfkTone.MATCH_CHAT.name)
        val tone = AfkTone.values().firstOrNull { it.name == toneName } ?: AfkTone.MATCH_CHAT
        val moodId = p.getString(KEY_MOOD_PREF, AutoReplyIntelligence.MoodPreference.AUTO_ADAPTIVE.id)
        val moodPref = AutoReplyIntelligence.MoodPreference.values().firstOrNull { it.id == moodId }
            ?: AutoReplyIntelligence.MoodPreference.AUTO_ADAPTIVE
        val allChat = p.getBoolean(KEY_ALL_CHAT, true)
        val scrollHist = p.getBoolean(KEY_SCROLL_HIST, true)

        val cur = _state.value.copy(
            preset = preset,
            customNote = custom,
            tone = tone,
            moodPreference = moodPref,
            allChatAppsEnabled = allChat,
            scrollHistoryEnabled = scrollHist
        )
        _state.value = cur
        return cur
    }

    fun selectPreset(ctx: Context, preset: AwayReasonPreset, customNote: String? = null) {
        val p = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val finalCustom = customNote ?: if (customNote == null) "" else _state.value.customNote
        p.edit()
            .putString(KEY_PRESET, preset.id)
            .putString(KEY_CUSTOM, finalCustom)
            .apply()
        _state.value = _state.value.copy(preset = preset, customNote = finalCustom)
    }

    fun setCustomAwayNote(ctx: Context, customNote: String) {
        val clean = customNote.trim().take(60)
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_CUSTOM, clean).apply()
        _state.value = _state.value.copy(customNote = clean)
    }

    fun cyclePreset(ctx: Context) {
        val cur = _state.value.preset
        val all = AwayReasonPreset.values()
        val next = all[(all.indexOf(cur) + 1) % all.size]
        selectPreset(ctx, next)
    }

    fun selectTone(ctx: Context, tone: AfkTone) {
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_TONE, tone.name).apply()
        _state.value = _state.value.copy(tone = tone)
    }

    fun selectMoodPreference(ctx: Context, pref: AutoReplyIntelligence.MoodPreference) {
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MOOD_PREF, pref.id).apply()
        val nextDetected = pref.toMoodOrNull() ?: _state.value.detectedMood
        _state.value = _state.value.copy(moodPreference = pref, detectedMood = nextDetected)
    }

    fun setAllChatAppsEnabled(ctx: Context, enabled: Boolean) {
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ALL_CHAT, enabled).apply()
        _state.value = _state.value.copy(allChatAppsEnabled = enabled)
    }

    fun setScrollHistoryEnabled(ctx: Context, enabled: Boolean) {
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SCROLL_HIST, enabled).apply()
        _state.value = _state.value.copy(scrollHistoryEnabled = enabled)
    }

    fun toggle(ctx: Context): Boolean {
        return if (_state.value.enabled) {
            disarm(ctx, showToast = true)
            false
        } else {
            arm(ctx)
        }
    }

    fun arm(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        val summary = GeminiConfig.poolSummary(appCtx)
        if (!GeminiConfig.hasKey(appCtx) && summary.totalUserKeys == 0) {
            if (AssistantPrefs.emoKeyboardCoachEnabled(appCtx)) {
                EmoKeyboardCoachHub.reportMissingSetting(EmoKeyboardCoachHub.MissingSettingKind.API_KEY)
            }
            Toast.makeText(
                appCtx,
                AppLocale.pick(
                    appCtx,
                    "Add a Gemini or BluesMinds API key in API Vault before starting Auto-Reply",
                    "অটো-রিপ্লাই চালু করতে আগে API Vault-এ Gemini বা BluesMinds key যোগ করুন"
                ),
                Toast.LENGTH_LONG
            ).show()
            return false
        }

        loadSavedConfig(appCtx)
        cancelPendingDelay()
        sessionSeq.incrementAndGet()
        sentFingerprints.clear()
        handledIncomingKeys.clear()
        recentSentReplies.clear()
        threadCache.clear()
        pendingIncomingKey = null
        failedAttempts.clear()
        failedCooldownUntil.clear()
        lastInspectedAtMs = 0L

        val a11yOn = AssistantSetup.isAccessibilityOn(appCtx)
        val initialErr = if (a11yOn) "" else AppLocale.pick(
            appCtx,
            "Enable EMO Accessibility Service for Auto-Reply",
            "অটো-রিপ্লাই চালাতে EMO Accessibility চালু করুন"
        )
        val initialErrStep = if (a11yOn) "" else "Accessibility"

        val cur = _state.value
        _state.value = cur.copy(
            enabled = true,
            phase = AfkPhase.WATCHING,
            countdownSec = 0,
            historyMessagesRead = 0,
            isUniversalApp = false,
            lastIncoming = "",
            lastReplySent = "",
            repliesSentCount = 0,
            lastError = initialErr,
            lastErrorStep = initialErrStep,
            retryCount = 0
        )

        EmoBrainHub.express(
            face = FaceId.SMILE,
            speech = AppLocale.pick(
                appCtx,
                "Smart Auto-Reply ON (${cur.reasonDisplay(false)})",
                "স্মার্ট অটো-রিপ্লাই চালু (${cur.reasonDisplay(true)})"
            ),
            forceSpeech = true
        )

        AssistantAccessibilityService.instance?.let { svc ->
            handler.post { onAccessibilityScreenChanged(svc) }
        }
        return true
    }

    fun retryNow(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!_state.value.enabled) {
            arm(appCtx)
            return
        }
        cancelPendingDelay()
        sessionSeq.incrementAndGet()
        pendingIncomingKey = null
        failedAttempts.clear()
        failedCooldownUntil.clear()
        lastInspectedAtMs = 0L

        if (!AssistantSetup.isAccessibilityOn(appCtx)) {
            _state.value = _state.value.copy(
                phase = AfkPhase.WATCHING,
                lastError = AppLocale.pick(
                    appCtx,
                    "Enable EMO Accessibility Service for Auto-Reply",
                    "অটো-রিপ্লাই চালাতে EMO Accessibility চালু করুন"
                ),
                lastErrorStep = "Accessibility"
            )
            return
        }

        _state.value = _state.value.copy(
            phase = AfkPhase.WATCHING,
            countdownSec = 0,
            lastError = "",
            lastErrorStep = "",
            retryCount = 0
        )
        AssistantAccessibilityService.instance?.let { svc ->
            handler.post { onAccessibilityScreenChanged(svc) }
        }
    }

    fun disarm(ctx: Context, reasonMessage: String? = null, showToast: Boolean = true) {
        val wasEnabled = _state.value.enabled
        cancelPendingDelay()
        sessionSeq.incrementAndGet()
        pendingIncomingKey = null
        _state.value = _state.value.copy(
            enabled = false,
            phase = AfkPhase.IDLE,
            countdownSec = 0,
            lastError = "",
            lastErrorStep = "",
            retryCount = 0
        )
        if (wasEnabled) {
            EmoKeyboardCoachHub.clearThinking("afk")
        }
        if (wasEnabled && showToast) {
            val appCtx = ctx.applicationContext
            val msg = reasonMessage ?: AppLocale.pick(
                appCtx,
                "AFK Auto-Reply stopped — welcome back!",
                "AFK অটো-রিপ্লাই বন্ধ হয়েছে — স্বাগতম!"
            )
            Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
            EmoBrainHub.onIdleStandby()
        }
    }

    /**
     * Auto-stop on user touch or keyboard keypress so EMO yields control back immediately.
     */
    fun onUserTouchOrTyping(ctx: Context) {
        if (!_state.value.enabled) return
        disarm(
            ctx = ctx,
            reasonMessage = AppLocale.pick(
                ctx,
                "Detected typing/touch — AFK Auto-Reply paused",
                "আপনি ফিরে এসেছেন — AFK অটো-রিপ্লাই বন্ধ হলো"
            ),
            showToast = true
        )
    }

    fun onAccessibilityScreenChanged(service: AssistantAccessibilityService) {
        val curState = _state.value
        if (!curState.enabled) return
        if (curState.phase != AfkPhase.WATCHING) return

        val now = System.currentTimeMillis()
        val elapsed = now - lastInspectedAtMs
        if (elapsed < 550L) {
            if (deferredInspectRunnable == null) {
                val waitMs = (560L - elapsed).coerceIn(120L, 560L)
                val r = Runnable {
                    deferredInspectRunnable = null
                    AssistantAccessibilityService.instance?.let { liveSvc ->
                        onAccessibilityScreenChanged(liveSvc)
                    }
                }
                deferredInspectRunnable = r
                handler.postDelayed(r, waitMs)
            }
            return
        }
        deferredInspectRunnable?.let { handler.removeCallbacks(it) }
        deferredInspectRunnable = null
        lastInspectedAtMs = now

        if (curState.lastErrorStep == "Accessibility") {
            _state.value = _state.value.copy(lastError = "", lastErrorStep = "")
        }

        val pkg = service.foregroundPackage()
        if (ChatScreenInspector.isBlockedNonChatApp(pkg)) {
            return
        }

        val nodes = service.captureUiNodes()
        val snap = ChatScreenInspector.inspect(
            packageName = pkg,
            nodes = nodes,
            screenWidth = service.screenWidthPx(),
            screenHeight = service.screenHeightPx(),
            allowUniversalDetection = curState.allChatAppsEnabled
        )
        if (!snap.isOpenChatThread) return
        val profile = snap.profile ?: return

        val partner = snap.partnerName ?: curState.partnerName
        val threadKey = ThreadContextReader.buildThreadKey(profile.key, partner)
        val cachedDigest = synchronized(threadCache) { threadCache[threadKey] }

        // Scroll up once on start / thread switch / big gap, then smoothly back down before replying
        if (curState.scrollHistoryEnabled &&
            snap.scrollableNode != null &&
            ThreadContextReader.shouldReadHistory(cachedDigest, snap.messages, now)
        ) {
            val activeToken = sessionSeq.get()
            _state.value = _state.value.copy(
                phase = AfkPhase.READING_HISTORY,
                activeAppLabel = profile.label,
                partnerName = partner,
                isUniversalApp = profile.isUniversalDetected,
                lastError = "",
                lastErrorStep = ""
            )
            if (AssistantPrefs.emoKeyboardCoachEnabled(service)) {
                EmoKeyboardCoachHub.reportAiThinking(
                    sourceTag = "afk",
                    boardTitle = "PORTECHI",
                    subtitleBanglish = "Chat er ager message up-down kore porchhi...",
                    subtitleBangla = "চ্যাটের আগের মেসেজ স্ক্রল করে পড়ছি..."
                )
            }

            ThreadContextReader.readThreadWithScroll(
                service = service,
                handler = handler,
                initialSnap = snap,
                allowUniversalDetection = curState.allChatAppsEnabled,
                isStillValid = { sessionSeq.get() == activeToken && _state.value.enabled },
                onComplete = { finalBottomSnap, mergedChronological ->
                    if (sessionSeq.get() != activeToken || !_state.value.enabled) return@readThreadWithScroll
                    val finalPartner = finalBottomSnap.partnerName ?: partner
                    val finalKey = ThreadContextReader.buildThreadKey(profile.key, finalPartner)
                    val turns = ThreadContextReader.toChatTurns(mergedChronological, maxTurns = 14)
                    synchronized(threadCache) {
                        threadCache[finalKey] = ThreadContextReader.ThreadDigest(
                            threadKey = finalKey,
                            turns = turns,
                            lastReadAtMs = System.currentTimeMillis(),
                            hasScrolledHistory = true
                        )
                    }
                    _state.value = _state.value.copy(
                        phase = AfkPhase.WATCHING,
                        activeAppLabel = finalBottomSnap.profile?.label ?: profile.label,
                        partnerName = finalPartner,
                        historyMessagesRead = mergedChronological.size
                    )
                    evaluateIncomingAndSchedule(
                        service = service,
                        profile = finalBottomSnap.profile ?: profile,
                        partner = finalPartner,
                        threadKey = finalKey,
                        snap = finalBottomSnap,
                        contextTurns = turns
                    )
                },
                onAborted = {
                    if (sessionSeq.get() == activeToken && _state.value.enabled) {
                        _state.value = _state.value.copy(phase = AfkPhase.WATCHING)
                    }
                }
            )
            return
        }

        // Update cached turns cleanly with visible bottom snapshot without extra scrolling
        val visibleTurns = ThreadContextReader.toChatTurns(snap.messages, maxTurns = 14)
        val combinedTurns = if (cachedDigest != null && cachedDigest.turns.isNotEmpty()) {
            mergeTurnContext(cachedDigest.turns, visibleTurns)
        } else {
            visibleTurns
        }
        synchronized(threadCache) {
            threadCache[threadKey] = ThreadContextReader.ThreadDigest(
                threadKey = threadKey,
                turns = combinedTurns,
                lastReadAtMs = now,
                hasScrolledHistory = cachedDigest?.hasScrolledHistory ?: false
            )
        }

        _state.value = _state.value.copy(
            activeAppLabel = profile.label,
            partnerName = partner,
            isUniversalApp = profile.isUniversalDetected,
            historyMessagesRead = maxOf(curState.historyMessagesRead, combinedTurns.size)
        )

        evaluateIncomingAndSchedule(
            service = service,
            profile = profile,
            partner = partner,
            threadKey = threadKey,
            snap = snap,
            contextTurns = combinedTurns
        )
    }

    private fun mergeTurnContext(
        older: List<GeminiCommandInterpreter.ChatTurn>,
        newer: List<GeminiCommandInterpreter.ChatTurn>
    ): List<GeminiCommandInterpreter.ChatTurn> {
        val olderBubbles = older.map {
            ChatScreenInspector.ChatMessageBubble(it.text, it.isUser, 0, 0)
        }
        val newerBubbles = newer.map {
            ChatScreenInspector.ChatMessageBubble(it.text, it.isUser, 0, 0)
        }
        return ThreadContextReader.toChatTurns(
            ThreadContextReader.mergeThreadWindows(olderBubbles, newerBubbles),
            maxTurns = 14
        )
    }

    private fun evaluateIncomingAndSchedule(
        service: AssistantAccessibilityService,
        profile: ChatScreenInspector.MessengerProfile,
        partner: String,
        threadKey: String,
        snap: ChatScreenInspector.ChatScreenSnapshot,
        contextTurns: List<GeminiCommandInterpreter.ChatTurn>
    ) {
        val state = _state.value
        if (!state.enabled) return

        val latestIncoming = snap.latestIncoming ?: return
        val normalizedIncoming = normalizeText(latestIncoming.text)
        if (normalizedIncoming.isEmpty()) return

        // Anti-loop check 1: did EMO itself send this exact text?
        if (normalizedIncoming in sentFingerprints) return

        // Anti-loop check 2: did user/EMO already respond below this bubble?
        val lastOverall = snap.messages.lastOrNull()
        if (lastOverall != null && !lastOverall.isIncoming &&
            normalizeText(lastOverall.text) in sentFingerprints
        ) {
            return
        }

        val turnKey = "$threadKey:${snap.messages.size}:$normalizedIncoming"
        if (turnKey == pendingIncomingKey) return
        if (turnKey in handledIncomingKeys) return
        val attempts = failedAttempts[turnKey] ?: 0
        if (attempts >= 3) return
        val cooldownUntil = failedCooldownUntil[turnKey] ?: 0L
        if (System.currentTimeMillis() < cooldownUntil) return

        if (state.repliesSentCount >= state.maxRepliesPerSession) {
            disarm(
                service.applicationContext,
                reasonMessage = AppLocale.pick(
                    service,
                    "AFK session reached reply limit (${state.maxRepliesPerSession})",
                    "AFK সেশনের সর্বোচ্চ রিপ্লাই সীমা পূর্ণ হয়েছে"
                )
            )
            return
        }

        val recentTexts = contextTurns.takeLast(6).map { it.text }
        val resolvedMood = state.moodPreference.toMoodOrNull()
            ?: AutoReplyIntelligence.detectMood(recentTexts, latestIncoming.text)
        val detectedLang = when (state.tone) {
            AfkTone.BANGLA -> AutoReplyIntelligence.DetectedLanguage.BANGLA
            AfkTone.BANGLISH -> AutoReplyIntelligence.DetectedLanguage.BANGLISH
            AfkTone.ENGLISH -> AutoReplyIntelligence.DetectedLanguage.ENGLISH
            AfkTone.HINDI_URDU -> AutoReplyIntelligence.DetectedLanguage.HINDI_HINGLISH
            AfkTone.MATCH_CHAT, AfkTone.MULTI_LANG ->
                AutoReplyIntelligence.detectLanguage(recentTexts, latestIncoming.text)
        }

        scheduleNaturalReply(
            service = service,
            profile = profile,
            partner = partner,
            threadKey = threadKey,
            incomingText = latestIncoming.text,
            incomingKey = turnKey,
            historyTurns = contextTurns,
            mood = resolvedMood,
            language = detectedLang
        )
    }

    internal fun shouldProcessIncomingForTest(
        incomingText: String,
        sentSet: Set<String>,
        handledSet: Set<String>,
        turnKey: String
    ): Boolean {
        val norm = normalizeText(incomingText)
        if (norm.isEmpty()) return false
        if (norm in sentSet) return false
        if (turnKey in handledSet) return false
        return true
    }

    internal fun normalizeText(text: String): String =
        text.lowercase().replace(Regex("\\s+"), " ").trim()

    private fun scheduleNaturalReply(
        service: AssistantAccessibilityService,
        profile: ChatScreenInspector.MessengerProfile,
        partner: String,
        threadKey: String,
        incomingText: String,
        incomingKey: String,
        historyTurns: List<GeminiCommandInterpreter.ChatTurn>,
        mood: AutoReplyIntelligence.ConversationMood,
        language: AutoReplyIntelligence.DetectedLanguage
    ) {
        val activeToken = sessionSeq.get()
        cancelPendingDelay()
        pendingIncomingKey = incomingKey

        val fastMode = AssistantPrefs.fastAiModeEnabled(service)
        val needsThoughtfulPause = incomingText.length > 32 ||
            mood == AutoReplyIntelligence.ConversationMood.SERIOUS ||
            mood == AutoReplyIntelligence.ConversationMood.SAD_EMPATHY
        val delayMs = when {
            fastMode && needsThoughtfulPause -> Random.nextLong(FAST_MIN_DELAY_THOUGHTFUL_MS, FAST_MAX_DELAY_THOUGHTFUL_MS + 1L)
            fastMode -> Random.nextLong(FAST_MIN_DELAY_SHORT_MS, FAST_MAX_DELAY_SHORT_MS + 1L)
            needsThoughtfulPause -> Random.nextLong(MIN_DELAY_THOUGHTFUL_MS, MAX_DELAY_THOUGHTFUL_MS + 1L)
            else -> Random.nextLong(MIN_DELAY_SHORT_MS, MAX_DELAY_SHORT_MS + 1L)
        }
        val totalSec = ((delayMs + 999L) / 1000L).toInt().coerceIn(1, 5)
        _state.value = _state.value.copy(
            phase = AfkPhase.WAITING_DELAY,
            activeAppLabel = profile.label,
            partnerName = partner,
            isUniversalApp = profile.isUniversalDetected,
            detectedMood = mood,
            detectedLanguage = language,
            countdownSec = totalSec,
            lastIncoming = incomingText,
            lastError = "",
            lastErrorStep = ""
        )
        if (AssistantPrefs.emoKeyboardCoachEnabled(service)) {
            EmoKeyboardCoachHub.reportAiThinking(
                sourceTag = "afk",
                boardTitle = "VABTECHE",
                subtitleBanglish = "Chat reply vabteche (${profile.label})...",
                subtitleBangla = "চ্যাট রিপ্লাই ভাবছে (${profile.label})..."
            )
        }

        val snapshotState = _state.value
        val sentSnapshot = synchronized(recentSentReplies) { recentSentReplies.toList() }
        val promptHistory = if (historyTurns.lastOrNull()?.isUser == true &&
            normalizeText(historyTurns.last().text) == normalizeText(incomingText)
        ) {
            historyTurns.dropLast(1)
        } else {
            historyTurns
        }

        // Parallel AI Pre-Generation: start Gemini Flash-Lite immediately alongside the natural delay!
        var timerReady = false
        var aiResultReady: GeminiCommandInterpreter.AfkReplyResult? = null

        fun tryDeliverIfBothReady() {
            val res = aiResultReady ?: return
            if (!timerReady) return
            deliverGeneratedReply(
                service = service,
                profile = profile,
                threadKey = threadKey,
                incomingText = incomingText,
                incomingKey = incomingKey,
                result = res,
                expectedToken = activeToken
            )
        }

        GeminiCommandInterpreter.generateAfkReply(
            ctx = service.applicationContext,
            partnerName = partner.takeIf { it.isNotBlank() },
            awayReason = snapshotState.reasonPrompt(),
            toneHint = snapshotState.tone.promptHint,
            history = promptHistory,
            latestIncoming = incomingText,
            detectedMood = mood,
            detectedLanguage = language,
            recentSentReplies = sentSnapshot
        ) { result ->
            if (sessionSeq.get() != activeToken || !_state.value.enabled) return@generateAfkReply
            aiResultReady = result
            tryDeliverIfBothReady()
        }

        val deadline = System.currentTimeMillis() + delayMs
        val ticker = object : Runnable {
            override fun run() {
                if (sessionSeq.get() != activeToken || !_state.value.enabled) return
                val remMs = deadline - System.currentTimeMillis()
                if (remMs > 120L) {
                    val remSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                    _state.value = _state.value.copy(countdownSec = remSec)
                    handler.postDelayed(this, 320L)
                } else {
                    timerReady = true
                    if (aiResultReady != null) {
                        tryDeliverIfBothReady()
                    } else {
                        _state.value = _state.value.copy(phase = AfkPhase.THINKING_GEMINI, countdownSec = 0)
                    }
                }
            }
        }
        delayTickRunnable = ticker
        handler.postDelayed(ticker, 320L)
    }

    private fun recordFailure(incomingKey: String, step: String, errMsg: String) {
        if (pendingIncomingKey == incomingKey) {
            pendingIncomingKey = null
        }
        val attempts = (failedAttempts[incomingKey] ?: 0) + 1
        failedAttempts[incomingKey] = attempts
        failedCooldownUntil[incomingKey] = System.currentTimeMillis() + 4_000L
        _state.value = _state.value.copy(
            phase = AfkPhase.WATCHING,
            countdownSec = 0,
            lastError = errMsg,
            lastErrorStep = step,
            retryCount = attempts
        )
    }

    private fun deliverGeneratedReply(
        service: AssistantAccessibilityService,
        profile: ChatScreenInspector.MessengerProfile,
        threadKey: String,
        incomingText: String,
        incomingKey: String,
        result: GeminiCommandInterpreter.AfkReplyResult,
        expectedToken: Long
    ) {
        if (sessionSeq.get() != expectedToken || !_state.value.enabled) return
        EmoKeyboardCoachHub.clearThinking("afk")
        if (!result.ok || result.replyText.isBlank()) {
            recordFailure(
                incomingKey = incomingKey,
                step = "AI",
                errMsg = result.errorEn ?: "Could not generate reply"
            )
            return
        }

        val currentPkg = service.foregroundPackage()
        if (ChatScreenInspector.isBlockedNonChatApp(currentPkg)) {
            if (pendingIncomingKey == incomingKey) pendingIncomingKey = null
            _state.value = _state.value.copy(phase = AfkPhase.WATCHING)
            return
        }

        _state.value = _state.value.copy(phase = AfkPhase.SENDING, countdownSec = 0)
        val editable = service.findEditable()
        if (editable == null) {
            recordFailure(
                incomingKey = incomingKey,
                step = "Input",
                errMsg = "Chat input box not visible in ${profile.label}"
            )
            return
        }

        val reply = result.replyText.trim()
        val typed = service.enterText(editable, reply)
        if (!typed) {
            recordFailure(
                incomingKey = incomingKey,
                step = "Input",
                errMsg = "Could not enter reply into ${profile.label} box"
            )
            return
        }

        val stepDelays = longArrayOf(220L, 230L, 250L, 250L)
        fun attemptSend(stepIdx: Int) {
            handler.postDelayed({
                if (sessionSeq.get() != expectedToken || !_state.value.enabled) return@postDelayed
                val freshEditable = service.findEditable() ?: editable
                val isLastAttempt = stepIdx >= stepDelays.lastIndex
                val sent = if (!isLastAttempt) {
                    service.tryClickSendCompanion(freshEditable, profile.sendHints)
                } else {
                    service.submitFromInput(freshEditable, profile.sendHints, allowEnterFallback = true)
                }
                if (sent) {
                    handledIncomingKeys.add(incomingKey)
                    sentFingerprints.add(normalizeText(reply))
                    if (pendingIncomingKey == incomingKey) pendingIncomingKey = null
                    failedAttempts.remove(incomingKey)
                    failedCooldownUntil.remove(incomingKey)
                    synchronized(recentSentReplies) {
                        recentSentReplies.add(reply)
                        while (recentSentReplies.size > 8) recentSentReplies.removeAt(0)
                    }
                    synchronized(threadCache) {
                        val existing = threadCache[threadKey]
                        val updatedTurns = (existing?.turns.orEmpty() + listOf(
                            GeminiCommandInterpreter.ChatTurn(isUser = true, text = incomingText),
                            GeminiCommandInterpreter.ChatTurn(isUser = false, text = reply)
                        )).takeLast(14)
                        threadCache[threadKey] = ThreadContextReader.ThreadDigest(
                            threadKey = threadKey,
                            turns = updatedTurns,
                            lastReadAtMs = System.currentTimeMillis(),
                            hasScrolledHistory = existing?.hasScrolledHistory ?: false
                        )
                    }
                    _state.value = _state.value.copy(
                        phase = AfkPhase.WATCHING,
                        lastReplySent = reply,
                        repliesSentCount = _state.value.repliesSentCount + 1,
                        lastError = "",
                        lastErrorStep = "",
                        retryCount = 0
                    )
                } else if (!isLastAttempt) {
                    attemptSend(stepIdx + 1)
                } else {
                    recordFailure(
                        incomingKey = incomingKey,
                        step = "Send",
                        errMsg = "Could not press Send button in ${profile.label}"
                    )
                }
            }, stepDelays[stepIdx])
        }
        attemptSend(0)
    }

    private fun cancelPendingDelay() {
        delayTickRunnable?.let { handler.removeCallbacks(it) }
        delayTickRunnable = null
        deferredInspectRunnable?.let { handler.removeCallbacks(it) }
        deferredInspectRunnable = null
    }
}
