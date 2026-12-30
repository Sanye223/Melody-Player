package com.melody.player.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.shadow
import com.melody.player.ui.components.autoScrollDelta
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.player.data.M3uCodec
import com.melody.player.data.Playlist
import com.melody.player.data.model.Track
import com.melody.player.ui.LocalPlayerState
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.AlbumArt
import com.melody.player.ui.components.SongMenuButton
import com.melody.player.ui.components.clampFloatingTopPx
import com.melody.player.util.formatDuration
import com.melody.player.util.formatSummary

/** 歌单曲目行固定高度：拖动手柄按整行步长换算目标位置，行高必须与之一致。 */
private val PlaylistRowHeight = 58.dp

/** 左侧拖动手柄列的宽度：行内 start padding 4dp + 手柄 44dp。 */
private val PlaylistHandleWidth = 48.dp

/** 拖到列表上下边缘这段距离内开始自动滚动（与播放队列一致）。 */
private val PlaylistAutoScrollEdge = 72.dp

/** 自动滚动的最大速度（px/s），越靠近边缘越快。 */
private const val PLAYLIST_AUTO_SCROLL_MAX_SPEED = 1200f

/** 可见列表项在视口里的纵向位置：曲目区起始 item 之后的下标减去它即为曲目下标。 */
internal data class PlaylistRowSlot(
    val itemIndex: Int,
    val topPx: Int,
    val sizePx: Int,
)

/**
 * 按手指在列表视口里的纵坐标找出落在哪一首歌的行上。
 * 命中头部 / 缺失提示 / 底部提示或空白区域时返回 -1，不开始拖动。
 */
internal fun playlistTrackIndexAt(
    pointerY: Float,
    slots: List<PlaylistRowSlot>,
    trackStartItemIndex: Int,
    trackCount: Int,
): Int {
    val slot = slots.firstOrNull { pointerY >= it.topPx && pointerY < it.topPx + it.sizePx } ?: return -1
    val index = slot.itemIndex - trackStartItemIndex
    return if (index in 0 until trackCount) index else -1
}

/** 被拖行浮层的纵坐标：起拖时的屏幕位置 − 列表已滚动的距离 + 被拖行相对槽位的位移。 */
internal fun playlistFloatingTopPx(
    startRowTopPx: Float,
    scrollConsumedPx: Float,
    offsetY: Float,
): Float = startRowTopPx - scrollConsumedPx + offsetY

