# Melody Player 多语言（i18n）说明

运行时翻译基础设施：**源语言为简体中文**，支持 8 种语言：

| 标签 | 语言 | 翻译文件 |
| --- | --- | --- |
| `zh-CN` | 简体中文（源） | `assets/i18n/zh-CN.json`（空 `{}`，直接显示源文） |
| `zh-TW` | 繁體中文 | `assets/i18n/zh-TW.json` |
| `en` | English | `assets/i18n/en.json` |
| `ja` | 日本語 | `assets/i18n/ja.json` |
| `ko` | 한국어 | `assets/i18n/ko.json` |
| `es` | Español | `assets/i18n/es.json` |
| `fr` | Français | `assets/i18n/fr.json` |
| `de` | Deutsch | `assets/i18n/de.json` |

> 当前（2027-01-02，2.20.0）各语言均为 **644 个键**（2.15.8 新增 10 条：For you 首页 8 条 + 收听统计柱状图按住提示 2 条；2.15.9 未新增键；2.17.0 续播与睡眠定时增强新增 34 条，535 → 569 条；2.18.0 新增 17 条：逐字歌词 4 条 + 播放模式 3 条 + 关于页开源致谢 10 条，569 → 586 条；2.18.1 补齐 26 条逐字歌词来源 / 错误 / 导入提示译文，586 → 612 条；2.18.2 新增 1 条更新弹层兜底文案，612 → 613 条；2.19.0 新增 12 条播放页操作按钮自定义文案，613 → 625 条；2.19.1 未新增键；2.20.0 新增 19 条：艺术家图片 10 条 + 关于页赞赏 9 条并改写 2 条既有界面文案，625 → 644 条），`zh-CN.json` 为 `{}`（`extracted.json` 已同步为 724 条；2.20.0 `ChangelogSheet` 新增 5 条中文硬编码，其中 1 条为赞赏）。
> 实际条数以 `python tools/i18n/verify.py` 输出为准；源码新增文案后必须补齐（见下文“刷新流程”）。
> `verify.py` 当前会报 7 个“缺少源码词条”错误（每个语言各 1 条，共缺 **111 条**）：其中 **98 条**来自 `ui/components/ChangelogSheet.kt`（2.19.0 / 2.19.1 / 2.20.0 更新日志共新增 11 条中文文案，按设计不入 JSON），应用内更新日志按设计只有中 / 英两套硬编码文案，**不参与运行时翻译、也不应补进 `assets/i18n/*.json`**；另外 **7 条**是 `AmllTtmlClient.kt` 的匹配正则（非界面文案，也不应写入 JSON；2.18.1 已补齐 2.18.0 的 26 条用户可见文案译文）；还有 **6 条**来自 `data/ReleaseNotes.kt` 的小节关键字（更新 / 安装 / 文档 / 致谢等非界面文案，同样不入 JSON）。

---

## 1. 目录与文件

```
app/src/main/java/com/melody/player/
  MelodyApp.kt                         # AppLanguage.init(this)
  ui/i18n/AppLanguage.kt               # object AppLanguage：加载 / 当前语言 / translate
  ui/i18n/LocalizedText.kt             # @Composable fun Text（String + AnnotatedString 重载）
app/src/main/assets/i18n/<tag>.json    # 扁平 {"源中文字符串": "译文"}
app/src/main/res/values-en|ja|ko|zh-rTW/
  strings.xml                          # app_name 等 21 条（系统语言回退/小组件用）
  widget_strings.xml                   # 7 款桌面小组件的 label/description 24 条
tools/i18n/
  extract.py                           # 从 Kotlin 源码抽取含中文的字符串字面量
  verify.py                            # 校验键覆盖 / JSON / 占位符 / 片段边界 / values-xx
  extracted.json                       # extract.py 的产物（基准快照，724 条 + 出现位置）
```

`AndroidManifest.xml` 的 `@string/app_name` 以及桌面小组件（`RemoteViews`）只能跟随**系统语言**，
走 `values-*` 资源；应用内界面走 `assets/i18n` 的运行时翻译（跟随设置里的“应用语言”）。
`values-es/fr/de` 未建立：es/fr/de 在应用内由 JSON 翻译；系统级 `app_name` 回退英文（可后续补）。

