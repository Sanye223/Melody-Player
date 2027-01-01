package com.melody.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.i18n.Text

internal data class ChangelogEntry(
    val version: String,
    val date: String,
    val itemsZh: List<String>,
    val itemsEn: List<String>,
)

internal val changelogEntries: List<ChangelogEntry> = listOf(
    ChangelogEntry(
        version = "2.20.0",
        date = "2027-01-02",
        itemsZh = listOf(
            "艺术家改用真正的艺术家图片：艺术家详情页右上角菜单可设置 / 更换 / 移除自定义图片，从相册选图后自动缩放压缩并保存在本机；首页、列表与详情页统一显示同一张艺术家图片",
            "新增在线艺术家图片：没有自定义图片时，按艺术家名从 QQ 音乐 / 网易云音乐检索并缓存在本机（国内网络可直接访问，不依赖 Deezer）；只接受本名或别名完全一致，没有合格结果时回退到首张专辑封面",
            "设置 → 媒体库新增「在线艺术家图片」开关（默认开启）；关闭后不再联网获取，已缓存的图片与自定义图片照常显示；开关随备份 JSON 导出 / 恢复（旧备份按开启处理）",
            "在线图片带 7 天负缓存、并发上限 2、同一艺术家请求去重与容量淘汰；7 套语言新增 10 条艺术家图片相关译文",
            "关于页新增「赞赏」入口：可通过支付宝或微信扫码自愿支持作者；赞赏完全自愿，不影响任何功能",
        ),
        itemsEn = listOf(
            "Artists now use real artist images: the top-right menu on an artist page can set, change or remove a custom image; picked photos are scaled, compressed and saved on this device, and the same image is shown on the home page, artist lists and the artist page",
            "Added online artist images: when no custom image is set, images are looked up by artist name from QQ Music / NetEase Cloud Music and cached on device (both directly reachable from mainland China, no Deezer dependency); only an exact name or alias match is accepted, otherwise the first album cover is used as fallback",
            "Settings → Library gains an Online artist images switch (on by default); turning it off stops network lookups while cached and custom images keep showing; the switch is included in backup export / restore (older backups default to on)",
            "Online images use a 7-day negative cache, at most 2 concurrent requests, per-artist request de-duplication and size-based eviction; 10 new artist-image strings are translated into 7 languages",
            "The About page gains a Support entry: you can voluntarily tip the author by scanning the Alipay or WeChat QR code; tipping is completely voluntary and does not affect any features",
        ),
    ),
    ChangelogEntry(
        version = "2.19.1",
        date = "2027-01-01",
        itemsZh = listOf(
            "修复检查更新弹层拿不到更新内容：GitHub API 被匿名限流或没有返回正文时，改为读取该版本标签下的 raw 发布说明文件；仍不可用时抓取 Release 页面正文并解析，只有全部来源都失败才显示兜底说明",
            "更新内容解析修正：行内代码里的下划线与星号（如 player_action_buttons）不再被误当作斜体 / 粗体标记清理；HTML 兜底中的标题、条目与行内标记正确还原",
        ),
        itemsEn = listOf(
            "Fixed the update-details sheet failing to load release notes: when the GitHub API is rate-limited or returns no body, the app now reads tools/release-notes/<version>.md from that release tag, then falls back to extracting the rendered release page HTML; the fallback notice only appears when every source fails",
            "Fixed release-note parsing: underscores and asterisks inside inline code (such as player_action_buttons) are no longer treated as italic / bold markers, and headings, bullets and inline markup from the HTML fallback are restored correctly",
        ),
    ),
    ChangelogEntry(
        version = "2.19.0",
        date = "2027-01-01",
        itemsZh = listOf(
            "播放页操作按钮补齐为默认 5 个：睡眠定时、倍速与音调、均衡器、收藏、添加到歌单；12 套主题统一，歌词页不显示",
            "新增「播放页操作按钮」自定义页（设置 → 播放页外观 → 正在播放）：支持拖动排序、替换（替换成已占用动作时两者互换）、移除（可减到 0 个，整行隐藏并回收留白）、添加（最多 5 个，满 5 个置灰）与恢复默认；动作池 10 个，另含歌曲详情、分享音频文件、分享歌曲信息、下一首播放、加入播放队列",
            "播放页的均衡器按钮点击直接弹出均衡器弹窗（总开关、预设、5 段滑杆、重置、完成），总开关开启时按钮高亮；添加到歌单、歌曲详情、分享与 Toast 提示同步接入",
            "按钮顺序与选择随备份 JSON 导出 / 恢复（旧备份按默认 5 个），7 套语言新增 12 条操作按钮相关译文",
        ),
        itemsEn = listOf(
            "The now-playing action row now shows 5 buttons by default: Sleep timer, Speed & pitch, Equalizer, Add to favorites and Add to playlist; all 12 themes are supported and the lyrics page hides the row",
            "Added a Player page action buttons screen (Settings → Now playing appearance → Now playing): drag to reorder, Replace (when the target action is already used, the two swap), Remove (down to 0, hiding the whole row and reclaiming its space), Add action (up to 5, greyed out when full) and Restore defaults; the pool has 10 actions, including Song details, Share audio file, Share song info, Play next and Add to queue",
            "Tapping the Equalizer button on the now-playing screen now opens the equalizer dialog directly (master switch, presets, 5 band sliders, reset and done), and the button is highlighted when the master switch is on; add-to-playlist, song details, sharing and toast prompts are wired in as well",
            "The button order and selection are included in backup export / restore (older backups use the default 5), and 12 new action-button strings are translated into 7 languages",
        ),
    ),
    ChangelogEntry(
        version = "2.18.2",
        date = "2027-01-01",
        itemsZh = listOf(
            "关于页检查更新发现新版本时，弹出更新内容弹层（与更新日志同款底部弹层）：默认露出约 50% 屏高，上滑可展开至状态栏下沿，点遮罩、按返回键或下拉关闭",
            "弹层读取 GitHub Release 正文并只展示其中的「更新」内容：自动清理粗体、行内代码、链接与图片等 Markdown 标记；底部固定「前往下载」按钮（关于页行内不再单独显示下载按钮），点击直接打开对应版本的 Release 页面",
            "只能拿到版本号、拿不到发布正文时（例如接口被限流走了跳转页兜底），弹层显示说明文字，仍可前往 GitHub 查看完整内容并下载",
        ),
        itemsEn = listOf(
            "Checking for updates on the About page now opens an update-details sheet when a new version is found (the same bottom sheet as the changelog): it opens at about 50% of the screen height, expands up to the bottom edge of the status bar, and closes via the scrim, back or dragging down",
            "The sheet reads the GitHub release body and shows only its update section, cleaning up Markdown such as bold, inline code, links and images; a pinned Download now button at the bottom (the About page no longer shows a separate inline download button) opens that release page directly",
            "When only the version number is available without release notes (for example the API is rate-limited and the redirect page fallback is used), the sheet shows an explanatory note and still offers GitHub for the full notes and download",
        ),
    ),
    ChangelogEntry(
        version = "2.18.1",
        date = "2027-01-01",
        itemsZh = listOf(
            "修复逐字歌词与手动导入的翻译：补齐 AMLL / 网易云 YRC / QQ QRC / 酷狗 KRC 来源标签、请求超时 / 失败提示与歌词文件校验提示在 7 套语言中的译文，非中文界面不再回退显示中文原文",
        ),
        itemsEn = listOf(
            "Fixed translations for word-by-word lyrics and manual import: added translations for the AMLL / NetEase YRC / QQ QRC / Kugou KRC source labels, request timeout / failure messages and lyric file validation messages in all 7 languages, so non-Chinese interfaces no longer fall back to Chinese text",
        ),
    ),
    ChangelogEntry(
        version = "2.18.0",
        date = "2027-01-01",
        itemsZh = listOf(
            "新增逐字歌词：自动匹配 AMLL TTML / 网易云 YRC / QQ QRC / 酷狗 KRC，跟随播放逐字高亮；没有逐字时间轴时回退到逐行歌词（QQ 音乐 / LRCLIB）",
            "手动导入支持 .lrc（含增强 LRC）、.ttml、.yrc、.qrc、.krc；同名的本地逐字歌词文件优先加载；可解密的加密 KRC / QRC 自动解密，解析失败会明确提示",
            "歌词搜索面板可同时搜索逐字与逐行来源：候选显示逐字 / 行级、来源与时长，点选即保存为手动歌词并优先使用；关闭自动在线歌词时仍可手动搜索",
            "内嵌的逐行歌词会先显示，后台逐字歌词命中后平滑替换、不再闪一下；在线歌词按来源缓存到本机，下次播放无需重新联网",
            "播放页的播放模式按钮补全为四态循环：顺序播放 → 列表循环 → 单曲循环 → 随机播放，图标与提示同步变化",
            "默认歌词字号调整为 1.2×（19.2sp）；升级时旧的默认字号会自动迁移到新默认，自己设置过的字号保留",
            "关于页新增「开源致谢」分组：所有条目可点击跳转到对应的 GitHub 仓库；Jetpack Compose 与 Media3 拆分为独立条目，并补充 MeiloX、accompanist-lyrics-ui、jixunmoe-go/qrc、Coil、AMLL Hub、AMLL TTML DB 与 LRCLIB 等的致谢",
        ),
        itemsEn = listOf(
            "Added word-by-word lyrics: automatically matches AMLL TTML / NetEase YRC / QQ QRC / Kugou KRC and highlights words as they are sung, falling back to line-by-line lyrics (QQ Music / LRCLIB) when word timing is unavailable",
            "Manual import now supports .lrc (including enhanced LRC), .ttml, .yrc, .qrc and .krc; same-name local word-by-word lyric files are picked up first, encrypted KRC / QRC files are decrypted when possible, and parse failures show a clear message",
            "The lyric search panel now searches both word-by-word and line-by-line sources: candidates show word / line timing, source and duration, and tapping one saves it as manual lyrics with top priority; manual search still works with automatic online lyrics turned off",
            "Embedded line-by-line lyrics appear first and are smoothly replaced once word-by-word lyrics arrive, without a flash; online lyrics are cached on device per source so the next play needs no network request",
            "The playback mode button on the player now cycles through four states: Play in order → Repeat all → Repeat one → Shuffle, with matching icon and toast",
            "The default lyric font size is now 1.2× (19.2sp); old default sizes migrate to the new default on upgrade while custom sizes are kept",
            "The About page gains an Open-source credits section where every entry opens its GitHub repository; Jetpack Compose and Media3 are listed separately, and MeiloX, accompanist-lyrics-ui, jixunmoe-go/qrc, Coil, AMLL Hub, AMLL TTML DB and LRCLIB have been added",
        ),
    ),
    ChangelogEntry(
        version = "2.17.0",
        date = "2026-12-31",
        itemsZh = listOf(
            "新增「上次播放续播」：重新打开 App（包括进程被杀 / 重启后）恢复上次的歌曲、播放队列、进度、随机顺序与循环模式；停在原进度、不自动播放，曲库中已不存在的曲目自动跳过",
            "设置 → 播放新增「记住上次播放」开关（默认开启）：关闭后不保存也不恢复播放现场；播放队列与进度不写入备份 JSON",
            "睡眠定时增强：新增自定义 1~720 分钟、播完当前歌曲与播完当前队列；停止前最后 10 秒线性渐弱淡出",
            "播放页睡眠定时 / 倍速 / 收藏的激活态改为跟随当前歌曲封面主色（不再是主题蓝）；播放队列的随机开关、当前曲高亮与拖动手柄也跟随封面主色",
        ),
        itemsEn = listOf(
            "Added Resume last playback: reopening the app (including after the process is killed or the device restarts) restores the last song, play queue, position, shuffle order and repeat mode; playback stays paused at the saved position, and tracks no longer in the library are skipped automatically",
            "Settings → Play gains a Remember last playback switch (on by default); turning it off stops saving and restoring the session, and the queue and position are not included in backup JSON",
            "Sleep timer enhancements: custom 1–720 minutes, stop after the current song, and stop after the current queue; the last 10 seconds fade out linearly before playback stops",
            "Active sleep timer / speed / favorite buttons on the player now follow the current cover accent instead of the theme blue; the shuffle toggle, current-track highlight and drag handle in the play queue follow the cover accent too",
        ),
    ),
    ChangelogEntry(
        version = "2.16.1",
        date = "2026-12-31",
        itemsZh = listOf(
            "圆形主题进度环支持按住 / 拖动调整进度：点环上任意位置跳转，播放中保持继续播放、暂停时保持暂停",
            "收听统计新增「今日」统计（今日播放次数 / 今日收听时长 / 今日听过的曲目），卡片样式与总览卡片统一",
            "收听统计柱状图改为按住 0.3 秒显示详情，长按后直接上下滑即可滚动页面并收起提示",
            "「我的音乐」随机播放按钮改为圆形纯图标，颜色跟随当前歌曲封面主色；每次点击随机挑选第一首歌",
            "修复点击随机播放时迷你播放器闪一帧蓝色：提前预取并缓存封面主色，取色期间沿用上一首颜色",
        ),
        itemsEn = listOf(
            "The Circle theme progress ring now supports pressing and dragging to seek: tap anywhere on the ring to jump, and playback keeps playing or stays paused as before",
            "Listening stats gains a Today row (plays today / listening time today / tracks heard today) using the same card style as the overview row",
            "The Listening stats bar charts now show details after a 0.3-second hold, and swiping vertically after holding scrolls the page and dismisses the tooltip",
            "The Shuffle button on Songs is now a round icon-only button coloured from the current track's cover accent, and each tap picks a random first song",
            "Fixed a single-frame blue flash in the mini player when tapping Shuffle: cover accents are prefetched and cached, and the previous colour is kept while the new one loads",
        ),
    ),
    ChangelogEntry(
        version = "2.16.0",
        date = "2026-12-31",
        itemsZh = listOf(
            "播放页主题精简为 12 套：移除全屏、卡片、迷你、模糊卡片、半露与经典；移除「封面样式」设置，各主题按自带封面位置显示封面，旧设置自动回退到自适应",
            "播放页底部适配三键导航栏与手势导航：进度条、控制区与底部面板不再被系统导航栏遮挡，带底部面板的主题面板底边贴住导航栏",
            "调整播放页留白：睡眠 / 倍速 / 收藏操作行移到歌曲信息正下方，上下留白更均匀；顶栏歌名不再与封面页信息重复",
            "修复播放速度弹窗在部分机型上预设按钮文字换行，并加大播放速度与音调弹窗的行距",
            "更新日志正文字号放大，并补齐 GitHub 上发布过的全部历史版本（2.12.2 / 2.11.0 / 2.6.1）",
            "迷你播放器深色模式下收藏、上一曲、下一曲图标提亮；极简主题底部进度条底部留白加大",
        ),
        itemsEn = listOf(
            "Trimmed the player themes to 12: removed Full, Card, Tiny, Blur Card, Peek and Classic; removed the cover style setting so each theme uses its own cover slot, and old settings fall back to Adaptive",
            "The player page now respects the three-button navigation bar and gesture navigation: the progress bar, controls and bottom panels are no longer covered, and themes with a bottom panel keep it flush with the navigation bar",
            "Rebalanced player spacing: the sleep / speed / favorite action row now sits right under the track info with even space above and below, and the top bar title no longer duplicates info on the cover page",
            "Fixed preset labels wrapping in the playback speed dialog on some devices, and increased row spacing in the speed and pitch dialog",
            "Enlarged the changelog text and added every previously published GitHub release (2.12.2 / 2.11.0 / 2.6.1)",
            "Brightened the favorite, previous and next icons in the mini player in dark mode, and increased bottom spacing for the seek bar in the Minimal theme",
        ),
    ),
    ChangelogEntry(
        version = "2.15.9",
        date = "2026-12-31",
        itemsZh = listOf(
            "歌单详情拖动左侧手柄排序时，拖到列表下边缘或上边缘会自动滚动（与播放队列同一手感：越靠近边缘越快），长歌单可以把曲目一拖到底 / 一拖到顶",
            "被拖动的曲目改为浮在列表上层跟随手指，浮层始终留在列表视口内：自动滚动时贴住上 / 下边缘，列表滚到顶 / 底后回到对应槽位；即使原位置滚出屏幕也不会中断拖动，轻点手柄不会误触发拖动",
            "同步修正播放队列拖动排序：自动滚动途中被拖行同样贴住列表上 / 下边缘，不再短暂滚出视口",
        ),
        itemsEn = listOf(
            "In playlist details, dragging the left handle now auto-scrolls the list when you reach the bottom or top edge (same feel as the play queue: faster closer to the edge), so long playlists can be reordered all the way to the end or the top",
            "The dragged track now floats above the list and follows your finger, and the floating row always stays inside the list viewport: it pins to the top / bottom edge while auto-scrolling and returns to its slot once the list reaches the top / bottom, so the drag is not interrupted even when its original row scrolls off screen; a quick tap on the handle no longer starts a drag by mistake",
            "Also fixed in the play queue's drag-to-reorder: the dragged row now pins to the top / bottom edge while auto-scrolling instead of briefly leaving the viewport",
        ),
    ),
    ChangelogEntry(
        version = "2.15.8",
        date = "2026-12-31",
        itemsZh = listOf(
            "For you「新音乐混音」对齐上游：只从没听过或 30 天没听过的曲目里抽取，候选不足 10 首时整块隐藏；改为 5 列斜切拼贴（8 张封面 + 2×2 文字卡），点文字卡从第 1 首起按顺序播放，点单张封面则插播到下一首",
            "For you 快捷按钮升级为历史播放 / 最近添加 / 最多播放 / 我的最爱：恢复「最多播放」入口，「我的最爱」回到快捷区并取代「随机播放」",
            "新增「每日推荐」（按收听统计与收藏每日更新，最多 12 首，点标题查看全部）、「最近添加」分区与「最近 7 天」收听摘要卡片（点卡片进入收听统计）",
            "设置 → 外观新增「显示首页横幅」「显示新音乐混音」开关（默认开启）；关闭横幅后首页只显示紧凑的头像、问候语与昵称行",
            "收听统计的「收听时段分布」与「最近 30 天播放趋势」柱状图支持按住 / 拖动柱子，在该柱子上方查看时间或日期、播放次数与实际收听时长；柱宽上限 24dp 并在槽位居中，最近 7 天趋势图的柱子不再过粗",
            "修复：空曲库下「重新扫描」无响应；新音乐混音在曲库不足 8 首时的空白格、文案与起始下标问题；无播放记录时「最多播放」不可点",
        ),
        itemsEn = listOf(
            "The For you \"New music mix\" now follows upstream: it only picks from songs you haven't heard or haven't heard in the last 30 days, and the section is hidden when fewer than 10 candidates remain; the layout is now a 5-column slanted collage (8 covers + a 2×2 text card). Tapping the text card plays from the first song in order, while tapping a single cover plays it next",
            "For you quick buttons are now History / Recently added / Most played / Favorites: the \"Most played\" entry returns, and \"Favorites\" moves back to the quick buttons in place of \"Shuffle\"",
            "Added \"Daily picks\", refreshed daily from your listening stats and favorites with up to 12 songs (tap the title to see them all), plus a \"Recently added\" section and a \"Last 7 days\" listening summary card that opens Listening stats",
            "Settings → Appearance now includes \"Show home banner\" and \"Show new music mix\" switches (both on by default); turning off the banner shows a compact avatar, greeting and nickname row on the home screen",
            "The \"Hourly distribution\" and \"30-day trend\" bar charts on Listening stats now support pressing or dragging a bar to see its hour / date, play count and actual listening time above the bar; bars are capped at 24dp and centred in their slots so the 7-day trend bars no longer look oversized",
            "Fixed: \"Rescan\" did nothing with an empty library; the new music mix showed empty cells and wrong captions / start index when the library had fewer than 8 songs; \"Most played\" could not be tapped with no playback history",
        ),
    ),
    ChangelogEntry(
        version = "2.15.7",
        date = "2026-12-31",
        itemsZh = listOf(
            "新增收听统计页：For you 顶栏柱状图入口，支持最近 7 天 / 30 天 / 全部；展示总播放次数、收听时长、听过的曲目数、最常听歌曲 / 专辑 / 艺术家、24 小时时段分布、30 天趋势与最近播放",
            "收听时长改为按实际播放时间累计：暂停不计，暂停 / 切歌 / 每约 30 秒自动保存；旧播放记录没有实际时长时按曲目时长估算",
            "歌词页支持重新搜索歌词：合并搜索 QQ 音乐与 LRCLIB，点选结果即可应用为手动歌词，并可在歌词来源处移除；关闭自动在线歌词时仍可手动搜索",
            "歌单支持导入 / 导出 M3U：歌单页菜单导入新建歌单（重名自动加序号），详情页菜单导出 UTF-8 M3U；歌单详情曲目改用左侧拖动手柄排序，移除上下箭头",
            "播放统计随备份与恢复导出导入并兼容旧备份；新增文案同步 8 种语言；工程目录更名为 MelodyPlayer",
        ),
        itemsEn = listOf(
            "Added a Listening stats screen from the bar-chart icon on the For you top bar, with 7 days / 30 days / all time; shows total plays, listening time, unique tracks, top songs / albums / artists, 24-hour distribution, 30-day trend and recent plays",
            "Listening time now accumulates actual playback time (paused time excluded) and is saved on pause, track change and about every 30 seconds; older records without actual time fall back to track length",
            "Lyrics page can now search for lyrics again: searches QQ Music and LRCLIB together, tap a result to apply it as manual lyrics and remove it from the lyrics source row; manual search still works when automatic online lyrics is off",
            "Playlists support M3U import / export: import from the Playlists menu to create a new playlist (duplicate names get a number suffix) and export UTF-8 M3U from the playlist detail menu; playlist tracks now reorder with a left drag handle instead of up/down arrows",
            "Play stats are included in backup and restore with compatibility for older backups; new strings are translated into 8 languages; the project folder is renamed to MelodyPlayer",
        ),
    ),
    ChangelogEntry(
        version = "2.15.6",
        date = "2026-12-30",
        itemsZh = listOf(
            "主页面记住上次滚动位置：For you、歌曲、专辑、艺术家、歌单重新打开后回到上次浏览位置（列表与网格分别记忆）",
            "播放队列与更新日志弹层支持预测性返回手势跟手拖动，取消回弹、提交关闭；补充无障碍标题与关闭操作描述",
            "改用正式签名发布：后续版本可直接覆盖升级；旧 debug 签名版本需先卸载重装，建议先导出备份",
            "新增 GitHub Actions CI、仓库内发布脚本与 R8 mapping 归档",
        ),
        itemsEn = listOf(
            "Main tabs remember your scroll position: For you, Songs, Albums, Artists and Playlists reopen where you left off (list and grid positions are stored separately)",
            "The play queue and changelog sheets support predictive back: the sheet follows the back gesture, springs back on cancel and dismisses on commit; added accessibility titles and close action labels",
            "Release builds now use a proper release signing key: future versions can update in place, while older debug-signed installs must be uninstalled and reinstalled (back up first)",
            "Added GitHub Actions CI, in-repo release scripts and R8 mapping archiving",
        ),
    ),
    ChangelogEntry(
        version = "2.15.5",
        date = "2026-12-30",
        itemsZh = listOf(
            "播放队列与更新日志弹层按 Material 3 标准重做：28dp 顶部圆角、MD3 拖拽手柄、标准遮罩与色调高度",
            "交互改为 MD3 标准：拖动跟手、56dp 位置阈值 / 125dp/s 速度阈值、300ms FastOutSlowIn 回弹；播放队列固定露出约 9 行，不再展开全屏",
            "更新日志默认 50% 屏高，上滑可展开至状态栏下沿；点击空白处、按返回键、按住手柄或列表下拉即可关闭，不再显示右上角关闭按钮",
            "打开软件时记忆上次停留的底部页面（For you / 歌曲 / 专辑 / 艺术家 / 歌单）",
        ),
        itemsEn = listOf(
            "Reworked the play queue and changelog sheets to Material 3 standards: 28dp top corners, MD3 drag handle, standard scrim and tonal elevation",
            "MD3 interactions: finger-following drag, 56dp positional / 125dp/s velocity thresholds, 300ms FastOutSlowIn settle; the play queue stays at about 9 rows and no longer expands to full screen",
            "The changelog opens at 50% screen height and expands up to the bottom edge of the status bar; tap the scrim, press back, or drag the handle / list down to dismiss, with no top-right close button",
            "The app remembers the last bottom tab (For you / Songs / Albums / Artists / Playlists) when reopened",
        ),
    ),
    ChangelogEntry(
        version = "2.15.4",
        date = "2026-12-30",
        itemsZh = listOf(
            "开启 R8 代码压缩与资源压缩，安装包体积从约 16MB 降到约 4.8MB，功能与界面保持不变",
        ),
        itemsEn = listOf(
            "Enabled R8 code shrinking and resource shrinking; the APK drops from about 16 MB to about 4.8 MB with no feature or UI changes",
        ),
    ),
    ChangelogEntry(
        version = "2.15.3",
        date = "2026-12-30",
        itemsZh = listOf(
            "更新日志弹窗改为参考播放队列的自定义底部弹层：默认约 60% 屏高，上滑跟手展开至状态栏下沿，不覆盖通知栏 / 状态栏",
            "全屏态下滑先收回约 60% 并停住，再下滑关闭；标题固定、内容区滚动，点遮罩 / 关闭按钮 / 返回键均可收起",
        ),
        itemsEn = listOf(
            "Reworked the changelog sheet as a custom bottom sheet following the play queue: opens at about 60% screen height, follows your finger up to the bottom edge of the status bar without covering it",
            "From full screen, swiping down collapses back to about 60% and stops; swipe down again to dismiss. Sticky title, scrollable content, and scrim / close button / back all dismiss it",
        ),
    ),
    ChangelogEntry(
        version = "2.15.2",
        date = "2026-12-30",
        itemsZh = listOf(
            "更新或首次安装后第一次打开自动弹出更新日志，记录已读版本后不再重复弹出",
            "更新日志弹窗默认约 60% 屏高，在顶部继续上滑可展开到全屏，内容在弹窗内滚动查看",
        ),
        itemsEn = listOf(
            "The changelog now pops up automatically on first launch after an update or fresh install, and won't repeat once the version is marked as read",
            "The changelog bottom sheet now opens at about 60% screen height, can expand to full screen by swiping up, and scrolls its content",
        ),
    ),
    ChangelogEntry(
        version = "2.15.1",
        date = "2026-12-30",
        itemsZh = listOf(
            "通知栏新增「随机播放」与「收藏当前歌曲」按钮，图标状态与 App 内实时同步",
            "通知栏小图标换成应用自己的音符图标",
            "关于页「更新日志」改为应用内底部弹窗，直接查看历史更新内容",
        ),
        itemsEn = listOf(
            "Added Shuffle and Favorite buttons to the media notification, with icon state synced live with the app",
            "Replaced the notification small icon with the app's own music note",
            "The About screen's Changelog now opens an in-app bottom sheet with the full history",
        ),
    ),
    ChangelogEntry(
        version = "2.15.0",
        date = "2026-12-30",
        itemsZh = listOf(
            "播放队列拖到列表边缘自动滚动，折叠态随滚动展开到全屏",
            "新增 4 款 MD3 风格应用图标（浅蓝 / 紫色 / 深色 / 单色），切换不闪退",
            "播放页睡眠按钮改为未开启空心、开启实心，颜色与相邻按钮一致",
            "新增播放速度（0.5–2.0×）与音调（-6~+6 半音）、5 段均衡器与预设",
            "新增备份与恢复（JSON 导出 / 导入，支持合并恢复与覆盖恢复）",
        ),
        itemsEn = listOf(
            "Queue items auto-scroll when dragged to the list edges, and the folded sheet expands while scrolling",
            "Added 4 MD3-style app icons (Light blue / Purple / Dark / Mono) with crash-free switching",
            "Player sleep button is now outlined when off and filled when on, matching neighbouring buttons",
            "Added playback speed (0.5–2.0×) and pitch (-6 to +6 semitones), a 5-band equalizer and presets",
            "Added backup & restore (JSON export / import with merge and overwrite restore)",
        ),
    ),
    ChangelogEntry(
        version = "2.14.7",
        date = "2026-12-30",
        itemsZh = listOf(
            "设置页改为按类型归类的二级菜单，语言入口留在首页",
            "新增独立关于页、GPL-3.0 许可证页与检查更新",
        ),
        itemsEn = listOf(
            "Settings is now a two-level menu grouped by type, with Language kept on the home screen",
            "Added a dedicated About screen, GPL-3.0 licence viewer and update checking",
        ),
    ),
    ChangelogEntry(
        version = "2.14.6",
        date = "2026-12-30",
        itemsZh = listOf(
            "网格大小精简为 1~4 列，For you 首页专辑恢复默认方形卡片",
            "全部 18 套主题的睡眠 / 收藏按钮与分页圆点跟随封面滑动",
            "播放队列手势重做：折叠态上滑展开、下滑两段式收起",
        ),
        itemsEn = listOf(
            "Grid size trimmed to 1–4 columns; For you album sections restored to default square cards",
            "Sleep/favorite buttons and page dots on all 18 themes now slide with the cover",
            "Reworked queue gestures: swipe up to expand, two-stage swipe down to collapse",
        ),
    ),
    ChangelogEntry(
        version = "2.14.5",
        date = "2026-12-29",
        itemsZh = listOf(
            "歌曲 / 专辑 / 艺术家 / 歌单右上角改为两级菜单，艺术家可显示专辑艺术家",
            "修复歌词页切换时封面下移与底栏标签折行错位",
        ),
        itemsEn = listOf(
            "Songs / Albums / Artists / Playlists now use a two-level top-right menu; Artists can show album artists",
            "Fixed cover shifting down on the lyrics page and bottom-nav labels wrapping",
        ),
    ),
    ChangelogEntry(
        version = "2.14.4",
        date = "2026-12-29",
        itemsZh = listOf(
            "重做歌词页进度条跳转弹簧动效，高亮行落点回到视口 24%",
        ),
        itemsEn = listOf(
            "Reworked lyrics progress-bar seeking spring; focus line lands at 24% of the viewport",
        ),
    ),
    ChangelogEntry(
        version = "2.14.3",
        date = "2026-12-29",
        itemsZh = listOf(
            "修复大幅滑动歌词后滚入末尾空白、2 秒后才回正的问题",
        ),
        itemsEn = listOf(
            "Fixed lyrics scrolling into a blank tail after large swipes and only recovering after 2 seconds",
        ),
    ),
    ChangelogEntry(
        version = "2.14.1 / 2.14.2",
        date = "2026-12-29",
        itemsZh = listOf(
            "歌词页隐藏睡眠 / 收藏按钮与分页圆点；网格样式与排序移到各页右上角菜单",
            "歌单页新增卡片列表 / 双列网格样式",
        ),
        itemsEn = listOf(
            "Hid sleep/favorite buttons and page dots on the lyrics page; moved grid style and sorting to each page's top-right menu",
            "Added card list / two-column grid style to the Playlists page",
        ),
    ),
    ChangelogEntry(
        version = "2.14.0",
        date = "2026-12-29",
        itemsZh = listOf(
            "新增 18 套播放页主题、6 种封面样式、8 种切换动效与 7 款桌面小组件",
            "新增 AMOLED、Manrope 字体、自定义主色与 8 种语言",
        ),
        itemsEn = listOf(
            "Added 18 player themes, 6 cover styles, 8 cover transitions and 7 home-screen widgets",
            "Added AMOLED, Manrope font, custom accent colours and 8 languages",
        ),
    ),
    ChangelogEntry(
        version = "2.12.2",
        date = "2026-12-28",
        itemsZh = listOf(
            "应用名改为 Melody Player，包名统一为 com.melody.player；旧版 Melody Retro（com.melody.retro）保留为独立应用，收藏、播放历史和设置不会自动迁移",
            "新增睡眠定时：15 / 30 / 60 分钟后自动暂停，或播完当前歌曲后暂停，关闭播放页后仍然有效",
            "修复在线歌词与封面搜索：改用联想搜索 + 单曲详情补齐专辑、时长与封面，标题带括号等说明时自动精简关键词，LRCLIB 支持精简标题重试",
            "切歌时请求取消不再误报错误或覆盖新歌歌词；无音频权限时权限页底部不再露出多余面板",
        ),
        itemsEn = listOf(
            "Renamed the app to Melody Player with the package com.melody.player; the older Melody Retro (com.melody.retro) stays as a separate app and favorites, history and settings are not migrated automatically",
            "Added a sleep timer: pause after 15 / 30 / 60 minutes or after the current song finishes; it keeps working after closing the player page",
            "Fixed online lyrics and cover search: switched to suggestion search plus track details for album, duration and cover, trims bracketed notes from titles automatically, and LRCLIB retries with a simplified title",
            "Cancelled requests on track change no longer report false errors or overwrite the new song's lyrics; the permission page no longer shows an extra player panel at the bottom without audio permission",
        ),
    ),
    ChangelogEntry(
        version = "2.11.0",
        date = "2026-10-27",
        itemsZh = listOf(
            "新增 For you 首页：最近播放歌手的横幅与问候语、历史播放 / 最近添加 / 我的最爱 / 随机播放入口、新音乐混音拼贴、最多播放与最近播放的专辑 / 艺术家分组，全部可点进对应列表",
            "新增收藏（我的最爱）：播放页顶栏与迷你播放器的心形收藏，收藏列表显示每首的播放次数",
            "播放历史与次数分离：点开播放立即进历史，播放满 30 秒才计一次数；历史页可切换「最近播放排序 / 播放次数排序」",
            "新增个人资料：自定义 For you 横幅图与昵称",
            "统一圆角梯度、迷你播放器顶边分界线、专辑与艺术家页补刷新入口、歌词来源标轻量化；修复二级页返回后不能立刻触控",
        ),
        itemsEn = listOf(
            "Added the For you home page: banner and greeting from your recent artist, History / Recently added / Favorites / Shuffle entries, the new music mix collage, and most played / recently played albums and artists, all opening their list pages",
            "Added favorites: heart buttons in the player top bar and mini player, with play counts shown in the favorites list",
            "Split playback history from play counts: opening a track records history immediately while a play is counted after 30 seconds; the history page can sort by recently played or play count",
            "Added a profile page with a custom For you banner image and nickname",
            "Unified corner radii, added the mini player top divider, added rescan entries to Albums / Artists, toned down the lyrics source label, and fixed pages not responding to taps right after going back",
        ),
    ),
    ChangelogEntry(
        version = "2.6.1",
        date = "2026-10-27",
        itemsZh = listOf(
            "首个公开发布版本（Melody Retro）：本地音乐播放器，主题色随当前歌曲封面实时提取",
            "歌曲页顶栏常驻，搜索按钮固定在右上角，点开在标题下方展开搜索栏",
            "播放页抽屉整块跟手平移，迷你播放器长在面板顶部，跟着手指一起上移、淡出",
            "修复抽屉收起位置算错导致面板连同迷你播放器被推出屏幕",
        ),
        itemsEn = listOf(
            "First public release (Melody Retro): a local music player whose theme colours are extracted live from the current album art",
            "The Songs page top bar stays visible, the search button stays pinned to the top right and opens a search field below the title",
            "The player sheet translates as one piece with your finger, and the mini player sits at its top and moves and fades with it",
            "Fixed a wrong collapsed position that pushed the whole panel including the mini player off screen",
        ),
    ),
)

