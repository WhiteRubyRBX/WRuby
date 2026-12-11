package app.whiteruby.wruby.providers

import app.whiteruby.wruby.data.CatalogSource
import app.whiteruby.wruby.data.StreamDescriptor
import app.whiteruby.wruby.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Jamendo's official read API catalog and stream adapter.
 *
 * Jamendo tracks are published under Creative Commons licenses. The license URL and source page
 * are retained with the track so the UI can attribute the artist and expose the license.
 * Only the API's audio stream URL is passed to Media3; it is never written to the local database.
 */
class JamendoCatalogProvider(
    private val clientId: String
) : OnlineCatalogProvider, StreamResolver {
    override val providerId: String = "jamendo"
    override val resolverId: String = "jamendo-stream"

    init {
        require(clientId.isNotBlank()) { "Jamendo Client ID is required." }
    }

    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            require(query.isNotBlank()) { "Search query cannot be empty." }
            val json = request(
                "tracks",
                mapOf(
                    "search" to query,
                    "limit" to limit.coerceIn(1, 50).toString(),
                    "audioformat" to "mp32",
                    "track_type" to "single albumtrack",
                    "include" to "licenses"
                )
            )
            parseTracks(json)
        }

    override suspend fun getTrackDetails(trackId: String): Track? =
        withContext(Dispatchers.IO) {
            val id = parseTrackId(trackId)
            val json = request(
                "tracks",
                mapOf(
                    "id" to id,
                    "limit" to "1",
                    "audioformat" to "mp32",
                    "include" to "licenses"
                )
            )
            parseTracks(json).firstOrNull()
        }

    override suspend fun getPlaylist(playlistId: String): List<Track> {
        throw UnsupportedOperationException(
            "Jamendo playlist browsing is not implemented by this catalog adapter."
        )
    }

    override suspend fun resolveStream(track: Track): StreamDescriptor =
        withContext(Dispatchers.IO) {
            require(track.source == CatalogSource.JAMENDO) {
                "Jamendo can only resolve tracks returned by its own catalog."
            }
            val id = parseTrackId(track.id)
            val json = request(
                "tracks",
                mapOf(
                    "id" to id,
                    "limit" to "1",
                    "audioformat" to "mp32",
                    "include" to "licenses"
                )
            )
            val item = json.optJSONArray("results")?.optJSONObject(0)
                ?: throw IOException("Jamendo no longer returns this track.")
            val licenseUrl = item.optString("license_ccurl")
            if (!licenseUrl.contains("creativecommons.org/licenses/")) {
                throw IOException("This Jamendo track does not expose an eligible Creative Commons license.")
            }
            val streamUrl = item.optString("audio")
                .takeIf { it.isNotBlank() && it != "null" }
                ?: throw IOException("Jamendo did not provide a playable stream for this track.")
            val uri = URL(streamUrl)
            if (uri.protocol != "https" || uri.host.isNullOrBlank()) {
                throw IOException("Jamendo returned an invalid or non-HTTPS stream URL.")
            }
            StreamDescriptor(
                trackId = track.id,
                url = streamUrl,
                mimeType = "audio/mpeg"
            )
        }

    private fun parseTracks(json: JSONObject): List<Track> {
        val items = json.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: continue
                val title = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                val artist = item.optString("artist_name").ifBlank { "Artista independente" }
                val image = item.optString("image").takeIf { it.isNotBlank() && it != "null" }
                val license = item.optString("license_ccurl")
                    .takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?.replaceFirst("http://", "https://")
                if (license?.contains("creativecommons.org/licenses/") != true) continue
                val durationSeconds = item.optLong("duration").takeIf { it > 0L }
                add(
                    Track(
                        id = "jamendo:$id",
                        title = title,
                        artist = artist,
                        album = item.optString("album_name").takeIf { it.isNotBlank() && it != "null" },
                        artworkUrl = image,
                        durationMs = durationSeconds?.times(1_000L),
                        source = CatalogSource.JAMENDO,
                        artistId = item.optString("artist_id").takeIf { it.isNotBlank() && it != "null" },
                        licenseUrl = license,
                        sourceUrl = "https://www.jamendo.com/track/$id"
                    )
                )
            }
        }
    }

    private fun request(endpoint: String, parameters: Map<String, String>): JSONObject {
        val query = (parameters + mapOf(
            "client_id" to clientId,
            "format" to "json"
        )).entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = (URL("$BASE_URL/$endpoint/?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() }
                throw IOException("Jamendo API HTTP $status: ${body?.take(250).orEmpty()}")
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                JSONObject(it.readText())
            }
            val headers = json.optJSONObject("headers")
            if (headers?.optString("status") == "error") {
                throw IOException(
                    "Jamendo API: ${headers.optString("error_message", "unknown API error")}"
                )
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun parseTrackId(value: String): String {
        val id = value.removePrefix("jamendo:")
        require(id.isNotBlank() && id.all(Char::isDigit)) {
            "Invalid Jamendo track ID."
        }
        return id
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        private const val BASE_URL = "https://api.jamendo.com/v3.0"
        private const val USER_AGENT = "WRuby-Android"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
