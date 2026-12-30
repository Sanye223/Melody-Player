package com.melody.player

import com.melody.player.playback.EqualizerPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EqualizerPresetsTest {

    @Test
    fun `全部预设都是 5 段且落在允许范围内`() {
        assertEquals(7, EqualizerPresets.all.size)
        assertEquals(
            listOf("flat", "pop", "rock", "jazz", "classical", "vocal", "custom"),
            EqualizerPresets.presetIds(),
        )
        EqualizerPresets.all.forEach { preset ->
            assertEquals(5, preset.levels.size)
            preset.levels.forEach { level ->
                assertTrue(level in -1500..1500)
            }
        }
        assertEquals(5, EqualizerPresets.bandLabels.size)
        assertEquals(5, EqualizerPresets.bandFrequenciesHz.size)
    }

    @Test
    fun `未知预设回落到 flat，custom 使用自定义曲线`() {
        assertEquals(listOf(0, 0, 0, 0, 0), EqualizerPresets.levelsFor("nope", emptyList()))
        assertEquals(
            listOf(-300, 0, 150, 450, 900),
            EqualizerPresets.levelsFor("custom", listOf(-300, 0, 150, 450, 900)),
        )
        // 越界与缺段补齐
        assertEquals(
            listOf(-1500, 0, 1500, 0, 0),
            EqualizerPresets.levelsFor("custom", listOf(-9999, 0, 9999)),
        )
    }

    @Test
    fun `matchesPreset 识别内置预设`() {
        assertTrue(EqualizerPresets.matchesPreset("pop", EqualizerPresets.levelsFor("pop", emptyList())))
        assertTrue(EqualizerPresets.matchesPreset("custom", listOf(1, 2, 3, 4, 5)))
        assertFalse(EqualizerPresets.matchesPreset("pop", listOf(0, 0, 0, 0, 0)))
        assertFalse(EqualizerPresets.matchesPreset("unknown", listOf(0, 0, 0, 0, 0)))
    }

    @Test
    fun `设备频段就近映射到 5 段`() {
        assertEquals(0, EqualizerPresets.nearestBandIndex(60_000))
        assertEquals(1, EqualizerPresets.nearestBandIndex(230_000))
        assertEquals(2, EqualizerPresets.nearestBandIndex(910_000))
        assertEquals(3, EqualizerPresets.nearestBandIndex(3_600_000))
        assertEquals(4, EqualizerPresets.nearestBandIndex(14_000_000))
        // 典型设备频段 31/62/125/250/500/1000/2000/4000/8000/16000 Hz 也能映射
        assertEquals(0, EqualizerPresets.nearestBandIndex(125_000))
        assertEquals(1, EqualizerPresets.nearestBandIndex(500_000))
        assertEquals(4, EqualizerPresets.nearestBandIndex(16_000_000))
    }

    @Test
    fun `半音与音调倍率互转`() {
        assertEquals(1f, EqualizerPresets.semitonesToPitch(0), 0.0001f)
        assertEquals(2f, EqualizerPresets.semitonesToPitch(12), 0.0001f)
        assertEquals(0.5f, EqualizerPresets.semitonesToPitch(-12), 0.0001f)
        assertEquals(1.1892f, EqualizerPresets.semitonesToPitch(3), 0.001f)
        for (semitone in -6..6) {
            val pitch = EqualizerPresets.semitonesToPitch(semitone)
            assertEquals(semitone, EqualizerPresets.pitchToSemitones(pitch))
            assertTrue(abs(pitch - Math.pow(2.0, semitone / 12.0).toFloat()) < 0.0001f)
        }
    }
}
