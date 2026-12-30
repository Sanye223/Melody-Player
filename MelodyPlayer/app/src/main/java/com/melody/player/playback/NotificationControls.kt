package com.melody.player.playback

/** 通知栏「随机 + 收藏」两个自定义按钮的当前状态。 */
data class NotificationControlsState(
    val shuffle: Boolean,
    val favoriteTrackId: Long?,
    val isFavorite: Boolean,
)

/**
 * 根据播放器随机状态、当前曲目 id 与收藏集合计算通知栏按钮状态。
 * 当前曲目没有有效 id 时隐藏收藏按钮（[favoriteTrackId] 为 null）。
 */
fun notificationControlsState(
    shuffle: Boolean,
    currentTrackId: Long?,
    favoriteIds: Set<Long>,
): NotificationControlsState {
    val id = currentTrackId?.takeIf { it > 0L }
    return NotificationControlsState(
        shuffle = shuffle,
        favoriteTrackId = id,
        isFavorite = id != null && id in favoriteIds,
    )
}

fun shuffleButtonLabel(shuffle: Boolean): String = if (shuffle) "关闭随机播放" else "随机播放"

fun favoriteButtonLabel(favorite: Boolean): String = if (favorite) "取消收藏" else "收藏"
