package com.melody.player

import com.melody.player.ui.components.computeMd3SheetMetrics
import com.melody.player.ui.components.md3ScrimProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class Md3BottomSheetTest {

    @Test
    fun `可展开弹层全屏停在状态栏下沿`() {
        val metrics = computeMd3SheetMetrics(
            fullHeightPx = 2400f,
            statusBarTopPx = 96f,
            collapsedTopPx = 1200f,
            expandable = true,
        )
        assertEquals(1200f, metrics.collapsedOffsetPx, 0f)
        assertEquals(96f, metrics.expandedOffsetPx, 0f)
        assertEquals(2400f, metrics.hiddenOffsetPx, 0f)
    }

    @Test
    fun `不可展开弹层折叠与展开锚点重合`() {
        val metrics = computeMd3SheetMetrics(
            fullHeightPx = 2400f,
            statusBarTopPx = 96f,
            collapsedTopPx = 520f,
            expandable = false,
        )
        assertEquals(520f, metrics.collapsedOffsetPx, 0f)
        assertEquals(520f, metrics.expandedOffsetPx, 0f)
    }

    @Test
    fun `折叠位置不会越过状态栏或屏幕底部`() {
        val aboveStatus = computeMd3SheetMetrics(
            fullHeightPx = 2400f,
            statusBarTopPx = 96f,
            collapsedTopPx = 10f,
            expandable = true,
        )
        assertEquals(96f, aboveStatus.collapsedOffsetPx, 0f)

        val belowScreen = computeMd3SheetMetrics(
            fullHeightPx = 2400f,
            statusBarTopPx = 96f,
            collapsedTopPx = 5000f,
            expandable = true,
        )
        assertEquals(2400f, belowScreen.collapsedOffsetPx, 0f)
    }

    @Test
    fun `遮罩透明度随弹层位置线性变化`() {
        assertEquals(0f, md3ScrimProgress(2400f, 2400f, 96f), 0f)
        assertEquals(1f, md3ScrimProgress(96f, 2400f, 96f), 0f)
        assertEquals(0.5f, md3ScrimProgress(1248f, 2400f, 96f), 0.0001f)
        assertEquals(0f, md3ScrimProgress(3000f, 2400f, 96f), 0f)
        assertEquals(1f, md3ScrimProgress(0f, 2400f, 96f), 0f)
        // 退化情况（折叠 = 展开 = 隐藏）不显示遮罩
        assertEquals(0f, md3ScrimProgress(100f, 100f, 100f), 0f)
    }
}