/** 当前版本号大于上次已读版本号时，首次打开需要弹出更新日志（首次安装或更新后都触发）。 */
fun shouldShowChangelogOnLaunch(currentVersionCode: Int, lastSeenVersionCode: Int): Boolean =
    currentVersionCode > lastSeenVersionCode

/** 默认弹出时露出的屏高比例（50%）。 */
private const val CHANGELOG_COLLAPSED_HEIGHT_FRACTION = 0.50f

/**
 * 关于页的更新日志弹层：按 Material 3 标准实现（见 [Md3BottomSheet]），
 * 默认露出约 50% 屏高，上滑可展开至状态栏下沿，下滑可收起 / 关闭；标题固定、内容区滚动。
 */
@Composable
fun ChangelogBottomSheet(onDismiss: () -> Unit) {
    val languageTag = AppLanguage.currentTag.value
    val useChinese = languageTag.startsWith("zh")
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    Md3BottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.zIndex(21f),
        sheetTitle = "更新日志",
        collapsedTop = { fullHeightPx, _ ->
            fullHeightPx * (1f - CHANGELOG_COLLAPSED_HEIGHT_FRACTION)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "更新日志",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = 24.dp + with(density) { navBarBottomPx.toDp() },
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            changelogEntries.forEach { entry ->
                ChangelogCard(entry, useChinese)
            }
        }
    }
}
@Composable
private fun ChangelogCard(entry: ChangelogEntry, useChinese: Boolean) {
    val items = if (useChinese) entry.itemsZh else entry.itemsEn
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "v${entry.version}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = entry.date,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    lineHeight = 18.sp,
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
