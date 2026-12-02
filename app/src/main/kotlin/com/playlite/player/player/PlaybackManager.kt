package com.playlite.player.player

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.playlite.player.data.DriveLinkResolver
import com.playlite.player.data.UserPreferences
import com.playlite.player.model.LocalMedia
import com.playlite.player.model.MediaKind
import com.playlite.player.model.TrackOption
import com.playlite.player.service.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class DriveWebPreviewRequest(
    val title: String,
    val fileId: String
)

data class PlaybackUiState(
    val hasActiveMedia: Boolean = false,
    val mediaUri: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumId: Long = -1L,
    val extension: String = "",
    val isVideo: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val currentIndex: Int = 0,
    val playlistSize: Int = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val resumedFromMs: Long = 0L,
    val errorMessage: String? = null,
    val autoWebPreviewRequest: DriveWebPreviewRequest? = null
)

class PlaybackManager(private val appContext: Context) {

    companion object {
        const val EXTRA_IS_VIDEO = "extra_is_video"
        const val EXTRA_EXTENSION = "extra_extension"
        const val EXTRA_ALBUM_ID = "extra_album_id"
        const val EXTRA_MEDIA_URI = "extra_media_uri"
        private val SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }

    private val userPrefs = UserPreferences(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var pendingAction: ((MediaController) -> Unit)? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private var lastRecoveredUri: String = ""

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            val activePlayer = controller
            val activeUri = activePlayer?.currentMediaItem?.mediaId.orEmpty()
            val driveId = DriveLinkResolver.extractDriveFileIdFromStreamUrl(activeUri)
            val driveFailure = driveId?.let { DriveChunkedDataSource.getLastFailure(it) }
                ?: DriveChunkedDataSource.DriveFailureReason.NONE

            // Seamless Tier-2 failover: when Google Drive enforces raw-download quota ("Quota exceeded")
            // or returns HTML instead of binary media, switch AUTOMATICALLY to Google's official
            // Drive streaming preview player with zero red error dialog!
            val shouldAutoSwitchToDriveWeb = driveId != null && (
                driveFailure == DriveChunkedDataSource.DriveFailureReason.QUOTA_EXCEEDED ||
                    driveFailure == DriveChunkedDataSource.DriveFailureReason.HTML_BLOCKED ||
                    (driveFailure != DriveChunkedDataSource.DriveFailureReason.PRIVATE_FILE &&
                        lastRecoveredUri == activeUri &&
                        (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
                )

            if (shouldAutoSwitchToDriveWeb && driveId != null) {
                val mediaTitle = activePlayer?.currentMediaItem?.mediaMetadata?.title?.toString()
                    ?.takeIf { it.isNotBlank() }
                    ?: _uiState.value.title.ifBlank { "Google Drive" }
                DriveChunkedDataSource.clearLastFailure(driveId)
                activePlayer?.pause()
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = null,
                        autoWebPreviewRequest = DriveWebPreviewRequest(
                            title = mediaTitle,
                            fileId = driveId
                        )
                    )
                }
                return
            }

            // Auto-recover once from HTTP 416 / out-of-range or expired Drive token by refreshing & starting at 0
            val isRecoverableStreamError = error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                (driveId != null &&
                    driveFailure == DriveChunkedDataSource.DriveFailureReason.NONE &&
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)

            if (activePlayer != null && isRecoverableStreamError && activeUri.isNotBlank() && lastRecoveredUri != activeUri) {
                lastRecoveredUri = activeUri
                if (driveId != null) {
                    DriveLinkResolver.invalidateStreamCache(driveId)
                    DriveChunkedDataSource.invalidate(driveId)
                }
                userPrefs.saveResumePosition(activeUri, 0L)
                activePlayer.seekTo(0L)
                activePlayer.prepare()
                activePlayer.play()
                return
            }

            // Show clear human-readable reason (e.g. Drive private file) when available
            val causeMsg = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message }
                .firstOrNull {
                    it.contains("Google Drive", ignoreCase = true) ||
                        it.contains("privado", ignoreCase = true) ||
                        it.contains("cuota", ignoreCase = true)
                }

