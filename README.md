<div align="center">

# Z Player

**一个只保留每天真会用到的功能的 Android 本地视频播放器**
A no-nonsense local video player for Android — file list → fullscreen playback → gestures → subtitles → resume.

[简体中文](#简体中文) · [English](#english)

[![Download APK](https://img.shields.io/badge/Download-ZPlayer--v1.0.0.apk-2ea44f?logo=android&logoColor=white)](https://github.com/lummezzz/ZPlayer/releases/latest)

![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?logo=kotlin&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-ExoPlayer%201.4.1-4285F4)
![Compose](https://img.shields.io/badge/Compose-Material%203-4285F4)
![License](https://img.shields.io/badge/License-MIT-blue)

</div>

---

## 简体中文

### 这是什么

自用的 **Android 本地视频播放器**。目标不是「再做一个 VLC」，而是把每天真的会用到的那条链路做扎实：
打开本地视频 → 全屏播放 → 手势控制 → 字幕 → 断点续播。

深色界面、只有一个主题红（`#FF4D6D`），没有账号、没有广告、没有网络串流、不上传任何数据。
界面支持**中文 / 英文**即时切换，下面两套截图分别是两种语言下的真实界面。

### 下载安装

最新版本：**[ZPlayer-v1.0.0.apk](https://github.com/lummezzz/ZPlayer/releases/download/v1.0.0/ZPlayer-v1.0.0.apk)**（约 3.7 MB）

- 全部版本见 [Releases](https://github.com/lummezzz/ZPlayer/releases)；顶部绿色徽章总是指向最新版。
- 手机上下载 APK → 系统提示时允许「安装未知来源应用」→ 安装。需要 **Android 8.0（API 26）及以上**。
- 首次进入播放页会申请存储权限；不给也能播，只是同目录外挂字幕需要手动「从文件加载」。

> APK SHA-256：`d9705f81b4a7c2960503ca5b7c437cc93290fbfe2f7be86b52e1b16b1c9125d1`
> 用 `sha256sum ZPlayer-v1.0.0.apk`（Windows：`certutil -hashfile ZPlayer-v1.0.0.apk SHA256`）核对。

### 界面一览 · 中文

<table>
  <tr>
    <td align="center"><b>主界面</b><br><img src="docs/screenshots/zh-home.png" width="220" alt="中文主界面"></td>
    <td align="center"><b>设置抽屉</b><br><img src="docs/screenshots/zh-settings.png" width="220" alt="中文设置项"></td>
    <td align="center"><b>竖屏播放</b><br><img src="docs/screenshots/zh-player-portrait.png" width="220" alt="中文竖屏播放"></td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/zh-player-landscape.jpg" width="660" alt="中文横屏播放"><br>
  <b>横屏播放</b> — 进度条、双语字幕、播放/字幕/音轨/画面大小/选集按钮行
</p>

主页把「继续观看」放在最上面，下面是按剧名归堆的剧集网格；
设置抽屉从右侧滑出，含搜索范围、刷新、观看历史、内存清理、语言、关于。
播放页在横屏铺满画面、竖屏保持完整比例，控制层可以一键隐去。

### 功能

**媒体库与首页**
- 扫描本地视频，标题栏与搜索框固定在顶部；**列表 / 分类** 两种视图一键切换并记住选择。
- 片名解析认得 `S01E03`、`第 3 集`、`EP03`、`Season 2`、`第一季`，并砍掉
  `2160p` / `WEB-DL` / `H.265` 等发布标记；分类视图按剧名归堆，集号每排 6 格，
  自动选中**上次看到的那一季**。规则有单元测试兜底（`EpisodeIndexTest`）。
- 「继续观看」带退出那一刻的画面缩略图与细进度条；看完一集仍留着当下一集入口，
  同一部剧不会占好几行。观看历史按剧聚合，一部剧只占一行。
- 搜索范围可用 SAF 限定到某个目录，一键恢复全库；「内存清理」先列出可释放空间，
  清进度与缓存但**保留观看历史**。

**播放控制**
- Media3 ExoPlayer 1.4.1，H.264 / HEVC 硬解、4K / HDR、MKV 内嵌轨道；倍速 0.5x–3.0x。
- 手势：横滑快进、单击显隐控制层、双击左 / 中 / 右 = −5s / 播放暂停 / +5s、
  单指长按 3 倍速、左半屏调亮度右半屏调音量；屏幕四边留出系统手势安全区。
- 拖动进度条有**画面小窗预览**（每 30 秒预取一帧并缓存）；右侧时长可在
  「总时长 ↔ 剩余时长」之间切换。
- 「画面大小」在**适应 / 铺满**之间等比切换，绝不拉伸；横屏默认铺满、竖屏默认适应，
  旋转时自动跟随。选集按剧名匹配并按季分组。

**字幕**
- 内嵌轨道 + 外挂 SRT / ASS / SSA / VTT，自动探测 GBK / GB18030 并转 UTF-8，
  同目录字幕（含 `Subs/`、`字幕/`）按片名相似度自动匹配。
- 主 / 副**双语字幕同显**；换副字幕不重建 MediaItem，不打断声音。
- 自绘字幕层：字号 10%–150%、位置、描边、底衬、颜色都可调，横竖屏位置各存一份；
  支持 ASS 的 `\an` `\pos` `\move` `\fad` `\fade` `\alpha` 特效。
- 字幕时间偏移按片记忆，±0.1s 微调即时生效；每部片独立保存字幕 / 音轨 / 倍速 / 样式，
  改完立刻落盘。

**续播与追剧**
- 断点续播：<5 秒不记，播放中每 5 秒备份一次，≥95% 时浮出「从头播放」。
- **片头 / 片尾自动识别**（抽帧算亮度），进度条上打点，适时出现「跳过片头」「下一集」；
  播完不循环、不自动跳下一集、不弹错误提示。

**后台与其他**
- `MediaSessionService` 后台播放：通知栏 / 锁屏 / 蓝牙耳机 / 手表都能暂停继续，
  点通知回到播放页不丢位置；顶栏耳机图标一键开关。
- 画中画（系统 RemoteAction 播放/暂停）、媒体诊断（编码 / HDR / 解码器 / 音频直通）、
  沉浸式全屏 + 屏幕常亮。
- **中文 / 英文即时切换**，不重启、不黑屏；单测覆盖片名解析、i18n、续播判定与帧序。

**明确不做**：网络串流（SMB / WebDAV / DLNA）、投屏、封面刮削、音频均衡器、
视频滤镜、剪辑转码、Android Auto / TV 适配。

### 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 | Kotlin 2.0.20，JVM 17 |
| UI | Jetpack Compose + Material 3（字幕层、进度条、手势层均为自绘） |
| 播放内核 | Media3 ExoPlayer 1.4.1（exoplayer / ui / common / session） |
| 存储 | 手写 SQLite（进度、播放状态、字幕、观看历史、缩略图索引）+ SharedPreferences |
| 最低 / 目标 SDK | 26（Android 8.0）/ 34 |
| 构建 | AGP 8.5.2 + Gradle 8.7（含 Wrapper），Release 开启 R8 代码压缩与资源缩减 |
| 测试 | JUnit 4 单元测试（`./gradlew testDebugUnitTest`） |

### 项目结构

```
AllPlayer/
├── app/src/main/
│   ├── java/com/allplayer/
│   │   ├── MainActivity.kt            单 Activity
│   │   ├── data/                      媒体库查询、剧名解析、SQLite 各 Store、帧缓存
│   │   ├── player/                    ExoPlayer 单例、后台服务、片头片尾识别、诊断
│   │   ├── subtitle/                  字幕加载 / 时间轴自解析 / 同目录匹配 / ASS 行解析
│   │   └── ui/
│   │       ├── home/                  首页（列表 / 分类 / 继续观看 / 设置抽屉）
│   │       ├── player/                播放页（控制层、卡片面板、手势、预览、字幕层）
│   │       ├── i18n/                  中文原文当 key + 英文对照表
│   │       └── theme/
│   ├── res/                           各密度图标、主题、字符串
│   └── AndroidManifest.xml
├── app/src/test/                      片名解析、i18n、续播、帧序等单元测试
├── docs/screenshots/                  README 用截图（中英各四张）
├── docs/DEV_NOTES.md                  完整中文开发笔记（实现细节与踩坑）
├── Screenshots/                       原始高清截图
├── icon.png                           图标源图
└── build.gradle.kts / settings.gradle.kts
```

### 构建

需要 **JDK 17+**、**Android SDK Platform 34**。

```bash
# 1. 指定本机 SDK 路径（该文件已被 .gitignore 忽略）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2. Debug 包
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 3. 单元测试
./gradlew testDebugUnitTest

# 4. Release 包（需自行配置签名，见「签名与发布」）
./gradlew assembleRelease
```

Windows 上用 `gradlew.bat` 替代 `./gradlew`；也可以直接用 Android Studio
`File > Open` 打开项目根目录。国内网络可在 `settings.gradle.kts` 里保留阿里云镜像（默认已配）。

### 权限

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_VIDEO`（13+）/ `READ_EXTERNAL_STORAGE`（≤12） | 读媒体库里的视频 |
| `MANAGE_EXTERNAL_STORAGE` | 读**同目录外挂字幕**。`.srt/.ass` 不是媒体文件，分区存储下媒体权限读不到 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `WAKE_LOCK` | 后台播放时不让 CPU 睡下去 |
| `POST_NOTIFICATIONS` | Android 13+ 显示媒体通知 |
| `ACCESS_NETWORK_STATE` | Media3 库声明的依赖权限，App 自身不联网 |

Manifest 里**没有 `INTERNET` 权限**：不联网、不串流、不上传任何数据。
`MANAGE_EXTERNAL_STORAGE` 属于「所有文件访问」，本应用是自用侧载 App，不针对应用商店上架。

### 签名与发布

`ZPlayer-v1.0.0.apk` 的实际信息（`aapt2` / `apksigner` 读出）：

| 项目 | 值 |
| --- | --- |
| 包名 | `com.allplayer` |
| versionCode / versionName | `1` / `1.0.0` |
| 最低 / 目标 SDK | 26 / 34 |
| APK 大小 | 3,843,010 字节（约 3.7 MB） |
| 签名方案 | APK Signature Scheme **v2** |
| 签名证书 | `CN=Jiakai Zhang`，RSA 2048 |
| 证书 SHA-256 | `19:80:5D:70:C7:D0:38:E3:6F:A0:17:83:1F:EE:23:E8:89:C3:D2:9A:A5:54:9C:EA:81:B6:D4:CC:F0:33:90:B8` |
| APK SHA-256 | `d9705f81b4a7c2960503ca5b7c437cc93290fbfe2f7be86b52e1b16b1c9125d1` |

- **升级必须用同一把 keystore**，换了密钥 Android 会拒绝覆盖安装，只能先卸载。
- 仓库**不含任何签名密钥**；`*.jks` / `*.keystore` / `key.properties` 均已被忽略。
- 源码里**没有配置 `signingConfigs`**——这个包是用 Android Studio 的
  *Generate Signed App Bundle / APK* 向导签的。直接跑 `./gradlew assembleRelease`
  只会得到未签名的 `app-release-unsigned.apk`，想命令行出签名包需要先补签名配置。

更完整的实现细节、取舍和踩坑记录见 **[docs/DEV_NOTES.md](docs/DEV_NOTES.md)**。

### 许可

[MIT](LICENSE) © 2026 Zhang Jiakai

---

## English

### What is this

A personal **local video player for Android**. The goal isn't "another VLC" — it's to make the
one path you actually use every day solid: open a local file → fullscreen playback → gestures →
subtitles → resume where you left off.

Dark UI, a single accent red (`#FF4D6D`), no accounts, no ads, no streaming, and nothing uploaded.
The UI switches between **Chinese and English** instantly; both sets of real screenshots are below.

### Download & install

Latest build: **[ZPlayer-v1.0.0.apk](https://github.com/lummezzz/ZPlayer/releases/download/v1.0.0/ZPlayer-v1.0.0.apk)** (~3.7 MB)

- All versions are on [Releases](https://github.com/lummezzz/ZPlayer/releases); the green badge at
  the top always points to the latest one.
- Download the APK on your phone, allow "install unknown apps" when prompted, then open it.
  Requires **Android 8.0 (API 26)** or newer.
- On first playback the app asks for storage access. Playback works without it; only same-folder
  external subtitles then need "Load subtitle from file".

> APK SHA-256: `d9705f81b4a7c2960503ca5b7c437cc93290fbfe2f7be86b52e1b16b1c9125d1`
> Verify with `sha256sum ZPlayer-v1.0.0.apk`
> (Windows: `certutil -hashfile ZPlayer-v1.0.0.apk SHA256`).

### Screenshots · English

<table>
  <tr>
    <td align="center"><b>Home</b><br><img src="docs/screenshots/en-home.png" width="220" alt="English home screen"></td>
    <td align="center"><b>Settings</b><br><img src="docs/screenshots/en-settings.png" width="220" alt="English settings drawer"></td>
    <td align="center"><b>Portrait player</b><br><img src="docs/screenshots/en-player-portrait.png" width="220" alt="English portrait player"></td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/en-player-landscape.jpg" width="660" alt="English landscape player"><br>
  <b>Landscape player</b> — seek bar, bilingual subtitles, and the playback / subtitle / audio / resize / episode row
</p>

The home screen puts "Continue watching" first, followed by episodes grouped by series title.
The settings drawer slides in from the right with search range, refresh, watch history, clean up,
language, and about. Landscape fills the screen; portrait keeps the whole frame visible.

### Features

**Library & home**
- Scans local videos with a pinned title bar and search box; **list / grid** views switch in one tap
  and the choice is remembered.
- Filename parsing understands `S01E03`, `EP03`, `Season 2`, `第一季`, strips release tags
  (`2160p`, `WEB-DL`, `H.265`), groups episodes by series, shows 6 per row, and defaults to
  **the last season you watched**. Covered by unit tests (`EpisodeIndexTest`).
- "Continue watching" shows the frame captured when you left, plus a thin progress bar. Finished
  episodes stay as an entry point to the next one, without a series taking several rows.
  Watch history is aggregated per series.
- Search scope can be limited to a folder via SAF and restored to the whole library in one tap.
  "Clean up" reports how much space is recoverable, clears progress and caches but
  **keeps watch history**.

**Playback**
- Media3 ExoPlayer 1.4.1 — hardware H.264/HEVC, 4K/HDR, embedded MKV tracks; 0.5x–3.0x speed.
- Gestures: horizontal swipe to seek, single tap to toggle controls, double tap left / centre /
  right for −5s / play-pause / +5s, press-and-hold for 3x speed, left half for brightness and right
  half for volume. A safe inset keeps system edge gestures from hijacking these.
- **Frame preview while scrubbing** (one frame prefetched every 30 seconds); tap the duration to
  switch between total and remaining time.
- **Resize** toggles between fit and zoom, always keeping the aspect ratio (never stretched);
  landscape defaults to zoom, portrait to fit, and rotation switches automatically.
- Episode picker matches by series key and groups by season.

**Subtitles**
- Embedded tracks plus external SRT / ASS / SSA / VTT, with GBK / GB18030 detection and UTF-8
  conversion; same-folder subtitles (including `Subs/`, `Subtitles/`) are auto-matched by title.
- **Dual subtitles**: a secondary track renders above the primary one, and switching it doesn't
  rebuild the MediaItem — audio never stutters.
- Custom-drawn subtitle layer: size 10%–150%, position, outline, background and colour are all
  adjustable, with separate positions stored for landscape and portrait; supports ASS tags
  `\an`, `\pos`, `\move`, `\fad`, `\fade`, `\alpha`.
- Per-title time offset with ±0.1s steps applied instantly. Each video remembers its own subtitles,
  audio track, speed and subtitle style, written to disk immediately.

**Resume & binge-watching**
- Resume: ignore positions under 5s, back up every 5 seconds during playback, and offer
  "Play from start" at ≥95%.
- **Intro / outro detection** by sampling frame brightness, with markers on the seek bar and
  "Skip intro" / "Next episode" buttons. Playback ends quietly — no loop, no auto-advance, no error toast.

**Background & extras**
- `MediaSessionService` background playback with notification / lock screen / Bluetooth / wearable
  controls; tapping the notification returns to the player without losing position. A headphone
  icon in the top bar toggles it.
- Picture-in-picture (system RemoteAction play/pause), media diagnostics (codec, HDR, decoder,
  audio passthrough), immersive fullscreen and screen-on.
- **Instant Chinese / English switching** — no restart, no black frame. Unit tests cover filename
  parsing, i18n, resume logic and frame ordering.

**Deliberately out of scope**: network streaming (SMB / WebDAV / DLNA), casting, artwork scraping,
audio EQ, video filters, editing/transcoding, Android Auto / TV.

### Tech stack

| Layer | Choice |
| --- | --- |
| Language | Kotlin 2.0.20, JVM 17 |
| UI | Jetpack Compose + Material 3 (subtitles, seek bar and gesture layer are custom-drawn) |
| Playback | Media3 ExoPlayer 1.4.1 (exoplayer / ui / common / session) |
| Storage | Hand-written SQLite (progress, playback state, subtitles, history, thumbnails) + SharedPreferences |
| Min / target SDK | 26 (Android 8.0) / 34 |
| Build | AGP 8.5.2 + Gradle 8.7 (wrapper included); release enables R8 minify + resource shrinking |
| Tests | JUnit 4 (`./gradlew testDebugUnitTest`) |

### Project layout

```
AllPlayer/
├── app/src/main/
│   ├── java/com/allplayer/
│   │   ├── MainActivity.kt            single activity
│   │   ├── data/                      media queries, title parsing, SQLite stores, frame cache
│   │   ├── player/                    ExoPlayer holder, background service, intro/outro probe, diagnostics
│   │   ├── subtitle/                  loading, timeline parsing, folder matching, ASS line parsing
│   │   └── ui/
│   │       ├── home/                  home screen (list / grid / continue watching / settings drawer)
│   │       ├── player/                player screen (controls, panels, gestures, preview, subtitles)
│   │       ├── i18n/                  Chinese text as key + English string table
│   │       └── theme/
│   ├── res/                           launcher icons, theme, strings
│   └── AndroidManifest.xml
├── app/src/test/                      unit tests (title parsing, i18n, resume, frame order)
├── docs/screenshots/                  README screenshots (four per language)
├── docs/DEV_NOTES.md                  full Chinese development notes
├── Screenshots/                       original full-resolution screenshots
├── icon.png                           launcher icon source
└── build.gradle.kts / settings.gradle.kts
```

### Building

Requires **JDK 17+** and **Android SDK Platform 34**.

```bash
# 1. Point Gradle at your SDK (this file is git-ignored)
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2. Debug build
./gradlew assembleDebug
# output: app/build/outputs/apk/debug/app-debug.apk

# 3. Unit tests
./gradlew testDebugUnitTest

# 4. Release build (needs your own signing config, see below)
./gradlew assembleRelease
```

On Windows use `gradlew.bat` instead of `./gradlew`, or open the project root in Android Studio.
Aliyun Maven mirrors are configured in `settings.gradle.kts` for users on restricted networks.

### Permissions

| Permission | Why |
| --- | --- |
| `READ_MEDIA_VIDEO` (13+) / `READ_EXTERNAL_STORAGE` (≤12) | Read videos from the media store |
| `MANAGE_EXTERNAL_STORAGE` | Read **same-folder external subtitles** — `.srt/.ass` aren't media files and aren't reachable through media permissions under scoped storage |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `WAKE_LOCK` | Keep the CPU awake during background playback |
| `POST_NOTIFICATIONS` | Show the media notification on Android 13+ |
| `ACCESS_NETWORK_STATE` | Declared by the Media3 library; the app itself never goes online |

There is **no `INTERNET` permission** in the manifest: no network, no streaming, no telemetry.
`MANAGE_EXTERNAL_STORAGE` ("All files access") is acceptable here because this is a sideloaded
personal app; it is not intended for Play Store distribution.

### Signing & release

Actual metadata of `ZPlayer-v1.0.0.apk` (read via `aapt2` / `apksigner`):

| Item | Value |
| --- | --- |
| Package | `com.allplayer` |
| versionCode / versionName | `1` / `1.0.0` |
| Min / target SDK | 26 / 34 |
| APK size | 3,843,010 bytes (~3.7 MB) |
| Signing scheme | APK Signature Scheme **v2** |
| Signing certificate | `CN=Jiakai Zhang`, RSA 2048 |
| Certificate SHA-256 | `19:80:5D:70:C7:D0:38:E3:6F:A0:17:83:1F:EE:23:E8:89:C3:D2:9A:A5:54:9C:EA:81:B6:D4:CC:F0:33:90:B8` |
| APK SHA-256 | `d9705f81b4a7c2960503ca5b7c437cc93290fbfe2f7be86b52e1b16b1c9125d1` |

- **Updates must use the same keystore** — Android refuses to install an APK signed with a
  different key, and the only workaround is uninstalling the old version.
- The repository contains **no signing keys**; `*.jks`, `*.keystore` and `key.properties` are ignored.
- There is **no `signingConfigs` block** in the source — this APK was signed through Android
  Studio's *Generate Signed App Bundle / APK* wizard. Running `./gradlew assembleRelease` as-is
  produces `app-release-unsigned.apk`; add a signing config first if you want signed CLI builds.

For the full implementation notes, trade-offs and pitfalls, see **[docs/DEV_NOTES.md](docs/DEV_NOTES.md)**.

### License

[MIT](LICENSE) © 2026 Zhang Jiakai
