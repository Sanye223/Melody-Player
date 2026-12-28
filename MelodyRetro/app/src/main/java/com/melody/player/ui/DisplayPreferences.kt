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
    playbackTheme = playbackTheme,
    albumCoverStyle = albumCoverStyle,
    albumCoverTransform = albumCoverTransform,
    carouselEffect = carouselEffect,
    snowfall = snowfall,
    blurAmount = blurAmount,
)
