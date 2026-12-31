package com.melody.player

import com.melody.player.data.lyrics.AmllMatcher
import com.melody.player.data.lyrics.KugouKrcClient
import com.melody.player.data.lyrics.KugouKrcClient.KrcCandidate
import com.melody.player.data.lyrics.KugouKrcClient.KugouSong
import com.melody.player.data.lyrics.KugouKrcClient.parseFirstCandidate
import com.melody.player.data.lyrics.KugouKrcClient.parseKrcDownload
import com.melody.player.data.lyrics.KugouKrcClient.parseSearchSongs
import com.melody.player.data.lyrics.WordLyricClient
import com.melody.player.data.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 酷狗 KRC 客户端的纯解析与匹配逻辑（离线，不发起网络请求）。
 * JSON 结构取自真实接口返回（`刀马旦 李玟` 的搜索 / krcs 搜索 / 下载结果）。
 */
class KugouKrcClientTest {

    /** 真实 `song_search_v2` 返回的精简版（保留用到的字段，值来自真实抓包）。 */
    private val searchJson = """
        {"status":1,"error_code":0,"data":{"lists":[
          {"FileName":"CoCo李玟、周杰伦 - 刀马旦","SongName":"刀马旦","SingerName":"CoCo李玟、周杰伦",
           "AlbumName":"爱舞炫 盛装舞曲精选","Duration":192,"FileHash":"FA861E2D6243DC0A379E060075785544",
           "HQFileHash":"HQ-FA86"},
          {"FileName":"G.E.M.邓紫棋、CoCo李玟 - 刀马旦 (Live)","SongName":"刀马旦 (Live)",
           "SingerName":"G.E.M.邓紫棋、CoCo李玟","AlbumName":"中国梦之声·我们的歌第二季 第4期",
           "Duration":252,"FileHash":"20AB437594309981C027580785BA7154"},
          {"FileName":"CoCo李玟 - 刀马旦 (2012江苏卫视春节晚会)","SongName":"刀马旦 (2012江苏卫视春节晚会)",
           "SingerName":"CoCo李玟","AlbumName":"","Duration":111,"FileHash":"24B49AFA95D64F5DBB698160EAF6C8B7"}
        ]}}
    """.trimIndent()

    /** 真实 `krcs.kugou.com/search` 返回的精简版。 */
    private val krcSearchJson = """
        {"status":200,"info":"OK","errcode":200,"errmsg":"OK","keyword":"","candidates":[
          {"id":"","accesskey":"ONLY-KEY","singer":"CoCo李玟、周杰伦","song":"刀马旦","duration":192771,"contenttype":0},
          {"id":"248247281","accesskey":"67D8D0C7E9D9A1895161654AA01F70D1",
           "singer":"CoCo李玟、周杰伦","song":"刀马旦","duration":192771,"krctype":1,"contenttype":0},
          {"id":"199454608","accesskey":"9F01C76C82861558844C6AF58F69753F",
           "singer":"CoCo李玟、周杰伦","song":"刀马旦","duration":192771,"contenttype":0}
        ]}
    """.trimIndent()

    /** 真实 `lyrics.kugou.com/download` 返回的精简版（contenttype=0 才是加密 KRC）。 */
    private val downloadJson = """{"status":200,"info":"OK","error_code":0,"contenttype":0,"fmt":"krc","charset":"utf8","content":"a3JjMTjbrC4VQWqCROuWBzGT5UXgDciDPYgPAYT/9wZg=="}"""

    @Test
    fun `解析真实结构的搜索结果`() {
        val songs = parseSearchSongs(searchJson)
        assertEquals(3, songs.size)

        val first = songs[0]
        assertEquals(1L, first.searchId)
        assertEquals("刀马旦", first.name)
        assertEquals("CoCo李玟、周杰伦", first.singers)
        assertEquals("爱舞炫 盛装舞曲精选", first.album)
        assertEquals(192, first.durationSec)
        assertEquals("FA861E2D6243DC0A379E060075785544", first.fileHash)

        assertEquals(2L, songs[1].searchId)
        assertEquals("刀马旦 (Live)", songs[1].name)
        assertEquals(252, songs[1].durationSec)
        assertEquals(3L, songs[2].searchId)
        assertEquals(111, songs[2].durationSec)
    }

