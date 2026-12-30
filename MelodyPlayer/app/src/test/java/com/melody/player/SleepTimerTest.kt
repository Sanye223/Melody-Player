package com.melody.player

import com.melody.player.playback.SleepTimerController
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.SleepTimerState
import com.melody.player.playback.formatSleepRemaining
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 睡眠定时的纯逻辑：倒计时到点、播完当前歌曲收尾、重置与显示格式。 */
class SleepTimerTest {

    @Test
    fun `选择固定时长后记录模式与剩余时间`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 1_000L)

        assertEquals(SleepTimerMode.MINUTES_15, timer.state.mode)
        assertEquals(15 * 60_000L, timer.state.remainingMs)
        assertTrue(timer.state.isActive)
    }

    @Test
    fun `倒计时未到截止时间不会要求暂停`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 0L)

        assertFalse(timer.tick(nowMs = 60_000L))
        assertEquals(14 * 60_000L, timer.state.remainingMs)
        assertEquals(SleepTimerMode.MINUTES_15, timer.state.mode)
    }

    @Test
    fun `到达截止时间时要求暂停并自动重置`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 0L)

        assertTrue(timer.tick(nowMs = 15 * 60_000L))
        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.state.isActive)

        // 重置后不会重复触发
        assertFalse(timer.tick(nowMs = 16 * 60_000L))
    }

    @Test
    fun `关闭模式下 tick 永远不暂停`() {
        val timer = SleepTimerController()
        assertFalse(timer.tick(nowMs = Long.MAX_VALUE / 2))
        assertEquals(SleepTimerState(), timer.state)
    }

    @Test
    fun `重新选择会从新时间重新计算截止时间`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 0L)
        timer.select(SleepTimerMode.MINUTES_30, nowMs = 10 * 60_000L)

        assertFalse(timer.tick(nowMs = 15 * 60_000L))
        assertEquals(25 * 60_000L, timer.state.remainingMs)
        assertTrue(timer.tick(nowMs = 40 * 60_000L))
    }

    @Test
    fun `播完当前歌曲模式收到曲终通知时收尾`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.END_OF_TRACK, nowMs = 123L)
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_TRACK), timer.state)

        assertTrue(timer.onTrackFinished())
        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.onTrackFinished())
    }

    @Test
    fun `固定时长模式不会被曲终通知提前结束`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_60, nowMs = 0L)

        assertFalse(timer.onTrackFinished())
        assertEquals(SleepTimerMode.MINUTES_60, timer.state.mode)
    }

    @Test
    fun `关闭会清空当前睡眠定时`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_60, nowMs = 0L)
        timer.off()

        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.tick(nowMs = 60 * 60_000L))
    }

    @Test
    fun `剩余时间格式化为分钟秒并向上一秒取整`() {
        assertEquals("00:00", formatSleepRemaining(0L))
        assertEquals("00:01", formatSleepRemaining(1L))
        assertEquals("00:01", formatSleepRemaining(999L))
        assertEquals("00:01", formatSleepRemaining(1_000L))
        assertEquals("01:01", formatSleepRemaining(61_000L))
        assertEquals("15:00", formatSleepRemaining(15 * 60_000L))
        assertEquals("60:00", formatSleepRemaining(60 * 60_000L))
        assertEquals("00:00", formatSleepRemaining(-5L))
    }
}
