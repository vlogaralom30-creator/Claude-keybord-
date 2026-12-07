package com.banglakeys.app

import android.net.Uri
import java.util.Locale

enum class TikTokMediaKind {
    VIDEO,
    PHOTO_SLIDESHOW,
    UNKNOWN,
}

/**
 * Extracts, validates, normalizes, and derives readable fallback labels for TikTok video/photo URLs
 * copied into clipboard or saved in Copypad.
 */
object TikTokLinkDetector {

    private val URL_REGEX = Regex(
        """https?://(?:(?:www|m|vt|vm|v|t)\.)?tiktok\.com/[^\s<>"'`]+""",
        RegexOption.IGNORE_CASE,
    )

    private val SHORT_HOSTS = setOf(
        "vt.tiktok.com",
        "vm.tiktok.com",
        "v.tiktok.com",
        "t.tiktok.com",
    )

    private val TRACKING_PARAMS = setOf(
        "_t",
        "_r",
        "is_from_webapp",
        "sender_device",
        "sender_web_id",
        "refer",
        "checksum",
        "sec_uid",
        "sec_user_id",
        "share_app_id",
        "share_author_id",
        "share_link_id",
        "tt_from",
        "u_code",
        "user_id",
        "social_sharing",
        "enable_checksum",
    )

    fun looksLikeTikTokUrl(rawText: String?): Boolean = extractUrl(rawText) != null

    fun extractUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = URL_REGEX.find(rawText)?.value ?: return null
        val cleaned = match.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')
        val uri = runCatching { Uri.parse(cleaned) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (!host.endsWith("tiktok.com")) return null
        val path = uri.path.orEmpty().trim('/')
        if (path.isEmpty()) return null
        if (host in SHORT_HOSTS) return cleaned
        val segments = path.split('/').filter { it.isNotEmpty() }
        // Support @user/video/123, @user/photo/123, v/123, t/abc, video/123, photo/123, embed/v2/123
        val looksLikePost = path.contains("/video/") ||
            path.contains("/photo/") ||
            segments.firstOrNull() in setOf("t", "v", "video", "photo", "embed") ||
            (segments.firstOrNull()?.startsWith("@") == true && segments.size >= 3)
        return if (looksLikePost) cleaned else null
    }

    fun normalizeUrl(rawUrl: String): String {
        val extracted = extractUrl(rawUrl) ?: rawUrl.trim()
        val parsed = runCatching { Uri.parse(extracted) }.getOrNull() ?: return extracted
        val scheme = (parsed.scheme ?: "https").lowercase(Locale.US)
        val host = parsed.encodedAuthority?.lowercase(Locale.US) ?: return extracted
        val path = parsed.encodedPath.orEmpty().trimEnd('/')
        val builder = Uri.Builder()
            .scheme(scheme)
            .encodedAuthority(host)
            .encodedPath(path)
        for (name in parsed.queryParameterNames) {
            if (name.lowercase(Locale.US) !in TRACKING_PARAMS) {
                parsed.getQueryParameter(name)?.let { builder.appendQueryParameter(name, it) }
            }
        }
        return builder.build().toString()
    }

    fun inferKind(url: String): TikTokMediaKind {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains("/photo/") -> TikTokMediaKind.PHOTO_SLIDESHOW
            lower.contains("/video/") -> TikTokMediaKind.VIDEO
            else -> TikTokMediaKind.UNKNOWN
        }
    }

    fun extractAuthorHandle(url: String): String? {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val seg = parsed.pathSegments.firstOrNull { it.startsWith("@") } ?: return null
        return seg.takeIf { it.length > 1 }
    }

    fun extractVideoId(url: String): String? {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val segs = parsed.pathSegments
        for (i in 0 until segs.size - 1) {
            if (segs[i] == "video" || segs[i] == "photo" || segs[i] == "v") {
                val id = segs[i + 1].substringBefore('.').trim()
                if (id.isNotEmpty()) return id
            }
        }
        return null
    }

    fun extractFallbackTitle(url: String): String {
        val clean = extractUrl(url) ?: url.trim()
        val kind = inferKind(clean)
        val author = extractAuthorHandle(clean)
        val kindWord = when (kind) {
            TikTokMediaKind.PHOTO_SLIDESHOW -> "TikTok Photos"
            TikTokMediaKind.VIDEO -> "TikTok Video"
            TikTokMediaKind.UNKNOWN -> "TikTok Link"
        }
        if (author != null) {
            return "$author · $kindWord"
        }
        val parsed = runCatching { Uri.parse(clean) }.getOrNull()
        val slug = parsed?.pathSegments?.lastOrNull()?.take(14).orEmpty()
        return if (slug.isNotEmpty()) "$kindWord ($slug)" else kindWord
    }

    fun shortenTitle(rawTitle: String?, fallback: String, maxChars: Int = 52): String {
        val cleaned = rawTitle
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()
        if (cleaned.isEmpty()) return fallback
        return if (cleaned.length <= maxChars) {
            cleaned
        } else {
            cleaned.take(maxChars - 1).trimEnd() + "…"
        }
    }
}
