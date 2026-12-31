package com.melody.player.playback

import androidx.media3.common.Player

/**
 * 播放页左下角按钮的四种播放模式。
 *
 * 随机与循环在 Media3 里是两个独立开关（本应用为了队列界面对齐，随机由
 * [PlayerManager] 自己重排播放列表维护），但给用户的按钮是一个整体：
 * 点击按 顺序播放 → 列表循环 → 单曲循环 → 随机播放 → 顺序播放 循环切换。
 *
 * @property label 界面提示文案（中文为源文案，UI 侧经 `AppLanguage.translate` 翻译）。
 */
enum class PlaybackMode(val label: String) {
    /** 顺序播放：播完队列最后一首就停。 */
    ORDER("顺序播放"),

    /** 列表循环：播完最后一首回到第一首。 */
    LOOP_ALL("列表循环"),

    /** 单曲循环：当前曲目重复播放。 */
    LOOP_ONE("单曲循环"),

    /** 随机播放：一轮内随机且不重复，并循环播放整轮。 */
    SHUFFLE("随机播放");

    /** 点击一次按钮后的下一个模式。 */
    fun next(): PlaybackMode = when (this) {
        ORDER -> LOOP_ALL
        LOOP_ALL -> LOOP_ONE
        LOOP_ONE -> SHUFFLE
        SHUFFLE -> ORDER
    }

    companion object {
        /**
         * 由播放器的两个独立开关推导当前展示的模式。
         * 随机开启时优先显示随机（即便循环仍停在旧的单曲/列表状态）；
         * 关联的循环状态在进入随机时由 [PlayerManager.cyclePlayMode] 统一为列表循环。
         */
        fun of(shuffle: Boolean, repeatMode: Int): PlaybackMode = when {
            shuffle -> SHUFFLE
            repeatMode == Player.REPEAT_MODE_ONE -> LOOP_ONE
            repeatMode == Player.REPEAT_MODE_ALL -> LOOP_ALL
            else -> ORDER
        }
    }
}
