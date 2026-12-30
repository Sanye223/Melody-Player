package com.melody.player

import com.melody.player.ui.components.QUEUE_DISMISS_FLING_VELOCITY
import com.melody.player.ui.components.pullQueueDown
import com.melody.player.ui.components.shouldDismissQueueOnRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放队列弹层下滑关闭的纯逻辑测试：
 * 展开态起手的手势只收回到折叠高度并停住，折叠态起手的手势才累加退出位移，
 * 松手时按距离/速度决定关闭还是弹回。
 */
class QueueGestureTest {

    private val dismissPx = 168f
    private val inset = 289f
    private val exitTarget = 2000f

    @Test
    fun `没越过折叠高度时松手不关闭`() {
        assertFalse(shouldDismissQueueOnRelease(0f, dismissPx, 0f))
        // 纯列表惯性或没进入退出阶段，速度再快也不关闭
        assertFalse(shouldDismissQueueOnRelease(0f, dismissPx, 5000f))
    }

    @Test
    fun `越过折叠高度后拖够距离就关闭`() {
        assertTrue(shouldDismissQueueOnRelease(dismissPx + 1f, dismissPx, 0f))
        assertTrue(shouldDismissQueueOnRelease(400f, dismissPx, -200f))
        // 正好等于阈值不算拖够
        assertFalse(shouldDismissQueueOnRelease(dismissPx, dismissPx, 0f))
    }

    @Test
    fun `越过折叠高度后快速下滑也关闭`() {
        assertTrue(shouldDismissQueueOnRelease(10f, dismissPx, QUEUE_DISMISS_FLING_VELOCITY + 1f))
        assertFalse(shouldDismissQueueOnRelease(10f, dismissPx, QUEUE_DISMISS_FLING_VELOCITY))
        assertFalse(shouldDismissQueueOnRelease(10f, dismissPx, 200f))
    }

    @Test
    fun `展开态起手的手势最多收到折叠高度并停住`() {
        val collapse = pullQueueDown(1f, 0f, 100f, inset, exitTarget, allowExit = false)
        assertEquals(1f - 100f / inset, collapse.progress, 0.0001f)
        assertEquals(0f, collapse.exitDragPx, 0f)

        // 同一次手势越过折叠高度也不累加退出位移，必须松手后再滑一次
        val crossed = pullQueueDown(1f, 0f, inset + 50f, inset, exitTarget, allowExit = false)
        assertEquals(0f, crossed.progress, 0f)
        assertEquals(0f, crossed.exitDragPx, 0f)
    }

    @Test
    fun `折叠态起手的手势越过折叠高度后累加退出位移`() {
        val crossed = pullQueueDown(1f, 0f, inset + 50f, inset, exitTarget, allowExit = true)
        assertEquals(0f, crossed.progress, 0f)
        assertEquals(50f, crossed.exitDragPx, 0.0001f)
    }

    @Test
    fun `折叠状态继续下滑累加退出位移并夹到整页高度`() {
        val more = pullQueueDown(0f, 30f, 50f, inset, exitTarget)
        assertEquals(0f, more.progress, 0f)
        assertEquals(80f, more.exitDragPx, 0.0001f)

        val clamped = pullQueueDown(0f, 1900f, 500f, inset, exitTarget)
        assertEquals(exitTarget, clamped.exitDragPx, 0f)
    }

    @Test
    fun `未到折叠高度时不会产生退出位移`() {
        val partial = pullQueueDown(0.5f, 0f, 10f, inset, exitTarget)
        assertEquals(0.5f - 10f / inset, partial.progress, 0.0001f)
        assertEquals(0f, partial.exitDragPx, 0f)
    }

    @Test
    fun `非法输入不会出现除零或负位移`() {
        val zeroInset = pullQueueDown(0.5f, 0f, 100f, 0f, exitTarget)
        assertEquals(0.5f, zeroInset.progress, 0f)
        assertEquals(0f, zeroInset.exitDragPx, 0f)

        val negative = pullQueueDown(0.5f, 0f, -100f, inset, exitTarget)
        assertEquals(0.5f, negative.progress, 0f)
        assertEquals(0f, negative.exitDragPx, 0f)
    }
}
