package com.melody.player.ui

import androidx.compose.runtime.compositionLocalOf
import com.melody.player.data.AppSettings

/**
 * 列表 / 播放页需要的外观偏好统一放在一个 CompositionLocal 里下发，
 * 避免每个页面都新增一串参数（也方便以后再加样式）。
 */
data class DisplayPreferences(
    val homeArtistGridStyle: Int = 0,
    val homeAlbumGridStyle: Int = 4,
    val artistGridStyle: Int = 3,
    val albumGridStyle: Int = 0,
    val playlistStyle: Int = 0,
    val songGridSize: Int = 1,
    val albumGridSize: Int = 2,
    val artistGridSize: Int = 2,
    val playlistGridSize: Int = 1,
    val songGridStyle: Int = 0,
    val albumSortOrder: Int = 0,
    val artistSortOrder: Int = 0,
    val playlistSortOrder: Int = 0,
    val showAlbumArtists: Boolean = false,
    val playbackTheme: Int = 10,
    val albumCoverStyle: Int = 0,
    val albumCoverTransform: Int = 0,
    val carouselEffect: Boolean = false,
    val snowfall: Boolean = false,
    val blurAmount: Int = 12,
)

val LocalDisplayPreferences = compositionLocalOf { DisplayPreferences() }

fun AppSettings.toDisplayPreferences(): DisplayPreferences = DisplayPreferences(
    homeArtistGridStyle = homeArtistGridStyle,
    homeAlbumGridStyle = homeAlbumGridStyle,
    artistGridStyle = artistGridStyle,
    albumGridStyle = albumGridStyle,
    playlistStyle = playlistStyle,
    songGridSize = songGridSize,
    albumGridSize = albumGridSize,
    artistGridSize = artistGridSize,
    playlistGridSize = playlistGridSize,
    songGridStyle = songGridStyle,
    albumSortOrder = albumSortOrder,
    artistSortOrder = artistSortOrder,
    playlistSortOrder = playlistSortOrder,
    showAlbumArtists = showAlbumArtists,
    playbackTheme = playbackTheme,
    albumCoverStyle = albumCoverStyle,
    albumCoverTransform = albumCoverTransform,
    carouselEffect = carouselEffect,
    snowfall = snowfall,
    blurAmount = blurAmount,
)
