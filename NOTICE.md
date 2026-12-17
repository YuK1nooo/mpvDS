# mpvDS third-party notices and license summary

This notice covers the source tree at v0.2.16 (source-only stage). It is a summary for
the project; full license texts and provenance notes are in `docs/licenses/`. No official
APK is published at this stage.

## Project license

mpvDS source code (including the Java/Kotlin code, build scripts, in-app grammar/notice
files explicitly marked as project-authored, and the shaders documented as upstream
project assets) is distributed under **GNU Affero General Public License v3.0 or later**
(`LICENSE`). The original artwork in `app/src/main/assets/media_format_logos/` is under
the separate license in that directory's `LICENSE.txt`, not AGPL.

## Native playback stack

| Component | Version / artifact | License | Notice |
| --- | --- | --- | --- |
| mpvlibAndroid | v1.1.11.1 AAR (prebuilt, downloaded from public release) | MIT wrapper plus bundled component licenses | `docs/licenses/mpvlibAndroid-MIT.txt` |
| mpv | v0.42.0, built as `0.42.0-dirty` with mpvlibAndroid patches | GPL-2.0-or-later | `assets/mpv/LICENSE.GPL`, `docs/licenses/mpvlibAndroid-1.1.11.1.md` |
| FFmpeg | n9.1, GPL-enabled build from mpvlibAndroid recipe | GPL (build configuration), see source/notice | `docs/licenses/mpvlibAndroid-1.1.11.1.md` |
| MediaInfo / ZenLib | `mediainfo-android:1.0.2` | BSD-2-Clause / zlib-style | upstream distributions |
| libtorrent4j | `2.1.0-39` | BSD-3-Clause | upstream distributions |
| libarchive | `library:1.1.7` | BSD-style | upstream distributions |
| QuickJS-NG | 0.16.2 | MIT | `docs/licenses/QuickJS-NG-MIT.txt` |

See `docs/licenses/mpvlibAndroid-1.1.11.1.md` for the build recipe, patches, public
source addresses and outstanding corresponding-source items.

## Python and extensions

| Component | Version / files | License | Notice |
| --- | --- | --- | --- |
| CPython | 3.13.12 (`python313.zip`, four `libpython.so` from mpvlibAndroid recipe) | PSF-2.0 plus standard-library notices | `docs/licenses/Python-3.13.12-LICENSE.txt`, `Python-3.13.12-THIRD-PARTY-NOTICES.rst` |
| OpenSSL | 3.5.5 embedded in the four `libpython.so` files | Apache-2.0; Copyright (c) 1998-2026 The OpenSSL Project Authors; Copyright (c) 1995-1998 Eric A. Young, Tim J. Hudson | `docs/licenses/OpenSSL-3.5.5-LICENSE.txt`, `docs/licenses/OpenSSL-3.5.5.md` |
| yt-dlp / msgpack | downloaded at runtime, not bundled | Unlicense / MIT etc. | upstream projects |
| yt-dlp wrapper (`libytdl.so`) | project source `app/src/main/cpp/ytdl_wrapper.c` | AGPL-3.0-or-later | this repository |

The prebuilt Python files were taken from a prebuilt APK and match the mpvlibAndroid
recipe identifiers; they were not rebuilt in this audit. Each `libpython.so` embeds
OpenSSL 3.5.5 (`OpenSSL 3.5.5 27 Jan 2026` string); the official OpenSSL license and
copyright/source note are included. See `THIRD-PARTY.md` for the caveat.

## Fonts, EQ and UI

| Component | Files | License | Notice |
| --- | --- | --- | --- |
| Google Sans Flex | `res/font/gflex_variable.ttf` v3.007 | SIL OFL 1.1 | `docs/licenses/GoogleSansFlex-OFL-1.1.txt` |
| AutoEq presets | `assets/eq_targets/*.csv`, `autoeq_index.tsv` | MIT (Jaakko Pasanen) | `assets/eq_targets/LICENSE-AutoEq.txt`, `NOTICE.txt`; upstream measurements credited by AutoEq |
| Material Symbols Rounded | `assets/folder_icons/` | Apache-2.0 | `docs/licenses/Apache-2.0.txt`, `assets/folder_icons/NOTICE.txt` |
| Simple Icons | 16.30.0 | CC0-1.0 | `docs/licenses/CC0-1.0.txt` |
| Original media format artwork | 119 SVGs retained | original mpvRx artwork license | `assets/media_format_logos/LICENSE.txt` |
| AndroidX / Kotlin / Compose | Gradle dependencies | Apache-2.0 | upstream artifacts |

## Shaders and grammars

- Anime4K: 22 files, MIT (Copyright 2019 bloc97), `docs/licenses/Anime4K-MIT.txt`. The
  non-commercial ArtCNN model (CC BY-NC 4.0) was removed in v0.2.16 and is no longer in
  the source tree or app.
- hdr-toys: 8 files, MIT (Copyright 2023 natural-harmonia-gropius),
  `docs/licenses/hdr-toys-MIT.txt`.
- Visualizer: 15 `.glsl` files in `assets/shaders/visualizer`, byte-identical to upstream
  mpvRx commit `d407d15aa8c9b65f860069e261f4d0a29703017f`; no separate license header or
  external source is recorded. Treated as distributed upstream project assets under
  AGPL-3.0-or-later (see `THIRD-PARTY.md`); no independent license claim is made.
- TextMate grammars/themes (`assets/textmate`, 14 files incl. `NOTICE.md`): independently
  authored for v0.2.16 under AGPL-3.0-or-later; see `assets/textmate/NOTICE.md`.
- mpv manual/script/license (`assets/mpv_manual`, `assets/mpv/stats.lua`,
  `assets/mpv/LICENSE.GPL`): from the mpv project under GPL-2.0-or-later.

## Removed non-permissive / identifiable third-party artwork

75 identifiable third-party media logos (audio brand marks, codec/HDR brand marks, etc.)
were removed in v0.2.16 and replaced by text badges; the retained 119 SVGs are byte-identical
to upstream and covered by the original artwork notice. See
`docs/licenses/media-format-logos.md`.

## Privacy

There is no analytics, account or project-operated backend in the source. Network access is
used only for user-requested features (streaming, metadata, lyrics, subtitles, GitHub
contributors, optional AI endpoints, runtime yt-dlp download). See `docs/PRIVACY.md`.

## Full license texts

Available in `docs/licenses/` and `assets/` including: `LICENSE`, `Apache-2.0.txt`,
`CC0-1.0.txt`, `QuickJS-NG-MIT.txt`, `Anime4K-MIT.txt`, `hdr-toys-MIT.txt`,
`GoogleSansFlex-OFL-1.1.txt`, `mpvlibAndroid-MIT.txt`, `mpvlibAndroid-1.1.11.1.md`,
`Python-3.13.12-LICENSE.txt`, `Python-3.13.12-THIRD-PARTY-NOTICES.rst`,
`OpenSSL-3.5.5-LICENSE.txt`, `OpenSSL-3.5.5.md`,
`media_format_logos/LICENSE.txt`, `mpv/LICENSE.GPL`, `eq_targets/LICENSE-AutoEq.txt`,
`folder_icons/NOTICE.txt`, `textmate/NOTICE.md`.