---

## 2. API（`com.melody.player.ui.i18n.AppLanguage`）

```kotlin
object AppLanguage {
    const val LANGUAGE_AUTO = "auto"
    const val SOURCE_TAG = "zh-CN"

    /** 解析后的生效语言标签（"zh-CN" / "zh-TW" / "en" / "ja" / "ko" / "es" / "fr" / "de"）。 */
    val currentTag: State<String>

    /** 在 Application.onCreate 中调用一次；会先按系统 Locale 解析一次 auto（首帧即为正确语言）。 */
    fun init(context: Context)

    /** 按设置切换语言：传 "auto" 或受支持标签；"en-US"/"zh_tw" 等变体会归一化，非法值按 auto。 */
    fun setLanguage(tag: String)

    /** 翻译一条源中文文案；未命中/非中文/未初始化/资源损坏时原样返回 source，绝不抛异常。 */
    fun translate(source: String): String
}
```

### 接入位置

* **已完成**：`MelodyApp.onCreate()` 调用了 `AppLanguage.init(this)`。
* **AppRoot**：拿到设置后用 `LaunchedEffect` 同步，不要在组合中直接写状态：

  ```kotlin
  LaunchedEffect(settings.language) {
      AppLanguage.setLanguage(settings.language)
  }
  ```

  读取 `currentTag` 的 `Text`（即下面的包装 `Text`）会自动重组，无需重建 Activity。
* **UI 文件**：把 `import androidx.compose.material3.Text` 换成
  `import com.melody.player.ui.i18n.Text`（当前有 23 个文件，**不要**动 `TextButton`、`TextField` 等其它 import；
  当前没有 `import androidx.compose.material3.*` 通配符，若有需显式加 `Text` 的 import 并避免歧义）。
  调用点无需修改，参数与 Material3 1.3.1 完全一致：

  ```kotlin
  @Composable fun Text(
      text: String,
      modifier: Modifier = Modifier,
      color: Color = Color.Unspecified,
      fontSize: TextUnit = TextUnit.Unspecified,
      fontStyle: FontStyle? = null,
      fontWeight: FontWeight? = null,
      fontFamily: FontFamily? = null,
      letterSpacing: TextUnit = TextUnit.Unspecified,
      textDecoration: TextDecoration? = null,
      textAlign: TextAlign? = null,
      lineHeight: TextUnit = TextUnit.Unspecified,
      overflow: TextOverflow = TextOverflow.Clip,
      softWrap: Boolean = true,
      maxLines: Int = Int.MAX_VALUE,
      minLines: Int = 1,
      onTextLayout: ((TextLayoutResult) -> Unit)? = null,
      style: TextStyle = LocalTextStyle.current,
  )
  @Composable fun Text(
      text: AnnotatedString,
      /* 同上直至 minLines，另加 */
      inlineContent: Map<String, InlineTextContent> = mapOf(),
      onTextLayout: (TextLayoutResult) -> Unit = {},
      style: TextStyle = LocalTextStyle.current,
  )
  ```

  * `String` 重载内部 `MaterialText(text = AppLanguage.translate(text), ...)`；
    文件内用 `import androidx.compose.material3.Text as MaterialText` 调用原实现，不会递归/歧义。
  * `AnnotatedString` 重载**不翻译**（译文的长度/语序变化会破坏 span 下标），只订阅 `currentTag` 触发重组。
    当前源码仅 `ForYouScreen` 的品牌字 `buildAnnotatedString { append("Melody "); ... append("Player") }`，
    不含中文，无影响；以后若在 `buildAnnotatedString` 里写中文，请先 `AppLanguage.translate(...)` 再 append。
* **非 Compose 场景**（Toast、通知、分享文案等不会经过 `Text`）：直接 `AppLanguage.translate("源中文")`。
  `MelodyApp` 已初始化，应用进程内任何位置可用。

### 语言标签解析

