package com.melody.player

import com.melody.player.data.QueryText
import com.melody.player.data.lyrics.LrclibClient
import com.melody.player.data.lyrics.LrclibRecord
import com.melody.player.data.lyrics.QqMusicClient
import com.melody.player.data.lyrics.QqSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搜索词清洗 + 带括号标题的匹配回归（不联网）。 */
class QueryTextTest {

    @Test
    fun `标题逐步去掉括号说明`() {
        val variants = QueryText.titleVariants("再见深海 (微亮的瞬间) (cover: 唐汉霄)")

        assertEquals("第一个候选必须是原样，优先按用户标签搜", "再见深海 (微亮的瞬间) (cover: 唐汉霄)", variants.first())
        assertTrue("应能精简出核心歌名，实际 $variants", variants.contains("再见深海"))
    }

    @Test
    fun `全角括号和全角括号错配也能精简`() {
        val variants = QueryText.titleVariants("再见深海（微亮的瞬间）")

        assertEquals(listOf("再见深海（微亮的瞬间）", "再见深海"), variants)
    }

    @Test
    fun `feat 与横线版本说明也能去掉`() {
        assertTrue(QueryText.titleVariants("Light feat. Somebody").contains("Light"))
        assertTrue(QueryText.titleVariants("晴天 - Live").contains("晴天"))
    }

    @Test
    fun `合唱艺术家能拆出第一位`() {
        val variants = QueryText.artistVariants("蔡依林&周杰伦")

        assertEquals("蔡依林&周杰伦", variants.first())
        assertTrue(variants.contains("蔡依林"))
    }

    @Test
    fun `搜索词组合保持原样优先`() {
        val pairs = QueryText.pairs(
            "再见深海 (微亮的瞬间) (cover: 唐汉霄)",
            "泠鸢yousa",
            "再见深海（泠鸢翻唱）",
        )

        assertEquals("再见深海 (微亮的瞬间) (cover: 唐汉霄)" to "泠鸢yousa", pairs.first())
        assertTrue(pairs.contains("再见深海" to "泠鸢yousa"))
        assertEquals("再见深海 泠鸢yousa", QueryText.keyword("再见深海", "泠鸢yousa"))
    }

    @Test
    fun `酷狗式标签标题也能匹配 QQ 候选`() {
        val song = QqSong(
            mid = "004IsMQh3v2YWj",
            name = "再见深海",
            singers = "泠鸢yousa",
            album = "再见深海（泠鸢翻唱）",
            intervalSec = 199,
        )

        val picked = QqMusicClient.pickCandidates(
            songs = listOf(song),
            title = "再见深海 (微亮的瞬间) (cover: 唐汉霄)",
            artist = "泠鸢yousa",
            durationSec = 199,
        )

        assertEquals(1, picked.size)
        assertEquals("004IsMQh3v2YWj", picked.first().mid)
    }

    @Test
    fun `带版本说明的标题也能命中 LRCLIB 同步歌词`() {
        val record = LrclibRecord(
            id = 5172527,
            trackName = "再见深海 -泠鸢翻唱 - 泠鸢yousa",
            artistName = "泠鸢yousa",
            albumName = "呆鸟的歌单",
            durationSec = 199,
            instrumental = false,
            plainLyrics = "我要去世界的尽头",
            syncedLyrics = "[00:00.48] 我要去，世界的尽头，\n[00:03.00] 测试行",
        )

        val best = LrclibClient.pickBest(
            records = listOf(record),
            title = "再见深海 (微亮的瞬间) (cover: 唐汉霄)",
            artist = "泠鸢yousa",
            durationSec = 199,
        )

        assertNotNull("清洗标题后应能选中同步歌词", best)
        assertTrue(best!!.hasSync)
    }
}
