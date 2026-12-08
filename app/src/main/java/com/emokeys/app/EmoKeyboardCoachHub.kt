package com.emokeys.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.emokeys.app.robot.EmoBodyState
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoProp
import com.emokeys.app.robot.FaceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Central real-time Keyboard EMO Diagnostics, Live Coach Board & App-Matched Tip Hub.
 * Collects AI thinking states, quota/limit alerts, missing settings/permissions, runtime errors,
 * and foreground-app coaching tips—streaming them to both the Keyboard Canvas (held board +
 * scrolling subtitle + Tap-to-Fix pill) and the Themes Smart-Screen.
 */
object EmoKeyboardCoachHub {

    enum class CoachSeverity(val priority: Int) {
        READY(1),
        COACHING_TIP(2),
        THINKING(3),
        MISSING_SETTING(4),
        ERROR(5),
        LIMIT_EXHAUSTED(6),
    }

    enum class FixAction {
        NONE,
        OPEN_API_VAULT,
        OPEN_ACCESSIBILITY,
        OPEN_OVERLAY,
        REQUEST_MIC,
        OPEN_WIFI,
        OPEN_ASSISTANT_SETUP,
        OPEN_SECRET_SETTINGS,
        TOGGLE_AFK,
        TRIGGER_AI_REPLY,
        START_VOICE,
        OPEN_THEMES_COACH,
        OPEN_UPDATES_HUB,
        OPEN_TIKTOK_MEDIA,
    }

    enum class MissingSettingKind {
        API_KEY,
        ACCESSIBILITY,
        OVERLAY,
        MICROPHONE,
        INTERNET,
        SECRET_SETUP,
    }

    enum class ThemePreviewPreset {
        LIVE_DIAGNOSTICS,
        THINKING_REPLY,
        AI_LIMIT,
        MISSING_SETTING,
        APP_TIP,
    }

    data class EmoCoachMessage(
        val id: String,
        val severity: CoachSeverity,
        val boardTitle: String,
        val subtitleBanglish: String,
        val subtitleBangla: String,
        val fixLabelBanglish: String? = null,
        val fixLabelBangla: String? = null,
        val fixAction: FixAction = FixAction.NONE,
        val cooldownUntilMs: Long = 0L,
        val createdAtMs: Long = System.currentTimeMillis(),
        val expiresAtMs: Long = Long.MAX_VALUE,
        val stickyWhileMissing: Boolean = false,
        val sourceTag: String = "",
    ) {
        fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
            !stickyWhileMissing && nowMs >= expiresAtMs

        fun resolvedSubtitle(isBanglaUi: Boolean, nowMs: Long = System.currentTimeMillis()): String {
            val base = if (isBanglaUi) subtitleBangla else subtitleBanglish
            if (cooldownUntilMs <= 0L) return base
            val remSec = ((cooldownUntilMs - nowMs + 999L) / 1000L).coerceAtLeast(0L).toInt()
            return base.replace("{SEC}", remSec.toString())
        }

        fun resolvedFixLabel(isBanglaUi: Boolean): String? =
            if (isBanglaUi) (fixLabelBangla ?: fixLabelBanglish) else (fixLabelBanglish ?: fixLabelBangla)
    }

    data class ReadinessIssue(
        val id: String,
        val titleBanglish: String,
        val titleBangla: String,
        val fixLabelBanglish: String,
        val fixLabelBangla: String,
        val fixAction: FixAction,
        val isHealthy: Boolean,
    )

    data class SystemHealthSnapshot(
        val hasApiKey: Boolean,
        val readyKeys: Int,
        val totalKeys: Int,
        val cooldownKeys: Int,
        val soonestCooldownSec: Int,
        val accessibilityOn: Boolean,
        val overlayOn: Boolean,
        val micOn: Boolean,
        val internetOn: Boolean,
        val fastAiEnabled: Boolean,
        val coachEnabled: Boolean,
        val issues: List<ReadinessIssue>,
    ) {
        val missingCount: Int get() = issues.count { !it.isHealthy }
    }

    private const val THINKING_TIMEOUT_MS = 18_000L
    private const val ERROR_TTL_MS = 14_000L
    private const val LIMIT_TTL_MS = 18_000L
    private const val TIP_TTL_MS = 9_500L
    private const val APP_TIP_COOLDOWN_MS = 90_000L

    private val _activeMessage = MutableStateFlow<EmoCoachMessage?>(null)
    val activeMessage: StateFlow<EmoCoachMessage?> = _activeMessage.asStateFlow()

    private val _coachSettingEnabled = MutableStateFlow(false)
    val coachSettingEnabled: StateFlow<Boolean> = _coachSettingEnabled.asStateFlow()

    private val tipLastShownMs = ConcurrentHashMap<String, Long>()
    private var lastObservedPkg: String = ""
    private var lastBackspaceTipMs: Long = 0L