* `auto`：取 `resources.configuration.locales[0]`（空则 `Locale.getDefault()`）。`zh`：Hant/script 或 TW/HK/MO → `zh-TW`，其余 → `zh-CN`；
  `en/ja/ko/es/fr/de` 直接匹配；其它语言（如 `ru`）回退 **`en`**。
* `normalizeTag` 接受 `zh_tw`、`ZH-Hant-TW`、`en-US` 等；无法识别（或空）按 `auto`。
* 回退链：目标语言缺词条或文件缺失时，es/fr/de/ja/ko 回退到**英文**，`zh-TW` 回退到**简体中文源文**；
  `en` 缺词条直接回退源文。坏 JSON/缺文件静默当空表，不崩溃。

---

## 3. 翻译文件格式

* 扁平 JSON 对象：`{"源中文字符串": "译文"}`，UTF-8 **无 BOM**、LF、2 空格缩进、`ensure_ascii=false`。
* **键 = 运行时字符串值**（源码转义已解码：`"…\n…"` 的键包含真实换行字符；引号等按实际字符）。
* 键由 `extract.py` 从 `app/src/main/java/**/*.kt` 的字符串字面量自动抽取（只收含汉字 `\u4e00-\u9fff` 的字面量；
注释、字符字面量、普通标识符不算）。翻译文件当前 **644** 条（2.15.8 新增 10 条；2.15.9 未新增键；2.17.0 新增 34 条，535 → 569 条；2.18.0 新增 17 条，569 → 586 条；2.18.1 新增 26 条翻译，586 → 612 条；2.18.2 新增 1 条兜底文案，612 → 613 条；2.19.0 新增 12 条播放页操作按钮自定义文案，613 → 625 条；2.19.1 未新增键；2.20.0 新增 19 条：艺术家图片 10 条 + 赞赏 9 条并改写 2 条既有文案，625 → 644 条；`extracted.json` 已同步为 724 条，其中 98 条 ChangelogSheet 中文文案按设计不入 JSON，7 条匹配正则与 6 条 ReleaseNotes 小节关键字非界面文案也不入 JSON，其余用户可见词条均已补齐 7 套译文）。
* 专有名词：`QQ音乐` → `QQ Music` / `QQミュージック` / `QQ뮤직` / `QQ音樂`；`LRCLIB`、`Melody Player`、`Manrope`、`Android` 保留。
* 中文变形/标点按目标语言习惯本地化；**换行数量必须一致**（校验脚本强制）。
* 语言名本身也随界面语言本地化（如 English 界面里“简体中文”显示为 `Simplified Chinese`）。

### 3.1 精确键（522 条）

直接整句命中，例如 `"设置"` → `Settings`（含 6 条无占位符片段键，片段键见 3.3）。

### 3.2 模板键（含 `$name` / `${expr}` / printf 占位符，共 103 条）

键**按源码字面值保留占位符**，译文保留**同名**占位符（顺序/位置可调，名字不可改）：

| 源码 / 键 | en 译文 |
| --- | --- |
| `共 $queueSize 首` | `$queueSize songs` |
| `还剩 ${formatSleepRemaining(state.remainingMs)}` | `${formatSleepRemaining(state.remainingMs)} left` |
| `已扫描到 $songCount 首本地歌曲` | `Scanned $songCount local songs` |
| `确定删除「$playlistName」吗？\n歌单里的歌曲不会被删除，但此操作无法撤销。` | `Delete “$playlistName”?\nSongs in the playlist won't be deleted, but this can't be undone.` |

`translate()` 的匹配顺序：

1. **整句精确**：`map[source]`；
2. **整句模板**：键里的占位符变成捕获组，运行时拼接值代入译文里的同名占位符（名字对不上时按出现顺序兜底）；
3. **片段组合**（见 3.3）；
4. **数据源前缀**：无占位符的短标签后接 `" · "` 时只翻前缀，其余视为用户数据，如
   `QQ音乐 · 稻香 - 周杰伦` → `QQ Music · 稻香 - 周杰伦`；
5. **换行拆分**：整段含 `\n` 且前面都没命中时逐行递归翻译后拼回。

