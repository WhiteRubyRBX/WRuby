package app.whiteruby.wruby.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.whiteruby.wruby.data.StreamDescriptor
import app.whiteruby.wruby.data.Track
import com.google.common.util.concurrent.ListenableFuture

/**
 * Owns the app-side connection to the MediaSessionService.
 * A catalog item is never sent to the player until a resolver supplies an HTTPS stream URL.
 */
class PlaybackConnection(context: Context) {
    private val appContext = context.applicationContext
    private val token = SessionToken(
        appContext,
        ComponentName(appContext, WRubyPlaybackService::class.java)
    )

    val controllerFuture: ListenableFuture<MediaController> =
        MediaController.Builder(appContext, token).buildAsync()

    fun play(track: Track, stream: StreamDescriptor) {
        require(stream.trackId == track.id) { "Stream does not belong to this track." }
        val uri = Uri.parse(stream.url)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "WRuby accepts HTTPS streams only."
        }
        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMimeType(stream.mimeType)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUrl?.let(Uri::parse))
                    .build()
            )
            .build()
        controllerFuture.get().apply {
            setMediaItem(item)
            prepare()
            play()
        }
    }

    fun release() {
        MediaController.releaseFuture(controllerFuture)
    }
}
