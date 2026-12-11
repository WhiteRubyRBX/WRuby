# WRuby

An online-only music player for Android.

## Non-negotiable product rules

- No local music library, local-file scanner, file picker for audio, or local audio playback.
- No audio files are downloaded or stored by WRuby.
- No advertising SDKs or ad-supported playback layer.
- Online catalog providers are separate from the playback engine.
- History, favorites, playlists and recommendation signals are app data, not audio files.

## Technology

- Kotlin
- Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.11.1
- MediaSessionService for background playback
- SQLiteOpenHelper for lightweight metadata and listening-history persistence
- Provider interfaces separating catalog, stream resolution, lyrics and playlist import

## Implemented foundation

- Android application skeleton and first dark LiquidGlass-inspired home screen.
- Media3 ExoPlayer hosted by a MediaSessionService.
- Online catalog models and transient stream descriptors.
- SQLite tables for track metadata, listening history, favorites, playlists and playlist items.
- A first explainable MixEngine ranking candidates using completion, skips, favorites, recency, tags, genres and artist diversity.
- Provider contracts and a playlist matching/import resolver.
- Manual-only GitHub Actions workflow for debug APK builds.

The current screen and service are a foundation, not a finished player. No external provider is connected yet, and playback controls are not wired to the UI.

## Provider boundaries and requirements

### YouTube Music
The planned adapter covers catalog search, metadata, playlists and stream resolution where permitted. YouTube Music does not provide a general public Android playback API for third-party players. Any InnerTube/unofficial integration is fragile, can change without notice, and must be isolated behind its provider interface. Do not treat a catalog result as a playable stream until a valid stream resolver exists.

### Spotify
The planned official Web API integration covers OAuth/PKCE account connection, metadata and playlist reading/import where the app is eligible. Importing a Spotify playlist means matching its track metadata to the online playback catalog. It does not unlock Spotify's protected audio streams or allow WRuby to act as a Spotify client.

A Spotify Developer app and its Client ID/redirect configuration will be required before account connection can be tested.

### Lyrics
Spotify Web API does not expose a general-purpose lyrics endpoint. Lyrics therefore need a separate provider with compatible terms, attribution and availability. Spotify metadata can be used to identify the track for a lyrics lookup, but the lyrics must come from a source that actually licenses/provides them.

## Recommendation engine

The initial MixEngine uses:
- play count and completion ratio
- skips and early exits
- favorites
- recency and repetition penalty
- artist, genre and tag affinity when catalog metadata exists
- a small exploration factor
- artist diversity while assembling the final queue

The current engine is a first ranking implementation. It still needs tests, richer user-profile aggregation and feedback tuning against real listening sessions.

## Build

The repository uses a manual-only GitHub Actions workflow (workflow_dispatch). It installs Gradle 9.6.0 and runs assembleDebug. No build has been run against the current initial scaffold yet.
