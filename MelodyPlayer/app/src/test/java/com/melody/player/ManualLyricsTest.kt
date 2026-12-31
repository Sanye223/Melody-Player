package com.melody.player

import com.melody.player.data.LyricRepository
import com.melody.player.data.ManualLyricsImportResult
import com.melody.player.data.ManualLyricsRepository
import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricTiming
import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsResult
import com.melody.player.data.model.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 手动导入歌词（解码 / 校验 / 来源文案）与歌词时间偏移的纯逻辑测试。
 * 全部不依赖 Android Context，可在 JVM 直接跑。
 */
class ManualLyricsTest {

    // ------------------------------------------------------------------ 解码

    @Test
    fun `UTF-8 歌词字节正常解码`() {
        val text = "[ti:测试]\n[00:01.00]你好世界\n"
        val bytes = text.toByteArray(Charsets.UTF_8)

        assertEquals(text, ManualLyricsRepository.decodeLrcBytes(bytes))
    }

    @Test
    fun `UTF-8 开头的 BOM 会被去掉`() {
        val text = "[00:01.00]带 BOM 的歌词"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            text.toByteArray(Charsets.UTF_8)

        val decoded = requireNotNull(ManualLyricsRepository.decodeLrcBytes(bytes))
        assertFalse(decoded.startsWith("\uFEFF"))
        assertEquals(text, decoded)

        val result = ManualLyricsRepository.validateImportBytes(bytes)
        assertTrue(result is ManualLyricsImportResult.Success)
        val lyrics = (result as ManualLyricsImportResult.Success).lyrics
        assertTrue(lyrics.synced)
        assertEquals("带 BOM 的歌词", lyrics.lines.single().text)
    }

    @Test
    fun `UTF-8 严格解码失败时回退 GB18030`() {
        val text = "[ti:中文歌]\n[00:01.00]周杰伦的歌词需要 GB18030 解码\n[00:02.50]第二句\n"
        val bytes = text.toByteArray(Charset.forName("GB18030"))

        // 先证明这批字节用 UTF-8 严格解码确实会失败（否则测不到回退分支）
        val strictUtf8Failed = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
        }.isFailure
        assertTrue("GB18030 中文样本应当不是合法 UTF-8", strictUtf8Failed)

        assertEquals(text, ManualLyricsRepository.decodeLrcBytes(bytes))

