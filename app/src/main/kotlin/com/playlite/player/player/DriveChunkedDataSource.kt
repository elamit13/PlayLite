package com.playlite.player.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.playlite.player.data.DriveLinkResolver
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Custom Media3 DataSource engineered specifically for Google Drive streaming.
 *
 * Why this solves ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED & ERROR_CODE_READ_POSITION_OUT_OF_RANGE:
 * - Google Drive aggressively returns a 2,040-byte HTML "Quota exceeded" page when ExoPlayer
 *   sends open-ended HTTP requests (no Range header or `Range: bytes=0-`).
 * - Bounded closed-range requests (`Range: bytes=START-END` of 512 KB / 256 KB) consistently
 *   return HTTP 206 Partial Content with real binary MP4/MKV/FLAC bytes even for 2GB-8GB files.
 * - Any transient HTML response on an edge node is NEVER passed to ExoPlayer; instead this
 *   DataSource refreshes the Drive uuid/cookies and retries transparently (dropping chunk size
 *   to 256 KB if needed), while exposing the full file length for instant seeking.
 */
@OptIn(UnstableApi::class)
class DriveChunkedDataSource : BaseDataSource(/* isNetwork = */ true) {

    enum class DriveFailureReason {
        NONE,
        QUOTA_EXCEEDED,
        PRIVATE_FILE,
        HTML_BLOCKED
    }

    companion object {
        private const val PRIMARY_CHUNK_BYTES = 512L * 1024L   // 512 KB optimal chunk
        private const val FALLBACK_CHUNK_BYTES = 256L * 1024L  // 256 KB fallback chunk
        private const val MICRO_CHUNK_BYTES = 64L * 1024L      // 64 KB ultra-safe fallback chunk
        private const val MAX_CHUNK_RETRIES = 4
        private const val SESSION_TTL_MS = 10L * 60L * 1000L   // 10 min

        private data class DriveSession(
            val downloadUrl: String,
            val cookieHeader: String?,
            val totalLength: Long,
            val createdAtMs: Long = System.currentTimeMillis()
        )

        private val sessionCache = ConcurrentHashMap<String, DriveSession>()
        private val failureReasons = ConcurrentHashMap<String, DriveFailureReason>()

        fun invalidate(fileId: String) {
            sessionCache.remove(fileId)
            failureReasons.remove(fileId)
        }

        fun getLastFailure(fileId: String): DriveFailureReason {
            return failureReasons[fileId] ?: DriveFailureReason.NONE
        }

        fun clearLastFailure(fileId: String) {
            failureReasons.remove(fileId)
        }
    }

    private var activeUri: Uri? = null
    private var fileId: String = ""
    private var downloadUrl: String = ""
    private var cookieHeader: String? = null
    private var totalLength: Long = C.LENGTH_UNSET.toLong()

    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var chunkBytesRemaining: Long = 0L

    private var activeConnection: HttpURLConnection? = null
    private var activeStream: InputStream? = null
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val rawUrl = dataSpec.uri.toString()
        val extractedId = DriveLinkResolver.extractDriveFileIdFromStreamUrl(rawUrl)
            ?: throw IOException("Enlace de Google Drive no reconocido.")

        transferInitializing(dataSpec)
        activeUri = dataSpec.uri
        fileId = extractedId
        currentPosition = dataSpec.position.coerceAtLeast(0L)

        // Reuse cached session metadata (uuid URL, cookies, exact totalLength) when fresh
        val cached = sessionCache[extractedId]?.takeIf {
            System.currentTimeMillis() - it.createdAtMs < SESSION_TTL_MS
        }
        if (cached != null) {
            downloadUrl = cached.downloadUrl
            cookieHeader = cached.cookieHeader
            totalLength = cached.totalLength
        } else {
            downloadUrl = DriveLinkResolver.buildDirectDownloadUrl(extractedId)
            cookieHeader = null
            totalLength = C.LENGTH_UNSET.toLong()
        }

