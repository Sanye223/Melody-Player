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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.melody.player.ui.LibraryUiState
import com.melody.player.ui.LocalDisplayPreferences
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.EmptyState
import com.melody.player.ui.components.DisplayMenuSection
import com.melody.player.ui.components.DisplayOptionsMenuButton
import com.melody.player.ui.components.ListAlbumCard
import com.melody.player.ui.components.LoadingState
import com.melody.player.ui.components.normalizeListGridStyle
import com.melody.player.ui.theme.AppearanceOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    state: LibraryUiState,
    onOpenAlbum: (Long) -> Unit,
    onRescan: () -> Unit,
    onAlbumGridStyle: (Int) -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    // 列表专辑网格样式（0 网格 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。
    // 由设置页写入的 albumGridStyle 控制，越界值在这里兜底。
    val albumGridStyle = normalizeListGridStyle(LocalDisplayPreferences.current.albumGridStyle)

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
                    DisplayOptionsMenuButton(
                        sections = listOf(
                            DisplayMenuSection(
                                title = "列表专辑样式",
                                options = AppearanceOptions.listGridStyles,
                                selectedId = albumGridStyle,
                                onSelect = onAlbumGridStyle,
                            ),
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
                columns = GridCells.Adaptive(minSize = 152.dp),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(state.albums, key = { _, album -> album.id }) { index, album ->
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
