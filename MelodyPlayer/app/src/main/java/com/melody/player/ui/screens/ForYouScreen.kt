package com.melody.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melody.player.data.HomeFeed
import com.melody.player.data.PlayStat
import com.melody.player.data.PlayEvent
import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import com.melody.player.data.model.Track
import com.melody.player.ui.LibraryUiState
import com.melody.player.ui.LocalDisplayPreferences
import com.melody.player.ui.NoInsets
import com.melody.player.ui.PlayerActions
import com.melody.player.ui.components.AlbumArt
import com.melody.player.ui.components.EmptyState
import com.melody.player.ui.components.HomeAlbumCard
import com.melody.player.ui.components.HomeArtistCard
import com.melody.player.ui.components.LoadingState
import com.melody.player.ui.components.normalizeHomeGridStyle
import com.melody.player.ui.components.rememberPersistedListState
import java.util.Calendar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.ButtonColors
import com.melody.player.ui.theme.rememberRetroColors
import com.melody.player.util.formatDuration

/**
 * 「For you」首页，对齐 RetroMusicPlayer 的 HomeFragment：
 * 横幅（或紧凑问候行）+ 历史播放 / 最近添加 / 最多播放 / 我的最爱四个快捷按钮、
 * 「新音乐混音」五列斜切拼贴（8 张封面 + 2×2 文字卡，刷新换一批）、
 * 每日推荐、最近添加、最近 7 天收听摘要卡，
 * 以及按播放次数 / 最近播放排出来的「最多播放」「最近播放」专辑与艺术家分组和「我的最爱」。
 *
 * 上游把统计存在 SQLite 的 play_count / last_played；这里用 DataStore 的
 * 播放统计（PlayStatsRepository），聚合逻辑一样：按曲目聚合到专辑 / 艺术家。
 * 混音候选、每日推荐与周摘要的纯计算在 [HomeFeed]（纯 JVM，便于单测）。
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForYouScreen(
    state: LibraryUiState,
    stats: Map<Long, PlayStat>,
    favorites: Set<Long>,
    userName: String,
    bannerUri: String?,
    actions: PlayerActions,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenList: (String) -> Unit,
    onOpenUserInfo: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    playEvents: List<PlayEvent> = emptyList(),
    showHomeBanner: Boolean = true,
    showHomeSuggestions: Boolean = true,
    onRescan: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val listState = rememberPersistedListState("home")
    // 首页卡片样式（0 圆形 / 1 彩色卡片 / 2 卡片 / 3 小卡片 / 4 方形卡片）：
    // 专辑与艺术家各自读取，默认 4 / 0 分别对应原来的方形专辑卡片与圆形艺术家卡片。
    val displayPreferences = LocalDisplayPreferences.current
    val homeAlbumStyle = normalizeHomeGridStyle(displayPreferences.homeAlbumGridStyle)
    val homeArtistStyle = normalizeHomeGridStyle(displayPreferences.homeArtistGridStyle)

    // 新音乐混音：候选池只保留「最近没怎么听」的歌，洗牌后按轮次取 8 首，点刷新换一批。
    // 候选池不足 10 首时整段隐藏（对齐上游，避免出现 4~7 首时的空白格）。
    // 会话内快照：播放歌曲会刷新播放统计，但不清空正在看的这批（对齐上游只在刷新 / 重进时重新取）；
    // 点「换一批」时用最新统计重新建池并重新洗牌。
    var suggestionSession by remember(state.tracks) { mutableIntStateOf(0) }
    val suggestionPool = remember(state.tracks, suggestionSession) {
        HomeFeed.suggestionPool(state.tracks, stats, System.currentTimeMillis())
    }
    val suggestionSeed = remember(suggestionPool, suggestionSession) { java.util.Random().nextLong() }
    val shuffledSuggestionPool = remember(suggestionPool, suggestionSeed) {
        HomeFeed.shuffledPool(suggestionPool, suggestionSeed)
    }
    var suggestionRound by remember(suggestionPool, suggestionSession) { mutableIntStateOf(0) }
    val suggestions = remember(shuffledSuggestionPool, suggestionRound) {
        HomeFeed.suggestionBatch(shuffledSuggestionPool, suggestionRound, HomeFeed.SUGGESTION_BATCH_SIZE)
    }
    val suggestionVisible = showHomeSuggestions &&
        suggestionPool.size >= HomeFeed.SUGGESTION_POOL_MIN &&
        suggestions.size == HomeFeed.SUGGESTION_BATCH_SIZE

    val recentTracks = remember(state.tracks, stats) {
        state.tracks
            .filter { (stats[it.id]?.lastPlayedAt ?: 0L) > 0L }
            .sortedByDescending { stats[it.id]?.lastPlayedAt ?: 0L }
    }
    val topTracks = remember(state.tracks, stats) {
        state.tracks
            .filter { (stats[it.id]?.count ?: 0) > 0 }
            .sortedByDescending { stats[it.id]?.count ?: 0 }
    }
    val recentAdded = remember(state.tracks) {
        state.tracks.sortedByDescending { it.dateAdded }
    }
    val favoriteTracks = remember(state.tracks, favorites) {
        state.tracks.filter { it.id in favorites }
    }
    val sections = remember(state.tracks, state.albums, state.artists, stats, favoriteTracks) {
        buildHomeSections(state, stats) + listOf(
            HomeSectionData(
                title = "我的最爱",
                ListType.FAVORITES,
                songs = favoriteTracks,
            ),
        )
    }
    // 每日推荐：按听歌口味 + 收藏综合挑 12 首，点卡片播整批，标题进完整列表页。
    val dailyPicks = remember(state.tracks, stats, favorites) {
        HomeFeed.dailyRecommendations(state.tracks, stats, favorites, System.currentTimeMillis())
    }
    // 最近添加只预览前 10 首，点击时仍按完整列表播放（下标一一对应）。
    val recentPreview = remember(recentAdded) { recentAdded.take(10) }
    // 最近 7 天收听摘要：没有播放事件 / 时长时返回 null，整卡隐藏。
    val weeklySummary = remember(state.tracks, stats, playEvents) {
        HomeFeed.weeklySummary(state.tracks, stats, playEvents, System.currentTimeMillis())
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = buildAnnotatedString {
                            append("Melody ")
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                append("Player")
                            }
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenStats) {
                        Icon(Icons.Rounded.BarChart, contentDescription = "收听统计")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.tracks.isEmpty() -> EmptyState(
                noSearchResult = false,
                onRescan = onRescan,
                modifier = Modifier.padding(padding),
            )

            else -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                // ---------------------------------------------------------- 横幅
                item(key = "banner") {
                    val bannerTrack = recentTracks.firstOrNull()
                        ?: suggestionPool.firstOrNull()
                        ?: state.tracks.first()
                    if (showHomeBanner) {
                        HomeBanner(
                            track = bannerTrack,
                            userName = userName,
                            bannerUri = bannerUri,
                            onOpenUserInfo = onOpenUserInfo,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .clickable(onClick = onOpenUserInfo),
                        )
                    } else {
                        HomeBannerCompact(
                            track = bannerTrack,
                            userName = userName,
                            onOpenUserInfo = onOpenUserInfo,
                        )
                    }
                }

                // ---------------------------------------------------------- 快捷按钮
                item(key = "buttons") {
                    HomeButtons(
                        hasHistory = recentTracks.isNotEmpty(),
                        lastAdded = recentAdded,
                        topTracks = topTracks,
                        hasFavorites = favoriteTracks.isNotEmpty(),
                        onOpenList = onOpenList,
                        modifier = Modifier.padding(
                            horizontal = 16.dp,
                        ),
                    )
                }

                // ---------------------------------------------------------- 新音乐混音
                if (suggestionVisible) {
                    item(key = "suggestions") {
                        Column(modifier = Modifier.padding(top = 20.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "新音乐混音",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        suggestionSession++
                                        suggestionRound = 0
                                    },
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "换一批")
                                }
                            }
                            SuggestionCollage(
                                tracks = suggestions,
                                actions = actions,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // ---------------------------------------------------------- 每日推荐
                if (dailyPicks.isNotEmpty()) {
                    item(key = "daily") {
                        Column {
                            SectionHeader(title = "每日推荐", onMore = { onOpenList(ListType.DAILY) })
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(dailyPicks, key = { _, t -> "d${t.id}" }) { index, track ->
                                    SongMiniCard(
                                        track = track,
                                        onClick = { actions.playQueue(dailyPicks, index) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }

                // ---------------------------------------------------------- 最近添加
                if (recentPreview.isNotEmpty()) {
                    item(key = "recent_added") {
                        Column {
                            SectionHeader(title = "最近添加", onMore = { onOpenList(ListType.LAST_ADDED) })
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(recentPreview, key = { _, t -> "ra${t.id}" }) { index, track ->
                                    SongMiniCard(
                                        track = track,
                                        onClick = { actions.playQueue(recentAdded, index) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }

                // ---------------------------------------------------------- 最近 7 天摘要
                if (weeklySummary != null) {
                    item(key = "weekly_summary") {
                        Column {
                            WeeklySummaryCard(
                                listenedDurationMs = weeklySummary.listenedDurationMs,
                                totalPlays = weeklySummary.totalPlays,
                                topTrack = weeklySummary.topTrack,
                                onClick = onOpenStats,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }

                // ---------------------------------------------------------- 分组
                sections
                    .filter { it.songs.isNotEmpty() || it.albums.isNotEmpty() || it.artists.isNotEmpty() }
                    .forEach { section ->
                    item(key = section.title) {
                        SectionHeader(title = section.title, onMore = { onOpenList(section.listType) })
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (section.songs.isNotEmpty()) {
                                items(section.songs, key = { "s${section.title}${it.id}" }) { track ->
                                    SongMiniCard(
                                        track = track,
                                        onClick = { actions.playQueue(section.songs, section.songs.indexOf(track)) },
                                    )
                                }
                            } else if (section.albums.isNotEmpty()) {
                                itemsIndexed(
                                    section.albums,
                                    key = { _, album -> "a${section.title}${album.id}" },
                                ) { index, album ->
                                    AlbumMiniCard(
                                        album = album,
                                        style = homeAlbumStyle,
                                        index = index,
                                        onClick = { onOpenAlbum(album.id) },
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    section.artists,
                                    key = { _, artist -> "r${section.title}${artist.id}" },
                                ) { index, artist ->
                                    ArtistMiniCard(
                                        artist = artist,
                                        style = homeArtistStyle,
                                        index = index,
                                        onClick = { onOpenArtist(artist.id) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

/** 分区数据：一个分组要么是专辑列表，要么是艺术家列表（上游两者都不会同时给）。 */
internal data class HomeSectionData(
    val title: String,
    /** 点分组标题要打开的列表类型（ListType）。 */
    val listType: String,
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    /** 收藏歌单这类「直接是歌曲」的分组。 */
    val songs: List<Track> = emptyList(),
)

