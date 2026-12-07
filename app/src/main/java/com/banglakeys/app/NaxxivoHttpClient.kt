package com.banglakeys.app

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Shared redirect-safe HTTPS client for `naxxivo.online` assets (Vercel CDN).
 * Handles HTTP 301/302/303/307/308 redirects (which Android's default `HttpURLConnection`
 * often drops across `307`/`308` or apex<->www hops) plus transparent `www.naxxivo.online` <-> `naxxivo.online` fallback.
 */
object NaxxivoHttpClient {

    private const val CONNECT_TIMEOUT_MS = 6_500
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT = "EmoKeysAndroid/3.5"

    data class TextResponse(
        val code: Int,
        val body: String,
        val etag: String = "",
        val finalUrl: String = "",
        val error: String? = null,
    )

    data class FileDownloadResult(
        val success: Boolean,
        val bytesWritten: Long = 0L,
        val error: String? = null,
    )

    internal fun resolveRedirectUrl(currentUrl: String, locationHeader: String?): String? {
        val loc = locationHeader?.trim().orEmpty()
        if (loc.isBlank()) return null
        return runCatching {
            val resolved = URL(URL(currentUrl), loc).toString()
            when {
                resolved.startsWith("https://", ignoreCase = true) -> resolved
                resolved.startsWith("http://", ignoreCase = true) -> "https://" + resolved.substring(7)
                else -> null
            }
        }.getOrNull()
    }

    internal fun buildCandidateUrls(primaryUrl: String): List<String> {
        val clean = when {
            primaryUrl.startsWith("https://", ignoreCase = true) -> primaryUrl
            primaryUrl.startsWith("http://", ignoreCase = true) -> "https://" + primaryUrl.substring(7)
            else -> return emptyList()
        }
        val list = ArrayList<String>(2)
        list += clean
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return list
        val host = parsed.host
        val altHost = when {
            host.equals("www.naxxivo.online", ignoreCase = true) -> "naxxivo.online"
            host.equals("naxxivo.online", ignoreCase = true) -> "www.naxxivo.online"
            else -> null
        }
        if (altHost != null) {
            val altUrl = clean.replaceFirst("://$host", "://$altHost", ignoreCase = true)
            if (altUrl != clean) list += altUrl
        }
        return list
    }

    fun getText(
        url: String,
        accept: String = "application/json",
        ifNoneMatch: String = "",
        maxChars: Int = 350_000,
    ): TextResponse {
        val candidates = buildCandidateUrls(url)
        if (candidates.isEmpty()) {
            return TextResponse(code = -1, body = "", error = "Invalid HTTPS URL")
        }

        var lastResp: TextResponse? = null
        for (candidate in candidates) {
            val resp = executeTextRequest(
                startUrl = candidate,
                accept = accept,
                ifNoneMatch = ifNoneMatch,
                maxChars = maxChars,
            )
            if (resp.code == HttpURLConnection.HTTP_NOT_MODIFIED || (resp.code in 200..299 && resp.body.isNotBlank())) {
                return resp
            }
            lastResp = resp
        }
        return lastResp ?: TextResponse(code = -1, body = "", error = "Network request failed")
    }

    fun getBytes(
        url: String,
        accept: String = "image/webp,image/png,image/*,*/*",
        maxBytes: Int = 6 * 1024 * 1024,
    ): ByteArray? {
        val candidates = buildCandidateUrls(url)
        for (candidate in candidates) {
            val bytes = executeBytesRequest(candidate, accept, maxBytes)
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return null
    }

    fun downloadToFile(
        url: String,
        destFile: File,
        maxBytes: Long = 35L * 1024L * 1024L,
        onProgress: ((percent: Int) -> Unit)? = null,
    ): FileDownloadResult {
        val candidates = buildCandidateUrls(url)
        if (candidates.isEmpty()) {
            return FileDownloadResult(success = false, error = "Invalid download URL")
        }
        var lastError = "Download failed"
        for (candidate in candidates) {
            val res = executeFileDownload(candidate, destFile, maxBytes, onProgress)
            if (res.success) return res
            if (!res.error.isNullOrBlank()) lastError = res.error
        }
        return FileDownloadResult(success = false, error = lastError)
    }

    private fun openFollowedConnection(
        startUrl: String,
        accept: String,
        ifNoneMatch: String = "",
        readTimeoutMs: Int = READ_TIMEOUT_MS,
    ): HttpURLConnection {
        var currentUrl = startUrl
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", USER_AGENT)
                if (ifNoneMatch.isNotBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = resolveRedirectUrl(currentUrl, conn.getHeaderField("Location"))
                runCatching { conn.disconnect() }
                if (next == null) {
                    throw java.io.IOException("Invalid redirect target ($code)")
                }
                currentUrl = next
                continue
            }
            return conn
        }
        throw java.io.IOException("Too many redirects")
    }

    private fun executeTextRequest(
        startUrl: String,
        accept: String,
        ifNoneMatch: String,
        maxChars: Int,
    ): TextResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = openFollowedConnection(startUrl, accept, ifNoneMatch)
            val code = conn.responseCode
            val etag = conn.getHeaderField("ETag").orEmpty()
            val finalUrl = conn.url?.toString().orEmpty().ifBlank { startUrl }
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return TextResponse(code = code, body = "", etag = etag, finalUrl = finalUrl)
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(4096)
                val sb = StringBuilder()
                while (sb.length < maxChars) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                sb.toString()
            }.orEmpty()
            TextResponse(
                code = code,
                body = body,
                etag = etag,
                finalUrl = finalUrl,
                error = if (code !in 200..299) "HTTP $code" else null,
            )
        } catch (t: Throwable) {
            TextResponse(code = -1, body = "", error = t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun executeBytesRequest(
        startUrl: String,
        accept: String,
        maxBytes: Int,
    ): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openFollowedConnection(startUrl, accept)
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (total < maxBytes) {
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

    private fun executeFileDownload(
        startUrl: String,
        destFile: File,
        maxBytes: Long,
        onProgress: ((percent: Int) -> Unit)?,
    ): FileDownloadResult {
        var conn: HttpURLConnection? = null
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        return try {
            destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            conn = openFollowedConnection(
                startUrl = startUrl,
                accept = "video/mp4,video/*,*/*",
                readTimeoutMs = 20_000,
            )
            val code = conn.responseCode
            if (code !in 200..299) {
                return FileDownloadResult(success = false, error = "HTTP $code")
            }
            val totalExpected = conn.contentLengthLong
            var totalRead = 0L
            var lastReportedPct = -1
            onProgress?.invoke(0)

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { fos ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalRead += read
                        if (totalRead > maxBytes) {
                            throw java.io.IOException("Video exceeds ${maxBytes / (1024 * 1024)} MB limit")
                        }
                        fos.write(buf, 0, read)
                        if (totalExpected > 0L && onProgress != null) {
                            val pct = ((totalRead * 100L) / totalExpected).toInt().coerceIn(0, 99)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    fos.flush()
                }
            }
            if (totalRead < 128L) {
                runCatching { partFile.delete() }
                return FileDownloadResult(success = false, error = "Empty video response")
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            onProgress?.invoke(100)
            FileDownloadResult(success = true, bytesWritten = totalRead)
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            FileDownloadResult(success = false, error = t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
