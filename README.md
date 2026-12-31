<div align="center">

# Melody Player

**封面是什么颜色，界面就是什么颜色。**

一款本地优先的 Android 音乐播放器：你只管把喜欢的歌留在手机里，封面、歌词和界面都交给你眼前这台播放器。

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-2.18.0-1f6feb)
[![Download](https://img.shields.io/github/v/release/Sanye223/Melody-Player?label=download&color=2ea043)](https://github.com/Sanye223/Melody-Player/releases/latest)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

**简体中文** | [English](README.en.md) | [日本語](README.ja.md)

</div>

---

<p align="center">
  <img src="docs/screenshots/home.jpg" width="18%" alt="For you 首页" />
  <img src="docs/screenshots/now-playing.jpg" width="18%" alt="播放页：封面取色" />
  <img src="docs/screenshots/lyrics.jpg" width="18%" alt="逐字歌词" />
  <img src="docs/screenshots/queue.jpg" width="18%" alt="播放队列" />
  <br />
  <sub>For you 首页 · 播放页 · 逐字歌词 · 播放队列</sub>
</p>

## 它是什么

Melody Player 是一个为本地音乐打造的 Android 播放器。它会扫描你手机里的音乐文件，整理成歌曲、专辑、艺术家和歌单；没有封面就帮你找封面，没有歌词就帮你配歌词——包括逐字跟唱的卡拉 OK 歌词。

界面颜色会从正在播放的歌曲封面里提取：换一首歌，播放页、进度条、迷你播放器和歌词高亮一起换色。不需要账号，没有广告，歌单、收藏、设置与备份都保存在本机。

## 你可以用它做什么

### 🎨 每一首歌都有自己的颜色

- 封面主色驱动播放页渐变、播放键、进度条、迷你播放器与歌词高亮，切歌平滑过渡。
- 12 套播放页主题、8 种封面切换动效，以及封面轮播、雪花、模糊强度等细节可调。
- 浅色 / 深色 / 跟随系统，支持纯黑 AMOLED、Manrope 字体、自定义主色、壁纸取色、深色降饱和、全应用封面取色。

### 🎤 歌词，连逐字都能跟上

- 自动匹配**逐字歌词**（AMLL TTML / 网易云 YRC / QQ QRC / 酷狗 KRC），没有逐字时回退到逐行歌词（QQ 音乐 / LRCLIB）。
- 手动导入 `.lrc`（含增强 LRC）、`.ttml`、`.yrc`、`.qrc`、`.krc`；可解密的加密 KRC 会自动解密。已有歌词时也可以打开搜索面板，在候选中挑选逐字或行级歌词并保存；关闭自动在线歌词时仍可手动搜索。
- 本地优先：手动选择 / 导入的歌词 → 同名歌词文件 → 音频内嵌歌词 → 在线歌词。内嵌行级歌词会先显示，逐字歌词到了之后无缝替换，不打断你。
- 歌词页支持点击跳转、±5 秒时间偏移（正数表示歌词延后）、字号 0.8–2.8×、行距 2–24 dp，带实时预览。
- 找到的在线歌词会缓存到本机，下次播放不用重新联网。

> **逐字歌词实测**：在曲库 21 首去重样本中排除「童话镇」后，其余 20 首（20/20）全部自动命中真实逐字歌词（AMLL TTML 6 首、网易云 YRC 9 首、QQ QRC 5 首），单首链路约 1.5–5.2 秒。这是小样本实测结果，实际命中因歌曲和在线服务而异；未命中时仍会回退到逐行歌词。

### 🎧 把本地曲库打理得井井有条

- 自动扫描 MP3 / FLAC / M4A / OGG / WAV / AIFF；可按最短时长过滤、排除指定文件夹。
- 歌曲、专辑、艺术家、歌单都有独立页面；支持实时搜索、排序与 1–4 列网格及多种卡片样式。
- 自建歌单支持新建、重命名、删除、拖拽排序；可导入 / 导出 M3U 歌单文件。
- 歌曲的「更多」菜单里可以下一首播放、加入队列、添加到歌单、收藏、查看歌曲详情、跳到专辑 / 艺术家、分享、设为铃声或从设备删除。

### ▶️ 播放，顺手就好

- 后台播放、锁屏与通知栏控制；Android 13+ 展开通知栏后可直接随机播放或收藏当前歌曲。
- 拔掉耳机自动暂停；重新打开 App 自动恢复上次的歌曲、队列和进度——停在原处，不自动播放（可在 设置 → 播放 里关闭「记住上次播放」）。
- 播放页向下滑收起，迷你播放器向上滑展开；在迷你播放器上左右滑动可切歌，三页跟手轮播。
- 播放队列显示真实播放顺序，支持点选跳播、拖拽排序、删除；拖到列表边缘会自动滚动，长队列也能一拖到底。
- 播放模式一键循环：顺序播放 → 列表循环 → 单曲循环 → 随机播放。
- 播放速度 0.5–2.0×（步进 0.05）、音调 ±6 半音、系统 5 段均衡器（平直 / 流行 / 摇滚 / 爵士 / 古典 / 人声 / 自定义预设；部分机型或蓝牙设备不支持时自动降级）。
- 睡眠定时：15 / 30 / 60 分钟、自定义 1–720 分钟、播完当前歌曲或播完当前队列后停止，最后 10 秒渐弱淡出。

### 🖼 封面自动补齐

- 优先使用音频内嵌封面；缺失时按歌名、专辑与艺术家联网检索（QQ 音乐 → iTunes），命中后缓存。
- 在线封面可整体开关，也可以手动触发补全。封面补齐后，界面配色会跟着新封面一起变。

### 📊 For you 首页，越用越懂你

- 顶栏有收听统计入口：今日 / 最近 7 天 / 30 天 / 全部，查看播放次数、收听时长、Top 5 歌曲 / 专辑 / 艺术家、24 小时分布、30 天趋势与最近播放。
- 「每日推荐」每天更新，最多 12 首；「新音乐混音」帮你重听久未播放的歌；还有最近添加、最近 7 天摘要、历史播放、最多播放、我的最爱，以及常听与最近播放的艺术家 / 专辑。
- 以上推荐与统计全部在本机离线计算，不需要联网，也不会上传。

### 🧩 更多小惊喜

- **7 款桌面小组件**：全图封面、卡片、圆形封面、经典、MD3 卡片、小尺寸、极简文字，显示当前歌曲并支持播放 / 上一曲 / 下一曲。
- **4 款应用图标**：浅蓝、紫色、深色、单色，可在 设置 → 外观 → 应用图标 里预览并切换。
- **8 种语言**：简体中文、繁體中文、English、日本語、한국어、Español、Français、Deutsch，可跟随系统或手动切换，即时生效。
- **备份与恢复**：设置、歌单、收藏、播放历史、收听统计与手动导入的歌词可导出为 JSON；恢复时可选择合并或覆盖。不包含音乐文件、封面缓存和续播现场。
- **更新日志**：关于页内可查看历史版本；更新或首次安装后会自动弹出一次。
- **检查更新**：可在 设置 → 关于 手动检查，也可开启自动检查（启动时每天最多一次，可关闭），只访问 GitHub 发布信息。

## 下载与安装

前往 [Releases](https://github.com/Sanye223/Melody-Player/releases/latest) 下载最新版 APK（当前版本 2.18.0），在手机上安装即可。

- 需要 **Android 7.0 或更高版本**。
- 首次启动时请允许访问「音乐和音频」（旧版系统为存储权限），否则无法扫描到本地歌曲；Android 13+ 会另外请求通知权限，用于媒体播放通知。
- **旧版本升级注意**：从 2.15.6 起使用正式签名。仍在使用 2.15.5 及更早版本（调试签名）的用户，请先在 App 内导出备份，再卸载旧版并安装新版；卸载会清除本地数据。
- 从 2.12 起包名为 `com.melody.player`，与更早的 `com.melody.retro` 是两个独立应用，旧版数据不会自动迁移，可用 JSON 备份在新版中恢复。

## 使用小贴士

- **找不到歌词？** 先确认 设置 → 歌词设置 里的「在线歌词」已开启；也可以在歌词页点右上角的搜索图标，手动挑选候选歌词，或直接导入本地歌词文件。
- **歌词和音乐对不上？** 在 设置 → 歌词设置 里调整「歌词时间偏移」，正数表示歌词延后出现。
- **某首歌封面不对？** 播放器会优先使用内嵌封面；缺失时的在线匹配基于歌名 / 专辑 / 艺术家，命名太模糊的文件可能匹配不到，此时会显示占位图。可在 设置 → 媒体库 里关闭在线封面或重新补全封面。
- **想节省流量？** 关闭「在线歌词」和「在线封面」，并在 设置 → 关于 关闭自动检查更新，之后应用不会主动联网。
- **换手机？** 在 设置 → 备份与恢复 里导出 JSON，再在新手机的同一位置导入即可；音乐文件需要自行拷贝。

## 隐私

- 无需注册或登录，没有账号体系，也不含广告或统计 SDK。
- 音频文件、播放记录、歌单、收藏、设置与备份只保存在你的设备上。
- 只有开启在线歌词或手动搜索歌词时，才会把歌曲的标题 / 艺术家 / 专辑 / 时长发给歌词服务；开启在线封面时，才会把对应的歌曲信息发给封面服务；检查更新只访问 GitHub 的发布信息。不会发送设备标识、账号信息或播放历史。

## 已知限制

- 不提供标签编辑、跨设备同步、Android Auto 与全屏沉浸模式。
- 在线歌词与封面依赖第三方公开接口，服务调整或网络不通时可能失败；在线歌词搜索偶尔会返回翻唱或同名版本，请在候选列表里留意歌手与时长。
- 逐字歌词目前只展示原文歌词行，暂不显示翻译、音译与和声。
- 手动导入暂不支持加密的 QQ QRC（QMC1）文件；普通 `.qrc`、加密的 `.krc` 以及在线可解密的 QRC / KRC 可正常使用。
- 2.18.0 新增的部分逐字歌词来源标签、请求错误提示与手动导入校验提示尚未翻译，在非中文界面下可能显示中文原文。
- 桌面小组件的控制按钮依赖 App 的播放会话；App 进程被系统结束后，小组件仍可显示上次歌曲，但点击控制会尝试重新打开 App。
- 多语言覆盖 App 内界面与小组件文案；系统通知栏、锁屏等由系统提供的内容会跟随系统语言。
- 均衡器在部分机型或蓝牙设备上不受支持时静默降级。

## 致谢

谢谢这些开源项目与数据服务，让 Melody Player 成为可能：

- [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) — 设计语言与交互规范的来源（GPL-3.0）
- [Kifranei/Halcyon](https://github.com/Kifranei/Halcyon) — 歌词滚动与动效参考（Apache-2.0）
- [MeiloX](https://github.com/MeiloX/MeiloX) — 歌词来源与逐字歌词交互参考（GPL-3.0）
- [accompanist-lyrics-ui](https://github.com/6xingyv/accompanist-lyrics-ui) — 歌词渲染与逐字歌词交互参考（Apache-2.0）
- [jixunmoe-go/qrc](https://github.com/jixunmoe-go/qrc) — QRC 歌词解密算法参考（MIT）
- [Jetpack Compose](https://github.com/androidx/androidx) / [Media3](https://github.com/androidx/media) / [Coil](https://github.com/coil-kt/coil) — 界面、播放与图片加载
- [AMLL Hub](https://github.com/amll-dev/amll-hub) / [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) / [LRCLIB](https://github.com/tranxuanthang/lrclib) — 逐字与逐行歌词数据

完整的开源致谢也可以在 App 的「关于」页查看，点击条目可跳转到对应仓库。在线歌词与封面还使用了 QQ 音乐、网易云音乐、酷狗音乐与 iTunes 的公开接口，感谢这些服务。

## 许可证

本项目以 [GPL-3.0](LICENSE) 许可证开源。你可以自由使用、修改和分发，但分发衍生作品时需要同样以 GPL-3.0 开源并保留版权声明。完整条款见 [LICENSE](LICENSE)。

## 反馈与开发

- 遇到问题或有建议，欢迎到 [Issues](https://github.com/Sanye223/Melody-Player/issues) 反馈。
- 想自行构建或了解实现细节，见 [开发文档](MelodyPlayer/README.md)。

<details>
<summary>从源码构建（面向开发者）</summary>

需要 JDK 17、Android SDK Platform 35 与 Build Tools 35.0.0，无需安装 Android Studio：

```bash
git clone https://github.com/Sanye223/Melody-Player.git
cd Melody-Player
powershell -ExecutionPolicy Bypass -File tools\setup-buildtools.ps1   # 仅 Windows：一键准备 JDK 17 与 Android SDK
cd MelodyPlayer
./gradlew.bat --no-daemon --console=plain assembleDebug
```

APK 输出在 `MelodyPlayer/app/build/outputs/apk/debug/app-debug.apk`。已有 Android Studio 时，确保 `MelodyPlayer/local.properties` 的 `sdk.dir` 指向你的 SDK 即可。运行测试：`./gradlew.bat testDebugUnitTest`。

</details>

---

<div align="center">

<sub><code>com.melody.player</code> · v2.18.0</sub>

</div>
