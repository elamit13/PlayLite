package com.playlite.player.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.playlite.player.data.DriveResolveResult
import com.playlite.player.data.ThumbnailCache
import com.playlite.player.model.FolderHierarchyBuilder
import com.playlite.player.model.FolderTreeNode
import com.playlite.player.model.FolderViewMode
import com.playlite.player.model.FormatUtils
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.MediaFolder
import com.playlite.player.model.MediaKind
import com.playlite.player.model.UserPlaylist
import com.playlite.player.player.PlaybackUiState
import com.playlite.player.player.SleepTimerState
import com.playlite.player.ui.components.CreatePlaylistDialog
import com.playlite.player.ui.components.PlayLiteIcons
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    appState: AppUiState,
    playbackState: PlaybackUiState,
    sleepTimerState: SleepTimerState,
    eqEnabled: Boolean,
    onSelectTab: (LibraryTab) -> Unit,
    onSelectSource: (MediaSource) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onNavigateTreeTo: (String) -> Unit,
    onNavigateTreeUp: () -> Unit,
    onSetFolderViewMode: (FolderViewMode) -> Unit,
    onSetShowParentFolder: (Boolean) -> Unit,
    onSetShowOstName: (Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onTogglePlaylistsView: (Boolean) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onRequestAddToPlaylist: (LocalMedia) -> Unit,
    resolvePlaylistItems: (UserPlaylist) -> List<LocalMedia>,
    onSetMusicFolderIncluded: (String, Boolean) -> Unit,
    onIncludeAllMusicFolders: () -> Unit,
    onExcludeAllMusicFolders: () -> Unit,
    onOpenDriveDialog: () -> Unit,
    onOpenDriveSubfolder: (String) -> Unit,
    onJumpDriveBreadcrumb: (Int) -> Unit,
    onNavigateDriveBack: () -> Unit,
    onResyncDrive: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPlayFromList: (List<LocalMedia>, Int) -> Unit,
    onShuffleItems: (List<LocalMedia>) -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onStopPlayback: () -> Unit
) {
    var showMusicFoldersDialog by remember { mutableStateOf(false) }
    var showFolderViewConfigDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val isInsideTreeFolder = appState.selectedTab == LibraryTab.FOLDERS &&
        appState.folderViewMode == FolderViewMode.HIERARCHICAL &&
        appState.currentTreePath.isNotBlank()
    val isInsideFlatFolder = appState.selectedTab == LibraryTab.FOLDERS &&
        appState.folderViewMode == FolderViewMode.FLAT &&
        appState.selectedFolderPath != null
    val isInsidePlaylistDetail = appState.selectedTab == LibraryTab.MUSIC &&
        appState.showPlaylistsView &&
        appState.selectedPlaylistId != null
    val activeDriveFolder = appState.activeDriveFolder

    BackHandler(enabled = appState.isSearchActive || activeDriveFolder != null || isInsideTreeFolder || isInsideFlatFolder || isInsidePlaylistDetail) {
        when {
            appState.isSearchActive -> onToggleSearch(false)
            activeDriveFolder != null -> onNavigateDriveBack()
            isInsidePlaylistDetail -> onOpenPlaylist(null)
            isInsideTreeFolder -> onNavigateTreeUp()
            isInsideFlatFolder -> onOpenFolder(null)
        }
    }

    // Pre-index library + synced Drive items once by URI for O(1) playlist lookup
    val allDriveItems = remember(appState.syncedDriveCaches, appState.savedDriveLinks) {
        val topLinkIds = appState.savedDriveLinks.map { it.id }.toSet()
        val prioritized = appState.syncedDriveCaches
            .filterKeys { it in topLinkIds || appState.syncedDriveCaches.size == 1 }
            .values
            .flatMap { it.items }
        val extra = appState.syncedDriveCaches.values.flatMap { it.items }
        (prioritized + extra).distinctBy { it.uri.toString() }
    }
    val allDriveVideos = remember(allDriveItems) {
        allDriveItems.filter { it.kind == MediaKind.VIDEO }
    }
    val allDriveAudios = remember(allDriveItems) {
        allDriveItems.filter { it.kind == MediaKind.AUDIO }
    }
    val mediaByUri = remember(appState.library, allDriveItems) {
        (appState.library.audios + appState.library.videos + allDriveItems)
            .associateBy { it.uri.toString() }
    }

    val selectedFlatFolder = remember(appState.selectedFolderPath, appState.library.folders) {
        appState.library.folders.firstOrNull { it.path == appState.selectedFolderPath }
    }

    val currentTreeNode = remember(appState.currentTreePath, appState.library.folderTree) {
        FolderHierarchyBuilder.findNodeByPath(appState.library.folderTree, appState.currentTreePath)
    }

    val selectedPlaylist = remember(appState.selectedPlaylistId, appState.playlists) {
        appState.playlists.firstOrNull { it.id == appState.selectedPlaylistId }
    }

    Scaffold(
        topBar = {
            if (appState.isSearchActive) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = appState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Buscar música, OST o videos...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { onToggleSearch(false) }) {
                            Icon(PlayLiteIcons.ArrowBack, contentDescription = "Cerrar búsqueda")
                        }
                    },
                    actions = {
                        if (appState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(PlayLiteIcons.Close, contentDescription = "Limpiar")
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        when {
                            activeDriveFolder != null -> {
                                Column {
                                    Text(
                                        text = activeDriveFolder.folderName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val countParts = buildList {
                                        if (activeDriveFolder.subfolders.isNotEmpty()) {
                                            add("${activeDriveFolder.subfolders.size} carpetas")
                                        }
                                        if (activeDriveFolder.items.isNotEmpty()) {
                                            add("${activeDriveFolder.items.size} archivos")
                                        }
                                    }
                                    Text(
                                        text = "Google Drive • ${countParts.joinToString(" • ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            isInsidePlaylistDetail && selectedPlaylist != null -> {
                                Column {
                                    Text(
                                        text = selectedPlaylist.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Lista • ${selectedPlaylist.itemUris.size} pista${if (selectedPlaylist.itemUris.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            isInsideFlatFolder && selectedFlatFolder != null -> {
                                Column {
                                    Text(
                                        text = selectedFlatFolder.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        append("${selectedFlatFolder.items.size} archivos")
                                        if (appState.showParentFolder && selectedFlatFolder.parentFolderName.isNotBlank()) {
                                            append(" • En: ${selectedFlatFolder.parentFolderName}")
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            isInsideTreeFolder -> {
                                Column {
                                    Text(
                                        text = currentTreeNode.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (appState.showParentFolder && currentTreeNode.parentName.isNotBlank()) {
                                            append("En: ${currentTreeNode.parentName}")
                                        }
                                        if (appState.showOstName && currentTreeNode.ostName.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append("OST: ${currentTreeNode.ostName}")
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = "PlayLite",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        when {
                            activeDriveFolder != null -> {
                                IconButton(onClick = onNavigateDriveBack) {
                                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Volver de Drive")
                                }
                            }
                            isInsidePlaylistDetail -> {
                                IconButton(onClick = { onOpenPlaylist(null) }) {
                                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Volver a listas")
                                }
                            }
                            isInsideFlatFolder -> {
                                IconButton(onClick = { onOpenFolder(null) }) {
                                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Volver a carpetas")
                                }
                            }
                            isInsideTreeFolder -> {
                                IconButton(onClick = onNavigateTreeUp) {
                                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Subir carpeta")
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { onToggleSearch(true) }) {
                            Icon(PlayLiteIcons.Search, contentDescription = "Buscar")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                PlayLiteIcons.Settings,
                                contentDescription = "Ajustes",
                                tint = if (sleepTimerState.isActive || eqEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            Column {
                if (playbackState.hasActiveMedia) {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        sleepTimerState = sleepTimerState,
                        onOpenPlayer = onOpenPlayer,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onClose = onStopPlayback
                    )
                }
                NavigationBar {
                    LibraryTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            LibraryTab.MUSIC -> PlayLiteIcons.MusicNote
                            LibraryTab.VIDEOS -> PlayLiteIcons.VideoLibrary
                            LibraryTab.FOLDERS -> PlayLiteIcons.Folder
                        }
                        NavigationBarItem(
                            selected = appState.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (appState.isScanning || appState.isLoadingDrive) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Intuitive 1-tap Source Switcher: Celular | Todo Drive | Saved Drive links | + Drive
            SourceSwitcherBar(
                selectedSource = appState.selectedSource,
                savedDriveLinks = appState.savedDriveLinks,
                onSelectSource = onSelectSource,
                onOpenDriveDialog = onOpenDriveDialog
            )

            // Active synced Drive folder view (with full interactive breadcrumb path!)
            if (activeDriveFolder != null) {
                val query = appState.searchQuery.trim().lowercase(Locale.ROOT)
                val fullTrail = remember(appState.driveFolderStack, activeDriveFolder) {
                    appState.driveFolderStack + activeDriveFolder
                }
                DriveBreadcrumbBar(
                    trail = fullTrail,
                    onJumpToIndex = onJumpDriveBreadcrumb,
                    onResync = onResyncDrive
                )
                DriveFolderContentView(
                    folder = activeDriveFolder,
                    query = query,
                    resumePositions = appState.resumePositions,
                    favoriteUris = appState.favoriteUris,
                    showOstName = appState.showOstName,
                    onOpenSubfolder = onOpenDriveSubfolder,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = onRequestAddToPlaylist,
                    onPlayFromList = onPlayFromList,
                    onShuffleItems = onShuffleItems
                )
            } else if (appState.selectedSource is MediaSource.DriveLink) {
                // Single synced Drive file (non-folder) view
                val linkId = appState.selectedSource.linkId
                val cached = appState.syncedDriveCaches[linkId]
                val items = cached?.items.orEmpty()
                if (items.isEmpty()) {
                    EmptyState(
                        message = "Sincronizando contenido del enlace de Google Drive...",
                        onOpenFilePicker = onResyncDrive
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        itemsIndexed(items, key = { _, item -> "drv_single_${item.uri}" }) { index, item ->
                            if (item.kind == MediaKind.VIDEO) {
                                VideoRow(
                                    item = item,
                                    resumeMs = appState.resumePositions[item.uri.toString()] ?: 0L,
                                    isFavorite = item.uri.toString() in appState.favoriteUris,
                                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                    onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                    onClick = { onPlayFromList(items, index) }
                                )
                            } else {
                                AudioRow(
                                    item = item,
                                    showOstName = appState.showOstName,
                                    isFavorite = item.uri.toString() in appState.favoriteUris,
                                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                    onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                    onClick = { onPlayFromList(items, index) }
                                )
                            }
                        }
                    }
                }
            } else if (appState.selectedSource == MediaSource.AllDrive) {
                // All synced Google Drive content integrated directly in Music / Videos / Folders tabs!
                val query = appState.searchQuery.trim().lowercase(Locale.ROOT)
                AllDriveContentView(
                    selectedTab = appState.selectedTab,
                    savedDriveLinks = appState.savedDriveLinks,
                    syncedDriveCaches = appState.syncedDriveCaches,
                    driveAudios = allDriveAudios,
                    driveVideos = allDriveVideos,
                    query = query,
                    resumePositions = appState.resumePositions,
                    favoriteUris = appState.favoriteUris,
                    showOstName = appState.showOstName,
                    onSelectDriveLink = { linkId -> onSelectSource(MediaSource.DriveLink(linkId)) },
                    onResyncDrive = onResyncDrive,
                    onOpenDriveDialog = onOpenDriveDialog,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = onRequestAddToPlaylist,
                    onPlayFromList = onPlayFromList,
                    onShuffleItems = onShuffleItems
                )
            } else if (!appState.hasAnyMediaPermission) {
                PermissionCard(
                    title = "Permiso para leer música y videos",
                    description = "PlayLite no tiene anuncios ni rastreadores. Concede permiso para listar los videos y música de tu celular.",
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onOpenFilePicker = onOpenFilePicker,
                    onOpenDriveDialog = onOpenDriveDialog
                )
            } else {
                val query = appState.searchQuery.trim().lowercase(Locale.ROOT)
                when (appState.selectedTab) {
                    LibraryTab.MUSIC -> {
                        val folderFiltered = remember(appState.library.audios, appState.excludedMusicFolders) {
                            if (appState.excludedMusicFolders.isEmpty()) {
                                appState.library.audios
                            } else {
                                appState.library.audios.filterNot {
                                    it.folderPath in appState.excludedMusicFolders
                                }
                            }
                        }
                        val favCount = remember(folderFiltered, appState.favoriteUris) {
                            folderFiltered.count { it.uri.toString() in appState.favoriteUris }
                        }

                        // Action bar (hidden when inside a specific playlist detail)
                        if (!isInsidePlaylistDetail) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = appState.showOnlyFavorites && !appState.showPlaylistsView,
                                    onClick = onToggleFavoritesFilter,
                                    label = { Text("Favoritos ($favCount)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (appState.showOnlyFavorites && !appState.showPlaylistsView) {
                                                PlayLiteIcons.Favorite
                                            } else {
                                                PlayLiteIcons.FavoriteBorder
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )

                                FilterChip(
                                    selected = appState.showPlaylistsView,
                                    onClick = { onTogglePlaylistsView(!appState.showPlaylistsView) },
                                    label = { Text("Listas (${appState.playlists.size})") },
                                    leadingIcon = {
                                        Icon(
                                            PlayLiteIcons.PlaylistPlay,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                )

                                val totalFolders = appState.library.musicFolders.size
                                val excludedCount = appState.library.musicFolders.count {
                                    it.path in appState.excludedMusicFolders
                                }
                                val includedCount = (totalFolders - excludedCount).coerceAtLeast(0)
                                FilterChip(
                                    selected = excludedCount > 0,
                                    onClick = { showMusicFoldersDialog = true },
                                    label = {
                                        Text(
                                            if (excludedCount > 0) {
                                                "Carpetas ($includedCount/$totalFolders)"
                                            } else {
                                                "Carpetas"
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            PlayLiteIcons.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }

                        if (appState.showPlaylistsView) {
                            if (selectedPlaylist != null) {
                                val playlistTracks = remember(selectedPlaylist, appState.library, query) {
                                    val resolved = resolvePlaylistItems(selectedPlaylist)
                                    if (query.isEmpty()) resolved
                                    else resolved.filter {
                                        it.title.lowercase(Locale.ROOT).contains(query) ||
                                            it.artist.lowercase(Locale.ROOT).contains(query) ||
                                            it.album.lowercase(Locale.ROOT).contains(query)
                                    }
                                }
                                if (playlistTracks.isEmpty()) {
                                    EmptyState(
                                        message = "Esta lista está vacía. Usa el botón +Lista en cualquier canción o video para añadirlo.",
                                        onOpenFilePicker = onOpenFilePicker
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = 12.dp)
                                    ) {
                                        item(key = "pl_actions") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilledTonalButton(onClick = { onPlayFromList(playlistTracks, 0) }) {
                                                    Icon(PlayLiteIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Reproducir")
                                                }
                                                FilledTonalButton(onClick = { onShuffleItems(playlistTracks) }) {
                                                    Icon(PlayLiteIcons.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Aleatorio")
                                                }
                                            }
                                        }
                                        itemsIndexed(
                                            items = playlistTracks,
                                            key = { _, item -> "pl_${selectedPlaylist.id}_${item.uri}" }
                                        ) { index, item ->
                                            if (item.kind == MediaKind.VIDEO) {
                                                VideoRow(
                                                    item = item,
                                                    resumeMs = appState.resumePositions[item.uri.toString()] ?: 0L,
                                                    isFavorite = item.uri.toString() in appState.favoriteUris,
                                                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                    onAddToPlaylist = { onRemoveFromPlaylist(selectedPlaylist.id, item.uri.toString()) },
                                                    isRemoveAction = true,
                                                    onClick = { onPlayFromList(playlistTracks, index) }
                                                )
                                            } else {
                                                AudioRow(
                                                    item = item,
                                                    showOstName = appState.showOstName,
                                                    isFavorite = item.uri.toString() in appState.favoriteUris,
                                                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                    onAddToPlaylist = { onRemoveFromPlaylist(selectedPlaylist.id, item.uri.toString()) },
                                                    isRemoveAction = true,
                                                    onClick = { onPlayFromList(playlistTracks, index) }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Playlists overview
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    item(key = "new_playlist_btn") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Tus listas personalizadas",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FilledTonalButton(onClick = { showCreatePlaylistDialog = true }) {
                                                Icon(PlayLiteIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Nueva lista")
                                            }
                                        }
                                    }

                                    if (appState.playlists.isEmpty()) {
                                        item(key = "empty_playlists") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(32.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Aún no has creado listas. Toca \"Nueva lista\" o usa el botón +Lista en cualquier canción.",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = appState.playlists,
                                            key = { _, pl -> pl.id }
                                        ) { _, pl ->
                                            val plItems = remember(pl.itemUris, mediaByUri) {
                                                pl.itemUris.mapNotNull { mediaByUri[it] }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onOpenPlaylist(pl.id) }
                                                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        PlayLiteIcons.PlaylistPlay,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = pl.name,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${plItems.size} pista${if (plItems.size == 1) "" else "s"}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (plItems.isNotEmpty()) {
                                                    IconButton(onClick = { onPlayFromList(plItems, 0) }) {
                                                        Icon(PlayLiteIcons.Play, contentDescription = "Reproducir lista")
                                                    }
                                                }
                                                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                                    Icon(
                                                        PlayLiteIcons.Delete,
                                                        contentDescription = "Eliminar lista",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Standard Music list (all / favorites / folder-filtered)
                            val filtered = remember(folderFiltered, query, appState.showOnlyFavorites, appState.favoriteUris) {
                                folderFiltered.filter { item ->
                                    val matchesFav = !appState.showOnlyFavorites ||
                                        (item.uri.toString() in appState.favoriteUris)
                                    val matchesQuery = query.isEmpty() ||
                                        item.title.lowercase(Locale.ROOT).contains(query) ||
                                        item.artist.lowercase(Locale.ROOT).contains(query) ||
                                        item.album.lowercase(Locale.ROOT).contains(query) ||
                                        item.folderName.lowercase(Locale.ROOT).contains(query) ||
                                        item.extension.lowercase(Locale.ROOT).contains(query)
                                    matchesFav && matchesQuery
                                }
                            }

                            if (filtered.isEmpty() && !appState.isScanning) {
                                EmptyState(
                                    message = when {
                                        appState.showOnlyFavorites -> "Aún no tienes canciones en Favoritos. Toca el corazón en cualquier canción para agregarla."
                                        appState.excludedMusicFolders.isNotEmpty() && appState.library.audios.isNotEmpty() ->
                                            "Todas las carpetas de música están ocultas por el filtro. Toca \"Carpetas\" para activarlas."
                                        query.isNotEmpty() -> "Sin resultados para \"$query\"."
                                        else -> "No se encontró música o audios en el dispositivo."
                                    },
                                    onOpenFilePicker = onOpenFilePicker
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                    if (filtered.size > 1) {
                                        item(key = "music_shuffle_row") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${filtered.size} canciones",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                FilledTonalButton(
                                                    onClick = { onShuffleItems(filtered) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(PlayLiteIcons.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Aleatorio")
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        items = filtered,
                                        key = { _, item -> "a_${item.id}" }
                                    ) { index, item ->
                                        AudioRow(
                                            item = item,
                                            showOstName = appState.showOstName,
                                            isFavorite = item.uri.toString() in appState.favoriteUris,
                                            onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                            onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                            onClick = { onPlayFromList(filtered, index) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    LibraryTab.VIDEOS -> {
                        if (!appState.hasVideoPermission && !appState.hasPartialVisualPermission) {
                            PermissionCard(
                                title = "Falta permiso para ver los videos del celular",
                                description = "En Samsung / Android 14+, el permiso de Videos es independiente del de Música. Concédelo o activa \"Permitir todo\" en Ajustes para reconocer tus videos locales.",
                                onRequestPermission = onRequestPermission,
                                onOpenAppSettings = onOpenAppSettings,
                                onOpenFilePicker = onOpenFilePicker,
                                onOpenDriveDialog = onOpenDriveDialog
                            )
                        } else {
                            if (!appState.hasVideoPermission && appState.hasPartialVisualPermission) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Acceso parcial a videos. Activa \"Permitir todo\" para ver todos.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onOpenAppSettings) {
                                            Text("Ajustes")
                                        }
                                    }
                                }
                            }

                            val videoFavCount = remember(appState.library.videos, appState.favoriteUris) {
                                appState.library.videos.count { it.uri.toString() in appState.favoriteUris }
                            }
                            val filtered = remember(appState.library.videos, query, appState.showOnlyFavorites, appState.favoriteUris) {
                                appState.library.videos.filter { item ->
                                    val matchesFav = !appState.showOnlyFavorites ||
                                        (item.uri.toString() in appState.favoriteUris)
                                    val matchesQuery = query.isEmpty() ||
                                        item.title.lowercase(Locale.ROOT).contains(query) ||
                                        item.folderName.lowercase(Locale.ROOT).contains(query) ||
                                        item.extension.lowercase(Locale.ROOT).contains(query)
                                    matchesFav && matchesQuery
                                }
                            }

                            if (videoFavCount > 0 || appState.showOnlyFavorites) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = appState.showOnlyFavorites,
                                        onClick = onToggleFavoritesFilter,
                                        label = { Text("Favoritos ($videoFavCount)") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (appState.showOnlyFavorites) {
                                                    PlayLiteIcons.Favorite
                                                } else {
                                                    PlayLiteIcons.FavoriteBorder
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }
                            }

                            if (filtered.isEmpty() && !appState.isScanning) {
                                EmptyState(
                                    message = when {
                                        appState.showOnlyFavorites -> "No tienes videos marcados como favoritos."
                                        query.isNotEmpty() -> "Sin resultados para \"$query\"."
                                        else -> "No se encontraron videos en el celular. Si acabas de conceder permisos, toca Actualizar o revisa Ajustes."
                                    },
                                    onOpenFilePicker = onOpenFilePicker
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    itemsIndexed(
                                        items = filtered,
                                        key = { _, item -> "v_${item.id}" }
                                    ) { index, item ->
                                        VideoRow(
                                            item = item,
                                            resumeMs = appState.resumePositions[item.uri.toString()] ?: 0L,
                                            isFavorite = item.uri.toString() in appState.favoriteUris,
                                            onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                            onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                            onClick = { onPlayFromList(filtered, index) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    LibraryTab.FOLDERS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = appState.folderViewMode == FolderViewMode.HIERARCHICAL,
                                onClick = { onSetFolderViewMode(FolderViewMode.HIERARCHICAL) },
                                label = { Text("Jerárquica") },
                                leadingIcon = {
                                    Icon(PlayLiteIcons.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            FilterChip(
                                selected = appState.folderViewMode == FolderViewMode.FLAT,
                                onClick = { onSetFolderViewMode(FolderViewMode.FLAT) },
                                label = { Text("Lista plana") },
                                leadingIcon = {
                                    Icon(PlayLiteIcons.ViewList, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { showFolderViewConfigDialog = true },
                                label = { Text("Personalizar") },
                                leadingIcon = {
                                    Icon(PlayLiteIcons.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            FilterChip(
                                selected = false,
                                onClick = onRefresh,
                                label = { Text("Actualizar") },
                                leadingIcon = {
                                    Icon(PlayLiteIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                        }

                        if (appState.folderViewMode == FolderViewMode.HIERARCHICAL) {
                            if (appState.currentTreePath.isNotBlank()) {
                                FolderBreadcrumbBar(
                                    currentPath = appState.currentTreePath,
                                    onNavigateTo = onNavigateTreeTo
                                )
                            }

                            val visibleSubfolders = remember(currentTreeNode, query) {
                                if (query.isEmpty()) currentTreeNode.childFolders
                                else currentTreeNode.childFolders.filter {
                                    it.name.lowercase(Locale.ROOT).contains(query) ||
                                        it.ostName.lowercase(Locale.ROOT).contains(query)
                                }
                            }
                            val visibleDirectItems = remember(currentTreeNode, query) {
                                if (query.isEmpty()) currentTreeNode.directItems
                                else currentTreeNode.directItems.filter {
                                    it.title.lowercase(Locale.ROOT).contains(query) ||
                                        it.album.lowercase(Locale.ROOT).contains(query) ||
                                        it.artist.lowercase(Locale.ROOT).contains(query)
                                }
                            }

                            if (visibleSubfolders.isEmpty() && visibleDirectItems.isEmpty() && !appState.isScanning) {
                                EmptyState(
                                    message = "No hay carpetas o archivos multimedia aquí.",
                                    onOpenFilePicker = onOpenFilePicker
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    if (visibleDirectItems.size > 1) {
                                        item(key = "play_folder_all") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilledTonalButton(onClick = { onPlayFromList(visibleDirectItems, 0) }) {
                                                    Icon(PlayLiteIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Reproducir (${visibleDirectItems.size})")
                                                }
                                                FilledTonalButton(onClick = { onShuffleItems(visibleDirectItems) }) {
                                                    Icon(PlayLiteIcons.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Aleatorio")
                                                }
                                            }
                                        }
                                    }

                                    itemsIndexed(
                                        items = visibleSubfolders,
                                        key = { _, node -> "tree_${node.fullPath}" }
                                    ) { _, node ->
                                        TreeFolderRow(
                                            node = node,
                                            showParentFolder = appState.showParentFolder,
                                            showOstName = appState.showOstName,
                                            onClick = { onNavigateTreeTo(node.fullPath) }
                                        )
                                    }

                                    itemsIndexed(
                                        items = visibleDirectItems,
                                        key = { _, item -> "dir_${item.kind}_${item.id}" }
                                    ) { index, item ->
                                        if (item.kind == MediaKind.VIDEO) {
                                            VideoRow(
                                                item = item,
                                                resumeMs = appState.resumePositions[item.uri.toString()] ?: 0L,
                                                isFavorite = item.uri.toString() in appState.favoriteUris,
                                                onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                                onClick = { onPlayFromList(visibleDirectItems, index) }
                                            )
                                        } else {
                                            AudioRow(
                                                item = item,
                                                showOstName = appState.showOstName,
                                                isFavorite = item.uri.toString() in appState.favoriteUris,
                                                onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                                onClick = { onPlayFromList(visibleDirectItems, index) }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            if (selectedFlatFolder != null) {
                                val folderItems = remember(selectedFlatFolder, query) {
                                    if (query.isEmpty()) selectedFlatFolder.items
                                    else selectedFlatFolder.items.filter {
                                        it.title.lowercase(Locale.ROOT).contains(query) ||
                                            it.album.lowercase(Locale.ROOT).contains(query)
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    itemsIndexed(
                                        items = folderItems,
                                        key = { _, item -> "${item.kind}_${item.id}" }
                                    ) { index, item ->
                                        if (item.kind == MediaKind.VIDEO) {
                                            VideoRow(
                                                item = item,
                                                resumeMs = appState.resumePositions[item.uri.toString()] ?: 0L,
                                                isFavorite = item.uri.toString() in appState.favoriteUris,
                                                onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                                onClick = { onPlayFromList(folderItems, index) }
                                            )
                                        } else {
                                            AudioRow(
                                                item = item,
                                                showOstName = appState.showOstName,
                                                isFavorite = item.uri.toString() in appState.favoriteUris,
                                                onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                                                onAddToPlaylist = { onRequestAddToPlaylist(item) },
                                                onClick = { onPlayFromList(folderItems, index) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                val folders = remember(appState.library.folders, query) {
                                    if (query.isEmpty()) appState.library.folders
                                    else appState.library.folders.filter {
                                        it.name.lowercase(Locale.ROOT).contains(query) ||
                                            it.parentFolderName.lowercase(Locale.ROOT).contains(query) ||
                                            it.ostName.lowercase(Locale.ROOT).contains(query)
                                    }
                                }
                                if (folders.isEmpty() && !appState.isScanning) {
                                    EmptyState(
                                        message = "No hay carpetas multimedia disponibles.",
                                        onOpenFilePicker = onOpenFilePicker
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 6.dp)
                                    ) {
                                        itemsIndexed(
                                            items = folders,
                                            key = { _, folder -> folder.path }
                                        ) { _, folder ->
                                            FolderRow(
                                                folder = folder,
                                                showParentFolder = appState.showParentFolder,
                                                showOstName = appState.showOstName,
                                                onClick = { onOpenFolder(folder.path) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMusicFoldersDialog) {
        MusicFoldersFilterDialog(
            musicFolders = appState.library.musicFolders,
            excludedFolders = appState.excludedMusicFolders,
            onSetFolderIncluded = onSetMusicFolderIncluded,
            onIncludeAll = onIncludeAllMusicFolders,
            onExcludeAll = onExcludeAllMusicFolders,
            onDismiss = { showMusicFoldersDialog = false }
        )
    }

    if (showFolderViewConfigDialog) {
        FolderViewConfigDialog(
            folderViewMode = appState.folderViewMode,
            showParentFolder = appState.showParentFolder,
            showOstName = appState.showOstName,
            onSetFolderViewMode = onSetFolderViewMode,
            onSetShowParentFolder = onSetShowParentFolder,
            onSetShowOstName = onSetShowOstName,
            onDismiss = { showFolderViewConfigDialog = false }
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = onCreatePlaylist,
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }
}

@Composable
private fun FolderBreadcrumbBar(
    currentPath: String,
    onNavigateTo: (String) -> Unit
) {
    val segments = remember(currentPath) {
        currentPath.split('/').filter { it.isNotBlank() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.clickable { onNavigateTo("") }
        ) {
            Text(
                text = "Inicio",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        var cumulative = ""
        segments.forEachIndexed { index, seg ->
            cumulative = if (cumulative.isEmpty()) seg else "$cumulative/$seg"
            val targetPath = cumulative
            Icon(
                PlayLiteIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val isLast = index == segments.lastIndex
            Surface(
                color = if (isLast) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable { onNavigateTo(targetPath) }
            ) {
                Text(
                    text = seg,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isLast) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TreeFolderRow(
    node: FolderTreeNode,
    showParentFolder: Boolean,
    showOstName: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                PlayLiteIcons.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val metaParts = buildList {
                if (node.childFolders.isNotEmpty()) {
                    add("${node.childFolders.size} carpeta${if (node.childFolders.size == 1) "" else "s"}")
                }
                if (node.totalAudios > 0) {
                    add("${node.totalAudios} audio${if (node.totalAudios == 1) "" else "s"}")
                }
                if (node.totalVideos > 0) {
                    add("${node.totalVideos} video${if (node.totalVideos == 1) "" else "s"}")
                }
                if (showParentFolder && node.parentName.isNotBlank()) {
                    add("En: ${node.parentName}")
                }
            }
            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showOstName && node.ostName.isNotBlank()) {
                Text(
                    text = "OST: ${node.ostName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            PlayLiteIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FolderRow(
    folder: MediaFolder,
    showParentFolder: Boolean,
    showOstName: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                PlayLiteIcons.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val parts = buildList {
                if (folder.audioCount > 0) {
                    add("${folder.audioCount} audio${if (folder.audioCount == 1) "" else "s"}")
                }
                if (folder.videoCount > 0) {
                    add("${folder.videoCount} video${if (folder.videoCount == 1) "" else "s"}")
                }
                if (showParentFolder && folder.parentFolderName.isNotBlank()) {
                    add("En: ${folder.parentFolderName}")
                }
            }
            Text(
                text = parts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showOstName && folder.ostName.isNotBlank()) {
                Text(
                    text = "OST: ${folder.ostName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VideoRow(
    item: LocalMedia,
    resumeMs: Long,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    isRemoveAction: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumbnail by remember(item.uri) { mutableStateOf<Bitmap?>(ThumbnailCache.get("v:${item.uri}")) }

    LaunchedEffect(item.uri) {
        if (thumbnail == null) {
            thumbnail = ThumbnailCache.loadVideoThumbnail(context, item.uri)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(62.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumbnail
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    PlayLiteIcons.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }
            if (item.durationMs > 0L) {
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = FormatUtils.formatDuration(item.durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            // Subtle resume progress indicator bar at bottom of thumbnail
            if (resumeMs > 0L && item.durationMs > 0L) {
                val frac = (resumeMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.03f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormatBadge(item.extension)
                Text(
                    text = buildString {
                        append(item.folderName)
                        if (resumeMs > 0L) {
                            append(" • ${FormatUtils.formatDuration(resumeMs)}")
                        } else {
                            val sizeStr = FormatUtils.formatFileSize(item.sizeBytes)
                            if (sizeStr.isNotEmpty()) append(" • $sizeStr")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isRemoveAction) PlayLiteIcons.Close else PlayLiteIcons.PlaylistAdd,
                contentDescription = if (isRemoveAction) "Quitar de la lista" else "Agregar a lista",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isFavorite) PlayLiteIcons.Favorite else PlayLiteIcons.FavoriteBorder,
                contentDescription = if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun AudioRow(
    item: LocalMedia,
    showOstName: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    isRemoveAction: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val artCacheKey = if (item.albumId > 0L) "a_id:${item.albumId}_128" else "a_uri:${item.uri}_128"
    var albumArt by remember(item.uri, item.albumId) {
        mutableStateOf<Bitmap?>(ThumbnailCache.get(artCacheKey))
    }

    LaunchedEffect(item.uri, item.albumId) {
        if (albumArt == null) {
            albumArt = ThumbnailCache.loadAlbumArt(context, item.uri, item.albumId, sizePx = 128)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            val bmp = albumArt
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    PlayLiteIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormatBadge(item.extension)
                val subtitle = buildString {
                    append(item.artist)
                    if (showOstName && item.album.isNotBlank()) {
                        append(" • ${item.album}")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (item.durationMs > 0L) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = FormatUtils.formatDuration(item.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isRemoveAction) PlayLiteIcons.Close else PlayLiteIcons.PlaylistAdd,
                contentDescription = if (isRemoveAction) "Quitar de la lista" else "Agregar a lista",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isFavorite) PlayLiteIcons.Favorite else PlayLiteIcons.FavoriteBorder,
                contentDescription = if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun MusicFoldersFilterDialog(
    musicFolders: List<MediaFolder>,
    excludedFolders: Set<String>,
    onSetFolderIncluded: (String, Boolean) -> Unit,
    onIncludeAll: () -> Unit,
    onExcludeAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Carpetas en Música") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Selecciona las carpetas que quieres incluir o desmarca las que prefieras omitir:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onIncludeAll) { Text("Todas") }
                    TextButton(onClick = onExcludeAll) { Text("Ninguna") }
                }
                HorizontalDivider()
                if (musicFolders.isEmpty()) {
                    Text(
                        text = "No se detectaron carpetas con audio.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        itemsIndexed(
                            items = musicFolders,
                            key = { _, folder -> folder.path }
                        ) { _, folder ->
                            val included = folder.path !in excludedFolders
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetFolderIncluded(folder.path, !included) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = included,
                                    onCheckedChange = { onSetFolderIncluded(folder.path, it) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${folder.audioCount} audios • En: ${folder.parentFolderName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Listo")
            }
        }
    )
}

@Composable
private fun FolderViewConfigDialog(
    folderViewMode: FolderViewMode,
    showParentFolder: Boolean,
    showOstName: Boolean,
    onSetFolderViewMode: (FolderViewMode) -> Unit,
    onSetShowParentFolder: (Boolean) -> Unit,
    onSetShowOstName: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar vista") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Estructura de carpetas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = folderViewMode == FolderViewMode.HIERARCHICAL,
                        onClick = { onSetFolderViewMode(FolderViewMode.HIERARCHICAL) },
                        label = { Text("Jerárquica") }
                    )
                    FilterChip(
                        selected = folderViewMode == FolderViewMode.FLAT,
                        onClick = { onSetFolderViewMode(FolderViewMode.FLAT) },
                        label = { Text("Lista plana") }
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetShowParentFolder(!showParentFolder) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Mostrar carpeta contenedora", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Muestra de qué carpeta proviene cada subcarpeta (ej. En: Halo)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showParentFolder,
                        onCheckedChange = onSetShowParentFolder
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetShowOstName(!showOstName) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Mostrar nombre del OST / Álbum", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Muestra el nombre del OST en carpetas y canciones",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showOstName,
                        onCheckedChange = onSetShowOstName
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Listo")
            }
        }
    )
}

@Composable
private fun FormatBadge(ext: String) {
    if (ext.isBlank()) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = ext,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    sleepTimerState: SleepTimerState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var coverArt by remember(playbackState.mediaUri, playbackState.albumId) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(playbackState.mediaUri, playbackState.albumId, playbackState.isVideo) {
        coverArt = if (!playbackState.isVideo && playbackState.mediaUri.isNotBlank()) {
            ThumbnailCache.loadAlbumArt(
                context = context,
                audioUri = android.net.Uri.parse(playbackState.mediaUri),
                albumId = playbackState.albumId,
                sizePx = 128
            )
        } else null
    }

    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 2.dp,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenPlayer)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = coverArt
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isVideo) PlayLiteIcons.VideoLibrary else PlayLiteIcons.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.title.ifBlank { "Reproduciendo..." },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        append(
                            when {
                                playbackState.isVideo -> "Video en segundo plano"
                                playbackState.album.isNotBlank() -> "${playbackState.artist} • ${playbackState.album}"
                                else -> playbackState.artist
                            }
                        )
                        if (sleepTimerState.isActive) {
                            append(" • ⏱ ")
                            append(
                                if (sleepTimerState.stopAtEndOfTrack) "Fin"
                                else FormatUtils.formatDuration(sleepTimerState.remainingMs)
                            )
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) PlayLiteIcons.Pause else PlayLiteIcons.Play,
                        contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir"
                    )
                }

                if (playbackState.hasNext) {
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(38.dp)) {
                        Icon(PlayLiteIcons.SkipNext, contentDescription = "Siguiente")
                    }
                }

                IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
                    Icon(PlayLiteIcons.Close, contentDescription = "Detener", modifier = Modifier.size(19.dp))
                }
            }
            val progress = if (playbackState.durationMs > 0L) {
                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
            )
        }
    }
}

@Composable
private fun SourceSwitcherBar(
    selectedSource: MediaSource,
    savedDriveLinks: List<com.playlite.player.data.SavedDriveLink>,
    onSelectSource: (MediaSource) -> Unit,
    onOpenDriveDialog: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = selectedSource == MediaSource.Device,
            onClick = { onSelectSource(MediaSource.Device) },
            label = { Text("Celular") },
            leadingIcon = {
                Icon(PlayLiteIcons.Smartphone, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        )

        if (savedDriveLinks.isNotEmpty()) {
            FilterChip(
                selected = selectedSource == MediaSource.AllDrive,
                onClick = { onSelectSource(MediaSource.AllDrive) },
                label = { Text("Todo Drive (${savedDriveLinks.size})") },
                leadingIcon = {
                    Icon(PlayLiteIcons.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )

            savedDriveLinks.forEach { link ->
                val isSelected = selectedSource is MediaSource.DriveLink && selectedSource.linkId == link.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSource(MediaSource.DriveLink(link.id)) },
                    label = {
                        Text(
                            text = link.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (link.isFolder) PlayLiteIcons.Folder else PlayLiteIcons.Cloud,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        FilterChip(
            selected = false,
            onClick = onOpenDriveDialog,
            label = { Text("+ Drive") },
            leadingIcon = {
                Icon(PlayLiteIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        )
    }
}

@Composable
private fun DriveBreadcrumbBar(
    trail: List<DriveResolveResult.FolderContent>,
    onJumpToIndex: (Int) -> Unit,
    onResync: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                PlayLiteIcons.Cloud,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            trail.forEachIndexed { index, node ->
                if (index > 0) {
                    Icon(
                        PlayLiteIcons.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val isLast = index == trail.lastIndex
                Surface(
                    color = if (isLast) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onJumpToIndex(index) }
                ) {
                    Text(
                        text = node.folderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isLast) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        IconButton(onClick = onResync, modifier = Modifier.size(34.dp)) {
            Icon(
                PlayLiteIcons.Refresh,
                contentDescription = "Sincronizar carpeta de Drive",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AllDriveContentView(
    selectedTab: LibraryTab,
    savedDriveLinks: List<com.playlite.player.data.SavedDriveLink>,
    syncedDriveCaches: Map<String, com.playlite.player.data.SyncedDriveCache>,
    driveAudios: List<LocalMedia>,
    driveVideos: List<LocalMedia>,
    query: String,
    resumePositions: Map<String, Long>,
    favoriteUris: Set<String>,
    showOstName: Boolean,
    onSelectDriveLink: (String) -> Unit,
    onResyncDrive: () -> Unit,
    onOpenDriveDialog: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (LocalMedia) -> Unit,
    onPlayFromList: (List<LocalMedia>, Int) -> Unit,
    onShuffleItems: (List<LocalMedia>) -> Unit
) {
    if (savedDriveLinks.isEmpty()) {
        EmptyState(
            message = "Aún no tienes enlaces de Google Drive guardados.",
            onOpenFilePicker = onOpenDriveDialog
        )
        return
    }

    when (selectedTab) {
        LibraryTab.FOLDERS -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                item(key = "drive_sync_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Carpetas y enlaces sincronizados",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onResyncDrive) {
                            Text("Sincronizar")
                        }
                    }
                }
                itemsIndexed(savedDriveLinks, key = { _, link -> link.id }) { _, link ->
                    val cache = syncedDriveCaches[link.id]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDriveLink(link.id) }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (link.isFolder) PlayLiteIcons.Folder else PlayLiteIcons.Cloud,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = link.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = buildList {
                                if (cache != null) {
                                    if (cache.subfolders.isNotEmpty()) add("${cache.subfolders.size} subcarpetas")
                                    if (cache.items.isNotEmpty()) add("${cache.items.size} archivos")
                                }
                                add("Google Drive")
                            }.joinToString(" • ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(PlayLiteIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        LibraryTab.MUSIC -> {
            val filtered = remember(driveAudios, query) {
                if (query.isEmpty()) driveAudios
                else driveAudios.filter {
                    it.title.lowercase(Locale.ROOT).contains(query) ||
                        it.folderName.lowercase(Locale.ROOT).contains(query)
                }
            }
            if (filtered.isEmpty()) {
                EmptyState(
                    message = "No hay audios sincronizados en tus enlaces de Drive. Abre la pestaña Carpetas o Videos para ver tus archivos de Drive.",
                    onOpenFilePicker = onResyncDrive
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    if (filtered.size > 1) {
                        item(key = "drive_music_shuffle") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${filtered.size} audios en Drive", style = MaterialTheme.typography.labelLarge)
                                FilledTonalButton(onClick = { onShuffleItems(filtered) }) {
                                    Icon(PlayLiteIcons.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Aleatorio")
                                }
                            }
                        }
                    }
                    itemsIndexed(filtered, key = { _, item -> "drv_a_${item.uri}" }) { idx, item ->
                        AudioRow(
                            item = item,
                            showOstName = showOstName,
                            isFavorite = item.uri.toString() in favoriteUris,
                            onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onClick = { onPlayFromList(filtered, idx) }
                        )
                    }
                }
            }
        }

        LibraryTab.VIDEOS -> {
            val filtered = remember(driveVideos, query) {
                if (query.isEmpty()) driveVideos
                else driveVideos.filter {
                    it.title.lowercase(Locale.ROOT).contains(query) ||
                        it.folderName.lowercase(Locale.ROOT).contains(query)
                }
            }
            if (filtered.isEmpty()) {
                EmptyState(
                    message = "No hay videos sincronizados en tus enlaces de Drive todavía. Toca el nombre de tu carpeta de Drive arriba o Sincronizar.",
                    onOpenFilePicker = onResyncDrive
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    itemsIndexed(filtered, key = { _, item -> "drv_v_${item.uri}" }) { idx, item ->
                        VideoRow(
                            item = item,
                            resumeMs = resumePositions[item.uri.toString()] ?: 0L,
                            isFavorite = item.uri.toString() in favoriteUris,
                            onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                            onAddToPlaylist = { onAddToPlaylist(item) },
                            onClick = { onPlayFromList(filtered, idx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveFolderContentView(
    folder: DriveResolveResult.FolderContent,
    query: String,
    resumePositions: Map<String, Long>,
    favoriteUris: Set<String>,
    showOstName: Boolean,
    onOpenSubfolder: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (LocalMedia) -> Unit,
    onPlayFromList: (List<LocalMedia>, Int) -> Unit,
    onShuffleItems: (List<LocalMedia>) -> Unit
) {
    val visibleSubfolders = remember(folder.subfolders, query) {
        if (query.isEmpty()) folder.subfolders
        else folder.subfolders.filter { it.name.lowercase(Locale.ROOT).contains(query) }
    }
    val visibleItems = remember(folder.items, query) {
        if (query.isEmpty()) folder.items
        else folder.items.filter {
            it.title.lowercase(Locale.ROOT).contains(query) ||
                it.extension.lowercase(Locale.ROOT).contains(query)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 6.dp)
    ) {
        if (visibleItems.isNotEmpty()) {
            item(key = "drive_folder_actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = { onPlayFromList(visibleItems, 0) }) {
                        Icon(PlayLiteIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reproducir (${visibleItems.size})")
                    }
                    if (visibleItems.size > 1) {
                        FilledTonalButton(onClick = { onShuffleItems(visibleItems) }) {
                            Icon(PlayLiteIcons.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aleatorio")
                        }
                    }
                }
            }
        }

        itemsIndexed(
            items = visibleSubfolders,
            key = { _, sub -> "drv_sub_${sub.id}" }
        ) { _, sub ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSubfolder(sub.url) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        PlayLiteIcons.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Subcarpeta en Google Drive • En: ${folder.folderName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    PlayLiteIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        itemsIndexed(
            items = visibleItems,
            key = { _, item -> "drv_item_${item.id}_${item.uri}" }
        ) { index, item ->
            if (item.kind == MediaKind.VIDEO) {
                VideoRow(
                    item = item,
                    resumeMs = resumePositions[item.uri.toString()] ?: 0L,
                    isFavorite = item.uri.toString() in favoriteUris,
                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                    onAddToPlaylist = { onAddToPlaylist(item) },
                    onClick = { onPlayFromList(visibleItems, index) }
                )
            } else {
                AudioRow(
                    item = item,
                    showOstName = showOstName,
                    isFavorite = item.uri.toString() in favoriteUris,
                    onToggleFavorite = { onToggleFavorite(item.uri.toString()) },
                    onAddToPlaylist = { onAddToPlaylist(item) },
                    onClick = { onPlayFromList(visibleItems, index) }
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onOpenDriveDialog: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                PlayLiteIcons.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(54.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onRequestPermission) {
                Text("Conceder permisos")
            }
            FilledTonalButton(onClick = onOpenAppSettings) {
                Text("Abrir Ajustes de la app")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenFilePicker) {
                    Text("Abrir archivo")
                }
                TextButton(onClick = onOpenDriveDialog) {
                    Text("Abrir Drive")
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    message: String,
    onOpenFilePicker: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(onClick = onOpenFilePicker) {
                Icon(PlayLiteIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Abrir archivo del almacenamiento")
            }
        }
    }
}
