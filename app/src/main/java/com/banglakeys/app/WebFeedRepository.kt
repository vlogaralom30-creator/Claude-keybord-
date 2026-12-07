package com.banglakeys.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Zero-database website feed & page indexer (`feed.json` primary + `/update`, `/features`, `/news` HTML fallback).
 * Caches a tiny JSON snapshot locally in [AssistantPrefs] so the IME and app UI render in <1ms offline,
 * syncs at most once every 6 hours automatically (or immediately on manual Sync), and alerts EMO when
 * a new website revision/headline appears.
 */
object WebFeedRepository {

    private const val CONNECT_TIMEOUT_MS = 5_500
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_BODY_CHARS = 220_000
    private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private val syncMutex = Mutex()
    private val _snapshot = MutableStateFlow<WebFeedSnapshot?>(null)
    val snapshot: StateFlow<WebFeedSnapshot?> = _snapshot.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _hasUnread = MutableStateFlow(false)
    val hasUnread: StateFlow<Boolean> = _hasUnread.asStateFlow()

    @Volatile
    private var lastAnnouncedSignature: String = ""

    fun normalizeBaseUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.contains("netlify.app", ignoreCase = true)) {
            return AssistantPrefs.DEFAULT_FEED_BASE_URL
        }
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.contains("://") -> return AssistantPrefs.DEFAULT_FEED_BASE_URL
            else -> "https://$trimmed"
        }
        val parsed = runCatching { Uri.parse(withScheme) }.getOrNull()
        val host = parsed?.host?.trim().orEmpty()
        if (host.isBlank() || !host.contains('.')) return AssistantPrefs.DEFAULT_FEED_BASE_URL

        var cleaned = withScheme.substringBefore('#').substringBefore('?').trimEnd('/')
        val knownSuffixes = listOf(
            "/feed.json",
            "/stickers.json",
            "/updates.json",
            "/update",
            "/updates",
            "/features",
            "/feature",
            "/futures",
            "/stickers",
            "/sticker",
            "/news",
            "/others",
            "/other",
            "/index.html",
        )
        for (suffix in knownSuffixes) {
            if (cleaned.endsWith(suffix, ignoreCase = true)) {
                cleaned = cleaned.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return cleaned.ifBlank { AssistantPrefs.DEFAULT_FEED_BASE_URL }
    }

    fun resolvePageUrl(rawUrl: String?, baseUrl: String): String {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isBlank()) return cleanBase
        if (raw.startsWith("https://", ignoreCase = true)) return raw
        if (raw.startsWith("http://", ignoreCase = true)) return "https://" + raw.substring(7)
        if (raw.startsWith("/")) return cleanBase + raw
        return "$cleanBase/$raw"
    }

    fun pageUrlForCategory(category: WebFeedCategory, baseUrl: String): String {
        val cleanBase = normalizeBaseUrl(baseUrl)
        return when (category) {
            WebFeedCategory.UPDATE -> "$cleanBase/update"
            WebFeedCategory.FEATURE -> "$cleanBase/features"
            WebFeedCategory.NEWS -> "$cleanBase/news"
            WebFeedCategory.OTHER -> "$cleanBase/others"
        }
    }

    fun stickersPageUrl(baseUrl: String = AssistantPrefs.DEFAULT_FEED_BASE_URL): String =
        "${normalizeBaseUrl(baseUrl)}/stickers"

    fun openUrlInBrowser(ctx: Context, rawUrl: String?, baseUrl: String = AssistantPrefs.webFeedBaseUrl(ctx)): Boolean {
        val resolved = resolvePageUrl(rawUrl, baseUrl)
        val uri = runCatching { Uri.parse(resolved) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Instant <1ms read from local tiny cache in SharedPreferences. */
    fun loadCached(ctx: Context): WebFeedSnapshot? {
        val cachedRaw = AssistantPrefs.webFeedCacheJson(ctx)
        if (cachedRaw == null) {
            _snapshot.value = null
            _hasUnread.value = false
            return null
        }
        if (cachedRaw.contains("netlify.app", ignoreCase = true)) {
            AssistantPrefs.setWebFeedCacheJson(ctx, null)
            AssistantPrefs.setWebFeedEtag(ctx, "")
            AssistantPrefs.setWebFeedLastCheckMs(ctx, 0L)
            _snapshot.value = null
            _hasUnread.value = false
            return null
        }
        val parsed = deserializeSnapshot(cachedRaw)
        if (parsed != null) {
            _snapshot.value = parsed
            _hasUnread.value = computeHasUnread(ctx, parsed)
        }
        return parsed
    }

    fun markAllSeen(ctx: Context) {
        val snap = _snapshot.value ?: loadCached(ctx) ?: return
        val sig = snap.newestSignature()
        if (sig.isNotBlank()) {
            AssistantPrefs.setWebFeedSeenSignature(ctx, sig)
            lastAnnouncedSignature = sig
        }
        _hasUnread.value = false
    }

    fun publishUnreadAnnouncementIfNeeded(
        ctx: Context,
        snap: WebFeedSnapshot? = _snapshot.value,
    ): Boolean {
        val active = snap ?: return false
        if (!AssistantPrefs.webFeedNotifyInKeyboard(ctx)) return false
        if (!computeHasUnread(ctx, active)) return false
        val sig = active.newestSignature()
        if (sig.isBlank() || sig == lastAnnouncedSignature) return false

        val banner = active.latestBanner
        val topItem = active.items.firstOrNull()
        val boardTitle = when {
            banner != null && banner.badge.isNotBlank() -> banner.badge.uppercase().take(8)
            topItem != null -> topItem.category.labelEn.uppercase().take(8)
            else -> "NEWS ✨"
        }
        val titleEn = banner?.resolvedTitle(false)
            ?: topItem?.resolvedTitle(false)
            ?: return false
        val titleBn = banner?.resolvedTitle(true)
            ?: topItem?.resolvedTitle(true)
            ?: titleEn

        val catEmoji = banner?.category?.emoji ?: topItem?.category?.emoji ?: "🆕"
        lastAnnouncedSignature = sig
        EmoKeyboardCoachHub.reportWebFeedAnnouncement(
            id = sig,
            boardTitle = boardTitle,
            subtitleBanglish = "$catEmoji $titleEn — dekhte 'News →' tap koro",
            subtitleBangla = "$catEmoji $titleBn — পড়তে 'নিউজ →' ট্যাপ করো",
            durationMs = 11_000L,
        )
        return true
    }

    suspend fun forceRefreshOfficialPortal(ctx: Context): WebFeedSnapshot {
        lastAnnouncedSignature = ""
        return syncIfDue(ctx, force = true)
    }

    suspend fun syncIfDue(
        ctx: Context,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): WebFeedSnapshot = syncMutex.withLock {
        val appCtx = ctx.applicationContext
        val cached = _snapshot.value ?: loadCached(appCtx)
        val baseUrl = normalizeBaseUrl(AssistantPrefs.webFeedBaseUrl(appCtx))
        val lastCheck = AssistantPrefs.webFeedLastCheckMs(appCtx)

        if (!force && cached != null && cached.baseUrl == baseUrl &&
            nowMs - lastCheck < AUTO_SYNC_INTERVAL_MS
        ) {
            return@withLock cached
        }

        _isSyncing.value = true
        try {
            val result = withContext(Dispatchers.IO) {
                fetchRemoteSnapshot(
                    baseUrl = baseUrl,
                    cachedEtag = if (force) "" else AssistantPrefs.webFeedEtag(appCtx),
                    cached = cached,
                    nowMs = nowMs,
                )
            }
            AssistantPrefs.setWebFeedLastCheckMs(appCtx, nowMs)
            if (result.errorMessage == null && result.items.isNotEmpty()) {
                if (result.etag.isNotBlank()) {
                    AssistantPrefs.setWebFeedEtag(appCtx, result.etag)
                }
                AssistantPrefs.setWebFeedCacheJson(appCtx, serializeSnapshot(result))
                _snapshot.value = result
                _hasUnread.value = computeHasUnread(appCtx, result)
                publishUnreadAnnouncementIfNeeded(appCtx, result)
            } else if (cached != null) {
                val withErr = cached.copy(errorMessage = result.errorMessage, fetchedAtMs = nowMs)
                _snapshot.value = withErr
                _hasUnread.value = computeHasUnread(appCtx, withErr)
                return@withLock withErr
            } else {
                _snapshot.value = result
                _hasUnread.value = false
            }
            return@withLock result
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun fetchRemoteSnapshot(
        baseUrl: String,
        cachedEtag: String,
        cached: WebFeedSnapshot?,
        nowMs: Long,
    ): WebFeedSnapshot {
        // 1) Try primary `/feed.json` first (fast 2-10 KB JSON database + ETag support)
        val feedResp = httpGet("$baseUrl/feed.json", accept = "application/json", ifNoneMatch = cachedEtag)
        if (feedResp.code == HttpURLConnection.HTTP_NOT_MODIFIED && cached != null) {
            return cached.copy(fetchedAtMs = nowMs, errorMessage = null)
        }
        if (feedResp.code in 200..299 && feedResp.body.isNotBlank()) {
            val trimmed = feedResp.body.trimStart()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                parseFeedJson(feedResp.body, baseUrl, feedResp.etag, nowMs)?.let { parsed ->
                    if (parsed.items.isNotEmpty() || parsed.latestBanner != null) {
                        return parsed
                    }
                }
            }
        }

        // 2) Fallback: Inspect `/update`, `/features`, `/news` pages directly in parallel
        val pageMap = fetchHtmlPages(baseUrl)
        val htmlSnapshot = parseHtmlPagesToSnapshot(pageMap, baseUrl, nowMs)
        if (htmlSnapshot != null && (htmlSnapshot.items.isNotEmpty() || htmlSnapshot.latestBanner != null)) {
            return htmlSnapshot
        }

        val errReason = when {
            feedResp.error != null -> feedResp.error
            feedResp.code > 0 -> "HTTP ${feedResp.code}"
            else -> "No feed.json or HTML posts found"
        }
        return WebFeedSnapshot(
            baseUrl = baseUrl,
            feedRevision = cached?.feedRevision ?: 0,
            updatedAt = cached?.updatedAt ?: "",
            siteName = cached?.siteName ?: Uri.parse(baseUrl).host.orEmpty(),
            latestBanner = cached?.latestBanner,
            items = cached?.items ?: emptyList(),
            fetchedAtMs = nowMs,
            sourceKind = WebFeedSourceKind.CACHE_ONLY,
            errorMessage = errReason,
        )
    }

    private suspend fun fetchHtmlPages(baseUrl: String): Map<WebFeedCategory, Pair<String, String>> = coroutineScope {
        val updateJob = async(Dispatchers.IO) { httpGet("$baseUrl/update", accept = "text/html") }
        val featJob = async(Dispatchers.IO) {
            val primary = httpGet("$baseUrl/features", accept = "text/html")
            if (primary.code in 200..299) primary else httpGet("$baseUrl/futures", accept = "text/html")
        }
        val newsJob = async(Dispatchers.IO) { httpGet("$baseUrl/news", accept = "text/html") }

        val out = LinkedHashMap<WebFeedCategory, Pair<String, String>>(3)
        val u = updateJob.await()
        if (u.code in 200..299 && u.body.isNotBlank()) out[WebFeedCategory.UPDATE] = "$baseUrl/update" to u.body
        val f = featJob.await()
        if (f.code in 200..299 && f.body.isNotBlank()) out[WebFeedCategory.FEATURE] = "$baseUrl/features" to f.body
        val n = newsJob.await()
        if (n.code in 200..299 && n.body.isNotBlank()) out[WebFeedCategory.NEWS] = "$baseUrl/news" to n.body
        out
    }

    private data class HttpResponse(
        val code: Int,
        val body: String,
        val etag: String = "",
        val error: String? = null,
    )

    private fun httpGet(url: String, accept: String, ifNoneMatch: String = ""): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "EmoKeysAndroid/3.5")
                if (ifNoneMatch.isNotBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag").orEmpty()
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return HttpResponse(code = code, body = "", etag = etag)
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(4096)
                val sb = StringBuilder()
                while (sb.length < MAX_BODY_CHARS) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                sb.toString()
            }.orEmpty()
            HttpResponse(code = code, body = body, etag = etag)
        } catch (t: Throwable) {
            HttpResponse(code = -1, body = "", error = t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    internal fun parseFeedJson(
        rawJson: String,
        baseUrl: String,
        etag: String = "",
        fetchedAtMs: Long = System.currentTimeMillis(),
    ): WebFeedSnapshot? = runCatching {
        val trimmed = rawJson.trim()
        val root = if (trimmed.startsWith("[")) {
            JSONObject().put("items", JSONArray(trimmed))
        } else {
            JSONObject(trimmed)
        }

        val siteName = root.optString("siteName").ifBlank { Uri.parse(baseUrl).host ?: "BanglaKeys Hub" }
        val updatedAt = root.optString("updatedAt").ifBlank { root.optString("updated_at") }
        val bannerObj = root.optJSONObject("latestBanner") ?: root.optJSONObject("latest_banner")
        val banner = bannerObj?.let { b ->
            val bTitle = b.optString("title").trim()
            val bTitleBn = b.optString("titleBn").ifBlank { b.optString("title_bn") }.trim()
            if (bTitle.isBlank() && bTitleBn.isBlank()) null
            else WebFeedBanner(
                id = b.optString("id").ifBlank { "banner_${bTitle.hashCode()}" },
                category = WebFeedCategory.fromId(b.optString("category")),
                badge = b.optString("badge").ifBlank { "NEW" },
                title = bTitle.ifBlank { bTitleBn },
                titleBn = bTitleBn,
                subtitle = b.optString("subtitle").trim(),
                subtitleBn = b.optString("subtitleBn").ifBlank { b.optString("subtitle_bn") }.trim(),
                ctaLabel = b.optString("ctaLabel").ifBlank { "See What's New" },
                ctaLabelBn = b.optString("ctaLabelBn").ifBlank { "বিস্তারিত দেখুন" },
                url = resolvePageUrl(b.optString("url"), baseUrl),
            )
        }

        val itemsArr = root.optJSONArray("items") ?: JSONArray()
        val parsedItems = ArrayList<WebFeedItem>(itemsArr.length())
        var maxItemRev = 0
        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val titleBn = obj.optString("titleBn").ifBlank { obj.optString("title_bn") }.trim()
            val summary = obj.optString("summary").ifBlank { obj.optString("description") }.trim()
            val summaryBn = obj.optString("summaryBn").ifBlank { obj.optString("summary_bn") }.trim()
            if (title.isBlank() && titleBn.isBlank()) continue
            val rev = obj.optInt("revision", 1)
            if (rev > maxItemRev) maxItemRev = rev
            val cat = WebFeedCategory.fromId(obj.optString("category"))
            val rawUrl = obj.optString("url")
            val resolvedUrl = if (rawUrl.isNotBlank()) resolvePageUrl(rawUrl, baseUrl)
            else pageUrlForCategory(cat, baseUrl)
            parsedItems += WebFeedItem(
                id = obj.optString("id").ifBlank { "${cat.id}_${i}_${title.hashCode()}" },
                revision = rev,
                category = cat,
                versionTag = obj.optString("versionTag").ifBlank { obj.optString("version") }.trim(),
                title = title.ifBlank { titleBn },
                titleBn = titleBn,
                summary = summary.ifBlank { summaryBn },
                summaryBn = summaryBn,
                publishedAt = obj.optString("publishedAt").ifBlank { obj.optString("date") }.trim(),
                url = resolvedUrl,
                isPinned = obj.optBoolean("isPinned", false),
            )
        }

        val feedRevision = root.optInt("feedRevision", maxItemRev.coerceAtLeast(if (parsedItems.isNotEmpty()) 1 else 0))
        val effectiveBanner = banner ?: parsedItems.firstOrNull()?.let { first ->
            WebFeedBanner(
                id = first.id,
                category = first.category,
                badge = if (first.versionTag.isNotBlank()) first.versionTag else "NEW",
                title = first.title,
                titleBn = first.titleBn,
                subtitle = first.summary,
                subtitleBn = first.summaryBn,
                url = first.url,
            )
        }

        WebFeedSnapshot(
            baseUrl = normalizeBaseUrl(baseUrl),
            feedRevision = feedRevision,
            updatedAt = updatedAt,
            siteName = siteName,
            latestBanner = effectiveBanner,
            items = parsedItems.sortedWith(compareByDescending<WebFeedItem> { it.isPinned }.thenByDescending { it.revision }),
            fetchedAtMs = fetchedAtMs,
            sourceKind = WebFeedSourceKind.FEED_JSON,
            etag = etag,
            errorMessage = null,
        )
    }.getOrNull()

    /**
     * Inspects raw HTML from `/update`, `/features`, `/news` pages when `/feed.json` isn't available yet:
     * extracts embedded `<script type="application/json">` payloads OR clean `<article>` / heading + `<p>` blocks
     * OR `<meta>` descriptions.
     */
    internal fun parseHtmlPagesToSnapshot(
        pages: Map<WebFeedCategory, Pair<String, String>>,
        baseUrl: String,
        fetchedAtMs: Long = System.currentTimeMillis(),
    ): WebFeedSnapshot? {
        if (pages.isEmpty()) return null
        val collected = ArrayList<WebFeedItem>()

        for ((cat, urlAndHtml) in pages) {
            val (pageUrl, html) = urlAndHtml
            // Check for embedded JSON script first (e.g. `<script type="application/json" id="kb-feed">`)
            val embeddedJson = extractEmbeddedFeedJson(html)
            if (embeddedJson != null) {
                parseFeedJson(embeddedJson, baseUrl, fetchedAtMs = fetchedAtMs)?.let { parsed ->
                    val matching = parsed.items.filter { it.category == cat }.ifEmpty { parsed.items }
                    collected.addAll(matching)
                    continue
                }
            }
            collected.addAll(extractHtmlArticlesOrSummary(html, cat, pageUrl))
        }

        val deduped = collected.distinctBy { "${it.category.id}:${it.title}" }
        if (deduped.isEmpty()) return null

        val bannerItem = deduped.first()
        val revHash = deduped.joinToString("|") { "${it.id}:${it.title}:${it.summary}" }.hashCode().let {
            (it and 0x7FFFFFFF).coerceAtLeast(1)
        }
        return WebFeedSnapshot(
            baseUrl = normalizeBaseUrl(baseUrl),
            feedRevision = revHash,
            updatedAt = "",
            siteName = Uri.parse(baseUrl).host ?: "BanglaKeys Hub",
            latestBanner = WebFeedBanner(
                id = bannerItem.id,
                category = bannerItem.category,
                badge = "LIVE",
                title = bannerItem.title,
                titleBn = bannerItem.titleBn,
                subtitle = bannerItem.summary,
                subtitleBn = bannerItem.summaryBn,
                url = bannerItem.url,
            ),
            items = deduped,
            fetchedAtMs = fetchedAtMs,
            sourceKind = WebFeedSourceKind.HTML_PAGES,
            errorMessage = null,
        )
    }

    private fun extractEmbeddedFeedJson(html: String): String? {
        val scriptRegex = Regex(
            """<script[^>]*type=["']application/json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        for (match in scriptRegex.findAll(html)) {
            val candidate = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (candidate.contains("\"items\"") || candidate.contains("\"title\"")) {
                return candidate
            }
        }
        return null
    }

    private fun extractHtmlArticlesOrSummary(
        html: String,
        cat: WebFeedCategory,
        pageUrl: String,
    ): List<WebFeedItem> {
        val out = ArrayList<WebFeedItem>()
        val articleRegex = Regex("""<article\b[^>]*>(.*?)</article>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val hRegex = Regex("""<h[1-4]\b[^>]*>(.*?)</h[1-4]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val pRegex = Regex("""<p\b[^>]*>(.*?)</p>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val timeRegex = Regex("""<time\b[^>]*>(.*?)</time>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        for ((idx, m) in articleRegex.findAll(html).withIndex()) {
            if (idx >= 5) break
            val block = m.groupValues[1]
            val title = stripHtml(hRegex.find(block)?.groupValues?.get(1).orEmpty()).take(84)
            val summary = stripHtml(pRegex.find(block)?.groupValues?.get(1).orEmpty()).take(180)
            val date = stripHtml(timeRegex.find(block)?.groupValues?.get(1).orEmpty()).take(24)
            if (title.isBlank() && summary.isBlank()) continue
            val finalTitle = title.ifBlank { "${cat.labelEn} #$idx" }
            out += WebFeedItem(
                id = "${cat.id}_html_${finalTitle.hashCode() and 0xFFFF}",
                revision = 1,
                category = cat,
                title = finalTitle,
                summary = summary.ifBlank { finalTitle },
                publishedAt = date,
                url = pageUrl,
            )
        }
        if (out.isNotEmpty()) return out

        // Page-level fallback: inspect <main> (or body), extract <meta name="description"> + first <h1>/<h2> + <p>
        val mainBlock = Regex("""<main\b[^>]*>(.*?)</main>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1) ?: html
        val cleanedMain = mainBlock
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<style\b[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")

        val pageTitle = stripHtml(
            hRegex.find(cleanedMain)?.groupValues?.get(1)
                ?: Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.get(1).orEmpty()
        ).take(84)

        val metaDesc = Regex(
            """<meta[^>]*name=["']description["'][^>]*content=["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        ).find(html)?.groupValues?.get(1)?.let(::decodeHtmlEntities).orEmpty().trim()

        val firstParagraph = stripHtml(pRegex.find(cleanedMain)?.groupValues?.get(1).orEmpty()).take(180)
        val summary = firstParagraph.ifBlank { metaDesc }
        if (pageTitle.isNotBlank() || summary.isNotBlank()) {
            val resolvedTitle = pageTitle.ifBlank { "${cat.labelEn} Portal" }
            out += WebFeedItem(
                id = "${cat.id}_page_${(resolvedTitle + summary).hashCode() and 0xFFFF}",
                revision = 1,
                category = cat,
                title = resolvedTitle,
                summary = summary.ifBlank { "Open ${cat.labelEn} page on website" },
                url = pageUrl,
            )
        }
        return out
    }

    private fun stripHtml(raw: String): String =
        decodeHtmlEntities(raw.replace(Regex("""<[^>]+>"""), " "))
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun decodeHtmlEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    private fun computeHasUnread(ctx: Context, snap: WebFeedSnapshot): Boolean {
        if (snap.items.isEmpty() && snap.latestBanner == null) return false
        val sig = snap.newestSignature()
        if (sig.isBlank()) return false
        return sig != AssistantPrefs.webFeedSeenSignature(ctx)
    }

    internal fun serializeSnapshot(snap: WebFeedSnapshot): String {
        val root = JSONObject()
        root.put("baseUrl", snap.baseUrl)
        root.put("feedRevision", snap.feedRevision)
        root.put("updatedAt", snap.updatedAt)
        root.put("siteName", snap.siteName)
        root.put("fetchedAtMs", snap.fetchedAtMs)
        root.put("sourceKind", snap.sourceKind.id)
        root.put("etag", snap.etag)
        snap.latestBanner?.let { b ->
            root.put(
                "latestBanner",
                JSONObject()
                    .put("id", b.id)
                    .put("category", b.category.id)
                    .put("badge", b.badge)
                    .put("title", b.title)
                    .put("titleBn", b.titleBn)
                    .put("subtitle", b.subtitle)
                    .put("subtitleBn", b.subtitleBn)
                    .put("ctaLabel", b.ctaLabel)
                    .put("ctaLabelBn", b.ctaLabelBn)
                    .put("url", b.url),
            )
        }
        val arr = JSONArray()
        snap.items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("revision", item.revision)
                    .put("category", item.category.id)
                    .put("versionTag", item.versionTag)
                    .put("title", item.title)
                    .put("titleBn", item.titleBn)
                    .put("summary", item.summary)
                    .put("summaryBn", item.summaryBn)
                    .put("publishedAt", item.publishedAt)
                    .put("url", item.url)
                    .put("isPinned", item.isPinned),
            )
        }
        root.put("items", arr)
        return root.toString()
    }

    internal fun deserializeSnapshot(raw: String): WebFeedSnapshot? = runCatching {
        val root = JSONObject(raw)
        val baseUrl = root.optString("baseUrl").ifBlank { AssistantPrefs.DEFAULT_FEED_BASE_URL }
        val parsed = parseFeedJson(raw, baseUrl, root.optString("etag"), root.optLong("fetchedAtMs", 0L))
            ?: return@runCatching null
        parsed.copy(
            sourceKind = WebFeedSourceKind.fromId(root.optString("sourceKind")),
            fetchedAtMs = root.optLong("fetchedAtMs", parsed.fetchedAtMs),
        )
    }.getOrNull()
}
