# WRuby

WRuby is an Android online music player project. Version 1.0 is under active implementation.

## Product rules

- Online audio only. No local music scanner, audio file picker, local audio playback or audio-file downloads.
- Local storage is limited to metadata and app data: favorites, playlists and listening history.
- No advertising SDK or ad-supported playback layer.
- Catalog metadata, playable stream resolution, playback, lyrics and external playlist imports are separate responsibilities.
- A catalog result is not considered playable until a supported resolver returns a valid stream.

## Current stack

- Kotlin and Jetpack Compose
- AndroidX Media3 / ExoPlayer 1.11.1
- MediaSessionService for background playback
- SQLiteOpenHelper for metadata and library persistence
- Manual-only GitHub Actions build workflow
- Gradle 9.8.1, Android Gradle Plugin 9.4.1, Kotlin 2.5.0

Versions are pinned. Stable compatibility takes priority over selecting a newer component outside the published compatibility matrix. Recheck official release notes and compatibility tables before changing versions.

## Implemented foundation

- Android app scaffold and initial Compose interface.
- Media3 player hosted by a MediaSessionService.
- Online-only track, stream and lyrics data models.
- Persistent metadata database with track lookup, favorites, recent listening, playlist creation, renaming, deletion, listing and track membership operations.
- Playlist metadata and history are stored locally; audio and stream URLs are not.
- Initial explainable recommendation-ranking engine.
- Provider contracts and external playlist matching logic.
- Manual-only GitHub Actions workflow.

## Version 1.0 work still required

The repository is not yet a release-ready music player. The following areas still need implementation and validation:

1. Roblox Mobile-inspired navigation and complete functional Compose screens.
2. Search and catalog adapters with real provider responses, loading, empty and error states.
3. A supported online stream resolver and end-to-end Media3 controller integration.
4. Background playback validation, notification controls, queue management and audio focus handling.
5. Spotify OAuth 2.0 Authorization Code with PKCE, metadata and playlist import. Spotify protected audio is not a playback source for WRuby.
6. YouTube Music catalog/playlist integration, subject to the provider's current API availability and applicable terms. Unofficial endpoints are fragile and must not be represented as guaranteed.
7. Lyrics through a separate provider with compatible terms and attribution. Spotify Web API does not provide a general lyrics endpoint.
8. Functional search, favorites, playlist, history, mix, settings and now-playing screens.
9. Automated unit/instrumentation tests, lint, build verification and a real-device test pass.

## Provider boundaries

### YouTube Music

Catalog lookup, metadata and playlist reading must be separated from stream resolution. A search result or video identifier is not a playable audio URL. Do not persist expiring stream URLs. Any unofficial integration can break without notice and must be isolated behind a provider adapter.

### Spotify

Use the official Web API for eligible account authorization, metadata and playlist reading. Importing a Spotify playlist means matching its metadata against a separate playback catalog. It does not provide access to Spotify's protected audio stream. A Spotify Developer Client ID and redirect URI will be required to test OAuth.

### Lyrics

Lyrics use an independent provider and must preserve required attribution. Lyrics availability is not guaranteed for every track.

## Build

Run the WRuby Android workflow manually using workflow_dispatch. The workflow is intentionally not triggered on every commit. A successful build is not equivalent to a successful playback/provider/device test.
