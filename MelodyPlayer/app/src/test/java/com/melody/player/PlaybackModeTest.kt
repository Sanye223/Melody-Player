package com.melody.player

import androidx.media3.common.Player
import com.melody.player.playback.PlaybackMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 播放页左下角按钮的四种模式推导与循环顺序。 */
class PlaybackModeTest {

    @Test
    fun `mode is derived from shuffle and repeat flags`() {
        assertEquals(PlaybackMode.ORDER, PlaybackMode.of(false, Player.REPEAT_MODE_OFF))
        assertEquals(PlaybackMode.LOOP_ALL, PlaybackMode.of(false, Player.REPEAT_MODE_ALL))
        assertEquals(PlaybackMode.LOOP_ONE, PlaybackMode.of(false, Player.REPEAT_MODE_ONE))
        // 随机开启时优先显示随机，即使循环还停在旧状态。
        assertEquals(PlaybackMode.SHUFFLE, PlaybackMode.of(true, Player.REPEAT_MODE_OFF))
        assertEquals(PlaybackMode.SHUFFLE, PlaybackMode.of(true, Player.REPEAT_MODE_ONE))
        assertEquals(PlaybackMode.SHUFFLE, PlaybackMode.of(true, Player.REPEAT_MODE_ALL))
    }

    @Test
    fun `tapping cycles order to all to one to shuffle and back`() {
        val visited = mutableListOf<PlaybackMode>()
        var mode = PlaybackMode.of(false, Player.REPEAT_MODE_OFF)
        repeat(5) {
            visited += mode
            mode = mode.next()
        }
        assertEquals(
            listOf(
                PlaybackMode.ORDER,
                PlaybackMode.LOOP_ALL,
                PlaybackMode.LOOP_ONE,
                PlaybackMode.SHUFFLE,
                PlaybackMode.ORDER,
            ),
            visited,
        )
    }

    @Test
    fun `each mode has distinct label and shuffle is highlighted`() {
        val labels = PlaybackMode.entries.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
        assertTrue(PlaybackMode.SHUFFLE.label == "随机播放")
        assertFalse(PlaybackMode.SHUFFLE == PlaybackMode.LOOP_ONE)
    }
}
