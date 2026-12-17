# mpvDS third-party notices and license summary

This notice covers the source tree at v0.2.17 (source-only stage). It is a summary for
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
| MediaInfo / ZenLib | `mediainfo-android:1.0.2` (MediaInfo 25.09.0, ZenLib 0.4.41) | MediaInfo BSD-2-Clause / ZenLib zlib-style / wrapper BSD-2-Clause | `docs/licenses/MediaInfo-25.09.0-LICENSE.txt`, `ZenLib-0.4.41-LICENSE.txt`, `mediainfoAndroid-1.0.2-LICENSE.txt` |
| libtorrent4j / libtorrent | `libtorrent4j:2.1.0-39` (wrapper 2.1.0-39; libtorrent reports 2.1.0.0 at pinned commit; Boost 1.90.0; OpenSSL 3.5.5) | libtorrent4j MIT / libtorrent BSD-3-Clause / Boost BSL-1.0 / OpenSSL Apache-2.0 | `docs/licenses/libtorrent4j-2.1.0-39-LICENSE.txt`, `libtorrent-2.1.0.0-LICENSE.txt`, `Boost-1.90.0-LICENSE.txt`, `OpenSSL-3.5.5-LICENSE.txt` |
| libarchive | `library:1.1.7` (libarchive 3.8.8) | wrapper Apache-2.0 / libarchive BSD-2-Clause | `docs/licenses/Apache-2.0.txt`, `libarchive-3.8.8-LICENSE.txt` |
| QuickJS-NG | 0.16.2 | MIT | `docs/licenses/QuickJS-NG-MIT.txt` |

### Transitive native components verified in the ARM64 binaries

| Component | Version / pinned source | License | Notice |
| --- | --- | --- | --- |
| bzip2 | 1.0.8, bundled by libarchive-android `v1.1.7` (commit `6a8690fc8d26c815e798c588f796eabe9d684cf0`) | bzip2 License (BSD-style) | `docs/licenses/bzip2-1.0.8-LICENSE.txt` |
| xz / liblzma | 5.8.4, bundled by libarchive-android `v1.1.7` (commit `d3e650e63c110e830fd5391e7f8b45df0b91d3da`) | 0BSD | `docs/licenses/xz-5.8.4-COPYING.0BSD.txt` |
| LZ4 | 1.10.0, bundled by libarchive-android `v1.1.7` (commit `ebb370ca83af193212df4dcbadcc5d87bc0de2f0`) | BSD-2-Clause | `docs/licenses/lz4-1.10.0-LICENSE.txt` |
| Zstandard | 1.5.7, bundled by libarchive-android `v1.1.7` (commit `f8745da6ff1ad1e7bab384bd1f9d742439278e99`) | BSD-3-Clause (upstream also offers GPL-2.0; BSD-3-Clause is used) | `docs/licenses/zstd-1.5.7-LICENSE.txt` |
| Mbed TLS | 3.6.7, bundled by libarchive-android `v1.1.7` (commit `068ff080b369adfac81509f9b57b2afabaf82dc5`) | Apache-2.0 OR GPL-2.0-or-later (Apache-2.0 is used) | `docs/licenses/mbedtls-3.6.7-LICENSE.txt` |
| zlib | Android NDK `27.3.13750724` platform `libz.a` (library version string `1.3.2.1-motley`, linked in place of a bundled zlib) | zlib License | `docs/licenses/zlib-1.3.2-LICENSE.txt` |
| libdatachannel | 0.24.1, pinned by libtorrent at `a4d3211da33bc1114ae50d2dd12f4186b67aaba4` | MPL-2.0 | `docs/licenses/libdatachannel-0.24.1-LICENSE.txt` |
| libjuice | 1.7.0, submodule of libdatachannel at `5948a4162d37bc213d6051b67ee2876ccc5a99a6` | MPL-2.0 | `docs/licenses/libjuice-1.7.0-LICENSE.txt` |
| usrsctp | 0.9.5.0, submodule of libdatachannel at `fec583d54493f879d2ae44a743423bf8a04371ab` | BSD-3-Clause | `docs/licenses/usrsctp-0.9.5.0-LICENSE.md` |
| plog | 1.1.10, submodule of libdatachannel at `94899e0b926ac1b0f4750bfbd495167b4a6ae9ef` | MIT | `docs/licenses/plog-1.1.10-LICENSE.txt` |

See `docs/licenses/mpvlibAndroid-1.1.11.1.md` for the build recipe, patches, public
source addresses and outstanding corresponding-source items.
Exact Gradle artifact/source revisions and native-file comparison hashes are in
`docs/licenses/native-libraries.md`. The pinned build configurations and binary-string
evidence for the transitive components are recorded there. libdatachannel is built by
libtorrent with RTC media and WebSocket disabled; its libsrtp and JSON optional
dependencies were not linked into the ARM64 `libtorrent4j.so`.

## Python and extensions

| Component | Version / files | License | Notice |
| --- | --- | --- | --- |
| CPython | 3.13.12 (`python313.zip`, four `libpython.so` from mpvlibAndroid recipe) | PSF-2.0 plus standard-library notices | `docs/licenses/Python-3.13.12-LICENSE.txt`, `Python-3.13.12-THIRD-PARTY-NOTICES.rst` |
| OpenSSL | 3.5.5 embedded in the four `libpython.so` files and `libtorrent4j.so` | Apache-2.0; Copyright (c) 1998-2026 The OpenSSL Project Authors; Copyright (c) 1995-1998 Eric A. Young, Tim J. Hudson | `docs/licenses/OpenSSL-3.5.5-LICENSE.txt`, `docs/licenses/OpenSSL-3.5.5.md` |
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
`MediaInfo-25.09.0-LICENSE.txt`, `ZenLib-0.4.41-LICENSE.txt`,
`mediainfoAndroid-1.0.2-LICENSE.txt`, `libtorrent4j-2.1.0-39-LICENSE.txt`,
`libtorrent-2.1.0.0-LICENSE.txt`, `Boost-1.90.0-LICENSE.txt`,
`libarchive-3.8.8-LICENSE.txt`, `bzip2-1.0.8-LICENSE.txt`,
`xz-5.8.4-COPYING.0BSD.txt`, `lz4-1.10.0-LICENSE.txt`,
`zstd-1.5.7-LICENSE.txt`, `mbedtls-3.6.7-LICENSE.txt`,
`zlib-1.3.2-LICENSE.txt`,
`libdatachannel-0.24.1-LICENSE.txt`, `libjuice-1.7.0-LICENSE.txt`,
`usrsctp-0.9.5.0-LICENSE.md`, `plog-1.1.10-LICENSE.txt`,
`native-libraries.md`,
`media_format_logos/LICENSE.txt`, `mpv/LICENSE.GPL`, `eq_targets/LICENSE-AutoEq.txt`,
`folder_icons/NOTICE.txt`, `textmate/NOTICE.md`.
