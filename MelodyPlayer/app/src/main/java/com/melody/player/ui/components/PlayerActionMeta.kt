package com.melody.player.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Bedtime as FilledBedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.ui.graphics.vector.ImageVector
import com.melody.player.data.PlayerActionButton

/** 动作在设置、候选列表里的显示名称；播放页操作行用它作无障碍描述。 */
internal fun playerActionLabel(action: PlayerActionButton): String = when (action) {
    PlayerActionButton.SleepTimer -> "睡眠定时"
    PlayerActionButton.SpeedPitch -> "倍速与音调"
    PlayerActionButton.Equalizer -> "均衡器"
    PlayerActionButton.Favorite -> "收藏"
    PlayerActionButton.AddToPlaylist -> "添加到歌单"
    PlayerActionButton.TrackDetails -> "歌曲详情"
    PlayerActionButton.ShareAudioFile -> "分享歌曲文件"
    PlayerActionButton.ShareSongInfo -> "分享歌曲信息"
    PlayerActionButton.PlayNext -> "下一首播放"
    PlayerActionButton.AddToQueue -> "加入播放队列"
}

/**
 * 动作的默认图标（未激活态）。
 * 睡眠定时与收藏的激活态图标由操作行按当前状态另行选择。
 */
internal fun playerActionIcon(action: PlayerActionButton): ImageVector = when (action) {
    PlayerActionButton.SleepTimer -> Icons.Outlined.Bedtime
    PlayerActionButton.SpeedPitch -> Icons.Rounded.Speed
    PlayerActionButton.Equalizer -> Icons.Rounded.Equalizer
    PlayerActionButton.Favorite -> Icons.Rounded.FavoriteBorder
    PlayerActionButton.AddToPlaylist -> Icons.AutoMirrored.Rounded.PlaylistAdd
    PlayerActionButton.TrackDetails -> Icons.Rounded.Info
    PlayerActionButton.ShareAudioFile -> Icons.Rounded.Share
    PlayerActionButton.ShareSongInfo -> Icons.AutoMirrored.Rounded.TextSnippet
    PlayerActionButton.PlayNext -> Icons.AutoMirrored.Rounded.PlaylistPlay
    PlayerActionButton.AddToQueue -> Icons.Rounded.AddToQueue
}

/** 激活态图标：仅睡眠定时与收藏有两态，其余与默认图标相同。 */
internal fun playerActionActiveIcon(action: PlayerActionButton): ImageVector = when (action) {
    PlayerActionButton.SleepTimer -> Icons.Rounded.FilledBedtime
    PlayerActionButton.Favorite -> Icons.Rounded.Favorite
    else -> playerActionIcon(action)
}
