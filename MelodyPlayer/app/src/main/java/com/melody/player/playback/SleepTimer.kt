package com.melody.player.playback

import java.util.Locale

/** 自定义睡眠定时的分钟数下限（含）。 */
const val SLEEP_CUSTOM_MINUTES_MIN: Int = 1

/** 自定义睡眠定时的分钟数上限（含）。 */
const val SLEEP_CUSTOM_MINUTES_MAX: Int = 720

/** 自定义睡眠定时的默认分钟数：输入框默认值，也是 [SleepTimerController.select] 未传自定义分钟时的回退值。 */
const val SLEEP_CUSTOM_MINUTES_DEFAULT: Int = 45

/** 睡眠定时最后淡出的时长：剩余时间进入这 10 秒后音量线性降到 0。 */
const val SLEEP_FADE_OUT_MS: Long = 10_000L

/**
 * 睡眠定时可选模式。固定时长用 [minutes] 表示；[CUSTOM] 的分钟数由
 * [SleepTimerController.select] 的 customMinutes 参数 / [SleepTimerState.customMinutes] 携带；
 * [END_OF_TRACK] 与 [END_OF_QUEUE] 没有固定时长。
 *
 * 声明顺序即对话框展示顺序：关闭、15、30、60、自定义、播完当前歌曲、播完当前队列。
 */
enum class SleepTimerMode(val minutes: Int? = null) {
    OFF(null),
    MINUTES_15(15),
    MINUTES_30(30),
    MINUTES_60(60),
    CUSTOM(null),
    END_OF_TRACK(null),
    END_OF_QUEUE(null);

    /**
     * 是否为按时间倒计时的模式（固定 15/30/60 分钟或 [CUSTOM]）。
     * 只有倒计时模式会随时间减少剩余时间并在最后 [SLEEP_FADE_OUT_MS] 淡出；
     * [END_OF_TRACK] / [END_OF_QUEUE] 由曲终 / 队列结束事件收尾。
     */
    val isCountdown: Boolean get() = minutes != null || this == CUSTOM
}

/**
 * UI 展示用状态：当前模式、倒计时模式下距停止的剩余毫秒数，以及 [SleepTimerMode.CUSTOM] 使用的自定义分钟数。
 * 非 [SleepTimerMode.CUSTOM] 模式的 [customMinutes] 恒为 0。
 */
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingMs: Long = 0L,
    val customMinutes: Int = 0,
) {
    val isActive: Boolean get() = mode != SleepTimerMode.OFF

    /** 是否处于按时间倒计时的模式（固定 15/30/60 分钟或自定义时长）。 */
    val isCountdown: Boolean get() = mode.isCountdown

    /**
     * 倒计时对应的淡出音量，供播放层直接套用：
     * 非倒计时模式恒为 1f（不影响正常音量）；倒计时模式按 [sleepFadeVolume] 在最后
     * [SLEEP_FADE_OUT_MS] 内从 1f 线性降到 0f。
     */
    val fadeVolume: Float get() = if (isCountdown) sleepFadeVolume(remainingMs) else 1f
}

/**
 * 规范化自定义分钟：越界值夹取到 [SLEEP_CUSTOM_MINUTES_MIN]..[SLEEP_CUSTOM_MINUTES_MAX]；
 * 0 表示调用方未指定自定义分钟（[SleepTimerController.select] 的默认参数），回退到默认值
 * [SLEEP_CUSTOM_MINUTES_DEFAULT]（45 分钟）。
 */
fun normalizeSleepCustomMinutes(minutes: Int): Int = when {
    minutes == 0 -> SLEEP_CUSTOM_MINUTES_DEFAULT
    else -> minutes.coerceIn(SLEEP_CUSTOM_MINUTES_MIN, SLEEP_CUSTOM_MINUTES_MAX)
}

/**
 * 对话框里自定义分钟输入框的初始值：当前状态带有合法自定义分钟时沿用（「当前 customMinutes」），
 * 否则使用默认值 45。
 */
fun defaultSleepCustomMinutes(state: SleepTimerState): Int =
    state.customMinutes.takeIf { it in SLEEP_CUSTOM_MINUTES_MIN..SLEEP_CUSTOM_MINUTES_MAX }
        ?: SLEEP_CUSTOM_MINUTES_DEFAULT

/**
 * 睡眠定时的纯逻辑（不依赖 Android，便于单元测试）：
 * - 固定时长 / 自定义时长：选定时记下截止时间；每次 [tick] 到达截止时间会重置为关闭并返回 true，
 *   调用方据此暂停播放（可在到点前按 [sleepFadeVolume] / [SleepTimerState.fadeVolume] 淡出）；
 * - 播完当前歌曲：由播放服务在曲目末尾暂停，随后调用 [onTrackFinished] 收尾；
 * - 播完当前队列：由播放层在队列自然结束时调用 [onQueueFinished] 收尾；
 * - 关闭或重新选择都会清掉旧状态。
 *
 * 时间由调用方传入（单调时钟的毫秒值），避免测试里依赖真实时间。
 */
class SleepTimerController {

    var state: SleepTimerState = SleepTimerState()
        private set

    private var deadlineMs: Long = 0L

