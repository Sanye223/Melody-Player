package com.melody.player.ui.components.nowplaying

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.rounded.Bedtime as FilledBedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melody.player.data.TrackInfo
import com.melody.player.data.TrackInfoStore
import com.melody.player.data.PlayerActionButton
import com.melody.player.data.PlayerActionButtons
import com.melody.player.playback.NowPlaying
import com.melody.player.playback.PlaybackMode
import com.melody.player.playback.PlayerUiState
import com.melody.player.playback.sleepTimerSummary
import com.melody.player.ui.LocalFavoriteIds
import com.melody.player.ui.LocalShowTrackInfo
import com.melody.player.ui.LocalToggleFavorite
import com.melody.player.ui.PlayerActions
import com.melody.player.ui.components.playerActionActiveIcon
import com.melody.player.ui.components.playerActionIcon
import com.melody.player.ui.components.playerActionLabel
import com.melody.player.ui.screens.SeekThumbInset
import com.melody.player.ui.screens.SeekThumbRadius
import com.melody.player.ui.screens.SeekThumbRadiusActive
import com.melody.player.ui.screens.seekProgressAtX
import com.melody.player.ui.screens.seekThumbCenterX
import com.melody.player.ui.theme.RetroColors
import com.melody.player.util.formatDuration

/**
 * 播放页通用控件：配色、歌曲信息、进度条、播放控制、分页圆点、睡眠/收藏操作行。
 *
 * 默认参数组合（[TransportStyle.Fab] + [PageInfoStyle.TitleArtistTrackInfo] + 默认配色）
 * 与 2.13.3 的播放页保持一致，Adaptive（10）主题直接复用；其它主题只改参数不改实现。
 */

/** 播放页的整套前景配色。 */
data class PlaybackPalette(
    /** 封面取色得到的强调色。 */
    val accent: Color,
    val onAccent: Color,
    /** 主文字 / 图标色。 */
    val ink: Color,
    /** 次要文字 / 图标色。 */
    val mutedInk: Color,
    /** 播放键容器色与容器上的前景色。 */
    val fabColor: Color,
    val onFab: Color,
    val seekPlayed: Color,
    val seekThumb: Color,
    val seekTrack: Color,
    val dotActive: Color,
    val dotInactive: Color,
    /** 睡眠定时 / 收藏处于激活态时的着色。 */
    val activeActionTint: Color,
)

private fun onColorFor(background: Color): Color = if (background.luminance() > 0.45f) {
    Color.Black.copy(alpha = 0.87f)
} else {
    Color.White
}

/**
 * 由主题 + 封面取色 + 当前 Material 配色生成整套前景配色。
 *
 * - 默认主题：ink = onSurface、mutedInk = onSurfaceVariant，激活态跟随封面强调色（accent，不用主题 primary）
 * - 全出血主题（[PlaybackThemeSpec.onArtInk]）：白字、白色进度条，压在深色封面遮罩上
 * - 纯色主题（[PlaybackThemeSpec.solidAccentInk]）：按纯色底亮度自动取黑 / 白字
 */
