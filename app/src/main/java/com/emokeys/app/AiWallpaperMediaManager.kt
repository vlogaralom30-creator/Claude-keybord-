package com.emokeys.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * Represents a user-selected photo or video attached to the AI Theme Studio chat
 * (either to be applied directly as a custom keyboard backdrop or used by Gemini Vision
 * as a visual color/style/lighting/animation reference).
 */
data class AttachedAiMedia(
    val id: String,
    val displayName: String,
    val isVideo: Boolean,
    val filePath: String,
    val posterPath: String,
    val inlineBase64Frames: List<String>,
    val applyAsBackdrop: Boolean = true,
)

/**
 * Saved custom image wallpaper entry shown in the Themes -> Image Wallpapers gallery.
 */
data class SavedImageWallpaper(
    val id: String,
    val title: String,
    val filePath: String,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("filePath", filePath)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): SavedImageWallpaper? {
            val id = obj.optString("id").trim()
            val filePath = obj.optString("filePath").trim()
            if (id.isEmpty() || filePath.isEmpty()) return null
            val f = File(filePath)
            if (!f.exists() || f.length() < 32L) return null
            return SavedImageWallpaper(
                id = id,
                title = obj.optString("title", "Photo Wallpaper").ifBlank { "Photo Wallpaper" }.take(32),
                filePath = filePath,
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            )
        }
    }
}

object AiWallpaperMediaManager {
    private const val DIR_NAME = "ai_media"
    private const val MAX_VIDEO_BYTES = 28L * 1024L * 1024L

    private fun mediaDir(ctx: Context): File =
        File(ctx.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun importMediaForAiChat(
        ctx: Context,
        uri: Uri,
    ): Result<AttachedAiMedia> = runCatching {
        val resolver = ctx.contentResolver
        val mime = resolver.getType(uri).orEmpty().lowercase()
        val displayName = resolveDisplayName(ctx, uri)
        val isVideo = mime.startsWith("video/") ||
            displayName.endsWith(".mp4", ignoreCase = true) ||
            displayName.endsWith(".mov", ignoreCase = true) ||
            displayName.endsWith(".webm", ignoreCase = true) ||
            displayName.endsWith(".mkv", ignoreCase = true)

        val mediaId = UUID.randomUUID().toString().take(8)
        if (isVideo) {
            val destVideo = File(mediaDir(ctx), "vid_$mediaId.mp4")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destVideo).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_VIDEO_BYTES) {
                            throw IllegalStateException("Video exceeds 28 MB limit")
                        }
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            } ?: throw IllegalStateException("Could not open video stream")

