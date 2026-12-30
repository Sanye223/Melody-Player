package com.melody.player

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.melody.player.ui.theme.DESATURATION_AMOUNT
import com.melody.player.ui.theme.DarkScheme
import com.melody.player.ui.theme.LightScheme
import com.melody.player.ui.theme.ManropeFontFamily
import com.melody.player.ui.theme.applyAmoledBlack
import com.melody.player.ui.theme.applyDesaturation
import com.melody.player.ui.theme.buildAppTypography
import com.melody.player.ui.theme.colorSchemeFromAccent
import com.melody.player.ui.theme.desaturate
import com.melody.player.ui.theme.finalizeColorScheme
import com.melody.player.ui.theme.toHsl
import com.melody.player.ui.theme.withTargetLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配色个性化 + AMOLED + Manrope 的纯函数测试（JVM，无需 Android 运行时）。
 *
 * 覆盖：自定义主色派生（对比度）、深色降饱和、AMOLED 纯黑、浅色/默认不回归、
 * Typography 的 Manrope 切换。
 */
class ThemeColorLogicTest {

    // ------------------------------------------------------------ 降饱和

    @Test
    fun `desaturate 只降低饱和度并保持色相与相对亮度`() {
        val original = Color(0xFF6750A4)
        assertEquals(original, desaturate(original, 0f))
        assertEquals(original, desaturate(original, -0.5f))

        val softened = desaturate(original, 0.5f)
        val before = original.toHsl()
        val after = softened.toHsl()
        // 颜色最终会量化到 8 位通道，色相/饱和度允许小量舍入误差
        assertEquals(before.hue, after.hue, 3f)
        assertEquals(before.saturation * 0.5f, after.saturation, 0.01f)
        // 感知亮度（相对亮度）保持不变，对比度才不会因降饱和而下降
        assertEquals(original.luminance(), softened.luminance(), 0.006f)
        assertTrue(after.saturation < before.saturation)
    }

    @Test
    fun `desaturate 拉满得到同亮度灰色且灰色不再变化`() {
        val grey = desaturate(Color(0xFF6750A4), 1f)
        assertEquals(0f, grey.toHsl().saturation, 0.0001f)
        assertEquals(Color(0xFF6750A4).luminance(), grey.luminance(), 0.006f)
        assertEquals(grey, desaturate(grey, DESATURATION_AMOUNT))
    }

    @Test
    fun `applyDesaturation 只改深色强调色系且不改背景前景`() {
        val softened = applyDesaturation(DarkScheme)

        // 背景、表面、错误色与所有 on* 前景保持不变
        assertEquals(DarkScheme.background, softened.background)
        assertEquals(DarkScheme.surface, softened.surface)
        assertEquals(DarkScheme.surfaceContainerHigh, softened.surfaceContainerHigh)
        assertEquals(DarkScheme.onBackground, softened.onBackground)
        assertEquals(DarkScheme.onSurface, softened.onSurface)
        assertEquals(DarkScheme.onPrimary, softened.onPrimary)
        assertEquals(DarkScheme.onSecondary, softened.onSecondary)
        assertEquals(DarkScheme.onTertiary, softened.onTertiary)
        assertEquals(DarkScheme.onPrimaryContainer, softened.onPrimaryContainer)
        assertEquals(DarkScheme.onSecondaryContainer, softened.onSecondaryContainer)
        assertEquals(DarkScheme.onTertiaryContainer, softened.onTertiaryContainer)
        assertEquals(DarkScheme.error, softened.error)

        // primary/secondary/tertiary 及其容器饱和度下降、色相不变
        listOf(
            "primary" to (DarkScheme.primary to softened.primary),
            "primaryContainer" to (DarkScheme.primaryContainer to softened.primaryContainer),
            "secondary" to (DarkScheme.secondary to softened.secondary),
            "secondaryContainer" to (DarkScheme.secondaryContainer to softened.secondaryContainer),
            "tertiary" to (DarkScheme.tertiary to softened.tertiary),
            "tertiaryContainer" to (DarkScheme.tertiaryContainer to softened.tertiaryContainer),
        ).forEach { (name, pair) ->
            val (before, after) = pair
            assertTrue("$name 饱和度应下降", after.toHsl().saturation < before.toHsl().saturation)
            assertEquals("$name 色相应保持", before.toHsl().hue, after.toHsl().hue, 3f)
        }
    }

    // ------------------------------------------------------------ 自定义主色派生

    @Test
    fun `accent 为 0 表示不覆盖`() {
        assertNull(colorSchemeFromAccent(0, false))
        assertNull(colorSchemeFromAccent(0, true))
        assertNotNull(colorSchemeFromAccent(0xFF6750A4.toInt(), false))
        assertNotNull(colorSchemeFromAccent(0xFF6750A4.toInt(), true))
    }

