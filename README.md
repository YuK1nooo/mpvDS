# mpvDS

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/brand/lockup-dark.svg">
  <source media="(prefers-color-scheme: light)" srcset="docs/brand/lockup-light.svg">
  <img src="docs/brand/lockup-light.svg" alt="mpvDS" width="360">
</picture>

[English](README.en.md)

> **当前状态（v0.2.17 源码阶段）**：本仓库当前仅准备公开**源代码**，**尚未发布正式 APK 或二进制安装包**。
> v0.2.17 的构建日志属于本地开发/验证记录，不代表存在可供下载的正式构建。下面提到的播放、投屏、
> 字幕、音频可视化等功能描述的是源码已实现的能力，而不是已发布的安装包承诺。

mpvDS 是面向 Android 手机、平板、电视和双屏掌机的媒体播放器。项目基于
[Riteshp2001/mpvRx](https://github.com/Riteshp2001/mpvRx) 的 mpvRx 代码与历史，并沿用其
实际构建依赖 [Riteshp2001/mpvlibAndroid](https://github.com/Riteshp2001/mpvlibAndroid) 的公开
v1.1.11.1 Release（与 `settings.gradle.kts`、`docs/licenses/mpvlibAndroid-1.1.11.1.md` 一致），
在原有播放内核和界面基础上继续开发，并修复播放器内部焦点、设置面板、双屏操控提示等问题。

## 功能概览（源码能力）

- **播放**：基于 libmpv / FFmpeg 的本地与网络媒体播放、硬解/软解切换、字幕、音轨、播放列表和
  进度记忆。
- **媒体库**：视频、音乐、文件夹浏览；播放列表、最近添加、播放历史；截帧图库与个人资料页。
- **双屏掌机**：上下屏独立界面、双屏提示栏、焦点记忆、手势/按键映射与手柄设置。
- **音频可视化**：Blob、Galaxy、Particle 等可视化样式与音频响应。
- **字幕与扩展**：在线字幕搜索、OpenSubtitles/字幕源、yt-dlp 运行时安装、AI 相关可选功能。

## 当前不提供的内容

- 不提供正式签名 APK、成品下载链接或自动更新服务。
- 不提供预编译的发布版二进制；`releases/` 目录不随本仓库公开。
- 不提供应用内"关于/捐赠/反馈"中指向旧项目身份或旧项目的下载入口。

## 文档

- [第三方组件与许可声明](NOTICE.md)
- [第三方许可映射与来源说明](docs/licenses/THIRD-PARTY.md)
- [本地构建说明](BUILDING.md)
- [隐私说明（源码阶段草案）](docs/PRIVACY.md)
- [变更记录](CHANGELOG.md)

## 构建

需要 JDK 17+、Android SDK（compileSdk 36）和 NDK 27+，构建使用项目自带的 Gradle Wrapper。
离线/受限网络环境可参考 [BUILDING.md](BUILDING.md) 中的国内镜像和本地依赖缓存说明。不要使用
未经核实的第三方二进制替换 `libmpv.so`、`libpython.so` 或 QuickJS 库。

## 归属与致敬

- 上游项目：[mpvRx](https://github.com/Riteshp2001/mpvRx)（AGPL-3.0-or-later）。
- 原生播放库：实际构建来源为
  [Riteshp2001/mpvlibAndroid](https://github.com/Riteshp2001/mpvlibAndroid) 的公开 v1.1.11.1 Release；
  mpv 与 FFmpeg 等原始上游的版本、源码与补丁记录见
  [docs/licenses/mpvlibAndroid-1.1.11.1.md](docs/licenses/mpvlibAndroid-1.1.11.1.md)。
- 播放内核：[mpv](https://mpv.io/) 与 [FFmpeg](https://ffmpeg.org/)。
- Python 运行时：CPython 3.13.12（PSF License），由 mpvlibAndroid 的构建配方提供。
- OpenSSL：3.5.5（Apache-2.0），内嵌于随源码提供的四个 `libpython.so`；许可与来源见
  [docs/licenses/OpenSSL-3.5.5.md](docs/licenses/OpenSSL-3.5.5.md)。
- 其余第三方组件与许可证文本见 [NOTICE.md](NOTICE.md) 和 [docs/licenses/THIRD-PARTY.md](docs/licenses/THIRD-PARTY.md)。

应用内"关于"等页面中仍可能保留指向上游仓库的链接，用于说明来源与致谢；本项目不代表上游项目
官方发布。

## 许可证

本项目源代码以 **GNU Affero General Public License v3.0 or later** 发布，全文见
[LICENSE](LICENSE)。`media_format_logos/` 下的原创图标适用该目录内单独的
[LICENSE.txt](app/src/main/assets/media_format_logos/LICENSE.txt)，不等同于 AGPL。
第三方组件保留各自许可证，详见 [NOTICE.md](NOTICE.md)。
