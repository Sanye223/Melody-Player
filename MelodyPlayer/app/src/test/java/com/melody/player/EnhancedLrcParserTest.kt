package com.melody.player

import com.melody.player.data.LyricRepository
import com.melody.player.data.lyrics.EnhancedLrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 增强型 LRC（<mm:ss.xxx> 逐字标签）解析测试。 */
class EnhancedLrcParserTest {

    @Test
    fun `行级时间与逐字标签一起解析出绝对词时间`() {
        val text = "[00:10.00]<00:10.00>爱<00:10.20>你"
        val lyrics = requireNotNull(EnhancedLrcParser.parse(text))
        assertTrue(lyrics.hasWordTiming)
        val line = lyrics.lines.single()
        assertEquals(10_000L, line.timeMs)
        assertEquals("爱你", line.text)
        assertEquals(listOf(10_000L, 10_200L), line.words.map { it.startMs })
        assertEquals(10_200L, line.words[0].endMs)
        assertEquals(10_201L, line.words[1].endMs)
    }

    @Test
    fun `尾部结束标签决定最后一个词的结束时间`() {
        val text = "[00:10.00]<00:10.00>爱<00:10.20>你<00:10.50>"
        val line = requireNotNull(EnhancedLrcParser.parse(text)).lines.single()
        assertEquals(10_500L, line.words.last().endMs)
        assertEquals(10_500L, line.endMs)
    }

    @Test
    fun `没有行级标签时用逐字标签起点做行时间 末词终点取下一行起点`() {
        val text = """
            <00:00.245>周<00:00.382>杰<00:00.473>伦 <00:00.608>-<00:00.745>三<00:00.881>年<00:01.018>二<00:01.155>班
            <00:06.512>训<00:06.695>导<00:06.832>处<00:07.015>报<00:07.243>告
        """.trimIndent()
        val lyrics = requireNotNull(EnhancedLrcParser.parse(text))
        assertEquals(2, lyrics.lines.size)
        assertEquals(245L, lyrics.lines[0].timeMs)
        assertEquals("周杰伦 -三年二班", lyrics.lines[0].text)
        assertEquals(1_155L, lyrics.lines[0].words.last().startMs)
        assertEquals(6_512L, lyrics.lines[0].words.last().endMs)
        assertEquals(6_512L, lyrics.lines[1].timeMs)
        assertEquals("训导处报告", lyrics.lines[1].text)
    }

    @Test
    fun `offset 同时作用于行时间与逐字时间`() {
        val text = """
            [offset:-500]
            [00:10.00]重复的副歌
            [00:20.00]<00:20.00>逐<00:20.20>字
        """.trimIndent()
        val lyrics = requireNotNull(EnhancedLrcParser.parse(text))
        assertEquals(2, lyrics.lines.size)
        assertEquals(9_500L, lyrics.lines[0].timeMs)
        assertFalse(lyrics.lines[0].hasWordTiming)
        assertEquals(19_500L, lyrics.lines[1].timeMs)
        assertEquals(19_700L, lyrics.lines[1].words[1].startMs)
        assertTrue(lyrics.lines[1].hasWordTiming)
    }

    @Test
    fun `parseAny 优先增强逐字 而 parseLrc 保持旧行级行为`() {
        val text = "[00:10.00]<00:10.00>爱<00:10.20>你"
        val any = requireNotNull(LyricRepository.parseAny(text))
        assertTrue(any.hasWordTiming)
        assertEquals(2, any.lines.single().words.size)

        val legacy = requireNotNull(LyricRepository.parseLrc(text))
        assertEquals(1, legacy.lines.size)
        assertEquals("爱你", legacy.lines.single().text)
        assertFalse(legacy.hasWordTiming)
    }

    @Test
    fun `普通 LRC 与非法文本不会被误判为增强 LRC`() {
        assertFalse(EnhancedLrcParser.canParse("[00:01.00]普通歌词"))
        assertFalse(EnhancedLrcParser.canParse(""))
        assertEquals(null, EnhancedLrcParser.parse("[00:01.00]普通歌词"))
        assertNotNull(EnhancedLrcParser.canParse("<00:01.00>a"))
    }
}