    @Test
    fun `自定义主色忽略 alpha 通道`() {
        // ColorScheme 未重写 equals（按实例比较），这里逐项比较颜色值
        val opaque = colorSchemeFromAccent(0xFF1565C0.toInt(), true)!!
        val translucent = colorSchemeFromAccent(0x001565C0, true)!!
        listOf(
            opaque.primary to translucent.primary,
            opaque.onPrimary to translucent.onPrimary,
            opaque.primaryContainer to translucent.primaryContainer,
            opaque.inversePrimary to translucent.inversePrimary,
            opaque.secondary to translucent.secondary,
            opaque.tertiary to translucent.tertiary,
            opaque.surfaceTint to translucent.surfaceTint,
            opaque.background to translucent.background,
        ).forEach { (a, b) -> assertEquals(a, b) }
    }

    @Test
    fun `自定义主色保留种子色相并沿用基线表面`() {
        // Material 基线的紫色种子本身就在浅色主色亮度区间内，应原样成为 primary
        val light = colorSchemeFromAccent(0xFF6750A4.toInt(), false)!!
        assertEquals(Color(0xFF6750A4), light.primary)
        // 派生出的 secondary/容器确实与原基线不同（不是简单照搬基线）
        assertNotEquals(LightScheme.secondary, light.secondary)
        assertNotEquals(LightScheme.primaryContainer, light.primaryContainer)
        // 表面/背景/错误色沿用基线，改动集中在强调色系
        assertEquals(LightScheme.background, light.background)
        assertEquals(LightScheme.surface, light.surface)
        assertEquals(LightScheme.onSurface, light.onSurface)
        assertEquals(LightScheme.error, light.error)
        // 同色相：secondary/tertiary 与种子色保持派生关系
        assertEquals(light.primary.toHsl().hue, light.secondary.toHsl().hue, 5f)

        val dark = colorSchemeFromAccent(0xFF1565C0.toInt(), true)!!
        assertNotEquals(DarkScheme.primary, dark.primary)
        assertNotEquals(DarkScheme.primaryContainer, dark.primaryContainer)
        assertEquals(DarkScheme.background, dark.background)
        assertEquals(DarkScheme.surface, dark.surface)
        // 深色主色明显比浅色主色亮
        assertTrue(dark.primary.luminance() > light.primary.luminance())
        // 主色/容器都跟随蓝色种子（不是基线紫色）
        assertTrue(dark.primary.toHsl().hue in 190f..240f)
        assertTrue(dark.primaryContainer.toHsl().hue in 190f..240f)
    }

    @Test
    fun `所有预设与极端种子色的文字对比度均不低于 4_5`() {
        accentSeeds.forEach { argb ->
            listOf(false, true).forEach { darkTheme ->
                val scheme = colorSchemeFromAccent(argb, darkTheme)!!
                val surface = if (darkTheme) DarkScheme.surface else LightScheme.surface
                val inverseSurface = if (darkTheme) DarkScheme.inverseSurface else LightScheme.inverseSurface
                val seedHex = Integer.toHexString(argb)
                val mode = if (darkTheme) "dark" else "light"
                textPairsOf(scheme, surface, inverseSurface).forEach { (pairName, colors) ->
                    val ratio = contrastRatio(colors.first, colors.second)
                    assertTrue(
                        "seed=$seedHex($mode) $pairName 对比度 $ratio < 4.5",
                        ratio >= 4.5f,
                    )
                }
            }
        }
    }

    @Test
    fun `深色降饱和后文字对比度仍不低于 4_5`() {
        // 降饱和保持相对亮度，因此加深色降饱和/再叠加 AMOLED 后对比度不应下降
        accentSeeds.forEach { argb ->
            val dark = colorSchemeFromAccent(argb, true)!!
            val softened = finalizeColorScheme(
                dark,
                darkTheme = true,
                amoledBlack = true,
                desaturatedColor = true,
            )
            val seedHex = Integer.toHexString(argb)
            textPairsOf(softened, softened.surface, softened.inverseSurface).forEach { (pairName, colors) ->
                val ratio = contrastRatio(colors.first, colors.second)
                assertTrue(
                    "seed=$seedHex 深色降饱和后 $pairName 对比度 $ratio < 4.5",
                    ratio >= 4.5f,
                )
            }
        }
        // 基线深色配色降饱和后同样保持可读
        val softenedBaseline = finalizeColorScheme(
            DarkScheme,
            darkTheme = true,
            amoledBlack = true,
            desaturatedColor = true,
        )
        textPairsOf(softenedBaseline, softenedBaseline.surface, softenedBaseline.inverseSurface)
            .forEach { (pairName, colors) ->
                assertTrue(
                    "基线深色降饱和后 $pairName 对比度 ${contrastRatio(colors.first, colors.second)} < 4.5",
                    contrastRatio(colors.first, colors.second) >= 4.5f,
                )
            }
    }

