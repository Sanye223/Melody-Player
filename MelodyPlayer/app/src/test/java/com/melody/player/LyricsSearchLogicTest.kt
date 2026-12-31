package com.melody.player

import com.melody.player.data.lyrics.LyricsCandidate
import com.melody.player.data.lyrics.LyricsSearchLogic
import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsResult
import com.melody.player.data.model.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsSearchLogicTest {

    private fun candidate(
        id: String,
        provider: String = "QQ音乐",
        title: String,
        artist: String,
        durationSec: Int,
        hasSync: Boolean,
        album: String? = null,
        hasWordTiming: Boolean = false,
    ) = LyricsCandidate(
        id = id,
        provider = provider,
        title = title,
        artist = artist,
        album = album,
        durationSec = durationSec,
        hasSync = hasSync,
        text = "[00:01.00]测试歌词",
        hasWordTiming = hasWordTiming,
    )

    @Test
    fun `排序优先带时间轴且时长接近的候选`() {
        val list = listOf(
            candidate("1", title = "稻香", artist = "周杰伦", durationSec = 223, hasSync = false),
            candidate("2", title = "稻香", artist = "周杰伦", durationSec = 100, hasSync = true),
            candidate("3", title = "稻香", artist = "周杰伦", durationSec = 223, hasSync = true),
            candidate("4", provider = "LRCLIB", title = "稻香", artist = "周杰伦", durationSec = 223, hasSync = true),
        )

        val ranked = LyricsSearchLogic.rank(list, "稻香", "周杰伦", 223)

        assertEquals("3", ranked.first().id)
        assertEquals(listOf("3", "4", "2", "1"), ranked.map { it.id })
    }

    @Test
    fun `标题艺术家更匹配的候选优先`() {
        val list = listOf(
            candidate("cover", title = "稻香 (翻唱)", artist = "别人", durationSec = 223, hasSync = true),
            candidate("original", title = "稻香", artist = "周杰伦", durationSec = 223, hasSync = true),
        )
        val ranked = LyricsSearchLogic.rank(list, "稻香", "周杰伦", 223)
        assertEquals("original", ranked.first().id)
    }

    @Test
    fun `手动选择的歌词来源文案正确`() {
        val lyrics = Lyrics(listOf(LyricLine(0, "a")), synced = true)
        assertEquals(
            "手动选择的歌词",
            LyricsResult(lyrics, LyricsSource.MANUAL_SELECTED).sourceLabel,
        )
    }

    @Test
    fun `逐字候选永远排在行级候选前面`() {
        val list = listOf(
            candidate("line", title = "稻香", artist = "周杰伦", durationSec = 223, hasSync = true),
            candidate(
                "word",
                provider = "网易云 YRC",
                title = "稻香",
                artist = "周杰伦",
                durationSec = 200,
                hasSync = true,
                hasWordTiming = true,
            ),
        )
        val ranked = LyricsSearchLogic.rank(list, "稻香", "周杰伦", 223)
        assertEquals("word", ranked.first().id)
    }

    @Test
    fun `逐字候选先按来源优先级再按时长 AMLL 无时长也排在最前`() {
        val list = listOf(
            candidate(
                "krc",
                provider = "酷狗 KRC",
                title = "稻香",
                artist = "周杰伦",
                durationSec = 223,
                hasSync = true,
                hasWordTiming = true,
            ),
            candidate(
                "qqqrc",
                provider = "QQ QRC",
                title = "稻香",
                artist = "周杰伦",
                durationSec = 223,
                hasSync = true,
                hasWordTiming = true,
            ),
            candidate(
                "amll",
                provider = "AMLL 逐字歌词",
                title = "稻香",
                artist = "周杰伦",
                durationSec = 0,
                hasSync = true,
                hasWordTiming = true,
            ),
        )
        val ranked = LyricsSearchLogic.rank(list, "稻香", "周杰伦", 223)
        assertEquals(listOf("amll", "qqqrc", "krc"), ranked.map { it.id })
    }
}
