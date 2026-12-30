package com.melody.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.melody.player.R

/**
 * Manrope 字体族（OFL 1.1，许可与来源见 res/raw/manrope_ofl.txt）。
 *
 * 覆盖 Manrope 提供的 200~800 全部字重，Material3 各文字样式按自身 fontWeight
 * 自动匹配对应字重；Manrope 不含中日韩字形，这些字符仍由系统字体回退渲染。
 */
internal val ManropeFontFamily: FontFamily = FontFamily(
    Font(R.font.manrope_extralight, FontWeight.ExtraLight),
    Font(R.font.manrope_light, FontWeight.Light),
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/**
 * 应用字体：开启 Manrope 时把 Material3 全部 15 种 Typography 样式的
 * fontFamily 都替换为 [ManropeFontFamily]（保留各样式原有字号/字重/行高）；
 * 关闭时返回 Material3 默认 Typography，即系统默认字体，与改造前一致。
 *
 * 纯函数（不依赖 Android 资源解析），可直接做 JVM 单元测试。
 */
internal fun buildAppTypography(useManropeFont: Boolean): Typography {
    val base = Typography()
    if (!useManropeFont) return base
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = ManropeFontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = ManropeFontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = ManropeFontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = ManropeFontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = ManropeFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = ManropeFontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = ManropeFontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = ManropeFontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = ManropeFontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = ManropeFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = ManropeFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = ManropeFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = ManropeFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = ManropeFontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = ManropeFontFamily),
    )
}
