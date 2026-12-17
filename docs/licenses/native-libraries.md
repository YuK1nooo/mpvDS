# Prebuilt native library provenance (v0.2.17)

This note records where the Gradle-provided native libraries in the v0.2.17
`arm64-v8a` source build come from, which source revisions were checked, and
which license texts are included. The internal test APK is not a published
official binary; this file makes no claim that a binary distribution is ready.

The library files in this note were compared against the declared upstream
Gradle artifacts (the build resolved these artifacts for the same revision).
The license files in `docs/licenses/` are direct copies of the upstream files
named below.

## Summary

| Output | Declared artifact / source | Verified version | License texts |
| --- | --- | --- | --- |
| `libmediainfo.so` | `io.github.marlboro-advance:mediainfo-android:1.0.2` | MediaInfo 25.09.0 | `MediaInfo-25.09.0-LICENSE.txt`, `mediainfoAndroid-1.0.2-LICENSE.txt` |
| `libzen.so` | `io.github.marlboro-advance:mediainfo-android:1.0.2` | ZenLib 0.4.41 | `ZenLib-0.4.41-LICENSE.txt`, `mediainfoAndroid-1.0.2-LICENSE.txt` |
| `libtorrent4j.so` | `org.libtorrent4j:libtorrent4j:2.1.0-39` + `libtorrent4j-android-arm64:2.1.0-39` | libtorrent4j 2.1.0-39; libtorrent reports 2.1.0.0 at pinned commit; OpenSSL 3.5.5; Boost 1.90.0; libdatachannel 0.24.1, libjuice 1.7.0, usrsctp 0.9.5.0, plog 1.1.10 | `libtorrent4j-2.1.0-39-LICENSE.txt`, `libtorrent-2.1.0.0-LICENSE.txt`, `OpenSSL-3.5.5-LICENSE.txt`, `Boost-1.90.0-LICENSE.txt`, `libdatachannel-0.24.1-LICENSE.txt`, `libjuice-1.7.0-LICENSE.txt`, `usrsctp-0.9.5.0-LICENSE.md`, `plog-1.1.10-LICENSE.txt` |
| `libarchive-jni.so` | `me.zhanghai.android.libarchive:library:1.1.7` | libarchive 3.8.8; bzip2 1.0.8, xz/liblzma 5.8.4, LZ4 1.10.0, Zstandard 1.5.7, Mbed TLS 3.6.7, platform zlib (`1.3.2.1-motley`) | `libarchive-3.8.8-LICENSE.txt`, `Apache-2.0.txt`, `bzip2-1.0.8-LICENSE.txt`, `xz-5.8.4-COPYING.0BSD.txt`, `lz4-1.10.0-LICENSE.txt`, `zstd-1.5.7-LICENSE.txt`, `mbedtls-3.6.7-LICENSE.txt`, `zlib-1.3.2-LICENSE.txt` |

The Python runtime and its embedded OpenSSL are covered in `THIRD-PARTY.md` and
`OpenSSL-3.5.5.md`.

## MediaInfo and ZenLib

- Wrapper source: <https://github.com/marlboro-advance/mediainfoAndroid>, tag
  `v1.0.2`, commit `eef81fe00e474cb04eed63477c23e497a4574a87`.
- MediaInfoLib: the wrapper's `dependencies/MediaInfoLib/Project/version.txt`
  contains `25.09`, and `Project/CMake/CMakeLists.txt` sets major 25, minor 09,
  patch 0 (25.09.0). License: BSD-2-Clause, copied from
  `dependencies/MediaInfoLib/LICENSE` at that tag.
- ZenLib: `dependencies/ZenLib/Project/version.txt` contains `0.4.41`. License:
  zlib-style, copied from `dependencies/ZenLib/License.txt` at that tag.
- The wrapper's own `LICENSE` (BSD-2-Clause; MediaArea.net SARL and
  mediainfoAndroid Contributors) is included as
  `mediainfoAndroid-1.0.2-LICENSE.txt`.
- File comparison for the v0.2.17 `arm64-v8a` build (the candidate APK was
  extracted and hashed; the AAR is the released `mediainfo-android-1.0.2`
  artifact):
  - `libmediainfo.so`: 7,967,832 bytes, SHA-256
    `8c8709da6fb1f6cf91d9094e0b552d996565149abad4873f1dabaec785bb3dc5`;
    byte-identical to the AAR's `jni/arm64-v8a/libmediainfo.so`.
  - `libzen.so`: 1,165,072 bytes, SHA-256
    `af461219c1727d710addfde9d9a84cd4d857a5294a7d8b49c0906d0c1fe484b9`;
    byte-identical to the AAR's `jni/arm64-v8a/libzen.so`.

## libtorrent4j, libtorrent, Boost and OpenSSL

- Wrapper source: <https://github.com/aldenml/libtorrent4j>, tag `v2.1.0-39`,
  commit `da7d2403f06a0939bc2c51a88e67a6c4a85512ef`. License: MIT,
  Copyright (c) 2018-2025 Alden Torres; copied from `LICENSE.md` as
  `libtorrent4j-2.1.0-39-LICENSE.txt`.
