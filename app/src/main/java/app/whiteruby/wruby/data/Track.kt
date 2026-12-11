package app.whiteruby.wruby.data

/**
 * Metadata for an online catalog item. A Track never represents a local audio file.
 * Stream URLs are transient and must never be persisted in the library database.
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
    val tags: Set<String> = emptySet(),
    val licenseUrl: String? = null,
    val sourceUrl: String? = null
)

enum class CatalogSource {
    YOUTUBE_MUSIC,
    YOUTUBE_DATA_API,
    JAMENDO,
    SPOTIFY_METADATA,
    OTHER;

    companion object {
        fun fromStorage(value: String?): CatalogSource =
            entries.firstOrNull { it.name == value } ?: OTHER
    }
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

data class UserPlaylist(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val trackCount: Int = 0
)
