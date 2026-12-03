package com.playlite.player.model

import android.net.Uri
import java.util.Locale

enum class MediaKind {
    VIDEO,
    AUDIO
}

enum class FolderViewMode(val label: String) {
    HIERARCHICAL("Jerárquica"),
    FLAT("Plana")
}

enum class AudioVisualizerStyle(val label: String) {
    DEFAULT("Clásica"),
    LEVEL_BARS("Niveles"),
    ALBUM_ART("Carátula"),
    LYRICS("Letras")
}

enum class NotificationPersistenceMode(
    val title: String,
    val shortLabel: String,
    val description: String
) {
    KEEP_WHILE_APP_OPEN(
        title = "Fija mientras la app esté abierta",
        shortLabel = "Fija con app abierta",
        description = "Nunca se cierra aunque pase mucho tiempo en pausa, siempre que la app siga abierta."
    ),
    ALWAYS_UNTIL_SWIPED(
        title = "Siempre abierta hasta deslizarla",
        shortLabel = "Siempre fija (al deslizar)",
        description = "Permanece visible incluso si cierras la app. La única forma de cerrarla es deslizando la notificación como cualquier otra."
    ),
    STANDARD(
        title = "Predeterminado (actual)",
        shortLabel = "Predeterminado",
        description = "Comportamiento estándar actual: se oculta tras un tiempo prolongado en pausa o al cerrar la app en pausa."
    )
}

data class UserPlaylist(
    val id: String,
    val name: String,
    val itemUris: List<String> = emptyList()
)

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean
)

data class LocalMedia(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumId: Long = -1L,
    val folderName: String,
    val folderPath: String,
    val parentFolderName: String = "",
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val extension: String,
    val kind: MediaKind,
    val dateAdded: Long = 0L
)

data class MediaFolder(
    val name: String,
    val path: String,
    val parentFolderName: String,
    val ostName: String,
    val videoCount: Int,
    val audioCount: Int,
    val items: List<LocalMedia>
)

data class FolderTreeNode(
    val name: String,
    val fullPath: String,
    val parentName: String,
    val ostName: String,
    val childFolders: List<FolderTreeNode>,
    val directItems: List<LocalMedia>,
    val totalVideos: Int,
    val totalAudios: Int
)

object FolderHierarchyBuilder {

    /**
     * Normalizes storage paths across Android 7-16 into clean relative segments,
     * e.g. "/storage/emulated/0/Music/Halo/Halo 2" -> "Music/Halo/Halo 2".
     */
    fun normalizeFolderPath(rawPath: String): String {
        if (rawPath.isBlank()) return "Almacenamiento"
        var clean = rawPath.replace('\\', '/').trim().trim('/')
        val prefixes = listOf(
            "storage/emulated/0/",
            "storage/emulated/0",
            "sdcard/",
            "sdcard"
        )
        for (prefix in prefixes) {
            if (clean.startsWith(prefix, ignoreCase = true)) {
                clean = clean.substring(prefix.length).trim('/')
                break
            }
        }
        // Handle external SD card prefix like "storage/1234-5678/Music/Halo"
        val sdRegex = Regex("^storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}/?")
        clean = clean.replace(sdRegex, "").trim('/')
        return clean.ifBlank { "Almacenamiento" }
    }