    @Volatile
    private var lastPublishedSignature: String = ""

    fun syncCoachSetting(ctx: Context): Boolean {
        val enabled = AssistantPrefs.emoKeyboardCoachEnabled(ctx)
        _coachSettingEnabled.value = enabled
        if (!enabled) dismissNonExempt()
        return enabled
    }

    fun onCoachPreferenceChanged(enabled: Boolean) {
        _coachSettingEnabled.value = enabled
        if (!enabled) dismissNonExempt()
    }

    fun isKeyboardStripEligible(msg: EmoCoachMessage, ctx: Context): Boolean {
        if (AssistantPrefs.emoKeyboardCoachEnabled(ctx)) return true
        if (msg.sourceTag == "tiktok_dl") return true
        if (msg.sourceTag == "web_feed" && AssistantPrefs.webFeedNotifyInKeyboard(ctx)) return true
        return false
    }

    fun isBoardEligibleForActivePref(msg: EmoCoachMessage): Boolean {
        if (_coachSettingEnabled.value) return true
        return msg.sourceTag == "tiktok_dl" || msg.sourceTag == "web_feed"
    }

    private fun dismissNonExempt() {
        val cur = _activeMessage.value ?: return
        if (cur.sourceTag != "tiktok_dl" && cur.sourceTag != "web_feed") {
            _activeMessage.value = null
            lastPublishedSignature = ""
        }
    }

    fun currentMessage(nowMs: Long = System.currentTimeMillis()): EmoCoachMessage? {
        val msg = _activeMessage.value ?: return null
        if (msg.isExpired(nowMs)) {
            _activeMessage.value = null
            return null
        }
        return msg
    }

    /** Called by EmoFrameAnimator / renderers to determine if the character should hold COACH_BOARD. */
    fun activeBoardTitle(nowMs: Long = System.currentTimeMillis()): String? =
        currentMessage(nowMs)?.boardTitle

    fun activeBoardSeverity(nowMs: Long = System.currentTimeMillis()): CoachSeverity? =
        currentMessage(nowMs)?.severity

    fun activeBoardFace(nowMs: Long = System.currentTimeMillis()): FaceId? =
        when (currentMessage(nowMs)?.severity) {
            CoachSeverity.THINKING -> FaceId.CURIOUS
            CoachSeverity.LIMIT_EXHAUSTED -> FaceId.SWEAT
            CoachSeverity.MISSING_SETTING -> FaceId.CURIOUS
            CoachSeverity.ERROR -> FaceId.DIZZY
            CoachSeverity.COACHING_TIP -> FaceId.SMILE
            CoachSeverity.READY -> FaceId.BEAMING
            null -> null
        }

    fun isCoachBoardActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        currentMessage(nowMs) != null

    fun publish(msg: EmoCoachMessage, nowMs: Long = System.currentTimeMillis()) {
        if (!_coachSettingEnabled.value && msg.sourceTag != "tiktok_dl" && msg.sourceTag != "web_feed") {
            return
        }
        val existing = currentMessage(nowMs)
        if (existing != null && existing.severity.priority > msg.severity.priority &&
            msg.sourceTag != existing.sourceTag
        ) {
            // Higher-severity diagnostic stays visible until resolved or expired
            return
        }
        _activeMessage.value = msg
        val sig = "${msg.id}:${msg.severity}:${msg.boardTitle}"
        if (sig != lastPublishedSignature) {
            lastPublishedSignature = sig
            val face = when (msg.severity) {
                CoachSeverity.THINKING -> FaceId.CURIOUS
                CoachSeverity.LIMIT_EXHAUSTED -> FaceId.SWEAT
                CoachSeverity.MISSING_SETTING -> FaceId.CURIOUS
                CoachSeverity.ERROR -> FaceId.DIZZY
                CoachSeverity.COACHING_TIP -> FaceId.SMILE
                CoachSeverity.READY -> FaceId.BEAMING
            }
            EmoBrainHub.express(face = face, speech = null, funDelta = 0, wakeUp = true)
            if (msg.severity == CoachSeverity.LIMIT_EXHAUSTED ||
                msg.severity == CoachSeverity.MISSING_SETTING ||
                msg.severity == CoachSeverity.ERROR
            ) {
                EmoBrainHub.triggerTapHop()
            }
        }
    }

    fun dismissCurrent() {
        _activeMessage.value = null
        lastPublishedSignature = ""
    }

    fun clearAll() {
        _activeMessage.value = null
        _coachSettingEnabled.value = false
        tipLastShownMs.clear()
        lastObservedPkg = ""
        lastBackspaceTipMs = 0L
        lastPublishedSignature = ""
    }

    // ------------------------------------------------------------------ Live Diagnostic Reporters

