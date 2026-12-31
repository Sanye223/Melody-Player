package com.melody.player

import com.melody.player.data.lyrics.YrcParser
import com.melody.player.data.model.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网易云 YRC 解析器纯逻辑测试（离线；真实样本来自接口实测抓取，放在 test/resources/lyrics 下）。
 */
class YrcParserTest {

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/lyrics/$name")) { "缺少夹具 $name" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun parseOrFail(text: String): Lyrics = requireNotNull(YrcParser.parse(text))

    /** 全量不变量：排序、逐字非空、line.text 与 words 拼接严格一致、时间合理。 */
    private fun assertAllLinesConsistent(lyrics: Lyrics) {
        assertTrue("synced 必须为 true", lyrics.synced)
        assertTrue("至少一行必须带逐字时间", lyrics.hasWordTiming)
        val lines = lyrics.lines
        assertTrue("必须可解析出至少一行", lines.isNotEmpty())
        assertEquals("必须按行开始时间升序", lines.sortedBy { it.timeMs }, lines)
        for (line in lines) {
            assertTrue("行开始时间不能为负: ${line.timeMs}", line.timeMs >= 0L)
            assertTrue("行结束时间必须大于行开始: ${line.timeMs} -> ${line.endMs}", line.endMs > line.timeMs)
            assertTrue("每一行都必须带逐字时间: ${line.timeMs}", line.words.isNotEmpty())
            assertEquals(
                "line.text 必须等于所有词文本拼接",
                line.words.joinToString("") { it.text },
                line.text,
            )
            assertEquals("line.text 不应带首尾空白", line.text, line.text.trim())
            assertTrue("line.text 不应为空白", line.text.isNotBlank())
            assertTrue(
                "行结束时间不能早于任何词的结束时间",
                line.endMs >= line.words.maxOf { it.endMs },
            )
            assertTrue(
                "首词不应带前导空白",
                line.words.first().text == line.words.first().text.trimStart(),
            )
            assertTrue(
                "尾词不应带后置空白",
                line.words.last().text == line.words.last().text.trimEnd(),
            )
            for (word in line.words) {
                assertTrue("词文本不应为空白: [${word.text}]", word.text.isNotBlank())
                assertTrue("词开始时间不能为负: ${word.startMs}", word.startMs >= 0L)
                assertTrue("词结束时间不能小于开始: ${word.startMs} -> ${word.endMs}", word.endMs >= word.startMs)
            }
        }
    }

    // ------------------------------------------------------------ 基础解析

    @Test
    fun `多行逐字歌词与绝对毫秒时间`() {
        val lyrics = parseOrFail(
            """
            [1000,2000](1000,500,0)你(1500,500,0)好(2000,500,0)吗
            [4000,1500](4000,750,0)再(4750,750,0)见
            """.trimIndent(),
        )
        assertTrue(lyrics.synced)
        assertTrue(lyrics.hasWordTiming)
        assertEquals(2, lyrics.lines.size)

        val first = lyrics.lines[0]
        assertEquals(1000L, first.timeMs)
        // 行时长 2000 → 行结束 3000；最后一个词结束 2500，取较大值 3000。
        assertEquals(3000L, first.endMs)
        assertEquals("你好吗", first.text)
        assertEquals(listOf("你", "好", "吗"), first.words.map { it.text })
        assertEquals(listOf(1000L, 1500L, 2000L), first.words.map { it.startMs })
        assertEquals(listOf(1500L, 2000L, 2500L), first.words.map { it.endMs })

        val second = lyrics.lines[1]
        assertEquals(4000L, second.timeMs)
        assertEquals(5500L, second.endMs)
        assertEquals("再见", second.text)
        assertEquals(listOf(4000L, 4750L), second.words.map { it.startMs })
        assertEquals(listOf(4750L, 5500L), second.words.map { it.endMs })
    }

    @Test
    fun `英文词间空格保留且首尾空白被整体裁剪`() {
        val line = parseOrFail(
            "[6250,6450](6250,630,0)Loving (6880,330,0)him (7210,150,0)is (7360,480,0)like",
        ).lines.single()
        assertEquals("Loving him is like", line.text)
        assertEquals(listOf("Loving ", "him ", "is ", "like"), line.words.map { it.text })
        // 界面按词在 line.text 里定位字符区间，二者必须严格一致。
        assertEquals(line.words.joinToString("") { it.text }, line.text)
        assertEquals(6250L, line.timeMs)
        // max(6250 + 6450, 7840) = 12700
        assertEquals(12700L, line.endMs)
        assertEquals(listOf(6250L, 6880L, 7210L, 7360L), line.words.map { it.startMs })
        assertEquals(listOf(6880L, 7210L, 7360L, 7840L), line.words.map { it.endMs })
    }

