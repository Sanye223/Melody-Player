package com.melody.player

import com.melody.player.ui.components.LyricLayout
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 歌词页默认排版：默认字号 1.2×（19.2sp），行高、行内边距与视觉边距沿用既定规格。
 * 这里钉死字号、行高、行内边距与视觉边距，避免以后又被改回去。
 */
class LyricLayoutSpecTest {

    private val eps = 0.001f

    @Test
    fun `default font size is 1_2x bold`() {
        assertEquals(19.2f, LyricLayout.MAIN_FONT_SP, eps)
        assertEquals(16f, LyricLayout.BASE_FONT_SP, eps)
        assertEquals(1.2f, LyricLayout.DEFAULT_FONT_SCALE, eps)
        assertEquals(19.2f, LyricLayout.mainFontSp(LyricLayout.BASE_FONT_SP, LyricLayout.DEFAULT_FONT_SCALE), eps)
        assertEquals(700, LyricLayout.MAIN_FONT_WEIGHT)
    }

    @Test
    fun `line height matches 1_2em`() {
        assertEquals(1.2f, LyricLayout.LINE_HEIGHT_EM, eps)
        assertEquals(23.04f, LyricLayout.lineHeightSp(LyricLayout.MAIN_FONT_SP), eps)
    }

    @Test
    fun `row padding and separation match MeiloX`() {
        // MeiloX：行内上下 8dp / 左右 16dp，行底 1dp 行间隔，相邻两行视觉间距 17dp。
        assertEquals(8, LyricLayout.ROW_VERTICAL_DP)
        assertEquals(16, LyricLayout.ROW_HORIZONTAL_DP)
        assertEquals(1, LyricLayout.ROW_SEPARATION_DP)
        assertEquals(17, 2 * LyricLayout.ROW_VERTICAL_DP + LyricLayout.ROW_SEPARATION_DP)
    }

    @Test
    fun `visual text inset matches MeiloX 28dp`() {
        assertEquals(28, LyricLayout.TEXT_INSET_DP)
        assertEquals(12, LyricLayout.LIST_HORIZONTAL_DP)
    }
}
