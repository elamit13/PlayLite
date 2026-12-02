package com.playlite.player.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import com.playlite.player.model.FolderHierarchyBuilder
import com.playlite.player.model.FolderTreeNode
import com.playlite.player.model.FormatUtils
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.MediaFolder
import com.playlite.player.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.Locale

data class LibrarySnapshot(
    val videos: List<LocalMedia> = emptyList(),
    val audios: List<LocalMedia> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
    val musicFolders: List<MediaFolder> = emptyList(),
    val folderTree: FolderTreeNode = FolderTreeNode(
        name = "Inicio",
        fullPath = "",
        parentName = "",
        ostName = "",
        childFolders = emptyList(),
        directItems = emptyList(),
        totalVideos = 0,
        totalAudios = 0
    )
)

object MediaScanner {

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "webm", "mov", "flv", "wmv", "3gp", "3g2",
        "m4v", "ts", "mts", "m2ts", "mpg", "mpeg", "vob", "ogv", "rmvb", "asf", "divx", "f4v"
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma",
        "ac3", "eac3", "dts", "alac", "amr", "aiff", "aif", "mka", "mid", "midi", "wv", "ape"
    )

    suspend fun scanLibrary(context: Context): LibrarySnapshot = withContext(Dispatchers.IO) {
        ThumbnailCache.clearMissing()
        coroutineScope {
            val videosDeferred = async { queryVideos(context) }
            val audiosDeferred = async { queryAudios(context) }
            val videos = videosDeferred.await()
            val audios = audiosDeferred.await()
            val allItems = videos + audios
            val folders = buildFolders(allItems)
            val musicFolders = buildFolders(audios)
            val folderTree = FolderHierarchyBuilder.buildTree(allItems)
            LibrarySnapshot(
                videos = videos,
                audios = audios,
                folders = folders,
                musicFolders = musicFolders,
                folderTree = folderTree
            )
        }
    }

    private fun queryVideos(context: Context): List<LocalMedia> {
        val results = mutableListOf<LocalMedia>()
        val seenIds = HashSet<Long>()
        val seenUris = HashSet<String>()
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.MediaColumns.IS_TRASHED)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        try {
            context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                }
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else -1

                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    if (trashedCol >= 0 && cursor.getInt(trashedCol) == 1) continue
                    val id = cursor.getLong(idCol)
                    val displayName = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: "Video $id"
                    val duration = if (durCol >= 0 && !cursor.isNull(durCol)) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "video/*"
                    val dateAdded = if (dateCol >= 0 && !cursor.isNull(dateCol)) cursor.getLong(dateCol) else 0L
                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val folderPath = FolderHierarchyBuilder.normalizeFolderPath(extractFolderPath(rawPath))
                    val folderName = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/', "Almacenamiento")
                    val parentName = FolderHierarchyBuilder.extractParentFolderName(folderPath)

                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val ext = FormatUtils.extractExtension(displayName, mime)
                    seenIds.add(id)
                    seenUris.add(contentUri.toString())
                    results.add(
                        LocalMedia(
                            id = id,
                            uri = contentUri,
                            title = FormatUtils.stripExtension(displayName),
                            artist = folderName,
                            album = "",
                            albumId = -1L,
                            folderName = folderName,
                            folderPath = folderPath,
                            parentFolderName = parentName,
                            durationMs = duration,
                            sizeBytes = size,
                            mimeType = mime,
                            extension = ext,
                            kind = MediaKind.VIDEO,
                            dateAdded = dateAdded
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        } catch (_: Exception) {
            // Ignore malformed MediaStore rows
        }

        // Secondary scan on MediaStore.Files for videos (especially MKV/AVI/FLV/TS on Samsung One UI
        // that MediaStore sometimes indexes under Files instead of Video.Media)
        try {
            val filesUri = MediaStore.Files.getContentUri("external")
            val filesProj = buildList {
                add(MediaStore.Files.FileColumns._ID)
                add(MediaStore.Files.FileColumns.DISPLAY_NAME)
                add(MediaStore.Files.FileColumns.SIZE)
                add(MediaStore.Files.FileColumns.MIME_TYPE)
                add(MediaStore.Files.FileColumns.DATE_ADDED)
                add(MediaStore.Files.FileColumns.MEDIA_TYPE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME)
                    add(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    add(MediaStore.Files.FileColumns.DATA)
                }
            }.toTypedArray()

            val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'video/%'"
            val selectionArgs = arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
            context.contentResolver.query(filesUri, filesProj, selection, selectionArgs, "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val dateCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME)
                } else -1
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                }

                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    val id = cursor.getLong(idCol)
                    if (id in seenIds) continue
                    val displayName = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: continue
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "video/*"
                    val ext = FormatUtils.extractExtension(displayName, mime)
                    if (!mime.startsWith("video/", ignoreCase = true) && ext.lowercase(Locale.ROOT) !in VIDEO_EXTENSIONS) {
                        continue
                    }
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val dateAdded = if (dateCol >= 0 && !cursor.isNull(dateCol)) cursor.getLong(dateCol) else 0L
                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val folderPath = FolderHierarchyBuilder.normalizeFolderPath(extractFolderPath(rawPath))
                    val folderName = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/', "Almacenamiento")
                    val parentName = FolderHierarchyBuilder.extractParentFolderName(folderPath)
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    if (contentUri.toString() in seenUris) continue
                    seenIds.add(id)
                    seenUris.add(contentUri.toString())
                    results.add(
                        LocalMedia(
                            id = id,
                            uri = contentUri,
                            title = FormatUtils.stripExtension(displayName),
                            artist = folderName,
                            album = "",
                            albumId = -1L,
                            folderName = folderName,
                            folderPath = folderPath,
                            parentFolderName = parentName,
                            durationMs = 0L,
                            sizeBytes = size,
                            mimeType = mime,
                            extension = ext,
                            kind = MediaKind.VIDEO,
                            dateAdded = dateAdded
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Best-effort secondary scan
        }

        return results
    }

    private fun queryAudios(context: Context): List<LocalMedia> {
        val results = mutableListOf<LocalMedia>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"
        try {
            context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol) ?: "Audio $id"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size == 0L) continue
                    val mime = cursor.getString(mimeCol) ?: "audio/*"
                    val dateAdded = cursor.getLong(dateCol)

                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val title = rawTitle?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: FormatUtils.stripExtension(displayName)

                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val artist = rawArtist?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Artista desconocido"

                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val album = rawAlbum?.takeIf { it.isNotBlank() && it != "<unknown>" }.orEmpty()
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L

                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val folderPath = FolderHierarchyBuilder.normalizeFolderPath(extractFolderPath(rawPath))
                    val folderName = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/', "Música")
                    val parentName = FolderHierarchyBuilder.extractParentFolderName(folderPath)

                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val ext = FormatUtils.extractExtension(displayName, mime)
                    results.add(
                        LocalMedia(
                            id = id,
                            uri = contentUri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            folderName = folderName,
                            folderPath = folderPath,
                            parentFolderName = parentName,
                            durationMs = duration,
                            sizeBytes = size,
                            mimeType = mime,
                            extension = ext,
                            kind = MediaKind.AUDIO,
                            dateAdded = dateAdded
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        } catch (_: Exception) {
            // Ignore malformed rows
        }
        return results
    }

    private fun extractFolderPath(rawPath: String): String {
        if (rawPath.isBlank()) return ""
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            rawPath.trimEnd('/')
        } else {
            File(rawPath).parent ?: rawPath
        }
    }

    private fun buildFolders(items: List<LocalMedia>): List<MediaFolder> {
        val grouped = items.groupBy { it.folderPath }
        return grouped.map { (path, groupItems) ->
            val name = groupItems.firstOrNull()?.folderName ?: path.substringAfterLast('/')
            val parentName = FolderHierarchyBuilder.extractParentFolderName(path)
            val ostName = FolderHierarchyBuilder.resolveDominantOst(groupItems)
            MediaFolder(
                name = name,
                path = path,
                parentFolderName = parentName,
                ostName = ostName,
                videoCount = groupItems.count { it.kind == MediaKind.VIDEO },
                audioCount = groupItems.count { it.kind == MediaKind.AUDIO },
                items = groupItems.sortedWith(
                    compareBy({ it.kind.ordinal }, { it.title.lowercase(Locale.ROOT) })
                )
            )
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun resolveExternalUri(context: Context, uri: Uri, explicitMime: String? = null): LocalMedia {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Archivo multimedia"
        var size = 0L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
            // Keep fallback metadata
        }

        val resolvedMime = explicitMime
            ?: context.contentResolver.getType(uri)
            ?: "*/*"
        val ext = FormatUtils.extractExtension(displayName, resolvedMime)
        val lowerExt = ext.lowercase(Locale.ROOT)
        val kind = when {
            resolvedMime.startsWith("audio/") -> MediaKind.AUDIO
            resolvedMime.startsWith("video/") -> MediaKind.VIDEO
            lowerExt in AUDIO_EXTENSIONS -> MediaKind.AUDIO
            lowerExt in VIDEO_EXTENSIONS -> MediaKind.VIDEO
            else -> MediaKind.VIDEO
        }

        var title = FormatUtils.stripExtension(displayName)
        var artist = if (kind == MediaKind.AUDIO) "Archivo local" else "Video externo"
        var album = ""
        if (kind == MediaKind.AUDIO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
            } catch (_: Exception) {
                // Keep fallback metadata
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

        return LocalMedia(
            id = uri.hashCode().toLong(),
            uri = uri,
            title = title,
            artist = artist,
            album = album,
            albumId = -1L,
            folderName = "Externo",
            folderPath = "Externo",
            parentFolderName = "Almacenamiento",
            durationMs = 0L,
            sizeBytes = size,
            mimeType = resolvedMime,
            extension = ext,
            kind = kind
        )
    }
}

/**
 * Tiny memory-bounded thumbnail & album art cache (max 4 MB) so scrolling and
 * album art display stay smooth even on low-RAM Android devices without heavy image libraries.
 */
object ThumbnailCache {
    private const val MAX_CACHE_KB = 4 * 1024 // 4 MB
    private const val MAX_MISSING_KEYS = 2000

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Negative cache: avoids repeatedly probing files with no embedded cover/thumbnail while scrolling
    private val missingKeys: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun get(key: String): Bitmap? = cache.get(key)

    fun isKnownMissing(key: String): Boolean = key in missingKeys

    fun clearMissing() {
        missingKeys.clear()
    }

    private fun markMissing(key: String) {
        if (missingKeys.size > MAX_MISSING_KEYS) {
            missingKeys.clear()
        }
        missingKeys.add(key)
    }

    suspend fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? {
        val key = "v:$uri"
        cache.get(key)?.let { return it }
        if (key in missingKeys) return null

        return withContext(Dispatchers.IO) {
            val bitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(240, 144), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?.let { raw ->
                                Bitmap.createScaledBitmap(raw, 240, 144, true).also {
                                    if (it !== raw) raw.recycle()
                                }
                            }
                    } finally {
                        retriever.release()
                    }
                }
            } catch (_: Exception) {
                null
            }
            if (bitmap != null) {
                cache.put(key, bitmap)
            } else {
                markMissing(key)
            }
            bitmap
        }
    }

    suspend fun loadAlbumArt(
        context: Context,
        audioUri: Uri,
        albumId: Long = -1L,
        sizePx: Int = 512
    ): Bitmap? {
        val key = if (albumId > 0L) "a_id:${albumId}_$sizePx" else "a_uri:${audioUri}_$sizePx"
        cache.get(key)?.let { return it }
        if (key in missingKeys) return null

        return withContext(Dispatchers.IO) {
            var bitmap: Bitmap? = null

            // Skip expensive local MediaMetadataRetriever probes on remote HTTP/Drive streams
            val scheme = audioUri.scheme.orEmpty()
            if (scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)) {
                markMissing(key)
                return@withContext null
            }

            // 1. Android 10+ native thumbnail loader (fast & supports embedded + folder covers)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                bitmap = try {
                    context.contentResolver.loadThumbnail(audioUri, Size(sizePx, sizePx), null)
                } catch (_: Exception) {
                    null
                }
            }

            // 2. Embedded artwork directly from audio tags (MP3 ID3, FLAC, M4A, OPUS, OGG)
            if (bitmap == null) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, audioUri)
                    val bytes = retriever.embeddedPicture
                    if (bytes != null && bytes.isNotEmpty()) {
                        bitmap = decodeScaledBitmap(bytes, sizePx)
                    }
                } catch (_: Exception) {
                    // Fallback below
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }

            // 3. Legacy MediaStore album art URI fallback (great for Android 7-9)
            if (bitmap == null && albumId > 0L) {
                bitmap = try {
                    val albumArtUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )
                    context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
                        val bytes = stream.readBytes()
                        decodeScaledBitmap(bytes, sizePx)
                    }
                } catch (_: Exception) {
                    null
                }
            }

            if (bitmap != null) {
                cache.put(key, bitmap)
            } else {
                markMissing(key)
            }
            bitmap
        }
    }

    private fun decodeScaledBitmap(bytes: ByteArray, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sampleSize = 1
        while (opts.outWidth / sampleSize > reqSize * 2 || opts.outHeight / sampleSize > reqSize * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
