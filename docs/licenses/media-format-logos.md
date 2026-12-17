# Media format artwork (`app/src/main/assets/media_format_logos`)

## Basis of redistribution

`media_format_logos/LICENSE.txt` is the license for the **original mpvRx/mpvDS artwork**
(original drawings, frames and format-label designs). Copyright 2026 mpvRx artwork
contributors. The license permits copying, building and displaying the original artwork as
part of mpvRx or a fork, and redistribution unmodified in source or builds when the notice
is included; standalone redistribution, use in unrelated projects, or modification require
prior written permission. Third-party logos and trademarks are **not** covered by that
license. The application code is under AGPL-3.0-or-later, separately.

The notice (`LICENSE.txt`) is retained unmodified in the asset directory and is also
shipped in the APK as an asset.

## What is present now

| Directory | Retained SVGs | Content |
|---|---:|---|
| `channels/` | 29 | original channel layout badges |
| `codecs/` | 28 | codec artwork retained after brand-mark removal |
| `images/` | 5 | original image format artwork |
| `resolution/` | 14 | original resolution frame artwork |
| `source/` | 8 | original source badges |
| `subtitles/` | 11 | original subtitle badges |
| `symbols/` | 6 | original symbol badges retained after brand-mark removal |
| `video/` | 18 | original video format artwork retained after brand-mark removal |
| **Total** | **119** | plus `LICENSE.txt` |

All 119 SVGs are byte-identical to the corresponding files in the upstream mpvRx snapshot
retained for this release (commit `d407d15aa8c9b65f860069e261f4d0a29703017f`); none were
redrawn or re-encoded. The empty `audio/` directory was removed.

## Files removed and replacement

75 upstream files were removed because they were identifiable third-party brand/trademark
artwork (or not covered by the original-artwork license): the complete `audio/` directory
(11 Dolby/DTS/MQA/etc. marks), 21 `codecs/` brand marks, 3 `images/` AVIF/WebP brand marks,
4 `resolution/` 4K/8K marks, 3 `source/` Blu-ray/DVD/SeaDex marks, 11 `symbols/` brand
marks, and 17 `video/` codec/HDR brand marks. They are replaced at runtime by the shared
text badge in `ui/player/PlaybackFormatBadges.kt` (and the separate audio badge file
in `presentation/components/AudioFormatArtworkBadge.kt`), so these formats still
show a correctly named badge without third-party logo art. Removed files were **not**
substituted with new third-party drawings, and upstream's license notice continues to
cover the retained originals.

## Manifest of retained files

The following files are present in this repository, each a byte-identical copy of the
upstream snapshot file with the same relative path:

- `channels/1.0.svg`
- `channels/10ch.svg`
- `channels/12ch.svg`
- `channels/16ch.svg`
- `channels/2.0.svg`
- `channels/2.1.svg`
- `channels/3.0.svg`
- `channels/3.1.svg`
- `channels/3ch.svg`
- `channels/4.0.svg`
- `channels/4.1.svg`
- `channels/4ch.svg`
- `channels/5.0.svg`
- `channels/5.1.2.svg`
- `channels/5.1.4.svg`
- `channels/5.1.svg`
- `channels/5ch.svg`
- `channels/6.0.svg`
- `channels/6.1.svg`
- `channels/6ch.svg`
- `channels/7.0.svg`
- `channels/7.1.2.svg`
- `channels/7.1.4.svg`
- `channels/7.1.svg`
- `channels/7ch.svg`
- `channels/8ch.svg`
- `channels/9.1.4.svg`
- `channels/9.1.6.svg`
- `channels/9ch.svg`
- `codecs/amr.svg`
- `codecs/avi.svg`
- `codecs/dirac.svg`
- `codecs/ffv1.svg`
- `codecs/flv.svg`
- `codecs/g711.svg`
- `codecs/gsm.svg`
- `codecs/h263.svg`
- `codecs/huffyuv.svg`
- `codecs/ilbc.svg`
- `codecs/mjpeg.svg`
- `codecs/mov.svg`
- `codecs/mp1.svg`
- `codecs/mp2.svg`
- `codecs/mp3.svg`
- `codecs/mp4.svg`
- `codecs/mpeg-1.svg`
- `codecs/mpeg-2.svg`
- `codecs/mpeg-4.svg`
- `codecs/mpeg-ts.svg`
- `codecs/pcm.svg`
- `codecs/tak.svg`
- `codecs/tta.svg`
- `codecs/utvideo.svg`
- `codecs/vc-1.svg`
- `codecs/wma-lossless.svg`
- `codecs/wma-pro.svg`
- `codecs/wma.svg`
- `images/bmp.svg`
- `images/gif.svg`
- `images/heic.svg`
- `images/jpeg.svg`
- `images/png.svg`
- `resolution/1024p.svg`
- `resolution/1080p.svg`
- `resolution/1200p.svg`
- `resolution/1440p.svg`
- `resolution/144p.svg`
- `resolution/2160p.svg`
- `resolution/240p.svg`
- `resolution/360p.svg`
- `resolution/4320p.svg`
- `resolution/480p.svg`
- `resolution/540p.svg`
- `resolution/576p.svg`
- `resolution/720p.svg`
- `resolution/900p.svg`
- `source/cam.svg`
- `source/dvd-rip.svg`
- `source/dvd-screener.svg`
- `source/hdtv.svg`
- `source/r5.svg`
- `source/remux.svg`
- `source/web-dl.svg`
- `source/web-rip.svg`
- `subtitles/ass.svg`
- `subtitles/idx.svg`
- `subtitles/sbv.svg`
- `subtitles/srt.svg`
- `subtitles/ssa.svg`
- `subtitles/stl.svg`
- `subtitles/sub.svg`
- `subtitles/sup.svg`
- `subtitles/ttml.svg`
- `subtitles/txt.svg`
- `subtitles/vtt.svg`
- `symbols/ad.svg`
- `symbols/cc.svg`
- `symbols/hd.svg`
- `symbols/immersive.svg`
- `symbols/lossless.svg`
- `symbols/sd.svg`
- `video/10-bit.svg`
- `video/11-bit.svg`
- `video/12-bit.svg`
- `video/13-bit.svg`
- `video/14-bit.svg`
- `video/15-bit.svg`
- `video/16-bit.svg`
- `video/18-bit.svg`
- `video/20-bit.svg`
- `video/24-bit.svg`
- `video/32-bit.svg`
- `video/48-bit.svg`
- `video/64-bit.svg`
- `video/8-bit.svg`
- `video/9-bit.svg`
- `video/hlg.svg`
- `video/raw-video.svg`
- `video/sdr.svg`