    @Test
    fun `搜索歌曲转成匹配结构`() {
        val song = parseSearchSongs(searchJson)[0]
        val ncm = song.toNcmSong()
        assertEquals(1L, ncm.id)
        assertEquals("刀马旦", ncm.name)
        assertEquals(listOf("CoCo李玟", "周杰伦"), ncm.artists)
        assertEquals("爱舞炫 盛装舞曲精选", ncm.album)
        assertEquals(192000L, ncm.durationMs)
    }

    @Test
    fun `SongName 与 SingerName 缺失时从 FileName 拆分并回退 HQFileHash`() {
        val json = """{"status":1,"data":{"lists":[
            {"FileName":"周杰伦 - 稻香","SongName":"","SingerName":"","AlbumName":"魔杰座",
             "Duration":"223","FileHash":"","HQFileHash":"HQHASH","Filename":"周杰伦 - 稻香"}
        ]}}"""
        val songs = parseSearchSongs(json)
        assertEquals(1, songs.size)
        val song = songs.single()
        assertEquals("稻香", song.name)
        assertEquals("周杰伦", song.singers)
        assertEquals(223, song.durationSec)
        assertEquals("HQHASH", song.fileHash)
        assertEquals("魔杰座", song.album)
    }

    @Test
    fun `搜索结果异常时返回空列表`() {
        assertTrue("status != 1", parseSearchSongs("""{"status":0,"data":{"lists":[{"FileName":"a - b","FileHash":"H","Duration":100}]}}""").isEmpty())
        assertTrue("非 JSON", parseSearchSongs("<html>").isEmpty())
        assertTrue("无 data", parseSearchSongs("""{"status":1}""").isEmpty())
        assertTrue("缺 hash 被跳过", parseSearchSongs("""{"status":1,"data":{"lists":[{"FileName":"a - b","Duration":100}]}}""").isEmpty())
        assertTrue("缺时长被跳过", parseSearchSongs("""{"status":1,"data":{"lists":[{"FileName":"a - b","Duration":0,"FileHash":"H"}]}}""").isEmpty())
        assertTrue("缺歌名被跳过", parseSearchSongs("""{"status":1,"data":{"lists":[{"FileName":"","SongName":"","Duration":100,"FileHash":"H"}]}}""").isEmpty())
        // 过滤掉不合法的条目后，searchId 仍然连续。
        val mixed = parseSearchSongs(
            """{"status":1,"data":{"lists":[
                {"FileName":"x - 无效","Duration":100},
                {"FileName":"a - 有效","SongName":"有效","SingerName":"a","Duration":100,"FileHash":"H1"}
            ]}}""",
        )
        assertEquals(1, mixed.size)
        assertEquals(1L, mixed.single().searchId)
    }

    @Test
    fun `真实搜索结果能用 AmllMatcher 匹配到刀马旦`() {
        val songs = parseSearchSongs(searchJson)
        val query = LyricsQuery(
            id = 7L,
            path = null,
            title = "刀马旦",
            artist = "李玟",
            album = "爱舞炫 盛装舞曲精选",
            durationMs = 192_000L,
        )
        val match = AmllMatcher.match(query, songs.map { it.toNcmSong() })
        assertNotNull("应匹配到第一首刀马旦", match)
        requireNotNull(match)
        assertEquals(1L, match.song.id)
        assertEquals("刀马旦", match.song.name)
        assertEquals("CoCo李玟、周杰伦", songs.first { it.searchId == match.song.id }.singers)

        // 时长对不上时不做匹配（宁缺毋滥）。
        assertNull(AmllMatcher.match(query.copy(durationMs = 999_000L), songs.map { it.toNcmSong() }))
        // 歌名对不上时不做匹配。
        assertNull(AmllMatcher.match(query.copy(title = "想你的365天"), songs.map { it.toNcmSong() }))
    }

    @Test
    fun `krcs 候选取第一个 id 与 accesskey 都非空且去空白`() {
        val candidate = parseFirstCandidate(
            """{"status":200,"candidates":[
                {"id":"","accesskey":"ONLY-KEY"},
                {"id":"  ","accesskey":"ALSO-BLANK"},
                {"id":" 248247281 ","accesskey":" 67D8D0C7E9D9A1895161654AA01F70D1 "},
                {"id":"199454608","accesskey":"OTHER"}
            ]}""",
        )
        assertNotNull(candidate)
        requireNotNull(candidate)
        assertEquals("248247281", candidate.id)
        assertEquals("67D8D0C7E9D9A1895161654AA01F70D1", candidate.accessKey)

        assertNull("status 非 200", parseFirstCandidate("""{"status":404,"candidates":[{"id":"1","accesskey":"k"}]}"""))
        assertNull("空候选", parseFirstCandidate("""{"status":200,"candidates":[]}"""))
        assertNull("没有 candidates", parseFirstCandidate("""{"status":200}"""))
        assertNull("非 JSON", parseFirstCandidate("oops"))
    }

