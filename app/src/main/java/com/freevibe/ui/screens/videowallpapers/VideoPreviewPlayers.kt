package com.freevibe.ui.screens.videowallpapers

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.PlayerPool
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadManagerListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.compose.lifecycle.rememberPooledPlayer
import com.freevibe.BuildConfig

/** One preview plays at a time. The second player is for the moment one page hands over to the next. */
internal const val VIDEO_PREVIEW_POOL_SIZE = 2
private const val VIDEO_PREVIEW_PRELOAD_MS = 3_000L

/**
 * The players behind the feed's and the full-screen preview's videos. Each is handed from one video
 * to the next instead of being built again, and the video after the one playing is opened early.
 * A player that's waiting for its next video holds no decoder.
 */
// Media3 1.11 reclassified experimentalSetDynamicSchedulingEnabled from UnstableApi
// to ExperimentalApi, so opting into UnstableApi alone no longer covers it.
@OptIn(UnstableApi::class, ExperimentalApi::class)
internal class VideoPreviewPlayers(context: Context, dataSourceFactory: DataSource.Factory) {
    private val preloaderBuilder =
        DefaultPreloadManager.Builder(context) {
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(VIDEO_PREVIEW_PRELOAD_MS)
        }.setDataSourceFactory(dataSourceFactory)
    private val preloader = preloaderBuilder.build()
    private val held = mutableSetOf<MediaItem>()
    private val failedEarly = mutableSetOf<MediaItem>()

    val pool = PlayerPool(VIDEO_PREVIEW_POOL_SIZE) {
        // Built by the preloader, because a player can only take over what was loaded on its thread.
        preloaderBuilder.buildExoPlayer(
            ExoPlayer.Builder(context).experimentalSetDynamicSchedulingEnabled(true),
        ).apply {
            repeatMode = Player.REPEAT_MODE_ALL
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            volume = 0f
        }
    }

    init {
        preloader.addListener(
            object : PreloadManagerListener {
                override fun onError(exception: PreloadException) {
                    if (exception.mediaItem in held) failedEarly += exception.mediaItem
                }
            },
        )
    }

    /** Opens [next] while [current] plays, and lets go of everything else. */
    fun preload(current: MediaItem?, next: MediaItem?) {
        (held - setOfNotNull(current, next)).forEach(::drop)
        if (next == null || next in held) return
        hold(next)
        preloader.invalidate()
    }

    fun play(player: ExoPlayer, item: MediaItem) {
        // What failed before its turn gets a clean start, since the network may be back by now.
        if (item in failedEarly) drop(item)
        if (item !in held) hold(item)
        player.setMediaSource(checkNotNull(preloader.getMediaSource(item)))
        player.prepare()
        player.play()
    }

    fun release() {
        pool.release()
        preloader.release()
    }

    private fun hold(item: MediaItem) {
        preloader.add(item, 0)
        held += item
    }

    private fun drop(item: MediaItem) {
        preloader.remove(item)
        held -= item
        failedEarly -= item
    }
}

/** The players for as long as the caller stays on screen. */
@OptIn(UnstableApi::class)
@Composable
internal fun rememberVideoPreviewPlayers(dataSourceFactory: () -> DataSource.Factory): VideoPreviewPlayers {
    val context = LocalContext.current.applicationContext
    val players = remember { VideoPreviewPlayers(context, dataSourceFactory()) }
    DisposableEffect(players) { onDispose { players.release() } }
    return players
}

/** Borrows a player for [item] until it leaves the composition. Null until one is free. */
@OptIn(UnstableApi::class)
@Composable
internal fun rememberVideoPreviewPlayer(
    players: VideoPreviewPlayers,
    item: MediaItem,
    onBuffering: (Boolean) -> Unit = {},
    onFailed: (PlaybackException) -> Unit = {},
): ExoPlayer? = key(players, item) {
    val currentOnBuffering by rememberUpdatedState(onBuffering)
    val currentOnFailed by rememberUpdatedState(onFailed)
    val listeners = remember {
        listOf(
            VideoPreviewTimer(),
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    currentOnBuffering(playbackState == Player.STATE_IDLE || playbackState == Player.STATE_BUFFERING)
                }

                override fun onPlayerError(error: PlaybackException) = currentOnFailed(error)
            },
        )
    }
    val player = rememberPooledPlayer(
        mediaItem = item,
        playerPool = players.pool,
        playerSetup = { player ->
            listeners.forEach(player::addListener)
            players.play(player, item)
        },
        playerTeardown = { player -> listeners.forEach(player::removeListener) },
    )
    var resumeOnStart by remember { mutableStateOf(false) }
    LifecycleStartEffect(player) {
        if (resumeOnStart) player?.play()
        onStopOrDispose {
            resumeOnStart = player?.playWhenReady == true
            player?.pause()
        }
    }
    player
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoPreviewSurface(player: Player?, showBuffering: Int, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                // Let the codec crop into fixed view bounds. PlayerView zoom
                // resizes its SurfaceView after format discovery, which can
                // exhaust Qualcomm BufferQueues on large aspect-ratio changes.
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                setShowBuffering(showBuffering)
            }
        },
        update = { it.player = player },
        // The player outlives this view, and would keep it through the listener the view adds.
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

/** Debug builds log how long a preview took to show its first frame, as sound previews do for playback. */
internal class VideoPreviewTimer : Player.Listener {
    private val startedAtMs = SystemClock.elapsedRealtime()
    private var shown = false

    override fun onRenderedFirstFrame() {
        if (shown) return
        shown = true
        if (BuildConfig.DEBUG) Log.d("VideoPreview", "First frame in ${SystemClock.elapsedRealtime() - startedAtMs}ms")
    }
}
