package app.whiteruby.wruby.providers

import app.whiteruby.wruby.data.Lyrics
import app.whiteruby.wruby.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

/**
 * LRCLIB v1 exact-match lyrics adapter.
 *
 * Requests are identified as required by LRCLIB. A 404 is a normal "no lyrics" result;
 * rate limits and server failures are surfaced so the UI can show a real error state.
 */
class LrclibLyricsProvider : LyricsProvider {
    override val providerId: String = "lrclib"

    override suspend fun findLyrics(
        title: String,
        artist: String,
        durationMs: Long?
    ): Lyrics? = withContext(Dispatchers.IO) {
        require(title.isNotBlank()) { "Track title is required." }
        require(artist.isNotBlank()) { "Artist name is required." }

        val params = linkedMapOf(
            "track_name" to title,
            "artist_name" to artist
        )
        durationMs?.takeIf { it > 0L }?.let {
            val seconds = (it / 1000.0).toInt()
            if (seconds in 1..3600) params["duration"] = seconds.toString()
        }
        val query = params.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = (URL("$BASE_URL/api/get?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }

        try {
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
            if (status == 429) {
                val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
                throw LyricsProviderException(
                    "LRCLIB limitou temporariamente as consultas.",
                    status,
                    retryAfter
                )
            }
            if (status !in 200..299) {
                throw LyricsProviderException("Falha ao consultar letras (HTTP $status).", status)
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val plain = json.optString("plainLyrics").takeUnless { it.isBlank() || it == "null" }
            val synced = json.optString("syncedLyrics").takeUnless { it.isBlank() || it == "null" }
            if (plain == null && synced == null) return@withContext null

            val recordId = json.optLong("id", -1L)
            Lyrics(
                trackId = "$providerId:$recordId",
                plainText = plain,
                syncedText = synced,
                attribution = "Letras fornecidas por LRCLIB",
                sourceUrl = if (recordId > 0) "$BASE_URL/api/get/$recordId" else "$BASE_URL"
            )
        } catch (error: IOException) {
            throw LyricsProviderException("Não foi possível conectar ao LRCLIB.", cause = error)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun findLyrics(track: Track): Lyrics? =
        findLyrics(track.title, track.artist, track.durationMs)?.copy(trackId = track.id)

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        private const val BASE_URL = "https://lrclib.net"
        private const val USER_AGENT = "WRuby/1.0 (https://github.com/WhiteRubyRBX/WRuby)"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
    }
}

class LyricsProviderException(
    message: String,
    val httpStatus: Int? = null,
    val retryAfterSeconds: Long? = null,
    cause: Throwable? = null
) : IOException(message, cause)