    @Test
    fun `只有 contenttype 0 才当作加密 KRC 返回`() {
        assertEquals("a3JjMTjbrC4VQWqCROuWBzGT5UXgDciDPYgPAYT/9wZg==", parseKrcDownload(downloadJson))
        assertEquals(
            "QUJD",
            parseKrcDownload("""{"status":200,"contenttype":"0","fmt":"krc","content":"QUJD"}"""),
        )
        assertNull("明文 LRC 没有逐字", parseKrcDownload("""{"status":200,"contenttype":1,"fmt":"lrc","content":"W3RpOl0="}"""))
        assertNull("纯文本没有逐字", parseKrcDownload("""{"status":200,"contenttype":2,"fmt":"txt","content":"aGVsbG8="}"""))
        assertNull("缺 content", parseKrcDownload("""{"status":200,"contenttype":0,"fmt":"krc"}"""))
        assertNull("空白 content", parseKrcDownload("""{"status":200,"contenttype":0,"fmt":"krc","content":"   "}"""))
        assertNull("status 非 200", parseKrcDownload("""{"status":500,"contenttype":0,"content":"QUJD"}"""))
        assertNull("非 JSON", parseKrcDownload("not-json"))
    }

    @Test
    fun `请求 URL 符合酷狗接口约定`() {
        val searchUrl = KugouKrcClient.buildSearchUrl("刀马旦 李玟")
        assertTrue(searchUrl.startsWith("https://songsearch.kugou.com/song_search_v2?"))
        assertTrue("中文与空格应被 URL 编码", searchUrl.contains("keyword=%E5%88%80%E9%A9%AC%E6%97%A6%20%E6%9D%8E%E7%8E%9F"))
        assertTrue(searchUrl.contains("page=1"))
        assertTrue(searchUrl.contains("pagesize=10"))
        assertTrue(searchUrl.contains("platform=WebFilter"))
        assertTrue(searchUrl.contains("filter=2"))
        assertTrue(searchUrl.contains("iscorrection=1"))
        assertTrue(searchUrl.contains("privilege_filter=0"))

        val song = KugouSong(
            searchId = 1L,
            name = "刀马旦",
            singers = "CoCo李玟、周杰伦",
            album = "",
            durationSec = 192,
            fileHash = "FA861E2D6243DC0A379E060075785544",
        )
        val krcSearchUrl = KugouKrcClient.buildKrcSearchUrl(song)
        assertTrue(krcSearchUrl.startsWith("https://krcs.kugou.com/search?"))
        assertTrue(krcSearchUrl.contains("man=yes"))
        assertTrue(krcSearchUrl.contains("client=mobi"))
        assertTrue(krcSearchUrl.contains("duration=192"))
        assertTrue(krcSearchUrl.contains("hash=FA861E2D6243DC0A379E060075785544"))
        assertTrue(krcSearchUrl.contains("ver=1"))

        val downloadUrl = KugouKrcClient.buildDownloadUrl(
            KrcCandidate(id = "248247281", accessKey = "67D8D0C7E9D9A1895161654AA01F70D1"),
        )
        assertTrue(downloadUrl.startsWith("https://lyrics.kugou.com/download?"))
        assertTrue(downloadUrl.contains("client=pc"))
        assertTrue(downloadUrl.contains("id=248247281"))
        assertTrue(downloadUrl.contains("accesskey=67D8D0C7E9D9A1895161654AA01F70D1"))
        assertTrue(downloadUrl.contains("fmt=krc"))
        assertTrue(downloadUrl.contains("charset=utf8"))
    }

    @Test
    fun `客户端实现统一接口与标签`() {
        val client: WordLyricClient = KugouKrcClient
        assertEquals("酷狗 KRC", KugouKrcClient.LABEL)
        assertNotNull(client)
    }
}