internal fun buildHomeSections(state: LibraryUiState, stats: Map<Long, PlayStat>): List<HomeSectionData> {
    val out = mutableListOf<HomeSectionData>()

    fun scoreOf(tracks: List<Track>, pick: (PlayStat) -> Long): Long =
        tracks.maxOfOrNull { stats[it.id]?.let(pick) ?: 0L } ?: 0L

    val topArtists = state.artists
        .filter { scoreOf(it.tracks) { s -> s.count.toLong() } > 0L }
        .sortedByDescending { scoreOf(it.tracks) { s -> s.count.toLong() } }
        .take(10)
    val topAlbums = state.albums
        .filter { scoreOf(it.tracks) { s -> s.count.toLong() } > 0L }
        .sortedByDescending { scoreOf(it.tracks) { s -> s.count.toLong() } }
        .take(10)
    val recentArtists = state.artists
        .filter { scoreOf(it.tracks) { s -> s.lastPlayedAt } > 0L }
        .sortedByDescending { scoreOf(it.tracks) { s -> s.lastPlayedAt } }
        .take(10)
    val recentAlbums = state.albums
        .filter { scoreOf(it.tracks) { s -> s.lastPlayedAt } > 0L }
        .sortedByDescending { scoreOf(it.tracks) { s -> s.lastPlayedAt } }
        .take(10)

    if (topArtists.isNotEmpty()) out += HomeSectionData("最多播放的艺术家", ListType.TOP_ARTISTS, artists = topArtists)
    if (topAlbums.isNotEmpty()) out += HomeSectionData("最多播放的专辑", ListType.TOP_ALBUMS, albums = topAlbums)
    if (recentArtists.isNotEmpty()) out += HomeSectionData("最近播放的艺术家", ListType.RECENT_ARTISTS, artists = recentArtists)
    if (recentAlbums.isNotEmpty()) out += HomeSectionData("最近播放的专辑", ListType.RECENT_ALBUMS, albums = recentAlbums)
    return out
}