        // If caller seeks at or beyond known EOF, signal empty cleanly without triggering HTTP 416
        if (totalLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalLength) {
            bytesRemaining = 0L
            chunkBytesRemaining = 0L
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        // Open the first bounded chunk right now so we learn exact totalLength from Content-Range
        openNextChunk(requestedRemaining = dataSpec.length)

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> {
                if (totalLength != C.LENGTH_UNSET.toLong()) {
                    dataSpec.length.coerceAtMost((totalLength - currentPosition).coerceAtLeast(0L))
                } else {
                    dataSpec.length
                }
            }
            totalLength != C.LENGTH_UNSET.toLong() -> (totalLength - currentPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        if (totalLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalLength) {
            return C.RESULT_END_OF_INPUT
        }

        if (activeStream == null || chunkBytesRemaining <= 0L) {
            closeCurrentChunk()
            openNextChunk(requestedRemaining = bytesRemaining)
            if (activeStream == null || chunkBytesRemaining <= 0L) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val maxToRead = buildList {
            add(length.toLong())
            if (chunkBytesRemaining > 0L) add(chunkBytesRemaining)
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) add(bytesRemaining)
        }.min().toInt().coerceAtLeast(1)

        val stream = activeStream ?: return C.RESULT_END_OF_INPUT
        val read = try {
            stream.read(buffer, offset, maxToRead)
        } catch (e: IOException) {
            // Transient socket drop mid-chunk: reopen transparently from exact currentPosition
            closeCurrentChunk()
            openNextChunk(requestedRemaining = bytesRemaining)
            activeStream?.read(buffer, offset, maxToRead) ?: throw e
        }

        if (read == -1) {
            closeCurrentChunk()
            if (totalLength != C.LENGTH_UNSET.toLong() && currentPosition < totalLength) {
                // Reopen seamlessly from exact currentPosition (bounded, non-recursive)
                openNextChunk(requestedRemaining = bytesRemaining)
                val retryStream = activeStream ?: return C.RESULT_END_OF_INPUT
                val retryMax = buildList {
                    add(length.toLong())
                    if (chunkBytesRemaining > 0L) add(chunkBytesRemaining)
                    if (bytesRemaining != C.LENGTH_UNSET.toLong()) add(bytesRemaining)
                }.min().toInt().coerceAtLeast(1)
                val secondRead = retryStream.read(buffer, offset, retryMax)
                if (secondRead <= 0) return C.RESULT_END_OF_INPUT
                currentPosition += secondRead
                chunkBytesRemaining = (chunkBytesRemaining - secondRead).coerceAtLeast(0L)
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                    bytesRemaining = (bytesRemaining - secondRead).coerceAtLeast(0L)
                }
                bytesTransferred(secondRead)
                return secondRead
            }
            return C.RESULT_END_OF_INPUT
        }

        currentPosition += read
        chunkBytesRemaining = (chunkBytesRemaining - read).coerceAtLeast(0L)
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = (bytesRemaining - read).coerceAtLeast(0L)
        }
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        closeCurrentChunk()
        activeUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun openNextChunk(requestedRemaining: Long) {
        closeCurrentChunk()
        if (totalLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalLength) {
            chunkBytesRemaining = 0L
            return
        }

        var lastError = "No se pudo obtener el flujo de video de Google Drive."
        val cookieJar = parseCookieHeader(cookieHeader)
        var quotaHits = 0
        var lastReason = DriveFailureReason.NONE
        failureReasons.remove(fileId)

        for (attempt in 0 until MAX_CHUNK_RETRIES) {
            val baseChunkSize = when {
                quotaHits > 0 -> MICRO_CHUNK_BYTES
                attempt == 0 -> PRIMARY_CHUNK_BYTES
                attempt == 1 -> FALLBACK_CHUNK_BYTES
                else -> MICRO_CHUNK_BYTES
            }
            val desiredChunk = if (requestedRemaining != C.LENGTH_UNSET.toLong() && requestedRemaining > 0L) {
                minOf(baseChunkSize, requestedRemaining)
            } else {
                baseChunkSize
            }

            val endByte = if (totalLength != C.LENGTH_UNSET.toLong()) {
                minOf(currentPosition + desiredChunk - 1L, totalLength - 1L)
            } else {
                currentPosition + desiredChunk - 1L
            }

            if (endByte < currentPosition) {
                chunkBytesRemaining = 0L
                return
            }

            // Refresh uuid token from Drive confirmation page on retry 1 if quota/HTML occurred
            if (attempt == 1) {
                refreshUuidSession(cookieJar)
            }

            val targetUrl = downloadUrl.ifBlank { DriveLinkResolver.buildDirectDownloadUrl(fileId) }
            val result = try {
                executeBoundedRangeRequest(targetUrl, currentPosition, endByte, cookieJar)
            } catch (e: IOException) {
                lastError = "Error de conexión con Google Drive: ${e.message ?: "tiempo agotado"}"
                null
            }

            when (result) {
                null -> {
                    // Network timeout/reset: fall through to brief backoff and retry
                }
                is ChunkResult.Success -> {
                    failureReasons.remove(fileId)
                    activeConnection = result.connection
                    activeStream = BufferedInputStream(result.stream, 32 * 1024)
                    chunkBytesRemaining = result.chunkLength
                    if (result.totalLength > 0L) {
                        totalLength = result.totalLength
                    }
                    cookieHeader = formatCookieHeader(cookieJar)
                    sessionCache[fileId] = DriveSession(
                        downloadUrl = downloadUrl,
                        cookieHeader = cookieHeader,
                        totalLength = totalLength
                    )
                    return
                }

                is ChunkResult.HtmlIntercept -> {
                    if (result.isPrivate) {
                        failureReasons[fileId] = DriveFailureReason.PRIVATE_FILE
                        throw IOException("Archivo privado en Google Drive. Compártelo como \"Cualquier persona con el enlace\".")
                    }
                    // If Google gave us a fresh virus-scan uuid form, switch to it and retry right away
                    result.confirmedUrl?.let { freshUrl ->
                        downloadUrl = freshUrl
                        cookieHeader = formatCookieHeader(cookieJar)
                        continue
                    }
                    if (result.isQuota) {
                        quotaHits++
                        lastReason = DriveFailureReason.QUOTA_EXCEEDED
                        lastError = "Google Drive limitó la descarga directa (cuota excedida). Abriendo Reproductor Drive..."
                        // After 2 consecutive quota hits (512KB + 64KB with fresh uuid), fail fast so
                        // PlaybackManager seamlessly switches to Google's official streaming player!
                        if (quotaHits >= 2) {
                            failureReasons[fileId] = DriveFailureReason.QUOTA_EXCEEDED
                            throw IOException(lastError)
                        }
                    } else {
                        lastReason = DriveFailureReason.HTML_BLOCKED
                        lastError = "Google Drive devolvió HTML en lugar de video (HTTP ${result.httpCode})."
                    }
                }

                is ChunkResult.HttpFailure -> {
                    if (result.httpCode == 401 || result.httpCode == 403) {
                        failureReasons[fileId] = DriveFailureReason.PRIVATE_FILE
                        throw IOException("Archivo privado en Google Drive. Compártelo como \"Cualquier persona con el enlace\".")
                    }
                    if (result.httpCode == 416 && result.totalLength > 0L) {
                        totalLength = result.totalLength
                        if (currentPosition >= totalLength) {
                            chunkBytesRemaining = 0L
                            return
                        }
                        // Retry immediately with clamped endByte
                        continue
                    }
                    lastError = "Error HTTP ${result.httpCode} al leer desde Google Drive."
                }
            }

            // Brief backoff before retrying next edge node / smaller chunk
            try {
                Thread.sleep(140L * (attempt + 1))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }

        if (lastReason != DriveFailureReason.NONE) {
            failureReasons[fileId] = lastReason
        }
        throw IOException(lastError)
    }

    private sealed class ChunkResult {
        data class Success(
            val connection: HttpURLConnection,
            val stream: InputStream,
            val chunkLength: Long,
            val totalLength: Long
        ) : ChunkResult()

        data class HtmlIntercept(
            val httpCode: Int,
            val isPrivate: Boolean,
            val isQuota: Boolean,
            val confirmedUrl: String?
        ) : ChunkResult()

        data class HttpFailure(val httpCode: Int, val totalLength: Long = -1L) : ChunkResult()
    }

    private fun executeBoundedRangeRequest(
        startUrl: String,
        rangeStart: Long,
        rangeEnd: Long,
        cookieJar: MutableMap<String, String>
    ): ChunkResult {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects < 8) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", DriveLinkResolver.USER_AGENT)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Range", "bytes=$rangeStart-$rangeEnd")
                formatCookieHeader(cookieJar)?.let { setRequestProperty("Cookie", it) }
            }

            val code = conn.responseCode
            collectCookies(conn, cookieJar)

            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (!loc.isNullOrBlank()) {
                    val next = URL(URL(currentUrl), loc).toString()
                    if (!DriveLinkResolver.isSafeExternalHttpsUrl(next)) {
                        return ChunkResult.HttpFailure(403)
                    }
                    currentUrl = next
                    redirects++
                    continue
                }
                return ChunkResult.HttpFailure(code)
            }

            if (code == 416) {
                val crTotal = parseTotalFromContentRange(conn.getHeaderField("Content-Range"))
                conn.disconnect()
                return ChunkResult.HttpFailure(416, crTotal)
            }

            val contentType = conn.contentType.orEmpty().substringBefore(';').trim()
            val isHtml = contentType.startsWith("text/html", ignoreCase = true) ||
                contentType.startsWith("text/plain", ignoreCase = true)

            if ((code == 206 || code == 200) && !isHtml) {
                val crHeader = conn.getHeaderField("Content-Range")
                val parsedTotal = parseTotalFromContentRange(crHeader)
                val cl = conn.contentLengthLong
                val chunkLen = when {
                    cl > 0L -> cl
                    else -> (rangeEnd - rangeStart + 1L)
                }
                val finalTotal = when {
                    parsedTotal > 0L -> parsedTotal
                    code == 200 && cl > 0L -> cl
                    else -> C.LENGTH_UNSET.toLong()
                }
                return ChunkResult.Success(
                    connection = conn,
                    stream = conn.inputStream,
                    chunkLength = chunkLen,
                    totalLength = finalTotal
                )
            }

            if (isHtml) {
                val html = try {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(256 * 1024) }.orEmpty()
                } finally {
                    conn.disconnect()
                }
                val isPrivate = html.contains("accounts.google.com/ServiceLogin", ignoreCase = true) ||
                    html.contains("You need access", ignoreCase = true) ||
                    html.contains("Necesitas acceso", ignoreCase = true)
                val isQuota = html.contains("too many users", ignoreCase = true) ||
                    html.contains("Quota exceeded", ignoreCase = true) ||
                    html.contains("demasiados usuarios", ignoreCase = true)
                val confirmed = DriveLinkResolver.extractConfirmedDownloadUrlFromHtml(fileId, html)
                return ChunkResult.HtmlIntercept(code, isPrivate, isQuota, confirmed)
            }

            conn.disconnect()
            return ChunkResult.HttpFailure(code)
        }

        return ChunkResult.HttpFailure(0)
    }

    /**
     * Fetches the non-confirm Drive URL to obtain a fresh virus-scan warning `uuid` + session cookies.
     */
    private fun refreshUuidSession(cookieJar: MutableMap<String, String>) {
        val probeUrl = "https://drive.usercontent.google.com/download?id=$fileId&export=download"
        try {
            val conn = (URL(probeUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", DriveLinkResolver.USER_AGENT)
                setRequestProperty("Range", "bytes=0-1")
            }
            try {
                collectCookies(conn, cookieJar)
                val ct = conn.contentType.orEmpty()
                if (ct.contains("text/html", ignoreCase = true)) {
                    // Re-fetch full HTML without Range to grab the fresh uuid form
                    conn.disconnect()
                    val conn2 = (URL(probeUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8_000
                        readTimeout = 8_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", DriveLinkResolver.USER_AGENT)
                        formatCookieHeader(cookieJar)?.let { setRequestProperty("Cookie", it) }
                    }
                    try {
                        collectCookies(conn2, cookieJar)
                        val html = conn2.inputStream?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText().take(256 * 1024)
                        }.orEmpty()
                        DriveLinkResolver.extractConfirmedDownloadUrlFromHtml(fileId, html)?.let { fresh ->
                            downloadUrl = fresh
                        }
                    } finally {
                        conn2.disconnect()
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    private fun parseTotalFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        return header.substringAfterLast('/', "").trim().toLongOrNull() ?: -1L
    }

    private fun collectCookies(conn: HttpURLConnection, jar: MutableMap<String, String>) {
        val headers = conn.headerFields ?: return
        for ((key, values) in headers) {
            if (key != null && key.equals("Set-Cookie", ignoreCase = true) && values != null) {
                for (raw in values) {
                    val pair = raw.substringBefore(';').trim()
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        jar[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                    }
                }
            }
        }
    }

    private fun parseCookieHeader(header: String?): MutableMap<String, String> {
        val map = linkedMapOf<String, String>()
        if (header.isNullOrBlank()) return map
        header.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                map[part.substring(0, eq).trim()] = part.substring(eq + 1).trim()
            }
        }
        return map
    }

    private fun formatCookieHeader(jar: Map<String, String>): String? {
        if (jar.isEmpty()) return null
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun closeCurrentChunk() {
        try {
            activeStream?.close()
        } catch (_: Exception) {
        }
        try {
            activeConnection?.disconnect()
        } catch (_: Exception) {
        }
        activeStream = null
        activeConnection = null
    }
}

/**
 * Router DataSource.Factory: routes Google Drive URLs to [DriveChunkedDataSource]
 * and delegates all local files (`content://`, `file://`) and non-Drive HTTP streams
 * straight to Media3's standard [DefaultDataSource] with zero overhead.
 */
@OptIn(UnstableApi::class)
class SmartMediaDataSourceFactory(
    private val defaultFactory: DataSource.Factory
) : DataSource.Factory {

    override fun createDataSource(): DataSource {
        return RoutingDataSource(defaultFactory.createDataSource())
    }

    private class RoutingDataSource(
        private val fallback: DataSource
    ) : DataSource {
        private var driveSource: DriveChunkedDataSource? = null
        private var active: DataSource = fallback
        private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            listeners.add(transferListener)
            fallback.addTransferListener(transferListener)
            driveSource?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val isDrive = DriveLinkResolver.extractDriveFileIdFromStreamUrl(dataSpec.uri.toString()) != null
            active = if (isDrive) {
                (driveSource ?: DriveChunkedDataSource().also { ds ->
                    listeners.forEach { ds.addTransferListener(it) }
                    driveSource = ds
                })
            } else {
                fallback
            }
            return active.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active.read(buffer, offset, length)
        }

        override fun getUri(): Uri? = active.uri

        override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

        override fun close() {
            active.close()
        }
    }
}