- libtorrent source: `.gitmodules` points `swig/deps/libtorrent` at
  <https://github.com/arvidn/libtorrent>, and the wrapper commit pins it to
  `24a3adf35d3e689bde700371337aad61b160bafa`. At that commit,
  `include/libtorrent/version.hpp` reports `LIBTORRENT_VERSION "2.1.0.0"` and
  revision `283cea598`. This is the version the pinned snapshot reports; it has
  not been established here as an upstream libtorrent release tag. License:
  BSD-3-Clause, Copyright (c) 2003-2020 Arvid Norberg; copied from the
  `LICENSE` file at that commit as `libtorrent-2.1.0.0-LICENSE.txt`.
- Boost: the wrapper's `swig/android-build/Dockerfile` at this tag sets
  `BOOST_DOT_VERSION="1.90.0"` and downloads `boost_1_90_0`. License: Boost
  Software License 1.0; copied from
  <https://github.com/boostorg/boost/blob/boost-1.90.0/LICENSE_1_0.txt> as
  `Boost-1.90.0-LICENSE.txt`.
- OpenSSL: the same Dockerfile sets `OPENSSL_VERSION="3.5.5"`. The upstream
  arm64 libtorrent4j native library and the candidate library both contain the
  string `OpenSSL 3.5.5 27 Jan 2026`. The Apache-2.0 text is
  `OpenSSL-3.5.5-LICENSE.txt`; see `OpenSSL-3.5.5.md` for the additional
  provenance section.
- File comparison: the dependency's arm64 JAR
  (`libtorrent4j-android-arm64-2.1.0-39.jar`) contains
  `lib/arm64-v8a/libtorrent4j.so` at 15,883,152 bytes, SHA-256
  `6428158f8e012f048f85eb790317e55cf8557ba4018d53e543e86dd9c25cef2f`.
  The v0.2.17 candidate contains the AGP-stripped native library at 15,841,016
  bytes, SHA-256
  `4611a94dee828bc4841a735a124ec34543c85d40e3c2308521b4b18c21459474`;
  that file matches the project's `stripped_native_libs` output for the same
  build. The difference is the normal Android Gradle plugin debug-symbol
  stripping step, not a different upstream binary.

## libarchive-jni

- Wrapper source: <https://github.com/zhanghai/libarchive-android>, tag
  `v1.1.7`, commit `7e26bae26b038eb074f64778feed40269cdc6c48`. License:
  Apache-2.0; the wrapper `LICENSE` (11,358 bytes) is the same text as
  `Apache-2.0.txt`.
- libarchive: the wrapper pins
  `library/src/main/jni/external/libarchive` at
  `7219b0134d771dc4b51bf86b4d01761b87398b1b`. At that commit,
  `libarchive/archive.h` defines `ARCHIVE_VERSION_ONLY_STRING "3.8.8"` and
  `ARCHIVE_VERSION_NUMBER 3008008`; the built library also contains the
  ASCII string `libarchive 3.8.8`. License: the libarchive distribution's
  BSD-2-Clause notice (Copyright by Tim Kientzle and other authors as stated
  in the file), copied from `third_party/libarchive/LICENSE` in the wrapper
  as `libarchive-3.8.8-LICENSE.txt`.
- File comparison: the released `library-1.1.7` AAR's
  `jni/arm64-v8a/libarchive-jni.so` is 2,406,200 bytes, SHA-256
  `435a83d238e251be55bc50f597dba0ce0f88dd7459c4e87bb992930498931985`;
  the candidate file is byte-identical.

## libarchive transitive components (actually embedded)

- `libarchive-android` `v1.1.7` commit
  `7e26bae26b038eb074f64778feed40269cdc6c48` pins its
  `library/src/main/jni/external/*` submodules and its
  `library/CMakeLists.txt` builds static `bz`, `lzma`, `lz4`, `zstd` and
  `mbedcrypto` libraries from those bundled sources, then links `archive`
  against them. The same CMake resolves `find_library(Z_LIBRARY libz.a)` and
  links the Android NDK platform zlib; zlib is not one of the bundled
  `external/*` submodules.
- bzip2 1.0.8, pinned at
  `6a8690fc8d26c815e798c588f796eabe9d684cf0`; the candidate library contains
  `1.0.8, 13-Jul-2019` and the bzip2 notice is copied from the pinned source's
  `LICENSE` as `bzip2-1.0.8-LICENSE.txt`.
- xz/liblzma 5.8.4, pinned at
  `d3e650e63c110e830fd5391e7f8b45df0b91d3da`; the candidate contains `5.8.4`,
  and `COPYING.0BSD` is copied from the pinned source as
  `xz-5.8.4-COPYING.0BSD.txt`.
- LZ4 1.10.0, pinned at `ebb370ca83af193212df4dcbadcc5d87bc0de2f0`; the
  license is the pinned source's `lib/LICENSE`, copied as
  `lz4-1.10.0-LICENSE.txt`.
