package com.melody.player

import com.melody.player.data.LyricRepository
import com.melody.player.data.lyrics.TtmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AMLL TTML 解析器纯逻辑测试（不需要设备）。 */
class TtmlParserTest {

    private fun tt(head: String = "", body: String): String = """
        <tt xmlns="http://www.w3.org/ns/ttml"
            xmlns:ttm="http://www.w3.org/ns/ttml#metadata"
            xmlns:tts="http://www.w3.org/ns/ttml#styling"
            xmlns:itunes="http://music.apple.com/lyric-ttml-internal"
            xmlns:amll="http://www.example.com/ns/amll"
            itunes:timing="Word">
        <head><metadata>$head</metadata></head>
        <body dur="00:10.000">$body</body>
        </tt>
    """.trimIndent()

    @Test
    fun `时间格式解析`() {
        assertEquals(45_000L, TtmlParser.parseTimeMs("45"))
        assertEquals(12_500L, TtmlParser.parseTimeMs("12.5"))
        assertEquals(120_456L, TtmlParser.parseTimeMs("120.456"))
        assertEquals(90_000L, TtmlParser.parseTimeMs("01:30"))
        assertEquals(165_500L, TtmlParser.parseTimeMs("2:45.500"))
        assertEquals(3_723_000L, TtmlParser.parseTimeMs("01:02:03"))
        assertEquals(64_150L, TtmlParser.parseTimeMs("1:4.150"))
        assertEquals(12_340L, TtmlParser.parseTimeMs("12.34"))
        assertEquals(12_345L, TtmlParser.parseTimeMs("12.3456"))
        assertNull(TtmlParser.parseTimeMs(""))
        assertNull(TtmlParser.parseTimeMs(null))
        assertNull(TtmlParser.parseTimeMs("10.0s"))
        assertNull(TtmlParser.parseTimeMs("1:2:3:4"))
        assertNull(TtmlParser.parseTimeMs("1:xx"))
        assertNull(TtmlParser.parseTimeMs("1:2."))
    }

