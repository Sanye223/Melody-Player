package com.melody.player

import com.melody.player.data.lyrics.AmllMatcher
import com.melody.player.data.lyrics.NcmSearchSong
import com.melody.player.data.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AMLL 逐字歌词的“本地曲目 → 网易云候选”严格匹配逻辑测试。 */
class AmllMatcherTest {

    private fun query(
        title: String = "晴天",
        artist: String = "周杰伦",
        album: String? = "叶惠美",
        durationMs: Long = 269_747L,
    ) = LyricsQuery(
        id = 1L,
        path = null,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
    )

    private fun song(
        id: Long = 186016L,
        name: String = "晴天",
        artists: List<String> = listOf("周杰伦"),
        album: String = "叶惠美",
        durationMs: Long = 269_000L,
    ) = NcmSearchSong(id, name, artists, album, durationMs)

    @Test
    fun `归一化去掉标点空格并统一大小写`() {
        assertEquals("说好不哭with五月天阿信", AmllMatcher.normalize("说好不哭 (with 五月天阿信)"))
        assertEquals("abc123", AmllMatcher.normalize("  ＡＢＣ 123! "))
        assertEquals("", AmllMatcher.normalize("·・、。"))
        // 全角 / 半角、大小写归一后相等
        assertEquals(AmllMatcher.normalize("Red"), AmllMatcher.normalize("ＲＥＤ"))
    }

    @Test
    fun `拆分歌手 feat与合唱连接符`() {
        assertEquals(listOf("周杰伦", "五月天阿信"), AmllMatcher.splitArtists("周杰伦/五月天阿信"))
        assertEquals(listOf("蔡依林", "周杰伦"), AmllMatcher.splitArtists("蔡依林、周杰伦"))
        assertEquals(listOf("A", "B"), AmllMatcher.splitArtists("A feat. B"))
        assertEquals(listOf("A", "B"), AmllMatcher.splitArtists("A & B"))
        // with 前面没有空格（是左括号），不算 feat/with 分隔，保持原样
        assertEquals(listOf("说好不哭 (with 五月天阿信)"), AmllMatcher.splitArtists("说好不哭 (with 五月天阿信)"))
        assertTrue(AmllMatcher.splitArtists("   ").isEmpty())
    }

    @Test
    fun `生成搜索词 清理括号并去重`() {
        val queries = AmllMatcher.buildQueries("说好不哭 (with 五月天阿信)", "周杰伦")
        assertEquals("说好不哭 (with 五月天阿信) 周杰伦", queries[0])
        assertEquals("说好不哭 (with 五月天阿信) (周杰伦)", queries[1])
        assertTrue(queries.contains("说好不哭 周杰伦"))
        assertTrue(queries.size <= 4)
        assertEquals(queries.size, queries.distinct().size)
    }

    @Test
    fun `解析网易云搜索响应包含别名`() {
        val json = """
            {"code":200,"result":{"songs":[
              {"id":186016,"name":"晴天","artists":[{"name":"周杰伦","alias":[],"alia":["Jay Chou"],"transNames":["周杰倫"]}],"album":{"name":"叶惠美"},"duration":269000},
              {"id":0,"name":"无效"},
              {"id":2,"name":"","duration":1000}
            ]}}
        """.trimIndent()
        val songs = AmllMatcher.parseSearchResponse(json)
        assertEquals(1, songs.size)
        val s = songs.single()
        assertEquals(186016L, s.id)
        assertEquals("晴天", s.name)
        assertEquals(listOf("周杰伦", "Jay Chou", "周杰倫"), s.artists)
        assertEquals("叶惠美", s.album)
        assertEquals(269_000L, s.durationMs)
        assertTrue(AmllMatcher.parseSearchResponse("not json").isEmpty())
        assertTrue(AmllMatcher.parseSearchResponse("""{"code":-460,"msg":"cheating"}""").isEmpty())
        assertTrue(AmllMatcher.parseSearchResponse("""{"code":200,"result":{}}""").isEmpty())
    }

    @Test
    fun `严格命中 歌名艺人时长专辑都吻合`() {
        val match = AmllMatcher.score(query(), song())
        assertNotNull(match)
        assertEquals(165, match!!.score)
        assertEquals(15, match.albumScore)
        assertEquals(186016L, match.song.id)
    }

    @Test
    fun `歌手不匹配或时长超差被淘汰`() {
        assertNull(AmllMatcher.score(query(), song(artists = listOf("林俊杰"))))
        // 本地 200s → 允许差 min(3000, 4000) = 3000ms
        val local = query(durationMs = 200_000L)
        assertNull(AmllMatcher.score(local, song(durationMs = 203_001L)))
        assertNotNull(AmllMatcher.score(local, song(durationMs = 203_000L)))
        // 本地 100s → 允许差 2000ms
        val shortLocal = query(durationMs = 100_000L)
        assertNull(AmllMatcher.score(shortLocal, song(durationMs = 102_001L)))
        assertNotNull(AmllMatcher.score(shortLocal, song(durationMs = 102_000L)))
        // 任一方时长未知直接淘汰
        assertNull(AmllMatcher.score(query(durationMs = 0L), song()))
        assertNull(AmllMatcher.score(query(), song(durationMs = 0L)))
    }

