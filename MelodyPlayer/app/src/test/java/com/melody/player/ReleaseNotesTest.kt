package com.melody.player

import com.melody.player.data.ReleaseNoteBlock
import com.melody.player.data.ReleaseNotesParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** GitHub Release 正文（Markdown）→ 更新弹窗块列表的解析。 */
class ReleaseNotesTest {

    private val sample = """
        本地优先的 Android 音乐播放器，视觉语言参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)，以 **GPL-3.0** 开源。

        ## 2.19.0 更新

        ### 2.19.0：检查更新时弹出更新内容

        - **新版本弹层**：检查更新发现新版本时弹出更新内容，底部提供「前往下载」按钮
        - **正文来源**：读取 GitHub Release 的 `body`，只展示「更新」小节
        - **兼容旧版**：拿不到正文时显示兜底说明

        ### 说明

        - 更新内容由发布说明维护

        ## 安装

        1. 下载下面的 `Melody-Player-2.19.0-release.apk`
        2. 覆盖安装即可

        ## 文档

        - [中文](https://github.com/Sanye223/Melody-Player#readme)

        ## 致谢

        设计规范与交互参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer)（GPL-3.0）
    """.trimIndent()

    @Test
    fun `只提取更新小节并保留标题与条目`() {
        val blocks = ReleaseNotesParser.parse(sample)

        assertEquals(
            listOf(
                ReleaseNoteBlock.Heading("2.19.0：检查更新时弹出更新内容"),
                ReleaseNoteBlock.Bullet("新版本弹层：检查更新发现新版本时弹出更新内容，底部提供「前往下载」按钮"),
                ReleaseNoteBlock.Bullet("正文来源：读取 GitHub Release 的 body，只展示「更新」小节"),
                ReleaseNoteBlock.Bullet("兼容旧版：拿不到正文时显示兜底说明"),
                ReleaseNoteBlock.Heading("说明"),
                ReleaseNoteBlock.Bullet("更新内容由发布说明维护"),
            ),
            blocks,
        )
    }

    @Test
    fun `不包含安装文档致谢与开头简介`() {
        val text = ReleaseNotesParser.parse(sample)
            .joinToString("\n") { block ->
                when (block) {
                    is ReleaseNoteBlock.Heading -> "H:${block.text}"
                    is ReleaseNoteBlock.Bullet -> "B:${block.text}"
                    is ReleaseNoteBlock.Paragraph -> "P:${block.text}"
                }
            }

        assertFalse(text.contains("安装"))
        assertFalse(text.contains("覆盖安装即可"))
        assertFalse(text.contains("文档"))
        assertFalse(text.contains("致谢"))
        assertFalse(text.contains("RetroMusicPlayer"))
        assertFalse(text.contains("本地优先"))
    }

    @Test
    fun `行内标记被清理为纯文本`() {
        assertEquals(
            "修复：不要显示 星号 与 反引号",
            ReleaseNotesParser.cleanInline("**修复**：不要显示 *星号* 与 `反引号`"),
        )
        assertEquals(
            "参考 RetroMusicPlayer 与 GPL-3.0",
            ReleaseNotesParser.cleanInline(
                "参考 [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) 与 __GPL-3.0__",
            ),
        )
        assertEquals(
            "封面截图",
            ReleaseNotesParser.cleanInline("![封面截图](https://example.com/a.png)"),
        )
        assertEquals(
            "https://example.com/a",
            ReleaseNotesParser.cleanInline("[https://example.com/a](https://example.com/a)"),
        )
    }

    @Test
    fun `行内代码里的下划线与星号不被当作格式标记`() {
        assertEquals(
            "支持 player_action_buttons 与 a*b*c 持久化",
            ReleaseNotesParser.cleanInline("支持 `player_action_buttons` 与 `a*b*c` 持久化"),
        )
    }

    @Test
    fun `没有更新小节时保留正文并排除附加小节`() {
        val body = """
            开头简介

            ## 修复内容

            - 修复崩溃

            ## 安装

            1. 下载安装包

            ## 致谢

            感谢所有人
        """.trimIndent()

        assertEquals(
            listOf(ReleaseNoteBlock.Bullet("修复崩溃")),
            ReleaseNotesParser.parse(body),
        )
    }

    @Test
    fun `没有小标题的正文按段落与列表解析`() {
        val body = """
            修复了若干问题。

            优化了启动速度。

            - 优化一
            - 优化二

            1. 第一步
            2. 第二步
        """.trimIndent()

        assertEquals(
            listOf(
                ReleaseNoteBlock.Paragraph("修复了若干问题。"),
                ReleaseNoteBlock.Paragraph("优化了启动速度。"),
                ReleaseNoteBlock.Bullet("优化一"),
                ReleaseNoteBlock.Bullet("优化二"),
                ReleaseNoteBlock.Bullet("第一步"),
                ReleaseNoteBlock.Bullet("第二步"),
            ),
            ReleaseNotesParser.parse(body),
        )
    }

    @Test
    fun `英文更新小节标题也能识别`() {
        val body = """
            ## 1.2.0 What's new

            - Added something

            ## Installation

            - Download the APK
        """.trimIndent()

        assertEquals(
            listOf(ReleaseNoteBlock.Bullet("Added something")),
            ReleaseNotesParser.parse(body),
        )
    }

    @Test
    fun `CRLF 换行与空白正文容错`() {
        val crlf = "## 3.0 更新\r\n\r\n- 条目一\r\n- 条目二\r\n"
        assertEquals(
            listOf(ReleaseNoteBlock.Bullet("条目一"), ReleaseNoteBlock.Bullet("条目二")),
            ReleaseNotesParser.parse(crlf),
        )
        assertTrue(ReleaseNotesParser.parse("").isEmpty())
        assertTrue(ReleaseNotesParser.parse("   \n\n\t").isEmpty())
    }

    @Test
    fun `只有附加小节的正文返回空列表`() {
        val body = """
            ## 安装

            1. 下载

            ## 致谢

            感谢
        """.trimIndent()

        assertTrue(ReleaseNotesParser.parse(body).isEmpty())
    }

    @Test
    fun `带引用前缀与分隔线的正文正常解析`() {
        val body = """
            ## 4.0 更新

            > 引用说明段落

            ---

            - 条目
        """.trimIndent()

        assertEquals(
            listOf(
                ReleaseNoteBlock.Paragraph("引用说明段落"),
                ReleaseNoteBlock.Bullet("条目"),
            ),
            ReleaseNotesParser.parse(body),
        )
    }
}
