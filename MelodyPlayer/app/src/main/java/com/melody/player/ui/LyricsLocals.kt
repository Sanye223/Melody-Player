package com.melody.player.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * 歌词时间偏移（毫秒）：正数 = 歌词延后，负数 = 歌词提前；默认 0 时行为与原来完全一致。
 *
 * 由 AppRoot 从设置项 `lyricOffsetMs` 提供（主代理接入）；NowPlayingScreen 的歌词逻辑读取：
 * - 有效播放位置 = 当前进度 + 偏移，用于定位当前行与滚动焦点；
 * - 点击歌词行 seek 到 `line.timeMs - 偏移`（夹取 >= 0）；
 * - 偏移非 0 时来源行显示「偏移 +0.5s」之类的提示。
 *
 * 改动这个值会让歌词页立即重算当前行并重新定位。
 */
val LocalLyricOffsetMs = compositionLocalOf { 0 }
