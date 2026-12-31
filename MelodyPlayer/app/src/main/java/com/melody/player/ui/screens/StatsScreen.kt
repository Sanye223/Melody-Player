package com.melody.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melody.player.data.AlbumPlayRank
import com.melody.player.data.ArtistPlayRank
import com.melody.player.data.PlayEvent
import com.melody.player.data.PlayStat
import com.melody.player.data.PlayStatsAnalytics
import com.melody.player.data.StatsOverview
import com.melody.player.data.StatsRange
import com.melody.player.data.TodayStats
import com.melody.player.data.TrackPlayRank
import com.melody.player.data.model.Track
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.AlbumArt
import com.melody.player.ui.i18n.Text
import com.melody.player.util.formatDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 把图表内的横坐标映射到柱子下标；越界夹到首尾，空数据返回 0。 */
internal fun barIndexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0 || width <= 0f) return 0
    val clampedX = x.coerceIn(0f, width - 0.001f)
    return ((clampedX / width) * count).toInt().coerceIn(0, count - 1)
}

/** 柱状图长按多久显示提示（比系统长按 0.5 秒更跟手）。 */
private const val BAR_LONG_PRESS_MS = 300L

/** 柱宽占槽位的比例；柱子超过 [MAX_BAR_WIDTH] 时按上限收窄并居中，避免 7 天图表出现粗胶囊。 */
private const val BAR_WIDTH_FRACTION = 0.72f
private val MAX_BAR_WIDTH = 24.dp

/** 柱子的槽位宽度；柱子在其中居中。供绘制与提示浮层共用，保证横坐标映射一致。 */
internal fun barSlotWidth(chartWidth: Float, count: Int): Float =
    if (count <= 0) 0f else chartWidth / count

/** 柱子实际宽度：槽位的 [BAR_WIDTH_FRACTION]，且不超过 [maxWidth]。 */
internal fun barDrawWidth(slotWidth: Float, maxWidth: Float = Float.MAX_VALUE): Float {
    if (slotWidth <= 0f) return 0f
    val capped = slotWidth * BAR_WIDTH_FRACTION
    return (if (capped > maxWidth) maxWidth else capped).coerceAtLeast(1f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    tracks: List<Track>,
    stats: Map<Long, PlayStat>,
    events: List<PlayEvent>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var range by remember { mutableStateOf(StatsRange.ALL) }
    val now = remember(range, stats, events) { System.currentTimeMillis() }
    val overview = remember(tracks, stats, events, range, now) {
        PlayStatsAnalytics.compute(
            tracks = tracks,
            stats = stats,
            events = events,
            range = range,
            now = now,
        )
    }
    val today = remember(tracks, events, now) {
        PlayStatsAnalytics.today(
            tracks = tracks,
            events = events,
            now = now,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text("收听统计") },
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StatsRangeSelector(range = range, onSelect = { range = it })
            }
            item {
                TodayCard(today)
            }

            if (overview.isEmpty) {
                item {
                    StatsEmptyCard()
                }
            } else {
                item {
                    SummaryRow(overview)
                }
                item {
                    Text(
                        text = "收听时长按实际播放累计；旧记录按曲目时长估算",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }

                if (overview.eventCount == 0) {
                    item {
                        StatsNoteCard(
                            text = "时段分布和播放趋势从本版本开始记录；旧数据只参与全时段榜单。",
                        )
                    }
                } else {
                    item {
                        BarChartCard(
                            title = "收听时段分布",
                            subtitle = "按本地时间统计",
                            bars = overview.hourlyPlays,
                            labels = listOf("0:00", "6:00", "12:00", "18:00", "23:00"),
                            tooltipLabels = remember {
                                (0..23).map { String.format(Locale.getDefault(), "%02d:00", it) }
                            },
                            durations = overview.hourlyDurationMs,
                        )
                    }
                    item {
                        val buckets = overview.dailyBuckets
                        val dayFormat = remember { SimpleDateFormat("M/d", Locale.getDefault()) }
                        val dayLabels = remember(buckets) {
                            if (buckets.size >= 2) {
                                listOf(
                                    dayFormat.format(Date(buckets.first().dayStartMs)),
                                    dayFormat.format(Date(buckets[buckets.size / 2].dayStartMs)),
                                    dayFormat.format(Date(buckets.last().dayStartMs)),
                                )
                            } else {
                                emptyList()
                            }
                        }
                        val dayTooltipLabels = remember(buckets) {
                            buckets.map { dayFormat.format(Date(it.dayStartMs)) }
                        }
                        BarChartCard(
                            title = if (range == StatsRange.WEEK) "最近 7 天播放趋势" else "最近 30 天播放趋势",
                            subtitle = null,
                            bars = buckets.map { it.plays },
                            labels = dayLabels,
                            tooltipLabels = dayTooltipLabels,
                            durations = buckets.map { it.durationMs },
                        )
                    }
                }

                if (overview.topTracks.isNotEmpty()) {
                    item {
                        TopTracksCard(
                            ranks = overview.topTracks,
                            onPlay = { index ->
                                onPlayTracks(overview.topTracks.map { it.track }, index)
                            },
                        )
                    }
                }
                if (overview.topAlbums.isNotEmpty()) {
                    item { TopAlbumsCard(overview.topAlbums) }
                }
                if (overview.topArtists.isNotEmpty()) {
                    item { TopArtistsCard(overview.topArtists) }
                }
                if (overview.recentPlays.isNotEmpty()) {
                    item { RecentPlaysCard(overview) }
                }
            }
        }
    }
}

