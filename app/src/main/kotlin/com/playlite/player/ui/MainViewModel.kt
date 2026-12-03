package com.playlite.player.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.playlite.player.data.DriveLinkResolver
import com.playlite.player.data.DriveResolveResult
import com.playlite.player.data.LibrarySnapshot
import com.playlite.player.data.MediaScanner
import com.playlite.player.data.RecentMediaEntry
import com.playlite.player.data.SavedDriveLink
import com.playlite.player.data.SyncedDriveCache
import com.playlite.player.data.UserPreferences
import com.playlite.player.model.AudioVisualizerStyle
import com.playlite.player.model.FolderViewMode
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.LrcLine
import com.playlite.player.model.LrcParser
import com.playlite.player.model.MediaKind
import com.playlite.player.model.NotificationPersistenceMode
import com.playlite.player.model.UserPlaylist
import com.playlite.player.player.PlaybackManager
import com.playlite.player.player.PlaybackUiState
import com.playlite.player.service.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Bottom navigation order: Música (first) | Videos (second) | Carpetas (third).
 */
enum class LibraryTab(val label: String) {
    MUSIC("Música"),
    VIDEOS("Videos"),
    FOLDERS("Carpetas")
}

/**
 * Intuitive top-level source switcher between local phone storage, all synced Drive links,
 * or a specific synced Drive folder/link.
 */
sealed class MediaSource {
    data object Device : MediaSource()
    data object AllDrive : MediaSource()
    data class DriveLink(val linkId: String) : MediaSource()
}

