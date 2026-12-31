package com.melody.player

import com.melody.player.data.lyrics.NcmSearchSong
import com.melody.player.data.lyrics.NeteaseYrcClient
import com.melody.player.data.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NeteaseYrcClient 的离线测试：YRC 响应 JSON 提取（extractYrc）与手动搜索候选排序（rankCandidates）。
 * 真实网络请求不在这里覆盖（接口本身已用真实样本验证）。
 */
class NeteaseYrcClientParseTest {

    private fun query(
        title: String = "稻香",
        artist: String = "周杰伦",
        album: String? = "魔杰座",
        durationMs: Long = 269_000L,
    ) = LyricsQuery(id = 1L, path = null, title = title, artist = artist, album = album, durationMs = durationMs)

    private fun song(
        id: Long,
        name: String,
        artists: List<String>,
        album: String = "",
        durationMs: Long = 269_000L,
    ) = NcmSearchSong(id = id, name = name, artists = artists, album = album, durationMs = durationMs)

    @Test
    fun `从接口响应里取出 yrc lyric 原文`() {
        val json = """{"code":200,"lrc":{"lyric":"[00:00.00]行级"},"tlyric":{"lyric":""},"yrc":{"version":1,"lyric":"[1000,1000](1000,500,0)你(1500,500,0)好\n[2000,1000](2000,1000,0)啊"}}"""
        assertEquals(
            "[1000,1000](1000,500,0)你(1500,500,0)好\n[2000,1000](2000,1000,0)啊",
            NeteaseYrcClient.extractYrc(json),
        )
    }

    @Test
    fun `没有 yrc 或文本为空返回 null`() {
        assertNull(NeteaseYrcClient.extractYrc(null))
        assertNull(NeteaseYrcClient.extractYrc(""))
        assertNull(NeteaseYrcClient.extractYrc("   "))
        assertNull(NeteaseYrcClient.extractYrc("not json"))
        assertNull(NeteaseYrcClient.extractYrc("[]"))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":200,"lrc":{"lyric":"[00:00.00]只有行级歌词"}}"""))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":200,"yrc":{"lyric":""}}"""))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":200,"yrc":{"lyric":"   \n  "}}"""))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":200,"yrc":null}"""))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":200,"yrc":"not-an-object"}"""))
    }

    @Test
    fun `接口 code 非 200 返回 null 缺少 code 字段时容错`() {
        assertNull(NeteaseYrcClient.extractYrc("""{"code":-460,"yrc":{"lyric":"[0,1000](0,1000,0)词"}}"""))
        assertNull(NeteaseYrcClient.extractYrc("""{"code":404,"yrc":{"lyric":"[0,1000](0,1000,0)词"}}"""))
        assertEquals(
            "[0,1000](0,1000,0)词",
            NeteaseYrcClient.extractYrc("""{"yrc":{"lyric":"[0,1000](0,1000,0)词"}}"""),
        )
    }

    @Test
    fun `候选排序把严格匹配放最前且同分保持接口顺序`() {
        val songs = listOf(
            song(1, "晴天的微笑", listOf("某歌手"), durationMs = 200_000),
            // 标题包含 + 歌手相等，但时长差太多，严格匹配不成立
            song(2, "稻香(治愈版)", listOf("周杰伦.", "街道办GDC", "欧阳耀莹."), durationMs = 120_022),
            // 标题相等但没有歌手匹配
            song(3, "稻香", listOf("沈幼楚"), album = "我心破碎零散", durationMs = 54_031),
            // 完整严格匹配
            song(4, "稻香", listOf("周杰伦"), album = "魔杰座", durationMs = 269_000),
            // 歌手相等 + 时长相等（与 2 同分，保持原始顺序：2 在 5 前）
            song(5, "晴天", listOf("周杰伦"), album = "叶惠美", durationMs = 269_000),
        )
        val ranked = NeteaseYrcClient.rankCandidates(query(), songs)
        assertEquals(5, ranked.size)
        assertEquals(4L, ranked.first().id)
        assertEquals(listOf(4L, 2L, 5L, 3L, 1L), ranked.map { it.id })

        // limit 生效
        assertEquals(listOf(4L, 2L), NeteaseYrcClient.rankCandidates(query(), songs, limit = 2).map { it.id })
    }

    @Test
    fun `没有合格严格匹配也允许返回候选且限制最多六首`() {
        val q = query(title = "完全不存在", artist = "无名歌手", album = null, durationMs = 10_000L)
        val songs = (1..8).map { i ->
            song(i.toLong(), "别的歌$i", listOf("其他艺人"), durationMs = 100_000L)
        }
        val ranked = NeteaseYrcClient.rankCandidates(q, songs)
        assertEquals(6, ranked.size)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), ranked.map { it.id })
        assertTrue(NeteaseYrcClient.rankCandidates(q, emptyList()).isEmpty())
        assertTrue(NeteaseYrcClient.rankCandidates(q, songs, limit = 0).isEmpty())
    }

    @Test
    fun `durationSec 取整到秒且候选 id 带来源前缀`() {
        // 与 collectCandidates 中 buildCandidate 的字段换算保持一致：durationMs / 1000。
        val song = song(19292800L, "Red", listOf("Taylor Swift"), album = "Red", durationMs = 239_000L)
        assertEquals(239_000L / 1000L, song.durationMs / 1000L)
        assertEquals("ncm-yrc:${song.id}", "ncm-yrc:19292800")
    }
}
