# Third-party components and asset provenance

This file records where bundled third-party assets and prebuilt binaries came from and which
terms apply. Statements marked **Unresolved** are not claims of permission. License texts in
this directory are unmodified copies of the upstream notices except where noted.

## Python runtime

- Files: `app/src/ytdlp/assets/ytdl/python313.zip` (3,455,592 bytes, Python 3.13.12
  standard-library archive) and
  `app/src/ytdlp/jniLibs/{arm64-v8a,armeabi-v7a,x86,x86_64}/libpython.so`.
- Provenance: official CPython 3.13.12, cross-compiled for Android with the recipe in
  `mpvlibAndroid` commit `5ea892ccdb015e6c253a4306162d86b3a6ded142`
  (`buildscripts/scripts/python.sh`, `buildscripts/include/depinfo.sh`). Embedded
  `sysconfig`/`_sysconfigdata` values (Android target, 3.13.12, NDK r28c, OpenSSL 3.5.5)
  match that recipe. CPython source: <https://github.com/python/cpython/tree/v3.13.12>.
  `msgpack` 1.1.2 and `yt_dlp` 2026.09.25 are installed into the runtime at download time,
  not bundled in this repository.
- License: Python Software Foundation License Version 2 (PSF-2.0). See
  `Python-3.13.12-LICENSE.txt`. The standard library includes modules under other
  permissive licenses; the upstream consolidated notice is reproduced in
  `Python-3.13.12-THIRD-PARTY-NOTICES.rst`.
- Caveat: the four `libpython.so` files and `python313.zip` were taken from a prebuilt APK;
  their embedded identifiers agree with the recipe above, but they were not rebuilt from
  source during this audit. They are not reproduced by building this repository.
- Embedded OpenSSL: all four `libpython.so` files contain the version string
  `OpenSSL 3.5.5 27 Jan 2026` and include OpenSSL's `_ssl` module. OpenSSL 3.5.5 is
  licensed under Apache-2.0; upstream copyright statements are
  `Copyright (c) 1998-2026 The OpenSSL Project Authors` and
  `Copyright (c) 1995-1998 Eric A. Young, Tim J. Hudson`. The official license text is
  `OpenSSL-3.5.5-LICENSE.txt` (from the `openssl-3.5.5` tag), with provenance, per-ABI
  hashes and source URL in `OpenSSL-3.5.5.md`.

## Font

- File: `app/src/main/res/font/gflex_variable.ttf` (3,997,148 bytes), Google Sans Flex
  Regular v3.007.
- Source: Google Fonts (`google/fonts`, `ofl/googlesansflex`),
  <https://github.com/googlefonts/googlesans-flex>.
- License: SIL Open Font License 1.1. Copyright 2015 The Google Sans Flex Authors. Full
  text in `GoogleSansFlex-OFL-1.1.txt`.

## Equalizer presets

- Files: `app/src/main/assets/eq_targets/harman_in_ear_2019v2.csv`,
  `harman_over_ear_2018.csv`, `LICENSE-AutoEq.txt`, `NOTICE.txt`; the headphone index is
  `app/src/main/assets/autoeq_index.tsv`.
- Verified against AutoEq `master`: each CSV equals the corresponding `targets/` CSV
  byte-for-byte apart from one prepended `# Source: ...` comment line. Upstream license:
  MIT, Copyright 2018-2022 Jaakko Pasanen. The local `LICENSE-AutoEq.txt` matches upstream.
- The index maps headphone names to
  `https://cdn.jsdelivr.net/gh/jaakkopasanen/AutoEq@master/results/.../ParametricEQ.txt`
  (runtime download, not bundled data).
- The local `NOTICE.txt` records acquisition from Resonada 2.2.0.2 while the content
  comparison identifies AutoEq as the data source; the AutoEq MIT notice is the applicable
  license. AutoEq data draws on third-party measurements credited in the upstream project.

## Shaders

- Anime4K (`app/src/main/assets/shaders/anime4k`): 22 shader files carry the MIT header,
  Copyright 2019 bloc97. The previously bundled non-commercial `Ani4Kv2_ArtCNN_*.glsl`
  model (CC BY-NC 4.0) was removed in v0.2.16 and is not present in this repository or
  built into the app. MIT text: `Anime4K-MIT.txt`. The removed model originated from
  <https://github.com/Sirosky/Upscale-Hub/releases/tag/Ani4k-v2-ArtCNN>; no CC BY-NC
  content remains.
- hdr-toys (`app/src/main/assets/shaders/hdr-toys`, 8 files): from
  <https://github.com/natural-harmonia-gropius/hdr-toys>, MIT, Copyright 2023
  natural-harmonia-gropius. See `hdr-toys-MIT.txt`.
