package com.emokeys.app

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

data class PhotoWallpaperCategory(
    val id: String,
    val label: String,
    val labelBn: String = label,
) {
    fun localizedLabel(isBn: Boolean): String = if (isBn && labelBn.isNotBlank()) labelBn else label
}

data class PhotoWallpaperItem(
    val id: String,
    val title: String,
    val titleBn: String,
    val category: String,
    val imageUrl: String,
    val thumbnailUrl: String = imageUrl,
    val fileSizeKb: Int = 0,
    val accentColor: Int = 0xFF8C62FF.toInt(),
    val secondaryColor: Int = 0xFF38E8FF.toInt(),
    val keyTintColor: Int = 0xFF141724.toInt(),
    val keyTextColor: Int = 0xFFF5F7FF.toInt(),
    val borderColor: Int = 0xFF8C62FF.toInt(),
    val recommendedPreset: LiveKeyPreset = LiveKeyPreset.GLASS,
    val recommendedKeyOpacity: Int = 46,
    val recommendedDimOpacity: Int = 22,
    val styleHint: String = "",
    val isNew: Boolean = false,
) {
    fun localizedTitle(isBn: Boolean): String = if (isBn && titleBn.isNotBlank()) titleBn else title

    fun formattedSize(): String {
        if (fileSizeKb <= 0) return ""
        return if (fileSizeKb >= 1024) {
            String.format("%.1f MB", fileSizeKb / 1024f)
        } else {
            "$fileSizeKb KB"
        }
    }
}

data class PhotoWallpaperCatalog(
    val updatedAt: String = "",
    val categories: List<PhotoWallpaperCategory> = emptyList(),
    val items: List<PhotoWallpaperItem> = emptyList(),
    val errorMessage: String? = null,
)

sealed interface PhotoWallpaperDownloadState {
    data object Idle : PhotoWallpaperDownloadState
    data class Downloading(val percent: Int) : PhotoWallpaperDownloadState
    data object Downloaded : PhotoWallpaperDownloadState
    data class Error(val message: String) : PhotoWallpaperDownloadState
}

/**
 * Fetches static Photo Wallpaper catalog from `https://www.naxxivo.online/photo-wallpapers.json`
 * (pure still photos — NO live video playback), caches metadata in [AssistantPrefs],
 * downloads full-resolution photos into persistent `filesDir/photo_wallpapers/` for offline
 * static photo themes & AI Theme Builder studio integration, and caches card thumbnails in
 * `cacheDir/photo_wallpaper_thumbs/`.
 */
object PhotoWallpaperRepository {

    private const val PHOTO_WALLPAPERS_DIR = "photo_wallpapers"
    private const val PHOTO_THUMBS_DIR = "photo_wallpaper_thumbs"
    private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val MAX_JSON_CHARS = 350_000
    private const val MAX_THUMB_BYTES = 4 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 18L * 1024L * 1024L
    private const val MIN_VALID_IMAGE_BYTES = 64L

    private val syncMutex = Mutex()

    private val _catalog = MutableStateFlow(PhotoWallpaperCatalog())
    val catalog: StateFlow<PhotoWallpaperCatalog> = _catalog.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _downloadStates = MutableStateFlow<Map<String, PhotoWallpaperDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, PhotoWallpaperDownloadState>> = _downloadStates.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    fun clearCache(ctx: Context) {
        AssistantPrefs.setPhotoWallpapersCacheJson(ctx, null)
        AssistantPrefs.setPhotoWallpapersEtag(ctx, "")
        AssistantPrefs.setPhotoWallpapersLastCheckMs(ctx, 0L)
        _catalog.value = PhotoWallpaperCatalog()
        _downloadStates.value = emptyMap()
        refreshDownloadedIds(ctx)
    }

    fun photoDir(ctx: Context): File =
        File(ctx.applicationContext.filesDir, PHOTO_WALLPAPERS_DIR).apply { if (!exists()) mkdirs() }

    fun thumbDir(ctx: Context): File =
        File(ctx.applicationContext.cacheDir, PHOTO_THUMBS_DIR).apply { if (!exists()) mkdirs() }

