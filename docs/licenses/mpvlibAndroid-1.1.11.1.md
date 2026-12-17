# Native mpv/FFmpeg provenance for mpvlibAndroid v1.1.11.1

The `standard` flavor's `app.gyrolet.mpvlib:mpvlib:1.1.11.1` AAR is fetched from the public GitHub release <https://github.com/Riteshp2001/mpvlibAndroid/releases/tag/v1.1.11.1>. Observed tag object `a81a6189dacf5a063343c62c465cf05670d7fb33`; local AAR SHA-256 `fa08a17a36701c504409abe2dbfa1da2949589c4a647f56101c25a645532eba2` (194,430,296 bytes). The AAR itself is not vendored in this repository.

## Source and recipe locations

- Project: <https://github.com/Riteshp2001/mpvlibAndroid> (tag above). Project license: MIT, `mpvlibAndroid-MIT.txt`.
- Build scripts inspected at that tag: `buildscripts/scripts/mpv.sh`, `buildscripts/scripts/ffmpeg.sh`, `buildscripts/include/depinfo.sh`, `buildscripts/include/download-deps.sh`, and `buildscripts/patches/`. Raw URL form: `https://raw.githubusercontent.com/Riteshp2001/mpvlibAndroid/a81a6189dacf5a063343c62c465cf05670d7fb33/buildscripts/...`.
- Python recipe for the checked-in `libpython.so` / `python313.zip`: same project at commit `5ea892ccdb015e6c253a4306162d86b3a6ded142` (`buildscripts/scripts/python.sh`).
- Release assets: AAR is published at the tag's Releases page. The recipe downloads sources from their canonical upstreams (e.g. `https://github.com/FFmpeg/FFmpeg`, `https://github.com/mpv-player/mpv`).

## Version pins at the inspected tag

- mpv: `v_mpv=0.42.0`; tag `v0.42.0` peels to commit `b0841e8c4d156b8403dc1876c4cbd9011eb583f3`. The embedded library string reads `0.42.0-dirty`, consistent with the patch set below.
- FFmpeg: `v_ci_ffmpeg=n9.1`; tag `n9.1` peels to commit `74e4393595cf2b5857f0da925c4e0dd74ea306e5`. Embedded version string is `n9.1`.
- Toolchain: recipe declares Android NDK r30 (`30.0.16248370`), SDK platform 36, build-tools 37.0.0.
- Other pinned dependencies in `depinfo.sh`: mbedtls 3.6.8, openssl 3.6.5, freetype 2.15.0, fribidi 1.0.18, harfbuzz 15.2.0, libunibreak 8.0.1, libxml2 2.15.4, libmysofa 1.3.5, libaribcaption 1.1.2, fontconfig 2.18.4, curl 8.23.0, libbluray 1.5.0, libiconv 1.19.1, uchardet 0.0.8, bzip2 1.0.8, xz 5.8.4, zstd 1.5.7, libarchive 3.8.11, libdvdread 7.1.1, libdvdnav 7.0.0, rubberband 4.0.0, luajit commit `96f7b297326e9fd454b7186c6858b2773f94a0dc`, mujs 1.3.11, lcms2 2.20. dav1d is cloned from <https://github.com/videolan/dav1d> without an explicit pin in the script; the exact build revision is not recorded here and must not be inferred. For an exact corresponding-source snapshot, the release builder should record the resolved `deps/` revisions.

## mpv patches applied by `mpv.sh`

1. `mpv_video_shaders.patch`
2. `mpv_android_fdsan_fork.patch`
3. `mpv_android_font_cache.patch`
4. `mpv_android_video_rect.patch`
5. `mpv_android_pause_passthrough.patch`
6. `mpv_android_aimagereader_black_flash.patch`
7. `mpv_sub_back_radius.patch`
8. `mpv_gpu_hwdec_padding.patch`
9. `mpv_android_timer_fallback.patch`
10. `mpv_hrseek_framedrop_margin.patch`
11. `mpv_audio_skip_silence.patch`
12. `mpv_audio_crossfade.patch`

`mpv.sh` also generates a `vulkan.pc`, patches the iconv dependency in `meson.build`, and refuses a configuration with `HAVE_CLONE` enabled. Its configure invocation is:

```text
meson setup _build$ndk_suffix --cross-file "$prefix_dir"/crossfile.txt \
  --default-library shared \
  -Diconv=enabled -Duchardet=enabled -Dlibarchive=enabled -Ddvdnav=enabled \
  -Dlua=luajit -Dlibcurl=enabled -Drubberband=enabled -Djavascript=enabled \
  -Dlibmpv=true -Dcplayer=false -Dlibbluray=enabled -Dvulkan=enabled \
  -Dmanpage-build=disabled
```

## FFmpeg patch and configuration applied by `ffmpeg.sh`

- Patch: `ffmpeg_force_mpegts.patch` (in `buildscripts/patches/` at the same tag).
- Configuration (aarch64 uses `--arch=aarch64 --cpu=armv8-a`):

```text
--target-os=android --enable-cross-compile --enable-jni --enable-mediacodec \
--enable-mbedtls --enable-libdav1d --enable-libxml2 --enable-libmysofa \
--enable-libaribcaption --disable-vulkan --disable-static --enable-shared \
--enable-gpl --enable-version3 --disable-stripping --disable-doc --disable-programs \
--disable-muxers --disable-encoders --disable-devices \
--enable-encoder=mjpeg,png --enable-muxer=mov,matroska,mpegts
```

## Licenses and status

- mpv: GPL-2.0-or-later (some files LGPL-2.1-or-later); `libmpv.so` is a GPL-built shared library. Its source is the pinned mpv tag plus the patches above.
- FFmpeg libraries: built with `--enable-gpl --enable-version3`, GPL-3.0-or-later for the linked configuration; source is the pinned FFmpeg tag plus `ffmpeg_force_mpegts.patch`.
- `libplayer.so` (JNI wrapper): mpvlibAndroid project code, MIT.
- Corresponding source is publicly available at the URLs above; the exact assets in the prebuilt AAR were not rebuilt in this audit, and `dav1d`'s resolved revision is not recorded. Before publishing an APK, ship full GPL/AGPL notices and written corresponding-source availability/offer, and include a source bundle or precise fetch/rebuild instructions covering the binary actually distributed.
