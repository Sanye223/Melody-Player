package com.melody.player.ui.components.nowplaying

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.player.ui.components.AlbumArt
import kotlin.math.roundToInt

/**
 * 播放页封面部件：6 种封面样式（外形/卡片/宽度）、8 种换歌动效、轮播两侧邻居都在这里。
 *
 * 所有封面最终都画成「外层盒子定尺寸 → 内层 [AlbumArt] 填满」，所以换歌动效只通过
 * `graphicsLayer` 做视觉变换，不改变测量尺寸，页面高度不会跳。
 */

/** 封面外形 → 实际的 Shape。 */
fun coverShapeOf(visual: CoverVisualSpec): Shape = when (visual.shape) {
    CoverShape.Circle -> CircleShape
    CoverShape.Square -> RoundedCornerShape(0.dp)
    CoverShape.Rounded -> RoundedCornerShape(visual.cornerDp.dp)
}

/**
 * 单个封面的最终外观（不带动效）。
 *
 * [modifier] 必须已经带好尺寸（如 `Modifier.size(296.dp)` / `Modifier.fillMaxSize()`）。
 */
@Composable
fun CoverSurface(
    albumId: Long,
    visual: CoverVisualSpec,
    modifier: Modifier = Modifier,
) {
    val shape = coverShapeOf(visual)
    if (visual.card) {
        val cardShape = RoundedCornerShape(visual.cardCornerDp.dp)
        val base = if (visual.shadowDp > 0f) {
            modifier.shadow(visual.shadowDp.dp, cardShape, clip = false)
        } else {
            modifier
        }
        Box(
            modifier = base
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), cardShape)
                .padding(visual.cardPaddingDp.dp),
        ) {
            AlbumArt(
                albumId = albumId,
                modifier = Modifier.fillMaxSize(),
                shape = shape,
                iconFraction = visual.iconFraction,
            )
        }
    } else {
        val base = if (visual.shadowDp > 0f) {
            modifier.shadow(visual.shadowDp.dp, shape, clip = false)
        } else {
            modifier
        }
        Box(modifier = base) {
            AlbumArt(
                albumId = albumId,
                modifier = Modifier.fillMaxSize(),
                shape = shape,
                iconFraction = visual.iconFraction,
            )
        }
    }
}

/**
 * 带换歌动效的封面。
 *
 * 监听 [trackKey] / [albumId] 变化：旧封面（fromId）与新封面（toId）同时留在固定尺寸的 [Box] 里，
 * 各自套一层 `graphicsLayer` 做退场/入场变换；动画结束后只保留新封面。
 * 无论播放还是暂停，当前封面始终可见。
 *
 * [trackKey] 传当前曲目 id：换到同一张专辑里的另一首歌时封面图没变，
 * 但换歌动效仍应触发（与「换歌 = current.id 变化」的语义一致）。
 */
@Composable
fun AnimatedCoverSurface(
    albumId: Long,
    transition: CoverTransitionSpec,
    visual: CoverVisualSpec,
    modifier: Modifier = Modifier,
    trackKey: Long = albumId,
) {
    var fromId by remember { mutableStateOf(albumId) }
    var toId by remember { mutableStateOf(albumId) }
    var lastTrackKey by remember { mutableStateOf(trackKey) }
    val progress = remember { Animatable(1f) }
    var animating by remember { mutableStateOf(false) }

    LaunchedEffect(trackKey, albumId) {
        val trackChanged = trackKey != lastTrackKey
        lastTrackKey = trackKey
        if (albumId != toId) {
            fromId = toId
            toId = albumId
            progress.snapTo(0f)
            animating = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = transition.durationMs,
                    easing = FastOutSlowInEasing,
                ),
            )
            animating = false
            fromId = toId
        } else if (trackChanged) {
            // 同一张专辑内换歌：封面图不变，仍然播一遍换歌动效
            progress.snapTo(0f)
            animating = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = transition.durationMs,
                    easing = FastOutSlowInEasing,
                ),
            )
            animating = false
        }
    }

    Box(modifier = modifier) {
        if (animating) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { applyExitTransform(transition.kind, progress.value) },
            ) {
                CoverSurface(albumId = fromId, visual = visual, modifier = Modifier.fillMaxSize())
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { applyEnterTransform(transition.kind, progress.value) },
            ) {
                CoverSurface(albumId = toId, visual = visual, modifier = Modifier.fillMaxSize())
            }
        } else {
            CoverSurface(albumId = toId, visual = visual, modifier = Modifier.fillMaxSize())
        }
    }
}

