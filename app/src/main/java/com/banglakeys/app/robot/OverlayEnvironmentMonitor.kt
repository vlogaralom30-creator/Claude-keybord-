package com.banglakeys.app.robot

import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import java.util.concurrent.CopyOnWriteArraySet

/**
 * ফোনের ফোরগ্রাউন্ড অ্যাপ ক্যাটাগরি (Google Play policy-safe: কোনো `QUERY_ALL_PACKAGES` ছাড়া,
 * শুধু অ্যাক্টিভ উইন্ডো ও অডিও/কনফিগারেশন সিগন্যাল থেকে শ্রেণিবিন্যাস)।
 */
enum class ForegroundAppCategory {
    VIDEO_MEDIA,
    MUSIC_AUDIO,
    CHAT_SOCIAL,
    BROWSER_READ,
    GAME,
    HOME_LAUNCHER,
    PRODUCTIVITY,
    UNKNOWN,
}

/**
 * ওভারলে EMO-এর চারপাশের লাইভ পরিবেশ ও স্ক্রিন সীমারেখার অবস্থা।
 */
data class OverlayEnvironmentState(
    val foregroundPackage: String = "",
    val appCategory: ForegroundAppCategory = ForegroundAppCategory.UNKNOWN,
    val hasVideoSurface: Boolean = false,
    val isVideoFullscreenHint: Boolean = false,
    val isLandscape: Boolean = false,
    val isAudioPlaybackActive: Boolean = false,
    val isCallActive: Boolean = false,
    val imeVisible: Boolean = false,
    val imeTopY: Int = 0,
    val imeHeightPx: Int = 0,
    val screenWidthPx: Int = 0,
    val screenHeightPx: Int = 0,
    val statusInsetPx: Int = 0,
    val navInsetPx: Int = 0,
    val updatedAtMs: Long = 0L,
) {
    /**
     * ভিডিও বা মিডিয়া প্লেব্যাক চলাকালীন EMO যেন মাঝখানে বিরক্ত না করে সেজন্য কর্নার পার্কিং দরকার কি না।
     */
    val shouldParkInCorner: Boolean
        get() = isCallActive ||
            hasVideoSurface ||
            isVideoFullscreenHint ||
            appCategory == ForegroundAppCategory.VIDEO_MEDIA ||
            (isLandscape && isAudioPlaybackActive)
}

/**
 * হালকা UI নোড সিগন্যাল (Pure JVM-টেস্টযোগ্য ভিডিও সারফেস শনাক্তকরণের জন্য)।
 */