    fun reportAiThinking(
        sourceTag: String = "ai",
        boardTitle: String = "VABTECHE",
        subtitleBanglish: String = "Chat reply vabteche... ektu wait koro ✨",
        subtitleBangla: String = "চ্যাট রিপ্লাই ভাবছে... একটু অপেক্ষা করো ✨",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        publish(
            EmoCoachMessage(
                id = "thinking_$sourceTag",
                severity = CoachSeverity.THINKING,
                boardTitle = boardTitle,
                subtitleBanglish = subtitleBanglish,
                subtitleBangla = subtitleBangla,
                fixAction = FixAction.NONE,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + THINKING_TIMEOUT_MS,
                sourceTag = sourceTag,
            ),
            nowMs = nowMs,
        )
    }

    fun clearThinking(sourceTag: String? = null) {
        val cur = _activeMessage.value ?: return
        if (cur.severity == CoachSeverity.THINKING && (sourceTag == null || cur.sourceTag == sourceTag)) {
            _activeMessage.value = null
            lastPublishedSignature = ""
        }
    }

    fun reportKeyRotated(
        fromLabel: String,
        toLabel: String,
        cooldownSec: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        publish(
            EmoCoachMessage(
                id = "key_rotate_${fromLabel}_$toLabel",
                severity = CoachSeverity.COACHING_TIP,
                boardTitle = "KEY SWITCH",
                subtitleBanglish = "$fromLabel limit shesh — auto $toLabel te switch korchi ⚡",
                subtitleBangla = "$fromLabel লিমিট শেষ — অটো $toLabel-তে সুইচ হয়েছে ⚡",
                fixLabelBanglish = "Vault",
                fixLabelBangla = "Vault",
                fixAction = FixAction.OPEN_API_VAULT,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + 5_500L,
                sourceTag = "ai_limit",
            ),
            nowMs = nowMs,
        )
    }

    fun reportAiLimitExhausted(
        cooldownSec: Int,
        totalKeys: Int,
        missingKey: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (missingKey || totalKeys <= 0) {
            reportMissingSetting(MissingSettingKind.API_KEY, nowMs = nowMs)
            return
        }
        val sec = cooldownSec.coerceAtLeast(5)
        publish(
            EmoCoachMessage(
                id = "ai_limit_exhausted",
                severity = CoachSeverity.LIMIT_EXHAUSTED,
                boardTitle = "AI LIMIT!",
                subtitleBanglish = "AI limit shesh! {SEC}s wait koro ba Vault theke notun key dao",
                subtitleBangla = "AI লিমিট শেষ! {SEC} সেকেন্ড পর চলবে বা Vault থেকে নতুন key দাও",
                fixLabelBanglish = "API Vault",
                fixLabelBangla = "API Vault",
                fixAction = FixAction.OPEN_API_VAULT,
                cooldownUntilMs = nowMs + sec * 1000L,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + LIMIT_TTL_MS,
                sourceTag = "ai_limit",
            ),
            nowMs = nowMs,
        )
    }

    fun reportAiError(
        detailEn: String?,
        detailBn: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val raw = detailEn.orEmpty()
        val isNetwork = raw.contains("Network", ignoreCase = true) ||
            raw.contains("offline", ignoreCase = true) ||
            raw.contains("UnknownHost", ignoreCase = true) ||
            raw.contains("timeout", ignoreCase = true)
        if (isNetwork) {
            reportMissingSetting(MissingSettingKind.INTERNET, nowMs = nowMs)
            return
        }
        val isInvalidKey = raw.contains("Invalid", ignoreCase = true) ||
            raw.contains("401", ignoreCase = true) ||
            raw.contains("403", ignoreCase = true) ||
            raw.contains("API key", ignoreCase = true)
        if (isInvalidKey) {
            publish(
                EmoCoachMessage(
                    id = "ai_invalid_key",
                    severity = CoachSeverity.ERROR,
                    boardTitle = "KEY ERROR!",
                    subtitleBanglish = "API key kaj korche na! Vault theke valid Gemini key dao",
                    subtitleBangla = "API key কাজ করছে না! Vault থেকে সঠিক Gemini key দাও",
                    fixLabelBanglish = "Fix Key",
                    fixLabelBangla = "Key ঠিক করো",
                    fixAction = FixAction.OPEN_API_VAULT,
                    createdAtMs = nowMs,
                    expiresAtMs = nowMs + ERROR_TTL_MS,
                    sourceTag = "ai_error",
                ),
                nowMs = nowMs,
            )
            return
        }
        val shortErr = detailEn?.take(54)?.takeIf { it.isNotBlank() } ?: "Connection failed"
        val shortBn = detailBn?.take(54)?.takeIf { it.isNotBlank() } ?: "সমস্যা হয়েছে"
        publish(
            EmoCoachMessage(
                id = "ai_error_generic",
                severity = CoachSeverity.ERROR,
                boardTitle = "ERROR!",
                subtitleBanglish = "AI error hoyeche ($shortErr) — abar try koro",
                subtitleBangla = "AI ত্রুটি হয়েছে ($shortBn) — আবার চেষ্টা করো",
                fixLabelBanglish = "Check AI",
                fixLabelBangla = "চেক করো",
                fixAction = FixAction.OPEN_API_VAULT,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + ERROR_TTL_MS,
                sourceTag = "ai_error",
            ),
            nowMs = nowMs,
        )
    }