// ------------------------------------------------------------------ 8 种动效的变换

private fun GraphicsLayerScope.applyEnterTransform(kind: CoverTransitionKind, t: Float) {
    val w = size.width
    val h = size.height
    when (kind) {
        CoverTransitionKind.Normal -> {
            alpha = t
            val s = 0.985f + 0.015f * t
            scaleX = s
            scaleY = s
        }
        CoverTransitionKind.Cascading -> {
            // 新封面从右下角斜着滑入并轻微旋转，像一叠卡片错开落下
            alpha = t
            val s = 0.90f + 0.10f * t
            scaleX = s
            scaleY = s
            translationX = w * 0.20f * (1f - t)
            translationY = h * 0.32f * (1f - t)
            rotationZ = 7f * (1f - t)
        }
        CoverTransitionKind.Depth -> {
            alpha = t
            val s = 0.72f + 0.28f * t
            scaleX = s
            scaleY = s
            translationY = h * 0.05f * (1f - t)
        }
        CoverTransitionKind.VerticalFlip -> {
            cameraDistance = 16f * density
            rotationX = 90f * (1f - t)
            alpha = if (t >= 0.5f) 1f else 0f
        }
        CoverTransitionKind.HorizontalFlip -> {
            cameraDistance = 16f * density
            rotationY = 90f * (1f - t)
            alpha = if (t >= 0.5f) 1f else 0f
        }
        CoverTransitionKind.Hinge -> {
            cameraDistance = 16f * density
            transformOrigin = TransformOrigin(0f, 0.5f)
            rotationY = 90f * (1f - t)
            alpha = if (t >= 0.5f) 1f else 0f
        }
        CoverTransitionKind.Stack -> {
            alpha = t
            val s = 0.92f + 0.08f * t
            scaleX = s
            scaleY = s
            translationY = h * 0.55f * (1f - t)
        }
        CoverTransitionKind.Simple -> {
            alpha = t
            val s = 0.97f + 0.03f * t
            scaleX = s
            scaleY = s
            translationY = h * 0.04f * (1f - t)
        }
    }
}

private fun GraphicsLayerScope.applyExitTransform(kind: CoverTransitionKind, t: Float) {
    val w = size.width
    val h = size.height
    when (kind) {
        CoverTransitionKind.Normal -> {
            alpha = 1f - t
            val s = 1f - 0.015f * t
            scaleX = s
            scaleY = s
        }
        CoverTransitionKind.Cascading -> {
            alpha = 1f - t
            val s = 1f - 0.12f * t
            scaleX = s
            scaleY = s
            translationX = -w * 0.24f * t
            rotationZ = -8f * t
        }
        CoverTransitionKind.Depth -> {
            alpha = 1f - t
            val s = 1f - 0.28f * t
            scaleX = s
            scaleY = s
        }
        CoverTransitionKind.VerticalFlip -> {
            cameraDistance = 16f * density
            rotationX = -90f * t
            alpha = if (t < 0.5f) 1f else 0f
        }
        CoverTransitionKind.HorizontalFlip -> {
            cameraDistance = 16f * density
            rotationY = -90f * t
            alpha = if (t < 0.5f) 1f else 0f
        }
        CoverTransitionKind.Hinge -> {
            cameraDistance = 16f * density
            transformOrigin = TransformOrigin(1f, 0.5f)
            rotationY = 90f * t
            translationX = w * 0.08f * t
            alpha = if (t < 0.5f) 1f else 0f
        }
        CoverTransitionKind.Stack -> {
            alpha = 1f - 0.85f * t
            val s = 1f - 0.10f * t
            scaleX = s
            scaleY = s
            translationY = -h * 0.10f * t
        }
        CoverTransitionKind.Simple -> {
            alpha = 1f - t
        }
    }
}

// ------------------------------------------------------------------ 轮播（两侧露出前后曲封面）

