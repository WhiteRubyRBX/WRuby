package app.whiteruby.wruby.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Persists library metadata only. Audio bytes, stream URLs and local file paths are never stored.
 * All public methods are synchronous and must be called from Dispatchers.IO.
 */
class WRubyDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "wruby-library.db",
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tracks (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT,
                artwork_url TEXT,
                duration_ms INTEGER,
                source TEXT NOT NULL,
                artist_id TEXT,
                license_url TEXT,
                source_url TEXT
            )"""
        )
        db.execSQL(
            """CREATE TABLE history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id TEXT NOT NULL,
                played_at INTEGER NOT NULL,
                listened_ms INTEGER NOT NULL DEFAULT 0,
                completed INTEGER NOT NULL DEFAULT 0,
                skipped INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL("CREATE INDEX history_played_at_idx ON history(played_at DESC)")
        db.execSQL("CREATE INDEX history_track_idx ON history(track_id)")
        db.execSQL(
            """CREATE TABLE favorites (
                track_id TEXT PRIMARY KEY NOT NULL,
                added_at INTEGER NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE playlists (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE playlist_tracks (
                playlist_id TEXT NOT NULL,
                track_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                added_at INTEGER NOT NULL,
                PRIMARY KEY(playlist_id, track_id)
            )"""
        )
        db.execSQL("CREATE INDEX playlist_tracks_order_idx ON playlist_tracks(playlist_id, position)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE INDEX IF NOT EXISTS playlist_tracks_order_idx ON playlist_tracks(playlist_id, position)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN license_url TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN source_url TEXT")
        }
    }

    fun saveTrack(track: Track) {
        require(track.id.isNotBlank() && track.title.isNotBlank())
        val values = ContentValues().apply {
            put("id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("artwork_url", track.artworkUrl)
            track.durationMs?.let { put("duration_ms", it) } ?: putNull("duration_ms")
            put("source", track.source.name)
            put("artist_id", track.artistId)
            put("license_url", track.licenseUrl)
            put("source_url", track.sourceUrl)
        }
        writableDatabase.insertWithOnConflict("tracks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getTrack(trackId: String): Track? = readableDatabase.query(
        "tracks", TRACK_COLUMNS, "id = ?", arrayOf(trackId), null, null, null, "1"
    ).use { cursor -> if (cursor.moveToFirst()) cursor.toTrack() else null }

    fun getTracks(trackIds: List<String>): List<Track> {
        if (trackIds.isEmpty()) return emptyList()
        val uniqueIds = trackIds.distinct()
        val placeholders = uniqueIds.joinToString(",") { "?" }
        val found = readableDatabase.query(
            "tracks", TRACK_COLUMNS, "id IN ($placeholders)", uniqueIds.toTypedArray(),
            null, null, null
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    val track = cursor.toTrack()
                    put(track.id, track)
                }
            }
        }
        return uniqueIds.mapNotNull(found::get)
    }

    fun recordPlay(
        trackId: String,
        listenedMs: Long,
        completed: Boolean,
        skipped: Boolean,
        playedAt: Long = System.currentTimeMillis()
    ) {
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("played_at", playedAt)
            put("listened_ms", listenedMs.coerceAtLeast(0L))
            put("completed", if (completed) 1 else 0)
            put("skipped", if (skipped) 1 else 0)
        }
        writableDatabase.insert("history", null, values)
    }

    fun setFavorite(trackId: String, favorite: Boolean) {
        if (favorite) {
            val values = ContentValues().apply {
                put("track_id", trackId)
                put("added_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            writableDatabase.delete("favorites", "track_id = ?", arrayOf(trackId))
        }
    }

    fun isFavorite(trackId: String): Boolean = readableDatabase.query(
        "favorites", arrayOf("track_id"), "track_id = ?", arrayOf(trackId),
        null, null, null, "1"
    ).use { it.moveToFirst() }

    fun favoriteTracks(): List<Track> = queryTracks(
        """SELECT t.* FROM tracks t INNER JOIN favorites f ON f.track_id = t.id
           ORDER BY f.added_at DESC"""
    )

    fun favoriteTrackIds(): Set<String> = readableDatabase.query(
        "favorites", arrayOf("track_id"), null, null, null, null, "added_at DESC"
    ).use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    fun recentTracks(limit: Int = 50): List<Track> = queryTracks(
        """SELECT t.* FROM tracks t INNER JOIN (
             SELECT track_id, MAX(played_at) AS last_played FROM history
             GROUP BY track_id ORDER BY last_played DESC LIMIT ?
           ) h ON h.track_id = t.id ORDER BY h.last_played DESC""",
        arrayOf(limit.coerceIn(1, 200).toString())
    )

    fun recentTrackIds(limit: Int = 100): List<String> = readableDatabase.query(
        "history", arrayOf("track_id"), null, null, null, null,
        "played_at DESC", limit.coerceIn(1, 500).toString()
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    fun createPlaylist(id: String, name: String) {
        val cleanName = name.trim()
        require(id.isNotBlank() && cleanName.isNotBlank()) { "Playlist name cannot be empty." }
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("id", id)
            put("name", cleanName)
            put("created_at", now)
            put("updated_at", now)
        }
        writableDatabase.insertOrThrow("playlists", null, values)
    }

    fun renamePlaylist(playlistId: String, name: String) {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Playlist name cannot be empty." }
        val values = ContentValues().apply {
            put("name", cleanName)
            put("updated_at", System.currentTimeMillis())
        }
        check(writableDatabase.update("playlists", values, "id = ?", arrayOf(playlistId)) == 1) {
            "Playlist not found."
        }
    }

    fun deletePlaylist(playlistId: String) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("playlist_tracks", "playlist_id = ?", arrayOf(playlistId))
            writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun playlists(): List<UserPlaylist> = readableDatabase.rawQuery(
        """SELECT p.id, p.name, p.created_at, p.updated_at, COUNT(pt.track_id)
           FROM playlists p LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id
           GROUP BY p.id ORDER BY p.updated_at DESC""", null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(UserPlaylist(
                    id = cursor.getString(0),
                    name = cursor.getString(1),
                    createdAt = cursor.getLong(2),
                    updatedAt = cursor.getLong(3),
                    trackCount = cursor.getInt(4)
                ))
            }
        }
    }

    fun playlistTracks(playlistId: String): List<Track> = queryTracks(
        """SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON pt.track_id = t.id
           WHERE pt.playlist_id = ? ORDER BY pt.position ASC, pt.added_at ASC""",
        arrayOf(playlistId)
    )

    fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int? = null) {
        val db = writableDatabase
        check(db.query("playlists", arrayOf("id"), "id = ?", arrayOf(playlistId), null, null, null).use { it.moveToFirst() }) {
            "Playlist not found."
        }
        check(getTrack(trackId) != null) { "Track metadata must be saved before adding it to a playlist." }
        val nextPosition = position ?: db.rawQuery(
            "SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        val values = ContentValues().apply {
            put("playlist_id", playlistId)
            put("track_id", trackId)
            put("position", nextPosition.coerceAtLeast(0))
            put("added_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("playlist_tracks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        db.execSQL("UPDATE playlists SET updated_at = ? WHERE id = ?", arrayOf<Any>(System.currentTimeMillis(), playlistId))
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        writableDatabase.delete(
            "playlist_tracks", "playlist_id = ? AND track_id = ?", arrayOf(playlistId, trackId)
        )
        writableDatabase.execSQL(
            "UPDATE playlists SET updated_at = ? WHERE id = ?",
            arrayOf<Any>(System.currentTimeMillis(), playlistId)
        )
    }

    private fun queryTracks(sql: String, args: Array<String>? = null): List<Track> =
        readableDatabase.rawQuery(sql, args).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toTrack()) }
        }

    private fun android.database.Cursor.toTrack(): Track = Track(
        id = getString(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        artist = getString(getColumnIndexOrThrow("artist")),
        album = getString(getColumnIndexOrThrow("album")),
        artworkUrl = getString(getColumnIndexOrThrow("artwork_url")),
        durationMs = if (isNull(getColumnIndexOrThrow("duration_ms"))) null
            else getLong(getColumnIndexOrThrow("duration_ms")),
        source = CatalogSource.fromStorage(getString(getColumnIndexOrThrow("source"))),
        artistId = getString(getColumnIndexOrThrow("artist_id")),
        licenseUrl = getString(getColumnIndexOrThrow("license_url")),
        sourceUrl = getString(getColumnIndexOrThrow("source_url"))
    )

    companion object {
        private const val DATABASE_VERSION = 3
        private val TRACK_COLUMNS = arrayOf(
            "id", "title", "artist", "album", "artwork_url",
            "duration_ms", "source", "artist_id", "license_url", "source_url"
        )
    }
}
