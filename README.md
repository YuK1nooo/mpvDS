<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/lockup-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/brand/lockup-light.svg">
    <img src="docs/brand/lockup-light.svg" alt="mpvDS" width="310">
  </picture>
</p>

<p align="center">
  <strong>Media on top. Controls below.</strong><br>
  上屏看内容，下屏管播放。
</p>

<p align="center">
  <a href="#english">English</a> · <a href="#简体中文">简体中文</a> ·
  <a href="#controls">Controls / 按键</a> ·
  <a href="BUILDING.md">Build / 构建</a>
</p>

<p align="center">
  <strong>Source only — no official APK yet.</strong><br>
  当前仅公开源码，尚未提供正式 APK。
</p>

## English

**mpvDS** is a dual-screen media player for AYN Thor. While a video plays on the top screen, use the lower screen to change subtitles, switch audio tracks or pick the next episode. In the music library, browse below and preview artwork above without interrupting the current song.

Video and music share the same controls. **L1 / R1** change episodes or tracks. Push the **right stick** up or down for volume, left or right to preview a new position. Release to seek, or press **B** to cancel.

## 简体中文

**mpvDS** 是为 AYN Thor 设计的双屏播放器。看视频时，上屏保留完整画面，下屏可以换字幕、切音轨、选下一集。听歌时，在下屏浏览曲库，上屏跟着选框预览封面和曲目信息，正在听的歌不会被打断。

看剧和听歌用同一套按键。**L1 / R1** 切集或切歌，**右摇杆**上下调音量，左右预览播放位置。回中跳转，取消按 **B**。

<a id="controls"></a>

## Playback controls · 播放控制

| Button · 按键 | Video · 视频 | Music · 音乐 |
| --- | --- | --- |
| **L1 / R1** | Previous / next video or chapter · 切集或章节 | Previous / next track · 切歌 |
| **Right stick ↑ ↓** · 右摇杆 | Volume · 音量 | Volume · 音量 |
| **Right stick ← →** · 右摇杆 | Seek · 调进度 | Seek · 调进度 |
| **START** | Play / pause · 播放或暂停 | Play / pause · 播放或暂停 |
| **SELECT** | More · 更多选项 | More · 更多选项 |
| **X** | Subtitles · 字幕 | Favorite · 收藏 |
| **Y** | Audio tracks · 音轨 | Queue · 播放队列 |

**Library · 媒体库**<br>
D-pad / left stick to browse, **A** to open or play, **B** to go back. **L1 / R1** switch pages. **L2 / R2** switch music categories.<br>
十字键或左摇杆移动，**A** 打开或播放，**B** 返回。**L1 / R1** 切换主页面，**L2 / R2** 切换音乐分类。

**AYN Thor · Android 8.0+ · ARM64**<br>
Dual-screen detection currently targets AYN Thor, our primary test device. Other dual-screen handhelds are unverified.<br>
主要在 AYN Thor 上验证。当前双屏识别针对 Thor，其他双屏掌机尚未完整测试。

---

Based on / 基于 [mpvRx](https://github.com/Riteshp2001/mpvRx) · [mpvlibAndroid](https://github.com/Riteshp2001/mpvlibAndroid) · [mpv](https://mpv.io/) · [FFmpeg](https://ffmpeg.org/)

[Changelog / 更新记录](CHANGELOG.md) · [Privacy / 隐私](docs/PRIVACY.md) · [AGPL-3.0-or-later](LICENSE) · [Notices / 第三方声明](NOTICE.md) · [Component licenses / 组件许可](docs/licenses/THIRD-PARTY.md) · [Icon license / 图标许可](app/src/main/assets/media_format_logos/LICENSE.txt)