        val result = ManualLyricsRepository.validateImportBytes(bytes)
        assertTrue(result is ManualLyricsImportResult.Success)
        val lyrics = (result as ManualLyricsImportResult.Success).lyrics
        assertTrue(lyrics.synced)
        assertEquals(2, lyrics.lines.size)
        assertEquals(1_000L, lyrics.lines[0].timeMs)
        assertEquals("周杰伦的歌词需要 GB18030 解码", lyrics.lines[0].text)
        assertEquals(2_500L, lyrics.lines[1].timeMs)
    }

    @Test
    fun `空字节无法解码`() {
        assertNull(ManualLyricsRepository.decodeLrcBytes(ByteArray(0)))
    }

    // ------------------------------------------------------------------ 导入校验

    @Test
    fun `空文件和纯空白被拒绝`() {
        val empty = ManualLyricsRepository.validateImportBytes(ByteArray(0))
        assertTrue(empty is ManualLyricsImportResult.Failure)
        assertTrue((empty as ManualLyricsImportResult.Failure).message.contains("空"))

        val blank = ManualLyricsRepository.validateImportBytes("   \n\t  \n".toByteArray(Charsets.UTF_8))
        assertTrue(blank is ManualLyricsImportResult.Failure)
        assertTrue((blank as ManualLyricsImportResult.Failure).message.contains("空"))
    }

    @Test
    fun `二进制内容被拒绝`() {
        // 全是 ASCII 控制字符（0x00/0x01…），UTF-8 能解码但显然不是歌词文本
        val binary = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x7F, 0x00, 0x13, 0x14, 0x15, 0x16)
        val result = ManualLyricsRepository.validateImportBytes(binary)
        assertTrue(result is ManualLyricsImportResult.Failure)
        assertNotNull((result as ManualLyricsImportResult.Failure).message)
    }

    @Test
    fun `只有元数据或解析不出歌词的文件被拒绝`() {
        val metaOnly = "[ti:只有标题]\n[ar:歌手]\n[al:专辑]\n".toByteArray(Charsets.UTF_8)
        val metaResult = ManualLyricsRepository.validateImportBytes(metaOnly)
        assertTrue(metaResult is ManualLyricsImportResult.Failure)
        assertTrue((metaResult as ManualLyricsImportResult.Failure).message.contains("没有解析出歌词"))

        // 只有时间标签、没有任何歌词正文：解析结果也是空
        val emptyTimed = "[00:01.00]\n[00:02.00]   \n".toByteArray(Charsets.UTF_8)
        assertTrue(ManualLyricsRepository.validateImportBytes(emptyTimed) is ManualLyricsImportResult.Failure)
    }

    @Test
    fun `超过大小上限的文件被拒绝`() {
        val tooLarge = ByteArray(ManualLyricsRepository.MAX_LRC_BYTES + 1) { 'a'.code.toByte() }
        val result = ManualLyricsRepository.validateImportBytes(tooLarge)
        assertTrue(result is ManualLyricsImportResult.Failure)
        assertTrue((result as ManualLyricsImportResult.Failure).message.contains("太大"))
    }

    @Test
    fun `有效的带时间轴 LRC 通过校验并解析`() {
        val text = """
            [ti:稻香]
            [ar:周杰伦]
            [00:31.05] 在这个世界如果你有太多的抱怨
            [00:34.03] 跌倒了就不敢继续往前走
        """.trimIndent()
        val result = ManualLyricsRepository.validateImportBytes(text.toByteArray(Charsets.UTF_8))

        assertTrue(result is ManualLyricsImportResult.Success)
        val lyrics = (result as ManualLyricsImportResult.Success).lyrics
        assertTrue(lyrics.synced)
        assertEquals(2, lyrics.lines.size)
        assertEquals(31_050L, lyrics.lines[0].timeMs)
        assertEquals("在这个世界如果你有太多的抱怨", lyrics.lines[0].text)
    }

    @Test
    fun `纯文本 LRC 可以通过校验但不滚动`() {
        val result = ManualLyricsRepository.validateImportBytes("第一行\n第二行\n第三行".toByteArray(Charsets.UTF_8))

        assertTrue(result is ManualLyricsImportResult.Success)
        val lyrics = (result as ManualLyricsImportResult.Success).lyrics
        assertFalse(lyrics.synced)
        assertEquals(3, lyrics.lines.size)
        assertEquals("第一行", lyrics.lines.first().text)
        assertEquals(-1, lyrics.indexAt(10_000))
    }

    // ------------------------------------------------------------------ 来源文案

    @Test
    fun `来源文案覆盖新增的 MANUAL 与既有来源`() {
        val lyrics = Lyrics(listOf(LyricLine(0, "a")), synced = true)

        assertEquals("手动导入的歌词", LyricsResult(lyrics, LyricsSource.MANUAL).sourceLabel)
        assertEquals("本地歌词文件", LyricsResult(lyrics, LyricsSource.LOCAL_FILE).sourceLabel)
        assertEquals("内嵌歌词", LyricsResult(lyrics, LyricsSource.EMBEDDED).sourceLabel)
        assertEquals("在线歌词", LyricsResult(lyrics, LyricsSource.ONLINE).sourceLabel)
        assertEquals(
            "QQ音乐 · 稻香 - 周杰伦",
            LyricsResult(
                lyrics,
                LyricsSource.ONLINE,
                matched = "稻香 - 周杰伦",
                provider = "QQ音乐",
            ).sourceLabel,
        )
        assertNull(LyricsResult(null, LyricsSource.NONE).sourceLabel)
        assertFalse(LyricsResult(lyrics, LyricsSource.MANUAL).isEmpty)
    }

    // ------------------------------------------------------------------ 时间偏移

    @Test
    fun `偏移为 0 时行为与原来一致`() {
        val lyrics = Lyrics(
            lines = listOf(LyricLine(1_000, "第一句"), LyricLine(3_000, "第二句")),
            synced = true,
        )

        assertEquals(1_000L, LyricTiming.effectivePositionMs(1_000, 0))
        assertEquals(-1, LyricTiming.activeIndexAt(lyrics, 500, 0))
        assertEquals(0, LyricTiming.activeIndexAt(lyrics, 1_000, 0))
        assertEquals(1, LyricTiming.activeIndexAt(lyrics, 3_000, 0))
        assertEquals(3_000L, LyricTiming.seekTargetMs(3_000, 0))
        assertNull(LyricTiming.formatOffset(0))
    }

    @Test
    fun `正偏移让歌词延后 负偏移让歌词提前`() {
        val lyrics = Lyrics(
            lines = listOf(LyricLine(1_000, "第一句"), LyricLine(3_000, "第二句")),
            synced = true,
        )

        // 正偏移：有效位置 = 进度 + 500。进度 500ms 时有效 1000ms，刚好进入第一句
        assertEquals(1_000L, LyricTiming.effectivePositionMs(500, 500))
        assertEquals(0, LyricTiming.activeIndexAt(lyrics, 500, 500))
        // 进度 2500 + 500 = 3000，进入第二句（偏移 0 时还是第一句）
        assertEquals(1, LyricTiming.activeIndexAt(lyrics, 2_500, 500))
        assertEquals(0, LyricTiming.activeIndexAt(lyrics, 2_500, 0))

        // 负偏移：有效位置 = 进度 - 500。进度 1000ms 时有效 500ms，还没到第一句
        assertEquals(500L, LyricTiming.effectivePositionMs(1_000, -500))
        assertEquals(-1, LyricTiming.activeIndexAt(lyrics, 1_000, -500))
        assertEquals(0, LyricTiming.activeIndexAt(lyrics, 1_500, -500))
    }

    @Test
    fun `点击歌词 seek 目标按偏移换算并夹取不小于 0`() {
        // 偏移 0：落到行时间本身
        assertEquals(3_000L, LyricTiming.seekTargetMs(3_000, 0))
        // 正偏移（歌词延后）：提前 500ms 开始播，seek 到行时间 - 500
        assertEquals(2_500L, LyricTiming.seekTargetMs(3_000, 500))
        // 负偏移（歌词提前）：晚 500ms 开始播，seek 到行时间 + 500
        assertEquals(3_500L, LyricTiming.seekTargetMs(3_000, -500))
        // 夹取：行时间 - 正偏移 < 0 时落到 0
        assertEquals(0L, LyricTiming.seekTargetMs(300, 500))
        assertEquals(0L, LyricTiming.seekTargetMs(0, 1_000))
    }

    @Test
    fun `纯文本歌词不参与偏移定位`() {
        val lyrics = Lyrics(listOf(LyricLine(0, "a"), LyricLine(1, "b")), synced = false)
        assertEquals(-1, LyricTiming.activeIndexAt(lyrics, 10_000, 500))
    }

    @Test
    fun `偏移提示文案带符号且只在非 0 时出现`() {
        assertNull(LyricTiming.formatOffset(0))
        assertEquals("+0.5s", LyricTiming.formatOffset(500))
        assertEquals("-0.5s", LyricTiming.formatOffset(-500))
        assertEquals("+1s", LyricTiming.formatOffset(1_000))
        assertEquals("-2s", LyricTiming.formatOffset(-2_000))
        assertEquals("+1.5s", LyricTiming.formatOffset(1_500))
        assertEquals("+0.25s", LyricTiming.formatOffset(250))
    }

    // ------------------------------------------------------------------ 解析兼容

    @Test
    fun `手动导入的歌词走统一解析 逐字标签解析为增强 LRC`() {
        // 多时间标签、offset 标签、逐字标签由 LyricRepository.parseAny 统一处理；
        // parseLrc 仍保持旧的行级解析行为（剥掉逐字标签）。
        val text = """
            [offset:-500]
            [00:10.00][01:00.00]重复的副歌
            [00:20.00]<00:20.00>逐<00:20.20>字
        """.trimIndent()
        val result = ManualLyricsRepository.validateImportBytes(text.toByteArray(Charsets.UTF_8))
        assertTrue(result is ManualLyricsImportResult.Success)
        val lyrics = (result as ManualLyricsImportResult.Success).lyrics
        assertEquals(3, lyrics.lines.size)
        assertEquals(9_500L, lyrics.lines[0].timeMs)
        assertEquals("重复的副歌", lyrics.lines[0].text)
        assertFalse(lyrics.lines[0].hasWordTiming)
        // 排序后第二行是 00:20.00 - 500ms 的逐字标签行
        assertEquals(19_500L, lyrics.lines[1].timeMs)
        assertEquals("逐字", lyrics.lines[1].text)
        assertFalse(lyrics.lines.any { it.text.contains('<') })
        assertTrue(lyrics.lines[1].hasWordTiming)
        assertEquals(listOf(19_500L, 19_700L), lyrics.lines[1].words.map { it.startMs })
        // parseLrc 仍只给行级结果（旧单测 & 旧调用方兼容）
        assertFalse(LyricRepository.parseLrc(text)!!.lines.any { it.hasWordTiming })
    }
}
