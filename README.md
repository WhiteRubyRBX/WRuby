# WRuby

An online-only music player for Android.

## Product rules

- No local music library, local-file scanner, or local audio playback.
- No advertising SDKs or ad-supported playback layer.
- Online catalog and stream providers are separate from the playback engine.
- User-owned data (history, favorites, playlists, mix feedback) is stored as app data, not as audio files.

## Initial technology

- Kotlin
- Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.11.1
- MediaSessionService for background playback
- Planned persistence: Room
- Planned catalog adapters: YouTube Music and Spotify

## Provider boundaries

### YouTube Music
Planned provider for catalog search, metadata, playlists, recommendations and eligible stream resolution. Unofficial endpoints or extraction methods can change without notice and must remain isolated behind a provider interface.

### Spotify
Planned integration for OAuth-based account connection, metadata, playlist reading/import and external links. Spotify playlist import resolves tracks against a playback provider; it does not grant WRuby the right or technical ability to play Spotify's protected audio streams.

### Lyrics
Lyrics are an optional metadata capability. A provider must be selected based on its API terms, attribution requirements and availability. Spotify Web API does not provide a general-purpose lyrics endpoint.

## Recommendation engine

Planned signals:
- play count and completion ratio
- skips and early exits
- favorites and playlist additions
- recency and repetition penalty
- artist, genre and mood similarity when metadata exists
- explicit user feedback

Mix generation will be deterministic and explainable, with diversity constraints to avoid repeating the same artists too often.

## Build

The repository uses a GitHub Actions workflow triggered manually with workflow_dispatch. The workflow installs Gradle and runs assembleDebug.