    @Test
    fun `解析逐字行与音节时间`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <div begin="00:01.000" end="00:03.000">
                      <p begin="00:01.000" end="00:03.000" ttm:agent="v1" itunes:key="L1"><span begin="00:01.000" end="00:01.500">你</span><span begin="00:01.500" end="00:02.000">好</span><span begin="00:02.000" end="00:02.600">吗</span></p>
                    </div>
                    """.trimIndent(),
                ),
            ),
        )
        assertTrue(lyrics.synced)
        assertTrue(lyrics.hasWordTiming)
        val line = lyrics.lines.single()
        assertEquals(1_000L, line.timeMs)
        assertEquals(3_000L, line.endMs)
        assertEquals("你好吗", line.text)
        assertEquals("v1", line.agent)
        assertEquals(listOf("你", "好", "吗"), line.words.map { it.text })
        assertEquals(listOf(1_000L, 1_500L, 2_000L), line.words.map { it.startMs })
        assertEquals(listOf(1_500L, 2_000L, 2_600L), line.words.map { it.endMs })
    }

    @Test
    fun `英文单词之间的空格保留在音节里`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <p begin="24.262" end="29.397" ttm:agent="v1" itunes:key="L6"><span begin="24.262" end="24.496">You</span> <span begin="24.496" end="24.802">telling</span> <span begin="24.802" end="25.101">this</span></p>
                    """.trimIndent(),
                ),
            ),
        )
        val line = lyrics.lines.single()
        assertEquals("You telling this", line.text)
        assertEquals(listOf("You ", "telling ", "this"), line.words.map { it.text })
    }

    @Test
    fun `行内翻译 音译与背景和声`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <p begin="1.000" end="3.000" ttm:agent="v1" itunes:key="L1"><span begin="1.000" end="1.500">雨</span><span begin="1.500" end="2.000">傘</span><span ttm:role="x-bg"><span begin="1.200" end="1.400">(雨</span><span begin="1.400" end="1.600">声)</span></span><span ttm:role="x-translation" xml:lang="en">rain</span><span ttm:role="x-translation" xml:lang="zh-CN">雨声</span><span ttm:role="x-roman">a me</span></p>
                    """.trimIndent(),
                ),
            ),
        )
        val line = lyrics.lines.single()
        assertEquals("雨傘", line.text)
        assertEquals("雨声", line.translation)
        assertEquals("a me", line.roman)
        val bg = line.backgrounds.single()
        assertEquals("(雨声)", bg.text)
        assertEquals(listOf("(雨", "声)"), bg.words.map { it.text })
        assertEquals(1_200L, bg.startMs)
        assertEquals(1_600L, bg.endMs)
    }

    @Test
    fun `head 里的 iTunesMetadata 翻译与音译按 key 关联`() {
        val head = """
            <iTunesMetadata xmlns="http://music.apple.com/lyric-ttml-internal">
              <translations>
                <translation type="subtitle" xml:lang="en"><text for="L1">Hello</text></translation>
                <translation type="subtitle" xml:lang="zh-Hans"><text for="L1">你好</text></translation>
              </translations>
              <transliterations>
                <transliteration xml:lang="ja-Latn"><text for="L1"><span begin="1.000" end="1.500">ni </span><span begin="1.500" end="2.000">hao</span></text></transliteration>
              </transliterations>
            </iTunesMetadata>
        """.trimIndent()
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    head = head,
                    body = """
                    <p begin="1.000" end="2.000" ttm:agent="v1" itunes:key="L1"><span begin="1.000" end="1.500">你</span><span begin="1.500" end="2.000">好</span></p>
                    <p begin="3.000" end="4.000" ttm:agent="v1" itunes:key="L2"><span begin="3.000" end="4.000">再见</span></p>
                    """.trimIndent(),
                ),
            ),
        )
        val first = lyrics.lines[0]
        assertEquals("你好", first.translation)
        assertEquals("ni hao", first.roman)
        val second = lyrics.lines[1]
        assertNull(second.translation)
        assertNull(second.roman)
    }

    @Test
    fun `没有逐字 span 时退化为行级歌词`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <p begin="1.000" end="4.000" ttm:agent="v1" itunes:key="L1">
                        一行纯文本歌词
                    </p>
                    """.trimIndent(),
                ),
            ),
        )
        assertTrue(lyrics.synced)
        assertFalse(lyrics.hasWordTiming)
        val line = lyrics.lines.single()
        assertEquals(1_000L, line.timeMs)
        assertEquals(4_000L, line.endMs)
        assertEquals("一行纯文本歌词", line.text)
        assertTrue(line.words.isEmpty())
    }

    @Test
    fun `ruby 注音取 base 文本并用注音音节时间`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <p begin="1.000" end="3.000" ttm:agent="v1" itunes:key="L1"><span begin="1.000" end="1.200">夢</span><span tts:ruby="container"><span tts:ruby="base">所</span><span tts:ruby="textContainer"><span tts:ruby="text" begin="1.200" end="1.300">しょ</span><span tts:ruby="text" begin="1.300" end="1.500">う</span></span></span><span begin="1.500" end="2.000">だ</span></p>
                    """.trimIndent(),
                ),
            ),
        )
        val line = lyrics.lines.single()
        assertEquals("夢所だ", line.text)
        assertEquals(listOf("夢", "所", "だ"), line.words.map { it.text })
        assertEquals(1_200L, line.words[1].startMs)
        assertEquals(1_500L, line.words[1].endMs)
    }

    @Test
    fun `XML 实体解码且按开始时间排序`() {
        val lyrics = requireNotNull(
            TtmlParser.parse(
                tt(
                    body = """
                    <p begin="3.000" end="4.000" ttm:agent="v1" itunes:key="L2"><span begin="3.000" end="4.000">B</span></p>
                    <p begin="1.000" end="2.000" ttm:agent="v1" itunes:key="L1"><span begin="1.000" end="2.000">A &amp; B</span></p>
                    """.trimIndent(),
                ),
            ),
        )
        assertEquals(2, lyrics.lines.size)
        assertEquals("A & B", lyrics.lines[0].text)
        assertEquals("B", lyrics.lines[1].text)
    }

    @Test
    fun `真实文件片段 周杰伦晴天`() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xmlns:itunes="http://music.apple.com/lyric-ttml-internal" xmlns:amll="http://www.example.com/ns/amll"><head><metadata xmlns=""><ttm:agent type="person" xml:id="v1"/><amll:meta key="ncmMusicId" value="186016"/></metadata></head><body dur="04:29.000"><div xmlns="" begin="00:29.231" end="04:29.000"><p begin="00:29.231" end="00:32.723" ttm:agent="v1" itunes:key="L1"><span begin="00:29.231" end="00:29.692">故</span><span begin="00:29.692" end="00:30.057">事</span><span begin="00:30.057" end="00:30.472">的</span><span begin="00:30.472" end="00:31.329">小</span><span begin="00:31.329" end="00:31.799">黄</span><span begin="00:31.799" end="00:32.723">花</span></p></div></body></tt>
        """.trimIndent()
        val lyrics = requireNotNull(TtmlParser.parse(raw))
        val line = lyrics.lines.single()
        assertEquals("故事的小黄花", line.text)
        assertEquals(29_231L, line.timeMs)
        assertEquals(32_723L, line.endMs)
        assertEquals(6, line.words.size)
        assertEquals(29_231L, line.words.first().startMs)
        assertEquals(29_692L, line.words.first().endMs)
    }

    @Test
    fun `parseAny 自动识别 TTML 与 LRC`() {
        val ttml = tt(body = """<p begin="1.000" end="2.000" ttm:agent="v1" itunes:key="L1"><span begin="1.000" end="2.000">嗨</span></p>""")
        val parsedTtml = requireNotNull(LyricRepository.parseAny(ttml))
        assertTrue(parsedTtml.hasWordTiming)
        assertEquals("嗨", parsedTtml.lines.single().text)

        val parsedLrc = requireNotNull(LyricRepository.parseAny("[00:01.00]普通LRC"))
        assertFalse(parsedLrc.hasWordTiming)
        assertEquals("普通LRC", parsedLrc.lines.single().text)
    }

    @Test
    fun `非法与不支持的输入返回 null`() {
        assertFalse(TtmlParser.canParse(null))
        assertFalse(TtmlParser.canParse(""))
        assertFalse(TtmlParser.canParse("[00:01.00]LRC 文本"))
        assertNull(TtmlParser.parse(""))
        assertNull(TtmlParser.parse(null))
        assertNull(TtmlParser.parse("[00:01.00]LRC 文本"))
        assertNull(TtmlParser.parse("<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><p begin=\"1\">"))
        assertNull(TtmlParser.parse("<tt xmlns=\"http://www.w3.org/ns/ttml\"><head/></tt>"))
        assertNotNull(TtmlParser.parse(tt(body = """<p begin="1" end="2">文字</p>""")))
    }

    @Test
    fun `DOCTYPE 与 ENTITY 被拒绝`() {
        val doctype = """
            <?xml version="1.0"?>
            <!DOCTYPE tt [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <tt xmlns="http://www.w3.org/ns/ttml"><body><p begin="1" end="2">&xxe;</p></body></tt>
        """.trimIndent()
        assertNull(TtmlParser.parse(doctype))
    }
}
