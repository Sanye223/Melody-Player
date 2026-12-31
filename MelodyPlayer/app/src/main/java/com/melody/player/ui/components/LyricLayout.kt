package com.melody.player.ui.components

/**
 * 歌词页的默认排版规格，对齐 MeiloX（commit 043ad49，AppleMusicPlayer + LyricScreen）：
 *
 * - 主歌词：默认 19.2sp（字号倍率 1.2×，16sp 正文为基准）/ 字重 700 / 行高 1.2em（= 23.04sp）；
 * - 行内边距：上下 8dp、左右 16dp，每行底部再加 1dp 行间隔 → 相邻两行视觉间距 17dp；
 * - 列表外侧水平留白 12dp，加上行内 16dp = 28dp，对齐 MeiloX 的 lyricTextInset。
 *
 * 只放与样式无关的纯数值和计算，方便单测钉住默认值，Compose 侧直接使用。
 */
internal object LyricLayout {
    const val BASE_FONT_SP = 16f
    const val MAIN_FONT_SP = 19.2f
    const val DEFAULT_FONT_SCALE = MAIN_FONT_SP / BASE_FONT_SP
    const val MAIN_FONT_WEIGHT = 700
    const val LINE_HEIGHT_EM = 1.2f
    const val ROW_VERTICAL_DP = 8
    const val ROW_HORIZONTAL_DP = 16
    const val ROW_SEPARATION_DP = 1
    const val LIST_HORIZONTAL_DP = 12
    const val TEXT_INSET_DP = LIST_HORIZONTAL_DP + ROW_HORIZONTAL_DP

    fun mainFontSp(baseFontSp: Float, fontScale: Float): Float = baseFontSp * fontScale

    fun lineHeightSp(fontSp: Float): Float = fontSp * LINE_HEIGHT_EM
}
