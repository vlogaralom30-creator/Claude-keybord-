package com.banglakeys.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.coroutineContext

data class TikTokResolvedMedia(
    val canonicalUrl: String,
    val rawUrl: String,
    val shortTitle: String,
    val authorHandle: String?,
    val kind: TikTokMediaKind,
    val hdVideoUrl: String? = null,
    val fallbackVideoUrl: String? = null,
    val photoUrls: List<String> = emptyList(),
)

data class TikTokSaveResult(
    val primaryUriString: String,
    val mediaCount: Int,
    val isVideo: Boolean,
)

interface TikTokNetworkClient {
    fun resolveRedirect(url: String): String
    fun httpGetText(url: String): String?
    fun <T> openStream(url: String, block: (contentLength: Long, stream: InputStream) -> T): T
}

interface TikTokGallerySaver {
    suspend fun saveVideo(
        context: Context,
        fileBaseName: String,
        videoUrl: String,
        client: TikTokNetworkClient,
        onProgress: (percent: Int) -> Unit,
    ): String

    suspend fun savePhotos(
        context: Context,
        fileBaseName: String,
        photoUrls: List<String>,
        client: TikTokNetworkClient,
        onProgress: (percent: Int, currentIndex: Int, totalCount: Int) -> Unit,
    ): String
}