    fun sanitizeId(id: String): String =
        id.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "photo_wp" }

    fun localPhotoFile(ctx: Context, id: String): File =
        File(photoDir(ctx), "${sanitizeId(id)}.img")

    fun localThumbFile(ctx: Context, id: String): File =
        File(thumbDir(ctx), "${sanitizeId(id)}.img")

    fun hasDownloadedPhoto(ctx: Context, id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val f = localPhotoFile(ctx, id)
        return f.exists() && f.length() >= MIN_VALID_IMAGE_BYTES
    }

    fun activeItem(ctx: Context): PhotoWallpaperItem? {
        val activeId = ThemeStore.activePhotoWallpaperId(ctx) ?: return null
        val list = _catalog.value.items.ifEmpty { loadCached(ctx).items }
        return list.firstOrNull { sanitizeId(it.id) == sanitizeId(activeId) }
    }

    fun findById(ctx: Context, id: String?): PhotoWallpaperItem? {
        if (id.isNullOrBlank()) return null
        val clean = sanitizeId(id)
        val list = _catalog.value.items.ifEmpty { loadCached(ctx).items }
        return list.firstOrNull {
            it.id.equals(id.trim(), ignoreCase = true) || sanitizeId(it.id).equals(clean, ignoreCase = true)
        }
    }

    fun refreshDownloadedIds(ctx: Context): Set<String> {
        val dir = photoDir(ctx)
        val ids = dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".img") && it.length() >= MIN_VALID_IMAGE_BYTES }
            ?.map { it.name.removeSuffix(".img") }
            ?.toSet()
            ?: emptySet()
        _downloadedIds.value = ids
        return ids
    }

    fun loadCached(ctx: Context): PhotoWallpaperCatalog {
        refreshDownloadedIds(ctx)
        val raw = AssistantPrefs.photoWallpapersCacheJson(ctx)
        if (raw.isNullOrBlank()) {
            _catalog.value = PhotoWallpaperCatalog()
            return _catalog.value
        }
        val parsed = parsePhotoWallpapersJson(raw, AssistantPrefs.DEFAULT_FEED_BASE_URL)
        _catalog.value = parsed
        return parsed
    }

    suspend fun syncIfDue(
        ctx: Context,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): PhotoWallpaperCatalog = syncMutex.withLock {
        val appCtx = ctx.applicationContext
        val cached = if (_catalog.value.items.isNotEmpty()) _catalog.value else loadCached(appCtx)
        val lastCheck = AssistantPrefs.photoWallpapersLastCheckMs(appCtx)

        if (!force && cached.items.isNotEmpty() && nowMs - lastCheck < AUTO_SYNC_INTERVAL_MS) {
            return@withLock cached
        }

        _isSyncing.value = true
        try {
            val ifNoneMatch = if (force || cached.items.isEmpty()) "" else AssistantPrefs.photoWallpapersEtag(appCtx)
            val resp = withContext(Dispatchers.IO) {
                NaxxivoHttpClient.getText(
                    url = AssistantPrefs.OFFICIAL_PHOTO_WALLPAPERS_URL,
                    accept = "application/json",
                    ifNoneMatch = ifNoneMatch,
                    maxChars = MAX_JSON_CHARS,
                )
            }
            AssistantPrefs.setPhotoWallpapersLastCheckMs(appCtx, nowMs)

            if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED && cached.items.isNotEmpty()) {
                val refreshed = cached.copy(errorMessage = null)
                _catalog.value = refreshed
                return@withLock refreshed
            }

            if (resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = parsePhotoWallpapersJson(resp.body, AssistantPrefs.DEFAULT_FEED_BASE_URL)
                if (parsed.items.isNotEmpty()) {
                    AssistantPrefs.setPhotoWallpapersCacheJson(appCtx, resp.body)
                    if (resp.etag.isNotBlank()) {
                        AssistantPrefs.setPhotoWallpapersEtag(appCtx, resp.etag)
                    }
                    _catalog.value = parsed
                    refreshDownloadedIds(appCtx)
                    return@withLock parsed
                } else {
                    val withErr = cached.copy(errorMessage = "No photo wallpapers listed in photo-wallpapers.json")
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

    /**
     * Synchronous helper for background threads (such as [GeminiThemeDesigner.chatStepSync])
     * to read cached catalog or quickly pull `photo-wallpapers.json` when empty.
     */
    fun getCatalogBestEffortSync(ctx: Context): PhotoWallpaperCatalog {
        val appCtx = ctx.applicationContext
        val cached = if (_catalog.value.items.isNotEmpty()) _catalog.value else loadCached(appCtx)
        val lastCheck = AssistantPrefs.photoWallpapersLastCheckMs(appCtx)
        val now = System.currentTimeMillis()
        if (cached.items.isNotEmpty() && now - lastCheck < AUTO_SYNC_INTERVAL_MS) {
            return cached
        }
        val resp = runCatching {
            NaxxivoHttpClient.getText(
                url = AssistantPrefs.OFFICIAL_PHOTO_WALLPAPERS_URL,
                accept = "application/json",
                ifNoneMatch = if (cached.items.isNotEmpty()) AssistantPrefs.photoWallpapersEtag(appCtx) else "",
                maxChars = MAX_JSON_CHARS,
            )
        }.getOrNull() ?: return cached

        AssistantPrefs.setPhotoWallpapersLastCheckMs(appCtx, now)
        if (resp.code in 200..299 && resp.body.isNotBlank()) {
            val parsed = parsePhotoWallpapersJson(resp.body, AssistantPrefs.DEFAULT_FEED_BASE_URL)
            if (parsed.items.isNotEmpty()) {
                AssistantPrefs.setPhotoWallpapersCacheJson(appCtx, resp.body)
                if (resp.etag.isNotBlank()) AssistantPrefs.setPhotoWallpapersEtag(appCtx, resp.etag)
                _catalog.value = parsed
                refreshDownloadedIds(appCtx)
                return parsed
            }
        }
        return cached
    }

    fun downloadPhotoSync(ctx: Context, item: PhotoWallpaperItem): Result<File> {
        val appCtx = ctx.applicationContext
        val safeId = sanitizeId(item.id)
        val destFile = localPhotoFile(appCtx, safeId)
        if (destFile.exists() && destFile.length() >= MIN_VALID_IMAGE_BYTES) {
            updateDownloadState(safeId, PhotoWallpaperDownloadState.Downloaded)
            refreshDownloadedIds(appCtx)
            return Result.success(destFile)
        }

        updateDownloadState(safeId, PhotoWallpaperDownloadState.Downloading(0))
        val dl = NaxxivoHttpClient.downloadToFile(
            url = item.imageUrl,
            destFile = destFile,
            maxBytes = MAX_IMAGE_BYTES,
            onProgress = { pct ->
                updateDownloadState(safeId, PhotoWallpaperDownloadState.Downloading(pct))
            },
        )
        return if (dl.success && destFile.exists() && destFile.length() >= MIN_VALID_IMAGE_BYTES) {
            // Also seed thumbnail cache if thumbnail was missing or identical
            val thumbFile = localThumbFile(appCtx, safeId)
            if (!thumbFile.exists() && item.thumbnailUrl == item.imageUrl) {
                runCatching { destFile.copyTo(thumbFile, overwrite = true) }
            }
            updateDownloadState(safeId, PhotoWallpaperDownloadState.Downloaded)
            refreshDownloadedIds(appCtx)
            Result.success(destFile)
        } else {
            val err = dl.error ?: "Photo download failed"
            updateDownloadState(safeId, PhotoWallpaperDownloadState.Error(err))
            Result.failure(IllegalStateException(err))
        }
    }

    suspend fun downloadPhoto(
        ctx: Context,
        item: PhotoWallpaperItem,
    ): Result<File> = withContext(Dispatchers.IO) {
        downloadPhotoSync(ctx, item)
    }

    fun applyPhotoWallpaper(ctx: Context, item: PhotoWallpaperItem): Boolean {
        val safeId = sanitizeId(item.id)
        val file = localPhotoFile(ctx, safeId)
        if (!file.exists() || file.length() < MIN_VALID_IMAGE_BYTES) return false
        if (!ThemeStore.saveCustomImageFile(ctx, file)) return false
        ThemeStore.applyPhotoWallpaperSuggestion(ctx, item.copy(id = safeId))
        if (ThemeAutoSwitcher.getMode(ctx) != ThemeAutoSwitcher.Mode.OFF) {
            ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
        }
        ThemeStore.setSelectedId(ctx, Themes.CUSTOM_ID)
        return true
    }

    fun deleteDownloadedPhoto(ctx: Context, id: String) {
        val safeId = sanitizeId(id)
        val f = localPhotoFile(ctx, safeId)
        if (f.exists()) runCatching { f.delete() }
        updateDownloadState(safeId, PhotoWallpaperDownloadState.Idle)
        val remaining = refreshDownloadedIds(ctx)
        if (ThemeStore.activePhotoWallpaperId(ctx) == safeId) {
            val nextId = remaining.firstOrNull()
            val catalogItems = _catalog.value.items
            val nextItem = nextId?.let { nid -> catalogItems.firstOrNull { sanitizeId(it.id) == nid } }
            if (nextItem != null && applyPhotoWallpaper(ctx, nextItem)) {
                return
            }
            ThemeStore.clearPhotoWallpaperMeta(ctx)
            if (ThemeStore.selectedId(ctx) == Themes.CUSTOM_ID) {
                ThemeStore.clearCustomImage(ctx)
                ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)
            }
        }
    }

    fun loadOrDownloadThumbnail(
        ctx: Context,
        item: PhotoWallpaperItem,
        targetWidthPx: Int = 360,
    ): Bitmap? {
        val safeId = sanitizeId(item.id)
        val downloadedFile = localPhotoFile(ctx, safeId)
        if (downloadedFile.exists() && downloadedFile.length() >= MIN_VALID_IMAGE_BYTES) {
            decodeScaledBitmap(downloadedFile, targetWidthPx)?.let { return it }
        }
        val thumbFile = localThumbFile(ctx, safeId)
        val urlToFetch = item.thumbnailUrl.ifBlank { item.imageUrl }
        if ((!thumbFile.exists() || thumbFile.length() < MIN_VALID_IMAGE_BYTES) && urlToFetch.isNotBlank()) {
            val bytes = NaxxivoHttpClient.getBytes(
                url = urlToFetch,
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
        if (!thumbFile.exists() || thumbFile.length() < MIN_VALID_IMAGE_BYTES) return null
        return decodeScaledBitmap(thumbFile, targetWidthPx)
    }

    private fun decodeScaledBitmap(file: File, targetWidthPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / (sample * 2) >= targetWidthPx) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun updateDownloadState(id: String, state: PhotoWallpaperDownloadState) {
        _downloadStates.value = _downloadStates.value.toMutableMap().apply { put(id, state) }
    }

    /**
     * Parses `photo-wallpapers.json` supporting `wallpapers[]` / `photos[]` / `images[]` / `items[]` / `data[]`
     * / top-level arrays, plus optional `categories[]`. Filters out video-only entries if mixed,
     * and resolves relative URLs cleanly against `baseUrl`.
     */
    fun parsePhotoWallpapersJson(
        rawJson: String,
        baseUrl: String = AssistantPrefs.DEFAULT_FEED_BASE_URL,
    ): PhotoWallpaperCatalog = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return PhotoWallpaperCatalog()
        val cleanBase = WebFeedRepository.normalizeBaseUrl(baseUrl)

        val root = if (trimmed.startsWith("[")) {
            JSONObject().put("wallpapers", JSONArray(trimmed))
        } else {
            JSONObject(trimmed)
        }
        val effectiveBase = firstNonBlank(root.optString("baseUrl"), cleanBase)
            .let { WebFeedRepository.normalizeBaseUrl(it) }
        val updatedAt = firstNonBlank(root.optString("updatedAt"), root.optString("updated_at"))

        val categories = ArrayList<PhotoWallpaperCategory>()
        val catArr = root.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val obj = catArr.optJSONObject(i) ?: continue
                val id = firstNonBlank(obj.optString("id"), obj.optString("slug"), obj.optString("label")).lowercase()
                if (id.isBlank() || id == "all") continue
                val label = firstNonBlank(obj.optString("label"), obj.optString("title"), id.replaceFirstChar { it.uppercase() })
                val labelBn = firstNonBlank(obj.optString("labelBn"), obj.optString("titleBn"), label)
                categories += PhotoWallpaperCategory(id = id, label = label, labelBn = labelBn)
            }
        }

        val itemsArr = root.optJSONArray("wallpapers")
            ?: root.optJSONArray("photos")
            ?: root.optJSONArray("images")
            ?: root.optJSONArray("items")
            ?: root.optJSONArray("data")
            ?: JSONArray()

        val items = ArrayList<PhotoWallpaperItem>(itemsArr.length())
        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val rawImage = firstNonBlank(
                obj.optString("imageUrl"),
                obj.optString("photoUrl"),
                obj.optString("wallpaperUrl"),
                obj.optString("url"),
                obj.optString("src"),
                obj.optString("image"),
                obj.optString("photo"),
                obj.optString("mediaUrl"),
            )
            if (rawImage.isBlank()) continue
            val lowerUrl = rawImage.lowercase()
            if (lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".webm") || lowerUrl.endsWith(".mov")) continue
            val imageUrl = WebFeedRepository.resolvePageUrl(rawImage, effectiveBase)

            val rawThumb = firstNonBlank(
                obj.optString("thumbnailUrl"),
                obj.optString("thumbUrl"),
                obj.optString("previewUrl"),
                obj.optString("thumbnail"),
                obj.optString("thumb"),
            )
            val thumbnailUrl = if (rawThumb.isNotBlank()) {
                WebFeedRepository.resolvePageUrl(rawThumb, effectiveBase)
            } else {
                imageUrl
            }

            val title = firstNonBlank(
                obj.optString("title"),
                obj.optString("name"),
                "Photo Theme ${i + 1}",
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
            val id = sanitizeId(rawId.ifBlank { "photo_${i}_${imageUrl.hashCode() and 0xFFFF}" })
            val sizeKb = obj.optInt("fileSizeKb", obj.optInt("sizeKb", 0)).coerceAtLeast(0)

            val accentColor = LiveWallpaperRepository.parseColorInt(
                firstNonBlank(obj.optString("accentColor"), obj.optString("accent")),
                0xFF8C62FF.toInt(),
            )
            val secondaryColor = LiveWallpaperRepository.parseColorInt(
                firstNonBlank(obj.optString("secondaryColor"), obj.optString("secondary")),
                0xFF38E8FF.toInt(),
            )
            val keyTintColor = LiveWallpaperRepository.parseColorInt(
                firstNonBlank(obj.optString("keyTintColor"), obj.optString("keyColor")),
                0xFF141724.toInt(),
            )
            val keyTextColor = LiveWallpaperRepository.parseColorInt(
                firstNonBlank(obj.optString("keyTextColor"), obj.optString("textColor")),
                0xFFF5F7FF.toInt(),
            )
            val borderColor = LiveWallpaperRepository.parseColorInt(
                firstNonBlank(obj.optString("borderColor"), obj.optString("glowColor")),
                accentColor,
            )

            val preset = LiveKeyPreset.fromId(
                firstNonBlank(obj.optString("recommendedKeyStyle"), obj.optString("keyStyle"), obj.optString("preset"))
            )
            val recOpacity = obj.optInt("recommendedKeyOpacity", obj.optInt("keyAlphaPct", preset.defaultAlpha))
                .coerceIn(ThemeStore.MIN_ALPHA, ThemeStore.MAX_ALPHA)
            val recDim = obj.optInt("recommendedDimOpacity", obj.optInt("bgDimPct", preset.defaultDim))
                .coerceIn(0, 70)

            val styleHint = firstNonBlank(
                obj.optString("styleHint"),
                obj.optString("mood"),
                obj.optString("description"),
                obj.optString("tags"),
            ).take(90)

            items += PhotoWallpaperItem(
                id = id,
                title = title,
                titleBn = titleBn,
                category = category,
                imageUrl = imageUrl,
                thumbnailUrl = thumbnailUrl,
                fileSizeKb = sizeKb,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
                keyTintColor = keyTintColor,
                keyTextColor = keyTextColor,
                borderColor = borderColor,
                recommendedPreset = preset,
                recommendedKeyOpacity = recOpacity,
                recommendedDimOpacity = recDim,
                styleHint = styleHint,
                isNew = obj.optBoolean("isNew", false),
            )
        }

        val finalCategories = if (categories.isNotEmpty()) {
            categories
        } else {
            items.map { it.category }.distinct().map { cat ->
                PhotoWallpaperCategory(id = cat, label = cat.replaceFirstChar { it.uppercase() })
            }
        }

        PhotoWallpaperCatalog(
            updatedAt = updatedAt,
            categories = finalCategories,
            items = items.distinctBy { it.id },
            errorMessage = null,
        )
    }.getOrElse {
        PhotoWallpaperCatalog(errorMessage = "Invalid photo-wallpapers.json format")
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
}
