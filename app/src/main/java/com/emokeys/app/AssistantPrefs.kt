package com.emokeys.app

import android.content.Context
import android.content.SharedPreferences

enum class ListeningMode {
    CONTINUOUS,
    PUSH_TO_TALK
}

enum class VoiceLangMode {
    AUTO_BILINGUAL,
    BANGLA,
    ENGLISH
}

enum class OverlayEdge {
    LEFT,
    RIGHT
}

enum class JarvisVoiceStyle {
    BANGLISH_BOSS,
    BANGLA_BOSS,
    ENGLISH_JARVIS
}

/**
 * Assistant runtime preferences (backed by AssistantConfig.PREFS).
 */
object AssistantPrefs {

    private const val KEY_STORAGE_TREE_URI = "storage_tree_uri"
    private const val KEY_CONFIRM_APP_CALL = "confirm_before_app_call"
    private const val KEY_CONFIRM_HUMAN_SEND = "confirm_before_human_send"
    private const val KEY_CONFIRM_AI_CHAT_SEND = "confirm_before_ai_chat_send"
    private const val KEY_APP_FLOW_TIMEOUT_SEC = "app_flow_timeout_sec"
    private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
    private const val KEY_LISTENING_MODE = "listening_mode"
    private const val KEY_OVERLAY_HUD_ENABLED = "overlay_hud_enabled"
    private const val KEY_OVERLAY_EDGE = "overlay_edge"
    private const val KEY_OVERLAY_Y_RATIO = "overlay_y_ratio"
    private const val KEY_AD_SKIP_ENABLED = "ad_skip_enabled"
    private const val KEY_AD_SKIP_GAMES_ENABLED = "ad_skip_games_enabled"
    private const val KEY_AD_SKIP_COUNT = "ad_skip_count"
    private const val KEY_AD_SKIP_LAST = "ad_skip_last"
    private const val KEY_SCROLL_CONTENT_DIR = "scroll_by_content_direction"
    private const val KEY_EMO_BODY_SENSORS_CENTER = "emo_body_sensors_in_center"
    private const val KEY_EMO_VOICE_SFX_ENABLED = "emo_voice_sfx_enabled"
    private const val KEY_EMO_HAPTICS_ENABLED = "emo_haptics_enabled"
    private const val KEY_EMO_CAMERA_EYES_ENABLED = "emo_camera_eyes_enabled"
    private const val KEY_EMO_HD_EYES_ENABLED = "emo_hd_eyes_enabled"
    private const val KEY_EMO_BODY_SKIN = "emo_body_skin"
    private const val KEY_EMO_VISUAL_MODE = "emo_visual_mode"
    private const val KEY_EMO_FORM = "emo_form"
    private const val KEY_EMO_SCREEN_ROAM_ENABLED = "emo_screen_roam_enabled"
    private const val KEY_EMO_AUTO_PROPS_ENABLED = "emo_auto_props_enabled"
    private const val KEY_APP_LANGUAGE = "app_language"
    private const val KEY_VOICE_LANG_MODE = "voice_lang_mode"
    private const val KEY_OVERLAY_X_RATIO = "overlay_x_ratio"
    private const val KEY_JARVIS_VOICE_REPLY = "jarvis_voice_reply_enabled"
    private const val KEY_JARVIS_FOLLOWUP_LISTEN = "jarvis_followup_listen_enabled"
    private const val KEY_JARVIS_BARGE_IN = "jarvis_barge_in_enabled"
    private const val KEY_JARVIS_VOICE_STYLE = "jarvis_voice_style"
    private const val KEY_JARVIS_SPEECH_RATE = "jarvis_speech_rate"
    private const val KEY_FAST_AI_MODE = "fast_ai_mode_enabled"
    private const val KEY_EMO_KEYBOARD_COACH = "emo_keyboard_coach_enabled"
    private const val KEY_TOOL_DRAWER_STYLE = "tool_drawer_style"
    private const val KEY_TOOL_DRAWER_AUTO_CLOSE = "tool_drawer_auto_close"
    private const val KEY_FEED_BASE_URL = "web_feed_base_url"
    private const val KEY_FEED_CACHE_JSON = "web_feed_cache_json"
    private const val KEY_FEED_ETAG = "web_feed_etag"
    private const val KEY_FEED_LAST_CHECK_MS = "web_feed_last_check_ms"
    private const val KEY_FEED_SEEN_SIG = "web_feed_seen_signature"
    private const val KEY_FEED_NOTIFY_IN_KEYBOARD = "web_feed_notify_in_keyboard"
    private const val KEY_WEB_STICKERS_JSON = "web_stickers_cache_json"
    private const val KEY_WEB_STICKERS_ETAG = "web_stickers_etag"
    private const val KEY_WEB_STICKERS_LAST_CHECK_MS = "web_stickers_last_check_ms"
    private const val KEY_WEB_STICKERS_CUSTOM_JSON = "web_stickers_custom_urls_json"
    private const val KEY_WALLPAPERS_JSON = "live_wallpapers_cache_json"
    private const val KEY_WALLPAPERS_ETAG = "live_wallpapers_etag"
    private const val KEY_WALLPAPERS_LAST_CHECK_MS = "live_wallpapers_last_check_ms"
    private const val KEY_PHOTO_WALLPAPERS_JSON = "photo_wallpapers_cache_json"
    private const val KEY_PHOTO_WALLPAPERS_ETAG = "photo_wallpapers_etag"
    private const val KEY_PHOTO_WALLPAPERS_LAST_CHECK_MS = "photo_wallpapers_last_check_ms"

