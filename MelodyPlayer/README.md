# Melody Player — RetroMusicPlayer 风格的本地音乐播放器

一个纯本地播放的 Android 音乐播放器。业务逻辑（扫描、播放、歌词、在线封面）就是标准做法，
**视觉层完全按 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) 的设计语言重做**：
配色由当前歌曲封面决定、整屏竖向渐变、通栏迷你播放器、紧凑网格。

- 包名 `com.melody.player`，应用名「Melody Player」，版本 **2.20.0**，目录 `MelodyPlayer/`
- 最低支持 **Android 7.0（API 24）**，目标 **Android 15（API 35）**
- 这是项目当前**唯一**的版本。早期基于 Material Design 3 动态取色的「旋律」曾使用
  `com.melody.player`，1.6.2 版已移除；2.12 起 **Melody Player** 重新使用这个 applicationId。
  从旧 `com.melody.retro` 版升级时，系统会视为另一个独立应用，收藏、历史与设置不会自动迁移

---

## 0. 设计语言：照着 RetroMusicPlayer 重做

这是本版本存在的理由，也是它和"一个普通 Compose 播放器"的全部区别。核心变化是一句话：
**主题色不再来自壁纸，而是来自当前这首歌的封面。**

### 0.1 与 Material Design 3 原版的差异

| 位置 | MD3 原版 | Melody Player |
| --- | --- | --- |
| 配色 | MD3 动态取色（系统壁纸）固定一套 | **跟随当前歌曲封面取色**，换歌即换色 |
| 正在播放背景 | 纯 `surface` 平铺 | 封面主色 → `surface` 的整屏竖向渐变，切歌 560ms 过渡 |
| 封面 | 28dp 圆角、无阴影 | 16dp 圆角 + 18dp 投影，居中最大 400dp |
| 播放按钮 | MD3 `FilledIconButton` 78dp | **64dp 圆形 FAB，底色取自封面主色** |
| 控制按钮顺序 | 随机 / 上一曲 / 播放 / 下一曲 / 循环 | **循环 / 上一曲 / 播放 / 下一曲 / 队列**（随机开关移入队列面板） |
| 进度条 | 标准 M3 Slider，时间在下方两端 | **4dp 细轨道 + 拖动时放大的圆点**，时间在滑杆左右同一行 |
| 顶栏 | 居中「正在播放 / 专辑名」 | 左对齐「歌名 / 艺术家」，背景透明叠在渐变上 |
| 迷你播放器 | MD3 圆角卡片、浮起 3dp | **通栏色块（封面主色）、无圆角无阴影、56dp 高**，40dp 封面 + 单行歌名 + 上一曲/播放/下一曲；左右滑是三页跟手轮播；换歌前预取封面主色，不闪默认色 |
| 专辑 / 艺术家卡片 | 18dp 圆角、14dp 间距 | 10dp 圆角、10dp 间距，更贴近 Retro 的紧凑网格 |
| 封面来源 | 只读本地内嵌封面 | 内嵌缺失时联网补全（QQ 音乐 → iTunes），**取到的封面同时驱动播放页配色** |
| 歌词高亮色 | 主题 `primary` | **封面取色的 `accent`**，和播放键/进度条永远同色 |

封面补全在 Retro 版本里多一层收益：`RetroColors` 是从封面字节取色的，所以
**补全封面之后，播放页渐变、进度条、播放键与迷你播放器的颜色会跟着这张新封面一起变**。

### 0.2 取色实现

`ui/theme/RetroColors.kt`：

```kotlin
rememberRetroColors(albumId) ->
    ArtworkStore.artworkBytes()        // 复用已有的封面字节缓存
    BitmapFactory(inSampleSize)        // 缩到 ~96px 再取色，避免解码大图
    Palette.from(bitmap)
        .vibrantSwatch ?: mutedSwatch ?: dominantSwatch ?: lightVibrantSwatch ?: darkMutedSwatch
    -> 亮度修正（浅色主题压低过亮的色、深色主题提亮过暗的色）
    -> accent / onAccent / gradientTop / gradientMiddle / gradientBottom / miniBackground / onMini
```

要点：

- 取 `vibrant` 优先而不是 `dominant`：封面大面积是黑色时 `dominant` 会得到一片死黑，`vibrant` 才是"这张专辑的颜色"。
- 取色在 `Dispatchers.IO` 上跑，`LaunchedEffect(albumId)` 触发；结果按 albumId 缓存在内存（上限 256），切歌前 `preloadArtworkAccent` 预取目标曲主色；取色完成前先沿用上一次成功取到的颜色（冷启动首帧用中性色，不闪主题蓝），取不到才回退到 MD3 的 `primary`。
- 迷你播放器和播放页共用同一份 `RetroColors`，所以条状色块和整屏渐变永远一致。
- `onAccent` / `onMini` 按背景亮度自动选黑或白，避免浅色封面配白字看不清。

### 0.3 设计依据（来自 RetroMusicPlayer v7.0.3 源码）

参考仓库克隆在上级目录 `.refs/RetroMusicPlayer`（不入库），本次对齐的几处：

- `res/layout/fragment_adaptive_player_playback_controls.xml`：控制区顺序为
  repeat → previous → playPause → next → shuffle，播放键是 `FloatingActionButton`，
  进度条两侧各有一个时间 `TextView`。
- `res/layout/fragment_mini_player.xml`：`56dp` 高、`40dp` 封面（`cardCornerRadius="6dp"`）、
  **只有一行标题**（`miniPlayerTitle`，marquee）、右侧 `previous/playPause/next`。
- 播放页右键顺序与时间标签位置即照此实现。

**许可证**：本项目**以 [GPL-3.0](../LICENSE) 开源**，与 RetroMusicPlayer 保持一致。界面用
Kotlin + Jetpack Compose 重新实现（原项目是 `compileSdk 36` + KSP/Realm 的传统 View + XML 架构，
代码无法直接复用），对齐的是设计规范与布局参数。

### 0.4 已知边界

- 视觉与交互风格参考 RetroMusicPlayer，界面均为自行重写；标签编辑、
  跨设备同步、Android Auto、全屏沉浸都没有。播放速度 / 音调、均衡器、歌单 M3U 导入导出与本地 JSON 备份恢复已支持。
- 原仓库本身是 `compileSdk 36` + KSP/Realm + 需要 `public.properties` 里的 Google Play
  授权 key 才能构建，本次没有构建它，只作为设计参考。

---

## 1. 功能

| 分类 | 说明 |
| --- | --- |
| 本地扫描 | 通过 `MediaStore` 扫描设备中所有音频（MP3 / FLAC / M4A / OGG / WAV …）；最短时长可调（默认 15 秒）、可排除指定文件夹；支持按标题 / 添加时间 / 艺术家 / 专辑 / 时长 / 年份排序 |
| 歌曲列表 | 顶栏常驻（滚动只把它压成小标题，不会滑走）；搜索按钮固定在右上角，点开在标题下方展开 MD3 填充式搜索栏，再点收起并清空。实时搜索（歌名 / 艺术家 / 专辑）、当前播放高亮与波形图标 |
| 歌曲 / 专辑 / 艺术家 / 歌单菜单 | 四页右上角为 RetroMusicPlayer 同款两级菜单：**网格大小 1~4、网格样式（6 种：正常 / 卡片 / 彩色卡片 / 圆形 / 图片 / 渐变图片）、排序、设置**；艺术家页多一项「显示专辑艺术家」（按专辑主艺术家聚合）；歌单页多一项「新建歌单」；For you 首页右上角是设置齿轮（不再有菜单） |
| 专辑 | `LazyVerticalGrid` 固定列数（由歌曲/专辑菜单里的网格大小控制，默认 2 列），点击进入专辑详情；支持 6 种网格 / 卡片样式与按名称 / 艺术家 / 年份 / 添加日期 / 歌曲数排序 |
| 艺术家 | 网格列表（默认圆形封面），列数与 6 种样式同专辑；支持名称正反序；「显示专辑艺术家」开启后按专辑主艺术家聚合显示 |
| 艺术家图片 | 首页、艺术家列表、「最多播放 / 最近播放的艺术家」、统计艺术家网格与艺术家详情页统一显示艺术家本人图片（不再固定借用首曲专辑封面）：艺术家详情页右上角菜单可从相册设置 / 更换 / 移除自定义图片（自动缩放到最长边 1024px 并压缩保存到本机）；没有自定义图片时按艺术家名从 **QQ 音乐 → 网易云音乐** 在线检索并缓存（国内网络可达、只接受本名或别名完全一致），无合格结果回退首张专辑封面；可在 设置 → 媒体库 关闭「在线艺术家图片」（默认开启，随备份 JSON 导出 / 恢复，旧备份按开启处理） |
| 网格样式 | 首页艺术家 / 首页专辑在设置页「网格样式」分组（5 种：圆形 / 彩色卡片 / 卡片 / 小卡片 / 方形卡片）；歌曲 / 专辑 / 艺术家 / 歌单的样式在各自右上角菜单；歌曲 1 列保持原列表，≥2 列显示卡片网格。For you 首页专辑默认「方形卡片」；旧数据升级到 schema 3 时若存过其它首页专辑样式，会一次性恢复默认（之后仍可在设置里改回） |
| 歌曲操作 | 歌曲行与歌单曲目行的「更多」菜单：下一首播放、加入队列、添加到歌单、收藏、歌曲详情、跳到专辑 / 艺术家、分享文件 / 文字、设为铃声、从设备删除；歌曲详情弹窗读取媒体库 / 文件 / 音频参数并安全降级 |
| 播放控制 | 播放 / 暂停 / 上一曲 / 下一曲 / 进度条拖动；播放页左下角播放模式按钮四态循环：顺序播放 → 列表循环 → 单曲循环 → 随机播放（图标与 Toast 同步）；迷你播放器左右滑动切上一曲 / 下一曲（三页跟手轮播：左滑下一首从右侧滑入，右滑上一首从左侧滑入，过阈值吸附、未过阈值回弹）；圆形主题进度环支持按住 / 拖动跳转（点环任意位置，播放中保持继续播放、暂停时保持暂停）；「我的音乐」随机播放为圆角纯图标按钮（无文字），颜色跟随当前播放歌曲封面主色（无播放时用主题主色），每次点击随机挑选第一首歌 |
| 播放速度与音调 | 播放速度 0.5–2.0×（步进 0.05）与音调 -6~+6 半音，带快捷档；播放页操作行 Speed 按钮打开弹窗，设置首页「播放」入口也可调整；`PlaybackParameters(speed, semitonesToPitch)` 持久化 |
| 均衡器 | 系统 5 段均衡器（60Hz / 230Hz / 910Hz / 3.6kHz / 14kHz），预设：平直 / 流行 / 摇滚 / 爵士 / 古典 / 人声 / 自定义；开关、预设弹窗、5 段滑杆、重置；不支持时静默降级 |
| 应用图标 | 4 款 MD3 风格图标（浅蓝 / 紫色 / 深色 / 单色），设置 → 外观 → 应用图标预览切换；切换时先以目标 alias 新建任务再禁用旧 alias，直接在新图标下重开主界面 |
| 备份与恢复 | 导出 / 恢复 JSON（`format=melody-backup`、`version=1`）：全部设置、歌单、收藏、播放统计（含每条事件的实际收听时长）、手动导入歌词；恢复时可合并（去重，同一事件取较大收听时长）或覆盖；不包含音乐文件、封面 / 艺术家图片缓存、自定义艺术家图片与续播的播放现场（队列 / 进度等） |
| 播放队列 | 播放页底部控制区最右为队列入口（替换原随机键），随机开关在队列面板标题栏；查看真实播放顺序、点选跳播、按住左侧 48dp 手柄拖动排序（被拖行浮层跟手、有对比色）、删除；**拖到列表上下边缘自动滚动（最高 1200px/s；被拖行浮层自动滚动途中贴住列表上 / 下边缘，不滚出视口）**；歌曲行菜单支持「下一首播放 / 加入播放队列」；随机播放重排真实队列，一轮不重复。MD3 标准弹层固定露出约 9 行、不再展开全屏；列表在 9 行区域内滚动；点遮罩 / 右上角 X / 返回键 / 按住手柄下拉 / 列表到顶继续下拉均可关闭 |
| 续播 | 重新打开 App（含进程被杀 / 重启后）恢复上次歌曲、播放队列、进度、随机顺序与循环模式；停在原进度、不自动播放；曲库中已不存在的曲目自动跳过（当前曲被删时回退到其后第一首可用曲，否则最后一首可用曲）；设置 → 播放新增「记住上次播放」开关（默认开启）；播放现场不写入备份 JSON |
| 歌单 | 自建歌单：新建 / 重命名 / 删除、添加 / 移出歌曲、拖动左侧手柄排序（与播放队列同为 44dp 触控区 / 24dp 图标 / 4dp 左内边距；**拖到列表下边缘 / 上边缘自动滚动：与播放队列共用 `autoScrollDelta`，72dp 边缘区、最高 1200px/s、越靠近边缘越快，长歌单可一拖到底 / 一拖到顶；被拖行绘制在列表上层浮层，浮层始终留在视口内（自动滚动时贴住上 / 下边缘，滚到顶 / 底后回到对应槽位），原行滚出视口回收也不丢手势；轻点手柄不误触，普通点歌 / 列表滑动不变**）；支持从歌单页菜单导入 M3U 新建歌单（重名加 `(2)` 等后缀）与详情页导出 UTF-8 M3U（`#EXTM3U` / `#EXTINF` 标题 + 艺术家 + 时长）；支持按歌单顺序播放全部或从某首播到末尾 |
| 收听统计 | For you 顶栏柱状图入口；最近 7 天 / 30 天 / 全部；「今日」统计（今日播放次数 / 今日收听时长 / 今日听过的曲目，与概览共用同款等高卡片）、概览（总播放次数、收听时长、听过的曲目数）、Top 5 歌曲 / 专辑 / 艺术家、24 小时时段分布、30 天趋势、最近播放（柱状图按住 0.3 秒显示详情，长按后可拖动选柱、上下滑则收起提示并滚动页面；柱宽上限 24dp 并在槽位居中，7 天趋势柱不过粗）；收听时长按实际播放累计（250ms ticker 内存累计，暂停不计，暂停 / 切歌 / 每约 30 秒落盘），旧记录无 `listenedMs` 时按曲目时长兜底 |
| 播放页手势 | **向下滑动收起**播放页、**在迷你播放器上向上滑动展开**；整块面板一起做位移（对齐 RetroMusicPlayer 的 `BottomSheetBehavior`），**不缩放也不变形**。迷你播放器就长在面板顶部，跟着手指一路上移并淡出；面板尾部与导航栏交叉淡化，松开后按位移与速度决定收起还是回弹。迷你播放器上的左右滑切歌在缩起状态可用，与竖直展开/收起手势互不冲突。全部 12 套主题的睡眠 / 收藏操作行与分页圆点都属于封面页，左右切页时随封面一起滑出 / 滑入（歌词页不显示这些控件） |
| 滚动歌词 | 解析 LRC（含 `[mm:ss.xx]` 时间轴、offset 偏移）、增强 LRC、TTML、YRC、QRC、KRC；随播放进度逐行滚动并高亮，点击歌词行可跳转；逐字歌词（TTML / YRC / QRC / KRC）按字填充高亮，焦点行停在视口 24% |
| 歌词来源 | **手动选择 / 手动导入**（`.lrc` / `.ttml` / `.yrc` / `.qrc` / `.krc`，含增强 LRC）→ 同名本地歌词文件 → **音频内嵌标签**（FLAC `LYRICS` / MP3 `USLT`，离线）→ 在线逐字源 **AMLL TTML → 网易云 YRC → QQ QRC → 酷狗 KRC** → 在线行级 **QQ 音乐 → LRCLIB**；在线歌词总开关统一控制；已有歌词时来源行不再显示本地导入图标，仅手动来源保留移除按钮 |
| 歌词导入与搜索 | 仅暂无歌词时显示导入按钮，系统文件选择器支持 `.lrc` / `.ttml` / `.yrc` / `.qrc` / `.krc`，可解密的加密 KRC / QRC 自动解密、解析失败给出明确提示；时间偏移 ±5 秒（设置页，正数 = 歌词延后）；歌词页搜索面板同时搜索逐字与逐行来源，候选显示逐字 / 行级、来源与时长（AMLL / 网易云 / QQ / 酷狗 / QQ 音乐 / LRCLIB），点选即保存为手动歌词并优先使用；关闭自动在线歌词时仍可手动搜索 |
| 在线歌词 | 逐字来源：**AMLL TTML**（含 AMLL Hub 兜底）、**网易云 YRC**、**QQ QRC**、**酷狗 KRC**；行级来源：**QQ 音乐**、**LRCLIB**；按 标题 + 艺术家 + 时长 自动匹配，结果按来源缓存到本机（命中后下次不联网），负缓存 7 天；在线歌词可开关、可强制重搜；逐字结果会替换旧行级缓存，行级回退不会删除已有逐字缓存；内嵌行级歌词先显示，逐字命中后 Crossfade 无感替换 |
| 在线封面 | 内嵌封面缺失时，按专辑名/艺术家从 **QQ 音乐 → iTunes** 检索并缓存，支持批量补全，可开关 |
| 歌曲信息 | 歌手名下方一行小字显示 **格式 • 位深 • 码率 • 采样率**（Retro 同款排版，FLAC/WAV/AIFF 读文件头取位深，码率缺失时按体积估算），开关可关 |
| 歌词设置 | 字号 0.8~2.8×（步进 0.05，默认 1.2× / 19.2sp，旧默认自动迁移）、行间距 2~24dp（步进 2dp，默认 8dp）可调，带实时预览；高亮色跟随播放控件主色；**焦点行停在视口 24%，其余行缩小、渐隐并虚化**（只改绘制矩阵） |
| 播放页外观 | **12 套主题**（标准 / 扁平 / 简约 / 模糊 / 纯色 / 极简 / 自适应 / Material / 贴合 / 圆形 / 渐变 / MD3）、**8 种封面切换动效**、封面轮播、雪花、模糊强度（Android 12+ 真模糊，低版本遮罩降级）；圆形主题进度环可按住 / 拖动调整进度 |
| 播放页操作按钮 | 封面页操作行默认 5 个：睡眠定时 / 倍速与音调 / 均衡器 / 收藏 / 添加到歌单；可在 设置 → 播放页外观 →「播放页操作按钮」自定义顺序（拖动）、替换（与已占用动作互换）、移除（最少 0 个，整行隐藏、歌词页始终不显示）、添加（最多 5 个）或恢复默认；10 个动作池另含歌曲详情、分享音频文件、分享歌曲信息、下一首播放、加入播放队列（后两者带 Toast 提示）；均衡器按钮在开关开启时高亮，点击直接弹出均衡器弹窗；12 套主题统一，1–4 个保持 24dp 图标间距，5 个保持 48dp 触控区（窄屏先收间距再收留白，最小 8dp / 4dp）；持久化键 `player_action_buttons`，备份 JSON 字段 `playerActionButtons`（旧备份缺字段按默认 5 个） |
| 主题配色 | 封面取色（内存缓存 + 切歌预取，取色期间沿用上一首颜色，不闪默认色）、浅色 / 深色 / 跟随系统、**纯黑 AMOLED**、**Manrope 字体**、自定义主色、壁纸取色、深色降饱和、全应用封面取色；优先级与默认不回归见 `ui/theme/Theme.kt` |
| 界面 | 手机底部 `NavigationBar`（标签强制单行，按可用宽度自动缩字，长语言不折行不跑位）、平板 / 横屏 `NavigationRail`；**多语言**（简体中文 / 繁體中文 / English / 日本語 / 한국어 / Español / Français / Deutsch / 跟随系统） |
| 桌面小组件 | **7 款**：全图封面 / 卡片 / 圆形封面 / 经典 / MD3 卡片 / 小尺寸 / 极简文字；支持播放 / 上一曲 / 下一曲与快照持久化 |
| 后台播放 | `MediaSessionService` + ExoPlayer，通知栏 / 锁屏媒体控制、音频焦点、拔耳机自动暂停 |
| 通知栏 | 系统媒体控件显示封面、歌名 / 歌手、进度条、上一曲 / 播放暂停 / 下一曲，以及**随机播放**与**收藏当前歌曲**两个自定义按钮，图标状态与 App 内实时同步；通知栏小图标为应用自己的音符（Android 13+ 展开媒体卡片可见自定义按钮，折叠态 / 厂商系统由系统决定） |
| 更新日志 | 关于页点击「更新日志」打开 MD3 标准底部弹层（默认 50% 屏高，上滑可展开至状态栏下沿且不覆盖状态栏；无右上角关闭按钮，点空白遮罩 / 返回键 / 按住手柄或列表下拉关闭；标题固定、内容可滚动），内容内置 2.18.2～2.6.1，支持中文 / 英文，不跳转 GitHub；更新或首次安装后第一次打开自动弹出更新日志，记录已读版本后不再重复弹 |
| 检查更新 | 关于页手动检查或启动时自动检查（24 小时节流，可在关于页关闭）；手动检查发现新版本时弹出更新内容弹层（与更新日志同款 `Md3BottomSheet`，默认 50% 屏高、可上滑展开，只展示 GitHub Release 正文的「更新」小节，底部固定「前往下载」按钮打开 Release 页面；拿不到正文时显示兜底说明）；检查更新行仍显示「发现新版本 vX」，行内不再单独放下载按钮 |
| 赞赏作者 | 关于页新增「赞赏」入口，点开同款 `Md3BottomSheet` 弹层可在支付宝 / 微信支付之间切换，展示对应的收款二维码海报（图片打包在 `res/drawable-nodpi/`）；纯离线展示，不发起网络请求、不记录点击；赞赏完全自愿、不影响任何功能 |
| 睡眠定时 | 设置页或播放页选择 15 / 30 / 60 分钟后暂停、自定义 1~720 分钟后暂停、播完当前歌曲或播完当前队列后停止；停止前最后 10 秒渐弱淡出；播放页按钮未开启为空心、开启为实心，颜色与相邻按钮一致 |

