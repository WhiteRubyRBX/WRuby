# WRuby

WRuby is an Android online music player project. Version 1.0 is under active implementation.

## Product rules

- Online audio only. No local music scanner, audio file picker, local audio playback or audio-file downloads.
- Local storage is limited to metadata and app data: favorites, playlists and listening history.
- No advertising SDK or ad-supported playback layer.
- Catalog metadata, playable stream resolution, playback, lyrics and external playlist imports are separate responsibilities.
- A catalog result is not playable until a supported resolver returns a valid HTTPS stream.

## Current stack

- Kotlin and Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.11.1
- MediaSessionService and app-side MediaController connection
- SQLiteOpenHelper for metadata and library persistence
- Manual-only GitHub Actions workflow
- Gradle 9.8.1, Android Gradle Plugin 9.4.1, Kotlin 2.5.0, JDK 17

Versions are pinned. Stable compatibility takes priority over selecting a newer component outside the published compatibility matrix. Recheck official release notes and compatibility tables before changing versions.

## Implemented foundation

- Android app scaffold and five-section navigation: Home, Discover, Search, Library and Profile.
- Local playlist creation, listing, opening and deletion.
- Favorites and recent-listening views backed by the metadata database.
- Media3 playback service with audio focus and headphone-disconnection handling.
- App-side MediaController connection and HTTPS-only stream submission contract.
- Online-only track, stream and lyrics data models.
- Persistent metadata database; audio bytes, local file paths and expiring stream URLs are not persisted.
- Explainable recommendation-ranking engine with deterministic tests.
- Provider contracts and external playlist matching logic.
- LRCLIB exact-match lyrics adapter with track-ID association.
- Manual GitHub Actions workflow that runs unit tests, Android lint and a debug build.

## Current limitations

This repository is not a release-ready music player yet. The user interface is functional for local library management, but online catalog search and audio playback are intentionally not presented as working features until their providers are implemented and tested.

1. Search and catalog adapters still need real provider responses.
2. A supported online stream resolver is not yet implemented. The Media3 service and controller plumbing alone do not create playable streams.
3. Queue management, now-playing controls, playback-state UI, notification controls and real-device playback tests remain.
4. Spotify OAuth 2.0 Authorization Code with PKCE, metadata access and playlist import remain to be implemented.
5. YouTube Music catalog/playlist integration remains subject to current API availability and terms. Unofficial endpoints are fragile and cannot be guaranteed.
6. Lyrics fallback providers, attribution review and broader matching tests remain.
7. Database instrumentation tests, provider tests and a full device validation pass remain.

## Provider boundaries

### YouTube Music

Catalog lookup, metadata and playlist reading must be separated from stream resolution. YouTube Data API search results do not provide audio streams. Any unofficial integration must be isolated behind an adapter, may break without notice and must not bypass DRM or access controls.

### Spotify

Use the official Web API for eligible account authorization, metadata and playlist reading. Importing a Spotify playlist means matching its metadata against a separate playback catalog. It does not provide access to Spotify's protected audio stream. A Spotify Developer Client ID and registered redirect URI will be required to test OAuth.

### Lyrics

Lyrics use an independent provider and must preserve required attribution. Lyrics availability is not guaranteed for every track.

## Build

Run the WRuby Android workflow manually using workflow_dispatch. The workflow is intentionally not triggered on every commit. A successful build is not equivalent to a successful provider or playback test.
