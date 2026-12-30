package com.melody.player

import com.melody.player.data.SettingsRepository
import com.melody.player.ui.DisplayPreferences
import com.melody.player.ui.components.HomeGridStyle
import com.melody.player.ui.components.ListGridStyle
import com.melody.player.ui.components.gridColorSlot
import com.melody.player.ui.components.homeCardWidthDp
import com.melody.player.ui.components.normalizeHomeGridStyle
import com.melody.player.ui.components.normalizeListGridStyle
import com.melody.player.ui.theme.AppearanceOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 首页 / 列表网格样式的编号归一化、默认值对齐与尺寸映射（纯 JVM）。 */
class GridStyleTest {

    @Test
    fun `首页样式越界时夹取到 0 到 4`() {
        assertEquals(0, normalizeHomeGridStyle(-9))
        assertEquals(0, normalizeHomeGridStyle(Int.MIN_VALUE))
        assertEquals(4, normalizeHomeGridStyle(5))
        assertEquals(4, normalizeHomeGridStyle(99))
        (0..4).forEach { assertEquals(it, normalizeHomeGridStyle(it)) }
    }

    @Test
    fun `列表样式越界时夹取到 0 到 5`() {
        assertEquals(0, normalizeListGridStyle(-1))
        assertEquals(0, normalizeListGridStyle(Int.MIN_VALUE))
        assertEquals(5, normalizeListGridStyle(6))
        assertEquals(5, normalizeListGridStyle(99))
        (0..5).forEach { assertEquals(it, normalizeListGridStyle(it)) }
    }

    @Test
    fun `样式常量与设置页选项 id 一一对应`() {
        assertEquals(HomeGridStyle.COUNT, AppearanceOptions.homeGridStyles.size)
        assertEquals(ListGridStyle.COUNT, AppearanceOptions.listGridStyles.size)
        assertEquals((0..4).toList(), AppearanceOptions.homeGridStyles.map { it.id })
        assertEquals((0..5).toList(), AppearanceOptions.listGridStyles.map { it.id })
        // 关键编号锁死，避免以后调整选项顺序时样式错位。
        assertEquals(0, HomeGridStyle.CIRCLE)
        assertEquals(1, HomeGridStyle.COLOR_CARD)
        assertEquals(2, HomeGridStyle.CARD)
        assertEquals(3, HomeGridStyle.SMALL_CARD)
        assertEquals(4, HomeGridStyle.SQUARE_CARD)
        assertEquals(0, ListGridStyle.GRID)
        assertEquals(1, ListGridStyle.CARD)
        assertEquals(2, ListGridStyle.COLOR_CARD)
        assertEquals(3, ListGridStyle.CIRCLE)
        assertEquals(4, ListGridStyle.IMAGE)
        assertEquals(5, ListGridStyle.GRADIENT_IMAGE)
    }

    @Test
    fun `DisplayPreferences 默认值保持旧版外观`() {
        val defaults = DisplayPreferences()
        assertEquals(SettingsRepository.DEFAULT_HOME_ARTIST_GRID_STYLE, defaults.homeArtistGridStyle)
        assertEquals(SettingsRepository.DEFAULT_HOME_ALBUM_GRID_STYLE, defaults.homeAlbumGridStyle)
        assertEquals(SettingsRepository.DEFAULT_ARTIST_GRID_STYLE, defaults.artistGridStyle)
        assertEquals(SettingsRepository.DEFAULT_ALBUM_GRID_STYLE, defaults.albumGridStyle)

        // 首页默认：艺术家 0（圆形）、专辑 4（方形卡片）；列表默认：专辑 0（网格）、艺术家 3（圆形）。
        assertEquals(HomeGridStyle.CIRCLE, normalizeHomeGridStyle(defaults.homeArtistGridStyle))
        assertEquals(HomeGridStyle.SQUARE_CARD, normalizeHomeGridStyle(defaults.homeAlbumGridStyle))
        assertEquals(ListGridStyle.GRID, normalizeListGridStyle(defaults.albumGridStyle))
        assertEquals(ListGridStyle.CIRCLE, normalizeListGridStyle(defaults.artistGridStyle))
    }

    @Test
    fun `默认首页卡片宽度保持 104 与 152`() {
        // 与 2.13 的 ArtistMiniCard（104dp）/ AlbumMiniCard（152dp）一致。
        assertEquals(104, homeCardWidthDp(HomeGridStyle.CIRCLE, isArtist = true))
        assertEquals(152, homeCardWidthDp(HomeGridStyle.SQUARE_CARD, isArtist = false))
        // 越界输入按归一化后的样式取值，不会出现 0 宽卡片。
        assertEquals(104, homeCardWidthDp(-3, isArtist = true))
        assertEquals(152, homeCardWidthDp(99, isArtist = false))
    }

    @Test
    fun `首页五种样式宽度均为正且小卡片更窄`() {
        (0..4).forEach { style ->
            val albumWidth = homeCardWidthDp(style, isArtist = false)
            val artistWidth = homeCardWidthDp(style, isArtist = true)
            assertTrue("style=$style albumWidth=$albumWidth", albumWidth > 0)
            assertTrue("style=$style artistWidth=$artistWidth", artistWidth > 0)
            // 同一套样式下专辑卡片比艺术家卡片宽，保证专辑标题可读。
            assertTrue("style=$style", albumWidth > artistWidth)
        }
        assertTrue(
            homeCardWidthDp(HomeGridStyle.SMALL_CARD, isArtist = false) <
                homeCardWidthDp(HomeGridStyle.SQUARE_CARD, isArtist = false),
        )
        assertTrue(
            homeCardWidthDp(HomeGridStyle.SMALL_CARD, isArtist = true) <
                homeCardWidthDp(HomeGridStyle.CIRCLE, isArtist = true),
        )
    }

    @Test
    fun `彩色卡片按顺序轮换三组主题容器色`() {
        assertEquals(0, gridColorSlot(0))
        assertEquals(1, gridColorSlot(1))
        assertEquals(2, gridColorSlot(2))
        assertEquals(0, gridColorSlot(3))
        assertEquals(1, gridColorSlot(4))
        // 负数也不会产生非法下标。
        assertEquals(2, gridColorSlot(-1))
        assertEquals(0, gridColorSlot(-3))
    }
}
