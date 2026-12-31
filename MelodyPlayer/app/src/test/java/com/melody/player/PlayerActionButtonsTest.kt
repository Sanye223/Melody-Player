package com.melody.player

import com.melody.player.data.PlayerActionButton
import com.melody.player.data.PlayerActionButtons
import com.melody.player.ui.components.nowplaying.playbackActionRowMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放页操作行纯逻辑测试（JVM，不依赖 Compose / Android）：
 * 默认按钮、持久化编解码、增删替换排序，以及窄屏下的间距 / 留白计算。
 */
class PlayerActionButtonsTest {

    // ------------------------------------------------------------------ 默认值

    @Test
    fun `默认顺序与持久化 id 符合预期`() {
        assertEquals(5, PlayerActionButtons.MAX_SLOTS)
        assertEquals(
            listOf("sleep_timer", "speed_pitch", "equalizer", "favorite", "playlist_add"),
            PlayerActionButtons.DEFAULT_IDS,
        )
        assertEquals(PlayerActionButtons.DEFAULT_IDS, PlayerActionButtons.DEFAULT.map { it.id })
        assertEquals(
            listOf(
                PlayerActionButton.SleepTimer,
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Equalizer,
                PlayerActionButton.Favorite,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.DEFAULT,
        )
    }

    @Test
    fun `reset 返回默认 5 个且顺序不变`() {
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.reset())
        assertEquals(PlayerActionButtons.DEFAULT_IDS, PlayerActionButtons.reset().map { it.id })
        assertEquals(5, PlayerActionButtons.reset().size)
    }

    // ------------------------------------------------------------------ 解码 / 编码

