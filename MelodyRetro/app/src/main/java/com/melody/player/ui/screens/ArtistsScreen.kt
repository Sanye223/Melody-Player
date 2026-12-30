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
import com.melody.player.ui.components.ListArtistCard
import com.melody.player.ui.components.LoadingState
import com.melody.player.ui.components.MetroMenuChoice
import com.melody.player.ui.components.MetroMenuItem
import com.melody.player.ui.components.MetroOptionsMenuButton
import com.melody.player.ui.components.normalizeListGridStyle
import com.melody.player.ui.components.rememberPersistedGridState
import com.melody.player.ui.theme.AppearanceOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistsScreen(
    state: LibraryUiState,
    onOpenArtist: (Long) -> Unit,
    onRescan: () -> Unit,
    onArtistGridStyle: (Int) -> Unit = {},
    onArtistGridSize: (Int) -> Unit = {},
    onArtistSortOrder: (Int) -> Unit = {},
    onShowAlbumArtists: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val gridState = rememberPersistedGridState("artists")
    val prefs = LocalDisplayPreferences.current
    // 列表艺术家网格样式（0 正常 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。
    // 默认 3（圆形）延续原来的圆形头像风格；越界值在这里兜底。
    val artistGridStyle = normalizeListGridStyle(prefs.artistGridStyle)
    val artistGridSize = LibraryOrdering.normalizeGridSize(prefs.artistGridSize)
    val artistSortOrder = LibraryOrdering.normalizeArtistSort(prefs.artistSortOrder)
    val showAlbumArtists = prefs.showAlbumArtists
    val sortedArtists = remember(state.artists, state.albums, artistSortOrder, showAlbumArtists) {
        val base = if (showAlbumArtists) {
            LibraryOrdering.artistsByAlbumArtist(state.albums, state.artists)
        } else {
            state.artists
        }
        LibraryOrdering.sortArtists(base, artistSortOrder)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            LargeTopAppBar(
                title = { Text("艺术家") },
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
                                    MetroMenuChoice(option.label, option.id == artistGridSize) {
                                        onArtistGridSize(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.SubMenu(
                                title = "网格样式",
                                choices = AppearanceOptions.listGridStyles.map { option ->
                                    MetroMenuChoice(option.label, option.id == artistGridStyle) {
                                        onArtistGridStyle(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.SubMenu(
                                title = "排序",
                                choices = AppearanceOptions.artistSortOptions.map { option ->
                                    MetroMenuChoice(option.label, option.id == artistSortOrder) {
                                        onArtistSortOrder(option.id)
                                    }
                                },
                            ),
                            MetroMenuItem.Check(
                                title = "显示专辑艺术家",
                                checked = showAlbumArtists,
                                onCheckedChange = onShowAlbumArtists,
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
            sortedArtists.isEmpty() -> EmptyState(
                noSearchResult = false,
                onRescan = onRescan,
                modifier = Modifier.padding(padding),
            )

            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(artistGridSize),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(sortedArtists, key = { _, artist -> artist.id }) { index, artist ->
                    // index 用于彩色卡片轮换主题容器色；其余样式忽略它。
                    ListArtistCard(
                        artist = artist,
                        style = artistGridStyle,
                        index = index,
                        onClick = { onOpenArtist(artist.id) },
                    )
                }
            }
        }
    }
}