    @Test
    fun `文本开头与结尾的空白被裁剪`() {
        val line = parseOrFail("[0,1000](0,500,0) 作词 : 周杰伦 ").lines.single()
        assertEquals("作词 : 周杰伦", line.text)
        assertEquals(1, line.words.size)
        assertEquals("作词 : 周杰伦", line.words[0].text)
        assertEquals(0L, line.words[0].startMs)
        assertEquals(500L, line.words[0].endMs)
        assertEquals(1000L, line.endMs)
    }

    @Test
    fun `行时间标签后直接跟词标签或隔空白都能解析`() {
        val lyrics = parseOrFail(
            """
            [0,1000](0,500,0)直(500,500,0)接
            [1000,1000] (1000,500,0)空(1500,500,0)白
            """.trimIndent(),
        )
        assertEquals(listOf("直接", "空白"), lyrics.lines.map { it.text })
        assertEquals(listOf("直", "接"), lyrics.lines[0].words.map { it.text })
        assertEquals(listOf("空", "白"), lyrics.lines[1].words.map { it.text })
        assertEquals(1000L, lyrics.lines[1].words[0].startMs)
        assertEquals(2000L, lyrics.lines[1].endMs)
    }

    @Test
    fun `文本里的普通括号按词文本保留而不是词标签`() {
        // 实测稻香里的制作信息行：文本含半角括号 (北京)。
        val line = parseOrFail("[7000,1000](7000,1000,0) 弦乐录音师 : 卢楠(北京)").lines.single()
        assertEquals("弦乐录音师 : 卢楠(北京)", line.text)
        assertEquals(1, line.words.size)
        assertEquals("弦乐录音师 : 卢楠(北京)", line.words[0].text)
        assertEquals(7000L, line.words[0].startMs)
        assertEquals(8000L, line.words[0].endMs)
        assertEquals(8000L, line.endMs)

        // 全角括号本身作为独立的词出现。
        val bracketed = parseOrFail("[0,1000](0,300,0)（(300,300,0)我(600,400,0)）").lines.single()
        assertEquals(listOf("（", "我", "）"), bracketed.words.map { it.text })
        assertEquals("（我）", bracketed.text)
        assertEquals(listOf(0L, 300L, 600L), bracketed.words.map { it.startMs })
        assertEquals(listOf(300L, 600L, 1000L), bracketed.words.map { it.endMs })
    }

    @Test
    fun `零时长与异常词时长按规则容错`() {
        // 实测 Red 里标点 ", " 就是 0ms 的词。
        val line = parseOrFail("[0,1000](0,400,0)Oh(400,0,0), (400,600,0)red").lines.single()
        assertEquals("Oh, red", line.text)
        assertEquals(listOf(400L, 400L), line.words[1].let { listOf(it.startMs, it.endMs) })
        assertEquals(", ", line.words[1].text)
        assertEquals("red", line.words[2].text)
        assertEquals(1000L, line.words[2].endMs)

        // 负的词时长：endMs = max(ws, ws + wd) = ws。
        val negative = parseOrFail("[0,1000](100, -50, 0)怪").lines.single()
        assertEquals(100L, negative.words.single().startMs)
        assertEquals(100L, negative.words.single().endMs)
        assertEquals("怪", negative.text)
        assertEquals(1000L, negative.endMs)

        // 行时长比最后一个词还短时，行结束时间取最后一个词的结束时间。
        val shortLine = parseOrFail("[1000,100](1000,500,0)长").lines.single()
        assertEquals(1000L, shortLine.timeMs)
        assertEquals(1500L, shortLine.endMs)
    }

    @Test
    fun `纯空音节被跳过且空白归到前一个词以保留英文空格`() {
        val line = parseOrFail("[0,1000](0,400,0)Loving(400,200,0) (600,400,0)you").lines.single()
        assertEquals(listOf("Loving ", "you"), line.words.map { it.text })
        assertEquals(listOf(0L, 600L), line.words.map { it.startMs })
        assertEquals(listOf(400L, 1000L), line.words.map { it.endMs })
        assertEquals("Loving you", line.text)

        // 行首与行尾的纯空音节：行首空白被裁掉，行尾空白不产生词。
        val edges = parseOrFail("[0,1000](0,300,0)  (300,400,0)你(700,300,0)  ").lines.single()
        assertEquals(listOf("你"), edges.words.map { it.text })
        assertEquals(listOf(300L), edges.words.map { it.startMs })
        assertEquals("你", edges.text)
    }

    // ------------------------------------------------------------ 忽略与容错