    const val DEFAULT_FEED_BASE_URL = "https://www.naxxivo.online"
    const val OFFICIAL_STICKERS_URL = "$DEFAULT_FEED_BASE_URL/stickers.json"
    const val OFFICIAL_WALLPAPERS_URL = "$DEFAULT_FEED_BASE_URL/wallpapers.json"
    const val OFFICIAL_PHOTO_WALLPAPERS_URL = "$DEFAULT_FEED_BASE_URL/photo-wallpapers.json"

    const val MIN_FLOW_TIMEOUT_SEC = 2
    const val MAX_FLOW_TIMEOUT_SEC = 15
    const val DEFAULT_FLOW_TIMEOUT_SEC = 6
    const val DEFAULT_OVERLAY_Y_RATIO = 0.34f
    const val MIN_OVERLAY_Y_RATIO = 0.12f
    const val MAX_OVERLAY_Y_RATIO = 0.78f

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(AssistantConfig.PREFS, Context.MODE_PRIVATE)

    fun scrollByContentDirection(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_SCROLL_CONTENT_DIR, true)

    fun setScrollByContentDirection(ctx: Context, byContent: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_SCROLL_CONTENT_DIR, byContent).apply()
    }

    fun storageTreeUri(ctx: Context): String? =
        prefs(ctx).getString(KEY_STORAGE_TREE_URI, null)?.takeIf { it.isNotBlank() }

    fun setStorageTreeUri(ctx: Context, uri: String?) {
        prefs(ctx).edit().apply {
            if (uri.isNullOrBlank()) remove(KEY_STORAGE_TREE_URI)
            else putString(KEY_STORAGE_TREE_URI, uri)
        }.apply()
    }

    fun confirmBeforeAppCall(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_CONFIRM_APP_CALL, true)

    fun setConfirmBeforeAppCall(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_CONFIRM_APP_CALL, value).apply()
    }

    fun confirmBeforeHumanSend(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_CONFIRM_HUMAN_SEND, true)

    fun setConfirmBeforeHumanSend(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_CONFIRM_HUMAN_SEND, value).apply()
    }

    fun confirmBeforeAiChatSend(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_CONFIRM_AI_CHAT_SEND, false)

    fun setConfirmBeforeAiChatSend(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_CONFIRM_AI_CHAT_SEND, value).apply()
    }

    fun appFlowTimeoutSec(ctx: Context): Int =
        prefs(ctx).getInt(KEY_APP_FLOW_TIMEOUT_SEC, DEFAULT_FLOW_TIMEOUT_SEC)
            .coerceIn(MIN_FLOW_TIMEOUT_SEC, MAX_FLOW_TIMEOUT_SEC)

    fun setAppFlowTimeoutSec(ctx: Context, sec: Int) {
        prefs(ctx).edit()
            .putInt(KEY_APP_FLOW_TIMEOUT_SEC, sec.coerceIn(MIN_FLOW_TIMEOUT_SEC, MAX_FLOW_TIMEOUT_SEC))
            .apply()
    }

    fun appFlowTimeoutMs(ctx: Context): Long = appFlowTimeoutSec(ctx) * 1000L

    fun blockedPackages(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_BLOCKED_PACKAGES, emptySet()) ?: emptySet()

    fun setBlockedPackages(ctx: Context, pkgs: Set<String>) {
        prefs(ctx).edit().putStringSet(KEY_BLOCKED_PACKAGES, pkgs.toSet()).apply()
    }

    fun listeningMode(ctx: Context): ListeningMode {
        val raw = prefs(ctx).getString(KEY_LISTENING_MODE, ListeningMode.CONTINUOUS.name)
        return ListeningMode.values().firstOrNull { it.name == raw } ?: ListeningMode.CONTINUOUS
    }

    fun setListeningMode(ctx: Context, mode: ListeningMode) {
        prefs(ctx).edit().putString(KEY_LISTENING_MODE, mode.name).apply()
    }

    fun overlayHudEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_OVERLAY_HUD_ENABLED, true)

    fun setOverlayHudEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_OVERLAY_HUD_ENABLED, enabled).apply()
    }

    fun overlayEdge(ctx: Context): OverlayEdge {
        val raw = prefs(ctx).getString(KEY_OVERLAY_EDGE, OverlayEdge.RIGHT.name)
        return OverlayEdge.values().firstOrNull { it.name == raw } ?: OverlayEdge.RIGHT
    }

    fun setOverlayEdge(ctx: Context, edge: OverlayEdge) {
        prefs(ctx).edit().putString(KEY_OVERLAY_EDGE, edge.name).apply()
    }

    fun overlayYRatio(ctx: Context): Float =
        prefs(ctx).getFloat(KEY_OVERLAY_Y_RATIO, DEFAULT_OVERLAY_Y_RATIO)
            .coerceIn(MIN_OVERLAY_Y_RATIO, MAX_OVERLAY_Y_RATIO)

    fun setOverlayYRatio(ctx: Context, ratio: Float) {
        prefs(ctx).edit()
            .putFloat(KEY_OVERLAY_Y_RATIO, ratio.coerceIn(MIN_OVERLAY_Y_RATIO, MAX_OVERLAY_Y_RATIO))
            .apply()
    }

    fun resetOverlayPosition(ctx: Context) {
        prefs(ctx).edit()
            .putString(KEY_OVERLAY_EDGE, OverlayEdge.RIGHT.name)
            .putFloat(KEY_OVERLAY_Y_RATIO, DEFAULT_OVERLAY_Y_RATIO)
            .remove(KEY_OVERLAY_X_RATIO)
            .apply()
    }

    fun overlayXRatio(ctx: Context): Float? {
        val p = prefs(ctx)
        if (!p.contains(KEY_OVERLAY_X_RATIO)) return null
        return p.getFloat(KEY_OVERLAY_X_RATIO, 0.85f).coerceIn(0.0f, 1.0f)
    }

    fun setOverlayXRatio(ctx: Context, ratio: Float) {
        prefs(ctx).edit()
            .putFloat(KEY_OVERLAY_X_RATIO, ratio.coerceIn(0.0f, 1.0f))
            .apply()
    }

    fun adSkipEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_AD_SKIP_ENABLED, true)

    fun setAdSkipEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_AD_SKIP_ENABLED, enabled).apply()
    }

    fun adSkipGamesEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_AD_SKIP_GAMES_ENABLED, true)

    fun setAdSkipGamesEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_AD_SKIP_GAMES_ENABLED, enabled).apply()
    }

    fun adSkipCount(ctx: Context): Int =
        prefs(ctx).getInt(KEY_AD_SKIP_COUNT, 0).coerceAtLeast(0)

    fun lastAdSkipInfo(ctx: Context): String? =
        prefs(ctx).getString(KEY_AD_SKIP_LAST, null)?.takeIf { it.isNotBlank() }

    fun recordAdSkip(ctx: Context, label: String) {
        val next = adSkipCount(ctx) + 1
        prefs(ctx).edit()
            .putInt(KEY_AD_SKIP_COUNT, next)
            .putString(KEY_AD_SKIP_LAST, label.take(64))
            .apply()
    }

    fun emoBodySensorsInCenter(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_BODY_SENSORS_CENTER, false)

    fun setEmoBodySensorsInCenter(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_BODY_SENSORS_CENTER, enabled).apply()
    }

    fun emoVoiceSfxEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_VOICE_SFX_ENABLED, true)

    fun setEmoVoiceSfxEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_VOICE_SFX_ENABLED, enabled).apply()
    }

    fun emoHapticsEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_HAPTICS_ENABLED, true)

    fun setEmoHapticsEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_HAPTICS_ENABLED, enabled).apply()
    }

    fun emoCameraEyesEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_CAMERA_EYES_ENABLED, false)

    fun setEmoCameraEyesEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_CAMERA_EYES_ENABLED, enabled).apply()
    }

    fun emoHdEyesEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_HD_EYES_ENABLED, true)

    fun setEmoHdEyesEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_HD_EYES_ENABLED, enabled).apply()
    }

    fun emoBodySkin(ctx: Context): com.emokeys.app.robot.RobotBodySkin {
        val raw = prefs(ctx).getString(KEY_EMO_BODY_SKIN, com.emokeys.app.robot.RobotBodySkin.LAVENDER_3D.name)
        return com.emokeys.app.robot.RobotBodySkin.entries.firstOrNull { it.name == raw }
            ?: com.emokeys.app.robot.RobotBodySkin.LAVENDER_3D
    }

    fun setEmoBodySkin(ctx: Context, skin: com.emokeys.app.robot.RobotBodySkin) {
        val form = if (skin == com.emokeys.app.robot.RobotBodySkin.LAVENDER_3D) {
            com.emokeys.app.robot.EmoForm.PURPLE_BODY
        } else {
            com.emokeys.app.robot.EmoForm.BLUE_BODY
        }
        prefs(ctx).edit()
            .putString(KEY_EMO_BODY_SKIN, skin.name)
            .putString(KEY_EMO_FORM, form.name)
            .apply()
    }

    fun emoForm(ctx: Context): com.emokeys.app.robot.EmoForm {
        val raw = prefs(ctx).getString(KEY_EMO_FORM, null)
        val parsed = raw?.let { name ->
            com.emokeys.app.robot.EmoForm.entries.firstOrNull { it.name == name }
        }
        if (parsed != null) return parsed
        return if (emoBodySkin(ctx) == com.emokeys.app.robot.RobotBodySkin.LAVENDER_3D) {
            com.emokeys.app.robot.EmoForm.PURPLE_BODY
        } else {
            com.emokeys.app.robot.EmoForm.BLUE_BODY
        }
    }

    /** ThemeStore থিম সিলেক্ট করলে শুধু internal form সংরক্ষণ করে (recursion এড়াতে)। */
    fun syncEmoFormFromTheme(ctx: Context, form: com.emokeys.app.robot.EmoForm) {
        val editor = prefs(ctx).edit().putString(KEY_EMO_FORM, form.name)
        if (form != com.emokeys.app.robot.EmoForm.OLD_FACE) {
            editor.putString(KEY_EMO_BODY_SKIN, form.bodySkin.name)
        }
        editor.apply()
        com.emokeys.app.robot.EmoBrainHub.syncPersonality(form)
    }

    fun setEmoForm(ctx: Context, form: com.emokeys.app.robot.EmoForm) {
        syncEmoFormFromTheme(ctx, form)
        // Active EMO theme থাকলে সেটিও সাথে সাথে নতুন রূপের থিমে সিঙ্ক করি
        val currentThemeId = ThemeStore.selectedId(ctx)
        if (Themes.isEmoThemeId(currentThemeId)) {
            ThemeStore.setSelectedId(ctx, Themes.themeIdForEmoForm(form))
        } else {
            AppAppearancePrefs.onThemeOrEmoChanged(ctx)
        }
    }

    fun emoVisualMode(ctx: Context): com.emokeys.app.robot.EmoVisualMode {
        val raw = prefs(ctx).getString(KEY_EMO_VISUAL_MODE, com.emokeys.app.robot.EmoVisualMode.AUTO_UNIFIED.name)
        return com.emokeys.app.robot.EmoVisualMode.entries.firstOrNull { it.name == raw }
            ?: com.emokeys.app.robot.EmoVisualMode.AUTO_UNIFIED
    }

    fun setEmoVisualMode(ctx: Context, mode: com.emokeys.app.robot.EmoVisualMode) {
        prefs(ctx).edit().putString(KEY_EMO_VISUAL_MODE, mode.name).apply()
    }

    /** Overlay permission পেলে EMO নিজে থেকেই স্ক্রিনে ঘুরে বেড়াতে পারবে কিনা (Auto + Toggle)। */
    fun emoScreenRoamEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_SCREEN_ROAM_ENABLED, true)

    fun setEmoScreenRoamEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_SCREEN_ROAM_ENABLED, enabled).apply()
    }

    /** Real-Life Brain নিজে থেকে Headphones, Mic বা Guitar ব্যবহার করতে পারবে কিনা। */
    fun emoAutoPropsEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_AUTO_PROPS_ENABLED, true)

    fun setEmoAutoPropsEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_AUTO_PROPS_ENABLED, enabled).apply()
    }

    fun appLanguageCode(ctx: Context): String =
        prefs(ctx).getString(KEY_APP_LANGUAGE, "en")?.takeIf { it.isNotBlank() } ?: "en"

    fun setAppLanguageCode(ctx: Context, code: String) {
        prefs(ctx).edit().putString(KEY_APP_LANGUAGE, code).apply()
    }

    fun voiceLangMode(ctx: Context): VoiceLangMode {
        val raw = prefs(ctx).getString(KEY_VOICE_LANG_MODE, VoiceLangMode.AUTO_BILINGUAL.name)
        return VoiceLangMode.values().firstOrNull { it.name == raw } ?: VoiceLangMode.AUTO_BILINGUAL
    }

    fun setVoiceLangMode(ctx: Context, mode: VoiceLangMode) {
        prefs(ctx).edit().putString(KEY_VOICE_LANG_MODE, mode.name).apply()
    }

    fun jarvisVoiceReplyEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_JARVIS_VOICE_REPLY, true)

    fun setJarvisVoiceReplyEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_JARVIS_VOICE_REPLY, enabled).apply()
    }

    fun jarvisFollowUpListenEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_JARVIS_FOLLOWUP_LISTEN, true)

    fun setJarvisFollowUpListenEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_JARVIS_FOLLOWUP_LISTEN, enabled).apply()
    }

    fun jarvisBargeInEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_JARVIS_BARGE_IN, true)

    fun setJarvisBargeInEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_JARVIS_BARGE_IN, enabled).apply()
    }

    fun jarvisVoiceStyle(ctx: Context): JarvisVoiceStyle {
        val raw = prefs(ctx).getString(KEY_JARVIS_VOICE_STYLE, JarvisVoiceStyle.BANGLISH_BOSS.name)
        return JarvisVoiceStyle.entries.firstOrNull { it.name == raw } ?: JarvisVoiceStyle.BANGLISH_BOSS
    }

    fun setJarvisVoiceStyle(ctx: Context, style: JarvisVoiceStyle) {
        prefs(ctx).edit().putString(KEY_JARVIS_VOICE_STYLE, style.name).apply()
    }

    fun jarvisSpeechRate(ctx: Context): Float =
        prefs(ctx).getFloat(KEY_JARVIS_SPEECH_RATE, 1.0f).coerceIn(0.75f, 1.35f)

    fun setJarvisSpeechRate(ctx: Context, rate: Float) {
        prefs(ctx).edit().putFloat(KEY_JARVIS_SPEECH_RATE, rate.coerceIn(0.75f, 1.35f)).apply()
    }

    /** Fast Flash-Lite first + zero thinking delay for low-latency Auto-Reply, Smart Replies, and Jarvis. */
    fun fastAiModeEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_FAST_AI_MODE, true)

    fun setFastAiModeEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_FAST_AI_MODE, enabled).apply()
    }

    /** Live Keyboard EMO Board + Scrolling Subtitles + App-Matched Coach Tips (off by default). */
    fun emoKeyboardCoachEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_EMO_KEYBOARD_COACH, false)

    fun setEmoKeyboardCoachEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_EMO_KEYBOARD_COACH, enabled).apply()
        EmoKeyboardCoachHub.onCoachPreferenceChanged(enabled)
    }

    /** Preferred expandable Extra Tools Drawer style (Top Bar, Bottom Sheet, Side Rail, Floating Deck). */
    fun toolDrawerStyle(ctx: Context): ToolDrawerStyle =
        ToolDrawerStyle.fromId(prefs(ctx).getString(KEY_TOOL_DRAWER_STYLE, ToolDrawerStyle.TOP_BAR.id))

    fun setToolDrawerStyle(ctx: Context, style: ToolDrawerStyle) {
        prefs(ctx).edit().putString(KEY_TOOL_DRAWER_STYLE, style.id).apply()
    }

    /** Whether tapping an overlay/momentary tool automatically collapses the drawer. */
    fun toolDrawerAutoClose(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_TOOL_DRAWER_AUTO_CLOSE, true)

    fun setToolDrawerAutoClose(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_TOOL_DRAWER_AUTO_CLOSE, enabled).apply()
    }

    /** Official naxxivo.online portal base URL (automatically migrates any retired Netlify value). */
    fun webFeedBaseUrl(ctx: Context): String {
        val raw = prefs(ctx).getString(KEY_FEED_BASE_URL, null)?.trim().orEmpty()
        if (raw.contains("netlify.app", ignoreCase = true) || raw.isNotBlank()) {
            prefs(ctx).edit().remove(KEY_FEED_BASE_URL).apply()
        }
        return DEFAULT_FEED_BASE_URL
    }

    fun webFeedCacheJson(ctx: Context): String? =
        prefs(ctx).getString(KEY_FEED_CACHE_JSON, null)?.takeIf { it.isNotBlank() }

    fun setWebFeedCacheJson(ctx: Context, raw: String?) {
        prefs(ctx).edit().apply {
            if (raw.isNullOrBlank()) remove(KEY_FEED_CACHE_JSON)
            else putString(KEY_FEED_CACHE_JSON, raw)
        }.apply()
    }

    fun webFeedEtag(ctx: Context): String =
        prefs(ctx).getString(KEY_FEED_ETAG, "") ?: ""

    fun setWebFeedEtag(ctx: Context, etag: String) {
        prefs(ctx).edit().putString(KEY_FEED_ETAG, etag).apply()
    }

    fun webFeedLastCheckMs(ctx: Context): Long =
        prefs(ctx).getLong(KEY_FEED_LAST_CHECK_MS, 0L)

    fun setWebFeedLastCheckMs(ctx: Context, timeMs: Long) {
        prefs(ctx).edit().putLong(KEY_FEED_LAST_CHECK_MS, timeMs).apply()
    }

    fun webFeedSeenSignature(ctx: Context): String =
        prefs(ctx).getString(KEY_FEED_SEEN_SIG, "") ?: ""

    fun setWebFeedSeenSignature(ctx: Context, sig: String) {
        prefs(ctx).edit().putString(KEY_FEED_SEEN_SIG, sig).apply()
    }

    fun webFeedNotifyInKeyboard(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_FEED_NOTIFY_IN_KEYBOARD, true)

    fun setWebFeedNotifyInKeyboard(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_FEED_NOTIFY_IN_KEYBOARD, enabled).apply()
    }

    fun webStickersCacheJson(ctx: Context): String? =
        prefs(ctx).getString(KEY_WEB_STICKERS_JSON, null)?.takeIf { it.isNotBlank() }

    fun setWebStickersCacheJson(ctx: Context, raw: String?) {
        prefs(ctx).edit().apply {
            if (raw.isNullOrBlank()) remove(KEY_WEB_STICKERS_JSON)
            else putString(KEY_WEB_STICKERS_JSON, raw)
        }.apply()
    }

    fun webStickersEtag(ctx: Context): String =
        prefs(ctx).getString(KEY_WEB_STICKERS_ETAG, "") ?: ""

    fun setWebStickersEtag(ctx: Context, etag: String) {
        prefs(ctx).edit().putString(KEY_WEB_STICKERS_ETAG, etag).apply()
    }

    fun webStickersLastCheckMs(ctx: Context): Long =
        prefs(ctx).getLong(KEY_WEB_STICKERS_LAST_CHECK_MS, 0L)

    fun setWebStickersLastCheckMs(ctx: Context, timeMs: Long) {
        prefs(ctx).edit().putLong(KEY_WEB_STICKERS_LAST_CHECK_MS, timeMs).apply()
    }

    fun webStickersCustomJson(ctx: Context): String? =
        prefs(ctx).getString(KEY_WEB_STICKERS_CUSTOM_JSON, null)?.takeIf { it.isNotBlank() }

    fun setWebStickersCustomJson(ctx: Context, raw: String?) {
        prefs(ctx).edit().apply {
            if (raw.isNullOrBlank()) remove(KEY_WEB_STICKERS_CUSTOM_JSON)
            else putString(KEY_WEB_STICKERS_CUSTOM_JSON, raw)
        }.apply()
    }

    fun wallpapersCacheJson(ctx: Context): String? =
        prefs(ctx).getString(KEY_WALLPAPERS_JSON, null)?.takeIf { it.isNotBlank() }

    fun setWallpapersCacheJson(ctx: Context, raw: String?) {
        prefs(ctx).edit().apply {
            if (raw.isNullOrBlank()) remove(KEY_WALLPAPERS_JSON)
            else putString(KEY_WALLPAPERS_JSON, raw)
        }.apply()
    }

    fun wallpapersEtag(ctx: Context): String =
        prefs(ctx).getString(KEY_WALLPAPERS_ETAG, "") ?: ""

    fun setWallpapersEtag(ctx: Context, etag: String) {
        prefs(ctx).edit().putString(KEY_WALLPAPERS_ETAG, etag).apply()
    }

    fun wallpapersLastCheckMs(ctx: Context): Long =
        prefs(ctx).getLong(KEY_WALLPAPERS_LAST_CHECK_MS, 0L)

    fun setWallpapersLastCheckMs(ctx: Context, timeMs: Long) {
        prefs(ctx).edit().putLong(KEY_WALLPAPERS_LAST_CHECK_MS, timeMs).apply()
    }

    fun photoWallpapersCacheJson(ctx: Context): String? =
        prefs(ctx).getString(KEY_PHOTO_WALLPAPERS_JSON, null)?.takeIf { it.isNotBlank() }

    fun setPhotoWallpapersCacheJson(ctx: Context, raw: String?) {
        prefs(ctx).edit().apply {
            if (raw.isNullOrBlank()) remove(KEY_PHOTO_WALLPAPERS_JSON)
            else putString(KEY_PHOTO_WALLPAPERS_JSON, raw)
        }.apply()
    }

    fun photoWallpapersEtag(ctx: Context): String =
        prefs(ctx).getString(KEY_PHOTO_WALLPAPERS_ETAG, "") ?: ""

    fun setPhotoWallpapersEtag(ctx: Context, etag: String) {
        prefs(ctx).edit().putString(KEY_PHOTO_WALLPAPERS_ETAG, etag).apply()
    }

    fun photoWallpapersLastCheckMs(ctx: Context): Long =
        prefs(ctx).getLong(KEY_PHOTO_WALLPAPERS_LAST_CHECK_MS, 0L)

    fun setPhotoWallpapersLastCheckMs(ctx: Context, timeMs: Long) {
        prefs(ctx).edit().putLong(KEY_PHOTO_WALLPAPERS_LAST_CHECK_MS, timeMs).apply()
    }
}