/**
 * 歌单详情页：顶栏返回 + 歌单名 + 更多（重命名 / 删除确认），头部「播放全部」「添加歌曲」，
 * 下方按歌单顺序展示有效曲目，每行可拖动左侧手柄排序 / 移出歌单，并支持搜索式添加歌曲。
 *
 * 接入约定（主代理接线时注意）：
 * - [tracks] 必须已按 [Playlist.trackIds] 的顺序解析好、且只包含媒体库中还能找到的曲目
 *   （可用 `playlist.trackIds.mapNotNull { tracksById[it] }` 得到）；缺失的曲目由本页给出提示。
 * - 行内「点歌播放」通过 `onPlayAll(tracks.drop(index))` 实现（从该行开始播到歌单末尾）；
 *   主代理把 `onPlayAll` 接到 `PlayerManager.playQueue(list, 0)` 即可。只想整单播就只用「播放全部」。
 * - [onMoveTrack] 的 from / to 是 **playlist.trackIds 里的原始下标**（与
 *   [com.melody.player.data.PlaylistRepository.moveTrack] 一致），即使歌单里有失效曲目也不会错位。
 * - [onRemoveTrack] 的参数是 track.id（不是下标）。
 * - [onDelete] 只负责通知删除；删除后导航回列表 / 出栈由主代理处理。若主代理没有立即出栈，
 *   当 [playlist] 变为 null 时本页会显示「歌单不存在或已被删除」并允许返回。
 * - [onRename] 的参数是 trim 后的非空名称；[onAddTracks] 的参数是新选中的 track.id 列表
 *   （按勾选顺序，且不包含已在歌单里的曲目）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist?,
    tracks: List<Track>,
    allTracks: List<Track>,
    onBack: () -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onAddTracks: (List<Long>) -> Unit,
    onRemoveTrack: (Long) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onExportM3u: (Uri) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        if (uri != null) onExportM3u(uri)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = playlist?.name ?: "歌单",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (playlist != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "歌单更多操作")
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("导出 M3U") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        playlist?.let { exportLauncher.launch(M3uCodec.exportFileName(it.name)) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("重命名歌单") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        showRenameDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text("删除歌单", color = MaterialTheme.colorScheme.error)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        showDeleteDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (playlist == null) {
            MissingPlaylist(
                modifier = Modifier.padding(padding),
                onBack = onBack,
            )
        } else {
            PlaylistDetailContent(
                playlist = playlist,
                tracks = tracks,
                onPlayAll = onPlayAll,
                onAddClick = { showAddDialog = true },
                onRemoveTrack = onRemoveTrack,
                onMoveTrack = onMoveTrack,
                onPlayFrom = { index -> onPlayAll(tracks.drop(index)) },
                modifier = Modifier.padding(padding),
            )
        }
    }

    val currentPlaylist = playlist
    if (currentPlaylist != null) {
        if (showRenameDialog) {
            PlaylistNameDialog(
                title = "重命名歌单",
                initialName = currentPlaylist.name,
                confirmLabel = "保存",
                onConfirm = { name ->
                    showRenameDialog = false
                    onRename(name)
                },
                onDismiss = { showRenameDialog = false },
            )
        }
        if (showDeleteDialog) {
            DeletePlaylistDialog(
                playlistName = currentPlaylist.name,
                onConfirm = {
                    showDeleteDialog = false
                    onDelete()
                },
                onDismiss = { showDeleteDialog = false },
            )
        }
        if (showAddDialog) {
            AddTracksDialog(
                playlist = currentPlaylist,
                allTracks = allTracks,
                onDismiss = { showAddDialog = false },
                onConfirm = { ids ->
                    showAddDialog = false
                    onAddTracks(ids)
                },
            )
        }
    }
}

@Composable
private fun MissingPlaylist(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "歌单不存在或已被删除",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "它可能已经被删除，返回歌单列表看看其他歌单吧。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onBack) {
            Text("返回歌单")
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlist: Playlist,
    tracks: List<Track>,
    onPlayAll: (List<Track>) -> Unit,
    onAddClick: () -> Unit,
    onRemoveTrack: (Long) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onPlayFrom: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerState = LocalPlayerState.current
    val currentTrackId = playerState.current?.id
    val isPlaying = playerState.isPlaying
    val listState = rememberLazyListState()
    val dragState = remember { PlaylistDragState() }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowHeightPx = with(density) { PlaylistRowHeight.toPx() }
    val autoScrollEdgePx = with(density) { PlaylistAutoScrollEdge.toPx() }
    val handleWidthPx = with(density) { PlaylistHandleWidth.toPx() }
    var listHeightPx by remember { mutableFloatStateOf(1f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    val latestTracks by rememberUpdatedState(tracks)

    // 有效曲目 -> 它们在 playlist.trackIds 里的原始下标；移动/移除都基于原始下标或 trackId，
    // 这样歌单里夹着失效曲目时也不会把顺序弄错。
    val rawIndices = remember(playlist.trackIds, tracks) {
        val firstIndexById = HashMap<Long, Int>()
        playlist.trackIds.forEachIndexed { index, trackId ->
            if (trackId !in firstIndexById) firstIndexById[trackId] = index
        }
        tracks.map { track -> firstIndexById[track.id] ?: -1 }
    }
    val latestRawIndices by rememberUpdatedState(rawIndices)
    val latestOnMoveTrack by rememberUpdatedState(onMoveTrack)
    val resolvedIds = remember(tracks) { tracks.map { it.id }.toSet() }
    val missingCount = remember(playlist.trackIds, resolvedIds) {
        playlist.trackIds.count { it !in resolvedIds }
    }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs } }

    // 曲目区前面的固定 item：header 1 个，缺失提示按是否存在再加 1 个；曲目从该下标开始排。
    val trackStartItemIndex = 1 + if (missingCount > 0) 1 else 0

    // 拖到列表上下边缘时自动滚动，并把滚动量补进被拖行的位移与目标下标（与播放队列同一套手感）。
    LaunchedEffect(dragState.fromIndex) {
        if (dragState.fromIndex < 0) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive && dragState.fromIndex >= 0) {
            val now = withFrameNanos { it }
            val dt = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastFrameNanos = now
            val delta = autoScrollDelta(
                pointerY = dragPointerY,
                viewportHeight = listHeightPx,
                edgeZonePx = autoScrollEdgePx,
                maxSpeedPxPerSec = PLAYLIST_AUTO_SCROLL_MAX_SPEED,
                dtSeconds = dt,
            )
            if (delta != 0f) {
                val consumed = listState.scrollBy(delta)
                if (consumed != 0f) {
                    dragState.onListScrolled(consumed)
                    dragState.dragBy(consumed, latestTracks.lastIndex)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { listHeightPx = it.size.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(rowHeightPx, trackStartItemIndex, listState) {
                awaitEachGesture {
                    // 在 Initial 阶段先于列表与行内点击判定：只有落在左侧手柄列且确属曲目行才接管；
                    // 其余位置直接放行，列表滚动、点歌、更多菜单都保持原样。
                    // 手势挂在外层固定节点上，曲目行被自动滚动回收后也不会丢事件。
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.x > handleWidthPx) return@awaitEachGesture
                    val slots = listState.layoutInfo.visibleItemsInfo.map {
                        PlaylistRowSlot(it.index, it.offset, it.size)
                    }
                    val startIndex = playlistTrackIndexAt(
                        pointerY = down.position.y,
                        slots = slots,
                        trackStartItemIndex = trackStartItemIndex,
                        trackCount = latestTracks.size,
                    )
                    if (startIndex !in latestTracks.indices) return@awaitEachGesture
                    val startRowTop = slots
                        .firstOrNull { it.itemIndex == startIndex + trackStartItemIndex }
                        ?.topPx?.toFloat() ?: down.position.y
                    down.consume()
                    var dragStarted = false
                    var lastFingerY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val fingerY = change.position.y
                        if (!dragStarted) {
                            // 超过触摸阈值才开始拖动：轻点手柄不会震动，也不会误触发排序。
                            if (abs(fingerY - down.position.y) > viewConfiguration.touchSlop) {
                                dragStarted = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragPointerY = fingerY
                                dragState.start(startIndex, rowHeightPx, startRowTop)
                                dragState.dragBy(fingerY - down.position.y, latestTracks.lastIndex)
                            }
                        } else {
                            dragState.dragBy(fingerY - lastFingerY, latestTracks.lastIndex)
                            dragPointerY = fingerY
                        }
                        lastFingerY = fingerY
                        change.consume()
                    }
                    if (dragStarted) {
                        dragState.finish()?.let { (from, to) ->
                            val rawFrom = latestRawIndices.getOrElse(from) { -1 }
                            val rawTo = latestRawIndices.getOrElse(to) { -1 }
                            if (rawFrom >= 0 && rawTo >= 0 && rawFrom != rawTo) {
                                latestOnMoveTrack(rawFrom, rawTo)
                            }
                        }
                    } else {
                        dragState.cancel()
                    }
                }
            },
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
      ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val coverTrack = tracks.firstOrNull()
                    if (coverTrack != null) {
                        AlbumArt(
                            albumId = coverTrack.albumId,
                            modifier = Modifier.size(84.dp),
                            shape = RoundedCornerShape(20.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append(formatSummary(tracks.size, totalDurationMs))
                                if (missingCount > 0) append(" · $missingCount 首已失效")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onPlayAll(tracks) },
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("播放全部")
                    }
                    FilledTonalButton(
                        onClick = onAddClick,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("添加歌曲")
                    }
                }
            }
        }

        if (missingCount > 0) {
            item(key = "missing_note") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "有 $missingCount 首歌曲已不在当前媒体库中，已暂时忽略，不会从歌单里删除。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "empty") {
                PlaylistDetailEmpty(
                    hasTrackIds = playlist.trackIds.isNotEmpty(),
                    onAddClick = onAddClick,
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                if (dragState.fromIndex == index) {
                    // 被拖行由下方浮层绘制；原槽位保留等高占位，避免列表高度塌陷或跳动。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PlaylistRowHeight),
                    )
                } else {
                    PlaylistTrackRow(
                        track = track,
                        isCurrent = currentTrackId == track.id,
                        isPlaying = isPlaying && currentTrackId == track.id,
                        dragging = false,
                        translationY = dragState.translationFor(index, rowHeightPx),
                        onPlay = { onPlayFrom(index) },
                        onRemove = { onRemoveTrack(track.id) },
                    )
                }
            }
            item(key = "footer_tip") {
                Text(
                    text = "点歌曲从这首开始播放 · 拖动左侧手柄调整顺序 · 右侧按钮可移出歌单或打开更多操作",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
      }

        // 被拖行随时可能被列表滚出视口回收，因此单独画在列表上层，位置由手势与滚动量推算。
        val fromIndex = dragState.fromIndex
        if (fromIndex in tracks.indices) {
            val floatingTrack = tracks[fromIndex]
            // 自动滚动还没把列表滚到顶 / 底时，目标槽位可能还在视口外：
            // 浮层夹在视口内贴住上 / 下边缘，不跟着槽位滚出屏幕，槽位进入视口后再回到对应位置。
            val floatingTopPx = clampFloatingTopPx(
                slotTopPx = dragState.floatingTopPx,
                viewportHeightPx = listHeightPx,
                rowHeightPx = rowHeightPx,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PlaylistRowHeight)
                    .offset { IntOffset(0, floatingTopPx.roundToInt()) }
                    .zIndex(2f)
                    .shadow(12.dp, RoundedCornerShape(14.dp))
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                    ),
            ) {
                PlaylistTrackRow(
                    track = floatingTrack,
                    isCurrent = currentTrackId == floatingTrack.id,
                    isPlaying = isPlaying && currentTrackId == floatingTrack.id,
                    dragging = true,
                    translationY = 0f,
                    onPlay = {},
                    onRemove = {},
                )
            }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    dragging: Boolean,
    translationY: Float,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PlaylistRowHeight)
            .zIndex(if (dragging) 2f else 0f)
            .graphicsLayer { this.translationY = translationY }
            .background(
                color = if (dragging) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    Color.Transparent
                },
                shape = RoundedCornerShape(14.dp),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "拖动排序",
                    tint = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onPlay)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(
                    albumId = track.albumId,
                    modifier = Modifier.size(46.dp),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${track.artist} · ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isCurrent && isPlaying) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "正在播放",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(16.dp),
                    )
                }
                RowActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "从歌单移除",
                    enabled = true,
                    onClick = onRemove,
                )
                // 歌曲「更多」菜单入口：复用列表页同一套 SongMenu（播放队列 / 收藏 / 详情 / 分享 / 删除…）
                SongMenuButton(
                    track = track,
                    buttonSize = 32.dp,
                    iconSize = 18.dp,
                )
            }
        }
    }
}

@Composable
private fun RowActionButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            },
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 歌单曲目拖动排序状态：拖动期间不改列表数据，被拖行跟手平移、让位行反向平移一格，
 * 松手时才调用一次 [onMoveTrack]，避免重排打断手势。
 */
