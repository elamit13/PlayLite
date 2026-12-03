package com.playlite.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playlite.player.player.AudioEffectsBridge
import com.playlite.player.service.PlaybackService
import com.playlite.player.ui.DriveWebPreviewScreen
import com.playlite.player.ui.LibraryScreen
import com.playlite.player.ui.MainViewModel
import com.playlite.player.ui.PlayerScreen
import com.playlite.player.ui.components.AddToPlaylistDialog
import com.playlite.player.ui.components.DriveLinkDialog
import com.playlite.player.ui.components.EqualizerDialog
import com.playlite.player.ui.components.NotificationSettingsDialog
import com.playlite.player.ui.components.PrivacyAndLicensesDialog
import com.playlite.player.ui.components.RecentsDialog
import com.playlite.player.ui.components.SettingsMenuDialog
import com.playlite.player.ui.components.SleepTimerDialog
import com.playlite.player.ui.components.VideoTracksDialog
import com.playlite.player.ui.theme.PlayLiteTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.playlite.player.OPEN_PLAYER"
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIncomingIntent(intent)

        setContent {
            PlayLiteTheme {
                val appState by viewModel.appState.collectAsStateWithLifecycle()
                val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
                val player by viewModel.playbackManager.playerFlow.collectAsStateWithLifecycle()
                val eqState by AudioEffectsBridge.eqState.collectAsStateWithLifecycle()
                val sleepTimerState by AudioEffectsBridge.sleepTimerState.collectAsStateWithLifecycle()

                var showSettingsDialog by remember { mutableStateOf(false) }
                var showNotificationSettingsDialog by remember { mutableStateOf(false) }
                var showRecentsDialog by remember { mutableStateOf(false) }
                var showPrivacyDialog by remember { mutableStateOf(false) }
                var showEqDialog by remember { mutableStateOf(false) }
                var showSleepDialog by remember { mutableStateOf(false) }
                var showVideoTracksDialog by remember { mutableStateOf(false) }
                var showDriveDialog by remember { mutableStateOf(false) }
                var playlistTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // (title, uri)

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    syncPermissionsToViewModel()
                }

                val openDocumentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: SecurityException) {
                        }
                        viewModel.playExternalUri(uri)
                    }
                }

                val subtitlePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: SecurityException) {
                        }
                        viewModel.attachExternalSubtitle(uri)
                    }
                }

                val lrcPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    val currentTrackUri = playbackState.mediaUri
                    if (uri != null && currentTrackUri.isNotBlank()) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: SecurityException) {
                        }
                        viewModel.attachLrcFile(currentTrackUri, uri)
                    }
                }

                LaunchedEffect(Unit) {
                    syncPermissionsToViewModel()
                    if (!hasFullAudioPermission() || !hasFullVideoPermission() || !hasNotificationPermission()) {
                        permissionLauncher.launch(requiredPermissions())
                    }
                }

                // Seamless Tier-2 failover: automatically switch to Google Drive's official
                // adaptive preview player when Google enforces raw-download quota limits.
                LaunchedEffect(playbackState.autoWebPreviewRequest) {
                    val req = playbackState.autoWebPreviewRequest ?: return@LaunchedEffect
                    viewModel.playbackManager.consumeAutoWebPreview()
                    viewModel.openDriveWebPreview(req.title, req.fileId)
                }

                val webPreview = appState.driveWebPreview
                if (webPreview != null) {
                    DriveWebPreviewScreen(
                        title = webPreview.first,
                        previewUrl = webPreview.second,
                        onClose = viewModel::closeDriveWebPreview
                    )
                } else if (appState.isPlayerOpen && playbackState.hasActiveMedia) {
                    val activeUri = playbackState.mediaUri
                    PlayerScreen(
                        playbackState = playbackState,
                        player = player,
                        playbackManager = viewModel.playbackManager,
                        isFavorite = activeUri.isNotBlank() && activeUri in appState.favoriteUris,
                        visualizerStyle = appState.visualizerStyle,
                        lyrics = appState.currentLyrics,
                        sleepTimerState = sleepTimerState,
                        eqEnabled = eqState.isAvailable && eqState.enabled,
                        onToggleFavorite = { viewModel.toggleFavorite(activeUri) },
                        onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                        onOpenEqualizer = { showEqDialog = true },
                        onOpenSleepTimer = {
                            viewModel.refreshResumePositions()
                            showSleepDialog = true
                        },
                        onOpenAddToPlaylist = {
                            if (activeUri.isNotBlank()) {
                                playlistTarget = playbackState.title to activeUri
                            }
                        },
                        onOpenVideoTracks = { showVideoTracksDialog = true },
                        onOpenDriveWebPreview = viewModel::openDriveWebPreview,
                        onPickLrcFile = { lrcPickerLauncher.launch(arrayOf("*/*")) },
                        onMinimize = { viewModel.minimizePlayer() }
                    )
                } else {
                    LibraryScreen(
                        appState = appState,
                        playbackState = playbackState,
                        sleepTimerState = sleepTimerState,
                        eqEnabled = eqState.isAvailable && eqState.enabled,
                        onSelectTab = viewModel::selectTab,
                        onSelectSource = viewModel::selectSource,
                        onToggleSearch = viewModel::toggleSearch,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onOpenFolder = viewModel::openFolder,
                        onNavigateTreeTo = viewModel::navigateTreeTo,
                        onNavigateTreeUp = viewModel::navigateTreeUp,
                        onSetFolderViewMode = viewModel::setFolderViewMode,
                        onSetShowParentFolder = viewModel::setShowParentFolder,
                        onSetShowOstName = viewModel::setShowOstName,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onToggleFavoritesFilter = viewModel::toggleFavoritesFilter,
                        onTogglePlaylistsView = viewModel::togglePlaylistsView,
                        onOpenPlaylist = viewModel::openPlaylist,
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onRemoveFromPlaylist = viewModel::toggleItemInPlaylist,
                        onRequestAddToPlaylist = { item ->
                            playlistTarget = item.title to item.uri.toString()
                        },
                        resolvePlaylistItems = viewModel::resolvePlaylistItems,
                        onSetMusicFolderIncluded = viewModel::setMusicFolderIncluded,
                        onIncludeAllMusicFolders = viewModel::includeAllMusicFolders,
                        onExcludeAllMusicFolders = viewModel::excludeAllMusicFolders,
                        onOpenDriveDialog = { showDriveDialog = true },
                        onOpenDriveSubfolder = { url ->
                            viewModel.openDriveLink(url, isSubfolderNavigation = true)
                        },
                        onJumpDriveBreadcrumb = viewModel::jumpToDriveBreadcrumb,
                        onNavigateDriveBack = viewModel::navigateDriveFolderBack,
                        onResyncDrive = viewModel::resyncActiveDriveFolder,
                        onOpenSettings = { showSettingsDialog = true },
                        onRefresh = viewModel::refreshLibrary,
                        onOpenFilePicker = {
                            openDocumentLauncher.launch(arrayOf("video/*", "audio/*", "*/*"))
                        },
                        onRequestPermission = {
                            permissionLauncher.launch(requiredPermissions())
                        },
                        onOpenAppSettings = {
                            val settingsIntent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                            startActivity(settingsIntent)
                        },
                        onPlayFromList = viewModel::playFromList,
                        onShuffleItems = viewModel::shuffleItems,
                        onOpenPlayer = viewModel::openPlayer,
                        onTogglePlayPause = viewModel.playbackManager::togglePlayPause,
                        onSkipNext = viewModel.playbackManager::skipNext,
                        onStopPlayback = viewModel.playbackManager::stopAndClear
                    )
                }

                if (showSettingsDialog) {
                    SettingsMenuDialog(
                        recentCount = appState.recentItems.size,
                        eqEnabled = eqState.isAvailable && eqState.enabled,
                        sleepTimerState = sleepTimerState,
                        notificationMode = appState.notificationPersistenceMode,
                        driveLinkCount = appState.savedDriveLinks.size,
                        onOpenRecents = { showRecentsDialog = true },
                        onOpenEqualizer = { showEqDialog = true },
                        onOpenSleepTimer = {
                            viewModel.refreshResumePositions()
                            showSleepDialog = true
                        },
                        onOpenNotificationSettings = { showNotificationSettingsDialog = true },
                        onOpenDriveLinks = { showDriveDialog = true },
                        onOpenFilePicker = {
                            openDocumentLauncher.launch(arrayOf("video/*", "audio/*", "*/*"))
                        },
                        onRefreshLibrary = viewModel::refreshLibrary,
                        onOpenPrivacyAbout = { showPrivacyDialog = true },
                        onDismiss = { showSettingsDialog = false }
                    )
                }

                if (showNotificationSettingsDialog) {
                    NotificationSettingsDialog(
                        selectedMode = appState.notificationPersistenceMode,
                        onSelectMode = viewModel::setNotificationPersistenceMode,
                        onDismiss = { showNotificationSettingsDialog = false }
                    )
                }

                if (showRecentsDialog) {
                    RecentsDialog(
                        recents = appState.recentItems,
                        onPlayRecent = viewModel::playRecent,
                        onClearRecents = viewModel::clearRecents,
                        onDismiss = { showRecentsDialog = false }
                    )
                }

                if (showPrivacyDialog) {
                    PrivacyAndLicensesDialog(onDismiss = { showPrivacyDialog = false })
                }

                if (showEqDialog) {
                    EqualizerDialog(
                        eqState = eqState,
                        onSetEnabled = AudioEffectsBridge::setEqEnabled,
                        onSelectPreset = AudioEffectsBridge::selectPreset,
                        onSetBandLevel = AudioEffectsBridge::setBandLevel,
                        onSetBassBoost = AudioEffectsBridge::setBassBoost,
                        onDismiss = { showEqDialog = false }
                    )
                }

                if (showSleepDialog) {
                    SleepTimerDialog(
                        timerState = sleepTimerState,
                        defaultMinutes = appState.lastSleepMinutes,
                        onStartMinutes = AudioEffectsBridge::startSleepTimerMinutes,
                        onStartEndOfTrack = AudioEffectsBridge::startSleepAtEndOfTrack,
                        onCancel = AudioEffectsBridge::cancelSleepTimer,
                        onDismiss = { showSleepDialog = false }
                    )
                }

                if (showVideoTracksDialog) {
                    VideoTracksDialog(
                        audioTracks = playbackState.audioTracks,
                        subtitleTracks = playbackState.subtitleTracks,
                        subtitlesDisabled = playbackState.subtitlesDisabled,
                        onSelectAudioTrack = viewModel.playbackManager::selectAudioTrack,
                        onSelectSubtitleTrack = viewModel.playbackManager::selectSubtitleTrack,
                        onDisableSubtitles = viewModel.playbackManager::disableSubtitles,
                        onPickExternalSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                        onDismiss = { showVideoTracksDialog = false }
                    )
                }

                if (showDriveDialog) {
                    DriveLinkDialog(
                        savedLinks = appState.savedDriveLinks,
                        isLoading = appState.isLoadingDrive,
                        errorMessage = appState.driveError,
                        onOpenLink = { url ->
                            viewModel.openDriveLink(url, isSubfolderNavigation = false) {
                                showDriveDialog = false
                            }
                        },
                        onRemoveSavedLink = viewModel::removeSavedDriveLink,
                        onClearError = viewModel::clearDriveError,
                        onDismiss = { showDriveDialog = false }
                    )
                }

                playlistTarget?.let { (title, uri) ->
                    AddToPlaylistDialog(
                        targetTitle = title,
                        targetUri = uri,
                        playlists = appState.playlists,
                        onToggleInPlaylist = viewModel::toggleItemInPlaylist,
                        onCreatePlaylist = { name, initUri -> viewModel.createPlaylist(name, initUri) },
                        onDismiss = { playlistTarget = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PlaybackService.notifyAppOpened()
        syncPermissionsToViewModel()
        viewModel.refreshResumePositions()
    }

    private fun syncPermissionsToViewModel() {
        viewModel.onPermissionsUpdated(
            audioGranted = hasFullAudioPermission(),
            videoGranted = hasFullVideoPermission(),
            partialVisualGranted = hasPartialVisualPermission()
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            viewModel.openPlayer()
            return
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null) {
                viewModel.playExternalUri(uri, intent.type)
            }
        }
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun hasFullVideoPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasFullAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasPartialVisualPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