## 2. 技术栈

- **Kotlin 2.0.21** + **Jetpack Compose**（BOM 2024.10.01，Material 3 1.3.x）
- **Media3 / ExoPlayer 1.4.1**：`ExoPlayer` + `MediaSession` + `MediaSessionService`
- **Navigation Compose** + **DataStore**（主题 / 排序 / 歌词显示偏好持久化）
- **Coil** 加载专辑封面；**Palette**（`palette-ktx`）从封面取色
- 单 Activity、MVVM
- 网络只在「在线歌词」（AMLL Hub / 网易云 / QQ / 酷狗 / LRCLIB）、「在线封面」（QQ 音乐 / iTunes）与「检查更新」（GitHub Releases）处使用；关掉在线歌词与在线封面、关闭自动检查更新且不手动触发时，不发起任何请求（手动搜索歌词除外）

## 3. 构建

环境要求：JDK 17、Android SDK Platform 35、Build Tools 35.0.0。

```bash
# 1) 配置 SDK 路径（Android Studio 打开工程会自动生成）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2) 构建 Debug 包
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 3) 安装到设备
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

```bash
# 4) 跑单元测试（含一条真实访问 LRCLIB 的联网冒烟测试；无网络时自动跳过）
./gradlew testDebugUnitTest
#    若本机需要代理：./gradlew testDebugUnitTest -PproxyHost=127.0.0.1 -PproxyPort=8080
```

也可以直接用 Android Studio（Ladybug 或更新版本）打开 `MelodyPlayer` 目录，Sync 后点击 Run。
`release` 构建优先使用正式签名（`MelodyPlayer/keystore.properties` 或 `MELODY_KEYSTORE_*` 环境变量，见 [docs/SIGNING.md](../docs/SIGNING.md)）；未配置时回退 debug 签名，仅用于本地安装体验，不能用于覆盖已发布的正式版。

最低支持 **Android 7.0（API 24）**，目标 **Android 15（API 35）**。

## 4. 歌词：本地优先 + 在线兜底

歌词按以下顺序加载（2.18.0 起）：手动选择 / 导入 → 内存逐字结果 → 同名本地歌词文件 → 内嵌歌词 → 逐字磁盘缓存 → 快速行级（内存 / 旧 `.lrc` 缓存 / 内嵌行级）先显示 → 在线逐字源与在线行级源并行，逐字命中后替换并持久化：

```
0. 手动选择 / 手动导入的歌词（filesDir/manual_lyrics/<trackId>.lrc，文本可含 TTML / YRC / QRC / KRC / 增强 LRC）
0.5 内存中已有逐字结果时直接返回（不重复联网）
1. 同名本地文件 .lrc / .ttml / .yrc / .qrc / .krc / .txt
2. 音频文件内嵌的歌词标签（FLAC 的 LYRICS / MP3 的 USLT，离线）；内嵌逐字直接返回，内嵌行级只作快速显示 / 兜底
3. 逐字磁盘缓存（ttml / yrc / qrc / krc）
4. 快速行级（内存行级 / 旧 .lrc 缓存 / 内嵌行级）先通过 onPartial 显示
5. 在线逐字：AMLL TTML → 网易云 YRC → QQ QRC → 酷狗 KRC；在线行级：QQ 音乐 → LRCLIB；逐字命中后替换并写缓存
6. 都没有 → 「暂无歌词」占位（在线关闭时提示到设置里开启）
```

### 4.1 本地歌词

歌词页**仅在暂无歌词时**提供导入按钮，系统文件选择器支持 `.lrc`（含增强 LRC）、`.ttml`、`.yrc`、`.qrc`、`.krc`；
选中文件后统一走 `LyricRepository.parseAny`（TTML → KRC → YRC → QRC → 增强 LRC → 普通 LRC）校验，
通过后复制到 `filesDir/manual_lyrics/<trackId>.lrc`（历史扩展名），优先于同名文件与内嵌标签。
可解密的加密 KRC 会自动解密；QRC 需为明文或解密后的 XML（加密的 QMC1 QRC 暂不支持），解析失败会给出明确提示。已有歌词（手动、本地、内嵌或在线）时，
来源行不再显示本地导入图标；手动来源仍可从来源行移除。同名本地文件支持
`.lrc / .ttml / .yrc / .qrc / .krc / .txt`。Android 13 起系统通常不允许读取音频同目录的文件，手动导入是更可靠的离线方案。

```
/sdcard/Music/周杰伦 - 稻香.mp3
/sdcard/Music/周杰伦 - 稻香.lrc     ← 同名 .lrc 即可自动显示
```

- 支持标准 LRC：`[00:12.34]歌词内容`、一行多时间标签、`[offset:±毫秒]` 偏移
- 支持**增强型 LRC**：`<mm:ss.xxx>` 逐字时间标签解析为逐字歌词（无逐字时按行级显示），不再只剥离标签
- 自动识别 `UTF-8` / `GB18030` 编码（含 BOM）
- 若 `.lrc` 只有纯文本没有时间轴，则以静态歌词展示（不滚动）

> Android 13 起分区存储只授予"音频类文件"的读取权限，公共目录下的 `.lrc`
> 可能不可读；此时会自动降级到在线歌词。

### 4.2 内嵌歌词标签（离线）

很多从各处下载的音源其实**自带带时间轴的歌词**，只是躺在标签里没人读。
命中时完全不需要联网，也不会因为标签写错而搜错歌。实现见 `data/EmbeddedLyrics.kt`：

| 容器 | 读取的标签 |
| --- | --- |
| FLAC | Vorbis comment 的 `LYRICS` / `SYNCEDLYRICS` / `UNSYNCEDLYRICS`（UTF-8） |
| MP3 / AIFF（带 ID3v2） | `USLT` 帧（v2.2 为 `ULT`），4 种编码都支持 |

- 只读文件开头 **2 MB**，不会把几十 MB 的音频读进内存
- 带逐字时间轴（`hasWordTiming`）的标签直接返回；行级标签先作快速显示 / 兜底，不会被在线逐字源截断
- 只支持 FLAC / ID3v2；M4A 的 `©lyr`、OGG 暂不支持，安全返回 `null`
- **比同名 `.lrc` 更可靠**：音频文件本身有媒体读取权限，而公共目录里的 `.lrc` 在 Android 13+ 上经常读不到

> 真实例子：`蔡依林 - 倒带.flac` 的 `ARTIST` 标签错写成「倒带」，导致在线搜索命中一首同名山寨条目
> （歌词没有时间轴 → 不滚动）。它自己的 `LYRICS` 标签里其实有 63 行带时间轴的歌词，现在会直接读出来。

### 4.3 在线歌词（逐字优先 + 行级兜底）

2.18.0 起在线歌词先并行请求逐字源与行级源：逐字源按 **AMLL TTML**（Hub 搜索兜底）→ **网易云 YRC** →
**QQ QRC** → **酷狗 KRC** 的顺序尝试，行级源为 **QQ 音乐 → LRCLIB**。逐字命中后替换快速行级并写
`<cacheKey>.ttml/.yrc/.qrc/.krc` 与 `.source`；行级回退写 `.lrc`，绝不删除已有逐字缓存。各逐字源失败与
负缓存文件为 `amll2-miss / yrc-miss / qqqrc-miss / kugou-miss`（TTL 7 天，`forceRefresh` 可绕过）。
下面保留行级源 QQ 音乐与 LRCLIB 的接口说明。

```
QQ 音乐搜索 → 选歌 → 取歌词（标准 LRC）
        └─ 没搜到 / 没歌词 → LRCLIB 兜底
```

#### 主源：QQ 音乐

用 QQ 音乐网页版自己的几个公开 CGI（**无需登录、无需 API Key**），
必须带 `Referer: https://y.qq.com/`，实现见 `data/lyrics/QqMusicClient.kt`：

> **取词会试多个候选**（最多 4 个），拿到带时间轴的那份才停。搜索结果里经常是翻唱或山寨条目排在前面，
> 它们的歌词往往没有时间轴 —— 只取第一个候选的话，歌词就会「有字但不滚动」。

```
# 1) 搜索：标题 + 艺术家（联想接口，最多 4 首，不含专辑与时长）
GET https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?key=<稻香 周杰伦>&format=json&g_tk=5381
→ data.song.itemlist[]: { mid, name, singer }

# 1.5) 需要专辑 / 封面时补单曲详情
GET https://c.y.qq.com/v8/fcg-bin/fcg_play_single_song.fcg?songmid=<mid>&platform=yqq&format=json
→ data[0]: { mid, name, interval, album: { mid, name }, singer: [{ name }] }

# 2) 取歌词：songmid 来自上一步
GET https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=<mid>&format=json&nobase64=1&g_tk=5381
→ { retcode: 0, lyric: "[00:30.94]对这个世界如果你有太多的抱怨\n..." }
```

要点：

- **旧搜索接口已失效**：`search_for_qq_cp` / `client_search_cp` 会返回 HTTP 500，`musicu.fcg` 的新搜索
  按 IP 风控只回空列表；现在用 `smartbox_new` 联想搜索，旧接口只保留为联想接口失败时的兜底。
- 歌词链路只需要 `songmid`，调用 `search(withDetails = false)` 省掉详情请求；在线封面链路默认补详情拿
  `albummid` 与专辑名。补详情失败时保留基础信息，封面会自然退到 iTunes。
