package com.melody.player

import com.melody.player.data.lyrics.QqMusicClient
import com.melody.player.data.lyrics.QqQrcClient
import com.melody.player.data.lyrics.QqSong
import com.melody.player.data.lyrics.QrcParser
import com.melody.player.data.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** QQ QRC 源的纯解析部分（数字 songId 解析、响应 XML 取密文、命中组装、候选排序），全部离线。 */
class QqQrcClientTest {

    private fun fixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("lyrics/$name")) {
            "缺少夹具 $name"
        }
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    // ------------------------------------------------------------------ songId 解析

    /** smartbox 联想搜索：数字 ID 在 `id` 字符串里（真实结构精简版，稻香 = 449205）。 */
    private val suggestJson = """
        {"code":0,"subcode":0,"data":{"song":{"count":3,"itemlist":[
          {"docid":"449205","id":"449205","mid":"003aAYrm3GE0Ac","name":"稻香","singer":"周杰伦"},
          {"docid":"x","mid":"000CTiz73EZBjB","name":"稻香 (Live)","singer":"周杰伦"}
        ]}}}
    """.trimIndent()

    @Test
    fun `联想搜索从 id 字符串解析数字歌曲 ID`() {
        val songs = QqMusicClient.parseSuggest(suggestJson)
        assertEquals(2, songs.size)
        assertEquals(449205L, songs[0].songId)
        assertEquals("003aAYrm3GE0Ac", songs[0].mid)
        assertEquals("稻香", songs[0].name)
        assertEquals("周杰伦", songs[0].singers)
        assertEquals("缺少 id 的条目 songId 应为 0", 0L, songs[1].songId)
    }

    /** 旧版全量搜索：`songid` / `id` 两种字段都出现过。 */
    private val legacySearchJson = """
        {"code":0,"data":{"keyword":"x","song":{"list":[
          {"songmid":"m1","songname":"歌一","songid":"449205","albumname":"专辑一","interval":223,
           "albummid":"a1","singer":[{"name":"周杰伦"}]},
          {"songmid":"m2","songname":"歌二","id":13413,"albumname":"","interval":200,
           "singer":[{"name":"蔡依林"}]},
          {"songmid":"m3","songname":"歌三","albumname":"专辑三","interval":100,
           "albummid":"a3","singer":[{"name":"某人"}]}
        ]}}}
    """.trimIndent()

    @Test
    fun `旧版搜索从 songid 或 id 解析数字歌曲 ID`() {
        val songs = QqMusicClient.parseSearch(legacySearchJson)
        assertEquals(3, songs.size)
        assertEquals(449205L, songs[0].songId)
        assertEquals(13413L, songs[1].songId)
        assertEquals(0L, songs[2].songId)
        // 其余字段解析保持原样
        assertEquals("m1", songs[0].mid)
        assertEquals("专辑一", songs[0].album)
        assertEquals("a1", songs[0].albumMid)
        assertEquals(223, songs[0].intervalSec)
        assertNull(songs[1].album)
        assertEquals("", songs[1].albumMid)
    }

    private val detailJson = """
        {"code":0,"data":[{"id":449205,"mid":"003aAYrm3GE0Ac","name":"稻香","interval":223,
          "album":{"id":36062,"mid":"002Neh8l0uciQZ","name":"魔杰座"},
          "singer":[{"name":"周杰伦"}]}]}
    """.trimIndent()

    @Test
    fun `单曲详情从 id 解析数字歌曲 ID`() {
        val song = requireNotNull(QqMusicClient.parseSongDetail(detailJson))
        assertEquals(449205L, song.songId)
        assertEquals("003aAYrm3GE0Ac", song.mid)
        assertEquals("魔杰座", song.album)
        assertEquals("002Neh8l0uciQZ", song.albumMid)
        assertEquals(223, song.intervalSec)

        val noId = QqMusicClient.parseSongDetail(
            """{"code":0,"data":[{"mid":"m","name":"歌","interval":10,"singer":[]}]}""",
        )
        assertEquals(0L, noId?.songId)
    }

    @Test
    fun `QqSong 新增 songId 放末尾并有默认值`() {
        val oldStyle = QqSong("mid", "歌名", "歌手", null, 200)
        assertEquals(0L, oldStyle.songId)
        assertEquals("", oldStyle.albumMid)
        val withId = QqSong("mid", "歌名", "歌手", "专辑", 200, "albumMid", 13413L)
        assertEquals(13413L, withId.songId)
        assertEquals("albumMid", withId.albumMid)
    }

    // ------------------------------------------------------------------ 响应 XML / 请求体

    @Test
    fun `从响应 XML 提取主歌词 CDATA 密文`() {
        // 真实夹具：刀马旦上半首 = 3680 个 hex 字符
        val fixtureHex = requireNotNull(QqQrcClient.extractContentHex(fixture("qq_qrc_105421735.xml")))
        assertEquals(3680, fixtureHex.length)
        assertTrue(fixtureHex.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' })
        assertEquals(7504, QqQrcClient.extractContentHex(fixture("qq_qrc_13413.xml"))?.length)

        val synthetic = "<lyric><content type=\"file\" mime=\"file\"><![CDATA[AB\nCD]]></content>" +
            "<contentts type=\"file\"><![CDATA[TS]]></contentts>" +
            "<contentroma type=\"file\"><![CDATA[RO]]></contentroma></lyric>"
        assertEquals("去掉 CDATA 内空白，且不误取 contentts / contentroma", "ABCD", QqQrcClient.extractContentHex(synthetic))

        assertNull(QqQrcClient.extractContentHex("<lyric><content type=\"file\"><![CDATA[]]></content></lyric>"))
        assertNull(QqQrcClient.extractContentHex("<lyric><contentts><![CDATA[TS]]></contentts></lyric>"))
        assertNull(QqQrcClient.extractContentHex("<lyric><content type=\"file\"></content></lyric>"))
        assertNull(QqQrcClient.extractContentHex("<lyric></lyric>"))
        assertNull(QqQrcClient.extractContentHex(null))
        assertNull(QqQrcClient.extractContentHex(""))
    }

    @Test
    fun `QRC 请求体符合接口约定`() {
        assertEquals(
            "version=15&miniversion=100&lrctype=4&musicid=13413",
            QqQrcClient.buildRequestBody(13413L),
        )
        assertEquals(
            "version=15&miniversion=100&lrctype=4&musicid=105421735",
            QqQrcClient.buildRequestBody(105421735L),
        )
    }

    // ------------------------------------------------------------------ buildHit 完整链路

    @Test
    fun `真实夹具走完 解密 提取 解析 的完整链路`() {
        val song = QqSong(mid = "105421735", name = "刀马旦", singers = "李玟", album = null, intervalSec = 0)
        val hit = requireNotNull(QqQrcClient.buildHit(song, fixture("qq_qrc_105421735.xml")))

        assertEquals("QQ QRC", QqQrcClient.LABEL)
        assertEquals("QQ QRC", hit.provider)
        assertEquals("刀马旦 - 李玟", hit.matched)
        assertTrue(hit.lyrics.hasWordTiming)
        assertEquals(23, hit.lyrics.lines.size)
        val first = hit.lyrics.lines.first()
        assertEquals(0L, first.timeMs)
        assertEquals(4420L, first.endMs)
        assertEquals("刀马旦 (前半 Live) - CoCo李玟 (CoCo Lee)", first.text)

        // rawText 必须是明文 QRC，能被再次解析，且结果与 hit.lyrics 一致
        assertFalse("rawText 不能是加密 hex", hit.rawText.matches(Regex("[0-9A-Fa-f\\s]+")))
        assertFalse("rawText 不能是 XML", hit.rawText.contains("<QrcInfos"))
        assertTrue(hit.rawText.startsWith("[ti:刀马旦 (上半首)]"))
        val reparsed = QrcParser.parse(hit.rawText)
        assertNotNull(reparsed)
        assertEquals(hit.lyrics, reparsed)
    }

    @Test
    fun `真实夹具 交换余生 也能组装命中`() {
        val song = QqSong(mid = "277438634", name = "交换余生", singers = "林俊杰", album = "交换余生", intervalSec = 268)
        val hit = requireNotNull(QqQrcClient.buildHit(song, fixture("qq_qrc_277438634.xml")))
        assertEquals("交换余生 - 林俊杰", hit.matched)
        assertEquals(51, hit.lyrics.lines.size)
        assertEquals("交换余生 (No Turning Back) - 林俊杰 (JJ Lin)", hit.lyrics.lines.first().text)
        assertEquals(hit.lyrics, QrcParser.parse(hit.rawText))
    }

    @Test
    fun `坏响应与无逐字返回 null`() {
        val song = QqSong("m", "歌", "手", null, 0)
        assertNull(QqQrcClient.buildHit(song, null))
        assertNull(QqQrcClient.buildHit(song, ""))
        assertNull(QqQrcClient.buildHit(song, "<lyric></lyric>"))
        assertNull(QqQrcClient.buildHit(song, "<lyric><content><![CDATA[]]></content></lyric>"))
        // 合法长度的随机密文：解密后不是 zlib 流
        assertNull(QqQrcClient.buildHit(song, "<lyric><content><![CDATA[0011223344556677]]></content></lyric>"))
        // 不是 8 字节倍数
        assertNull(QqQrcClient.buildHit(song, "<lyric><content><![CDATA[AABBCC]]></content></lyric>"))
    }

    // ------------------------------------------------------------------ 候选排序

    @Test
    fun `候选排序严格匹配优先并按时长接近度兜底`() {
        val query = LyricsQuery(1L, null, "倒带", "蔡依林", null, 265_000L)
        val official = QqSong("m2", "倒带", "蔡依林", null, 265, songId = 100L)
        val knockoff = QqSong("m1", "倒带", "倒带", null, 261, songId = 101L)
        val live = QqSong("m3", "倒带 (Live)", "周杰伦", null, 276, songId = 102L)
        val far = QqSong("m4", "倒带", "蔡依林", null, 340, songId = 103L)

        val ranked = QqQrcClient.rankCandidates(query, listOf(knockoff, live, far, official))
        assertEquals("严格匹配 + 时长最接近的排第一", "m2", ranked.first().mid)
        assertEquals(4, ranked.size)
        assertEquals("只取前 limit 个", 2, QqQrcClient.rankCandidates(query, listOf(knockoff, official), limit = 2).size)

        assertTrue(QqQrcClient.rankCandidates(query, emptyList()).isEmpty())
        assertTrue(QqQrcClient.rankCandidates(query, listOf(official), limit = 0).isEmpty())
    }
}
