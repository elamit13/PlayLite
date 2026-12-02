package com.playlite.player.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.playlite.player.data.DriveLinkResolver
import com.playlite.player.data.ThumbnailCache
import com.playlite.player.model.AudioVisualizerStyle
import com.playlite.player.model.FormatUtils
import com.playlite.player.model.LrcLine
import com.playlite.player.model.LrcParser
import com.playlite.player.player.AudioLevelBus
import com.playlite.player.player.PlaybackManager
import com.playlite.player.player.PlaybackUiState
import com.playlite.player.player.SleepTimerState
import com.playlite.player.ui.components.PlayLiteIcons
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun PlayerScreen(
    playbackState: PlaybackUiState,
    player: Player?,
    playbackManager: PlaybackManager,
    isFavorite: Boolean,
    visualizerStyle: AudioVisualizerStyle,
    lyrics: List<LrcLine>,
    sleepTimerState: SleepTimerState,
    eqEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onSelectVisualizerStyle: (AudioVisualizerStyle) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenVideoTracks: () -> Unit,
    onOpenDriveWebPreview: (String, String) -> Unit,
    onPickLrcFile: () -> Unit,
    onMinimize: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(onBack = onMinimize)

    if (playbackState.isVideo) {
        VideoPlayerView(
            playbackState = playbackState,
            player = player,
            playbackManager = playbackManager,
            isFavorite = isFavorite,
            sleepTimerState = sleepTimerState,
            eqEnabled = eqEnabled,
            onToggleFavorite = onToggleFavorite,
            onOpenEqualizer = onOpenEqualizer,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenVideoTracks = onOpenVideoTracks,
            onOpenDriveWebPreview = onOpenDriveWebPreview,
            onMinimize = onMinimize
        )
    } else {
        AudioPlayerView(
            playbackState = playbackState,
            playbackManager = playbackManager,
            isFavorite = isFavorite,
            visualizerStyle = visualizerStyle,
            lyrics = lyrics,
            sleepTimerState = sleepTimerState,
            eqEnabled = eqEnabled,
            onToggleFavorite = onToggleFavorite,
            onSelectVisualizerStyle = onSelectVisualizerStyle,
            onOpenEqualizer = onOpenEqualizer,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenAddToPlaylist = onOpenAddToPlaylist,
            onPickLrcFile = onPickLrcFile,
            onMinimize = onMinimize
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerView(
    playbackState: PlaybackUiState,
    player: Player?,
    playbackManager: PlaybackManager,
    isFavorite: Boolean,
    sleepTimerState: SleepTimerState,
    eqEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenVideoTracks: () -> Unit,
    onOpenDriveWebPreview: (String, String) -> Unit,
    onMinimize: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var resizeModeIndex by remember { mutableIntStateOf(0) }
    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajustar",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Rellenar",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Estirar"
        )
    }
    var resizeToastText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(controlsVisible) {
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (controlsVisible) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(controlsVisible, playbackState.isPlaying, isLocked) {
        if (controlsVisible && playbackState.isPlaying && !isLocked) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(resizeToastText) {
        if (resizeToastText != null) {
            delay(1_200L)
            resizeToastText = null
        }
    }

    // Auto-hide resume banner after 5 seconds
    LaunchedEffect(playbackState.resumedFromMs) {
        if (playbackState.resumedFromMs > 0L) {
            delay(5_000L)
            playbackManager.clearResumedBanner()
        }
    }

    var isForeground by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isForeground = true
                Lifecycle.Event.ON_STOP -> isForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.resizeMode = resizeModes[resizeModeIndex].first
                view.keepScreenOn = isForeground && playbackState.isPlaying
                val targetPlayer = if (isForeground) player else null
                if (view.player !== targetPlayer) {
                    view.player = targetPlayer
                }
            },
            onRelease = { view ->
                view.player = null
            }
        )

        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
        }

        AnimatedVisibility(
            visible = resizeToastText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.75f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = resizeToastText.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Auto-resume notification banner with option to restart from 0:00
        AnimatedVisibility(
            visible = playbackState.resumedFromMs > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 96.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reanudado en ${FormatUtils.formatDuration(playbackState.resumedFromMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                    TextButton(
                        onClick = {
                            playbackManager.seekTo(0L)
                            playbackManager.clearResumedBanner()
                        }
                    ) {
                        Text("Reiniciar", color = Color(0xFF8AA4FF))
                    }
                }
            }
        }

        playbackState.errorMessage?.let { err ->
            val driveFileId = DriveLinkResolver.extractDriveFileIdFromStreamUrl(playbackState.mediaUri)
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { playbackManager.retryCurrent() }) {
                            Text("Reintentar")
                        }
                        if (driveFileId != null) {
                            FilledTonalButton(
                                onClick = { onOpenDriveWebPreview(playbackState.title, driveFileId) }
                            ) {
                                Text("Modo Web Drive")
                            }
                        }
                    }
                }
            }
        }

        if (isLocked) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp)
            ) {
                FilledTonalIconButton(
                    onClick = {
                        isLocked = false
                        controlsVisible = true
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.7f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(PlayLiteIcons.Lock, contentDescription = "Desbloquear pantalla")
                }
            }
            return@Box
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.72f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMinimize) {
                        Icon(PlayLiteIcons.ArrowBack, contentDescription = "Volver", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playbackState.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoText = buildString {
                            if (playbackState.extension.isNotBlank()) append(playbackState.extension)
                            if (sleepTimerState.isActive) {
                                if (isNotEmpty()) append(" • ")
                                append(
                                    if (sleepTimerState.stopAtEndOfTrack) "Fin de pista"
                                    else "Timer ${FormatUtils.formatDuration(sleepTimerState.remainingMs)}"
                                )
                            } else {
                                if (isNotEmpty()) append(" • ")
                                append("Segundo plano activo")
                            }
                        }
                        Text(
                            text = infoText,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Subtitles & Audio tracks (MKV/MP4 + external .srt/.ass/.vtt)
                    IconButton(onClick = onOpenVideoTracks) {
                        Icon(PlayLiteIcons.Subtitles, contentDescription = "Subtítulos y audio", tint = Color.White)
                    }

                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            PlayLiteIcons.Equalizer,
                            contentDescription = "Ecualizador",
                            tint = if (eqEnabled) Color(0xFF00BFA6) else Color.White
                        )
                    }

                    IconButton(onClick = onOpenSleepTimer) {
                        Icon(
                            PlayLiteIcons.Timer,
                            contentDescription = "Temporizador",
                            tint = if (sleepTimerState.isActive) Color(0xFF00BFA6) else Color.White
                        )
                    }

                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) PlayLiteIcons.Favorite else PlayLiteIcons.FavoriteBorder,
                            contentDescription = if (isFavorite) "Quitar de favoritos" else "Favorito",
                            tint = if (isFavorite) Color(0xFFFF6B8B) else Color.White
                        )
                    }

                    IconButton(onClick = onMinimize) {
                        Icon(PlayLiteIcons.Headphones, contentDescription = "Segundo plano", tint = Color.White)
                    }
                }

                // Center Playback Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { playbackManager.skipPrevious() },
                        enabled = playbackState.hasPrevious || playbackState.positionMs > 3_500L
                    ) {
                        Icon(
                            PlayLiteIcons.SkipPrevious,
                            contentDescription = "Anterior",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(onClick = { playbackManager.seekBy(-10_000L) }) {
                        Icon(
                            PlayLiteIcons.Replay10,
                            contentDescription = "Retroceder 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = { playbackManager.togglePlayPause() },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) PlayLiteIcons.Pause else PlayLiteIcons.Play,
                            contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(onClick = { playbackManager.seekBy(10_000L) }) {
                        Icon(
                            PlayLiteIcons.Forward10,
                            contentDescription = "Adelantar 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(
                        onClick = { playbackManager.skipNext() },
                        enabled = playbackState.hasNext
                    ) {
                        Icon(
                            PlayLiteIcons.SkipNext,
                            contentDescription = "Siguiente",
                            tint = if (playbackState.hasNext) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Bottom Timeline & Utility Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    val duration = playbackState.durationMs.coerceAtLeast(1L)
                    val displayPosition = if (isScrubbing) {
                        (scrubFraction * duration).toLong()
                    } else {
                        playbackState.positionMs
                    }
                    val sliderValue = if (isScrubbing) {
                        scrubFraction
                    } else {
                        (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    }

                    Slider(
                        value = sliderValue,
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubFraction = value
                        },
                        onValueChangeFinished = {
                            playbackManager.seekTo((scrubFraction * duration).toLong())
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${FormatUtils.formatDuration(displayPosition)} / ${FormatUtils.formatDuration(playbackState.durationMs)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .clickable { playbackManager.cyclePlaybackSpeed() }
                            ) {
                                Text(
                                    text = formatSpeed(playbackState.playbackSpeed),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
                                    resizeToastText = resizeModes[resizeModeIndex].second
                                }
                            ) {
                                Icon(PlayLiteIcons.AspectRatio, contentDescription = "Ajuste", tint = Color.White)
                            }

                            IconButton(
                                onClick = {
                                    activity?.let { act ->
                                        val isLandscape =
                                            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                        act.requestedOrientation = if (isLandscape) {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    }
                                }
                            ) {
                                Icon(PlayLiteIcons.ScreenRotation, contentDescription = "Rotar", tint = Color.White)
                            }

                            IconButton(onClick = { isLocked = true }) {
                                Icon(PlayLiteIcons.LockOpen, contentDescription = "Bloquear", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioPlayerView(
    playbackState: PlaybackUiState,
    playbackManager: PlaybackManager,
    isFavorite: Boolean,
    visualizerStyle: AudioVisualizerStyle,
    lyrics: List<LrcLine>,
    sleepTimerState: SleepTimerState,
    eqEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onSelectVisualizerStyle: (AudioVisualizerStyle) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onPickLrcFile: () -> Unit,
    onMinimize: () -> Unit
) {
    val context = LocalContext.current
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var albumArt by remember(playbackState.mediaUri, playbackState.albumId) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(playbackState.mediaUri, playbackState.albumId) {
        albumArt = if (playbackState.mediaUri.isNotBlank()) {
            ThumbnailCache.loadAlbumArt(
                context = context,
                audioUri = Uri.parse(playbackState.mediaUri),
                albumId = playbackState.albumId,
                sizePx = 512
            )
        } else {
            null
        }
    }

    LaunchedEffect(playbackState.resumedFromMs) {
        if (playbackState.resumedFromMs > 0L) {
            delay(5_000L)
            playbackManager.clearResumedBanner()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with Back, Queue Counter, Favorite, Playlist & Speed
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onMinimize) {
                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Minimizar")
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "REPRODUCIENDO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (playbackState.playlistSize > 1) {
                        Text(
                            text = "${playbackState.currentIndex + 1} de ${playbackState.playlistSize}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenAddToPlaylist) {
                        Icon(
                            PlayLiteIcons.PlaylistAdd,
                            contentDescription = "Agregar a lista",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) PlayLiteIcons.Favorite else PlayLiteIcons.FavoriteBorder,
                            contentDescription = if (isFavorite) "Quitar de favoritos" else "Favorito",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Visualization Mode Switcher (Clásica | Niveles | Carátula | Letras)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AudioVisualizerStyle.entries.forEach { style ->
                    val icon = when (style) {
                        AudioVisualizerStyle.DEFAULT -> PlayLiteIcons.MusicNote
                        AudioVisualizerStyle.LEVEL_BARS -> PlayLiteIcons.Equalizer
                        AudioVisualizerStyle.ALBUM_ART -> PlayLiteIcons.Album
                        AudioVisualizerStyle.LYRICS -> PlayLiteIcons.Lyrics
                    }
                    FilterChip(
                        selected = visualizerStyle == style,
                        onClick = { onSelectVisualizerStyle(style) },
                        label = { Text(style.label, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.35f))

            // Central Visualization Area
            if (visualizerStyle == AudioVisualizerStyle.LYRICS) {
                LyricsPanel(
                    lyrics = lyrics,
                    positionMs = playbackState.positionMs,
                    onSeekTo = { playbackManager.seekTo(it) },
                    onPickLrcFile = onPickLrcFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                                )
                            )
                        )
                        .clickable {
                            val all = AudioVisualizerStyle.entries
                            onSelectVisualizerStyle(all[(visualizerStyle.ordinal + 1) % all.size])
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when (visualizerStyle) {
                        AudioVisualizerStyle.DEFAULT -> {
                            Icon(
                                imageVector = PlayLiteIcons.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(92.dp)
                            )
                        }

                        AudioVisualizerStyle.LEVEL_BARS -> {
                            AudioLevelBarsVisualizer(
                                isPlaying = playbackState.isPlaying,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 18.dp, vertical = 28.dp)
                            )
                        }

                        AudioVisualizerStyle.ALBUM_ART -> {
                            val bmp = albumArt
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Carátula del álbum",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = PlayLiteIcons.Album,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(88.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = playbackState.album.ifBlank { "Sin carátula incrustada" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        AudioVisualizerStyle.LYRICS -> Unit
                    }

                    if (playbackState.extension.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = playbackState.extension,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Title, Artist & OST / Album Name
            Text(
                text = playbackState.title.ifBlank { "Sin título" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = playbackState.artist.ifBlank { "Audio local" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (playbackState.album.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "OST: ${playbackState.album}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            // Resumed banner for long podcasts / audio
            if (playbackState.resumedFromMs > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reanudado en ${FormatUtils.formatDuration(playbackState.resumedFromMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(
                            onClick = {
                                playbackManager.seekTo(0L)
                                playbackManager.clearResumedBanner()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("0:00", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            playbackState.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.weight(0.3f))

            // Scrubbable Progress Bar
            val duration = playbackState.durationMs.coerceAtLeast(1L)
            val displayPosition = if (isScrubbing) {
                (scrubFraction * duration).toLong()
            } else {
                playbackState.positionMs
            }
            val sliderValue = if (isScrubbing) {
                scrubFraction
            } else {
                (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            }

            Slider(
                value = sliderValue,
                onValueChange = {
                    isScrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    playbackManager.seekTo((scrubFraction * duration).toLong())
                    isScrubbing = false
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FormatUtils.formatDuration(displayPosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FormatUtils.formatDuration(playbackState.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { playbackManager.toggleShuffle() }) {
                    Icon(
                        imageVector = PlayLiteIcons.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (playbackState.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                IconButton(onClick = { playbackManager.skipPrevious() }) {
                    Icon(
                        PlayLiteIcons.SkipPrevious,
                        contentDescription = "Anterior",
                        modifier = Modifier.size(34.dp)
                    )
                }

                FilledIconButton(
                    onClick = { playbackManager.togglePlayPause() },
                    modifier = Modifier.size(66.dp),
                    shape = CircleShape
                ) {
                    if (playbackState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isPlaying) PlayLiteIcons.Pause else PlayLiteIcons.Play,
                            contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { playbackManager.skipNext() },
                    enabled = playbackState.hasNext
                ) {
                    Icon(
                        PlayLiteIcons.SkipNext,
                        contentDescription = "Siguiente",
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(onClick = { playbackManager.cycleRepeatMode() }) {
                    val repeatIcon = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                        PlayLiteIcons.RepeatOne
                    } else {
                        PlayLiteIcons.Repeat
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repetir",
                        tint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick utility row: EQ | -10s | Speed | +10s | Sleep Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenEqualizer) {
                    Icon(
                        PlayLiteIcons.Equalizer,
                        contentDescription = "Ecualizador",
                        tint = if (eqEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = { playbackManager.seekBy(-10_000L) }) {
                    Icon(
                        PlayLiteIcons.Replay10,
                        contentDescription = "Retroceder 10 s",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { playbackManager.cyclePlaybackSpeed() }
                ) {
                    Text(
                        text = formatSpeed(playbackState.playbackSpeed),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                IconButton(onClick = { playbackManager.seekBy(10_000L) }) {
                    Icon(
                        PlayLiteIcons.Forward10,
                        contentDescription = "Adelantar 10 s",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = if (sleepTimerState.isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable(onClick = onOpenSleepTimer)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            PlayLiteIcons.Timer,
                            contentDescription = "Temporizador de apagado",
                            tint = if (sleepTimerState.isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        if (sleepTimerState.isActive) {
                            Text(
                                text = if (sleepTimerState.stopAtEndOfTrack) "Fin" else FormatUtils.formatDuration(sleepTimerState.remainingMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    lyrics: List<LrcLine>,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onPickLrcFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeIdx = remember(lyrics, positionMs) {
        LrcParser.findActiveIndex(lyrics, positionMs)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && activeIdx < lyrics.size) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier.clip(RoundedCornerShape(22.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        if (lyrics.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    PlayLiteIcons.Lyrics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Sin letras sincronizadas cargadas",
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Carga un archivo .lrc y PlayLite lo recordará para esta canción.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(onClick = onPickLrcFile) {
                    Text("Cargar archivo .lrc")
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    itemsIndexed(lyrics) { idx, line ->
                        val isCurrent = idx == activeIdx
                        Text(
                            text = line.text,
                            style = if (isCurrent) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = line.timeMs >= 0L) {
                                    onSeekTo(line.timeMs)
                                }
                                .padding(vertical = 2.dp)
                        )
                    }
                }

                // Small button in corner to swap .lrc file anytime
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clickable(onClick = onPickLrcFile)
                ) {
                    Text(
                        text = ".lrc",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioLevelBarsVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val liveLevels by AudioLevelBus.levels.collectAsStateWithLifecycle()
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    var tick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            // Only advance fallback animation tick when PCM stream is inactive (avoids double redraws)
            val hasRecentPcm = (System.currentTimeMillis() - AudioLevelBus.lastUpdateMs) < 500L
            if (!hasRecentPcm) {
                tick++
                delay(60L)
            } else {
                delay(250L)
            }
        }
    }

    Canvas(modifier = modifier) {
        val barCount = AudioLevelBus.BAND_COUNT
        val spacing = size.width * 0.018f
        val barWidth = ((size.width - spacing * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val hasRecentPcm = (System.currentTimeMillis() - AudioLevelBus.lastUpdateMs) < 500L
        val barBrush = Brush.verticalGradient(
            colors = listOf(secondaryColor, primaryColor)
        )

        for (i in 0 until barCount) {
            val rawLevel = when {
                !isPlaying -> 0.06f
                hasRecentPcm && i < liveLevels.size -> liveLevels[i].coerceIn(0.06f, 1f)
                else -> {
                    val phase = tick * 0.22 + i * 0.55
                    (0.25f + 0.5f * ((sin(phase) + 1.0) * 0.5).toFloat()).coerceIn(0.08f, 0.92f)
                }
            }
            val barHeight = (size.height * rawLevel).coerceAtLeast(6f)
            val left = i * (barWidth + spacing)
            val top = size.height - barHeight

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

private fun formatSpeed(speed: Float): String {
    return if (speed == speed.toInt().toFloat()) {
        "${speed.toInt()}x"
    } else {
        "${speed}x"
    }
}

/**
 * Hardened Google Drive Streaming Player (Tier-2 automatic failover when Google Drive enforces
 * raw-download quota limits on `drive.usercontent.google.com/download`).
 *
 * Key features:
 * - Enables third-party cookies required by Google's `googlevideo.com` / `youtube.googleapis.com` player
 * - Full native fullscreen support (`onShowCustomView` / `onHideCustomView`) with immersive system bars
 * - Mobile Chrome User-Agent so Google Drive video controls fit comfortably on phone screens
 * - Strictly restricts navigation to HTTPS Google streaming domains and blocks file/camera/mic access
 */
@Composable
fun DriveWebPreviewScreen(
    title: String,
    previewUrl: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var loadProgress by remember { mutableIntStateOf(10) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val exitFullscreen: () -> Unit = {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        customFullscreenView = null
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler {
        if (customFullscreenView != null) {
            exitFullscreen()
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(PlayLiteIcons.ArrowBack, contentDescription = "Volver", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Google Drive" },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Reproductor Drive • Streaming adaptativo",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(
                    onClick = {
                        loadProgress = 15
                        webViewRef?.reload()
                    }
                ) {
                    Icon(PlayLiteIcons.Refresh, contentDescription = "Recargar", tint = Color.White)
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        keepScreenOn = true
                        setBackgroundColor(android.graphics.Color.BLACK)

                        // Third-party cookies are required by Google Drive's embedded googlevideo player
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            allowFileAccess = false
                            allowContentAccess = false
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            builtInZoomControls = false
                            displayZoomControls = false
                            userAgentString =
                                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                customViewCallback?.onCustomViewHidden()
                                customFullscreenView = view
                                customViewCallback = callback
                                activity?.let { act ->
                                    val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                                    controller.systemBarsBehavior =
                                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                    controller.hide(WindowInsetsCompat.Type.systemBars())
                                }
                            }

                            override fun onHideCustomView() {
                                exitFullscreen()
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                // Deny camera/mic/sensors inside embedded web preview for strict privacy
                                request?.deny()
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url ?: return true
                                val host = url.host?.lowercase().orEmpty()
                                val allowed = url.scheme.equals("https", ignoreCase = true) && (
                                    host == "google.com" ||
                                        host.endsWith(".google.com") ||
                                        host.endsWith(".googleusercontent.com") ||
                                        host.endsWith(".googleapis.com") ||
                                        host.endsWith(".googlevideo.com") ||
                                        host.endsWith(".gstatic.com") ||
                                        host == "youtube.com" ||
                                        host.endsWith(".youtube.com") ||
                                        host.endsWith(".ytimg.com")
                                    )
                                return !allowed
                            }
                        }
                        loadUrl(previewUrl)
                    }
                },
                onRelease = { webView ->
                    webView.keepScreenOn = false
                    webView.stopLoading()
                    webView.destroy()
                    webViewRef = null
                }
            )
        }

        // Native fullscreen overlay when user taps the fullscreen button inside Google Drive's video player
        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        keepScreenOn = true
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                onRelease = { container ->
                    container.removeAllViews()
                }
            )
        }
    }
}
