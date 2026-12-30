<div align="center">

# Melody Player

**封面是什么颜色，界面就是什么颜色。**

一个本地优先的 Android 音乐播放器，基于
[RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) 的设计语言重做，
主题色由当前歌曲封面实时提取 —— 换一首歌，整个界面跟着变。除按需开启的在线歌词与封面，以及手动或启动时自动触发的检查更新外，所有数据都留在本机。

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-1.4.1-FF6F00)
![Version](https://img.shields.io/badge/version-2.14.7-1f6feb)
[![Download](https://img.shields.io/github/v/release/Sanye223/Melody-Player?label=download&color=2ea043)](https://github.com/Sanye223/Melody-Player/releases/latest)
![Tests](https://img.shields.io/badge/tests-382-2ea043)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)


**简体中文** | [English](README.en.md) | [日本語](README.ja.md)

</div>

---

## 目录

- [它解决什么问题](#它解决什么问题)
- [功能](#功能)
- [两个核心链路](#两个核心链路)
- [快速开始](#快速开始)
- [项目结构](#项目结构)
- [技术栈](#技术栈)
- [权限](#权限)
- [已知限制](#已知限制)
- [来源与致谢](#来源与致谢)
- [许可证](#许可证)
- [文档](#文档)

---

## 它解决什么问题

安卓上的本地音乐播放器，大部分长这样：白底列表、固定主色、歌词要么没有要么不同步。
这个项目想做三件事：

1. **每首歌都有自己的颜色。** 用 `Palette` 从封面取 `vibrant` 色，驱动播放页的整屏渐变、播放键、
   进度条、迷你播放器和歌词高亮 —— 全部同色，换歌即换色。
2. **不用手动准备歌词和封面。** 手机里那些从各处下载来的 MP3，一半没有 ID3 标签、没有封面、
   没有歌词。播放器自己去 QQ 音乐、iTunes、LRCLIB 找，找到就缓存，下次不再联网。
3. **界面别抢戏。** 歌词左对齐、点击瞬亮 0.4 秒后淡出；当前行停在视口 **24%** 处不再动，
   换行时各行按距离错峰追上去，形成一道自上而下的波浪，远处的行渐淡并轻微虚化。
   所有缩放只改绘制矩阵，不参与布局，绝不跳行。
4. **一个手势就上下走。** 播放页向下滑收起、迷你播放器向上滑展开。迷你播放器**长在面板顶上**：
   整块面板一起位移（不缩放也不变形），它就跟着手指一路上移并淡出，而不是钉在底栏里不动。
   松手按距离和速度决定去留，播放不中断。收起后在迷你播放器上**左右滑动**还能直接切上一曲 / 下一曲：
   左滑时下一首的封面和歌名从右侧跟手滑入并居中，右滑时上一首从左侧滑入；松手过阈值就吸附切换，没过阈值回弹。

## 功能

| 分类 | 说明 |
| --- | --- |
| 本地扫描 | `MediaStore` 扫描全部音频（MP3 / FLAC / M4A / OGG / WAV / AIFF）；最短时长可调、可排除指定文件夹；支持按标题 / 添加时间 / 艺术家 / 专辑 / 时长 / 年份排序 |
| 浏览 | 歌曲列表（实时搜索、当前播放高亮）、专辑 / 艺术家 / 自建歌单及各自详情页；**歌曲、专辑、艺术家、歌单四页右上角为 RetroMusicPlayer 同款两级菜单**：网格大小 1~4、网格样式（6 种）、排序、设置；艺术家页可切换「显示专辑艺术家」；For you 首页右上角改为设置齿轮 |
| 播放 | 播放 / 暂停 / 上一曲 / 下一曲 / 进度拖动 / 随机 / 单曲循环 / 列表循环；迷你播放器左右滑动切歌（三页跟手轮播，左滑下一首从右侧滑入、右滑上一首从左侧滑入） |
| 歌曲操作 | 歌曲行与歌单曲目行统一「更多」菜单：下一首播放、加入队列、添加到歌单、收藏、歌曲详情弹窗、跳到专辑 / 艺术家、分享文件 / 分享文字、设为铃声、从设备删除 |
| 播放队列 | 播放页底部控制区最右为队列入口（原随机键位置），随机开关在队列面板标题栏；查看真实播放顺序、点选跳播、长按拖动或上下移重排、删除；歌曲行菜单支持「下一首播放 / 加入播放队列」；随机播放重排真实队列，一轮内不重复 |
| 歌单 | 自建歌单：新建 / 重命名 / 删除、添加 / 移出歌曲、上移下移；支持按歌单顺序连续播放；右上角菜单提供网格大小 1~4、排序、新建歌单、设置 |
| 后台 | `MediaSessionService` + ExoPlayer，通知栏与锁屏控制、音频焦点、拔耳机自动暂停、息屏继续放 |
| 睡眠定时 | 在设置或播放页选择 15 / 30 / 60 分钟后暂停，或播完当前歌曲自动暂停 |
| 歌词 | **手动导入 `.lrc`**（仅暂无歌词时显示导入入口）→ 同名 `.lrc` → 音频内嵌标签 → QQ 音乐 → LRCLIB，逐行波浪滚动、点击跳转、结果落盘缓存；支持歌词时间偏移 ±5 秒；已有歌词时隐藏本地导入图标，手动来源可移除 |
| 封面 | 内嵌封面优先，缺失时按 歌名 / 专辑 / 艺术家 联网检索，打分筛选、图片校验、负缓存 |
| 歌曲信息 | 歌手名下方一行小字：`FLAC • 24-bit • 1411 kb/s • 48 kHz`，可开关 |
| 播放页外观 | **18 套播放页主题、6 种封面样式、8 种封面切换动效**；封面轮播、雪花、模糊强度；**纯黑 AMOLED、Manrope 字体、自定义主色、壁纸取色、深色降饱和、全应用封面取色** |
| 界面 | 封面取色、浅色 / 深色 / 跟随系统、手机 `NavigationBar` / 平板 `NavigationRail` 自适应 |
| 桌面小组件 | **7 种样式**：全图封面 / 卡片 / 圆形封面 / 经典 / MD3 卡片 / 小尺寸 / 极简文字；显示当前歌曲并支持播放 / 上一曲 / 下一曲 |
| 多语言 | **简体中文、繁體中文、English、日本語、한국어、Español、Français、Deutsch**，加跟随系统；设置里切换即时生效，不用重开 App |
| 设置 | 按类型归类的二级菜单：**外观**（主题模式、动态取色、AMOLED、Manrope、壁纸取色、降饱和、封面取色、自定义主色、首页网格样式）、**播放页外观**（播放页主题、封面样式 / 动效、轮播、雪花、模糊、歌曲信息、睡眠定时）、**歌词设置**（在线歌词、字号 0.8~1.5×、行距 2~24dp、时间偏移、实时预览）、**媒体库**（在线封面、补全封面、重新扫描、最短时长、排除文件夹）、**语言**（首页入口，点击直接弹出语言选择）、**关于**；入口行带图标、当前值摘要与右箭头，全部 DataStore 持久化 |
| 关于与更新 | 独立关于页：应用图标与版本号（含 versionCode）、作者版权、GPL-3.0 开源许可、第三方致谢、**查看许可证**（应用内展示 GPL-3.0 全文）、GitHub 仓库 / 更新日志 / 问题反馈链接、隐私说明；**检查更新**（手动 + 启动时自动、24 小时最多一次、可关闭；有新版本时在关于页与设置入口提示并可前往下载页） |

> **2.14.0 新增**：页面网格样式独立设置、歌曲菜单补全、歌曲详情弹窗、18 套播放页主题 / 6 种封面样式 / 8 种切换动效 / 轮播 / 雪花 / 模糊、AMOLED / Manrope / 自定义配色、7 款桌面小组件、8 种语言。
> **2.14.1 / 2.14.2**：歌词页隐藏睡眠/收藏按钮与分页圆点；网格样式与歌曲列表排序从设置页移到各页右上角三点菜单，歌单页新增「卡片列表 / 双列网格」样式。
> **2.14.3**：彻底修复大幅上滑 / 甩动歌词后滚进末尾空白、歌词大片消失并在 2 秒后才回正的问题；去掉尾部大段空白，惯性滚动期间不再叠加逐行弹簧（避免错位重叠），原有的滑动渐淡与虚化效果保留。
> **2.14.4**：重做全屏歌词页的进度条跳转动效。点击底部进度条（包括连续多次快速点击）时，整页用带明显回弹的弹簧滚到目标行：约 0.8 秒冲到最远、最多过冲约 160px，约 1.3 秒回到目标附近再停稳，行距全程不变、不再挤压重叠；相邻行的正常换行仍保留自上而下的波浪弹簧。同时修正高亮行落点（之前停在屏幕中部偏下，现在回到歌词视口 24%）。歌曲后段（约 2:40 以后，列表已滚到底）通过整页视觉上抬补偿，高亮行也能继续滚到焦点位；底部仍只保留 56dp 最小留白，手动拖动时补偿自动清零，不会出现大片空白。
> **2.14.5**：歌曲 / 专辑 / 艺术家 / 歌单四页右上角改为 RetroMusicPlayer 同款两级菜单（带箭头的子菜单）：网格大小 1~4、网格样式、排序、设置；艺术家页增加「显示专辑艺术家」，歌单页可在菜单里新建歌单；For you 首页去掉三点菜单，右上角改为设置齿轮。播放队列手势重做：打开时停在约 8 行的初始高度；按住列表内容向上滑展开，向下滑时先收回并停在刚打开的高度（连续一口气下滑不会直接退出），在折叠高度停顿约 0.2 秒后再继续下滑才退出；折叠状态下直接下拉即可退出。修复播放页切到歌词页时封面 / 歌词整体下移（睡眠、收藏按钮与分页圆点改为同尺寸占位）；修复西班牙语、日语等底栏标签折成两行造成的图标文字错位（强制单行并按可用宽度自动缩字）。
> **2.14.6**：歌曲 / 专辑 / 艺术家 / 歌单右上角「网格大小」精简为 1~4 列四档（去掉 5~8 列），四个列表页共用同一套选项；旧版本已选的 5~8 自动夹回 4 列，默认排版不变（歌曲 / 歌单 1 列，专辑 / 艺术家 2 列）。For you 的「最多播放的专辑」「最近播放的专辑」恢复为默认的方形卡片样式（旧数据里若存过其它样式，升级时一次性重置，仍可在设置 → 网格样式里改回）。全部 18 套播放页主题的睡眠 / 收藏按钮与分页圆点现在都跟封面一起左右滑动：左滑去歌词页时随封面滑出，从歌词页右滑回封面时随封面滑入；歌词页仍不显示这些控件。播放队列手势重做：折叠态（约 8 行）直接下滑关闭；折叠态上滑跟手展开，一甩上滑展开后列表继续惯性滚动；展开态下滑先滚列表回顶部，到顶后同一次手势收回到折叠高度并停住（带弹性、不退出），再下滑一次才关闭。队列行去掉右侧上移 / 下移箭头，左侧手柄改为按住即可拖动排序并加宽，歌曲内容右移，拖动中的歌曲有对比色底色。
> **2.14.7**：设置页改为按类型归类的二级菜单（外观 / 播放页外观 / 歌词设置 / 媒体库 / 关于；语言入口留在首页，点击直接弹出语言选择），入口行带图标、当前值摘要与右箭头，各分类子页保留原有全部设置与弹窗；新增独立「关于」页（应用图标与版本号、作者版权、GPL-3.0 开源许可与第三方致谢、应用内许可证页展示 GPL-3.0 全文、GitHub 仓库 / 更新日志 / 问题反馈链接、隐私说明）；新增检查更新（手动检查 + 启动时自动检查，24 小时最多一次，可在关于页关闭自动检查；发现新版本时在设置入口与关于页提示并打开 Release 页，失败提示检查网络；GitHub API 被匿名限流时自动改走 Releases 跳转页取版本号）；新增文案同步 8 种语言。
> 本版**没有**加入“封面区任意位置左右滑切歌”和“全屏沉浸模式”。

## 两个核心链路

**歌词**：手动导入的 `.lrc` 优先级最高，其次同名 `.lrc`、音频自带的歌词标签，都没有才联网；全失败才显示"暂无歌词"。
标签里的歌词通常带时间轴，所以很多歌**完全不用联网就能滚动**。

```mermaid
flowchart LR
    A[开始播放] --> M{"手动导入 .lrc?"}
    M -->|有| MM[手动歌词<br/>来源「手动导入的歌词」]
    M -->|没有| B{同名 .lrc?}
    B -->|有| C[本地歌词<br/>显示来源「本地歌词文件」]
    B -->|没有| K{"音频内嵌歌词?"}
    K -->|有且带时间轴| L[内嵌歌词<br/>来源「内嵌歌词」<br/>离线、不联网]
    K -->|没有或只有纯文本| D{在线歌词开关}
    D -->|关闭| E[暂无歌词<br/>提示到设置里开启]
    D -->|开启| F[QQ 音乐搜索<br/>多个候选依次取词]
    F -->|命中| G[取词 + 解析 LRC]
    F -->|没搜到| H[LRCLIB 兜底]
    H -->|命中| G
    H -->|没搜到| E
    G --> I[写 cacheDir/lyrics/ 缓存]
    I --> J[逐行波浪滚动 + 焦点行分层]
    MM --> J
    C --> J
    L --> J
```

> 只拿到纯文本歌词时（没有时间轴）仍会显示，但不会滚动，来源标签上会注明「无时间轴」。
> QQ 音乐那一步会依次试多个候选，优先取带时间轴的那份 —— 搜索结果里常有同名翻唱顶在前面。
> 标题里的括号版本说明、`feat.` 等会先清洗成多个候选再搜索；QQ 音乐走联想搜索 + 单曲详情接口。

**封面**：任何一步命中就停，绝不为了"更好看"重复联网。

```mermaid
flowchart LR
    A[界面要显示封面] --> B{内存 LRU?}
    B -->|命中| Z[渲染]
    B -->|未命中| C{"内嵌图 / 磁盘缓存?"}
    C -->|命中| Z
    C -->|未命中| D{"开关开启<br/>且不在 7 天负缓存里?"}
    D -->|否| Y[音符占位图]
    D -->|是| E["QQ 音乐 → iTunes"]
    E -->|命中| F["图片校验<br/>HTTP 200 + image/* + 6KB~4MB + 魔数"]
    F --> G[落盘 + 进内存缓存]
    G --> Z
    E -->|未命中| H[记负缓存 7 天]
    H --> Y
```

两个链路的完整策略（匹配打分表、缓存目录、并发限制、降级话术）见
[`MelodyRetro/README.md`](MelodyRetro/README.md) 第 4、5 章。

## 快速开始

**环境要求**：JDK 17、Android SDK Platform 35、Build Tools 35.0.0。不需要装 Android Studio。

```bash
git clone https://github.com/Sanye223/Melody-Player.git
cd Melody-Player

# 一键装 JDK 17 + Android SDK 到项目内 .buildtools/（Windows）
powershell -ExecutionPolicy Bypass -File tools\setup-buildtools.ps1

# 构建
cd MelodyRetro
./gradlew.bat --no-daemon --console=plain assembleDebug
```

> 已有 Android Studio 的话跳过第 2 步，只需保证 `MelodyRetro/local.properties` 里的
> `sdk.dir` 指向你的 SDK（compileSdk 35 / build-tools 35.0.0）。

装到手机（首次启动需要授予「音乐和音频」权限）。也可以直接从
[Releases](https://github.com/Sanye223/Melody-Player/releases/latest) 下载 APK：

```bash
adb install -r MelodyRetro/dist/Melody-Player-2.14.7-release.apk
```

> Release 包用的是 **debug 签名**，目的是能直接装上体验。要正式分发请换成你自己的 keystore。
> 从 2.12 起包名为 `com.melody.player`，和旧版 `com.melody.retro` 是两个独立应用，旧版数据不会自动迁移。

跑测试（382 项，含真实联网冒烟测试，断网时自动跳过）：

```bash
./gradlew.bat testDebugUnitTest
```

## 项目结构

```
.
├── MelodyRetro/
│   ├── app/src/main/java/com/melody/player/     # 源码（包名 com.melody.player）
│   │   ├── data/          # MediaStore 扫描、封面、歌词、歌曲信息、DataStore
│   │   ├── playback/      # MediaSessionService + PlayerManager
│   │   └── ui/            # Compose 界面，theme/RetroColors.kt 是封面取色
│   ├── app/src/test/      # 382 项单元测试（含真实联网冒烟）
│   ├── tools/             # 真机验证脚本 + 测试音频
│   └── dist/              # 打好的 APK
├── tools/                 # 环境自举 + 分享包打包脚本
├── HANDOFF.md             # 给接手者 / AI 的说明书
└── backup/                # 上一版 2.3.0 归档（.gitignore，未推送）
```

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin 2.0.21 + Jetpack Compose（BOM 2024.10.01，Material 3 1.3.x） |
| 播放 | Media3 / ExoPlayer 1.4.1（`ExoPlayer` + `MediaSession` + `MediaSessionService`） |
| 导航 / 状态 | Navigation Compose + ViewModel + `StateFlow` |
| 持久化 | DataStore Preferences |
| 图片 | Coil（加载）+ Palette（取色） |
| 网络 | 原生 `HttpURLConnection`，无三方库 |
| 架构 | 单 Activity、MVVM，无后端无账号 |

## 权限

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO`（13+）/ `READ_EXTERNAL_STORAGE`（≤12） | 扫描本地音频 |
| `POST_NOTIFICATIONS`（13+） | 媒体播放通知 |
| `FOREGROUND_SERVICE(_MEDIA_PLAYBACK)` | 后台播放 |
| `WAKE_LOCK` | 息屏继续播放 |
| `WRITE_SETTINGS` | 仅「设为铃声」使用；需要先在系统页面允许「修改系统设置」 |
| `INTERNET` | 仅用于在线歌词、在线封面与检查更新（手动触发，或启动时每天最多一次自动检查，可在关于页关闭）；在线歌词与在线封面两个开关都关掉且未触发/开启检查更新时不发起任何网络请求 |

在线请求只发送歌曲的**标题 / 艺术家 / 专辑 / 时长**，检查更新只请求 GitHub 的 `releases/latest`；
不发送设备标识、账号或播放记录。音频、封面、播放列表全部留在本机。

## 已知限制

- 没有均衡器、标签编辑、倍速 / 音调、M3U 导入导出、跨设备备份、Android Auto、全屏沉浸；
  歌单与设置只保存在本机 DataStore。
- 桌面小组件的播放控制需要 App 的播放会话还活着；进程被杀后组件仍显示上次歌曲快照，但控制按钮只能尝试重新打开 App。
- 多语言覆盖界面文案与小组件文案；系统通知栏等由系统 / Media3 提供的内容随系统语言，不跟随 App 内语言。
- 在线歌词与封面依赖第三方公开接口（QQ 音乐 / iTunes / LRCLIB），**对方改动就失效**，
  接口细节与踩过的坑记录在 [`HANDOFF.md`](HANDOFF.md) 第 3、4 节。
- 音乐文件本身没有内嵌封面、文件名也不含歌名和艺术家时，猜不准就只能显示占位图。
- 只在个人真机上验证过，没有做多机型 / 多分辨率测试。

## 来源与致谢

本项目的**视觉语言与交互规范来自 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)**。
下面这些都是照它的实现对齐的：

| 照它实现的 | 出处（原项目文件） |
| --- | --- |
| 播放控制区顺序 `repeat → previous → playPause → next → queue`（随机开关移入队列面板），播放键为圆形 FAB | `fragment_adaptive_player_playback_controls.xml` |
| 进度条两侧各放一个时间标签，时间与滑杆同一行 | 同上 |
| 迷你播放器 56dp 高、40dp 封面、只显示一行歌名 | `fragment_mini_player.xml` |
| 歌曲信息 `FLAC • 24-bit • 1411 kb/s • 48 kHz` 单行居中小字 | `getSongInfo()` |
| 专辑 / 艺术家紧凑网格（10dp 圆角、10dp 间距） | 各 item 布局 |

**关于实现方式**：界面用 Kotlin + Jetpack Compose 重新实现 —— 原项目是 `compileSdk 36` +
KSP/Realm 的传统 View + XML 架构，代码无法直接复用，本仓库**没有包含它的 Java / View / XML 代码**，
对齐的是设计规范与布局参数。

感谢 RetroMusicPlayer 的作者与所有贡献者 —— 这套设计语言值得被单独做一次实现。

### 歌词动效

歌词页的焦点行滚动与层级参考了 **[Kifranei/Halcyon](https://github.com/Kifranei/Halcyon)**（Apache-2.0）：

| 本仓库文件 | 上游来源 |
| --- | --- |
| `ui/components/LyricFocusMotion.kt` | `ui/player/ReferenceLyricMotion.kt` |
| `ui/screens/NowPlayingScreen.kt` 的 `LyricsContent` | `ui/player/AppleMusicLyricsView.kt` + `AppleMusicLyricLine.kt` |

移植的是**算法与数值**：闭式弹簧参数、`CubicBezier(.4, .1, 0, 1)` 曲线、45ms→450ms 的过渡时长、
按行距 30ms 错峰、「布局瞬移 + 逐行弹簧」的滚动模型，以及 1.0 / 0.98 的缩放与
0.24→0.13 的透明度层级。差异在于：本项目没有逐字时间轴，所以不做逐字抬起与卡拉 OK 填充，
焦点行的高亮色沿用封面取色的主题色而不是单一正文色。

Halcyon 以 Apache License 2.0 发布，其署名与许可声明按该许可证要求保留在源文件头部。

## 许可证

本项目**以 [GPL-3.0](LICENSE) 开源**，与 RetroMusicPlayer 保持一致。

```
Copyright (C) 2026 Sanye223

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

这意味着你可以自由地使用、修改、再分发，包括商用；但**分发衍生作品时必须同样以 GPL-3.0 开源**，
并保留版权声明。完整条款见 [`LICENSE`](LICENSE)。

上游项目 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) 同样以 GPL-3.0 发布。

## 文档

| 文件 | 内容 |
| --- | --- |
| [`MelodyRetro/README.md`](MelodyRetro/README.md) | 完整技术文档：设计语言与取色实现、歌词容错矩阵、封面打分表、缓存与 LRU、工程结构 |
| [`HANDOFF.md`](HANDOFF.md) | 交接说明：三步上手、代码地图、外部接口的四个坑、7 条改动不变式、待验证项 |


---

<div align="center">

<sub><code>com.melody.player</code> · versionCode 47 · 2.14.7</sub>

</div>
