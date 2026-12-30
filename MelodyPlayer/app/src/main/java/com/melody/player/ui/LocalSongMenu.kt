package com.melody.player.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 歌曲「更多」菜单里与页面导航 / 媒体库刷新相关的动作。
 * 菜单组件本身不持有 NavController 或 ViewModel，由 AppRoot 统一注入。
 */
data class SongMenuActions(
    val openAlbum: (Long) -> Unit = {},
    val openArtist: (Long) -> Unit = {},
    /** 从设备删除歌曲或修改媒体库后，重新扫描并刷新列表。 */
    val refreshLibrary: () -> Unit = {},
)

val LocalSongMenuActions = staticCompositionLocalOf { SongMenuActions() }