**递归翻译**仅用于“捕获值本身也是界面文案”的占位符：表达式含 `sleepTimerSummary`、`.message`，或就是设置项标题 `$title`。
例如 `当前：${sleepTimerSummary(state)}` 捕获到 `还剩 12:34`，会再翻成 `12:34 left`，最终 `Current: 12:34 left`；
`导入歌词失败：${currentNotice.message}` 里的错误文案也会被翻译；无障碍描述 `打开$title` 会连同设置项标题一起翻成 `Open App language`。
歌名、歌单名、搜索词（`${query.title}`、`$playlistName` 等）**不会**被递归翻译，避免把用户数据当词条。

> 占位符名称在源码与译文中数量不一致的键会被运行时跳过（宁可不翻，也不吞掉数字/变量）；
> 因此新增/修改译文时必须保留同名、同数量的占位符（`verify.py` 会报错）。

### 3.3 片段键（会被 `buildString` 拼进更大句子）

判定规则：键以 `" · "` 开头/结尾，或以 `，`/`、`/`；` 结尾、以 `，`/`；`/`。` 开头。译文必须保留相应边界。
当前片段（共 15 条）：

| 键 | en | 备注 |
| --- | --- | --- |
| `随机播放 · ` | `Shuffle · ` | 前缀 |
| ` · 长按左侧手柄拖动排序` | ` · Hold the left handle to reorder` | 后缀 |
| `$playCount 次 · ` | `$playCount plays · ` | 前缀（+ `3:42`） |
| ` · 空歌单` | ` · Empty playlist` | 后缀 |
| ` · $missing 首已失效` | ` · $missing unavailable` | 后缀 |
| ` · $missingCount 首已失效` | ` · $missingCount unavailable` | 后缀 |
| ` · 无时间轴` | ` · No timeline` | 后缀 |
| ` · 偏移 $it` | ` · Offset $it` | 后缀 |
| `，也可以重新搜索在线歌词。` | `, or search for online lyrics again.` | 以 `，` 开头（无歌词提示拼接） |
| `；在线歌词已在设置中关闭，\n可在设置里开启后自动搜索。` | `; online lyrics are turned off in Settings.\nTurn them on there to search automatically.` | 以 `；` 开头（无歌词提示拼接） |
| `上次完成：检查 ${state.total} 张专辑，新增 ${state.fetched} 张，` | `Last run: checked ${state.total} albums, added ${state.fetched}, ` | 以 `，` 结尾，后接下一句 |
| `备份文件包含 ${pending.data.playlists.size} 个歌单、` | `Backup contains ${pending.data.playlists.size} playlists, ` | 以 `、` 结尾（`备份文件包含 … 份手动歌词。` 由 4 条表达式拼接） |
| `${pending.data.favorites.size} 首收藏、` | `${pending.data.favorites.size} favorites, ` | 以 `、` 结尾（同上） |
| `播放速度 ${formatPlaybackSpeed(settings.playbackSpeed)} · ` | `Playback speed ${formatPlaybackSpeed(settings.playbackSpeed)} · ` | 以 ` · ` 结尾，后接 `音调 … 半音` |
| `速度 ${formatPlaybackSpeed(settings.playbackSpeed)} · ` | `Speed ${formatPlaybackSpeed(settings.playbackSpeed)} · ` | 以 ` · ` 结尾，后接 `音调 … 半音` |

示例：运行时 `随机播放 · 共 12 首 · 长按左侧手柄拖动排序` → `Shuffle · 12 songs · Hold the left handle to reorder`
（片段 `随机播放 · ` / ` · 长按...` 先拆出，中间 `共 12 首` 再按模板翻）；
`3 首 · 12 分钟 · 2 首已失效` → `3 songs · 12 min · 2 unavailable`；
`上次完成：检查 5 张专辑，新增 2 张，无匹配 1 张，失败 0 张` → `Last run: checked 5 albums, added 2, no match 1, failed 0`。

### 3.4 已知歧义 / 取舍

