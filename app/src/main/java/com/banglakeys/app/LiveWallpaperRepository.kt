package com.banglakeys.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

data class LiveWallpaperCategory(
    val id: String,
    val label: String,
    val labelBn: String = label,
) {
    fun localizedLabel(isBn: Boolean): String = if (isBn && labelBn.isNotBlank()) labelBn else label
}

data class LiveWallpaperItem(
    val id: String,
    val title: String,
    val titleBn: String,
    val category: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    val durationSec: Int = 6,
    val fileSizeKb: Int = 0,
    val accentColor: Int = 0xFF8C62FF.toInt(),
    val secondaryColor: Int = 0xFFFF4D6D.toInt(),
    val keyTintColor: Int = 0xFF141724.toInt(),
    val keyTextColor: Int = 0xFFF5F7FF.toInt(),
    val borderColor: Int = 0xFF8C62FF.toInt(),
    val recommendedPreset: LiveKeyPreset = LiveKeyPreset.GLASS,
    val recommendedKeyOpacity: Int = 42,
    val recommendedDimOpacity: Int = 24,
    val isNew: Boolean = false,
) {
    fun localizedTitle(isBn: Boolean): String = if (isBn && titleBn.isNotBlank()) titleBn else title

    fun formattedDuration(): String {
        val clamped = durationSec.coerceIn(1, 3599)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format("%d:%02d", mins, secs)
    }

    fun formattedSize(): String {
        if (fileSizeKb <= 0) return ""
        return if (fileSizeKb >= 1024) {
            String.format("%.1f MB", fileSizeKb / 1024f)
        } else {
            "$fileSizeKb KB"
        }
    }
}

data class LiveWallpaperCatalog(
    val updatedAt: String = "",
    val categories: List<LiveWallpaperCategory> = emptyList(),
    val items: List<LiveWallpaperItem> = emptyList(),
    val errorMessage: String? = null,
)

sealed interface LiveWallpaperDownloadState {
    data object Idle : LiveWallpaperDownloadState
    data class Downloading(val percent: Int) : LiveWallpaperDownloadState
    data object Downloaded : LiveWallpaperDownloadState
    data class Error(val message: String) : LiveWallpaperDownloadState
}

/**
 * Fetches live video wallpaper catalog from `https://www.naxxivo.online/wallpapers.json`,
 * caches metadata in [AssistantPrefs], downloads compact `.mp4` videos into persistent
 * `filesDir/live_wallpapers/` for instant offline muted playback in the keyboard and preview,
 * and caches thumbnails in `cacheDir/live_wallpaper_thumbs/`.
 */
object LiveWallpaperRepository {

    private const val LIVE_WALLPAPERS_DIR = "live_wallpapers"
    private const val LIVE_THUMBS_DIR = "live_wallpaper_thumbs"
    private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val MAX_JSON_CHARS = 350_000
    private const val MAX_THUMB_BYTES = 4 * 1024 * 1024
    private const val MAX_VIDEO_BYTES = 35L * 1024L * 1024L
    private const val MIN_VALID_VIDEO_BYTES = 128L

    private val syncMutex = Mutex()

    private val _catalog = MutableStateFlow(LiveWallpaperCatalog())
    val catalog: StateFlow<LiveWallpaperCatalog> = _catalog.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _downloadStates = MutableStateFlow<Map<String, LiveWallpaperDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, LiveWallpaperDownloadState>> = _downloadStates.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    fun clearCache(ctx: Context) {
        AssistantPrefs.setWallpapersCacheJson(ctx, null)
        AssistantPrefs.setWallpapersEtag(ctx, "")
        AssistantPrefs.setWallpapersLastCheckMs(ctx, 0L)
        _catalog.value = LiveWallpaperCatalog()
        _downloadStates.value = emptyMap()
        refreshDownloadedIds(ctx)
    }

    fun videoDir(ctx: Context): File =
        File(ctx.applicationContext.filesDir, LIVE_WALLPAPERS_DIR).apply { if (!exists()) mkdirs() }

