package com.melody.player

import com.melody.player.data.model.LyricWord
import com.melody.player.ui.components.lyricWordRanges
import org.junit.Assert.assertEquals
import org.junit.Test

/** 逐字高亮里“音节 → 字符区间”的纯逻辑测试。 */
class KaraokeLyricLogicTest {

    private fun word(text: String, start: Long = 0L, end: Long = 100L) = LyricWord(start, end, text)

    @Test
    fun `音节字符区间按顺序对齐`() {
        val words = listOf(word("You "), word("tell"), word("ing "), word("this"))
        val ranges = lyricWordRanges("You telling this", words)
        assertEquals(4, ranges.size)
        assertEquals("You ", "You telling this".substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("tell", "You telling this".substring(ranges[1].first, ranges[1].last + 1))
        assertEquals("ing ", "You telling this".substring(ranges[2].first, ranges[2].last + 1))
        assertEquals("this", "You telling this".substring(ranges[3].first, ranges[3].last + 1))
    }

    @Test
    fun `中文字符一一对应且找不到时给空区间`() {
        val text = "故事的小黄花"
        val words = text.map { word(it.toString()) }
        val ranges = lyricWordRanges(text, words)
        assertEquals(6, ranges.size)
        for (i in text.indices) {
            assertEquals(text[i].toString(), text.substring(ranges[i].first, ranges[i].last + 1))
        }
        val missing = lyricWordRanges("abc", listOf(word("x")))
        assertEquals(1, missing.size)
        assertEquals(true, missing[0].isEmpty())
    }
}