* **`关闭`（已消歧）**：原先源字符串同时用于睡眠定时的“Off”选项（`playback/SleepTimer.kt` 的 `SleepTimerMode.OFF`）和
  对话框按钮 / 无障碍“关闭”（`SleepTimerDialog`、`PlaylistDetailScreen` 的 contentDescription），扁平映射无法区分。
  已把 `SleepTimer.kt` 的 `SleepTimerMode.OFF` 源文改为 `"未开启"`（该键已有 Off 译文），因此
  `关闭` 现在只表示 Close：**Close / 閉じる / 닫기 / 關閉**（es: Cerrar、fr: Fermer、de: Schließen）；
  `未开启` 表示 Off：**Off / オフ / 꺼짐 / 未開啟**（es: Desactivado、fr: Désactivé、de: Deaktiviert）。
* **`${track.year} 年`** 等：ja 的译文与源文相同是正常的（日语也用“年”、`速度 … · ` 等）；zh-TW 有 77 条与源文相同（繁简同形或本就使用相同术语），均属正常。
* 未翻译的 `String`（如音乐元数据、用户输入、文件名）会原样返回，不报错。

---

## 4. 刷新流程（新增中文文案后）

在 `MelodyPlayer` 目录下执行（Windows 上把 `python` 换成本机/内置 Python 均可）：

```powershell
# 1) 重新扫描源码，更新基准快照（会打印总条数；加 --print 可列出全部词条）
python tools/i18n/extract.py

# 2) 对比当前翻译：缺失/占位符/换行/片段边界/values-xx 问题都会列出
#    加 --todo 会写出 tools/i18n/todo.json（缺失清单 + 源码位置，给译者）
python tools/i18n/verify.py --todo
```

3) 把缺失的词条按 `{"源中文": "译文"}` 补进 `en.json` / `ja.json` / `ko.json` / `zh-TW.json` / `es.json` / `fr.json` / `de.json`。**只追加/修改对应键**，不要重排或整文件重写；
   注意保留占位符、` · ` 边界、`，` 结尾、换行数量（见第 3 节）。
4) 再跑 `python tools/i18n/verify.py`：当前每个语言仍会报 1 个“缺少 106 条源码词条”错误（93 条 ChangelogSheet 设计内缺失 + 7 条匹配正则 + 6 条 ReleaseNotes 小节关键字非界面文案，退出码 1）；另有每个语言 1 条“多出 31 条过期键”警告，以及 ja 9 条 / zh-TW 82 条“与源文相同”警告，均为已知状态。除上述已知缺失外应为 `0 个错误`。
   如默认资源 `res/values/*.xml`（`strings.xml`、`widget_strings.xml`）也新增了 `string`，
   需在 `values-en/`、`values-ja/`、`values-ko/`、`values-zh-rTW/` 同名文件补齐（否则第 4 项校验报错误）。
5) 提交前确认 `extracted.json` 与 `assets/i18n/*.json` 一起更新（`--strict` 会检查）。

> `extract.py` 的抽取是“全量源码含中文的字面量”，不是只抽 UI：日志、异常、文件名模板里的中文也会进键表
> （如 `QQ音乐`、`歌词目录不可用`、`${track.year} 年`）。多翻不碍事；若某条新文案确认不需要翻译，
> 也建议保留键/译文，避免 `verify` 报“缺失”，或决定是否调整抽取过滤。

### 当前基准

* `extract.py` 本次运行结果：**700 条唯一词条**，`extracted.json` 与之同步（其中 93 条为 `ChangelogSheet.kt` 的更新日志文案，按设计不进入运行时 JSON；7 条为 `AmllTtmlClient.kt` 匹配正则、6 条为 `ReleaseNotes.kt` 小节关键字，非界面文案也不入 JSON）。
* 覆盖范围：`app/src/main/java/com/melody/player/**` 下所有含中文的 Kotlin 字符串字面量 —— `ui/`（全部界面）、
  `playback/SleepTimer.kt`（睡眠定时文案）、`data/` 与 `data/lyrics`、`data/artwork`、`data/model`
  中会展示的错误提示/来源名、`util/Format.kt`、`appwidgets`（若其源码含中文字面量）等。
  抽取器不区分“是否经过 Text”，因此 Toast、无障碍描述、通知等也会覆盖到。