    /**
     * 选择模式。
     * - 固定时长：按 [SleepTimerMode.minutes] 计算截止时间；
     * - [SleepTimerMode.CUSTOM]：使用 [customMinutes]，越界值夹取到 1~720；传 0（默认参数）时使用默认值 45；
     * - [SleepTimerMode.END_OF_TRACK] / [SleepTimerMode.END_OF_QUEUE]：没有截止时间，由对应事件收尾；
     * - [SleepTimerMode.OFF]：关闭并清空状态。
     */
    fun select(mode: SleepTimerMode, nowMs: Long, customMinutes: Int = 0) {
        val effectiveMinutes = when (mode) {
            SleepTimerMode.CUSTOM -> normalizeSleepCustomMinutes(customMinutes)
            else -> mode.minutes
        }
        val effectiveCustomMinutes =
            if (mode == SleepTimerMode.CUSTOM) effectiveMinutes ?: 0 else 0
        deadlineMs = effectiveMinutes?.let { nowMs + it * 60_000L } ?: 0L
        state = stateAt(mode, deadlineMs, nowMs, effectiveCustomMinutes)
    }

    /**
     * 每次 tick 调用；倒计时到点返回 true（调用方应暂停播放），并把定时器重置为关闭。
     * 非倒计时模式（关闭 / 播完当前歌曲 / 播完当前队列）永远返回 false 且状态不变。
     */
    fun tick(nowMs: Long): Boolean {
        val mode = state.mode
        if (!mode.isCountdown) return false
        if (nowMs >= deadlineMs) {
            off()
            return true
        }
        state = stateAt(mode, deadlineMs, nowMs, state.customMinutes)
        return false
    }

    /** 播完当前歌曲时由播放层调用；只有「播完当前歌曲」模式会返回 true 并收尾。 */
    fun onTrackFinished(): Boolean {
        if (state.mode != SleepTimerMode.END_OF_TRACK) return false
        off()
        return true
    }

    /** 当前队列播放结束时由播放层调用；只有「播完当前队列」模式会返回 true 并收尾。 */
    fun onQueueFinished(): Boolean {
        if (state.mode != SleepTimerMode.END_OF_QUEUE) return false
        off()
        return true
    }

    fun off() {
        deadlineMs = 0L
        state = SleepTimerState()
    }

    private fun stateAt(
        mode: SleepTimerMode,
        deadline: Long,
        nowMs: Long,
        customMinutes: Int,
    ): SleepTimerState = SleepTimerState(
        mode = mode,
        remainingMs = if (mode.isCountdown) (deadline - nowMs).coerceAtLeast(0L) else 0L,
        customMinutes = if (mode == SleepTimerMode.CUSTOM) customMinutes else 0,
    )
}

/** 睡眠定时里的可选文案。 */
fun sleepTimerModeLabel(mode: SleepTimerMode): String = when (mode) {
    SleepTimerMode.OFF -> "未开启"
    SleepTimerMode.MINUTES_15 -> "15 分钟后"
    SleepTimerMode.MINUTES_30 -> "30 分钟后"
    SleepTimerMode.MINUTES_60 -> "60 分钟后"
    SleepTimerMode.CUSTOM -> "自定义时长…"
    SleepTimerMode.END_OF_TRACK -> "播完当前歌曲后停止"
    SleepTimerMode.END_OF_QUEUE -> "播完当前队列后停止"
}

/** 设置页 / 播放页展示的当前状态。 */
fun sleepTimerSummary(state: SleepTimerState): String = when (state.mode) {
    SleepTimerMode.OFF -> "未开启"
    SleepTimerMode.END_OF_TRACK -> "播完当前歌曲后停止"
    SleepTimerMode.END_OF_QUEUE -> "播完当前队列后停止"
    else -> "还剩 ${formatSleepRemaining(state.remainingMs)}"
}

/** 剩余毫秒数格式化为 mm:ss；不足一秒向上取整，避免最后一秒显示成 00:00。 */
internal fun formatSleepRemaining(remainingMs: Long): String {
    val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

/**
 * 睡眠定时的淡出曲线（纯函数）：
 * - 剩余时间 >= [SLEEP_FADE_OUT_MS]（10 秒）时返回 1f；
 * - 剩余时间 <= 0 时返回 0f；
 * - 中间按剩余时间线性变化（5 秒 -> 0.5f）。
 *
 * 播放层把返回值直接作为音量系数叠加到当前播放音量上即可；到点后由 [SleepTimerController.tick]
 * 负责暂停。取消 / 切换定时后调用方应把音量恢复为 1f（不再乘这个系数）。
 */
fun sleepFadeVolume(remainingMs: Long): Float {
    if (remainingMs >= SLEEP_FADE_OUT_MS) return 1f
    if (remainingMs <= 0L) return 0f
    return remainingMs.toFloat() / SLEEP_FADE_OUT_MS.toFloat()
}

/**
 * 计算从当前曲目 [currentIndex] 的 [positionMs] 位置播到队列末尾还需要多少毫秒（纯函数）：
 * - [currentIndex] 不在 [durations] 的下标范围内（含空队列）时返回 null；
 * - 从当前曲目起（含当前曲目）任一剩余曲目时长 <= 0（未知 / 无效时长）时返回 null；
 * - [positionMs] 是当前曲目已播放的毫秒数：小于 0 按 0 处理，超过当前曲目时长按当前曲目已播完处理；
 * - 当前曲目之前的曲目不影响结果（例如已播完的坏时长曲目）。
 *
 * 用于「播完当前队列后停止」的剩余时间展示 / 最后 [SLEEP_FADE_OUT_MS] 淡出。
 */
fun queueRemainingMs(durations: List<Long>, currentIndex: Int, positionMs: Long): Long? {
    if (currentIndex < 0 || currentIndex >= durations.size) return null
    var total = 0L
    for (i in currentIndex until durations.size) {
        val duration = durations[i]
        if (duration <= 0L) return null
        total += duration
    }
    val elapsed = positionMs.coerceAtLeast(0L).coerceAtMost(durations[currentIndex])
    return total - elapsed
}