fun buildPlaybackPalette(
    theme: PlaybackThemeSpec,
    retro: RetroColors,
    scheme: ColorScheme,
    darkSurface: Boolean,
    solidBase: Color,
): PlaybackPalette {
    val accent = retro.accent
    val onAccent = retro.onAccent
    return when {
        theme.onArtInk -> PlaybackPalette(
            accent = accent,
            onAccent = onAccent,
            ink = Color.White,
            mutedInk = Color.White.copy(alpha = 0.78f),
            fabColor = accent,
            onFab = onAccent,
            seekPlayed = Color.White,
            seekThumb = Color.White,
            seekTrack = Color.White.copy(alpha = 0.30f),
            dotActive = Color.White,
            dotInactive = Color.White.copy(alpha = 0.32f),
            activeActionTint = accent,
        )

        theme.solidAccentInk -> {
            val ink = onColorFor(solidBase)
            val fab = lerp(solidBase, Color.White, 0.86f)
            PlaybackPalette(
                accent = accent,
                onAccent = onAccent,
                ink = ink,
                mutedInk = ink.copy(alpha = 0.76f),
                fabColor = fab,
                onFab = onColorFor(fab),
                seekPlayed = fab,
                seekThumb = fab,
                seekTrack = ink.copy(alpha = 0.28f),
                dotActive = fab,
                dotInactive = ink.copy(alpha = 0.32f),
                activeActionTint = ink,
            )
        }

        theme.transport == TransportStyle.WhiteFab -> {
            // 深色下用近白 FAB（预览图里的白圆按钮）；浅色下白底不显眼，改回强调色
            val fab = if (darkSurface) Color(0xFFF0EEF5) else accent
            PlaybackPalette(
                accent = accent,
                onAccent = onAccent,
                ink = scheme.onSurface,
                mutedInk = scheme.onSurfaceVariant,
                fabColor = fab,
                onFab = onColorFor(fab),
                seekPlayed = accent,
                seekThumb = accent,
                seekTrack = accent.copy(alpha = 0.22f),
                dotActive = accent,
                dotInactive = scheme.onSurfaceVariant.copy(alpha = 0.30f),
                activeActionTint = accent,
            )
        }

        theme.seekTone == SeekTone.Ink -> PlaybackPalette(
            accent = accent,
            onAccent = onAccent,
            ink = scheme.onSurface,
            mutedInk = scheme.onSurfaceVariant,
            fabColor = accent,
            onFab = onAccent,
            seekPlayed = scheme.onSurface,
            seekThumb = scheme.onSurface,
            seekTrack = scheme.onSurface.copy(alpha = 0.20f),
            dotActive = accent,
            dotInactive = scheme.onSurfaceVariant.copy(alpha = 0.30f),
            activeActionTint = accent,
        )

        else -> PlaybackPalette(
            accent = accent,
            onAccent = onAccent,
            ink = scheme.onSurface,
            mutedInk = scheme.onSurfaceVariant,
            fabColor = accent,
            onFab = onAccent,
            seekPlayed = accent,
            seekThumb = accent,
            seekTrack = accent.copy(alpha = 0.22f),
            dotActive = accent,
            dotInactive = scheme.onSurfaceVariant.copy(alpha = 0.30f),
            // 激活态（睡眠定时 / 倍速 / 收藏）跟随封面主色，不跟随 Material 主题蓝
            activeActionTint = accent,
        )
    }
}

// ------------------------------------------------------------------ 歌曲信息

/**
 * 额外歌曲信息（`FLAC • 24-bit • 1411 kb/s • 48 kHz`）。
 *
 * 与 2.13.3 完全一致的取数/展示逻辑：只对无损格式显示位深，容器头没给码率时按
 * 「体积 ÷ 时长」估算。颜色与对齐可配置，供不同主题摆放。
 */
@Composable
fun PlaybackTrackInfo(
    current: NowPlaying,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 8.dp,
    style: TextStyle = MaterialTheme.typography.bodySmall.copy(letterSpacing = 0.sp),
    maxLines: Int = 1,
) {
    if (!LocalShowTrackInfo.current) return
    val context = LocalContext.current
    var info by remember(current.id) { mutableStateOf<TrackInfo?>(null) }

    LaunchedEffect(current.id) {
        info = TrackInfoStore.info(context, current.id, current.path, current.durationMs)
    }

    val summary = info?.summary().orEmpty()
    if (summary.isBlank()) return
    Text(
        text = summary,
        style = style,
        color = color,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
    )
}

/**
 * 封面页的信息块：歌名 / 歌手 / 歌曲信息。
 *
 * 默认参数复现 2.13.3 Adaptive 的排版：titleLarge 粗体居中、6dp 间距、
 * bodyMedium 歌手、bodySmall 次要色歌曲信息。
 */
