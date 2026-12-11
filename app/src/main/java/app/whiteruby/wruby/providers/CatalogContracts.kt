package app.whiteruby.wruby.providers

import app.whiteruby.wruby.data.Lyrics
import app.whiteruby.wruby.data.PlaylistTrack
import app.whiteruby.wruby.data.StreamDescriptor
import app.whiteruby.wruby.data.Track

/** Catalog metadata and playable media are deliberately separate capabilities. */
interface OnlineCatalogProvider {
    val providerId: String

    suspend fun searchTracks(query: String, limit: Int = 25): List<Track>
    suspend fun getTrackDetails(trackId: String): Track?
    suspend fun getPlaylist(playlistId: String): List<Track>
}

/** Implementations must return a lawful, temporary HTTPS stream, never a local file path. */
interface StreamResolver {
    val resolverId: String
    suspend fun resolveStream(track: Track): StreamDescriptor
}

interface LyricsProvider {
    val providerId: String
    suspend fun findLyrics(title: String, artist: String, durationMs: Long? = null): Lyrics?
}

interface ExternalPlaylistProvider {
    val providerId: String
    suspend fun readPlaylist(playlistUrl: String): List<PlaylistTrack>
}

/**
 * Imports external playlist metadata by matching each item against an online catalog.
 * Only matched catalog metadata is stored in WRuby; source audio is never imported.
 */
class PlaylistImportResolver(
    private val playbackCatalog: OnlineCatalogProvider
) {
    suspend fun resolve(items: List<PlaylistTrack>): PlaylistImportResult {
        val imported = mutableListOf<Track>()
        val unmatched = mutableListOf<PlaylistTrack>()

        items.forEach { item ->
            val query = listOf(item.title, item.artist).joinToString(" ")
            val candidates = playbackCatalog.searchTracks(query, limit = 8)
            val match = candidates
                .map { candidate -> candidate to similarity(item, candidate.title, candidate.artist) }
                .maxByOrNull { it.second }
                ?.takeIf { it.second >= MATCH_THRESHOLD }
                ?.first

            if (match == null) unmatched += item else imported += match
        }
        return PlaylistImportResult(imported, unmatched)
    }

    private fun similarity(item: PlaylistTrack, title: String, artist: String): Double {
        val titleScore = tokenSimilarity(item.title, title)
        val artistScore = tokenSimilarity(item.artist, artist)
        return titleScore * 0.62 + artistScore * 0.38
    }

    private fun tokenSimilarity(left: String, right: String): Double {
        fun normalize(value: String) = value.lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^]]*\\]"), " ")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .split(Regex("\\s+"))
            .filter(String::isNotBlank)
            .toSet()

        val a = normalize(left)
        val b = normalize(right)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }

    companion object {
        private const val MATCH_THRESHOLD = 0.68
    }
}

data class PlaylistImportResult(
    val imported: List<Track>,
    val unmatched: List<PlaylistTrack>
)
