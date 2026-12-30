package com.melody.player

import com.melody.player.data.Playlist
import com.melody.player.data.PlaylistCodec
import com.melody.player.data.PlaylistLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 歌单纯逻辑测试：JSON 编解码、名称校验、创建 / 重命名 / 删除、去重添加、
 * 移除、移动边界与坏数据容错。全部不依赖 Android Context，可在 JVM 直接跑。
 */
class PlaylistLogicTest {

    private fun playlist(
        id: Long,
        name: String = "歌单$id",
        trackIds: List<Long> = emptyList(),
        createdAt: Long = 1_000L + id,
    ) = Playlist(id = id, name = name, trackIds = trackIds, createdAt = createdAt)

    private fun moved(p: Playlist, from: Int, to: Int): List<Long> =
        PlaylistLogic.moveTrack(listOf(p), p.id, from, to).single().trackIds

    // ------------------------------------------------------------ JSON 编解码

    @Test
    fun `JSON 往返保留名称曲目顺序与创建时间`() {
        val source = listOf(
            Playlist(1L, "深夜循环", listOf(30L, 10L, 20L), 1_700_000_000_000L),
            Playlist(2L, "通勤 \"精选\"\n第二行 / 带斜杠", emptyList(), 1_700_000_000_001L),
            Playlist(3L, "Emoji 🎵 与中文", listOf(42L), 0L),
        )

        val json = PlaylistCodec.encode(source)
        val decoded = PlaylistCodec.decode(json)

        assertEquals(source, decoded)
    }

    @Test
    fun `JSON 解码识别约定的字段格式`() {
        val raw = """[{"id":7,"name":"我的歌单","trackIds":[101,102],"createdAt":1700000000000}]"""

        assertEquals(
            listOf(Playlist(7L, "我的歌单", listOf(101L, 102L), 1_700_000_000_000L)),
            PlaylistCodec.decode(raw),
        )
    }

