package com.melody.player.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import com.melody.player.BuildConfig
import com.melody.player.data.AppSettings
import com.melody.player.data.MediaLibraryRepository
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melody.player.data.SettingsRepository
import com.melody.player.data.artwork.ArtworkBackfill
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.SleepTimerState
import com.melody.player.playback.sleepTimerSummary
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.SleepTimerDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    songCount: Int,
    folders: List<String>,
    sleepTimer: SleepTimerState,
    onSetSleepTimer: (SleepTimerMode) -> Unit,
    onThemeMode: (Int) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onSortOrder: (Int) -> Unit,
    onOnlineLyrics: (Boolean) -> Unit,
    onOnlineArtwork: (Boolean) -> Unit,
    onShowTrackInfo: (Boolean) -> Unit,
    onLyricFontScale: (Float) -> Unit,
    onLyricSpacing: (Int) -> Unit,
    onLyricOffsetMs: (Int) -> Unit,
    onMinDurationMs: (Long) -> Unit,
    onExcludedDirs: (Set<String>) -> Unit,
    onRescan: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backfill by ArtworkBackfill.state.collectAsStateWithLifecycle()
    var showSleepTimer by remember { mutableStateOf(false) }
    var showExcludedFolders by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            item { SectionTitle("外观") }

            item {
                SettingsGroup {
                    Text(
                        text = "主题模式",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.Settings,
                        title = "跟随系统",
                        selected = settings.themeMode == SettingsRepository.THEME_SYSTEM,
                        onClick = { onThemeMode(SettingsRepository.THEME_SYSTEM) },
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.LightMode,
                        title = "浅色",
                        selected = settings.themeMode == SettingsRepository.THEME_LIGHT,
                        onClick = { onThemeMode(SettingsRepository.THEME_LIGHT) },
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "深色",
                        selected = settings.themeMode == SettingsRepository.THEME_DARK,
                        onClick = { onThemeMode(SettingsRepository.THEME_DARK) },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = supportsDynamicColor()) {
                                if (supportsDynamicColor()) onDynamicColor(!settings.dynamicColor)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("动态取色", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (supportsDynamicColor()) {
                                    "使用壁纸生成的 Material You 配色"
                                } else {
                                    "需要 Android 12 及以上系统"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.dynamicColor && supportsDynamicColor(),
                            onCheckedChange = { if (supportsDynamicColor()) onDynamicColor(it) },
                            enabled = supportsDynamicColor(),
                        )
                    }
                }
            }

            item { SectionTitle("歌曲列表") }

            item {
                SettingsGroup {
                    ChoiceRow(
                        icon = Icons.Rounded.MusicNote,
                        title = "按标题排序",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_TITLE,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_TITLE) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.MusicNote,
                        title = "按添加时间排序",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_RECENT,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_RECENT) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.MusicNote,
                        title = "按艺术家排序",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_ARTIST,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_ARTIST) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.Album,
                        title = "按专辑排序",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_ALBUM,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_ALBUM) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.Timer,
                        title = "按时长排序（长→短）",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_DURATION,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_DURATION) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "按年份排序（新→旧）",
                        selected = settings.sortOrder == MediaLibraryRepository.SORT_YEAR,
                        onClick = { onSortOrder(MediaLibraryRepository.SORT_YEAR) },
                    )
                }
            }

            item { SectionTitle("歌词") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOnlineLyrics(!settings.onlineLyrics) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notes,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("在线歌词", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "优先 QQ音乐，其次 LRCLIB；仅发送歌名/艺术家/时长",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.onlineLyrics,
                            onCheckedChange = onOnlineLyrics,
                        )
                    }
                }
            }

            item { SectionTitle("封面") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOnlineArtwork(!settings.onlineArtwork) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("在线专辑封面", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "缺少内嵌封面时，按专辑名/艺术家联网检索并缓存在本机",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.onlineArtwork,
                            onCheckedChange = onOnlineArtwork,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = backfillSummary(backfill),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (backfill.running) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { backfill.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (backfill.total > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "已检查 ${backfill.processed}/${backfill.total}，新增 ${backfill.fetched} 张",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { ArtworkBackfill.cancel() }) { Text("停止") }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                // 手动补全是明确的用户意图：忽略负缓存重试一次，本地已有的封面仍会跳过
                                onClick = { ArtworkBackfill.start(scope, context, force = true) },
                                enabled = settings.onlineArtwork,
                            ) { Text("补全缺失封面") }
                        }
                    }
                }
            }

            item { SectionTitle("正在播放") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onShowTrackInfo(!settings.showTrackInfo) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("歌曲信息", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "在播放界面显示文件格式、比特率与采样频率",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.showTrackInfo,
                            onCheckedChange = onShowTrackInfo,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSleepTimer = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("睡眠定时", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = sleepTimerSummary(sleepTimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (sleepTimer.isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "打开睡眠定时",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionTitle("歌词设置") }

            item {
                SettingsGroup {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        LyricSettingSlider(
                            title = "歌词字号",
                            valueLabel = String.format(Locale.US, "%.1f×", settings.lyricFontScale),
                            value = settings.lyricFontScale,
                            range = SettingsRepository.MIN_LYRIC_FONT_SCALE..
                                SettingsRepository.MAX_LYRIC_FONT_SCALE,
                            steps = 6,
                            onChange = onLyricFontScale,
                        )
                        Spacer(Modifier.height(10.dp))
                        LyricSettingSlider(
                            title = "上下间距",
                            valueLabel = "${settings.lyricSpacing} dp",
                            value = settings.lyricSpacing.toFloat(),
                            range = SettingsRepository.MIN_LYRIC_SPACING.toFloat()..
                                SettingsRepository.MAX_LYRIC_SPACING.toFloat(),
                            steps = 10,
                            onChange = { onLyricSpacing(it.roundToInt()) },
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("歌词时间偏移", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "正数 = 歌词延后，负数 = 歌词提前",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatLyricOffset(settings.lyricOffsetMs),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (settings.lyricOffsetMs == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    onLyricOffsetMs(
                                        SettingsRepository.stepLyricOffsetMs(settings.lyricOffsetMs, -1)
                                    )
                                },
                                enabled = settings.lyricOffsetMs > SettingsRepository.MIN_LYRIC_OFFSET_MS,
                            ) { Text("−0.5s") }
                            TextButton(
                                onClick = {
                                    onLyricOffsetMs(
                                        SettingsRepository.stepLyricOffsetMs(settings.lyricOffsetMs, 1)
                                    )
                                },
                                enabled = settings.lyricOffsetMs < SettingsRepository.MAX_LYRIC_OFFSET_MS,
                            ) { Text("+0.5s") }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { onLyricOffsetMs(SettingsRepository.DEFAULT_LYRIC_OFFSET_MS) },
                                enabled = settings.lyricOffsetMs != SettingsRepository.DEFAULT_LYRIC_OFFSET_MS,
                            ) { Text("重置") }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    LyricPreview(
                        fontScale = settings.lyricFontScale,
                        spacingDp = settings.lyricSpacing,
                    )
                }
            }

            item { SectionTitle("媒体库") }

            item {
                SettingsGroup {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "已扫描到 $songCount 首本地歌曲",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRescan) { Text("重新扫描") }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("扫描设置", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "最短时长：忽略更短的音频，0 表示不按长度过滤",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatMinDuration(settings.minDurationMs),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    onMinDurationMs(
                                        SettingsRepository.stepMinDurationMs(settings.minDurationMs, -1)
                                    )
                                },
                                enabled = settings.minDurationMs > SettingsRepository.MIN_SCAN_DURATION_MS,
                            ) { Text("−5s") }
                            TextButton(
                                onClick = {
                                    onMinDurationMs(
                                        SettingsRepository.stepMinDurationMs(settings.minDurationMs, 1)
                                    )
                                },
                                enabled = settings.minDurationMs < SettingsRepository.MAX_SCAN_DURATION_MS,
                            ) { Text("+5s") }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { onMinDurationMs(SettingsRepository.DEFAULT_SCAN_DURATION_MS) },
                                enabled = settings.minDurationMs != SettingsRepository.DEFAULT_SCAN_DURATION_MS,
                            ) { Text("恢复默认") }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showExcludedFolders = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("排除的文件夹", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = excludedDirsSummary(settings.excludedDirs.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.excludedDirs.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "选择排除的文件夹",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionTitle("关于") }

            item {
                SettingsGroup {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Melody Player", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "版本 ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "本地音乐播放器 · 封面取色 · 仅在线歌词与封面按需联网，不上传音频文件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showSleepTimer) {
        SleepTimerDialog(
            state = sleepTimer,
            onSelect = onSetSleepTimer,
            onDismiss = { showSleepTimer = false },
        )
    }

    if (showExcludedFolders) {
        ExcludedFoldersDialog(
            folders = folders,
            excluded = settings.excludedDirs,
            onConfirm = { selected ->
                onExcludedDirs(selected)
                showExcludedFolders = false
            },
            onDismiss = { showExcludedFolders = false },
        )
    }
}

private fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** 把歌词偏移格式化为带符号的秒：+0.5s / -0.5s / 0.0s。 */
private fun formatLyricOffset(offsetMs: Int): String {
    if (offsetMs == 0) return "0.0s"
    val sign = if (offsetMs > 0) "+" else "-"
    return String.format(Locale.US, "%s%.1fs", sign, kotlin.math.abs(offsetMs) / 1000f)
}

/** 把最短时长格式化为「15 秒 / 1 分 30 秒 / 5 分钟」，让用户一眼看出当前阈值。 */
private fun formatMinDuration(minDurationMs: Long): String {
    val totalSeconds = minDurationMs.coerceAtLeast(0L) / 1000L
    return when {
        totalSeconds < 60L -> "$totalSeconds 秒"
        totalSeconds % 60L == 0L -> "${totalSeconds / 60L} 分钟"
        else -> "${totalSeconds / 60L} 分 ${totalSeconds % 60L} 秒"
    }
}

/** 排除文件夹行的摘要文案：未排除 / 已排除 N 个。 */
private fun excludedDirsSummary(excludedCount: Int): String =
    if (excludedCount <= 0) "未排除" else "已排除 $excludedCount 个"

/**
 * 选择要排除的文件夹。
 *
 * 进入对话框时拍一份快照，勾选只改本地草稿：点「完成」才真正写回设置，
 * 取消 / 点空白 / 返回键都不会改动已保存的排除列表。
 * 列表用 [LazyColumn] + 高度上限，避免目录很多时把对话框撑出屏幕。
 */
@Composable
private fun ExcludedFoldersDialog(
    folders: List<String>,
    excluded: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    // 已排除但本次没扫描到的旧目录也要列出来，否则用户没法取消勾选它
    val entries = remember(folders, excluded) {
        (folders + excluded).distinct().sorted()
    }
    var draft by remember(excluded) { mutableStateOf(excluded) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("排除的文件夹") },
        text = {
            Column {
                Text(
                    text = if (entries.isEmpty()) {
                        "还没有扫描到任何文件夹。"
                    } else {
                        "勾选的文件夹（含子文件夹）里的歌曲不会出现在媒体库中。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entries.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                    ) {
                        items(entries, key = { it }) { folder ->
                            val checked = folder in draft
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draft = if (checked) draft - folder else draft + folder
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { next ->
                                        draft = if (next) draft + folder else draft - folder
                                    },
                                )
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text("完成") }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { draft = emptySet() },
                    enabled = draft.isNotEmpty(),
                ) { Text("全部恢复") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun ChoiceRow(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** 设置页里"补全缺失封面"的状态文案。 */
private fun backfillSummary(state: ArtworkBackfill.State): String = when {
    state.running -> "正在检查媒体库，只会给缺少封面的专辑联网检索…"
    state.finished && state.cancelled ->
        "已停止：新增 ${state.fetched} 张，无匹配 ${state.noMatch} 张，失败 ${state.failed} 张"
    state.finished ->
        "上次完成：检查 ${state.total} 张专辑，新增 ${state.fetched} 张，" +
            "无匹配 ${state.noMatch} 张，失败 ${state.failed} 张"
    else -> "只处理本地没有内嵌封面的专辑；已缓存的不会重复下载。"
}

/** 设置页里的滑块行：左侧标题，右侧当前值。 */
@Composable
private fun LyricSettingSlider(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
        )
    }
}

/** 字号 / 间距的实时预览：高亮行用播放控件主色，和歌词页保持一致。 */
@Composable
private fun LyricPreview(fontScale: Float, spacingDp: Int) {
    val base = MaterialTheme.typography.bodyLarge
    val style = base.copy(
        fontSize = base.fontSize * fontScale,
        lineHeight = base.lineHeight * fontScale,
    )
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = "跌倒了就不敢继续往前走",
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.padding(vertical = spacingDp.dp),
        )
        Text(
            text = "为什么人要这么的脆弱 堕落",
            style = style,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = spacingDp.dp),
        )
    }
}