/** 顶部横幅：用最近播放专辑的主色铺底，圆形头像显示首字母，附问候语。 */
@Composable
private fun HomeBanner(
    track: Track,
    userName: String,
    bannerUri: String?,
    onOpenUserInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retro = rememberRetroColors(track.albumId)
    val greeting = homeGreeting()
    val display = homeDisplayName(userName, track)
    val initial = homeInitial(userName, track)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(24.dp)),
    ) {
        if (bannerUri != null) {
            // 用户自设的横幅图（个人资料页里选的），盖满整块
            coil.compose.AsyncImage(
                model = bannerUri,
                contentDescription = "横幅图",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 压一层暗色渐变，保证文字可读
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                androidx.compose.ui.graphics.Color.Transparent,
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(retro.gradientTop, retro.accent.copy(alpha = 0.72f)),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleMedium,
                color = (if (bannerUri != null) androidx.compose.ui.graphics.Color.White else retro.onAccent)
                    .copy(alpha = 0.85f),
            )
            Text(
                text = display,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (bannerUri != null) androidx.compose.ui.graphics.Color.White else retro.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(retro.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleLarge,
                color = retro.onAccent,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * 关闭首页大横幅时使用的紧凑问候行：圆形首字母头像 + 问候语 + 显示名，整行可点进个人资料。
 * 问候语 / 显示名 / 首字母与 [HomeBanner] 共用同一套计算（[homeGreeting] 等）。
 */
@Composable
private fun HomeBannerCompact(
    track: Track,
    userName: String,
    onOpenUserInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val greeting = homeGreeting()
    val display = homeDisplayName(userName, track)
    val initial = homeInitial(userName, track)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenUserInfo)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = display,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 按小时返回问候语：5..11 早上好 / 12..17 下午好 / 其余 晚上好。 */
private fun homeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "早上好"
        in 12..17 -> "下午好"
        else -> "晚上好"
    }
}

/** 横幅显示的昵称：优先用户设置的昵称，其次歌手名，最后回退应用名。 */
private fun homeDisplayName(userName: String, track: Track): String =
    userName.trim().ifBlank { track.artist.ifBlank { "Melody Player" } }

/** 头像首字母：优先昵称首字符，其次歌手首字符，最后回退 M。 */
private fun homeInitial(userName: String, track: Track): String =
    userName.trim().firstOrNull()?.toString()
        ?: track.artist.trim().firstOrNull()?.toString() ?: "M"

/** 2×2 快捷播放按钮（历史播放 / 最近添加 / 最多播放 / 我的最爱），全部进入对应列表页。 */
@Composable
private fun HomeButtons(
    hasHistory: Boolean,
    lastAdded: List<Track>,
    topTracks: List<Track>,
    hasFavorites: Boolean,
    onOpenList: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    )
    Column(modifier = modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionButton(
                text = "历史播放",
                icon = Icons.Rounded.History,
                colors = colors,
                enabled = hasHistory,
                onClick = { onOpenList(ListType.HISTORY) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "最近添加",
                icon = Icons.Rounded.LibraryAdd,
                colors = colors,
                enabled = lastAdded.isNotEmpty(),
                onClick = { onOpenList(ListType.LAST_ADDED) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ActionButton(
                text = "最多播放",
                icon = Icons.Rounded.TrendingUp,
                colors = colors,
                enabled = topTracks.isNotEmpty(),
                onClick = { onOpenList(ListType.TOP_TRACKS) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "我的最爱",
                icon = Icons.Rounded.Favorite,
                colors = colors,
                enabled = hasFavorites,
                onClick = { onOpenList(ListType.FAVORITES) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    colors: ButtonColors,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = modifier.height(44.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 上游「新音乐混音」的五列斜切拼贴，共 8 张封面 + 1 张 2×2 文字卡：
 * 第一行 = 文字卡（2×2，整批播放）+ 中间列上下两张小封面（[0] / [2]）+ 右侧 2×2 大封面（[1]）；
 * 第二行 = 五张 1×1 小封面（[3]..[7]）。
 * 每张封面点击插播到下一首（对齐上游），整张文字卡点击按顺序播放这 8 首。
 */
@Composable
private fun SuggestionCollage(
    tracks: List<Track>,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    // 调用方已保证 size == 8；这里再兜底一次，避免越界。
    if (tracks.size < 8) return
    val batch = tracks.take(8)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gap = 4.dp
        val cell = (maxWidth - gap * 4) / 5
        val big = cell * 2 + gap
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            // 第一行：文字卡 2×2 + 中列上下两张 + 右侧大图 2×2，总宽 = 5*cell + 4*gap
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Box(
                    modifier = Modifier
                        .size(big, big)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .clickable { actions.playQueue(batch, 0) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "一起听\n这 8 首",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    SuggestionCover(track = batch[0], size = cell) { actions.playNext(batch[0]) }
                    SuggestionCover(track = batch[2], size = cell) { actions.playNext(batch[2]) }
                }
                SuggestionCover(track = batch[1], size = big) { actions.playNext(batch[1]) }
            }
            // 第二行：五张 1×1 小封面
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (index in 3..7) {
                    SuggestionCover(track = batch[index], size = cell) {
                        actions.playNext(batch[index])
                    }
                }
            }
        }
    }
}

/** 拼贴里的一张封面：点击插播到下一首（与上游 Suggestions 单曲点击行为一致）。 */
@Composable
private fun SuggestionCover(track: Track, size: Dp, onClick: () -> Unit) {
    AlbumArt(
        albumId = track.albumId,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        iconFraction = 0.28f,
    )
}

/** 最近 7 天收听摘要卡：时长 + 播放次数 + 最常听曲目，整卡点击进收听统计。 */
@Composable
private fun WeeklySummaryCard(
    listenedDurationMs: Long,
    totalPlays: Int,
    topTrack: Track?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val plays = totalPlays
    val subtitle = topTrack?.let { track ->
        val trackTitle = track.title
        "共 $plays 次播放 · 最常听《$trackTitle》"
    } ?: "共 $plays 次播放"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "最近 7 天",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatDuration(listenedDurationMs),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Rounded.ArrowForward,
            contentDescription = "收听统计",
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SectionHeader(title: String, onMore: (() -> Unit)? = null) {
    // 整条标题栏都可点（标题、箭头、中间空白），对齐上游：那里点分组标题就进列表页。
    // 只让箭头能点的话，手指经常落在标题上、以为"点不进去"。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = onMore != null) { onMore?.invoke() }
            // 内层再补 8dp，视觉上仍是 16dp 边距，但 ripple 是带圆角的整块
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ArrowForward,
            contentDescription = "查看全部",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(6.dp),
        )
    }
}

@Composable
private fun AlbumMiniCard(album: Album, style: Int, index: Int, onClick: () -> Unit) {
    // 具体外观（5 种首页样式）由 GridCards 统一实现；style 已做范围保护。
    HomeAlbumCard(album = album, style = style, index = index, onClick = onClick)
}

@Composable
private fun ArtistMiniCard(artist: Artist, style: Int, index: Int, onClick: () -> Unit) {
    // 具体外观（5 种首页样式）由 GridCards 统一实现；style 已做范围保护。
    HomeArtistCard(artist = artist, style = style, index = index, onClick = onClick)
}


@Composable
private fun SongMiniCard(track: Track, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
    ) {
        AlbumArt(
            albumId = track.albumId,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
            iconFraction = 0.28f,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