- Zstandard 1.5.7, pinned at
  `f8745da6ff1ad1e7bab384bd1f9d742439278e99`; the candidate contains `1.5.7`,
  and the pinned `LICENSE` (BSD-3-Clause option of the dual license) is copied
  as `zstd-1.5.7-LICENSE.txt`.
- Mbed TLS 3.6.7, pinned at
  `068ff080b369adfac81509f9b57b2afabaf82dc5`; the candidate contains
  `Mbed TLS 3.6.7`, and the pinned `LICENSE` (Apache-2.0 OR GPL-2.0-or-later;
  Apache-2.0 used) is copied as `mbedtls-3.6.7-LICENSE.txt`.
- zlib is linked from Android NDK `27.3.13750724`'s
  `toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/aarch64-linux-android/libz.a`.
  The candidate library contains `1.3.2.1-motley` and `inflate 1.3.2.1
  Copyright 1995-2026 Mark Adler`; `zlib-1.3.2-LICENSE.txt` is the upstream
  `madler/zlib` v1.3.2 `LICENSE` text with the same 1995-2026 Jean-loup Gailly
  and Mark Adler copyright notice.

These are the complete transitive static libraries added by the pinned
libarchive wrapper build configuration. The candidate's strings and direct
AAR byte comparison above are the binary evidence; a from-source rebuild of the
wrapper was not performed in this documentation pass.

## libtorrent4j WebRTC transitive stack (actually embedded)

- `libtorrent4j` `v2.1.0-39` commit
  `da7d2403f06a0939bc2c51a88e67a6c4a85512ef` builds its Android arm64 library
  with its `swig/android-build/Dockerfile` recipe (`b2-arm64`). libtorrent is
  pinned by that wrapper at
  `24a3adf35d3e689bde700371337aad61b160bafa`; libtorrent's pinned
  `deps/libdatachannel` is commit
  `a4d3211da33bc1114ae50d2dd12f4186b67aaba4` and reports libdatachannel 0.24.1.
- libtorrent's pinned `Jamfile` builds libdatachannel with `webtorrent=on`;
  libdatachannel's pinned `Jamfile` sets `RTC_ENABLE_MEDIA=0`,
  `RTC_ENABLE_WEBSOCKET=0` and `USE_NICE=0`, and links libjuice, usrsctp and
  plog (with OpenSSL 3.5.5 already covered above). This is the configuration
  ported by the libtorrent4j Android recipe.
- libdatachannel 0.24.1 — MPL-2.0; source
  <https://github.com/paullouisageneau/libdatachannel/tree/a4d3211da33bc1114ae50d2dd12f4186b67aaba4>;
  license copied from that commit as `libdatachannel-0.24.1-LICENSE.txt`.
- libjuice 1.7.0, libdatachannel submodule pinned at
  `5948a4162d37bc213d6051b67ee2876ccc5a99a6` — MPL-2.0; source
  <https://github.com/paullouisageneau/libjuice/tree/5948a4162d37bc213d6051b67ee2876ccc5a99a6>;
  license copied from that commit as `libjuice-1.7.0-LICENSE.txt`.
- usrsctp 0.9.5.0, libdatachannel submodule pinned at
  `fec583d54493f879d2ae44a743423bf8a04371ab` — BSD-3-Clause; source
  <https://github.com/sctplab/usrsctp/tree/fec583d54493f879d2ae44a743423bf8a04371ab>;
  license copied from that commit as `usrsctp-0.9.5.0-LICENSE.md`.
- plog 1.1.10, libdatachannel submodule pinned at
  `94899e0b926ac1b0f4750bfbd495167b4a6ae9ef` — MIT; source
  <https://github.com/SergiusTheBest/plog/tree/94899e0b926ac1b0f4750bfbd495167b4a6ae9ef>;
  license copied from that commit as `plog-1.1.10-LICENSE.txt`.
- The pinned libdatachannel tree also contains submodule entries for libsrtp
  and nlohmann/json. They are optional and are not linked by the pinned
  `RTC_ENABLE_MEDIA=0` / `RTC_ENABLE_WEBSOCKET=0` configuration. In the
  candidate ARM64 `libtorrent4j.so`, strings for `libdatachannel`, `libjuice`,
  `usrsctp` and `plog` are present, while `libSRTP`/`srtp_` and
  `nlohmann`/`json_v` markers are absent.

## Redistribution status and remaining checks

The transitive native license texts that were previously listed as missing
for the pinned ARM64 libraries are now included in `docs/licenses/` and are
referenced by `NOTICE.md` and `THIRD-PARTY.md`. No permission is asserted for
components not identified in these records; the evidence is limited to the
checked upstream revisions, build configuration and candidate binary strings.

Before an official signed APK is published, the release must still be built
from the final published source revision, pass device checks, and ship this
license set (`LICENSE`, `NOTICE.md` and `docs/licenses/`) as a release
attachment or in-package. The final package check must also cover the remaining
non-native/dependency notice set, GPL/FFmpeg/mpv corresponding-source material,
and the final APK's signature and version metadata. Those are APK-publication
checks, not source-publication blockers.
