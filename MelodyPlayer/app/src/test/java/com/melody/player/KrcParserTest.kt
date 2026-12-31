package com.melody.player

import com.melody.player.data.lyrics.KrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KRC 逐字歌词解析（离线；真实样本来自酷狗 `刀马旦 - CoCo李玟、周杰伦`）。
 */
class KrcParserTest {

    private fun readResource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("lyrics/$name")) { "缺少测试夹具 lyrics/$name" }
            .use { it.readBytes().toString(Charsets.UTF_8) }

    private val sampleDecoded: String by lazy { readResource("krc_sample_decoded.txt") }
    private val sampleBase64: String by lazy { readResource("krc_sample_base64.txt").trim() }

    @Test
    fun `真实样本解析出 60 行 525 个逐字词`() {
        val lyrics = KrcParser.parse(sampleDecoded)
        assertNotNull("真实样本应能解析", lyrics)
        requireNotNull(lyrics)
        assertTrue("synced 应为 true", lyrics.synced)
        assertTrue("应有逐字时间", lyrics.hasWordTiming)
        assertEquals("真实样本有 60 行逐字歌词", 60, lyrics.lines.size)
        assertEquals("真实样本共 525 个音节", 525, lyrics.lines.sumOf { it.words.size })

        val first = lyrics.lines.first()
        assertEquals(0L, first.timeMs)
        assertEquals(10729L, first.endMs)
        assertEquals("刀马旦 - CoCo李玟 (CoCo Lee)/周杰伦 (Jay Chou)", first.text)
        assertEquals(38, first.words.size)
        assertEquals("刀", first.words[0].text)
        assertEquals(0L, first.words[0].startMs)
        assertEquals(282L, first.words[0].endMs)
        assertEquals("马", first.words[1].text)
        assertEquals(282L, first.words[1].startMs)
        assertEquals(564L, first.words[1].endMs)
        // 词间空格作为独立音节保留，行文本里也保留。
        assertEquals(" ", first.words[3].text)
        assertEquals(847L, first.words[3].startMs)
        assertEquals(1129L, first.words[3].endMs)
        assertEquals("-", first.words[4].text)
        assertEquals(1129L, first.words[4].startMs)
        assertEquals(1411L, first.words[4].endMs)
        assertTrue("英文部分应按字符切分", first.words.any { it.text == "C" } && first.words.any { it.text == "o" })

        val second = lyrics.lines[1]
        assertEquals(10729L, second.timeMs)
        assertEquals(12141L, second.endMs)
        assertEquals("词：方文山", second.text)
        assertEquals(5, second.words.size)
        assertEquals("词", second.words[0].text)
        assertEquals(10729L, second.words[0].startMs)
        assertEquals(11011L, second.words[0].endMs)
        assertEquals("：", second.words[1].text)
        assertEquals(11011L, second.words[1].startMs)
        assertEquals(11294L, second.words[1].endMs)

        val last = lyrics.lines.last()
        assertEquals(185972L, last.timeMs)
        assertEquals(189552L, last.endMs)
        assertEquals("接着唱一段虞姬和霸王", last.text)
        assertEquals(189182L, last.words.last().startMs)
        assertEquals(189552L, last.words.last().endMs)

        // 零时长音节保留原始数据，不做任何补齐。
        val spacedLine = lyrics.lines.first { it.timeMs == 151082L }
        val zeroDuration = spacedLine.words.first { it.startMs == 151082L + 1330L }
        assertEquals(" ", zeroDuration.text)
        assertEquals(zeroDuration.startMs, zeroDuration.endMs)
    }

    @Test
    fun `元数据行被忽略且不会被当成歌词行`() {
        val lyrics = requireNotNull(KrcParser.parse(sampleDecoded))
        assertEquals(60, lyrics.lines.size)
        assertTrue(lyrics.lines.none { it.text.startsWith("[") })
        assertEquals(1, lyrics.lines.count { it.text == "刀马旦 - CoCo李玟 (CoCo Lee)/周杰伦 (Jay Chou)" })
        assertTrue("行时间应升序", lyrics.lines.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs })
        assertTrue("每行都有逐字词", lyrics.lines.all { it.words.isNotEmpty() })
    }

    @Test
    fun `行内词偏移换算成绝对时间并保留词间空格`() {
        val krc = """
            [id:$00000000]
            [ar:测试歌手]
            [ti:测试歌]
            [offset:0]
            [language:eyJjb250ZW50IjpbXSwidmVyc2lvbiI6MX0=]
            [10000,3000]<0,500,0>Hel<500,500,0>lo<1000,500,0> <1500,1000,0>World
            [20000,1000]<0,200,0> <200,300,0>A
        """.trimIndent()
        val lyrics = requireNotNull(KrcParser.parse(krc))
        assertTrue(lyrics.synced)
        assertEquals(2, lyrics.lines.size)

        val first = lyrics.lines[0]
        assertEquals(10000L, first.timeMs)
        assertEquals(13000L, first.endMs) // max(行开始+行时长=13000, 最后词结束=12500)
        assertEquals("Hello World", first.text)
        assertEquals(listOf("Hel", "lo", " ", "World"), first.words.map { it.text })
        assertEquals(listOf(10000L, 10500L, 11000L, 11500L), first.words.map { it.startMs })
        assertEquals(listOf(10500L, 11000L, 11500L, 12500L), first.words.map { it.endMs })

        val second = lyrics.lines[1]
        assertEquals(20000L, second.timeMs)
        assertEquals(21000L, second.endMs) // 行时长 1000 大于最后词结束 20500
        assertEquals("A", second.text) // 行文本 trim 掉前导空格
        assertEquals(" ", second.words[0].text) // 但词本身保留空格音节
        assertEquals(20200L, second.words[1].startMs)
        assertEquals(20500L, second.words[1].endMs)
    }

    @Test
    fun `行结束时间取行时长与最后词结束的较大值`() {
        // 最后一个词超出 [开始,时长] 范围。
        val beyond = requireNotNull(KrcParser.parse("[0,1000]<0,100,0>A<900,500,0>B")).lines.single()
        assertEquals(1400L, beyond.endMs)
        assertEquals("AB", beyond.text)
        // 行时长更长时用行时长。
        val longer = requireNotNull(KrcParser.parse("[0,5000]<0,100,0>A")).lines.single()
        assertEquals(5000L, longer.endMs)
        // 零时长行与零时长词。
        val zero = requireNotNull(KrcParser.parse("[0,0]<0,0,0>X")).lines.single()
        assertEquals(0L, zero.timeMs)
        assertEquals(0L, zero.endMs)
        assertEquals(0L, zero.words.single().startMs)
        assertEquals(0L, zero.words.single().endMs)
        assertEquals("X", zero.text)
    }

    @Test
    fun `按行时间升序排序`() {
        val krc = "[5000,1000]<0,100,0>后\n[1000,1000]<0,100,0>前\n[3000,1000]<0,100,0>中"
        val lyrics = requireNotNull(KrcParser.parse(krc))
        assertEquals(listOf(1000L, 3000L, 5000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("前", "中", "后"), lyrics.lines.map { it.text })
    }

    @Test
    fun `支持 CRLF 与 BOM 以及 base64 加密串输入`() {
        val crlf = "\uFEFF[ti:歌]\r\n[0,1000]<0,100,0>你<100,200,0>好\r\n"
        val fromPlain = requireNotNull(KrcParser.parse(crlf))
        assertEquals(1, fromPlain.lines.size)
        assertEquals("你好", fromPlain.lines.single().text)
        assertEquals(0L, fromPlain.lines.single().words[0].startMs)
        assertEquals(100L, fromPlain.lines.single().words[1].startMs)
        assertEquals(300L, fromPlain.lines.single().words[1].endMs)

        val fromBase64 = requireNotNull(KrcParser.parse(sampleBase64))
        assertEquals(KrcParser.parse(sampleDecoded), fromBase64)
    }

    @Test
    fun `canParse 识别 KRC 且不误判普通 LRC 与增强 LRC`() {
        assertTrue(KrcParser.canParse(sampleDecoded))
        assertTrue(KrcParser.canParse(sampleBase64))
        assertTrue(KrcParser.canParse("[0,10729]<0,282,0>刀<282,282,0>马"))
        assertTrue(KrcParser.canParse("[00:10.00]<0,0,0>hello"))

        assertFalse("null", KrcParser.canParse(null))
        assertFalse("空串", KrcParser.canParse(""))
        assertFalse("空白", KrcParser.canParse("   "))
        val lrc = "[ti:歌]\n[ar:歌手]\n[00:01.00]第一句\n[00:02.50]第二句"
        assertFalse("普通 LRC", KrcParser.canParse(lrc))
        assertFalse("增强 LRC", KrcParser.canParse("[00:01.00]<00:01.00>hello<00:01.50> world"))
        assertFalse("只有元数据的 KRC", KrcParser.canParse("[id:$00000000]\n[ti:歌]\n[ar:歌手]\n[offset:0]"))
        assertFalse("没有逐字标签的 KRC 行", KrcParser.canParse("[1000,2000]纯文本"))
        assertFalse("随机文本", KrcParser.canParse("just some text"))
    }

    @Test
    fun `普通 LRC 与无逐字内容返回 null`() {
        assertNull("null", KrcParser.parse(null))
        assertNull("空串", KrcParser.parse(""))
        assertNull("空白", KrcParser.parse(" \r\n "))
        assertNull("普通 LRC", KrcParser.parse("[ti:歌]\n[ar:歌手]\n[00:01.00]第一句\n[00:02.50]第二句"))
        assertNull("增强 LRC", KrcParser.parse("[00:01.00]<00:01.00>hello"))
        assertNull("只有元数据", KrcParser.parse("[id:$00000000]\n[ar:歌手]\n[ti:歌]\n[offset:0]\n[language:eyJjb250ZW50IjpbXX0="))
        assertNull("KRC 行但没有音节标签", KrcParser.parse("[1000,2000]只有文本"))
        assertNull("非法音节标签", KrcParser.parse("[1000,2000]<a,b,c>坏"))
        assertNull("非 base64 加密串", KrcParser.parse("not-a-krc"))
    }

    @Test
    fun `无逐字的行被跳过，有逐字的行正常返回`() {
        val krc = """
            [id:$00000000]
            [1000,2000]没有音节标签的行
            [3000,2000]<0,100,0>有
            [5000,2000]<not,digit,0>坏标签
            [7000,1000]<0,500,0>词<500,500,0>尾
        """.trimIndent()
        val lyrics = requireNotNull(KrcParser.parse(krc))
        assertEquals(2, lyrics.lines.size)
        assertEquals(listOf(3000L, 7000L), lyrics.lines.map { it.timeMs })
        assertEquals("有", lyrics.lines[0].text)
        assertEquals("词尾", lyrics.lines[1].text)
        assertEquals(8000L, lyrics.lines[1].endMs)
    }

    @Test
    fun `混合时间格式的逐字行也能解析`() {
        val krc = "[00:10.5]<0,100,0>你<100,900,0>好\n[00:20.25]<0,100,0>再<100,900,0>见"
        assertTrue(KrcParser.canParse(krc))
        val lyrics = requireNotNull(KrcParser.parse(krc))
        assertEquals(2, lyrics.lines.size)
        val first = lyrics.lines[0]
        assertEquals(10500L, first.timeMs)
        assertEquals("你好", first.text)
        assertEquals(10500L, first.words[0].startMs)
        assertEquals(11500L, first.words[1].endMs)
        // 没有行时长时，endMs 取词结束时间。
        assertEquals(11500L, first.endMs)
        assertEquals(20250L, lyrics.lines[1].timeMs)
        assertEquals("再见", lyrics.lines[1].text)
    }
}