    @Test
    fun `withTargetLuminance 把颜色收敛进目标亮度区间`() {
        val yellow = Color(0xFFFFFF00)
        val toned = withTargetLuminance(yellow, 0.06f, 0.12f)
        assertTrue(toned.luminance() in 0.06f..0.13f)

        // 已在区间内的颜色原样返回
        val purple = Color(0xFF6750A4)
        assertEquals(purple, withTargetLuminance(purple, 0.06f, 0.12f))

        val liftedBlack = withTargetLuminance(Color.Black, 0.45f, 0.68f)
        assertTrue(liftedBlack.luminance() in 0.45f..0.70f)
    }

    // ------------------------------------------------------------ AMOLED 与变换叠加

    @Test
    fun `浅色模式下 AMOLED 与降饱和都不生效`() {
        assertSame(
            LightScheme,
            finalizeColorScheme(LightScheme, darkTheme = false, amoledBlack = true, desaturatedColor = true),
        )
        assertSame(
            LightScheme,
            finalizeColorScheme(LightScheme, darkTheme = false, amoledBlack = true, desaturatedColor = false),
        )
        assertSame(
            LightScheme,
            finalizeColorScheme(LightScheme, darkTheme = false, amoledBlack = false, desaturatedColor = true),
        )
    }

    @Test
    fun `默认关闭时深色配色保持基线不变`() {
        assertSame(
            DarkScheme,
            finalizeColorScheme(DarkScheme, darkTheme = true, amoledBlack = false, desaturatedColor = false),
        )
    }

    @Test
    fun `AMOLED 深色背景表面纯黑且文字仍可读`() {
        val amoled = finalizeColorScheme(DarkScheme, darkTheme = true, amoledBlack = true, desaturatedColor = false)

        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.surfaceDim)
        assertEquals(Color.Black, amoled.surfaceContainerLowest)
        // surfaceContainer 系列近黑，同时保留层级区分
        assertTrue(amoled.surfaceContainerLow.luminance() < 0.01f)
        assertTrue(amoled.surfaceContainer.luminance() < amoled.surfaceContainerHigh.luminance())
        assertTrue(amoled.surfaceContainerHigh.luminance() < amoled.surfaceContainerHighest.luminance())
        assertTrue(amoled.surfaceContainerHighest.luminance() < 0.05f)

        // 强调色与前景色保持不变
        assertEquals(DarkScheme.primary, amoled.primary)
        assertEquals(DarkScheme.secondary, amoled.secondary)
        assertEquals(DarkScheme.error, amoled.error)
        assertEquals(DarkScheme.onSurface, amoled.onSurface)
        assertEquals(DarkScheme.onSurfaceVariant, amoled.onSurfaceVariant)