@Stable
private class PlaylistDragState {
    var fromIndex by mutableIntStateOf(-1)
        private set

    var targetIndex by mutableIntStateOf(-1)
        private set

    var offsetY by mutableFloatStateOf(0f)
        private set

    /** 起拖时该行在视口里的上沿坐标（px）。 */
    var startRowTopPx by mutableFloatStateOf(0f)
        private set

    /** 拖动期间列表因自动滚动累计滚过的距离（px，向下为正）。 */
    var scrollConsumedPx by mutableFloatStateOf(0f)
        private set

    /** 被拖行浮层在列表视口里的上沿坐标。 */
    val floatingTopPx: Float
        get() = playlistFloatingTopPx(startRowTopPx, scrollConsumedPx, offsetY)

    private var rowHeightPx: Float = 1f

    fun start(index: Int, rowHeightPx: Float, rowTopPx: Float) {
        fromIndex = index
        targetIndex = index
        offsetY = 0f
        startRowTopPx = rowTopPx
        scrollConsumedPx = 0f
        this.rowHeightPx = rowHeightPx.coerceAtLeast(1f)
    }

    /** 列表被自动滚动时同步累计，让浮层随列表内容一起滚动，而让位/目标仍按手指位置推进。 */
    fun onListScrolled(delta: Float) {
        if (fromIndex < 0 || delta == 0f) return
        scrollConsumedPx += delta
    }

