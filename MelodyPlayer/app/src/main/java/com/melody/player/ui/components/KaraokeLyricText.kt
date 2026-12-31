package com.melody.player.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import kotlinx.coroutines.isActive

/**
 * 逐字歌词行：底层画整行底色文字，上层用同一份文本排版画强调色文字，
 * 再按当前播放进度用 Path 裁出「已经唱到」的字符区域。
 *
 * 不依赖额外的歌词库；排版只做一次（两边同样式，布局一致），
 * 每帧只更新裁剪形状。
 */
@Composable
fun KaraokeLyricText(
    line: LyricLine,
    progressMs: Long,
    baseColor: Color,
    highlightColor: Color,
    style: TextStyle,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    val words = line.words
    if (words.isEmpty()) return
    val charRanges = remember(line.text, words) { lyricWordRanges(line.text, words) }
    // 测量不依赖颜色：逐字高亮色在过渡动画中每帧变化，不能让每次换色都重新测量文本。
    val measureStyle = style.copy(fontWeight = fontWeight, textAlign = textAlign)
    val textMeasurer = rememberTextMeasurer()
    val layoutDirection = LocalLayoutDirection.current
    BoxWithConstraints(modifier) {
        val maxWidthPx = constraints.maxWidth
        // 首帧就用 TextMeasurer 同步量好，不必等 BasicText 回调 onTextLayout，
        // 否则第一帧没有裁剪路径，整行会先以高亮色闪一下。
        val measured = remember(line.text, measureStyle, maxWidthPx, textMeasurer, layoutDirection) {
            textMeasurer.measure(
                text = line.text,
                style = measureStyle,
                constraints = Constraints(maxWidth = maxWidthPx),
                layoutDirection = layoutDirection,
            )
        }
        var layout by remember(line.text, measureStyle) { mutableStateOf<TextLayoutResult?>(measured) }
        BasicText(
            text = line.text,
            style = measureStyle.copy(color = baseColor),
            modifier = Modifier.fillMaxWidth(),
        )
        BasicText(
            text = line.text,
            style = measureStyle.copy(color = highlightColor),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val outline = karaokeProgressPath(
                        layout ?: measured,
                        words,
                        charRanges,
                        progressMs,
                    )
                    if (outline != null) {
                        shape = KaraokePathShape(outline)
                        clip = true
                        alpha = 1f
                    } else {
                        // 还没唱到第一个字时不能整行画成高亮色（那会像整行被点亮了一下），
                        // 学 MeiloX 的处理：扫描开始前只显示未唱到的底色。
                        clip = false
                        alpha = 0f
                    }
                },
            onTextLayout = { layout = it },
        )
    }
}

/**
 * 平滑的播放进度：`positionMs` 只在播放器 ticker 更新（约 250ms 一次），
 * 这里以每次 tick 为锚点按播放速度逐帧外推，让逐字高亮连续推进。
 * 暂停时停在 [positionMs]，不额外消耗帧。
 */
@Composable
fun rememberSmoothPositionMs(
    positionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
): State<Long> {
    val state = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, isPlaying, playbackSpeed) {
        state.longValue = positionMs
        if (!isPlaying || playbackSpeed <= 0f) return@LaunchedEffect
        val baseNanos = System.nanoTime()
        while (isActive) {
            val elapsedMs = (System.nanoTime() - baseNanos) / 1_000_000.0
            state.longValue = positionMs + (elapsedMs * playbackSpeed).toLong()
            withFrameNanos { }
        }
    }
    return state
}

/** 每个音节在整行文本里的字符区间（按顺序查找，找不到给空区间）。 */
internal fun lyricWordRanges(text: String, words: List<LyricWord>): List<IntRange> {
    val ranges = ArrayList<IntRange>(words.size)
    var cursor = 0
    for (word in words) {
        if (word.text.isEmpty()) {
            ranges += IntRange.EMPTY
            continue
        }
        var start = text.indexOf(word.text, cursor)
        if (start < 0) start = text.indexOf(word.text)
        if (start < 0) {
            ranges += IntRange.EMPTY
            continue
        }
        ranges += start until (start + word.text.length)
        cursor = start + word.text.length
    }
    return ranges
}

/**
 * 按进度算出需要高亮的区域：已过期的音节整块加入，当前音节按已唱字符数
 * （整字 + 下一字的比例宽度）截取，后面的音节不动。返回 null 表示还没开始唱。
 */
internal fun karaokeProgressPath(
    layout: TextLayoutResult,
    words: List<LyricWord>,
    ranges: List<IntRange>,
    progressMs: Long,
): Path? {
    if (words.isEmpty() || ranges.size != words.size) return null
    val path = Path()
    for (index in words.indices) {
        val word = words[index]
        val range = ranges[index]
        if (range.isEmpty()) continue
        val start = word.startMs
        val end = word.endMs.coerceAtLeast(start + 1L)
        when {
            progressMs >= end -> addCharRange(path, layout, range.first, range.last + 1)
            progressMs > start -> {
                val fraction = ((progressMs - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
                val count = range.last - range.first + 1
                val filled = fraction * count
                val whole = filled.toInt().coerceAtMost(count)
                addCharRange(path, layout, range.first, range.first + whole)
                if (whole < count) addPartialChar(path, layout, range.first + whole, filled - whole)
                break
            }

            else -> break
        }
    }
    return if (path.isEmpty) null else path
}

private fun addCharRange(path: Path, layout: TextLayoutResult, from: Int, toExclusive: Int) {
    val length = layout.layoutInput.text.length
    val end = minOf(toExclusive, length)
    for (i in from until end) addPartialChar(path, layout, i, 1f)
}

private fun addPartialChar(path: Path, layout: TextLayoutResult, index: Int, fraction: Float) {
    if (index < 0 || index >= layout.layoutInput.text.length) return
    val f = fraction.coerceIn(0f, 1f)
    if (f <= 0f) return
    val box: Rect = runCatching { layout.getBoundingBox(index) }.getOrNull() ?: return
    if (box.width <= 0f || box.height <= 0f) return
    path.addRect(Rect(box.left, box.top, box.left + box.width * f, box.bottom))
}

private class KaraokePathShape(private val path: Path) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Generic(path)
}
