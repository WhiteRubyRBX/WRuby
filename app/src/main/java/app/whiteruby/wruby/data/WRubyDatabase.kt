package app.whiteruby.wruby.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Stores metadata and listening activity only. Audio bytes and local file paths are never stored.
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
                artist_id TEXT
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema migrations are added here before incrementing DATABASE_VERSION.
    }

    fun saveTrack(track: Track) {
        val values = ContentValues().apply {
            put("id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("artwork_url", track.artworkUrl)
            track.durationMs?.let { put("duration_ms", it) } ?: putNull("duration_ms")
            put("source", track.source.name)
            put("artist_id", track.artistId)
        }
        writableDatabase.insertWithOnConflict("tracks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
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
            writableDatabase.insertWithOnConflict(
                "favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
        } else {
            writableDatabase.delete("favorites", "track_id = ?", arrayOf(trackId))
        }
    }

    fun isFavorite(trackId: String): Boolean =
        readableDatabase.query(
            "favorites", arrayOf("track_id"), "track_id = ?",
            arrayOf(trackId), null, null, null, "1"
        ).use { it.moveToFirst() }

    fun createPlaylist(id: String, name: String) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("id", id)
            put("name", name.trim())
            put("created_at", now)
            put("updated_at", now)
        }
        writableDatabase.insertOrThrow("playlists", null, values)
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int) {
        val values = ContentValues().apply {
            put("playlist_id", playlistId)
            put("track_id", trackId)
            put("position", position.coerceAtLeast(0))
            put("added_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "playlist_tracks", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
        writableDatabase.execSQL(
            "UPDATE playlists SET updated_at = ? WHERE id = ?",
            arrayOf(System.currentTimeMillis(), playlistId)
        )
    }

    fun recentTrackIds(limit: Int = 100): List<String> =
        readableDatabase.query(
            "history", arrayOf("track_id"), null, null, null, null,
            "played_at DESC", limit.coerceIn(1, 500).toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    fun favoriteTrackIds(): Set<String> =
        readableDatabase.query(
            "favorites", arrayOf("track_id"), null, null, null, null, "added_at DESC"
        ).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    companion object {
        private const val DATABASE_VERSION = 1
    }
}