* 已知未纳入运行时 JSON 的文案：
  * `ui/components/ChangelogSheet.kt` 的 **93 条**更新日志文案 —— 应用内更新日志只有中文 / 英文两套硬编码，不参与运行时翻译；`verify.py` 目前仍把这 93 条按“缺少源码词条”计入 errors，属设计内已知项，不算翻译遗漏，也**不要**补进 `assets/i18n/*.json`；
  * `AmllTtmlClient.kt` 的 **7 条匹配正则**（如 `(?i)(live|现场|演唱会|unplugged|不插电)` 等）—— 不是界面文案，按设计不进入运行时 JSON；`verify.py` 也会把这些中文正则算作缺失，按已知误差处理；
* `data/ReleaseNotes.kt` 的 **6 条小节关键字**（更新 / 安装 / 下载 / 文档 / 致谢 / 许可等）—— 用于识别发布说明小节，不是界面文案，同样不进入 JSON；
  * 2.18.0 新增的 **26 条逐字歌词来源标签 / 请求错误 / 手动导入校验提示**已在 **2.18.1** 补齐 7 套语言译文（586 → 612 键），不再缺失；
  * `values/strings.xml`（21 条）与 `values/widget_strings.xml`（24 条）—— 已提供 `values-en/ja/ko/zh-rTW` 翻译，走系统语言资源；
  * 测试源码（`app/src/test`）与文档/注释中的中文；
  * 运行时由数据拼接且没有对应源码模板的文案（见第 5 节）。

---

## 5. 已知限制与注意事项

1. **`AnnotatedString` 不翻译**：译文长度/语序变化会破坏 span 区间，故仅透传并订阅语言变化。
   当前唯一 `buildAnnotatedString`（`ForYouScreen` 的 “Melody Player”）不含中文。新增带中文的
   `buildAnnotatedString` 时，请改用普通 `Text("...")`，或先 `AppLanguage.translate(...)` 再 `append`。
2. **只能翻译“源码里出现过的中文片段/模板”**：完全由运行时数据拼出的新句子（没有对应字面量或模板键）会原样显示。
   当前已用模板/片段/前缀/换行/消息递归规则覆盖了现有源码的拼接方式：
   `buildString` 摘要（`formatSummary` + ` · 空歌单` + ` · N 首已失效`）、队列头部、累计播放次数、
   `sleepTimerSummary`、`currentNotice.message` / `failure.message`、`打开$title`、`sourceLabel` 的来源名、歌词来源徽标等。
   若新增拼接文案，请让其中至少一个片段是源码字面量，并保持同样的组合模式；或把整句改成单个模板。
3. **`关闭` 歧义已解决**：已把 `SleepTimerMode.OFF` 的源文改成 `未开启`，`关闭` 只表示 Close（见 3.4）。
4. **未做整项目 Gradle 构建**（按任务约束）：仅对 `AppLanguage.kt` + `LocalizedText.kt` 用本地
   已用真实 `en/ja/ko/zh-TW.json` 跑过行为断言；整包编译与单测以 `./gradlew testDebugUnitTest` 为准。
5. **首次切换语言同步读 assets**（`en` + 目标语言约 60KB JSON）：在 `setLanguage` 所在主线程完成，
   耗时通常为个位数毫秒；重复切换走缓存。未做异步预加载。
6. **`values-es/fr/de` 未建立**：系统级 `app_name`/小组件文案对 es/fr/de 回退英文；应用内界面由 JSON 翻译。
   如需桌面小组件/启动器名称也本地化为 es/fr/de，需后续补 `values-es`/`values-fr`/`values-de`。
7. **`AppLanguage.init` 必须早于任何 `translate`**：`MelodyApp` 已调用；其他入口（测试、Preview）未 init 时
   `setLanguage("en")` 仍不会崩，`translate` 返回源文。Previews 若需英文可在 Preview 内调用 `setLanguage`（但 Preview 无 assets）。