            val friendlyError = when {
                driveFailure == DriveChunkedDataSource.DriveFailureReason.PRIVATE_FILE ->
                    "Este archivo es privado en Google Drive. Compártelo como \"Cualquier persona con el enlace\"."
                causeMsg != null -> causeMsg
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                    "No se pudo leer el formato del enlace. Si es de Google Drive, toca \"Modo Web Drive\"."
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
                    "El servidor rechazó la posición de lectura del video. Toca Reproducir para iniciar desde 0:00."
                else -> "No se pudo reproducir el archivo (${error.errorCodeName})"
            }

            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = friendlyError
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    controller = mediaController
                    _playerFlow.value = mediaController
                    mediaController.addListener(playerListener)
                    syncFromPlayer(mediaController)
                    startPositionTicker()
                    pendingAction?.let { action ->
                        pendingAction = null
                        action(mediaController)
                    }
                } catch (_: Exception) {
                    controllerFuture = null
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun withController(action: (MediaController) -> Unit) {
        val current = controller
        if (current != null) {
            action(current)
        } else {
            pendingAction = action
            connect()
        }
    }

    fun playQueue(items: List<LocalMedia>, startIndex: Int, autoResume: Boolean = true) {
        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val targetItem = items[safeIndex]
        val isRemoteStream = targetItem.uri.scheme.equals("http", ignoreCase = true) ||
            targetItem.uri.scheme.equals("https", ignoreCase = true)

        // Never seek to an unvalidated resume position on remote HTTP/Drive streams with unknown duration
        // (prevents HTTP 416 ERROR_CODE_READ_POSITION_OUT_OF_RANGE)
        val savedResume = if (autoResume && (!isRemoteStream || targetItem.durationMs > 0L)) {
            val saved = userPrefs.getResumePosition(targetItem.uri.toString())
            val eligible = targetItem.kind == MediaKind.VIDEO || targetItem.durationMs >= 180_000L
            if (eligible && saved >= 5_000L && (targetItem.durationMs <= 0L || saved < (targetItem.durationMs * 0.95).toLong())) {
                saved
            } else 0L
        } else 0L

        lastRecoveredUri = ""

        withController { player ->
            val mediaItems = items.map { it.toMedia3Item() }
            player.setMediaItems(mediaItems, safeIndex, savedResume)
            player.prepare()
            player.play()
            _uiState.update { it.copy(errorMessage = null, resumedFromMs = savedResume) }
            syncFromPlayer(player)
        }
    }

    fun playSingle(item: LocalMedia, autoResume: Boolean = true) {
        playQueue(listOf(item), 0, autoResume)
    }

    fun clearResumedBanner() {
        _uiState.update { it.copy(resumedFromMs = 0L) }
    }

    fun togglePlayPause() {
        controller?.let { player ->
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.let { player ->
            val duration = player.duration.coerceAtLeast(0L)
            val target = positionMs.coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)
            player.seekTo(target)
            _uiState.update { it.copy(positionMs = target) }
        }
    }

    fun seekBy(deltaMs: Long) {
        controller?.let { player ->
            seekTo(player.currentPosition + deltaMs)
        }
    }

    fun skipNext() {
        controller?.let { player ->
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.play()
            }
        }
    }

    fun skipPrevious() {
        controller?.let { player ->
            if (player.currentPosition > 3_500L) {
                player.seekTo(0L)
            } else if (player.hasPreviousMediaItem()) {
                player.seekToPreviousMediaItem()
                player.play()
            } else {
                player.seekTo(0L)
            }
        }
    }

    fun cyclePlaybackSpeed() {
        controller?.let { player ->
            val currentSpeed = player.playbackParameters.speed
            val idx = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }
            val nextSpeed = SPEED_STEPS[(idx + 1) % SPEED_STEPS.size]
            player.playbackParameters = PlaybackParameters(nextSpeed)
            syncFromPlayer(player)
        }
    }

    fun toggleShuffle() {
        controller?.let { player ->
            player.shuffleModeEnabled = !player.shuffleModeEnabled
            syncFromPlayer(player)
        }
    }

    fun cycleRepeatMode() {
        controller?.let { player ->
            player.repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            syncFromPlayer(player)
        }
    }

    // --- Audio & Subtitle Track Selection (MKV / MP4 embedded + External .srt/.ass/.vtt) ---

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val player = controller ?: return
        val groups = player.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val targetGroup = groups[groupIndex].mediaTrackGroup
        val params = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(targetGroup, listOf(trackIndex)))
            .build()
        player.trackSelectionParameters = params
        syncFromPlayer(player)
    }

    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        val player = controller ?: return
        val groups = player.currentTracks.groups
        if (groupIndex !in groups.indices) return
        val targetGroup = groups[groupIndex].mediaTrackGroup
        val params = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(targetGroup, listOf(trackIndex)))
            .build()
        player.trackSelectionParameters = params
        syncFromPlayer(player)
    }

    fun disableSubtitles() {
        val player = controller ?: return
        val params = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        player.trackSelectionParameters = params
        syncFromPlayer(player)
    }

    fun attachExternalSubtitle(subtitleUri: Uri, fileName: String) {
        val player = controller ?: return
        val currentItem = player.currentMediaItem ?: return
        val currentIndex = player.currentMediaItemIndex
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying

        val lower = fileName.lowercase(Locale.ROOT)
        val mimeType = when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ttml") || lower.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP // .srt default
        }

        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(subtitleUri)
            .setMimeType(mimeType)
            .setLabel(fileName)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
            .build()

        val updatedItem = currentItem.buildUpon()
            .setSubtitleConfigurations(listOf(subtitleConfig))
            .build()

        // Enable text tracks so the external subtitle displays immediately
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()

        player.replaceMediaItem(currentIndex, updatedItem)
        player.seekTo(currentIndex, currentPos)
        player.prepare()
        if (wasPlaying) player.play()
        syncFromPlayer(player)
    }

    fun stopAndClear() {
        controller?.let { player ->
            player.stop()
            player.clearMediaItems()
            AudioLevelBus.clear()
            syncFromPlayer(player)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeAutoWebPreview() {
        _uiState.update { it.copy(autoWebPreviewRequest = null) }
    }

    fun retryCurrent() {
        val player = controller ?: return
        val activeUri = player.currentMediaItem?.mediaId.orEmpty()
        DriveLinkResolver.extractDriveFileIdFromStreamUrl(activeUri)?.let { id ->
            DriveLinkResolver.invalidateStreamCache(id)
            DriveChunkedDataSource.invalidate(id)
        }
        lastRecoveredUri = ""
        _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
        player.seekTo(0L)
        player.prepare()
        player.play()
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val player = controller
                if (player != null && player.mediaItemCount > 0 && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    _uiState.update {
                        if (it.positionMs != pos || it.durationMs != dur) {
                            it.copy(positionMs = pos, durationMs = dur)
                        } else it
                    }
                    delay(350L)
                } else {
                    // Save CPU & battery when paused or idle
                    delay(1_000L)
                }
            }
        }
    }

    private fun extractTracks(tracks: Tracks, trackType: Int): List<TrackOption> {
        val options = mutableListOf<TrackOption>()
        var counter = 1
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == trackType) {
                for (trackIdx in 0 until group.length) {
                    if (!group.isTrackSupported(trackIdx)) continue
                    val fmt = group.getTrackFormat(trackIdx)
                    val lang = fmt.language
                        ?.takeIf { it.isNotBlank() && it != "und" }
                        ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }
                        ?.replaceFirstChar { it.uppercase() }
                    val labelPart = fmt.label?.takeIf { it.isNotBlank() }
                    val channels = if (trackType == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) {
                        when (fmt.channelCount) {
                            1 -> "Mono"
                            2 -> "Estéreo"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> "${fmt.channelCount} ch"
                        }
                    } else null

                    val combined = listOfNotNull(labelPart, lang, channels)
                        .distinct()
                        .joinToString(" • ")
                        .ifBlank {
                            if (trackType == C.TRACK_TYPE_AUDIO) "Audio $counter" else "Subtítulo $counter"
                        }
                    options.add(
                        TrackOption(
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = combined,
                            isSelected = group.isTrackSelected(trackIdx)
                        )
                    )
                    counter++
                }
            }
        }
        return options
    }

    private fun syncFromPlayer(player: Player) {
        val currentItem = player.currentMediaItem
        val hasMedia = currentItem != null && player.mediaItemCount > 0
        val meta = currentItem?.mediaMetadata
        val extras = meta?.extras
        val isVideo = extras?.getBoolean(EXTRA_IS_VIDEO, false) ?: false
        val ext = extras?.getString(EXTRA_EXTENSION).orEmpty()
        val albumId = extras?.getLong(EXTRA_ALBUM_ID, -1L) ?: -1L
        val mediaUri = extras?.getString(EXTRA_MEDIA_URI)
            ?: currentItem?.mediaId
            ?: ""

        val audioTracks = if (hasMedia) extractTracks(player.currentTracks, C.TRACK_TYPE_AUDIO) else emptyList()
        val subtitleTracks = if (hasMedia) extractTracks(player.currentTracks, C.TRACK_TYPE_TEXT) else emptyList()
        val subsDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

        _uiState.update { prev ->
            prev.copy(
                hasActiveMedia = hasMedia,
                mediaUri = if (hasMedia) mediaUri else "",
                title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: prev.title,
                artist = meta?.artist?.toString().orEmpty(),
                album = meta?.albumTitle?.toString().orEmpty(),
                albumId = albumId,
                extension = ext,
                isVideo = isVideo,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
                playbackSpeed = player.playbackParameters.speed,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                hasPrevious = player.hasPreviousMediaItem(),
                hasNext = player.hasNextMediaItem(),
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                playlistSize = player.mediaItemCount,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                subtitlesDisabled = subsDisabled
            )
        }
    }

    private fun LocalMedia.toMedia3Item(): MediaItem {
        val extras = Bundle().apply {
            putBoolean(EXTRA_IS_VIDEO, kind == MediaKind.VIDEO)
            putString(EXTRA_EXTENSION, extension)
            putLong(EXTRA_ALBUM_ID, albumId)
            putString(EXTRA_MEDIA_URI, uri.toString())
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setExtras(extras)

        if (kind == MediaKind.AUDIO && albumId > 0L) {
            val artUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            )
            metadataBuilder.setArtworkUri(artUri)
        }

        return MediaItem.Builder()
            .setMediaId(uri.toString())
            .setUri(uri)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun release() {
        positionJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        _playerFlow.value = null
        scope.cancel()
    }
}
