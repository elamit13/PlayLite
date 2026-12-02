package com.playlite.player.data

import android.net.Uri
import com.playlite.player.model.FormatUtils
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class SavedDriveLink(
    val id: String,
    val name: String,
    val url: String,
    val isFolder: Boolean
)

data class DriveSubfolder(
    val id: String,
    val name: String,
    val url: String
)

data class ResolvedStream(
    val url: String,
    val cookieHeader: String?,
    val contentType: String?,
    val fileName: String?,
    val sizeBytes: Long,
    val resolvedAtMs: Long = System.currentTimeMillis()
)

data class SyncedDriveCache(
    val linkId: String,
    val name: String,
    val sourceUrl: String,
    val isFolder: Boolean,
    val subfolders: List<DriveSubfolder> = emptyList(),
    val items: List<LocalMedia> = emptyList(),
    val lastSyncedMs: Long = System.currentTimeMillis()
)

sealed class DriveResolveResult {
    data class SingleMedia(val item: LocalMedia, val savedLink: SavedDriveLink) : DriveResolveResult()
    data class FolderContent(
        val folderId: String,
        val folderName: String,
        val sourceUrl: String,
        val subfolders: List<DriveSubfolder>,
        val items: List<LocalMedia>,
        val savedLink: SavedDriveLink
    ) : DriveResolveResult()
    data class Error(val message: String) : DriveResolveResult()
}

/**
 * Fast, hardened, zero-dependency Google Drive & online media link resolver.
 *
 * Key fixes & security hardening:
 * - Reads full HTML responses safely in a bounded loop (up to 512 KB) instead of a single TCP read()
 * - Attribute-order-agnostic <input> parser for Google Drive's >100MB virus-warning confirmation form (uuid/confirm/at)
 * - Keeps stable confirmed download URLs (not ephemeral single-use googleusercontent URLs) so ExoPlayer seeking works
 * - Supports Dropbox (?dl=1), direct HTTPS videos/audios, HLS (.m3u8), and DASH (.mpd)
 * - Blocks unsafe schemes & local/SSRF targets (localhost, 127.x, 169.254.x, 10.x, 192.168.x)
 */
object DriveLinkResolver {

    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    private const val STREAM_CACHE_TTL_MS = 10 * 60 * 1000L // 10 min
    private const val MAX_HTML_BYTES = 512 * 1024 // 512 KB cap prevents OOM on malicious URLs
    private val resolvedStreamCache = ConcurrentHashMap<String, ResolvedStream>()

