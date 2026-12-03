package com.banglakeys.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.banglakeys.app.robot.EmoBrainHub
import com.banglakeys.app.robot.FaceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * AFK Auto-Chat Agent for WhatsApp, imo, Messenger, and Telegram:
 *  - Activated in 1 tap from the Keyboard Strip or Floating EMO Bubble.
 *  - Monitors open chat threads via [AssistantAccessibilityService] + [ChatScreenInspector].
 *  - Holds the conversation naturally using Gemini Multi-Key Auto-Router with an away reason
 *    preset (Washroom, Eating, Busy, Outside) and natural 3-5s delay.
 *  - Anti-loop protection: fingerprints every message EMO sends so it never replies to itself.
 *  - Auto-Stop on Touch: disarms immediately whenever the user taps any key or clicks "I'm Back".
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
            labelEn = "Match Chat",
            labelBn = "চ্যাট অনুযায়ী",
            promptHint = "Match the other person's language style (Banglish, Bangla, or English)"
        ),
        BANGLISH(
            labelEn = "Banglish",
            labelBn = "বাংলিশ",
            promptHint = "Reply in natural casual Romanized Banglish like 'hum achi ektu w8 koro'"
        ),
        BANGLA(
            labelEn = "বাংলা",
            labelBn = "বাংলা",
            promptHint = "Reply in warm, casual Bengali script"
        ),
        ENGLISH(
            labelEn = "English",
            labelBn = "English",
            promptHint = "Reply in friendly, brief casual English"
        )
    }

    enum class AfkPhase {
        IDLE,
        WATCHING,
        WAITING_DELAY,
        THINKING_GEMINI,
        SENDING
    }

    data class AfkState(
        val enabled: Boolean = false,
        val preset: AwayReasonPreset = AwayReasonPreset.WASHROOM,
        val customNote: String = "",
        val tone: AfkTone = AfkTone.MATCH_CHAT,
        val phase: AfkPhase = AfkPhase.IDLE,
        val activeAppLabel: String = "",
        val partnerName: String = "",
        val countdownSec: Int = 0,
        val lastIncoming: String = "",
        val lastReplySent: String = "",
        val repliesSentCount: Int = 0,
        val maxRepliesPerSession: Int = 12,
        val lastError: String = ""
    ) {
        fun reasonDisplay(isBn: Boolean): String {
            val custom = customNote.trim()
            return if (custom.isNotEmpty()) custom else if (isBn) preset.labelBn else preset.labelEn
        }

        fun reasonPrompt(): String =
            customNote.trim().takeIf { it.isNotEmpty() } ?: preset.promptContext
    }

    private const val PREFS_NAME = "bk_afk_agent"
    private const val KEY_PRESET = "away_preset"
    private const val KEY_CUSTOM = "away_custom"
    private const val KEY_TONE = "away_tone"

    private const val MIN_DELAY_MS = 3200L
    private const val MAX_DELAY_MS = 5200L

    private val handler = Handler(Looper.getMainLooper())
    private val sessionSeq = AtomicLong(1L)

    private val _state = MutableStateFlow(AfkState())
    val state: StateFlow<AfkState> = _state.asStateFlow()

    private val sentFingerprints = LinkedHashSet<String>()
    private val handledIncomingKeys = LinkedHashSet<String>()
    private val conversationHistory = ArrayList<GeminiCommandInterpreter.ChatTurn>()

    private var delayTickRunnable: Runnable? = null
    private var lastInspectedAtMs = 0L

    fun isEnabled(): Boolean = _state.value.enabled

    fun loadSavedConfig(ctx: Context): AfkState {
        val p = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val presetId = p.getString(KEY_PRESET, AwayReasonPreset.WASHROOM.id)
        val preset = AwayReasonPreset.values().firstOrNull { it.id == presetId } ?: AwayReasonPreset.WASHROOM
        val custom = p.getString(KEY_CUSTOM, "") ?: ""
        val toneName = p.getString(KEY_TONE, AfkTone.MATCH_CHAT.name)
        val tone = AfkTone.values().firstOrNull { it.name == toneName } ?: AfkTone.MATCH_CHAT
        val cur = _state.value.copy(preset = preset, customNote = custom, tone = tone)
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
            Toast.makeText(
                appCtx,
                AppLocale.pick(
                    appCtx,
                    "Add a Gemini API key in Control Center before starting AFK Auto-Reply",
                    "AFK অটো-রিপ্লাই চালু করতে আগে Control Center-এ Gemini API key যোগ করুন"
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
        conversationHistory.clear()

        val cur = _state.value
        _state.value = cur.copy(
            enabled = true,
            phase = AfkPhase.WATCHING,
            countdownSec = 0,
            lastIncoming = "",
            lastReplySent = "",
            repliesSentCount = 0,
            lastError = ""
        )

        EmoBrainHub.express(
            face = FaceId.SMILE,
            speech = AppLocale.pick(
                appCtx,
                "AFK Mode ON (${cur.reasonDisplay(false)})",
                "AFK মোড চালু (${cur.reasonDisplay(true)})"
            ),
            forceSpeech = true
        )

        // Inspect current visible chat immediately in case an unanswered message is already sitting on screen
        AssistantAccessibilityService.instance?.let { svc ->
            handler.post { onAccessibilityScreenChanged(svc) }
        }
        return true
    }

    fun disarm(ctx: Context, reasonMessage: String? = null, showToast: Boolean = true) {
        val wasEnabled = _state.value.enabled
        cancelPendingDelay()
        sessionSeq.incrementAndGet()
        _state.value = _state.value.copy(
            enabled = false,
            phase = AfkPhase.IDLE,
            countdownSec = 0
        )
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
        val state = _state.value
        if (!state.enabled) return
        if (state.phase != AfkPhase.WATCHING) return

        val now = System.currentTimeMillis()
        if (now - lastInspectedAtMs < 650L) return
        lastInspectedAtMs = now

        val pkg = service.foregroundPackage()
        if (pkg.isEmpty() || pkg == "com.android.inputmethod.latin" || pkg.contains("inputmethod", true)) {
            return
        }

        val profile = ChatScreenInspector.supportedMessengerFor(pkg) ?: return
        val nodes = service.captureUiNodes()
        val snap = ChatScreenInspector.inspect(
            packageName = pkg,
            nodes = nodes,
            screenWidth = service.screenWidthPx(),
            screenHeight = service.screenHeightPx()
        )
        if (!snap.isOpenChatThread) return

        // Update app / partner metadata on state
        val partner = snap.partnerName ?: state.partnerName
        if (profile.label != state.activeAppLabel || partner != state.partnerName) {
            _state.value = _state.value.copy(activeAppLabel = profile.label, partnerName = partner)
        }

        // Record any newly visible bubbles EMO hasn't seen yet, preventing self-reply loops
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

        val turnKey = "${profile.key}:${partner.lowercase()}:$normalizedIncoming"
        if (turnKey in handledIncomingKeys) return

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

        scheduleNaturalReply(
            service = service,
            profile = profile,
            partner = partner,
            incomingText = latestIncoming.text,
            incomingKey = turnKey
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
        incomingText: String,
        incomingKey: String
    ) {
        val activeToken = sessionSeq.get()
        cancelPendingDelay()
        handledIncomingKeys.add(incomingKey)

        val delayMs = Random.nextLong(MIN_DELAY_MS, MAX_DELAY_MS + 1L)
        val totalSec = ((delayMs + 999L) / 1000L).toInt().coerceIn(3, 6)
        _state.value = _state.value.copy(
            phase = AfkPhase.WAITING_DELAY,
            activeAppLabel = profile.label,
            partnerName = partner,
            countdownSec = totalSec,
            lastIncoming = incomingText,
            lastError = ""
        )

        val deadline = System.currentTimeMillis() + delayMs
        val ticker = object : Runnable {
            override fun run() {
                if (sessionSeq.get() != activeToken || !_state.value.enabled) return
                val remMs = deadline - System.currentTimeMillis()
                if (remMs > 180L) {
                    val remSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                    _state.value = _state.value.copy(countdownSec = remSec)
                    handler.postDelayed(this, 450L)
                } else {
                    fetchAndSendReply(service, profile, partner, incomingText, activeToken)
                }
            }
        }
        delayTickRunnable = ticker
        handler.postDelayed(ticker, 450L)
    }

    private fun fetchAndSendReply(
        service: AssistantAccessibilityService,
        profile: ChatScreenInspector.MessengerProfile,
        partner: String,
        incomingText: String,
        expectedToken: Long
    ) {
        if (sessionSeq.get() != expectedToken || !_state.value.enabled) return
        _state.value = _state.value.copy(phase = AfkPhase.THINKING_GEMINI, countdownSec = 0)

        val snapshotState = _state.value
        val historyCopy = synchronized(conversationHistory) { conversationHistory.toList() }

        GeminiCommandInterpreter.generateAfkReply(
            ctx = service.applicationContext,
            partnerName = partner.takeIf { it.isNotBlank() },
            awayReason = snapshotState.reasonPrompt(),
            toneHint = snapshotState.tone.promptHint,
            history = historyCopy,
            latestIncoming = incomingText
        ) { result ->
            if (sessionSeq.get() != expectedToken || !_state.value.enabled) return@generateAfkReply
            if (!result.ok || result.replyText.isBlank()) {
                _state.value = _state.value.copy(
                    phase = AfkPhase.WATCHING,
                    lastError = result.errorEn ?: "Could not generate reply"
                )
                return@generateAfkReply
            }

            val currentPkg = service.foregroundPackage()
            if (ChatScreenInspector.supportedMessengerFor(currentPkg) == null) {
                _state.value = _state.value.copy(phase = AfkPhase.WATCHING)
                return@generateAfkReply
            }

            _state.value = _state.value.copy(phase = AfkPhase.SENDING)
            val editable = service.findEditable()
            if (editable == null) {
                _state.value = _state.value.copy(
                    phase = AfkPhase.WATCHING,
                    lastError = "Chat input box not visible"
                )
                return@generateAfkReply
            }

            val reply = result.replyText.trim()
            sentFingerprints.add(normalizeText(reply))
            val typed = service.enterText(editable, reply)
            if (!typed) {
                _state.value = _state.value.copy(
                    phase = AfkPhase.WATCHING,
                    lastError = "Could not enter reply into chat box"
                )
                return@generateAfkReply
            }

            handler.postDelayed({
                if (sessionSeq.get() != expectedToken || !_state.value.enabled) return@postDelayed
                val freshEditable = service.findEditable() ?: editable
                val sent = service.submitFromInput(freshEditable, profile.sendHints)
                if (sent) {
                    synchronized(conversationHistory) {
                        conversationHistory.add(GeminiCommandInterpreter.ChatTurn(isUser = true, text = incomingText))
                        conversationHistory.add(GeminiCommandInterpreter.ChatTurn(isUser = false, text = reply))
                        while (conversationHistory.size > 10) conversationHistory.removeAt(0)
                    }
                    _state.value = _state.value.copy(
                        phase = AfkPhase.WATCHING,
                        lastReplySent = reply,
                        repliesSentCount = _state.value.repliesSentCount + 1,
                        lastError = ""
                    )
                } else {
                    _state.value = _state.value.copy(
                        phase = AfkPhase.WATCHING,
                        lastError = "Could not press Send button"
                    )
                }
            }, 220L)
        }
    }

    private fun cancelPendingDelay() {
        delayTickRunnable?.let { handler.removeCallbacks(it) }
        delayTickRunnable = null
    }
}
