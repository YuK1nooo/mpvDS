# License texts and notices

Reference copies of the licenses and notices for third-party components bundled with or
fetched by mpvDS. Provenance and open questions are in [`THIRD-PARTY.md`](THIRD-PARTY.md);
native library details for Gradle-provided binaries are in
[`native-libraries.md`](native-libraries.md); native mpv/FFmpeg details are in
[`mpvlibAndroid-1.1.11.1.md`](mpvlibAndroid-1.1.11.1.md); media artwork specifics are in
[`media-format-logos.md`](media-format-logos.md). The project's own license is the
repository-root [`LICENSE`](../../LICENSE) (GNU AGPL-3.0-or-later).

| File | Applies to | Upstream text / notes |
| --- | --- | --- |
| `Python-3.13.12-LICENSE.txt` | CPython 3.13.12 (`libpython.so`, `python313.zip`) | PSF-2.0, copied from CPython `v3.13.12` |
| `Python-3.13.12-THIRD-PARTY-NOTICES.rst` | CPython standard library | CPython's consolidated third-party notices |
| `OpenSSL-3.5.5-LICENSE.txt` | OpenSSL 3.5.5 embedded in the four `libpython.so` files and `libtorrent4j.so` | Apache-2.0; official text from the `openssl-3.5.5` tag |
| `OpenSSL-3.5.5.md` | OpenSSL provenance in `libpython.so` and `libtorrent4j.so` | Copyright, source URL and native-library version evidence |
| `MediaInfo-25.09.0-LICENSE.txt` | `libmediainfo.so` (MediaInfo 25.09.0) | BSD-2-Clause; copied from `mediainfoAndroid` tag `v1.0.2` dependency source |
| `ZenLib-0.4.41-LICENSE.txt` | `libzen.so` (ZenLib 0.4.41) | zlib-style; copied from `mediainfoAndroid` tag `v1.0.2` dependency source |
| `mediainfoAndroid-1.0.2-LICENSE.txt` | `mediainfo-android:1.0.2` wrapper JNI code | BSD-2-Clause; copied from tag `v1.0.2` |
| `libtorrent4j-2.1.0-39-LICENSE.txt` | libtorrent4j wrapper `2.1.0-39` | MIT; copied from tag `v2.1.0-39` |
| `libtorrent-2.1.0.0-LICENSE.txt` | libtorrent snapshot pinned by libtorrent4j `2.1.0-39` (reports 2.1.0.0) | BSD-3-Clause; copied from commit `24a3adf35d3e689bde700371337aad61b160bafa` |
| `Boost-1.90.0-LICENSE.txt` | Boost 1.90.0 used by libtorrent4j's Android build | Boost Software License 1.0; copied from tag `boost-1.90.0` |
| `libarchive-3.8.8-LICENSE.txt` | `libarchive-jni.so` (libarchive 3.8.8) | BSD-2-Clause; copied from libarchive-android `v1.1.7` vendored libarchive license |
| `bzip2-1.0.8-LICENSE.txt` | bzip2 1.0.8 bundled inside `libarchive-jni.so` | bzip2 License; copied from pinned libarchive-android submodule `6a8690fc8d26c815e798c588f796eabe9d684cf0` |
| `xz-5.8.4-COPYING.0BSD.txt` | xz/liblzma 5.8.4 bundled inside `libarchive-jni.so` | 0BSD; copied from pinned submodule `d3e650e63c110e830fd5391e7f8b45df0b91d3da` |
| `lz4-1.10.0-LICENSE.txt` | LZ4 1.10.0 bundled inside `libarchive-jni.so` | BSD-2-Clause; copied from pinned submodule `ebb370ca83af193212df4dcbadcc5d87bc0de2f0` |
| `zstd-1.5.7-LICENSE.txt` | Zstandard 1.5.7 bundled inside `libarchive-jni.so` | BSD-3-Clause; copied from pinned submodule `f8745da6ff1ad1e7bab384bd1f9d742439278e99` |
| `mbedtls-3.6.7-LICENSE.txt` | Mbed TLS 3.6.7 bundled inside `libarchive-jni.so` | Apache-2.0 OR GPL-2.0-or-later; copied from pinned submodule `068ff080b369adfac81509f9b57b2afabaf82dc5` |
| `zlib-1.3.2-LICENSE.txt` | zlib from Android NDK `27.3.13750724` `libz.a` (version string `1.3.2.1-motley`) linked inside `libarchive-jni.so` | zlib License; upstream `madler/zlib` v1.3.2 text with the same 1995–2026 copyright notice |
| `libdatachannel-0.24.1-LICENSE.txt` | libdatachannel 0.24.1 embedded in `libtorrent4j.so` | MPL-2.0; copied from pinned libtorrent submodule `a4d3211da33bc1114ae50d2dd12f4186b67aaba4` |
| `libjuice-1.7.0-LICENSE.txt` | libjuice 1.7.0 embedded in `libtorrent4j.so` | MPL-2.0; copied from pinned submodule `5948a4162d37bc213d6051b67ee2876ccc5a99a6` |
| `usrsctp-0.9.5.0-LICENSE.md` | usrsctp 0.9.5.0 embedded in `libtorrent4j.so` | BSD-3-Clause; copied from pinned submodule `fec583d54493f879d2ae44a743423bf8a04371ab` |
| `plog-1.1.10-LICENSE.txt` | plog 1.1.10 embedded in `libtorrent4j.so` | MIT; copied from pinned submodule `94899e0b926ac1b0f4750bfbd495167b4a6ae9ef` |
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

The identified transitive native components embedded in the pinned ARM64 libraries now
have license texts in this directory; their pinned sources, build evidence and the
optional components that were not embedded are recorded in
[`THIRD-PARTY.md`](THIRD-PARTY.md) and [`native-libraries.md`](native-libraries.md).
Before an official APK is distributed, ship this directory (with `NOTICE.md` and
`LICENSE`) as the release license attachment and complete the final signed-build and
full dependency-notice checks tracked in the release audit report. No permission is
asserted for anything not listed here.
