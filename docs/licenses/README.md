# License texts and notices

Reference copies of the licenses and notices for third-party components bundled with or
fetched by mpvDS. Provenance and open questions are in [`THIRD-PARTY.md`](THIRD-PARTY.md);
native mpv/FFmpeg details are in
[`mpvlibAndroid-1.1.11.1.md`](mpvlibAndroid-1.1.11.1.md); media artwork specifics are in
[`media-format-logos.md`](media-format-logos.md). The project's own license is the
repository-root [`LICENSE`](../../LICENSE) (GNU AGPL-3.0-or-later).

| File | Applies to | Upstream text / notes |
| --- | --- | --- |
| `Python-3.13.12-LICENSE.txt` | CPython 3.13.12 (`libpython.so`, `python313.zip`) | PSF-2.0, copied from CPython `v3.13.12` |
| `Python-3.13.12-THIRD-PARTY-NOTICES.rst` | CPython standard library | CPython's consolidated third-party notices |
| `OpenSSL-3.5.5-LICENSE.txt` | OpenSSL 3.5.5 embedded in the four `libpython.so` files | Apache-2.0; official text from the `openssl-3.5.5` tag |
| `OpenSSL-3.5.5.md` | OpenSSL provenance in `libpython.so` | Copyright, source URL and per-ABI version evidence |
| `GoogleSansFlex-OFL-1.1.txt` | `res/font/gflex_variable.ttf` | Google Fonts OFL.txt for Google Sans Flex |
| `Apache-2.0.txt` | Material Symbols folder icons, AndroidX/NDK notices | Apache License 2.0 |
| `CC0-1.0.txt` | Simple Icons folder icons | CC0 1.0 Universal |
| `Anime4K-MIT.txt` | Anime4K shaders (22 files, MIT only; ArtCNN removed in v0.2.16) | MIT, Copyright 2019 bloc97 |
| `hdr-toys-MIT.txt` | hdr-toys shaders | MIT, Copyright 2023 natural-harmonia-gropius |
| `QuickJS-NG-MIT.txt` | `libqjs.so`, `third_party/quickjs` | MIT; same as the directory's `LICENSE` |
| `mpvlibAndroid-MIT.txt` | mpvlibAndroid JNI wrapper (`libplayer.so`) | MIT |

Additional component-level notices remain inside the repository at asset locations:
`app/src/main/assets/folder_icons/NOTICE.txt`,
`app/src/main/assets/eq_targets/LICENSE-AutoEq.txt`,
`app/src/main/assets/eq_targets/NOTICE.txt`,
`app/src/main/assets/media_format_logos/LICENSE.txt`,
`app/src/main/assets/mpv/LICENSE.GPL`,
`app/src/main/assets/textmate/NOTICE.md`, and
`app/src/main/cpp/third_party/quickjs/LICENSE`.

Remaining source-stage items for binary publication (for example complete notices for
prebuilt native libraries and corresponding-source links for the native stack) are tracked
in `docs/licenses/THIRD-PARTY.md` and in the release audit report; no permission is
asserted for anything not listed here.
