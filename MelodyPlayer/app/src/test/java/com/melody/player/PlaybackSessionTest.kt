package com.melody.player

import com.melody.player.data.model.Track
import com.melody.player.playback.PLAYBACK_SESSION_VERSION
import com.melody.player.playback.PlaybackSession
import com.melody.player.playback.decodePlaybackSession
import com.melody.player.playback.encodePlaybackSession
import com.melody.player.playback.restorePlaybackSession
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「上次播放续播」纯逻辑测试：会话 JSON 编解码与清洗、按当前曲库恢复（丢曲过滤、重复曲目、
 * 随机顺序重映射、当前曲回退、可见下标与进度夹取）。全部不依赖 Android Context，可在 JVM 直接跑。
 */
class PlaybackSessionTest {

    private fun track(id: Long, durationMs: Long = 200_000L) = Track(
        id = id,
        title = "歌曲$id",
        artist = "歌手$id",
        artistId = id * 10,
        album = "专辑$id",
        albumId = id * 100,
        durationMs = durationMs,
        trackNumber = 1,
        year = 2024,
        path = "/storage/emulated/0/Music/歌曲$id.mp3",
        uriString = "content://media/external/audio/media/$id",
        dateAdded = 0L,
    )

    private fun library(vararg ids: Long): List<Track> = ids.map { track(it) }

    private fun session(
        trackIds: List<Long>,
        shuffleOrder: List<Int> = emptyList(),
        shuffleEnabled: Boolean = false,
        currentBaseIndex: Int = 0,
        positionMs: Long = 0L,
        repeatMode: Int = 0,
    ) = PlaybackSession(
        trackIds = trackIds,
        shuffleOrder = shuffleOrder,
        shuffleEnabled = shuffleEnabled,
        currentBaseIndex = currentBaseIndex,
        positionMs = positionMs,
        repeatMode = repeatMode,
    )

    // ------------------------------------------------------------ 编解码

    @Test
    fun `会话编码后再解码内容保持一致`() {
        val shuffled = PlaybackSession(
            trackIds = listOf(11L, 22L, 33L, 22L),
            shuffleOrder = listOf(2, 0, 3, 1),
            shuffleEnabled = true,
            currentBaseIndex = 3,
            positionMs = 12_345L,
            repeatMode = 2,
        )
        val encoded = encodePlaybackSession(shuffled)
        assertEquals(PLAYBACK_SESSION_VERSION, JSONObject(encoded).getInt("version"))
        assertEquals(shuffled, decodePlaybackSession(encoded))

        val plain = PlaybackSession(
            trackIds = listOf(7L),
            shuffleOrder = emptyList(),
            shuffleEnabled = false,
            currentBaseIndex = 0,
            positionMs = 0L,
            repeatMode = 1,
        )
        assertEquals(plain, decodePlaybackSession(encodePlaybackSession(plain)))
    }

