# mpvDS

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/brand/lockup-dark.svg">
  <source media="(prefers-color-scheme: light)" srcset="docs/brand/lockup-light.svg">
  <img src="docs/brand/lockup-light.svg" alt="mpvDS" width="360">
</picture>

[简体中文](README.md)

> **Current status (v0.2.17, source-only stage)**: this repository is being prepared to
> publish **source code only**. **No official APK or binary build is available yet.**
> The v0.2.17 build logs are local development/verification records and do not mean a
> downloadable release exists. Feature descriptions below describe what the source code
> implements, not a shipped package commitment.

mpvDS is a media player for Android phones, tablets, TVs and dual-screen handhelds. It is
based on the [Riteshp2001/mpvRx](https://github.com/Riteshp2001/mpvRx) code and history,
and uses the public v1.1.11.1 release of
[Riteshp2001/mpvlibAndroid](https://github.com/Riteshp2001/mpvlibAndroid) as its actual native
dependency (matching `settings.gradle.kts` and `docs/licenses/mpvlibAndroid-1.1.11.1.md`).
Development continues on top of their playback core and UI, including fixes for in-player
focus, settings panels and dual-screen control hints.

## Features in the source tree

- **Playback**: local and network playback on libmpv/FFmpeg, hardware/software decoding,
  subtitles, audio tracks, playlists and resume position.
- **Library**: video, music and folder browsing; playlists, recently added, history;
  frame-capture gallery and profile dashboard.
- **Dual-screen handheld**: independent upper/lower screens, control hint bar, focus
  memory, gestures/key mapping and gamepad settings.
- **Audio visualizers**: Blob, Galaxy and Particle styles with audio reactivity.
- **Subtitles and extensions**: online subtitle search, subtitle sources, runtime yt-dlp
  installation and optional AI-assisted features.

## Not provided now

- No officially signed APK, download link or automatic update service.
- No prebuilt release binaries; no `releases/` directory is published with this repository.
- In-app "About/Donate/Feedback" entries still pointing to the old project identity or old
  downloads are being tracked for cleanup; they are not official mpvDS releases.

## Documentation

- [Third-party components and notices](NOTICE.md)
- [Third-party license mapping and provenance](docs/licenses/THIRD-PARTY.md)
- [Local build guide](BUILDING.md)
- [Privacy notes (source-stage draft)](docs/PRIVACY.md)
- [Changelog](CHANGELOG.md)

## Building

JDK 17+, Android SDK (compileSdk 36) and NDK 27+ are required, using the bundled Gradle
Wrapper. For offline or restricted networks, see the mirror/local dependency cache notes
in [BUILDING.md](BUILDING.md). Do not replace `libmpv.so`, `libpython.so` or the QuickJS
library with unverified third-party binaries.

## Attribution

- Upstream project: [mpvRx](https://github.com/Riteshp2001/mpvRx) (AGPL-3.0-or-later).
- Native playback library: the actual build source is the public v1.1.11.1 release of
  [Riteshp2001/mpvlibAndroid](https://github.com/Riteshp2001/mpvlibAndroid); versions, source
  and patches for mpv/FFmpeg and other original upstreams are recorded in
  [docs/licenses/mpvlibAndroid-1.1.11.1.md](docs/licenses/mpvlibAndroid-1.1.11.1.md).
- Playback core: [mpv](https://mpv.io/) and [FFmpeg](https://ffmpeg.org/).
- Python runtime: CPython 3.13.12 (PSF License), supplied by the mpvlibAndroid build recipe.
- OpenSSL 3.5.5 (Apache-2.0), embedded in the four prebuilt `libpython.so` files; see
  [docs/licenses/OpenSSL-3.5.5.md](docs/licenses/OpenSSL-3.5.5.md) for license and provenance.
- Other components and license texts: [NOTICE.md](NOTICE.md) and
  [docs/licenses/THIRD-PARTY.md](docs/licenses/THIRD-PARTY.md).

Some in-app "About" links may still point to the upstream repository for attribution;
mpvDS does not represent itself as an official upstream release.

## License

Source code is licensed under **GNU Affero General Public License v3.0 or later**; see
[LICENSE](LICENSE). Original artwork under `media_format_logos/` is covered by the
directory's separate [LICENSE.txt](app/src/main/assets/media_format_logos/LICENSE.txt),
not by AGPL. Third-party components keep their own licenses; see [NOTICE.md](NOTICE.md).