    @Test
    fun `空列表与空输入往返都为空`() {
        assertEquals("[]", PlaylistCodec.encode(emptyList()))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("[]"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode(null))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode(""))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("   "))
    }

    @Test
    fun `整体损坏的 JSON 容错为空列表`() {
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("not json at all"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("{\"playlists\":[]}"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("{\"id\":1,\"name\":\"不是数组\"}"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("[{\"id\":1,\"name\":"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("null"))
    }

    @Test
    fun `损坏的单条记录被跳过或清洗 不影响其它歌单`() {
        val raw = """
            [
              {"id": 1, "name": " 有效 ", "trackIds": [10, 20, 20, -3, "30", 0, "x", 10], "createdAt": 123},
              {"id": 0, "name": "非法 ID"},
              {"id": -5, "name": "负 ID"},
              {"id": "abc", "name": "ID 不是数字"},
              {"id": 1, "name": "重复 ID 应跳过"},
              {"name": "缺少 ID"},
              "不是对象",
              123,
              null,
              {"id": 2, "name": "   ", "trackIds": [1]},
              {"id": 3, "name": "没有 trackIds", "createdAt": "abc"},
              {"id": 4, "name": "trackIds 类型错误", "trackIds": "oops", "createdAt": -5},
              {"id": 5, "name": 123, "trackIds": [6]},
              {"id": 6, "name": "前后空白被 trim", "trackIds": [], "createdAt": 999}
            ]
        """.trimIndent()

        val decoded = PlaylistCodec.decode(raw)

        assertEquals(listOf(1L, 3L, 4L, 6L), decoded.map { it.id })
        assertEquals("有效", decoded[0].name)
        assertEquals(listOf(10L, 20L, 30L), decoded[0].trackIds)
        assertEquals(123L, decoded[0].createdAt)
        assertEquals(emptyList<Long>(), decoded[1].trackIds)
        assertEquals(0L, decoded[1].createdAt)
        assertEquals(emptyList<Long>(), decoded[2].trackIds)
        assertEquals(0L, decoded[2].createdAt)
        assertEquals("前后空白被 trim", decoded[3].name)
        assertEquals(999L, decoded[3].createdAt)
    }

    @Test
    fun `数组里全是非法元素时返回空列表`() {
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("[1, 2, 3]"))
        assertEquals(emptyList<Playlist>(), PlaylistCodec.decode("[{}, {}]"))
    }

    // ------------------------------------------------------------ 创建与名称校验

    @Test
    fun `名称 trim 后为空视为非法`() {
        assertEquals("周杰伦", PlaylistLogic.normalizeName("  周杰伦  "))
        assertEquals("深夜循环", PlaylistLogic.normalizeName("深夜循环"))
        assertNull(PlaylistLogic.normalizeName(""))
        assertNull(PlaylistLogic.normalizeName("   "))
        assertNull(PlaylistLogic.normalizeName("\t\n "))
    }

    @Test
    fun `创建歌单拒绝空名并分配唯一 ID`() {
        val existing = listOf(playlist(1), playlist(3))

        assertNull(PlaylistLogic.create(existing, "", 99L))
        assertNull(PlaylistLogic.create(existing, "   \t ", 99L))

        val created = requireNotNull(PlaylistLogic.create(existing, "  新歌单  ", 99L))
        assertEquals(4L, created.id)
        assertEquals("新歌单", created.name)
        assertEquals(emptyList<Long>(), created.trackIds)
        assertEquals(99L, created.createdAt)

        val second = requireNotNull(PlaylistLogic.create(existing + created, "另一个", 100L))
        assertEquals(5L, second.id)
        assertEquals(listOf(1L, 3L, 4L, 5L), (existing + created + second).map { it.id })
    }

    @Test
    fun `创建歌单 ID 不与已有冲突且非法 ID 被拒绝`() {
        val existing = listOf(playlist(1), playlist(5))

        assertNull(PlaylistLogic.create(existing, "重复 ID", 1L, id = 5L))
        assertNull(PlaylistLogic.create(existing, "零 ID", 1L, id = 0L))
        assertNull(PlaylistLogic.create(existing, "负 ID", 1L, id = -3L))

        val created = PlaylistLogic.create(existing, "指定 ID", 1L, id = 10L)
        assertEquals(10L, created?.id)
        assertEquals(1L, created?.createdAt)
    }

    @Test
    fun `nextId 取当前最大 ID 加一 空列表从 1 开始`() {
        assertEquals(1L, PlaylistLogic.nextId(emptyList()))
        assertEquals(6L, PlaylistLogic.nextId(listOf(playlist(2), playlist(5), playlist(1))))
        assertEquals(1L, PlaylistLogic.nextId(listOf(Playlist(0L, "坏数据"), Playlist(-8L, "坏数据"))))
    }

    @Test
    fun `创建时间负数被夹到 0`() {
        assertEquals(0L, PlaylistLogic.create(emptyList(), "歌单", now = -50L)?.createdAt)
    }

    // ------------------------------------------------------------ 重命名 / 删除

    @Test
    fun `重命名只改目标歌单且保留 ID 曲目与创建时间`() {
        val list = listOf(
            playlist(1, "旧名", listOf(7L, 8L), 111L),
            playlist(2, "不动", listOf(9L), 222L),
        )

        val renamed = requireNotNull(PlaylistLogic.rename(list, 1, "  新名字  "))
        assertEquals("新名字", renamed[0].name)
        assertEquals(1L, renamed[0].id)
        assertEquals(listOf(7L, 8L), renamed[0].trackIds)
        assertEquals(111L, renamed[0].createdAt)
        assertEquals(list[1], renamed[1])
        // 原列表不被修改（纯函数）
        assertEquals("旧名", list[0].name)
    }

    @Test
    fun `重命名拒绝空名与不存在的歌单`() {
        val list = listOf(playlist(1, "旧名"))
        assertNull(PlaylistLogic.rename(list, 1, ""))
        assertNull(PlaylistLogic.rename(list, 1, "   "))
        assertNull(PlaylistLogic.rename(list, 99, "合法名称"))
        assertEquals(list, PlaylistLogic.rename(list, 1, " 旧名 "))
    }

    @Test
    fun `删除只移除目标歌单 不存在时为无操作`() {
        val list = listOf(playlist(1), playlist(2), playlist(3))

        assertEquals(listOf(playlist(1), playlist(3)), PlaylistLogic.delete(list, 2))
        assertEquals(list, PlaylistLogic.delete(list, 99))
        assertEquals(emptyList<Playlist>(), PlaylistLogic.delete(listOf(playlist(1)), 1))
    }

    // ------------------------------------------------------------ 添加 / 移除曲目

    @Test
    fun `添加曲目去重并保持首次出现的顺序`() {
        val p = Playlist(1L, "我的歌单", listOf(10L, 20L), 5L)
        val updated = PlaylistLogic.addTracks(
            existing = listOf(p),
            id = 1L,
            newTrackIds = listOf(20L, 30L, 30L, 10L, 40L, 30L),
        )

        assertEquals(listOf(10L, 20L, 30L, 40L), updated.single().trackIds)
        assertEquals(1L, updated.single().id)
        assertEquals("我的歌单", updated.single().name)
        assertEquals(5L, updated.single().createdAt)
        // 原对象不变
        assertEquals(listOf(10L, 20L), p.trackIds)
    }

    @Test
    fun `添加曲目忽略非正 ID 与已存在曲目`() {
        val p = Playlist(1L, "我的歌单", listOf(5L), 0L)

        assertEquals(
            listOf(5L, 8L),
            PlaylistLogic.addTracks(listOf(p), 1L, listOf(0L, -1L, -9L, 8L, 5L)).single().trackIds,
        )
        // 没有新歌可加时列表内容不变
        assertEquals(listOf(p), PlaylistLogic.addTracks(listOf(p), 1L, listOf(5L, 0L)))
        assertEquals(listOf(p), PlaylistLogic.addTracks(listOf(p), 1L, emptyList()))
        // 歌单不存在时列表不变
        assertEquals(listOf(p), PlaylistLogic.addTracks(listOf(p), 99L, listOf(6L)))
    }

    @Test
    fun `移除曲目 目标不存在或歌单不存在都为无操作`() {
        val p = Playlist(1L, "我的歌单", listOf(10L, 20L, 30L), 0L)

        assertEquals(
            listOf(10L, 30L),
            PlaylistLogic.removeTrack(listOf(p), 1L, 20L).single().trackIds,
        )
        assertEquals(listOf(p), PlaylistLogic.removeTrack(listOf(p), 1L, 99L))
        assertEquals(listOf(p), PlaylistLogic.removeTrack(listOf(p), 99L, 20L))
        assertEquals(listOf(20L, 30L), PlaylistLogic.removeTrack(listOf(p), 1L, 10L).single().trackIds)
    }

    // ------------------------------------------------------------ 移动边界

    @Test
    fun `移动曲目是先移除再插入的语义`() {
        val p = Playlist(1L, "我的歌单", listOf(1L, 2L, 3L, 4L), 0L)

        assertEquals(listOf(2L, 3L, 1L, 4L), moved(p, 0, 2))
        assertEquals(listOf(4L, 1L, 2L, 3L), moved(p, 3, 0))
        assertEquals(listOf(1L, 3L, 2L, 4L), moved(p, 1, 2))
        assertEquals(listOf(2L, 1L, 3L, 4L), moved(p, 0, 1))
        assertEquals(listOf(1L, 2L, 4L, 3L), moved(p, 3, 2))
    }

    @Test
    fun `移动曲目下标越界或相等时安全无操作`() {
        val p = Playlist(1L, "我的歌单", listOf(1L, 2L, 3L, 4L), 0L)

        assertEquals(p.trackIds, moved(p, 0, 0))
        assertEquals(p.trackIds, moved(p, 2, 2))
        assertEquals(p.trackIds, moved(p, -1, 2))
        assertEquals(p.trackIds, moved(p, 0, -1))
        assertEquals(p.trackIds, moved(p, 0, 4))
        assertEquals(p.trackIds, moved(p, 4, 0))
        assertEquals(p.trackIds, moved(p, 99, 0))
        assertEquals(p.trackIds, moved(p, Int.MIN_VALUE, Int.MAX_VALUE))
        // 越界时不产生新对象
        assertEquals(p, PlaylistLogic.moveTrack(listOf(p), p.id, 0, 9).single())
    }

    @Test
    fun `空歌单与单曲歌单移动无操作`() {
        val empty = Playlist(1L, "空", emptyList(), 0L)
        val single = Playlist(2L, "单曲", listOf(7L), 0L)

        assertEquals(emptyList<Long>(), moved(empty, 0, 0))
        assertEquals(emptyList<Long>(), moved(empty, 0, 1))
        assertEquals(listOf(7L), moved(single, 0, 0))
        assertEquals(listOf(7L), moved(single, 0, 1))
    }

    @Test
    fun `移动不存在的歌单不改动数据`() {
        val list = listOf(playlist(1, "一", listOf(1L, 2L)), playlist(2, "二", listOf(3L, 4L)))

        val result = PlaylistLogic.moveTrack(list, 99L, 0, 1)

        assertTrue(result == list)
        assertEquals(list[0], result[0])
        assertEquals(list[1], result[1])
    }

    @Test
    fun `移动只影响目标歌单`() {
        val list = listOf(
            playlist(1, "一", listOf(1L, 2L, 3L)),
            playlist(2, "二", listOf(4L, 5L, 6L)),
        )

        val result = PlaylistLogic.moveTrack(list, 2L, 0, 2)

        assertEquals(listOf(1L, 2L, 3L), result[0].trackIds)
        assertEquals(listOf(5L, 6L, 4L), result[1].trackIds)
    }

    @Test
    fun `删除后重新创建不复用被删 ID 由仓库计数器保证 纯逻辑按最大 ID 递增`() {
        val before = listOf(playlist(1), playlist(2), playlist(3))
        val afterDelete = PlaylistLogic.delete(before, 3L)

        // 纯逻辑的 nextId 只看现存最大 ID，所以这里会得到 3；仓库层另有持久化计数器避免复用。
        assertEquals(3L, PlaylistLogic.nextId(afterDelete))
        assertEquals(4L, PlaylistLogic.nextId(before))
    }

    @Test
    fun `单曲歌单的移除与添加边界`() {
        val p = Playlist(9L, "边界", listOf(1L), 0L)

        assertEquals(emptyList<Long>(), PlaylistLogic.removeTrack(listOf(p), 9L, 1L).single().trackIds)
        assertEquals(
            listOf(1L, 2L),
            PlaylistLogic.addTracks(listOf(p), 9L, listOf(2L)).single().trackIds,
        )
        assertFalse(PlaylistLogic.removeTrack(emptyList(), 9L, 1L).isNotEmpty())
    }
}