8. **`AppLanguage` 是进程级单例**：切换语言影响整个进程；语言状态不持久化（持久化由 `SettingsRepository.language` 负责）。
9. 不要用 `strip`/`trim` 处理待翻译源串：键是精确的运行时字符串（含首尾空格与 ` · ` 片段）。

---

## 6. 校验脚本细节

`verify.py` 检查：

| 检查 | 缺失 | 多余键 | 占位符多重集 | 换行数 | 片段边界 | 与源文相同 | values-xx |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 级别 | 错误 | 警告（`--strict` 错误） | 错误 | 错误 | 错误 | 警告（`--strict` 错误） | 缺失/空/占位符=错误，多余=警告 |

* `--langs en,ja`：只查部分语言；`--no-res`：跳过 Android 资源；`--todo`：输出 `todo.json`；
  `--strict`：严格模式（当前会因每个语言 31 条多余旧键、ja 9 条 / zh-TW 82 条同形译文以及 106 条缺失而失败，属预期，不建议在 CI 用 `--strict`）。
* 资源校验：`values-en/ja/ko/zh-rTW` 必须包含 `values/` 下每个 `*.xml` 里的全部 `string name`（当前 `strings.xml` 21 + `widget_strings.xml` 24），
  且 `%s/%d` 等 printf 占位符一致。`values-es/fr/de` 不要求。
* 当前结果（625 键）：JSON 均有效；`verify.py` 报 7 个错误（每个语言缺少 106 条：93 条 ChangelogSheet 设计内缺失 + 7 条匹配正则 + 6 条 ReleaseNotes 小节关键字非界面文案）和 9 条预期警告（7 个语言各 1 条“多出 31 条过期键”，加 ja 9 条 / zh-TW 82 条同形译文）；模板 / 换行 / 片段边界与占位符错误均为 0，用户可见词条缺失为 0。
* 这 22 条“过期键”是历史遗留，建议保留、不要为清零而删除：`备份文件包含 … 份手动歌词。` 在源码里由 4 个表达式拼接，其中只有以 `、` 结尾的两条会被运行时当作片段；整句目前靠旧的 `备份文件包含 $playlists 个歌单、$favorites 首收藏、$stats 首播放历史与 $lyrics 份手动歌词。` 模板兜底命中（见 3.3）。其余旧模板（如 `速度 $speed · 音调 $pitch 半音`、`恢复失败：$message`）与新增键重叠，可作兼容保留。
* `tools/i18n/__pycache__/` 是 Python 运行时生成，已加 `.gitignore`，不要提交。

---

## 7. 翻译维护备忘

* en/ja/ko/zh-TW 按 403 键生成，后续新增键用 keyed delta 追加（源字符串为键，插入顺序无关）；2.14.5 同步到 404 键，2.17.0（续播与睡眠定时增强）7 个语言同步到 569 键。
* 术语统一：Playlist=歌单/プレイリスト/재생목록/歌單；Sleep timer=睡眠定时/睡眠タイマー/수면 타이머/睡眠定時；
  Lyrics=歌词/歌詞/가사/歌詞；Now playing=正在播放/再生中/재생 중/正在播放；Shuffle=随机播放/シャッフル/셔플/隨機播放；
  Queue=播放队列/再生キュー/재생 대기열/播放佇列；Favorite=收藏/お気に入り/즐겨찾기/收藏。
* `Melody Player` 品牌名、`QQ Music`、`LRCLIB`、`Manrope`、`Android` 等保留。
* 语言名称：含汉字的选项文案（`跟随系统`、`简体中文`、`繁體中文`、`日本語`）按界面语言翻译
  （en: Follow system / Simplified Chinese / Traditional Chinese / Japanese；ja: システムに従う / 簡体字中国語 / 繁体字中国語 / 日本語；
  ko: 시스템 설정 따르기 / 중국어(간체) / 중국어(번체) / 일본어；zh-TW: 跟隨系統 / 簡體中文 / 繁體中文 / 日文）。
  **不含汉字**的语言名（`English`、`한국어`、`Español`、`Français`、`Deutsch`）不在抽取范围内、不经过翻译，始终以本族语显示（语言选择器的常见做法）。
