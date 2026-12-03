package com.playlite.player.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.playlite.player.model.AudioVisualizerStyle
import com.playlite.player.model.FolderViewMode
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.MediaKind
import com.playlite.player.model.NotificationPersistenceMode
import com.playlite.player.model.UserPlaylist
import org.json.JSONArray
import org.json.JSONObject

data class SavedEqConfig(
    val enabled: Boolean = false,
    val presetIndex: Int = -1,
    val bandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0
)

data class RecentMediaEntry(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val extension: String,
    val isVideo: Boolean,
    val playedAtMs: Long = System.currentTimeMillis()
)

/**
 * Lightweight local preference store (SharedPreferences + built-in org.json, zero DB overhead)
 * for favorites, custom playlists, excluded music folders, configurable folder views,
 * audio visualizer style, equalizer/bass-boost settings, resume positions, and LRC mappings.
 */
class UserPreferences(context: Context) {

    companion object {
        private const val PREFS_NAME = "playlite_user_prefs"
        private const val KEY_FAVORITES = "favorite_uris"
        private const val KEY_EXCLUDED_MUSIC_FOLDERS = "excluded_music_folders"
        private const val KEY_FOLDER_VIEW_MODE = "folder_view_mode"
        private const val KEY_SHOW_PARENT_FOLDER = "show_parent_folder"
        private const val KEY_SHOW_OST_NAME = "show_ost_name"
        private const val KEY_VISUALIZER_STYLE = "visualizer_style"
        private const val KEY_PLAYLISTS_JSON = "custom_playlists_json"
        private const val KEY_RESUME_JSON = "resume_positions_json"
        private const val KEY_EQ_JSON = "eq_config_json"
        private const val KEY_LRC_MAP_JSON = "lrc_uri_map_json"
        private const val KEY_SLEEP_MINUTES = "last_sleep_timer_minutes"
        private const val KEY_DRIVE_LINKS_JSON = "saved_drive_links_json"
        private const val KEY_DRIVE_SYNC_CACHE_JSON = "synced_drive_cache_json"
        private const val KEY_RECENTS_JSON = "recent_media_json"
        private const val KEY_NOTIFICATION_MODE = "notification_persistence_mode"
        private const val MAX_RESUME_ENTRIES = 200
        private const val MAX_DRIVE_LINKS = 40
        private const val MAX_RECENTS = 30

        // Process-wide in-memory cache to avoid reparsing resume JSON on every onResume
        @Volatile
        private var resumeCache: LinkedHashMap<String, Long>? = null
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Favorites ---

    fun getFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun saveFavorites(uris: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, uris.toSet()).apply()
    }

    // --- Custom Playlists ---

