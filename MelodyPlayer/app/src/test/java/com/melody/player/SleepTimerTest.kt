package com.melody.player

import com.melody.player.playback.SLEEP_CUSTOM_MINUTES_DEFAULT
import com.melody.player.playback.SLEEP_FADE_OUT_MS
import com.melody.player.playback.SleepTimerController
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.SleepTimerState
import com.melody.player.playback.defaultSleepCustomMinutes
import com.melody.player.playback.formatSleepRemaining
import com.melody.player.playback.normalizeSleepCustomMinutes
import com.melody.player.playback.queueRemainingMs
import com.melody.player.playback.sleepFadeVolume
import com.melody.player.playback.sleepTimerModeLabel
import com.melody.player.playback.sleepTimerSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 睡眠定时纯逻辑：固定/自定义倒计时、播完当前歌曲/队列收尾、最后 10 秒淡出、剩余时间与文案。 */
class SleepTimerTest {

    // ------------------------------------------------------------------
    // 原有行为：固定时长倒计时、曲终收尾、重置与显示格式（保持通过）
    // ------------------------------------------------------------------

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

    // ------------------------------------------------------------------
    // 自定义时长：1~720 分钟，默认 45，越界夹取，参与 tick 倒计时
    // ------------------------------------------------------------------

    @Test
    fun `自定义时长按传入分钟倒计时并可到期停止`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 10)

        assertEquals(SleepTimerMode.CUSTOM, timer.state.mode)
        assertEquals(10, timer.state.customMinutes)
        assertEquals(10 * 60_000L, timer.state.remainingMs)
        assertTrue(timer.state.isActive)
        assertTrue(timer.state.isCountdown)

        assertFalse(timer.tick(nowMs = 90_000L))
        assertEquals(10 * 60_000L - 90_000L, timer.state.remainingMs)
        assertEquals(SleepTimerMode.CUSTOM, timer.state.mode)
        // tick 只更新剩余时间，自定义分钟数保持不变
        assertEquals(10, timer.state.customMinutes)

        assertTrue(timer.tick(nowMs = 10 * 60_000L))
        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.tick(nowMs = 11 * 60_000L))
    }

    @Test
    fun `自定义时长未指定分钟时使用默认四十五分钟`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.CUSTOM, nowMs = 1_000L)

        assertEquals(SleepTimerMode.CUSTOM, timer.state.mode)
        assertEquals(SLEEP_CUSTOM_MINUTES_DEFAULT, timer.state.customMinutes)
        assertEquals(45, timer.state.customMinutes)
        assertEquals(45 * 60_000L, timer.state.remainingMs)

        assertFalse(timer.tick(nowMs = 1_000L + 45 * 60_000L - 1L))
        assertTrue(timer.tick(nowMs = 1_000L + 45 * 60_000L))
        assertEquals(SleepTimerState(), timer.state)
    }

    @Test
    fun `自定义时长越界时夹取到允许范围`() {
        val timer = SleepTimerController()

        // 超过上限 720 -> 720
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 721)
        assertEquals(720, timer.state.customMinutes)
        assertEquals(720 * 60_000L, timer.state.remainingMs)
        assertFalse(timer.tick(nowMs = 720 * 60_000L - 1L))
        assertTrue(timer.tick(nowMs = 720 * 60_000L))

        // 低于下限 1 -> 1
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = -5)
        assertEquals(1, timer.state.customMinutes)
        assertEquals(60_000L, timer.state.remainingMs)
        assertFalse(timer.tick(nowMs = 59_999L))
        assertTrue(timer.tick(nowMs = 60_000L))

        // 0 是 select 的默认参数（未指定），回退到默认 45
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 0)
        assertEquals(SLEEP_CUSTOM_MINUTES_DEFAULT, timer.state.customMinutes)
        assertEquals(45 * 60_000L, timer.state.remainingMs)

        // 极大值同样夹取到 720
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = Int.MAX_VALUE)
        assertEquals(720, timer.state.customMinutes)
    }

    @Test
    fun `自定义分钟规范化规则`() {
        assertEquals(1, normalizeSleepCustomMinutes(1))
        assertEquals(45, normalizeSleepCustomMinutes(45))
        assertEquals(720, normalizeSleepCustomMinutes(720))
        assertEquals(720, normalizeSleepCustomMinutes(721))
        assertEquals(720, normalizeSleepCustomMinutes(9_999))
        assertEquals(1, normalizeSleepCustomMinutes(-100))
        assertEquals(SLEEP_CUSTOM_MINUTES_DEFAULT, normalizeSleepCustomMinutes(0))
    }

    @Test
    fun `切换模式会清空旧的自定义分钟并重新计时`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 30)
        assertEquals(30, timer.state.customMinutes)

        // 自定义 -> 固定时长：自定义分钟不保留，参数里的值也被忽略
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 5 * 60_000L, customMinutes = 99)
        assertEquals(SleepTimerState(SleepTimerMode.MINUTES_15, 15 * 60_000L), timer.state)
        assertEquals(0, timer.state.customMinutes)

        // 固定时长 -> 自定义：从新的当前时间重新计算 5 分钟
        timer.select(SleepTimerMode.CUSTOM, nowMs = 10 * 60_000L, customMinutes = 5)
        assertEquals(5, timer.state.customMinutes)
        assertEquals(5 * 60_000L, timer.state.remainingMs)

        // 自定义 -> 队列结束：没有剩余时间也没有自定义分钟
        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 20 * 60_000L)
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_QUEUE), timer.state)
        assertEquals(0, timer.state.customMinutes)
        assertEquals(0L, timer.state.remainingMs)
    }

    // ------------------------------------------------------------------
    // 播完当前队列（END_OF_QUEUE）与曲终通知互不干扰
    // ------------------------------------------------------------------

    @Test
    fun `播完当前队列模式在队列结束时收尾`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 123L)
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_QUEUE), timer.state)
        assertTrue(timer.state.isActive)
        assertFalse(timer.state.isCountdown)
        assertEquals(0L, timer.state.remainingMs)

        assertTrue(timer.onQueueFinished())
        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.onQueueFinished())
    }

    @Test
    fun `播完当前队列模式不会被曲终通知提前结束也不参与倒计时`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 0L)

        assertFalse(timer.onTrackFinished())
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_QUEUE), timer.state)

        // 队列结束模式没有截止时间：tick 再久也不暂停、不重置
        assertFalse(timer.tick(nowMs = 10 * 60 * 60_000L))
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_QUEUE), timer.state)

        // 只有真正的队列结束通知才收尾（onTrackFinished 之前已被拒绝，一次也不应消耗掉模式）
        assertTrue(timer.onQueueFinished())
        assertEquals(SleepTimerState(), timer.state)
    }

    @Test
    fun `播完当前歌曲模式不会被队列结束通知提前结束`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.END_OF_TRACK, nowMs = 0L)

        assertFalse(timer.onQueueFinished())
        assertEquals(SleepTimerState(SleepTimerMode.END_OF_TRACK), timer.state)

        assertTrue(timer.onTrackFinished())
        assertEquals(SleepTimerState(), timer.state)
        assertFalse(timer.onQueueFinished())
    }

    @Test
    fun `固定与自定义时长不会被队列结束通知提前结束`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_30, nowMs = 0L)
        assertFalse(timer.onQueueFinished())
        assertEquals(SleepTimerMode.MINUTES_30, timer.state.mode)
        assertEquals(30 * 60_000L, timer.state.remainingMs)

        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 20)
        assertFalse(timer.onQueueFinished())
        assertEquals(SleepTimerMode.CUSTOM, timer.state.mode)
        assertEquals(20, timer.state.customMinutes)
        assertEquals(20 * 60_000L, timer.state.remainingMs)
    }

    @Test
    fun `关闭会同时拒绝曲终与队列结束通知`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 0L)
        timer.off()

        assertFalse(timer.onTrackFinished())
        assertFalse(timer.onQueueFinished())
        assertEquals(SleepTimerState(), timer.state)
    }

    // ------------------------------------------------------------------
    // 最后 10 秒淡出曲线
    // ------------------------------------------------------------------

    @Test
    fun `淡出常量与十秒以上保持满音量`() {
        assertEquals(10_000L, SLEEP_FADE_OUT_MS)
        assertEquals(1f, sleepFadeVolume(SLEEP_FADE_OUT_MS), 0f)
        assertEquals(1f, sleepFadeVolume(10_001L), 0f)
        assertEquals(1f, sleepFadeVolume(60_000L), 0f)
        assertEquals(1f, sleepFadeVolume(Long.MAX_VALUE), 0f)
    }

    @Test
    fun `淡出曲线在零或负数时静音`() {
        assertEquals(0f, sleepFadeVolume(0L), 0f)
        assertEquals(0f, sleepFadeVolume(-1L), 0f)
        assertEquals(0f, sleepFadeVolume(-10_000L), 0f)
        assertEquals(0f, sleepFadeVolume(Long.MIN_VALUE), 0f)
    }

    @Test
    fun `淡出曲线在十秒内随剩余时间线性变化`() {
        assertEquals(0.5f, sleepFadeVolume(5_000L), 0f)
        assertEquals(0.25f, sleepFadeVolume(2_500L), 0f)
        assertEquals(0.75f, sleepFadeVolume(7_500L), 0f)
        assertEquals(0.1f, sleepFadeVolume(1_000L), 1e-6f)
        assertEquals(0.0001f, sleepFadeVolume(1L), 1e-6f)
        assertEquals(0.9999f, sleepFadeVolume(9_999L), 1e-6f)

        // 随剩余时间减少单调不增，且始终落在 0f..1f
        var previous = 1f
        for (remaining in 10_000L downTo 0L step 250L) {
            val volume = sleepFadeVolume(remaining)
            assertTrue("音量应在 0f..1f 之间，实际 $volume", volume in 0f..1f)
            assertTrue("音量应随剩余时间减少而单调不增", volume <= previous)
            previous = volume
        }
        assertEquals(0f, previous, 0f)
    }

    @Test
    fun `状态上的倒计时标记与淡出音量`() {
        // 关闭：不算倒计时，音量系数恒为 1f
        assertEquals(1f, SleepTimerState().fadeVolume, 0f)
        assertFalse(SleepTimerState().isCountdown)

        val timer = SleepTimerController()
        timer.select(SleepTimerMode.MINUTES_15, nowMs = 0L)
        assertTrue(timer.state.isCountdown)
        assertEquals(1f, timer.state.fadeVolume, 0f) // 剩余 15 分钟 > 10 秒

        assertFalse(timer.tick(nowMs = 15 * 60_000L - 5_000L))
        assertEquals(5_000L, timer.state.remainingMs)
        assertTrue(timer.state.isCountdown)
        assertEquals(0.5f, timer.state.fadeVolume, 0f)

        // 到点关闭后恢复满音量系数（调用方据此取消淡出）
        assertTrue(timer.tick(nowMs = 15 * 60_000L))
        assertEquals(1f, timer.state.fadeVolume, 0f)
        assertEquals(SleepTimerState(), timer.state)

        // 自定义时长同样参与淡出
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 1)
        assertTrue(timer.state.isCountdown)
        assertEquals(60_000L, timer.state.remainingMs)
        assertFalse(timer.tick(nowMs = 57_500L))
        assertEquals(2_500L, timer.state.remainingMs)
        assertEquals(0.25f, timer.state.fadeVolume, 0f)

        // 播完当前歌曲 / 播完当前队列不是倒计时，音量系数不参与淡出
        timer.select(SleepTimerMode.END_OF_TRACK, nowMs = 0L)
        assertFalse(timer.state.isCountdown)
        assertEquals(1f, timer.state.fadeVolume, 0f)

        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 0L)
        assertFalse(timer.state.isCountdown)
        assertEquals(1f, timer.state.fadeVolume, 0f)
    }

    // ------------------------------------------------------------------
    // 队列剩余时间 queueRemainingMs
    // ------------------------------------------------------------------

    @Test
    fun `队列剩余时间从当前曲目剩余部分累加到末尾`() {
        val durations = listOf(100_000L, 200_000L, 300_000L)

        assertEquals(600_000L, queueRemainingMs(durations, currentIndex = 0, positionMs = 0L))
        assertEquals(450_000L, queueRemainingMs(durations, currentIndex = 1, positionMs = 50_000L))
        assertEquals(300_000L, queueRemainingMs(durations, currentIndex = 1, positionMs = 200_000L))
        assertEquals(250_000L, queueRemainingMs(durations, currentIndex = 2, positionMs = 50_000L))
        assertEquals(0L, queueRemainingMs(durations, currentIndex = 2, positionMs = 300_000L))
        assertEquals(100_000L, queueRemainingMs(listOf(100_000L), currentIndex = 0, positionMs = 0L))
    }

    @Test
    fun `队列剩余时间容忍当前进度越界`() {
        val durations = listOf(100_000L, 200_000L)

        // 位置超过当前曲目时长：按当前曲目已播完处理，不产生负数
        assertEquals(200_000L, queueRemainingMs(durations, currentIndex = 0, positionMs = 500_000L))
        // 负的位置按 0 处理
        assertEquals(300_000L, queueRemainingMs(durations, currentIndex = 0, positionMs = -1_000L))
        assertEquals(200_000L, queueRemainingMs(durations, currentIndex = 1, positionMs = -1L))
    }

    @Test
    fun `队列剩余时间遇到未知时长时返回空`() {
        // 当前曲目时长未知
        assertNull(queueRemainingMs(listOf(0L, 200_000L), currentIndex = 0, positionMs = 0L))
        // 后续曲目时长未知（0 / 负数）
        assertNull(queueRemainingMs(listOf(100_000L, 0L, 200_000L), currentIndex = 0, positionMs = 0L))
        assertNull(queueRemainingMs(listOf(100_000L, 200_000L, -1L), currentIndex = 1, positionMs = 0L))
        assertNull(queueRemainingMs(listOf(-5L), currentIndex = 0, positionMs = 0L))

        // 当前曲目之前的坏时长不影响结果（已经播过去了，不在剩余曲目里）
        assertEquals(200_000L, queueRemainingMs(listOf(0L, 200_000L), currentIndex = 1, positionMs = 0L))
        assertEquals(
            250_000L,
            queueRemainingMs(listOf(-1L, 100_000L, 200_000L), currentIndex = 1, positionMs = 50_000L),
        )
    }

    @Test
    fun `队列剩余时间在非法下标时返回空`() {
        val durations = listOf(100_000L, 200_000L)

        assertNull(queueRemainingMs(emptyList(), currentIndex = 0, positionMs = 0L))
        assertNull(queueRemainingMs(durations, currentIndex = -1, positionMs = 0L))
        assertNull(queueRemainingMs(durations, currentIndex = 2, positionMs = 0L))
        assertNull(queueRemainingMs(durations, currentIndex = 99, positionMs = 0L))
    }

    // ------------------------------------------------------------------
    // 文案、摘要与自定义输入默认值
    // ------------------------------------------------------------------

    @Test
    fun `模式文案覆盖全部七种模式`() {
        assertEquals("未开启", sleepTimerModeLabel(SleepTimerMode.OFF))
        assertEquals("15 分钟后", sleepTimerModeLabel(SleepTimerMode.MINUTES_15))
        assertEquals("30 分钟后", sleepTimerModeLabel(SleepTimerMode.MINUTES_30))
        assertEquals("60 分钟后", sleepTimerModeLabel(SleepTimerMode.MINUTES_60))
        assertEquals("自定义时长…", sleepTimerModeLabel(SleepTimerMode.CUSTOM))
        assertEquals("播完当前歌曲后停止", sleepTimerModeLabel(SleepTimerMode.END_OF_TRACK))
        assertEquals("播完当前队列后停止", sleepTimerModeLabel(SleepTimerMode.END_OF_QUEUE))
    }

    @Test
    fun `状态摘要覆盖倒计时与全部结束模式`() {
        assertEquals("未开启", sleepTimerSummary(SleepTimerState()))
        assertEquals(
            "还剩 15:00",
            sleepTimerSummary(SleepTimerState(SleepTimerMode.MINUTES_15, 15 * 60_000L)),
        )
        assertEquals(
            "还剩 08:35",
            sleepTimerSummary(SleepTimerState(SleepTimerMode.CUSTOM, 515_000L, 10)),
        )
        assertEquals(
            "播完当前歌曲后停止",
            sleepTimerSummary(SleepTimerState(SleepTimerMode.END_OF_TRACK)),
        )
        assertEquals(
            "播完当前队列后停止",
            sleepTimerSummary(SleepTimerState(SleepTimerMode.END_OF_QUEUE)),
        )
        assertEquals(
            "还剩 00:00",
            sleepTimerSummary(SleepTimerState(SleepTimerMode.MINUTES_15, 0L)),
        )
    }

    @Test
    fun `选择模式后的摘要随倒计时更新`() {
        val timer = SleepTimerController()
        timer.select(SleepTimerMode.CUSTOM, nowMs = 0L, customMinutes = 2)
        assertEquals("还剩 02:00", sleepTimerSummary(timer.state))

        assertFalse(timer.tick(nowMs = 30_000L))
        assertEquals("还剩 01:30", sleepTimerSummary(timer.state))

        timer.select(SleepTimerMode.END_OF_TRACK, nowMs = 30_000L)
        assertEquals("播完当前歌曲后停止", sleepTimerSummary(timer.state))

        timer.select(SleepTimerMode.END_OF_QUEUE, nowMs = 30_000L)
        assertEquals("播完当前队列后停止", sleepTimerSummary(timer.state))

        timer.off()
        assertEquals("未开启", sleepTimerSummary(timer.state))
    }

    @Test
    fun `自定义分钟输入框默认值沿用当前自定义分钟否则四十五`() {
        assertEquals(45, defaultSleepCustomMinutes(SleepTimerState()))
        assertEquals(
            45,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.MINUTES_15, 900_000L)),
        )
        assertEquals(
            45,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.END_OF_QUEUE)),
        )
        // 当前自定义分钟合法时沿用
        assertEquals(
            10,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.CUSTOM, 600_000L, 10)),
        )
        assertEquals(
            720,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.CUSTOM, 43_200_000L, 720)),
        )
        // 历史状态里的非法 customMinutes 回退到默认 45
        assertEquals(
            45,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.CUSTOM, 600_000L, 0)),
        )
        assertEquals(
            45,
            defaultSleepCustomMinutes(SleepTimerState(SleepTimerMode.CUSTOM, 600_000L, 721)),
        )
    }

    @Test
    fun `枚举声明顺序即对话框列表顺序`() {
        assertEquals(
            listOf(
                SleepTimerMode.OFF,
                SleepTimerMode.MINUTES_15,
                SleepTimerMode.MINUTES_30,
                SleepTimerMode.MINUTES_60,
                SleepTimerMode.CUSTOM,
                SleepTimerMode.END_OF_TRACK,
                SleepTimerMode.END_OF_QUEUE,
            ),
            SleepTimerMode.entries,
        )
    }
}