- `nobase64=1` 才会返回明文 LRC；万一仍拿到 base64，客户端会自动解码后再解析。
- QQ 部分接口会把 `:` 转义成 `&#58;`（变成 `[00&#58;30.94]`），客户端统一还原数字/命名实体，
  否则时间轴会全部解析失败 —— 这是这类接口最常见的坑。
- `retcode != 0`（如 `1101`）表示库里没有这首歌的歌词，按「无歌词」处理而不是报错。
- `interval` 是秒级时长，用于在多个同名版本（原版 / Demo / Live）里挑最接近本地文件时长的那首。
- **带括号说明的标题要先清洗再搜**：`再见深海 (微亮的瞬间) (cover: 唐汉霄)` 原样搜是 0 条。`data/QueryText.kt`
  统一生成「原样 → 去掉括号说明 → 去 feat. / 横线尾巴」候选，歌词、封面两条链路最多各试 4 个关键词，原样有结果时优先用原样。

#### 备用源：LRCLIB

QQ 音乐没有结果时回退 [LRCLIB](https://lrclib.net)（开放公共歌词库），
主要补海外曲目；若它也不可用只影响兜底，不影响主流程。
请求只带 `track_name` 与 `artist_name`，**不要传 `album_name`**：翻唱碟的专辑名常与 LRCLIB 记录不一致，
带上会把原本能命中的结果过滤成 0。查询词同样走 `QueryText` 的标题/艺术家候选逐个尝试。

#### 匹配策略（两个源一致）

1. 优先「曲名（去空格/标点、小写归一化）完全相同 + 歌手互相包含」的严格匹配；
2. 无严格匹配时放宽为全部候选，按**与本地音频时长最接近**排序；
3. 排除纯音乐（instrumental）与无正文的记录。

#### 缓存

- 歌词原文写入 `cacheDir/lyrics/<sha1(artist|title|album)>.lrc`，命中的数据源与曲目信息写在
  同名 `.source` 文件里，因此二次播放**不再请求网络**，标签仍能显示「QQ音乐 · 稻香 - 周杰伦」。
- 内存里另有一层 LRU 缓存（24 首）。

#### 失败与容错

| 情况 | 用户看到 |
| --- | --- |
| 关闭了「在线歌词」 | 「暂无歌词」+「在线歌词已在设置中关闭」 |
| 搜索无结果 | 「QQ音乐没有搜到「稻香」」+ 重新搜索按钮 |
| 搜到歌但没歌词（retcode 1101） | 「QQ音乐里这首歌暂无歌词」 |
| 接口异常（HTTP 5xx / code != 0） | 「歌词服务返回异常（HTTP 500）」 |
| 无网络 / DNS 失败 | 「网络请求失败，请检查网络后重试」（此时不再浪费时间试备用源） |
| 有本地 `.lrc` | 直接使用本地歌词，标签显示「本地歌词文件」 |

歌词页无内容时始终提供「重新搜索在线歌词」按钮（强制绕过缓存重试）。

**隐私**：在线请求只发送歌曲的 标题 / 艺术家 / 专辑 / 时长，不发送设备标识、账号或播放记录。

### 4.4 滚动与高亮

- 播放器每 **250ms** 上报一次播放位置，歌词页用二分查找定位当前行（`Lyrics.indexAt`）。
- 文本**左对齐**，行距紧凑，长句自然换行。
- 逐字歌词（TTML / YRC / QRC / KRC / 增强 LRC）由 `KaraokeLyricText` 按真实逐字时间轴绘制已唱部分填充；没有逐字时间的行保持整行高亮。
- 当前行：主题色 + `SemiBold`，停在视口 **24%** 处；其余行 `onSurface` 按行距递减到 13% 透明度，
  距焦点两行开外再叠一层轻微高斯模糊。
- 纯色块这类"大色块"效果已移除，界面更干净，缩放只走绘制矩阵，行距不会跳。
- **点击反馈**：点某一行时，该行瞬间点亮（正文色 + 一层 16% 透明度的主题色柔光），
  保持 `420ms` 后自动淡出（淡出 380ms）恢复原状；跳转仍然发生。
- 默认水波纹被关闭（整行涟漪在浅色主题下同样像一块大色块），点击反馈只由上述短暂点亮承担。
- 行位置变化时先把布局**瞬间**移到目标位置（`dispatchRawDelta`），再由每一行自己的弹簧
  （`Modifier.lyricRowMotion`）把视觉位置从旧处追上来，按距离错峰 30ms —— 详见 6.3。
  进度条 / 点击歌词行 / 改偏移造成**跨多行跳转**时例外：整段停用逐行弹簧、改由整页
  带明显回弹的弹簧带动（约 0.8 秒冲到最远、最多过冲 160px，约 1.3 秒回到目标附近并停稳），行距全程不变，
  连续多次点击也不会让行挤成一团；相邻 ±1 行仍保留波浪弹簧。歌曲后段列表滚不动时，
  用整页视觉上抬把高亮行补到 24% 焦点位（详见 6.3）。

## 5. 在线专辑封面

本地文件没有内嵌封面时，按「专辑名 + 艺术家（+ 歌名）」联网检索封面并缓存到本机。

### 5.1 触发时机

| 时机 | 行为 |
| --- | --- |
| 界面需要显示某张专辑封面（列表/详情/正在播放）且本地没有内嵌图 | 异步补一张，**不阻塞渲染**，先显示音符占位 |
| 用户点「设置 → 封面 → 补全缺失封面」 | 遍历媒体库，只为缺封面的专辑联网，显示进度条 |
| 已有内嵌封面 / 已有缓存 / 7 天内已确认无匹配 | **一次请求都不发** |

不会在**扫描媒体库**时批量请求 —— 那样几千张专辑会瞬间打爆网络和内存。
播放本身也完全不经过这条链路，封面补全失败不影响任何播放行为。

### 5.2 匹配与优先级

数据源两级，前一档无结果才走下一档：

```
1. QQ音乐   albummid → https://y.gtimg.cn/music/photo_new/T002R500x500M000<albummid>.jpg
2. iTunes   search?term=&entity=album → artworkUrl100 换成 600x600bb
```

- QQ 音乐复用歌词模块已经接好的搜索接口（无需登录），华语/日韩命中率最高；
- iTunes 补 QQ 音乐没有的欧美曲目；
- 两档都失败 → 记负缓存，界面保持占位图。

**打分规则**（`OnlineArtworkClient.scoreMatch`，0-100，低于 60 直接丢掉候选）：

主判据取**歌名与专辑名的较高分**（不是相加 —— 同一张专辑里任何一首歌的封面都对）：

| 条件 | 分值 |
| --- | --- |
| 歌名归一化后完全相同 / 互相包含（两边都 ≥3 字） | 85 / 60 |
| 专辑名归一化后完全相同 / 互相包含 | 80 / 55 |
| 歌手相同 / 互相包含 / 完全无关 | +20 / +14 / **-10** |
| 歌名与专辑名都比不上时的兜底 | 只看歌手：相同 70、包含 62 |

歌名进主判据是关键：**没有专辑标签的文件**只能靠歌名匹配（见 5.6）。

归一化会去掉括号补充信息（`(Live)`、`(Remastered)`）、标点、全角转半角并转小写，
所以「稻香 (Live)」和「稻香」能对上。同名不同歌手的候选会掉到 70 分以下被筛掉，宁缺毋滥。

同一数据源内按分数降序逐个试下载，第一个通过校验的就用。

### 5.3 图片校验

下载后必须同时满足才落盘，否则当作"没找到"：

- HTTP 200 且 content-type 是 `image/*`（缺失时放行）；
- 体积 ≥ 6 KB 且 ≤ 4 MB —— 挡掉 1px 占位图和错误页；
- 魔数匹配 JPEG / PNG / WebP。

这三条是必须的：QQ 音乐对不存在的专辑返回 404，但部分 CDN 会返回 200 + 一张灰色默认图，
不校验就会把灰图当封面缓存下来。

### 5.4 缓存与存储

```
filesDir/online-artwork/
├── <albumId>.jpg      # 封面本体
└── index.json         # 来源、写入时间、体积、最近访问；以及负缓存时间戳
```

- 放 `filesDir` 而不是 `cacheDir`：这是用户可见资产，不该被系统清缓存清掉；
- 上限 **128 MB / 600 张**，超出按最近访问时间 LRU 淘汰（同时删文件）；
- 命中后额外进 `ArtworkStore` 的内存 LRU（10 MB），后续不再读盘；
- 负缓存 **7 天**：确认没有匹配的专辑 7 天内不再请求，避免滑动列表反复打接口；
- 同一专辑同一时刻只允许一个请求（in-flight 去重），全局并发上限 **2**。

读取顺序（`ArtworkStore.artworkBytes`）：内存 → 内嵌封面缓存 → 在线缓存 → 内嵌提取 → null。
所以对 `ArtworkProvider` / Coil / 播放通知都是无感的，它们只看到一个 content:// URI。

### 5.5 加载状态与异常提示

| 情况 | 用户看到 |
| --- | --- |
| 正在联网补图 | 占位音符 + 右下角小转圈（**耗时超过 400ms 才出现**，缓存命中不会闪） |
| 补图成功 | 封面淡入替换占位图（URI 带 `?v=n` 绕过 Coil 的旧缓存） |
| 没有匹配 / 网络失败 | **静默**，继续用占位图，不弹任何错误 |
| 批量补全进行中 | 设置页进度条 +「已检查 12/48，新增 3 张」 |
| 批量补全结束 | 「上次完成：检查 48 张专辑，新增 3 张，无匹配 5 张，失败 0 张」 |
| 开关关闭 | 不再联网，已缓存的封面照常显示 |

批量补全每张之间间隔 120ms，把带宽和 CPU 让给正在解码的音频。

### 5.6 没有 ID3 标签的文件（"获取不了封面"的根因）

手机里从各处下载来的 MP3 经常**只有编码器信息、没有任何 ID3 标签**：

```
$ id3 布拉格广场 - 蔡依林&周杰伦.mp3
TSSE = 'Lavf58.76.100'      ← 只有这个，没有 TIT2/TPE1/TALB，也没有 APIC
```

这时 MediaStore 里标题/艺术家/专辑全是空（`<unknown>`），旧逻辑会遇到两个死结：

1. `AlbumMeta.hasUsableText` 要求「专辑名非空」或「歌名 + 歌手都非空」，
   三个都空 → 直接判定"没有可用信息"，**一个请求都不发**；
2. 就算发了，打分以专辑名为主判据，专辑名空 → 0 分，候选全被丢掉。

现在的处理（`data/FileNameMeta.kt`）：

```
布拉格广场 - 蔡依林&周杰伦.mp3  →  歌名=布拉格广场  艺术家=蔡依林&周杰伦
01. 稻香.mp3                   →  歌名=稻香
稻香 (Live) [320k].mp3          →  歌名=稻香
Stay feat. Justin Bieber.mp3   →  歌名=Stay  艺术家=Justin Bieber
```

- 分隔符要求**两侧有空格**的短横线，不会把 `B-side`、`1979-2000` 拆开；
- 方向判断不了时（`周杰伦 - 稻香` 两边都像人名），两种解释都保留，评分时取更高的那个；
- 猜出来的歌名/艺术家同时用于**列表显示**和**在线歌词**，不再显示"未知曲目 / 未知艺术家"。

**无标签文件的专辑 id**

MediaStore 给这类文件的 `album_id` 往往是 0 或 -1，若直接用它缓存封面，
几百首无标签歌曲会共用同一张图。所以扫描时给它们一个**合成 id = `-trackId`**：

| 场景 | albumId | 取元信息 / 缓存 |
| --- | --- | --- |
| 正常带专辑标签 | MediaStore 的正数 id | 按 `ALBUM_ID` 查、按 id 缓存 |
| 无标签 | `-trackId` | 按 `_ID` 查那一首、按 id 缓存 |

负数 id 用 `== 0L`（而不是 `<= 0L`）判空，所有读取入口（`ArtworkStore`、`OnlineArtworkStore`、
`AlbumArt` 的补全触发）都已同步。

**升级后旧负缓存自动失效**：`index.json` 的 `version` 升到 4，读到旧版本直接丢弃 `misses`，
否则之前那次"没搜到"会让这首歌在 7 天内都不再尝试。

## 6. 显示与歌词设置

设置页 → **正在播放 / 歌词设置**，两项都可持久化（DataStore），改完立即生效、重启保留。

### 6.1 歌曲信息

「正在播放 → 歌曲信息」开关（默认开）。显示方式对齐 RetroMusicPlayer 的 `songInfo`：
**单行小字、水平居中、12sp、次要色、无背景色块**，位置在封面页**歌名 / 歌手下方**。

```
FLAC • 24-bit • 1411 kb/s • 48 kHz
```

顺序固定为 **格式 • 位深 • 码率 • 采样率**，缺哪项就跳过哪项（不留占位）。分隔符是 ` • `（U+2022），
位深写成 `24-bit`、码率单位 `kb/s`——全部照搬 Retro 的 `getSongInfo()`。

| 属性 | 值 |
| --- | --- |
| 字号 | 12sp（`bodySmall`，`letterSpacing = 0`） |
| 颜色 | `onSurfaceVariant` 80%（≈ Retro 的 `textColorSecondary`） |
| 对齐 | 居中，`maxLines = 1` + `ellipsize = end` |
| 内边距 | 水平 16dp、垂直 8dp |

高度是固定的（12sp 行高 + 16dp padding），内容长短不会让上下元素挪位；关掉开关只是少这一行。

| 项 | 来源 | 说明 |
| --- | --- | --- |
| 格式 | 文件后缀 → MIME | 后缀写法用户更熟（`mp3`/`flac`/`m4a`） |
| 位深 | `MediaFormat.KEY_BITS_PER_SAMPLE`（12+）→ 读文件头 | **只有无损格式有**（FLAC / WAV / AIFF），有损格式自动省略 |
| 码率 | `MediaFormat.KEY_BIT_RATE` → 体积÷时长估算 | 估算值前加 `≈`，例如 `≈1411 kbps` |
| 采样率 | `MediaFormat.KEY_SAMPLE_RATE` | 44100 显示为 `44.1 kHz` |

**位深怎么来的**

`MediaExtractor` 读容器头（毫秒级，不读整个文件）。Android 12+ 有 `KEY_BITS_PER_SAMPLE`；
拿不到时读文件前 64 KB 自己解析，这是最可靠的一路：

| 格式 | 位置 |
| --- | --- |
| FLAC | 第一个 metadata 块 `STREAMINFO`，第 12/13 字节里 5 bit 的 `位深-1` |
| WAV / RF64 | 遍历 RIFF 块找到 `fmt `，数据偏移 14 的 16 位小端整数 |
| AIFF | `COMM` 块，数据偏移 6 的 16 位大端整数 |

MP3 / AAC / Vorbis / Opus 解码后统一是浮点，谈「多少 bit」没有意义，所以这些格式**不显示位深**
—— 宁可少一项，也不要显示一个会误导人的数字（比如把 MP3 标成 16 bit）。

**码率缺失时怎么算**

FLAC、部分 WAV 的容器头里没有 `KEY_BIT_RATE`（无损是恒定质量 VBR，没有固定码率）。
这时用 `体积 × 8 ÷ 时长` 估算平均码率，**显示时不加任何标记**，和解析器给出的码率长得一样：

```
52,912,500 B × 8 ÷ 300 s = 1411 kb/s   ← 典型 16bit/44.1kHz 双声道 FLAC
```

估算结果落在 16 ~ 20000 kbps 之外就直接丢弃（防止读错文件头闹出天文数字）。

- 结果按 trackId 进 LRU（48 首），来回切歌不重复解析；解析在 IO 线程，异常全部吞掉。
- 任一字段缺失只省略该字段；四项全无则整行不渲染（不留空行）。
- 这行信息只是锦上添花，**解析失败绝不影响播放**。

### 6.2 歌词设置

| 参数 | 范围 | 默认 | 效果 |
| --- | --- | --- | --- |
| 歌词字号 | 0.8× ~ 2.8×，步进 0.05（41 档） | **1.2×** | 同时缩放 `fontSize` 与 `lineHeight`，行高不会挤在一起 |
| 上下间距 | 2 ~ 24 dp，步进 2 dp（12 档） | **8 dp** | 歌词行垂直内边距；对齐 MeiloX 行内上下 8dp |
| 歌词时间偏移 | −5.0 ~ +5.0 秒，步长 0.5 秒 | **0 秒** | 正数 = 歌词延后，负数 = 歌词提前；点击歌词行 seek 时会自动扣除偏移 |

> 默认值迁移（`SETTINGS_SCHEMA = 5`）：字号仍是旧默认（1.0× / 1.75×）或从未写过的，升级后改为 1.2×；间距仍是旧默认（9dp / 4dp）或从未写过的，升级后改为 8dp；用户自选的其他值保留。
> schema 2→3 会把首页专辑样式一次性恢复为默认的「方形卡片」（2.14.6 修复旧数据停在彩色卡片的问题），之后用户仍可在设置里重新选择。

- 两个滑块下方有**实时预览**：两句歌词，当前行按真实样式（字号、间距、主色、半粗）渲染，
  调参数时不用来回切页面。
- **高亮色自动跟随播放控件主色**：`LyricsContent` 不硬编码 `colorScheme.primary`，
  而是接收 `accent` 参数；本版本传的是封面取色得到的 `RetroColors.accent`（就是播放键和进度条的底色）
  —— 换一张封面，歌词高亮色也跟着换，永远和播放键同色。
- 点击歌词行的瞬亮柔光也用的是同一个 accent，不会出现"两种高亮色"。

### 6.3 焦点行滚动与层级

歌词不是「整块滚动」，而是**布局瞬移 + 每一行各自用弹簧追上去**。

| 环节 | 实现 |
| --- | --- |
| 焦点位置 | 视口高度的 **24%**（`lyricFocusOffsetPx`），不是正中 |
| 布局移动 | 相邻行换行：`lyricScrollDeltaPx(item.offset, focusOffsetPx, desired)` = **顶部 contentPadding + item.offset − 焦点位置**（`LazyListItemInfo.offset` 不含 contentPadding，不能直接用 `offset − 焦点位置`），用 `dispatchRawDelta` 瞬移，最多两轮纠位确认；跨多行走整页弹簧（见下一行） |
| 视觉移动 | 每行自己的 `Modifier.lyricRowMotion`：读本行布局偏移，用闭式弹簧把 `translationY` 从旧位置收到 0 |
| 错峰 | 距焦点行每远一行延后 **30ms** 启动，换行时是一道自上而下的波浪 |
| 弹簧 | 质量 .9 / 阻尼 15 / 刚度 90；闭式解，60Hz 与 120Hz 轨迹一致；重定向时继承速度，不顿一下 |
| 手动拖动 | 拖动期间直接跟手，松手 **2 秒**后才回到当前行 |
| 大跨度跳转 | 焦点一次跨 **>1 行**（进度条、点击歌词行、改偏移）视为跳转：经 `settledFocusIndex` 判定，整段停用行弹簧（`focusJump`），改为整页弹簧。`spring(stiffness=36, damping=按过冲反算)`：过冲 = min(距离 × 10%, 160px)，约 0.8 秒冲到最远、约 1.3 秒回到目标附近，之后只有很小余摆。逐帧把总位移交给 `dispatchRawDelta`，滚到列表边界后的剩余量与过冲交给整页视觉上抬 `endLift`，因此过冲不会被滚动边界夹掉；连续快速点击会取消前一次动画，从当前画面接续同一套弹簧 |
| 屏外目标估算 | 目标行不在视口时用 `lyricEstimatedDeltaPx`：以**第一个可见行的真实 `offset`** 为基准按平均行高外推。不能用 `firstVisibleItemScrollOffset`（第一行部分滚出时它可能为 0，曾多估 424px 把目标甩过头）；估算误差最多两轮 240ms 短缓动按真实偏移收尾 |
| 尾部补偿 | 底部只留 56dp 最小留白后，歌曲后段列表会提前滚到底、高亮行到不了 24%。自动定位完成后用 `lyricEndLiftPx` 计算还差的像素并把整张列表视觉上抬（`endLift`，`offset` 绘制层，不改滚动边界）；手动拖动 / 松手等待回正时动画回 0，避免大片空白 |

**为什么不用 `animateScrollToItem`**

它把整个列表当成一个刚性块平移、默认弹簧很硬（实测约 0.2 秒完成），而且有过冲时会直接被滚动
边界夹掉，歌曲后段看起来「一下子停住、没有弹簧」。正常换行改用「布局先跳、每行再追」之后，
无论跨多远起落手感一致，而且天然产生波浪；大跨度跳转则用自定义的整页慢弹簧（见上表），
过冲部分交由 `endLift` 承担，所以中段和尾段都有同样的回弹。

**层级**

| 项目 | 焦点行 | 其它行 |
| --- | --- | --- |
| 缩放 | 1.0 | **0.98**（只缩别人，不放大自己） |
| 透明度 | 1.0 | 0.24 起，每远一行 −0.025，下限 0.13 |
| 模糊 | 无 | 距焦点 ≥2 行才模糊，半径 `(2 + 距离) × 40%` dp |
| 字重 | SemiBold | Normal |

缩放只作用在 `graphicsLayer`，不参与测量：`LazyColumn` 的行高、行距、相邻行位置全都不变，
所以既不会重排，也不会因为放大把相邻行挤开。

**为什么是「缩小别人」而不是「放大自己」**

放大焦点行会改变这一行在 `LazyColumn` 里的**测量高度**，列表必须重新布局 —— 换行时就会顿一下、
甚至跳行。缩小其它行时所有行尺寸始终一致，布局完全不动，只有绘制矩阵在变。

> 参考实现：[Kifranei/Halcyon](https://github.com/Kifranei/Halcyon)（Apache-2.0）的
> `ReferenceLyricMotion.kt` 与 `AppleMusicLyricsView.kt`。本仓库的 `ui/components/LyricFocusMotion.kt`
> 是移植版本，曲线、弹簧参数与层级数值与上游一致；纯逻辑部分有 `LyricFocusMotionTest`（17 项）覆盖。

### 6.4 持久化

| 设置 | DataStore key | 类型 |
| --- | --- | --- |
| 歌曲信息 | `show_track_info` | Boolean |
| 歌词字号 | `lyric_font_scale` | Float |
| 上下间距 | `lyric_spacing` | Int |

三个值都在 `AppSettings` 里，随 `settings` Flow 一起下发；通过
`LocalShowTrackInfo` / `LocalLyricFontScale` / `LocalLyricSpacing` 三个 CompositionLocal 传给 UI，
所以列表项、播放页、设置页预览用的是同一份状态，不会出现两处不一致。
写入时会 `coerceIn` 到合法区间，避免历史脏数据把界面搞坏。

### 6.5 播放速度、均衡器、图标切换与备份

| 模块 | 实现要点 |
| --- | --- |
| 播放速度与音调 | `SettingsRepository` 保存 `playbackSpeed`（0.5–2.0，步进 0.05）与 `playbackPitchSemitones`（-6~+6）；`PlayerManager.setPlaybackParameters` 应用 `PlaybackParameters(speed, semitonesToPitch)` 并写入 `PlayerUiState`；`PlaybackSpeedDialog` 提供速度 / 音调滑杆、快捷档、重置与完成 |
| 均衡器 | `EqualizerPresets` 定义 5 段中心频率（60 / 230 / 910 / 3600 / 14000 Hz）与 7 个预设；`EqualizerController` 使用系统 `Equalizer`，由 `PlaybackService` 创建并设置 AudioSessionId 后按设置应用增益；不支持或蓝牙设备静默降级，不阻断播放；手动拖动滑杆会切到「自定义」 |
| 应用图标切换 | 4 个 launcher `activity-alias`（`IconBlue` / `IconPurple` / `IconDark` / `IconMono`），`MainActivity` 为 `exported=false`、`launchMode="standard"`。切换时先启用目标 alias，用 `NEW_TASK｜MULTIPLE_TASK` 新建以目标 alias 为根意图的任务，250ms 后再禁用旧 alias；`pendingTarget` 防止新任务启动时重复触发。**不要改回 `singleTop`**：它会忽略 `MULTIPLE_TASK` 并复用到旧任务，旧 alias 被禁用后任务被系统移除，看起来像闪退回桌面 |
| 备份与恢复 | `BackupRepository` 输出 JSON（`format=melody-backup`、`version=1`），包含全部 `AppSettings`、歌单、收藏、播放统计与手动歌词；`BackupSettingsScreen` 用系统文件选择器导出 / 读取，恢复确认弹窗展示数量并提供合并恢复（去重）或覆盖恢复；恢复后刷新主题、语言与媒体库；不包含音乐文件与封面缓存，也不上传 |
| 通知栏按钮 | `PlaybackService` 通过 `MediaSession.setCustomLayout` 下发随机与收藏两个 `CommandButton`；`onCustomCommand` 收到 `TOGGLE_SHUFFLE` 时调用 `PlayerManager.toggleShuffle()`（真实重排队列，不直接改 ExoPlayer shuffle），收到 `TOGGLE_FAVORITE` 时调用 `FavoriteRepository.toggle`；`observeNotificationControls` 监听播放器状态、收藏集合与语言设置，刷新图标（`ICON_SHUFFLE_OFF/ON`、`ICON_HEART_UNFILLED/FILLED`）与文案；`DefaultMediaNotificationProvider.setSmallIcon(R.drawable.ic_notification)` 替换小图标；纯状态逻辑在 `NotificationControls.kt`。Android 13+ 媒体控件最多 5 个动作位，播放/暂停、上一曲、下一曲占 3 个，两个自定义按钮在展开卡片显示；队列不放进通知栏 |
| MD3 弹层 | 新增共享 `ui/components/Md3BottomSheet.kt`：外观使用 `BottomSheetDefaults`（28dp 顶部圆角、官方 `DragHandle()`、`ContainerColor`、`ScrimColor`、`Elevation`）；手势使用 `AnchoredDraggableState` 三锚点（Hidden / PartiallyExpanded / Expanded），MD3 的 56dp 位置阈值、125dp/s 速度阈值、300ms FastOutSlowIn 回弹；`NestedScrollConnection` 让内容滚动与弹层拖动协作（折叠时上滑先拉起弹层，展开后内容滚动，到顶继续下滑收回 / 关闭）；支持自定义折叠高度与 `expandable = false` 固定高度；全屏顶部停在状态栏下沿；关闭动画完成 / 拖出到 Hidden 时回调 `onDismissRequest` |
| 更新日志弹层 | `ui/components/ChangelogSheet.kt` 基于 `Md3BottomSheet`：`CHANGELOG_COLLAPSED_HEIGHT_FRACTION = 0.50f`（默认 50% 屏高），上滑可展开到状态栏下沿且不覆盖状态栏；去掉右上角关闭按钮，点空白遮罩 / 返回键 / 按住手柄或列表下拉关闭；标题固定、内容滚动；`changelogEntries` 直接内置 2.18.2～2.6.1 更新内容与中英文条目，按 `AppLanguage.currentTag` 的 `zh*` 选中文、其它语言显示英文；`AboutScreen` 的「更新日志」通过 `onOpenChangelog` 打开同一个 `ChangelogBottomSheet`，不再打开 `RELEASES_URL`；`AppRoot` 在设置与权限就绪后读取 `SettingsRepository.lastSeenVersionCode()`，用 `shouldShowChangelogOnLaunch(BuildConfig.VERSION_CODE, lastSeen)` 判断（当前版本号大于上次已读，首次安装 0 也触发，debug 构建不弹），先写入当前版本号再弹出，同版本后续启动不再弹 |
| 播放队列弹层 | `ui/components/QueueSheet.kt` 基于 `Md3BottomSheet(expandable = false)`，`QueueCollapsedTopInset = 42.dp` 固定露出约 9 行；保留左侧 48dp 手柄拖动排序、边缘自动滚动、随机 / 删除 / 点选跳播；列表到顶继续下拉 / 按住手柄下拉关闭 |
| 首屏记忆 | `SettingsRepository` 新增 `last_tab_route` 与 `lastTabRoute()` / `setLastTabRoute()`；`AppRoot` 启动时读取并校验为合法底部标签（For you / 歌曲 / 专辑 / 艺术家 / 歌单）后作为 `NavHost` 的 `startDestination`，`navigateTab` 时写入 |

### 6.6 2.16.1 交互与取色细节

| 模块 | 实现要点 |
| --- | --- |
| 圆形主题进度环拖动 | `PlaybackLayouts.kt` 的 `CircleVinyl` 在进度环带（32dp 触控带）上挂 `pointerInput`：`ringProgressAt` / `ringProgress(dx, dy)` 把触点角度换算成 0~1 进度（12 点钟方向为 0、顺时针递增）；拖动时只更新本地预览进度并把圆点半径放大到线宽的 1.6 倍（静止时为 1.1 倍），松手才调用 `actions.seekToKeepingPlayState(ms)`；中心区域不拦截，仍可左右滑动切页。`PlayerManager.seekToKeepingPlayState` 记录 `playWhenReady`，seek 后若原本在播放立即 `play()`，原本暂停则保持暂停 |
| 收听统计「今日」 | `data/PlayStatsAnalytics.kt` 新增 `TodayStats(plays, listenedDurationMs, uniqueTracks)` 与 `today(tracks, events, now, zone = default)`，按本地日历日过滤当天事件并累加实际收听时长；`StatsScreen` 的 `TodayCard` 直接复用 `SummaryCard`，三张卡放在 `Row(Modifier.height(IntrinsicSize.Min))` 中并 `fillMaxHeight()` 保证等高，标签为「今日播放次数 / 今日收听时长 / 今日听过的曲目」 |
| 柱状图 0.3 秒长按 | `StatsScreen` 不再用 `awaitLongPressOrCancellation`（系统约 0.5 秒），改为 `BAR_LONG_PRESS_MS = 300L` 自定义计时：按下时 `scope.launch { delay(300); selected = ... }`，未满 300ms 移动超过 touch slop 就取消计时并交给页面滚动；整个手势**全程不消费任何触摸事件**，所以普通上下滑、以及长按出提示后继续上下滑都能让 `LazyColumn` 正常滚动，同时收起提示；长按后横向移动则更新选中的柱子 |
| 随机播放按钮与随机首曲 | `QueueLogic.shuffleStartIndex(size, random)` 每次点击随机挑一首作为起始下标；`AppRoot` 的 `shufflePlay` 用它调用 `PlayerManager.playQueue(tracks, index, shuffle = true)`，`shuffledOrder` 把被选中的曲目排在最前、其余随机且一轮不重复；`SongsScreen` 的悬浮按钮改为 `FloatingActionButton` 纯图标（无文字，contentDescription「随机播放」；M3 默认形状为 16dp 圆角方形），底色 / 前景色取当前播放曲的 `rememberRetroColors(albumId).accent / onAccent`，无播放时回退 `primary / onPrimary` |
| 封面取色防闪蓝 | `RetroColors.kt` 维护 `artworkAccentCache`（按 albumId，上限 256）与 `lastExtractedAccent`；`rememberRetroColors` 用 `loaded` 区分「取色中 / 已确认无封面」：取色中优先用上一次成功取到的颜色，冷启动首帧用中性 `surfaceContainerHigh` 兜底，已确认无封面才回退主题 `primary`；`AppRoot` 的 `playQueue` / `shufflePlay` 在切歌前先 `preloadArtworkAccent(context, albumId)`（IO 线程提取并写入缓存），因此点随机播放时迷你播放器直接显示新封面色，不再闪一帧蓝色 |

### 6.7 2.17.0 改动：上次播放续播、睡眠定时增强与主色修复

> 以下改动自 **2.17.0**（versionCode 60）起发布；数据层、定时纯逻辑、播放层接线、设置 / 播放页 UI 与 i18n 文案均已完成，全量单测 510 项 / 43 类通过。

| 模块 | 实现要点 |
| --- | --- |
| 续播快照模型与恢复纯逻辑 | `playback/PlaybackSession.kt`：`PlaybackSession(trackIds, shuffleOrder, shuffleEnabled, currentBaseIndex, positionMs, repeatMode)`，`trackIds` 是未随机的基准队列（顺序保存、允许重复），`shuffleOrder` 是随机开启时实际播放顺序对基准下标的排列；`encodePlaybackSession` / `decodePlaybackSession`（JSON `version=1`，非法 / 空 / 版本不符返回 null；`shuffleEnabled` 为真时 `shuffleOrder` 必须是完整排列，否则关闭随机并丢弃顺序）；`restorePlaybackSession(session, libraryTracks)` 按当前曲库过滤：已不存在的曲目丢掉、当前曲被删时回退到其后第一首可用曲（没有则最后一首可用曲）、随机顺序同步重映射、进度夹到当前曲时长、`repeatMode` 夹到 0..2，返回 `RestoredPlayback(baseTracks, shuffleOrder, shuffleEnabled, currentVisibleIndex, positionMs, repeatMode)` |
| 续播快照持久化 | `playback/PlaybackSessionStore.kt`：独立 DataStore 文件 `playback_session`（与设置 `melody_settings` 分开），单键 `session` 存 JSON；`load` 无记录 / 损坏 / IO 失败返回 null，`save` / `clear` 失败静默忽略；**快照不进入 `BackupRepository` 的备份 JSON**，也不随「备份与恢复」导入 / 导出 |
| 续播开关与接线 | `SettingsRepository` 新增 `resume_playback`（`AppSettings.resumePlayback`，Boolean 默认 true；`setResumePlayback`），随设置流下发；`BackupRepository` 的备份设置新增 `resumePlayback` 键，旧备份缺键按默认 true；设置 → 播放（`PlaybackSettingsScreen`）新增「上次播放」分组与「记住上次播放」开关，摘要「重新打开 App 时恢复上次的歌曲、播放队列与进度，不会自动播放」。`PlayerManager` 已接入：`restoreLastSession(libraryTracks)` 每次进程启动只尝试一次，要求播放器已连接、当前没有正在使用的队列且播放器无媒体项、曲库非空（曲库为空的启动不触发，避免误清已存会话）；恢复用 `setMediaItems(..., positionMs)` + `prepare()`，**不调用 `play()`**，停在保存的进度并保持暂停，也不记录播放历史 / 播放次数；会话曲目全部失效时清掉无用会话。`setResumePlaybackEnabled(enabled)` 关闭时清空已保存会话并停止写入、重新开启时立刻补写当前现场；`persistSessionFrom` 在状态同步时写入（队列、随机顺序、当前曲、循环模式、进度），播放中每约 5 秒补写一次进度（`SESSION_PROGRESS_SAVE_INTERVAL_MS`），队列 / 模式相同且进度差 < 500ms 时跳过去重；写入经 `Mutex` 串行化，失败静默。`AppRoot` 在 `settingsLoaded` 后下发 `setResumePlaybackEnabled`，并在设置 / 权限 / 媒体库非空且加载完成 / 播放器已连接后调用 `restoreLastSession(library.tracks)` |
| 睡眠定时模式与淡出纯逻辑 | `playback/SleepTimer.kt`：`SleepTimerMode` 顺序为 OFF / MINUTES_15 / MINUTES_30 / MINUTES_60 / CUSTOM / END_OF_TRACK / END_OF_QUEUE；`SLEEP_CUSTOM_MINUTES_MIN = 1`、`MAX = 720`、默认 45；`select(mode, nowMs, customMinutes = 0)`（CUSTOM 传 0 用默认 45，其它越界夹到 1~720）；`onTrackFinished()` 只收尾 END_OF_TRACK，`onQueueFinished()` 只收尾 END_OF_QUEUE；`SLEEP_FADE_OUT_MS = 10_000L`，`sleepFadeVolume(remainingMs)` 在最后 10 秒线性从 1f 到 0f（剩余 ≥ 10 秒为 1f、≤ 0 为 0f）；`SleepTimerState.isCountdown` / `fadeVolume`（倒计时模式按剩余时间给系数，非倒计时恒 1f）；`queueRemainingMs(durations, currentIndex, positionMs)` 计算播到队列末尾的剩余时长（未知时长 / 非法下标返回 null） |
| 睡眠定时弹窗 | `ui/components/SleepTimerDialog.kt`：列表顺序同上；「自定义时长…」打开嵌套输入框（标题「自定义睡眠定时」、标签「分钟」、默认 45 或当前合法值、仅数字最多 4 位、校验 1~720，非法时提示「请输入 1~720 之间的分钟数」且「确定」不可点；「取消」/ 点外部 / 返回只关这一层），确定后 `onSelectCustom(minutes)` 并关闭两层，由调用方选中 `CUSTOM`；普通模式选中即 `onSelect` 并关闭；弹窗内容可纵向滚动，矮屏 / 横屏不裁掉选项 |
| 睡眠定时播放层接入 | `PlayerManager.sleepTargetVolume` 覆盖**全部模式**：15 / 30 / 60 分钟与自定义模式用 `SleepTimerState.fadeVolume`（按剩余时间），`END_OF_TRACK` 按「当前曲时长 - 当前进度」，`END_OF_QUEUE` 用 `queueRemainingMs`（当前曲到队列末尾的剩余时长，且可见队列时长与播放器媒体项数量一致时）；**时长未知时返回 1f、不淡出**；单曲循环下队列不会前进，「播完当前队列」改为当前曲播完即结束（`atQueueEndForSleepTimer` 把 `REPEAT_MODE_ONE` 视为队列终点，`sleepTargetVolume` 同步按当前曲剩余时长淡出）。`applySleepTimerOutputs` 在音量变化 ≥ 0.005f 时直接调 `MediaController.setVolume`（Media3 1.4.1 的默认 player command 已允许，0~1 夹取），并用 `PAUSE_AT_END_COMMAND` 控制曲末暂停（`END_OF_TRACK` 开启；`END_OF_QUEUE` 仅在队列最后一项开启，单曲循环恒开启）。收尾由三路冗余触发：`onPlayWhenReadyChanged(false, END_OF_MEDIA_ITEM)`、`onPlaybackStateChanged(STATE_ENDED)`、ticker 的 `maybeFinishSleepTimerAtTrackEnd`。`setSleepTimer(mode)` / `setSleepTimerCustom(minutes)`（`CUSTOM`，越界夹取），取消 / 切换时立即 `force` 下发新目标（关闭即恢复 1f）。定时到点 / 曲终 / 队列结束后由 `resetSleepOutputsAfterFinish` 恢复音量 1f 并关闭曲末暂停；控制器重连后清空已下发记录并重新同步当前目标音量与曲末暂停。`togglePlayPause` 在 `STATE_ENDED` 时先 `seekTo(0, 0L)` 再播放，队列播完后按播放可从头重播；`NowPlayingScreen` / `SettingsScreen` 通过 `PlayerActions.setSleepTimerCustom` 接线。`PlaybackService` 无需新增音量命令（仅沿用既有 `PAUSE_AT_END` / `TOGGLE_SHUFFLE` / `TOGGLE_FAVORITE` 自定义命令） |
| 激活态控键主色 | `PlaybackControls.kt` 的 `buildPlaybackPalette` 默认主题分支 `activeActionTint` 由 `scheme.primary`（主题蓝）改为封面强调色 `accent`，睡眠定时 / 倍速 / 收藏激活态与封面主色一致（纯色主题仍用底色墨色保证对比度）；`QueueSheet.kt` 的激活随机开关、当前曲高亮底色 / 拖动手柄 / GraphicEq / 歌名 / 「正在播放」与拖动浮层底色改用 `rememberRetroColors(state.current?.albumId)` 的 `accent`（无当前曲回退主题主色）。`PlaybackAppearanceLogicTest` 覆盖「激活态操作按钮跟随封面强调色而非主题蓝」 |

### 6.8 2.18.0 改动：逐字歌词、播放模式按钮、默认字号与开源致谢

| 模块 | 实现要点 |
| --- | --- |
| 逐字解析与模型 | 新增 `data/lyrics/` 下的 `TtmlParser`、`YrcParser`、`QrcParser`、`KrcParser`、`EnhancedLrcParser` 与 `WordLyricModels`；`LyricRepository.parseAny` 顺序为 TTML → KRC → YRC → QRC → 增强 LRC → 普通 LRC；逐字结果写 `Lyrics.words` 并带 `hasWordTiming` |
| 加密歌词 | `KrcCrypto`（`krc1` 循环 XOR + zlib，纯 Kotlin Base64）用于在线与手动导入的加密 KRC；`QrcCrypto`（QQ 定制 3DES-EDE + zlib，参考 jixunmoe-go/qrc / MIT）用于在线 QQ QRC 的十六进制密文；手动导入的本地加密 QMC1 `.qrc` 暂不支持 |
| 在线逐字源 | `AmllTtmlClient`（AMLL TTML DB 直连 + AMLL Hub 搜索兜底）、`NeteaseYrcClient`（网易云 YRC）、`QqQrcClient`（QQ QRC）、`KugouKrcClient`（酷狗 KRC）；`WordLyricClient.fetch` / `searchCandidates`；缓存后缀 `ttml / yrc / qrc / krc`，负缓存 `amll2-miss / yrc-miss / qqqrc-miss / kugou-miss`（TTL 7 天） |
| 加载链与缓存 | `LyricRepository.load`：手动 → 内存逐字 → 同名本地文件（`.lrc/.ttml/.yrc/.qrc/.krc/.txt`）→ 内嵌（逐字直接返回，行级作 quickLine）→ 逐字磁盘缓存 → 快速行级先 `onPartial` 显示 → 在线逐字与行级并行；逐字结果持久化并删除旧行级缓存，行级回退绝不删除已有逐字缓存；`forceRefresh` 绕过缓存与负缓存 |
| 搜索面板 | `LyricsSearch` 并行搜索 QQ 行级、LRCLIB 与四个逐字源，`LyricsCandidate` 增加 `hasWordTiming`；排序为逐字优先 → 匹配分 → 逐字来源优先级（AMLL 0 / 网易云 1 / QQ QRC 2 / 酷狗 3）→ 时长差；`LyricsSearchSheet` 显示「逐字 / 行级 + 来源 + 时长」，点选保存为手动歌词 |
| 无感替换与逐字渲染 | `NowPlayingScreen` 的 `key(current.id)`、`LyricUpgradeState` / `heldKaraokeIndex`、`Crossfade(300ms)` 保留行级整行高亮到下一句；`KaraokeLyricText` 使用 `BoxWithConstraints` + `rememberTextMeasurer()` 同步测量，首帧无整行高亮闪；`LyricUpgradeState` 逻辑在 `KaraokeLyricLogicTest` 覆盖 |
| 播放模式四态 | `playback/PlaybackMode.kt`：`ORDER / LOOP_ALL / LOOP_ONE / SHUFFLE`，`next()` 顺序播放 → 列表循环 → 单曲循环 → 随机播放，`of(shuffle, repeatMode)` 反推；`PlayerManager.cyclePlayMode()` 同步 ExoPlayer shuffle / repeatMode；`PlaybackControls` 三种 TransportStyle 统一使用新按钮、图标与 `AppLanguage.translate` Toast；`PlaybackModeTest` 覆盖 |
| 默认歌词字号迁移 | `SettingsRepository`：`DEFAULT_LYRIC_FONT_SCALE = 1.2f`、`SETTINGS_SCHEMA = 5`，`isLegacyDefaultFontScale` 将旧默认 1.0 / 1.75 迁移到 1.2，用户自选其它值保留；`LyricLayout.MAIN_FONT_SP = 19.2f`；`LyricDefaultsMigrationTest` 与 `LyricLayoutSpecTest` 覆盖 |
| 关于页开源致谢 | `AboutScreen` 新增「开源致谢」分组，条目整行可点击打开对应 GitHub 仓库；保留 RetroMusicPlayer、Halcyon，补充 MeiloX、accompanist-lyrics-ui、jixunmoe-go/qrc、Jetpack Compose、Media3、Coil、AMLL Hub、AMLL TTML DB、LRCLIB；移除旧的不可点击 `CreditItem`；7 套 `assets/i18n/*.json` 从 2.17.0 的 569 键增至 586 键（逐字歌词 4 键 + 播放模式 3 键 + 关于页致谢 10 键） |

> 逐字歌词覆盖率实测（JVM 探针直接调用生产客户端链）：21 首去重样本中排除「童话镇」后 **20/20 命中真实逐字歌词**——AMLL TTML 6 首、网易云 YRC 9 首、QQ QRC 5 首，单首约 1.5–5.2 秒；「童话镇」未命中真实逐字源，按验收口径排除。探针运行于收尾两处补丁（`amll2-miss` 负缓存改名、内嵌行级作 quickLine）之前；之后已重跑全量单测与模拟器验证，但**未重跑这 20 首探针**。

### 6.9 2.18.1 修复：逐字歌词与手动导入的多语言翻译

补齐 2.18.0 新增的 26 条用户可见文案在 7 套 `assets/i18n/*.json` 中的译文（586 → 612 键）：逐字歌词来源标签（AMLL 逐字歌词 / 网易云 YRC / QQ QRC / 酷狗 KRC / 网易云 / 酷狗）、请求超时 / 失败提示、歌词搜索失败提示与手动导入文件校验提示；模板占位符（`$code`、`$name`、`${throwable.javaClass.simpleName}`、`${exception.javaClass.simpleName}`）保持原样。`ChangelogSheet` 顶部新增 2.18.1 中英条目，`ChangelogSheetTest` 最新版本断言更新为 `2.18.1`；`build.gradle.kts` versionCode 62 / versionName 2.18.1。`verify.py` 每语言缺失从 116 降到 90（余下 83 条为 ChangelogSheet 设计内硬编码、7 条为 `AmllTtmlClient` 匹配正则，均非用户可见词条）；用户可见词条缺失为 0，模板 / 换行 / 片段 / 占位符错误为 0。无其他功能变更。

### 6.10 2.18.2 改动：检查更新时弹出更新内容

| 模块 | 实现要点 |
| --- | --- |
| Release 正文 | `data/UpdateChecker.kt` 的 `UpdateInfo` 新增 `releaseNotes`：`parseLatestRelease` 读取 GitHub API 的 `body` 并 `trim`，缺失 / 为空 / 非字符串时为空字符串；`parseReleasePageUrl`（API 被限流时的跳转页兜底）不带正文。 |
| 发布说明解析 | 新增 `data/ReleaseNotes.kt`：`ReleaseNotesParser.parse(body)` 输出 `ReleaseNoteBlock`（`Heading` / `Bullet` / `Paragraph`）列表。优先只取 `## ...更新`（或 update / what's new）小节；没有该小节但有其它小标题时，排除安装 / 下载 / 文档 / 致谢 / 许可等附加小节；整段纯文本无小标题时按段落解析。清理行内 Markdown（粗体、斜体、行内代码、链接、图片），`-`/`*`/`+` 与有序列表统一成条目，`###` 作为小标题，引用前缀与分隔线忽略；空正文或只有附加小节时返回空列表（弹层显示兜底说明）。 |
| 更新弹层 | 新增 `ui/components/UpdateAvailableSheet.kt`：复用更新日志的 `Md3BottomSheet`（`zIndex(21f)`，默认露出 50% 屏高，上滑至状态栏下沿，遮罩 / 返回键 / 下拉关闭）；标题「发现新版本 vX」与底部「前往下载」按钮固定，中间 `verticalScroll` 展示解析后的发布说明。内容层按弹层当前可见高度（`scope.fullHeightPx - scope.offset - 48dp 拖动手柄`）动态定高，所以折叠态按钮也贴在屏幕底部；下载按钮含导航栏内边距，空正文时显示兜底文案。 |
| 关于页与导航 | `AboutScreen` 增加 `onUpdateAvailable: (UpdateInfo) -> Unit`，手动检查发现新版本时先记录检查结果再回调；移除行内单独的「前往下载」按钮，检查更新行仍显示「发现新版本 vX」。`AppRoot` 持有 `availableUpdate` 状态并在最外层 Box 渲染 `UpdateAvailableBottomSheet`；点击「前往下载」用 `ACTION_VIEW` 打开 `releaseUrl`（为空回退 `UpdateChecker.LATEST_RELEASE_PAGE_URL`），打开成功后关闭弹层。 |
| 测试与文案 | 新增 `ReleaseNotesTest`（9 项），`UpdateCheckTest` 24 → 27 项（正文解析、缺失 / 空 / 非字符串、跳转页兜底无正文）；7 套 `assets/i18n/*.json` 新增 1 条兜底文案（612 → 613 键，覆盖 zh-TW / en / ja / ko / es / fr / de）。`build.gradle.kts` versionCode 63 / versionName 2.18.2；`ChangelogSheet` 新增 2.18.2 中英条目，`ChangelogSheetTest` 最新版本断言改为 `2.18.2`。 |

### 6.11 2.19.0 改动：播放页操作按钮自定义

> 2.19.0（versionCode 64）新增：播放页操作按钮从 3 个补齐为默认 5 个并支持自定义，动作池 10 个。2.19.0 在 2.18.2 基础上仅新增本功能，其余行为不变。

| 模块 | 实现要点 |
| --- | --- |
| 数据与持久化 | 新增 `data/PlayerActionButtons.kt`：`PlayerActionButton` 枚举 10 个动作（`sleep_timer` / `speed_pitch` / `equalizer` / `favorite` / `playlist_add` / `track_details` / `share_audio_file` / `share_song_info` / `play_next` / `add_to_queue`），`DEFAULT_IDS` 默认 5 个顺序为睡眠定时 → 倍速与音调 → 均衡器 → 收藏 → 添加到歌单；`MAX_SLOTS = 5`；纯逻辑 `sanitize`（去重、去未知、截断到 5）/ `decode`（损坏 JSON 回退默认）/ `encode` / `sanitizeIds` / `replace`（替换成已占用动作时两者互换）/ `removeAt`（可减到 0）/ `add`（未满 5 才可加，重复返回原列表）/ `move`（拖动跨槽）/ `available`（未使用动作）/ `reset`。`SettingsRepository` 新增 `AppSettings.playerActionButtons`（默认 `DEFAULT_IDS`）、DataStore 键 `player_action_buttons`、`setPlayerActionButtons`；`BackupRepository` 备份 JSON 新增字段 `playerActionButtons`，旧备份缺字段按默认 5 个、非法值经 `sanitize` 清理。 |
| 播放页操作行 | `ui/components/PlayerActionMeta.kt`：动作到文案 / 图标 / 激活图标的映射（`playerActionLabel` / `playerActionIcon` / `playerActionActiveIcon`，睡眠定时用 Bedtime 空心 / 实心）。`ui/components/nowplaying/PlaybackControls.kt` 的 `PlaybackActionRow` 改为按传入的 `List<PlayerActionButton>` 渲染：空列表整行隐藏；`BoxWithConstraints` + `playbackActionRowMetrics(count, widthDp, preferredGapDp, preferredPaddingDp)` 自适应——1–4 个维持原 24dp 图标间距与留白，5 个保持 48dp 触控区、窄屏先收间距（下限 8dp）再收留白（下限 4dp，360dp 内宽 296dp 时 gap 8dp / padding 12dp）。按钮按动作取激活态（均衡器开启用 `palette.activeActionTint`）。 |
| 12 套主题接线 | `ui/components/nowplaying/PlaybackLayouts.kt`：`PlaybackUi` 去掉单独的 `onOpenSleepTimer` / `onOpenSpeedDialog`，新增 `actionButtons`、`onPlayerAction`、`equalizerEnabled`、`hasActionButtons`；`CoverPageFrame` / `PageActionRow` 统一传参；Adaptive / Stacked / Flat / Plain / Circle / FullBleed 在 0 个按钮时整行不渲染并回收留白（歌词页始终不挂操作行）。 |
| 播放页分发 | `ui/screens/NowPlayingScreen.kt`：新增参数 `settings`、`currentTrack`、`onEqualizerEnabled` / `onEqualizerPreset` / `onEqualizerBands`；`actionButtons` 由 `settings.playerActionButtons` 经 `sanitize` 得到；`onPlayerAction` 分发——睡眠定时 / 倍速与音调 / 均衡器弹窗，收藏走 `LocalToggleFavorite`，添加到歌单与歌曲详情复用 `AddToPlaylistDialog` / `SongDetailsDialog`，分享走 `TrackShare`（`shareTrackAudio` / `shareTrackInfo`），下一首播放 / 加入队列调 `PlayerManager` 并弹 Toast「已设为下一首播放」/「已加入播放队列」。 |
| 均衡器弹窗共享 | 新增 `ui/components/EqualizerDialog.kt`：从 `PlaybackSettingsScreen` 抽出共享的 `equalizerPresetLabel`、`formatEqualizerLevel`、`EqualizerPresetRow`、`EqualizerBandSliders`、`EqualizerPresetPickerDialog`、`EqualizerDialog`（总开关 / 预设 / 5 段滑杆 / 重置 / 完成），设置页与播放页共用；`PlaybackSettingsScreen` 改为复用，行为不变。 |
| 分享工具 | 新增 `ui/components/TrackShare.kt`：`showAppToast` / `shareTrackAudio`（`FileProvider` 分享音频文件）/ `shareTrackInfo`（分享歌名、歌手、专辑文字）；`SongMenu.kt` 的分享委托过去，系统分享面板行为不变。 |
| 设置入口与自定义子页 | `ui/screens/SettingsScreen.kt` 的 `PlaybackAppearanceSettingsScreen` 在「正在播放」分组新增「播放页操作按钮」行（`Icons.Rounded.Tune`），副标题以「 · 」拼各动作名，空时显示「已隐藏」。新增 `ui/screens/PlaybackActionButtonsScreen.kt`：行 = 拖动手柄 → 图标 → 名称 →「替换」「移除」，拖动手柄经 `detectDragGestures` 跨槽调用 `PlayerActionButtons.move` 排序；替换弹 10 动作列表（当前已选打勾、被占用项显示「互换」）；底部固定「添加动作」「恢复默认」（满 5 个时添加置灰）；空态提示「还没有操作按钮」。`ui/AppRoot.kt` 新增路由 `Routes.SETTINGS_PLAYBACK_ACTIONS = "settings/playback-actions"`，并把 `settings` / `currentTrack` / 均衡器回调传给 `PlayerSheetContent`。 |
| 多语言 | 7 套 `assets/i18n/*.json` 新增 12 条文案（613 → 625 键）：播放页操作按钮、正在播放、替换、移除、添加动作、恢复默认、已隐藏、已设为下一首播放、已加入播放队列，以及分享相关文案；`tools/i18n/extracted.json` 更新为 698 条；`verify.py` 每语言 625 键、缺失 104（91 条 `ChangelogSheet` 硬编码，含 2.19.0 更新日志 4 条 + 7 条 `AmllTtmlClient` 正则 + 6 条 `ReleaseNotes` 关键字，均非运行时文案）；2.19.1 更新日志再新增 2 条后 `extracted.json` 为 700 条、缺失 106（93 条 `ChangelogSheet` 硬编码）、模板 / 换行 / 片段 / 占位符错误 0。 |
| 测试 | 新增 `PlayerActionButtonsTest`（16 项：默认 5 个、编解码、去重截断、替换互换、移除 / 添加 / 恢复默认、拖动 move、可用动作、`playbackActionRowMetrics` 在 360dp / 320dp / 280dp / 250dp 与 0 个按钮时的自适应）；`BackupLogicTest` 11 → 15 项（`playerActionButtons` 往返、旧备份缺字段回退默认、空数组、未知 / 重复 / 超 5 清理、自定义顺序往返）。全量 `testDebugUnitTest` **656 项 / 59 个测试类 / 0 失败 / 0 错误 / 0 跳过**；`assembleRelease` 成功（同版本 2.18.2 / versionCode 63、同正式签名，产物 5,206,148 字节，未覆盖 `dist/` 已发布包）。 |

### 6.12 2.19.1 修复：检查更新正文获取兜底

| 模块 | 实现要点 |
| --- | --- |
| 兜底顺序 | `data/UpdateChecker.kt`：`fetchLatestRelease()` 先请求 GitHub API（取 `body`）；API 失败回退 `releases/latest` 跳转页取 tag / 版本；若正文仍为空，`withReleaseNotes()` 依次尝试：① 该 tag 下的 raw 发布说明文件（`releaseNotesRawUrl(tagName, version)` → `https://raw.githubusercontent.com/Sanye223/Melody-Player/<tag>/tools/release-notes/<version>.md`，参数为空返回 null）；② 抓取 `releaseUrl` 的 Release 页面 HTML，交给 `ReleaseNotesHtml.extractMarkdown` 提取正文并转成 Markdown；全部失败保持空串（弹层显示兜底说明）。`fetchText` 对非 200 / 网络异常 / 空响应返回 null，协程取消照常抛出。 |
| HTML 页面兜底 | 新增 `data/ReleaseNotesHtml.kt`：找到第一个 `class` 含 `markdown-body` 的 `<div>`，按 `<div>` 嵌套深度取到配对的 `</div>`；把 `h1~h6` → `#` 标题、`li` → `-` 条目、`p` → 段落、`<br>` → 换行、`strong/b` → `**`、`em/i` → `*`、`code` → 反引号、`a href` → `[文字](链接)`、`img alt` → 文字；去掉其余标签并还原 HTML 实体（含数字实体）。已转换的块先暂存、再清理剩余标签，避免解码出的 `<` `>` 被误删。 |
| 解析修正 | `data/ReleaseNotes.kt` 的 `cleanInline` 先用占位符保护行内代码内容，再清理粗体 / 斜体 / 链接，最后还原，`player_action_buttons` 这类含下划线或星号的代码不再被破坏。 |
| 测试 | 新增 `ReleaseNotesHtmlTest`（8 项：真实结构页提取更新小节、只取 `markdown-body` 并停在配对闭合标签、嵌套 div 不截断、HTML 实体与小于号、粗体 / 斜体 / 行内代码、`<br>` 与有序列表、空页面 / 无容器、class 顺序无关）；`ReleaseNotesTest` 9 → 10 项（行内代码保护）；`UpdateCheckTest` 27 → 29 项（raw 地址拼接与空参数）；全量 `testDebugUnitTest` **667 项 / 60 个测试类 / 0 失败 / 0 跳过**。 |

### 6.13 2.20.0 改动：真正的艺术家图片、在线获取与关于页赞赏

> 2.20.0（versionCode 66，本地构建产物，**尚未提交 / 推送 / 发布**）参考上游 RetroMusicPlayer 的「自定义艺术家图片 + 在线艺术家图片 + 回退专辑封面」模型；上游在线源是 Deezer，本项目改用国内网络可直接访问的 **QQ 音乐 → 网易云音乐**。全量单测 **684 项 / 62 个测试类 / 0 失败 / 0 跳过**。

| 模块 | 实现要点 |
| --- | --- |
| 图片模型与路由 | `data/model/Models.kt`：`Artist.artworkUri` 从「首曲专辑封面」改为 `ArtworkUris.forArtist(ArtistImageKey.forName(name))`（`content://<pkg>.artwork/artist/<key>?v=<version>`）；`data/ArtworkProvider.kt` 的 `openFile` 按 `uri.pathSegments` 分流：`artist` 走 `ArtistImageStore.cachedBytes`（自定义优先、其次在线缓存）并写 `stream_artist_<key>.jpg`，其余仍走 `ArtworkStore.artworkBytes`（专辑 / 合成单曲专辑）。 |
| 纯逻辑与本地键 | 新增 `data/artists/ArtistImageModels.kt`（纯 JVM）：`ArtistImageMatcher.normalize`（NFKD 去变音、小写、仅保留字母数字与汉字）、`nameVariants`（按 `/`、`&`、`、`、`,`、`;`、`feat.` / `ft.` / `featuring` / `with` 拆分并去括号说明）、`searchName`、`isSearchable`（排除未知艺术家 / Various Artists / 群星等占位名）、`matchScore`（本名 100、别名 95、其余 0，**不做包含匹配**）、`pickBest`（阈值 ≥90）；`ArtistImageUrls.qqPicUrl`（升 https、`R150x150` → `R500x500`，无 `pic` 时按 mid 拼 T001 地址）、`ncmPicUrl`（升 https、追加 `param=500y500`）；`ArtistImageKey.forName` 对归一化名字做 SHA-256 取前 8 字节（16 位 hex），列表艺术家与专辑艺术家共用同一键。 |
| 在线检索 | 新增 `data/artists/ArtistImageClient.kt`：`fetchImage(artistName)` 先查 **QQ 音乐**（`GET c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?key=<kw>&format=json&g_tk=5381`，`Referer/Origin: https://y.qq.com/`，解析 `data.singer.itemlist[]` 的 `name / mid / pic`），再查 **网易云音乐**（`POST interface.music.163.com/api/search/get/`，form `s=<kw>&type=100&limit=10&offset=0`，`Referer/Origin: https://music.163.com/`，解析 `result.artists[]` 的 `name / picUrl|img1v1Url / alias[]`）；`pickBest` 命中后下载图片，只发艺术家名、不发送设备标识；connect 4s / read 6s，图片 2KB~8MB 且校验 JPEG / PNG / WebP 魔数。 |
| 缓存与自定义图片 | 新增 `data/artists/ArtistImageStore.kt`：`filesDir/artist-images/custom/<key>.jpg`（用户相册选图，自动缩放到最长边 1024px、JPEG 88，临时文件 rename 覆盖）与 `filesDir/artist-images/online/<key>.jpg`（在线检索结果），`index.json` 记录来源 / 容量 / 最近访问与 7 天负缓存；在线缓存上限 32MB / 300 条、全局并发 2、同一艺术家 in-flight 去重、按最近访问淘汰（只淘汰 `online/`，不删自定义图片）；未知名字不联网直接判无匹配；网络失败记 `FAILED` 不写负缓存。 |
| 界面接线 | 新增 `ui/components/ArtistArt.kt`：底层保留 `AlbumArt(fallbackAlbumId)` 作为占位 / 回退，有艺术家图片（`revision > 0`）时在其上叠 `AsyncImage(ArtworkUris.forArtist(key, revision))`；`LaunchedEffect(artistName, onlineEnabled)` 按开关触发 `ArtistImageStore.ensure`，命中后递增 version 绕过 Coil 旧缓存。`ui/components/GridCards.kt` 的 `GridCardData` 新增 `artistName`，11 处图片调用统一改走 `GridCardArt`（艺术家走 `ArtistArt`、专辑 / 歌曲仍走 `AlbumArt`）；`ui/screens/TrackListScreen.kt` 的「最多播放 / 最近播放的艺术家」网格与 `DetailScreens.kt` 的艺术家详情头图同步换用。 |
| 自定义图片入口 | `ui/screens/DetailScreens.kt`：艺术家详情页顶栏新增 `MoreVert` 菜单——「设置艺术家图片 / 更换艺术家图片」用 `ActivityResultContracts.PickVisualMedia()` 从相册选图，保存成功 / 失败 / 移除均有 Toast（`已设置艺术家图片` / `图片读取失败` / `已移除自定义图片`）；「移除自定义图片」仅在已有自定义图时显示；`DetailHeader` 支持 `artistName` + `imageRevision` + `refreshToken`，自定义图变化后立即刷新。自定义图片不写入备份 JSON、不随系统清缓存丢失。 |
| 设置与备份 | `SettingsRepository` 新增 `AppSettings.onlineArtistImages`（默认 `true`）、DataStore 键 `online_artist_images`、`setOnlineArtistImages`；`BackupRepository` 备份 JSON 新增字段 `onlineArtistImages`（旧备份缺字段按 `true` 处理）；`ui/LocalPlayer.kt` 新增 `LocalOnlineArtistImages`，`AppRoot` 注入当前设置，`SettingsScreen` 的 `LibrarySettingsScreen` 在「在线专辑封面」下方新增「在线艺术家图片」开关行（关闭后不再发起艺术家图片网络请求，已缓存 / 自定义图片照常显示）。 |
| 关于页赞赏 | `ui/screens/AboutScreen.kt` 在「项目链接」与「隐私说明」之间新增「赞赏」分组与「赞赏作者」行（副标题：如果 Melody Player 对你有帮助，可以请作者喝杯咖啡）；点击弹出新增 `ui/components/SupportAuthorSheet.kt`（复用 `Md3BottomSheet`，默认露出约 78% 屏高、可上滑展开，标题 + 自愿说明 + 「支付宝 / 微信支付」等宽胶囊切换 + `ContentScale.Fit` 海报 + 底部「打开支付宝或微信扫一扫」提示）；二维码海报图片压缩后打包为 `app/src/main/res/drawable-nodpi/tip_alipay.jpg`（720×1080，约 100KB）与 `tip_wechat.jpg`（720×981，约 72KB）；纯离线展示、不发起网络请求、不记录点击、不影响任何功能。关于页简介与隐私说明同步补上「在线艺术家图片」。 |
| 多语言与更新日志 | 7 套 `assets/i18n/*.json` 各 625 → **644** 键（2.20.0 共新增 19 条：艺术家图片相关 10 条 + 赞赏相关 9 条；关于页简介与隐私说明两条改写为新文案并保留原译文位置）；`tools/i18n/extracted.json` 由 700 → **724** 条（+19 界面 + 2 条改写替换原文 + 2.20.0 `ChangelogSheet` 中文 5 条，其中 1 条为赞赏）；`verify.py` 每语言 644 键、缺失 111（98 条 `ChangelogSheet` 硬编码 + 7 条 `AmllTtmlClient` 正则 + 6 条 `ReleaseNotes` 关键字，均非运行时文案）、多余 31、模板 / 换行 / 片段 / 占位符错误 0；zh-TW 同形 84、ja 9；`ChangelogSheet` 顶部新增 2.20.0 条目（中英各 5 条），`ChangelogSheetTest` 最新版本断言改为 `2.20.0`。 |
| 测试与产物 | 新增 `ArtistImageLogicTest`（13 项：归一化 / 拆分合唱 / unknown 过滤 / 严格匹配 / 别名 / 拒绝包含匹配 / pickBest / 缓存键 / QQ 与网易云 URL 加工 / 两侧解析 / 图片校验）与 `ArtistImageLiveTest`（3 项，真实联网：周杰伦 QQ 命中、Jay Chou 网易云或别名命中、未知艺术家不发请求）；`BackupLogicTest` 15 → 16 项（在线艺术家图片开关往返与旧备份缺省开启）；全量 **684 项 / 62 类 / 0 失败 / 0 错误 / 0 跳过**。`tools/release.ps1` 构建 `MelodyPlayer/dist/Melody-Player-2.20.0-release.apk`（versionCode 66 / versionName 2.20.0）与 `backup/mappings/Melody-Player-2.20.0-mapping.txt.gz`。 |

## 7. 工程结构

```
app/src/main/java/com/melody/player/          # applicationId 与 namespace 都是 com.melody.player
├── MainActivity.kt              # 唯一 Activity，edge-to-edge + 主题注入
├── MelodyApp.kt                 # Application：初始化封面 Uri 与播放控制器
├── data/
│   ├── MediaLibraryRepository.kt# MediaStore 扫描，时长/目录过滤、派生专辑/艺术家、六种排序、无标签兜底
│   ├── FileNameMeta.kt          # 无 ID3 时从文件名猜「歌名 - 艺术家」
│   ├── ArtworkStore.kt          # 封面提取（loadThumbnail / 内嵌图片）+ 内存/磁盘缓存
│   ├── TrackInfo.kt             # 格式/位深/码率/采样率解析（MediaExtractor + 文件头）+ LRU
│   ├── ArtworkProvider.kt       # content://<pkg>.artwork/album/<id>（专辑封面，供 Coil 与通知使用）与 /artist/<key>（艺术家图片，2.20.0）
│   ├── LyricRepository.kt       # 歌词加载：手动 → 内存逐字 → 同名本地文件 → 内嵌 → 逐字缓存 → 行级快显 → 在线逐字/行级并行；parseAny 支持 TTML/YRC/QRC/KRC/增强 LRC/LRC + 磁盘缓存
│   ├── ManualLyricsRepository.kt# 手动导入歌词校验/编码探测/落盘与删除（解析走 LyricRepository.parseAny）
│   ├── PlaylistRepository.kt    # 自建歌单 DataStore(JSON) 持久化与曲目解析
│   ├── PlaylistModels.kt        # 歌单模型 + PlaylistCodec / PlaylistLogic 纯逻辑
│   ├── QueryText.kt             # 搜索词清洗：去括号说明、拆合唱歌手、生成精简候选
│   ├── SettingsRepository.kt    # DataStore：主题 / 排序 / 歌曲信息 / 歌词字号间距偏移 / 扫描设置 / 检查更新 / 速度音调 / 均衡器 / 应用图标 / 上次底部标签 / 备份编解码；2.17.0：resume_playback（记住上次播放，默认开启）；2.19.0：player_action_buttons（播放页操作按钮）
│   ├── UpdateChecker.kt         # GitHub Releases 最新版本查询、版本比较、24h 节流、JSON 解析
│   ├── ReleaseNotes.kt          # 【2.18.2】GitHub Release 正文（Markdown）解析为更新弹层块列表；2.19.1：行内代码内容保护
│   ├── ReleaseNotesHtml.kt      # 【2.19.1】Release 页面 HTML → Markdown（API 限流且 raw 不可用时的兜底）
│   ├── PlayerActionButtons.kt   # 【2.19.0】播放页操作按钮：10 动作池、默认 5 个、0~5 槽位纯逻辑（sanitize / replace 互换 / removeAt / add / move / reset / encode / decode）
│   ├── AppIconManager.kt        # 4 款应用图标 alias 切换（先建目标任务再禁用旧 alias，防闪退/重复任务）
│   ├── BackupRepository.kt      # JSON 备份导出 / 读取 / 合并恢复 / 覆盖恢复
│   ├── lyrics/
│   │   ├── QqMusicClient.kt     # QQ 音乐搜索 + 行级歌词（主源）
│   │   ├── LrclibClient.kt      # LRCLIB（行级备用源）
│   │   ├── LyricsHttp.kt        # 共用 HTTP GET + 异常模型
│   │   ├── WordLyricModels.kt   # WordLyricClient / 逐字命中与候选模型
│   │   ├── TtmlParser.kt / YrcParser.kt / QrcParser.kt / KrcParser.kt / EnhancedLrcParser.kt # 逐字解析器
│   │   ├── QrcCrypto.kt / KrcCrypto.kt # 在线 QRC / 在线与导入 KRC 的解密
│   │   ├── AmllTtmlClient.kt / NeteaseYrcClient.kt / QqQrcClient.kt / KugouKrcClient.kt # 四个在线逐字源
│   │   └── LyricsSearch.kt      # 手动搜索：逐字 + 行级候选合并与排序
│   ├── artwork/
│   │   ├── OnlineArtworkClient.kt # 封面检索（QQ → iTunes）、打分、下载与图片校验
│   │   ├── OnlineArtworkStore.kt  # 磁盘缓存 + 负缓存 + 并发控制 + LRU
│   │   └── ArtworkBackfill.kt     # 「补全缺失封面」批处理与进度
│   ├── artists/
│   │   ├── ArtistImageModels.kt   # 【2.20.0】艺术家图片纯逻辑：归一化 / 拆分 / 严格本名或别名匹配 / 缓存键 / QQ 与网易云图片地址加工
│   │   ├── ArtistImageClient.kt   # 【2.20.0】在线艺术家图片：QQ 音乐 → 网易云音乐检索、下载与图片校验
│   │   └── ArtistImageStore.kt    # 【2.20.0】自定义 / 在线艺术家图片落盘、索引、7 天负缓存、并发 2、LRU 淘汰
│   └── model/Models.kt          # Track / Album / Artist / Lyrics
├── playback/
│   ├── PlaybackService.kt       # MediaSessionService（媒体通知、通知栏随机/收藏按钮与自定义小图标、音频焦点、后台播放）
│   ├── PlayerManager.kt         # MediaController 封装，StateFlow<PlayerUiState>、真实队列/随机/睡眠定时、速度与音调；2.17.0：续播与睡眠定时增强接线
│   ├── QueueLogic.kt            # 队列插入/移除/移动与随机排列纯逻辑
│   ├── PlaybackMode.kt          # 播放模式四态（顺序 / 列表循环 / 单曲循环 / 随机）与循环切换纯逻辑
│   ├── PlaybackSession.kt       # 【2.17.0】续播纯逻辑：快照模型 / JSON 编解码 / 按当前曲库恢复（删歌跳过、随机重映射、当前曲回退、进度夹取）
│   ├── PlaybackSessionStore.kt  # 【2.17.0】续播快照独立 DataStore（playback_session / session 键），不进备份 JSON
│   ├── EqualizerPresets.kt      # 5 段均衡器预设与音调半音换算
│   ├── EqualizerController.kt   # 系统 Equalizer 封装与静默降级
│   ├── NotificationControls.kt  # 通知栏随机/收藏按钮状态与文案纯逻辑
│   └── SleepTimer.kt            # 睡眠定时纯逻辑：固定 / 自定义 1~720 分钟 / 播完当前曲 / 播完当前队列 / 最后 10 秒淡出（2.17.0 增强）
├── ui/
│   ├── AppRoot.kt               # 自适应 Scaffold + NavigationBar/Rail + NavHost（恢复上次底部标签）+ 权限
│   ├── Common.kt                # 通用小部件与占位图
│   ├── LocalPlayer.kt           # 播放器 CompositionLocal
│   ├── LibraryViewModel.kt      # 媒体库状态
│   ├── LyricsViewModel.kt       # 歌词加载状态（加载中 / 结果 / 来源 / 重试）
│   ├── LyricsLocals.kt          # LocalLyricOffsetMs 歌词时间偏移
│   ├── components/              # AlbumArt、ArtistArt（2.20.0 艺术家图片）、MiniPlayer、Md3BottomSheet、QueueSheet、SongRow、PlaybackSpeedDialog、ChangelogSheet、UpdateAvailableSheet（2.18.2）、SupportAuthorSheet（2.20.0 赞赏）、LyricsSearchSheet、KaraokeLyricText、LyricLayout、LyricFocusMotion、睡眠定时对话框（2.17.0：自定义分钟输入）、EqualizerDialog / PlayerActionMeta / TrackShare（2.19.0：播放页操作按钮）、空态/错误态
│   ├── screens/                 # 歌曲、专辑、艺术家、歌单、详情、正在播放、设置（首页 + 分类子页）、播放设置、备份恢复、关于、许可证、播放页操作按钮自定义（2.19.0 PlaybackActionButtonsScreen）
│   └── theme/
│       ├── Theme.kt             # MD3 配色（取色失败时的兜底）+ 系统栏图标
│       └── RetroColors.kt       # ★ 封面取色：accent / 渐变 / 迷你播放器底色
└── util/                        # AudioPermission、Format（时长格式化）

app/src/test/java/com/melody/player/          # 共 684 项 / 62 个测试类，见第 9 节
├── LyricsLogicTest.kt           # LRC 解析 / 定位 / 在线候选排序（12 项）
├── QqMusicLogicTest.kt          # QQ 联想搜索 / 单曲详情 JSON / 实体还原 / 选歌（14 项）
├── QueryTextTest.kt             # 搜索词清洗与精简候选（7 项）
├── EmbeddedLyricsTest.kt        # 内嵌歌词标签解析（13 项）
├── LyricFocusMotionTest.kt      # 歌词弹簧动效参数 / 焦点落点增量 / 跳转判定 / 跳转弹簧过冲与阻尼 / 屏外目标估算（17 项）
├── LyricDefaultsMigrationTest.kt# 歌词默认值与首页专辑样式迁移边界（7 项）
├── PlaybackGestureTest.kt       # 进度条换算 / 抽屉手势 / 收放规则（20 项）
├── OnlineArtworkLogicTest.kt    # 打分 / 归一化 / 文件名解析 / iTunes / 图片校验（22 项）
├── TrackInfoTest.kt             # 位深解析（FLAC/WAV/AIFF）、码率估算（13 项）
├── ForYouSectionsTest.kt        # For you 首页聚合排序（3 项）
├── PlaybackSessionTest.kt       # 【2.17.0】续播快照编解码 / 按曲库恢复：删歌跳过、随机重映射、当前曲回退、进度与循环夹取（13 项）
├── SleepTimerTest.kt            # 睡眠定时模式 / 倒计时 / 自定义 1~720 / 播完当前曲 / 播完当前队列 / 淡出（2.17.0 扩充到 32 项）
├── LibrarySortFilterTest.kt     # 排序 / 时长过滤 / 排除文件夹 / 设置夹取（26 项）
├── QueueLogicTest.kt            # 随机排列 / 队列增删移 / 随机播放起始下标纯逻辑（20 项）
├── PlaylistLogicTest.kt         # 歌单 JSON / 创建重命名 / 添加删除移动（24 项）
├── ManualLyricsTest.kt          # 手动歌词编码 / 校验 / 偏移换算（17 项）
├── MiniPlayerSwipeTest.kt       # 迷你播放器左右滑动方向 / 相邻页 / 循环边界（23 项）
├── LrclibLiveTest.kt            # 真实联网：QQ 搜索→取词→解析→定位，LRCLIB 兜底（2 项）
├── OnlineArtworkLiveTest.kt     # 真实联网：搜索→打分→下载→校验（4 项）
├── ReportedSongLiveTest.kt      # 真实联网：用户反馈歌曲的歌词 / 封面回归（3 项）
├── BottomNavLabelTest.kt        # 底栏标签单行缩字计算（5 项）
├── LibraryOrderingTest.kt       # 网格大小夹取、专辑/艺术家/歌单排序、显示专辑艺术家聚合（6 项）
├── QueueGestureTest.kt          # 队列拖拽手势 / 边缘自动滚动 / 折叠态随滚动展开（12 项）
├── PlaylistReorderTest.kt       # 歌单拖动排序：手柄命中曲目下标、越界不命中、自动滚动后被拖浮层位置与视口夹取（10 项）
├── AppIconTest.kt               # 4 款应用图标 alias 与预览资源（3 项）
├── EqualizerPresetsTest.kt      # 5 段均衡器预设、增益、音调半音与频率换算（5 项）
├── BackupLogicTest.kt           # 备份 JSON 编解码、校验、合并 / 覆盖恢复；2.17.0 续播开关往返；2.19.0：playerActionButtons 往返与旧备份回退；2.20.0：onlineArtistImages 往返与旧备份缺省开启（16 项）
├── NotificationControlsTest.kt  # 通知栏随机/收藏按钮状态与文案（5 项）
├── ChangelogSheetTest.kt        # 更新日志倒序、中英文条目完整、最新条目内容、自动弹窗判定（5 项）
├── AmllMatcherTest.kt           # AMLL 严格 / 宽松匹配、歌手与时长打分（12 项）
├── TtmlParserTest.kt            # TTML 解析、ruby 注音、时间格式与实体（12 项）
├── YrcParserTest.kt             # YRC 逐字解析、空格与括号保留（15 项）
├── QrcParserTest.kt             # QRC 解析、XML 提取与容错（12 项）
├── QrcCryptoTest.kt             # QQ QRC 3DES + zlib 解密（5 项）
├── KrcParserTest.kt             # KRC 明文 / 加密解析（10 项）
├── KrcCryptoTest.kt             # KRC base64 + XOR + zlib 解密（6 项）
├── EnhancedLrcParserTest.kt     # 增强 LRC 逐字解析（6 项）
├── NeteaseYrcClientParseTest.kt # 网易云 YRC 解析（6 项）
├── QqQrcClientTest.kt           # QQ QRC 请求、响应与候选（10 项）
├── KugouKrcClientTest.kt        # 酷狗 KRC 搜索、下载与解析（9 项）
├── PlaybackModeTest.kt          # 播放模式推导与循环顺序（3 项）
├── KaraokeLyricLogicTest.kt     # 逐字渲染首帧与升级状态逻辑（2 项）
├── LyricLayoutSpecTest.kt       # 歌词字号 / 行高 / 间距规格（4 项）
├── UpdateCheckTest.kt           # 版本比较 / 24h 自动检查节流 / GitHub Release JSON 与跳转页解析 / raw 发布说明地址（29 项）
├── ReleaseNotesTest.kt          # 【2.18.2 新增 / 2.19.1 扩】Release 正文抽取更新小节、行内 Markdown 清理、行内代码保护与边界容错（10 项）
├── ReleaseNotesHtmlTest.kt      # 【2.19.1】Release 页面 HTML 正文提取、嵌套 div、实体还原与更新弹窗块转换（8 项）
├── PlayerActionButtonsTest.kt   # 【2.19.0】播放页操作按钮：默认 5 个、替换互换、增删移 / 排序 / 恢复默认、备份清理与窄屏间距度量（16 项）
├── ArtistImageLogicTest.kt      # 【2.20.0】艺术家图片纯逻辑：归一化 / 拆分 / 严格匹配 / pickBest / 缓存键 / QQ 与网易云 URL 加工 / 解析 / 图片校验（13 项）
└── ArtistImageLiveTest.kt       # 【2.20.0】真实联网：周杰伦 QQ 命中、Jay Chou 网易云 / 别名命中、未知艺术家不发请求（3 项）

tools/
├── verify_online_lyrics.sh      # 一键在真机上验证在线歌词（装机 + 授权 + 推音频）
├── make_test_mp3.py             # 生成带 ID3 标签的静音测试音频
└── sample-稻香.mp3              # 上面脚本生成的测试音频（稻香 / 周杰伦）
```

## 8. 权限说明

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO`（13+）/ `READ_EXTERNAL_STORAGE`（≤12） | 扫描本地音频 |
| `POST_NOTIFICATIONS`（13+） | 显示媒体播放通知 |
| `INTERNET` | 用于在线歌词（AMLL Hub / 网易云 / QQ / 酷狗 / LRCLIB）、在线封面（QQ 音乐 / iTunes）、在线艺术家图片（QQ 音乐 / 网易云音乐）与检查更新（GitHub Releases）；在线歌词、在线封面与在线艺术家图片三个开关都关掉且未触发/开启检查更新时不发起任何网络请求（手动搜索歌词除外） |
| `FOREGROUND_SERVICE(_MEDIA_PLAYBACK)` | 后台播放 |
| `WAKE_LOCK` | 息屏继续播放 |

音频、封面、艺术家图片、播放列表、设置与备份全部留在设备本地；外网只用于「在线歌词」「在线封面」「在线艺术家图片」与「检查更新」（以及用户主动的歌词手动搜索）。
用户在设置里把在线歌词、在线封面与在线艺术家图片三个开关都关掉、且未手动检查或开启自动检查更新时，应用不发起任何网络请求。
自动检查更新默认开启，启动时每天最多一次，可在关于页关闭。


## 9. 验证

### 9.1 已完成的自动化验证

全部用例：**684 项通过 / 0 失败 / 0 错误 / 0 跳过**（62 个测试类，含真实联网冒烟；断网或接口不可达时联网用例会自动跳过）。2.20.0 新增 `ArtistImageLogicTest`（13 项）与 `ArtistImageLiveTest`（3 项）并把 `BackupLogicTest` 扩到 16 项；2.19.1 新增 `ReleaseNotesHtmlTest`（8 项）并把 `ReleaseNotesTest` 扩到 10 项、`UpdateCheckTest` 扩到 29 项（2.19.0 发布时为 656 项 / 59 类）；2.19.0 新增 `PlayerActionButtonsTest`（16 项）并把 `BackupLogicTest` 扩到 15 项（2.18.2 发布时为 636 项 / 58 类）；2.18.2 新增 `ReleaseNotesTest`（9 项）并把 `UpdateCheckTest` 扩到 27 项；2.18.0 新增 14 个逐字歌词 / 播放模式 / 布局相关测试类并扩充若干现有测试；2.17.0 发布时为 510 项 / 43 类；2.16.1 发布时为 472 项 / 42 类。

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 歌词解析 / offset / 多时间标签 / 定位 / 候选排序 | `gradlew testDebugUnitTest`（`LyricsLogicTest`） | 12 项通过 |
| 标题与艺术家搜索词清洗、括号说明剥离 | 同上（`QueryTextTest`） | 7 项通过 |
| QQ 音乐联想搜索 + 单曲详情解析（`&#58;` 还原、无歌词、异常码、选歌） | 同上（`QqMusicLogicTest`） | 14 项通过 |
| 内嵌歌词（FLAC Vorbis / ID3v2 USLT、UTF-8/UTF-16、截断容错） | 同上（`EmbeddedLyricsTest`） | 13 项通过 |
| 封面匹配打分 / 归一化 / 文件名解析 / iTunes 解析 / 图片校验 | 同上（`OnlineArtworkLogicTest`） | 22 项通过 |
| 播放手势、进度条换算、抽屉收放 | 同上（`PlaybackGestureTest`） | 20 项通过 |
| 睡眠定时（倒计时、自定义 1~720、播完当前曲 / 队列、淡出与边界；2.17.0 增强） | 同上（`SleepTimerTest`） | 32 项通过 |
| 续播快照编解码、按曲库恢复（删歌跳过、随机重映射、当前曲回退、进度与循环夹取；2.17.0 新增） | 同上（`PlaybackSessionTest`） | 13 项通过 |
| 歌单 M3U 编解码、路径 / URI / EXTINF 匹配与文件名 | 同上（`M3uCodecTest`） | 8 项通过 |
| 收听统计聚合、事件编解码、实际收听时长与今日统计 | 同上（`PlayStatsLogicTest`） | 10 项通过 |
| 歌词搜索候选合并与匹配 | 同上（`LyricsSearchLogicTest`） | 5 项通过 |
| 逐字歌词解析与加解密（TTML / YRC / QRC / KRC / 增强 LRC / 加密夹具、AMLL 严格与宽松匹配） | 同上（`TtmlParserTest`、`YrcParserTest`、`QrcParserTest`、`QrcCryptoTest`、`KrcParserTest`、`KrcCryptoTest`、`EnhancedLrcParserTest`、`AmllMatcherTest`、`NeteaseYrcClientParseTest`、`QqQrcClientTest`、`KugouKrcClientTest`） | 均通过 |
| 逐字搜索排序、手动导入与标题匹配 | 同上（`LyricsSearchLogicTest`、`ManualLyricsTest`） | 通过（含逐字候选来源优先级用例） |
| 播放模式四态、逐字渲染首帧、歌词字体迁移与布局规格 | 同上（`PlaybackModeTest`、`KaraokeLyricLogicTest`、`LyricDefaultsMigrationTest`、`LyricLayoutSpecTest`） | 均通过 |
| 扫描/排序/时长过滤/排除文件夹 | 同上（`LibrarySortFilterTest`） | 26 项通过 |
| 播放队列、随机排列与随机播放起始下标纯逻辑 | 同上（`QueueLogicTest`） | 20 项通过 |
| 自建歌单数据层 | 同上（`PlaylistLogicTest`） | 24 项通过 |
| 手动歌词导入与歌词偏移 | 同上（`ManualLyricsTest`） | 17 项通过 |
| 迷你播放器左右滑切歌判定（方向 / 阈值 / 相邻页 / 循环边界 / 动画常量） | 同上（`MiniPlayerSwipeTest`） | 23 项通过 |
| 2.14 外观设置默认值 / 夹取 / 语言集合 | 同上（`AppearanceSettingsTest`） | 5 项通过 |
| 首页 / 列表网格样式归一化与卡片宽度 | 同上（`GridStyleTest`） | 7 项通过 |
| 底栏标签单行缩字（放得下保持 / 超宽缩字 / 下限夹取 / 非法参数回退） | 同上（`BottomNavLabelTest`） | 5 项通过 |
| 网格大小 1~4 夹取、专辑/艺术家/歌单排序、显示专辑艺术家聚合 | 同上（`LibraryOrderingTest`） | 6 项通过 |
| 歌曲菜单文本 / 跳转判断 / 详情字段格式化 | 同上（`SongMenuLogicTest`） | 15 项通过 |
| 自定义配色对比度 / 深色降饱和 / AMOLED / Manrope | 同上（`ThemeColorLogicTest`） | 16 项通过 |
| 12 主题映射 / 封面动效 / 轮播 / 雪花 / 模糊 / 圆形进度环角度换算 / 激活态跟随封面主色 | 同上（`PlaybackAppearanceLogicTest`） | 24 项通过 |
| 桌面小组件快照与状态逻辑 | 同上（`WidgetLogicTest`） | 17 项通过 |
| For you 首页聚合排序 | 同上（`ForYouSectionsTest`） | 3 项通过 |
| 版本比较 / 24h 自动检查节流 / GitHub Release JSON 与跳转页解析（含 2.18.2 正文解析、2.19.1 raw 发布说明地址拼接与空参数） | 同上（`UpdateCheckTest`） | 29 项通过 |
| Release 正文只取更新小节、行内 Markdown 清理、行内代码下划线 / 星号保护、CRLF / 空正文 / 附加小节容错 | 同上（`ReleaseNotesTest`） | 10 项通过 |
| Release 页面 HTML 兜底：提取 `markdown-body` 更新小节、嵌套 div 配对、实体还原、粗体 / 斜体 / 行内代码 / 链接 / 换行与列表还原 | 同上（`ReleaseNotesHtmlTest`） | 8 项通过 |
| 队列拖拽手势 / 边缘自动滚动 / 折叠态随滚动展开 | 同上（`QueueGestureTest`） | 12 项通过 |
| 歌单详情拖动排序：手柄命中曲目下标（跳过头部 / 缺失提示 / 底部提示）、越界不命中、自动滚动后被拖浮层位置换算、浮层夹在视口内（贴住上 / 下边缘、滚到顶 / 底回到槽位） | 同上（`PlaylistReorderTest`） | 10 项通过 |
| 4 款应用图标 alias 与预览资源 | 同上（`AppIconTest`） | 3 项通过 |
| 5 段均衡器预设 / 增益 / 音调半音与频率换算 | 同上（`EqualizerPresetsTest`） | 5 项通过 |
| 备份 JSON 编解码 / 校验 / 合并与覆盖恢复（2.17.0 续播开关往返；2.19.0：playerActionButtons 往返、旧备份缺字段回退、未知 / 重复 / 超 5 清理；2.20.0：onlineArtistImages 往返与旧备份缺省开启） | 同上（`BackupLogicTest`） | 16 项通过 |
| 艺术家图片纯逻辑：归一化 / 拆分合唱 / 未知占位名过滤 / 严格本名与别名匹配 / 拒绝包含匹配 / pickBest / 缓存键 / QQ 与网易云 URL 加工与解析 / 图片魔数校验 | 同上（`ArtistImageLogicTest`） | 13 项通过 |
| 艺术家图片真实联网：周杰伦 QQ 命中、Jay Chou 网易云 / 别名命中、未知艺术家不发请求 | 同上（`ArtistImageLiveTest`） | 3 项通过 |
| 播放页操作按钮：默认 5 个、10 动作池、去重截断、替换互换、移除到 0 / 添加 / 恢复默认、拖动 move、`playbackActionRowMetrics` 在 360dp / 320dp / 280dp / 250dp 与 0 个按钮时的间距 / 留白自适应 | 同上（`PlayerActionButtonsTest`） | 16 项通过 |
| 通知栏随机/收藏按钮状态与文案 | 同上（`NotificationControlsTest`） | 5 项通过 |
| 更新日志倒序 / 中英文条目完整 / 最新条目内容 / 首次安装与更新自动弹窗判定 | 同上（`ChangelogSheetTest`） | 5 项通过 |
| 位深解析（FLAC/WAV/AIFF）/ 码率估算 / 格式化 | 同上（`TrackInfoTest`） | 13 项通过 |
| 真实 QQ / LRCLIB / 封面 / 艺术家图片 / 用户反馈歌曲回归 | 同上（`LrclibLiveTest`、`OnlineArtworkLiveTest`、`ReportedSongLiveTest`、`ArtistImageLiveTest`） | 12 项通过 |

`LrclibLiveTest` / `ReportedSongLiveTest` 走的是**生产代码**（真实 HTTP → 候选排序 → 取词 →
`LyricRepository.parseLrc`），只是把运行环境从 Android 换成了 JVM，因此能验证除「Compose 渲染」
之外的全部链路。第三方接口会变，联网用例只断言可用的统一契约（能搜到、能解析出带轴的歌词），
不固定候选条数与行数。

### 9.2 在真机上验证（推荐）

```bash
# 手机连上 USB 并开启调试，然后：
chmod +x tools/verify_online_lyrics.sh
./tools/verify_online_lyrics.sh
```

脚本会自动完成：安装 APK → 授予权限 → 推送测试音频 `tools/sample-稻香.mp3`
（带 ID3 标签：稻香 / 周杰伦 / 魔杰座）→ 触发媒体扫描 → 启动应用。

之后手动两步：

1. 在「我的音乐」里点这首歌（`稻香`）；
2. 点底部迷你播放器进入「正在播放」，左滑到**歌词页**。

预期：

- 歌词页顶部出现标签「**QQ音乐 · 稻香 - 周杰伦**」；
- 当前行高亮，并随播放进度自动滚动；
- 点击任意歌词行可跳转到对应时间点。

还可以验证降级路径：

| 场景 | 预期 |
| --- | --- |
| 设置 → 歌词 → 关闭「在线歌词」 | 只剩本地 `.lrc`，否则显示「暂无歌词 + 在线歌词已在设置中关闭」 |
| 飞行模式 + 首次播放（无缓存） | 「网络请求失败，请检查网络后重试」+「重新搜索在线歌词」按钮 |
| 播放同一首第二次 | 命中 `cacheDir/lyrics/` 缓存，秒出歌词且不再请求网络 |
| 歌词页停留一段时间 | 当前行以封面取色（`accent`）文字跟随滚动（前奏/间奏时停在上一句），无任何色块 |
| 点击任意歌词行 | 该行短暂亮起约 0.4s 后恢复原状，同时跳转到对应时间点 |
