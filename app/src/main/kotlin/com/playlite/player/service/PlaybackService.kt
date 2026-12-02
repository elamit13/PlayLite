package com.playlite.player.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.playlite.player.MainActivity
import com.playlite.player.data.DriveLinkResolver
import com.playlite.player.data.UserPreferences
import com.playlite.player.player.AudioEffectsBridge
import com.playlite.player.player.AudioLevelBus
import com.playlite.player.player.AudioLevelProcessor
import com.playlite.player.player.PlaybackManager
import com.playlite.player.player.SmartMediaDataSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

/**
 * Foreground Media3 service enabling:
 * - All audio & video formats via Hardware decoders + NextLib FFmpeg fallback
 * - Real-time audio level bars via lightweight PCM AudioProcessor (no mic permission needed)
 * - Native Android Equalizer + Bass Boost attached to ExoPlayer's audio session
 * - Background & screen-off Sleep Timer with smooth fade-out
 * - Automatic resume-position saving for videos and long podcasts/audios (>= 3 min)
 */
class PlaybackService : MediaSessionService() {

    companion object {
        // Save resume point for all videos, and for long audio tracks (podcasts/audiobooks >= 3 min)
        private const val LONG_AUDIO_RESUME_THRESHOLD_MS = 180_000L
        private const val MIN_RESUME_SAVE_MS = 5_000L
    }

    private var mediaSession: MediaSession? = null
    private lateinit var userPrefs: UserPreferences
    private var lastTrackedUri: String = ""
    private var lastTrackedIsVideo: Boolean = false
    private var lastTrackedDurationMs: Long = 0L

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        userPrefs = UserPreferences(this)

        val audioLevelProcessor = AudioLevelProcessor()

        val renderersFactory = object : NextRenderersFactory(this@PlaybackService) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setAudioProcessors(arrayOf(audioLevelProcessor))
                    .build()
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            setEnableDecoderFallback(true)
        }

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        // Route Google Drive URLs through DriveChunkedDataSource (bounded 512KB/256KB HTTP 206 chunks
        // with anti-HTML retry & uuid refresh), and all local / non-Drive streams through DefaultDataSource.
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(DriveLinkResolver.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(20_000)
        val baseDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val smartDataSourceFactory = SmartMediaDataSourceFactory(baseDataSourceFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 30_000,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .setTargetBufferBytes(16 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(smartDataSourceFactory, extractorsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        AudioEffectsBridge.attachPlayer(this, player)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffectsBridge.onAudioSessionIdChanged(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    AudioLevelBus.clear()
                    persistCurrentResumePosition(player)
                } else {
                    snapshotCurrentTrackMeta(player)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Save previous item's position if switching manually; clear if auto-finished
                if (lastTrackedUri.isNotBlank()) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        userPrefs.saveResumePosition(lastTrackedUri, 0L)
                    } else {
                        persistResumeFor(
                            uri = lastTrackedUri,
                            isVideo = lastTrackedIsVideo,
                            positionMs = player.currentPosition,
                            durationMs = lastTrackedDurationMs
                        )
                    }
                }
                AudioEffectsBridge.onTrackTransitionOrEnd(reason)
                snapshotCurrentTrackMeta(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    snapshotCurrentTrackMeta(player)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (lastTrackedUri.isNotBlank()) {
                        userPrefs.saveResumePosition(lastTrackedUri, 0L)
                    }
                    if (AudioEffectsBridge.sleepTimerState.value.stopAtEndOfTrack) {
                        AudioEffectsBridge.cancelSleepTimer()
                    }
                }
            }
        })

        val openPlayerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
        }
        val sessionPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openPlayerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionPendingIntent)
            .build()
    }

    private fun snapshotCurrentTrackMeta(player: Player) {
        val item = player.currentMediaItem ?: return
        val extras = item.mediaMetadata.extras
        lastTrackedUri = extras?.getString(PlaybackManager.EXTRA_MEDIA_URI)
            ?: item.mediaId
        lastTrackedIsVideo = extras?.getBoolean(PlaybackManager.EXTRA_IS_VIDEO, false) ?: false
        if (player.duration > 0L) {
            lastTrackedDurationMs = player.duration
        }
    }

    private fun persistCurrentResumePosition(player: Player) {
        val item = player.currentMediaItem ?: return
        val extras = item.mediaMetadata.extras
        val uri = extras?.getString(PlaybackManager.EXTRA_MEDIA_URI) ?: item.mediaId
        val isVideo = extras?.getBoolean(PlaybackManager.EXTRA_IS_VIDEO, false) ?: false
        val duration = player.duration.coerceAtLeast(0L)
        persistResumeFor(uri, isVideo, player.currentPosition, duration)
    }

    private fun persistResumeFor(uri: String, isVideo: Boolean, positionMs: Long, durationMs: Long) {
        if (uri.isBlank()) return
        val eligible = isVideo || durationMs >= LONG_AUDIO_RESUME_THRESHOLD_MS
        if (!eligible) return

        val nearEnd = durationMs > 0L && positionMs >= (durationMs * 0.95).toLong()
        if (nearEnd || positionMs < MIN_RESUME_SAVE_MS) {
            userPrefs.saveResumePosition(uri, 0L)
        } else {
            userPrefs.saveResumePosition(uri, positionMs)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null) {
            persistCurrentResumePosition(player)
        }
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.player?.let { persistCurrentResumePosition(it) }
        AudioEffectsBridge.detachPlayer()
        AudioLevelBus.clear()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
