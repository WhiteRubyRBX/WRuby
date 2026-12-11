package app.whiteruby.wruby.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.core.content.ContextCompat
import app.whiteruby.wruby.data.StreamDescriptor
import app.whiteruby.wruby.data.Track

/**
 * App-side connection to the MediaSessionService.
 * A catalog item is never sent to the player until a resolver supplies an HTTPS stream URL.
 */
class PlaybackConnection(context: Context) {
    private val appContext = context.applicationContext
    private var onPlaybackError: ((Throwable) -> Unit)? = null
    private var onPlaybackReady: (() -> Unit)? = null
    private var onPlayingChanged: ((Boolean) -> Unit)? = null
    private val playerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            onPlaybackError?.invoke(error)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                onPlaybackReady?.invoke()
                onPlaybackReady = null
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            onPlayingChanged?.invoke(isPlaying)
        }
    }

    private val controllerFuture =
        MediaController.Builder(
            appContext,
            SessionToken(appContext, ComponentName(appContext, WRubyPlaybackService::class.java))
        ).buildAsync()

    fun play(
        track: Track,
        stream: StreamDescriptor,
        onError: (Throwable) -> Unit = {},
        onReady: () -> Unit = {},
        onIsPlayingChanged: (Boolean) -> Unit = {}
    ) {
        if (stream.trackId != track.id) {
            onError(IllegalArgumentException("Stream does not belong to this track."))
            return
        }

        if (stream.expiresAtEpochMs?.let { it <= System.currentTimeMillis() } == true) {
            onError(IllegalStateException("The stream URL has expired; resolve it again."))
            return
        }
        if (stream.headers.isNotEmpty()) {
            onError(UnsupportedOperationException("Per-stream HTTP headers are not supported by this controller adapter yet."))
            return
        }

        val uri = Uri.parse(stream.url)
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            onError(IllegalArgumentException("WRuby accepts valid HTTPS streams only."))
            return
        }

        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .apply { if (stream.mimeType != null) setMimeType(stream.mimeType) }
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUrl?.let(Uri::parse))
                    .build()
            )
            .build()

        controllerFuture.addListener(
            {
                runCatching {
                    controllerFuture.get().apply {
                        removeListener(playerListener)
                        addListener(playerListener)
                        onPlaybackError = onError
                        onPlaybackReady = onReady
                        onPlayingChanged = onIsPlayingChanged
                        setMediaItem(item)
                        prepare()
                        play()
                    }
                }.onFailure(onError)
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun pause() {
        controllerFuture.addListener(
            { runCatching { controllerFuture.get().pause() } },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun resume() {
        controllerFuture.addListener(
            { runCatching { controllerFuture.get().play() } },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun release() {
        controllerFuture.addListener(
            { runCatching { controllerFuture.get().removeListener(playerListener) } },
            ContextCompat.getMainExecutor(appContext)
        )
        MediaController.releaseFuture(controllerFuture)
    }
}