    private val FOLDER_ID_REGEX = Regex(
        """drive\.google\.com/(?:drive/(?:u/\d+/)?(?:mobile/)?folders/|folderview\?(?:[^#]*&)?id=)([a-zA-Z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val FILE_ID_PATH_REGEX = Regex(
        """drive\.google\.com/(?:file/d/|drive/(?:u/\d+/)?file/d/)([a-zA-Z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val QUERY_ID_REGEX = Regex(
        """[?&]id=([a-zA-Z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val TITLE_TAG_REGEX = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ENTRY_TITLE_REGEX = Regex(
        """class="flip-entry-title"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val ENTRY_HREF_REGEX = Regex("""href="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val CONTENT_DISP_UTF8 = Regex("""filename\*\s*=\s*UTF-8''([^;\r\n]+)""", RegexOption.IGNORE_CASE)
    private val CONTENT_DISP_PLAIN = Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
    private val FORM_TAG_REGEX = Regex("""<form[^>]*download-form[^>]*>""", RegexOption.IGNORE_CASE)
    private val ACTION_ATTR_REGEX = Regex("""action\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val INPUT_TAG_REGEX = Regex("""<input\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val NAME_ATTR_REGEX = Regex("""\bname\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val VALUE_ATTR_REGEX = Regex("""\bvalue\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val TYPE_ATTR_REGEX = Regex("""\btype\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val CONFIRM_HREF_REGEX = Regex("""href=["']([^"']*confirm=[^"']+)["']""", RegexOption.IGNORE_CASE)

    private val VIDEO_EXTS = setOf(
        "mp4", "mkv", "avi", "webm", "mov", "flv", "wmv", "3gp", "m4v", "ts", "mts", "mpg", "mpeg", "ogv", "m3u8", "mpd"
    )
    private val AUDIO_EXTS = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "ac3", "eac3", "dts", "alac", "amr", "aiff", "mka"
    )

    enum class LinkType { DRIVE_FOLDER, DRIVE_FILE, DIRECT_URL, INVALID }

    data class ParsedLink(val type: LinkType, val id: String, val normalizedUrl: String)

    fun isSafeExternalHttpsUrl(rawUrl: String): Boolean {
        val parsed = try {
            URL(rawUrl)
        } catch (_: Exception) {
            return false
        }
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.lowercase(Locale.ROOT)
        if (host.isBlank()) return false
        // Block loopback / link-local / private network SSRF targets
        if (host == "localhost" ||
            host == "::1" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("169.254.") ||
            host.startsWith("192.168.") ||
            host.endsWith(".local")
        ) {
            return false
        }
        if (host.startsWith("172.")) {
            val secondOctet = host.split('.').getOrNull(1)?.toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return false
        }
        return true
    }

    fun parseLink(rawInput: String): ParsedLink {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParsedLink(LinkType.INVALID, "", "")

        FOLDER_ID_REGEX.find(trimmed)?.let { m ->
            val id = m.groupValues[1]
            return ParsedLink(
                type = LinkType.DRIVE_FOLDER,
                id = id,
                normalizedUrl = "https://drive.google.com/drive/folders/$id"
            )
        }

        FILE_ID_PATH_REGEX.find(trimmed)?.let { m ->
            val id = m.groupValues[1]
            return ParsedLink(
                type = LinkType.DRIVE_FILE,
                id = id,
                normalizedUrl = "https://drive.google.com/file/d/$id/view"
            )
        }

        if (trimmed.contains("drive.google.com", ignoreCase = true) ||
            trimmed.contains("drive.usercontent.google.com", ignoreCase = true)
        ) {
            QUERY_ID_REGEX.find(trimmed)?.let { m ->
                val id = m.groupValues[1]
                return ParsedLink(
                    type = LinkType.DRIVE_FILE,
                    id = id,
                    normalizedUrl = "https://drive.google.com/file/d/$id/view"
                )
            }
        }

        // Convert Dropbox share links automatically to direct download links (dl=1)
        if (trimmed.contains("dropbox.com/", ignoreCase = true) && isSafeExternalHttpsUrl(trimmed)) {
            val directDropbox = when {
                trimmed.contains("dl=0") -> trimmed.replace("dl=0", "dl=1")
                trimmed.contains("dl=1") -> trimmed
                trimmed.contains("?") -> "$trimmed&dl=1"
                else -> "$trimmed?dl=1"
            }
            return ParsedLink(LinkType.DIRECT_URL, directDropbox.hashCode().toString(), directDropbox)
        }

        if (isSafeExternalHttpsUrl(trimmed)) {
            return ParsedLink(LinkType.DIRECT_URL, trimmed.hashCode().toString(), trimmed)
        }

        return ParsedLink(LinkType.INVALID, "", trimmed)
    }

    fun buildDirectDownloadUrl(fileId: String): String {
        return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
    }

    fun buildDrivePreviewUrl(fileId: String): String {
        return "https://drive.google.com/file/d/$fileId/preview"
    }

    fun extractDriveFileIdFromStreamUrl(url: String): String? {
        if (!url.contains("drive.usercontent.google.com", ignoreCase = true) &&
            !url.contains("drive.google.com", ignoreCase = true)
        ) {
            return null
        }
        return QUERY_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: FILE_ID_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun invalidateStreamCache(fileId: String) {
        resolvedStreamCache.remove(fileId)
    }

    /**
     * Attribute-order-agnostic parser for Google Drive's large-file (>100MB) HTML warning page.
     * Extracts form action + all hidden inputs (id, export, confirm, uuid, at, authuser) cleanly.
     */
    internal fun extractConfirmedDownloadUrlFromHtml(fileId: String, html: String): String? {
        val formTag = FORM_TAG_REGEX.find(html)?.value
        val action = formTag?.let { ACTION_ATTR_REGEX.find(it)?.groupValues?.getOrNull(1) }
            ?.let(::decodeHtmlEntities)
            ?.let { rawAction ->
                if (rawAction.startsWith("/")) "https://drive.usercontent.google.com$rawAction" else rawAction
            }
            ?: "https://drive.usercontent.google.com/download"

        val params = linkedMapOf<String, String>()
        for (inputMatch in INPUT_TAG_REGEX.findAll(html)) {
            val tag = inputMatch.value
            val type = TYPE_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
            if (type != null && type != "hidden") continue
            val name = NAME_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities) ?: continue
            val value = VALUE_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities) ?: ""
            if (name in setOf("id", "export", "confirm", "uuid", "at", "authuser", "resourcekey")) {
                params[name] = value
            }
        }

        if (params.isNotEmpty()) {
            params.putIfAbsent("id", fileId)
            params.putIfAbsent("export", "download")
            params.putIfAbsent("confirm", "t")
            val query = params.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            val sep = if (action.contains('?')) "&" else "?"
            return "$action$sep$query"
        }

        // Fallback: direct confirmation anchor href
        CONFIRM_HREF_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { href ->
            val clean = decodeHtmlEntities(href)
            return if (clean.startsWith("/")) "https://drive.google.com$clean" else clean
        }

        return null
    }

    /**
     * Resolves a Google Drive fileId into a stable, confirmed, ExoPlayer-playable stream URL
     * + Cookie header. Keeps the stable confirmed download URL (so ExoPlayer range seeks work reliably).
     */
    @Throws(IOException::class)
    fun resolvePlayableStreamBlocking(fileId: String, forceRefresh: Boolean = false): ResolvedStream {
        if (!forceRefresh) {
            resolvedStreamCache[fileId]?.let { cached ->
                if (System.currentTimeMillis() - cached.resolvedAtMs < STREAM_CACHE_TTL_MS) {
                    return cached
                }
            }
        }

        val cookieJar = linkedMapOf<String, String>()
        val initialUrls = listOf(
            "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t",
            "https://drive.google.com/uc?export=download&id=$fileId&confirm=t"
        )

        var lastErrorMsg = "No se pudo abrir el enlace de Google Drive."

        for (candidate in initialUrls) {
            val probe = probeStreamUrl(candidate, cookieJar, useRangeZero = true)
            if (probe.isBinaryMedia) {
                // Keep the stable candidate URL (ExoPlayer will follow redirects cleanly on every seek)
                val resolved = ResolvedStream(
                    url = candidate,
                    cookieHeader = buildCookieHeader(cookieJar),
                    contentType = probe.contentType,
                    fileName = probe.fileName,
                    sizeBytes = probe.sizeBytes
                )
                resolvedStreamCache[fileId] = resolved
                return resolved
            }

            if (probe.httpCode == 401 || probe.httpCode == 403) {
                throw IOException("Archivo privado en Google Drive. Compártelo como \"Cualquier persona con el enlace\".")
            }

            val html = probe.htmlBody.orEmpty()
            if (html.contains("accounts.google.com/ServiceLogin", ignoreCase = true) ||
                html.contains("You need access", ignoreCase = true) ||
                html.contains("Necesitas acceso", ignoreCase = true)
            ) {
                throw IOException("Archivo privado en Google Drive. Compártelo como \"Cualquier persona con el enlace\".")
            }
            if (html.contains("too many users have viewed or downloaded", ignoreCase = true) ||
                html.contains("demasiados usuarios han visto o descargado", ignoreCase = true) ||
                html.contains("quota exceeded", ignoreCase = true)
            ) {
                throw IOException("Google Drive limitó temporalmente la descarga directa (cuota excedida). Prueba el botón \"Modo Web Drive\".")
            }

            val confirmedUrl = extractConfirmedDownloadUrlFromHtml(fileId, html)
            if (!confirmedUrl.isNullOrBlank()) {
                val confirmedProbe = probeStreamUrl(confirmedUrl, cookieJar, useRangeZero = true)
                if (confirmedProbe.isBinaryMedia) {
                    val resolved = ResolvedStream(
                        url = confirmedUrl,
                        cookieHeader = buildCookieHeader(cookieJar),
                        contentType = confirmedProbe.contentType,
                        fileName = confirmedProbe.fileName,
                        sizeBytes = confirmedProbe.sizeBytes
                    )
                    resolvedStreamCache[fileId] = resolved
                    return resolved
                }
                val confirmHtml = confirmedProbe.htmlBody.orEmpty()
                if (confirmHtml.contains("too many users", ignoreCase = true) ||
                    confirmHtml.contains("demasiados usuarios", ignoreCase = true)
                ) {
                    throw IOException("Google Drive limitó la descarga directa (cuota excedida). Usa \"Modo Web Drive\".")
                }
                lastErrorMsg = "Google Drive bloqueó el stream directo (HTTP ${confirmedProbe.httpCode}). Usa \"Modo Web Drive\"."
            } else {
                lastErrorMsg = "Google Drive devolvió una página web (HTTP ${probe.httpCode}). Usa \"Modo Web Drive\" o verifica que sea público."
            }
        }

        throw IOException(lastErrorMsg)
    }

    private data class ProbeOutcome(
        val httpCode: Int,
        val finalUrl: String,
        val contentType: String?,
        val fileName: String?,
        val sizeBytes: Long,
        val isBinaryMedia: Boolean,
        val htmlBody: String?
    )

    private fun readStreamBounded(stream: InputStream?, maxBytes: Int = MAX_HTML_BYTES): String {
        if (stream == null) return ""
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8_192)
        var total = 0
        while (total < maxBytes) {
            val toRead = (maxBytes - total).coerceAtMost(buf.size)
            val n = stream.read(buf, 0, toRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun probeStreamUrl(
        startUrl: String,
        cookieJar: MutableMap<String, String>,
        useRangeZero: Boolean
    ): ProbeOutcome {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects < 8) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
                if (useRangeZero) {
                    setRequestProperty("Range", "bytes=0-1")
                }
                buildCookieHeader(cookieJar)?.let { setRequestProperty("Cookie", it) }
            }

            try {
                val code = conn.responseCode
                collectCookies(conn, cookieJar)

                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank()) {
                        val next = URL(URL(currentUrl), location).toString()
                        if (!isSafeExternalHttpsUrl(next)) break
                        currentUrl = next
                        redirects++
                        continue
                    }
                }

                if (code == 416 && useRangeZero) {
                    return probeStreamUrl(currentUrl, cookieJar, useRangeZero = false)
                }

                val rawContentType = conn.contentType.orEmpty()
                val mime = rawContentType.substringBefore(';').trim()
                val disp = conn.getHeaderField("Content-Disposition")
                val fileName = disp?.let(::extractFileNameFromDisposition)
                val sizeBytes = conn.getHeaderField("Content-Range")
                    ?.substringAfterLast('/')
                    ?.toLongOrNull()
                    ?: conn.contentLengthLong.coerceAtLeast(0L)

                val isHtml = mime.startsWith("text/html", ignoreCase = true) ||
                    mime.startsWith("text/plain", ignoreCase = true)

                if (code in 200..299 && !isHtml) {
                    return ProbeOutcome(
                        httpCode = code,
                        finalUrl = currentUrl,
                        contentType = mime.ifBlank { null },
                        fileName = fileName,
                        sizeBytes = sizeBytes,
                        isBinaryMedia = true,
                        htmlBody = null
                    )
                }

                // If HTML came back truncated as 206 Partial Content, re-fetch full HTML cleanly
                if (isHtml && useRangeZero && code == 206) {
                    return probeStreamUrl(currentUrl, cookieJar, useRangeZero = false)
                }

                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { readStreamBounded(it, MAX_HTML_BYTES) }.orEmpty()

                return ProbeOutcome(
                    httpCode = code,
                    finalUrl = currentUrl,
                    contentType = mime.ifBlank { null },
                    fileName = fileName,
                    sizeBytes = sizeBytes,
                    isBinaryMedia = false,
                    htmlBody = body
                )
            } finally {
                conn.disconnect()
            }
        }

        return ProbeOutcome(
            httpCode = 0,
            finalUrl = currentUrl,
            contentType = null,
            fileName = null,
            sizeBytes = 0L,
            isBinaryMedia = false,
            htmlBody = null
        )
    }

    private fun collectCookies(conn: HttpURLConnection, cookieJar: MutableMap<String, String>) {
        val headers = conn.headerFields ?: return
        for ((key, values) in headers) {
            if (key != null && key.equals("Set-Cookie", ignoreCase = true) && values != null) {
                for (rawCookie in values) {
                    val pair = rawCookie.substringBefore(';').trim()
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        val name = pair.substring(0, eq).trim()
                        val value = pair.substring(eq + 1).trim()
                        cookieJar[name] = value
                    }
                }
            }
        }
    }

    private fun buildCookieHeader(cookieJar: Map<String, String>): String? {
        if (cookieJar.isEmpty()) return null
        return cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    internal fun parseEmbeddedFolderHtml(
        folderId: String,
        html: String
    ): Triple<String, List<DriveSubfolder>, List<LocalMedia>> {
        val rawTitle = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.let(::decodeHtmlEntities)
            ?.replace(" - Google Drive", "")
            ?.trim()
            .orEmpty()
            .ifBlank { "Carpeta de Drive" }

        val subfolders = mutableListOf<DriveSubfolder>()
        val mediaItems = mutableListOf<LocalMedia>()

        val chunks = html.split("<div class=\"flip-entry\"")
        if (chunks.size > 1) {
            for (i in 1 until chunks.size) {
                val chunk = chunks[i]
                val idMatch = Regex("""id="entry-([a-zA-Z0-9_-]+)"""").find(chunk) ?: continue
                val entryId = idMatch.groupValues[1]
                val titleRaw = ENTRY_TITLE_REGEX.find(chunk)?.groupValues?.getOrNull(1)
                    ?.replace(Regex("<[^>]+>"), "")
                    ?.let(::decodeHtmlEntities)
                    ?.trim()
                    ?: continue
                if (titleRaw.isBlank()) continue

                val href = ENTRY_HREF_REGEX.find(chunk)?.groupValues?.getOrNull(1).orEmpty()
                val isSubfolder = href.contains("/folders/", ignoreCase = true) ||
                    href.contains("folderview", ignoreCase = true)

                if (isSubfolder) {
                    subfolders.add(
                        DriveSubfolder(
                            id = entryId,
                            name = titleRaw,
                            url = "https://drive.google.com/drive/folders/$entryId"
                        )
                    )
                } else {
                    val item = createDriveFileMedia(
                        fileId = entryId,
                        fileName = titleRaw,
                        folderName = rawTitle,
                        mimeHint = null
                    )
                    if (item != null) {
                        mediaItems.add(item)
                    }
                }
            }
        }

        return Triple(
            rawTitle,
            subfolders.sortedBy { it.name.lowercase(Locale.ROOT) },
            mediaItems.sortedBy { it.title.lowercase(Locale.ROOT) }
        )
    }

    suspend fun resolve(rawUrl: String): DriveResolveResult = withContext(Dispatchers.IO) {
        val parsed = parseLink(rawUrl)
        when (parsed.type) {
            LinkType.INVALID -> DriveResolveResult.Error(
                "Enlace no válido o inseguro. Usa un enlace HTTPS de Google Drive, Dropbox o streaming directo."
            )

            LinkType.DRIVE_FOLDER -> resolveDriveFolder(parsed.id, parsed.normalizedUrl)
            LinkType.DRIVE_FILE -> resolveDriveFile(parsed.id, parsed.normalizedUrl)
            LinkType.DIRECT_URL -> resolveDirectUrl(parsed.normalizedUrl)
        }
    }

    private fun resolveDriveFolder(folderId: String, sourceUrl: String): DriveResolveResult {
        val embedUrl = "https://drive.google.com/embeddedfolderview?id=$folderId#list"
        return try {
            val conn = (URL(embedUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "es,en;q=0.8")
            }
            val code = conn.responseCode
            val html = try {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.use { readStreamBounded(it, MAX_HTML_BYTES) }.orEmpty()
            } finally {
                conn.disconnect()
            }

            if (code == 403 || code == 401 || html.contains("accounts.google.com/ServiceLogin", ignoreCase = true)) {
                return DriveResolveResult.Error(
                    "Esta carpeta es privada. En Google Drive compártela como \"Cualquier persona con el enlace\"."
                )
            }
            if (code !in 200..299) {
                return DriveResolveResult.Error("No se pudo abrir la carpeta de Drive (HTTP $code).")
            }

            val (folderName, subfolders, items) = parseEmbeddedFolderHtml(folderId, html)
            if (subfolders.isEmpty() && items.isEmpty()) {
                return DriveResolveResult.Error(
                    "No se encontraron videos ni audios públicos en esa carpeta de Drive."
                )
            }

            val saved = SavedDriveLink(
                id = "folder_$folderId",
                name = folderName,
                url = sourceUrl,
                isFolder = true
            )

            if (subfolders.isEmpty() && items.size == 1) {
                DriveResolveResult.SingleMedia(items.first(), saved.copy(isFolder = false, name = items.first().title))
            } else {
                DriveResolveResult.FolderContent(
                    folderId = folderId,
                    folderName = folderName,
                    sourceUrl = sourceUrl,
                    subfolders = subfolders,
                    items = items,
                    savedLink = saved
                )
            }
        } catch (e: Exception) {
            DriveResolveResult.Error("Error al conectar con Google Drive: ${e.localizedMessage ?: "sin conexión"}")
        }
    }

    private fun resolveDriveFile(fileId: String, sourceUrl: String): DriveResolveResult {
        var fileName = "Video de Google Drive"
        var mimeType = "video/*"
        var sizeBytes = 0L

        try {
            val resolved = resolvePlayableStreamBlocking(fileId, forceRefresh = true)
            resolved.fileName?.takeIf { it.isNotBlank() }?.let { fileName = it }
            resolved.contentType?.takeIf { it.isNotBlank() }?.let { mimeType = it }
            sizeBytes = resolved.sizeBytes
        } catch (_: Exception) {
            // Even if direct binary probe fails (e.g. Drive quota), still let the user open it
            // so the built-in "Modo Web Drive" player can play it immediately!
        }

        val ext = FormatUtils.extractExtension(fileName, mimeType)
        val kind = detectKind(ext, mimeType)
        val canonicalUrl = buildDirectDownloadUrl(fileId)
        val item = LocalMedia(
            id = fileId.hashCode().toLong(),
            uri = Uri.parse(canonicalUrl),
            title = FormatUtils.stripExtension(fileName),
            artist = if (kind == MediaKind.AUDIO) "Google Drive" else "Video de Google Drive",
            album = "Google Drive",
            folderName = "Google Drive",
            folderPath = "Google Drive",
            parentFolderName = "Nube",
            durationMs = 0L,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            extension = ext,
            kind = kind
        )
        val saved = SavedDriveLink(
            id = "file_$fileId",
            name = item.title,
            url = sourceUrl,
            isFolder = false
        )
        return DriveResolveResult.SingleMedia(item, saved)
    }

    private fun resolveDirectUrl(url: String): DriveResolveResult {
        val lastSeg = url.substringBefore('?').substringAfterLast('/').ifBlank { "Enlace multimedia" }
        val decodedName = try {
            URLDecoder.decode(lastSeg, "UTF-8")
        } catch (_: Exception) {
            lastSeg
        }
        val ext = FormatUtils.extractExtension(decodedName, "video/*")
        val kind = detectKind(ext, "")
        val item = LocalMedia(
            id = url.hashCode().toLong(),
            uri = Uri.parse(url),
            title = FormatUtils.stripExtension(decodedName),
            artist = "Enlace en línea",
            album = "Streaming",
            folderName = "Enlace en línea",
            folderPath = "Enlace en línea",
            parentFolderName = "Nube",
            durationMs = 0L,
            sizeBytes = 0L,
            mimeType = if (kind == MediaKind.AUDIO) "audio/*" else "video/*",
            extension = ext,
            kind = kind
        )
        val saved = SavedDriveLink(
            id = "url_${url.hashCode()}",
            name = item.title,
            url = url,
            isFolder = false
        )
        return DriveResolveResult.SingleMedia(item, saved)
    }

    private fun createDriveFileMedia(
        fileId: String,
        fileName: String,
        folderName: String,
        mimeHint: String?
    ): LocalMedia? {
        val ext = FormatUtils.extractExtension(fileName, mimeHint.orEmpty())
        val lowerExt = ext.lowercase(Locale.ROOT)
        val nonMediaExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "zip", "rar", "7z", "jpg", "jpeg", "png", "gif", "webp", "apk", "exe", "srt", "ass", "lrc")
        if (lowerExt in nonMediaExts) return null

        val kind = detectKind(ext, mimeHint.orEmpty())
        val streamUrl = buildDirectDownloadUrl(fileId)
        return LocalMedia(
            id = fileId.hashCode().toLong(),
            uri = Uri.parse(streamUrl),
            title = FormatUtils.stripExtension(fileName),
            artist = "Google Drive",
            album = folderName,
            folderName = folderName,
            folderPath = "Google Drive/$folderName",
            parentFolderName = "Google Drive",
            durationMs = 0L,
            sizeBytes = 0L,
            mimeType = if (kind == MediaKind.AUDIO) "audio/*" else "video/*",
            extension = ext,
            kind = kind
        )
    }

    private fun detectKind(ext: String, mimeType: String): MediaKind {
        val lowerExt = ext.lowercase(Locale.ROOT)
        return when {
            mimeType.startsWith("audio/", ignoreCase = true) -> MediaKind.AUDIO
            mimeType.startsWith("video/", ignoreCase = true) -> MediaKind.VIDEO
            lowerExt in AUDIO_EXTS -> MediaKind.AUDIO
            lowerExt in VIDEO_EXTS -> MediaKind.VIDEO
            else -> MediaKind.VIDEO
        }
    }

    private fun extractFileNameFromDisposition(disposition: String): String? {
        CONTENT_DISP_UTF8.find(disposition)?.let { m ->
            return try {
                URLDecoder.decode(m.groupValues[1].trim(), "UTF-8")
            } catch (_: Exception) {
                m.groupValues[1].trim()
            }
        }
        CONTENT_DISP_PLAIN.find(disposition)?.let { m ->
            return m.groupValues[1].trim()
        }
        return null
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}
