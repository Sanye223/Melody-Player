package com.melody.player

import com.melody.player.ui.fitBottomNavFontSizeSp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底部导航标签缩字计算（纯 JVM）。
 *
 * 真实字体下的量宽由 Compose 的 TextMeasurer 在 UI 层完成，这里只锁住“宽了就按比例缩、
 * 缩到下限夹住、不放大”的纯逻辑。360dp 宽屏上每个 Tab 的标签可用宽度约 58dp。
 */
class BottomNavLabelTest {

    @Test
    fun `宽度放得下时保持基准字号`() {
        assertEquals(
            12f,
            fitBottomNavFontSizeSp(12f, 8f, measuredWidthPx = 150, availableWidthPx = 172),
            0f,
        )
        // 正好等于可用宽度也算放得下，不缩。
        assertEquals(
            12f,
            fitBottomNavFontSizeSp(12f, 8f, measuredWidthPx = 172, availableWidthPx = 172),
            0f,
        )
    }

    @Test
    fun `超出可用宽度时按比例缩小并保留余量`() {
        // 12sp 量得 180px、可用 172px：12 * 172 * 0.98 / 180 ≈ 11.237sp。
        assertEquals(
            11.237f,
            fitBottomNavFontSizeSp(12f, 8f, measuredWidthPx = 180, availableWidthPx = 172),
            0.001f,
        )
    }

    @Test
    fun `缩到最小字号就夹住`() {
        // 日文 6 个全角字在很窄的宽度下需要缩到 7sp 以下，这里夹在 7sp。
        assertEquals(
            7f,
            fitBottomNavFontSizeSp(12f, 7f, measuredWidthPx = 240, availableWidthPx = 100),
            0f,
        )
    }

    @Test
    fun `第二轮缩字只会更小或不变`() {
        val first = fitBottomNavFontSizeSp(12f, 7f, measuredWidthPx = 180, availableWidthPx = 172)
        val second = fitBottomNavFontSizeSp(first, 7f, measuredWidthPx = 174, availableWidthPx = 172)
        assertTrue("second=$second first=$first", second <= first)
        assertTrue("second=$second", second >= 7f)
    }

    @Test
    fun `非法参数安全回退到当前字号`() {
        assertEquals(12f, fitBottomNavFontSizeSp(12f, 7f, measuredWidthPx = 0, availableWidthPx = 172), 0f)
        assertEquals(12f, fitBottomNavFontSizeSp(12f, 7f, measuredWidthPx = 100, availableWidthPx = 0), 0f)
        // 当前字号本身非法时直接原样返回，不参与计算。
        assertEquals(0f, fitBottomNavFontSizeSp(0f, 7f, measuredWidthPx = 200, availableWidthPx = 100), 0f)
        assertEquals(12f, fitBottomNavFontSizeSp(12f, 20f, measuredWidthPx = 200, availableWidthPx = 100), 0f)
    }
}
