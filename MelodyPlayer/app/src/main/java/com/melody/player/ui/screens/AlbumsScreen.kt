package com.melody.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.melody.player.data.LibraryOrdering
import com.melody.player.ui.LibraryUiState
import com.melody.player.ui.LocalDisplayPreferences
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.EmptyState
import com.melody.player.ui.components.ListAlbumCard
import com.melody.player.ui.components.LoadingState
import com.melody.player.ui.components.MetroMenuChoice
import com.melody.player.ui.components.MetroMenuItem
import com.melody.player.ui.components.MetroOptionsMenuButton
import com.melody.player.ui.components.normalizeListGridStyle
import com.melody.player.ui.components.rememberPersistedGridState
import com.melody.player.ui.theme.AppearanceOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    state: LibraryUiState,
    onOpenAlbum: (Long) -> Unit,
    onRescan: () -> Unit,
    onAlbumGridStyle: (Int) -> Unit = {},
    onAlbumGridSize: (Int) -> Unit = {},
    onAlbumSortOrder: (Int) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val gridState = rememberPersistedGridState("albums")
    val prefs = LocalDisplayPreferences.current
    // 列表专辑网格样式（0 正常 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。
    val albumGridStyle = normalizeListGridStyle(prefs.albumGridStyle)
    val albumGridSize = LibraryOrdering.normalizeGridSize(prefs.albumGridSize)
    val albumSortOrder = LibraryOrdering.normalizeAlbumSort(prefs.albumSortOrder)
    val sortedAlbums = remember(state.albums, albumSortOrder) {
        LibraryOrdering.sortAlbums(state.albums, albumSortOrder)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            LargeTopAppBar(
                title = { Text("专辑") },
                // 与歌曲页保持一致：重扫入口常驻在顶栏，不用等空状态才出现
                actions = {
                    IconButton(onClick = onRescan) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新扫描")
                    }
                    MetroOptionsMenuButton(
                        items = listOf(
                            MetroMenuItem.SubMenu(
                                title = "网格大小",
                                choices = AppearanceOptions.gridSizes.map { option ->
                                    MetroMenuChoice(option.label, option.id == albumGridSize) {
                                        onAlbumGridSize(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.SubMenu(
                                title = "网格样式",
                                choices = AppearanceOptions.listGridStyles.map { option ->
                                    MetroMenuChoice(option.label, option.id == albumGridStyle) {
                                        onAlbumGridStyle(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.SubMenu(
                                title = "排序",
                                choices = AppearanceOptions.albumSortOptions.map { option ->
                                    MetroMenuChoice(option.label, option.id == albumSortOrder) {
                                        onAlbumSortOrder(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.Action(title = "设置", onClick = onOpenSettings),
                        ),
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.albums.isEmpty() -> EmptyState(
                noSearchResult = false,
                onRescan = onRescan,
                modifier = Modifier.padding(padding),
            )

            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(albumGridSize),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(sortedAlbums, key = { _, album -> album.id }) { index, album ->
                    // index 用于彩色卡片轮换主题容器色；其余样式忽略它。
                    ListAlbumCard(
                        album = album,
                        style = albumGridStyle,
                        index = index,
                        onClick = { onOpenAlbum(album.id) },
                    )
                }
            }
        }
    }
}