    @Test
    fun `坏数据空值与版本不支持返回 null`() {
        assertNull(decodePlaybackSession(null))
        assertNull(decodePlaybackSession(""))
        assertNull(decodePlaybackSession("   "))
        assertNull(decodePlaybackSession("not json"))
        assertNull(decodePlaybackSession("null"))
        assertNull(decodePlaybackSession("[]"))
        assertNull(decodePlaybackSession("{}"))
        // 版本不支持 / 缺版本
        assertNull(decodePlaybackSession("""{"version":2,"trackIds":[1]}"""))
        assertNull(decodePlaybackSession("""{"version":0,"trackIds":[1]}"""))
        assertNull(decodePlaybackSession("""{"version":99,"trackIds":[1]}"""))
        // 缺 trackIds / 空数组 / 类型不对
        assertNull(decodePlaybackSession("""{"version":1}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[]}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":"1,2"}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[1,"x"]}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[0,1]}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[1,-2]}"""))
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[1.5]}"""))
        // 截断的 JSON
        assertNull(decodePlaybackSession("""{"version":1,"trackIds":[1,2"""))
    }

    @Test
    fun `解码时清洗越界字段并补默认值`() {
        val raw = """
            {
              "version": 1,
              "trackIds": [10, 20, 30],
              "currentBaseIndex": 99,
              "positionMs": -500,
              "repeatMode": 9
            }
        """.trimIndent()
        val decoded = decodePlaybackSession(raw)!!
        assertEquals(listOf(10L, 20L, 30L), decoded.trackIds)
        assertEquals(2, decoded.currentBaseIndex) // 越过队尾 -> 夹到最后一首
        assertEquals(0L, decoded.positionMs)
        assertEquals(2, decoded.repeatMode)
        assertFalse(decoded.shuffleEnabled)
        assertTrue(decoded.shuffleOrder.isEmpty())

        val negative = decodePlaybackSession(
            """{"version":1,"trackIds":[10],"currentBaseIndex":-3,"positionMs":700,"repeatMode":-1}"""
        )!!
        assertEquals(0, negative.currentBaseIndex)
        assertEquals(700L, negative.positionMs)
        assertEquals(0, negative.repeatMode)

        // 只有版本与曲目时其余字段取默认值
        val minimal = decodePlaybackSession("""{"version":1,"trackIds":[5,6]}""")!!
        assertEquals(listOf(5L, 6L), minimal.trackIds)
        assertEquals(0, minimal.currentBaseIndex)
        assertEquals(0L, minimal.positionMs)
        assertEquals(0, minimal.repeatMode)
        assertFalse(minimal.shuffleEnabled)
        assertTrue(minimal.shuffleOrder.isEmpty())

        // 合法范围内的循环模式 1 / 2 与边界进度保持原样
        assertEquals(1, decodePlaybackSession("""{"version":1,"trackIds":[1],"repeatMode":1}""")!!.repeatMode)
        assertEquals(2, decodePlaybackSession("""{"version":1,"trackIds":[1],"repeatMode":2}""")!!.repeatMode)
        assertEquals(
            0L,
            decodePlaybackSession("""{"version":1,"trackIds":[1],"positionMs":0}""")!!.positionMs,
        )
    }

    @Test
    fun `解码时随机顺序异常会关闭随机并丢弃顺序`() {
        // 合法排列：保持开启
        val valid = decodePlaybackSession(
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[2,0,1]}"""
        )!!
        assertTrue(valid.shuffleEnabled)
        assertEquals(listOf(2, 0, 1), valid.shuffleOrder)

        // 单曲随机也是合法排列
        val single = decodePlaybackSession(
            """{"version":1,"trackIds":[10],"shuffleEnabled":true,"shuffleOrder":[0]}"""
        )!!
        assertTrue(single.shuffleEnabled)
        assertEquals(listOf(0), single.shuffleOrder)

        val invalidCases = listOf(
            // 重复下标
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[0,0,1]}""",
            // 遗漏下标（长度不足）
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[0,1]}""",
            // 下标越界
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[0,1,3]}""",
            // 负数下标
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[-1,0,1]}""",
            // 开启随机却没有顺序
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true}""",
            // 空顺序
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[]}""",
            // 顺序元素不是整数
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[0,1,"2"]}""",
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":true,"shuffleOrder":[0,1,2.5]}""",
        )
        invalidCases.forEach { raw ->
            val decoded = decodePlaybackSession(raw)!!
            assertFalse("应关闭随机: $raw", decoded.shuffleEnabled)
            assertTrue("应丢弃顺序: $raw", decoded.shuffleOrder.isEmpty())
        }

        // 关闭随机时即使带顺序也丢弃
        val off = decodePlaybackSession(
            """{"version":1,"trackIds":[10,20,30],"shuffleEnabled":false,"shuffleOrder":[2,0,1]}"""
        )!!
        assertFalse(off.shuffleEnabled)
        assertTrue(off.shuffleOrder.isEmpty())
    }

    // ------------------------------------------------------------ 按曲库恢复：解析与过滤

    @Test
    fun `恢复时按曲库解析并保持 base 顺序与重复`() {
        val library = library(1L, 2L, 3L, 4L)
        val restored = restorePlaybackSession(
            session(
                trackIds = listOf(3L, 1L, 3L, 2L),
                currentBaseIndex = 2,
                positionMs = 50_000L,
                repeatMode = 2,
            ),
            library,
        )!!
        assertEquals(listOf(3L, 1L, 3L, 2L), restored.baseTracks.map { it.id })
        assertEquals(restored.baseTracks[0], restored.baseTracks[2]) // 同一首歌出现两次都保留
        assertEquals(library[0], restored.baseTracks[1]) // 曲目对象来自当前曲库
        assertFalse(restored.shuffleEnabled)
        assertTrue(restored.shuffleOrder.isEmpty())
        assertEquals(2, restored.currentVisibleIndex) // 非随机：可见下标 = base 下标
        assertEquals(50_000L, restored.positionMs)
        assertEquals(2, restored.repeatMode)
    }

    @Test
    fun `恢复时丢掉不存在的曲目并把随机顺序重映射到新 base`() {
        // 旧 base [10,20,30,40]，随机顺序 [2,0,3,1] = 30,10,40,20，当前为 base 2（30）
        val restored = restorePlaybackSession(
            session(
                trackIds = listOf(10L, 20L, 30L, 40L),
                shuffleOrder = listOf(2, 0, 3, 1),
                shuffleEnabled = true,
                currentBaseIndex = 2,
                positionMs = 100_000L,
                repeatMode = 1,
            ),
            // 曲库只剩 10 / 30 / 40（20 已删除），且曲库顺序与 base 顺序不同
            listOf(track(40L), track(10L), track(30L)),
        )!!
        assertEquals(listOf(10L, 30L, 40L), restored.baseTracks.map { it.id })
        // 旧顺序 [2,0,3,1] 去掉已删除的旧下标 1，再按 旧0->新0、旧2->新1、旧3->新2 映射得 [1,0,2]
        assertTrue(restored.shuffleEnabled)
        assertEquals(listOf(1, 0, 2), restored.shuffleOrder)
        // 当前曲 30：旧 base 2 -> 新 base 1，在随机顺序 [1,0,2] 里的可见位置是 0
        assertEquals(0, restored.currentVisibleIndex)
        assertEquals(30L, restored.baseTracks[restored.shuffleOrder[restored.currentVisibleIndex]].id)
        assertEquals(100_000L, restored.positionMs)
        assertEquals(1, restored.repeatMode)

        // 连续丢多首：旧 base [10,20,30,40,50]，随机顺序 [4,1,3,0,2] = 50,20,40,10,30
        // 曲库只剩 10 / 30 / 50（20、40 已删除），当前为 base 3（40，已删除）
        val multi = restorePlaybackSession(
            session(
                trackIds = listOf(10L, 20L, 30L, 40L, 50L),
                shuffleOrder = listOf(4, 1, 3, 0, 2),
                shuffleEnabled = true,
                currentBaseIndex = 3,
            ),
            listOf(track(10L), track(30L), track(50L)),
        )!!
        assertEquals(listOf(10L, 30L, 50L), multi.baseTracks.map { it.id })
        // 旧4->新2、旧0->新0、旧2->新1 => [2,0,1]
        assertTrue(multi.shuffleEnabled)
        assertEquals(listOf(2, 0, 1), multi.shuffleOrder)
        // 当前曲被删：旧 base 3 之后第一首可用是旧 4（50，新 base 2），在随机顺序 [2,0,1] 里可见位置 0
        assertEquals(0, multi.currentVisibleIndex)
        assertEquals(50L, multi.baseTracks[multi.shuffleOrder[multi.currentVisibleIndex]].id)
    }

    // ------------------------------------------------------------ 当前曲回退

    @Test
    fun `当前曲被删时回退到 base 顺序中其后第一首可用曲否则最后一首`() {
        // 当前曲 base 1（20）被删，其后第一首可用是 30（旧 2 -> 新 1）
        val next = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L, 30L, 40L), currentBaseIndex = 1, positionMs = 500L),
            library(10L, 30L, 40L),
        )!!
        assertEquals(listOf(10L, 30L, 40L), next.baseTracks.map { it.id })
        assertEquals(1, next.currentVisibleIndex)
        assertEquals(30L, next.baseTracks[next.currentVisibleIndex].id)
        assertEquals(500L, next.positionMs)

        // 当前曲是 base 最后一首（40）且被删：其后没有可用曲，回退到最后一首可用曲（30）
        val last = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L, 30L, 40L), currentBaseIndex = 3, positionMs = 500L),
            library(10L, 20L, 30L),
        )!!
        assertEquals(listOf(10L, 20L, 30L), last.baseTracks.map { it.id })
        assertEquals(2, last.currentVisibleIndex)
        assertEquals(30L, last.baseTracks[last.currentVisibleIndex].id)

        // 随机开启且当前曲被删：先按 base 顺序回退到 30（新 base 1），再换算到随机顺序里的可见位置
        // 旧 base [10,20,30,40]，随机顺序 [3,1,0,2] = 40,20,10,30；删掉 20 后：旧3->2、旧0->0、旧2->1 => [2,0,1]
        val shuffled = restorePlaybackSession(
            session(
                trackIds = listOf(10L, 20L, 30L, 40L),
                shuffleOrder = listOf(3, 1, 0, 2),
                shuffleEnabled = true,
                currentBaseIndex = 1,
            ),
            library(10L, 30L, 40L),
        )!!
        assertEquals(listOf(10L, 30L, 40L), shuffled.baseTracks.map { it.id })
        assertTrue(shuffled.shuffleEnabled)
        assertEquals(listOf(2, 0, 1), shuffled.shuffleOrder)
        assertEquals(
            listOf(40L, 10L, 30L),
            shuffled.shuffleOrder.map { shuffled.baseTracks[it].id },
        )
        // 当前回退到 30（新 base 1），在随机顺序 [2,0,1] 里位于可见下标 2
        assertEquals(2, shuffled.currentVisibleIndex)
        assertEquals(30L, shuffled.baseTracks[shuffled.shuffleOrder[shuffled.currentVisibleIndex]].id)
    }

    // ------------------------------------------------------------ 可见下标与进度

    @Test
    fun `currentVisibleIndex 按随机或 base 顺序计算`() {
        val library = library(10L, 20L, 30L, 40L)
        // 随机顺序 [2,0,3,1] = 30,10,40,20
        fun visibleAt(baseIndex: Int): Int = restorePlaybackSession(
            session(
                trackIds = listOf(10L, 20L, 30L, 40L),
                shuffleOrder = listOf(2, 0, 3, 1),
                shuffleEnabled = true,
                currentBaseIndex = baseIndex,
            ),
            library,
        )!!.currentVisibleIndex

        assertEquals(0, visibleAt(2)) // 30 在随机顺序第 0 位
        assertEquals(1, visibleAt(0)) // 10 在随机顺序第 1 位
        assertEquals(2, visibleAt(3)) // 40 在随机顺序第 2 位
        assertEquals(3, visibleAt(1)) // 20 在随机顺序第 3 位

        // 非随机：可见下标就是 base 下标
        val plain = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L, 30L), currentBaseIndex = 1),
            library,
        )!!
        assertEquals(1, plain.currentVisibleIndex)

        // 未经 decode 清洗的手工会话：currentBaseIndex 越界时同样走回退与夹取
        val tail = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L, 30L), currentBaseIndex = 99),
            library,
        )!!
        assertEquals(2, tail.currentVisibleIndex)
        val head = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L, 30L), currentBaseIndex = -5),
            library,
        )!!
        assertEquals(0, head.currentVisibleIndex)
    }

    @Test
    fun `恢复时进度夹到当前曲时长`() {
        val library = listOf(track(10L, 120_000L), track(20L, 30_000L))

        // 进度超过时长 -> 夹到时长
        val over = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = 999_999L),
            library,
        )!!
        assertEquals(120_000L, over.positionMs)

        // 正常范围内保持原样
        val normal = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = 75_000L),
            library,
        )!!
        assertEquals(75_000L, normal.positionMs)

        // 负数 -> 0
        val negative = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = -3_000L),
            library,
        )!!
        assertEquals(0L, negative.positionMs)

        // 时长未知（<= 0）时不夹上界，只保证 >= 0
        val unknownDuration = listOf(track(10L, 0L), track(20L, -1L))
        val noDuration = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = 500_000L),
            unknownDuration,
        )!!
        assertEquals(500_000L, noDuration.positionMs)
        val negativeUnknownDuration = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = -1L),
            unknownDuration,
        )!!
        assertEquals(0L, negativeUnknownDuration.positionMs)

        // 当前曲被删回退到另一首时，按回退后那首歌的时长夹取
        val fallback = restorePlaybackSession(
            session(trackIds = listOf(10L, 20L), currentBaseIndex = 0, positionMs = 80_000L),
            listOf(track(20L, 45_000L)),
        )!!
        assertEquals(0, fallback.currentVisibleIndex)
        assertEquals(45_000L, fallback.positionMs)
    }

    // ------------------------------------------------------------ 循环模式

    @Test
    fun `恢复时会话里的循环模式同样夹到 0 到 2`() {
        val library = library(10L)
        assertEquals(2, restorePlaybackSession(session(listOf(10L), repeatMode = 7), library)!!.repeatMode)
        assertEquals(0, restorePlaybackSession(session(listOf(10L), repeatMode = -3), library)!!.repeatMode)
        assertEquals(1, restorePlaybackSession(session(listOf(10L), repeatMode = 1), library)!!.repeatMode)

        // 经过编解码的会话：0 / 1 / 2 原样保留（0=OFF、1=ONE、2=ALL）
        listOf(0, 1, 2).forEach { mode ->
            val decoded = decodePlaybackSession(
                encodePlaybackSession(session(listOf(10L), repeatMode = mode))
            )!!
            assertEquals(mode, decoded.repeatMode)
        }
    }

    // ------------------------------------------------------------ 随机数据异常回退

    @Test
    fun `恢复时随机数据异常会关闭随机并回退 base 顺序`() {
        val library = library(10L, 20L, 30L)
        val base = listOf(10L, 20L, 30L)

        // 旧顺序不是完整排列（重复下标）
        val duplicate = restorePlaybackSession(
            session(base, shuffleOrder = listOf(0, 0, 1), shuffleEnabled = true, currentBaseIndex = 1),
            library,
        )!!
        assertFalse(duplicate.shuffleEnabled)
        assertTrue(duplicate.shuffleOrder.isEmpty())
        assertEquals(1, duplicate.currentVisibleIndex) // 回退 base 顺序：可见下标 = base 下标
        assertEquals(listOf(10L, 20L, 30L), duplicate.baseTracks.map { it.id })

        // 旧顺序长度不足
        val short = restorePlaybackSession(
            session(base, shuffleOrder = listOf(1, 0), shuffleEnabled = true, currentBaseIndex = 2),
            library,
        )!!
        assertFalse(short.shuffleEnabled)
        assertTrue(short.shuffleOrder.isEmpty())
        assertEquals(2, short.currentVisibleIndex)

        // 旧顺序含越界下标
        val outOfRange = restorePlaybackSession(
            session(base, shuffleOrder = listOf(0, 1, 5), shuffleEnabled = true, currentBaseIndex = 0),
            library,
        )!!
        assertFalse(outOfRange.shuffleEnabled)
        assertTrue(outOfRange.shuffleOrder.isEmpty())
        assertEquals(0, outOfRange.currentVisibleIndex)

        // 随机关闭却带着顺序：以关闭为准，丢弃顺序
        val off = restorePlaybackSession(
            session(base, shuffleOrder = listOf(2, 0, 1), shuffleEnabled = false, currentBaseIndex = 2),
            library,
        )!!
        assertFalse(off.shuffleEnabled)
        assertTrue(off.shuffleOrder.isEmpty())
        assertEquals(2, off.currentVisibleIndex)

        // 单曲随机是合法排列，保持开启
        val single = restorePlaybackSession(
            session(listOf(10L), shuffleOrder = listOf(0), shuffleEnabled = true, currentBaseIndex = 0),
            library(10L),
        )!!
        assertTrue(single.shuffleEnabled)
        assertEquals(listOf(0), single.shuffleOrder)
        assertEquals(0, single.currentVisibleIndex)
    }

    // ------------------------------------------------------------ 空结果与端到端

    @Test
    fun `没有可用曲目时恢复返回 null`() {
        val current = session(trackIds = listOf(10L, 20L), currentBaseIndex = 0)
        assertNull(restorePlaybackSession(current, emptyList()))
        assertNull(restorePlaybackSession(current, library(30L, 40L)))
        // 手工会话 trackIds 为空
        assertNull(restorePlaybackSession(session(emptyList()), library(10L)))
        // 曲库里只有无效 id 的曲目也无法解析
        assertNull(restorePlaybackSession(current, listOf(track(0L))))
        // 随机开启但全部曲目都被删：同样是 null
        assertNull(
            restorePlaybackSession(
                session(
                    trackIds = listOf(10L, 20L),
                    shuffleOrder = listOf(1, 0),
                    shuffleEnabled = true,
                    currentBaseIndex = 1,
                ),
                emptyList(),
            )
        )
    }

    @Test
    fun `从编码会话到按曲库恢复的完整链路`() {
        val library = listOf(
            track(10L, 100_000L),
            track(20L, 200_000L),
            track(30L, 300_000L),
        )
        val saved = PlaybackSession(
            trackIds = listOf(10L, 20L, 30L, 20L),
            shuffleOrder = listOf(3, 1, 0, 2),
            shuffleEnabled = true,
            currentBaseIndex = 3,
            positionMs = 250_000L,
            repeatMode = 1,
        )
        val decoded = decodePlaybackSession(encodePlaybackSession(saved))!!
        assertEquals(saved, decoded)

        val restored = restorePlaybackSession(decoded, library)!!
        assertEquals(listOf(10L, 20L, 30L, 20L), restored.baseTracks.map { it.id })
        assertEquals(listOf(3, 1, 0, 2), restored.shuffleOrder)
        assertTrue(restored.shuffleEnabled)
        // 当前曲是队列里第二首 20（旧 base 3），在随机顺序 [3,1,0,2] 里位于可见下标 0
        assertEquals(0, restored.currentVisibleIndex)
        assertEquals(20L, restored.baseTracks[restored.shuffleOrder[restored.currentVisibleIndex]].id)
        // 20 的时长是 200_000，进度从 250_000 夹到 200_000
        assertEquals(200_000L, restored.positionMs)
        assertEquals(1, restored.repeatMode)
    }
}