    fun thumbDir(ctx: Context): File =
        File(ctx.applicationContext.cacheDir, LIVE_THUMBS_DIR).apply { if (!exists()) mkdirs() }

    fun sanitizeId(id: String): String =
        id.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "wp_item" }

    fun localVideoFile(ctx: Context, id: String): File =
        File(videoDir(ctx), "${sanitizeId(id)}.mp4")

    fun localThumbFile(ctx: Context, id: String): File =
        File(thumbDir(ctx), "${sanitizeId(id)}.img")

    fun hasDownloadedVideo(ctx: Context, id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val f = localVideoFile(ctx, id)
        return f.exists() && f.length() >= MIN_VALID_VIDEO_BYTES
    }

    fun hasActiveDownloadedVideo(ctx: Context): Boolean {
        val activeId = ThemeStore.activeLiveWallpaperId(ctx)
        if (hasDownloadedVideo(ctx, activeId)) return true
        return false
    }

    fun activeVideoFile(ctx: Context): File? {
        val activeId = ThemeStore.activeLiveWallpaperId(ctx) ?: return null
        val file = localVideoFile(ctx, activeId)
        return file.takeIf { it.exists() && it.length() >= MIN_VALID_VIDEO_BYTES }
    }

    fun activeItem(ctx: Context): LiveWallpaperItem? {
        val activeId = ThemeStore.activeLiveWallpaperId(ctx) ?: return null
        val list = _catalog.value.items.ifEmpty { loadCached(ctx).items }
        return list.firstOrNull { it.id == activeId }
    }

    fun refreshDownloadedIds(ctx: Context): Set<String> {
        val dir = videoDir(ctx)
        val ids = dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".mp4") && it.length() >= MIN_VALID_VIDEO_BYTES }
            ?.map { it.name.removeSuffix(".mp4") }
            ?.toSet()
            ?: emptySet()
        _downloadedIds.value = ids
        return ids
    }

    fun loadCached(ctx: Context): LiveWallpaperCatalog {
        refreshDownloadedIds(ctx)
        val raw = AssistantPrefs.wallpapersCacheJson(ctx)
        if (raw.isNullOrBlank()) {
            _catalog.value = LiveWallpaperCatalog()
            return _catalog.value
        }
        val parsed = parseWallpapersJson(raw, AssistantPrefs.DEFAULT_FEED_BASE_URL)
        _catalog.value = parsed
        return parsed
    }

    suspend fun syncIfDue(
        ctx: Context,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): LiveWallpaperCatalog = syncMutex.withLock {
        val appCtx = ctx.applicationContext
        val cached = if (_catalog.value.items.isNotEmpty()) _catalog.value else loadCached(appCtx)
        val lastCheck = AssistantPrefs.wallpapersLastCheckMs(appCtx)

        if (!force && cached.items.isNotEmpty() && nowMs - lastCheck < AUTO_SYNC_INTERVAL_MS) {
            return@withLock cached
        }

        _isSyncing.value = true
        try {
            val ifNoneMatch = if (force || cached.items.isEmpty()) "" else AssistantPrefs.wallpapersEtag(appCtx)
            val resp = withContext(Dispatchers.IO) {
                NaxxivoHttpClient.getText(
                    url = AssistantPrefs.OFFICIAL_WALLPAPERS_URL,
                    accept = "application/json",
                    ifNoneMatch = ifNoneMatch,
                    maxChars = MAX_JSON_CHARS,
                )
            }
            AssistantPrefs.setWallpapersLastCheckMs(appCtx, nowMs)

            if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED && cached.items.isNotEmpty()) {
                val refreshed = cached.copy(errorMessage = null)
                _catalog.value = refreshed
                return@withLock refreshed
            }

            if (resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = parseWallpapersJson(resp.body, AssistantPrefs.DEFAULT_FEED_BASE_URL)
                if (parsed.items.isNotEmpty()) {
                    AssistantPrefs.setWallpapersCacheJson(appCtx, resp.body)
                    if (resp.etag.isNotBlank()) {
                        AssistantPrefs.setWallpapersEtag(appCtx, resp.etag)
                    }
                    _catalog.value = parsed
                    refreshDownloadedIds(appCtx)
                    return@withLock parsed
                } else {
                    val withErr = cached.copy(errorMessage = "No live wallpapers listed in wallpapers.json")
                    _catalog.value = withErr
                    return@withLock withErr
                }
            }

            val err = resp.error ?: if (resp.code > 0) "HTTP ${resp.code}" else "Unable to reach naxxivo.online"
            val withErr = cached.copy(errorMessage = err)
            _catalog.value = withErr
            return@withLock withErr
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun downloadWallpaper(
        ctx: Context,
        item: LiveWallpaperItem,
    ): Result<File> {
        val appCtx = ctx.applicationContext
        val safeId = sanitizeId(item.id)
        val destFile = localVideoFile(appCtx, safeId)
        if (destFile.exists() && destFile.length() >= MIN_VALID_VIDEO_BYTES) {
            updateDownloadState(safeId, LiveWallpaperDownloadState.Downloaded)
            refreshDownloadedIds(appCtx)
            return Result.success(destFile)
        }

        updateDownloadState(safeId, LiveWallpaperDownloadState.Downloading(0))
        val dl = withContext(Dispatchers.IO) {
            NaxxivoHttpClient.downloadToFile(
                url = item.videoUrl,
                destFile = destFile,
                maxBytes = MAX_VIDEO_BYTES,
                onProgress = { pct ->
                    updateDownloadState(safeId, LiveWallpaperDownloadState.Downloading(pct))
                },
            )
        }

        return if (dl.success && destFile.exists() && destFile.length() >= MIN_VALID_VIDEO_BYTES) {
            updateDownloadState(safeId, LiveWallpaperDownloadState.Downloaded)
            refreshDownloadedIds(appCtx)
            Result.success(destFile)
        } else {
            val err = dl.error ?: "Download failed"
            updateDownloadState(safeId, LiveWallpaperDownloadState.Error(err))
            Result.failure(IllegalStateException(err))
        }
    }

    fun applyWallpaper(ctx: Context, item: LiveWallpaperItem) {
        val safeId = sanitizeId(item.id)
        ThemeStore.applyLiveWallpaperSuggestion(ctx, item.copy(id = safeId))
        ThemeStore.setSelectedId(ctx, Themes.LIVE_VIDEO_ID)
    }

    fun deleteDownloadedWallpaper(ctx: Context, id: String) {
        val safeId = sanitizeId(id)
        val f = localVideoFile(ctx, safeId)
        if (f.exists()) runCatching { f.delete() }
        updateDownloadState(safeId, LiveWallpaperDownloadState.Idle)
        val remaining = refreshDownloadedIds(ctx)
        if (ThemeStore.activeLiveWallpaperId(ctx) == safeId) {
            val nextId = remaining.firstOrNull()
            val catalogItems = _catalog.value.items
            val nextItem = nextId?.let { nid -> catalogItems.firstOrNull { sanitizeId(it.id) == nid } }
            if (nextItem != null) {
                applyWallpaper(ctx, nextItem)
            } else {
                ThemeStore.setActiveLiveWallpaperMeta(ctx, id = nextId.orEmpty(), title = "")
                if (nextId == null && ThemeStore.selectedId(ctx) == Themes.LIVE_VIDEO_ID) {
                    ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)
                }
            }
        }
    }

    fun activePosterBitmap(ctx: Context, targetWidthPx: Int = 540): Bitmap? {
        val activeId = ThemeStore.activeLiveWallpaperId(ctx) ?: return null
        val thumbFile = localThumbFile(ctx, activeId)
        if (!thumbFile.exists() || thumbFile.length() < 64L) return null
        return decodeScaledBitmap(thumbFile, targetWidthPx)
    }

    fun loadOrDownloadThumbnail(
        ctx: Context,
        item: LiveWallpaperItem,
        targetWidthPx: Int = 360,
    ): Bitmap? {
        val thumbFile = localThumbFile(ctx, item.id)
        if ((!thumbFile.exists() || thumbFile.length() < 64L) && item.thumbnailUrl.isNotBlank()) {
            val bytes = NaxxivoHttpClient.getBytes(
                url = item.thumbnailUrl,
                accept = "image/webp,image/jpeg,image/png,image/*",
                maxBytes = MAX_THUMB_BYTES,
            )
            if (bytes != null && bytes.size >= 64) {
                runCatching {
                    FileOutputStream(thumbFile).use { fos ->
                        fos.write(bytes)
                        fos.flush()
                    }
                }
            }
        }
        if (!thumbFile.exists() || thumbFile.length() < 64L) return null
        return decodeScaledBitmap(thumbFile, targetWidthPx)
    }

    private fun decodeScaledBitmap(file: File, targetWidthPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / (sample * 2) >= targetWidthPx) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun updateDownloadState(id: String, state: LiveWallpaperDownloadState) {
        _downloadStates.value = _downloadStates.value.toMutableMap().apply { put(id, state) }
    }

    /**
     * Parses `wallpapers.json` supporting `wallpapers[]` / `items[]` / `data[]` / top-level array,
     * plus optional `categories[]`. Automatically resolves relative URLs against `baseUrl`.
     */
    fun parseWallpapersJson(
        rawJson: String,
        baseUrl: String = AssistantPrefs.DEFAULT_FEED_BASE_URL,
    ): LiveWallpaperCatalog = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return LiveWallpaperCatalog()
        val cleanBase = WebFeedRepository.normalizeBaseUrl(baseUrl)

        val root = if (trimmed.startsWith("[")) {
            JSONObject().put("wallpapers", JSONArray(trimmed))
        } else {
            JSONObject(trimmed)
        }
        val effectiveBase = firstNonBlank(root.optString("baseUrl"), cleanBase)
            .let { WebFeedRepository.normalizeBaseUrl(it) }
        val updatedAt = firstNonBlank(root.optString("updatedAt"), root.optString("updated_at"))

        val categories = ArrayList<LiveWallpaperCategory>()
        val catArr = root.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val obj = catArr.optJSONObject(i) ?: continue
                val id = firstNonBlank(obj.optString("id"), obj.optString("slug"), obj.optString("label")).lowercase()
                if (id.isBlank() || id == "all") continue
                val label = firstNonBlank(obj.optString("label"), obj.optString("title"), id.replaceFirstChar { it.uppercase() })
                val labelBn = firstNonBlank(obj.optString("labelBn"), obj.optString("titleBn"), label)
                categories += LiveWallpaperCategory(id = id, label = label, labelBn = labelBn)
            }
        }

        val itemsArr = root.optJSONArray("wallpapers")
            ?: root.optJSONArray("items")
            ?: root.optJSONArray("data")
            ?: JSONArray()

        val items = ArrayList<LiveWallpaperItem>(itemsArr.length())
        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val rawVideo = firstNonBlank(
                obj.optString("videoUrl"),
                obj.optString("mp4Url"),
                obj.optString("mediaUrl"),
                obj.optString("url"),
                obj.optString("video"),
                obj.optString("src"),
            )
            if (rawVideo.isBlank()) continue
            val videoUrl = WebFeedRepository.resolvePageUrl(rawVideo, effectiveBase)

            val rawThumb = firstNonBlank(
                obj.optString("thumbnailUrl"),
                obj.optString("thumbUrl"),
                obj.optString("posterUrl"),
                obj.optString("thumbnail"),
                obj.optString("poster"),
                obj.optString("imageUrl"),
                obj.optString("image"),
            )
            val thumbnailUrl = if (rawThumb.isNotBlank()) {
                WebFeedRepository.resolvePageUrl(rawThumb, effectiveBase)
            } else ""

            val title = firstNonBlank(
                obj.optString("title"),
                obj.optString("name"),
                "Live Wallpaper ${i + 1}",
            ).take(38)
            val titleBn = firstNonBlank(
                obj.optString("titleBn"),
                obj.optString("title_bn"),
                title,
            ).take(42)

            val category = firstNonBlank(
                obj.optString("category"),
                obj.optString("tag"),
                "featured",
            ).lowercase()

            val rawId = firstNonBlank(obj.optString("id"), obj.optString("slug"))
            val id = sanitizeId(rawId.ifBlank { "wp_${i}_${videoUrl.hashCode() and 0xFFFF}" })

            val durationSec = obj.optInt("durationSec", obj.optInt("duration", 6)).coerceIn(1, 300)
            val sizeKb = obj.optInt("fileSizeKb", obj.optInt("sizeKb", 0)).coerceAtLeast(0)

            val accentColor = parseColorInt(
                firstNonBlank(obj.optString("accentColor"), obj.optString("accent")),
                0xFF8C62FF.toInt(),
            )
            val secondaryColor = parseColorInt(
                firstNonBlank(obj.optString("secondaryColor"), obj.optString("secondary")),
                0xFFFF4D6D.toInt(),
            )
            val keyTintColor = parseColorInt(
                firstNonBlank(obj.optString("keyTintColor"), obj.optString("keyColor")),
                0xFF141724.toInt(),
            )
            val keyTextColor = parseColorInt(
                firstNonBlank(obj.optString("keyTextColor"), obj.optString("textColor")),
                0xFFF5F7FF.toInt(),
            )
            val borderColor = parseColorInt(
                firstNonBlank(obj.optString("borderColor"), obj.optString("glowColor")),
                accentColor,
            )

            val preset = LiveKeyPreset.fromId(
                firstNonBlank(obj.optString("recommendedKeyStyle"), obj.optString("keyStyle"), obj.optString("preset"))
            )
            val recOpacity = obj.optInt("recommendedKeyOpacity", preset.defaultAlpha)
                .coerceIn(ThemeStore.MIN_LIVE_ALPHA, ThemeStore.MAX_LIVE_ALPHA)
            val recDim = obj.optInt("recommendedDimOpacity", preset.defaultDim)
                .coerceIn(0, ThemeStore.MAX_LIVE_DIM)

            items += LiveWallpaperItem(
                id = id,
                title = title,
                titleBn = titleBn,
                category = category,
                videoUrl = videoUrl,
                thumbnailUrl = thumbnailUrl,
                durationSec = durationSec,
                fileSizeKb = sizeKb,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
                keyTintColor = keyTintColor,
                keyTextColor = keyTextColor,
                borderColor = borderColor,
                recommendedPreset = preset,
                recommendedKeyOpacity = recOpacity,
                recommendedDimOpacity = recDim,
                isNew = obj.optBoolean("isNew", false),
            )
        }

        val finalCategories = if (categories.isNotEmpty()) {
            categories
        } else {
            items.map { it.category }.distinct().map { cat ->
                LiveWallpaperCategory(id = cat, label = cat.replaceFirstChar { it.uppercase() })
            }
        }

        LiveWallpaperCatalog(
            updatedAt = updatedAt,
            categories = finalCategories,
            items = items.distinctBy { it.id },
            errorMessage = null,
        )
    }.getOrElse {
        LiveWallpaperCatalog(errorMessage = "Invalid wallpapers.json format")
    }

    internal fun parseColorInt(raw: String?, fallback: Int): Int {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return fallback
        return runCatching {
            when {
                clean.startsWith("#") -> android.graphics.Color.parseColor(clean)
                clean.startsWith("0x", ignoreCase = true) -> clean.substring(2).toLong(16).toInt()
                clean.length == 6 || clean.length == 8 -> ("#$clean").let { android.graphics.Color.parseColor(it) }
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
}