    fun reportMissingSetting(
        kind: MissingSettingKind,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val msg = when (kind) {
            MissingSettingKind.API_KEY -> EmoCoachMessage(
                id = "missing_api_key",
                severity = CoachSeverity.MISSING_SETTING,
                boardTitle = "NO KEY!",
                subtitleBanglish = "Tumi Gemini API key add koro ni — tap kore key dao",
                subtitleBangla = "তুমি Gemini API key দাওনি — ট্যাপ করে key যোগ করো",
                fixLabelBanglish = "Add Key →",
                fixLabelBangla = "Key দাও →",
                fixAction = FixAction.OPEN_API_VAULT,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + LIMIT_TTL_MS,
                sourceTag = "setting_api",
            )
            MissingSettingKind.ACCESSIBILITY -> EmoCoachMessage(
                id = "missing_accessibility",
                severity = CoachSeverity.MISSING_SETTING,
                boardTitle = "ON KORO!",
                subtitleBanglish = "Tumi Accessibility on koro ni — AFK & screen control er jonno lagbe",
                subtitleBangla = "তুমি Accessibility চালু করোনি — AFK ও স্ক্রিন কন্ট্রোলের জন্য চালু করো",
                fixLabelBanglish = "On Koro →",
                fixLabelBangla = "চালু করো →",
                fixAction = FixAction.OPEN_ACCESSIBILITY,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + LIMIT_TTL_MS,
                sourceTag = "setting_a11y",
            )
            MissingSettingKind.OVERLAY -> EmoCoachMessage(
                id = "missing_overlay",
                severity = CoachSeverity.MISSING_SETTING,
                boardTitle = "OVERLAY!",
                subtitleBanglish = "Overlay permission on koro ni — screen e EMO dekhte allow dao",
                subtitleBangla = "Overlay পারমিশন চালু করোনি — স্ক্রিনে EMO দেখতে অনুমতি দাও",
                fixLabelBanglish = "Allow →",
                fixLabelBangla = "অনুমতি →",
                fixAction = FixAction.OPEN_OVERLAY,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + ERROR_TTL_MS,
                sourceTag = "setting_overlay",
            )
            MissingSettingKind.MICROPHONE -> EmoCoachMessage(
                id = "missing_mic",
                severity = CoachSeverity.MISSING_SETTING,
                boardTitle = "MIC OFF!",
                subtitleBanglish = "Tumi Mic permission dao ni — voice typing/Jarvis er jonno lagbe",
                subtitleBangla = "মাইক্রোফোন অনুমতি দাওনি — ভয়েস টাইপিং ও জার্ভিসের জন্য দাও",
                fixLabelBanglish = "Allow Mic",
                fixLabelBangla = "মাইক দাও",
                fixAction = FixAction.REQUEST_MIC,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + ERROR_TTL_MS,
                sourceTag = "setting_mic",
            )
            MissingSettingKind.INTERNET -> EmoCoachMessage(
                id = "missing_net",
                severity = CoachSeverity.ERROR,
                boardTitle = "NO NET!",
                subtitleBanglish = "Internet off ache! AI reply & voice er jonno Wi-Fi/Data on koro",
                subtitleBangla = "ইন্টারনেট নেই! AI রিপ্লাই ও ভয়েসের জন্য Wi-Fi বা ডাটা চালু করো",
                fixLabelBanglish = "Net On",
                fixLabelBangla = "নেট চালু",
                fixAction = FixAction.OPEN_WIFI,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + ERROR_TTL_MS,
                sourceTag = "setting_net",
            )
            MissingSettingKind.SECRET_SETUP -> EmoCoachMessage(
                id = "missing_secret",
                severity = CoachSeverity.MISSING_SETTING,
                boardTitle = "SETUP!",
                subtitleBanglish = "Secret chat er jonno age Contact & Passphrase set koro",
                subtitleBangla = "Secret চ্যাটের জন্য আগে Contact ও Passphrase সেট করো",
                fixLabelBanglish = "Setup →",
                fixLabelBangla = "সেটআপ →",
                fixAction = FixAction.OPEN_SECRET_SETTINGS,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + TIP_TTL_MS,
                sourceTag = "setting_secret",
            )
        }
        publish(msg, nowMs = nowMs)
    }

