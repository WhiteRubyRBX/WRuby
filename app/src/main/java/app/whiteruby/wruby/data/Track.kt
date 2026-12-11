package app.whiteruby.wruby.data

/**
 * Metadata for an online catalog item. A Track never represents a local audio file.
 * Stream URLs are intentionally transient and must not be persisted in the library.
 */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    val source: CatalogSource,
    val artistId: String? = null,
    val genres: Set<String> = emptySet(),
    val tags: Set<String> = emptySet()
)

enum class CatalogSource {
    YOUTUBE_MUSIC,
    SPOTIFY_METADATA,
    OTHER
}

data class StreamDescriptor(
    val trackId: String,
    val url: String,
    val mimeType: String? = null,
    val expiresAtEpochMs: Long? = null,
    val headers: Map<String, String> = emptyMap()
)

data class Lyrics(
    val trackId: String,
    val plainText: String? = null,
    val syncedText: String? = null,
    val attribution: String? = null,
    val sourceUrl: String? = null
)

data class PlaylistTrack(
    val externalId: String?,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null
)
