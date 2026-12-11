package app.whiteruby.wruby.providers

import app.whiteruby.wruby.data.CatalogSource
import app.whiteruby.wruby.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Duration

/**
 * Official YouTube Data API v3 metadata adapter.
 *
 * It searches videos and reads playlist metadata only. It does NOT return audio streams and
 * therefore cannot be used as a StreamResolver. Supply the API key at runtime; never commit it.
 */
class YouTubeDataApiCatalog(
    private val apiKey: String
) : OnlineCatalogProvider {
    override val providerId: String = "youtube-data-api"

    init {
        require(apiKey.isNotBlank()) { "YouTube Data API key is required." }
    }

    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            require(query.isNotBlank()) { "Search query cannot be empty." }
            val safeLimit = limit.coerceIn(1, 50)
            val json = get(
                "search",
                mapOf(
                    "part" to "snippet",
                    "type" to "video",
                    "q" to query,
                    "maxResults" to safeLimit.toString(),
                    "videoCategoryId" to "10"
                )
            )
            val items = json.optJSONArray("items") ?: return@withContext emptyList()
            buildList {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val videoId = item.optJSONObject("id")?.optString("videoId").orEmpty()
                    val snippet = item.optJSONObject("snippet") ?: continue
                    if (videoId.isBlank()) continue
                    add(snippet.toTrack(videoId))
                }
            }
        }

    override suspend fun getTrackDetails(trackId: String): Track? = withContext(Dispatchers.IO) {
        val videoId = trackId.removePrefix("youtube:")
        if (videoId.isBlank() || videoId == trackId && trackId.contains(':')) return@withContext null
        val json = get(
            "videos",
            mapOf("part" to "snippet,contentDetails", "id" to videoId)
        )
        val item = json.optJSONArray("items")?.optJSONObject(0) ?: return@withContext null
        val snippet = item.optJSONObject("snippet") ?: return@withContext null
        val duration = item.optJSONObject("contentDetails")?.optString("duration")
        snippet.toTrack(videoId).copy(durationMs = parseDuration(duration))
    }

    override suspend fun getPlaylist(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        require(playlistId.isNotBlank()) { "YouTube playlist ID is required." }
        val result = mutableListOf<Track>()
        var pageToken: String? = null
        var pages = 0
        do {
            val params = mutableMapOf(
                "part" to "snippet,contentDetails",
                "playlistId" to playlistId,
                "maxResults" to "50"
            )
            pageToken?.let { params["pageToken"] = it }
            val json = get("playlistItems", params)
            val items = json.optJSONArray("items")
            if (items != null) {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val snippet = item.optJSONObject("snippet") ?: continue
                    val videoId = snippet.optJSONObject("resourceId")
                        ?.optString("videoId").orEmpty()
                    if (videoId.isNotBlank()) result += snippet.toTrack(videoId)
                }
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
            pages++
        } while (pageToken != null && pages < MAX_PLAYLIST_PAGES)
        result
    }

    private fun get(endpoint: String, params: Map<String, String>): JSONObject {
        val query = (params + ("key" to apiKey)).entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = (URL("$BASE_URL/$endpoint?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }
                throw IOException("YouTube Data API HTTP $status: ${detail?.take(300).orEmpty()}")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                JSONObject(it.readText())
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toTrack(videoId: String): Track {
        val thumbnails = optJSONObject("thumbnails")
        val artwork = listOf("maxres", "high", "medium", "default")
            .firstNotNullOfOrNull { thumbnails?.optJSONObject(it)?.optString("url") }
            ?.takeIf { it.isNotBlank() && it != "null" }
        return Track(
            id = "youtube:$videoId",
            title = optString("title", "Sem título"),
            artist = optString("channelTitle", "Artista desconhecido"),
            artworkUrl = artwork,
            source = CatalogSource.YOUTUBE_DATA_API
        )
    }

    private fun parseDuration(value: String?): Long? = runCatching {
        value?.takeIf { it.startsWith("PT") }?.let { Duration.parse(it).toMillis() }
    }.getOrNull()

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        private const val BASE_URL = "https://www.googleapis.com/youtube/v3"
        private const val USER_AGENT = "WRuby-Android"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_PLAYLIST_PAGES = 10
    }
}
