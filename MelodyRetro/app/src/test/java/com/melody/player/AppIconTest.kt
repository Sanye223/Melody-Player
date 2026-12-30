package com.melody.player

import com.melody.player.data.AppIconManager
import com.melody.player.data.AppIconVariant
import com.melody.player.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconTest {

    @Test
    fun `四款图标都有唯一 id 与 alias`() {
        assertEquals(4, AppIconManager.variants.size)
        assertEquals(4, AppIconManager.variants.map { it.id }.toSet().size)
        assertEquals(4, AppIconManager.variants.map { it.alias }.toSet().size)
        assertEquals(
            listOf("blue", "purple", "dark", "mono"),
            AppIconManager.variants.map { it.id },
        )
        AppIconManager.variants.forEach { variant ->
            assertTrue(variant.alias.startsWith("com.melody.player."))
            assertTrue(variant.foregroundRes != 0)
        }
    }

    @Test
    fun `未知图标 id 回落到默认蓝色`() {
        assertEquals(AppIconVariant.BLUE, AppIconManager.variantFor("blue"))
        assertEquals(AppIconVariant.PURPLE, AppIconManager.variantFor("purple"))
        assertEquals(AppIconVariant.DARK, AppIconManager.variantFor("dark"))
        assertEquals(AppIconVariant.MONO, AppIconManager.variantFor("mono"))
        assertEquals(AppIconVariant.BLUE, AppIconManager.variantFor(""))
        assertEquals(AppIconVariant.BLUE, AppIconManager.variantFor("nope"))
    }

    @Test
    fun `设置里保存的图标 id 都受支持且非法值被夹回默认`() {
        AppIconManager.variants.forEach { variant ->
            assertTrue(variant.id in SettingsRepository.SUPPORTED_APP_ICONS)
            assertEquals(variant.id, SettingsRepository.clampAppIcon(variant.id))
        }
        assertEquals(SettingsRepository.DEFAULT_APP_ICON, SettingsRepository.clampAppIcon("weird"))
        assertEquals("blue", SettingsRepository.DEFAULT_APP_ICON)
    }
}