- Visualizer (`app/src/main/assets/shaders/visualizer`, 15 `.glsl` files in `blob/`,
  `galaxy/`, `particle/`): no individual license header. All 15 are byte-identical to the
  files in upstream mpvRx commit `d407d15aa8c9b65f860069e261f4d0a29703017f` (verified by
  git blob hash); they are not credited to any external shader project in-tree. They are
  documented here as distributed parts of the upstream project under its
  AGPL-3.0-or-later license, not as independently licensed third-party works. If upstream
  identifies a separate source/license, this record must be updated.

## Media format logos and folder icons

- `app/src/main/assets/media_format_logos/` retains **119 SVGs + `LICENSE.txt`**, all
  byte-identical to the upstream mpvRx snapshot. 75 upstream files (third-party brand and
  trademark marks) were removed in v0.2.16 and replaced by text badges; see
  [media-format-logos.md](media-format-logos.md) for the full manifest and rationale. No
  retained artwork was redrawn or re-encoded and the original-artwork license is kept.
- `media_format_logos/LICENSE.txt` is an original artwork license for mpvRx artwork
  contributors (2026). It permits use and redistribution as part of mpvRx or forks with
  the notice, and requires written permission for standalone or modified redistribution.
  Third-party logos, wordmarks and trademarks are excluded; the code license is separate.
- Folder icons: Material Symbols Rounded (Google LLC, Apache-2.0; see `Apache-2.0.txt`)
  and Simple Icons 16.30.0 (CC0 1.0; see `CC0-1.0.txt`).
  `app/src/main/assets/folder_icons/NOTICE.txt` lists individual icons.

## QuickJS-NG

- Path: `app/src/main/cpp/third_party/quickjs`, version 0.16.2 (`quickjs.h`: 0.16.2), built
  as `libqjs.so`.
- Source: <https://github.com/quickjs-ng/quickjs>. License: MIT, Copyright 2017-2026
  Fabrice Bellard, Charlie Gordon, Ben Noordhuis and Saúl Ibarra Corretgé. Full text in
  `QuickJS-NG-MIT.txt` and the directory's `LICENSE`.

## mpv manual, scripts and editor grammars

- `app/src/main/assets/mpv_manual`, `app/src/main/assets/mpv/stats.lua`,
  `app/src/main/assets/mpv/LICENSE.GPL`: from the mpv project (GPL-2.0-or-later;
  documentation/script terms as stated in the files). `LICENSE.GPL` is retained.
- Editor syntax definitions/themes under `app/src/main/assets/textmate` (14 files
  including `NOTICE.md`) were independently authored for v0.2.16; they contain no upstream
  TextMate grammar/theme code. They are distributed under the project's
  AGPL-3.0-or-later with the notice in `app/src/main/assets/textmate/NOTICE.md`.

## Native stack from mpvlibAndroid v1.1.11.1

See `mpvlibAndroid-1.1.11.1.md` and `mpvlibAndroid-MIT.txt`. Summary: `libmpv.so` is
GPL-2.0-or-later mpv (built as 0.42.0-dirty from mpv v0.42.0 plus mpvlibAndroid patches);
FFmpeg libraries are a GPL-enabled FFmpeg build (n9.1) configured by the published
mpvlibAndroid build scripts. Build recipe, patch names and public source URLs are recorded
there. The AAR is fetched from the public release, not stored in this repository. The
Prebuilt AAR SHA-256 is `fa08a17a36701c504409abe2dbfa1da2949589c4a647f56101c25a645532eba2` (194,430,296 bytes).

## Other native libraries

| Library | Artifact | License / notice source |
| --- | --- | --- |
| `libmediainfo.so`, `libzen.so` | `io.github.marlboro-advance:mediainfo-android:1.0.2` | MediaInfo BSD-2-Clause; ZenLib zlib-style. Notices available in upstream distributions; verify before APK publication. |
| `libtorrent4j.so` | `org.libtorrent4j:libtorrent4j:2.1.0-39` | BSD-3-Clause for libtorrent4j/libtorrent; bundled libtorrent/OpenSSL notices still need collection. |
| `libarchive-jni.so` | `me.zhanghai.android.libarchive:library:1.1.7` | BSD-style libarchive notice; verify before APK publication. |
| `libc++_shared.so` | Android NDK via mpvlibAndroid | Apache-2.0 with LLVM exception / Android NDK notices. |
| AndroidX path and Media3 JNI | Gradle dependencies | Apache-2.0. |
| `libytdl.so` | Built in `app/src/main/cpp/ytdl_wrapper.c` | Project source under AGPL-3.0-or-later. |

Kotlin/Android dependency licenses are defined by the declared Gradle artifacts. An
exhaustive transitive-notice bundle is not produced in the source-only stage; see the
audit report for APK blockers.
