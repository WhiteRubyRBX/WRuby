package app.whiteruby.wruby.providers

import app.whiteruby.wruby.data.PlaylistTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Reads Spotify playlist metadata through the official Web API.
 *
 * The access-token supplier must be backed by the app's OAuth Authorization Code + PKCE flow.
 * This class never receives a client secret and never accesses Spotify audio streams.
 */
class SpotifyPlaylistProvider(
    private val accessToken: suspend () -> String
) : ExternalPlaylistProvider {
    override val providerId: String = "spotify-web-api"

    override suspend fun readPlaylist(playlistUrl: String): List<PlaylistTrack> =
        withContext(Dispatchers.IO) {
            val playlistId = extractPlaylistId(playlistUrl)
            val token = accessToken().takeIf { it.isNotBlank() }
                ?: throw IOException("Spotify access token is missing.")

            val result = mutableListOf<PlaylistTrack>()
            var offset = 0
            var total = Int.MAX_VALUE
            while (offset < total && offset < MAX_ITEMS) {
                val json = get(
                    "playlists/$playlistId/items",
                    token,
                    mapOf("limit" to PAGE_SIZE.toString(), "offset" to offset.toString())
                )
                val items = json.optJSONArray("items") ?: break
                total = json.optInt("total", offset + items.length())
                for (index in 0 until items.length()) {
                    val wrapper = items.optJSONObject(index) ?: continue
                    if (wrapper.optBoolean("is_local", false)) continue
                    val track = wrapper.optJSONObject("item")
                        ?: wrapper.optJSONObject("track")
                        ?: continue
                    if (track.optString("type") != "track") continue
                    val title = track.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val artists = track.optJSONArray("artists")
                    val artistNames = buildList {
                        if (artists != null) {
                            for (artistIndex in 0 until artists.length()) {
                                artists.optJSONObject(artistIndex)?.optString("name")
                                    ?.takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }
                    val album = track.optJSONObject("album")
                    result += PlaylistTrack(
                        externalId = track.optString("id").takeIf { it.isNotBlank() && it != "null" },
                        title = title,
                        artist = artistNames.joinToString(", ").ifBlank { "Artista desconhecido" },
                        album = album?.optString("name")?.takeIf { it.isNotBlank() },
                        durationMs = track.optLong("duration_ms").takeIf { it > 0L }
                    )
                }
                if (items.length() == 0) break
                offset += items.length()
            }
            result
        }

    private fun extractPlaylistId(value: String): String {
        val id = when {
            value.startsWith("spotify:playlist:") -> value.substringAfterLast(':')
            else -> Regex("""open\.spotify\.com/playlist/([A-Za-z0-9]+)""")
                .find(value)?.groupValues?.getOrNull(1)
                ?: value.takeIf { it.matches(Regex("[A-Za-z0-9]{10,}")) }
        }
        return id?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Invalid Spotify playlist URL or ID.")
    }

    private fun get(
        endpoint: String,
        token: String,
        params: Map<String, String>
    ): JSONObject {
        val query = params.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = (URL("$BASE_URL/$endpoint?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val status = connection.responseCode
            if (status == 429) {
                val retryAfter = connection.getHeaderField("Retry-After")
                throw IOException("Spotify rate limit reached. Retry-After: ${retryAfter ?: "unknown"}")
            }
            if (status !in 200..299) {
                throw IOException("Spotify Web API returned HTTP $status.")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                JSONObject(it.readText())
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        private const val BASE_URL = "https://api.spotify.com/v1"
        private const val USER_AGENT = "WRuby-Android"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val PAGE_SIZE = 100
        private const val MAX_ITEMS = 10_000
    }
}
