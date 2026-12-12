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
- Manual-only GitHub Actions workflow; no automatic build on commits or pull requests
- Gradle 9.8.1, Android Gradle Plugin 9.4.1, Kotlin 2.5.0, JDK 17

Versions are pinned. Stable compatibility takes priority over selecting a newer component outside the published compatibility matrix. Recheck official release notes and compatibility tables before changing versions.

## Implemented foundation

- Android app scaffold and five-section navigation: Home, Discover, Search, Library and Profile.
- Local playlist creation, listing, opening, deletion and adding/removing catalog tracks.
- Favorites and recent-listening views backed by the metadata database.
- Media3 playback service with audio focus and headphone-disconnection handling.
- Search-to-playback flow for Jamendo, including transient stream resolution, real Media3 play/pause, playback error reporting, and history recording after the player reaches READY.
- App-side MediaController connection and HTTPS-only stream submission contract.
- Online-only track, stream and lyrics data models.
- Persistent metadata database; audio bytes, local file paths and expiring stream URLs are not persisted.
- Explainable recommendation-ranking engine with deterministic tests.
- Provider contracts with separate catalog and stream-resolver interfaces, plus external playlist matching logic.
- YouTube Music WebView sign-in gate with local encrypted session-cookie storage using Android Keystore; account identity lookup and authenticated InnerTube requests are not yet implemented.
- Official YouTube Data API v3 catalog adapter for music-category search and playlist metadata; its developer API key remains separate from the YouTube Music account session.
- Official Jamendo API catalog and stream resolver for tracks published under Creative Commons licenses. Jamendo source and license attribution are persisted with metadata; audio URLs remain transient.
- Official Spotify playlist metadata adapter using the current `/playlists/{id}/items` endpoint; it expects a valid OAuth access-token supplier.
- LRCLIB exact-match lyrics adapter with track-ID association.
- GitHub Actions can be started manually from the Actions tab using the WRuby Android workflow. It runs unit tests, Android lint and a debug build.

## Current limitations

This repository now has a real online playback path through Jamendo and AndroidX Media3, but it is not yet a release-validated music player. The Jamendo path requires a developer Client ID and still needs a successful CI build plus testing on a physical Android device.

1. Jamendo streaming is implemented through its official read API. A Jamendo developer Client ID is required in Profile. The catalog contains Creative Commons tracks, not the complete commercial music catalogs of Spotify or YouTube Music. Stream availability depends on each track and Jamendo's service.
2. YouTube Data API search returns metadata only, not playable audio. Results can be opened in the official YouTube app/site.
3. YouTube Music login currently captures and encrypts a session cookie after WebView sign-in. It does not yet fetch the user's account profile or make authenticated YouTube Music API requests; cookie presence is not proof that a session is still valid. Account lookup, live session validation and authenticated InnerTube integration remain to be implemented and tested.
4. Spotify Authorization Code with PKCE, secure token storage/refresh, and UI connection flow remain to be implemented. The playlist adapter itself is present but cannot authenticate until that flow supplies an access token.
5. The official YouTube Data API adapter is not the YouTube Music app API and does not expose audio streams. No protected audio extraction or DRM/access-control circumvention is implemented.
6. Queue management, advanced now-playing screen and real-device playback tests remain. The current mini-player supports pause/resume.
7. Lyrics fallback providers, attribution review and broader matching tests remain.
8. Database instrumentation tests, provider tests and a full device validation pass remain.

## Provider boundaries

### YouTube Music

YouTube Data API search results provide metadata, not audio streams. WRuby opens those results in the official YouTube app/site. The app does not scrape hidden YouTube Music endpoints or extract protected streams. SimpMusic is useful as an architectural reference, but its README explicitly identifies hidden YouTube Music APIs and SmartTube-derived stream extraction; its maintainers also warn that player errors are expected. Those unofficial mechanisms are not treated as a stable or authorized WRuby playback contract.

### Spotify

Use the official Web API for eligible account authorization, metadata and playlist reading. Importing a Spotify playlist means matching its metadata against a separate playback catalog. It does not provide access to Spotify's protected audio stream. A Spotify Developer Client ID and registered redirect URI will be required to implement and test OAuth. The current playlist reader uses `GET /v1/playlists/{id}/items`, not the retired `/tracks` route.

### Jamendo playback

The official Jamendo read API provides track metadata and an `audio` stream URL. A Jamendo developer Client ID is required; create one at https://developer.jamendo.com and enter it in Profile. WRuby requests the stream only when the user presses Play, passes it to Media3, and does not persist the URL. Tracks carry their source page and Creative Commons license URL for attribution. Developers must comply with each track's specific license and Jamendo's API terms.

### Lyrics

Lyrics use an independent provider and must preserve required attribution. Lyrics availability is not guaranteed for every track.

## Build

The YouTube Data API key and Jamendo Client ID are stored in the app's private preferences for convenience, but Android client IDs/keys are extractable. Restrict it in Google Cloud to the Android package/signing certificate and YouTube Data API v3; never treat it as a server secret. Spotify tokens must not be hardcoded or committed.

Open the repository's Actions tab, select **WRuby Android**, choose **Run workflow**, and confirm the `main` branch. The workflow runs only when manually started. A successful build is not equivalent to a successful provider, account-session or playback test.
