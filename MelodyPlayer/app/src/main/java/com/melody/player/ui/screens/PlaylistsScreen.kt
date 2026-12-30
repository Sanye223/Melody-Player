package com.melody.player.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melody.player.data.Playlist
import com.melody.player.data.LibraryOrdering
import com.melody.player.data.model.Track
import com.melody.player.ui.LocalDisplayPreferences
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.AlbumArt
import com.melody.player.ui.components.MetroMenuChoice
import com.melody.player.ui.components.MetroMenuItem
import com.melody.player.ui.components.MetroOptionsMenuButton
import com.melody.player.ui.components.rememberPersistedGridState
import com.melody.player.ui.components.rememberPersistedListState
import com.melody.player.ui.theme.AppearanceOptions
import com.melody.player.util.formatSummary

/**
 * 底部导航的「歌单」页（Tab 页，顶部不带系统返回）。
 *
 * 负责展示自建歌单列表、新建 / 重命名 / 删除歌单；数据与持久化由主代理通过回调接入
 * （[com.melody.player.data.PlaylistRepository]）。每张卡片的有效曲目数 / 总时长只统计
 * 能在 [tracksById] 中找到的歌曲，失效的曲目会被忽略。
 *
 * @param playlists 歌单列表（来自 PlaylistRepository.playlists）
 * @param tracksById 媒体库曲目，key 为 track.id
 * @param onOpenPlaylist 点卡片进入歌单详情，参数为 playlist.id
 * @param onCreatePlaylist 新建歌单确认，参数为已 trim 的名称（非空）
 * @param onRenamePlaylist 重命名确认，参数为 playlist.id 与已 trim 的新名称（非空）
 * @param onDeletePlaylist 删除确认，参数为 playlist.id
 * @param loading 为 true 时显示加载中（首次读取 DataStore 时可传，默认 false）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    tracksById: Map<Long, Track>,
    onOpenPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlaylistGridSize: (Int) -> Unit = {},
    onPlaylistSortOrder: (Int) -> Unit = {},
    onImportM3u: (Uri) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val m3uPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportM3u(uri)
    }
    val prefs = LocalDisplayPreferences.current
    val playlistGridSize = LibraryOrdering.normalizeGridSize(prefs.playlistGridSize)
    val gridState = if (playlistGridSize > 1) rememberPersistedGridState("playlists_grid") else null
    val listState = if (playlistGridSize <= 1) rememberPersistedListState("playlists_list") else null
    val playlistSortOrder = LibraryOrdering.normalizePlaylistSort(prefs.playlistSortOrder)
    val sortedPlaylists = remember(playlists, playlistSortOrder) {
        LibraryOrdering.sortPlaylists(playlists, playlistSortOrder)
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            LargeTopAppBar(
                title = { Text("歌单") },
                actions = {
                    MetroOptionsMenuButton(
                        items = listOf(
                            MetroMenuItem.SubMenu(
                                title = "网格大小",
                                choices = AppearanceOptions.gridSizes.map { option ->
                                    MetroMenuChoice(option.label, option.id == playlistGridSize) {
                                        onPlaylistGridSize(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.SubMenu(
                                title = "排序",
                                choices = AppearanceOptions.playlistSortOptions.map { option ->
                                    MetroMenuChoice(option.label, option.id == playlistSortOrder) {
                                        onPlaylistSortOrder(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.Action(
                                title = "导入 M3U",
                                onClick = { m3uPicker.launch(arrayOf("*/*")) },
                            ),
                            MetroMenuItem.Action(
                                title = "新建歌单",
                                onClick = { showCreateDialog = true },
                            ),
                            MetroMenuItem.Action(title = "设置", onClick = onOpenSettings),
                        ),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("新建歌单") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
    ) { padding ->
        when {
            loading -> Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            playlists.isEmpty() -> PlaylistsEmptyState(Modifier.padding(padding))

            playlistGridSize > 1 -> LazyVerticalGrid(
                state = gridState!!,
                columns = GridCells.Fixed(playlistGridSize),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    PlaylistsCountHeader(sortedPlaylists.size)
                }
                gridItems(sortedPlaylists, key = { it.id }) { playlist ->
                    PlaylistGridCard(
                        playlist = playlist,
                        tracksById = tracksById,
                        onClick = { onOpenPlaylist(playlist.id) },
                        onRename = { renameTarget = playlist },
                        onDelete = { deleteTarget = playlist },
                    )
                }
            }

            else -> LazyColumn(
                state = listState!!,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") {
                    PlaylistsCountHeader(sortedPlaylists.size)
                }
                items(sortedPlaylists, key = { it.id }) { playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        tracksById = tracksById,
                        onClick = { onOpenPlaylist(playlist.id) },
                        onRename = { renameTarget = playlist },
                        onDelete = { deleteTarget = playlist },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "新建歌单",
            initialName = "",
            confirmLabel = "创建",
            onConfirm = { name ->
                showCreateDialog = false
                onCreatePlaylist(name)
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "重命名歌单",
            initialName = target.name,
            confirmLabel = "保存",
            onConfirm = { name ->
                renameTarget = null
                onRenamePlaylist(target.id, name)
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { target ->
        DeletePlaylistDialog(
            playlistName = target.name,
            onConfirm = {
                deleteTarget = null
                onDeletePlaylist(target.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun PlaylistsCountHeader(count: Int) {
    Text(
        text = "共 $count 个歌单",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun PlaylistsEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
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
            text = "还没有歌单",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "点右下角的「新建歌单」，把喜欢的歌曲整理到一起。\n歌单只保存在本机。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 歌单卡片的有效曲目数 / 总时长摘要（列表与网格样式共用）。 */
private data class PlaylistCardInfo(
    val validTracks: List<Track>,
    val summary: String,
)

private fun playlistCardInfo(playlist: Playlist, tracksById: Map<Long, Track>): PlaylistCardInfo {
    // 只统计有效曲目（媒体库中还能找到的），时长用它们的真实时长求和
    val validTracks = playlist.trackIds.mapNotNull { tracksById[it] }
    val totalDurationMs = validTracks.sumOf { it.durationMs }
    val summary = buildString {
        append(formatSummary(validTracks.size, totalDurationMs))
        if (validTracks.isEmpty()) {
            append(" · 空歌单")
        } else {
            val missing = playlist.trackIds.size - validTracks.size
            if (missing > 0) append(" · $missing 首已失效")
        }
    }
    return PlaylistCardInfo(validTracks, summary)
}

/** 歌单卡片右上角的更多操作（重命名 / 删除）。 */
@Composable
private fun PlaylistCardOverflowMenu(
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "歌单更多操作")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("重命名") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("删除歌单", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    tracksById: Map<Long, Track>,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val info = remember(playlist.trackIds, tracksById) {
        playlistCardInfo(playlist, tracksById)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val coverTrack = info.validTracks.firstOrNull()
            if (coverTrack != null) {
                AlbumArt(
                    albumId = coverTrack.albumId,
                    modifier = Modifier.size(64.dp),
                    shape = RoundedCornerShape(16.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = info.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PlaylistCardOverflowMenu(onRename = onRename, onDelete = onDelete)
        }
    }
}

/** 双列网格下的歌单卡片：方形封面 + 名称 + 曲目摘要。 */
@Composable
private fun PlaylistGridCard(
    playlist: Playlist,
    tracksById: Map<Long, Track>,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val info = remember(playlist.trackIds, tracksById) {
        playlistCardInfo(playlist, tracksById)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                val coverTrack = info.validTracks.firstOrNull()
                if (coverTrack != null) {
                    AlbumArt(
                        albumId = coverTrack.albumId,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                ) {
                    PlaylistCardOverflowMenu(onRename = onRename, onDelete = onDelete)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = info.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 歌单名称输入对话框（新建 / 重命名共用；PlaylistDetailScreen 也会复用）。
 * 确认时回调的是 trim 后的非空名称；全空时确认按钮禁用并给出提示。
 */
@Composable
internal fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val trimmed = name.trim()
    val canConfirm = trimmed.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    // 名称保持单行：粘贴进来的换行替换成空格
                    onValueChange = { name = it.replace('\n', ' ').replace('\r', ' ') },
                    placeholder = { Text("例如：深夜循环") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canConfirm) onConfirm(trimmed) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (name.isNotEmpty() && !canConfirm) {
                    Text(
                        text = "歌单名不能为空",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canConfirm) onConfirm(trimmed) },
                enabled = canConfirm,
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

/** 删除歌单确认对话框（列表页与详情页共用）。 */
@Composable
internal fun DeletePlaylistDialog(
    playlistName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除歌单") },
        text = {
            Text("确定删除「$playlistName」吗？\n歌单里的歌曲不会被删除，但此操作无法撤销。")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
