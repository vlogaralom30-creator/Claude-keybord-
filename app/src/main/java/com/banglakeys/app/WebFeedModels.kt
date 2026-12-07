package com.banglakeys.app

/**
 * Categories supported by the zero-backend website database (`/feed.json` + `/update`, `/features`, `/news`, `/others`).
 */
enum class WebFeedCategory(
    val id: String,
    val emoji: String,
    val labelEn: String,
    val labelBn: String,
) {
    UPDATE("update", "🚀", "Update", "আপডেট"),
    FEATURE("feature", "✨", "Feature", "ফিচার"),
    NEWS("news", "📰", "News", "নিউজ"),
    OTHER("other", "💡", "Others", "অন্যান্য");

    fun label(isBn: Boolean): String = if (isBn) labelBn else labelEn

    companion object {
        fun fromId(raw: String?): WebFeedCategory {
            val v = raw?.trim()?.lowercase().orEmpty()
            return when {
                v.startsWith("upd") -> UPDATE
                v.startsWith("feat") || v.startsWith("futur") -> FEATURE
                v.startsWith("news") -> NEWS
                else -> OTHER
            }
        }
    }
}

enum class WebFeedSourceKind(val id: String) {
    FEED_JSON("feed.json"),
    HTML_PAGES("html_pages"),
    CACHE_ONLY("cache");

    companion object {
        fun fromId(raw: String?): WebFeedSourceKind =
            entries.firstOrNull { it.id == raw } ?: FEED_JSON
    }
}

data class WebFeedItem(
    val id: String,
    val revision: Int,
    val category: WebFeedCategory,
    val versionTag: String = "",
    val title: String,
    val titleBn: String = "",
    val summary: String,
    val summaryBn: String = "",
    val publishedAt: String = "",
    val url: String = "",
    val isPinned: Boolean = false,
) {
    fun resolvedTitle(isBn: Boolean): String =
        if (isBn) titleBn.ifBlank { title } else title.ifBlank { titleBn }

    fun resolvedSummary(isBn: Boolean): String =
        if (isBn) summaryBn.ifBlank { summary } else summary.ifBlank { summaryBn }
}

data class WebFeedBanner(
    val id: String,
    val category: WebFeedCategory,
    val badge: String = "NEW",
    val title: String,
    val titleBn: String = "",
    val subtitle: String = "",
    val subtitleBn: String = "",
    val ctaLabel: String = "Open",
    val ctaLabelBn: String = "দেখুন",
    val url: String = "",
) {
    fun resolvedTitle(isBn: Boolean): String =
        if (isBn) titleBn.ifBlank { title } else title.ifBlank { titleBn }

    fun resolvedSubtitle(isBn: Boolean): String =
        if (isBn) subtitleBn.ifBlank { subtitle } else subtitle.ifBlank { subtitleBn }

    fun resolvedCta(isBn: Boolean): String =
        if (isBn) ctaLabelBn.ifBlank { ctaLabel } else ctaLabel.ifBlank { ctaLabelBn }
}

data class WebFeedSnapshot(
    val baseUrl: String,
    val feedRevision: Int,
    val updatedAt: String,
    val siteName: String,
    val latestBanner: WebFeedBanner?,
    val items: List<WebFeedItem>,
    val fetchedAtMs: Long,
    val sourceKind: WebFeedSourceKind,
    val etag: String = "",
    val errorMessage: String? = null,
) {
    fun newestSignature(): String {
        val bannerPart = latestBanner?.id.orEmpty()
        val topId = items.firstOrNull()?.id.orEmpty()
        return "$feedRevision:$bannerPart:$topId"
    }
}