    fun dragBy(deltaY: Float, lastIndex: Int) {
        if (fromIndex < 0) return
        val minOffset = -fromIndex * rowHeightPx
        val maxOffset = (lastIndex - fromIndex).coerceAtLeast(0) * rowHeightPx
        offsetY = (offsetY + deltaY).coerceIn(minOffset, maxOffset)
        targetIndex = (fromIndex + (offsetY / rowHeightPx).roundToInt()).coerceIn(0, lastIndex)
    }

    fun finish(): Pair<Int, Int>? {
        val from = fromIndex
        val to = targetIndex
        reset()
        return if (from >= 0 && to >= 0 && to != from) Pair(from, to) else null
    }

    fun cancel() {
        reset()
    }

    private fun reset() {
        fromIndex = -1
        targetIndex = -1
        offsetY = 0f
        startRowTopPx = 0f
        scrollConsumedPx = 0f
    }

    fun translationFor(index: Int, rowHeightPx: Float): Float {
        if (fromIndex < 0) return 0f
        return when {
            index == fromIndex -> offsetY
            targetIndex > fromIndex && index in (fromIndex + 1)..targetIndex -> -rowHeightPx
            targetIndex < fromIndex && index in targetIndex until fromIndex -> rowHeightPx
            else -> 0f
        }
    }
}

