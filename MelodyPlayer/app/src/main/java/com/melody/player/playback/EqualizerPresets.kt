package com.melody.player.playback

import kotlin.math.pow
import kotlin.math.roundToInt

/** 均衡器预设：id 与 5 段增益（单位 millibel，顺序同 [EqualizerPresets.bandLabels]）。 */
data class EqualizerPreset(
    val id: String,
    val levels: List<Int>,
)

object EqualizerPresets {

    const val PRESET_FLAT = "flat"
    const val PRESET_POP = "pop"
    const val PRESET_ROCK = "rock"
    const val PRESET_JAZZ = "jazz"
    const val PRESET_CLASSICAL = "classical"
    const val PRESET_VOCAL = "vocal"
    const val PRESET_CUSTOM = "custom"

    /** 5 个频段的中心频率（Hz）：60 Hz / 230 Hz / 910 Hz / 3.6 kHz / 14 kHz。 */
    val bandFrequenciesHz: List<Int> = listOf(60, 230, 910, 3600, 14000)

    val bandLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

    private val presets: List<EqualizerPreset> = listOf(
        EqualizerPreset(PRESET_FLAT, listOf(0, 0, 0, 0, 0)),
        EqualizerPreset(PRESET_POP, listOf(-100, 200, 400, 200, -100)),
        EqualizerPreset(PRESET_ROCK, listOf(400, 200, -100, 200, 400)),
        EqualizerPreset(PRESET_JAZZ, listOf(300, 100, -100, 100, 300)),
        EqualizerPreset(PRESET_CLASSICAL, listOf(400, 200, -100, 200, 300)),
        EqualizerPreset(PRESET_VOCAL, listOf(-100, 100, 300, 200, 0)),
    )

    val all: List<EqualizerPreset> = presets + EqualizerPreset(PRESET_CUSTOM, listOf(0, 0, 0, 0, 0))

    fun presetIds(): List<String> = all.map { it.id }

    /** 某预设对应的 5 段增益；[customLevels] 只在 custom 预设下使用。 */
    fun levelsFor(presetId: String, customLevels: List<Int>): List<Int> {
        if (presetId == PRESET_CUSTOM) return clampBands(customLevels)
        val preset = presets.firstOrNull { it.id == presetId } ?: presets.first()
        return preset.levels
    }

    /** 判断给定增益是否与某内置预设一致（用于界面高亮）。 */
    fun matchesPreset(presetId: String, levels: List<Int>): Boolean {
        if (presetId == PRESET_CUSTOM) return true
        val preset = presets.firstOrNull { it.id == presetId } ?: return false
        return preset.levels == levels
    }

    internal fun clampBands(levels: List<Int>): List<Int> =
        List(5) { index -> (levels.getOrElse(index) { 0 }).coerceIn(-1500, 1500) }

    /** 把设备均衡器的中心频率（millihertz）映射到最近的 5 段之一。 */
    fun nearestBandIndex(centerFrequencyMilliHz: Int): Int {
        val hz = centerFrequencyMilliHz / 1000
        var bestIndex = 0
        var bestDistance = Int.MAX_VALUE
        bandFrequenciesHz.forEachIndexed { index, target ->
            val distance = kotlin.math.abs(hz - target)
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = index
            }
        }
        return bestIndex
    }

    /** 把半音偏移换算成 ExoPlayer 的 pitch 倍率（0 → 1.0，+12 → 2.0）。 */
    fun semitonesToPitch(semitones: Int): Float {
        if (semitones == 0) return 1f
        return 2.0.pow(semitones / 12.0).toFloat()
    }

    /** 把 pitch 倍率还原成最接近的半音数（界面兜底用）。 */
    fun pitchToSemitones(pitch: Float): Int {
        if (pitch <= 0f) return 0
        return (12.0 * kotlin.math.ln(pitch.toDouble()) / kotlin.math.ln(2.0)).roundToInt()
    }
}