@Composable
private fun StatsRangeSelector(range: StatsRange, onSelect: (StatsRange) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatsRange.entries.forEach { option ->
            val selected = option == range
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelect(option) },
                shape = RoundedCornerShape(50),
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = when (option) {
                        StatsRange.WEEK -> "最近 7 天"
                        StatsRange.MONTH -> "最近 30 天"
                        StatsRange.ALL -> "全部"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun StatsEmptyCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(text = "还没有播放记录", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "播放几首歌后，这里会显示你的收听统计。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TodayCard(today: TodayStats) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SummaryCard(
            value = today.plays.toString(),
            label = "今日播放次数",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        SummaryCard(
            value = formatDuration(today.listenedDurationMs),
            label = "今日收听时长",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        SummaryCard(
            value = today.uniqueTracks.toString(),
            label = "今日听过的曲目",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun SummaryRow(overview: StatsOverview) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SummaryCard(
            value = overview.totalPlays.toString(),
            label = "总播放次数",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        SummaryCard(
            value = formatDuration(overview.listenedDurationMs),
            label = "收听时长",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        SummaryCard(
            value = overview.uniqueTracks.toString(),
            label = "听过的曲目数",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun SummaryCard(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun StatsNoteCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun StatsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            content()
        }
    }
}

@Composable
private fun TopTracksCard(ranks: List<TrackPlayRank>, onPlay: (Int) -> Unit) {
    StatsSectionCard(title = "最常听歌曲") {
        ranks.forEachIndexed { index, rank ->
            RankRow(
                rank = index + 1,
                albumId = rank.track.albumId,
                title = rank.track.title,
                subtitle = rank.track.artist,
                trailing = "${rank.plays} 次",
                onClick = { onPlay(index) },
            )
        }
    }
}

@Composable
private fun TopAlbumsCard(ranks: List<AlbumPlayRank>) {
    StatsSectionCard(title = "最常听专辑") {
        ranks.forEachIndexed { index, rank ->
            RankRow(
                rank = index + 1,
                albumId = rank.albumId,
                title = rank.title,
                subtitle = rank.artist,
                trailing = "${rank.plays} 次",
            )
        }
    }
}

@Composable
private fun TopArtistsCard(ranks: List<ArtistPlayRank>) {
    StatsSectionCard(title = "最常听艺术家") {
        ranks.forEachIndexed { index, rank ->
            RankRow(
                rank = index + 1,
                albumId = rank.artworkAlbumId,
                title = rank.name,
                subtitle = "艺术家",
                trailing = "${rank.plays} 次",
            )
        }
    }
}

@Composable
private fun RecentPlaysCard(overview: StatsOverview) {
    val format = remember { SimpleDateFormat("M/d HH:mm", Locale.getDefault()) }
    StatsSectionCard(title = "最近播放") {
        overview.recentPlays.forEach { recent ->
            RankRow(
                rank = 0,
                albumId = recent.track.albumId,
                title = recent.track.title,
                subtitle = recent.track.artist,
                trailing = format.format(Date(recent.lastPlayedAt)),
            )
        }
    }
}

@Composable
private fun RankRow(
    rank: Int,
    albumId: Long,
    title: String,
    subtitle: String,
    trailing: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rank > 0) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(18.dp),
                textAlign = TextAlign.Center,
            )
        }
        AlbumArt(
            albumId = albumId,
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(10.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun BarChartCard(
    title: String,
    subtitle: String?,
    bars: List<Int>,
    labels: List<String>,
    tooltipLabels: List<String> = emptyList(),
    durations: List<Long> = emptyList(),
) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    var selected by remember(bars, tooltipLabels) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(134.dp),
            ) {
                val count = bars.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val chartHeight = 110.dp
                var chipWidthPx by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                        .align(Alignment.BottomCenter)
                        .pointerInput(bars) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                // 自定义 0.3 秒长按：全程不消费事件，页面上下滑随时可以滚动
                                var longPress = false
                                var pressJob: Job? = null
                                pressJob = scope.launch {
                                    delay(BAR_LONG_PRESS_MS)
                                    longPress = true
                                    selected = barIndexAt(down.position.x, size.width.toFloat(), bars.size)
                                }
                                val slop = viewConfiguration.touchSlop
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (!longPress) {
                                        if (dx * dx + dy * dy > slop * slop) {
                                            // 还没到 0.3 秒就移动了：当作普通滑动，交给页面滚动
                                            pressJob.cancel()
                                            break
                                        }
                                    } else {
                                        if (abs(dy) > slop && abs(dy) > abs(dx)) {
                                            // 长按后改上下滑：收起提示，交给页面滚动
                                            break
                                        }
                                        selected = barIndexAt(change.position.x, size.width.toFloat(), bars.size)
                                    }
                                }
                                pressJob.cancel()
                                selected = null
                            }
                        },
                ) {
                    val maxValue = bars.maxOrNull()?.coerceAtLeast(1) ?: 1
                    val slotWidthPx = barSlotWidth(size.width, count)
                    val barWidthPx = barDrawWidth(slotWidthPx, MAX_BAR_WIDTH.toPx())
                    val baseline = size.height
                    for (index in 0 until count) {
                        val value = bars.getOrElse(index) { 0 }
                        // 柱子在自己槽位里居中：7 天时不会撑满整格，30 天 / 24 小时与槽位几乎同宽。
                        val x = index * slotWidthPx + (slotWidthPx - barWidthPx) / 2f
                        val height = if (value <= 0) 2f else {
                            (size.height * (value.toFloat() / maxValue.toFloat())).coerceAtLeast(3f)
                        }
                        val color = if (value > 0) barColor else trackColor
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, baseline - height),
                            size = Size(barWidthPx, height),
                            cornerRadius = CornerRadius(barWidthPx / 2.5f, barWidthPx / 2.5f),
                        )
                    }
                }
                val index = selected
                if (index != null && index in bars.indices) {
                    val label = tooltipLabels.getOrElse(index) { "" }
                    val plays = bars.getOrElse(index) { 0 }
                    val duration = formatDuration(durations.getOrElse(index) { 0L })
                    val centerPx = with(density) {
                        (slotWidth * (index + 0.5f)).toPx()
                    }
                    val maxStart = (constraints.maxWidth - chipWidthPx).coerceAtLeast(0)
                    val startX = (centerPx - chipWidthPx / 2f).roundToInt().coerceIn(0, maxStart)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset(startX, 0) }
                            .onSizeChanged { chipWidthPx = it.width },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    ) {
                        Text(
                            text = "$label · $plays 次 · $duration",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (labels.size >= 2) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    labels.forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                text = "按住柱子查看详情",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }
}