    fun extractParentFolderName(normalizedPath: String): String {
        val parts = normalizedPath.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) parts[parts.size - 2] else "Almacenamiento"
    }

    /**
     * Picks the representative OST / Album name for a collection of tracks in a folder.
     */
    fun resolveDominantOst(items: List<LocalMedia>): String {
        val albums = items
            .asSequence()
            .filter { it.kind == MediaKind.AUDIO }
            .map { it.album.trim() }
            .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            .toList()
        if (albums.isEmpty()) return ""
        return albums.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
    }

    /**
     * Builds a navigable hierarchy tree from media items so parent containers hold
     * both their subfolders and direct media files (e.g. Halo -> Halo 2 -> tracks).
     */
    fun buildTree(items: List<LocalMedia>): FolderTreeNode {
        return buildTreeFromRecords(
            records = items.map { item ->
                TreeRecord(
                    folderPath = item.folderPath,
                    title = item.title,
                    ost = item.album,
                    isVideo = item.kind == MediaKind.VIDEO,
                    payload = item
                )
            }
        )
    }

    internal data class TreeRecord<T>(
        val folderPath: String,
        val title: String,
        val ost: String,
        val isVideo: Boolean,
        val payload: T?
    )

    internal fun buildTreeFromRecords(records: List<TreeRecord<LocalMedia>>): FolderTreeNode {
        class MutableNode(
            val name: String,
            val fullPath: String,
            val parentName: String
        ) {
            val children = linkedMapOf<String, MutableNode>()
            val directRecords = mutableListOf<TreeRecord<LocalMedia>>()
        }

        val root = MutableNode(name = "Inicio", fullPath = "", parentName = "")

        for (rec in records) {
            val normPath = normalizeFolderPath(rec.folderPath)
            val segments = normPath.split('/').filter { it.isNotBlank() }
            var current = root
            var builtPath = ""
            for (seg in segments) {
                val parentLabel = if (current === root) "Almacenamiento" else current.name
                builtPath = if (builtPath.isEmpty()) seg else "$builtPath/$seg"
                current = current.children.getOrPut(seg) {
                    MutableNode(
                        name = seg,
                        fullPath = builtPath,
                        parentName = parentLabel
                    )
                }
            }
            current.directRecords.add(rec)
        }

        fun freeze(node: MutableNode): FolderTreeNode {
            val frozenChildren = node.children.values
                .map { freeze(it) }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
            val sortedRecords = node.directRecords.sortedWith(
                compareBy({ if (it.isVideo) 0 else 1 }, { it.title.lowercase(Locale.ROOT) })
            )
            val directVideos = sortedRecords.count { it.isVideo }
            val directAudios = sortedRecords.count { !it.isVideo }
            val totalVideos = directVideos + frozenChildren.sumOf { it.totalVideos }
            val totalAudios = directAudios + frozenChildren.sumOf { it.totalAudios }

            val directOst = sortedRecords
                .asSequence()
                .filter { !it.isVideo }
                .map { it.ost.trim() }
                .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                .orEmpty()

            val ost = directOst.ifBlank {
                val childOsts = frozenChildren.map { it.ostName }.filter { it.isNotBlank() }.distinct()
                if (childOsts.size == 1) childOsts.first() else ""
            }

            return FolderTreeNode(
                name = node.name,
                fullPath = node.fullPath,
                parentName = node.parentName,
                ostName = ost,
                childFolders = frozenChildren,
                directItems = sortedRecords.mapNotNull { it.payload },
                totalVideos = totalVideos,
                totalAudios = totalAudios
            )
        }

        return freeze(root)
    }

    fun findNodeByPath(root: FolderTreeNode, path: String): FolderTreeNode {
        if (path.isBlank()) return root
        val segments = path.split('/').filter { it.isNotBlank() }
        var current = root
        for (seg in segments) {
            val next = current.childFolders.firstOrNull { it.name == seg } ?: return current
            current = next
        }
        return current
    }
}

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
            else -> String.format(Locale.getDefault(), "%.0f KB", kb)
        }
    }

    fun extractExtension(name: String, mimeType: String): String {
        val dotIndex = name.lastIndexOf('.')
        if (dotIndex in 1 until name.length - 1) {
            val ext = name.substring(dotIndex + 1).uppercase(Locale.ROOT)
            if (ext.length <= 5 && ext.all { it.isLetterOrDigit() }) {
                return ext
            }
        }
        val slash = mimeType.indexOf('/')
        if (slash != -1 && slash < mimeType.length - 1) {
            return mimeType.substring(slash + 1)
                .removePrefix("x-")
                .take(5)
                .uppercase(Locale.ROOT)
        }
        return "MEDIA"
    }

    fun stripExtension(name: String): String {
        val dotIndex = name.lastIndexOf('.')
        return if (dotIndex in 1 until name.length - 1) {
            name.substring(0, dotIndex)
        } else {
            name
        }
    }
}
