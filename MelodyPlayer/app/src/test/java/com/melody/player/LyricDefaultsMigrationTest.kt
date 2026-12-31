package com.melody.player

import com.melody.player.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 歌词默认值的迁移判断逻辑：字号默认回到 1.2×，行间距保持 8dp。
 *
 * 迁移只该改「从未写过」或「仍停在历史默认」（1.0× / 1.75×、9dp / 4dp）的项；
 * 用户自己调过的值必须原样保留，否则等于替用户做决定。这里把这条边界钉死。
 */
class LyricDefaultsMigrationTest {

    @Test
    fun `missing value counts as old default`() {
        assertTrue(SettingsRepository.isLegacyDefaultFontScale(null))
        assertTrue(SettingsRepository.isLegacyDefaultSpacing(null))
    }

    @Test
    fun `untouched values are upgraded`() {
        assertTrue(SettingsRepository.isLegacyDefaultFontScale(1.0f))
        assertTrue(SettingsRepository.isLegacyDefaultFontScale(1.75f))
        assertTrue(SettingsRepository.isLegacyDefaultSpacing(9))
        assertTrue(SettingsRepository.isLegacyDefaultSpacing(4))
    }

    @Test
    fun `user adjusted values are left alone`() {
        assertFalse(SettingsRepository.isLegacyDefaultFontScale(1.5f))
        assertFalse(SettingsRepository.isLegacyDefaultFontScale(1.4f))
        assertFalse(SettingsRepository.isLegacyDefaultFontScale(0.8f))
        assertFalse(SettingsRepository.isLegacyDefaultSpacing(20))
        assertFalse(SettingsRepository.isLegacyDefaultSpacing(2))
    }

    @Test
    fun `new defaults do not trigger another migration`() {
        // 迁移写入新值后再跑一次，不能再次命中，否则每次启动都会重写
        assertFalse(SettingsRepository.isLegacyDefaultFontScale(SettingsRepository.DEFAULT_LYRIC_FONT_SCALE))
        assertFalse(SettingsRepository.isLegacyDefaultSpacing(SettingsRepository.DEFAULT_LYRIC_SPACING))
    }

    @Test
    fun `defaults sit inside the slider range and on a font step`() {
        assertTrue(SettingsRepository.DEFAULT_LYRIC_FONT_SCALE in SettingsRepository.MIN_LYRIC_FONT_SCALE..SettingsRepository.MAX_LYRIC_FONT_SCALE)
        assertTrue(SettingsRepository.DEFAULT_LYRIC_SPACING in SettingsRepository.MIN_LYRIC_SPACING..SettingsRepository.MAX_LYRIC_SPACING)

        // 字号滑块 0.8~2.8 共 40 段（steps = 39，每段 0.05），默认值必须落在档位上，
        // 否则拖一下就会跳变
        val segments = 40f
        val step = (SettingsRepository.MAX_LYRIC_FONT_SCALE - SettingsRepository.MIN_LYRIC_FONT_SCALE) / segments
        val offset = (SettingsRepository.DEFAULT_LYRIC_FONT_SCALE - SettingsRepository.MIN_LYRIC_FONT_SCALE) / step
        assertEquals(offset, Math.round(offset).toFloat(), 0.001f)
    }

    @Test
    fun `lyric defaults are 1_2x font and 8dp row padding`() {
        // 默认主歌词 19.2sp（正文基准 16sp × 1.2）、行内上下内边距 8dp。
        assertEquals(19.2f, 16f * SettingsRepository.DEFAULT_LYRIC_FONT_SCALE, 0.001f)
        assertEquals(8, SettingsRepository.DEFAULT_LYRIC_SPACING)
        assertEquals(SettingsRepository.DEFAULT_LYRIC_FONT_SCALE, com.melody.player.ui.components.LyricLayout.DEFAULT_FONT_SCALE, 0.0001f)
        assertEquals(SettingsRepository.DEFAULT_LYRIC_SPACING, com.melody.player.ui.components.LyricLayout.ROW_VERTICAL_DP)
    }

    @Test
    fun `legacy installs reset home album style to default once`() {
        // 旧 schema 下存过非默认样式 → 升级时恢复默认方形卡片。
        assertTrue(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 2, stored = 1))
        assertTrue(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 1, stored = 0))
        assertTrue(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 2, stored = 2))
        // 已经是默认值 / 从未写过 → 不用写。
        assertFalse(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 2, stored = 4))
        assertFalse(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 2, stored = null))
        // 已经迁到 schema 3 后，用户主动选择的非默认样式必须保留。
        assertFalse(SettingsRepository.shouldResetHomeAlbumStyle(previousSchema = 3, stored = 1))
    }
}
