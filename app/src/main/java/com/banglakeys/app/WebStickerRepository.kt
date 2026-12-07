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
import java.net.URL

data class WebStickerSyncResult(
    val stickers: List<EmoStickerSpec>,
    val fromCache: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Syncs official EMO Web Stickers from `https://www.naxxivo.online/stickers.json`,
 * caches JSON metadata in [AssistantPrefs] for instant offline startup, and downloads/caches
 * sticker artwork in `cacheDir/web_stickers/` for [EmoStickerRenderer] and [EmoStickerDelivery].
 */
object WebStickerRepository {

    private const val CONNECT_TIMEOUT_MS = 5_500
    private const val READ_TIMEOUT_MS = 7_000
    private const val MAX_JSON_CHARS = 300_000
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val WEB_STICKERS_DIR = "web_stickers"
    private const val MAX_CACHED_IMAGES = 120

    private val syncMutex = Mutex()
    private val _stickers = MutableStateFlow<List<EmoStickerSpec>>(emptyList())
    val stickers: StateFlow<List<EmoStickerSpec>> = _stickers.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun loadCached(ctx: Context): List<EmoStickerSpec> {
        val raw = AssistantPrefs.webStickersCacheJson(ctx)
        if (raw == null) {
            _stickers.value = emptyList()
            return emptyList()
        }
        val parsed = parseStickersJson(raw, AssistantPrefs.DEFAULT_FEED_BASE_URL)
        _stickers.value = parsed
        return parsed
    }

    fun clearCache(ctx: Context) {
        AssistantPrefs.setWebStickersCacheJson(ctx, null)
        AssistantPrefs.setWebStickersEtag(ctx, "")
        AssistantPrefs.setWebStickersLastCheckMs(ctx, 0L)
        _stickers.value = emptyList()
        _lastError.value = null
    }

    fun currentStickers(ctx: Context): List<EmoStickerSpec> {
        val current = _stickers.value
        return if (current.isNotEmpty()) current else loadCached(ctx)
    }

    fun findById(ctx: Context, id: String): EmoStickerSpec? =
        currentStickers(ctx).firstOrNull { it.id == id }

    suspend fun syncIfDue(
        ctx: Context,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): WebStickerSyncResult = syncMutex.withLock {
        val appCtx = ctx.applicationContext
        val cached = currentStickers(appCtx)
        val lastCheck = AssistantPrefs.webStickersLastCheckMs(appCtx)

        if (!force && cached.isNotEmpty() && nowMs - lastCheck < AUTO_SYNC_INTERVAL_MS) {
            return@withLock WebStickerSyncResult(stickers = cached, fromCache = true)
        }

        _isSyncing.value = true
        try {
            val ifNoneMatch = if (force) "" else AssistantPrefs.webStickersEtag(appCtx)
            val resp = withContext(Dispatchers.IO) {
                httpGetText(AssistantPrefs.OFFICIAL_STICKERS_URL, ifNoneMatch)
            }
            AssistantPrefs.setWebStickersLastCheckMs(appCtx, nowMs)

            if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED && cached.isNotEmpty()) {
                _lastError.value = null
                return@withLock WebStickerSyncResult(stickers = cached, fromCache = true)
            }

            if (resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = parseStickersJson(resp.body, AssistantPrefs.DEFAULT_FEED_BASE_URL)
                if (parsed.isNotEmpty()) {
                    AssistantPrefs.setWebStickersCacheJson(appCtx, resp.body)
                    if (resp.etag.isNotBlank()) {
                        AssistantPrefs.setWebStickersEtag(appCtx, resp.etag)
                    }
                    _stickers.value = parsed
                    _lastError.value = null
                    return@withLock WebStickerSyncResult(stickers = parsed, fromCache = false)
                }
            }

            val err = resp.error ?: if (resp.code > 0) "HTTP ${resp.code}" else "No stickers found"
            _lastError.value = err
            return@withLock WebStickerSyncResult(
                stickers = cached,
                fromCache = cached.isNotEmpty(),
                errorMessage = err,
            )
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Parses grouped (`packs[].stickers[]`) or flat (`stickers[]`, `items[]`, top-level array) schemas
     * from `https://www.naxxivo.online/stickers.json`.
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
            val packs = root.optJSONArray("packs")
            if (packs != null && packs.length() > 0) {
                for (p in 0 until packs.length()) {
                    val packObj = packs.optJSONObject(p) ?: continue
                    val packArr = packObj.optJSONArray("stickers")
                        ?: packObj.optJSONArray("items")
                        ?: continue
                    collectFromStickerArray(packArr, cleanBase, collected)
                }
            }
            if (collected.isEmpty()) {
                val flat = root.optJSONArray("stickers")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("data")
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
            val obj = arr.optJSONObject(i) ?: continue
            val rawPngOrImg = firstNonBlank(
                obj.optString("pngUrl"),
                obj.optString("imageUrl"),
                obj.optString("image"),
                obj.optString("url"),
                obj.optString("src"),
            )
            val rawWebp = firstNonBlank(
                obj.optString("webpUrl"),
                obj.optString("webp"),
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
                (resolvedWebp != null && (resolvedWebp.endsWith(".webp", true) || resolvedWebp.endsWith(".gif", true)))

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
        if ((!cacheFile.exists() || cacheFile.length() < 128L) && !isMainThread) {
            var downloadedBytes: ByteArray? = null
            for (url in candidateUrls) {
                downloadedBytes = httpGetBytes(url)
                if (downloadedBytes != null && downloadedBytes.size >= 128) break
            }
            if (downloadedBytes != null && downloadedBytes.size >= 128) {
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

        if (!cacheFile.exists() || cacheFile.length() < 128L) return null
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

    private data class TextResponse(
        val code: Int,
        val body: String,
        val etag: String = "",
        val error: String? = null,
    )

    private fun httpGetText(url: String, ifNoneMatch: String = ""): TextResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "EmoKeysAndroid/3.5")
                if (ifNoneMatch.isNotBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag").orEmpty()
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return TextResponse(code = code, body = "", etag = etag)
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(4096)
                val sb = StringBuilder()
                while (sb.length < MAX_JSON_CHARS) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                sb.toString()
            }.orEmpty()
            TextResponse(code = code, body = body, etag = etag)
        } catch (t: Throwable) {
            TextResponse(code = -1, body = "", error = t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun httpGetBytes(url: String): ByteArray? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/webp,image/png,image/*")
                setRequestProperty("User-Agent", "EmoKeysAndroid/3.5")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (total < MAX_IMAGE_BYTES) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
