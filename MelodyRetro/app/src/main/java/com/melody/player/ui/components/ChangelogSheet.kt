package com.melody.player.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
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
)

/** 当前版本号大于上次已读版本号时，首次打开需要弹出更新日志（首次安装或更新后都触发）。 */
fun shouldShowChangelogOnLaunch(currentVersionCode: Int, lastSeenVersionCode: Int): Boolean =
    currentVersionCode > lastSeenVersionCode

/** 关于页的更新日志底部弹窗：默认弹出约 60% 屏高，在顶部继续上滑可展开到全屏，内容可滚动；仅中文和英文。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogBottomSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val languageTag = AppLanguage.currentTag.value
    val useChinese = languageTag.startsWith("zh")
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapsedHeight = screenHeight * 0.56f
    val expandedHeight = (screenHeight - statusBarHeight).coerceAtLeast(collapsedHeight)
    var expanded by remember { mutableStateOf(false) }
    val sheetHeight by animateDpAsState(
        targetValue = if (expanded) expandedHeight else collapsedHeight,
        label = "changelogHeight",
    )
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val expandThreshold = with(density) { 48.dp.toPx() }
    val nestedScrollConnection = remember(expanded, scrollState, expandThreshold) {
        var dragAccum = 0f
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val atTop = scrollState.value == 0
                if (!expanded && atTop && available.y < 0f) {
                    dragAccum += available.y
                    if (dragAccum < -expandThreshold) {
                        expanded = true
                        dragAccum = 0f
                    }
                    return Offset(0f, available.y)
                }
                if (expanded && atTop && available.y > 0f) {
                    dragAccum += available.y
                    if (dragAccum > expandThreshold) {
                        expanded = false
                        dragAccum = 0f
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                dragAccum = 0f
                return Velocity.Zero
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .nestedScroll(nestedScrollConnection)
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "更新日志",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                changelogEntries.forEach { entry ->
                    ChangelogCard(entry, useChinese)
                }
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
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