            val posterFile = File(mediaDir(ctx), "vid_${mediaId}_poster.jpg")
            val b64Frames = extractVideoKeyframes(destVideo, posterFile)
            AttachedAiMedia(
                id = mediaId,
                displayName = displayName.ifBlank { "Video_$mediaId.mp4" },
                isVideo = true,
                filePath = destVideo.absolutePath,
                posterPath = if (posterFile.exists()) posterFile.absolutePath else "",
                inlineBase64Frames = b64Frames,
                applyAsBackdrop = true,
            )
        } else {
            val destImage = File(mediaDir(ctx), "img_$mediaId.jpg")
            val bmp = decodeUriScaled(ctx, uri, maxEdgePx = 1280)
                ?: throw IllegalStateException("Could not decode image")
            FileOutputStream(destImage).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            val aiFrameB64 = bitmapToJpegBase64(bmp, maxEdgePx = 480, quality = 78)
            bmp.recycle()
            AttachedAiMedia(
                id = mediaId,
                displayName = displayName.ifBlank { "Photo_$mediaId.jpg" },
                isVideo = false,
                filePath = destImage.absolutePath,
                posterPath = destImage.absolutePath,
                inlineBase64Frames = listOf(aiFrameB64),
                applyAsBackdrop = true,
            )
        }
    }

    fun buildAttachedFromSavedImage(
        ctx: Context,
        saved: SavedImageWallpaper,
        applyAsBackdrop: Boolean = true,
    ): AttachedAiMedia? {
        val srcFile = File(saved.filePath)
        if (!srcFile.exists() || srcFile.length() < 32L) return null
        val destImage = File(mediaDir(ctx), "img_${saved.id}.jpg")
        runCatching {
            if (srcFile.absolutePath != destImage.absolutePath) {
                srcFile.copyTo(destImage, overwrite = true)
            }
        }
        val bmp = loadBitmapScaled(destImage.absolutePath, maxEdgePx = 540) ?: return null
        val b64 = bitmapToJpegBase64(bmp, maxEdgePx = 480, quality = 78)
        bmp.recycle()
        return AttachedAiMedia(
            id = saved.id,
            displayName = saved.title,
            isVideo = false,
            filePath = destImage.absolutePath,
            posterPath = destImage.absolutePath,
            inlineBase64Frames = listOf(b64),
            applyAsBackdrop = applyAsBackdrop,
        )
    }

    fun buildAttachedFromPhotoWallpaperSync(
        ctx: Context,
        item: PhotoWallpaperItem,
        applyAsBackdrop: Boolean = true,
    ): AttachedAiMedia? {
        val safeId = PhotoWallpaperRepository.sanitizeId(item.id)
        val localFile = PhotoWallpaperRepository.downloadPhotoSync(ctx, item).getOrNull() ?: return null
        val destImage = File(mediaDir(ctx), "img_pw_$safeId.jpg")
        val bmp = loadBitmapScaled(localFile.absolutePath, maxEdgePx = 1280) ?: return null
        val savedOk = runCatching {
            FileOutputStream(destImage).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            true
        }.getOrDefault(false)
        val b64 = bitmapToJpegBase64(bmp, maxEdgePx = 480, quality = 78)
        bmp.recycle()
        if (!savedOk || !destImage.exists()) return null
        return AttachedAiMedia(
            id = "pw_$safeId",
            displayName = item.title,
            isVideo = false,
            filePath = destImage.absolutePath,
            posterPath = destImage.absolutePath,
            inlineBase64Frames = listOf(b64),
            applyAsBackdrop = applyAsBackdrop,
        )
    }

    fun loadBitmapScaled(filePath: String?, maxEdgePx: Int = 960): Bitmap? {
        if (filePath.isNullOrBlank()) return null
        val file = File(filePath)
        if (!file.exists() || file.length() < 32L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return null
            var sample = 1
            while (maxDim / (sample * 2) >= maxEdgePx) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun extractVideoKeyframes(videoFile: File, posterOut: File): List<String> {
        val frames = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(300L)
                ?: 3000L
            val ratios = floatArrayOf(0.08f, 0.45f, 0.82f)
            ratios.forEachIndexed { idx, r ->
                val timeUs = (durationMs * r * 1000f).toLong().coerceAtLeast(0L)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: if (idx == 0) retriever.frameAtTime else null
                if (frame != null) {
                    if (idx == 0 && !posterOut.exists()) {
                        saveBitmapAsJpeg(frame, posterOut, maxEdgePx = 1080, quality = 86)
                    }
                    frames += bitmapToJpegBase64(frame, maxEdgePx = 384, quality = 74)
                    frame.recycle()
                }
            }
        } catch (_: Throwable) {
            // Safe fallback if a video codec has unsupported keyframe extraction
        } finally {
            runCatching { retriever.release() }
        }
        return frames
    }

    private fun decodeUriScaled(ctx: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdgePx * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val longest = max(raw.width, raw.height)
        return if (longest > maxEdgePx) {
            val scale = maxEdgePx.toFloat() / longest.toFloat()
            val w = (raw.width * scale).toInt().coerceAtLeast(1)
            val h = (raw.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, w, h, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
    }

    private fun saveBitmapAsJpeg(bmp: Bitmap, dest: File, maxEdgePx: Int, quality: Int) {
        val longest = max(bmp.width, bmp.height).coerceAtLeast(1)
        val scaled = if (longest > maxEdgePx) {
            val s = maxEdgePx.toFloat() / longest
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * s).toInt().coerceAtLeast(1),
                (bmp.height * s).toInt().coerceAtLeast(1),
                true,
            )
        } else bmp
        FileOutputStream(dest).use { scaled.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (scaled !== bmp) scaled.recycle()
    }

    internal fun bitmapToJpegBase64(bmp: Bitmap, maxEdgePx: Int, quality: Int): String {
        val longest = max(bmp.width, bmp.height).coerceAtLeast(1)
        val scaled = if (longest > maxEdgePx) {
            val s = maxEdgePx.toFloat() / longest
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * s).toInt().coerceAtLeast(1),
                (bmp.height * s).toInt().coerceAtLeast(1),
                true,
            )
        } else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        if (scaled !== bmp) scaled.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun resolveDisplayName(ctx: Context, uri: Uri): String {
        val fromCursor = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return fromCursor?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "media"
    }
}

/**
 * Multi-photo wallpaper library displayed alongside Live Video Wallpapers,
 * kept synchronized with [ThemeStore.CUSTOM_ID] (`Themes.CUSTOM_ID`) so both work seamlessly.
 */
object ImageWallpaperRepository {
    private const val PREFS = "bk"
    private const val KEY_LIST = "saved_image_wallpapers_v1"
    private const val KEY_ACTIVE_ID = "active_image_wallpaper_id"
    private const val DIR_NAME = "image_wallpapers"
    private const val MAX_SAVED = 24

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun activeId(ctx: Context): String? =
        prefs(ctx).getString(KEY_ACTIVE_ID, null)?.takeIf { it.isNotBlank() }

