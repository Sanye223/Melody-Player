package com.melody.player

import com.melody.player.data.lyrics.QqQrcClient
import com.melody.player.data.lyrics.QrcCrypto
import com.melody.player.data.lyrics.QrcParser
import com.melody.player.data.model.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** QRC 明文解析：全部离线，覆盖真实夹具（括号词文本 / CRLF / XML 实体）与非法输入。 */
class QrcParserTest {

    private fun fixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("lyrics/$name")) {
            "缺少夹具 $name"
        }
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    /** 取真实夹具 → 解密 → 返回解密后的 XML 文本。 */
    private fun realDecrypted(name: String): String {
        val hex = requireNotNull(QqQrcClient.extractContentHex(fixture(name)))
        return requireNotNull(QrcCrypto.decryptHexToText(hex))
    }

    @Test
    fun `真实夹具 交换余生 解析行与绝对时间词`() {
        val decrypted = realDecrypted("qq_qrc_277438634.xml")
        val content = requireNotNull(QrcParser.extractLyricContent(decrypted))
        assertTrue(content.startsWith("[ti:交换余生]"))
        assertFalse("提取后不应再是 XML", content.contains("<QrcInfos"))

        val lyrics = requireNotNull(QrcParser.parse(content))
        assertTrue(lyrics.synced)
        assertTrue(lyrics.hasWordTiming)
        assertEquals(51, lyrics.lines.size)
        // 直接传解密后的 XML 也应得到同一结果
        assertEquals(lyrics, QrcParser.parse(decrypted))

        val first = lyrics.lines.first()
        assertEquals(0L, first.timeMs)
        assertEquals(1323L, first.endMs)
        assertEquals("交换余生 (No Turning Back) - 林俊杰 (JJ Lin)", first.text)
        assertEquals(first.text, first.words.joinToString("") { it.text })
        assertEquals(9, first.words.size)
        assertEquals(LyricWord(0L, 147L, "交"), first.words[0])
        assertEquals(LyricWord(147L, 294L, "换"), first.words[1])
        assertEquals(LyricWord(294L, 441L, "余"), first.words[2])
        assertEquals("空格跟在词文本尾部", "生 ", first.words[3].text)
        assertEquals(LyricWord(441L, 588L, "生 "), first.words[3])
        // 词文本里的普通括号不能被当成时间标签
        assertEquals(LyricWord(588L, 735L, "(No Turning Back) - "), first.words[4])
        assertEquals("(JJ Lin)", first.words.last().text)
        assertEquals(1176L, first.words.last().startMs)
        assertEquals(1323L, first.words.last().endMs)

        val second = lyrics.lines[1]
        assertEquals(1323L, second.timeMs)
        assertEquals(1911L, second.endMs)
        assertEquals("词：易家扬", second.text)
        assertEquals(
            listOf(
                LyricWord(1323L, 1470L, "词："),
                LyricWord(1470L, 1617L, "易"),
                LyricWord(1617L, 1764L, "家"),
                LyricWord(1764L, 1911L, "扬"),
            ),
            second.words,
        )

        // 全部行：时间升序、词时间合法、line.text 与词拼接一致
        var previous = Long.MIN_VALUE
        for (line in lyrics.lines) {
            assertTrue(line.timeMs >= previous)
            previous = line.timeMs
            assertTrue(line.words.isNotEmpty())
            assertTrue(line.endMs >= line.timeMs)
            for (word in line.words) {
                assertTrue(word.startMs >= 0L)
                assertTrue(word.endMs >= word.startMs)
                assertTrue(word.text.isNotEmpty())
            }
            assertEquals(line.text, line.words.joinToString("") { it.text })
        }
    }

    @Test
    fun `真实夹具 再见深海 CRLF 行尾也能解析`() {
        val decrypted = realDecrypted("qq_qrc_395980800.xml")
        assertTrue("夹具应含 CRLF", decrypted.contains("\r\n"))

        val lyrics = requireNotNull(QrcParser.parse(decrypted))
        assertEquals(36, lyrics.lines.size)
        val first = lyrics.lines.first()
        assertEquals(0L, first.timeMs)
        assertEquals(280L, first.endMs)
        assertEquals("再见深海 - 泠鸢yousa", first.text)
        assertEquals(LyricWord(180L, 280L, "yousa"), first.words.last())
    }

    @Test
    fun `真实夹具 刀马旦 首行带普通括号与空格`() {
        val lyrics = requireNotNull(QrcParser.parse(realDecrypted("qq_qrc_105421735.xml")))
        assertEquals(23, lyrics.lines.size)
        val first = lyrics.lines.first()
        assertEquals(0L, first.timeMs)
        assertEquals(4420L, first.endMs)
        assertEquals("刀马旦 (前半 Live) - CoCo李玟 (CoCo Lee)", first.text)
        assertEquals(22, first.words.size)
        assertEquals("(", first.words[4].text)
        assertEquals("CoCo", first.words[13].text)
    }

    @Test
    fun `简单多行与词间空格`() {
        val text = """
            [ti:测试]
            [ar:歌手]
            [offset:0]
            [0,1000]你(0,400)好(400,600)
            [1000,500]Hello (1000,300)World(1300,200) (1500,100)!(1600,400)
        """.trimIndent()
        assertTrue(QrcParser.canParse(text))

        val lyrics = requireNotNull(QrcParser.parse(text))
        assertTrue(lyrics.synced)
        assertEquals(2, lyrics.lines.size)

        val first = lyrics.lines[0]
        assertEquals(0L, first.timeMs)
        assertEquals(1000L, first.endMs)
        assertEquals("你好", first.text)
        assertEquals(listOf(LyricWord(0L, 400L, "你"), LyricWord(400L, 1000L, "好")), first.words)

        val second = lyrics.lines[1]
        assertEquals(1000L, second.timeMs)
        // 行时长 500 只到 1500，但最后一个词结束于 2000：行结束取较大值
        assertEquals(2000L, second.endMs)
        assertEquals("Hello World !", second.text)
        assertEquals("Hello ", second.words[0].text)
        assertEquals("World", second.words[1].text)
        assertEquals(" ", second.words[2].text)
        assertEquals("!", second.words[3].text)
        assertEquals(1600L, second.words[3].startMs)
        assertEquals(2000L, second.words[3].endMs)
    }

    @Test
    fun `括号里的非时间文本保留为词内容`() {
        val text = "[0,2000]A(0,500)和弦(北京)(500,500)B(1000,500)"
        val lyrics = requireNotNull(QrcParser.parse(text))
        val line = lyrics.lines.single()
        assertEquals("A和弦(北京)B", line.text)
        assertEquals(listOf("A", "和弦(北京)", "B"), line.words.map { it.text })
        assertEquals(listOf(0L, 500L, 1000L), line.words.map { it.startMs })
        assertEquals(listOf(500L, 1000L, 1500L), line.words.map { it.endMs })
    }

    @Test
    fun `XML 输入提取 LyricContent 并反转义实体`() {
        val xml = "<QrcInfos>\n" +
            "<QrcHeadInfo SaveTime=\"1\" Version=\"100\"/>\n" +
            "<LyricInfo LyricCount=\"1\">\n" +
            "<Lyric_1 LyricType=\"1\" LyricContent=\"[ti:A &amp; B &lt;C&gt; &quot;D&quot; &#39;E&#39;]\n" +
            "[0,1000]A(0,500)&amp;(500,200)B(700,300)\n" +
            "[1000,500]中(1000,250)&#x6587;(1250,250)\n" +
            "\"/>\n</LyricInfo>\n</QrcInfos>"

        val content = requireNotNull(QrcParser.extractLyricContent(xml))
        assertTrue(content.startsWith("[ti:A & B <C> \"D\" 'E']"))
        assertTrue(content.contains("[0,1000]A(0,500)&(500,200)B(700,300)"))
        assertTrue(content.contains("[1000,500]中(1000,250)文(1250,250)"))

        assertTrue(QrcParser.canParse(xml))
        val lyrics = requireNotNull(QrcParser.parse(xml))
        assertEquals(2, lyrics.lines.size)

        val first = lyrics.lines[0]
        assertEquals("A&B", first.text)
        assertEquals(listOf("A", "&", "B"), first.words.map { it.text })
        assertEquals(listOf(0L, 500L, 700L), first.words.map { it.startMs })
        assertEquals(listOf(500L, 700L, 1000L), first.words.map { it.endMs })

        val second = lyrics.lines[1]
        assertEquals("中文", second.text)
        assertEquals(1500L, second.endMs)
    }

    @Test
    fun `非 XML 文本原样返回`() {
        val plain = "[ti:测试]\n[0,1000]你(0,1000)\n"
        assertEquals(plain, QrcParser.extractLyricContent(plain))
        assertNull(QrcParser.extractLyricContent(null))
        assertNull(QrcParser.extractLyricContent(""))
        assertNull(QrcParser.extractLyricContent("   "))
    }

    @Test
    fun `普通 LRC 与纯行级文本不识别`() {
        val lrc = "[ti:稻香]\n[ar:周杰伦]\n[00:30.94]对这个世界如果你有太多的抱怨\n[00:34.22]跌倒了就不敢继续往前走"
        assertFalse(QrcParser.canParse(lrc))
        assertNull(QrcParser.parse(lrc))

        val enhancedLrc = "[00:30.94]<00:30.94>对<00:31.20>这<00:31.40>个"
        assertFalse(QrcParser.canParse(enhancedLrc))
        assertNull(QrcParser.parse(enhancedLrc))

        val lineOnly = "[0,1000]只有行时间没有逐字\n[1000,1000]第二行"
        assertFalse(QrcParser.canParse(lineOnly))
        assertNull(QrcParser.parse(lineOnly))

        assertFalse(QrcParser.canParse(null))
        assertFalse(QrcParser.canParse(""))
        assertFalse(QrcParser.canParse("随便一段文字"))
        assertNull(QrcParser.parse(null))
        assertNull(QrcParser.parse(""))
        assertNull(QrcParser.parse("not qrc at all"))
    }

    @Test
    fun `YRC 三段词标签不会被误判为 QRC`() {
        val yrc = "[0,1000](0,500,0)你(500,500,0)好"
        assertFalse(QrcParser.canParse(yrc))
        assertNull(QrcParser.parse(yrc))
    }

    @Test
    fun `缺少行标签或负时间的行被跳过`() {
        val text = "[0,1000]你(0,500)好(500,500)\n" +
            "无行标签(0,500)\n" +
            "[-5,1000]坏(0,500)\n" +
            "[2000,-1]负(2000,500)\n" +
            "[3000,0]零时长(3000,500)"
        val lyrics = requireNotNull(QrcParser.parse(text))
        // 零时长的行仍有真实逐字标签，保留；前三行无效被跳过
        assertEquals(listOf("你好", "零时长"), lyrics.lines.map { it.text })
        assertEquals(3500L, lyrics.lines[1].endMs)
        assertEquals(1, lyrics.lines.count { it.timeMs == 0L })
    }

    @Test
    fun `纯空白的逐字行返回 null`() {
        assertNull(QrcParser.parse("[0,1000] (0,500)  (500,500)"))
        assertNull(QrcParser.parse("[0,1000]"))
        assertNull(QrcParser.parse("[0,1000]只有文本"))
    }

    @Test
    fun `行按开始时间升序且同时间保持原顺序`() {
        val text = "[2000,500]乙(2000,500)\n[0,500]甲(0,500)\n[0,500]丙(0,500)"
        val lyrics = requireNotNull(QrcParser.parse(text))
        assertEquals(listOf("甲", "丙", "乙"), lyrics.lines.map { it.text })
    }
}
