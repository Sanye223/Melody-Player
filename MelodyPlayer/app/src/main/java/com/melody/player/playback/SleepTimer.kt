package com.melody.player.playback

import java.util.Locale

/** 睡眠定时可选模式。固定时长用 [minutes] 表示；[END_OF_TRACK] 没有固定时长。 */
enum class SleepTimerMode(val minutes: Int? = null) {
    OFF(null),
    MINUTES_15(15),
    MINUTES_30(30),
    MINUTES_60(60),
    END_OF_TRACK(null),
}

/** UI 展示用状态：当前模式 + 固定时长模式下距停止的剩余毫秒数。 */
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingMs: Long = 0L,
) {
    val isActive: Boolean get() = mode != SleepTimerMode.OFF
}

/**
 * 睡眠定时的纯逻辑（不依赖 Android，便于单元测试）：
 * - 固定时长：选定时记下截止时间；每次 [tick] 到达截止时间会重置为关闭并返回 true，
 *   调用方据此暂停播放；
 * - 播完当前歌曲：由播放服务在曲目末尾暂停，随后调用 [onTrackFinished] 收尾；
 * - 关闭或重新选择都会清掉旧状态。
 *
 * 时间由调用方传入（单调时钟的毫秒值），避免测试里依赖真实时间。
 */
class SleepTimerController {

    var state: SleepTimerState = SleepTimerState()
        private set

    private var deadlineMs: Long = 0L

    fun select(mode: SleepTimerMode, nowMs: Long) {
        deadlineMs = mode.minutes?.let { nowMs + it * 60_000L } ?: 0L
        state = stateAt(mode, deadlineMs, nowMs)
    }

    /** 每次 tick 调用；到点返回 true（调用方应暂停播放），并把定时器重置为关闭。 */
    fun tick(nowMs: Long): Boolean {
        val mode = state.mode
        if (mode.minutes == null) return false
        if (nowMs >= deadlineMs) {
            off()
            return true
        }
        state = stateAt(mode, deadlineMs, nowMs)
        return false
    }

    /** 播完当前歌曲时由播放层调用；只有「播完当前歌曲」模式会返回 true 并收尾。 */
    fun onTrackFinished(): Boolean {
        if (state.mode != SleepTimerMode.END_OF_TRACK) return false
        off()
        return true
    }

    fun off() {
        deadlineMs = 0L
        state = SleepTimerState()
    }

    private fun stateAt(mode: SleepTimerMode, deadline: Long, nowMs: Long): SleepTimerState =
        SleepTimerState(
            mode = mode,
            remainingMs = if (mode.minutes != null) (deadline - nowMs).coerceAtLeast(0L) else 0L,
        )
}

/** 睡眠定时里的可选文案。 */
fun sleepTimerModeLabel(mode: SleepTimerMode): String = when (mode) {
    SleepTimerMode.OFF -> "未开启"
    SleepTimerMode.MINUTES_15 -> "15 分钟后"
    SleepTimerMode.MINUTES_30 -> "30 分钟后"
    SleepTimerMode.MINUTES_60 -> "60 分钟后"
    SleepTimerMode.END_OF_TRACK -> "播完当前歌曲后停止"
}

/** 设置页 / 播放页展示的当前状态。 */
fun sleepTimerSummary(state: SleepTimerState): String = when (state.mode) {
    SleepTimerMode.OFF -> "未开启"
    SleepTimerMode.END_OF_TRACK -> "播完当前歌曲后停止"
    else -> "还剩 ${formatSleepRemaining(state.remainingMs)}"
}

/** 剩余毫秒数格式化为 mm:ss；不足一秒向上取整，避免最后一秒显示成 00:00。 */
internal fun formatSleepRemaining(remainingMs: Long): String {
    val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
