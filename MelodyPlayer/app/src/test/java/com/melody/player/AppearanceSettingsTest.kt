package com.melody.player

import com.melody.player.data.AppSettings
import com.melody.player.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.14 新增外观设置字段的默认值与越界保护（纯 JVM）。 */
class AppearanceSettingsTest {

    @Test
    fun `默认外观保持 2_13 的观感`() {
        val s = AppSettings()
        assertEquals(0, s.homeArtistGridStyle)
        assertEquals(4, s.homeAlbumGridStyle)
        assertEquals(3, s.artistGridStyle)
        assertEquals(0, s.albumGridStyle)
        assertEquals(0, s.playlistStyle)
        assertEquals(SettingsRepository.PLAYBACK_THEME_ADAPTIVE, s.playbackTheme)
        assertEquals(0, s.albumCoverStyle)
        assertEquals(0, s.albumCoverTransform)
        assertEquals(false, s.carouselEffect)
        assertEquals(false, s.snowfall)
        assertEquals(12, s.blurAmount)
        assertEquals(false, s.amoledBlack)
        assertEquals(false, s.useManropeFont)
        assertEquals(0, s.accentColor)
        assertEquals(false, s.wallpaperAccent)
        assertEquals(false, s.desaturatedColor)
        assertEquals(false, s.adaptiveColorApp)
        assertEquals("auto", s.language)
    }

    @Test
    fun `网格样式按各自范围夹取`() {
        assertEquals(0, SettingsRepository.clampHomeGridStyle(-3))
        assertEquals(4, SettingsRepository.clampHomeGridStyle(9))
        assertEquals(0, SettingsRepository.clampListGridStyle(-1))
        assertEquals(5, SettingsRepository.clampListGridStyle(99))
        assertEquals(0, SettingsRepository.clampPlaylistStyle(-1))
        assertEquals(1, SettingsRepository.clampPlaylistStyle(9))
    }

    @Test
    fun `播放页主题只接受 18 个合法 id`() {
        val valid = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 15, 16, 17, 18)
        valid.forEach { assertEquals(it, SettingsRepository.clampPlaybackTheme(it)) }
        // 13 是上游没有使用的空号
        assertEquals(SettingsRepository.PLAYBACK_THEME_ADAPTIVE, SettingsRepository.clampPlaybackTheme(13))
        assertEquals(SettingsRepository.PLAYBACK_THEME_ADAPTIVE, SettingsRepository.clampPlaybackTheme(200))
    }

    @Test
    fun `封面样式动效与模糊强度越界重置`() {
        assertEquals(0, SettingsRepository.clampCoverStyle(-1))
        assertEquals(5, SettingsRepository.clampCoverStyle(6))
        assertEquals(0, SettingsRepository.clampCoverTransform(-1))
        assertEquals(7, SettingsRepository.clampCoverTransform(8))
        assertEquals(0, SettingsRepository.clampBlurAmount(-4))
        assertEquals(25, SettingsRepository.clampBlurAmount(99))
    }

    @Test
    fun `语言只接受支持的 8 种语言与 auto`() {
        assertEquals(8, SettingsRepository.SUPPORTED_LANGUAGES.count { it != "auto" })
        listOf("auto", "zh-CN", "zh-TW", "en", "ja", "ko", "es", "fr", "de").forEach {
            assertEquals(it, SettingsRepository.clampLanguage(it))
        }
        assertEquals("auto", SettingsRepository.clampLanguage("xx-YY"))
    }
}