@Composable
private fun PlaylistDetailEmpty(
    hasTrackIds: Boolean,
    onAddClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (hasTrackIds) "歌单里的歌曲都已不在媒体库中" else "歌单还是空的",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hasTrackIds) {
                "请重新扫描本地音乐，或点「添加歌曲」重新挑选。"
            } else {
                "点上方「添加歌曲」，把媒体库里的歌加进来。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!hasTrackIds) {
            Spacer(Modifier.height(18.dp))
            FilledTonalButton(onClick = onAddClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("添加歌曲")
            }
        }
    }
}

/**
 * 搜索式「添加歌曲」对话框：过滤掉已在歌单中的曲目，支持按歌名 / 艺术家 / 专辑搜索，
 * 勾选后把选中的 track.id 按勾选顺序一次性回调给 [onConfirm]。
 */
@Composable
private fun AddTracksDialog(
    playlist: Playlist,
    allTracks: List<Track>,
    onDismiss: () -> Unit,
    onConfirm: (List<Long>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<List<Long>>(emptyList()) }

    val existingIds = remember(playlist.trackIds) { playlist.trackIds.toSet() }
    val candidates = remember(allTracks, existingIds) {
        allTracks.filter { it.id !in existingIds }
    }
    val filtered = remember(candidates, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            candidates
        } else {
            candidates.filter { track ->
                track.title.contains(keyword, ignoreCase = true) ||
                    track.artist.contains(keyword, ignoreCase = true) ||
                    track.album.contains(keyword, ignoreCase = true)
            }
        }
    }
    val selectedSet = remember(selectedIds) { selectedIds.toSet() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "添加歌曲",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (candidates.isEmpty()) {
                                "媒体库里的歌都已在歌单中"
                            } else {
                                "共 ${candidates.size} 首可添加"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索歌名、艺术家或专辑") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )

                when {
                    candidates.isEmpty() -> AddTracksEmpty(
                        text = "媒体库里的歌曲都已经在这个歌单里了。",
                        modifier = Modifier.weight(1f),
                    )

                    filtered.isEmpty() -> AddTracksEmpty(
                        text = "没有找到匹配「${query.trim()}」的歌曲。",
                        modifier = Modifier.weight(1f),
                    )

                    else -> LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        items(filtered, key = { it.id }) { track ->
                            val checked = track.id in selectedSet
                            val toggle: () -> Unit = {
                                selectedIds = if (checked) {
                                    selectedIds - track.id
                                } else {
                                    selectedIds + track.id
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = toggle)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArt(
                                    albumId = track.albumId,
                                    modifier = Modifier.size(42.dp),
                                    shape = RoundedCornerShape(10.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${track.artist} · ${formatDuration(track.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { toggle() },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (selectedIds.isEmpty()) "未选择歌曲" else "已选 ${selectedIds.size} 首",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { onConfirm(selectedIds) },
                        enabled = selectedIds.isNotEmpty(),
                    ) {
                        Text(if (selectedIds.isEmpty()) "添加" else "添加 (${selectedIds.size})")
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTracksEmpty(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