    @Test
    fun `元数据行与无逐字的行被忽略`() {
        val lyrics = parseOrFail(
            """
            [ti:稻香]
            [ar:周杰伦]
            [al:魔杰座]
            [offset:0]
            [by:someone]
            [00:01.00]这是普通 LRC 行
            [0,1000]行级时间没有逐字词
            [0,1000]
            [0,0](0,0,0) 作词 : 方文山
            [2000,1000](2000,500,0)逐(2500,500,0)字
            [3000,1000](3000,1000,0)
            # 注释行
            [4000,-100](4000,100,0)负行时长
            [5000,1000](5000,100,0)   
            """.trimIndent(),
        )
        assertEquals(1, lyrics.lines.size)
        val line = lyrics.lines.single()
        assertEquals(2000L, line.timeMs)
        assertEquals(3000L, line.endMs)
        assertEquals("逐字", line.text)
        assertEquals(listOf("逐", "字"), line.words.map { it.text })
        assertTrue(lyrics.hasWordTiming)
    }

    @Test
    fun `纯行级歌词与空文本返回 null`() {
        assertNull(YrcParser.parse(null))
        assertNull(YrcParser.parse(""))
        assertNull(YrcParser.parse("   \n\n  \n"))
        assertNull(YrcParser.parse("[00:01.00]第一行\n[00:02.00]第二行"))
        assertNull(YrcParser.parse("[0,1000]没有逐字词的一行\n[1000,1000]还是一行"))
        assertNull(YrcParser.parse("[0,1000](0,1000,0)"))
        assertNull(YrcParser.parse("[0,1000](0,1000,0)   "))
        assertNull(YrcParser.parse("[0,0](0,0,0)零时长行"))
        assertNull(YrcParser.parse("[1000,-500](1000,500,0)负行时长"))
        assertNull(YrcParser.parse("[ti:歌名]\n[ar:歌手]\n[offset:0]"))
        assertNull(YrcParser.parse("就是一段纯文本，没有任何时间标签"))
        assertNull(YrcParser.parse("[0,1000](abc,def,0)非法词标签"))
        assertNull(YrcParser.parse("[0,1000]前(()()(abc)缀 [1,2,3]"))
    }

    @Test
    fun `canParse 与 parse 结论一致`() {
        assertFalse(YrcParser.canParse(null))
        assertFalse(YrcParser.canParse(""))
        assertFalse(YrcParser.canParse("[00:01.00]行级歌词"))
        assertFalse(YrcParser.canParse("[0,1000]行级歌词"))
        assertFalse(YrcParser.canParse("[0,0](0,0,0)零时长"))
        assertTrue(YrcParser.canParse("[0,1000](0,500,0)词"))
        assertTrue(YrcParser.canParse("[0,1000](0,500,0)词(500,500,0)啊"))
        assertTrue(YrcParser.canParse(fixture("yrc_19292800.txt")))
    }