    @Test
    fun `decode 处理空值与空白串`() {
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.decode(null))
        assertEquals(5, PlayerActionButtons.decode(null).size)
        assertEquals(emptyList<PlayerActionButton>(), PlayerActionButtons.decode(""))
        assertEquals(emptyList<PlayerActionButton>(), PlayerActionButtons.decode("   "))
    }

    @Test
    fun `decode 跳过未知 id 去重并最多保留 5 个`() {
        val raw = "favorite,unknown,equalizer,favorite,track_details," +
            "share_audio_file,play_next,add_to_queue,share_song_info,sleep_timer"
        assertEquals(
            listOf(
                PlayerActionButton.Favorite,
                PlayerActionButton.Equalizer,
                PlayerActionButton.TrackDetails,
                PlayerActionButton.ShareAudioFile,
                PlayerActionButton.PlayNext,
            ),
            PlayerActionButtons.decode(raw),
        )
        // 每个 id 两侧的空白会被忽略；重复项只保留第一次出现的位置
        assertEquals(
            listOf(PlayerActionButton.Favorite, PlayerActionButton.Equalizer),
            PlayerActionButtons.decode("favorite, favorite ,equalizer"),
        )
    }

    @Test
    fun `decode 非空但全是非法 id 时回退默认 5 个`() {
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.decode("garbage"))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.decode("unknown_a,unknown_b"))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.decode(",,,"))
        assertEquals(5, PlayerActionButtons.decode("garbage").size)
    }

    @Test
    fun `encode 空列表为空串且自定义列表可往返`() {
        assertEquals("", PlayerActionButtons.encode(emptyList()))
        assertEquals(
            "sleep_timer,speed_pitch,equalizer,favorite,playlist_add",
            PlayerActionButtons.encode(PlayerActionButtons.DEFAULT),
        )
        val custom = listOf(
            PlayerActionButton.Favorite,
            PlayerActionButton.Equalizer,
            PlayerActionButton.SleepTimer,
        )
        val encoded = PlayerActionButtons.encode(custom)
        assertEquals("favorite,equalizer,sleep_timer", encoded)
        assertEquals(custom, PlayerActionButtons.decode(encoded))
        assertEquals(
            PlayerActionButtons.DEFAULT,
            PlayerActionButtons.decode(PlayerActionButtons.encode(PlayerActionButtons.DEFAULT)),
        )
        assertEquals(
            emptyList<PlayerActionButton>(),
            PlayerActionButtons.decode(PlayerActionButtons.encode(emptyList())),
        )
    }

    @Test
    fun `sanitizeIds 跳过未知去重并截断到 5 个`() {
        assertEquals(
            listOf("equalizer", "favorite"),
            PlayerActionButtons.sanitizeIds(listOf("equalizer", "bogus", "equalizer", "favorite")),
        )
        assertEquals(
            listOf("sleep_timer", "speed_pitch", "equalizer", "favorite", "playlist_add"),
            PlayerActionButtons.sanitizeIds(
                listOf(
                    "sleep_timer", "speed_pitch", "equalizer", "favorite",
                    "playlist_add", "track_details", "share_audio_file",
                ),
            ),
        )
        assertEquals(emptyList<String>(), PlayerActionButtons.sanitizeIds(emptyList()))
        assertEquals(emptyList<String>(), PlayerActionButtons.sanitizeIds(listOf("bogus")))
    }

    @Test
    fun `fromId 按持久化 id 查找且未知返回 null`() {
        assertEquals(PlayerActionButton.SleepTimer, PlayerActionButton.fromId("sleep_timer"))
        assertEquals(PlayerActionButton.AddToQueue, PlayerActionButton.fromId("add_to_queue"))
        assertNull(PlayerActionButton.fromId("unknown"))
        assertNull(PlayerActionButton.fromId(""))
        assertNull(PlayerActionButton.fromId("SLEEP_TIMER"))
    }

    // ------------------------------------------------------------------ 替换 / 删除 / 追加

    @Test
    fun `replace 换新动作与跨槽互换`() {
        val replaced = PlayerActionButtons.replace(
            listOf(PlayerActionButton.SleepTimer, PlayerActionButton.SpeedPitch),
            0,
            PlayerActionButton.Equalizer,
        )
        assertEquals(
            listOf(PlayerActionButton.Equalizer, PlayerActionButton.SpeedPitch),
            replaced,
        )

        // Favorite 原本在第 3 槽：换成第 0 槽时与原第 0 槽的 SleepTimer 互换
        val swapped = PlayerActionButtons.replace(
            PlayerActionButtons.DEFAULT,
            0,
            PlayerActionButton.Favorite,
        )
        assertEquals(
            listOf(
                PlayerActionButton.Favorite,
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Equalizer,
                PlayerActionButton.SleepTimer,
                PlayerActionButton.AddToPlaylist,
            ),
            swapped,
        )
    }

    @Test
    fun `replace 选当前动作或下标越界时原样返回`() {
        val current = PlayerActionButtons.DEFAULT
        assertEquals(current, PlayerActionButtons.replace(current, 2, PlayerActionButton.Equalizer))
        assertEquals(current, PlayerActionButtons.replace(current, -1, PlayerActionButton.TrackDetails))
        assertEquals(current, PlayerActionButtons.replace(current, 5, PlayerActionButton.TrackDetails))
        assertEquals(
            emptyList<PlayerActionButton>(),
            PlayerActionButtons.replace(emptyList(), 0, PlayerActionButton.Favorite),
        )
    }

    @Test
    fun `removeAt 移除指定槽位且越界原样返回`() {
        assertEquals(
            listOf(
                PlayerActionButton.SleepTimer,
                PlayerActionButton.Equalizer,
                PlayerActionButton.Favorite,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.removeAt(PlayerActionButtons.DEFAULT, 1),
        )
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.removeAt(PlayerActionButtons.DEFAULT, -1))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.removeAt(PlayerActionButtons.DEFAULT, 5))
        assertEquals(emptyList<PlayerActionButton>(), PlayerActionButtons.removeAt(emptyList(), 0))
    }

    @Test
    fun `add 追加到末尾并忽略重复或已满的列表`() {
        assertEquals(
            listOf(PlayerActionButton.SleepTimer, PlayerActionButton.Favorite),
            PlayerActionButtons.add(listOf(PlayerActionButton.SleepTimer), PlayerActionButton.Favorite),
        )
        assertEquals(
            PlayerActionButtons.DEFAULT,
            PlayerActionButtons.add(PlayerActionButtons.DEFAULT, PlayerActionButton.TrackDetails),
        )
        assertEquals(
            listOf(PlayerActionButton.SleepTimer, PlayerActionButton.Favorite),
            PlayerActionButtons.add(
                listOf(PlayerActionButton.SleepTimer, PlayerActionButton.Favorite),
                PlayerActionButton.Favorite,
            ),
        )
        // add 内部会先 sanitize：重复项被折叠后再追加
        assertEquals(
            listOf(
                PlayerActionButton.SleepTimer,
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Favorite,
            ),
            PlayerActionButtons.add(
                listOf(
                    PlayerActionButton.SleepTimer,
                    PlayerActionButton.SleepTimer,
                    PlayerActionButton.SpeedPitch,
                ),
                PlayerActionButton.Favorite,
            ),
        )
        // 列表里已有 5 个不同动作时（即使带重复项），清理后也不会再加第 6 个，返回清理后的现有顺序
        assertEquals(
            listOf(
                PlayerActionButton.Favorite,
                PlayerActionButton.SleepTimer,
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Equalizer,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.add(
                listOf(
                    PlayerActionButton.Favorite,
                    PlayerActionButton.SleepTimer,
                    PlayerActionButton.SpeedPitch,
                    PlayerActionButton.Equalizer,
                    PlayerActionButton.Favorite,
                    PlayerActionButton.AddToPlaylist,
                ),
                PlayerActionButton.TrackDetails,
            ),
        )
    }

    // ------------------------------------------------------------------ 排序 / 候选

    @Test
    fun `move 上移下移并处理越界与原地`() {
        assertEquals(
            listOf(
                PlayerActionButton.Equalizer,
                PlayerActionButton.SleepTimer,
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Favorite,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 2, 0),
        )
        assertEquals(
            listOf(
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.Equalizer,
                PlayerActionButton.SleepTimer,
                PlayerActionButton.Favorite,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 0, 2),
        )
        // 相邻位置移动等价于互换
        assertEquals(
            listOf(
                PlayerActionButton.SpeedPitch,
                PlayerActionButton.SleepTimer,
                PlayerActionButton.Equalizer,
                PlayerActionButton.Favorite,
                PlayerActionButton.AddToPlaylist,
            ),
            PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 0, 1),
        )
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.move(PlayerActionButtons.DEFAULT, -1, 2))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 0, 5))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 5, 0))
        assertEquals(PlayerActionButtons.DEFAULT, PlayerActionButtons.move(PlayerActionButtons.DEFAULT, 2, 2))
        assertEquals(emptyList<PlayerActionButton>(), PlayerActionButtons.move(emptyList(), 0, 1))
    }

    @Test
    fun `available 返回尚未使用的动作`() {
        assertEquals(
            listOf(
                PlayerActionButton.TrackDetails,
                PlayerActionButton.ShareAudioFile,
                PlayerActionButton.ShareSongInfo,
                PlayerActionButton.PlayNext,
                PlayerActionButton.AddToQueue,
            ),
            PlayerActionButtons.available(PlayerActionButtons.DEFAULT),
        )
        assertEquals(PlayerActionButton.entries.toList(), PlayerActionButtons.available(emptyList()))
        val partial = PlayerActionButtons.available(
            listOf(PlayerActionButton.Favorite, PlayerActionButton.Equalizer),
        )
        assertEquals(8, partial.size)
        assertTrue(PlayerActionButton.Favorite !in partial)
        assertTrue(PlayerActionButton.Equalizer !in partial)
    }

    // ------------------------------------------------------------------ 操作行间距 / 留白

    private fun assertMetrics(
        count: Int,
        widthDp: Float,
        expectedGapDp: Float,
        expectedEdgePaddingDp: Float,
    ) {
        val metrics = playbackActionRowMetrics(
            count = count,
            widthDp = widthDp,
            preferredGapDp = 24f,
            preferredPaddingDp = 24f,
        )
        assertEquals(expectedGapDp, metrics.gapDp, 0.01f)
        assertEquals(expectedEdgePaddingDp, metrics.edgePaddingDp, 0.01f)
    }

    @Test
    fun `操作行宽度足够时保持首选间距与留白`() {
        // 4 个：需要 4*48 + 3*24 + 2*24 = 312dp；5 个：需要 384dp，都能放下
        assertMetrics(count = 4, widthDp = 360f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
        assertMetrics(count = 4, widthDp = 400f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
        assertMetrics(count = 5, widthDp = 400f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
        // 刚好放下：384dp 时无需收缩
        assertMetrics(count = 5, widthDp = 384f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
        // 宽度非法（<= 0）时按首选值兜底
        assertMetrics(count = 5, widthDp = 0f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
    }

    @Test
    fun `操作行五个按钮在窄宽度下先收间距再收留白`() {
        // 360dp：需要 384dp，溢出 24dp 全部由 4 个间距吸收 → gap = 24 - 24/4 = 18dp，留白不变
        assertMetrics(count = 5, widthDp = 360f, expectedGapDp = 18f, expectedEdgePaddingDp = 24f)
        // 320dp：需要 384dp，溢出 64dp 全部由间距吸收（最多可收 4*(24-8) = 64dp）
        // → gap = 24 - 64/4 = 8dp，留白不变
        assertMetrics(count = 5, widthDp = 320f, expectedGapDp = 8f, expectedEdgePaddingDp = 24f)
        // 280dp：溢出 104dp，间距收满 64dp 后余 40dp 收留白 20dp → gap = 8dp，edge = 4dp
        assertMetrics(count = 5, widthDp = 280f, expectedGapDp = 8f, expectedEdgePaddingDp = 4f)
        // 250dp：溢出 134dp，留白不够扣，夹到最小 4dp
        assertMetrics(count = 5, widthDp = 250f, expectedGapDp = 8f, expectedEdgePaddingDp = 4f)
        // 1 个按钮：没有间距可收，窄宽下 gap 保持 24dp，只收留白（溢出 16dp → 留白 16dp）
        assertMetrics(count = 1, widthDp = 80f, expectedGapDp = 24f, expectedEdgePaddingDp = 16f)
        // 0 个按钮：直接返回首选值
        assertMetrics(count = 0, widthDp = 250f, expectedGapDp = 24f, expectedEdgePaddingDp = 24f)
    }
}
