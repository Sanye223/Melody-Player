package com.melody.player.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.melody.player.data.model.Track
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.PlayerUiState

/** 播放操作集合，供各屏幕调用，避免层层传递回调。 */
data class PlayerActions(
    val playQueue: (List<Track>, Int) -> Unit = { _, _ -> },
    val shufflePlay: (List<Track>) -> Unit = {},
    val togglePlayPause: () -> Unit = {},
    val next: () -> Unit = {},
    val previous: () -> Unit = {},
    val seekTo: (Long) -> Unit = {},
    /** 跳转进度并保持原播放状态（播放中立刻继续，暂停中保持暂停）。 */
    val seekToKeepingPlayState: (Long) -> Unit = {},
    val toggleShuffle: () -> Unit = {},
    val cycleRepeatMode: () -> Unit = {},
    /** 播放页左下角按钮：顺序播放 → 列表循环 → 单曲循环 → 随机播放循环切换。 */
    val cyclePlayMode: () -> Unit = {},
    val setSleepTimer: (SleepTimerMode) -> Unit = {},
    /** 自定义睡眠定时（1~720 分钟，越界夹取）。 */
    val setSleepTimerCustom: (Int) -> Unit = {},
    // ---- 播放队列相关（都带空默认值：未接入的地方调用也只是不做事，不会崩） ----
    /** 「下一首播放」：插到当前曲之后；队列为空时直接开始播放。 */
    val playNext: (Track) -> Unit = {},
    /** 「加入播放队列」：追加到队尾；队列为空时直接开始播放。 */
    val addToQueue: (Track) -> Unit = {},
    /** 点击队列某一项：跳到该曲并播放。 */
    val queueSeek: (Int) -> Unit = {},
    /**
     * 跳到队列第 index 项并从头开始，但不改变播放/暂停状态。
     * 供迷你播放器左右滑切歌提交使用：不能走 [previous]（已播 >3s 会重播当前曲），
     * 也不能走 [queueSeek]（会强制播放）。
     */
    val skipToTrack: (Int) -> Unit = {},
    /** 从队列移除某一项。 */
    val queueRemove: (Int) -> Unit = {},
    /** 把某一项移到新位置（[to] 为移动后的最终下标）。 */
    val queueMove: (Int, Int) -> Unit = { _, _ -> },
    /** 播放速度倍率（0.5~2.0），由设置持久化并下发给播放器。 */
    val setPlaybackSpeed: (Float) -> Unit = {},
    /** 音调偏移（-6~+6 半音）。 */
    val setPlaybackPitchSemitones: (Int) -> Unit = {},
)

val LocalPlayerActions = staticCompositionLocalOf { PlayerActions() }

/** 是否允许在缺少内嵌封面时联网补全（设置 → 歌词与封面）。 */
val LocalOnlineArtwork = staticCompositionLocalOf { true }

/** 是否允许按艺术家名联网获取艺术家图片（设置 → 媒体库，默认开启）。 */
val LocalOnlineArtistImages = staticCompositionLocalOf { true }
val LocalPlayerState = compositionLocalOf { PlayerUiState() }

/** 收藏的曲目 id（「我的最爱」）。播放页与列表页的心形都读它。 */
val LocalFavoriteIds = staticCompositionLocalOf { emptySet<Long>() }

/** 切换收藏状态。 */
val LocalToggleFavorite = staticCompositionLocalOf<(Long) -> Unit> { {} }
