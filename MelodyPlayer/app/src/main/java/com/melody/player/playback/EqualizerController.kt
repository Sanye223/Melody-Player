package com.melody.player.playback

import android.media.audiofx.Equalizer
import android.util.Log

/**
 * 系统均衡器封装：5 段增益映射到设备均衡器的频段上。
 * 设备不支持、蓝牙输出或系统拒绝时静默降级，不影响播放。
 */
class EqualizerController(private val audioSessionId: Int) {

    private var equalizer: Equalizer? = null
    private var available = false

    init {
        runCatching {
            equalizer = Equalizer(0, audioSessionId)
            available = equalizer != null
        }.onFailure {
            Log.w(TAG, "Equalizer unavailable: ${it.message}")
            equalizer = null
            available = false
        }
    }

    fun isAvailable(): Boolean = available

    fun apply(enabled: Boolean, presetId: String, customLevels: List<Int>) {
        val eq = equalizer ?: return
        if (!available) return
        runCatching {
            if (!enabled) {
                eq.enabled = false
                return
            }
            val levels = EqualizerPresets.levelsFor(presetId, customLevels)
            val bandCount = eq.numberOfBands.toInt()
            if (bandCount <= 0) return
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            for (deviceBand in 0 until bandCount) {
                val centerMilliHz = eq.getCenterFreq(deviceBand.toShort())
                val targetIndex = EqualizerPresets.nearestBandIndex(centerMilliHz)
                val level = levels.getOrElse(targetIndex) { 0 }.coerceIn(minLevel, maxLevel)
                eq.setBandLevel(deviceBand.toShort(), level.toShort())
            }
            eq.enabled = true
        }.onFailure {
            Log.w(TAG, "Failed to apply equalizer: ${it.message}")
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        available = false
    }

    private companion object {
        const val TAG = "EqualizerController"
    }
}