data class AppUiState(
    val library: LibrarySnapshot = LibrarySnapshot(),
    val isScanning: Boolean = false,
    val selectedTab: LibraryTab = LibraryTab.MUSIC,
    val selectedSource: MediaSource = MediaSource.Device,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    // Folder navigation (Device)
    val selectedFolderPath: String? = null,
    val currentTreePath: String = "",
    // Configurable folder view options
    val folderViewMode: FolderViewMode = FolderViewMode.HIERARCHICAL,
    val showParentFolder: Boolean = true,
    val showOstName: Boolean = true,
    // Favorites
    val favoriteUris: Set<String> = emptySet(),
    val showOnlyFavorites: Boolean = false,
    // Custom playlists
    val playlists: List<UserPlaylist> = emptyList(),
    val showPlaylistsView: Boolean = false,
    val selectedPlaylistId: String? = null,
    // Music folder inclusion/exclusion filter
    val excludedMusicFolders: Set<String> = emptySet(),
    // Audio visualizer mode & synchronized LRC lyrics
    val visualizerStyle: AudioVisualizerStyle = AudioVisualizerStyle.DEFAULT,
    val currentLyrics: List<LrcLine> = emptyList(),
    val currentLyricsName: String = "",
    // Resume positions map (uri -> ms)
    val resumePositions: Map<String, Long> = emptyMap(),
    // Sleep timer default custom minutes
    val lastSleepMinutes: Int = 30,
    // Media notification persistence behavior
    val notificationPersistenceMode: NotificationPersistenceMode = NotificationPersistenceMode.STANDARD,
    // Recently played history (moved inside Settings menu for clean top bar)
    val recentItems: List<RecentMediaEntry> = emptyList(),
    // Google Drive synced sources & folder breadcrumb stack
    val savedDriveLinks: List<SavedDriveLink> = emptyList(),
    val syncedDriveCaches: Map<String, SyncedDriveCache> = emptyMap(),
    val activeDriveFolder: DriveResolveResult.FolderContent? = null,
    val driveFolderStack: List<DriveResolveResult.FolderContent> = emptyList(),
    val isLoadingDrive: Boolean = false,
    val driveError: String? = null,
    // Optional safe Drive Web Preview fallback (title to previewUrl)
    val driveWebPreview: Pair<String, String>? = null,
    // Player & granular permissions (fixes Samsung Android 14-16 video detection)
    val isPlayerOpen: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val hasVideoPermission: Boolean = false,
    val hasPartialVisualPermission: Boolean = false
) {
    val hasAnyMediaPermission: Boolean
        get() = hasAudioPermission || hasVideoPermission || hasPartialVisualPermission
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val userPrefs = UserPreferences(application.applicationContext)
    val playbackManager = PlaybackManager(application.applicationContext)
    val playbackState: StateFlow<PlaybackUiState> = playbackManager.uiState

    private val _appState = MutableStateFlow(
        AppUiState(
            favoriteUris = userPrefs.getFavorites(),
            playlists = userPrefs.getPlaylists(),
            excludedMusicFolders = userPrefs.getExcludedMusicFolders(),
            folderViewMode = userPrefs.getFolderViewMode(),
            showParentFolder = userPrefs.getShowParentFolder(),
            showOstName = userPrefs.getShowOstName(),
            visualizerStyle = userPrefs.getVisualizerStyle(),
            resumePositions = userPrefs.getResumePositions(),
            lastSleepMinutes = userPrefs.getLastSleepTimerMinutes(),
            notificationPersistenceMode = userPrefs.getNotificationPersistenceMode(),
            recentItems = userPrefs.getRecents(),
            savedDriveLinks = userPrefs.getSavedDriveLinks(),
            syncedDriveCaches = userPrefs.getSyncedDriveCaches()
        )
    )
    val appState: StateFlow<AppUiState> = _appState.asStateFlow()

    init {
        playbackManager.connect()
        viewModelScope.launch {
            playbackState
                .map { it.mediaUri }
                .distinctUntilChanged()
                .collect { uri ->
                    loadLinkedLyricsForTrack(uri)
                }
        }
    }

    fun onPermissionsUpdated(
        audioGranted: Boolean,
        videoGranted: Boolean,
        partialVisualGranted: Boolean
    ) {
        val prev = _appState.value
        val newlyGranted = (!prev.hasAudioPermission && audioGranted) ||
            (!prev.hasVideoPermission && videoGranted) ||
            (!prev.hasPartialVisualPermission && partialVisualGranted)

        _appState.update {
            it.copy(
                hasAudioPermission = audioGranted,
                hasVideoPermission = videoGranted,
                hasPartialVisualPermission = partialVisualGranted
            )
        }

        val hasAny = audioGranted || videoGranted || partialVisualGranted
        val needsInitialScan = hasAny && (prev.library.videos.isEmpty() && prev.library.audios.isEmpty())
        val needsVideoRescan = videoGranted && prev.library.videos.isEmpty()
        if (newlyGranted || needsInitialScan || needsVideoRescan) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _appState.update { it.copy(isScanning = true) }
            val snapshot = MediaScanner.scanLibrary(getApplication())
            _appState.update {
                it.copy(
                    library = snapshot,
                    resumePositions = userPrefs.getResumePositions(),
                    isScanning = false
                )
            }
        }
    }

    fun refreshResumePositions() {
        _appState.update {
            it.copy(
                resumePositions = userPrefs.getResumePositions(),
                lastSleepMinutes = userPrefs.getLastSleepTimerMinutes()
            )
        }
    }

    fun selectTab(tab: LibraryTab) {
        _appState.update {
            it.copy(
                selectedTab = tab,
                selectedFolderPath = if (tab != LibraryTab.FOLDERS) null else it.selectedFolderPath,
                showPlaylistsView = if (tab != LibraryTab.MUSIC) false else it.showPlaylistsView,
                selectedPlaylistId = if (tab != LibraryTab.MUSIC) null else it.selectedPlaylistId
            )
        }
    }

    /**
     * Switches intuitively between Phone storage, All synced Drive links, or a specific Drive link/folder.
     * Uses persisted SyncedDriveCache for instant 0ms opening without re-fetching every time!
     */
    fun selectSource(source: MediaSource) {
        when (source) {
            MediaSource.Device -> {
                _appState.update {
                    it.copy(
                        selectedSource = MediaSource.Device,
                        activeDriveFolder = null,
                        driveFolderStack = emptyList(),
                        driveError = null
                    )
                }
            }

            MediaSource.AllDrive -> {
                _appState.update {
                    it.copy(
                        selectedSource = MediaSource.AllDrive,
                        activeDriveFolder = null,
                        driveFolderStack = emptyList(),
                        driveError = null
                    )
                }
            }

            is MediaSource.DriveLink -> {
                val state = _appState.value
                val cached = state.syncedDriveCaches[source.linkId]
                val saved = state.savedDriveLinks.firstOrNull { it.id == source.linkId }
                if (cached != null && cached.isFolder) {
                    val folderContent = DriveResolveResult.FolderContent(
                        folderId = cached.linkId.removePrefix("folder_"),
                        folderName = cached.name,
                        sourceUrl = cached.sourceUrl,
                        subfolders = cached.subfolders,
                        items = cached.items,
                        savedLink = saved ?: SavedDriveLink(cached.linkId, cached.name, cached.sourceUrl, true)
                    )
                    _appState.update {
                        it.copy(
                            selectedSource = source,
                            activeDriveFolder = folderContent,
                            driveFolderStack = emptyList(),
                            driveError = null
                        )
                    }
                } else if (cached != null && !cached.isFolder && cached.items.isNotEmpty()) {
                    _appState.update {
                        it.copy(
                            selectedSource = source,
                            activeDriveFolder = null,
                            driveFolderStack = emptyList(),
                            driveError = null
                        )
                    }
                } else if (saved != null) {
                    _appState.update { it.copy(selectedSource = source) }
                    openDriveLink(saved.url, isSubfolderNavigation = false)
                }
            }
        }
    }

    fun toggleSearch(active: Boolean) {
        _appState.update {
            it.copy(
                isSearchActive = active,
                searchQuery = if (!active) "" else it.searchQuery
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _appState.update { it.copy(searchQuery = query) }
    }

    // --- Folder navigation & configurable folder view ---

    fun openFolder(path: String?) {
        _appState.update { it.copy(selectedFolderPath = path) }
    }

    fun navigateTreeTo(path: String) {
        _appState.update { it.copy(currentTreePath = path) }
    }

    fun navigateTreeUp() {
        _appState.update { state ->
            val current = state.currentTreePath
            if (current.isBlank()) {
                state
            } else {
                val parent = current.substringBeforeLast('/', "")
                state.copy(currentTreePath = parent)
            }
        }
    }

    fun setFolderViewMode(mode: FolderViewMode) {
        userPrefs.saveFolderViewMode(mode)
        _appState.update {
            it.copy(
                folderViewMode = mode,
                selectedFolderPath = null,
                currentTreePath = ""
            )
        }
    }

    fun setShowParentFolder(show: Boolean) {
        userPrefs.saveShowParentFolder(show)
        _appState.update { it.copy(showParentFolder = show) }
    }

    fun setShowOstName(show: Boolean) {
        userPrefs.saveShowOstName(show)
        _appState.update { it.copy(showOstName = show) }
    }

    // --- Favorites ---

    fun toggleFavorite(uriString: String) {
        if (uriString.isBlank()) return
        val updated = _appState.value.favoriteUris.toMutableSet()
        if (!updated.add(uriString)) {
            updated.remove(uriString)
        }
        userPrefs.saveFavorites(updated)
        _appState.update { it.copy(favoriteUris = updated) }
    }

    fun toggleFavoritesFilter() {
        _appState.update {
            it.copy(
                showOnlyFavorites = !it.showOnlyFavorites,
                showPlaylistsView = false,
                selectedPlaylistId = null
            )
        }
    }

    // --- Custom Playlists ---

    fun togglePlaylistsView(show: Boolean) {
        _appState.update {
            it.copy(
                showPlaylistsView = show,
                selectedPlaylistId = if (!show) null else it.selectedPlaylistId,
                showOnlyFavorites = if (show) false else it.showOnlyFavorites
            )
        }
    }

    fun openPlaylist(playlistId: String?) {
        _appState.update {
            it.copy(
                showPlaylistsView = true,
                selectedPlaylistId = playlistId
            )
        }
    }

    fun createPlaylist(name: String, initialUri: String? = null) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val newPlaylist = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            itemUris = if (!initialUri.isNullOrBlank()) listOf(initialUri) else emptyList()
        )
        val updated = _appState.value.playlists + newPlaylist
        userPrefs.savePlaylists(updated)
        _appState.update { it.copy(playlists = updated) }
    }

    fun deletePlaylist(playlistId: String) {
        val updated = _appState.value.playlists.filterNot { it.id == playlistId }
        userPrefs.savePlaylists(updated)
        _appState.update {
            it.copy(
                playlists = updated,
                selectedPlaylistId = if (it.selectedPlaylistId == playlistId) null else it.selectedPlaylistId
            )
        }
    }

    fun toggleItemInPlaylist(playlistId: String, uri: String) {
        if (uri.isBlank()) return
        val updated = _appState.value.playlists.map { pl ->
            if (pl.id != playlistId) pl
            else {
                val mutable = pl.itemUris.toMutableList()
                if (uri in mutable) mutable.remove(uri) else mutable.add(uri)
                pl.copy(itemUris = mutable)
            }
        }
        userPrefs.savePlaylists(updated)
        _appState.update { it.copy(playlists = updated) }
    }

    fun resolvePlaylistItems(playlist: UserPlaylist): List<LocalMedia> {
        val driveItems = _appState.value.syncedDriveCaches.values.flatMap { it.items }
        val allByUri = (_appState.value.library.audios + _appState.value.library.videos + driveItems)
            .associateBy { it.uri.toString() }
        return playlist.itemUris.mapNotNull { allByUri[it] }
    }

    // --- Music folder inclusion/exclusion filter ---

    fun setMusicFolderIncluded(folderPath: String, included: Boolean) {
        val updated = _appState.value.excludedMusicFolders.toMutableSet()
        if (included) {
            updated.remove(folderPath)
        } else {
            updated.add(folderPath)
        }
        userPrefs.saveExcludedMusicFolders(updated)
        _appState.update { it.copy(excludedMusicFolders = updated) }
    }

    fun includeAllMusicFolders() {
        userPrefs.saveExcludedMusicFolders(emptySet())
        _appState.update { it.copy(excludedMusicFolders = emptySet()) }
    }

    fun excludeAllMusicFolders() {
        val allPaths = _appState.value.library.musicFolders.map { it.path }.toSet()
        userPrefs.saveExcludedMusicFolders(allPaths)
        _appState.update { it.copy(excludedMusicFolders = allPaths) }
    }

    // --- Audio visualizer & Synchronized .lrc Lyrics ---

    fun setVisualizerStyle(style: AudioVisualizerStyle) {
        userPrefs.saveVisualizerStyle(style)
        _appState.update { it.copy(visualizerStyle = style) }
    }

    private fun loadLinkedLyricsForTrack(trackUri: String) {
        if (trackUri.isBlank()) {
            _appState.update { it.copy(currentLyrics = emptyList(), currentLyricsName = "") }
            return
        }
        val savedLrcUri = userPrefs.getLrcUriForTrack(trackUri)
        if (savedLrcUri.isNullOrBlank()) {
            _appState.update { it.copy(currentLyrics = emptyList(), currentLyricsName = "") }
            return
        }
        viewModelScope.launch {
            val (lines, name) = readLrcUri(Uri.parse(savedLrcUri))
            _appState.update { it.copy(currentLyrics = lines, currentLyricsName = name) }
        }
    }

    fun attachLrcFile(trackUri: String, lrcUri: Uri) {
        if (trackUri.isBlank()) return
        userPrefs.saveLrcUriForTrack(trackUri, lrcUri.toString())
        viewModelScope.launch {
            val (lines, name) = readLrcUri(lrcUri)
            _appState.update {
                it.copy(
                    currentLyrics = lines,
                    currentLyricsName = name,
                    visualizerStyle = AudioVisualizerStyle.LYRICS
                )
            }
            userPrefs.saveVisualizerStyle(AudioVisualizerStyle.LYRICS)
        }
    }

    private suspend fun readLrcUri(uri: Uri): Pair<List<LrcLine>, String> = withContext(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val name = queryDisplayName(uri) ?: "Letras.lrc"
        val raw = try {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
        if (raw.isNullOrBlank()) {
            emptyList<LrcLine>() to ""
        } else {
            LrcParser.parse(raw) to name
        }
    }

    // --- External subtitles (.srt / .ass / .vtt) ---

    fun attachExternalSubtitle(subtitleUri: Uri) {
        val name = queryDisplayName(subtitleUri) ?: "Subtítulo externo.srt"
        playbackManager.attachExternalSubtitle(subtitleUri, name)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }

    // --- Playback actions ---

    fun openPlayer() {
        if (playbackState.value.hasActiveMedia) {
            _appState.update { it.copy(isPlayerOpen = true) }
        }
    }

    fun minimizePlayer() {
        refreshResumePositions()
        _appState.update { it.copy(isPlayerOpen = false) }
    }

    fun playFromList(items: List<LocalMedia>, index: Int) {
        if (items.isEmpty()) return
        val safeIdx = index.coerceIn(0, items.lastIndex)
        recordRecentItem(items[safeIdx])
        playbackManager.playQueue(items, safeIdx, autoResume = true)
        _appState.update { it.copy(isPlayerOpen = true, driveWebPreview = null) }
    }

    fun shuffleItems(items: List<LocalMedia>) {
        if (items.isEmpty()) return
        val shuffled = items.shuffled()
        recordRecentItem(shuffled.first())
        playbackManager.playQueue(shuffled, 0, autoResume = false)
        _appState.update { it.copy(isPlayerOpen = true, driveWebPreview = null) }
    }

    fun playExternalUri(uri: Uri, mimeType: String? = null) {
        val item = MediaScanner.resolveExternalUri(getApplication(), uri, mimeType)
        recordRecentItem(item)
        playbackManager.playSingle(item, autoResume = true)
        _appState.update { it.copy(isPlayerOpen = true, driveWebPreview = null) }
    }

    fun playRecent(entry: RecentMediaEntry) {
        val item = LocalMedia(
            id = entry.uri.hashCode().toLong(),
            uri = Uri.parse(entry.uri),
            title = entry.title,
            artist = entry.artist.ifBlank { if (entry.isVideo) "Video" else "Audio" },
            album = entry.album,
            folderName = "Recientes",
            folderPath = "Recientes",
            durationMs = 0L,
            sizeBytes = 0L,
            mimeType = if (entry.isVideo) "video/*" else "audio/*",
            extension = entry.extension,
            kind = if (entry.isVideo) MediaKind.VIDEO else MediaKind.AUDIO
        )
        recordRecentItem(item)
        playbackManager.playSingle(item, autoResume = true)
        _appState.update { it.copy(isPlayerOpen = true, driveWebPreview = null) }
    }

    fun clearRecents() {
        userPrefs.clearRecents()
        _appState.update { it.copy(recentItems = emptyList()) }
    }

    private fun recordRecentItem(item: LocalMedia) {
        val updated = userPrefs.recordRecent(
            RecentMediaEntry(
                uri = item.uri.toString(),
                title = item.title,
                artist = item.artist,
                album = item.album,
                extension = item.extension,
                isVideo = item.kind == MediaKind.VIDEO
            )
        )
        _appState.update { it.copy(recentItems = updated) }
    }

    fun openDriveWebPreview(title: String, fileId: String) {
        playbackManager.stopAndClear()
        val previewUrl = DriveLinkResolver.buildDrivePreviewUrl(fileId)
        _appState.update { it.copy(driveWebPreview = title to previewUrl, isPlayerOpen = false) }
    }

    fun closeDriveWebPreview() {
        _appState.update { it.copy(driveWebPreview = null) }
    }

    // --- Google Drive link & synced folder browser ---

    fun openDriveLink(
        rawUrl: String,
        isSubfolderNavigation: Boolean = false,
        forceNetworkRefresh: Boolean = false,
        onResolved: () -> Unit = {}
    ) {
        // Fast path: if navigating into a Drive subfolder already in cache and not forcing refresh, open in 0ms!
        if (isSubfolderNavigation && !forceNetworkRefresh) {
            val parsed = DriveLinkResolver.parseLink(rawUrl)
            if (parsed.type == DriveLinkResolver.LinkType.DRIVE_FOLDER) {
                val cached = _appState.value.syncedDriveCaches["folder_${parsed.id}"]
                if (cached != null) {
                    val folderContent = DriveResolveResult.FolderContent(
                        folderId = parsed.id,
                        folderName = cached.name,
                        sourceUrl = cached.sourceUrl,
                        subfolders = cached.subfolders,
                        items = cached.items,
                        savedLink = SavedDriveLink(cached.linkId, cached.name, cached.sourceUrl, true)
                    )
                    _appState.update { state ->
                        val nextStack = if (state.activeDriveFolder != null) {
                            state.driveFolderStack + state.activeDriveFolder
                        } else state.driveFolderStack
                        state.copy(
                            activeDriveFolder = folderContent,
                            driveFolderStack = nextStack,
                            driveError = null
                        )
                    }
                    onResolved()
                    return
                }
            }
        }

        viewModelScope.launch {
            _appState.update { it.copy(isLoadingDrive = true, driveError = null) }
            when (val result = DriveLinkResolver.resolve(rawUrl)) {
                is DriveResolveResult.SingleMedia -> {
                    val saved = userPrefs.saveDriveLink(result.savedLink)
                    val cache = SyncedDriveCache(
                        linkId = result.savedLink.id,
                        name = result.savedLink.name,
                        sourceUrl = result.savedLink.url,
                        isFolder = false,
                        subfolders = emptyList(),
                        items = listOf(result.item)
                    )
                    val caches = userPrefs.saveSyncedDriveCache(cache)
                    _appState.update {
                        it.copy(
                            isLoadingDrive = false,
                            driveError = null,
                            savedDriveLinks = saved,
                            syncedDriveCaches = caches,
                            selectedSource = MediaSource.DriveLink(result.savedLink.id),
                            isPlayerOpen = true
                        )
                    }
                    playbackManager.playSingle(result.item, autoResume = true)
                    recordRecentItem(result.item)
                    onResolved()
                }

                is DriveResolveResult.FolderContent -> {
                    val saved = if (!isSubfolderNavigation) {
                        userPrefs.saveDriveLink(result.savedLink)
                    } else {
                        _appState.value.savedDriveLinks
                    }
                    val cache = SyncedDriveCache(
                        linkId = result.savedLink.id,
                        name = result.folderName,
                        sourceUrl = result.sourceUrl,
                        isFolder = true,
                        subfolders = result.subfolders,
                        items = result.items
                    )
                    val caches = userPrefs.saveSyncedDriveCache(cache)
                    _appState.update { state ->
                        val nextStack = if (isSubfolderNavigation && state.activeDriveFolder != null && !forceNetworkRefresh) {
                            state.driveFolderStack + state.activeDriveFolder
                        } else if (forceNetworkRefresh) {
                            state.driveFolderStack
                        } else {
                            emptyList()
                        }
                        val nextSource = if (!isSubfolderNavigation && !forceNetworkRefresh) {
                            MediaSource.DriveLink(result.savedLink.id)
                        } else {
                            state.selectedSource
                        }
                        state.copy(
                            isLoadingDrive = false,
                            driveError = null,
                            savedDriveLinks = saved,
                            syncedDriveCaches = caches,
                            selectedSource = nextSource,
                            activeDriveFolder = result,
                            driveFolderStack = nextStack
                        )
                    }
                    onResolved()
                }

                is DriveResolveResult.Error -> {
                    _appState.update {
                        it.copy(
                            isLoadingDrive = false,
                            driveError = result.message
                        )
                    }
                }
            }
        }
    }

    fun resyncActiveDriveFolder() {
        val current = _appState.value.activeDriveFolder
        if (current != null) {
            openDriveLink(current.sourceUrl, isSubfolderNavigation = false, forceNetworkRefresh = true)
            return
        }
        // If on AllDrive or a single saved link, resync all saved links sequentially
        val links = _appState.value.savedDriveLinks
        if (links.isEmpty()) return
        viewModelScope.launch {
            _appState.update { it.copy(isLoadingDrive = true, driveError = null) }
            var caches = _appState.value.syncedDriveCaches
            for (link in links) {
                when (val res = DriveLinkResolver.resolve(link.url)) {
                    is DriveResolveResult.FolderContent -> {
                        caches = userPrefs.saveSyncedDriveCache(
                            SyncedDriveCache(
                                linkId = link.id,
                                name = res.folderName,
                                sourceUrl = res.sourceUrl,
                                isFolder = true,
                                subfolders = res.subfolders,
                                items = res.items
                            )
                        )
                    }
                    is DriveResolveResult.SingleMedia -> {
                        caches = userPrefs.saveSyncedDriveCache(
                            SyncedDriveCache(
                                linkId = link.id,
                                name = res.savedLink.name,
                                sourceUrl = res.savedLink.url,
                                isFolder = false,
                                subfolders = emptyList(),
                                items = listOf(res.item)
                            )
                        )
                    }
                    is DriveResolveResult.Error -> Unit
                }
            }
            _appState.update { it.copy(isLoadingDrive = false, syncedDriveCaches = caches) }
        }
    }

    fun jumpToDriveBreadcrumb(index: Int) {
        _appState.update { state ->
            val fullTrail = state.driveFolderStack + listOfNotNull(state.activeDriveFolder)
            if (index !in fullTrail.indices) return@update state
            state.copy(
                activeDriveFolder = fullTrail[index],
                driveFolderStack = fullTrail.take(index)
            )
        }
    }

    fun navigateDriveFolderBack() {
        _appState.update { state ->
            if (state.driveFolderStack.isNotEmpty()) {
                val parent = state.driveFolderStack.last()
                state.copy(
                    activeDriveFolder = parent,
                    driveFolderStack = state.driveFolderStack.dropLast(1)
                )
            } else {
                state.copy(
                    activeDriveFolder = null,
                    driveFolderStack = emptyList(),
                    selectedSource = MediaSource.Device
                )
            }
        }
    }

    fun removeSavedDriveLink(linkId: String) {
        val updatedLinks = userPrefs.removeDriveLink(linkId)
        val updatedCaches = userPrefs.getSyncedDriveCaches()
        _appState.update { state ->
            val currentSource = state.selectedSource
            val resetSource = currentSource is MediaSource.DriveLink && currentSource.linkId == linkId
            state.copy(
                savedDriveLinks = updatedLinks,
                syncedDriveCaches = updatedCaches,
                selectedSource = if (resetSource) MediaSource.Device else state.selectedSource,
                activeDriveFolder = if (resetSource) null else state.activeDriveFolder,
                driveFolderStack = if (resetSource) emptyList() else state.driveFolderStack
            )
        }
    }

    fun clearDriveError() {
        _appState.update { it.copy(driveError = null) }
    }

    fun setNotificationPersistenceMode(mode: NotificationPersistenceMode) {
        userPrefs.saveNotificationPersistenceMode(mode)
        _appState.update { it.copy(notificationPersistenceMode = mode) }
        PlaybackService.notifyModeChanged(mode)
    }

    override fun onCleared() {
        playbackManager.release()
        super.onCleared()
    }
}