data class OverlayNodeSignal(
    val className: String = "",
    val viewId: String = "",
    val isVisible: Boolean = true,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

/**
 * স্ক্রিন সাইজ, কিবোর্ডের উচ্চতা, ভিডিও/অডিও এবং ওপেন থাকা অ্যাপের অবস্থা সমন্বয়কারী সিঙ্গেলটন হাব।
 */
object OverlayEnvironmentMonitor {

    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<(OverlayEnvironmentState) -> Unit>()

    @Volatile
    var state: OverlayEnvironmentState = OverlayEnvironmentState()
        private set

    fun addListener(listener: (OverlayEnvironmentState) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (OverlayEnvironmentState) -> Unit) {
        listeners.remove(listener)
    }

    fun updateForegroundSnapshot(
        packageName: String,
        hasVideoSurface: Boolean,
        isVideoFullscreenHint: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cleanPkg = packageName.trim()
        val category = if (cleanPkg.isEmpty()) ForegroundAppCategory.UNKNOWN else classifyPackage(cleanPkg)
        val updated: OverlayEnvironmentState
        synchronized(lock) {
            val cur = state
            if (cur.foregroundPackage == cleanPkg &&
                cur.appCategory == category &&
                cur.hasVideoSurface == hasVideoSurface &&
                cur.isVideoFullscreenHint == isVideoFullscreenHint
            ) {
                return
            }
            updated = cur.copy(
                foregroundPackage = cleanPkg,
                appCategory = category,
                hasVideoSurface = hasVideoSurface,
                isVideoFullscreenHint = isVideoFullscreenHint,
                updatedAtMs = nowMs,
            )
            state = updated
        }
        notifyListeners(updated)
    }

    fun updateImeBounds(
        visible: Boolean,
        imeTopY: Int,
        imeHeightPx: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cleanTop = if (visible && imeTopY > 0) imeTopY else 0
        val cleanH = if (visible && imeHeightPx > 0) imeHeightPx else 0
        val updated: OverlayEnvironmentState
        synchronized(lock) {
            val cur = state
            if (cur.imeVisible == visible && cur.imeTopY == cleanTop && cur.imeHeightPx == cleanH) {
                return
            }
            updated = cur.copy(
                imeVisible = visible,
                imeTopY = cleanTop,
                imeHeightPx = cleanH,
                updatedAtMs = nowMs,
            )
            state = updated
        }
        notifyListeners(updated)
    }

    fun refreshSystemMediaAndInsets(
        ctx: Context,
        screenWidthPx: Int,
        screenHeightPx: Int,
        statusInsetPx: Int,
        navInsetPx: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val isLandscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isMusicPlaying = try {
            am?.isMusicActive == true
        } catch (_: Exception) {
            false
        }
        val mode = try {
            am?.mode ?: AudioManager.MODE_NORMAL
        } catch (_: Exception) {
            AudioManager.MODE_NORMAL
        }
        val isCall = mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            (Build.VERSION.SDK_INT >= 33 && mode == AudioManager.MODE_CALL_SCREENING)

        val updated: OverlayEnvironmentState
        synchronized(lock) {
            val cur = state
            if (cur.isLandscape == isLandscape &&
                cur.isAudioPlaybackActive == isMusicPlaying &&
                cur.isCallActive == isCall &&
                cur.screenWidthPx == screenWidthPx &&
                cur.screenHeightPx == screenHeightPx &&
                cur.statusInsetPx == statusInsetPx &&
                cur.navInsetPx == navInsetPx
            ) {
                return
            }
            updated = cur.copy(
                isLandscape = isLandscape,
                isAudioPlaybackActive = isMusicPlaying,
                isCallActive = isCall,
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                statusInsetPx = statusInsetPx,
                navInsetPx = navInsetPx,
                updatedAtMs = nowMs,
            )
            state = updated
        }
        notifyListeners(updated)
    }

    fun reset() {
        synchronized(lock) {
            state = OverlayEnvironmentState()
        }
    }

    private fun notifyListeners(snapshot: OverlayEnvironmentState) {
        for (l in listeners) {
            l(snapshot)
        }
    }

    /**
     * প্যাকেজ নাম থেকে অ্যাপের ধরন নির্ণয় করে (Pure JVM-safe)।
     */
    fun classifyPackage(packageName: String): ForegroundAppCategory {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return ForegroundAppCategory.UNKNOWN

        // Music apps checked before general video substrings (e.g., YouTube Music before YouTube)
        if (pkg.contains("youtube.music") ||
            pkg.contains("youtubemusic") ||
            pkg.contains("spotify") ||
            pkg.contains("soundcloud") ||
            pkg.contains("jiosaavn") ||
            pkg.contains("gaana") ||
            pkg.contains("wynk") ||
            pkg.contains("shazam") ||
            pkg.contains("deezer") ||
            pkg.contains("tidal") ||
            pkg.contains("audiomack") ||
            pkg.contains("apple.android.music") ||
            pkg.contains("musicplayer")
        ) {
            return ForegroundAppCategory.MUSIC_AUDIO
        }

        if (pkg.contains("youtube") ||
            pkg.contains("tiktok") ||
            pkg.contains("musically") ||
            pkg.contains("trill") ||
            pkg.contains("netflix") ||
            pkg.contains("mxtech") ||
            pkg.contains("vlc") ||
            pkg.contains("hotstar") ||
            pkg.contains("toffee") ||
            pkg.contains("chorki") ||
            pkg.contains("hoichoi") ||
            pkg.contains("bioscope") ||
            pkg.contains("bilibili") ||
            pkg.contains("twitch") ||
            pkg.contains("disney") ||
            pkg.contains("avod") ||
            pkg.contains("primevideo") ||
            pkg.contains("hbo") ||
            pkg.contains("vimeo") ||
            pkg.contains("dailymotion") ||
            pkg.contains("kodi") ||
            pkg.contains("plex") ||
            pkg.contains("videoplayer") ||
            pkg.contains("exoplayer")
        ) {
            return ForegroundAppCategory.VIDEO_MEDIA
        }

        if (pkg.contains("whatsapp") ||
            pkg.contains("facebook.orca") ||
            pkg.contains("facebook.katana") ||
            pkg.contains("instagram") ||
            pkg.contains("telegram") ||
            pkg.contains("discord") ||
            pkg.contains("viber") ||
            pkg.contains("imo") ||
            pkg.contains("signal") ||
            pkg.contains("snapchat") ||
            pkg.contains("messaging") ||
            pkg.contains("mms") ||
            pkg.contains("threads") ||
            pkg.contains("twitter") ||
            pkg.contains("x.android") ||
            pkg.contains("reddit")
        ) {
            return ForegroundAppCategory.CHAT_SOCIAL
        }

        if (pkg.contains("chrome") ||
            pkg.contains("firefox") ||
            pkg.contains("opera") ||
            pkg.contains("emmx") ||
            pkg.contains("brave") ||
            pkg.contains("duckduckgo") ||
            pkg.contains("browser") ||
            pkg.contains("kindle") ||
            pkg.contains("adobe.reader") ||
            pkg.contains("docs.editors") ||
            pkg.contains("wikipedia")
        ) {
            return ForegroundAppCategory.BROWSER_READ
        }

        if (pkg.contains("pubg") ||
            pkg.contains("freefire") ||
            pkg.contains("roblox") ||
            pkg.contains("mobile.legends") ||
            pkg.contains("supercell") ||
            pkg.contains("minecraft") ||
            pkg.contains("genshin") ||
            pkg.contains("garena") ||
            pkg.contains("gameloft") ||
            pkg.contains("play.games") ||
            pkg.contains("ludo") ||
            pkg.contains("chess")
        ) {
            return ForegroundAppCategory.GAME
        }

        if (pkg.contains("launcher") ||
            pkg.contains("trebuchet") ||
            pkg.contains("oneui.home") ||
            pkg.contains("miui.home") ||
            pkg.contains("lawnchair") ||
            pkg.contains("systemui")
        ) {
            return ForegroundAppCategory.HOME_LAUNCHER
        }

        if (pkg.contains("google.android.gm") ||
            pkg.contains("keep") ||
            pkg.contains("notes") ||
            pkg.contains("calendar") ||
            pkg.contains("deskclock") ||
            pkg.contains("calculator") ||
            pkg.contains("settings") ||
            pkg.contains("dialer") ||
            pkg.contains("contacts") ||
            pkg.contains("banglakeys")
        ) {
            return ForegroundAppCategory.PRODUCTIVITY
        }

        return ForegroundAppCategory.UNKNOWN
    }

    /**
     * দৃশ্যমান UI নোডগুলোর ক্লাস/আইডি/সাইজ থেকে ভিডিও প্লেয়ার চলছে কি না তা নির্ণয় করে।
     * Returns Pair(hasVideoSurface, isFullscreenHint).
     */
    fun detectVideoSurfaceFromNodes(
        nodes: List<OverlayNodeSignal>,
        screenW: Int,
        screenH: Int,
    ): Pair<Boolean, Boolean> {
        if (nodes.isEmpty() || screenW <= 0 || screenH <= 0) return false to false
        var hasVideo = false
        var isFullscreen = false

        for (n in nodes) {
            if (!n.isVisible) continue
            val wRatio = n.width.toFloat() / screenW.toFloat()
            val hRatio = n.height.toFloat() / screenH.toFloat()
            if (wRatio < 0.30f || hRatio < 0.16f) continue

            val cls = n.className.lowercase()
            val vid = n.viewId.lowercase()
            val looksLikeVideoClass = cls.contains("surfaceview") ||
                cls.contains("textureview") ||
                cls.contains("videoview") ||
                cls.contains("playerview") ||
                cls.contains("exoplayer") ||
                cls.contains("youtubeplayer")
            val looksLikeVideoId = vid.contains("player_view") ||
                vid.contains("video_player") ||
                vid.contains("watch_player") ||
                vid.contains("player_fragment") ||
                vid.contains("exoplayer") ||
                vid.contains("reel_viewer") ||
                vid.contains("video_container") ||
                vid.contains("fullscreen_player") ||
                vid.contains("media_controller") ||
                vid.contains("video_view")

            if (looksLikeVideoClass || looksLikeVideoId) {
                hasVideo = true
                if (wRatio >= 0.80f && hRatio >= 0.72f) {
                    isFullscreen = true
                    break
                }
            }
        }
        return hasVideo to isFullscreen
    }
}
