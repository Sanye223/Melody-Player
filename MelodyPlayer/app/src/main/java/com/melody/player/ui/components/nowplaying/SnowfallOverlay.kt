package com.melody.player.ui.components.nowplaying

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 雪花从屏幕顶落到底的循环时长（慢速层的速度；快速层一个循环落两屏）。 */
private const val SNOW_LOOP_MS = 14_000

/**
 * 飘雪叠层。
 *
 * 只画 [Canvas]，不挂任何 `pointerInput` / `clickable`，所以从设计上就不会吞掉
 * 下方按钮、进度条或 Pager 的触摸事件；雪花的数量固定（默认 44 片）且位置由
 * 确定性种子生成，每帧只做一次三角函数 + 画圆，开销很轻。
 *
 * 传入的 [modifier] 决定覆盖范围（通常 `Modifier.fillMaxSize()`），需要叠在内容之上。
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    flakeColor: Color = Color.White,
    flakeCount: Int = SNOWFLAKE_COUNT,
) {
    val seeds = remember(flakeCount) { snowflakeSeeds(flakeCount) }
    val transition = rememberInfiniteTransition(label = "snowfall")
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SNOW_LOOP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "snowTime",
    )
    Canvas(modifier = modifier) {
        val t = time
        val w = size.width
        val h = size.height
        for (seed in seeds) {
            val swayPx = seed.swayDp.dp.toPx()
            val x = snowflakeX(seed, t, w, swayPx)
            val y = snowflakeY(seed, t, h)
            drawCircle(
                color = flakeColor.copy(alpha = seed.alpha),
                radius = seed.radiusDp.dp.toPx(),
                center = Offset(x, y),
            )
        }
    }
}
