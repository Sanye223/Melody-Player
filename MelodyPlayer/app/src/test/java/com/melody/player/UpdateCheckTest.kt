package com.melody.player

import com.melody.player.data.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版本比较、自动检查节流与 GitHub Release JSON 解析（不联网）。 */
class UpdateCheckTest {

    // region isNewerVersion

    @Test
    fun `远程版本更高时返回 true`() {
        assertTrue(UpdateChecker.isNewerVersion("2.14.6", "2.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("2.14.6", "2.14.7"))
        assertTrue(UpdateChecker.isNewerVersion("2.14.6", "3.0.0"))
    }

    @Test
    fun `远程版本更旧时返回 false`() {
        assertFalse(UpdateChecker.isNewerVersion("2.15.0", "2.14.6"))
        assertFalse(UpdateChecker.isNewerVersion("3.0.0", "2.99.99"))
    }

    @Test
    fun `版本相等时返回 false`() {
        assertFalse(UpdateChecker.isNewerVersion("2.15.0", "2.15.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.0.0", "0.0.0"))
    }

    @Test
    fun `忽略 v 和 V 前缀`() {
        assertFalse(UpdateChecker.isNewerVersion("v2.15.0", "2.15.0"))
        assertFalse(UpdateChecker.isNewerVersion("2.15.0", "v2.15.0"))
        assertFalse(UpdateChecker.isNewerVersion("V2.15.0", "v2.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("2.14.6", "v2.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.14.6", "V2.15.0"))
    }

    @Test
    fun `缺失的版本段按 0 补齐`() {
        assertFalse(UpdateChecker.isNewerVersion("2.15", "2.15.0"))
        assertFalse(UpdateChecker.isNewerVersion("2.15.0", "2.15"))
        assertFalse(UpdateChecker.isNewerVersion("2.15.0.0", "2.15"))
        assertTrue(UpdateChecker.isNewerVersion("2.15", "2.15.1"))
    }

    @Test
    fun `多段版本按段比较`() {
        assertTrue(UpdateChecker.isNewerVersion("2.15.0", "2.15.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("2.15.0.1", "2.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("2.15.0.1", "2.15.0.2"))
        assertTrue(UpdateChecker.isNewerVersion("2.14.6", "2.15.0.1"))
    }

    @Test
    fun `远程版本无法解析时返回 false`() {
        assertFalse(UpdateChecker.isNewerVersion("2.14.6", "abc"))
        assertFalse(UpdateChecker.isNewerVersion("2.14.6", ""))
        assertFalse(UpdateChecker.isNewerVersion("2.14.6", "v"))
        assertFalse(UpdateChecker.isNewerVersion("2.14.6", "nightly"))
        assertFalse(UpdateChecker.isNewerVersion("2.14.6", "V"))
    }

    @Test
    fun `本地版本无法解析时视为 0 点 0 点 0`() {
        assertTrue(UpdateChecker.isNewerVersion("abc", "2.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("", "0.0.1"))
        assertTrue(UpdateChecker.isNewerVersion("nightly", "v1.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("abc", "0.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("abc", "invalid"))
    }

    // endregion

    // region shouldAutoCheck

    @Test
    fun `从未检查时应该自动检查`() {
        assertTrue(UpdateChecker.shouldAutoCheck(0L, 1_700_000_000_000L))
        assertTrue(UpdateChecker.shouldAutoCheck(-1L, 1_700_000_000_000L))
    }

    @Test
    fun `距离上次检查未满 24 小时不自动检查`() {
        val last = 1_700_000_000_000L
        val now = last + UpdateChecker.CHECK_INTERVAL_MS - 1L
        assertFalse(UpdateChecker.shouldAutoCheck(last, now))
    }

    @Test
    fun `距离上次检查刚好 24 小时自动检查`() {
        val last = 1_700_000_000_000L
        val now = last + UpdateChecker.CHECK_INTERVAL_MS
        assertTrue(UpdateChecker.shouldAutoCheck(last, now))
    }

    @Test
    fun `距离上次检查超过 24 小时自动检查`() {
        val last = 1_700_000_000_000L
        val now = last + UpdateChecker.CHECK_INTERVAL_MS + 60_000L
        assertTrue(UpdateChecker.shouldAutoCheck(last, now))
    }

    @Test
    fun `支持自定义检查间隔`() {
        val last = 1_700_000_000_000L
        val interval = 60_000L
        assertFalse(UpdateChecker.shouldAutoCheck(last, last + 59_999L, interval))
        assertTrue(UpdateChecker.shouldAutoCheck(last, last + 60_000L, interval))
        assertTrue(UpdateChecker.shouldAutoCheck(last, last + 120_000L, interval))
    }

    @Test
    fun `系统时间回拨时应该自动检查`() {
        val last = 1_700_000_000_000L
        val now = last - 60_000L
        assertTrue(UpdateChecker.shouldAutoCheck(last, now))
    }

    // endregion

    // region parseLatestRelease

    @Test
    fun `解析完整的最新 Release JSON`() {
        val json = """
            {
              "tag_name": "v2.15.0",
              "name": "Melody Player 2.15.0",
              "html_url": "https://github.com/Sanye223/Melody-Player/releases/tag/v2.15.0",
              "draft": false,
              "prerelease": false
            }
        """.trimIndent()

        val info = UpdateChecker.parseLatestRelease(json)

        assertNotNull(info)
        assertEquals("2.15.0", info!!.latestVersion)
        assertEquals("v2.15.0", info.tagName)
        assertEquals(
            "https://github.com/Sanye223/Melody-Player/releases/tag/v2.15.0",
            info.releaseUrl,
        )
    }

    @Test
    fun `缺少 html_url 时回退到 Releases 页面`() {
        val json = """{"tag_name":"v2.15.0"}"""

        val info = UpdateChecker.parseLatestRelease(json)

        assertNotNull(info)
        assertEquals("2.15.0", info!!.latestVersion)
        assertEquals("v2.15.0", info.tagName)
        assertEquals(
            "https://github.com/Sanye223/Melody-Player/releases",
            info.releaseUrl,
        )
    }

    @Test
    fun `html_url 为空字符串时也回退到 Releases 页面`() {
        val json = """{"tag_name":"2.15.0","html_url":""}"""

        val info = UpdateChecker.parseLatestRelease(json)

        assertNotNull(info)
        assertEquals("https://github.com/Sanye223/Melody-Player/releases", info!!.releaseUrl)
    }

    @Test
    fun `非法 JSON 返回 null`() {
        assertNull(UpdateChecker.parseLatestRelease(""))
        assertNull(UpdateChecker.parseLatestRelease("not json"))
        assertNull(UpdateChecker.parseLatestRelease("{\"tag_name\": }"))
        assertNull(UpdateChecker.parseLatestRelease("{\"tag_name\": \"v2.15.0\""))
    }

    @Test
    fun `JSON 不是对象时返回 null`() {
        assertNull(UpdateChecker.parseLatestRelease("[]"))
        assertNull(UpdateChecker.parseLatestRelease("""["v2.15.0"]"""))
        assertNull(UpdateChecker.parseLatestRelease("null"))
        assertNull(UpdateChecker.parseLatestRelease("\"v2.15.0\""))
    }

    @Test
    fun `缺少 tag_name 或为空时返回 null`() {
        assertNull(UpdateChecker.parseLatestRelease("""{"html_url":"https://example.com"}"""))
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":""}"""))
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":"   "}"""))
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":null}"""))
    }

    @Test
    fun `tag_name 不含任何数字时返回 null`() {
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":"nightly"}"""))
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":"v"}"""))
        assertNull(UpdateChecker.parseLatestRelease("""{"tag_name":"latest"}"""))
    }

    @Test
    fun `tag 带 v 或 V 前缀时去掉前缀`() {
        val lower = UpdateChecker.parseLatestRelease(
            """{"tag_name":"v2.15.0","html_url":"https://github.com/Sanye223/Melody-Player/releases/tag/v2.15.0"}"""
        )
        val upper = UpdateChecker.parseLatestRelease(
            """{"tag_name":"V2.15.0","html_url":"https://github.com/Sanye223/Melody-Player/releases/tag/V2.15.0"}"""
        )
        val plain = UpdateChecker.parseLatestRelease("""{"tag_name":"2.15.0"}""")

        assertEquals("2.15.0", lower!!.latestVersion)
        assertEquals("v2.15.0", lower.tagName)
        assertEquals("2.15.0", upper!!.latestVersion)
        assertEquals("V2.15.0", upper.tagName)
        assertEquals("2.15.0", plain!!.latestVersion)
        assertEquals("2.15.0", plain.tagName)
    }

    @Test
    fun `解析 Release 正文作为更新内容`() {
        val json = """
            {
              "tag_name": "v2.19.0",
              "html_url": "https://github.com/Sanye223/Melody-Player/releases/tag/v2.19.0",
              "body": "\n## 2.19.0 更新\n\n- 检查更新时弹出更新内容\n\n## 安装\n\n1. 下载\n"
            }
        """.trimIndent()

        val info = UpdateChecker.parseLatestRelease(json)

        assertNotNull(info)
        assertEquals("2.19.0", info!!.latestVersion)
        assertEquals("## 2.19.0 更新\n\n- 检查更新时弹出更新内容\n\n## 安装\n\n1. 下载", info.releaseNotes)
    }

    @Test
    fun `缺少或为空的 Release 正文时更新内容为空字符串`() {
        val missing = UpdateChecker.parseLatestRelease("""{"tag_name":"v2.19.0"}""")
        val empty = UpdateChecker.parseLatestRelease("""{"tag_name":"v2.19.0","body":""}""")
        val blank = UpdateChecker.parseLatestRelease("""{"tag_name":"v2.19.0","body":"  \n "}""")
        val nonString = UpdateChecker.parseLatestRelease("""{"tag_name":"v2.19.0","body":123}""")

        assertEquals("", missing!!.releaseNotes)
        assertEquals("", empty!!.releaseNotes)
        assertEquals("", blank!!.releaseNotes)
        assertEquals("", nonString!!.releaseNotes)
    }

    @Test
    fun `跳转页兜底解析的更新内容为空字符串`() {
        val info = UpdateChecker.parseReleasePageUrl(
            "https://github.com/Sanye223/Melody-Player/releases/tag/v2.19.0"
        )

        assertEquals("", info!!.releaseNotes)
    }

    // region parseReleasePageUrl

    @Test
    fun `从 Release 跳转地址解析版本`() {
        val withV = UpdateChecker.parseReleasePageUrl(
            "https://github.com/Sanye223/Melody-Player/releases/tag/v2.15.0"
        )
        val plain = UpdateChecker.parseReleasePageUrl(
            "https://github.com/Sanye223/Melody-Player/releases/tag/2.15.0?x=1"
        )
        val trailingSlash = UpdateChecker.parseReleasePageUrl(
            "https://github.com/Sanye223/Melody-Player/releases/tag/V2.15.1/"
        )

        assertEquals("2.15.0", withV!!.latestVersion)
        assertEquals("v2.15.0", withV.tagName)
        assertEquals(
            "https://github.com/Sanye223/Melody-Player/releases/tag/v2.15.0",
            withV.releaseUrl,
        )
        assertEquals("2.15.0", plain!!.latestVersion)
        assertEquals(
            "https://github.com/Sanye223/Melody-Player/releases/tag/2.15.0",
            plain.releaseUrl,
        )
        assertEquals("2.15.1", trailingSlash!!.latestVersion)
        assertEquals("V2.15.1", trailingSlash.tagName)
    }

    @Test
    fun `Release 跳转地址无效时返回 null`() {
        assertNull(UpdateChecker.parseReleasePageUrl(""))
        assertNull(UpdateChecker.parseReleasePageUrl("not a url"))
        assertNull(UpdateChecker.parseReleasePageUrl("https://github.com/Sanye223/Melody-Player/releases"))
        assertNull(UpdateChecker.parseReleasePageUrl("https://github.com/Sanye223/Melody-Player/releases/latest"))
        assertNull(UpdateChecker.parseReleasePageUrl("https://github.com/Sanye223/Melody-Player/releases/tag/"))
        assertNull(UpdateChecker.parseReleasePageUrl("https://github.com/Sanye223/Melody-Player/releases/tag/nightly"))
    }

    // endregion

    // region releaseNotesRawUrl

    @Test
    fun `raw 发布说明地址按 tag 与版本号拼接`() {
        assertEquals(
            "https://raw.githubusercontent.com/Sanye223/Melody-Player/v2.19.0/tools/release-notes/2.19.0.md",
            UpdateChecker.releaseNotesRawUrl("v2.19.0", "2.19.0"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/Sanye223/Melody-Player/2.19.1/tools/release-notes/2.19.1.md",
            UpdateChecker.releaseNotesRawUrl("2.19.1", "2.19.1"),
        )
    }

    @Test
    fun `raw 发布说明地址参数为空时返回 null`() {
        assertNull(UpdateChecker.releaseNotesRawUrl("", "2.19.0"))
        assertNull(UpdateChecker.releaseNotesRawUrl("v2.19.0", ""))
        assertNull(UpdateChecker.releaseNotesRawUrl("  ", "2.19.0"))
    }

    // endregion

    // endregion
}