        // 正文、次要文字在纯黑/近黑容器上仍可读
        assertTrue(contrastRatio(amoled.onSurface, amoled.background) >= 4.5f)
        assertTrue(contrastRatio(amoled.onBackground, amoled.background) >= 4.5f)
        assertTrue(contrastRatio(amoled.onSurfaceVariant, amoled.background) >= 4.5f)
        assertTrue(contrastRatio(amoled.onSurfaceVariant, amoled.surfaceContainerHighest) >= 4.5f)
    }

    @Test
    fun `深色下降饱和与 AMOLED 可叠加且互不干扰`() {
        val combined = finalizeColorScheme(DarkScheme, darkTheme = true, amoledBlack = true, desaturatedColor = true)
        assertEquals(Color.Black, combined.background)
        assertTrue(combined.primary.toHsl().saturation < DarkScheme.primary.toHsl().saturation)
        assertEquals(DarkScheme.onPrimary, combined.onPrimary)

        // 自定义主色 + AMOLED：表面变黑、主色仍来自自定义色
        val custom = colorSchemeFromAccent(0xFF1565C0.toInt(), true)!!
        val customAmoled = finalizeColorScheme(custom, darkTheme = true, amoledBlack = true, desaturatedColor = false)
        assertEquals(Color.Black, customAmoled.background)
        assertEquals(custom.primary, customAmoled.primary)
    }

    @Test
    fun `applyAmoledBlack 不动浅色方案的判断由 finalizeColorScheme 负责`() {
        // 单独调用 applyAmoledBlack 只做表面替换，不会改变强调色
        val amoled = applyAmoledBlack(LightScheme)
        assertEquals(Color.Black, amoled.background)
        assertEquals(LightScheme.primary, amoled.primary)
    }

    // ------------------------------------------------------------ Manrope 字体

    @Test
    fun `关闭 Manrope 时字体与 Material3 默认完全一致`() {
        assertEquals(Typography(), buildAppTypography(false))
    }

    @Test
    fun `开启 Manrope 时全部 15 种文字样式都使用 Manrope`() {
        val typography = buildAppTypography(true)
        val defaults = Typography()
        val styles = listOf(
            "displayLarge" to (typography.displayLarge to defaults.displayLarge),
            "displayMedium" to (typography.displayMedium to defaults.displayMedium),
            "displaySmall" to (typography.displaySmall to defaults.displaySmall),
            "headlineLarge" to (typography.headlineLarge to defaults.headlineLarge),
            "headlineMedium" to (typography.headlineMedium to defaults.headlineMedium),
            "headlineSmall" to (typography.headlineSmall to defaults.headlineSmall),
            "titleLarge" to (typography.titleLarge to defaults.titleLarge),
            "titleMedium" to (typography.titleMedium to defaults.titleMedium),
            "titleSmall" to (typography.titleSmall to defaults.titleSmall),
            "bodyLarge" to (typography.bodyLarge to defaults.bodyLarge),
            "bodyMedium" to (typography.bodyMedium to defaults.bodyMedium),
            "bodySmall" to (typography.bodySmall to defaults.bodySmall),
            "labelLarge" to (typography.labelLarge to defaults.labelLarge),
            "labelMedium" to (typography.labelMedium to defaults.labelMedium),
            "labelSmall" to (typography.labelSmall to defaults.labelSmall),
        )
        assertEquals(15, styles.size)
        styles.forEach { (name, pair) ->
            val (actual, default) = pair
            assertEquals("$name 应使用 Manrope", ManropeFontFamily, actual.fontFamily)
            // 字号、字重、行高保持 Material3 默认
            assertEquals("$name 字号不应改变", default.fontSize, actual.fontSize)
            assertEquals("$name 字重不应改变", default.fontWeight, actual.fontWeight)
            assertEquals("$name 行高不应改变", default.lineHeight, actual.lineHeight)
        }
    }

    private fun contrastRatio(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    /** 配色里所有「文字 / 背景」配对，供对比度断言复用。 */
    private fun textPairsOf(
        scheme: ColorScheme,
        surface: Color,
        inverseSurface: Color,
    ): List<Pair<String, Pair<Color, Color>>> = listOf(
        "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
        "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
        "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
        "primary/surface" to (scheme.primary to surface),
        "secondary/surface" to (scheme.secondary to surface),
        "tertiary/surface" to (scheme.tertiary to surface),
        "onPrimaryContainer/primaryContainer" to
            (scheme.onPrimaryContainer to scheme.primaryContainer),
        "onSecondaryContainer/secondaryContainer" to
            (scheme.onSecondaryContainer to scheme.secondaryContainer),
        "onTertiaryContainer/tertiaryContainer" to
            (scheme.onTertiaryContainer to scheme.tertiaryContainer),
        "inversePrimary/inverseSurface" to (scheme.inversePrimary to inverseSurface),
    )

    private companion object {
        /** 12 个设置预设 + 黑/白/黄/绿/蓝/红/灰 等极端种子色。 */
        val accentSeeds = listOf(
            0xFF6750A4.toInt(), // 紫罗兰（基线种子）
            0xFF3F51B5.toInt(), // 靛蓝
            0xFF1565C0.toInt(), // 海蓝
            0xFF0097A7.toInt(), // 湖蓝
            0xFF00796B.toInt(), // 青绿
            0xFF2E7D32.toInt(), // 森林绿
            0xFFC25E00.toInt(), // 橙色
            0xFFB3261E.toInt(), // 朱红
            0xFFC2185B.toInt(), // 玫红
            0xFF7B1FA2.toInt(), // 紫红
            0xFF795548.toInt(), // 咖啡棕
            0xFF546E7A.toInt(), // 蓝灰
            0xFF000000.toInt(), // 纯黑
            0xFFFFFFFF.toInt(), // 纯白
            0xFFFFFF00.toInt(), // 纯黄
            0xFF00FF00.toInt(), // 纯绿
            0xFF0000FF.toInt(), // 纯蓝
            0xFFFF0000.toInt(), // 纯红
            0xFF808080.toInt(), // 中灰
        )
    }
}