/**
 * 居中封面 + 两侧轮播邻居。
 *
 * 关闭轮播（或没有邻居）时只画 [central]；开启时中央封面缩到 [centralWidth]，
 * 前后曲封面以更小的尺寸从左右两侧探出来（露出的宽度约为侧封面的一半）。
 * 只做视觉展示，不接管任何手势——左右翻页仍然由外层 HorizontalPager 处理。
 */
@Composable
fun CarouselPeek(
    prevAlbumId: Long?,
    nextAlbumId: Long?,
    enabled: Boolean,
    centralWidth: Dp,
    modifier: Modifier = Modifier,
    sideVisual: CoverVisualSpec = CoverVisualSpec(
        shape = CoverShape.Rounded,
        cornerDp = 18f,
        shadowDp = 8f,
        horizontalPaddingDp = 0f,
        maxWidthDp = 2000f,
        iconFraction = 0.4f,
    ),
    central: @Composable () -> Unit,
) {
    val showSides = enabled && (prevAlbumId != null || nextAlbumId != null)
    if (!showSides) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) { central() }
        return
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val sideWidth = centralWidth * 0.62f
        val visible = sideWidth * 0.46f
        val centralLeft = ((maxWidth - centralWidth) / 2f).coerceAtLeast(0.dp)
        val sideOffset = (centralLeft - visible).coerceAtLeast(0.dp)
        if (prevAlbumId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(sideOffset.roundToPx(), 0) }
                    .width(sideWidth)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        alpha = 0.88f
                        scaleX = 0.92f
                        scaleY = 0.92f
                    },
            ) {
                CoverSurface(albumId = prevAlbumId, visual = sideVisual, modifier = Modifier.fillMaxSize())
            }
        }
        if (nextAlbumId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset(-sideOffset.roundToPx(), 0) }
                    .width(sideWidth)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        alpha = 0.88f
                        scaleX = 0.92f
                        scaleY = 0.92f
                    },
            ) {
                CoverSurface(albumId = nextAlbumId, visual = sideVisual, modifier = Modifier.fillMaxSize())
            }
        }
        Box(Modifier.zIndex(1f)) { central() }
    }
}

/**
 * 全出血主题的轮播：当前封面仍在背景铺满，前后曲封面以竖条形式从左右上角探出。
 *
 * 竖条只出现在上部（信息/控制区都在下方），不会压住歌名、进度条或按钮。
 */
@Composable
fun CarouselSideStrips(
    prevAlbumId: Long?,
    nextAlbumId: Long?,
    modifier: Modifier = Modifier,
    topPaddingDp: Float = 6f,
) {
    if (prevAlbumId == null && nextAlbumId == null) return
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stripHeight = (maxHeight * 0.46f).coerceAtLeast(96.dp)
        val stripWidth = 56.dp
        val shape = RoundedCornerShape(18.dp)
        if (prevAlbumId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = topPaddingDp.dp)
                    .width(stripWidth)
                    .height(stripHeight)
                    .graphicsLayer { alpha = 0.9f }
                    .shadow(10.dp, shape, clip = false),
            ) {
                AlbumArt(
                    albumId = prevAlbumId,
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                    iconFraction = 0.5f,
                )
            }
        }
        if (nextAlbumId != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 6.dp, top = topPaddingDp.dp)
                    .width(stripWidth)
                    .height(stripHeight)
                    .graphicsLayer { alpha = 0.9f }
                    .shadow(10.dp, shape, clip = false),
            ) {
                AlbumArt(
                    albumId = nextAlbumId,
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                    iconFraction = 0.5f,
                )
            }
        }
    }
}

/** 小号邻居封面（迷你主题 / 半露主题的轮播两侧）。 */
@Composable
fun MiniCover(
    albumId: Long,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    shadowDp: Float = 4f,
    iconFraction: Float = 0.5f,
) {
    val base = if (shadowDp > 0f) modifier.shadow(shadowDp.dp, shape, clip = false) else modifier
    Box(base) {
        AlbumArt(
            albumId = albumId,
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            iconFraction = iconFraction,
        )
    }
}

/** 全出血背景用：铺满的清晰封面（无圆角、无阴影）。 */
internal val FullBleedBackdropVisual = CoverVisualSpec(
    shape = CoverShape.Square,
    cornerDp = 0f,
    shadowDp = 0f,
    horizontalPaddingDp = 0f,
    maxWidthDp = 2000f,
    iconFraction = 0.30f,
)