    fun list(ctx: Context): List<SavedImageWallpaper> {
        val raw = prefs(ctx).getString(KEY_LIST, null).orEmpty()
        val parsed = if (raw.isNotBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { SavedImageWallpaper.fromJson(it)?.let(::add) }
                    }
                }
            }.getOrElse { emptyList() }
        } else emptyList()

        if (parsed.isEmpty() && ThemeStore.hasCustomImage(ctx)) {
            val legacyBmp = ThemeStore.loadCustomImage(ctx)
            if (legacyBmp != null) {
                val id = "legacy_photo"
                val dest = File(dir(ctx), "wp_$id.jpg")
                runCatching {
                    FileOutputStream(dest).use { legacyBmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }
                legacyBmp.recycle()
                if (dest.exists()) {
                    val migrated = SavedImageWallpaper(
                        id = id,
                        title = "My Photo",
                        filePath = dest.absolutePath,
                    )
                    writeAll(ctx, listOf(migrated))
                    prefs(ctx).edit().putString(KEY_ACTIVE_ID, id).apply()
                    return listOf(migrated)
                }
            }
        }
        return parsed
    }

    fun importFromUri(ctx: Context, uri: Uri, customTitle: String? = null): SavedImageWallpaper? {
        val mediaRes = AiWallpaperMediaManager.importMediaForAiChat(ctx, uri).getOrNull() ?: return null
        if (mediaRes.isVideo) return null
        val src = File(mediaRes.filePath)
        if (!src.exists()) return null

        val id = UUID.randomUUID().toString().take(8)
        val dest = File(dir(ctx), "wp_$id.jpg")
        runCatching { src.copyTo(dest, overwrite = true) }.getOrElse { return null }
        val cleanTitle = (customTitle ?: mediaRes.displayName.substringBeforeLast('.'))
            .trim()
            .ifBlank { "Photo Wallpaper" }
            .take(28)
        val item = SavedImageWallpaper(
            id = id,
            title = cleanTitle,
            filePath = dest.absolutePath,
        )
        val updated = (listOf(item) + list(ctx).filterNot { it.id == id }).take(MAX_SAVED)
        writeAll(ctx, updated)
        apply(ctx, item)
        return item
    }

    fun saveDirectBitmap(ctx: Context, bmp: Bitmap, title: String = "Photo"): SavedImageWallpaper? {
        val id = UUID.randomUUID().toString().take(8)
        val dest = File(dir(ctx), "wp_$id.jpg")
        runCatching {
            FileOutputStream(dest).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }.getOrElse { return null }
        val item = SavedImageWallpaper(
            id = id,
            title = title.trim().ifBlank { "Photo Wallpaper" }.take(28),
            filePath = dest.absolutePath,
        )
        val updated = (listOf(item) + list(ctx).filterNot { it.id == id }).take(MAX_SAVED)
        writeAll(ctx, updated)
        apply(ctx, item)
        return item
    }

    fun apply(ctx: Context, item: SavedImageWallpaper): Boolean {
        val src = File(item.filePath)
        if (!src.exists()) return false
        if (!ThemeStore.saveCustomImageFile(ctx, src)) return false
        ThemeStore.clearPhotoWallpaperMeta(ctx)
        prefs(ctx).edit().putString(KEY_ACTIVE_ID, item.id).apply()
        if (ThemeAutoSwitcher.getMode(ctx) != ThemeAutoSwitcher.Mode.OFF) {
            ThemeAutoSwitcher.setMode(ctx, ThemeAutoSwitcher.Mode.OFF)
        }
        ThemeStore.setSelectedId(ctx, Themes.CUSTOM_ID)
        return true
    }

    fun delete(ctx: Context, id: String) {
        val current = list(ctx)
        val target = current.firstOrNull { it.id == id }
        target?.let { runCatching { File(it.filePath).delete() } }
        val remaining = current.filterNot { it.id == id }
        writeAll(ctx, remaining)
        if (activeId(ctx) == id) {
            val next = remaining.firstOrNull()
            if (next != null) {
                apply(ctx, next)
            } else {
                prefs(ctx).edit().remove(KEY_ACTIVE_ID).apply()
                ThemeStore.clearCustomImage(ctx)
                if (ThemeStore.selectedId(ctx) == Themes.CUSTOM_ID) {
                    ThemeStore.setSelectedId(ctx, Themes.AUTO_ID)
                }
            }
        }
    }

    private fun writeAll(ctx: Context, items: List<SavedImageWallpaper>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs(ctx).edit().putString(KEY_LIST, arr.toString()).apply()
    }
}