    fun reportSuccessOrReady(
        boardTitle: String = "READY ✓",
        banglish: String,
        bangla: String,
        durationMs: Long = 3_600L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        publish(
            EmoCoachMessage(
                id = "ready_${nowMs}",
                severity = CoachSeverity.READY,
                boardTitle = boardTitle,
                subtitleBanglish = banglish,
                subtitleBangla = bangla,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + durationMs,
                sourceTag = "ready",
            ),
            nowMs = nowMs,
        )
    }

    fun reportWebFeedAnnouncement(
        id: String,
        boardTitle: String,
        subtitleBanglish: String,
        subtitleBangla: String,
        durationMs: Long = 10_000L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        publish(
            EmoCoachMessage(
                id = "web_feed_$id",
                severity = CoachSeverity.COACHING_TIP,
                boardTitle = boardTitle,
                subtitleBanglish = subtitleBanglish,
                subtitleBangla = subtitleBangla,
                fixLabelBanglish = "News →",
                fixLabelBangla = "নিউজ →",
                fixAction = FixAction.OPEN_UPDATES_HUB,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + durationMs,
                sourceTag = "web_feed",
            ),
            nowMs = nowMs,
        )
    }

    fun reportTikTokProgress(
        percent: Int,
        shortTitle: String,
        isPhoto: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val pct = percent.coerceIn(0, 100)
        val cleanTitle = shortTitle.take(34)
        publish(
            EmoCoachMessage(
                id = "tiktok_dl_progress",
                severity = CoachSeverity.THINKING,
                boardTitle = "DL $pct%",
                subtitleBanglish = if (isPhoto) {
                    "TikTok photo save hochhe ($pct%) · $cleanTitle"
                } else {
                    "TikTok HD video save hochhe ($pct%) · $cleanTitle"
                },
                subtitleBangla = if (isPhoto) {
                    "TikTok ফটো সেভ হচ্ছে ($pct%) · $cleanTitle"
                } else {
                    "TikTok HD ভিডিও সেভ হচ্ছে ($pct%) · $cleanTitle"
                },
                fixAction = FixAction.NONE,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + THINKING_TIMEOUT_MS,
                sourceTag = "tiktok_dl",
            ),
            nowMs = nowMs,
        )
    }

    fun reportTikTokSaved(
        shortTitle: String,
        isVideo: Boolean,
        mediaCount: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cleanTitle = shortTitle.take(36)
        val countLabel = if (!isVideo && mediaCount > 1) "$mediaCount photos" else if (isVideo) "HD video" else "photo"
        val countLabelBn = if (!isVideo && mediaCount > 1) "${mediaCount}টি ফটো" else if (isVideo) "HD ভিডিও" else "ফটো"
        publish(
            EmoCoachMessage(
                id = "tiktok_dl_saved_$nowMs",
                severity = CoachSeverity.READY,
                boardTitle = "SAVED ✓",
                subtitleBanglish = "Gallery te save hoyeche ($countLabel) ✓ · $cleanTitle",
                subtitleBangla = "গ্যালারিতে সেভ হয়েছে ($countLabelBn) ✓ · $cleanTitle",
                fixLabelBanglish = "Gallery",
                fixLabelBangla = "গ্যালারি",
                fixAction = FixAction.OPEN_TIKTOK_MEDIA,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + 5_500L,
                sourceTag = "tiktok_dl",
            ),
            nowMs = nowMs,
        )
    }

    fun reportTikTokError(
        detailEn: String?,
        detailBn: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val en = detailEn?.take(48)?.takeIf { it.isNotBlank() } ?: "Link unavailable"
        val bn = detailBn?.take(48)?.takeIf { it.isNotBlank() } ?: "ডাউনলোড ব্যর্থ"
        publish(
            EmoCoachMessage(
                id = "tiktok_dl_error_$nowMs",
                severity = CoachSeverity.ERROR,
                boardTitle = "DL FAIL",
                subtitleBanglish = "TikTok download hoyni ($en) — Copypad theke Retry dao",
                subtitleBangla = "TikTok ডাউনলোড হয়নি ($bn) — Copypad থেকে Retry দিন",
                fixAction = FixAction.NONE,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + 7_000L,
                sourceTag = "tiktok_dl",
            ),
            nowMs = nowMs,
        )
    }

    fun clearTikTokProgress() {
        val cur = _activeMessage.value ?: return
        if (cur.sourceTag == "tiktok_dl") {
            _activeMessage.value = null
            lastPublishedSignature = ""
        }
    }

    // ------------------------------------------------------------------ Contextual App Coaching