    @Test
    fun `行按开始时间排序且同时间保持原顺序`() {
        val lyrics = parseOrFail(
            """
            [5000,1000](5000,1000,0)后
            [1000,1000](1000,1000,0)前
            [3000,500](3000,500,0)中
            [3000,800](3000,800,0)中二
            """.trimIndent(),
        )
        assertEquals(listOf(1000L, 3000L, 3000L, 5000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("前", "中", "中二", "后"), lyrics.lines.map { it.text })
        assertEquals(3000L, lyrics.indexAt(3000L).let { lyrics.lines[it].timeMs })
    }

    @Test
    fun `CRLF 换行与 BOM 不影响解析`() {
        val text = "\uFEFF[0,1000](0,500,0)你(500,500,0)好\r\n[1000,1000](1000,1000,0)啊\r\n"
        val lyrics = parseOrFail(text)
        assertEquals(listOf("你好", "啊"), lyrics.lines.map { it.text })
        assertEquals(2, lyrics.lines.size)
        assertAllLinesConsistent(lyrics)
    }

    // ------------------------------------------------------------ 真实接口样本

    @Test
    fun `真实样本 Red 行数词数与逐字时间`() {
        val raw = fixture("yrc_19292800.txt")
        val lyrics = parseOrFail(raw)
        assertAllLinesConsistent(lyrics)
        assertEquals(39, lyrics.lines.size)
        assertEquals(309, lyrics.lines.sumOf { it.words.size })

        // 首行：作词信息行 [0,1000](0,1000,0) 作词 : Taylor Swift，词文本前导空格被裁剪。
        val firstLine = lyrics.lines.first()
        assertEquals(0L, firstLine.timeMs)
        assertEquals(1000L, firstLine.endMs)
        assertEquals("作词 : Taylor Swift", firstLine.text)
        assertEquals("作词 : Taylor Swift", firstLine.words.single().text)
        assertEquals(0L, firstLine.words.single().startMs)
        assertEquals(1000L, firstLine.words.single().endMs)

        // 正片第一句：13 个英文词，首词带词间空格，末词 street 在 12700ms 结束。
        val line = lyrics.lines.first { it.timeMs == 6250L }
        assertEquals(12700L, line.endMs)
        assertEquals("Loving him is like driving a new Maserati down a dead end street", line.text)
        assertEquals(13, line.words.size)
        assertEquals("Loving ", line.words.first().text)
        assertEquals(6250L, line.words.first().startMs)
        assertEquals(6880L, line.words.first().endMs)
        assertEquals("Maserati ", line.words[7].text)
        assertEquals("street", line.words.last().text)
        assertEquals(11350L, line.words.last().startMs)
        assertEquals(12700L, line.words.last().endMs)

        // 第二句：标点 ", " 是 0ms 的词，endMs 夹取为 startMs；行结束时间取 15310 + 5970 = 21280。
        val second = lyrics.lines.first { it.timeMs == 15310L }
        assertEquals(21280L, second.endMs)
        assertEquals("Faster than the wind, passionate as sin, ending so suddenly", second.text)
        assertEquals(12, second.words.size)
        val comma = second.words.first { it.text == ", " && it.startMs == 16930L }
        assertEquals(16930L, comma.endMs)

        // 最后一句能解析到最后一行。
        assertEquals(206350L, lyrics.lines.last().timeMs)
        assertEquals("His love was like driving a new Maserati down a dead end street", lyrics.lines.last().text)
    }

    @Test
    fun `真实样本 稻香 文本内括号与中文逐字`() {
        val lyrics = parseOrFail(fixture("yrc_185811.txt"))
        assertAllLinesConsistent(lyrics)
        assertEquals(59, lyrics.lines.size)
        assertEquals(450, lyrics.lines.sumOf { it.words.size })

        // "弦乐录音师 : 卢楠(北京)"：半角括号是文本而非词标签，整行只有一个词。
        val info = lyrics.lines.first { it.timeMs == 7000L }
        assertEquals("弦乐录音师 : 卢楠(北京)", info.text)
        assertEquals(listOf("弦乐录音师 : 卢楠(北京)"), info.words.map { it.text })
        assertEquals(7000L, info.words.single().startMs)
        assertEquals(8000L, info.words.single().endMs)
        assertEquals(8000L, info.endMs)

        // 正文中文逐字：12 个单字词，行结束 = 21590 + 4280 = 25870。
        val lyricLine = lyrics.lines.first { it.timeMs == 21590L }
        assertEquals("素胚勾勒出青花笔锋浓转淡", lyricLine.text)
        assertEquals(12, lyricLine.words.size)
        assertEquals(listOf("素", "胚", "勾", "勒", "出", "青", "花", "笔", "锋", "浓", "转", "淡"), lyricLine.words.map { it.text })
        assertEquals(21590L, lyricLine.words.first().startMs)
        assertEquals(25320L, lyricLine.words.last().startMs)
        assertEquals(25870L, lyricLine.words.last().endMs)
        assertEquals(25870L, lyricLine.endMs)
    }

    @Test
    fun `真实样本 零时长信息行被过滤且首行从 1ms 开始`() {
        val lyrics = parseOrFail(fixture("yrc_1901371647.txt"))
        assertAllLinesConsistent(lyrics)
        assertEquals(57, lyrics.lines.size)
        assertEquals(558, lyrics.lines.sumOf { it.words.size })
        // 原始文本开头有多行 [0,0](0,0,0) 作词/作曲/编曲等信息，全部过滤。
        assertTrue(lyrics.lines.none { it.timeMs == 0L })
        assertTrue(lyrics.lines.all { it.endMs > it.timeMs })

        val first = lyrics.lines.first()
        assertEquals(1L, first.timeMs)
        assertEquals(4891L, first.endMs) // max(1 + 4890, 4890)
        assertEquals("词版权管理方：北京梦织音传媒有限公司", first.text)
        assertEquals(18, first.words.size)
        assertEquals("词", first.words.first().text)
        assertEquals(1L, first.words.first().startMs)
        assertEquals(271L, first.words.first().endMs)
        assertEquals("司", first.words.last().text)
        assertEquals(4600L, first.words.last().startMs)
        assertEquals(4890L, first.words.last().endMs)

        // 全角括号出现在词文本里（曲版权行）也原样保留。
        val second = lyrics.lines.first { it.timeMs == 4890L }
        assertEquals("曲版权管理方：索尼音乐版权代理（北京）有限公司", second.text)
    }
}