@Composable
fun CoverInfoBlock(
    current: NowPlaying,
    style: PageInfoStyle,
    palette: PlaybackPalette,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    titleWeight: FontWeight = FontWeight.Bold,
    showAlbum: Boolean = false,
    titleMaxLines: Int = 2,
) {
    val trackInfoColor = palette.mutedInk.copy(alpha = 0.8f)
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (style) {
            PageInfoStyle.TitleArtistTrackInfo -> {
                Text(
                    text = current.title,
                    style = titleStyle,
                    fontWeight = titleWeight,
                    color = palette.ink,
                    textAlign = TextAlign.Center,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                val secondary = if (showAlbum && current.album.isNotBlank()) {
                    "${current.artist} · ${current.album}"
                } else {
                    current.artist
                }
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaybackTrackInfo(current = current, color = trackInfoColor)
            }

            PageInfoStyle.TrackInfoOnly -> PlaybackTrackInfo(current = current, color = trackInfoColor)
            PageInfoStyle.None -> Unit
        }
    }
}

/** 播放时间摘要（`02:26 / 05:05`），用于「极简」主题的大字时间。 */
@Composable
fun PlaybackTimeSummary(
    state: PlayerUiState,
    palette: PlaybackPalette,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Text(
        text = "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}",
        style = textStyle,
        color = palette.mutedInk,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

// ------------------------------------------------------------------ 进度条

/**
 * 可拖动 / 可点击的进度条。
 *
 * 交互与绘制逻辑与 2.13.3 的 SeekBar 一致（两端给圆点留余量、拖动跟手、松手才 seek），
 * 只是颜色、粗细、时间标签显隐、圆点形状参数化。
 */
@Composable
fun PlaybackSeekBar(
    state: PlayerUiState,
    actions: PlayerActions,
    playedColor: Color,
    trackColor: Color,
    thumbColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    squareThumb: Boolean = false,
    trackThicknessDp: Float = 4f,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    val duration = state.durationMs.coerceAtLeast(1L)
    // 拖动时用本地值，松手后交回播放器 —— 否则 seek 的往返延迟会让圆点跳回去再过来
    val progress = if (dragging) {
        dragValue
    } else {
        (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    }
    val displayedPosition = if (dragging) (dragValue * duration).toLong() else state.positionMs

    val density = LocalDensity.current
    val insetPx = with(density) { SeekThumbInset.toPx() }
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) SeekThumbRadiusActive else SeekThumbRadius,
        animationSpec = tween(140),
        label = "seekThumbRadius",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLabels) {
            Text(
                text = formatDuration(displayedPosition),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                modifier = Modifier.width(44.dp),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                // 点一下直接跳到该位置
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        val value = seekProgressAtX(offset.x, size.width.toFloat(), insetPx)
                        dragValue = value
                        actions.seekTo((value * duration).toLong())
                    }
                }
                // 拖动跟手：换算用的是「扣掉两端余量后的有效宽度」，所以 0% / 100% 也对得上
                .pointerInput(duration) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragValue = seekProgressAtX(offset.x, size.width.toFloat(), insetPx)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragValue = seekProgressAtX(change.position.x, size.width.toFloat(), insetPx)
                        },
                        onDragEnd = {
                            dragging = false
                            actions.seekTo((dragValue * duration).toLong())
                        },
                        onDragCancel = { dragging = false },
                    )
                }
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerY = size.height / 2f
                // DrawScope 本身就是 Density，直接换算
                val trackHeight = trackThicknessDp.dp.toPx()
                val radius = thumbRadius.toPx()
                val thumbX = seekThumbCenterX(progress, size.width, insetPx)

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(insetPx, centerY - trackHeight / 2f),
                    size = Size((size.width - insetPx * 2f).coerceAtLeast(0f), trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f),
                )
                val playedWidth = thumbX - insetPx
                if (playedWidth > 0f) {
                    // 至少画出一个圆头，避免刚开始播时左边出现一个方角
                    val width = playedWidth.coerceAtLeast(trackHeight)
                    drawRoundRect(
                        color = playedColor,
                        topLeft = Offset(insetPx, centerY - trackHeight / 2f),
                        size = Size(width, trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f),
                    )
                }
                if (dragging) {
                    // 拖动时的柔光圈，只做视觉提示，不参与命中
                    drawCircle(
                        color = playedColor.copy(alpha = 0.18f),
                        radius = radius * 2.4f,
                        center = Offset(thumbX, centerY),
                    )
                }
                if (squareThumb) {
                    val side = radius * 2f
                    drawRoundRect(
                        color = thumbColor,
                        topLeft = Offset(thumbX - radius, centerY - radius),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                } else {
                    drawCircle(color = thumbColor, radius = radius, center = Offset(thumbX, centerY))
                }
            }
        }
        if (showLabels) {
            Text(
                text = formatDuration(state.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                textAlign = TextAlign.End,
                modifier = Modifier.width(44.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 播放控制

/**
 * 底部控制区：播放模式（顺序 / 列表循环 / 单曲循环 / 随机）/ 上一曲 / 播放暂停 / 下一曲 / 队列。
 *
 * [TransportStyle.Fab] 与原 2.13.3 的 TransportControls 完全一致（64dp 强调色 FAB、
 * 52dp 上/下一曲、左右各一个次要图标），其它样式只改按钮形态。
 */
@Composable
fun PlaybackTransport(
    state: PlayerUiState,
    actions: PlayerActions,
    palette: PlaybackPalette,
    style: TransportStyle,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playMode = PlaybackMode.of(state.shuffle, state.repeatMode)
    val playModeIcon = when (playMode) {
        PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle
        PlaybackMode.LOOP_ONE -> Icons.Rounded.RepeatOne
        else -> Icons.Rounded.Repeat
    }
    // 顺序播放用弱化的图标色，其余三种激活态用强调色；随机模式额外换成交叉箭头图标。
    val playModeTint = if (playMode == PlaybackMode.ORDER) palette.mutedInk else palette.accent
    val playModeLabel = AppLanguage.translate(playMode.label)
    val context = LocalContext.current
    val onCyclePlayMode: () -> Unit = {
        val next = playMode.next()
        actions.cyclePlayMode()
        Toast.makeText(
            context.applicationContext,
            AppLanguage.translate(next.label),
            Toast.LENGTH_SHORT,
        ).show()
    }
    val playIcon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val playDescription = if (state.isPlaying) "暂停" else "播放"
    val queueDescription = if (state.queueSize > 0) "播放队列（${state.queueSize} 首）" else "播放队列"

    when (style) {
        TransportStyle.Fab, TransportStyle.WhiteFab, TransportStyle.SmallFab -> {
            val small = style == TransportStyle.SmallFab
            val fabSize = if (small) 52.dp else 64.dp
            val fabIcon = if (small) 28.dp else 34.dp
            val sideButton = if (small) 46.dp else 52.dp
            val sideIcon = if (small) 28.dp else 32.dp
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Retro 的按钮顺序：播放模式 / 上一曲 / 播放 / 下一曲 / 队列
                IconButton(onClick = onCyclePlayMode) {
                    Icon(imageVector = playModeIcon, contentDescription = playModeLabel, tint = playModeTint)
                }
                IconButton(onClick = actions.previous, modifier = Modifier.size(sideButton)) {
                    Icon(imageVector = Icons.Rounded.SkipPrevious, contentDescription = "上一曲", modifier = Modifier.size(sideIcon))
                }
                FloatingActionButton(
                    onClick = actions.togglePlayPause,
                    modifier = Modifier.size(fabSize),
                    shape = CircleShape,
                    containerColor = palette.fabColor,
                    contentColor = palette.onFab,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                ) {
                    Icon(imageVector = playIcon, contentDescription = playDescription, modifier = Modifier.size(fabIcon))
                }
                IconButton(onClick = actions.next, modifier = Modifier.size(sideButton), enabled = state.hasNext) {
                    Icon(imageVector = Icons.Rounded.SkipNext, contentDescription = "下一曲", modifier = Modifier.size(sideIcon))
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = queueDescription,
                        tint = palette.mutedInk,
                    )
                }
            }
        }

        TransportStyle.IconOnly, TransportStyle.Material -> {
            val playTint = if (style == TransportStyle.IconOnly) palette.accent else palette.ink
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCyclePlayMode) {
                    Icon(imageVector = playModeIcon, contentDescription = playModeLabel, tint = playModeTint)
                }
                IconButton(onClick = actions.previous, modifier = Modifier.size(52.dp)) {
                    Icon(imageVector = Icons.Rounded.SkipPrevious, contentDescription = "上一曲", modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = actions.togglePlayPause, modifier = Modifier.size(68.dp)) {
                    Icon(imageVector = playIcon, contentDescription = playDescription, tint = playTint, modifier = Modifier.size(46.dp))
                }
                IconButton(onClick = actions.next, modifier = Modifier.size(52.dp), enabled = state.hasNext) {
                    Icon(imageVector = Icons.Rounded.SkipNext, contentDescription = "下一曲", modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = queueDescription,
                        tint = palette.mutedInk,
                    )
                }
            }
        }

        TransportStyle.FlatSquare -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledIconButton(
                    onClick = actions.togglePlayPause,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(6.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = palette.fabColor,
                        contentColor = palette.onFab,
                    ),
                ) {
                    Icon(imageVector = playIcon, contentDescription = playDescription, modifier = Modifier.size(30.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCyclePlayMode, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = playModeIcon, contentDescription = playModeLabel, tint = playModeTint, modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = actions.previous, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Rounded.SkipPrevious, contentDescription = "上一曲", modifier = Modifier.size(28.dp))
                    }
                    IconButton(onClick = actions.next, modifier = Modifier.size(48.dp), enabled = state.hasNext) {
                        Icon(imageVector = Icons.Rounded.SkipNext, contentDescription = "下一曲", modifier = Modifier.size(28.dp))
                    }
                    IconButton(onClick = onOpenQueue, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = queueDescription,
                            tint = palette.mutedInk,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

    }
}

// ------------------------------------------------------------------ 播放页操作行

internal data class PlaybackActionRowMetrics(
    val gapDp: Float,
    val edgePaddingDp: Float,
)

/**
 * 操作行在给定宽度下的间距与左右留白。
 *
 * 5 个按钮放不下时先收按钮间距（最小 8dp）、再收左右留白（最小 4dp），
 * 每个按钮的 48dp 触控区保持不变；1~4 个按钮沿用原来的 24dp 间距与 24dp 左右留白。
 */
internal fun playbackActionRowMetrics(
    count: Int,
    widthDp: Float,
    preferredGapDp: Float,
    preferredPaddingDp: Float,
): PlaybackActionRowMetrics {
    if (count <= 0) return PlaybackActionRowMetrics(preferredGapDp, preferredPaddingDp)
    val touch = 48f
    val needed = count * touch + (count - 1) * preferredGapDp + 2f * preferredPaddingDp
    if (widthDp <= 0f || needed <= widthDp) {
        return PlaybackActionRowMetrics(preferredGapDp, preferredPaddingDp)
    }
    var overflow = needed - widthDp
    val minGap = 8f
    val minPadding = 4f
    val gapReducible = (preferredGapDp - minGap).coerceAtLeast(0f) * (count - 1)
    val gapCut = minOf(overflow, gapReducible)
    val gap = if (count > 1) preferredGapDp - gapCut / (count - 1) else preferredGapDp
    overflow -= gapCut
    val edge = (preferredPaddingDp - overflow / 2f).coerceAtLeast(minPadding)
    return PlaybackActionRowMetrics(gap, edge)
}

/**
 * 播放页操作行：默认 5 个按钮（睡眠定时、倍速与音调、均衡器、收藏、添加到歌单）。
 *
 * 按钮集合与顺序来自「设置 → 播放页外观 → 播放页操作按钮」，支持 0~5 个、不可重复；
 * 默认参数与 2.13.3 的 PlayerActionRow 一致（48dp 触控区、居中、24dp 间距、激活态用封面强调色）。
 * 各主题把本行放进封面页（Pager 第 0 页）里，切到歌词页时随封面一起滑出；
 * 0 个按钮时本组件不渲染任何内容，由各主题回收原本给操作行预留的高度。
 */
@Composable
fun PlaybackActionRow(
    state: PlayerUiState,
    current: NowPlaying,
    palette: PlaybackPalette,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    horizontalPadding: Dp = 24.dp,
    verticalPadding: Dp = 2.dp,
    iconSpacing: Dp = 24.dp,
    buttons: List<PlayerActionButton> = PlayerActionButtons.DEFAULT,
    equalizerEnabled: Boolean = false,
    onAction: (PlayerActionButton) -> Unit = {},
) {
    if (buttons.isEmpty()) return
    val favIds = LocalFavoriteIds.current
    val fav = current.id in favIds
    val speedActive = kotlin.math.abs(state.playbackSpeed - 1.0f) > 0.001f ||
        state.playbackPitchSemitones != 0
    val boxModifier = modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
    BoxWithConstraints(modifier = boxModifier) {
        val metrics = playbackActionRowMetrics(
            count = buttons.size,
            widthDp = maxWidth.value,
            preferredGapDp = iconSpacing.value,
            preferredPaddingDp = horizontalPadding.value,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.edgePaddingDp.dp, vertical = verticalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            buttons.forEachIndexed { index, action ->
                if (index > 0) Spacer(Modifier.width(metrics.gapDp.dp))
                val active = when (action) {
                    PlayerActionButton.SleepTimer -> state.sleepTimer.isActive
                    PlayerActionButton.SpeedPitch -> speedActive
                    PlayerActionButton.Equalizer -> equalizerEnabled
                    PlayerActionButton.Favorite -> fav
                    else -> false
                }
                val icon = if (active) {
                    playerActionActiveIcon(action)
                } else {
                    playerActionIcon(action)
                }
                val description = when (action) {
                    PlayerActionButton.SleepTimer -> if (active) {
                        "睡眠定时：${sleepTimerSummary(state.sleepTimer)}"
                    } else {
                        "睡眠定时"
                    }
                    PlayerActionButton.SpeedPitch -> if (active) {
                        "播放速度 ${com.melody.player.ui.screens.formatPlaybackSpeed(state.playbackSpeed)}"
                    } else {
                        "播放速度与音调"
                    }
                    PlayerActionButton.Favorite -> if (fav) "取消收藏" else "收藏"
                    else -> playerActionLabel(action)
                }
                IconButton(
                    onClick = { onAction(action) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = description,
                        tint = if (active) palette.activeActionTint else palette.ink,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 分页圆点

/**
 * 两页（封面 / 歌词）的分页圆点。
 *
 * `compact = true` 时保持 2.13.3 原来的圆点尺寸与间距（不可点，仅指示）；
 * 其它主题用大一点的触控区，点一下可直接切到对应页。
 *
 * 各主题把本行放进封面页（Pager 第 0 页）里，切到歌词页时随封面一起滑走；
 * 歌词页用等高空位补齐，所以切页时上方内容不会整体下移。
 */
@Composable
fun PlaybackDots(
    count: Int,
    current: Int,
    palette: PlaybackPalette,
    modifier: Modifier = Modifier,
    alignStart: Boolean = false,
    compact: Boolean = false,
    onSelect: ((Int) -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                // 靠左对齐时首颗圆点可见左缘 = 16dp + 圆点自身 4dp 内边距 = 20dp，
                // 与扁平主题封面 / 歌名 / 歌曲信息的左内边距一致。
                horizontal = if (alignStart) 16.dp else 0.dp,
                vertical = if (compact) 6.dp else 2.dp,
            ),
        horizontalArrangement = if (alignStart) Arrangement.Start else Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == current
            val color by animateColorAsState(
                targetValue = if (active) palette.dotActive else palette.dotInactive,
                label = "dotColor",
            )
            val dotWidth = if (active) 18.dp else 8.dp
            val dotModifier = Modifier
                .size(width = dotWidth, height = 8.dp)
                .clip(CircleShape)
                .background(color)
            if (compact || onSelect == null) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .then(dotModifier),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 24.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(modifier = dotModifier)
                }
            }
        }
    }
}