    fun onForegroundAppChanged(
        ctx: Context,
        packageName: String?,
        isPasswordOrSensitive: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!AssistantPrefs.emoKeyboardCoachEnabled(ctx)) return
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return

        if (isPasswordOrSensitive) {
            if (lastObservedPkg != "$pkg#priv") {
                lastObservedPkg = "$pkg#priv"
                publish(
                    EmoCoachMessage(
                        id = "privacy_shield",
                        severity = CoachSeverity.READY,
                        boardTitle = "SAFE 🔒",
                        subtitleBanglish = "Password field — EMO privacy mode e ache",
                        subtitleBangla = "পাসওয়ার্ড ঘর — EMO প্রাইভেসি মোডে আছে",
                        createdAtMs = nowMs,
                        expiresAtMs = nowMs + 4_000L,
                        sourceTag = "privacy",
                    ),
                    nowMs = nowMs,
                )
            }
            return
        }

        if (pkg == lastObservedPkg) return
        lastObservedPkg = pkg

        val health = inspectSystemHealth(ctx)
        val isChatApp = isKnownChatPackage(pkg)
        val isBrowserOrMedia = isBrowserOrMediaPackage(pkg)

        when {
            isChatApp -> {
                val categoryKey = "chat_$pkg"
                if (!shouldShowTipFor(categoryKey, nowMs)) return
                when {
                    !health.hasApiKey -> reportMissingSetting(MissingSettingKind.API_KEY, nowMs = nowMs)
                    health.cooldownKeys > 0 && health.readyKeys == 0 ->
                        reportAiLimitExhausted(health.soonestCooldownSec, health.totalKeys, nowMs = nowMs)
                    !health.accessibilityOn -> publish(
                        EmoCoachMessage(
                            id = "tip_chat_a11y",
                            severity = CoachSeverity.COACHING_TIP,
                            boardTitle = "TIP ✨",
                            subtitleBanglish = "Chat app open! Auto-Reply chalate Accessibility on koro",
                            subtitleBangla = "চ্যাট অ্যাপ খোলা! অটো-রিপ্লাই চালাতে Accessibility চালু করো",
                            fixLabelBanglish = "On Koro",
                            fixLabelBangla = "চালু করো",
                            fixAction = FixAction.OPEN_ACCESSIBILITY,
                            createdAtMs = nowMs,
                            expiresAtMs = nowMs + TIP_TTL_MS,
                            sourceTag = "tip_chat",
                        ),
                        nowMs = nowMs,
                    )
                    else -> publish(
                        EmoCoachMessage(
                            id = "tip_chat_ai",
                            severity = CoachSeverity.COACHING_TIP,
                            boardTitle = "TIP ✨",
                            subtitleBanglish = "Chat app e acho — fast reply er jonno ✨AI ba AFK use koro!",
                            subtitleBangla = "চ্যাট অ্যাপে আছো — দ্রুত উত্তরের জন্য ✨AI বা AFK ব্যবহার করো!",
                            fixLabelBanglish = "Try ✨AI",
                            fixLabelBangla = "✨AI চালাও",
                            fixAction = FixAction.TRIGGER_AI_REPLY,
                            createdAtMs = nowMs,
                            expiresAtMs = nowMs + TIP_TTL_MS,
                            sourceTag = "tip_chat",
                        ),
                        nowMs = nowMs,
                    )
                }
            }
            isBrowserOrMedia -> {
                val categoryKey = "media_$pkg"
                if (!shouldShowTipFor(categoryKey, nowMs)) return
                publish(
                    EmoCoachMessage(
                        id = "tip_media_voice",
                        severity = CoachSeverity.COACHING_TIP,
                        boardTitle = "JARVIS 🎤",
                        subtitleBanglish = "Bollei kaj hobe! Video search ba control korte Mic/Jarvis dao",
                        subtitleBangla = "মুখে বললেই হবে! ভিডিও সার্চ বা কন্ট্রোল করতে Mic/Jarvis দাও",
                        fixLabelBanglish = if (health.micOn) "Mic 🎤" else "Allow Mic",
                        fixLabelBangla = if (health.micOn) "Mic 🎤" else "মাইক দাও",
                        fixAction = if (health.micOn) FixAction.START_VOICE else FixAction.REQUEST_MIC,
                        createdAtMs = nowMs,
                        expiresAtMs = nowMs + TIP_TTL_MS,
                        sourceTag = "tip_media",
                    ),
                    nowMs = nowMs,
                )
            }
        }
    }

    fun onBackspaceBurst(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        if (!AssistantPrefs.emoKeyboardCoachEnabled(ctx)) return
        if (nowMs - lastBackspaceTipMs < APP_TIP_COOLDOWN_MS) return
        lastBackspaceTipMs = nowMs
        publish(
            EmoCoachMessage(
                id = "tip_typo_autofix",
                severity = CoachSeverity.COACHING_TIP,
                boardTitle = "TIP 💡",
                subtitleBanglish = "Typo hole bar bar delete na kore uporer green suggestion tap koro!",
                subtitleBangla = "বানান ভুল হলে না মুছে উপরের সাজেশন ট্যাপ করলেই ঠিক হবে!",
                fixLabelBanglish = "Theme Hub",
                fixLabelBangla = "থিম স্ক্রিন",
                fixAction = FixAction.OPEN_THEMES_COACH,
                createdAtMs = nowMs,
                expiresAtMs = nowMs + 7_500L,
                sourceTag = "tip_typo",
            ),
            nowMs = nowMs,
        )
    }

    /** Interactive Theme Screen preview presets so users can test EMO's board right on the Theme screen. */
    fun previewForThemeScreen(preset: ThemePreviewPreset, ctx: Context) {
        val now = System.currentTimeMillis()
        when (preset) {
            ThemePreviewPreset.THINKING_REPLY -> reportAiThinking(
                sourceTag = "theme_preview",
                boardTitle = "VABTECHE",
                subtitleBanglish = "Chat reply vabteche... Flash-Lite fast mode e ready korchi ⚡",
                subtitleBangla = "চ্যাট রিপ্লাই ভাবছে... Flash-Lite ফাস্ট মোডে তৈরি করছি ⚡",
                nowMs = now,
            )
            ThemePreviewPreset.AI_LIMIT -> reportAiLimitExhausted(
                cooldownSec = 42,
                totalKeys = 1,
                missingKey = false,
                nowMs = now,
            )
            ThemePreviewPreset.MISSING_SETTING -> reportMissingSetting(
                kind = MissingSettingKind.ACCESSIBILITY,
                nowMs = now,
            )
            ThemePreviewPreset.APP_TIP -> publish(
                EmoCoachMessage(
                    id = "theme_preview_tip",
                    severity = CoachSeverity.COACHING_TIP,
                    boardTitle = "TIP ✨",
                    subtitleBanglish = "WhatsApp e busy thakle AFK dao — EMO নিজেই smart reply dibe!",
                    subtitleBangla = "WhatsApp-এ ব্যস্ত থাকলে AFK দাও — EMO নিজেই স্মার্ট রিপ্লাই দেবে!",
                    fixLabelBanglish = "Try ✨AI",
                    fixLabelBangla = "✨AI চালাও",
                    fixAction = FixAction.OPEN_THEMES_COACH,
                    createdAtMs = now,
                    expiresAtMs = now + 10_000L,
                    sourceTag = "theme_preview",
                ),
                nowMs = now,
            )
            ThemePreviewPreset.LIVE_DIAGNOSTICS -> {
                val health = inspectSystemHealth(ctx)
                when {
                    !health.hasApiKey -> reportMissingSetting(MissingSettingKind.API_KEY, now)
                    !health.accessibilityOn -> reportMissingSetting(MissingSettingKind.ACCESSIBILITY, now)
                    !health.micOn -> reportMissingSetting(MissingSettingKind.MICROPHONE, now)
                    !health.overlayOn -> reportMissingSetting(MissingSettingKind.OVERLAY, now)
                    else -> reportSuccessOrReady(
                        boardTitle = "ALL GOOD!",
                        banglish = "Shob ready Boss! Fast AI, Accessibility & Voice 100% active ⚡",
                        bangla = "সব প্রস্তুত বস! Fast AI, Accessibility ও Voice ১০০% চালু ⚡",
                        durationMs = 6_000L,
                        nowMs = now,
                    )
                }
            }
        }
    }

    fun inspectSystemHealth(ctx: Context): SystemHealthSnapshot {
        val pool = GeminiConfig.poolSummary(ctx)
        val hasKey = GeminiConfig.hasKey(ctx) || pool.totalUserKeys > 0
        val a11yOn = AssistantSetup.isAccessibilityOn(ctx)
        val overlayOn = AssistantSetup.canOverlay(ctx)
        val micOn = AssistantSetup.hasMic(ctx)
        val netOn = isInternetConnected(ctx)
        val fastAi = AssistantPrefs.fastAiModeEnabled(ctx)
        val coachOn = AssistantPrefs.emoKeyboardCoachEnabled(ctx)

        val issues = listOf(
            ReadinessIssue(
                id = "issue_key",
                titleBanglish = when {
                    !hasKey -> "Gemini API Key add kora hoy ni"
                    pool.readyCount == 0 && pool.cooldownCount > 0 ->
                        "AI Limit shesh (${pool.soonestCooldownSec}s wait)"
                    else -> "AI Key ready (${pool.readyCount.coerceAtLeast(1)} active)"
                },
                titleBangla = when {
                    !hasKey -> "Gemini API Key যোগ করা হয়নি"
                    pool.readyCount == 0 && pool.cooldownCount > 0 ->
                        "AI লিমিট শেষ (${pool.soonestCooldownSec}s বাকি)"
                    else -> "AI Key সচল (${pool.readyCount.coerceAtLeast(1)}টি)"
                },
                fixLabelBanglish = if (!hasKey || pool.readyCount == 0) "Vault" else "OK",
                fixLabelBangla = if (!hasKey || pool.readyCount == 0) "Vault" else "সচল",
                fixAction = FixAction.OPEN_API_VAULT,
                isHealthy = hasKey && (pool.readyCount > 0 || pool.hasEnvFallback),
            ),
            ReadinessIssue(
                id = "issue_a11y",
                titleBanglish = if (a11yOn) "Accessibility Service active" else "Accessibility Service on koro ni",
                titleBangla = if (a11yOn) "Accessibility চালু আছে" else "Accessibility চালু করা হয়নি",
                fixLabelBanglish = if (a11yOn) "OK" else "On Koro",
                fixLabelBangla = if (a11yOn) "সচল" else "চালু করো",
                fixAction = FixAction.OPEN_ACCESSIBILITY,
                isHealthy = a11yOn,
            ),
            ReadinessIssue(
                id = "issue_mic",
                titleBanglish = if (micOn) "Microphone permission active" else "Mic permission on koro ni",
                titleBangla = if (micOn) "মাইক্রোফোন চালু আছে" else "মাইক্রোফোন অনুমতি দেওয়া হয়নি",
                fixLabelBanglish = if (micOn) "OK" else "Allow",
                fixLabelBangla = if (micOn) "সচল" else "অনুমতি",
                fixAction = FixAction.REQUEST_MIC,
                isHealthy = micOn,
            ),
            ReadinessIssue(
                id = "issue_overlay",
                titleBanglish = if (overlayOn) "Floating EMO Overlay active" else "Overlay permission off ache",
                titleBangla = if (overlayOn) "ফ্লোটিং EMO ওভারলে চালু" else "Overlay পারমিশন বন্ধ আছে",
                fixLabelBanglish = if (overlayOn) "OK" else "Allow",
                fixLabelBangla = if (overlayOn) "সচল" else "অনুমতি",
                fixAction = FixAction.OPEN_OVERLAY,
                isHealthy = overlayOn,
            ),
            ReadinessIssue(
                id = "issue_net",
                titleBanglish = if (netOn) "Internet connection active" else "Internet off — AI offline",
                titleBangla = if (netOn) "ইন্টারনেট সংযোগ আছে" else "ইন্টারনেট বন্ধ — AI অফলাইন",
                fixLabelBanglish = if (netOn) "OK" else "Wi-Fi",
                fixLabelBangla = if (netOn) "সচল" else "নেট চালু",
                fixAction = FixAction.OPEN_WIFI,
                isHealthy = netOn,
            ),
        )

        return SystemHealthSnapshot(
            hasApiKey = hasKey,
            readyKeys = if (pool.readyCount > 0) pool.readyCount else if (pool.hasEnvFallback) 1 else 0,
            totalKeys = pool.totalUserKeys.coerceAtLeast(if (pool.hasEnvFallback) 1 else 0),
            cooldownKeys = pool.cooldownCount,
            soonestCooldownSec = pool.soonestCooldownSec,
            accessibilityOn = a11yOn,
            overlayOn = overlayOn,
            micOn = micOn,
            internetOn = netOn,
            fastAiEnabled = fastAi,
            coachEnabled = coachOn,
            issues = issues,
        )
    }

    private fun shouldShowTipFor(key: String, nowMs: Long): Boolean {
        val prev = tipLastShownMs[key] ?: 0L
        if (nowMs - prev < APP_TIP_COOLDOWN_MS) return false
        tipLastShownMs[key] = nowMs
        return true
    }

    internal fun isKnownChatPackage(pkg: String): Boolean {
        if (ChatScreenInspector.supportedMessengerFor(pkg) != null) return true
        return pkg.contains("whatsapp") ||
            pkg.contains("messenger") ||
            pkg.contains("telegram") ||
            pkg.contains("imo.") ||
            pkg.contains("viber") ||
            pkg.contains("discord") ||
            pkg.contains("instagram") ||
            pkg.contains("snapchat") ||
            pkg.contains("messaging") ||
            pkg.contains("chat")
    }

    internal fun isBrowserOrMediaPackage(pkg: String): Boolean =
        pkg.contains("chrome") ||
            pkg.contains("youtube") ||
            pkg.contains("browser") ||
            pkg.contains("firefox") ||
            pkg.contains("opera") ||
            pkg.contains("spotify") ||
            pkg.contains("tiktok")

    private fun isInternetConnected(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}
