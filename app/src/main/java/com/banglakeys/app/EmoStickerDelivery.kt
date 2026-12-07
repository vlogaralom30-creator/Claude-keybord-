package com.banglakeys.app

import android.app.Activity
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.banglakeys.app.robot.EmoForm
import java.io.File
import java.io.FileOutputStream

sealed class StickerSendResult {
    data class SentRichImage(val mimeType: String, val uri: Uri) : StickerSendResult()
    data class SentCaptionFallback(val text: String) : StickerSendResult()
    data object NoInputConnection : StickerSendResult()
}

/**
 * Handles materializing transparent 512px WebP/PNG Emo Stickers into the scoped
 * `cache/stickers` folder, serving them via [FileProvider], committing via
 * [InputConnectionCompat.commitContent], or gracefully falling back to
 * Banglish caption text / system [Intent.ACTION_SEND] sharing.
 */
object EmoStickerDelivery {

    const val MIME_WEBP = "image/webp"
    const val MIME_PNG = "image/png"
    private const val STICKERS_DIR = "stickers"
    private const val MAX_CACHED_FILES = 48

    fun authority(context: Context): String = "${context.packageName}.fileprovider"

    /**
     * Resolves the best accepted MIME type declared by the target input field,
     * or `null` if the editor does not accept rich image content.
     */
    fun preferredImageMimeType(editorInfo: EditorInfo?): String? {
        if (editorInfo == null) return null
        val mimes = EditorInfoCompat.getContentMimeTypes(editorInfo)
        if (mimes.isEmpty()) return null
        var supportsWebp = false
        var supportsPng = false
        var supportsAnyImage = false
        for (raw in mimes) {
            val m = raw.trim().lowercase()
            when {
                m == MIME_WEBP || m == "image/webp" -> supportsWebp = true
                m == MIME_PNG -> supportsPng = true
                m == "image/*" || m == "*/*" -> supportsAnyImage = true
            }
        }
        return when {
            supportsWebp || supportsAnyImage -> MIME_WEBP
            supportsPng -> MIME_PNG
            else -> null
        }
    }

    /**
     * Writes (or reuses cached) 512x512 sticker asset file inside `context.cacheDir/stickers/`.
     */
    fun materializeStickerFile(
        context: Context,
        spec: EmoStickerSpec,
        activeForm: EmoForm,
        mimeType: String = MIME_WEBP,
    ): File {
        val resolvedForm = spec.resolveForm(activeForm)
        val dir = File(context.cacheDir, STICKERS_DIR).apply { if (!exists()) mkdirs() }
        val ext = if (mimeType == MIME_PNG) "png" else "webp"
        val outFile = File(dir, "emo_sticker_${spec.id}_${resolvedForm.name.lowercase()}.$ext")
        if (outFile.exists() && outFile.length() > 512L) {
            outFile.setLastModified(System.currentTimeMillis())
            return outFile
        }

        val bmp = EmoStickerRenderer.renderStickerBitmap(spec, resolvedForm, 512, context)
        val format = when {
            mimeType == MIME_PNG -> Bitmap.CompressFormat.PNG
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Bitmap.CompressFormat.WEBP_LOSSY
            else -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(outFile).use { fos ->
            bmp.compress(format, 92, fos)
            fos.flush()
        }
        bmp.recycle()
        pruneOldStickerFiles(dir)
        return outFile
    }

    fun getStickerContentUri(
        context: Context,
        spec: EmoStickerSpec,
        activeForm: EmoForm,
        mimeType: String = MIME_WEBP,
    ): Uri {
        val file = materializeStickerFile(context, spec, activeForm, mimeType)
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /**
     * Attempts rich sticker image insertion via [InputConnectionCompat.commitContent];
     * if the target field rejects images or `commitContent` returns false, cleanly
     * falls back to committing `spec.fallbackText`.
     */
    fun sendOrFallback(
        context: Context,
        ic: InputConnection?,
        editorInfo: EditorInfo?,
        spec: EmoStickerSpec,
        activeForm: EmoForm,
    ): StickerSendResult {
        if (ic == null) return StickerSendResult.NoInputConnection
        val acceptedMime = preferredImageMimeType(editorInfo)
        if (acceptedMime != null && editorInfo != null) {
            val committed = runCatching {
                val uri = getStickerContentUri(context, spec, activeForm, acceptedMime)
                val desc = ClipDescription(spec.fallbackText, arrayOf(acceptedMime))
                val info = InputContentInfoCompat(uri, desc, null)
                val granted = runCatching {
                    context.grantUriPermission(
                        editorInfo.packageName,
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }.isSuccess
                val ok = InputConnectionCompat.commitContent(
                    ic,
                    editorInfo,
                    info,
                    InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                    null,
                )
                if (ok || granted) {
                    if (ok) return@runCatching uri
                }
                null
            }.getOrNull()

            if (committed != null) {
                return StickerSendResult.SentRichImage(acceptedMime, committed)
            }
        }

        ic.commitText(spec.fallbackText, 1)
        return StickerSendResult.SentCaptionFallback(spec.fallbackText)
    }

    /**
     * Launches the Android system share sheet with a scoped `content://` image URI
     * so users can drop any EMO sticker directly into WhatsApp/Messenger/etc. even
     * if a specific editor didn't expose `commitContent`.
     */
    fun shareStickerImage(
        context: Context,
        spec: EmoStickerSpec,
        activeForm: EmoForm,
    ): Boolean {
        return runCatching {
            val uri = getStickerContentUri(context, spec, activeForm, MIME_WEBP)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = MIME_WEBP
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, spec.fallbackText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                sendIntent,
                AppLocale.pick(context, "Share Emo Sticker", "ইমো স্টিকার শেয়ার করুন"),
            ).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun pruneOldStickerFiles(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_CACHED_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_FILES)
            .forEach { runCatching { it.delete() } }
    }
}
