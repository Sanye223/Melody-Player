package com.melody.player

import com.melody.player.ui.components.miniSwipeAction
import org.junit.Assert.assertEquals
import org.junit.Test

/** 迷你播放器左右滑动切歌的方向判定（阈值 + 甩动速度 + 边界）。 */
class MiniPlayerSwipeTest {

    private val threshold = 100f
    private val fling = 1000f

    private fun action(
        offset: Float = 0f,
        velocity: Float = 0f,
        hasNext: Boolean = true,
    ) = miniSwipeAction(offset, velocity, threshold, fling, hasNext)

    @Test
    fun `向左拖过阈值是下一曲`() {
        assertEquals(1, action(offset = -101f))
    }

    @Test
    fun `向右拖过阈值是上一曲`() {
        assertEquals(-1, action(offset = 101f))
    }

    @Test
    fun `位移不够且速度不够时回弹`() {
        assertEquals(0, action(offset = -40f, velocity = -300f))
        assertEquals(0, action(offset = 40f, velocity = 300f))
    }

    @Test
    fun `位移不够但快速左甩也切下一曲`() {
        assertEquals(1, action(offset = -10f, velocity = -1001f))
    }

    @Test
    fun `位移不够但快速右甩也切上一曲`() {
        assertEquals(-1, action(offset = 10f, velocity = 1001f))
    }

    @Test
    fun `没有下一曲时向左滑不回切到不存在的歌`() {
        assertEquals(0, action(offset = -300f, hasNext = false))
        assertEquals(0, action(velocity = -5000f, hasNext = false))
    }

    @Test
    fun `没有下一曲时向右滑仍可上一曲`() {
        assertEquals(-1, action(offset = 300f, hasNext = false))
    }

    @Test
    fun `刚过阈值和刚过甩动速度的边界`() {
        assertEquals(0, action(offset = -99f, velocity = -999f))
        assertEquals(1, action(offset = -100f, velocity = 0f))
        assertEquals(-1, action(offset = 100f, velocity = 0f))
        assertEquals(1, action(offset = 0f, velocity = -1000f))
        assertEquals(-1, action(offset = 0f, velocity = 1000f))
    }
}
