package com.melody.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melody.player.playback.PlayerUiState
import com.melody.player.ui.PlayerActions
import com.melody.player.ui.theme.rememberRetroColors
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import com.melody.player.ui.LocalFavoriteIds
import com.melody.player.ui.LocalToggleFavorite
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 迷你播放器的高度。抽屉收起时面板退到「底部栏顶边」，面板顶部这一条正好是这么高 ——
 * 两处必须用同一个值，否则收起后会和底栏错开几个像素。
 */
val MiniPlayerHeight = 56.dp

/** 迷你播放器左右滑动：位移超过它、或甩动速度超过 [MINI_SWIPE_FLING_DP_PER_SEC]，松手即切歌。 */
internal const val MINI_SWIPE_THRESHOLD_DP = 56f
internal const val MINI_SWIPE_FLING_DP_PER_SEC = 800f

/**
 * 根据拖动位移与松手速度决定迷你播放器要切哪首歌。
 *
 * 返回值：`-1` 上一曲，`1` 下一曲，`0` 回弹（不切歌）。
 * 向左滑（位移/速度为负）是下一曲；没有下一曲时不允许切到不存在的歌。
 */
internal fun miniSwipeAction(
    offsetPx: Float,
    velocityPxPerSecond: Float,
    thresholdPx: Float,
    flingPxPerSecond: Float,
    hasNext: Boolean,
): Int {
    val wantsNext = offsetPx <= -thresholdPx || velocityPxPerSecond <= -flingPxPerSecond
    if (wantsNext) return if (hasNext) 1 else 0
    val wantsPrevious = offsetPx >= thresholdPx || velocityPxPerSecond >= flingPxPerSecond
    return if (wantsPrevious) -1 else 0
}

/**
 * 底部迷你播放器（Retro 风格）：整条用封面主色铺底，无卡片留白、无圆角，
 * 布局为「封面 40dp + 单行歌名 + 上一曲 / 播放暂停 / 下一曲」。
 *
 * 它在 RetroMusicPlayer 里是**播放页面板顶部的一条**，跟着面板一起上下走；
 * 上下滑手势由宿主的面板统一接管，这里只负责被点击时展开。
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    actions: PlayerActions,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.current ?: return
    val colors = rememberRetroColors(current.albumId)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { MINI_SWIPE_THRESHOLD_DP.dp.toPx() }
    val swipeFlingPx = with(density) { MINI_SWIPE_FLING_DP_PER_SEC.dp.toPx() }
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    var swipeWidth by remember { mutableFloatStateOf(0f) }
    var swipeJob by remember { mutableStateOf<Job?>(null) }
    val dragState = rememberDraggableState { delta ->
        // 手指拖动时直接跟手；先取消上一段回弹/切歌动画
        swipeJob?.cancel()
        swipeJob = null
        val maxOffset = swipeWidth.coerceAtLeast(1f) * 0.55f
        swipeOffset = (swipeOffset + delta).coerceIn(-maxOffset, maxOffset)
    }
    // 外部切歌（按钮、自动下一首）时，别让新歌带着旧拖动位移出现
    LaunchedEffect(current.id) {
        if (swipeJob?.isActive != true) swipeOffset = 0f
    }
    val background by animateColorAsState(
        targetValue = colors.miniBackground,
        animationSpec = tween(320),
        label = "miniBackground",
    )
    val foreground by animateColorAsState(
        targetValue = colors.onMini,
        animationSpec = tween(320),
        label = "miniForeground",
    )
    val secondary = foreground.copy(alpha = 0.62f)
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .onSizeChanged { swipeWidth = it.width.toFloat() }
            .graphicsLayer { translationX = swipeOffset }
            .background(background)
            .clickable(interactionSource = interaction, indication = null, onClick = onExpand)
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    swipeJob?.cancel()
                    swipeJob = null
                },
                onDragStopped = { velocity ->
                    val action = miniSwipeAction(
                        offsetPx = swipeOffset,
                        velocityPxPerSecond = velocity,
                        thresholdPx = swipeThresholdPx,
                        flingPxPerSecond = swipeFlingPx,
                        hasNext = state.hasNext,
                    )
                    swipeJob = scope.launch {
                        val target = when (action) {
                            -1, 1 -> action * swipeWidth.coerceAtLeast(1f)
                            else -> 0f
                        }
                        animate(
                            initialValue = swipeOffset,
                            targetValue = target,
                            animationSpec = tween(durationMillis = if (action == 0) 180 else 140),
                        ) { value, _ -> swipeOffset = value }
                        when (action) {
                            1 -> actions.next()
                            -1 -> actions.previous()
                        }
                        // 新歌从完整位置出现，不保留滑出屏幕的位移
                        swipeOffset = 0f
                    }
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                albumId = current.albumId,
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(6.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = current.title,
                style = MaterialTheme.typography.titleSmall,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 收藏当前歌：与播放页顶栏的心形同一份数据（LocalFavoriteIds）。
            // IconButton 自身消费点击，不会触发外层 Box 的「展开播放页」。
            val favIds = LocalFavoriteIds.current
            val toggleFavorite = LocalToggleFavorite.current
            val fav = current.id in favIds
            IconButton(onClick = { toggleFavorite(current.id) }, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (fav) Icons.Rounded.Favorite
                    else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (fav) "取消收藏" else "收藏",
                    tint = if (fav) colors.accent else secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = actions.previous, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "上一曲",
                    tint = secondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = actions.togglePlayPause, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause
                    else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = foreground,
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(
                onClick = actions.next,
                enabled = state.hasNext,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "下一曲",
                    tint = if (state.hasNext) secondary else secondary.copy(alpha = 0.28f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // 顶部极细进度：Retro 本身没有，保留它让进度一眼可见。
        // 叠在内容上而不是占位，整条高度才是精确的 MiniPlayerHeight。
        // 轨道本身兼作「内容区 / 播放条」的分界线，所以要比纯进度条更明显一点：
        // 16% 白在深色下几乎看不见，播放条就像凭空贴在列表上。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(foreground.copy(alpha = 0.22f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(colors.accent),
            )
        }
    }
}