    @Test
    fun `版本标记必须一致 但 cover 不参与比较`() {
        // 本地是 Live，候选是录音室版 → 淘汰
        assertNull(AmllMatcher.score(query(title = "夜曲 (Live)"), song(name = "夜曲")))
        // 本地与候选都是 Live → 通过
        assertNotNull(AmllMatcher.score(query(title = "夜曲 (Live)"), song(name = "夜曲 (Live)")))
        // 本地 Instrumental，候选不是 → 淘汰
        assertNull(AmllMatcher.score(query(title = "晴天 (伴奏)"), song(name = "晴天")))
        // cover 不参与比较，靠艺人与时长区分
        val cover = query(title = "再见深海 (cover: 唐汉霄)", artist = "泠鸢yousa", durationMs = 199_325L)
        assertNotNull(AmllMatcher.score(cover, song(name = "再见深海", artists = listOf("泠鸢yousa"), durationMs = 199_000L)))
        assertEquals(setOf("live"), AmllMatcher.editions("晴天（Live）"))
        assertEquals(setOf("cover"), AmllMatcher.editions("晴天 (cover 某人)"))
    }

    @Test
    fun `包含关系 别名与专辑加分`() {
        // Live 版本标记不一致会被淘汰
        assertNull(
            AmllMatcher.score(
                query(title = "晴天", artist = "周杰伦", album = "叶惠美", durationMs = 269_000L),
                song(name = "晴天 (Live)", artists = listOf("周杰伦", "Jay Chou"), album = "叶惠美 2003", durationMs = 269_000L),
            ),
        )
        // 候选歌名包含本地歌名 → 45 分；歌手命中（含别名列表）→ 50 分；专辑包含 → 8 分
        val scored = AmllMatcher.score(
            query(title = "晴天", artist = "周杰伦", album = "叶惠美", durationMs = 269_000L),
            song(name = "晴天 电影版", artists = listOf("周杰伦", "Jay Chou"), album = "叶惠美 2003"),
        )
        assertNotNull(scored)
        assertEquals(45, scored!!.titleScore)
        assertEquals(50, scored.artistScore)
        assertEquals(8, scored.albumScore)
    }

    @Test
    fun `同分歧义丢弃 领先四分以上才采纳`() {
        val a = song(id = 1L, name = "夜曲", durationMs = 226_828L)
        val b = song(id = 2L, name = "夜曲", durationMs = 227_000L)
        assertNull(AmllMatcher.match(query(title = "夜曲", artist = "周杰伦", album = "十一月的萧邦", durationMs = 226_828L), listOf(a, b)))
        // 一个专辑完全匹配 +15，另一个不匹配 → 领先 15 分，采纳
        val c = song(id = 3L, name = "夜曲", album = "十一月的萧邦", durationMs = 226_828L)
        val match = AmllMatcher.match(
            query(title = "夜曲", artist = "周杰伦", album = "十一月的萧邦", durationMs = 226_828L),
            listOf(a, c),
        )
        assertEquals(3L, match?.song?.id)
        assertNull(AmllMatcher.match(query(), emptyList()))
    }

    @Test
    fun `歌手标签写成歌名时 歌名精确 时长二个百分点内 可自动采用原版`() {
        // 本地标签把「倒带 - 蔡依林」写成了「倒带 - 倒带」，时长 262.4s vs 原版 266.147s（差 1.43%）
        val local = query(title = "倒带", artist = "倒带", album = "", durationMs = 262_400L)
        val original = song(
            id = 4874397L,
            name = "倒带",
            artists = listOf("蔡依林"),
            album = "城堡",
            durationMs = 264_413L,
        )
        val other = song(
            id = 4876202L,
            name = "倒带",
            artists = listOf("蔡依林"),
            album = "求婚事务所 电视原声带",
            durationMs = 266_147L,
        )
        val match = AmllMatcher.match(local, listOf(original, other))
        assertNotNull(match)
        assertEquals(4874397L, match!!.song.id)
    }

    @Test
    fun `宽松匹配拒绝 Live 版本 时长超百分之二 与不同歌手的翻唱`() {
        val liveLocal = query(title = "倒带", artist = "倒带", durationMs = 262_400L)
        val live = song(id = 5L, name = "倒带 (Live)", artists = listOf("蔡依林"), durationMs = 262_400L)
        assertNull(AmllMatcher.match(liveLocal, listOf(live)))

        val far = song(id = 6L, name = "倒带", artists = listOf("蔡依林"), durationMs = 300_000L)
        assertNull(AmllMatcher.match(liveLocal, listOf(far)))

        // 歌手字段有效（陈一发儿）但候选只有别人的翻唱 → 宽松匹配也拒绝
        val validArtist = query(title = "童话镇", artist = "陈一发儿", durationMs = 257_914L)
        val covers = listOf(
            song(id = 7L, name = "童话镇", artists = listOf("小野来了"), durationMs = 260_000L),
            song(id = 8L, name = "童话镇", artists = listOf("许娜"), durationMs = 259_000L),
        )
        assertNull(AmllMatcher.match(validArtist, covers))
    }

    @Test
    fun `宽松匹配有不同主歌手的多个候选时放弃`() {
        val local = query(title = "倒带", artist = "倒带", durationMs = 262_400L)
        val a = song(id = 9L, name = "倒带", artists = listOf("蔡依林"), durationMs = 262_000L)
        val b = song(id = 10L, name = "倒带", artists = listOf("别人"), durationMs = 262_000L)
        assertNull(AmllMatcher.match(local, listOf(a, b)))
    }
}