class HttpTikTokNetworkClient : TikTokNetworkClient {
    override fun resolveRedirect(url: String): String {
        var current = url
        repeat(5) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.takeIf { it.isNotBlank() } ?: return current
                    current = if (loc.startsWith("http", ignoreCase = true)) loc else URL(URL(current), loc).toString()
                } else {
                    return current
                }
            } catch (_: Throwable) {
                return current
            } finally {
                conn?.disconnect()
            }
        }
        return current
    }

    override fun httpGetText(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    override fun <T> openStream(
        url: String,
        block: (contentLength: Long, stream: InputStream) -> T,
    ): T {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", "https://www.tiktok.com/")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val len = conn.contentLengthLong
            BufferedInputStream(conn.inputStream, 16 * 1024).use { stream ->
                return block(len, stream)
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}

class MediaStoreTikTokGallerySaver : TikTokGallerySaver {

    override suspend fun saveVideo(
        context: Context,
        fileBaseName: String,
        videoUrl: String,
        client: TikTokNetworkClient,
        onProgress: (percent: Int) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val safeName = "${sanitizeFileName(fileBaseName)}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$GALLERY_SUBFOLDER")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Cannot create Gallery video entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    streamWithProgress(videoUrl, client, out, onProgress)
                } ?: throw IllegalStateException("Cannot open Gallery output stream")
                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                uri.toString()
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                GALLERY_SUBFOLDER,
            ).apply { mkdirs() }
            val target = File(dir, safeName)
            try {
                FileOutputStream(target).use { out ->
                    streamWithProgress(videoUrl, client, out, onProgress)
                }
                Uri.fromFile(target).toString()
            } catch (t: Throwable) {
                runCatching { target.delete() }
                throw t
            }
        }
    }

    override suspend fun savePhotos(
        context: Context,
        fileBaseName: String,
        photoUrls: List<String>,
        client: TikTokNetworkClient,
        onProgress: (percent: Int, currentIndex: Int, totalCount: Int) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        if (photoUrls.isEmpty()) throw IllegalArgumentException("No photos to save")
        val total = photoUrls.size
        var firstUri: String? = null
        photoUrls.forEachIndexed { idx, photoUrl ->
            coroutineContext.ensureActive()
            val ext = inferImageExt(photoUrl)
            val mime = when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val safeName = "${sanitizeFileName(fileBaseName)}_${idx + 1}.$ext"
            val itemUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_SUBFOLDER")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Cannot create Gallery photo entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        streamWithProgress(photoUrl, client, out) { itemPct ->
                            val overall = (((idx * 100) + itemPct) / total).coerceIn(0, 99)
                            onProgress(overall, idx + 1, total)
                        }
                    } ?: throw IllegalStateException("Cannot open photo stream")
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    uri.toString()
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                    GALLERY_SUBFOLDER,
                ).apply { mkdirs() }
                val target = File(dir, safeName)
                try {
                    FileOutputStream(target).use { out ->
                        streamWithProgress(photoUrl, client, out) { itemPct ->
                            val overall = (((idx * 100) + itemPct) / total).coerceIn(0, 99)
                            onProgress(overall, idx + 1, total)
                        }
                    }
                    Uri.fromFile(target).toString()
                } catch (t: Throwable) {
                    runCatching { target.delete() }
                    throw t
                }
            }
            if (firstUri == null) firstUri = itemUri
            val stepOverall = (((idx + 1) * 100) / total).coerceIn(1, 100)
            onProgress(stepOverall, idx + 1, total)
        }
        firstUri.orEmpty()
    }

    private suspend fun streamWithProgress(
        url: String,
        client: TikTokNetworkClient,
        out: java.io.OutputStream,
        onProgress: (percent: Int) -> Unit,
    ) {
        val currentContext = coroutineContext
        client.openStream(url) { totalBytes, input ->
            val buf = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReported = -1
            var syntheticPct = 0
            while (true) {
                currentContext.ensureActive()
                val read = input.read(buf)
                if (read < 0) break
                if (read == 0) continue
                out.write(buf, 0, read)
                downloaded += read
                val pct = if (totalBytes > 0L) {
                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                } else {
                    syntheticPct = (syntheticPct + 4).coerceAtMost(95)
                    syntheticPct
                }
                if (pct != lastReported) {
                    lastReported = pct
                    onProgress(pct)
                }
            }
            out.flush()
            onProgress(100)
        }
    }

    private fun inferImageExt(url: String): String {
        val lower = url.substringBefore('?').lowercase()
        return when {
            lower.endsWith(".webp") -> "webp"
            lower.endsWith(".png") -> "png"
            else -> "jpg"
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifEmpty { "EmoKeys_TikTok" }

    companion object {
        const val GALLERY_SUBFOLDER = "EmoKeys TikTok"
    }
}

class TikTokMediaRepository(
    private val client: TikTokNetworkClient = HttpTikTokNetworkClient(),
    private val saver: TikTokGallerySaver = MediaStoreTikTokGallerySaver(),
) {

    suspend fun resolveQuickMetadata(rawUrl: String): TikTokResolvedMedia? = withContext(Dispatchers.IO) {
        val extracted = TikTokLinkDetector.extractUrl(rawUrl) ?: return@withContext null
        val expanded = runCatching { client.resolveRedirect(extracted) }.getOrDefault(extracted)
        val canonical = TikTokLinkDetector.normalizeUrl(expanded)
        val fallback = TikTokLinkDetector.extractFallbackTitle(canonical)
        val inferredKind = TikTokLinkDetector.inferKind(canonical)

        // First try lightweight oEmbed for instant short title + author
        val oembedUrl = "https://www.tiktok.com/oembed?url=${encodeParam(canonical)}"
        val oembedBody = client.httpGetText(oembedUrl)
        val oembedParsed = parseOEmbedJson(oembedBody, canonical, extracted, inferredKind)
        if (oembedParsed != null) return@withContext oembedParsed

        // Fallback to full tikwm API lookup if oEmbed returned nothing (works well for short links/photos)
        val full = resolveDownloadableMedia(canonical)
        if (full != null) return@withContext full

        TikTokResolvedMedia(
            canonicalUrl = canonical,
            rawUrl = extracted,
            shortTitle = fallback,
            authorHandle = TikTokLinkDetector.extractAuthorHandle(canonical),
            kind = inferredKind,
        )
    }

    suspend fun resolveDownloadableMedia(rawUrl: String): TikTokResolvedMedia? = withContext(Dispatchers.IO) {
        val extracted = TikTokLinkDetector.extractUrl(rawUrl) ?: return@withContext null
        val expanded = runCatching { client.resolveRedirect(extracted) }.getOrDefault(extracted)
        val canonical = TikTokLinkDetector.normalizeUrl(expanded)
        val apiUrl = "https://www.tikwm.com/api/?url=${encodeParam(canonical)}&hd=1"
        val jsonText = client.httpGetText(apiUrl) ?: return@withContext null
        parseTikWmJson(jsonText, canonical, extracted)
    }

    suspend fun downloadToGallery(
        context: Context,
        media: TikTokResolvedMedia,
        onProgress: (percent: Int, currentItem: Int, totalItems: Int) -> Unit,
    ): TikTokSaveResult = withContext(Dispatchers.IO) {
        val idPart = TikTokLinkDetector.extractVideoId(media.canonicalUrl)
            ?: (System.currentTimeMillis() / 1000L).toString()
        val baseName = "EmoKeys_TikTok_$idPart"

        if (media.photoUrls.isNotEmpty()) {
            val firstUri = saver.savePhotos(
                context = context,
                fileBaseName = baseName,
                photoUrls = media.photoUrls,
                client = client,
            ) { pct, idx, total ->
                onProgress(pct, idx, total)
            }
            return@withContext TikTokSaveResult(
                primaryUriString = firstUri,
                mediaCount = media.photoUrls.size,
                isVideo = false,
            )
        }

        val candidates = listOfNotNull(media.hdVideoUrl, media.fallbackVideoUrl)
            .distinct()
            .filter { it.startsWith("http", ignoreCase = true) }
        if (candidates.isEmpty()) {
            throw IllegalStateException("No downloadable HD stream returned")
        }

        var lastError: Throwable? = null
        for (candidate in candidates) {
            coroutineContext.ensureActive()
            try {
                val uriStr = saver.saveVideo(
                    context = context,
                    fileBaseName = baseName,
                    videoUrl = candidate,
                    client = client,
                ) { pct ->
                    onProgress(pct, 1, 1)
                }
                return@withContext TikTokSaveResult(
                    primaryUriString = uriStr,
                    mediaCount = 1,
                    isVideo = true,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("Download failed")
    }

    internal fun parseOEmbedJson(
        jsonText: String?,
        canonicalUrl: String,
        rawUrl: String,
        kind: TikTokMediaKind,
    ): TikTokResolvedMedia? {
        if (jsonText.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(jsonText)
            val title = root.optString("title").trim()
            val handleRaw = root.optString("author_unique_id").trim()
            val authorName = root.optString("author_name").trim()
            val handle = when {
                handleRaw.isNotBlank() -> if (handleRaw.startsWith("@")) handleRaw else "@$handleRaw"
                else -> TikTokLinkDetector.extractAuthorHandle(canonicalUrl)
            }
            val fallback = when {
                handle != null -> handle
                authorName.isNotBlank() -> authorName
                else -> TikTokLinkDetector.extractFallbackTitle(canonicalUrl)
            }
            val shortTitle = TikTokLinkDetector.shortenTitle(title, fallback)
            if (shortTitle.isBlank()) return null
            TikTokResolvedMedia(
                canonicalUrl = canonicalUrl,
                rawUrl = rawUrl,
                shortTitle = shortTitle,
                authorHandle = handle,
                kind = kind,
            )
        }.getOrNull()
    }

    internal fun parseTikWmJson(
        jsonText: String?,
        canonicalUrl: String,
        rawUrl: String,
    ): TikTokResolvedMedia? {
        if (jsonText.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(jsonText)
            if (root.optInt("code", -1) != 0) return null
            val data = root.optJSONObject("data") ?: return null
            val rawTitle = data.optString("title").trim()
            val authorObj = data.optJSONObject("author")
            val uniqueId = authorObj?.optString("unique_id")?.trim().orEmpty()
            val nickname = authorObj?.optString("nickname")?.trim().orEmpty()
            val handle = when {
                uniqueId.isNotBlank() -> if (uniqueId.startsWith("@")) uniqueId else "@$uniqueId"
                else -> TikTokLinkDetector.extractAuthorHandle(canonicalUrl)
            }

            val imagesArr = data.optJSONArray("images")
            val photos = ArrayList<String>()
            if (imagesArr != null) {
                for (i in 0 until imagesArr.length()) {
                    val item = absolutizeTikWmUrl(imagesArr.optString(i))
                    if (item.isNotBlank()) photos.add(item)
                }
            }

            val hdPlay = absolutizeTikWmUrl(data.optString("hdplay"))
                .ifBlank { null }
            val stdPlay = absolutizeTikWmUrl(data.optString("play"))
                .ifBlank { null }

            val kind = when {
                photos.isNotEmpty() -> TikTokMediaKind.PHOTO_SLIDESHOW
                hdPlay != null || stdPlay != null -> TikTokMediaKind.VIDEO
                else -> TikTokLinkDetector.inferKind(canonicalUrl)
            }
            val fallback = when {
                handle != null -> handle
                nickname.isNotBlank() -> nickname
                else -> TikTokLinkDetector.extractFallbackTitle(canonicalUrl)
            }
            TikTokResolvedMedia(
                canonicalUrl = canonicalUrl,
                rawUrl = rawUrl,
                shortTitle = TikTokLinkDetector.shortenTitle(rawTitle, fallback),
                authorHandle = handle,
                kind = kind,
                hdVideoUrl = hdPlay,
                fallbackVideoUrl = stdPlay,
                photoUrls = photos,
            )
        }.getOrNull()
    }

    private fun absolutizeTikWmUrl(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return ""
        return when {
            t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true) -> t
            t.startsWith("//") -> "https:$t"
            t.startsWith("/") -> "https://www.tikwm.com$t"
            else -> t
        }
    }

    private fun encodeParam(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8") }.getOrDefault(value)
}
