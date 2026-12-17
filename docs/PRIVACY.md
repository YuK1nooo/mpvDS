# mpvDS 隐私说明（源码阶段草案）

[English below](#mpvds-privacy-notes-source-stage-draft)

生效/更新日期：2026-12-18　适用版本：v0.2.17 源码树

> 本文件是源码阶段的公开说明草案，会随代码变化更新。当前**没有正式发布的 APK**，也没有由
> mpvDS 项目运营的账户系统、分析平台、广告 SDK 或后端服务器。

## 1. 我们如何对待数据

- mpvDS 是一款本地优先的媒体播放器。播放进度、媒体库、播放列表、设置、主题、键位、截帧和
  历史记录保存在你的设备上；卸载应用或清除应用数据会删除这些本地数据。
- 应用不包含由项目方运营的崩溃上报、遥测、设备标识上传或广告服务。崩溃日志、日志文件只写入
  本机；只有你在应用内主动点击"分享/导出"时，才会通过 Android 系统分享面板交给你自己选择的
  其他应用。
- 应用不要求注册账号。你可以在不联网的情况下播放本地文件和浏览本地媒体库（部分在线功能除外）。

## 2. 何时会联网，数据发往哪里

只有你使用对应功能或配置相应服务时才会发生网络请求：

| 功能 | 目的 | 接收方 / 示例 |
| --- | --- | --- |
| 网络播放、在线媒体库、Jellyfin/Emby 等用户配置的服务器 | 拉取媒体、封面、元数据和播放列表 | 你选择的媒体服务器或站点；项目方不代理、不收集 |
| 元数据、海报、演员信息 | 匹配媒体信息 | TMDB 图片、Apple Music、Spotify、Tidal 等公开接口（依功能而定） |
| 歌词 | 搜索和获取歌词 | LRCLIB、酷狗、LyricsPlus、BetterLyrics 等歌词提供方 |
| 在线字幕 | 搜索和下载字幕 | 你在设置中启用的字幕源 (OpenSubtitles 等) |
| 均衡器耳机配置 | 下载 AutoEq 参数 | jsDelivr (`cdn.jsdelivr.net`) 上的 AutoEq 数据 |
| GitHub 贡献者/名人堂 | 读取公开仓库的贡献者、Issue 信息 | GitHub API (`api.github.com`)；当前仍指向上游仓库 |
| AI 相关可选功能 | 翻译/问答等 | 你配置的 OpenAI、OpenRouter、Groq 等端点；API Key 保存在本机，不会发送给项目方 |
| yt-dlp 运行时安装 | 下载 yt-dlp/msgpack 运行时 | GitHub Releases / PyPI（以安装脚本为准） |
| 崩溃/日志手动分享 | 你在系统分享面板中选择目标后发送 | 由你选择的接收应用决定 |

上述请求会包含完成功能所必需的信息，例如：目标 URL、搜索关键词（歌词、字幕、元数据查询）、
设备/应用标识字符串（例如 User-Agent `mpvDS/<版本> (Android <版本>; <厂商> <型号>)`）、你配置
的服务器凭据或 API Key（仅发往对应服务）。第三方服务如何记录和使用这些请求受其各自的隐私政策
约束，项目方无法控制。请只连接你信任的媒体源和 AI 服务。

## 3. 权限及用途

以下权限在 Manifest 中声明，均用于对应功能；你可以通过系统设置拒绝或撤销运行时权限。

- **网络与 Wi-Fi 状态**（`INTERNET`、`ACCESS_NETWORK_STATE`、`CHANGE_WIFI_MULTICAST_STATE`）：网络播放、在线元数据/歌词/字幕、局域网投屏发现。
- **媒体与存储**（`READ_MEDIA_VIDEO`、`READ_MEDIA_AUDIO`、旧版存储读取、`MANAGE_EXTERNAL_STORAGE`、旧版写入）：扫描和播放本地媒体、保存截图/截帧/导出片段（"所有文件访问"用于自定义文件夹与本地媒体库）。
- **音频**（`MODIFY_AUDIO_SETTINGS`、`RECORD_AUDIO`）：音频效果设置；音频可视化/均衡器所需的本地音频采集（仅在你启用相关功能时）。
- **前台服务**（`FOREGROUND_SERVICE`、媒体播放/数据同步/特殊用途子类型）：后台播放、下载与同步。
- **唤醒与通知**（`WAKE_LOCK`、`POST_NOTIFICATIONS`）：保持播放/同步、媒体控制通知。
- **悬浮窗**（`SYSTEM_ALERT_WINDOW`）：你启用的悬浮/小窗播放或系统覆盖功能。
- **生物识别**（`USE_BIOMETRIC`）：可选的本地应用锁。
- **应用内安装**（`UPDATE_PACKAGES_WITHOUT_USER_ACTION`、侧载变体的 `REQUEST_INSTALL_PACKAGES`）：上游更新安装在当前构建中默认关闭（`ENABLE_UPDATE_FEATURE=false`）；这些声明目前仍保留，未使用的更新代码待后续清理。

## 4. 数据保留与删除

- 本地数据保留在你的设备上，直到你在应用内清除、卸载应用或清除应用数据。截帧图库/导出文件位于
  你选择的本地目录，删除文件或清空图库即可移除。
- 项目方不持有你的个人数据，因此无法代为导出或删除第三方服务已接收的数据；如需删除，请按相应
  服务提供方的流程操作。

## 5. 安全与变更

- 请不要把 API Key、服务器密码或日志提交到公开 Issue；分享日志前请自行检查其中的路径、标题、
  URL 和服务器地址。
- 本说明更新时会随源码提交记录变更；功能或联网行为改变时应同步修订本文件，再随正式版本公开。

## 6. 联系

当前可通过本仓库的公开 Issue 页面反馈隐私问题：<https://github.com/YuK1nooo/mpvDS/issues>。
本文件不虚构邮箱或公司地址。

---

## mpvDS privacy notes (source-stage draft)

Effective/updated: 2026-12-18 — applies to the v0.2.17 source tree.

> This is a public draft for the source-only stage. **No official APK is published yet**, and
> the mpvDS project operates no account system, analytics platform, ad SDK or backend server.

### Data handling

- mpvDS is a local-first media player. Playback position, library, playlists, settings, theme,
  key bindings, frame captures and history stay on your device and are removed by clearing app
  data or uninstalling.
- The app contains no project-operated crash reporting, telemetry, device-ID upload or
  advertising. Crash logs and log files are written locally; they leave the app only when you
  explicitly use the system share sheet to send them to an app of your choice.
- No account is required. Local files and the local library work offline (some online features
  need the network).

### Network requests

Requests happen only when you use the relevant feature or configure a service: streaming and
user-configured media servers (Jellyfin/Emby etc.); metadata/artwork services (TMDB images,
Apple Music, Spotify, Tidal, depending on the feature); lyrics providers (LRCLIB, Kugou,
LyricsPlus, BetterLyrics and others); subtitle sources you enable; AutoEq data via
`cdn.jsdelivr.net`; GitHub API for contributors/Hall of Fame (currently the upstream repo);
endpoints you configure for optional AI features (OpenAI, OpenRouter, Groq etc., with keys kept
locally); runtime yt-dlp/msgpack downloads from sources used by the setup script; and any share
destination you pick for logs.

Requests carry only what the feature needs (URLs, search terms, app/device User-Agent such as
`mpvDS/<version> (Android <release>; <manufacturer> <model>)`, and credentials or API keys sent
only to the service you configured). Third-party services handle those requests under their own
privacy policies; use only sources and AI services you trust.

### Permissions

Declared permissions: network/Wi-Fi (`INTERNET`, `ACCESS_NETWORK_STATE`,
`CHANGE_WIFI_MULTICAST_STATE`); media/storage (`READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, legacy
storage read/write, `MANAGE_EXTERNAL_STORAGE`); audio (`MODIFY_AUDIO_SETTINGS`, `RECORD_AUDIO` for
audio effects/visualizer capture when enabled); foreground services (media playback, data sync,
special use); `WAKE_LOCK`, `POST_NOTIFICATIONS`; `SYSTEM_ALERT_WINDOW` for floating playback;
`USE_BIOMETRIC` for optional local app lock; and app-install permissions
(`UPDATE_PACKAGES_WITHOUT_USER_ACTION`, plus `REQUEST_INSTALL_PACKAGES` in the sideload variant) —
the upstream update installer is disabled in this build (`ENABLE_UPDATE_FEATURE=false`), and the
unused declarations/code are scheduled for later cleanup.

### Retention, security, changes

Local data remains until you clear it, clear app data or uninstall. Frame captures/exports live
in directories you choose. The project holds no personal data and cannot delete data held by
third-party services. Do not post API keys, passwords or logs publicly without reviewing them
for paths, titles, URLs and server addresses. This notice will be revised with behavior changes
and included in source commits.

### Contact

Use this repository's public issue tracker: <https://github.com/YuK1nooo/mpvDS/issues>
(no email or company address is invented here).
