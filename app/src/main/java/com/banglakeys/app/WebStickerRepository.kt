package com.banglakeys.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection

data class WebStickerSyncResult(
    val stickers: List<EmoStickerSpec>,
    val fromCache: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Syncs official EMO Web Stickers from `https://www.naxxivo.online/stickers.json`
 * (using redirect-safe HTTPS + apex/www fallback via [NaxxivoHttpClient]),
 * supports optional direct sticker image/media links added by the user, caches JSON
 * metadata in [AssistantPrefs] for instant offline startup, and downloads/caches
 * sticker artwork in `cacheDir/web_stickers/`.
 */
object WebStickerRepository {

    private const val MAX_JSON_CHARS = 350_000
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val WEB_STICKERS_DIR = "web_stickers"
    private const val MAX_CACHED_IMAGES = 140

    private val syncMutex = Mutex()
    private val _stickers = MutableStateFlow<List<EmoStickerSpec>>(emptyList())
    val stickers: StateFlow<List<EmoStickerSpec>> = _stickers.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun loadCached(ctx: Context): List<EmoStickerSpec> {
        val remoteRaw = AssistantPrefs.webStickersCacheJson(ctx)
        val remoteParsed = if (remoteRaw != null) {
            parseStickersJson(remoteRaw, AssistantPrefs.DEFAULT_FEED_BASE_URL)
        } else {
            emptyList()
        }
        val customParsed = loadCustomStickers(ctx)
        val merged = (customParsed + remoteParsed).distinctBy { it.id }
        _stickers.value = merged
        return merged
    }

    fun clearCache(ctx: Context) {
        AssistantPrefs.setWebStickersCacheJson(ctx, null)
        AssistantPrefs.setWebStickersEtag(ctx, "")
        AssistantPrefs.setWebStickersLastCheckMs(ctx, 0L)
        AssistantPrefs.setWebStickersCustomJson(ctx, null)
        _stickers.value = emptyList()
        _lastError.value = null
    }

    fun currentStickers(ctx: Context): List<EmoStickerSpec> {
        val current = _stickers.value
        return if (current.isNotEmpty()) current else loadCached(ctx)
    }

    fun findById(ctx: Context, id: String): EmoStickerSpec? =
        currentStickers(ctx).firstOrNull { it.id == id }

    /**
     * Allows users to pin a direct HTTPS image/WebP/PNG sticker URL directly into their Web Stickers pack.
     */
    fun addDirectStickerUrl(
        ctx: Context,
        rawUrl: String,
        label: String = "",
    ): EmoStickerSpec? {
        val resolved = WebFeedRepository.resolvePageUrl(rawUrl.trim(), AssistantPrefs.DEFAULT_FEED_BASE_URL)
        if (!resolved.startsWith("https://", ignoreCase = true) || !resolved.substringAfter("https://").contains('.')) {
            return null
        }
        val cleanTitle = label.trim().ifBlank {
            resolved.substringAfterLast('/').substringBefore('?').substringBefore('#')
                .substringBeforeLast('.').replace('-', ' ').replace('_', ' ')
                .ifBlank { "Custom Sticker" }
        }.take(28)
        val id = "web_custom_${(resolved.hashCode() and 0xFFFFFF)}"

        val existing = loadCustomStickers(ctx).filterNot { it.id == id || it.remoteImageUrl == resolved }
        val isAnim = resolved.endsWith(".webp", true) || resolved.endsWith(".gif", true)
        val spec = EmoStickerSpec(
            id = id,
            pack = EmoStickerPack.WEB_STICKERS,
            captionText = cleanTitle,
            titleBn = cleanTitle,
            badgeEmoji = "🖼️",
            auraColor = 0xFF6C63FF.toInt(),
            pillColor = 0xFF5B4BFF.toInt(),
            remoteImageUrl = resolved,
            remoteWebpUrl = if (isAnim) resolved else null,
            isAnimatedWebSticker = isAnim,
        )
        saveCustomStickers(ctx, listOf(spec) + existing)
        _lastError.value = null
        loadCached(ctx)
        return spec
    }

    fun removeDirectSticker(ctx: Context, id: String) {
        val filtered = loadCustomStickers(ctx).filterNot { it.id == id }
        saveCustomStickers(ctx, filtered)
        loadCached(ctx)
    }

    suspend fun syncIfDue(
        ctx: Context,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): WebStickerSyncResult = syncMutex.withLock {
        val appCtx = ctx.applicationContext
        val cachedRemote = AssistantPrefs.webStickersCacheJson(appCtx)
            ?.let { parseStickersJson(it, AssistantPrefs.DEFAULT_FEED_BASE_URL) }
            .orEmpty()
        val cachedMerged = loadCached(appCtx)
        val lastCheck = AssistantPrefs.webStickersLastCheckMs(appCtx)

        if (!force && cachedRemote.isNotEmpty() && nowMs - lastCheck < AUTO_SYNC_INTERVAL_MS) {
            return@withLock WebStickerSyncResult(stickers = cachedMerged, fromCache = true)
        }

        _isSyncing.value = true
        try {
            val ifNoneMatch = if (force || cachedRemote.isEmpty()) "" else AssistantPrefs.webStickersEtag(appCtx)
            val resp = withContext(Dispatchers.IO) {
                NaxxivoHttpClient.getText(
                    url = AssistantPrefs.OFFICIAL_STICKERS_URL,
                    accept = "application/json",
                    ifNoneMatch = ifNoneMatch,
                    maxChars = MAX_JSON_CHARS,
                )
            }
            AssistantPrefs.setWebStickersLastCheckMs(appCtx, nowMs)

            if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED && cachedRemote.isNotEmpty()) {
                _lastError.value = null
                return@withLock WebStickerSyncResult(stickers = cachedMerged, fromCache = true)
            }

            if (resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = parseStickersJson(resp.body, AssistantPrefs.DEFAULT_FEED_BASE_URL)
                if (parsed.isNotEmpty()) {
                    AssistantPrefs.setWebStickersCacheJson(appCtx, resp.body)
                    if (resp.etag.isNotBlank()) {
                        AssistantPrefs.setWebStickersEtag(appCtx, resp.etag)
                    }
                    val merged = loadCached(appCtx)
                    _lastError.value = null
                    return@withLock WebStickerSyncResult(stickers = merged, fromCache = false)
                } else {
                    val emptyMsg = "No valid stickers inside stickers.json"
                    _lastError.value = emptyMsg
                    return@withLock WebStickerSyncResult(
                        stickers = cachedMerged,
                        fromCache = cachedMerged.isNotEmpty(),
                        errorMessage = emptyMsg,
                    )
                }
            }

            val err = resp.error ?: if (resp.code > 0) "HTTP ${resp.code}" else "Unable to reach naxxivo.online"
            _lastError.value = err
            return@withLock WebStickerSyncResult(
                stickers = cachedMerged,
                fromCache = cachedMerged.isNotEmpty(),
                errorMessage = err,
            )
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Parses grouped (`packs[].stickers[]`, `categories[].stickers[]`), flat (`stickers[]`, `items[]`,
     * `data[]`, top-level array), and bare URL string arrays from `https://www.naxxivo.online/stickers.json`.
     */
    fun parseStickersJson(
        rawJson: String,
        baseUrl: String = AssistantPrefs.DEFAULT_FEED_BASE_URL,
    ): List<EmoStickerSpec> = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return emptyList()
        val cleanBase = WebFeedRepository.normalizeBaseUrl(baseUrl)

        val collected = ArrayList<EmoStickerSpec>()
        if (trimmed.startsWith("[")) {
            collectFromStickerArray(JSONArray(trimmed), cleanBase, collected)
        } else {
            val root = JSONObject(trimmed)
            val groupKeys = listOf("packs", "categories")
            for (gKey in groupKeys) {
                val groups = root.optJSONArray(gKey) ?: continue
                for (p in 0 until groups.length()) {
                    val packObj = groups.optJSONObject(p) ?: continue
                    val packArr = packObj.optJSONArray("stickers")
                        ?: packObj.optJSONArray("items")
                        ?: packObj.optJSONArray("data")
                        ?: continue
                    collectFromStickerArray(packArr, cleanBase, collected)
                }
            }
            if (collected.isEmpty()) {
                val flat = root.optJSONArray("stickers")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("data")
                    ?: root.optJSONArray("files")
                if (flat != null) {
                    collectFromStickerArray(flat, cleanBase, collected)
                }
            }
        }
        collected.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun collectFromStickerArray(
        arr: JSONArray,
        baseUrl: String,
        out: MutableList<EmoStickerSpec>,
    ) {
        val auraPalette = intArrayOf(
            0xFF6C63FF.toInt(),
            0xFF00B8D4.toInt(),
            0xFFEC407A.toInt(),
            0xFFFF7043.toInt(),
            0xFF26A69A.toInt(),
            0xFFAB47BC.toInt(),
        )
        val pillPalette = intArrayOf(
            0xFF5B4BFF.toInt(),
            0xFF008BA3.toInt(),
            0xFFC2185B.toInt(),
            0xFFD84315.toInt(),
            0xFF00796B.toInt(),
            0xFF8E24AA.toInt(),
        )

        for (i in 0 until arr.length()) {
            val rawStr = (arr.opt(i) as? String)?.trim()
            if (!rawStr.isNullOrBlank()) {
                val resolved = WebFeedRepository.resolvePageUrl(rawStr, baseUrl)
                val paletteIdx = i % auraPalette.size
                val isAnim = resolved.endsWith(".webp", true) || resolved.endsWith(".gif", true)
                out += EmoStickerSpec(
                    id = "web_${i}_${resolved.hashCode() and 0xFFFF}",
                    pack = EmoStickerPack.WEB_STICKERS,
                    captionText = resolved.substringAfterLast('/').substringBefore('?').substringBeforeLast('.').ifBlank { "EMO Sticker" }.take(28),
                    titleBn = "EMO স্টিকার",
                    badgeEmoji = "✨",
                    auraColor = auraPalette[paletteIdx],
                    pillColor = pillPalette[paletteIdx],
                    remoteImageUrl = resolved,
                    remoteWebpUrl = if (isAnim) resolved else null,
                    isAnimatedWebSticker = isAnim,
                )
                continue
            }

            val obj = arr.optJSONObject(i) ?: continue
            val rawPngOrImg = firstNonBlank(
                obj.optString("pngUrl"),
                obj.optString("imageUrl"),
                obj.optString("thumbUrl"),
                obj.optString("thumbnailUrl"),
                obj.optString("stickerUrl"),
                obj.optString("mediaUrl"),
                obj.optString("fileUrl"),
                obj.optString("image"),
                obj.optString("file"),
                obj.optString("path"),
                obj.optString("url"),
                obj.optString("src"),
            )
            val rawWebp = firstNonBlank(
                obj.optString("webpUrl"),
                obj.optString("webp"),
                obj.optString("gifUrl"),
                obj.optString("animatedUrl"),
            )
            val resolvedImg = rawPngOrImg.takeIf { it.isNotBlank() }?.let {
                WebFeedRepository.resolvePageUrl(it, baseUrl)
            }
            val resolvedWebp = rawWebp.takeIf { it.isNotBlank() }?.let {
                WebFeedRepository.resolvePageUrl(it, baseUrl)
            }
            val primaryUrl = resolvedImg ?: resolvedWebp ?: continue

            val captionText = firstNonBlank(
                obj.optString("captionText"),
                obj.optString("caption"),
                obj.optString("title"),
                obj.optString("name"),
                obj.optString("label"),
                "EMO Sticker",
            ).take(28)
            val titleBn = firstNonBlank(
                obj.optString("titleBn"),
                obj.optString("title_bn"),
                obj.optString("captionBn"),
                obj.optString("bn"),
                captionText,
            ).take(32)
            val badgeEmoji = firstNonBlank(
                obj.optString("badgeEmoji"),
                obj.optString("emoji"),
                "✨",
            ).take(6)

            val rawId = firstNonBlank(
                obj.optString("id"),
                obj.optString("slug"),
                obj.optString("key"),
            ).replace(Regex("[^A-Za-z0-9_-]"), "_")
            val id = if (rawId.isNotBlank()) {
                if (rawId.startsWith("web_")) rawId else "web_$rawId"
            } else {
                "web_${i}_${(primaryUrl + captionText).hashCode() and 0xFFFF}"
            }

            val isAnimated = obj.optBoolean("animated", false) ||
                (resolvedWebp != null && (resolvedWebp.endsWith(".webp", true) || resolvedWebp.endsWith(".gif", true))) ||
                primaryUrl.endsWith(".webp", true) ||
                primaryUrl.endsWith(".gif", true)

            val paletteIdx = i % auraPalette.size
            out += EmoStickerSpec(
                id = id,
                pack = EmoStickerPack.WEB_STICKERS,
                captionText = captionText,
                titleBn = titleBn,
                badgeEmoji = badgeEmoji,
                auraColor = auraPalette[paletteIdx],
                pillColor = pillPalette[paletteIdx],
                remoteImageUrl = resolvedImg ?: primaryUrl,
                remoteWebpUrl = resolvedWebp,
                isAnimatedWebSticker = isAnimated,
            )
        }
    }

    /**
     * Loads the cached image file from `cacheDir/web_stickers/` or downloads it once from naxxivo.online,
     * decoding it cleanly into a transparent square ARGB_8888 [Bitmap] of size `targetSizePx`.
     */
    fun loadOrDownloadBitmap(
        context: Context,
        spec: EmoStickerSpec,
        targetSizePx: Int,
    ): Bitmap? {
        val candidateUrls = listOfNotNull(spec.remoteImageUrl, spec.remoteWebpUrl).distinct()
        if (candidateUrls.isEmpty()) return null

        val dir = File(context.applicationContext.cacheDir, WEB_STICKERS_DIR).apply {
            if (!exists()) mkdirs()
        }
        val safeName = spec.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val cacheFile = File(dir, "$safeName.img")

        val isMainThread = Looper.myLooper() == Looper.getMainLooper()
        if ((!cacheFile.exists() || cacheFile.length() < 64L) && !isMainThread) {
            var downloadedBytes: ByteArray? = null
            for (url in candidateUrls) {
                downloadedBytes = NaxxivoHttpClient.getBytes(
                    url = url,
                    accept = "image/webp,image/png,image/gif,image/*,*/*",
                    maxBytes = MAX_IMAGE_BYTES,
                )
                if (downloadedBytes != null && downloadedBytes.size >= 64) break
            }
            if (downloadedBytes != null && downloadedBytes.size >= 64) {
                runCatching {
                    FileOutputStream(cacheFile).use { fos ->
                        fos.write(downloadedBytes)
                        fos.flush()
                    }
                    pruneOldWebStickers(dir)
                }
            }
        } else if (cacheFile.exists()) {
            runCatching { cacheFile.setLastModified(System.currentTimeMillis()) }
        }

        if (!cacheFile.exists() || cacheFile.length() < 64L) return null
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(cacheFile.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxDim / (sample * 2) >= targetSizePx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(cacheFile.absolutePath, opts)
        }.getOrNull() ?: return null

        return fitSquareTransparent(decoded, targetSizePx)
    }

    private fun loadCustomStickers(ctx: Context): List<EmoStickerSpec> {
        val raw = AssistantPrefs.webStickersCustomJson(ctx) ?: return emptyList()
        return parseStickersJson(raw, AssistantPrefs.DEFAULT_FEED_BASE_URL).map { spec ->
            spec.copy(id = if (spec.id.startsWith("web_custom_")) spec.id else "web_custom_${spec.id}")
        }
    }

    private fun saveCustomStickers(ctx: Context, list: List<EmoStickerSpec>) {
        if (list.isEmpty()) {
            AssistantPrefs.setWebStickersCustomJson(ctx, null)
            return
        }
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.captionText)
                    .put("titleBn", s.titleBn)
                    .put("badgeEmoji", s.badgeEmoji)
                    .put("imageUrl", s.remoteImageUrl ?: "")
                    .put("webpUrl", s.remoteWebpUrl ?: ""),
            )
        }
        AssistantPrefs.setWebStickersCustomJson(ctx, arr.toString())
    }

    private fun fitSquareTransparent(src: Bitmap, sizePx: Int): Bitmap {
        val s = sizePx.coerceIn(64, 1024)
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = s * 0.04f
        val maxSpan = s - pad * 2f
        val scale = minOf(maxSpan / src.width.coerceAtLeast(1), maxSpan / src.height.coerceAtLeast(1))
        val drawW = src.width * scale
        val drawH = src.height * scale
        val left = (s - drawW) * 0.5f
        val top = (s - drawH) * 0.5f
        canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), null)
        if (src !== out && !src.isRecycled) {
            src.recycle()
        }
        return out
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun pruneOldWebStickers(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_CACHED_IMAGES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_IMAGES)
            .forEach { runCatching { it.delete() } }
    }
}
