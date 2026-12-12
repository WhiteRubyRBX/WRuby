# SimpMusic core integration

## Decision

WRuby remains the product and owns its application identity, navigation, visual system, copy, icons, and screen layouts. SimpMusic is an upstream technical dependency/reference for the YouTube Music session, InnerTube data access, account/library repositories, and playback resolution.

Do not copy SimpMusic screens or expose its branding in WRuby.

## Required upstream layout

The upstream project is split across two repositories:

- App: https://github.com/maxrave-dev/SimpMusic
- Core submodule: https://github.com/maxrave-dev/core

The SimpMusic app repository references the core repository as a Git submodule. A normal file upload or a `.gitmodules` file alone does not create a Git submodule: the repository tree must contain a gitlink entry pointing to a specific core commit.

## Integration sequence

1. Create the user-owned fork of `maxrave-dev/SimpMusic` named `WRuby-Core` (or authorize a GitHub fork operation). Preserve the upstream license and history.
2. Fork the upstream `maxrave-dev/core` repository as well, or keep it as a pinned upstream submodule if the selected integration model permits it.
3. Pin both upstream revisions. Do not track a moving branch for production builds.
4. Port only the required data/service layer into WRuby's architecture: cookie/session handling, account validation, InnerTube client, home shelves, search, library, and stream resolution.
5. Keep WRuby's own Compose UI. Build new screens and view models that consume the imported repositories.
6. Remove Jamendo, Spotify catalog imports, and YouTube Data API search from the active music catalog and playback paths. Do not leave alternate catalogs silently available.
7. Keep lyrics as a separate metadata provider only if the user explicitly retains that feature; it must never become an audio source.
8. Add unit tests for session parsing, account state, repository mapping, search, home shelves, and playback state. Add integration tests where the upstream implementation allows them.
9. Run unit tests, lint, and debug assemble through the existing manual-only workflow. Then validate login, library sync, recommendations, search, and playback on a physical Android device.

## Product behavior

- Only YouTube Music supplies music search results and playable music.
- Home recommendations should come from authenticated YouTube Music home shelves and personalized mixes, not a locally fabricated list.
- Library content must be loaded from the authenticated account and clearly distinguish remote data from locally cached metadata.
- A cookie existing in encrypted storage is not proof of a valid session. Validate the session against the account endpoint and handle expiry/re-login.
- Never log cookies, authorization headers, visitor data, or other session secrets.
- Keep cookies encrypted with Android Keystore and avoid syncing them to GitHub, logs, analytics, or backups.

## Technical and release risks

SimpMusic relies on undocumented YouTube Music/InnerTube behavior and non-official stream resolution. Endpoints and playback behavior can change without notice. A successful Gradle build does not prove account access or playback works.

Do not claim that playback is complete until an authenticated session has been validated and a real stream has played through Media3 on-device. Do not bypass DRM, paywalls, or access controls.

## License compliance

SimpMusic is GPL-3.0. If WRuby distributes a derivative work containing GPL-covered code, include the applicable GPL-3.0 license text, preserve copyright and attribution notices, provide corresponding source under GPL-3.0, and comply with the license's source-offer and distribution requirements. Review the exact license files and notices from both the app repository and its core submodule before copying code.

## Current integration blocker

The connected GitHub operations available in this workspace can read and write repository files and create branches, but do not expose GitHub's repository-fork endpoint or Git tree gitlink creation. Therefore this branch is a preparation branch only; it does not pretend that the upstream repositories have already been forked or that SimpMusic code has already been imported.