    fun getPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                    val uris = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val u = itemsArr.optString(j)
                            if (u.isNotBlank()) add(u)
                        }
                    }
                    add(UserPlaylist(id = id, name = name, itemUris = uris))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePlaylists(playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        for (pl in playlists) {
            val obj = JSONObject()
            obj.put("id", pl.id)
            obj.put("name", pl.name)
            val itemsArr = JSONArray()
            pl.itemUris.forEach { itemsArr.put(it) }
            obj.put("items", itemsArr)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PLAYLISTS_JSON, arr.toString()).apply()
    }

    // --- Excluded Music Folders ---

    fun getExcludedMusicFolders(): Set<String> =
        prefs.getStringSet(KEY_EXCLUDED_MUSIC_FOLDERS, emptySet())?.toSet() ?: emptySet()

    fun saveExcludedMusicFolders(paths: Set<String>) {
        prefs.edit().putStringSet(KEY_EXCLUDED_MUSIC_FOLDERS, paths.toSet()).apply()
    }

    // --- Configurable Folder View ---

    fun getFolderViewMode(): FolderViewMode {
        val name = prefs.getString(KEY_FOLDER_VIEW_MODE, FolderViewMode.HIERARCHICAL.name)
        return FolderViewMode.entries.firstOrNull { it.name == name } ?: FolderViewMode.HIERARCHICAL
    }

    fun saveFolderViewMode(mode: FolderViewMode) {
        prefs.edit().putString(KEY_FOLDER_VIEW_MODE, mode.name).apply()
    }

    fun getShowParentFolder(): Boolean = prefs.getBoolean(KEY_SHOW_PARENT_FOLDER, true)

    fun saveShowParentFolder(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PARENT_FOLDER, show).apply()
    }

    fun getShowOstName(): Boolean = prefs.getBoolean(KEY_SHOW_OST_NAME, true)

    fun saveShowOstName(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_OST_NAME, show).apply()
    }

    // --- Audio Visualizer ---

    fun getVisualizerStyle(): AudioVisualizerStyle {
        val name = prefs.getString(KEY_VISUALIZER_STYLE, AudioVisualizerStyle.DEFAULT.name)
        return AudioVisualizerStyle.entries.firstOrNull { it.name == name }
            ?: AudioVisualizerStyle.DEFAULT
    }

    fun saveVisualizerStyle(style: AudioVisualizerStyle) {
        prefs.edit().putString(KEY_VISUALIZER_STYLE, style.name).apply()
    }

    // --- Media Notification Persistence Mode ---

    fun getNotificationPersistenceMode(): NotificationPersistenceMode {
        val raw = prefs.getString(KEY_NOTIFICATION_MODE, NotificationPersistenceMode.STANDARD.name)
        return NotificationPersistenceMode.entries.firstOrNull { it.name == raw }
            ?: NotificationPersistenceMode.STANDARD
    }

    fun saveNotificationPersistenceMode(mode: NotificationPersistenceMode) {
        prefs.edit().putString(KEY_NOTIFICATION_MODE, mode.name).apply()
    }

    // --- Resume Positions (videos & long podcasts/audios, cached in memory for O(1) reads) ---

    fun getResumePositions(): Map<String, Long> {
        resumeCache?.let { return HashMap(it) }
        val loaded = linkedMapOf<String, Long>()
        val raw = prefs.getString(KEY_RESUME_JSON, null)
        if (!raw.isNullOrBlank()) {
            try {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optLong(k, 0L)
                    if (v > 0L) loaded[k] = v
                }
            } catch (_: Exception) {
            }
        }
        resumeCache = loaded
        return HashMap(loaded)
    }

    fun getResumePosition(uri: String): Long {
        val cache = resumeCache ?: run {
            getResumePositions()
            resumeCache
        }
        return cache?.get(uri) ?: 0L
    }

    fun saveResumePosition(uri: String, positionMs: Long) {
        if (uri.isBlank()) return
        val map = synchronized(UserPreferences::class.java) {
            val current = resumeCache ?: LinkedHashMap(getResumePositions())
            if (positionMs <= 0L) {
                current.remove(uri)
            } else {
                current.remove(uri)
                current[uri] = positionMs
                while (current.size > MAX_RESUME_ENTRIES) {
                    val firstKey = current.keys.firstOrNull() ?: break
                    current.remove(firstKey)
                }
            }
            resumeCache = current
            LinkedHashMap(current)
        }
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_RESUME_JSON, obj.toString()).apply()
    }

    // --- Saved Google Drive Links ---

    fun getSavedDriveLinks(): List<SavedDriveLink> {
        val raw = prefs.getString(KEY_DRIVE_LINKS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val url = obj.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val isFolder = obj.optBoolean("isFolder", false)
                    add(SavedDriveLink(id = id, name = name, url = url, isFolder = isFolder))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDriveLink(link: SavedDriveLink): List<SavedDriveLink> {
        val current = getSavedDriveLinks()
            .filterNot { it.id == link.id || it.url == link.url }
        val updated = (listOf(link) + current).take(MAX_DRIVE_LINKS)
        persistDriveLinks(updated)
        return updated
    }

    fun removeDriveLink(linkId: String): List<SavedDriveLink> {
        val updated = getSavedDriveLinks().filterNot { it.id == linkId }
        persistDriveLinks(updated)
        removeSyncedDriveCache(linkId)
        return updated
    }

    private fun persistDriveLinks(links: List<SavedDriveLink>) {
        val arr = JSONArray()
        for (item in links) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("name", item.name)
            obj.put("url", item.url)
            obj.put("isFolder", item.isFolder)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_DRIVE_LINKS_JSON, arr.toString()).apply()
    }

    // --- Persisted Synced Drive Folder/File Cache (instant 0ms startup display) ---

    fun getSyncedDriveCaches(): Map<String, SyncedDriveCache> {
        val raw = prefs.getString(KEY_DRIVE_SYNC_CACHE_JSON, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = linkedMapOf<String, SyncedDriveCache>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val linkId = obj.optString("linkId", key)
                val name = obj.optString("name", "Google Drive")
                val sourceUrl = obj.optString("sourceUrl", "")
                val isFolder = obj.optBoolean("isFolder", false)
                val lastSyncedMs = obj.optLong("lastSyncedMs", 0L)

                val subsArr = obj.optJSONArray("subfolders") ?: JSONArray()
                val subs = buildList {
                    for (i in 0 until subsArr.length()) {
                        val s = subsArr.optJSONObject(i) ?: continue
                        add(
                            DriveSubfolder(
                                id = s.optString("id"),
                                name = s.optString("name"),
                                url = s.optString("url")
                            )
                        )
                    }
                }

                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until itemsArr.length()) {
                        val m = itemsArr.optJSONObject(i) ?: continue
                        val uriStr = m.optString("uri").takeIf { it.isNotBlank() } ?: continue
                        val kind = if (m.optString("kind") == MediaKind.AUDIO.name) MediaKind.AUDIO else MediaKind.VIDEO
                        add(
                            LocalMedia(
                                id = m.optLong("id", uriStr.hashCode().toLong()),
                                uri = Uri.parse(uriStr),
                                title = m.optString("title", "Archivo"),
                                artist = m.optString("artist", "Google Drive"),
                                album = m.optString("album", name),
                                albumId = -1L,
                                folderName = m.optString("folderName", name),
                                folderPath = m.optString("folderPath", "Google Drive/$name"),
                                parentFolderName = m.optString("parentFolderName", "Google Drive"),
                                durationMs = m.optLong("durationMs", 0L),
                                sizeBytes = m.optLong("sizeBytes", 0L),
                                mimeType = m.optString("mimeType", if (kind == MediaKind.AUDIO) "audio/*" else "video/*"),
                                extension = m.optString("extension", "MEDIA"),
                                kind = kind
                            )
                        )
                    }
                }

                result[linkId] = SyncedDriveCache(
                    linkId = linkId,
                    name = name,
                    sourceUrl = sourceUrl,
                    isFolder = isFolder,
                    subfolders = subs,
                    items = items,
                    lastSyncedMs = lastSyncedMs
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveSyncedDriveCache(cache: SyncedDriveCache): Map<String, SyncedDriveCache> {
        val current = getSyncedDriveCaches().toMutableMap()
        current[cache.linkId] = cache
        persistSyncedDriveCaches(current)
        return current
    }

    fun removeSyncedDriveCache(linkId: String): Map<String, SyncedDriveCache> {
        val current = getSyncedDriveCaches().toMutableMap()
        current.remove(linkId)
        persistSyncedDriveCaches(current)
        return current
    }

    private fun persistSyncedDriveCaches(caches: Map<String, SyncedDriveCache>) {
        val root = JSONObject()
        caches.forEach { (key, cache) ->
            val obj = JSONObject()
            obj.put("linkId", cache.linkId)
            obj.put("name", cache.name)
            obj.put("sourceUrl", cache.sourceUrl)
            obj.put("isFolder", cache.isFolder)
            obj.put("lastSyncedMs", cache.lastSyncedMs)

            val subsArr = JSONArray()
            cache.subfolders.forEach { s ->
                val so = JSONObject()
                so.put("id", s.id)
                so.put("name", s.name)
                so.put("url", s.url)
                subsArr.put(so)
            }
            obj.put("subfolders", subsArr)

            val itemsArr = JSONArray()
            cache.items.forEach { item ->
                val mo = JSONObject()
                mo.put("id", item.id)
                mo.put("uri", item.uri.toString())
                mo.put("title", item.title)
                mo.put("artist", item.artist)
                mo.put("album", item.album)
                mo.put("folderName", item.folderName)
                mo.put("folderPath", item.folderPath)
                mo.put("parentFolderName", item.parentFolderName)
                mo.put("durationMs", item.durationMs)
                mo.put("sizeBytes", item.sizeBytes)
                mo.put("mimeType", item.mimeType)
                mo.put("extension", item.extension)
                mo.put("kind", item.kind.name)
                itemsArr.put(mo)
            }
            obj.put("items", itemsArr)
            root.put(key, obj)
        }
        prefs.edit().putString(KEY_DRIVE_SYNC_CACHE_JSON, root.toString()).apply()
    }

    // --- Equalizer & Bass Boost ---

    fun getEqConfig(): SavedEqConfig {
        val raw = prefs.getString(KEY_EQ_JSON, null) ?: return SavedEqConfig()
        return try {
            val obj = JSONObject(raw)
            val bandsArr = obj.optJSONArray("bands") ?: JSONArray()
            val bands = buildList {
                for (i in 0 until bandsArr.length()) {
                    add(bandsArr.optInt(i, 0))
                }
            }
            SavedEqConfig(
                enabled = obj.optBoolean("enabled", false),
                presetIndex = obj.optInt("preset", -1),
                bandLevelsMb = bands,
                bassBoostStrength = obj.optInt("bass", 0).coerceIn(0, 1000)
            )
        } catch (_: Exception) {
            SavedEqConfig()
        }
    }

    fun saveEqConfig(config: SavedEqConfig) {
        val obj = JSONObject()
        obj.put("enabled", config.enabled)
        obj.put("preset", config.presetIndex)
        obj.put("bass", config.bassBoostStrength.coerceIn(0, 1000))
        val bandsArr = JSONArray()
        config.bandLevelsMb.forEach { bandsArr.put(it) }
        obj.put("bands", bandsArr)
        prefs.edit().putString(KEY_EQ_JSON, obj.toString()).apply()
    }

    // --- Linked .lrc Lyrics per track ---

    fun getLrcUriForTrack(trackUri: String): String? {
        if (trackUri.isBlank()) return null
        val raw = prefs.getString(KEY_LRC_MAP_JSON, null) ?: return null
        return try {
            JSONObject(raw).optString(trackUri).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun saveLrcUriForTrack(trackUri: String, lrcUri: String) {
        if (trackUri.isBlank() || lrcUri.isBlank()) return
        val obj = try {
            JSONObject(prefs.getString(KEY_LRC_MAP_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        obj.put(trackUri, lrcUri)
        prefs.edit().putString(KEY_LRC_MAP_JSON, obj.toString()).apply()
    }

    // --- Sleep Timer last custom minutes ---

    fun getLastSleepTimerMinutes(): Int = prefs.getInt(KEY_SLEEP_MINUTES, 30).coerceIn(1, 300)

    fun saveLastSleepTimerMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_SLEEP_MINUTES, minutes.coerceIn(1, 300)).apply()
    }

    // --- Recently Played History ---

    fun getRecents(): List<RecentMediaEntry> {
        val raw = prefs.getString(KEY_RECENTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = o.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    add(
                        RecentMediaEntry(
                            uri = uri,
                            title = o.optString("title", "Sin título"),
                            artist = o.optString("artist", ""),
                            album = o.optString("album", ""),
                            extension = o.optString("extension", ""),
                            isVideo = o.optBoolean("isVideo", false),
                            playedAtMs = o.optLong("playedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordRecent(entry: RecentMediaEntry): List<RecentMediaEntry> {
        val updated = (listOf(entry) + getRecents().filterNot { it.uri == entry.uri }).take(MAX_RECENTS)
        persistRecents(updated)
        return updated
    }

    fun clearRecents() {
        prefs.edit().remove(KEY_RECENTS_JSON).apply()
    }

    private fun persistRecents(entries: List<RecentMediaEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            val o = JSONObject()
            o.put("uri", e.uri)
            o.put("title", e.title)
            o.put("artist", e.artist)
            o.put("album", e.album)
            o.put("extension", e.extension)
            o.put("isVideo", e.isVideo)
            o.put("playedAtMs", e.playedAtMs)
            arr.put(o)
        }
        prefs.edit().putString(KEY_RECENTS_JSON, arr.toString()).apply()
    }
}
